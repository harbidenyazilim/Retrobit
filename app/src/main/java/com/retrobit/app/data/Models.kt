package com.retrobit.app.data

import kotlinx.serialization.Serializable

@Serializable
data class CatalogGame(
    val id: String,
    val title: String,
    val titleTr: String? = null,
    val consoleId: String,
    val year: Int = 0,
    val developer: String = "",
    val genre: String = "action",
    val players: String = "1",
    val rating: Double = 4.5,
    val descEn: String = "",
    val descTr: String = "",
    val wiki: String? = null,
    val cover: String? = null,
    val featured: Boolean = false
) {
    fun localizedDescription(isTr: Boolean): String =
        if (isTr && descTr.isNotBlank()) descTr else descEn
}

@Serializable
data class LibraryGame(
    val id: String,
    val title: String,
    val consoleId: String,
    val filePath: String,
    val addedAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0L,
    val playCount: Int = 0,
    val catalogId: String? = null,
    val coverUrl: String? = null,
    val fileName: String = "",
    /** Zip entry that has to be unpacked before the core can load it. Null when the ROM loads directly. */
    val pendingEntry: String? = null,
    /** Where pendingEntry was last unpacked to, so a repeat launch skips the extraction. */
    val unpackedPath: String? = null,
    /** Total seconds this ROM has actually spent on screen, stored on the device only. */
    val playSeconds: Long = 0L
) {
    fun isFavorite(favorites: Set<String>): Boolean =
        (catalogId != null && favorites.contains("catalog:$catalogId")) ||
            favorites.contains("lib:$id")

    /** Only the explicit "(TR)" release tag counts; language guesses would mislabel games. */
    val isTurkishRelease: Boolean
        get() = listOf(title, fileName, pendingEntry.orEmpty()).any { it.contains("(TR)", ignoreCase = true) }

    val isCloudRom: Boolean
        get() = pendingEntry?.startsWith(CLOUD_ROM_PREFIX) == true

    companion object {
        const val CLOUD_ROM_PREFIX = "__CLOUD_ROM__:"
    }
}

data class ConsoleInfo(
    val id: String,
    val name: String,
    val trName: String,
    val shortName: String,
    val color: Long,
    val glyph: String,
    val extensions: List<String>,
    val libretroSystem: String?,
    val cores: List<String>,
    val descEn: String,
    val descTr: String,
    val year: Int = 0,
    val maker: String = "",
    val descEs: String = "",
    val descPtBr: String = "",
    val descDe: String = "",
    val descFr: String = "",
    val descJa: String = "",
    val descIt: String = ""
) {
    fun localizedName(isTr: Boolean) = if (isTr) trName else name
    fun localizedDescription(language: String) = when (language.lowercase()) {
        SettingsData.LANGUAGE_TR -> descTr
        SettingsData.LANGUAGE_ES -> descEs.ifBlank { descEn }
        "pt", "pt-br" -> descPtBr.ifBlank { descEn }
        SettingsData.LANGUAGE_DE -> descDe.ifBlank { descEn }
        SettingsData.LANGUAGE_FR -> descFr.ifBlank { descEn }
        SettingsData.LANGUAGE_JA -> descJa.ifBlank { descEn }
        SettingsData.LANGUAGE_IT -> descIt.ifBlank { descEn }
        else -> descEn
    }
}

@Serializable
data class GameDisplayPrefs(
    val shader: String? = null,
    val performance: GamePerformancePrefs? = null,
    val screenSize: String? = null,
    val smoothSound: Boolean? = null,
    val ps1EnhancedRes: Boolean? = null,
    val coreOptions: Map<String, String> = emptyMap()
)

@Serializable
data class GamepadPrefs(
    val layout: String = SettingsData.GAMEPAD_XBOX,
    val mapping: Map<Int, Int> = emptyMap(),
    val deadzone: Float? = null,
    val analogCurve: String? = null,
    val invertLeftX: Boolean? = null,
    val invertLeftY: Boolean? = null,
    val invertRightX: Boolean? = null,
    val invertRightY: Boolean? = null,
    val consolePreset: String? = null,
    val turboKeys: Set<Int> = emptySet(),
    val turboRateHz: Int? = null,
    val swapDpadRightAnalog: Boolean = false
)

