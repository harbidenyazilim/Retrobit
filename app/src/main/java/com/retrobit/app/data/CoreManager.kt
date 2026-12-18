package com.retrobit.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale

data class CoreOptionSpec(
    val key: String,
    val titleKey: String,
    val values: List<String>,
    val defaultValue: String,
    val restartRequired: Boolean = false,
    val gpuBaseSize: Int = 0
)

data class BiosStatus(val consoleId: String, val fileName: String, val required: Boolean, val installed: Boolean,
    val recommended: Boolean = false)

data class LibretroCore(
    val consoleId: String,
    val coreName: String,
    val displayName: String,
    val author: String,
    /** ROM extensions routed to this core when a console card spans several cores. */
    val extensions: Set<String> = emptySet(),
    /** Core options exactly as the core declares them (key to value). */
    val variables: Map<String, String> = emptyMap(),
    /** What the bundled binary reports from retro_get_system_info(), or its pinned revision. */
    val version: String = ""
)

/**
 * Cores ship inside the app package as native libraries (jniLibs) and are extracted by the
 * installer into [android.content.pm.ApplicationInfo.nativeLibraryDir]; nothing is downloaded.
 */
class CoreManager internal constructor(
    filesDir: File,
    private val nativeDirectory: File,
    private val openAsset: (String) -> InputStream
) {
    constructor(context: Context) : this(context.filesDir, File(context.applicationInfo.nativeLibraryDir), context.assets::open)

    // Libraries fetched by builds before 1.18.0. Never loaded again; only measured and removable.
    private val legacyDownloads = File(filesDir, "cores")
    val systemDirectory: File = File(filesDir, "system")
    val savesDirectory: File = File(filesDir, "saves")
    @Volatile private var savesRecovered = false
    private val recoveryLock = Any()

    /** Publish completion only after recovery and directory creation, never at entry. */
    fun ensureSavesRecovered() {
        if (savesRecovered) return
        synchronized(recoveryLock) {
            if (savesRecovered) return
            SaveRestoreTransaction.recoverInterruptedRestore(savesDirectory)
            savesDirectory.mkdirs()
            systemDirectory.mkdirs()
            savesRecovered = savesDirectory.isDirectory && systemDirectory.isDirectory
        }
    }

    fun prepareSystemAssets(consoleId: String?) {
        ensureSavesRecovered()
        if (consoleId != "psp") return
        val directory = File(systemDirectory, "PPSSPP")
        val version = File(directory, ".retrobit-assets-version")
        if (version.isFile && version.readText() == "1") return
        directory.mkdirs()
        listOf("compat.ini", "ppge_atlas.zim", "ppge_atlas.meta", "asciifont_atlas.zim", "asciifont_atlas.meta")
            .forEach { name ->
                openAsset("ppsspp/$name").use { input ->
                    File(directory, name).outputStream().use { output -> input.copyTo(output) }
                }
            }
        version.writeText("1")
    }

    /** Dynamic per-session core options chosen from installed system BIOS files and user prefs. */
    fun runtimeInitVariables(
        consoleId: String?,
        settings: SettingsData = SettingsData(),
        userOptions: Map<String, String> = emptyMap(),
        smoothSound: Boolean = settings.smoothSound,
        constrained: Boolean = false,
        performanceMode: String = GamePerformancePolicy.BALANCED,
        // The bundled x86_64 build uses Lightrec and omits ARM dynarec options.
        armDynarec: Boolean = true
    ): Map<String, String> {
        val variables = sessionDefaults(consoleId, settings, smoothSound, constrained, performanceMode).toMutableMap()
        if (consoleId == "ps1" && !armDynarec) {
            variables.keys.removeAll(ARM_DYNAREC_OPTIONS)
        }
        val overrides = settings.consoleCoreOptions[consoleId].orEmpty() + userOptions
        if (overrides.isEmpty() || consoleId == null) return variables
        val options = exposedOptionsFor(consoleId, GpuLimits.maxTextureSize())
        for (spec in options) {
            val value = overrides[spec.key] ?: continue
            if (value !in spec.values) continue
            variables[spec.key] = value
            when (spec.key) {
                "fceumm_overscan_h", "fceumm_overscan_v" -> {
                    val sides = if (spec.key.endsWith("_h")) listOf("left", "right") else listOf("top", "bottom")
                    for (side in sides) variables["${spec.key}_$side"] = if (value == "enabled") "8" else "0"
                }
                "pcsx_rearmed_neon_enhancement_enable" -> variables["pcsx_rearmed_neon_enhancement_tex_adj_v2"] = value
            }
        }
        return variables
    }

    internal fun neoGeoVariables(firmware: NeoGeoFirmware, mode: String): Map<String, String> =
        firmware.runtimeVariables(mode)

    private fun sessionDefaults(
        consoleId: String?,
        settings: SettingsData,
        smoothSound: Boolean,
        constrained: Boolean,
        performanceMode: String
    ): Map<String, String> = when (consoleId) {
        "gb", "gbc" -> mapOf(
            "gambatte_audio_resampler" to "sinc",
            "gambatte_gb_colorization" to "internal",
            "gambatte_gb_internal_palette" to "GB - Pocket",
            "gambatte_gbc_color_correction" to "disabled",
            "gambatte_mix_frames" to "disabled"
        )
        "nes" -> mapOf("fceumm_zapper_mode" to "clightgun")
        "n64" -> buildMap {
            put("mupen64plus-cpucore", "dynamic_recompiler")
            put("mupen64plus-FrameDuping", "True")
            put("mupen64plus-BilinearMode", if (constrained) "standard" else "3point")
            if (constrained) {
                // Quarter the 640x480 pixel count. Retain LOD and framebuffer effects.
                put("mupen64plus-43screensize", "320x240")
                put("mupen64plus-HybridFilter", "False")
                put("mupen64plus-EnableLODEmulation", "True")
                put("mupen64plus-EnableFBEmulation", "True")
            }
        }
        "psp" -> GamePerformancePolicy.variables(performanceMode, constrained)
        "gba" -> mapOf(
            // The pinned mGBA reads a numeric interval via strtol. Audio buffering is
            // handled by LibretroDroid, and the core has no auto_threshold mode.
            "mgba_idle_optimization" to "Remove Known",
            "mgba_frameskip" to "0",
            "mgba_audio_low_pass_filter" to if (smoothSound) "enabled" else "disabled",
            "mgba_audio_low_pass_range" to "60"
        )
        "neogeo" -> neoGeoVariables(NeoGeoFirmware.read(systemDirectory), settings.neogeoBiosMode)
        "ps1" -> mapOf(
            "pcsx_rearmed_memcard2" to "none",
            // Maximum 2D/3D sprite accuracy for PCSX-ReARMed NEON GPU: disables speed hacks and
            // frame skipping that drop or corrupt sprites, and enables tex_adj_v2 when enhanced res is on.
            "pcsx_rearmed_neon_enhancement_enable" to if (settings.ps1EnhancedRes) "enabled" else "disabled",
            "pcsx_rearmed_neon_enhancement_no_main" to "disabled",
            "pcsx_rearmed_neon_enhancement_tex_adj_v2" to if (settings.ps1EnhancedRes) "enabled" else "disabled",
            "pcsx_rearmed_neon_interlace_enable_v2" to "disabled",
            // Auto applies accurate DMA walking to games that need it. Keep I-cache,
            // SMC checks, dithering and the NEON sprite path intact on ARM.
            "pcsx_rearmed_gpu_slow_llists" to if (constrained) "auto" else "enabled",
            "pcsx_rearmed_gpu_thread_rendering" to "disabled",
            "pcsx_rearmed_frameskip_type" to "disabled",
            "pcsx_rearmed_scale_hires" to "disabled",
            "pcsx_rearmed_rgb32_output" to "disabled",
            "pcsx_rearmed_icache_emulation" to "enabled",
            "pcsx_rearmed_exception_emulation" to if (constrained) "disabled" else "enabled",
            "pcsx_rearmed_nosmccheck" to "disabled",
            "pcsx_rearmed_nocompathacks" to "disabled",
            "pcsx_rearmed_gteregsunneeded" to "disabled",
            "pcsx_rearmed_nogteflags" to "disabled",
            "pcsx_rearmed_nolddelay" to "disabled",
            "pcsx_rearmed_nostalls" to "disabled",
            "pcsx_rearmed_dithering" to "enabled",
            "pcsx_rearmed_spu_interpolation" to "gaussian",
            "pcsx_rearmed_spu_reverb" to "enabled",
            "pcsx_rearmed_region" to "auto",
            // PCSX-ReARMed compares this core option case-sensitively.
            "pcsx_rearmed_bios" to if (settings.ps1BiosMode == SettingsData.PS1_BIOS_HLE) "HLE" else "auto"
        )
        else -> emptyMap()
    }

    fun coreFor(consoleId: String?, romName: String? = null): LibretroCore? =
        Companion.coreFor(consoleId, romName)

    fun coreFile(core: LibretroCore): File =
        File(nativeDirectory, "lib${core.coreName}_libretro_android.so")

    fun isAvailable(core: LibretroCore): Boolean = coreFile(core).isFile

    /** A console is ready only when every core behind its card is present in the package. */
    fun installedConsoleIds(): Set<String> =
        CORES.groupBy { it.consoleId }.filterValues { cores -> cores.all(::isAvailable) }.keys

    fun bundledSize(): Long =
        CORES.map(::coreFile).distinct().filter { it.isFile }.sumOf { it.length() }

    fun legacyDownloadsSize(): Long =
        legacyDownloads.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    suspend fun deleteLegacyDownloads() = withContext(Dispatchers.IO) {
        legacyDownloads.listFiles()?.forEach { runCatching { it.delete() } }
    }

    fun installedBiosNames(): List<String> =
        systemDirectory.listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.length() > 0L && !it.name.startsWith(".") }
            ?.map { it.name }
            ?.sorted()
            ?.toList()
            ?: emptyList()

    // Same size and two alternative signatures as PCSX-ReARMed frontend/libretro.c try_use_bios.
    internal fun isPs1Bios(file: File): Boolean {
        if (file.length() != 512L * 1024 || file.name.contains("unirom", ignoreCase = true)) return false
        return runCatching {
            java.io.RandomAccessFile(file, "r").use { input ->
                input.seek(1)
                if (input.readInt() == 0x00083c3f) return@use true
                input.seek(0x12c)
                val magic = "PS compatible".toByteArray(Charsets.US_ASCII)
                val actual = ByteArray(magic.size)
                input.readFully(actual)
                actual.contentEquals(magic)
            }
        }.getOrDefault(false)
    }

    fun hasPs1Bios(): Boolean = installedBiosNames().any { isPs1Bios(File(systemDirectory, it)) }

    fun biosChecklist(
        installedNames: List<String> = installedBiosNames(),
        firmware: NeoGeoFirmware = NeoGeoFirmware.read(systemDirectory)
    ): List<BiosStatus> {
        val installed = installedNames.map { it.lowercase(Locale.ROOT) }.toSet()
        val ps1Names = installedNames.filter { isPs1Bios(File(systemDirectory, it)) }
        val knownLower = KNOWN_BIOS.map { it.lowercase(Locale.ROOT) }.toSet()
        val base = KNOWN_BIOS.map { name ->
            val lower = name.lowercase(Locale.ROOT)
            val console = when {
                lower.startsWith("scph") || lower == "psxonpsp660.bin" -> "ps1"
                lower.startsWith("gba_") -> "gba"
                lower == "gb_bios.bin" || lower == "gbc_bios.bin" -> "gb"
                lower.startsWith("dsp") -> "snes"
                lower.endsWith(".zip") -> "neogeo"
                else -> "genesis"
            }
            BiosStatus(
                consoleId = console,
                fileName = name,
                required = lower == "neogeo.zip",
                installed = when (lower) {
                    "neogeo.zip" -> "mvs" in firmware.ready
                    "aes.zip" -> "aes" in firmware.ready
                    else -> if (console == "ps1") ps1Names.any { it.equals(lower, true) } else lower in installed
                },
                recommended = console == "ps1"
            )
        }
        return base + ps1Names.filterNot { it.lowercase(Locale.ROOT) in knownLower }
            .map { BiosStatus("ps1", it, required = false, installed = true, recommended = true) }
    }

    fun deleteBios(fileName: String): Boolean {
        if (sanitizeBiosName(fileName) != fileName || ':' in fileName || '\u0000' in fileName) return false
        val file = File(systemDirectory, fileName)
        return file.isFile && !java.nio.file.Files.isSymbolicLink(file.toPath()) && file.delete()
    }

    suspend fun importBiosUris(context: Context, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        systemDirectory.mkdirs()
        var imported = 0
        for (uri in uris) {
            val rawName = queryDisplayName(context, uri)?.trim().orEmpty()
            val safeName = sanitizeBiosName(rawName) ?: continue
            val canonical = KNOWN_BIOS.firstOrNull { it.equals(safeName, ignoreCase = true) }
                ?: safeName.takeIf { it.endsWith(".bin", ignoreCase = true) } ?: continue
            val bytes = readCappedBytes(context, uri, MAX_BIOS_BYTES) ?: continue
            if (bytes.isEmpty()) continue
            val target = File(systemDirectory, canonical)
            val saved = runCatching {
                AtomicFiles.write(target) { it.write(bytes) }
                true
            }.getOrDefault(false)
            if (saved) imported++
        }
        imported
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun sanitizeBiosName(raw: String): String? {
        val candidate = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (candidate.isEmpty() || candidate == "." || candidate == ".." || candidate.startsWith(".")) return null
        if (".." in candidate || '/' in candidate || '\\' in candidate) return null
        return candidate
    }

    private fun readCappedBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return@runCatching null
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }.getOrNull()

    companion object {
        private val ARM_DYNAREC_OPTIONS = setOf(
            "pcsx_rearmed_nosmccheck", "pcsx_rearmed_nocompathacks", "pcsx_rearmed_gteregsunneeded",
            "pcsx_rearmed_nogteflags", "pcsx_rearmed_nolddelay"
        )

        val RESTART_ONLY_VARIABLES: Set<String> = setOf(
            "ppsspp_internal_resolution", "ppsspp_texture_scaling_level", "ppsspp_cpu_core",
            "pcsx_rearmed_neon_enhancement_enable", "mupen64plus-43screensize", "mupen64plus-cpucore"
        )

        fun maxFastForwardSpeed(consoleId: String): Int = when (consoleId) {
            "n64" -> 6
            "psp" -> 4
            else -> 8
        }

        private fun option(key: String, default: String, vararg others: String, gpuBaseSize: Int = 0) =
            CoreOptionSpec(key, "setting_" + key.lowercase(Locale.ROOT).replace('-', '_'),
                listOf(default) + others, default, key in RESTART_ONLY_VARIABLES, gpuBaseSize)

        private val optionsByConsole = mapOf(
            "gb" to listOf(
                option("gambatte_audio_resampler", "sinc", "cc"),
                option("gambatte_gb_colorization", "internal", "disabled", "auto", "GBC", "SGB", "custom"),
                option("gambatte_gb_internal_palette", "GB - Pocket", "GB - DMG", "GB - Light", "GBC - Dark Green"),
                option("gambatte_gbc_color_correction", "disabled", "GBC only", "always"),
                option("gambatte_mix_frames", "disabled", "mix", "lcd_ghosting", "lcd_ghosting_fast")
            ),
            "gba" to listOf(
                option("mgba_audio_low_pass_filter", "enabled", "disabled"),
                option("mgba_audio_low_pass_range", "60", *(5..95 step 5).filter { it != 60 }.map(Int::toString).toTypedArray()),
                option("mgba_solar_sensor_level", "0", "sensor", *(1..10).map(Int::toString).toTypedArray()),
                option("mgba_interframe_blending", "OFF", "mix", "lcd_ghosting", "lcd_ghosting_fast"),
                option("mgba_color_correction", "OFF", "GBA")
            ),
            "nes" to listOf(
                option("fceumm_zapper_mode", "clightgun", "stlightgun", "touchscreen", "mouse"),
                option("fceumm_overscan_h", "disabled", "enabled"),
                option("fceumm_overscan_v", "enabled", "disabled"),
                option("fceumm_nospritelimit", "disabled", "enabled")
            ),
            "n64" to listOf(
                option("mupen64plus-43screensize", "640x480", "320x240", "960x720", "1280x960", "1440x1080",
                    "1600x1200", "1920x1440", "2240x1680", "2560x1920", "2880x2160", "3200x2400",
                    "3520x2640", "3840x2880", gpuBaseSize = 320),
                option("mupen64plus-cpucore", "dynamic_recompiler", "cached_interpreter", "pure_interpreter"),
                option("mupen64plus-FrameDuping", "True", "False"),
                option("mupen64plus-BilinearMode", "3point", "standard"),
                option("mupen64plus-pak1", "memory", "rumble", "none", "transfer"),
                option("mupen64plus-pak2", "none", "memory", "rumble", "transfer")
            ),
            "ps1" to listOf(option("pcsx_rearmed_neon_enhancement_enable", "disabled", "enabled")),
            "psp" to listOf(
                option("ppsspp_internal_resolution", "480x272", *(2..10).map { "${480 * it}x${272 * it}" }.toTypedArray(),
                    gpuBaseSize = 480),
                option("ppsspp_texture_scaling_level", "disabled", "2x", "3x", "4x", "5x", gpuBaseSize = 512),
                option("ppsspp_cpu_core", "JIT", "IR JIT", "Interpreter")
            )
        )

        fun exposedOptionsFor(
            consoleId: String,
            maxTextureSize: Int = 4096,
            constrained: Boolean = false
        ): List<CoreOptionSpec> =
            optionsByConsole[if (consoleId == "gbc") "gb" else consoleId].orEmpty().mapNotNull { option ->
                val spec = when {
                    constrained && option.key == "mupen64plus-43screensize" -> option.copy(defaultValue = "320x240")
                    constrained && option.key == "mupen64plus-BilinearMode" -> option.copy(defaultValue = "standard")
                    else -> option
                }
                if (spec.gpuBaseSize == 0) return@mapNotNull spec
                val allowed = spec.values.filter { value ->
                    val width = when {
                        value == "disabled" -> 0
                        value.endsWith('x') -> value.dropLast(1).toInt() * spec.gpuBaseSize
                        else -> value.substringBefore('x').toInt()
                    }
                    width <= maxTextureSize
                }
                if (allowed.isEmpty()) null else spec.copy(values = allowed,
                    defaultValue = spec.defaultValue.takeIf { it in allowed } ?: allowed.first())
            }

        private const val MAX_BIOS_BYTES = 16 * 1024 * 1024

        val KNOWN_BIOS: List<String> = listOf(
            "scph101.bin", "psxonpsp660.bin", "scph5500.bin", "scph5501.bin", "scph5502.bin", "scph1001.bin", "scph7001.bin",
            "gba_bios.bin", "gb_bios.bin", "gbc_bios.bin",
            "bios_MD.bin", "bios_E.sms", "bios_U.sms", "bios.gg",
            "dsp1.program.rom", "dsp1.data.rom", "dsp1b.program.rom", "dsp1b.data.rom",
            "aes.zip", "neogeo.zip", "neocd.zip", "neocdz.zip"
        )

        fun isKnownBiosFileName(fileName: String): Boolean {
            val name = fileName.substringAfterLast('/').substringAfterLast('\\').trim().lowercase(Locale.ROOT)
            return KNOWN_BIOS.any { it.equals(name, ignoreCase = true) }
        }
        /** LibretroDroid bridge version this package was built against. */
        const val RUNTIME_VERSION = "0.14.0"

        /**
         * Versions are read from the bundled sources: the library_version each core reports,
         * or the pinned upstream revision where the build injects no tag (PPSSPP generates its
         * own describe string, and Geolith ships as an unverified Buildbot prebuilt).
         */
        val CORES: List<LibretroCore> = listOf(
            LibretroCore("nes", "fceumm", "FCEUmm", "Libretro", version = "(SVN) 8997c2b"),
            LibretroCore("snes", "bsnes_mercury_performance_openipl", "bsnes-mercury Performance", "Libretro / bsnes-mercury", version = "v094 (Performance) 79d7f9d"),
            LibretroCore("n64", "mupen64plus_next_gles3", "Mupen64Plus-Next", "Mupen64Plus", version = "3.0-GLES3 15bada8"),
            LibretroCore("gb", "gambatte", "Gambatte", "Gambatte Team", version = "v0.5.0-netlink 77f2567"),
            LibretroCore("gba", "mgba", "mGBA", "mGBA Team", version = "0.11.0 6c062d140"),
            // This route is cartridge-only. BlastEm's auto detector also accepts audio-only media
            // and other machines. Its "gen" value selects the Mega Drive VDP explicitly.
            LibretroCore("genesis", "blastem", "BlastEm", "BlastEm Team",
                variables = mapOf("blastem_system_type" to "gen"), version = "1.0.1-pre 1935a96"),
            LibretroCore("genesis", "gearsystem", "Gearsystem", "Ignacio Sanchez", extensions = setOf("sms", "gg", "sg"), version = "3.9.25-11-gf61994f"),
            LibretroCore("ps1", "pcsx_rearmed", "PCSX-ReARMed", "PCSX-ReARMed Team", version = "r26 7b0e8f8f"),
            LibretroCore("psp", "ppsspp", "PPSSPP", "PPSSPP Team", version = "rev 1cd06ff"),
            LibretroCore("neogeo", "geolith", "Geolith", "Geolith Team", version = "Buildbot prebuilt, revision unverified")
        )

        /** An extension-specific core wins; otherwise the console's general core runs the ROM. */
        fun coreFor(consoleId: String?, romName: String? = null): LibretroCore? {
            val candidates = CORES.filter { it.consoleId == consoleId }
            val extension = romName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
            return candidates.firstOrNull { extension.isNotEmpty() && extension in it.extensions }
                ?: candidates.firstOrNull { it.extensions.isEmpty() }
        }
    }
}
