package com.retrobit.app.data

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.encodeToString
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

@Serializable
internal data class CoverMiss(
    val at: Long,
    val reason: String = CoverRepository.MISS_REASON_HEAD_404
)

// Cloud pendingEntry is a serialized catalog record, never a path or a search term.
internal fun LibraryGame.coverFileName(): String =
    if (isCloudRom) fileName else pendingEntry ?: fileName

internal fun LibraryGame.directCover(): String? = coverUrl?.trim()?.takeIf { it.isNotEmpty() }

internal fun libraryCoverNames(game: LibraryGame): List<String> {
    // Save-space entries keep the ROM inside the archive; a nested "Game.zip!/Game.z64" path must
    // contribute the inner ROM name only, never the outer container stem, or the probe never matches.
    val inner = game.coverFileName()
        .substringAfterLast("!/")
        .takeUnless { it == NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER }
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.substringBeforeLast('.')
    return listOfNotNull(
        inner?.takeIf { it.isNotBlank() },
        game.fileName.substringBeforeLast('.').takeIf { it.isNotBlank() },
        game.title.takeIf { it.isNotBlank() }
    ).distinct()
}

/**
 * Finds box art for the games that live in the user's own ROMS folder.
 *
 * The libretro-thumbnail repositories are keyed by the exact No-Intro file name, so the ROM file
 * name is the best clue available; scene dumps and region-code shorthand need normalising before
 * they hit it. A miss is remembered for [MISS_TTL_MS] so the next launch does not repeat the same
 * dozen probes per game, yet the negative expires instead of locking a game out of artwork for
 * good; hits are remembered until the library changes.
 */
