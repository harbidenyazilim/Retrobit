package com.retrobit.app.data.external

import android.content.Context
import android.net.Uri
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.CoreManager
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.NeoGeoFirmware
import com.retrobit.app.data.RomCacheLimitException
import com.retrobit.app.data.RomImporter
import com.retrobit.app.data.RomPlaybackCache
import com.retrobit.app.data.SettingsRepository
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.ConnectException
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.LongSupplier
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody

enum class CloudLoadStage { BIOS, GAME }

data class CloudLoadProgress(
    val stage: CloudLoadStage,
    val filename: String,
    val downloadedBytes: Long,
    val totalBytes: Long?,
    val biosSaved: Boolean = false
)

class CloudOfflineException(cause: IOException) : IOException("Cloud service could not be reached", cause)

internal fun Throwable.isCloudOffline(): Boolean = generateSequence(this) { it.cause }.any {
    it is CloudOfflineException || it is UnknownHostException || it is ConnectException ||
        it is NoRouteToHostException || it is SocketTimeoutException
}

internal object CloudRoms {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(payload: CloudRomPayload) = LibraryGame.CLOUD_ROM_PREFIX + json.encodeToString(payload)

    fun decode(value: String?): CloudRomPayload? {
        if (value == null || !value.startsWith(LibraryGame.CLOUD_ROM_PREFIX)) return null
        return runCatching { json.decodeFromString<CloudRomPayload>(value.removePrefix(LibraryGame.CLOUD_ROM_PREFIX)) }
            .getOrNull()
    }

    fun needsBios(console: String, manager: CoreManager): Boolean = when (console) {
        "neogeo" -> NeoGeoFirmware.read(manager.systemDirectory).ready.isEmpty()
        "ps1" -> !manager.hasPs1Bios()
        else -> false
    }

    fun candidates(console: String, entries: List<RbPackItem>): List<RbPackItem> =
        entries.filter {
            it.type == "bios" && it.console == console && when (console) {
                "neogeo" -> it.filename.lowercase() in setOf("neogeo.zip", "aes.zip")
                "ps1" -> it.filename.endsWith(".bin", true)
                else -> false
            }
        }.sortedBy { if (it.filename.equals("neogeo.zip", true)) 0 else 1 }

    // A converted .neo and an unpacked disc have different sizes from the wire format.
    // Record both the validated request fingerprint and sizes of all published files.
    private fun manifest(item: RbPackItem, folder: File): String = buildString {
        val downloadItem = item.copy(genre = null, year = null, region = null)
        append(java.security.MessageDigest.getInstance("SHA-256").digest(json.encodeToString(downloadItem).toByteArray())
            .joinToString("") { "%02x".format(it) })
        folder.walkTopDown().filter { it.isFile && it != File(folder, ".manifest") && it != File(folder, ".ready") }
            .sortedBy { it.path }.forEach {
                append('\n').append(it.length()).append(' ').append(it.relativeTo(folder).path)
            }
    }

    fun publish(cache: RomPlaybackCache, item: RbPackItem, folder: File, main: File) {
        check(main.isFile && main.length() > 0)
        val metadata = manifest(item, folder)
        val path = main.canonicalFile.relativeTo(folder.canonicalFile).path
        cache.reserve(folder, metadata.toByteArray().size.toLong() + path.toByteArray().size)
        File(folder, ".manifest").writeText(metadata)
        File(folder, ".ready").writeText(path)
    }

    fun cached(cache: RomPlaybackCache, folder: File, item: RbPackItem, touch: Boolean = true): File? {
        val marker = File(folder, ".manifest")
        if (!marker.isFile || marker.readText() != manifest(item, folder)) return null
        // The manifest already covers both catalog identity and actual on-disk sizes.
        return if (touch) cache.hit(folder) else cache.readyFile(folder)
    }
}