/** Console application clears only the supplied console's stable library ids. */
fun gamepadOverridesAfterConsoleApply(
    overrides: Map<String, GamepadPrefs>,
    gameIds: Collection<String>
): Map<String, GamepadPrefs> = overrides - gameIds.toSet()

/** Metadata is captured on IO; revalidation rejects replaced/disappearing files, not just empty ones. */
data class StartupSnapshot(val path: String, val modified: Long, val size: Long) {
    fun read(): ByteArray {
        val file = java.io.File(path)
        check(file.isFile && file.length() == size && file.lastModified() == modified && size > 0)
        val bytes = file.readBytes()
        check(bytes.size.toLong() == size && file.lastModified() == modified)
        return bytes
    }
}

data class StartupProgress(val snapshot: StartupSnapshot?, val sram: StartupSnapshot?) {
    val canResume: Boolean get() = snapshot != null || sram != null
}

/** Call on IO. Include legacy slot 1 even when the modern slot also exists. Never delete saves. */
fun scanStartupProgress(directory: java.io.File, gameId: String): StartupProgress {
    fun metadata(file: java.io.File): StartupSnapshot? =
        file.takeIf { it.isFile && it.length() > 0 }?.let {
            StartupSnapshot(it.absolutePath, it.lastModified(), it.length())
        }
    val files = if (!directory.exists()) emptyArray() else directory.listFiles()
        ?: throw java.io.IOException("Cannot list save directory")
    val candidates = files.filter {
        it.name == "${gameId}_auto.state" || it.name == "$gameId.state" ||
            (it.name.startsWith("${gameId}_slot") && it.name.endsWith(".state") &&
                it.name.removePrefix("${gameId}_slot").removeSuffix(".state")
                    .toIntOrNull()?.let { slot -> slot > 0 } == true)
    }.mapNotNull(::metadata)
    return StartupProgress(
        candidates.sortedWith(compareByDescending<StartupSnapshot> { it.modified }.thenBy { it.path })
            .firstOrNull(),
        metadata(java.io.File(directory, "$gameId.srm"))
    )
}

/** One restore attempt per surface; failed restores never authorize recovery/SRAM writes. */
class StartupRestoreGate {
    var attempted: Boolean = false
        private set
    var writesAllowed: Boolean = false
        private set
    fun begin(): Boolean {
        if (attempted) return false
        attempted = true
        return true
    }
    fun complete(success: Boolean) { writesAllowed = success }
}

