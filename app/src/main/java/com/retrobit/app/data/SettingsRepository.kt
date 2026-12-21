package com.retrobit.app.data

import com.retrobit.app.BuildConfig
import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.retrobit.app.data.external.CustomCatalogSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "retrobit_settings",
    produceMigrations = { listOf(SupporterSeal.migration(it)) }
)

/** Raw text kept aside when a stored preference could not be decoded. */
data class CorruptSettingsBackup(val id: String, val raw: String)

class SettingsRepository(private val context: Context) {

    private companion object {
        const val TAG = "SettingsRepository"
    }

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val MATERIAL_PALETTE = stringPreferencesKey("material_palette")
        val DEFAULT_EMULATOR = stringPreferencesKey("default_emulator")
        val PLAYER_MODE = stringPreferencesKey("player_mode")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val INTRO_SHOWN = booleanPreferencesKey("intro_shown")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val DEFAULT_SHADER = stringPreferencesKey("default_shader")
        val GAMEPAD_LAYOUT = stringPreferencesKey("gamepad_layout")
        val GAMEPAD_MAPPING = stringPreferencesKey("gamepad_mapping")
        val GAMEPAD_GAMES = stringPreferencesKey("gamepad_game_overrides")
        val GAMEPAD_CONSOLES = stringPreferencesKey("gamepad_console_overrides")
        val GAME_DISPLAY = stringPreferencesKey("game_display_overrides")
        // Undecodable raw values are kept aside before a setter overwrites the live key.
        val GAMEPAD_GAMES_CORRUPT = stringPreferencesKey("gamepad_game_overrides_corrupt")
        val GAMEPAD_CONSOLES_CORRUPT = stringPreferencesKey("gamepad_console_overrides_corrupt")
        val GAME_DISPLAY_CORRUPT = stringPreferencesKey("game_display_overrides_corrupt")
        val CUSTOM_COVERS_CORRUPT = stringPreferencesKey("custom_covers_corrupt")
        val CONSOLE_BACKDROPS = stringPreferencesKey("console_backdrops")
        val CONSOLE_BACKDROPS_CORRUPT = stringPreferencesKey("console_backdrops_corrupt")
        val RANDOM_BACKDROP_ON_LAUNCH = booleanPreferencesKey("random_backdrop_on_launch")
        val CONSOLE_CUSTOM_ORDER_CORRUPT = stringPreferencesKey("console_custom_order_corrupt")
        val SUPPORTER_UNLOCKED = SupporterSeal.unlocked
        val SUPPORTER_SOURCE = SupporterSeal.source
        val SUPPORTER_NAME = stringPreferencesKey("supporter_name")
        val SUPPORTER_LISTED = booleanPreferencesKey("supporter_listed")
        val SUPPORTER_AMBIENT_FX = booleanPreferencesKey("supporter_ambient_fx")
        val LIBRARY_SHELF = booleanPreferencesKey("library_shelf")
        val COVER_SIZE = stringPreferencesKey("cover_size")
        val CUSTOM_COVERS = stringPreferencesKey("custom_covers")
        val ATTRACT_MODE = booleanPreferencesKey("attract_mode")
        val UI_SCANLINES = booleanPreferencesKey("ui_scanlines")
        val RETRO_THEME_TEST = booleanPreferencesKey("retro_theme_test")
        // Renamed so motion now follows the exclusive interface instead of an older opt-in value.
        val COOL_ANIMATIONS = booleanPreferencesKey("theme_animations")
        val DISABLED_UI_EFFECTS = stringSetPreferencesKey("disabled_ui_effects")
        val UI_SOUNDS = booleanPreferencesKey("ui_sounds")
        val AUTO_SAVE_STATE = booleanPreferencesKey("auto_save_state")
        val STARTUP_BEHAVIOR = stringPreferencesKey("startup_behavior")
        val LIBRARY_SORT = stringPreferencesKey("library_sort")
        val CONSOLE_SORT = stringPreferencesKey("console_sort")
        val CONSOLE_CUSTOM_ORDER = stringPreferencesKey("console_custom_order")
        val CUSTOM_CATALOG_SOURCES = stringPreferencesKey("custom_catalog_sources")
        val EXTERNAL_LOCAL_NETWORK = booleanPreferencesKey("external_local_network")
        val HIDE_EMPTY_CONSOLES = booleanPreferencesKey("hide_empty_consoles")
        val SHOW_GAME_CORNER = booleanPreferencesKey("show_game_corner")
        val TOUCH_SIZE = stringPreferencesKey("touch_size")
        val TOUCH_OPACITY = stringPreferencesKey("touch_opacity")
        val TOUCH_HAPTICS = booleanPreferencesKey("touch_haptics")
        val PHONEPAD_FLOATING_DPAD = booleanPreferencesKey("phonepad_floating_dpad")
        val TOUCH_HAPTICS_RELEASE = booleanPreferencesKey("touch_haptics_release")
        val PORTRAIT_FILL = stringPreferencesKey("portrait_fill")
        val TOUCH_THEME = stringPreferencesKey("touch_theme")
        val TOUCH_SENSITIVITY = stringPreferencesKey("touch_sensitivity")
        val TOUCH_PRESETS = stringPreferencesKey("touch_layout_presets")
        val TOUCH_PRESETS_CORRUPT = stringPreferencesKey("touch_layout_presets_corrupt")
        val TOUCH_LAYOUTS = stringPreferencesKey("touch_custom_layouts")
        val TOUCH_LAYOUTS_CORRUPT = stringPreferencesKey("touch_custom_layouts_corrupt")
        val PHONE_PAD_METHOD = stringPreferencesKey("phone_pad_connection_method")
        val PHONE_PAD_LAYOUTS = stringPreferencesKey("phone_pad_custom_layouts")
        val PHONE_PAD_LAYOUTS_CORRUPT = stringPreferencesKey("phone_pad_custom_layouts_corrupt")
        val GAMEPAD_DEVICE_LAYOUTS = stringPreferencesKey("gamepad_device_layouts")
        val GAMEPAD_DEVICE_LAYOUTS_CORRUPT = stringPreferencesKey("gamepad_device_layouts_corrupt")
        val GAMEPAD_DEVICE_BINDINGS = stringPreferencesKey("gamepad_device_bindings")
        val GAMEPAD_DEVICE_BINDINGS_CORRUPT = stringPreferencesKey("gamepad_device_bindings_corrupt")
        val GAMEPAD_DEVICE_PLAYERS = stringPreferencesKey("gamepad_device_players")
        val GAMEPAD_DEVICE_PLAYERS_CORRUPT = stringPreferencesKey("gamepad_device_players_corrupt")
        val GAMEPAD_DEADZONE = stringPreferencesKey("gamepad_deadzone")
        val GAMEPAD_ANALOG_CURVE = stringPreferencesKey("gamepad_analog_curve")
        val GAMEPAD_TRIGGER_THRESHOLD = stringPreferencesKey("gamepad_trigger_threshold")
        val GAMEPAD_INVERT_LX = booleanPreferencesKey("gamepad_invert_lx")
        val GAMEPAD_INVERT_LY = booleanPreferencesKey("gamepad_invert_ly")
        val GAMEPAD_INVERT_RX = booleanPreferencesKey("gamepad_invert_rx")
        val GAMEPAD_INVERT_RY = booleanPreferencesKey("gamepad_invert_ry")
        val GAMEPAD_RUMBLE_ENABLED = booleanPreferencesKey("gamepad_rumble_enabled")
        val GAMEPAD_RUMBLE_STRENGTH = stringPreferencesKey("gamepad_rumble_strength")
        val GAMEPAD_TURBO_RATE = stringPreferencesKey("gamepad_turbo_rate")
        val GAMEPAD_TURBO_KEYS = stringSetPreferencesKey("gamepad_turbo_keys")
        val GAMEPAD_CONSOLE_PRESETS = stringPreferencesKey("gamepad_console_presets")
        val GAMEPAD_PAUSE_DISCONNECT = booleanPreferencesKey("gamepad_pause_disconnect")
        val KEYBOARD_PLAYER_ENABLED = booleanPreferencesKey("keyboard_player_enabled")
        val TOUCH_FLOATING_DPAD = booleanPreferencesKey("touch_floating_dpad")
        val PHONEPAD_AUTO_FALLBACK = booleanPreferencesKey("phonepad_auto_fallback")
        val PHONEPAD_LAST_HOST = stringPreferencesKey("phonepad_last_host")
        val PHONEPAD_LAST_CODE = stringPreferencesKey("phonepad_last_code")
        val MINI_GAME_HIGH_SCORES = stringPreferencesKey("mini_game_high_scores")
        val PS1_BIOS_MODE = stringPreferencesKey("ps1_bios_mode")
        val NEOGEO_BIOS_MODE = stringPreferencesKey("neogeo_bios_mode")
        val CONFIRM_EXIT = booleanPreferencesKey("confirm_exit")
        val SCREEN_SIZE = stringPreferencesKey("screen_size")
        val VIEWPORT_ALIGNMENT = stringPreferencesKey("viewport_alignment")
        val SMOOTH_SOUND = booleanPreferencesKey("smooth_sound")
        val FF_AUDIO_MODE = intPreferencesKey("ff_audio_mode")
        val LAST_FAST_FORWARD_SPEED = intPreferencesKey("last_fast_forward_speed")
        val CONSOLE_CORE_OPTIONS = stringPreferencesKey("console_core_options")
        val CONSOLE_DISPLAY_PREFS = stringPreferencesKey("console_display_prefs")
        val REVIEW_PLAY_SESSIONS = intPreferencesKey("review_play_sessions")
        val REVIEW_PROMPT_COUNT = intPreferencesKey("review_prompt_count")
        val REVIEW_LAST_PROMPT_MS = longPreferencesKey("review_last_prompt_ms")
        val REVIEW_PENDING_PROMPT = booleanPreferencesKey("review_pending_prompt")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val displaySerializer = MapSerializer(String.serializer(), GameDisplayPrefs.serializer())
    private val gamepadSerializer = MapSerializer(String.serializer(), GamepadPrefs.serializer())
    private val stringMapSerializer = MapSerializer(String.serializer(), String.serializer())
    private val coreOptionsSerializer = MapSerializer(String.serializer(), stringMapSerializer)
    private val stringListSerializer = ListSerializer(String.serializer())
    private val catalogSourcesSerializer = ListSerializer(CustomCatalogSource.serializer())
    private val deviceBindingsSerializer = MapSerializer(
        String.serializer(), MapSerializer(String.serializer(), Int.serializer())
    )
    private val devicePlayersSerializer = MapSerializer(
        String.serializer(), Int.serializer()
    )