class ExternalDownloadImporter(
    private val context: Context,
    private val romImporter: RomImporter,
    private val coreManager: CoreManager,
    httpClient: OkHttpClient
) {
    private val importLock = Mutex()
    private val http = ExternalImportHttp(httpClient, DeviceClass.isConstrained(context))

    fun encodeCloudPayload(payload: CloudRomPayload): String = CloudRoms.encode(payload)
    fun decodeCloudPayload(pendingEntry: String?): CloudRomPayload? = CloudRoms.decode(pendingEntry)
    fun clearCloudRomCache(): Long = romImporter.playbackCache.clear(cloudOnly = true)

    fun isCloudRomCached(game: LibraryGame): Boolean {
        if (!game.isCloudRom) return false
        val payload = decodeCloudPayload(game.pendingEntry) ?: return false
        return try {
            // Normalize the fingerprint just as loadCloudRom does. The probe performs no requests.
            val item = ExternalImportValidator(allowLocalNetwork = true).validateItem(payload.item, "rom")
            val cachedFolder = romImporter.playbackCache.directory(game.id, remote = true)
            item.console == game.consoleId &&
                CloudRoms.cached(romImporter.playbackCache, cachedFolder, item, touch = false) != null
        } catch (_: Exception) {
            false
        }
    }

    suspend fun prepareCloudRom(
        game: LibraryGame, allowLocalNetwork: Boolean,
        cacheOnly: Boolean = false,
        onCacheHit: () -> Unit = {},
        onProgress: (CloudLoadProgress) -> Unit = {}
    ): File = loadCloudRom(game, allowLocalNetwork, false, onProgress, cacheOnly, onCacheHit)

    suspend fun persistCloudRomToLibrary(
        game: LibraryGame,
        onProgress: (CloudLoadProgress) -> Unit = {}
    ): File = persistCloudRomToLibrary(
        game, SettingsRepository(context).settings.first().allowExternalLocalNetwork, onProgress
    )

    suspend fun persistCloudRomToLibrary(
        game: LibraryGame, allowLocalNetwork: Boolean,
        onProgress: (CloudLoadProgress) -> Unit = {}
    ): File = loadCloudRom(game, allowLocalNetwork, permanent = true, onProgress)

    private suspend fun loadCloudRom(
        game: LibraryGame, allowLocalNetwork: Boolean, permanent: Boolean,
        onProgress: (CloudLoadProgress) -> Unit,
        cacheOnly: Boolean = false,
        onCacheHit: () -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val payload = requireNotNull(decodeCloudPayload(game.pendingEntry))
        val validator = ExternalImportValidator(allowLocalNetwork)
        val item = validator.validateItem(payload.item, "rom")
        require(item.console == game.consoleId)
        validator.validateFilename(item.filename, item.console)
        payload.catalogUrl?.let(validator::validateUrl)
        require(payload.bios.size <= ExternalImportValidator.MAX_ITEMS)
        val cache = romImporter.playbackCache
        val cachedFolder = cache.directory(game.id, remote = true)
        val folder = if (permanent) {
            File(context.filesDir, "roms/${game.consoleId}/${cachedFolder.name}")
        } else cachedFolder
        importLock.withLock {
            val biosSaved = prepareCloudBios(game, payload, validator, allowLocalNetwork, onProgress)
            // For disc sets the catalog's top-level size can cover the entire disc, not the cue.
            val parts = item.downloadParts()
            val cap = ExternalImportValidator.MAX_ROM_BYTES
            val expected = if (parts.all { it.size != null }) parts.sumOf { it.size!! } else null
            require(expected == null || expected <= cap)
            fun gameProgress(name: String, bytes: Long, total: Long?) =
                onProgress(CloudLoadProgress(CloudLoadStage.GAME, name, bytes, total, biosSaved))
            gameProgress(item.filename, 0, expected)

            cache.lock.withLock cacheLock@{
                CloudRoms.cached(cache, folder, item, touch = !permanent)?.let {
                    onCacheHit()
                    val bytes = expected ?: it.length()
                    gameProgress(item.filename, bytes, bytes)
                    return@cacheLock it
                }
                // A free launch may have raced an eviction since the read-only cache probe.
                check(!cacheOnly) { "Cloud cache entry expired" }
                val working = if (permanent) {
                    val parent = checkNotNull(folder.parentFile)
                    check(parent.mkdirs() || parent.isDirectory)
                    Files.createTempDirectory(parent.toPath(), ".prepare-").toFile()
                } else {
                    check(folder.deleteRecursively() && folder.mkdirs())
                    folder
                }
                var ready = false
                try {
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    val reusable = if (permanent) copyCachedCloudRom(cache, cachedFolder, item, working, buffer) else null
                    val main = reusable ?: downloadCloudGame(
                        game, item, parts, expected, working, validator, buffer, ::gameProgress
                    )
                    if (reusable != null) {
                        val bytes = expected ?: reusable.length()
                        gameProgress(item.filename, bytes, bytes)
                    }
                    val playable = if (permanent) main else romImporter.prepareNeoPlayback(game, main, working)
                    currentCoroutineContext().ensureActive()
                    CloudRoms.publish(cache, item, working, playable)
                    val result = if (permanent) {
                        val relative = playable.canonicalFile.relativeTo(working.canonicalFile).path
                        check(working.renameTo(folder)) { "Could not save ROM to the library" }
                        File(folder, relative)
                    } else playable
                    ready = true
                    result
                } finally {
                    if (!ready) working.deleteRecursively()
                }
            }
        }
    }

    private suspend fun downloadCloudGame(
        game: LibraryGame, item: RbPackItem, parts: List<RbPackPart>, expected: Long?,
        folder: File, validator: ExternalImportValidator, buffer: ByteArray,
        onProgress: (String, Long, Long?) -> Unit
    ): File {
        val cache = romImporter.playbackCache
        // Each transfer reserves its verified size before writing. Don't evict cached games
        // or reject a download solely on an inflated catalog estimate.
        var received = 0L
        var remainingHint = expected
        val files = parts.map { part ->
            val file = File(folder, part.filename)
            remainingHint = remainingHint?.minus(part.size ?: 0L)
            received += http.downloadToFile(part, file, ExternalImportValidator.MAX_ROM_BYTES - received,
                validator, buffer, reserve = { cache.reserve(folder, it) }) { bytes, total ->
                val estimated = if (parts.size == 1) total else remainingHint?.let {
                    received + (total ?: part.size ?: 0L) + it
                }
                onProgress(part.filename, received + bytes, estimated)
            }
            file
        }
        onProgress(item.filename, received, received)
        val source = files.first { it.name.equals(item.filename, true) }
        if (parts.size == 1 && source.extension.lowercase() in ConsoleCatalog.archiveExtensions) {
            val content = File(folder, "content").apply { check(mkdir()) }
            val extracted = checkNotNull(romImporter.unpackForPlayback(game, source, content, cacheEntry = folder))
            check(source.delete())
            return extracted
        }
        check(romImporter.validateDownloadedDiscSet(source, files)) { "Incomplete disc set" }
        return source
    }

    private suspend fun copyCachedCloudRom(
        cache: RomPlaybackCache, source: File, item: RbPackItem, target: File, buffer: ByteArray
    ): File? {
        val main = CloudRoms.cached(cache, source, item, touch = false) ?: return null
        val files = source.walkTopDown().filter {
            it.isFile && (it.parentFile != source || it.name !in setOf(".manifest", ".ready"))
        }.toList()
        try {
            cache.reserve(source, files.sumOf { it.length() })
        } catch (_: RomCacheLimitException) {
            // Preparing directly in permanent storage can reclaim the cached copy to make room.
            return null
        }
        files.forEach { file ->
            val dest = target.resolve(file.relativeTo(source))
            val parent = checkNotNull(dest.parentFile)
            check(parent.mkdirs() || parent.isDirectory)
            val size = file.length()
            file.inputStream().use { input ->
                dest.outputStream().use { output ->
                    if (size > 0) copyExternalStream(input, output, size, buffer, expected = size)
                }
            }
        }
        return target.resolve(main.relativeTo(source.canonicalFile))
    }

    private suspend fun prepareCloudBios(
        game: LibraryGame, payload: CloudRomPayload, validator: ExternalImportValidator, allowLocalNetwork: Boolean,
        onProgress: (CloudLoadProgress) -> Unit
    ): Boolean {
        if (!CloudRoms.needsBios(game.consoleId, coreManager)) return false
        var candidates = CloudRoms.candidates(game.consoleId, payload.bios)
        if (candidates.isEmpty() && payload.catalogUrl != null) {
            onProgress(CloudLoadProgress(CloudLoadStage.BIOS, "", 0, null))
            val catalog = retryCloudRequest {
                fetchCatalog(CustomCatalogSource(payload.catalogUrl), allowLocalNetwork, console = game.consoleId, limit = 1)
            }
            candidates = CloudRoms.candidates(game.consoleId, catalog.bios.map { it.toPackItem() })
        }
        var unavailable: ExternalImportHttpException? = null
        for (candidate in candidates) {
            val bios = validator.validateItem(candidate, "bios")
            val part = bios.files.single()
            var progress = CloudLoadProgress(CloudLoadStage.BIOS, part.filename, 0, part.size)
            onProgress(progress)
            val result = try {
                importItem(bios, listOf(part), validator, ByteArray(COPY_BUFFER_BYTES), autoBios = true) { name, bytes, total ->
                    progress = CloudLoadProgress(CloudLoadStage.BIOS, name, bytes, total)
                    onProgress(progress)
                }
            } catch (error: ExternalImportHttpException) {
                if (error.status != 404 && error.status != 410) throw error
                unavailable = error
                continue
            }
            if (result.imported > 0 && !CloudRoms.needsBios(game.consoleId, coreManager)) {
                onProgress(progress.copy(biosSaved = true))
                return true
            }
        }
        unavailable?.let { throw it }
        check(candidates.isEmpty()) { "Could not install a compatible ${game.consoleId} BIOS" }
        return false
    }

    suspend fun readPack(uri: Uri, allowLocalNetwork: Boolean): RbPackManifest = withContext(Dispatchers.IO) {
        require(uri.scheme == "content" || uri.scheme == "file")
        val json = checkNotNull(context.contentResolver.openInputStream(uri)).use { readJson(it) }
        ExternalImportValidator(allowLocalNetwork).parsePack(json)
    }

    suspend fun fetchPack(url: String, allowLocalNetwork: Boolean): RbPackManifest = withContext(Dispatchers.IO) {
        val validator = ExternalImportValidator(allowLocalNetwork)
        validator.parsePack(http.fetchJson(url, validator))
    }

    suspend fun fetchCatalog(
        source: CustomCatalogSource,
        allowLocalNetwork: Boolean,
        console: String? = null,
        q: String? = null,
        pack: String? = null,
        offset: Int? = null,
        limit: Int? = null,
        verifiedOnly: Boolean = false,
        includeBios: Boolean = true,
        includePacks: Boolean = true
    ): OpenCatalogResponse = http.fetchCatalog(
        source, ExternalImportValidator(allowLocalNetwork), console, q, pack, offset, limit,
        verifiedOnly, includeBios, includePacks
    )

    suspend fun fetchCatalogShelfPages(
        source: CustomCatalogSource,
        allowLocalNetwork: Boolean,
        verifiedOnly: Boolean,
        onPage: suspend (games: List<LibraryGame>, fetchedSoFar: Int, total: Int) -> Unit
    ) {
        val pageSize = if (DeviceClass.isConstrained(context)) 250 else 400
        http.fetchCatalogShelfPages(source, allowLocalNetwork, verifiedOnly, pageSize, onPage)
    }

    suspend fun fetchCatalogPack(
        source: CustomCatalogSource,
        pack: OpenCatalogPack,
        allowLocalNetwork: Boolean
    ): RbPackManifest {
        require(pack.count <= ExternalImportValidator.MAX_ITEMS)
        val items = mutableListOf<RbPackItem>()
        val bios = linkedMapOf<String, RbPackItem>()
        val limit = if (DeviceClass.isConstrained(context)) 30 else ExternalImportValidator.MAX_ITEMS
        var offset: Int? = 0
        while (offset != null) {
            val page = fetchCatalog(source, allowLocalNetwork, pack = pack.id,
                offset = offset, limit = limit)
            require(page.total == pack.count)
            require(page.nextOffset != null || page.offset + page.items.size == page.total)
            items += page.items.map(OpenCatalogItem::toPackItem)
            page.bios.forEach { bios.putIfAbsent(it.id, it.toPackItem()) }
            require(items.size + bios.size <= ExternalImportValidator.MAX_ITEMS)
            offset = page.nextOffset
        }
        require(items.size == pack.count)
        return ExternalImportValidator(allowLocalNetwork).validatePack(
            RbPackManifest(ExternalImportValidator.PACK_SCHEMA, pack.name, items = items, bios = bios.values.toList())
        )
    }

    suspend fun import(
        request: ExternalImportRequest,
        allowLocalNetwork: Boolean,
        onFirstImported: suspend () -> Unit = {},
        onProgress: (ExternalImportProgress) -> Unit
    ): ExternalImportResult = withContext(Dispatchers.IO) {
        importLock.withLock {
            val validator = ExternalImportValidator(allowLocalNetwork)
            val items = when (request) {
                is ExternalImportRequest.Rom -> listOf(validator.validateItem(request.item, "rom"))
                is ExternalImportRequest.Bios -> listOf(validator.validateItem(request.item, "bios"))
                is ExternalImportRequest.Pack -> validator.validatePack(checkNotNull(request.manifest)).entries
                is ExternalImportRequest.CatalogFeed -> error("Catalog sources do not contain import payloads")
            }
            var imported = 0
            var skipped = 0
            var failed = 0
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            items.forEachIndexed { index, item ->
                currentCoroutineContext().ensureActive()
                val parts = item.downloadParts()
                val first = parts.first()
                var progress = ExternalImportProgress(index, items.size, first.filename, totalBytes = first.size)
                onProgress(progress)
                val previouslyImported = imported
                try {
                    val result = importItem(item, parts, validator, buffer) { filename, downloaded, total ->
                        if (downloaded > 0 || filename != progress.filename) {
                            progress = progress.copy(filename = filename, downloadedBytes = downloaded, totalBytes = total)
                            onProgress(progress)
                        }
                    }
                    imported += result.imported
                    skipped += result.skipped
                    failed += result.failed
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    failed++
                }
                if (previouslyImported == 0 && imported > 0) onFirstImported()
                onProgress(progress.copy(completedItems = index + 1))
            }
            ExternalImportResult(imported, skipped, failed)
        }
    }

    private suspend fun importItem(
        item: RbPackItem,
        parts: List<RbPackPart>,
        validator: ExternalImportValidator,
        buffer: ByteArray,
        autoBios: Boolean = false,
        onProgress: (String, Long, Long?) -> Unit
    ): ExternalImportResult {
        val platform = checkNotNull(item.platform)
        val multipart = parts.size > 1
        val bios = item.type == "bios"
        val cap = if (bios) ExternalImportValidator.MAX_BIOS_BYTES else ExternalImportValidator.MAX_ROM_BYTES
        val directory = File(context.cacheDir, "ext_import/$platform")
        val archive = item.filename.substringAfterLast('.').lowercase() in ConsoleCatalog.archiveExtensions
        val source = if (!bios && !multipart && (!archive || item.console == "neogeo")) {
            romImporter.createExternalStagingFile()
        } else {
            check(directory.mkdirs() || directory.isDirectory)
            if (multipart) File.createTempFile("set-", ".zip", directory) else File(directory, item.filename)
        }
        try {
            if (multipart) {
                writeExternalParts(parts, source.outputStream(), cap) { _, part, output, previous ->
                    // Commit only completed tracks to the ZIP. Reuse the disk space after each entry.
                    val track = File.createTempFile("track-", ".tmp", directory)
                    try {
                        val size = http.downloadToFile(part, track, cap - previous, validator, buffer) { bytes, total ->
                            onProgress(part.filename, bytes, total)
                        }
                        track.inputStream().use { copyExternalStream(it, output, cap - previous, buffer, size) }
                    } finally {
                        track.delete()
                    }
                }
            } else {
                val part = parts.single()
                http.downloadToFile(part, source, cap, validator, buffer) { bytes, total ->
                    onProgress(part.filename, bytes, total)
                }
            }
            currentCoroutineContext().ensureActive()
            if (bios) {
                if (autoBios) {
                    val valid = when (item.console) {
                        "neogeo" -> {
                            val archive = NeoGeoFirmware.inspect(source)
                            val fw = if (source.name.equals("aes.zip", true)) NeoGeoFirmware(aes = archive)
                                else NeoGeoFirmware(mvs = archive)
                            fw.ready.isNotEmpty()
                        }
                        "ps1" -> coreManager.isPs1Bios(source)
                        else -> false
                    }
                    if (!valid) return ExternalImportResult(0, 0, 1)
                }
                val count = coreManager.importBiosUris(context, listOf(Uri.fromFile(source)))
                return ExternalImportResult(count, 0, 1 - count)
            }
            val result = romImporter.importExternalFile(
                source, item.filename, item.console, platform, multipart,
                title = item.title?.let(::decodeHtmlEntities), coverUrl = item.boxart
            )
            return ExternalImportResult(result.imported, result.skipped, result.failed)
        } finally {
            source.delete()
            if (source.parentFile == directory) directory.delete()
        }
    }

    internal companion object {
        const val MAX_JSON_BYTES = 4L * 1024 * 1024
        val REDIRECTS = setOf(301, 302, 303, 307, 308)

        fun isAllowedRedirectHost(currentHost: String, nextHost: String): Boolean {
            val from = currentHost.trimEnd('.')
            val to = nextHost.trimEnd('.')
            return to.equals(from, ignoreCase = true) || to.endsWith(".$from", ignoreCase = true)
        }
    }
}

