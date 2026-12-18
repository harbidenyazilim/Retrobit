package com.retrobit.app.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Cheats come from libretro-database (CC BY-SA 4.0), the community collection RetroArch ships.
 * Match against bundled or cached filenames first. Only a matching cheat pack
 * needs downloading. Packs and their on/off switches stay on the device.
 */
class CheatRepository internal constructor(
    filesDir: File,
    private val bundledPaths: (() -> InputStream)? = null,
    private val fetchText: ((String) -> String)? = null
) {
    constructor(context: Context) : this(context.filesDir, { context.assets.open("cheat_paths.zip") })

    @Serializable
    data class CheatEntry(
        val index: Int,
        val desc: String,
        val code: String,
        val enabled: Boolean = false
    )

    @Serializable
    data class CheatPack(
        val source: String,
        val file: String,
        val entries: List<CheatEntry> = emptyList()
    )

    sealed class Result {
        data class Found(val pack: CheatPack) : Result()
        data object NotFound : Result()
        data class Failed(val offline: Boolean) : Result()
    }

    @Serializable
    private data class StoredIndex(val fetchedAt: Long, val files: List<String>)

    @Serializable
    private data class TreeResponse(val tree: List<TreeEntry> = emptyList())

    @Serializable
    private data class TreeEntry(val path: String = "", val type: String = "", val sha: String = "")

    @Serializable
    private data class JsDelivrResponse(val files: List<JsDelivrFile> = emptyList())

    @Serializable
    private data class JsDelivrFile(val name: String = "")

    private val json = Json { ignoreUnknownKeys = true }
    private val packsDir = File(filesDir, "cheats")
    private val indexDir = File(filesDir, "cheat_index")
    private val applyingMarker = File(packsDir, "applying.marker")
    private val sessionMarker = File(packsDir, "session.marker")
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshing = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val systemShas = java.util.Collections.synchronizedMap(mutableMapOf<String, String>())
    @Volatile
    private var jsDelivrAllChtCache: List<String>? = null

    suspend fun load(gameId: String): CheatPack? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(packsDir, "$gameId.json")
            if (!file.isFile) return@runCatching null
            json.decodeFromString<CheatPack>(file.readText())
        }.getOrNull()
    }

    suspend fun store(gameId: String, pack: CheatPack) = withContext(Dispatchers.IO) {
        runCatching {
            writePack(gameId, pack)
        }
        Unit
    }

    private fun writePack(gameId: String, pack: CheatPack) {
        AtomicFiles.write(File(packsDir, "$gameId.json")) {
            it.write(json.encodeToString(pack).toByteArray())
        }
    }

    fun markApplying(gameId: String) = AtomicFiles.write(applyingMarker) { it.write(gameId.toByteArray()) }
    fun markSessionActive(gameId: String) = AtomicFiles.write(sessionMarker) { it.write(gameId.toByteArray()) }
    fun clearApplying() { applyingMarker.delete() }
    fun clearSessionActive() { sessionMarker.delete() }

    suspend fun checkCrashAndDisableCheats(gameId: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(AtomicFiles) {
            val markers = listOf(applyingMarker, sessionMarker).filter { marker ->
                runCatching { marker.isFile && marker.readText() == gameId }.getOrDefault(false)
            }
            if (markers.isEmpty()) return@synchronized false
            val file = File(packsDir, "$gameId.json")
            val pack = runCatching {
                if (file.isFile) json.decodeFromString<CheatPack>(file.readText()) else null
            }.getOrNull()
            val changed = pack != null && pack.entries.any { it.enabled }
            if (pack != null && changed) {
                writePack(gameId, pack.copy(entries = pack.entries.map { it.copy(enabled = false) }))
            }
            markers.forEach { it.delete() }
            changed
        }
    }

    fun isMasterOrHookCode(consoleId: String, entry: CheatEntry): Boolean =
        consoleId == "gba" && (masterDescription.containsMatchIn(entry.desc) ||
            gbaHook.containsMatchIn(entry.code.trim()))

    fun splitCodeForCore(consoleId: String, code: String): List<String> {
        val clean = code.trim()
        if (clean.isEmpty() || clean.any { it.code !in 32..126 }) return emptyList()
        val parts = if (consoleId in independentCodeSystems) {
            clean.split('+').map(String::trim).filter(String::isNotEmpty)
        } else {
            listOf(clean)
        }
        return parts.takeIf { chunks -> chunks.all { it.length <= 255 } }.orEmpty()
    }

    fun findDisableTwin(pack: CheatPack, toggledOff: CheatEntry): CheatEntry? {
        val name = enableTag.replace(toggledOff.desc, "").trim()
        return pack.entries.firstOrNull {
            disableTag.containsMatchIn(it.desc) && disableTag.replace(it.desc, "").trim().equals(name, true)
        }
    }

    fun activeCodesToApply(consoleId: String, pack: CheatPack, justDisabled: CheatEntry? = null): List<Pair<Int, String>> {
        val active = pack.entries.filter { it.enabled && !isMasterOrHookCode(consoleId, it) }
        val twin = justDisabled?.takeUnless { off -> active.any { it.code == off.code } }
            ?.let { findDisableTwin(pack, it) }
            ?.takeUnless { undo -> active.any { it.code == undo.code } || isMasterOrHookCode(consoleId, undo) }
        return (active + listOfNotNull(twin)).flatMap { splitCodeForCore(consoleId, it.code) }
            .mapIndexed { index, code -> index to code }
    }

    suspend fun fetch(consoleId: String, title: String, fileName: String): Result =
        withContext(Dispatchers.IO) {
            val systems = candidateSystems(consoleId, fileName)
            if (systems.isEmpty()) return@withContext Result.NotFound
            val romName = fileName.substringBeforeLast('.').ifBlank { title }
            val queryNames = listOf(title, romName).distinct()
            var indexFailed = false
            var downloadFailed = false

            // Preserve primary-system priority when a game has multiple editions.
            for (system in systems) {
                ensureActive()
                val index = try {
                    indexFor(system)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    indexFailed = true
                    Log.w(TAG, "cheat index failed for $system", error)
                    emptyList()
                }
                if (index.isEmpty()) continue
                val hit = pick(index, queryNames) ?: continue
                val downloaded = downloadCht(system, hit)
                if (downloaded == null) {
                    downloadFailed = true
                    continue
                }
                val entries = parse(downloaded.second)
                if (entries.isNotEmpty()) {
                    return@withContext Result.Found(CheatPack(downloaded.first, hit, entries))
                }
            }

            // A complete local index can answer a miss without probing dozens of guessed URLs.
            if (indexFailed || downloadFailed) Result.Failed(true) else Result.NotFound
        }

    /** Merges freshly fetched codes with the switches the player already set. */
    fun mergeStates(fresh: CheatPack, previous: CheatPack?): CheatPack {
        if (previous == null) return fresh
        val on = previous.entries.filter { it.enabled }.map { it.desc to it.code }.toSet()
        if (on.isEmpty()) return fresh
        return fresh.copy(
            entries = fresh.entries.map { it.copy(enabled = (it.desc to it.code) in on) }
        )
    }

    private suspend fun downloadCht(system: String, path: String): Pair<String, String>? {
        val encoded = "${encodePath(system)}/${encodePath(path)}"
        val mirrors = listOf(
            "https://cdn.jsdelivr.net/gh/libretro/libretro-database@master/cht/$encoded",
            "https://raw.githubusercontent.com/libretro/libretro-database/master/cht/$encoded",
            "https://fastly.jsdelivr.net/gh/libretro/libretro-database@master/cht/$encoded"
        )
        for (url in mirrors) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val text = runCatching { readText(url) }.getOrNull()
            if (!text.isNullOrBlank()) return url to text
        }
        return null
    }

    private suspend fun indexFor(system: String): List<String> {
        val cacheFile = File(indexDir, "index_${system.replace(' ', '_')}.json")
        val now = System.currentTimeMillis()
        val stored = if (cacheFile.isFile) runCatching {
            json.decodeFromString<StoredIndex>(cacheFile.readText())
        }.getOrNull() else null
        if (stored != null && now - stored.fetchedAt in 0 until INDEX_TTL_MS) return stored.files

        // Seed the per-system cache from the APK. An expired cache stays useful while
        // the online index refreshes, even on a slow or disconnected handheld.
        if (stored != null) {
            if (refreshing.add(system)) refreshScope.launch {
                try {
                    refreshIndex(system, cacheFile)
                } catch (error: Exception) {
                    Log.w(TAG, "cheat refresh failed for $system", error)
                } finally {
                    refreshing.remove(system)
                }
            }
            return stored.files
        }
        bundledPaths?.let { open ->
            val files = runCatching {
                ZipInputStream(open()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (entry.name == system) return@use zip.bufferedReader().readLines()
                    }
                    null
                }
            }.getOrNull()
            if (files != null) {
                runCatching { storeIndex(cacheFile, files) }
                return files
            }
        }
        return refreshIndex(system, cacheFile)
    }

    private fun storeIndex(cacheFile: File, files: List<String>) {
        indexDir.mkdirs()
        AtomicFiles.write(cacheFile) {
            it.write(json.encodeToString(StoredIndex(System.currentTimeMillis(), files)).toByteArray())
        }
    }

    private fun refreshIndex(system: String, cacheFile: File): List<String> {
        // Prefer jsDelivr package index (no 60/hr GitHub IP rate limit); fall back to GitHub Trees API.
        val files = runCatching { fetchIndexJsDelivr(system) }
            .getOrNull()?.takeIf { it.isNotEmpty() }
            ?: fetchIndexGitHub(system)
        if (files.isNotEmpty()) storeIndex(cacheFile, files)
        return files
    }

    private fun fetchIndexJsDelivr(system: String): List<String> {
        val allCht = jsDelivrAllChtCache ?: run {
            val body = readText(JSDELIVR_TREE_API)
            val parsed = json.decodeFromString<JsDelivrResponse>(body)
            parsed.files.asSequence()
                .map { it.name }
                .filter { it.startsWith("/cht/", ignoreCase = true) && it.endsWith(".cht", ignoreCase = true) }
                .toList()
                .also { if (it.isNotEmpty()) jsDelivrAllChtCache = it }
        }
        val prefix = "/cht/$system/"
        return allCht.asSequence()
            .filter { it.startsWith(prefix, ignoreCase = true) }
            .map { it.substring(prefix.length) }
            .toList()
    }

    private fun fetchIndexGitHub(system: String): List<String> {
        val sha = systemShas[system] ?: run {
            val root = json.decodeFromString<TreeResponse>(readText("$TREE_API/master"))
            val cht = root.tree.firstOrNull { it.path == "cht" }?.sha
                ?: error("cht tree missing")
            val chtTree = json.decodeFromString<TreeResponse>(readText("$TREE_API/$cht"))
            val entry = chtTree.tree.firstOrNull { it.path == system && it.type == "tree" }
                ?: error("system tree missing")
            entry.sha.also { systemShas[system] = it }
        }
        val tree = json.decodeFromString<TreeResponse>(readText("$TREE_API/$sha?recursive=1"))
        return tree.tree
            .filter { it.type == "blob" && it.path.endsWith(".cht", ignoreCase = true) }
            .map { it.path }
    }

    /** Exact + fuzzy title match, preferring the dump's region and a cheat format the core understands. */
    internal fun pick(files: List<String>, names: List<String>): String? =
        Companion.pick(files, names)

    private fun parse(text: String): List<CheatEntry> {
        val desc = Regex("cheat(\\d+)_desc\\s*=\\s*\"([^\"]*)\"")
        val code = Regex("cheat(\\d+)_code\\s*=\\s*\"([^\"]*)\"")
        val codes = code.findAll(text).mapNotNull { match ->
            val index = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            index to match.groupValues[2]
        }.toMap()
        return desc.findAll(text).mapNotNull { match ->
            val index = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val value = codes[index]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CheatEntry(index, match.groupValues[2].ifBlank { "Cheat ${index + 1}" }, value)
        }.sortedBy { it.index }.toList()
    }

    private fun readText(url: String): String {
        fetchText?.let { return it(url) }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 3000
        connection.readTimeout = if (url.endsWith(".cht")) 4000 else 10000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Retrobit")
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val body = connection.errorStream?.bufferedReader()
                    ?.use { it.readText().take(160) }.orEmpty()
                error("HTTP $code for $url server=${connection.headerFields["Server"]} body=$body")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    internal fun encodePath(segment: String): String = Companion.encodePath(segment)

    companion object {
        private val masterDescription = Regex("""(?i)\(m\)|\b(master code|enable code|must be on)\b""")
        // Code Breaker ID/hook lines and recognizable plaintext GameShark/AR records.
        private val gbaHook = Regex(
            """(?i)(?:^|[+\s])(?:[01][0-9a-f]{7}[+\s]+[0-9a-f]{4}|[0-9a-f]{8}[+\s]*001dc0de|deadface[+\s]*[0-9a-f]{8}|(?:f[0-9a-f]{7}|c4[0-9a-f]{6})[+\s]*0000[0-9a-f]{4})(?=$|[+\s])"""
        )
        private val independentCodeSystems = setOf("nes", "snes", "genesis", "sms", "gg")
        private val disableTag = Regex("""(?i)(?:\[(?:disable[d]?|off)]|\((?:disable[d]?|off)\))""")
        private val enableTag = Regex("""(?i)(?:\[(?:enable[d]?|on)]|\((?:enable[d]?|on)\))""")
        private const val TAG = "CheatRepository"
        private const val TREE_API = "https://api.github.com/repos/libretro/libretro-database/git/trees"
        private const val JSDELIVR_TREE_API =
            "https://data.jsdelivr.com/v1/packages/gh/libretro/libretro-database@master?structure=flat"
        private const val INDEX_TTL_MS = 30L * 24 * 60 * 60 * 1000
        private val COMMON_REGIONS = setOf("usa", "europe", "world", "japan", "usa, europe")
        private val REGION_ALIASES = mapOf(
            "u" to "usa", "us" to "usa", "usa" to "usa",
            "e" to "europe", "eu" to "europe", "europe" to "europe",
            "j" to "japan", "jp" to "japan", "japan" to "japan",
            "w" to "world", "world" to "world",
            "k" to "korea", "f" to "france", "g" to "germany", "i" to "italy",
            "s" to "spain", "a" to "australia", "c" to "china", "b" to "brazil"
        )
        private val ROMAN_MAP = mapOf(
            "ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6",
            "vii" to "7", "viii" to "8", "ix" to "9", "xi" to "11", "xii" to "12"
        )

        internal fun candidateSystems(consoleId: String, fileName: String): List<String> {
            val primary = ConsoleCatalog.thumbnailSystem(consoleId, fileName)?.replace('_', ' ')
            val extras = when (consoleId) {
                "gb" -> listOf("Nintendo - Game Boy Color", "Nintendo - Game Boy")
                "genesis" -> listOf(
                    "Sega - Mega Drive - Genesis",
                    "Sega - Master System - Mark III",
                    "Sega - Game Gear",
                    "Sega - SG-1000"
                )
                "neogeo" -> listOf("SNK - Neo Geo", "FBNeo - Arcade Games", "MAME")
                "psp" -> listOf("Sony - PlayStation Portable")
                else -> emptyList()
            }
            return buildList {
                if (primary != null) add(primary)
                extras.forEach { if (it !in this) add(it) }
            }
        }

        private data class Hit(
            val name: String,
            val matchTier: Int,
            val fuzzyScore: Int,
            val regions: Set<String>,
            val regionScore: Int,
            val variantRank: Int
        )

        /**
         * Matches ROM names against cheat filenames:
         * - Tier 2: exact normalized title match (ignoring bracket/paren tags, ", The", Roman numerals).
         * - Tier 1: strong token/prefix fuzzy match when subtitles differ (e.g. "Pokemon Red" -> "Pokemon - Red Version").
         */
        internal fun pick(files: List<String>, names: List<String>): String? {
            val wanted = names.map { normalize(it) }.filter { it.length >= 2 }.toSet()
            if (wanted.isEmpty()) return null
            val wantedTokens = wanted.map { it.split(' ').filter { tok -> tok.isNotEmpty() } }
            val romRegions = names.flatMap { regionsOf(it) }.toSet()

            fun scoreRegions(file: String): Pair<Set<String>, Int> {
                val regions = regionsOf(file)
                val score = when {
                    romRegions.isNotEmpty() && regions.any { it in romRegions } -> 2
                    regions.any { it in COMMON_REGIONS } -> 1
                    else -> 0
                }
                return regions to score
            }

            // Pass 1: exact normalized match
            val normalized = files.map { normalize(it) }
            val exactMatches = files.mapIndexedNotNull { i, file ->
                val titleKey = normalized[i]
                if (titleKey !in wanted) return@mapIndexedNotNull null
                val (regions, regionScore) = scoreRegions(file)
                Hit(file, 2, 1000, regions, regionScore, variantRank(file))
            }
            if (exactMatches.isNotEmpty()) {
                return exactMatches.maxWithOrNull(
                    compareBy<Hit> { it.regionScore }
                        .thenBy { it.variantRank }
                        .thenByDescending { it.name.length }
                )?.name
            }

            // Pass 2: fuzzy token & prefix match (e.g. subtitle/version differences)
            val fuzzyMatches = files.mapIndexedNotNull { i, file ->
                val titleKey = normalized[i]
                if (titleKey.length < 3) return@mapIndexedNotNull null
                val fileTokens = titleKey.split(' ').filter { it.isNotEmpty() }
                var best = 0
                for ((idx, w) in wanted.withIndex()) {
                    if (w.length < 3) continue
                    val wTokens = wantedTokens[idx]
                    val common = fileTokens.count { it in wTokens }
                    if (common < 2) continue
                    val allWantedPresent = common == wTokens.size
                    val allFilePresent = common == fileTokens.size
                    val prefixMatch = titleKey.startsWith("$w ") || w.startsWith("$titleKey ")
                    val unionSize = (fileTokens.toSet() + wTokens.toSet()).size
                    val jaccard = (common * 100) / unionSize.coerceAtLeast(1)
                    val score = when {
                        prefixMatch -> 850 + jaccard
                        allWantedPresent && wTokens.size >= 2 -> 750 + jaccard
                        allFilePresent && fileTokens.size >= 2 -> 700 + jaccard
                        jaccard >= 67 -> 500 + jaccard
                        else -> 0
                    }
                    if (score > best) best = score
                }
                if (best <= 0) return@mapIndexedNotNull null
                val (regions, regionScore) = scoreRegions(file)
                Hit(file, 1, best, regions, regionScore, variantRank(file))
            }
            return fuzzyMatches.maxWithOrNull(
                compareBy<Hit> { it.fuzzyScore }
                    .thenBy { it.regionScore }
                    .thenBy { it.variantRank }
                    .thenByDescending { it.name.length }
            )?.name
        }

        private fun variantRank(file: String): Int {
            val variant = Regex("\\(([^)]*)\\)\\s*\\.cht$", RegexOption.IGNORE_CASE)
                .find(file)?.groupValues?.get(1) ?: return 0
            return when (variant) {
                "Code Breaker", "Game Genie", "GameShark" -> 2
                "Action Replay", "Game Buster", "Xploder", "Pro Action Replay" -> 1
                // A parenthetical that is not a cheat format is part of the title, e.g. "(Beta)".
                else -> 0
            }
        }

        private fun regionsOf(name: String): Set<String> =
            Regex("\\(([^)]*)\\)").findAll(name)
                .flatMap { match ->
                    match.groupValues[1].split(',', '/', '+')
                        .map { REGION_ALIASES[it.trim().lowercase(Locale.ROOT)] }
                        .filterNotNull()
                }
                .toSet()

        private val decoration = Regex("""\([^)]*\)|\[[^]]*]""")
        private val loneUnderscore = Regex("""\s+_\s+""")
        private val punctuation = Regex("[^a-z0-9]+")

        /** No-Intro and scene names only differ in decoration, so compare canonical title words. */
        private fun normalize(name: String): String {
            val stripped = name.substringAfterLast('/')
                .substringBeforeLast('.')
                .replace(decoration, " ")
                // The database writes a literal ampersand as a lone underscore.
                .replace(loneUnderscore, " and ")
                .replace('_', ' ')
                .replace("&", " and ")
                .lowercase(Locale.ROOT)
                .replace(punctuation, " ")
                .trim()
            val tokens = stripped.split(' ')
                .filter { it.isNotEmpty() && it != "the" }
                .map { ROMAN_MAP[it] ?: it }
            return tokens.joinToString(" ")
        }

        internal fun encodePath(segment: String): String =
            segment.split('/').joinToString("/") { part ->
                java.net.URLEncoder.encode(part, "UTF-8").replace("+", "%20")
            }
    }
}
