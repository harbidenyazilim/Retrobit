package com.retrobit.app.data.external

import kotlinx.serialization.Serializable

import java.net.URI

// A run of encoded ampersands can prefix another entity, as in &amp;amp;quot;.
private val htmlEntity = Regex("&(?:amp;)*+(?:(apos|#39|#x27|quot|lt|gt);)?", RegexOption.IGNORE_CASE)

internal fun decodeHtmlEntities(raw: String): String {
    if ('&' !in raw) return raw
    return htmlEntity.replace(raw) { entity ->
        when (entity.groupValues[1].lowercase()) {
            "apos", "#39", "#x27" -> "'"
            "quot" -> "\""
            "lt" -> "<"
            "gt" -> ">"
            else -> "&"
        }
    }
}

@Serializable
data class CloudRomPayload(
    val item: RbPackItem,
    val catalogUrl: String? = null,
    val bios: List<RbPackItem> = emptyList()
)

sealed interface ExternalImportRequest {
    data class Rom(
        val item: RbPackItem,
        val catalogUrl: String? = null,
        val catalogBios: List<RbPackItem> = emptyList()
    ) : ExternalImportRequest
    data class Bios(val item: RbPackItem) : ExternalImportRequest
    data class Pack(
        val name: String,
        val manifestUrl: String? = null,
        val manifest: RbPackManifest? = null,
        val catalogUrl: String? = null
    ) : ExternalImportRequest
    data class CatalogFeed(val source: CustomCatalogSource) : ExternalImportRequest
}

@Serializable
data class RbPackManifest(
    val schema: String,
    val name: String,
    val generated: String? = null,
    val items: List<RbPackItem> = emptyList(),
    val bios: List<RbPackItem> = emptyList()
) {
    val entries: List<RbPackItem> get() = items + bios
}

@Serializable
data class RbPackPart(val filename: String, val url: String, val size: Long? = null)

@Serializable
data class RbPackItem(
    val type: String,
    val console: String,
    val platform: String? = null,
    val title: String? = null,
    val filename: String,
    val size: Long? = null,
    val url: String,
    val parts: List<RbPackPart> = emptyList(),
    val set: String? = null,
    val boxart: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val region: String? = null,
    val tags: List<String>? = null,
    val turkish: Boolean = false,
    @kotlinx.serialization.SerialName("featured_rank") val featuredRank: Int = 0
) {
    val files: List<RbPackPart> get() =
        if (parts.any { it.filename.equals(filename, ignoreCase = true) }) parts
        else listOf(RbPackPart(filename, url, size)) + parts
}

@Serializable
data class OpenCatalogResponse(
    val schema: String,
    val name: String,
    val version: String? = null,
    val generated: String? = null,
    val total: Int,
    val offset: Int = 0,
    val limit: Int = 50,
    val consoles: List<String> = emptyList(),
    val packs: List<OpenCatalogPack> = emptyList(),
    val items: List<OpenCatalogItem> = emptyList(),
    val bios: List<OpenCatalogBios> = emptyList()
) {
    val nextOffset: Int? get() = (offset + items.size).takeIf { items.isNotEmpty() && it < total }
}

@Serializable
data class OpenCatalogPack(val id: String, val name: String, val count: Int, val size: Long? = null)

@Serializable
data class OpenCatalogItem(
    val id: String,
    val console: String,
    val platform: String? = null,
    val title: String,
    val filename: String,
    val size: Long? = null,
    val url: String,
    val region: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val turkish: Boolean = false,
    val verified: Boolean = false,
    @kotlinx.serialization.SerialName("featured_rank") val featuredRank: Int = 0,
    val boxart: String? = null,
    val snap: String? = null,
    val parts: List<RbPackPart> = emptyList(),
    val set: String? = null,
    val tags: List<String>? = null
) {
    fun toPackItem() = RbPackItem(
        "rom", console, platform, decodeHtmlEntities(title), filename, size, url, parts, set,
        boxart = boxart?.takeIf(String::isNotBlank) ?: snap,
        genre = genre,
        year = year,
        region = region,
        tags = tags,
        turkish = turkish,
        featuredRank = featuredRank
    )
}

@Serializable
data class OpenCatalogBios(
    val id: String,
    val console: String,
    val platform: String? = null,
    val filename: String,
    val title: String? = null,
    val size: Long? = null,
    val required: Boolean = false,
    val url: String
) {
    fun toPackItem() = RbPackItem("bios", console, platform, title, filename, size, url)
}

@Serializable
data class CustomCatalogSource(val url: String, val name: String? = null) {
    val displayName: String get() = name ?: URI(url).host
}

enum class CatalogShelfSyncMode { NONE, VERIFIED_ONLY, ALL_ARCHIVE }

data class CatalogShelfSyncProgress(
    val addedSoFar: Int,
    val fetchedSoFar: Int,
    val total: Int
)

data class ExternalImportProgress(
    val completedItems: Int,
    val totalItems: Int,
    val filename: String,
    val downloadedBytes: Long = 0,
    val totalBytes: Long? = null
)

data class ExternalImportResult(val imported: Int, val skipped: Int, val failed: Int)