private suspend fun ExternalImportHttp.fetchCatalog(
    source: CustomCatalogSource,
    validator: ExternalImportValidator,
    console: String? = null,
    q: String? = null,
    pack: String? = null,
    offset: Int? = null,
    limit: Int? = null,
    verifiedOnly: Boolean = false,
    includeBios: Boolean = true,
    includePacks: Boolean = true,
    forShelfSync: Boolean = false
): OpenCatalogResponse = withContext(Dispatchers.IO) {
    require(offset == null || offset >= 0)
    require(limit == null || limit in 1..ExternalImportValidator.MAX_CATALOG_PAGE_LIMIT)
    require(console == null || ConsoleCatalog.get(console) != null)
    val original = URI(validator.validateUrl(source.url))
    val params = mapOf(
        "console" to console, "q" to q, "pack" to pack,
        "offset" to offset?.toString(), "limit" to limit?.toString(),
        "verified" to if (verifiedOnly) "1" else null,
        "bios" to if (includeBios) null else "0",
        "packs" to if (includePacks) null else "0"
    ).filterValues { it != null }
    val replacedKeys = if (forShelfSync) params.keys + setOf("verified", "bios") else params.keys
    val query = original.rawQuery.orEmpty().split('&').filter { part ->
        part.isNotEmpty() && URLDecoder.decode(part.substringBefore('='), "UTF-8") !in replacedKeys
    } + params.mapNotNull { (key, value) -> value?.let { "$key=${URLEncoder.encode(it, "UTF-8")}" } }
    val url = original.toASCIIString().substringBefore('?') +
        if (query.isEmpty()) "" else query.joinToString("&", prefix = "?")
    val page = validator.parseCatalog(fetchJson(url, validator), validateRoms = !forShelfSync)
    require(offset == null || page.offset == offset)
    page
}