data class SettingsData(
    val language: String = LANGUAGE_SYSTEM,
    val theme: String = THEME_DUSK,
    val materialPalette: String = PALETTE_ORION,
    val defaultEmulator: String = "",
    val playerMode: String = PLAYER_INTERNAL,
    val onboardingDone: Boolean = false,
    /** The branded intro clip plays once on first launch; About can replay it on demand. */
    val introShown: Boolean = false,
    val layoutMode: String = LAYOUT_AUTO,
    val defaultShader: String = SHADER_AUTO,
    val gamepadLayout: String = GAMEPAD_XBOX,
    val gamepadCustomMapping: Map<Int, Int> = emptyMap(),
    val gamepadGameOverrides: Map<String, GamepadPrefs> = emptyMap(),
    val gamepadConsoleOverrides: Map<String, GamepadPrefs> = emptyMap(),
    /** InputDevice descriptor -> GAMEPAD_XBOX/GAMEPAD_NINTENDO; absent follows game/console prefs. */
    val gamepadDeviceLayouts: Map<String, String> = emptyMap(),
    val gamepadDeviceBindings: Map<String, Map<String, Int>> = emptyMap(),
    /** InputDevice descriptor -> fixed player seat (1..4); absent seats are assigned automatically. */
    val gamepadDevicePlayers: Map<String, Int> = emptyMap(),
    val gamepadDeadzone: Float = 0.12f,
    val gamepadAnalogCurve: String = "linear",
    val gamepadTriggerThreshold: Float = 0.45f,
    val gamepadInvertLeftX: Boolean = false,
    val gamepadInvertLeftY: Boolean = false,
    val gamepadInvertRightX: Boolean = false,
    val gamepadInvertRightY: Boolean = false,
    val gamepadRumbleEnabled: Boolean = true,
    val gamepadRumbleStrength: Float = 1.0f,
    val gamepadTurboRateHz: Int = 10,
    val gamepadTurboKeys: Set<Int> = emptySet(),
    val gamepadConsolePresets: Map<String, String> = emptyMap(),
    val gamepadPauseOnDisconnect: Boolean = true,
    val keyboardPlayerEnabled: Boolean = true,
    val gameDisplayOverrides: Map<String, GameDisplayPrefs> = emptyMap(),
    val supporterUnlocked: Boolean = false,
    val supporterSource: String = "",
    val supporterViaCloudPass: Boolean = false,
    val supporterName: String = "",
    val supporterListed: Boolean = false,
    val libraryShelf: Boolean = true,
    val coverSize: String = COVER_MEDIUM,
    val customCovers: Map<String, String> = emptyMap(),
    val attractMode: Boolean = false,
    val uiScanlines: Boolean = true,
    val retroThemeTest: Boolean = true,
    val coolAnimations: Boolean = true,
    val disabledUiEffects: Set<String> = emptySet(),
    val supporterAmbientFx: Boolean = true,
    val consoleBackdrops: Map<String, String> = emptyMap(),
    val randomBackdropOnLaunch: Boolean = false,
    val uiSounds: Boolean = true,
    val autoSaveState: Boolean = true,
    val startupBehavior: String = STARTUP_RESUME,
    val librarySort: String = SORT_DEFAULT,
    val consoleSort: String = CONSOLE_SORT_YEAR,
    val consoleCustomOrder: List<String> = emptyList(),
    val customCatalogSources: List<com.retrobit.app.data.external.CustomCatalogSource> = emptyList(),
    val allowExternalLocalNetwork: Boolean = false,
    val hideEmptyConsoles: Boolean = false,
    val showGameCorner: Boolean = true,
    val touchSize: String = TOUCH_SIZE_MEDIUM,
    val touchOpacity: String = TOUCH_OPACITY_HIGH,
    val touchHaptics: Boolean = true,
    val touchFloatingDpad: Boolean = false,
    val phonePadFloatingDpad: Boolean = true,
    val phonePadAutoFallback: Boolean = true,
    val phonePadLastHost: String = "",
    val phonePadLastCode: String = "",
    val touchHapticsRelease: Boolean = false,
    val portraitFill: String = FILL_GRADIENT,
    val touchTheme: String = TOUCH_THEME_CONSOLE,
    val touchConsoleThemes: Map<String, String> = emptyMap(),
    val touchSensitivity: String = TOUCH_SENS_HIGH,
    val touchLayoutPresets: Map<String, String> = emptyMap(),
    val touchLayouts: Map<String, TouchConsoleLayout> = emptyMap(),
    val phonePadMethod: String = PhonePadConnectionMethod.DEFAULT.storedValue,
    val phonePadLayouts: Map<String, TouchConsoleLayout> = emptyMap(),
    val miniGameHighScores: Map<String, Int> = emptyMap(),
    val ps1BiosMode: String = PS1_BIOS_AUTO,
    val neogeoBiosMode: String = NEOGEO_BIOS_AUTO,
    val confirmExit: Boolean = true,
    val screenSize: String = SCREEN_SIZE_ORIGINAL,
    val viewportAlignment: String = VIEWPORT_CENTER,
    val smoothSound: Boolean = true,
    val ffAudioMode: Int = FF_AUDIO_CLASSIC,
    val lastFastForwardSpeed: Int = 2,
    val consoleCoreOptions: Map<String, Map<String, String>> = emptyMap(),
    val consoleDisplayPrefs: Map<String, GameDisplayPrefs> = emptyMap(),
    val reviewPlaySessions: Int = 0,
    val reviewPromptCount: Int = 0,
    val reviewLastPromptMs: Long = 0L,
    val reviewPendingPrompt: Boolean = false
) {
    val supporterPackPurchased: Boolean
        get() = supporterUnlocked && supporterSource == SUPPORTER_SOURCE_PLAY

    internal fun withCloudPass(active: Boolean): SettingsData =
        if (active && !supporterUnlocked) copy(supporterUnlocked = true, supporterViaCloudPass = true)
        else this

    fun touchThemeFor(consoleId: String): String = if (supporterUnlocked) touchConsoleThemes[consoleId] ?: touchTheme else TOUCH_THEME_MINIMAL

    fun touchPreset(consoleId: String): String = touchLayoutPresets[consoleId] ?: TOUCH_PRESET_CLASSIC

    fun touchLayout(consoleId: String, portrait: Boolean): TouchOrientationLayout =
        touchLayouts[consoleId]?.orientation(portrait) ?: TouchOrientationLayout()

    fun phonePadLayout(consoleId: String, variant: String, navigation: Boolean, portrait: Boolean): TouchOrientationLayout =
        phonePadLayouts[PhonePadLayoutStore.key(consoleId, variant, navigation)]?.orientation(portrait)?.forPhonePad()
            ?: TouchOrientationLayout()

    fun effectiveGamepad(gameId: String, consoleId: String): GamepadPrefs =
        gamepadGameOverrides[gameId] ?: gamepadConsoleOverrides[consoleId]
        ?: GamepadPrefs(gamepadLayout, gamepadCustomMapping)

    fun effectiveConsolePreset(gameId: String, consoleId: String): String =
        gamepadGameOverrides[gameId]?.consolePreset
            ?: gamepadConsoleOverrides[consoleId]?.consolePreset
            ?: gamepadConsolePresets[consoleId]
            ?: com.retrobit.app.ui.components.GamepadProfiles.defaultPresetForConsole(consoleId)

    fun effectiveAnalogTuning(gameId: String, consoleId: String): com.retrobit.app.ui.components.AnalogTuning {
        val g = gamepadGameOverrides[gameId]
        val c = gamepadConsoleOverrides[consoleId]
        return com.retrobit.app.ui.components.AnalogTuning(
            deadzone = g?.deadzone ?: c?.deadzone ?: gamepadDeadzone,
            curve = g?.analogCurve ?: c?.analogCurve ?: gamepadAnalogCurve,
            triggerThreshold = gamepadTriggerThreshold,
            invertLeftX = g?.invertLeftX ?: c?.invertLeftX ?: gamepadInvertLeftX,
            invertLeftY = g?.invertLeftY ?: c?.invertLeftY ?: gamepadInvertLeftY,
            invertRightX = g?.invertRightX ?: c?.invertRightX ?: gamepadInvertRightX,
            invertRightY = g?.invertRightY ?: c?.invertRightY ?: gamepadInvertRightY
        )
    }

    fun effectiveTurboKeys(gameId: String, consoleId: String): Set<Int> {
        val g = gamepadGameOverrides[gameId]
        val c = gamepadConsoleOverrides[consoleId]
        return when {
            g != null -> g.turboKeys
            c != null -> c.turboKeys
            else -> gamepadTurboKeys
        }
    }

    fun effectiveTurboRateHz(gameId: String, consoleId: String): Int =
        (gamepadGameOverrides[gameId]?.turboRateHz
            ?: gamepadConsoleOverrides[consoleId]?.turboRateHz
            ?: gamepadTurboRateHz).coerceIn(5, 20)

    /** Older builds stored the ThemeMode enum name; map it to the new theme ids. */
    val themeId: String
        get() = when (theme) {
            "System" -> THEME_SYSTEM
            "Dark" -> THEME_DARK
            "Light" -> THEME_LIGHT
            else -> theme
        }

    val effectiveShader: String
        get() = if (!supporterUnlocked && defaultShader in SUPPORTER_SHADERS) SHADER_DEFAULT else defaultShader

    val saveSlots: Int
        get() = if (supporterUnlocked) SUPPORTER_SLOTS else FREE_SLOTS

    val effectiveCoverSize: String
        get() = if (supporterUnlocked) coverSize else COVER_MEDIUM

    val effectiveLibraryShelf: Boolean
        get() = supporterUnlocked && libraryShelf

    val effectiveTheme: String
        get() = if (!supporterUnlocked && themeId in SUPPORTER_THEMES) THEME_DARK else themeId

    val effectiveMaterialPalette: String
        get() = if (supporterUnlocked) materialPalette else PALETTE_ORION

    /**
     * The console-themed frontend look is a supporter perk; the test flag previews it pre-release.
     * Supporters can still choose the simple look, so the stored preference decides once unlocked.
     */
    val retroTheme: Boolean
        get() = supporterUnlocked && retroThemeTest

    val effectiveAmbientFx: Boolean
        get() = supporterUnlocked && retroTheme && supporterAmbientFx && coolAnimations

    fun backdropFor(consoleId: String?): String {
        if (!supporterUnlocked || consoleId == null) return BACKDROP_DEFAULT
        if (randomBackdropOnLaunch) {
            val pool = buildList {
                addAll(BACKDROP_PRESETS)
                consoleBackdrops[consoleId]
                    ?.takeIf { it.startsWith(BACKDROP_CUSTOM_PREFIX) }
                    ?.let { add(it) }
            }
            return SessionBackdropRoll.pick(consoleId, pool)
        }
        return consoleBackdrops[consoleId] ?: if (consoleId == "psp") BACKDROP_ART1 else BACKDROP_DEFAULT
    }

    /** Whether the individual effect preference is enabled, independent of the master switch. */
    internal fun isEffectEnabled(effect: UiEffect): Boolean =
        effect.key !in disabledUiEffects

    /** Motion follows the single "Havalı animasyonlar" switch; anyone can turn it off for calm UI. */
    internal fun animates(effect: UiEffect): Boolean =
        coolAnimations && isEffectEnabled(effect)

    val reducedMotion: Boolean
        get() = !coolAnimations

    companion object {
        const val SCREEN_SIZE_ORIGINAL = "original"
        const val SCREEN_SIZE_STRETCH = "stretch"
        const val SCREEN_SIZE_4_3 = "4_3"
        const val SCREEN_SIZE_16_9 = "16_9"
        const val SCREEN_SIZE_3_2 = "3_2"
        const val SCREEN_SIZE_1_1 = "1_1"
        const val VIEWPORT_TOP = "top"
        const val VIEWPORT_CENTER = "center"
        const val VIEWPORT_BOTTOM = "bottom"
        const val FF_AUDIO_KEEP_PITCH = 0
        const val FF_AUDIO_CLASSIC = 1
        const val FF_AUDIO_MUTE = 2

        const val LANGUAGE_SYSTEM = "system"
        const val LANGUAGE_EN = "en"
        const val LANGUAGE_TR = "tr"
        const val LANGUAGE_ES = "es"
        const val LANGUAGE_PT_BR = "pt-BR"
        const val LANGUAGE_DE = "de"
        const val LANGUAGE_FR = "fr"
        const val LANGUAGE_JA = "ja"
        const val LANGUAGE_IT = "it"
        const val PLAYER_INTERNAL = "internal"
        const val PLAYER_EXTERNAL = "external"
        const val STARTUP_RESUME = "resume"
        const val STARTUP_FRESH = "fresh"
        const val STARTUP_ASK = "ask"
        const val LAYOUT_AUTO = "auto"
        const val LAYOUT_PHONE = "phone"
        const val LAYOUT_TABLET = "tablet"
        const val LAYOUT_TV = "tv"

        const val SHADER_AUTO = "auto"
        const val SHADER_DEFAULT = "default"
        const val SHADER_CRT = "crt"
        const val SHADER_LCD = "lcd"
        const val SHADER_SHARP = "sharp"
        const val SHADER_APERTURE = "aperture"
        const val SHADER_SCANLINE = "scanline"
        const val SHADER_DOTMATRIX = "dotmatrix"
        const val SHADER_GHOST = "ghost"

        val FREE_SHADERS = listOf(SHADER_AUTO, SHADER_DEFAULT, SHADER_CRT, SHADER_LCD, SHADER_SHARP)

        fun automaticShader(consoleId: String, romName: String, constrained: Boolean = false): String = when {
            constrained -> SHADER_DEFAULT
            consoleId == "gb" || consoleId == "gba" -> SHADER_LCD
            consoleId == "psp" -> SHADER_SHARP
            consoleId == "genesis" && romName.endsWith(".gg", ignoreCase = true) -> SHADER_LCD
            else -> SHADER_CRT
        }

        val SUPPORTER_SHADERS = listOf(
            SHADER_APERTURE, SHADER_SCANLINE, SHADER_DOTMATRIX, SHADER_GHOST
        )

        const val GAMEPAD_NINTENDO = "nintendo"
        const val GAMEPAD_XBOX = "xbox"
        const val GAMEPAD_CUSTOM = "custom"

        const val THEME_SYSTEM = "system"
        const val THEME_DARK = "dark"
        const val THEME_DUSK = "dusk"
        const val THEME_LIGHT = "light"
        const val THEME_OLED = "oled"
        const val THEME_AMBER = "amber"
        const val THEME_GREEN = "green"
        const val THEME_NINTENDO = "theme_nintendo"
        const val THEME_SEGA = "theme_sega"
        const val THEME_PSX = "theme_psx"

        const val PALETTE_ORION = "indigo"
        val FREE_THEMES = listOf(THEME_SYSTEM, THEME_DUSK, THEME_DARK, THEME_LIGHT)
        val SUPPORTER_THEMES = listOf(
            THEME_OLED, THEME_AMBER, THEME_GREEN,
            THEME_NINTENDO, THEME_SEGA, THEME_PSX
        )

        const val COVER_SMALL = "s"
        const val COVER_MEDIUM = "m"
        const val COVER_LARGE = "l"

        const val TOUCH_SIZE_SMALL = "s"
        const val TOUCH_SIZE_MEDIUM = "m"
        const val TOUCH_SIZE_LARGE = "l"
        const val TOUCH_SIZE_XLARGE = "xl"
        const val TOUCH_OPACITY_LOW = "low"
        const val TOUCH_OPACITY_MEDIUM = "medium"
        const val TOUCH_OPACITY_HIGH = "high"
        const val TOUCH_THEME_CONSOLE = "console"
        const val TOUCH_THEME_CONSOLE2 = "console2"
        const val TOUCH_THEME_MINIMAL = "minimal"
        const val TOUCH_THEME_ARCADE = "arcade"
        const val TOUCH_THEME_NEON = "neon"
        const val TOUCH_THEME_MATTE = "matte"
        val TOUCH_SKINS = listOf(
            TOUCH_THEME_CONSOLE, TOUCH_THEME_CONSOLE2, TOUCH_THEME_ARCADE, TOUCH_THEME_NEON, TOUCH_THEME_MATTE, TOUCH_THEME_MINIMAL
        )
        const val NEOGEO_BIOS_AUTO = "auto"
        const val NEOGEO_BIOS_AES = "aes"
        const val NEOGEO_BIOS_MVS = "mvs"
        const val PS1_BIOS_AUTO = "auto"
        const val PS1_BIOS_HLE = "hle"

        fun normalizeNeoGeoBios(mode: String?): String = when (mode) {
            NEOGEO_BIOS_AES, NEOGEO_BIOS_MVS -> mode
            else -> NEOGEO_BIOS_AUTO
        }

        fun normalizePs1Bios(mode: String?): String =
            if (mode == PS1_BIOS_HLE) PS1_BIOS_HLE else PS1_BIOS_AUTO
        const val TOUCH_SENS_NORMAL = "normal"
        const val TOUCH_SENS_HIGH = "high"
        const val FILL_GRADIENT = "gradient"
        const val FILL_BLUR = "blur"
        const val FILL_BLACK = "black"
        const val TOUCH_SENS_MAX = "max"
        const val TOUCH_PRESET_CLASSIC = "classic"
        const val TOUCH_PRESET_MIRROR = "mirror"
        const val TOUCH_PRESET_INSET = "inset"
        const val TOUCH_PRESET_RADIAL = "radial"
        const val TOUCH_PRESET_ARCADE4 = "arcade4"
        const val TOUCH_PRESET_ARCADE6 = "arcade6"

        val TOUCH_PRESETS = setOf(
            TOUCH_PRESET_CLASSIC, TOUCH_PRESET_MIRROR, TOUCH_PRESET_INSET,
            TOUCH_PRESET_RADIAL, TOUCH_PRESET_ARCADE4, TOUCH_PRESET_ARCADE6
        )

        const val FREE_SLOTS = 2
        const val SUPPORTER_SLOTS = 5

        const val SORT_RECENT = "recent"
        const val SORT_TITLE = "title"
        const val SORT_PLAYTIME = "playtime"

        /** No active sort: favorites lead, then title. */
        const val SORT_DEFAULT = "default"

        const val CONSOLE_SORT_COUNT = "count"
        const val CONSOLE_SORT_YEAR = "year"
        const val CONSOLE_SORT_NAME = "name"
        const val CONSOLE_SORT_CUSTOM = "custom"
        val CONSOLE_SORTS = listOf(
            CONSOLE_SORT_COUNT, CONSOLE_SORT_YEAR, CONSOLE_SORT_NAME, CONSOLE_SORT_CUSTOM
        )

        const val SUPPORTER_SOURCE_PLAY = "play"
        const val SUPPORTER_SOURCE_TEST = "test"

        internal fun acceptsSupporterSource(source: String?, testing: Boolean): Boolean =
            source == SUPPORTER_SOURCE_PLAY || (testing && source == SUPPORTER_SOURCE_TEST)

        const val BACKDROP_DEFAULT = "default"
        const val BACKDROP_ART1 = "art1"
        const val BACKDROP_ART2 = "art2"
        const val BACKDROP_ART3 = "art3"
        const val BACKDROP_ART4 = "art4"
        const val BACKDROP_CUSTOM_PREFIX = "custom:"
        val BACKDROP_PRESETS = listOf(
            BACKDROP_DEFAULT, BACKDROP_ART1, BACKDROP_ART2, BACKDROP_ART3, BACKDROP_ART4
        )
    }
}

/** Per-launch randomized backdrop selector for supporter random-backdrop mode. */
object SessionBackdropRoll {
    private val lock = Any()
    private val picks = HashMap<String, String>()

    fun pick(consoleId: String, pool: List<String>): String = synchronized(lock) {
        if (pool.isEmpty()) return SettingsData.BACKDROP_DEFAULT
        val existing = picks[consoleId]
        if (existing != null && existing in pool) return existing
        val chosen = pool[kotlin.random.Random.nextInt(pool.size)]
        picks[consoleId] = chosen
        chosen
    }

    fun override(consoleId: String, variant: String) = synchronized(lock) {
        picks[consoleId] = variant
    }

    fun reroll() = synchronized(lock) {
        picks.clear()
    }
}

data class EmulatorInfo(
    val packageName: String,
    val label: String,
    val supportsRomIntents: Boolean = true
)

/** App-owned storage categories. User ROM folders outside these paths are never counted or deleted. */
data class StorageUsage(
    val coresBytes: Long = 0L,
    val savesBytes: Long = 0L,
    val coversBytes: Long = 0L,
    val romsBytes: Long = 0L
) {
    val totalBytes: Long get() = coresBytes + savesBytes + coversBytes + romsBytes
}
