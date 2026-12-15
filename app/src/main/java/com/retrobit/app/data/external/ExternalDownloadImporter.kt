package com.retrobit.app.data.external

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.CoreManager
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.RomImporter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Proxy
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.function.LongSupplier
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody

class ExternalDownloadImporter(
    private val context: Context,
    private val romImporter: RomImporter,
    private val coreManager: CoreManager,
    httpClient: OkHttpClient
) {
    private val importLock = Mutex()
    private val http = ExternalImportHttp(httpClient)

    suspend fun readPack(uri: Uri, allowLocalNetwork: Boolean): RbPackManifest = withContext(Dispatchers.IO) {
        require(uri.scheme == "content" || uri.scheme == "file")
        val json = checkNotNull(context.contentResolver.openInputStream(uri)).use { readJson(it) }
        ExternalImportValidator(allowLocalNetwork).parsePack(json)
    }

    suspend fun fetchPack(url: String, allowLocalNetwork: Boolean): RbPackManifest = withContext(Dispatchers.IO) {
        val validator = ExternalImportValidator(allowLocalNetwork)
        validator.parsePack(fetchJson(url, validator))
    }

    suspend fun fetchCatalog(
        source: CustomCatalogSource,
        allowLocalNetwork: Boolean,
        console: String? = null,
        q: String? = null,
        pack: String? = null,
        offset: Int? = null,
        limit: Int? = null
    ): OpenCatalogResponse = withContext(Dispatchers.IO) {
        val validator = ExternalImportValidator(allowLocalNetwork)
        require(offset == null || offset >= 0)
        require(limit == null || limit in 1..ExternalImportValidator.MAX_ITEMS)
        require(console == null || ConsoleCatalog.get(console) != null)
        val original = URI(validator.validateUrl(source.url))
        val params = mapOf("console" to console, "q" to q, "pack" to pack,
            "offset" to offset?.toString(), "limit" to limit?.toString()).filterValues { it != null }
        val query = original.rawQuery.orEmpty().split('&').filter { part ->
            part.isNotEmpty() && URLDecoder.decode(part.substringBefore('='), "UTF-8") !in params
        } + params.mapNotNull { (key, value) ->
            value?.let { "$key=${URLEncoder.encode(it, "UTF-8")}" }
        }
        val url = original.toASCIIString().substringBefore('?') +
            if (query.isEmpty()) "" else query.joinToString("&", prefix = "?")
        val page = validator.parseCatalog(fetchJson(url, validator))
        require(offset == null || page.offset == offset)
        page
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
                val parts = item.files
                val first = parts.first()
                var progress = ExternalImportProgress(index, items.size, first.filename, totalBytes = first.size)
                onProgress(progress)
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
        onProgress: (String, Long, Long?) -> Unit
    ): ExternalImportResult {
        val platform = checkNotNull(item.platform)
        val multipart = parts.size > 1
        val bios = item.type == "bios"
        val cap = if (bios) ExternalImportValidator.MAX_BIOS_BYTES else ExternalImportValidator.MAX_ROM_BYTES
        val directory = File(context.cacheDir, "ext_import/$platform")
        val archive = item.filename.substringAfterLast('.').lowercase() in ConsoleCatalog.archiveExtensions
        val source = if (!bios && !archive && !multipart) {
            romImporter.createExternalStagingFile()
        } else {
            check(directory.mkdirs() || directory.isDirectory)
            if (multipart) File.createTempFile("set-", ".zip", directory) else File(directory, item.filename)
        }
        try {
            if (multipart) {
                // Stream each response into the existing archive validation path, without loose copies.
                ZipOutputStream(source.outputStream().buffered(COPY_BUFFER_BYTES)).use { zip ->
                    zip.setLevel(Deflater.NO_COMPRESSION)
                    var remaining = cap
                    for (part in parts) {
                        zip.putNextEntry(ZipEntry(part.filename))
                        remaining -= download(part, zip, remaining, validator, buffer, onProgress)
                        zip.closeEntry()
                    }
                }
            } else {
                source.outputStream().use { output ->
                    download(parts.single(), output, cap, validator, buffer, onProgress)
                }
            }
            currentCoroutineContext().ensureActive()
            if (bios) {
                val count = coreManager.importBiosUris(context, listOf(Uri.fromFile(source)))
                return ExternalImportResult(count, 0, 1 - count)
            }
            val result = romImporter.importExternalFile(
                source, item.filename, item.console, platform, multipart,
                title = item.title, coverUrl = item.boxart
            )
            return ExternalImportResult(result.imported, result.skipped, result.failed)
        } finally {
            source.delete()
            if (source.parentFile == directory) directory.delete()
        }
    }

    private suspend fun download(
        part: RbPackPart,
        destination: OutputStream,
        cap: Long,
        validator: ExternalImportValidator,
        buffer: ByteArray,
        onProgress: (String, Long, Long?) -> Unit
    ): Long = http.withResponse(part.url, validator) { body ->
        val length = body.contentLength().takeIf { it >= 0 }
        val expected = part.size ?: length
        check(expected == null || expected in 1..cap)
        check(part.size == null || length == null || length == part.size)
        copyExternalStream(body.byteStream(), destination, cap, buffer, expected) { bytes ->
            onProgress(part.filename, bytes, expected)
        }
    }

    private suspend fun fetchJson(url: String, validator: ExternalImportValidator): String =
        http.withResponse(url, validator) { body ->
            check(body.contentLength() <= MAX_JSON_BYTES)
            readJson(body.byteStream())
        }

    private suspend fun readJson(input: InputStream): String {
        val output = ByteArrayOutputStream()
        copyExternalStream(input, output, MAX_JSON_BYTES)
        return output.toString("UTF-8")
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

private const val COPY_BUFFER_BYTES = 256 * 1024
private const val PROGRESS_INTERVAL_MS = 150L

internal suspend fun copyExternalStream(
    input: InputStream,
    output: OutputStream,
    cap: Long,
    buffer: ByteArray = ByteArray(COPY_BUFFER_BYTES),
    expected: Long? = null,
    clock: LongSupplier = LongSupplier { SystemClock.uptimeMillis() },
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
    while (true) {
        context.ensureActive()
        // OkHttp may deliver small segments. Coalesce them before writing to storage.
        val read = input.read(buffer, buffered, buffer.size - buffered)
        if (read < 0) break
        bytes += read
        check(bytes <= limit)
        buffered += read
        if (buffered == buffer.size) {
            output.write(buffer)
            buffered = 0
        }
        if (onProgress != null && bytes != expected) {
            val now = clock.asLong
            if (now - lastUpdate >= PROGRESS_INTERVAL_MS) {
                onProgress(bytes)
                reported = bytes
                lastUpdate = now
            }
        }
    }
    check(bytes > 0 && (expected == null || bytes == expected))
    if (buffered > 0) output.write(buffer, 0, buffered)
    if (reported != bytes) onProgress?.invoke(bytes)
    return bytes
}

internal class ExternalImportHttp(shared: OkHttpClient) {
    // Keep the shared pool and dispatcher. A large transfer may outlive the API call deadline.
    private val https = shared.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val local = https.newBuilder()
        .connectionSpecs(listOf(ConnectionSpec.CLEARTEXT))
        .proxy(Proxy.NO_PROXY)
        .build()

    suspend fun <T> withResponse(
        url: String,
        validator: ExternalImportValidator,
        consume: suspend (ResponseBody) -> T
    ): T {
        var current = URI(validator.validateUrl(url))
        var redirects = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val client = if (current.scheme.equals("http", true)) local else https
            val request = Request.Builder().url(current.toASCIIString())
                .header("Accept-Encoding", "identity").build()
            client.newCall(request).execute().use { response ->
                currentCoroutineContext().ensureActive()
                if (response.code !in ExternalDownloadImporter.REDIRECTS) {
                    check(response.code == 200)
                    check(!ExternalImportValidator.isHtmlContentType(response.header("Content-Type")))
                    return consume(checkNotNull(response.body))
                }
                check(++redirects <= MAX_REDIRECTS) { "Too many redirects" }
                val next = current.resolve(checkNotNull(response.header("Location")))
                check(ExternalDownloadImporter.isAllowedRedirectHost(checkNotNull(current.host), checkNotNull(next.host)))
                check(!current.scheme.equals("https", true) || next.scheme.equals("https", true))
                current = URI(validator.validateUrl(next.toString()))
            }
        }
    }

    private companion object {
        const val MAX_REDIRECTS = 6
    }
}