@OptIn(ExperimentalStdlibApi::class)
internal suspend fun ExternalImportHttp.fetchCatalogShelfPages(
    source: CustomCatalogSource,
    allowLocalNetwork: Boolean,
    verifiedOnly: Boolean,
    pageSize: Int,
    onPage: suspend (games: List<LibraryGame>, fetchedSoFar: Int, total: Int) -> Unit
) {
    val validator = ExternalImportValidator(allowLocalNetwork)
    var offset = 0
    var biosByConsole = emptyMap<String, List<RbPackItem>>()
    while (true) {
        currentCoroutineContext().ensureActive()
        val page = retryCloudRequest {
            fetchCatalog(
                source, validator, offset = offset, limit = pageSize,
                verifiedOnly = verifiedOnly, includeBios = offset == 0, includePacks = false,
                forShelfSync = true
            )
        }
        if (offset == 0) {
            biosByConsole = page.bios.map { validator.validateItem(it.toPackItem(), "bios") }
                .groupBy(RbPackItem::console)
        }
        val batch = withContext(Dispatchers.Default) {
            val digest = MessageDigest.getInstance("SHA-256")
            page.items.mapNotNull { item ->
                currentCoroutineContext().ensureActive()
                val validated = runCatching { validator.validateCatalogRom(item) }.getOrNull()
                    ?: return@mapNotNull null
                val payload = CloudRomPayload(validated, source.url, biosByConsole[validated.console].orEmpty())
                val cloudPath = "cloud://${validated.console}/${validated.filename.lowercase(Locale.ROOT)}:${validated.url.hashCode()}"
                LibraryGame(
                    id = "cloud_" + digest.digest(cloudPath.toByteArray()).toHexString(endIndex = 8),
                    title = decodeHtmlEntities(validated.title ?: validated.filename.substringBeforeLast('.')),
                    consoleId = validated.console,
                    filePath = cloudPath,
                    fileName = validated.filename,
                    coverUrl = validated.boxart,
                    pendingEntry = CloudRoms.encode(payload)
                )
            }
        }
        onPage(batch, offset + page.items.size, page.total)
        val nextOffset = page.nextOffset ?: break
        check(nextOffset > offset) { "Catalog pagination did not advance" }
        offset = nextOffset
    }
}

