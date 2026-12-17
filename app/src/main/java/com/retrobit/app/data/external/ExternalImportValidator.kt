package com.retrobit.app.data.external

import com.retrobit.app.data.ConsoleCatalog
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.util.Locale
import kotlinx.serialization.json.Json

class ExternalImportValidationException(val reason: Reason, message: String) : IllegalArgumentException(message) {
    enum class Reason { LOCAL_HTTP_DISABLED, HTTPS_REQUIRED }
}

class ExternalImportValidator(private val allowLocalNetwork: Boolean = false) {
    companion object {
        const val PACK_SCHEMA = "retrobit-pack/v1"
        const val CATALOG_SCHEMA = "retrobit-open-catalog/v1"
        const val PACK_MIME_TYPE = "application/vnd.retrobit.pack+json"
        const val MAX_ITEMS = 200
        const val MAX_CATALOG_PAGE_LIMIT = 500
        const val MAX_BIOS_BYTES = 16L * 1024 * 1024
        const val MAX_ROM_BYTES = 24L * 1024 * 1024 * 1024

        fun isHtmlContentType(contentType: String?): Boolean {
            val mediaType = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
            return mediaType in setOf("text/html", "application/xhtml", "application/xhtml+xml")
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun parseUri(value: String): ExternalImportRequest {
        val uri = parseAddress(value)
        require(uri.scheme.equals("retrobit", true) && uri.rawAuthority == uri.host &&
            uri.rawFragment == null && uri.rawPath.isNullOrEmpty())
        val params = queryParameters(uri)
        require(params["v"] == "1")
        return when (uri.host?.lowercase(Locale.ROOT)) {
            "catalog" -> ExternalImportRequest.CatalogFeed(source(params.required("feed"), params["name"]))
            "import" -> when (val type = params.required("type")) {
                "rom", "bios" -> {
                    val size = params["size"]?.let { requireNotNull(it.toLongOrNull()) }
                    val item = validateItem(
                        RbPackItem(
                            type = type,
                            console = params.required("console"),
                            platform = params["platform"],
                            title = params["title"],
                            filename = params.required("filename"),
                            size = size,
                            url = params.required("url")
                        ),
                        type
                    )
                    if (type == "rom") ExternalImportRequest.Rom(item) else ExternalImportRequest.Bios(item)
                }
                "pack" -> ExternalImportRequest.Pack(
                    name = label(params.required("name")),
                    manifestUrl = validateUrl(params.required("manifest"))
                )
                else -> throw IllegalArgumentException("Unsupported import type")
            }
            else -> throw IllegalArgumentException("Unsupported link action")
        }
    }

    fun source(url: String, name: String?): CustomCatalogSource =
        CustomCatalogSource(validateUrl(url.trim()), name?.trim()?.takeIf { it.isNotEmpty() }?.let(::label))

    fun parsePack(value: String): RbPackManifest = validatePack(json.decodeFromString(value))

    fun validatePack(manifest: RbPackManifest): RbPackManifest {
        require(manifest.schema == PACK_SCHEMA)
        require(manifest.entries.sumOf { it.files.size.toLong() } in 1L..MAX_ITEMS.toLong())
        val items = manifest.items.map { validateItem(it, "rom") }
        val bios = manifest.bios.map { validateItem(it, "bios") }
        val grouped = items.filter { it.set != null }.groupBy { it.console to it.set }
        val merged = items.filter { it.set == null } + grouped.values.map { group ->
            val main = group.firstOrNull { it.filename.substringAfterLast('.').equals("m3u", true) }
                ?: group.firstOrNull { it.filename.substringAfterLast('.').equals("cue", true) }
                ?: group.first()
            validateItem(
                main.copy(parts = main.parts + group.filter { it !== main }.flatMap { it.files }, set = null),
                "rom"
            )
        }
        return manifest.copy(name = label(manifest.name), items = merged, bios = bios)
    }

    fun parseCatalog(value: String): OpenCatalogResponse = parseCatalog(value, validateRoms = true)

    internal fun parseCatalog(value: String, validateRoms: Boolean): OpenCatalogResponse {
        val catalog: OpenCatalogResponse = json.decodeFromString(value)
        require(catalog.schema == CATALOG_SCHEMA)
        require(catalog.limit in 1..MAX_CATALOG_PAGE_LIMIT && catalog.offset in 0..catalog.total)
        require(catalog.items.size <= catalog.limit && catalog.items.size <= catalog.total - catalog.offset)
        require(catalog.bios.size <= MAX_ITEMS && catalog.packs.size <= MAX_ITEMS)
        label(catalog.name)
        catalog.consoles.forEach { requireNotNull(ConsoleCatalog.get(it)) }
        catalog.packs.forEach {
            label(it.id)
            label(it.name)
            require(it.count >= 0 && (it.size == null || it.size >= 0))
        }
        if (validateRoms) catalog.items.forEach { validateCatalogRom(it) }
        catalog.bios.forEach {
            label(it.id)
            validateItem(it.toPackItem(), "bios")
        }
        return catalog
    }

    internal fun validateCatalogRom(item: OpenCatalogItem): RbPackItem {
        label(item.id)
        val validated = validateItem(item.toPackItem(), "rom")
        if (!item.boxart.isNullOrBlank()) item.snap?.takeIf(String::isNotBlank)?.let(::validateUrl)
        return validated
    }

    fun validateUrl(value: String): String {
        val uri = parseAddress(value)
        val https = uri.scheme.equals("https", true)
        val http = uri.scheme.equals("http", true)
        if (uri.scheme != null && !https && !http) {
            throw ExternalImportValidationException(
                ExternalImportValidationException.Reason.HTTPS_REQUIRED, "External URLs require HTTPS"
            )
        }
        val host = requireNotNull(uri.host)
        require(uri.rawUserInfo == null && uri.rawFragment == null && (uri.port == -1 || uri.port in 1..65535))
        if (!https) {
            if (!http || !(host.equals("localhost", ignoreCase = true) || isPrivateIpv4(host))) {
                throw ExternalImportValidationException(
                    ExternalImportValidationException.Reason.HTTPS_REQUIRED, "External URLs require HTTPS"
                )
            }
            if (!allowLocalNetwork) {
                throw ExternalImportValidationException(
                    ExternalImportValidationException.Reason.LOCAL_HTTP_DISABLED, "HTTP on private networks is disabled"
                )
            }
        }
        return uri.toASCIIString()
    }

    fun validateItem(item: RbPackItem, expectedType: String): RbPackItem {
        require(expectedType in setOf("rom", "bios") && item.type == expectedType)
        requireNotNull(ConsoleCatalog.get(item.console))
        val title = item.title?.takeIf(String::isNotBlank)?.let(::label)
        item.set?.let(::label)
        val bios = expectedType == "bios"
        val cap = if (bios) MAX_BIOS_BYTES else MAX_ROM_BYTES
        require(item.size == null || item.size in 0..cap)
        require(item.parts.size < MAX_ITEMS && (!bios || (item.parts.isEmpty() && item.set == null)))
        val files = item.files
        require(files.map { it.filename.lowercase(Locale.ROOT) }.distinct().size == files.size)
        files.forEach { file ->
            validateFilename(file.filename, item.console, bios)
            validateUrl(file.url)
            require(file.size == null || file.size in 0..cap)
        }
        return item.copy(
            platform = platformHint(item),
            title = title,
            url = validateUrl(item.url),
            // Catalogs use zero for entries whose uncompressed size is unknown.
            size = item.size?.takeUnless { it == 0L },
            parts = item.parts.map { part ->
                part.copy(url = validateUrl(part.url), size = part.size?.takeUnless { it == 0L })
            },
            boxart = item.boxart?.takeIf(String::isNotBlank)?.let(::validateUrl)
        )
    }

    fun validateFilename(filename: String, consoleId: String, bios: Boolean = false): String {
        requireNotNull(ConsoleCatalog.get(consoleId))
        require(filename.isNotBlank() && filename == filename.trim() && !filename.startsWith('.') &&
            ".." !in filename && filename.toByteArray().size <= 255 &&
            filename.none { it.isISOControl() || it in "/\\:" || it.category == CharCategory.FORMAT })
        val extension = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        require(ConsoleCatalog.acceptsExtension(consoleId, extension) || extension in ConsoleCatalog.archiveExtensions ||
            (bios && extension == "bin" && extension in ConsoleCatalog.allExtensions))
        return filename
    }

    private fun platformHint(item: RbPackItem): String {
        val explicit = item.platform
        if (explicit != null) {
            require(explicit.length in 1..64 && explicit.all { it.isLetterOrDigit() || it in " _-" })
            require(ConsoleCatalog.consoleHint("$explicit/${item.filename}") == item.console)
            return explicit
        }
        val extension = item.filename.substringAfterLast('.').lowercase(Locale.ROOT)
        return when (item.console) {
            "gb" -> if (extension == "gbc") "GBC" else "GB"
            "genesis" -> when (extension) {
                "sms" -> "MasterSystem"
                "gg" -> "GameGear"
                "sg" -> "SG1000"
                else -> "MegaDrive"
            }
            "neogeo" -> "NeoGeo"
            else -> item.console.uppercase(Locale.ROOT)
        }
    }

    private fun isPrivateIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { part ->
            val value = part.toIntOrNull() ?: return false
            if (value !in 0..255 || value.toString() != part) return false
            value
        }
        return octets[0] == 127 || octets[0] == 10 || (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }

    private fun label(value: String): String {
        require(value.isNotBlank() && value.length <= 512 &&
            value.none { it.isISOControl() || it.category == CharCategory.FORMAT })
        return value.trim()
    }

    private fun parseAddress(value: String): URI {
        require(value.length <= 16_384 && value.none(Char::isISOControl))
        return try {
            URI(value)
        } catch (error: URISyntaxException) {
            throw IllegalArgumentException("Invalid URI", error)
        }
    }

    private fun queryParameters(uri: URI): Map<String, String> = buildMap {
        for (part in uri.rawQuery.orEmpty().split('&')) {
            if (part.isEmpty()) continue
            val key = decode(part.substringBefore('='))
            require(!containsKey(key))
            put(key, decode(part.substringAfter('=', "")))
        }
    }

    private fun decode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())

    private fun Map<String, String>.required(key: String): String = requireNotNull(get(key))
}