    private data class CorruptSlot(
        val id: String,
        val live: Preferences.Key<String>,
        val backup: Preferences.Key<String>
    )

    private val corruptSlots = listOf(
        CorruptSlot("gamepad_games", Keys.GAMEPAD_GAMES, Keys.GAMEPAD_GAMES_CORRUPT),
        CorruptSlot("gamepad_consoles", Keys.GAMEPAD_CONSOLES, Keys.GAMEPAD_CONSOLES_CORRUPT),
        CorruptSlot("game_display", Keys.GAME_DISPLAY, Keys.GAME_DISPLAY_CORRUPT),
        CorruptSlot("custom_covers", Keys.CUSTOM_COVERS, Keys.CUSTOM_COVERS_CORRUPT),
        CorruptSlot("console_order", Keys.CONSOLE_CUSTOM_ORDER, Keys.CONSOLE_CUSTOM_ORDER_CORRUPT),
        CorruptSlot("touch_presets", Keys.TOUCH_PRESETS, Keys.TOUCH_PRESETS_CORRUPT),
        CorruptSlot("touch_layouts", Keys.TOUCH_LAYOUTS, Keys.TOUCH_LAYOUTS_CORRUPT),
        CorruptSlot("phone_pad_layouts", Keys.PHONE_PAD_LAYOUTS, Keys.PHONE_PAD_LAYOUTS_CORRUPT),
        CorruptSlot("gamepad_device_layouts", Keys.GAMEPAD_DEVICE_LAYOUTS, Keys.GAMEPAD_DEVICE_LAYOUTS_CORRUPT),
        CorruptSlot("gamepad_device_bindings", Keys.GAMEPAD_DEVICE_BINDINGS, Keys.GAMEPAD_DEVICE_BINDINGS_CORRUPT),
        CorruptSlot("gamepad_device_players", Keys.GAMEPAD_DEVICE_PLAYERS, Keys.GAMEPAD_DEVICE_PLAYERS_CORRUPT)
    )

    suspend fun corruptSettingsBackups(): List<CorruptSettingsBackup> {
        val prefs = context.settingsDataStore.data.first()
        return corruptSlots.mapNotNull { slot ->
            prefs[slot.backup]?.takeIf { it.isNotBlank() }?.let { CorruptSettingsBackup(slot.id, it) }
        }
    }

