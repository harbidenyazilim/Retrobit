package com.retrobit.app.data.external

import kotlinx.serialization.Serializable
import java.net.URI

sealed interface ExternalImportRequest {
    data class Rom(val item: RbPackItem) : ExternalImportRequest
    data class Bios(val item: RbPackItem) : ExternalImportRequest
    data class Pack(
        val name: String,
        val manifestUrl: String? = null,
        val manifest: RbPackManifest? = null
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
    val boxart: String? = null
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
    val boxart: String? = null,
    val snap: String? = null,
    val parts: List<RbPackPart> = emptyList(),
    val set: String? = null
) {
    fun toPackItem() = RbPackItem(
        "rom", console, platform, title, filename, size, url, parts, set,
        boxart = boxart?.takeIf(String::isNotBlank) ?: snap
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

data class ExternalImportProgress(
    val completedItems: Int,
    val totalItems: Int,
    val filename: String,
    val downloadedBytes: Long = 0,
    val totalBytes: Long? = null
)

data class ExternalImportResult(val imported: Int, val skipped: Int, val failed: Int)