private suspend fun ExternalImportHttp.fetchJson(url: String, validator: ExternalImportValidator): String =
    withResponse(url, validator) { body ->
        check(body.contentLength() <= ExternalDownloadImporter.MAX_JSON_BYTES)
        readJson(body.byteStream())
    }

private suspend fun readJson(input: InputStream): String {
    val output = ByteArrayOutputStream()
    copyExternalStream(input, output, ExternalDownloadImporter.MAX_JSON_BYTES)
    return output.toString("UTF-8")
}

internal fun RbPackItem.downloadParts(): List<RbPackPart> {
    val entries = files
    if (entries.size == 1) {
        val part = entries.single()
        require(size == null || part.size == null || size == part.size)
        return listOf(part.copy(size = part.size ?: size))
    }
    // A main file synthesized by RbPackItem.files has no independent size declaration.
    return if (entries.size == parts.size) entries else listOf(entries.first().copy(size = null)) + parts
}

/** Package a set one entry at a time, enforcing the combined uncompressed byte limit. */
internal suspend fun writeExternalParts(
    parts: List<RbPackPart>, destination: OutputStream, cap: Long,
    transfer: suspend (Int, RbPackPart, OutputStream, Long) -> Long
) {
    destination.use { output ->
        if (parts.size == 1) {
            check(transfer(0, parts.single(), output, 0L) in 1..cap)
            return
        }
        ZipOutputStream(output.buffered(COPY_BUFFER_BYTES)).use { zip ->
            zip.setLevel(Deflater.NO_COMPRESSION)
            var received = 0L
            parts.forEachIndexed { index, part ->
                currentCoroutineContext().ensureActive()
                zip.putNextEntry(ZipEntry(part.filename))
                val count = transfer(index, part, zip, received)
                check(count in 1..(cap - received))
                received += count
                zip.closeEntry()
            }
        }
    }
}

private const val COPY_BUFFER_BYTES = 256 * 1024
private const val PROGRESS_INTERVAL_MS = 150L