    /** Puts the preserved raw text back as the live value and consumes the backup. */
    suspend fun restoreCorruptSetting(id: String): Boolean {
        val slot = corruptSlots.firstOrNull { it.id == id } ?: return false
        var restored = false
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[slot.backup] ?: return@edit
            prefs[slot.live] = raw
            prefs.remove(slot.backup)
            restored = true
        }
        return restored
    }

    suspend fun deleteCorruptSetting(id: String) {
        val slot = corruptSlots.firstOrNull { it.id == id } ?: return
        context.settingsDataStore.edit { it.remove(slot.backup) }
    }

    private val expectedSeal by lazy { SupporterSeal.issue(context.packageName) }

    internal val storedSettings: Flow<SettingsData> = context.settingsDataStore.data.map { prefs ->
        val source = (prefs.asMap()[Keys.SUPPORTER_SOURCE] as? String)?.takeIf {
            SettingsData.acceptsSupporterSource(it, BuildConfig.SUPPORTER_TEST_UNLOCK) &&
                (it != SettingsData.SUPPORTER_SOURCE_PLAY || runCatching {
                    SupporterSeal.matches(prefs[SupporterSeal.proof], expectedSeal)
                }.getOrDefault(false))
        }
        val mappingStr = prefs[Keys.GAMEPAD_MAPPING].orEmpty()
        val customMapping = parseMapping(mappingStr)
        SettingsData(
            language = prefs[Keys.LANGUAGE] ?: SettingsData.LANGUAGE_SYSTEM,
            theme = prefs[Keys.THEME] ?: SettingsData.THEME_DUSK,
            materialPalette = prefs[Keys.MATERIAL_PALETTE] ?: SettingsData.PALETTE_ORION,
            defaultEmulator = prefs[Keys.DEFAULT_EMULATOR] ?: "",
            playerMode = prefs[Keys.PLAYER_MODE] ?: SettingsData.PLAYER_INTERNAL,
            onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
            introShown = prefs[Keys.INTRO_SHOWN] ?: false,
            layoutMode = prefs[Keys.LAYOUT_MODE] ?: SettingsData.LAYOUT_AUTO,
            defaultShader = prefs[Keys.DEFAULT_SHADER] ?: SettingsData.SHADER_AUTO,
            gamepadLayout = prefs[Keys.GAMEPAD_LAYOUT] ?: SettingsData.GAMEPAD_XBOX,
            gamepadCustomMapping = customMapping,
            gamepadGameOverrides = parseGamepad(prefs[Keys.GAMEPAD_GAMES].orEmpty()),
            gamepadConsoleOverrides = parseGamepad(prefs[Keys.GAMEPAD_CONSOLES].orEmpty()),
            gamepadDeviceLayouts = parseStringMap(prefs[Keys.GAMEPAD_DEVICE_LAYOUTS].orEmpty())
                .filterValues { it == SettingsData.GAMEPAD_XBOX || it == SettingsData.GAMEPAD_NINTENDO },
            gamepadDeviceBindings = parseDeviceBindings(prefs[Keys.GAMEPAD_DEVICE_BINDINGS].orEmpty()),
            gamepadDevicePlayers = parseDevicePlayers(prefs[Keys.GAMEPAD_DEVICE_PLAYERS].orEmpty()),
            gamepadDeadzone = prefs[Keys.GAMEPAD_DEADZONE]?.toFloatOrNull()?.coerceIn(0f, 0.35f) ?: 0.12f,
            gamepadAnalogCurve = prefs[Keys.GAMEPAD_ANALOG_CURVE] ?: "linear",
            gamepadTriggerThreshold = prefs[Keys.GAMEPAD_TRIGGER_THRESHOLD]?.toFloatOrNull()?.coerceIn(0.1f, 0.9f) ?: 0.45f,
            gamepadInvertLeftX = prefs[Keys.GAMEPAD_INVERT_LX] ?: false,
            gamepadInvertLeftY = prefs[Keys.GAMEPAD_INVERT_LY] ?: false,
            gamepadInvertRightX = prefs[Keys.GAMEPAD_INVERT_RX] ?: false,
            gamepadInvertRightY = prefs[Keys.GAMEPAD_INVERT_RY] ?: false,
            gamepadRumbleEnabled = prefs[Keys.GAMEPAD_RUMBLE_ENABLED] ?: true,
            gamepadRumbleStrength = prefs[Keys.GAMEPAD_RUMBLE_STRENGTH]?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1.0f,
            gamepadTurboRateHz = prefs[Keys.GAMEPAD_TURBO_RATE]?.toIntOrNull()?.coerceIn(5, 20) ?: 10,
            gamepadTurboKeys = prefs[Keys.GAMEPAD_TURBO_KEYS].orEmpty().mapNotNull { it.toIntOrNull() }.toSet(),
            gamepadConsolePresets = parseStringMap(prefs[Keys.GAMEPAD_CONSOLE_PRESETS].orEmpty()),
            gamepadPauseOnDisconnect = prefs[Keys.GAMEPAD_PAUSE_DISCONNECT] ?: true,
            keyboardPlayerEnabled = prefs[Keys.KEYBOARD_PLAYER_ENABLED] ?: true,
            gameDisplayOverrides = parseDisplay(prefs[Keys.GAME_DISPLAY].orEmpty()),
            supporterUnlocked = source != null && prefs.asMap()[Keys.SUPPORTER_UNLOCKED] == true,
            supporterSource = source.orEmpty(),
            supporterName = prefs[Keys.SUPPORTER_NAME] ?: "",
            supporterListed = prefs[Keys.SUPPORTER_LISTED] ?: false,
            libraryShelf = prefs[Keys.LIBRARY_SHELF] ?: (prefs[Keys.RETRO_THEME_TEST] ?: true),
            coverSize = prefs[Keys.COVER_SIZE] ?: SettingsData.COVER_MEDIUM,
            customCovers = parseStringMap(prefs[Keys.CUSTOM_COVERS].orEmpty()),
            attractMode = prefs[Keys.ATTRACT_MODE] ?: false,
            uiScanlines = prefs[Keys.UI_SCANLINES] ?: true,
            retroThemeTest = prefs[Keys.RETRO_THEME_TEST] ?: true,
            coolAnimations = prefs[Keys.COOL_ANIMATIONS] ?: true,
            disabledUiEffects = prefs[Keys.DISABLED_UI_EFFECTS].orEmpty(),
            supporterAmbientFx = prefs[Keys.SUPPORTER_AMBIENT_FX] ?: true,
            consoleBackdrops = parseStringMap(prefs[Keys.CONSOLE_BACKDROPS].orEmpty()),
            randomBackdropOnLaunch = prefs[Keys.RANDOM_BACKDROP_ON_LAUNCH] ?: (source != null),
            uiSounds = prefs[Keys.UI_SOUNDS] ?: true,
            autoSaveState = prefs[Keys.AUTO_SAVE_STATE] ?: true,
            startupBehavior = prefs[Keys.STARTUP_BEHAVIOR] ?: SettingsData.STARTUP_RESUME,
            librarySort = prefs[Keys.LIBRARY_SORT] ?: SettingsData.SORT_DEFAULT,
            consoleSort = prefs[Keys.CONSOLE_SORT] ?: SettingsData.CONSOLE_SORT_YEAR,
            consoleCustomOrder = parseStringList(prefs[Keys.CONSOLE_CUSTOM_ORDER].orEmpty()),
            customCatalogSources = decodeCatalogSources(prefs[Keys.CUSTOM_CATALOG_SOURCES]),
            allowExternalLocalNetwork = prefs[Keys.EXTERNAL_LOCAL_NETWORK] ?: false,
            hideEmptyConsoles = prefs[Keys.HIDE_EMPTY_CONSOLES] ?: false,
            showGameCorner = prefs[Keys.SHOW_GAME_CORNER] ?: true,
            touchSize = prefs[Keys.TOUCH_SIZE] ?: SettingsData.TOUCH_SIZE_MEDIUM,
            touchOpacity = prefs[Keys.TOUCH_OPACITY] ?: SettingsData.TOUCH_OPACITY_HIGH,
            touchHaptics = prefs[Keys.TOUCH_HAPTICS] ?: true,
            touchFloatingDpad = prefs[Keys.TOUCH_FLOATING_DPAD] ?: false,
            phonePadFloatingDpad = prefs[Keys.PHONEPAD_FLOATING_DPAD] ?: true,
            phonePadAutoFallback = prefs[Keys.PHONEPAD_AUTO_FALLBACK] ?: true,
            phonePadLastHost = prefs[Keys.PHONEPAD_LAST_HOST].orEmpty(),
            phonePadLastCode = prefs[Keys.PHONEPAD_LAST_CODE].orEmpty(),
            touchHapticsRelease = prefs[Keys.TOUCH_HAPTICS_RELEASE] ?: false,
            portraitFill = prefs[Keys.PORTRAIT_FILL] ?: SettingsData.FILL_GRADIENT,
            touchConsoleThemes = ConsoleCatalog.consoles.mapNotNull { console ->
                prefs[stringPreferencesKey("touch_theme_" + console.id)]?.let { console.id to it }
            }.toMap(),
            touchTheme = prefs[Keys.TOUCH_THEME] ?: SettingsData.TOUCH_THEME_CONSOLE,
            touchSensitivity = prefs[Keys.TOUCH_SENSITIVITY] ?: SettingsData.TOUCH_SENS_HIGH,
            touchLayoutPresets = parseStringMap(prefs[Keys.TOUCH_PRESETS].orEmpty()),
            touchLayouts = parseTouchLayouts(prefs[Keys.TOUCH_LAYOUTS].orEmpty()),
            phonePadMethod = prefs[Keys.PHONE_PAD_METHOD] ?: PhonePadConnectionMethod.DEFAULT.storedValue,
            phonePadLayouts = PhonePadLayoutCodec.decode(prefs[Keys.PHONE_PAD_LAYOUTS].orEmpty()) ?: emptyMap(),
            miniGameHighScores = parseMiniGameScores(prefs[Keys.MINI_GAME_HIGH_SCORES].orEmpty()),
            neogeoBiosMode = SettingsData.normalizeNeoGeoBios(prefs[Keys.NEOGEO_BIOS_MODE]),
            ps1BiosMode = SettingsData.normalizePs1Bios(prefs[Keys.PS1_BIOS_MODE]),
            confirmExit = prefs[Keys.CONFIRM_EXIT] ?: true,
            screenSize = prefs[Keys.SCREEN_SIZE] ?: SettingsData.SCREEN_SIZE_ORIGINAL,
            viewportAlignment = prefs[Keys.VIEWPORT_ALIGNMENT] ?: SettingsData.VIEWPORT_CENTER,
            smoothSound = prefs[Keys.SMOOTH_SOUND] ?: true,
            ffAudioMode = prefs[Keys.FF_AUDIO_MODE] ?: SettingsData.FF_AUDIO_CLASSIC,
            lastFastForwardSpeed = prefs[Keys.LAST_FAST_FORWARD_SPEED] ?: 2,
            consoleCoreOptions = parseCoreOptions(prefs[Keys.CONSOLE_CORE_OPTIONS]),
            consoleDisplayPrefs = parseDisplay(prefs[Keys.CONSOLE_DISPLAY_PREFS].orEmpty()),
            reviewPlaySessions = prefs[Keys.REVIEW_PLAY_SESSIONS] ?: 0,
            reviewPromptCount = prefs[Keys.REVIEW_PROMPT_COUNT] ?: 0,
            reviewLastPromptMs = prefs[Keys.REVIEW_LAST_PROMPT_MS] ?: 0L,
            reviewPendingPrompt = prefs[Keys.REVIEW_PENDING_PROMPT] ?: false
        )
    }.flowOn(Dispatchers.Default)

    val settings: Flow<SettingsData> = combine(
        storedSettings,
        ArcadeWalletRepository.get(context).state.map { it.hasUnlimitedPass }.distinctUntilChanged()
    ) { stored, passActive -> stored.withCloudPass(passActive) }

    suspend fun setLayoutMode(mode: String) {
        context.settingsDataStore.edit {
            it[Keys.LAYOUT_MODE] = when (mode) {
                SettingsData.LAYOUT_PHONE, SettingsData.LAYOUT_TABLET, SettingsData.LAYOUT_TV -> mode
                else -> SettingsData.LAYOUT_AUTO
            }
        }
    }

    suspend fun setLanguage(language: String) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setTheme(themeId: String) {
        context.settingsDataStore.edit { it[Keys.THEME] = themeId }
    }

    suspend fun setMaterialPalette(paletteId: String) {
        context.settingsDataStore.edit { it[Keys.MATERIAL_PALETTE] = paletteId }
    }

    suspend fun setDefaultEmulator(pkg: String) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_EMULATOR] = pkg }
    }

    suspend fun setPlayerMode(mode: String) {
        context.settingsDataStore.edit {
            it[Keys.PLAYER_MODE] = if (mode == SettingsData.PLAYER_EXTERNAL) {
                SettingsData.PLAYER_EXTERNAL
            } else {
                SettingsData.PLAYER_INTERNAL
            }
        }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setIntroShown(shown: Boolean) {
        context.settingsDataStore.edit { it[Keys.INTRO_SHOWN] = shown }
    }

    suspend fun setDefaultShader(shader: String) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_SHADER] = shader }
    }

    suspend fun setGameDisplay(gameId: String, shader: String) {
        updateGameDisplayPrefs(gameId) { it.copy(shader = shader) }
    }

    suspend fun setGamePerformance(gameId: String, performance: GamePerformancePrefs) {
        updateGameDisplayPrefs(gameId) { it.copy(performance = performance) }
    }

    suspend fun updateGameDisplayPrefs(gameId: String, update: (GameDisplayPrefs) -> GameDisplayPrefs) {
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.GAME_DISPLAY].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeDisplay(raw)
            if (decoded == null) preserveCorrupt(prefs, Keys.GAME_DISPLAY_CORRUPT, raw)
            val current = (decoded ?: emptyMap()).toMutableMap()
            current[gameId] = update(current[gameId] ?: GameDisplayPrefs())
            prefs[Keys.GAME_DISPLAY] = json.encodeToString(displaySerializer, current)
        }
    }

    suspend fun setGameCoreOption(gameId: String, key: String, value: String) {
        updateGameDisplayPrefs(gameId) { it.copy(coreOptions = it.coreOptions + (key to value)) }
    }

    suspend fun setConsoleDisplayPrefs(consoleId: String, update: (GameDisplayPrefs) -> GameDisplayPrefs) {
        context.settingsDataStore.edit { prefs ->
            val current = parseDisplay(prefs[Keys.CONSOLE_DISPLAY_PREFS].orEmpty())
            val next = update(current[consoleId] ?: GameDisplayPrefs())
            prefs[Keys.CONSOLE_DISPLAY_PREFS] = json.encodeToString(displaySerializer, current + (consoleId to next))
        }
    }

    private fun parseCoreOptions(raw: String?): Map<String, Map<String, String>> =
        if (raw.isNullOrBlank()) emptyMap()
        else runCatching { json.decodeFromString(coreOptionsSerializer, raw) }.getOrDefault(emptyMap())

    suspend fun setConsoleCoreOption(consoleId: String, key: String, value: String) {
        context.settingsDataStore.edit { prefs ->
            val current = parseCoreOptions(prefs[Keys.CONSOLE_CORE_OPTIONS])
            val options = current[consoleId].orEmpty() + (key to value)
            prefs[Keys.CONSOLE_CORE_OPTIONS] = json.encodeToString(coreOptionsSerializer, current + (consoleId to options))
        }
    }

    private fun parseDisplay(str: String): Map<String, GameDisplayPrefs> {
        if (str.isBlank()) return emptyMap()
        return decodeDisplay(str) ?: emptyMap()
    }

    private fun decodeDisplay(str: String): Map<String, GameDisplayPrefs>? =
        runCatching { json.decodeFromString(displaySerializer, str) }
            .onFailure { Log.w(TAG, "game_display_overrides decode failed (${it.javaClass.simpleName})") }
            .getOrNull()

    private fun parseGamepad(value: String): Map<String, GamepadPrefs> {
        if (value.isBlank()) return emptyMap()
        return decodeGamepad(value) ?: emptyMap()
    }

    private fun decodeGamepad(value: String): Map<String, GamepadPrefs>? =
        runCatching { json.decodeFromString(gamepadSerializer, value) }
            .onFailure { Log.w(TAG, "gamepad overrides decode failed (${it.javaClass.simpleName})") }
            .getOrNull()

    suspend fun setGamepadForGame(gameId: String, prefs: GamepadPrefs) {
        context.settingsDataStore.edit { stored ->
            val raw = stored[Keys.GAMEPAD_GAMES].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeGamepad(raw)
            if (decoded == null) preserveCorrupt(stored, Keys.GAMEPAD_GAMES_CORRUPT, raw)
            val games = (decoded ?: emptyMap()) + (gameId to prefs)
            stored[Keys.GAMEPAD_GAMES] = json.encodeToString(gamepadSerializer, games)
        }
    }

    suspend fun clearGamepadForGame(gameId: String) {
        context.settingsDataStore.edit { stored ->
            val raw = stored[Keys.GAMEPAD_GAMES].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeGamepad(raw) ?: return@edit
            val games = decoded - gameId
            stored[Keys.GAMEPAD_GAMES] = json.encodeToString(gamepadSerializer, games)
        }
    }

    suspend fun setGamepadDeadzone(value: Float) {
        context.settingsDataStore.edit { it[Keys.GAMEPAD_DEADZONE] = value.coerceIn(0f, 0.35f).toString() }
    }

    suspend fun setGamepadAnalogCurve(curve: String) {
        context.settingsDataStore.edit { it[Keys.GAMEPAD_ANALOG_CURVE] = curve }
    }

    suspend fun setGamepadTriggerThreshold(value: Float) {
        context.settingsDataStore.edit { it[Keys.GAMEPAD_TRIGGER_THRESHOLD] = value.coerceIn(0.1f, 0.9f).toString() }
    }

    suspend fun setGamepadAxisInvert(leftX: Boolean, leftY: Boolean, rightX: Boolean, rightY: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.GAMEPAD_INVERT_LX] = leftX
            it[Keys.GAMEPAD_INVERT_LY] = leftY
            it[Keys.GAMEPAD_INVERT_RX] = rightX
            it[Keys.GAMEPAD_INVERT_RY] = rightY
        }
    }

    suspend fun setGamepadRumble(enabled: Boolean, strength: Float) {
        context.settingsDataStore.edit {
            it[Keys.GAMEPAD_RUMBLE_ENABLED] = enabled
            it[Keys.GAMEPAD_RUMBLE_STRENGTH] = strength.coerceIn(0f, 1f).toString()
        }
    }

    suspend fun setGamepadTurbo(rateHz: Int, keys: Set<Int>) {
        context.settingsDataStore.edit {
            it[Keys.GAMEPAD_TURBO_RATE] = rateHz.coerceIn(5, 20).toString()
            it[Keys.GAMEPAD_TURBO_KEYS] = keys.map(Int::toString).toSet()
        }
    }

    suspend fun setGamepadConsolePreset(consoleId: String, preset: String) {
        context.settingsDataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.GAMEPAD_CONSOLE_PRESETS].orEmpty())
            prefs[Keys.GAMEPAD_CONSOLE_PRESETS] = json.encodeToString(stringMapSerializer, current + (consoleId to preset))
        }
    }

    suspend fun setGamepadPauseOnDisconnect(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.GAMEPAD_PAUSE_DISCONNECT] = enabled }
    }

    suspend fun setKeyboardPlayerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEYBOARD_PLAYER_ENABLED] = enabled }
    }

    suspend fun setTouchFloatingDpad(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TOUCH_FLOATING_DPAD] = enabled }
    }

    suspend fun setPhonePadAutoFallback(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PHONEPAD_AUTO_FALLBACK] = enabled }
    }

    suspend fun setPhonePadLastSession(host: String, code: String) {
        context.settingsDataStore.edit {
            it[Keys.PHONEPAD_LAST_HOST] = host
            it[Keys.PHONEPAD_LAST_CODE] = code
        }
    }

    /** Both map changes belong to one DataStore transaction; global settings are untouched. */
    suspend fun applyGamepadToConsole(consoleId: String, prefs: GamepadPrefs, gameIds: Collection<String>) {
        context.settingsDataStore.edit { stored ->
            val consoleRaw = stored[Keys.GAMEPAD_CONSOLES].orEmpty()
            val consoleDecoded = if (consoleRaw.isBlank()) emptyMap() else decodeGamepad(consoleRaw)
            if (consoleDecoded == null) preserveCorrupt(stored, Keys.GAMEPAD_CONSOLES_CORRUPT, consoleRaw)
            val gamesRaw = stored[Keys.GAMEPAD_GAMES].orEmpty()
            val gamesDecoded = if (gamesRaw.isBlank()) emptyMap() else decodeGamepad(gamesRaw)
            if (gamesDecoded == null) preserveCorrupt(stored, Keys.GAMEPAD_GAMES_CORRUPT, gamesRaw)
            val consoles = (consoleDecoded ?: emptyMap()) + (consoleId to prefs)
            val games = gamepadOverridesAfterConsoleApply(gamesDecoded ?: emptyMap(), gameIds)
            stored[Keys.GAMEPAD_CONSOLES] = json.encodeToString(gamepadSerializer, consoles)
            stored[Keys.GAMEPAD_GAMES] = json.encodeToString(gamepadSerializer, games)
        }
    }

    /** Keeps an undecodable raw preference where a later recovery pass can find it. */
    private fun preserveCorrupt(prefs: MutablePreferences, backupKey: Preferences.Key<String>, raw: String) {
        if (raw.isNotBlank()) prefs[backupKey] = raw
    }

    suspend fun setGamepadLayout(layout: String) {
        context.settingsDataStore.edit { it[Keys.GAMEPAD_LAYOUT] = layout }
    }

    suspend fun setGamepadCustomMapping(mapping: Map<Int, Int>) {
        context.settingsDataStore.edit { it[Keys.GAMEPAD_MAPPING] = serializeMapping(mapping) }
    }

    /** A null layout returns the controller to the game/console/global preference. */
    suspend fun setGamepadDeviceLayout(descriptor: String, layout: String?) {
        context.settingsDataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.GAMEPAD_DEVICE_LAYOUTS].orEmpty())
            val next = if (layout == null) current - descriptor else current + (descriptor to layout)
            prefs[Keys.GAMEPAD_DEVICE_LAYOUTS] = json.encodeToString(stringMapSerializer, next)
        }
    }

    suspend fun setGamepadDeviceBindings(descriptor: String, bindings: Map<String, Int>) {
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.GAMEPAD_DEVICE_BINDINGS].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeDeviceBindings(raw)
            if (decoded == null) preserveCorrupt(prefs, Keys.GAMEPAD_DEVICE_BINDINGS_CORRUPT, raw)
            val current = decoded ?: emptyMap()
            val next = if (bindings.isEmpty()) current - descriptor else current + (descriptor to bindings)
            if (next.isEmpty()) prefs.remove(Keys.GAMEPAD_DEVICE_BINDINGS)
            else prefs[Keys.GAMEPAD_DEVICE_BINDINGS] = json.encodeToString(deviceBindingsSerializer, next)
        }
    }

    /** null clears the fixed seat; an explicit seat is taken away from every other controller. */
    suspend fun setGamepadDevicePlayer(descriptor: String, player: Int?) {
        context.settingsDataStore.edit { prefs ->
            val current = readDevicePlayers(prefs)
            val seat = player?.takeIf { it in 1..4 }
            val next = if (seat == null) current - descriptor
            else current.filterValues { it != seat }.filterKeys { it != descriptor } + (descriptor to seat)
            writeDevicePlayers(prefs, next)
        }
    }

    /** Persists the in-game order for the seated pads and frees the seats they now occupy. */
    suspend fun setGamepadDeviceSeats(seats: Map<String, Int>) {
        context.settingsDataStore.edit { prefs ->
            val valid = seats.filterValues { it in 1..4 }
            if (valid.isEmpty()) return@edit
            val current = readDevicePlayers(prefs)
            val taken = valid.values.toSet()
            val next = current.filterKeys { it !in valid.keys }.filterValues { it !in taken } + valid
            writeDevicePlayers(prefs, next)
        }
    }

    private fun readDevicePlayers(prefs: MutablePreferences): Map<String, Int> {
        val raw = prefs[Keys.GAMEPAD_DEVICE_PLAYERS].orEmpty()
        val decoded = if (raw.isBlank()) emptyMap() else decodeDevicePlayers(raw)
        if (decoded == null) preserveCorrupt(prefs, Keys.GAMEPAD_DEVICE_PLAYERS_CORRUPT, raw)
        return (decoded ?: emptyMap()).filterValues { it in 1..4 }
    }

    private fun writeDevicePlayers(prefs: MutablePreferences, players: Map<String, Int>) {
        if (players.isEmpty()) prefs.remove(Keys.GAMEPAD_DEVICE_PLAYERS)
        else prefs[Keys.GAMEPAD_DEVICE_PLAYERS] = json.encodeToString(devicePlayersSerializer, players)
    }

    private fun parseDevicePlayers(raw: String): Map<String, Int> =
        (if (raw.isBlank()) emptyMap() else decodeDevicePlayers(raw) ?: emptyMap())
            .filterValues { it in 1..4 }

    private fun decodeDevicePlayers(raw: String): Map<String, Int>? =
        runCatching { json.decodeFromString(devicePlayersSerializer, raw) }
            .onFailure { Log.w(TAG, "gamepad device players decode failed (${it.javaClass.simpleName})") }
            .getOrNull()

    private fun parseDeviceBindings(raw: String): Map<String, Map<String, Int>> =
        if (raw.isBlank()) emptyMap() else decodeDeviceBindings(raw) ?: emptyMap()

    private fun decodeDeviceBindings(raw: String): Map<String, Map<String, Int>>? =
        runCatching { json.decodeFromString(deviceBindingsSerializer, raw) }
            .onFailure { Log.w(TAG, "gamepad device bindings decode failed (${it.javaClass.simpleName})") }
            .getOrNull()

    internal suspend fun removeUnsupportedEntitlement() {
        context.settingsDataStore.edit { prefs ->
            val source = prefs.asMap()[Keys.SUPPORTER_SOURCE] as? String
            if ((prefs.contains(Keys.SUPPORTER_SOURCE) || prefs.asMap()[Keys.SUPPORTER_UNLOCKED] == true) &&
                !SettingsData.acceptsSupporterSource(source, BuildConfig.SUPPORTER_TEST_UNLOCK)) {
                prefs.remove(SupporterSeal.proof)
                prefs.remove(Keys.SUPPORTER_UNLOCKED)
                prefs.remove(Keys.SUPPORTER_SOURCE)
            }
        }
    }

    suspend fun setSupporter(unlocked: Boolean, source: String) {
        require(!unlocked || SettingsData.acceptsSupporterSource(source, BuildConfig.SUPPORTER_TEST_UNLOCK))
        val seal = if (unlocked && source == SettingsData.SUPPORTER_SOURCE_PLAY) {
            kotlinx.coroutines.withContext(Dispatchers.IO) { expectedSeal }
        } else null
        context.settingsDataStore.edit {
            if (seal == null) it.remove(SupporterSeal.proof) else it[SupporterSeal.proof] = seal
            val alreadyUnlocked = it[Keys.SUPPORTER_UNLOCKED] == true
            it[Keys.SUPPORTER_UNLOCKED] = unlocked
            if (unlocked) {
                if (!alreadyUnlocked || it[Keys.RANDOM_BACKDROP_ON_LAUNCH] == null) {
                    it[Keys.RANDOM_BACKDROP_ON_LAUNCH] = true
                }
                it[Keys.SUPPORTER_SOURCE] = source
                // Automatically activate every supporter perk on unlock so no toggle needs manual chasing.
                it[Keys.RETRO_THEME_TEST] = true
                it[Keys.LIBRARY_SHELF] = true
                it[Keys.COOL_ANIMATIONS] = true
                it[Keys.DISABLED_UI_EFFECTS] = emptySet()
                it[Keys.UI_SCANLINES] = true
                it[Keys.SUPPORTER_AMBIENT_FX] = true
                it[Keys.TOUCH_THEME] = SettingsData.TOUCH_THEME_CONSOLE
            } else {
                it.remove(Keys.SUPPORTER_SOURCE)
            }
        }
    }

    suspend fun setSupporterName(name: String, listed: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.SUPPORTER_NAME] = name.trim().take(28)
            it[Keys.SUPPORTER_LISTED] = listed
        }
    }

    suspend fun setLibraryShelf(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LIBRARY_SHELF] = enabled }
    }

    suspend fun setCoverSize(size: String) {
        context.settingsDataStore.edit {
            it[Keys.COVER_SIZE] = when (size) {
                SettingsData.COVER_SMALL, SettingsData.COVER_LARGE -> size
                else -> SettingsData.COVER_MEDIUM
            }
        }
    }

    suspend fun setCustomCover(gameId: String, path: String?) {
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.CUSTOM_COVERS].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeStringMap(raw)
            if (decoded == null) preserveCorrupt(prefs, Keys.CUSTOM_COVERS_CORRUPT, raw)
            val current = (decoded ?: emptyMap()).toMutableMap()
            if (path == null) current.remove(gameId) else current[gameId] = path
            prefs[Keys.CUSTOM_COVERS] = json.encodeToString(stringMapSerializer, current)
        }
    }

    suspend fun setConsoleBackdrop(consoleId: String, value: String?) {
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.CONSOLE_BACKDROPS].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeStringMap(raw)
            if (decoded == null) preserveCorrupt(prefs, Keys.CONSOLE_BACKDROPS_CORRUPT, raw)
            val current = (decoded ?: emptyMap()).toMutableMap()
            if (value == null || value == SettingsData.BACKDROP_DEFAULT) current.remove(consoleId)
            else current[consoleId] = value
            prefs[Keys.CONSOLE_BACKDROPS] = json.encodeToString(stringMapSerializer, current)
        }
    }

    suspend fun setRandomBackdropOnLaunch(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.RANDOM_BACKDROP_ON_LAUNCH] = enabled }
    }

    suspend fun setSupporterAmbientFx(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SUPPORTER_AMBIENT_FX] = enabled }
    }

    suspend fun setAttractMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ATTRACT_MODE] = enabled }
    }

    suspend fun setUiScanlines(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.UI_SCANLINES] = enabled }
    }

    suspend fun setRetroThemeTest(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.RETRO_THEME_TEST] = enabled
            if (enabled) it[Keys.LIBRARY_SHELF] = true
        }
    }

    suspend fun setHideEmptyConsoles(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HIDE_EMPTY_CONSOLES] = enabled }
    }

    suspend fun setShowGameCorner(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_GAME_CORNER] = enabled }
    }

    internal suspend fun setUiEffect(effect: UiEffect, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val disabled = prefs[Keys.DISABLED_UI_EFFECTS].orEmpty()
            prefs[Keys.DISABLED_UI_EFFECTS] = if (enabled) disabled - effect.key else disabled + effect.key
        }
    }

    /** Master animation gate: only updates Keys.COOL_ANIMATIONS without overwriting child effect prefs. */
    suspend fun setCoolAnimations(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.COOL_ANIMATIONS] = enabled }
    }

    suspend fun setUiSounds(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.UI_SOUNDS] = enabled }
    }

    suspend fun setTouchSize(size: String) {
        context.settingsDataStore.edit { it[Keys.TOUCH_SIZE] = size }
    }

    suspend fun setTouchOpacity(opacity: String) {
        context.settingsDataStore.edit { it[Keys.TOUCH_OPACITY] = opacity }
    }

    suspend fun setTouchHaptics(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TOUCH_HAPTICS] = enabled }
    }

    suspend fun setPhonePadFloatingDpad(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PHONEPAD_FLOATING_DPAD] = enabled }
    }

    suspend fun setTouchHapticsRelease(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TOUCH_HAPTICS_RELEASE] = enabled }
    }

    suspend fun setPortraitFill(fill: String) {
        context.settingsDataStore.edit { it[Keys.PORTRAIT_FILL] = fill }
    }

    suspend fun setTouchTheme(theme: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TOUCH_THEME] = theme
            ConsoleCatalog.consoles.forEach { console ->
                prefs.remove(stringPreferencesKey("touch_theme_" + console.id))
            }
        }
    }

    suspend fun setConsoleTouchTheme(consoleId: String, theme: String?) {
        val key = stringPreferencesKey("touch_theme_" + consoleId)
        context.settingsDataStore.edit { prefs ->
            if (theme in SettingsData.TOUCH_SKINS) {
                prefs[key] = requireNotNull(theme)
            } else prefs.remove(key)
        }
    }

    suspend fun setNeoGeoBiosMode(mode: String) {
        context.settingsDataStore.edit { it[Keys.NEOGEO_BIOS_MODE] = SettingsData.normalizeNeoGeoBios(mode) }
    }

    suspend fun setPs1BiosMode(mode: String) {
        context.settingsDataStore.edit { it[Keys.PS1_BIOS_MODE] = SettingsData.normalizePs1Bios(mode) }
    }

    suspend fun setConfirmExit(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CONFIRM_EXIT] = enabled }
    }

    suspend fun setScreenSize(value: String) {
        val clean = when (value) {
            SettingsData.SCREEN_SIZE_STRETCH,
            SettingsData.SCREEN_SIZE_4_3,
            SettingsData.SCREEN_SIZE_16_9,
            SettingsData.SCREEN_SIZE_3_2,
            SettingsData.SCREEN_SIZE_1_1 -> value
            else -> SettingsData.SCREEN_SIZE_ORIGINAL
        }
        context.settingsDataStore.edit { it[Keys.SCREEN_SIZE] = clean }
    }

    suspend fun setViewportAlignment(value: String) {
        val clean = when (value) {
            SettingsData.VIEWPORT_TOP,
            SettingsData.VIEWPORT_BOTTOM -> value
            else -> SettingsData.VIEWPORT_CENTER
        }
        context.settingsDataStore.edit { it[Keys.VIEWPORT_ALIGNMENT] = clean }
    }

    suspend fun setSmoothSound(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SMOOTH_SOUND] = enabled }
    }

    suspend fun setFfAudioMode(mode: Int) {
        val clean = when (mode) {
            SettingsData.FF_AUDIO_KEEP_PITCH, SettingsData.FF_AUDIO_MUTE -> mode
            else -> SettingsData.FF_AUDIO_CLASSIC
        }
        context.settingsDataStore.edit { it[Keys.FF_AUDIO_MODE] = clean }
    }

    suspend fun setLastFastForwardSpeed(speed: Int) {
        context.settingsDataStore.edit { it[Keys.LAST_FAST_FORWARD_SPEED] = speed.coerceAtLeast(1) }
    }

    suspend fun setTouchSensitivity(sensitivity: String) {
        context.settingsDataStore.edit { it[Keys.TOUCH_SENSITIVITY] = sensitivity }
    }

    suspend fun setTouchPreset(consoleId: String, preset: String) {
        val value = preset.takeIf { it in SettingsData.TOUCH_PRESETS } ?: SettingsData.TOUCH_PRESET_CLASSIC
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.TOUCH_PRESETS].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeStringMap(raw)
            if (decoded == null) preserveCorrupt(prefs, Keys.TOUCH_PRESETS_CORRUPT, raw)
            val current = (decoded ?: emptyMap()).toMutableMap()
            if (value == SettingsData.TOUCH_PRESET_CLASSIC) current.remove(consoleId) else current[consoleId] = value
            if (current.isEmpty()) prefs.remove(Keys.TOUCH_PRESETS)
            else prefs[Keys.TOUCH_PRESETS] = json.encodeToString(stringMapSerializer, current)
        }
    }

    suspend fun setTouchLayout(consoleId: String, portrait: Boolean, layout: TouchOrientationLayout) {
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.TOUCH_LAYOUTS].orEmpty()
            val decoded = if (raw.isBlank()) emptyMap() else decodeTouchLayouts(raw)
            if (raw.isNotBlank() && decoded == null) preserveCorrupt(prefs, Keys.TOUCH_LAYOUTS_CORRUPT, raw)
            val current = (decoded ?: emptyMap()).toMutableMap()
            val updated = (current[consoleId] ?: TouchConsoleLayout())
                .withOrientation(portrait, layout.sanitized())
            if (updated.isEmpty) current.remove(consoleId) else current[consoleId] = updated
            if (current.isEmpty()) {
                prefs.remove(Keys.TOUCH_LAYOUTS)
            } else {
                prefs[Keys.TOUCH_LAYOUTS] =
                    json.encodeToString(TouchLayoutStore.serializer(), TouchLayoutStore(consoles = current))
            }
        }
    }

    suspend fun setPhonePadMethod(storedValue: String) {
        val method = PhonePadConnectionMethod.fromStoredValue(storedValue)
        context.settingsDataStore.edit { it[Keys.PHONE_PAD_METHOD] = method.storedValue }
    }

    suspend fun recordMiniGameScore(gameId: String, score: Int) {
        if (gameId.isBlank() || score <= 0) return
        context.settingsDataStore.edit { prefs ->
            val current = parseMiniGameScores(prefs[Keys.MINI_GAME_HIGH_SCORES].orEmpty()).toMutableMap()
            if (score <= (current[gameId] ?: 0)) return@edit
            current[gameId] = score
            prefs[Keys.MINI_GAME_HIGH_SCORES] = json.encodeToString(devicePlayersSerializer, current)
        }
    }

    suspend fun setPhonePadLayout(
        consoleId: String, variant: String, navigation: Boolean, portrait: Boolean, layout: TouchOrientationLayout
    ) {
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.PHONE_PAD_LAYOUTS].orEmpty()
            val decoded = PhonePadLayoutCodec.decode(raw)
            if (decoded == null) preserveCorrupt(prefs, Keys.PHONE_PAD_LAYOUTS_CORRUPT, raw)
            val next = PhonePadLayoutCodec.updated(decoded ?: emptyMap(),
                PhonePadLayoutStore.key(consoleId, variant, navigation), portrait, layout)
            if (next.isEmpty()) prefs.remove(Keys.PHONE_PAD_LAYOUTS)
            else prefs[Keys.PHONE_PAD_LAYOUTS] = PhonePadLayoutCodec.encode(next)
        }
    }

    suspend fun setAutoSaveState(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_SAVE_STATE] = enabled }
    }

    suspend fun setStartupBehavior(behavior: String) {
        context.settingsDataStore.edit {
            it[Keys.STARTUP_BEHAVIOR] = when (behavior) {
                SettingsData.STARTUP_RESUME, SettingsData.STARTUP_FRESH -> behavior
                else -> SettingsData.STARTUP_ASK
            }
        }
    }

    suspend fun setLibrarySort(sort: String) {
        context.settingsDataStore.edit {
            it[Keys.LIBRARY_SORT] = when (sort) {
                SettingsData.SORT_RECENT, SettingsData.SORT_TITLE, SettingsData.SORT_PLAYTIME,
                SettingsData.SORT_DEFAULT -> sort
                else -> SettingsData.SORT_DEFAULT
            }
        }
    }

    suspend fun setConsoleSort(sort: String) {
        context.settingsDataStore.edit {
            it[Keys.CONSOLE_SORT] = sort.takeIf { id -> id in SettingsData.CONSOLE_SORTS }
                ?: SettingsData.CONSOLE_SORT_YEAR
        }
    }

    suspend fun setConsoleCustomOrder(ids: List<String>) {
        val clean = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.CONSOLE_CUSTOM_ORDER].orEmpty()
            if (raw.isNotBlank() && decodeStringList(raw) == null) {
                preserveCorrupt(prefs, Keys.CONSOLE_CUSTOM_ORDER_CORRUPT, raw)
            }
            if (clean.isEmpty()) prefs.remove(Keys.CONSOLE_CUSTOM_ORDER)
            else prefs[Keys.CONSOLE_CUSTOM_ORDER] = json.encodeToString(stringListSerializer, clean)
        }
    }

    suspend fun addCustomCatalogSource(source: CustomCatalogSource) {
        context.settingsDataStore.edit { prefs ->
            val sources = decodeCatalogSources(prefs[Keys.CUSTOM_CATALOG_SOURCES])
            val updated = if (sources.none { it.url == source.url }) sources + source
            else sources.map { if (it.url == source.url) source else it }
            prefs[Keys.CUSTOM_CATALOG_SOURCES] = json.encodeToString(catalogSourcesSerializer, updated)
        }
    }

    suspend fun clearCustomCatalogSources() {
        context.settingsDataStore.edit { it.remove(Keys.CUSTOM_CATALOG_SOURCES) }
    }

    suspend fun hasCustomCatalogSource(url: String): Boolean =
        decodeCatalogSources(context.settingsDataStore.data.first()[Keys.CUSTOM_CATALOG_SOURCES])
            .any { it.url == url }

    suspend fun removeCustomCatalogSource(source: CustomCatalogSource) {
        context.settingsDataStore.edit { prefs ->
            val updated = decodeCatalogSources(prefs[Keys.CUSTOM_CATALOG_SOURCES]).filterNot { it.url == source.url }
            if (updated.isEmpty()) prefs.remove(Keys.CUSTOM_CATALOG_SOURCES)
            else prefs[Keys.CUSTOM_CATALOG_SOURCES] = json.encodeToString(catalogSourcesSerializer, updated)
        }
    }

    suspend fun setAllowExternalLocalNetwork(allowed: Boolean) {
        context.settingsDataStore.edit { it[Keys.EXTERNAL_LOCAL_NETWORK] = allowed }
    }

    suspend fun recordCompletedPlaySession(sessionSeconds: Long) {
        if (!com.retrobit.app.review.InAppReviewPolicy.countsAsSession(sessionSeconds)) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.REVIEW_PLAY_SESSIONS] ?: 0
            prefs[Keys.REVIEW_PLAY_SESSIONS] = current + 1
            if (com.retrobit.app.review.InAppReviewPolicy.qualifiesForPrompt(sessionSeconds)) {
                prefs[Keys.REVIEW_PENDING_PROMPT] = true
            }
        }
    }

    suspend fun markReviewPrompted(nowMs: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.REVIEW_PENDING_PROMPT] = false
            prefs[Keys.REVIEW_PROMPT_COUNT] = (prefs[Keys.REVIEW_PROMPT_COUNT] ?: 0) + 1
            prefs[Keys.REVIEW_LAST_PROMPT_MS] = nowMs
        }
    }

    suspend fun clearPendingReviewPrompt() {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.REVIEW_PENDING_PROMPT] = false
        }
    }

    private fun decodeCatalogSources(raw: String?): List<CustomCatalogSource> =
        raw?.let { runCatching { json.decodeFromString(catalogSourcesSerializer, it) }.getOrNull() }.orEmpty()

    private fun parseStringMap(str: String): Map<String, String> {
        if (str.isBlank()) return emptyMap()
        return decodeStringMap(str) ?: emptyMap()
    }

    private fun parseMiniGameScores(str: String): Map<String, Int> {
        if (str.isBlank()) return emptyMap()
        return runCatching { json.decodeFromString(devicePlayersSerializer, str) }
            .getOrDefault(emptyMap())
    }

    private fun decodeStringMap(str: String): Map<String, String>? =
        runCatching { json.decodeFromString(stringMapSerializer, str) }
            .onFailure { Log.w(TAG, "custom_covers decode failed (${it.javaClass.simpleName})") }
            .getOrNull()

    private fun parseTouchLayouts(str: String): Map<String, TouchConsoleLayout> {
        if (str.isBlank()) return emptyMap()
        return decodeTouchLayouts(str)?.mapValues { it.value.sanitized() } ?: emptyMap()
    }

    private fun decodeTouchLayouts(str: String): Map<String, TouchConsoleLayout>? =
        runCatching { json.decodeFromString(TouchLayoutStore.serializer(), str) }
            .onFailure { Log.w(TAG, "touch_layouts decode failed (${it.javaClass.simpleName})") }
            .getOrNull()
            ?.takeIf { it.version == TouchLayoutStore.CURRENT_VERSION }
            ?.consoles

    private fun parseStringList(str: String): List<String> {
        if (str.isBlank()) return emptyList()
        return decodeStringList(str) ?: emptyList()
    }

    private fun decodeStringList(str: String): List<String>? =
        runCatching { json.decodeFromString(stringListSerializer, str) }
            .onFailure { Log.w(TAG, "console_custom_order decode failed (${it.javaClass.simpleName})") }
            .getOrNull()

    private fun parseMapping(str: String): Map<Int, Int> {
        if (str.isBlank()) return emptyMap()
        return str.split(',').mapNotNull { part ->
            val sub = part.split(':')
            if (sub.size == 2) {
                val k = sub[0].toIntOrNull()
                val v = sub[1].toIntOrNull()
                if (k != null && v != null) k to v else null
            } else null
        }.toMap()
    }

    private fun serializeMapping(m: Map<Int, Int>): String =
        m.entries.joinToString(",") { "${it.key}:${it.value}" }
}