class CoverRepository(
    private val context: Context,
    private val wikiApi: WikiApi,
    private val gameRepository: GameRepository
) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val cacheFile = File(context.filesDir, "data/covers.json")
    // Versioned misses file so upgrading matcher (fuzzy/typo + ROM headers) retries prior misses.
    private val missesFile = File(context.filesDir, "data/cover_misses_v3.json")
    private val cache = ConcurrentHashMap<String, String>()
    private val misses = ConcurrentHashMap<String, CoverMiss>()
    private val probed = ConcurrentHashMap.newKeySet<String>()
    private val constrained by lazy { DeviceClass.isConstrained(context) }
    private val networkProbes by lazy { Semaphore(if (constrained) 2 else 4) }
    private val visibleIndex by lazy { Dispatchers.IO.limitedParallelism(if (constrained) 2 else 4) }
    private val headerCache by lazy { android.util.LruCache<String, String>(1024) }

    private fun headerFor(game: LibraryGame): String? {
        if (game.isCloudRom) return null
        val cached = headerCache.get(game.id)
        if (cached != null) return cached.ifBlank { null }
        val value = RomHeaderReader.readTitle(context, game)
        headerCache.put(game.id, value.orEmpty())
        return value
    }

    private data class IndexedEntry(val gallery: String, val stem: String)
    private data class FuzzyKey(val key: String, val entry: IndexedEntry)
    private data class SystemBoxartIndex(
        val repo: String,
        val exact: Map<String, IndexedEntry>,
        val base: Map<String, IndexedEntry>,
        val tokenSets: Map<String, IndexedEntry>,
        val fuzzyBySequel: Map<String, List<FuzzyKey>>,
        val boxartEditions: Map<String, List<IndexedEntry>>
    )

    // Only parse titles for requested systems. No lock on hits, and concurrent callers
    // always see a complete, immutable snapshot (including GB/GBC and Sega fallbacks).
    @Volatile private var boxartIndex = emptyMap<String, SystemBoxartIndex>()
    private val indexLock = Any()

    private fun ensureBoxartIndex(systems: List<String>): Map<String, SystemBoxartIndex> {
        val snapshot = boxartIndex
        if (systems.all { it in snapshot || it !in INDEX_REPOS }) return snapshot
        return synchronized(indexLock) {
            val missing = systems.filterTo(hashSetOf()) { it in INDEX_REPOS && it !in boxartIndex }
            if (missing.isNotEmpty()) boxartIndex = boxartIndex + loadBoxartIndex(missing)
            boxartIndex
        }
    }

    private fun loadBoxartIndex(systems: Set<String>): Map<String, SystemBoxartIndex> {
        val exactMaps = HashMap<String, HashMap<String, IndexedEntry>>()
        val baseMaps = HashMap<String, HashMap<String, IndexedEntry>>()
        val tokenMaps = HashMap<String, HashMap<String, IndexedEntry>>()
        val fuzzyMaps = HashMap<String, HashMap<String, LinkedHashMap<String, IndexedEntry>>>()
        val editions = HashMap<String, HashMap<String, MutableList<IndexedEntry>>>()
        runCatching {
            // Asset name avoids .gz suffix because Android aapt2 strips .gz and inflates it during packaging.
            context.assets.open("boxart_index.bin").use { raw ->
                BufferedReader(InputStreamReader(GZIPInputStream(raw), Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        val t1 = line.indexOf('\t')
                        if (t1 <= 0) continue
                        val t2 = line.indexOf('\t', t1 + 1)
                        if (t2 <= t1 + 1) continue
                        val sysId = line.substring(0, t1)
                        if (sysId !in systems) continue
                        val gal = if (line[t1 + 1] == 'B') "Named_Boxarts" else "Named_Titles"
                        val stem = line.substring(t2 + 1)
                        val entry = IndexedEntry(gal, stem)
                        val exMap = exactMaps.getOrPut(sysId) { HashMap() }
                        val cleanStem = stripDecorations(stem)
                        val fullKey = compactKey(cleanStem)
                        val romanKey = canonicalRomanKey(cleanStem)
                        if (hasCoverOrientationPreference(sysId) && gal == "Named_Boxarts") {
                            editions.getOrPut(sysId) { HashMap() }
                                .getOrPut(romanKey) { ArrayList() }.add(entry)
                        }
                        if (fullKey.isNotEmpty()) exMap.putIfAbsent(fullKey, entry)
                        if (romanKey.isNotEmpty() && romanKey != fullKey) {
                            exMap.putIfAbsent(romanKey, entry)
                        }
                        if (romanKey.length >= 5) {
                            val seq = trailingDigits(romanKey)
                            fuzzyMaps.getOrPut(sysId) { HashMap() }
                                .getOrPut(seq) { LinkedHashMap() }
                                .putIfAbsent(romanKey, entry)
                        }
                        val tokens = tokenMaps.getOrPut(sysId) { HashMap() }
                        tokenSetKey(cleanStem)?.let { tokens.putIfAbsent(it, entry) }
                        for (segment in indexSegments(stem)) {
                            val baseKey = compactKey(segment)
                            val baseRomanKey = canonicalRomanKey(segment)
                            val bases = baseMaps.getOrPut(sysId) { HashMap() }
                            bases.putIfAbsent(baseKey, entry)
                            bases.putIfAbsent(baseRomanKey, entry)
                            tokenSetKey(segment)?.let { tokens.putIfAbsent(it, entry) }
                            if (baseRomanKey.length >= 6) {
                                fuzzyMaps.getOrPut(sysId) { HashMap() }
                                    .getOrPut(trailingDigits(baseRomanKey)) { LinkedHashMap() }
                                    .putIfAbsent(baseRomanKey, entry)
                            }
                        }
                    }
                }
            }
        }
        val loaded = INDEX_REPOS.mapNotNull { (sysId, repo) ->
            val ex = exactMaps[sysId] ?: return@mapNotNull null
            val fuzzy = fuzzyMaps[sysId].orEmpty().mapValues { (_, byKey) ->
                byKey.entries.map { (k, v) -> FuzzyKey(k, v) }
            }
            sysId to SystemBoxartIndex(
                repo, ex, baseMaps[sysId].orEmpty(), tokenMaps[sysId].orEmpty(), fuzzy, editions[sysId].orEmpty()
            )
        }.toMap()
        val totalExact = loaded.values.sumOf { it.exact.size }
        logInfo("index loaded: systems=${loaded.size} exactKeys=$totalExact")
        return loaded
    }

    private fun indexKeysForConsole(consoleId: String, fileName: String): List<String> {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (consoleId) {
            "gb" -> if (ext == "gbc") listOf("gbc", "gb") else listOf("gb", "gbc")
            "genesis" -> when (ext) {
                "sms" -> listOf("sms", "genesis")
                "gg" -> listOf("gg", "sms", "genesis")
                "sg", "32x" -> listOf(ext)
                else -> listOf("genesis", "sms", "gg")
            }
            else -> listOf(consoleId)
        }
    }

    private fun isIndexedSystem(consoleId: String, fileName: String): Boolean =
        indexKeysForConsole(consoleId, fileName).any { it in INDEX_REPOS }

    private fun lookupInIndex(
        sysKeys: List<String>,
        rawNames: List<String>
    ): Pair<String, IndexedEntry>? {
        val index = ensureBoxartIndex(sysKeys)
        if (index.isEmpty()) return null
        val variants = buildList {
            for (raw in rawNames) {
                addAll(indexLookupVariants(raw))
            }
        }.distinct()
        if (variants.isEmpty()) return null
        // Pass 1 & 2: exact and subtitle-stripped lookup across candidate system indices.
        for (sysKey in sysKeys) {
            val sysIdx = index[sysKey] ?: continue
            for (v in variants) {
                sysIdx.exact[v]?.let { return sysIdx.repo to it }
            }
            for (v in variants) {
                if (v.length < 3) continue
                sysIdx.base[v]?.let { return sysIdx.repo to it }
            }
        }
        // Pass 3: bounded typo-tolerant fuzzy match (strictly preserves sequel/trailing numbers).
        val fuzzyQueries = rawNames.mapNotNull { canonicalRomanKey(stripDecorations(it)).takeIf { k -> k.length >= 6 } }
            .distinct()
        if (fuzzyQueries.isNotEmpty()) {
            for (sysKey in sysKeys) {
                val sysIdx = index[sysKey] ?: continue
                var bestDist = Int.MAX_VALUE
                var bestEntry: IndexedEntry? = null
                for (q in fuzzyQueries) {
                    val seq = trailingDigits(q)
                    val bucket = sysIdx.fuzzyBySequel[seq] ?: continue
                    val maxDist = fuzzyMaxDistance(q.length)
                    if (maxDist <= 0) continue
                    for (cand in bucket) {
                        val lenDiff = kotlin.math.abs(cand.key.length - q.length)
                        if (lenDiff > maxDist) continue
                        val dist = damerauLevenshteinBounded(q, cand.key, maxDist)
                        if (dist in 1..maxDist && fuzzyAcceptable(q, cand.key, dist)) {
                            if (dist < bestDist) {
                                bestDist = dist
                                bestEntry = cand.entry
                            }
                        }
                    }
                }
                if (bestEntry != null) return sysIdx.repo to bestEntry
            }
        }
        // Pass 4: prefix match for truncated cartridge internal headers (e.g. GBA 12-char "POKEMON EMER").
        run {
            val headerQueries = rawNames.mapNotNull { canonicalRomanKey(stripDecorations(it)).takeIf { k -> k.length >= 8 } }
                .distinct()
            for (sysKey in sysKeys) {
                val sysIdx = index[sysKey] ?: continue
                for (q in headerQueries) {
                    val seq = trailingDigits(q)
                    val bucket = sysIdx.fuzzyBySequel[seq] ?: continue
                    val hit = bucket
                        .asSequence().filter { guardedPrefix(q, it.key, it.entry.stem) }
                        .minByOrNull { it.key.length }
                    if (hit != null) return sysIdx.repo to hit.entry
                }
            }
        }
        for (raw in rawNames) {
            val key = tokenSetKey(stripDecorations(raw)) ?: continue
            for (system in sysKeys) {
                val idx = index[system] ?: continue
                idx.tokenSets[key]?.let { return idx.repo to it }
            }
        }
        return null
    }

    private fun libraryIndexCovers(game: LibraryGame): List<String> {
        val sysKeys = indexKeysForConsole(game.consoleId, game.coverFileName())
        val rawNames = coverNames(game.consoleId, libraryCoverNames(game))
        val matches = indexedCovers(sysKeys, rawNames)
        if (matches.isNotEmpty()) return matches
        // The cartridge header can recover a match when the filename is garbled.
        return headerFor(game)?.takeIf { it.isNotBlank() }
            ?.let { indexedCovers(sysKeys, listOf(it)) }.orEmpty()
    }

    private fun indexedCovers(sysKeys: List<String>, rawNames: List<String>): List<String> {
        val (repo, hit) = lookupInIndex(sysKeys, rawNames) ?: return emptyList()
        val system = sysKeys.firstOrNull { INDEX_REPOS[it] == repo && hasCoverOrientationPreference(it) }
        val original = thumbnailUrl(repo, hit.gallery, hit.stem)
        if (system == null) return listOf(original)
        val index = boxartIndex.getValue(system)
        val keys = buildList {
            add(canonicalRomanKey(stripDecorations(hit.stem)))
            for (name in rawNames) {
                for (variant in indexLookupVariants(name)) {
                    index.exact[variant]?.let { add(canonicalRomanKey(stripDecorations(it.stem))) }
                    // Full and canonical keys give alternate names a chance without adding fuzzy neighbors.
                    add(variant)
                }
            }
        }
        return buildList {
            if (hit.gallery == "Named_Boxarts") add(original)
            for (key in keys.distinct()) {
                for (entry in index.boxartEditions[key].orEmpty()) {
                    add(thumbnailUrl(repo, entry.gallery, entry.stem))
                }
            }
            if (hit.gallery != "Named_Boxarts") add(original)
        }.distinct()
    }

    /**
     * Resolves an official No-Intro display title (without region/revision tags) from the bundled
     * index, using either filename variants (including merged names and minor typos) or the ROM's
     * internal cartridge header.
     */
    fun canonicalTitleFor(
        consoleId: String,
        fileName: String,
        rawTitle: String,
        romFile: File? = null,
        readHeader: () -> String? = { romFile?.let { RomHeaderReader.readTitle(it, consoleId) } }
    ): String? {
        val sysKeys = indexKeysForConsole(consoleId, fileName)
        val names = listOf(
            fileName.substringBeforeLast('.'),
            rawTitle
        ).filter { it.isNotBlank() && it != "Unknown game" }.distinct()
        val hit = lookupInIndex(sysKeys, coverNames(consoleId, names))
            ?: readHeader()
                ?.let { header -> lookupInIndex(sysKeys, listOf(header)) }
        return hit?.second?.stem?.let { cleanIndexDisplayTitle(it) }
    }

    /**
     * Batch-resolves covers for an entire library (even 3,700+ games) in ~40 ms on a worker thread
     * using the local index, persisting the cache map ONCE instead of once per game.
     */
    suspend fun resolveIndexedBatch(games: List<LibraryGame>): Map<String, String> = withContext(Dispatchers.Default) {
        if (games.all { it.directCover() != null }) return@withContext emptyMap()
        val started = System.currentTimeMillis()
        ensureCacheLoaded()
        val newlyResolved = HashMap<String, String>()
        var cacheHits = 0
        var indexHits = 0
        var unresolved = 0
        var cacheChanged = false
        for ((index, game) in games.withIndex()) {
            if (index % 32 == 0) yield()
            if (game.directCover() != null) continue
            val key = libraryKey(game)
            val existing = cachedLibraryCover(game, key)
            if (existing != null) {
                newlyResolved["lib:${game.id}"] = existing
                cacheHits++
                continue
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            // Keep bulk scans offline. Only visible games need to inspect competing editions.
            val hit = libraryIndexCovers(game).singleOrNull()
            if (hit != null) {
                cache[key] = hit
                misses.remove(key)
                probed += key
                newlyResolved["lib:${game.id}"] = hit
                indexHits++
                cacheChanged = true
            } else {
                unresolved++
            }
        }
        if (cacheChanged) { persist(); persistMisses() }
        val elapsedMs = System.currentTimeMillis() - started
        logInfo("batch games=${games.size} cacheHits=$cacheHits indexHits=$indexHits unresolved=$unresolved ms=$elapsedMs")
        newlyResolved
    }

    @Volatile
    private var cacheLoaded = false
    private val cacheLoadLock = Any()

    /** Loads persisted cover hit/miss maps lazily off the Application.onCreate main thread. */
    fun ensureCacheLoaded() {
        if (cacheLoaded) return
        synchronized(cacheLoadLock) {
            if (cacheLoaded) return
            runCatching {
                if (cacheFile.exists()) {
                    val map = json.decodeFromString<Map<String, String>>(cacheFile.readText())
                    cache.putAll(map)
                }
            }
            runCatching {
                if (missesFile.exists()) {
                    misses.putAll(parseMissesJson(missesFile.readText()))
                }
            }
            cacheLoaded = true
        }
    }

    suspend fun coverFor(game: CatalogGame): String? {
        game.cover?.let { return it }
        if (!cacheLoaded) withContext(Dispatchers.IO) { ensureCacheLoaded() }
        val key = catalogKey(game)
        coverOf(key)?.let { return it }
        if (key in probed || recentMiss(key)) return null
        return networkProbes.withPermit { catalogCover(game) }
    }

    /** Shared by all aliases and the catalog fallback for a single user-visible lookup. */
    private class HeadBudget {
        private val seen = linkedSetOf<String>()
        var offline = false
        fun take(urls: List<String>, prioritizeBoxart: Boolean): List<String> {
            if (offline || seen.size >= 24) return emptyList()
            val remaining = 24 - seen.size
            val candidates = urls.distinct().filterNot { it in seen }
            val batch = if (prioritizeBoxart && candidates.size > remaining) {
                val (boxarts, other) = candidates.partition { "/Named_Boxarts/" in it }
                // Preserve a few title/snapshot fallbacks even when the boxart filename search is large.
                val reserve = minOf(4, remaining / 4, other.size)
                val prioritized = boxarts.take(remaining - reserve)
                prioritized + other.take(remaining - prioritized.size)
            } else candidates.take(remaining)
            seen.addAll(batch)
            return batch
        }
    }

    private suspend fun catalogCover(game: CatalogGame, budget: HeadBudget = HeadBudget()): String? {
        game.cover?.let { return it }
        val key = catalogKey(game)
        coverOf(key)?.let { return it }
        if (key in probed || recentMiss(key)) return null
        val name = game.wiki ?: game.title
        val system = ConsoleCatalog.get(game.consoleId)?.libretroSystem
        val consoleLabel = ConsoleCatalog.get(game.consoleId)?.name
        var offline = false
        var probedHead = false
        suspend fun probe(candidates: List<String>): String? {
            val batch = budget.take(candidates, hasCoverOrientationPreference(game.consoleId))
            if (batch.isNotEmpty()) probedHead = true
            val result = firstReachable(batch, game.consoleId)
            budget.offline = budget.offline || result.networkError
            offline = offline || result.networkError
            return result.url
        }
        var url = if (hasCoverOrientationPreference(game.consoleId)) {
            val indexed = withContext(visibleIndex) { indexedCovers(listOf(game.consoleId), listOf(game.title, name)) }
            if (indexed.isNotEmpty()) {
                val result = resolveIndexedEditions(indexed, game.consoleId)
                result.url?.let {
                    if (!result.networkError) store(key, it)
                    return it
                }
            }
            probe(libretroCandidates(system, name) + libretroCandidates(system, game.title))
        } else {
            probe(libretroCandidates(system, name))
        }
        if (url == null) url = wikiApi.summary("en", name)?.imageUrl
        if (url == null && !hasCoverOrientationPreference(game.consoleId)) {
            url = probe(libretroCandidates(system, game.title))
        }
        if (url == null) url = fallbackArt(game.title, consoleLabel)
        // An unreachable network is not proof the art does not exist; keep the retry for later.
        if (url == null && (offline || budget.offline)) {
            logInfo("catalog miss id=${game.id} sys=${game.consoleId} reason=$MISS_REASON_OFFLINE")
            return null
        }
        if (url == null && system == null) {
            probed += key
            logInfo("catalog miss id=${game.id} sys=${game.consoleId} reason=$MISS_REASON_SYS_ABSENT")
            return null
        }
        if (url == null && !probedHead) return null
        val reason = if (probedHead) MISS_REASON_HEAD_404 else MISS_REASON_WIKI_REJECT
        store(key, url, reason)
        return url
    }

    suspend fun coverForLibrary(game: LibraryGame): String? {
        game.directCover()?.let { return it }
        if (!cacheLoaded) withContext(Dispatchers.IO) { ensureCacheLoaded() }
        val (known, cached) = peekLibraryCover(game)
        if (known) return cached
        val key = libraryKey(game)
        val effectiveFile = game.coverFileName()
        if (!isIndexedSystem(game.consoleId, effectiveFile)) {
            probed += key
            logInfo("miss id=${game.id} sys=${game.consoleId} reason=$MISS_REASON_SYS_ABSENT")
            return null
        }
        // A visible offline hit must never queue behind a miss doing HEAD or wiki requests.
        val indexed = withContext(visibleIndex) { libraryIndexCovers(game) }
        if (indexed.isNotEmpty()) {
            val result = if (indexed.size == 1) Probe(indexed.first(), false) else {
                networkProbes.withPermit { resolveIndexedEditions(indexed, game.consoleId) }
            }
            result.url?.let {
                if (!result.networkError) store(key, it)
                logInfo("hit id=${game.id} sys=${game.consoleId} src=index")
                return it
            }
        }
        return networkProbes.withPermit {
            withContext(Dispatchers.IO) { probeLibraryCover(game, key, effectiveFile) }
        }
    }

    private suspend fun probeLibraryCover(game: LibraryGame, key: String, effectiveFile: String): String? {
        cachedLibraryCover(game, key)?.let { return it }
        if (key in probed || recentMiss(key)) return null
        val system = ConsoleCatalog.thumbnailSystem(game.consoleId, effectiveFile)
        val consoleLabel = ConsoleCatalog.searchLabel(game.consoleId, effectiveFile)
        val resolved = game.title
        val budget = HeadBudget()
        var offline = false
        var probedHead = false
        suspend fun probe(candidates: List<String>): String? {
            if (candidates.isNotEmpty()) probedHead = true
            val result = firstReachable(budget.take(candidates, hasCoverOrientationPreference(game.consoleId)), game.consoleId)
            budget.offline = budget.offline || result.networkError
            offline = offline || result.networkError
            return result.url
        }
        var url: String? = null
        var hitSource = ""
        val probeNames = buildList {
            addAll(coverNames(game.consoleId, libraryCoverNames(game)))
            headerFor(game)?.let { add(it) }
        }.distinct()
        // Interleave names so the first regional spelling cannot consume the entire budget.
        val alternatives = probeNames.map { libretroCandidates(system, it) }
        val ranked = buildList {
            for (rank in 0 until 24) for (urls in alternatives) urls.getOrNull(rank)?.let { add(it) }
        }
        if (ranked.isNotEmpty()) {
            url = probe(ranked)
            if (url != null) {
                hitSource = "libretro"
            }
        }
        if (url == null) {
            val catalog = gameRepository.findById(game.catalogId)
                ?: gameRepository.matchByTitle(resolved)
                    ?.takeIf { it.consoleId == game.consoleId }
            if (catalog != null) {
                url = catalogCover(catalog, budget)
                if (url != null) hitSource = "catalog"
            }
        }
        val wikiCandidates = fallbackArtCandidates(resolved, consoleLabel)
        if (url == null) {
            url = fallbackArt(resolved, consoleLabel)
            if (url != null) hitSource = "wiki"
        }
        if (url != null) {
            if (!offline || !hasCoverOrientationPreference(game.consoleId)) store(key, url)
            logInfo("hit id=${game.id} sys=${game.consoleId} src=$hitSource")
            return url
        }
        // Transient offline errors and systems absent from the bundled index must not lock out
        // the game in the 30-day negative miss cache.
        if (offline || budget.offline) {
            logInfo("miss id=${game.id} sys=${game.consoleId} reason=$MISS_REASON_OFFLINE")
            return null
        }
        if (system == null) {
            probed += key
            logInfo("miss id=${game.id} sys=${game.consoleId} reason=$MISS_REASON_SYS_ABSENT")
            return null
        }
        val missReason = when {
            probedHead -> MISS_REASON_HEAD_404
            wikiCandidates.isNotEmpty() -> MISS_REASON_WIKI_REJECT
            else -> MISS_REASON_INDEX_ABSENT
        }
        store(key, null, missReason)
        logInfo("miss id=${game.id} sys=${game.consoleId} reason=$missReason")
        return null
    }

    /** Drops every remembered result for one library game (and any catalog key) so the next lookup probes again. */
    suspend fun forgetLibraryCover(gameId: String, catalogId: String? = null) {
        headerCache.remove(gameId)
        withContext(Dispatchers.IO) { ensureCacheLoaded() }
        val keys = buildList {
            add("l:$gameId")
            add("l2:$gameId")
            add("l3:$gameId")
            add("c:$gameId")
            add("c2:$gameId")
            catalogId?.takeIf { it.isNotBlank() }?.let {
                add("c:$it")
                add("c2:$it")
            }
        }
        var hadCover = false
        var hadMiss = false
        for (k in keys) {
            probed.remove(k)
            if (cache.remove(k) != null) hadCover = true
            if (misses.remove(k) != null) hadMiss = true
        }
        if (hadCover) persist()
        if (hadMiss) persistMisses()
    }

    /** Instant cache/miss-log lookup without network I/O: (known, urlOrNull). */
    fun peekLibraryCover(game: LibraryGame): Pair<Boolean, String?> {
        game.directCover()?.let { return true to it }
        val key = libraryKey(game)
        cachedLibraryCover(game, key)?.let { return true to it }
        if (key in probed || recentMiss(key)) return true to null
        return false to null
    }

    private fun libraryKey(game: LibraryGame): String = when {
        hasCoverOrientationPreference(game.consoleId) -> "l3:${game.id}"
        game.filePath.startsWith("content://") && game.consoleId in setOf("ps1", "psp") -> "l2:${game.id}"
        else -> "l:${game.id}"
    }

    private fun catalogKey(game: CatalogGame): String =
        if (hasCoverOrientationPreference(game.consoleId)) "c2:${game.id}" else "c:${game.id}"

    private fun cachedLibraryCover(game: LibraryGame, key: String): String? =
        coverOf(key) ?: if (hasCoverOrientationPreference(game.consoleId)) null else coverOf("l:${game.id}")

    /** Every thumbnail URL worth probing for one ROM name, best guess first. */
    fun libretroCandidates(system: String?, name: String): List<String> {
        if (system == null) return emptyList()
        val names = thumbnailNames(name)
        val urls = mutableListOf<String>()
        names.forEachIndexed { index, candidate ->
            val galleries = when {
                index < 2 -> GALLERIES
                else -> GALLERIES.take(1)
            }
            galleries.forEach { urls += thumbnailUrl(system, it, candidate) }
        }
        // Scene dumps drop the region tag the repository keys on, so probe the plain title with
        // each common region attached. No-Intro GB/GBC names also carry SGB/back-compat suffixes.
        names.lastOrNull()?.takeIf { !it.contains('(') }?.let { bare ->
            val suffixes = if (system in GB_SYSTEMS) GAME_BOY_SUFFIXES else LANGUAGE_SUFFIXES
            REGION_TAGS.forEach { tag ->
                suffixes.forEach { suffix ->
                    urls += thumbnailUrl(system, "Named_Boxarts", "$bare ($tag)$suffix")
                }
            }
        }
        return urls
    }

    private fun thumbnailUrl(system: String, gallery: String, name: String): String {
        val encoded = encodePathSegment("$name.png")
        return "https://raw.githubusercontent.com/libretro-thumbnails/$system/master/$gallery/$encoded"
    }

    /** Percent-encodes only characters invalid in a URL path segment; preserves (),',!,~ etc. */
    private fun encodePathSegment(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when {
                ch.isLetterOrDigit() || ch in "-._~!$&'()*+,;=@" -> append(ch)
                ch == ' ' -> append("%20")
                else -> {
                    val bytes = ch.toString().toByteArray(Charsets.UTF_8)
                    for (b in bytes) append("%%%02X".format(b))
                }
            }
        }
    }

    /**
     * A ROM file name is a No-Intro name plus scene decoration. Each step removes a little more of
     * that decoration, so the exact dump name still wins while `1421 - Game (E)(Rising Sun)` finds
     * the `Game (Europe)` artwork.
     */
    private fun thumbnailNames(raw: String): List<String> {
        val base = raw.trim()
        if (base.isEmpty()) return emptyList()
        val noSceneNumber = base.replace(Regex("^\\d{2,4}\\s+-\\s+"), "")
        val noMarker = noSceneNumber.replace(HASH_SUFFIX, "")
        val noTags = noMarker.replace(BRACKET_TAGS, "")
        val cleaned = noTags.replace(WHITESPACE, " ").trim()
        val expanded = expandRegions(cleaned)
        val regionsOnly = keepKnownParentheticals(expanded)
        val bare = expanded.replace(PAREN_TAGS, "").replace(WHITESPACE, " ").trim()
        val spacedBare = splitMergedTitle(bare)
        val romanSwapped = swapRomanArabicTitle(spacedBare)
        val names = buildList {
            addAll(listOf(base, cleaned, expanded, regionsOnly, bare, spacedBare, romanSwapped))
            // Some PSP releases spell numeric subtitles with no preceding dash (e.g. 5-1-0).
            addAll(toList().map { it.replace(Regex(" - (?=\\d-\\d-\\d(?:\\b|$))"), " ") })
            // Scene renaming spells out the ampersand No-Intro names keep.
            addAll(listOf(regionsOnly, bare, spacedBare).map { it.replace(Regex("\\s+and\\s+", RegexOption.IGNORE_CASE), " & ") })
            // The thumbnail repository swaps the ampersand for an underscore in file names.
            addAll(toList().map { it.replace(" & ", " _ ") })
        }
        return names.filter { it.isNotBlank() }.distinct()
    }

    private fun expandRegions(name: String): String =
        REGION_CODES.entries.fold(name) { acc, (code, full) ->
            acc.replace(Regex("\\($code\\)"), "($full)")
        }

    /** Drops release-group and other non-region parentheticals that No-Intro names never carry. */
    private fun keepKnownParentheticals(name: String): String {
        val kept = Regex("\\([^)]*\\)").replace(name) { match ->
            val inner = match.value.removeSurrounding("(", ")")
            val tokens = inner.split(',', '/', '+', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            if (tokens.isNotEmpty() && tokens.all { it in REGION_TOKENS }) match.value else ""
        }
        return kept.replace(WHITESPACE, " ").trim()
    }

    private fun coverOf(key: String): String? = cache[key]

    private fun recentMiss(key: String): Boolean {
        val miss = misses[key] ?: return false
        if (System.currentTimeMillis() - miss.at < MISS_TTL_MS) return true
        misses.remove(key)
        return false
    }

    private suspend fun store(key: String, url: String?, missReason: String = MISS_REASON_HEAD_404) {
        probed += key
        if (url != null) {
            cache[key] = url
            if (misses.remove(key) != null) persistMisses()
            persist()
        } else {
            misses[key] = CoverMiss(System.currentTimeMillis(), missReason)
            persistMisses()
        }
    }

    private fun logInfo(message: String) {
        runCatching { Log.i(LOG_TAG, message) }
    }

    /**
     * The last resort for dumps no thumbnail repository names. Single-word titles are only queried
     * when length >= 4 and qualified with the console name or "(video game)" so "Dino" never pulls
     * a dinosaur page, the page title has to read back as the same game, and only English
     * Wikipedia's own fair-use media counts.
     */
    private suspend fun fallbackArt(title: String, consoleLabel: String? = null): String? {
        val wanted = GameRepository.normalize(title)
        val candidates = fallbackArtCandidates(title, consoleLabel)
        if (candidates.isEmpty()) return null
        for (candidate in candidates) {
            val summary = wikiApi.summary("en", candidate) ?: continue
            val heading = summary.title?.let { GameRepository.normalize(it) } ?: continue
            if (heading != wanted && !heading.startsWith("$wanted ") && !wanted.startsWith("$heading ")) {
                continue
            }
            summary.imageUrl?.takeIf { "/wikipedia/en/" in it }?.let { return it }
        }
        return null
    }

    private class Probe(val url: String?, val networkError: Boolean, val preferred: Boolean = false)

    private suspend fun resolveIndexedEditions(urls: List<String>, consoleId: String): Probe {
        if (urls.size == 1) return Probe(urls.first(), false)
        val boxarts = urls.filter { "/Named_Boxarts/" in it }
        val result = rankBoxarts(boxarts, consoleId)
        return when {
            result.url != null -> result
            result.networkError -> Probe(urls.first(), true)
            else -> Probe(urls.firstOrNull { "/Named_Titles/" in it }, false)
        }
    }

    private suspend fun rankBoxarts(urls: List<String>, consoleId: String): Probe = coroutineScope {
        var fallback: String? = null
        var networkError = false
        for (chunk in urls.chunked(if (constrained) 2 else 6)) {
            val results = chunk.map { url -> async(Dispatchers.IO) { probeBoxart(url, consoleId) } }.awaitAll()
            results.firstOrNull { it.preferred }?.let { return@coroutineScope it }
            if (fallback == null) fallback = results.firstNotNullOfOrNull { it.url }
            networkError = networkError || results.any { it.networkError }
            if (results.all { it.networkError }) break
        }
        Probe(fallback, networkError)
    }

    // Libretro boxart is PNG. A range request reads the dimensions without downloading or decoding it.
    private fun probeBoxart(url: String, consoleId: String): Probe {
        if (!url.startsWith("https://") || !url.endsWith(".png")) return Probe(null, false)
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 1500
            connection.readTimeout = 2000
            connection.setRequestProperty("Range", "bytes=0-23")
            try {
                when (connection.responseCode) {
                    200, 206 -> DataInputStream(connection.inputStream).use { header ->
                        if (header.readInt() != 0x89504E47.toInt() || header.readInt() != 0x0D0A1A0A ||
                            header.readInt() != 13 || header.readInt() != 0x49484452
                        ) return Probe(null, false)
                        val width = header.readInt()
                        val height = header.readInt()
                        if (width <= 0 || height <= 0) Probe(null, false)
                        else Probe(url, false, preferredCoverDimensions(consoleId, width, height))
                    }
                    404, 410 -> Probe(null, false)
                    else -> Probe(null, true)
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            Probe(null, true)
        }
    }

    private suspend fun firstReachable(urls: List<String>, consoleId: String): Probe = coroutineScope {
        var networkError = false
        val candidates = if (hasCoverOrientationPreference(consoleId)) {
            val boxarts = rankBoxarts(urls.filter { "/Named_Boxarts/" in it }, consoleId)
            if (boxarts.url != null) return@coroutineScope boxarts
            networkError = boxarts.networkError
            urls.filterNot { "/Named_Boxarts/" in it }
        } else urls
        for (chunk in candidates.chunked(if (constrained) 2 else 6)) {
            val results = chunk.map { url ->
                async(Dispatchers.IO) {
                    if (!url.startsWith("https://", ignoreCase = true)) return@async Probe(null, false)
                    val code = runCatching {
                        val connection = URL(url).openConnection() as HttpURLConnection
                        connection.requestMethod = "HEAD"
                        connection.connectTimeout = 1500
                        connection.readTimeout = 2000
                        connection.instanceFollowRedirects = true
                        try { connection.responseCode } finally { connection.disconnect() }
                    }.getOrNull()
                    Probe(if (code == 200) url else null, code == null || (code != 200 && code != 404 && code != 410))
                }
            }.awaitAll()
            networkError = networkError || results.any { it.networkError }
            results.firstNotNullOfOrNull { it.url }?.let { return@coroutineScope Probe(it, networkError) }
            if (networkError) break
        }
        Probe(null, networkError)
    }

    private suspend fun persist() = withContext(Dispatchers.IO) {
        runCatching {
            AtomicFiles.write(cacheFile) { it.write(json.encodeToString(cache.toMap()).toByteArray()) }
        }
    }

    private suspend fun persistMisses() = withContext(Dispatchers.IO) {
        runCatching {
            AtomicFiles.write(missesFile) {
                it.write(json.encodeToString(misses.toMap()).toByteArray())
            }
        }
    }

    companion object {
        private fun hasCoverOrientationPreference(consoleId: String): Boolean = consoleId == "snes" || consoleId == "nes"

        internal fun preferredCoverDimensions(consoleId: String, width: Int, height: Int): Boolean =
            when (consoleId) {
                "snes" -> width > height
                "nes" -> height >= width
                else -> false
            }

        private const val LOG_TAG = "CoverRepo"
        internal const val MISS_REASON_INDEX_ABSENT = "index-absent"
        internal const val MISS_REASON_SYS_ABSENT = "sys-absent"
        internal const val MISS_REASON_HEAD_404 = "head404"
        internal const val MISS_REASON_OFFLINE = "offline"
        internal const val MISS_REASON_WIKI_REJECT = "wiki-reject"
        private val MISS_JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        internal fun parseMissesJson(
            raw: String,
            now: Long = System.currentTimeMillis()
        ): Map<String, CoverMiss> {
            val root = runCatching { MISS_JSON.parseToJsonElement(raw).jsonObject }.getOrNull()
                ?: return emptyMap()
            val out = LinkedHashMap<String, CoverMiss>(root.size)
            for ((key, value) in root) {
                val miss = when (value) {
                    is JsonPrimitive -> value.longOrNull?.let { CoverMiss(it, MISS_REASON_HEAD_404) }
                    is JsonObject -> runCatching { MISS_JSON.decodeFromJsonElement<CoverMiss>(value) }.getOrNull()
                    else -> null
                } ?: continue
                if (now - miss.at in 0 until MISS_TTL_MS) {
                    out[key] = miss
                }
            }
            return out
        }

        internal fun fallbackArtCandidates(title: String, consoleLabel: String?): List<String> {
            val wanted = GameRepository.normalize(title)
            if (wanted.isEmpty()) return emptyList()
            if (!wanted.contains(' ')) {
                if (wanted.length < 4 || consoleLabel.isNullOrBlank()) return emptyList()
                return listOf("$title ($consoleLabel)", "$title (video game)")
            }
            return buildList {
                add(title)
                add("$title (video game)")
                if (!consoleLabel.isNullOrBlank()) add("$title ($consoleLabel)")
            }
        }

        private val SEQUEL_START = GameRepository.SEQUEL_START
        private val SEGMENT_TAGS = Regex("\\([^)]*\\)|\\[[^]]*]")
        private val SCENE_NUMBER = Regex("^\\d{2,4}\\s*[-.]\\s+")
        private val HASH_SUFFIX = Regex("\\s*#.*$")
        private val BRACKET_TAGS = Regex("\\s*\\[[^\\]]*]")
        private val PAREN_TAGS = Regex("\\s*\\([^)]*\\)")
        private val WHITESPACE = Regex("\\s+")
        private val CAMEL_BOUNDARY = Regex("([a-z])([A-Z])")
        private val ACRONYM_BOUNDARY = Regex("([A-Z]+)([A-Z][a-z])")
        private val LETTER_DIGIT = Regex("([A-Za-z])(\\d)")
        private val DIGIT_LETTER = Regex("(\\d)([A-Za-z])")
        private val TOKEN_BREAK = Regex("[^\\p{L}\\p{N}]+")
        private val SEGMENT_SEPARATOR = Regex(" _ | - |\\s*: ")
        internal fun indexSegments(stem: String): List<String> {
            val parts = stem.replace(SEGMENT_TAGS, "").split(SEGMENT_SEPARATOR)
            if (parts.size < 2) return emptyList()
            return parts.mapIndexedNotNull { i, part ->
                val clean = stripDecorations(part)
                clean.takeIf { compactKey(it).length >= 3 &&
                    !SEQUEL_START.containsMatchIn(parts.getOrNull(i + 1).orEmpty().trim().lowercase(Locale.ROOT)) }
            }
        }

        internal fun guardedPrefix(query: String, candidate: String, stem: String): Boolean {
            if (query.length < 8 || !candidate.startsWith(query) ||
                trailingDigits(query) != trailingDigits(candidate)) return false
            val suffix = candidate.substring(query.length)
            if (suffix.firstOrNull()?.isDigit() == true || SEQUEL_START.containsMatchIn(suffix)) return false
            // Compact keys erase the boundary after a Roman numeral, e.g. "X - Mission".
            if (suffix.startsWith("x") || suffix.startsWith("i") || suffix.startsWith("v")) {
                val forms = listOf(stripDecorations(stem)) + indexSegments(stem)
                for (form in forms) {
                    val words = normalizeRomanTokens(form)
                    if (compactKey(words) != candidate) continue
                    var letters = 0
                    for ((i, ch) in words.withIndex()) {
                        if (letters == query.length && SEQUEL_START.containsMatchIn(words.substring(i).trimStart())) return false
                        if (ch in 'a'..'z' || ch in '0'..'9') letters++
                    }
                }
            }
            return true
        }

        internal fun tokenSetKey(title: String): String? {
            val tokens = normalizeRomanTokens(title).split(' ').filter { it.isNotEmpty() }
            if (tokens.size < 2) return null
            // Keep all sequel tokens and the trailing-number bucket when reordering.
            return trailingDigits(compactKey(tokens.joinToString(""))) + "|" + tokens.sorted().joinToString(" ")
        }

        private fun coverNames(consoleId: String, names: List<String>): List<String> {
            if (consoleId != "neogeo") return names
            return buildList {
                for (name in names) neoGeoAlias(name)?.let { add(it) }
                addAll(names)
                names.forEach { add(NeoGeoZipConverter.displayTitle("$it.zip")) }
            }.distinct()
        }

        internal fun neoGeoAlias(name: String): String? = NEO_ALIASES[compactKey(stripDecorations(name))]

        private val NEO_ALIASES = buildMap {
            fun aliases(title: String, vararg stems: String) = stems.forEach { put(it, title) }
            aliases("The King of Fighters 10th Anniversary", "kof10th")
            aliases("The King of Fighters 10th Anniversary Extra Plus", "kof10thextraplus", "kf10thep")
            aliases("The King of Fighters 10th Anniversary 2005 Unique", "kof10thunique", "kf2k5uni")
            aliases("The King of Fighters '96", "kof96bootleg")
            aliases("The King of Fighters '97 Plus", "kof97pluss2", "kof97plus", "kof97pls")
            aliases("The King of Fighters '98 - The Slugfest", "kof98um")
            aliases("The King of Fighters 2001", "kof2001plus", "kof2001pluss2")
            aliases("The King of Fighters 2002 Plus", "kof2002plus", "kof2002pluss3", "kf2k2pls")
            aliases("The King of Fighters 2002 Magic Plus", "kof2002magic", "kof2002magicplus", "kf2k2mp")
            aliases("The King of Fighters 2002 Magic Plus II", "kof2002magicplus2", "kf2k2mp2")
            aliases("The King of Fighters 2004 Plus", "kof2004hero")
            aliases("The King of Fighters 2004 Ultra Plus", "kof2004ultraplus")
            aliases("The King of Fighters Special Edition 2004", "kofspecial2004", "kofspecial2004plus")
            aliases("SNK vs. Capcom - SVC Chaos Super Plus", "snkvscapcomsuperplus", "svcsplus")
            aliases("SNK vs. Capcom - SVC Chaos Plus", "svcplus", "svcplusa", "snkvscapcomplus", "snkvscapcompluss2")
            aliases("Crouching Tiger Hidden Dragon 2003", "cthd2003", "cthd2003s2")
            aliases("Metal Slug 4 Plus", "mslug4plus", "ms4plus")
            aliases("Metal Slug 5 Plus", "mslug5plus", "ms5plus")
            aliases("Metal Slug 2", "mslug2t")
            aliases("Garou - Mark of the Wolves", "garoubl")
            aliases("Matrimelee", "matrimbl")
        }

        private val INDEX_REPOS = mapOf(
            "nes" to "Nintendo_-_Nintendo_Entertainment_System",
            "snes" to "Nintendo_-_Super_Nintendo_Entertainment_System",
            "n64" to "Nintendo_-_Nintendo_64",
            "gb" to "Nintendo_-_Game_Boy",
            "gbc" to "Nintendo_-_Game_Boy_Color",
            "gba" to "Nintendo_-_Game_Boy_Advance",
            "genesis" to "Sega_-_Mega_Drive_-_Genesis",
            "sms" to "Sega_-_Master_System_-_Mark_III",
            "gg" to "Sega_-_Game_Gear",
            "ps1" to "Sony_-_PlayStation",
            "psp" to "Sony_-_PlayStation_Portable",
            "neogeo" to "SNK_-_Neo_Geo"
        )

        internal fun stripDecorations(raw: String): String = raw
            .replace(SCENE_NUMBER, "")
            .replace(HASH_SUFFIX, "")
            .replace(BRACKET_TAGS, "")
            .replace(PAREN_TAGS, "")
            .replace('_', ' ')
            .replace(WHITESPACE, " ")
            .trim()

        internal fun stripSubtitle(raw: String): String {
            val noParen = raw.replace(PAREN_TAGS, "").replace(BRACKET_TAGS, "")
            val dash = noParen.indexOf(" - ")
            val colon = noParen.indexOf(": ")
            val slash = noParen.indexOf(" _ ")
            val cut = listOf(dash, colon, slash).filter { it > 2 }.minOrNull()
            return if (cut != null) noParen.substring(0, cut).trim() else noParen.trim()
        }

        internal fun compactKey(text: String): String = buildString(text.length) {
            for (ch in text.lowercase(Locale.ROOT)) {
                if (ch in 'a'..'z' || ch in '0'..'9') append(ch)
            }
        }

        internal fun splitMergedTitle(text: String): String = text
            .replace(CAMEL_BOUNDARY, "$1 $2")
            .replace(ACRONYM_BOUNDARY, "$1 $2")
            .replace(LETTER_DIGIT, "$1 $2")
            .replace(DIGIT_LETTER, "$1 $2")
            .replace(WHITESPACE, " ")
            .trim()

        private val ROMAN_WORD_TO_ARABIC = mapOf(
            "ii" to "2", "iii" to "3", "iv" to "4", "v" to "5",
            "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9"
        )
        private val ARABIC_WORD_TO_ROMAN = mapOf(
            "2" to "II", "3" to "III", "4" to "IV", "5" to "V",
            "6" to "VI", "7" to "VII", "8" to "VIII", "9" to "IX"
        )
        private val GLUED_SUFFIX_REGEX = Regex(
            "(?:\\s+|(?<=[a-z0-9]))(USA|EUR|JPN|PAL|NTSC|Rev\\s*[A-Z0-9]|v\\d+(?:\\.\\d+)?)$"
        )

        /** Converts standalone Roman numeral words (II..IX) into Arabic digits so "Adventure Island II" == "Adventure Island 2". */
        internal fun normalizeRomanTokens(text: String): String {
            val spaced = splitMergedTitle(text)
            val tokens = spaced.split(TOKEN_BREAK).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return ""
            return tokens.mapIndexed { idx, tok ->
                val lower = tok.lowercase(Locale.ROOT)
                // Only convert Roman numerals after the first word (e.g. "Adventure Island II", never leading "V").
                if (idx > 0) ROMAN_WORD_TO_ARABIC[lower] ?: lower else lower
            }.joinToString(" ")
        }

        internal fun canonicalRomanKey(text: String): String = compactKey(normalizeRomanTokens(text))

        internal fun trailingDigits(compactKey: String): String {
            var i = compactKey.length - 1
            while (i >= 0 && compactKey[i].isDigit()) i--
            return compactKey.substring(i + 1)
        }

        private fun swapRomanArabicTitle(text: String): String {
            val tokens = text.split(' ').filter { it.isNotBlank() }
            if (tokens.size < 2) return text
            var changed = false
            val mapped = tokens.mapIndexed { idx, tok ->
                if (idx == 0) return@mapIndexed tok
                val lower = tok.lowercase(Locale.ROOT)
                val toArabic = ROMAN_WORD_TO_ARABIC[lower]
                val toRoman = ARABIC_WORD_TO_ROMAN[lower]
                when {
                    toArabic != null -> { changed = true; toArabic }
                    toRoman != null -> { changed = true; toRoman }
                    else -> tok
                }
            }
            return if (changed) mapped.joinToString(" ") else text
        }

        internal fun cleanIndexDisplayTitle(stem: String): String {
            val stripped = stripDecorations(stem)
                .replace(" _ ", " & ")
                .trim()
            return if (stripped.endsWith(", The", ignoreCase = true) && stripped.length > 6) {
                "The " + stripped.dropLast(5).trim()
            } else {
                stripped
            }
        }

        internal fun fuzzyMaxDistance(length: Int): Int = when {
            length < 6 -> 0
            length <= 8 -> 1
            length <= 17 -> 2
            else -> 3
        }

        internal fun fuzzyAcceptable(a: String, b: String, dist: Int): Boolean {
            val maxLen = maxOf(a.length, b.length)
            if (maxLen < 6) return false
            if (maxLen <= 8) {
                // Short names must match on their opening letter (or swap of first two letters).
                val startsClose = a[0] == b[0] || (a.length >= 2 && b.length >= 2 && a[0] == b[1] && a[1] == b[0])
                return dist <= 1 && startsClose
            }
            return dist * 100 <= maxLen * 18
        }

        /** Optimal String Alignment (Damerau-Levenshtein) bounded by [maxDist] for fast early exit. */
        internal fun damerauLevenshteinBounded(a: String, b: String, maxDist: Int): Int {
            val n = a.length
            val m = b.length
            if (kotlin.math.abs(n - m) > maxDist) return maxDist + 1
            if (a == b) return 0
            var prevPrev = IntArray(m + 1)
            var prev = IntArray(m + 1) { it }
            var curr = IntArray(m + 1)
            for (i in 1..n) {
                curr[0] = i
                var rowMin = i
                val ai = a[i - 1]
                for (j in 1..m) {
                    val cost = if (ai == b[j - 1]) 0 else 1
                    var best = minOf(
                        prev[j] + 1,       // deletion
                        curr[j - 1] + 1,   // insertion
                        prev[j - 1] + cost // substitution
                    )
                    if (i > 1 && j > 1 && ai == b[j - 2] && a[i - 2] == b[j - 1]) {
                        best = minOf(best, prevPrev[j - 2] + 1) // adjacent transposition
                    }
                    curr[j] = best
                    if (best < rowMin) rowMin = best
                }
                if (rowMin > maxDist) return maxDist + 1
                val tmp = prevPrev
                prevPrev = prev
                prev = curr
                curr = tmp
            }
            return prev[m]
        }

        internal fun indexLookupVariants(raw: String): List<String> {
            val clean = stripDecorations(raw)
            if (clean.isEmpty()) return emptyList()
            val noGlued = clean.replace(GLUED_SUFFIX_REGEX, "").trim().ifEmpty { clean }
            val spaced = splitMergedTitle(noGlued)
            val romanNorm = normalizeRomanTokens(noGlued)
            val seeds = linkedSetOf(
                clean, noGlued, spaced, romanNorm,
                stripSubtitle(clean), stripSubtitle(noGlued), stripSubtitle(spaced),
                normalizeRomanTokens(stripSubtitle(noGlued))
            )
            val out = LinkedHashSet<String>()
            fun emitKey(base: String) {
                if (base.isEmpty()) return
                out += base
                // "The King of Fighters" <-> "King of Fighters"
                if (base.startsWith("the") && base.length > 5) out += base.removePrefix("the")
                else out += "the$base"
                // Trailing "1" on first entries: "artoffighting1" -> "artoffighting", "metalslug1" -> "metalslug"
                if (base.endsWith("1") && base.length > 4 && !base[base.length - 2].isDigit()) {
                    val noOne = base.dropLast(1)
                    out += noOne
                    if (!noOne.startsWith("the")) out += "the$noOne"
                }
                // Arabic <-> Roman numeral swaps at the end ("samuraishodown2" <-> "samuraishodownii")
                val romanSwaps = listOf(
                    "2" to "ii", "3" to "iii", "4" to "iv", "5" to "v", "6" to "vi", "7" to "vii", "8" to "viii",
                    "ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6", "vii" to "7", "viii" to "8"
                )
                for ((from, to) in romanSwaps) {
                    if (base.endsWith(from) && base.length > from.length + 2) {
                        val swapped = base.dropLast(from.length) + to
                        out += swapped
                        if (swapped.startsWith("the") && swapped.length > 5) out += swapped.removePrefix("the")
                        else out += "the$swapped"
                    }
                }
            }
            for (s in seeds) {
                emitKey(compactKey(s))
                // "&" vs "and" equivalence ("Tom & Jerry" -> "tomjerry" vs "Tom and Jerry" -> "tomandjerry")
                if (Regex("\\band\\b", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
                    emitKey(compactKey(s.replace(Regex("\\s+and\\s+", RegexOption.IGNORE_CASE), " ")))
                }
                if (s.contains('&')) {
                    emitKey(compactKey(s.replace("&", " and ")))
                }
                // Trailing ", The" in No-Intro names ("Legend of Zelda, The")
                if (s.endsWith(", The", ignoreCase = true)) {
                    emitKey("the" + compactKey(s.dropLast(5)))
                } else if (s.startsWith("The ", ignoreCase = true)) {
                    emitKey(compactKey(s.drop(4)) + "the")
                }
            }
            return out.toList()
        }

        private const val MISS_TTL_MS = 30L * 24 * 60 * 60 * 1000
        private val GALLERIES = listOf("Named_Boxarts", "Named_Titles", "Named_Snaps")
        private val REGION_TAGS = listOf(
            "USA", "Europe", "World", "Japan",
            "USA, Europe", "Japan, USA", "USA, Europe, Australia"
        )
        private val GB_SYSTEMS = setOf("Nintendo_-_Game_Boy", "Nintendo_-_Game_Boy_Color")
        private val GAME_BOY_SUFFIXES = listOf(
            "", " (SGB Enhanced)", " (GB Compatible)", " (SGB Enhanced) (GB Compatible)"
        )
        private val LANGUAGE_SUFFIXES = listOf(
            "", " (En,Fr,De,Es,It)", " (En,Fr,De)", " (En,Fr,De,Es)"
        )

        private val REGION_CODES = mapOf(
            "U" to "USA",
            "E" to "Europe",
            "J" to "Japan",
            "W" to "World",
            "K" to "Korea",
            "F" to "France",
            "G" to "Germany",
            "I" to "Italy",
            "S" to "Spain",
            "N" to "Netherlands",
            "P" to "Brazil",
            "B" to "Scandinavia",
            "H" to "Portugal",
            "L" to "Latin",
            "A" to "Australia",
            "C" to "China",
            "R" to "Russia",
            "As" to "Asia"
        )

        private val REGION_TOKENS = setOf(
            "usa", "us", "u", "e", "j", "w", "k", "f", "g", "i", "s", "n", "p", "b", "h", "l",
            "a", "c", "r", "as", "ue", "ju", "uj", "je", "we", "eu",
            "europe", "japan", "world", "australia", "brazil", "canada",
            "france", "germany", "spain", "italy", "netherlands", "scandinavia", "portugal",
            "korea", "china", "russia", "asia", "united", "kingdom", "england", "taiwan",
            "en", "fr", "de", "es", "it", "nl", "sv", "da", "no", "fi", "ja", "pt", "ru", "pl",
            "tr", "zh", "ko", "hu", "cs", "he", "el", "th", "id", "ro", "uk"
        )
    }
}

/**
 * libretro-thumbnails keep in-game captures next to the box art under the same file name, so a
 * screenshot is the cover URL with its gallery swapped to Named_Snaps. Local/custom covers return
 * null because they have no remote snapshot to derive.
 */
fun snapUrlFor(coverUrl: String?): String? {
    if (coverUrl.isNullOrBlank() || !coverUrl.contains("libretro-thumbnails")) return null
    return when {
        "/Named_Boxarts/" in coverUrl -> coverUrl.replace("/Named_Boxarts/", "/Named_Snaps/")
        "/Named_Titles/" in coverUrl -> coverUrl.replace("/Named_Titles/", "/Named_Snaps/")
        "/Named_Snaps/" in coverUrl -> coverUrl
        else -> null
    }
}