internal suspend fun copyExternalStream(
    input: InputStream,
    output: OutputStream,
    cap: Long,
    buffer: ByteArray = ByteArray(COPY_BUFFER_BYTES),
    expected: Long? = null,
    clock: LongSupplier = LongSupplier { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
    retainPartial: Boolean = false,
    beforeWrite: (Int) -> Unit = {},
    onFirstByte: (() -> Unit)? = null,
    onProgress: ((Long) -> Unit)? = null
): Long {
    val limit = expected ?: cap
    check(limit in 1..cap && buffer.isNotEmpty())
    val context = currentCoroutineContext()
    var bytes = 0L
    var buffered = 0
    var reported = 0L
    onProgress?.invoke(0L)
    var lastUpdate = if (onProgress != null) clock.asLong else 0L
    fun flushBuffer() {
        if (buffered == 0) return
        beforeWrite(buffered)
        output.write(buffer, 0, buffered)
        buffered = 0
    }
    while (true) {
        context.ensureActive()
        // OkHttp may deliver small segments. Coalesce them before writing to storage.
        val read = try {
            input.read(buffer, buffered, buffer.size - buffered)
        } catch (error: IOException) {
            context.ensureActive()
            if (retainPartial) flushBuffer()
            throw error
        }
        if (read < 0) break
        if (read == 0) continue
        if (bytes == 0L) onFirstByte?.invoke()
        bytes += read
        check(bytes <= limit)
        buffered += read
        if (onProgress != null && (reported == 0L || bytes != expected)) {
            val now = clock.asLong
            if (reported == 0L || now - lastUpdate >= PROGRESS_INTERVAL_MS) {
                onProgress(bytes)
                reported = bytes
                lastUpdate = now
            }
        }
        if (buffered == buffer.size) flushBuffer()
    }
    if (retainPartial) {
        flushBuffer()
        if (bytes == 0L || (expected != null && bytes != expected)) throw EOFException("Incomplete download")
    } else {
        check(bytes > 0 && (expected == null || bytes == expected))
        flushBuffer()
    }
    if (reported != bytes) onProgress?.invoke(bytes)
    return bytes
}

internal class ExternalImportHttpException(val status: Int) : IOException("HTTP $status")

internal class ExternalImportHtmlException :
    IllegalStateException("The download URL returned an HTML page. Check the file link or sign-in requirements.")

private val CLOUD_RETRY_DELAYS_MS = longArrayOf(400, 1_000, 2_000, 4_000, 6_000)

private class DownloadStartTimeout(cause: IOException) : SocketTimeoutException("No initial download bytes") {
    init { initCause(cause) }
}

private suspend fun <T> retryCloudRequest(action: suspend (IOException?) -> T): T {
    var retry = 0
    var previousFailure: IOException? = null
    while (true) {
        currentCoroutineContext().ensureActive()
        try {
            return action(previousFailure)
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            when (error) {
                is RomCacheLimitException, is SSLException -> throw error
                is ExternalImportHttpException -> if (error.status != 429 && error.status !in 500..599) throw error
            }
            if (retry == CLOUD_RETRY_DELAYS_MS.size) {
                if (error.isCloudOffline()) throw CloudOfflineException(error)
                throw error
            }
            previousFailure = error
            // The watchdog already waited for this attempt. Immediately try a new socket once.
            if (retry != 0 || error !is DownloadStartTimeout) delay(CLOUD_RETRY_DELAYS_MS[retry])
            retry++
        }
    }
}

internal fun catalogSignature(ts: Long, path: String): String {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec("retrobit-open-catalog-v1-client-sig".toByteArray(), "HmacSHA256"))
    val hex = "0123456789abcdef"
    return buildString(64) {
        for (byte in mac.doFinal("$ts:$path".toByteArray())) {
            append(hex[(byte.toInt() and 0xff) ushr 4])
            append(hex[byte.toInt() and 0xf])
        }
    }
}

