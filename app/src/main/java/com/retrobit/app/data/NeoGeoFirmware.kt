package com.retrobit.app.data

import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/** Geolith looks up files at the root of each archive. */
data class NeoGeoFirmware(
    val mvs: Archive = Archive(),
    val aes: Archive = Archive()
) {
    data class Archive(val bytes: Long = 0, val entries: Set<String> = emptySet())

    private val regions = linkedMapOf("sp-s2.sp1" to "eu", "sp-u2.sp1" to "us", "japan-j3.bin" to "jp", "sp-45.sp1" to "as")
    private val home = linkedMapOf("neo-epo.bin" to "us", "neo-po.bin" to "jp")
    private val common = listOf("000-lo.lo", "sfix.sfix", "sm1.sm1")
    val modes = listOf("mvs", "aes")

    fun missing(mode: String): List<String> {
        val files = if (mode == "aes") aes.entries else mvs.entries
        val requirements = if (mode == "aes") listOf("000-lo.lo") else common
        val absent = requirements.filterNot { it in files }.toMutableList()
        val alternatives = if (mode == "aes") home else regions
        if (alternatives.keys.none { it in files }) {
            absent += alternatives.keys.joinToString(" / ")
        }
        return absent
    }

    val ready = modes.filter { missing(it).isEmpty() }.toSet()

    fun variables(preference: String): Map<String, String> {
        val mode = when (preference) {
            SettingsData.NEOGEO_BIOS_AES -> "aes"
            SettingsData.NEOGEO_BIOS_MVS -> "mvs"
            else -> ready.firstOrNull() ?: "mvs"
        }
        return buildMap {
            put("geolith_system_type", mode)
            when (mode) {
                "aes" -> put("geolith_region", home.entries.firstOrNull { it.key in aes.entries }?.value ?: "us")
                else -> put("geolith_region", regions.entries.firstOrNull { it.key in mvs.entries }?.value ?: "eu")
            }
            put("geolith_memcard", "on")
            put("geolith_settingmode", "off")
            put("geolith_oc", "off")
            put("geolith_sprlimit", "off")
            put("geolith_disable_adpcm_wrap", "off")
        }
    }

    // The ARMv7 core accepts 96/192/288/381, never "off". Preserve the legacy preference
    // representation above and translate at the core boundary.
    internal fun runtimeVariables(preference: String): Map<String, String> =
        variables(preference) + ("geolith_sprlimit" to "96")

    companion object {
        fun read(directory: File) = NeoGeoFirmware(
            inspect(File(directory, "neogeo.zip")), inspect(File(directory, "aes.zip"))
        )

        fun inspect(file: File): Archive {
            if (!file.isFile) return Archive()
            val names = runCatching {
                ZipFile(file).use { zip ->
                    zip.entries().asSequence().filter { !it.isDirectory && it.size > 0L }
                        .map { it.name.lowercase(Locale.ROOT) }.toSet()
                }
            }.getOrDefault(emptySet())
            return Archive(file.length(), names)
        }
    }
}
