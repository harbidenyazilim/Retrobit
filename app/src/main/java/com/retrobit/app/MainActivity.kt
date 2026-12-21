package com.retrobit.app

import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.retrobit.app.ui.components.GamepadInput
import com.retrobit.app.ui.components.GamepadNavigation
import com.retrobit.app.ui.components.GamepadSession
import com.retrobit.app.ui.components.HatDpad
import com.retrobit.app.ui.player.ControllerPorts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.IntentCompat
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.retrobit.app.data.SettingsData
import com.retrobit.app.review.InAppReview
import com.retrobit.app.review.InAppReviewPolicy
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import com.retrobit.app.ui.components.LocalUiSounds
import com.retrobit.app.ui.components.UiSounds
import com.retrobit.app.ui.components.rememberUiSounds
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.ui.RetrobitApp
import com.retrobit.app.ui.components.GamepadKeyGuard
import com.retrobit.app.ui.theme.RetrobitTheme

import com.retrobit.app.ui.screens.PhonePadLan
import com.retrobit.app.ui.screens.RemotePadInput

class MainActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by viewModels()
    private val romFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::importRomFolder)
    }
    private val gamepadNavigation = GamepadNavigation(holdUp = true) { dispatchKeyEvent(it) }
    private val hats = mutableMapOf<Int, HatDpad>()
    private val inputManager by lazy { getSystemService(InputManager::class.java) }
    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = Unit
        override fun onInputDeviceChanged(deviceId: Int) = releaseNavigation(deviceId)
        override fun onInputDeviceRemoved(deviceId: Int) = releaseNavigation(deviceId)
    }
    private var uiSounds: UiSounds? = null
    private var inputModeManager: androidx.compose.ui.input.InputModeManager? = null
    private val backKeysDown = mutableSetOf<Pair<Int, Int>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val keepSplashUntil = android.os.SystemClock.uptimeMillis() + 2_000L
        splash.setKeepOnScreenCondition {
            android.os.SystemClock.uptimeMillis() < keepSplashUntil &&
                !viewModel.libraryError.value &&
                (!viewModel.settingsLoaded.value || !viewModel.libraryLoaded.value)
        }
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        if (savedInstanceState == null) {
            handleRomIntent(intent)
        }
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
            val library by viewModel.library.collectAsStateWithLifecycle()
            val livePreview by viewModel.livePreview.collectAsStateWithLifecycle()
            LaunchedEffect(settingsLoaded, settings.language) {
                if (settingsLoaded) {
                    val locales = if (settings.language == SettingsData.LANGUAGE_SYSTEM) {
                        LocaleListCompat.getEmptyLocaleList()
                    } else {
                        LocaleListCompat.forLanguageTags(settings.language)
                    }
                    AppCompatDelegate.setApplicationLocales(locales)
                }
            }
            LaunchedEffect(settingsLoaded, settings.reviewPendingPrompt, library.size) {
                if (settingsLoaded && settings.reviewPendingPrompt) {
                    val totalPlaySeconds = library.sumOf { it.playSeconds }
                    val nowMs = System.currentTimeMillis()
                    if (InAppReviewPolicy.shouldPrompt(
                            pendingPrompt = true,
                            completedSessions = settings.reviewPlaySessions,
                            totalPlaySeconds = totalPlaySeconds,
                            promptCount = settings.reviewPromptCount,
                            lastPromptMs = settings.reviewLastPromptMs,
                            nowMs = nowMs
                        )
                    ) {
                        delay(700L)
                        viewModel.markReviewPrompted(nowMs)
                        InAppReview.requestAndLaunch(this@MainActivity)
                    } else {
                        viewModel.clearPendingReviewPrompt()
                    }
                }
            }
            val sounds = rememberUiSounds(settings.uiSounds)
            val modeManager = androidx.compose.ui.platform.LocalInputModeManager.current
            SideEffect {
                uiSounds = sounds
                inputModeManager = modeManager
            }
            CompositionLocalProvider(LocalUiSounds provides sounds) {
                RetrobitTheme(
                    themeId = livePreview?.themeId ?: settings.effectiveTheme,
                    paletteId = livePreview?.paletteId ?: settings.effectiveMaterialPalette
                ) {
                    RetrobitApp(viewModel, onSelectRomFolder = { romFolderPicker.launch(null) })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleRomIntent(intent)
    }

    private val remotePad = RemotePadInput({ dispatchKeyEvent(it) })

    override fun onResume() {
        PhonePadLan.attach(this, sink = remotePad::update)
        super.onResume()
        inputManager.registerInputDeviceListener(inputListener, null)
        viewModel.refreshCores()
        viewModel.refreshBilling()
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (PhonePadLan.isRemoteDevice(event.deviceId) ||
            event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        ) {
            inputModeManager?.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard)
        }
        GamepadSession.noteSource(event.source, event.deviceId)
        uiSounds?.observeKey(event)
        if (event.keyCode == KeyEvent.KEYCODE_DEL || event.keyCode == KeyEvent.KEYCODE_FORWARD_DEL) {
            return super.dispatchKeyEvent(event)
        }
        val translated = com.retrobit.app.ui.components.GamepadProfiles.translateFrontendKey(
            event, viewModel.settings.value
        )
        if (translated.keyCode == KeyEvent.KEYCODE_BUTTON_B ||
            translated.keyCode == KeyEvent.KEYCODE_BUTTON_2
        ) {
            val source = translated.deviceId to translated.keyCode
            if (translated.action == KeyEvent.ACTION_DOWN) {
                if (translated.repeatCount == 0) backKeysDown.add(source)
            } else if (translated.action == KeyEvent.ACTION_UP) {
                val owned = backKeysDown.remove(source)
                // A synthetic BACK sent through the view tree is not guaranteed to reach the dispatcher.
                if (owned && !translated.isCanceled) {
                    onBackPressedDispatcher.onBackPressed()
                }
            }
            return true
        }
        val mapped = when (translated.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1 -> KeyEvent.KEYCODE_DPAD_CENTER
            else -> null
        }
        val keyCode = mapped ?: translated.keyCode
        if (translated.action == KeyEvent.ACTION_UP &&
            (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) &&
            GamepadKeyGuard.consumeCenterUp()
        ) {
            return true
        }
        if (mapped == null) return super.dispatchKeyEvent(translated)
        return super.dispatchKeyEvent(GamepadInput.remap(translated, keyCode))
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        GamepadSession.noteSource(event.source, event.deviceId)
        val device = event.device
        if (event.actionMasked == MotionEvent.ACTION_MOVE && event.deviceId > 0 &&
            !event.isFromSource(InputDevice.SOURCE_CLASS_POINTER) && device != null && ControllerPorts.isPad(device)
        ) {
            val hat = hats.getOrPut(event.deviceId) { HatDpad() }
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            if (GamepadInput.direction(hatX, hatY) != 0) {
                gamepadNavigation.releaseDevice(event.deviceId)
                dispatchHat(hat, event.deviceId, event.eventTime, hatX, hatY)
                return true
            }
            val hatReleased = dispatchHat(hat, event.deviceId, event.eventTime, hatX, hatY)
            return gamepadNavigation.onMotion(event, includeHat = false) ||
                hatReleased || super.dispatchGenericMotionEvent(event)
        }
        return gamepadNavigation.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    private fun dispatchHat(hat: HatDpad, deviceId: Int, time: Long, x: Float, y: Float): Boolean =
        hat.update(x, y, time) { action, key, downTime ->
            dispatchKeyEvent(KeyEvent(downTime, time, action, key, 0, 0, deviceId, 0, 0, InputDevice.SOURCE_DPAD))
        }

    private fun releaseNavigation(deviceId: Int) {
        hats.remove(deviceId)?.let { dispatchHat(it, deviceId, SystemClock.uptimeMillis(), 0f, 0f) }
        gamepadNavigation.releaseDevice(deviceId)
    }

    private fun resetNavigation() {
        hats.keys.toList().forEach(::releaseNavigation)
        gamepadNavigation.reset()
    }

    override fun onPause() {
        com.retrobit.app.ui.screens.PhonePadLobby.showCode = false
        PhonePadLan.detach(this)
        remotePad.clear()
        backKeysDown.clear()
        inputManager.unregisterInputDeviceListener(inputListener)
        resetNavigation()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() else resetNavigation()
    }

    /** Same full-screen rule as the player: the status and navigation bars stay out of the way. */
    private fun hideSystemBars() {
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun handleRomIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data?.let { uri ->
                if (uri.scheme.equals("retrobit", true)) viewModel.handleExternalLink(uri.toString())
                else viewModel.handleImportFiles(listOf(uri), intent.type)
            }
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE ->
                viewModel.handleImportFiles(intent.shareUris(), intent.type)
        }
    }

    private fun Intent.shareUris(): List<Uri> = try {
        when (action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
                    .orEmpty().filterIsInstance<Uri>()
            else -> emptyList()
        }
    } catch (_: RuntimeException) {
        // An exported activity may receive a malformed parcel or a mismatched legacy extra.
        emptyList()
    }
}