internal class ExternalImportHttp(
    shared: OkHttpClient,
    constrained: Boolean = false,
    private val firstByteTimeoutMs: Long = 4_500
) {
    private val parallelism = if (constrained) 4 else 6
    // Keep the shared pool and dispatcher. A large transfer may outlive the API call deadline.
    private val https = shared.newBuilder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val local = https.newBuilder()
        .connectionSpecs(listOf(ConnectionSpec.CLEARTEXT))
        .proxy(Proxy.NO_PROXY)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = if (hostname.equals("localhost", ignoreCase = true)) {
                listOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)),
                    InetAddress.getByAddress(ByteArray(16).apply { this[15] = 1 }))
            } else Dns.SYSTEM.lookup(hostname)
        })
        .build()
    private val httpsProbe = https.forRangeProbe()
    private val localProbe = local.forRangeProbe()

    private fun OkHttpClient.forRangeProbe(): OkHttpClient = newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()

    suspend fun <T> withResponse(
        url: String,
        validator: ExternalImportValidator,
        consume: suspend (ResponseBody) -> T
    ): T = request(url, validator) { response, _ ->
        if (response.code != 200) throw ExternalImportHttpException(response.code)
        consume(response.downloadBody())
    }

    suspend fun downloadToFile(
        part: RbPackPart, destination: File, cap: Long, validator: ExternalImportValidator, buffer: ByteArray,
        reserve: (Long) -> Unit = {},
        onProgress: (Long, Long?) -> Unit
    ): Long {
        val partial = File.createTempFile("download-", ".part", destination.parentFile)
        try {
            val declared = part.size?.takeUnless { it == 0L }
            check(cap > 0 && (declared == null || declared > 0))
            // Even a hint just below the threshold can describe a multi-megabyte ROM.
            val plan = if (cap >= PARALLEL_THRESHOLD) probeRange(part.url, validator) else null
            check(plan == null || plan.total <= cap) { "Download exceeds size limit" }
            val parallel = if (plan != null && plan.total >= PARALLEL_THRESHOLD) {
                reserve(plan.total)
                try {
                    downloadRanges(part.url, validator, plan, partial, onProgress)
                    true
                } catch (_: RangeUnsupported) {
                    // coroutineScope has joined all writers. Never resume from a sparse file's length.
                    FileOutputStream(partial).close()
                    false
                }
            } else false
            if (!parallel) {
                downloadSingle(part.url, plan?.total ?: declared, partial, cap, validator, buffer,
                    reserve, plan?.freshConnection == true, onProgress)
            }
            currentCoroutineContext().ensureActive()
            Files.move(partial.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
            return destination.length()
        } finally {
            partial.delete()
        }
    }

    private data class RangePlan(val total: Long, val freshConnection: Boolean)
    private class RangeUnsupported : Exception()

    private fun Response.validatorTag() =
        header("ETag")?.takeUnless { it.startsWith("W/") } ?: header("Last-Modified")

    private suspend fun probeRange(url: String, validator: ExternalImportValidator): RangePlan? {
        for (fresh in listOf(false, true)) {
            try {
                return request(url, validator, end = 0L, probeOnly = true, watchFirstByte = true,
                    freshConnection = fresh) { response, onFirstByte ->
                    if (response.code == 429 || response.code in 500..599) throw ExternalImportHttpException(response.code)
                    if (response.code != 206) return@request null
                    val total = PROBE_RANGE.matchEntire(response.header("Content-Range").orEmpty())
                        ?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it > 0 }
                        ?: throw IOException("Invalid range probe")
                    if (response.downloadBody().byteStream().read() == -1) throw EOFException("Empty range probe")
                    onFirstByte()
                    RangePlan(total, fresh)
                }
            } catch (error: IOException) {
                currentCoroutineContext().ensureActive()
                if (error is SSLException) throw error
            }
        }
        return null
    }

    private suspend fun downloadRanges(
        url: String, validator: ExternalImportValidator, plan: RangePlan, partial: File,
        onProgress: (Long, Long?) -> Unit
    ) {
        val total = plan.total
        val count = minOf(parallelism.toLong(), total / MIN_CHUNK_BYTES).toInt()
        // Track bytes received separately from committed offsets. Small first reads must
        // reach the UI before a 256 KiB disk buffer fills, including after a retry.
        val received = LongArray(count)
        var lastUpdate = 0L
        var reported = 0L
        fun report(index: Int, position: Long) = synchronized(received) {
            received[index] = position
            val now = System.nanoTime()
            val bytes = received.sum()
            if (bytes > reported && bytes < total &&
                (reported == 0L || now - lastUpdate >= TimeUnit.MILLISECONDS.toNanos(PROGRESS_INTERVAL_MS))
            ) {
                lastUpdate = now
                reported = bytes
                onProgress(bytes, total)
            }
        }
        RandomAccessFile(partial, "rw").use { file ->
            file.setLength(total)
            val channel = file.channel
            onProgress(0, total)
            coroutineScope {
                repeat(count) { index ->
                    launch(Dispatchers.IO) {
                        val first = total * index / count
                        val last = total * (index + 1) / count - 1
                        downloadRange(url, validator, plan, first, last, channel) { report(index, it) }
                    }
                }
            }
            check(received.sum() == total)
            onProgress(total, total)
        }
    }

    private suspend fun downloadRange(
        url: String, validator: ExternalImportValidator, plan: RangePlan, first: Long, last: Long,
        channel: FileChannel, report: (Long) -> Unit
    ) {
        var written = 0L
        val bytes = ByteArray(COPY_BUFFER_BYTES)
        val block = ByteBuffer.wrap(bytes)
        val output = object : OutputStream() {
            override fun write(value: Int) = error("Expected bulk writes")
            override fun write(b: ByteArray, off: Int, len: Int) {
                check(b === bytes && off == 0)
                block.clear()
                block.limit(len)
                while (block.hasRemaining()) {
                    val n = channel.write(block, first + written)
                    if (n == 0) throw IOException("No progress writing download")
                    written += n
                }
            }
        }
        retryCloudRequest<Unit> { previousFailure ->
            val start = first + written
            if (start > last) return@retryCloudRequest
            // Redirects can land on mirrors with different validators. If-Range would turn
            // a valid range into a full 200. Validate every span and its total instead.
            request(
                url, validator, start, end = last, watchFirstByte = true,
                freshConnection = plan.freshConnection || previousFailure != null
            ) { response, onFirstByte ->
                when (response.code) {
                    200, 416 -> throw RangeUnsupported()
                    206 -> Unit
                    else -> throw ExternalImportHttpException(response.code)
                }
                val body = response.downloadBody()
                val remaining = last - start + 1
                val range = response.header("Content-Range")
                val length = body.contentLength()
                if (!range.equals("bytes $start-$last/${plan.total}", ignoreCase = true) ||
                    (length >= 0 && length != remaining)
                ) throw RangeUnsupported()
                copyExternalStream(body.byteStream(), output, remaining, bytes, remaining,
                    retainPartial = true, onFirstByte = onFirstByte) { read ->
                    if (read > 0) report(start - first + read)
                }
            }
        }
        check(first + written == last + 1)
        report(written)
    }

    private suspend fun downloadSingle(
        url: String, declared: Long?, partial: File, cap: Long, validator: ExternalImportValidator,
        buffer: ByteArray, reserve: (Long) -> Unit, startFresh: Boolean, onProgress: (Long, Long?) -> Unit
    ) {
        var knownTotal: Long? = null
        var entityTag: String? = null
        retryCloudRequest { previousFailure ->
            var complete = false
            var freshConnection = startFresh || previousFailure != null
            while (!complete) {
                val offset = partial.length()
                complete = request(
                    url, validator, offset, entityTag, watchFirstByte = true,
                    freshConnection = freshConnection
                ) { response, onFirstByte ->
                    if (response.code == 416 && offset > 0) {
                        FileOutputStream(partial).close()
                        knownTotal = null
                        entityTag = null
                        throw EOFException("Server rejected download offset")
                    }
                    if (response.code != 200 && response.code != 206) throw ExternalImportHttpException(response.code)
                    val body = response.downloadBody()
                    val length = body.contentLength().takeIf { it >= 0L }
                    val responseTag = response.validatorTag()
                    val start: Long
                    val segmentBytes: Long?
                    if (response.code == 206) {
                        val (first, last, total) = checkNotNull(
                            CONTENT_RANGE.matchEntire(response.header("Content-Range").orEmpty())
                        ) { "Missing or invalid Content-Range" }.destructured
                        start = first.toLong()
                        val end = last.toLong()
                        val resourceSize = total.toLong()
                        check(start == offset && end in start until resourceSize && resourceSize <= cap) {
                            "Unexpected download range"
                        }
                        check(offset == 0L || responseTag == null || entityTag == null || responseTag == entityTag) {
                            "Download changed during resume"
                        }
                        check(knownTotal == null || resourceSize == knownTotal) { "Download size changed during resume" }
                        segmentBytes = end - start + 1
                        check(length == null || length == segmentBytes) { "Incorrect download range length" }
                        knownTotal = resourceSize
                    } else {
                        start = 0
                        check(declared == null || length == null || length == declared) { "Incorrect download size" }
                        // A chunked ZIP entry can differ from the catalog's size hint.
                        knownTotal = length
                        segmentBytes = knownTotal
                    }
                    if (start == 0L) entityTag = responseTag
                    val total = knownTotal
                    check(total == null || total in 1..cap) { "Download exceeds size limit" }
                    FileOutputStream(partial, start > 0).use { output ->
                        if (total != null) reserve(total - start)
                        copyExternalStream(body.byteStream(), output, cap - start, buffer, segmentBytes,
                            retainPartial = true,
                            beforeWrite = { if (total == null) reserve(it.toLong()) },
                            onFirstByte = onFirstByte
                        ) { bytes -> if (start == 0L || bytes > 0) onProgress(start + bytes, total) }
                    }
                    total == null || partial.length() == total
                }
                freshConnection = false
            }
        }
    }

    private fun Response.downloadBody(): ResponseBody {
        val body = checkNotNull(body)
        if (ExternalImportValidator.isHtmlContentType(header("Content-Type") ?: body.contentType()?.toString())) {
            throw ExternalImportHtmlException()
        }
        return body
    }

    private suspend fun <T> request(
        url: String,
        validator: ExternalImportValidator,
        offset: Long = 0,
        entityTag: String? = null,
        end: Long? = null,
        probeOnly: Boolean = false,
        watchFirstByte: Boolean = false,
        freshConnection: Boolean = false,
        consume: suspend (Response, () -> Unit) -> T
    ): T {
        var current = URI(validator.validateUrl(url))
        var redirects = 0
        val started = System.nanoTime()
        while (true) {
            currentCoroutineContext().ensureActive()
            val cleartext = current.scheme.equals("http", true)
            val client = when {
                probeOnly -> if (cleartext) localProbe else httpsProbe
                cleartext -> local
                else -> https
            }
            val request = Request.Builder().url(current.toASCIIString())
                .header("User-Agent", "Retrobit/1.0")
                .header("Accept-Encoding", "identity")
                .apply {
                    if (freshConnection) header("Connection", "close")
                    if (current.scheme.equals("https", ignoreCase = true)) {
                        val ts = System.currentTimeMillis() / 1000L
                        header("X-Retrobit-Client", "retrobit-android/1")
                        header("X-Retrobit-Ts", ts.toString())
                        header("X-Retrobit-Sig", catalogSignature(ts, current.path))
                    }
                    if (end != null || offset > 0) {
                        header("Range", "bytes=$offset-${end ?: ""}")
                        entityTag?.let { header("If-Range", it) }
                    }
                }.build()
            // An HTTP/2 cancellation can leave the same connection in the shared pool.
            val callClient = if (freshConnection) {
                client.newBuilder()
                    .protocols(listOf(Protocol.HTTP_1_1))
                    .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
                    .build()
            } else client
            val call = callClient.newCall(request)
            val firstByte = if (watchFirstByte) CompletableDeferred<Unit>() else null
            val timedOut = AtomicBoolean(false)
            // The watchdog must be able to run while the transfer is blocked in execute or read.
            val watcher = CoroutineScope(currentCoroutineContext()).launch(
                Dispatchers.Default, start = CoroutineStart.UNDISPATCHED
            ) {
                try {
                    // A redirect is not a body byte. Share one deadline across the whole chain.
                    val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                    if (firstByte != null && withTimeoutOrNull(firstByteTimeoutMs - elapsed) { firstByte.await() } == null) {
                        timedOut.set(true)
                        call.cancel()
                    }
                    awaitCancellation()
                } finally {
                    call.cancel()
                }
            }
            try {
                call.execute().use { response ->
                    currentCoroutineContext().ensureActive()
                    if (response.code !in ExternalDownloadImporter.REDIRECTS) {
                        return consume(response) { firstByte?.complete(Unit) }
                    }
                    check(++redirects <= MAX_REDIRECTS) { "Too many redirects" }
                    val next = current.resolve(checkNotNull(response.header("Location")))
                    check(ExternalDownloadImporter.isAllowedRedirectHost(checkNotNull(current.host), checkNotNull(next.host)))
                    check(!current.scheme.equals("https", true) || next.scheme.equals("https", true))
                    current = URI(validator.validateUrl(next.toString()))
                }
            } catch (error: IOException) {
                currentCoroutineContext().ensureActive()
                if (timedOut.get()) throw DownloadStartTimeout(error)
                throw error
            } finally {
                watcher.cancel()
            }
        }
    }

    private companion object {
        const val PARALLEL_THRESHOLD = 3L * 1024L * 1024L
        const val MIN_CHUNK_BYTES = 768L * 1024L
        const val MAX_REDIRECTS = 6
        val PROBE_RANGE = Regex("""bytes 0-0/(\d+)""", RegexOption.IGNORE_CASE)
        val CONTENT_RANGE = Regex("""bytes (\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)
    }
}
