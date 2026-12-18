package com.retrobit.app.ui.player

import com.retrobit.app.ui.screens.PhonePadLan
import com.retrobit.app.ui.screens.RemotePadInput
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.hardware.input.InputManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.ui.components.LocalUiSounds
import com.retrobit.app.ui.components.UiSounds
import com.retrobit.app.ui.components.rememberUiSounds
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.retrobit.app.R
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.theme.RetrobitTheme
import com.retrobit.app.ui.components.GamepadInput
import com.retrobit.app.ui.components.GamepadSession
import com.retrobit.app.ui.components.GamepadKeyGuard
import com.retrobit.app.ui.components.GamepadNavigation
import com.retrobit.app.ui.components.ImmediateMenuCombo
import com.retrobit.app.ui.components.InputDispatchTrace
import com.retrobit.app.ui.components.InputLatencyProbe
import com.retrobit.app.ui.components.CoalescingMotionQueue
import com.retrobit.app.ui.components.MenuComboAction
import com.retrobit.app.ui.components.PhysicalKeySource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LibretroDroid
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first

/** Retain bytes, never a native surface/activity, across configuration recreation. */
class RetainedPlayerSession : ViewModel() {
    var gameId: String = ""
    var choice: String? = null
    var state: ByteArray? = null
    var sram: ByteArray? = null
    var markedPlayed: Boolean = false
}

// Matches the LibretroDroid bridge action that preserves a remote tap until the next core frame.
internal const val CORE_REMOTE_KEY_RELEASE = -1

internal class ControllerNeutralGate {
    private val held = mutableSetOf<Int>()
    private val blocked = mutableSetOf<Int>()

    fun update(deviceId: Int, pressed: Boolean, blockWhilePressed: Boolean = false): Boolean {
        if (pressed) {
            held.add(deviceId)
            if (blockWhilePressed) blocked.add(deviceId)
        } else {
            held.remove(deviceId)
            blocked.remove(deviceId)
        }
        return deviceId !in blocked
    }

    fun reset() { blocked += held }
    fun remove(deviceId: Int) { held.remove(deviceId); blocked.remove(deviceId) }
    fun clear() { held.clear(); blocked.clear() }
}

class RetroPlayerActivity : AppCompatActivity() {
    private var exitReason = "lifecycle_destroy"

    companion object {
        const val EXTRA_LIBRARY_ID = "extra_library_id"

        private const val TRIGGER_THRESHOLD = 0.5f
        private const val MENU_HOLD_MS = 650L

        private val menuComboKeys = setOf(
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START
        )

        private val DPAD_KEYCODES = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }

    private val controller = PlayerController()
    private val inputLatencyProbe = InputLatencyProbe()
    private val coreInputLatencyProbe = InputLatencyProbe()
    private val inputLatencyDispatcher = Dispatchers.Default.limitedParallelism(1)
    private var currentInputTrace: InputDispatchTrace? = null
    private var uiSounds: UiSounds? = null
    private val gamepadNavigation = GamepadNavigation { dispatchKeyEvent(it) }
    private val ports = ControllerPorts()
    private var physicalPortsSeeded = false
    private val usedPorts = mutableSetOf(0)
    private val pressedCoreKeys = mutableSetOf<Pair<Int, Int>>()
    /** Physical source -> (port, mapped key). */
    private val heldCoreTargets = mutableMapOf<PhysicalKeySource, Pair<Int, Int>>()
    private val axisCoreTargets = mutableMapOf<Pair<Int, Int>, Pair<Int, Int>>()
    private val motionSources = ControllerMotionSources()
    private val sentMotions = mutableMapOf<Pair<Int, Int>, Pair<Float, Float>>()
    private var coreMotionView: GLRetroView? = null
    private var coreMotionQueue: CoalescingMotionQueue? = null
    private val axisNeedsNeutral = mutableSetOf<String>()
    private val rawAxisTriggers = mutableSetOf<String>()
    private val navigationGate = ControllerNeutralGate()
    private val leftStickGate = ControllerNeutralGate()
    private val rightStickGate = ControllerNeutralGate()
    private val physicalKeysDown = mutableSetOf<PhysicalKeySource>()
    private val blockedUntilUp = mutableSetOf<PhysicalKeySource>()
    private val menuConfirmDown = mutableSetOf<PhysicalKeySource>()
    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            val device = InputDevice.getDevice(deviceId) ?: return
            val port = ports.add(device, gamepadDevicePlayers[device.descriptor]?.minus(1)) ?: return
            Toast.makeText(
                this@RetroPlayerActivity,
                getString(R.string.player_controller_connected, port + 1, device.name),
                Toast.LENGTH_SHORT
            ).show()
        }
        override fun onInputDeviceChanged(deviceId: Int) {
            releaseDeviceInput(deviceId)
            ports.invalidate(deviceId)
            val device = InputDevice.getDevice(deviceId)
            if (device != null && ports.isPadCached(device)) {
                if (ports.seatFor(deviceId) == null) onInputDeviceAdded(deviceId)
            } else onInputDeviceRemoved(deviceId)
        }
        override fun onInputDeviceRemoved(deviceId: Int) {
            releaseDeviceInput(deviceId)
            val port = ports.release(deviceId)
            if (port != null) {
                Toast.makeText(
                    this@RetroPlayerActivity,
                    getString(R.string.player_controller_disconnected, port + 1),
                    Toast.LENGTH_SHORT
                ).show()
                if (gamepadPauseOnDisconnect && gameplayInputActive()) {
                    controller.onRequestPause?.invoke()
                }
            }
        }
    }
    private lateinit var retainedSession: RetainedPlayerSession
    private lateinit var rumbleController: RumbleController
    private lateinit var turboEngine: TurboEngine
    private val pspVirtualKeysHeld = mutableMapOf<Int, Set<Int>>()

    private val comboHandler = Handler(Looper.getMainLooper())
    private val comboChecks = mutableMapOf<Int, Runnable>()

    private val menuCombo = ImmediateMenuCombo()

    private var gamepadLayout: String = SettingsData.GAMEPAD_XBOX
    private var gamepadCustomMapping: Map<Int, Int> = emptyMap()
    private var gamepadDeviceLayouts: Map<String, String> = emptyMap()
    private var gamepadDeviceBindings: Map<String, Map<String, Int>> = emptyMap()
    private var gamepadDevicePlayers: Map<String, Int> = emptyMap()
    private var analogTuning: com.retrobit.app.ui.components.AnalogTuning = com.retrobit.app.ui.components.AnalogTuning()
    private var consolePreset: String = com.retrobit.app.ui.components.GamepadProfiles.PRESET_DEFAULT
    private var swapDpadRightAnalog: Boolean = false
    private val swappedDpadHeld = mutableMapOf<Int, MutableSet<Int>>()
    private val swappedRightVirtualKeysHeld = mutableMapOf<Int, Set<Int>>()
    private var mirrorEnabled = false
    private val stickDirection = IntArray(ControllerPorts.MAX_PORTS)
    private val physicalDirection = IntArray(ControllerPorts.MAX_PORTS)
    private val sentDirection = IntArray(ControllerPorts.MAX_PORTS)
    // Commands are immutable so the GL queue can safely consume an older transition.
    private val directionCommands = Array(ControllerPorts.MAX_PORTS) { port ->
        Array(16) { direction ->
            val x = StickDpad.dx(direction).toFloat()
            val y = StickDpad.dy(direction).toFloat()
            Runnable { LibretroDroid.onMotionEvent(port, GLRetroView.MOTION_SOURCE_DPAD, x, y) }
        }
    }

    private fun sendMirror(view: GLRetroView, port: Int) {
        val next = if (physicalDirection[port] == 0) stickDirection[port] else 0
        if (sentDirection[port] == next) return
        sentDirection[port] = next
        view.queueEvent(directionCommands[port][next])
    }

    internal fun touchPointerDispatch(active: Boolean) {
        val isTv = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        if (!isTv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.decorView.requestUnbufferedDispatch(if (active) InputDevice.SOURCE_CLASS_POINTER else 0)
        }
    }

    private var neogeoCoinDownAtMs: Long = 0L
    private var neogeoCoinReleaseRunnable: Runnable? = null
    private var gamepadPauseOnDisconnect: Boolean = true
    private var keyboardPlayerEnabled: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rumbleController = RumbleController(this) { port, weak, strong ->
            PhonePadLan.setRumbleForPort(port, weak, strong)
        }
        turboEngine = TurboEngine(lifecycleScope) { port, keyCode, pressed ->
            val view = controller.view ?: return@TurboEngine
            sendCoreKey(view, if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, port to keyCode)
        }
        controller.onRumbleEvent = { port, weak, strong ->
            rumbleController.applyRumble(
                port = port,
                weak = weak,
                strong = strong,
                deviceForPort = { p -> ports.deviceIdForPort(p)?.let { id -> if (!PhonePadLan.isRemoteDevice(id) && id > 0) InputDevice.getDevice(id) else null } },
                isRemotePort = { p -> ports.deviceIdForPort(p)?.let(PhonePadLan::isRemoteDevice) == true },
                fallbackToPhone = ports.padCount == 0
            )
        }
        controller.onInputReset = ::resetInput
        controller.onTouchKey = ::touchKey
        controller.onTouchMotion = ::touchMotion
        controller.padCount = { ports.assignments().keys.count(::isActivePad) }
        controller.onSwapPlayers = {
            if (ports.assignments().keys.count(::isActivePad) < 2) false else {
                resetInput()
                ports.rotate(::isActivePad)
                persistSeats()
                true
            }
        }
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        volumeControlStream = AudioManager.STREAM_MUSIC
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val app = application as RetrobitApplication
        retainedSession = ViewModelProvider(this)[RetainedPlayerSession::class.java]
        controller.session = retainedSession
        if (retainedSession.choice == null) {
            retainedSession.choice = savedInstanceState?.getString("startup_choice")
            retainedSession.markedPlayed = savedInstanceState?.getBoolean("startup_marked") ?: false
        }
        lifecycleScope.launch {
            val initial = app.container.settingsRepository.settings.first()
            gamepadDevicePlayers = initial.gamepadDevicePlayers
            val inputManager = getSystemService(InputManager::class.java)
            ports.seed(
                inputManager.inputDeviceIds.toList().mapNotNull { InputDevice.getDevice(it) },
                preferredSeats()
            )
            physicalPortsSeeded = true
            syncPhonePadSeats(PhonePadLan.peerSeats)
            inputManager.registerInputDeviceListener(inputListener, comboHandler)
            val game = withContext(Dispatchers.IO) {
                if (!app.container.libraryRepository.awaitLoad()) return@withContext null
                resolveGame(app, intent)
            }
            if (game == null) {
                exitReason = "game_missing"
                finish()
            } else showPlayer(app, game)
        }
    }

    private fun showPlayer(app: RetrobitApplication, game: LibraryGame) {
        if (retainedSession.gameId != game.id) {
            if (retainedSession.gameId.isNotEmpty()) {
                retainedSession.choice = null
                retainedSession.state = null
                retainedSession.sram = null
                retainedSession.markedPlayed = false
            }
            retainedSession.gameId = game.id
        }
        lifecycleScope.launch {
            app.container.settingsRepository.settings.collect { s ->
                val prefs = s.effectiveGamepad(game.id, game.consoleId)
                val preset = s.effectiveConsolePreset(game.id, game.consoleId)
                val turboKeys = s.effectiveTurboKeys(game.id, game.consoleId)
                val seatsChanged = gamepadDevicePlayers != s.gamepadDevicePlayers
                if (gamepadLayout != prefs.layout || gamepadCustomMapping != prefs.mapping ||
                    gamepadDeviceLayouts != s.gamepadDeviceLayouts ||
                    gamepadDeviceBindings != s.gamepadDeviceBindings ||
                    swapDpadRightAnalog != prefs.swapDpadRightAnalog || seatsChanged ||
                    consolePreset != preset || turboEngine.turboKeys != turboKeys
                ) resetInput()
                gamepadLayout = prefs.layout
                gamepadCustomMapping = prefs.mapping
                gamepadDeviceLayouts = s.gamepadDeviceLayouts
                gamepadDeviceBindings = s.gamepadDeviceBindings
                gamepadDevicePlayers = s.gamepadDevicePlayers
                analogTuning = s.effectiveAnalogTuning(game.id, game.consoleId)
                consolePreset = preset
                mirrorEnabled = !prefs.swapDpadRightAnalog && StickDpad.shouldMirrorLeftStickToDpad(game.consoleId, preset)
                swapDpadRightAnalog = prefs.swapDpadRightAnalog
                gamepadPauseOnDisconnect = s.gamepadPauseOnDisconnect
                keyboardPlayerEnabled = s.keyboardPlayerEnabled
                rumbleController.enabled = s.gamepadRumbleEnabled
                rumbleController.strengthScale = s.gamepadRumbleStrength
                turboEngine.rateHz = s.effectiveTurboRateHz(game.id, game.consoleId)
                turboEngine.turboKeys = turboKeys
                if (seatsChanged) {
                    val remoteSeats = ports.assignments().filterKeys(PhonePadLan::isRemoteDevice)
                    ports.clear()
                    ports.seed(
                        getSystemService(InputManager::class.java).inputDeviceIds.toList()
                            .mapNotNull { InputDevice.getDevice(it) },
                        preferredSeats()
                    )
                    remoteSeats.forEach { (id, seat) -> ports.add(id, seat) }
                    syncPhonePadSeats(PhonePadLan.peerSeats)
                }
            }
        }

        setContent {
            val settings by app.container.settingsRepository.settings.collectAsStateWithLifecycle(SettingsData())
            val sounds = rememberUiSounds(settings.uiSounds)
            SideEffect { uiSounds = sounds }
            CompositionLocalProvider(LocalUiSounds provides sounds) {
                RetrobitTheme {
                    PlayerScreen(
                        game = game,
                        controller = controller,
                        onExit = { reason ->
                            exitReason = reason
                            finishNoFlash()
                        }
                    )
                }
            }
        }
    }

    private fun finishNoFlash() {
        controller.view?.let { view ->
            runCatching { view.audioEnabled = false }
            runCatching { view.onPause() }
        }
        controller.onDisposeSurface?.invoke()
        finish()
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun preferredSeats(): Map<String, Int> = gamepadDevicePlayers.mapValues { it.value - 1 }

    /** Saves the in-game order so the same pads return to these seats next launch. */
    private fun persistSeats() {
        val seats = ports.assignments().mapNotNull { (deviceId, port) ->
            val descriptor = when {
                deviceId == com.retrobit.app.ui.components.GamepadProfiles.KEYBOARD_DEVICE_ID ->
                    com.retrobit.app.ui.components.GamepadProfiles.KEYBOARD_DESCRIPTOR
                PhonePadLan.isRemoteDevice(deviceId) -> "phonepad:${PhonePadLan.seatOf(deviceId)}"
                else -> InputDevice.getDevice(deviceId)?.descriptor
            }
            descriptor?.let { it to port + 1 }
        }.toMap()
        if (seats.isEmpty()) return
        lifecycleScope.launch {
            (application as RetrobitApplication).container.settingsRepository
                .setGamepadDeviceSeats(seats)
        }
    }

    private fun resolveGame(app: RetrobitApplication, intent: Intent?): LibraryGame? {
        val id = intent?.getStringExtra(EXTRA_LIBRARY_ID) ?: return null
        return app.container.libraryRepository.library.value.firstOrNull { it.id == id }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    private fun gameplayInputActive(): Boolean =
        controller.view != null && controller.coreLoaded && controller.inputReady &&
            !controller.menuOpen && !controller.pickerOpen

    private fun recordInputLatency(eventTime: Long, receivedAt: Long) {
        val report = inputLatencyProbe.record(eventTime, receivedAt) ?: return
        lifecycleScope.launch(inputLatencyDispatcher) {
            inputLatencyProbe.logIfCurrent(report) { snapshot ->
                Log.i("PlayerInput", "Event age ms samples=${snapshot.sampleCount} " +
                    "invalid=${snapshot.invalidAgeCount} p50=${snapshot.p50} " +
                    "p95=${snapshot.p95} max=${snapshot.max}")
            }
        }
    }

    private fun recordCoreInputLatency(enqueuedAt: Long, consumedAt: Long, generation: Long) {
        val report = coreInputLatencyProbe.record(enqueuedAt, consumedAt, generation) ?: return
        lifecycleScope.launch(inputLatencyDispatcher) {
            coreInputLatencyProbe.logIfCurrent(report) { snapshot ->
                Log.i("PlayerInput", "Enqueue-to-core ms samples=${snapshot.sampleCount} " +
                    "invalid=${snapshot.invalidAgeCount} p50=${snapshot.p50} " +
                    "p95=${snapshot.p95} max=${snapshot.max}")
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val eventTime = event.eventTime
        val receivedAt = SystemClock.uptimeMillis()
        GamepadSession.noteSource(event.source, event.deviceId)
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) {
            return super.dispatchKeyEvent(event)
        }
        val bindingId = GamepadInput.bindingId(event.keyCode, event.scanCode)
        val key = GamepadInput.physicalKey(event.keyCode, event.scanCode,
            event.device?.descriptor?.let { gamepadDeviceBindings[it] }.orEmpty())
        val source = PhysicalKeySource(event.deviceId, key, bindingId)
        val remapped = if (key == event.keyCode) event else GamepadInput.remap(event, key)
        val sampleLatency = PhonePadLan.isRemoteDevice(event.deviceId) || ports.isPadKeyCached(event.source, event.device)
        if (sampleLatency && event.action == KeyEvent.ACTION_DOWN) controller.lastPadId = event.deviceId
        return dispatchPhysicalKeyEvent(remapped, source, eventTime, receivedAt, sampleLatency)
    }

    private fun dispatchPhysicalKeyEvent(
        event: KeyEvent,
        source: PhysicalKeySource,
        eventTime: Long,
        receivedAt: Long,
        sampleLatency: Boolean
    ): Boolean {
        val trace = InputDispatchTrace(keySource = source, sampleLatency = sampleLatency)
        val previousTrace = currentInputTrace
        currentInputTrace = trace
        val handled = try {
            dispatchPhysicalKeyEvent(event, source)
        } finally {
            currentInputTrace = previousTrace
        }
        if (trace.forwarded && trace.sampleLatency) recordInputLatency(eventTime, receivedAt)
        return handled
    }

    private fun speedKey(device: Int, key: Int, down: Boolean, axis: Boolean = false) {
        if (key != KeyEvent.KEYCODE_BUTTON_L1 && key != KeyEvent.KEYCODE_BUTTON_R2) return
        if (controller.shoulders.update(device, key, down, axis)) {
            controller.shoulders.startHold(device, lifecycleScope) {
                if (hasWindowFocus() && gameplayInputActive() && !controller.emulationPaused) {
                    controller.onSpeedHold?.invoke()
                }
            }
        }
    }

    private fun dispatchPhysicalKeyEvent(event: KeyEvent, source: PhysicalKeySource): Boolean {
        val deviceId = event.deviceId
        val physical = GamepadInput.canonicalKey(event.keyCode)
        if (event.action == KeyEvent.ACTION_UP || event.isCanceled) speedKey(deviceId, physical, false)
        val confirm = physical in setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER)
        if (event.action == KeyEvent.ACTION_UP && event.isCanceled) {
            if (confirm) GamepadKeyGuard.consumeCenterUp()
            physicalKeysDown.remove(source)
            blockedUntilUp.remove(source)
            menuConfirmDown.remove(source)
            menuCombo.release(source)
            val dpadBit = when (physical) {
                KeyEvent.KEYCODE_DPAD_UP -> StickDpad.UP
                KeyEvent.KEYCODE_DPAD_DOWN -> StickDpad.DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> StickDpad.LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> StickDpad.RIGHT
                else -> 0
            }
            controller.view?.let { view ->
                releaseGamepadKey(view, source)
                if (dpadBit != 0 && mirrorEnabled) {
                    val port = ports.seatFor(deviceId)
                    if (port != null && port in 0 until ControllerPorts.MAX_PORTS) {
                        physicalDirection[port] = physicalDirection[port] and dpadBit.inv()
                        sendMirror(view, port)
                    }
                }
            }
            return true
        }
        val down = event.action == KeyEvent.ACTION_DOWN
        // Do not swallow the key-up of a press this activity already owns.
        if (confirm && !down && source !in physicalKeysDown && GamepadKeyGuard.consumeCenterUp()) {
            menuConfirmDown.remove(source)
            blockedUntilUp.remove(source)
            return true
        }
        // Handle BACK / HOME-MENU before blockedUntilUp so resetInput() can never swallow a BACK key-up.
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE ||
            (controller.pickerOpen && event.keyCode == KeyEvent.KEYCODE_ESCAPE)
        ) {
            uiSounds?.observeKey(event)
            if (down) return true
            if (!event.isCanceled) onBackPressedDispatcher.onBackPressed()
            return true
        }
        if (source in blockedUntilUp) {
            // A fresh press in a picker can follow a release lost during a window focus change.
            val startsPickerPress = controller.pickerOpen && down && event.repeatCount == 0 &&
                (confirm || physical == KeyEvent.KEYCODE_BUTTON_B ||
                    physical in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT)
            if (down && !startsPickerPress) return true
            blockedUntilUp.remove(source)
            physicalKeysDown.remove(source)
            if (!startsPickerPress) return true
        }
        val wasDown = source in physicalKeysDown
        if (down) {
            if (event.repeatCount == 0) physicalKeysDown.add(source)
        } else physicalKeysDown.remove(source)
        val view = controller.view
        val gameplay = gameplayInputActive()
        if (!gameplay) {
            uiSounds?.observeKey(event)
        }
        if (gameplay) {
            if (down && !wasDown && event.repeatCount == 0 && !event.isCanceled) speedKey(deviceId, physical, true)
            if (physical in menuComboKeys) trackComboKey(event.deviceId)
        }
        if (!gameplay && physical in menuComboKeys && !down && menuCombo.release(source)) {
            if (view != null) releaseGamepadKey(view, source)
        }
        if (gameplay) {
            if (confirm && !wasDown && (!down || event.repeatCount > 0)) return true
            if (view != null && physical in menuComboKeys) {
                routeMenuComboKey(view, event, source, down)
                return true
            }
            val isRemote = PhonePadLan.isRemoteDevice(deviceId)
            val isPadKey = isRemote || ports.isPadKeyCached(event.source, event.device)
            if (view != null && isPadKey) {
                val key = gamepadKey(event.keyCode, event.device)
                if (key in playerGamepadKeys) {
                    val assignedPort = portFor(event.deviceId, event.device)
                    if (assignedPort != null) {
                        if (mirrorEnabled && physical in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) {
                            val bit = 1 shl (physical - KeyEvent.KEYCODE_DPAD_UP)
                            val held = physicalDirection[assignedPort]
                            physicalDirection[assignedPort] = if (down) held or bit else held and bit.inv()
                            sendMirror(view, assignedPort)
                        }
                        if (swapDpadRightAnalog && key in DPAD_KEYCODES) {
                            val held = swappedDpadHeld.getOrPut(event.deviceId) { mutableSetOf() }
                            if (down) held.add(key) else held.remove(key)
                            val dx = (if (KeyEvent.KEYCODE_DPAD_RIGHT in held) 1f else 0f) -
                                (if (KeyEvent.KEYCODE_DPAD_LEFT in held) 1f else 0f)
                            val dy = (if (KeyEvent.KEYCODE_DPAD_DOWN in held) 1f else 0f) -
                                (if (KeyEvent.KEYCODE_DPAD_UP in held) 1f else 0f)
                            updateMotion(view, event.deviceId, assignedPort, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, dx, dy)
                        } else if (turboEngine.isTurboKey(key)) {
                            if (event.repeatCount == 0 || !down) turboEngine.onKey(assignedPort, key, down)
                        } else if (down) {
                            if (event.repeatCount == 0) holdGamepadKey(view, source, assignedPort to key)
                        } else {
                            releaseGamepadKey(view, source)
                        }
                    }
                    return true
                }
            } else if (view != null && keyboardPlayerEnabled) {
                val kbKey = com.retrobit.app.ui.components.GamepadProfiles.keyboardToRetroKey(event.keyCode)
                if (kbKey != null) {
                    val kbPort = ports.seatFor(com.retrobit.app.ui.components.GamepadProfiles.KEYBOARD_DEVICE_ID)
                        ?: ports.add(
                            com.retrobit.app.ui.components.GamepadProfiles.KEYBOARD_DEVICE_ID,
                            gamepadDevicePlayers[com.retrobit.app.ui.components.GamepadProfiles.KEYBOARD_DESCRIPTOR]?.minus(1)
                        )
                    if (kbPort != null) {
                        val mappedKb = GamepadInput.mappedKey(kbKey, gamepadLayout, gamepadCustomMapping)
                        if (turboEngine.isTurboKey(mappedKb)) {
                            if (event.repeatCount == 0 || !down) turboEngine.onKey(kbPort, mappedKb, down)
                        } else if (down) {
                            if (event.repeatCount == 0) holdGamepadKey(view, source, kbPort to mappedKb)
                        } else {
                            releaseGamepadKey(view, source)
                        }
                        return true
                    }
                }
            }
        }
        if (!gameplay) {
            if (confirm) {
                if (down) {
                    if (event.repeatCount != 0) return true
                    menuConfirmDown.add(source)
                } else if (!menuConfirmDown.remove(source)) return true
            }
            // The focused Compose option owns confirm and directional input in the picker.
            when (physical) {
                KeyEvent.KEYCODE_BUTTON_A -> {
                    val mapped = GamepadInput.remap(event, KeyEvent.KEYCODE_DPAD_CENTER)
                    super.dispatchKeyEvent(mapped)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_B -> {
                    if (!down && wasDown && !event.isCanceled) onBackPressedDispatcher.onBackPressed()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private inline fun dispatchMotionWithTiming(deviceId: Int, eventTime: Long, dispatch: () -> Boolean): Boolean {
        val receivedAt = SystemClock.uptimeMillis()
        val trace = InputDispatchTrace(motionDeviceId = deviceId)
        val previousTrace = currentInputTrace
        currentInputTrace = trace
        val handled = try {
            dispatch()
        } finally {
            currentInputTrace = previousTrace
        }
        if (trace.forwarded) recordInputLatency(eventTime, receivedAt)
        return handled
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        dispatchMotionWithTiming(event.deviceId, event.eventTime) { dispatchGenericMotionEventInner(event) }

    private fun dispatchGenericMotionEventInner(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_MOVE ||
            (event.source and InputDevice.SOURCE_CLASS_MASK) == InputDevice.SOURCE_CLASS_POINTER
        ) {
            GamepadSession.noteSource(event.source, event.deviceId)
            return super.dispatchGenericMotionEvent(event)
        }
        GamepadSession.noteSource(event.source, event.deviceId)
        val joystick = ports.isJoystickCached(event.source, event.device)
        if (!joystick) return super.dispatchGenericMotionEvent(event)
        val deviceId = event.deviceId
        val device = event.device
        val view = controller.view
        val gameplay = gameplayInputActive()
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val lTrig = maxOf(
            normalizedTriggerAxis(event, MotionEvent.AXIS_LTRIGGER),
            normalizedTriggerAxis(event, MotionEvent.AXIS_BRAKE),
            normalizedTriggerAxis(event, MotionEvent.AXIS_RUDDER)
        )
        val rTrig = maxOf(
            normalizedTriggerAxis(event, MotionEvent.AXIS_RTRIGGER),
            normalizedTriggerAxis(event, MotionEvent.AXIS_GAS),
            normalizedTriggerAxis(event, MotionEvent.AXIS_THROTTLE)
        )
        val trigThreshold = analogTuning.triggerThreshold.coerceIn(0.1f, 0.9f)
        val axes = listOf(
            KeyEvent.KEYCODE_DPAD_LEFT to -hatX,
            KeyEvent.KEYCODE_DPAD_RIGHT to hatX,
            KeyEvent.KEYCODE_DPAD_UP to -hatY,
            KeyEvent.KEYCODE_DPAD_DOWN to hatY,
            KeyEvent.KEYCODE_BUTTON_L2 to lTrig,
            KeyEvent.KEYCODE_BUTTON_R2 to rTrig
        )
        axes.forEach { (key, value) ->
            val source = "axis:$deviceId:$key"
            val threshold = if (key == KeyEvent.KEYCODE_BUTTON_L2 || key == KeyEvent.KEYCODE_BUTTON_R2) trigThreshold else TRIGGER_THRESHOLD
            if (value > threshold) {
                rawAxisTriggers.add(source)
                if (!gameplay) axisNeedsNeutral.add(source)
            } else {
                rawAxisTriggers.remove(source)
                axisNeedsNeutral.remove(source)
            }
        }
        val left = stick(event, MotionEvent.AXIS_X, MotionEvent.AXIS_Y, -1, -1, isRight = false)
        val right = stick(event, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY, isRight = true)
        val leftAllowed = leftStickGate.update(deviceId, left.first != 0f || left.second != 0f, !gameplay)
        val rightAllowed = rightStickGate.update(deviceId, right.first != 0f || right.second != 0f, !gameplay)
        val navigationHeld = GamepadNavigation.directionFor(event) != 0
        val navigationAllowed = navigationGate.update(deviceId, navigationHeld)
        if (!gameplay || view == null) {
            if (!navigationAllowed) {
                gamepadNavigation.releaseDevice(deviceId)
                return true
            }
            return gamepadNavigation.onMotion(event, joystick) || super.dispatchGenericMotionEvent(event)
        }

        gamepadNavigation.reset()
        val port = ports.seatFor(deviceId) ?: ports.add(device, gamepadDevicePlayers[device?.descriptor]?.minus(1)) ?: return true
        usedPorts.add(port)
        if (mirrorEnabled) {
            val hatHeld = kotlin.math.abs(hatX) > TRIGGER_THRESHOLD || kotlin.math.abs(hatY) > TRIGGER_THRESHOLD
            val rawX = event.getAxisValue(MotionEvent.AXIS_X)
            val rawY = event.getAxisValue(MotionEvent.AXIS_Y)
            stickDirection[port] = if (!leftAllowed || hatHeld) 0 else StickDpad.of(
                if (analogTuning.invertLeftX) -rawX else rawX, if (analogTuning.invertLeftY) -rawY else rawY)
            sendMirror(view, port)
        }
        axes.forEach { (key, value) ->
            if (swapDpadRightAnalog && key in DPAD_KEYCODES) return@forEach
            val threshold = if (key == KeyEvent.KEYCODE_BUTTON_L2 || key == KeyEvent.KEYCODE_BUTTON_R2) trigThreshold else TRIGGER_THRESHOLD
            val pressed = value > threshold && "axis:$deviceId:$key" !in axisNeedsNeutral
            updateAxisTrigger(view, deviceId, device, port, key, pressed)
        }
        if (swapDpadRightAnalog) {
            val heldKeys = swappedDpadHeld[deviceId].orEmpty()
            val hatOrKeyX = when {
                kotlin.math.abs(hatX) > TRIGGER_THRESHOLD -> hatX.coerceIn(-1f, 1f)
                else -> (if (KeyEvent.KEYCODE_DPAD_RIGHT in heldKeys) 1f else 0f) -
                    (if (KeyEvent.KEYCODE_DPAD_LEFT in heldKeys) 1f else 0f)
            }
            val hatOrKeyY = when {
                kotlin.math.abs(hatY) > TRIGGER_THRESHOLD -> hatY.coerceIn(-1f, 1f)
                else -> (if (KeyEvent.KEYCODE_DPAD_DOWN in heldKeys) 1f else 0f) -
                    (if (KeyEvent.KEYCODE_DPAD_UP in heldKeys) 1f else 0f)
            }
            updateMotion(view, deviceId, port, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, hatOrKeyX, hatOrKeyY)
        }
        if (leftAllowed) updateMotion(view, deviceId, port, GLRetroView.MOTION_SOURCE_ANALOG_LEFT,
            left.first, left.second)
        if (rightAllowed) {
            if (swapDpadRightAnalog) {
                val nextVirtual = buildSet {
                    if (right.first < -0.40f) add(KeyEvent.KEYCODE_DPAD_LEFT)
                    if (right.first > 0.40f) add(KeyEvent.KEYCODE_DPAD_RIGHT)
                    if (right.second < -0.40f) add(KeyEvent.KEYCODE_DPAD_UP)
                    if (right.second > 0.40f) add(KeyEvent.KEYCODE_DPAD_DOWN)
                }
                val prevVirtual = swappedRightVirtualKeysHeld.put(deviceId, nextVirtual).orEmpty()
                (prevVirtual - nextVirtual).forEach { k -> updateAxisTrigger(view, deviceId, device, port, k, false) }
                (nextVirtual - prevVirtual).forEach { k -> updateAxisTrigger(view, deviceId, device, port, k, true) }
            } else if (controller.consoleId == "psp" &&
                (consolePreset == com.retrobit.app.ui.components.GamepadProfiles.PRESET_PSP_RSTICK_DPAD ||
                    consolePreset == com.retrobit.app.ui.components.GamepadProfiles.PRESET_PSP_RSTICK_FACE)
            ) {
                val nextVirtual = com.retrobit.app.ui.components.GamepadProfiles.pspRightStickVirtualKeys(
                    right.first, right.second, consolePreset
                )
                val prevVirtual = pspVirtualKeysHeld.put(deviceId, nextVirtual).orEmpty()
                (prevVirtual - nextVirtual).forEach { k -> updateAxisTrigger(view, deviceId, device, port, k, false) }
                (nextVirtual - prevVirtual).forEach { k -> updateAxisTrigger(view, deviceId, device, port, k, true) }
            } else {
                updateMotion(view, deviceId, port, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT,
                    right.first, right.second)
            }
        }
        return true
    }

    private fun deviceKeysDown(deviceId: Int): Set<Int> = physicalKeysDown.asSequence()
        .filter { it.deviceId == deviceId && it !in blockedUntilUp }
        .map { GamepadInput.canonicalKey(it.keyCode) }.toSet()

    private fun trackComboKey(deviceId: Int) {
        if (!GamepadInput.menuPairHeld(deviceKeysDown(deviceId))) {
            comboChecks.remove(deviceId)?.let { comboHandler.removeCallbacks(it) }
        } else if (deviceId !in comboChecks) {
            val check = Runnable { fireComboIfHeld(deviceId) }
            comboChecks[deviceId] = check
            comboHandler.postDelayed(check, MENU_HOLD_MS)
        }
    }

    private fun fireComboIfHeld(deviceId: Int) {
        comboChecks.remove(deviceId)
        if (!GamepadInput.menuPairHeld(deviceKeysDown(deviceId))) return
        if (controller.view == null || !controller.coreLoaded || !controller.inputReady ||
            controller.menuOpen
        ) return
        resetInput()
        onBackPressedDispatcher.onBackPressed()
    }

    private fun routeMenuComboKey(
        view: GLRetroView,
        event: KeyEvent,
        source: PhysicalKeySource,
        pressed: Boolean
    ) {
        val port = portFor(event.deviceId, event.device) ?: return
        val target = port to gamepadKey(event.keyCode, event.device)
        when (val action = menuCombo.onKey(
            source, GamepadInput.canonicalKey(event.keyCode), target, pressed, event.repeatCount != 0
        )) {
            is MenuComboAction.Forward -> holdGamepadKey(view, action.source, action.target)
            is MenuComboAction.Release -> releaseGamepadKey(view, action.source)
            MenuComboAction.Swallow -> Unit
        }
    }

    private fun clearMenuComboKeys() {
        menuCombo.clear()
    }

    private fun gamepadKey(keyCode: Int, device: InputDevice?): Int {
        val layout = com.retrobit.app.ui.components.GamepadProfiles.effectiveLayoutForDevice(
            device, gamepadDeviceLayouts, gamepadLayout
        )
        return GamepadInput.mappedKey(keyCode, layout, gamepadCustomMapping)
    }

    private fun normalizedTriggerAxis(event: MotionEvent, axis: Int): Float {
        val range = event.device?.getMotionRange(axis, event.source) ?: return 0f
        return com.retrobit.app.ui.components.GamepadProfiles.normalizeTrigger(
            event.getAxisValue(axis), range.min, range.max
        )
    }

    private fun stick(
        event: MotionEvent,
        primaryX: Int,
        primaryY: Int,
        fallbackX: Int,
        fallbackY: Int,
        isRight: Boolean
    ): Pair<Float, Float> {
        val device = event.device ?: return 0f to 0f
        val pXRange = device.getMotionRange(primaryX, event.source)
        val pYRange = device.getMotionRange(primaryY, event.source)
        val fXRange = if (fallbackX >= 0) device.getMotionRange(fallbackX, event.source) else null
        val fYRange = if (fallbackY >= 0) device.getMotionRange(fallbackY, event.source) else null
        val usePrimary = pXRange != null && pYRange != null &&
            (fXRange == null || fYRange == null ||
                kotlin.math.abs(event.getAxisValue(primaryX)) + kotlin.math.abs(event.getAxisValue(primaryY)) >=
                kotlin.math.abs(event.getAxisValue(fallbackX)) + kotlin.math.abs(event.getAxisValue(fallbackY)))
        val xRange = if (usePrimary) pXRange else fXRange
        val yRange = if (usePrimary) pYRange else fYRange
        if (xRange == null || yRange == null) return 0f to 0f
        val rawX = event.getAxisValue(xRange.axis)
        val rawY = event.getAxisValue(yRange.axis)
        val flat = maxOf(xRange.flat, yRange.flat)
        return com.retrobit.app.ui.components.GamepadProfiles.applyRadialStick(rawX, rawY, analogTuning, isRight, flat)
    }

    private fun holdGamepadKey(view: GLRetroView, source: PhysicalKeySource, target: Pair<Int, Int>) {
        val previous = heldCoreTargets.put(source, target)
        if (previous == target) return
        var forwarded = false
        if (previous != null) forwarded = syncCoreKey(view, previous)
        val targetForwarded = syncCoreKey(view, target, sampleSource = source)
        if (forwarded || targetForwarded) currentInputTrace?.markKey(source)
    }

    private fun releaseGamepadKey(view: GLRetroView, source: PhysicalKeySource) {
        val target = heldCoreTargets.remove(source) ?: return
        if (syncCoreKey(view, target, sampleSource = source)) currentInputTrace?.markKey(source)
    }

    private fun syncCoreKey(
        view: GLRetroView,
        target: Pair<Int, Int>,
        sampleSource: PhysicalKeySource? = null,
        sampleMotionDeviceId: Int? = null
    ): Boolean {
        val pressed = target in heldCoreTargets.values || target in axisCoreTargets.values
        if (pressed == (target in pressedCoreKeys)) return false
        sendCoreKey(view, if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, target,
            sampleSource, sampleMotionDeviceId)
        return true
    }

    private fun sendCoreKey(
        view: GLRetroView,
        action: Int,
        target: Pair<Int, Int>,
        sampleSource: PhysicalKeySource? = null,
        sampleMotionDeviceId: Int? = null
    ) {
        usedPorts.add(target.first)
        if (action == KeyEvent.ACTION_DOWN) pressedCoreKeys.add(target) else pressedCoreKeys.remove(target)
        val trace = currentInputTrace
        val sample = trace != null && trace.sampleLatency &&
            (sampleSource?.let { trace.keySource == it } == true ||
                sampleMotionDeviceId?.let { trace.motionDeviceId == it } == true)
        val enqueuedAt = SystemClock.uptimeMillis()
        val generation = if (sample) coreInputLatencyProbe.currentGeneration() else 0L
        val coreAction = if (action == KeyEvent.ACTION_UP &&
            sampleSource != null && PhonePadLan.isRemoteDevice(sampleSource.deviceId)) {
            CORE_REMOTE_KEY_RELEASE
        } else action
        runCatching { coreMotionQueueFor(view).flush() }
        view.queueEvent {
            LibretroDroid.onKeyEvent(target.first, coreAction, target.second)
            if (sample && trace.claimQueueSample()) {
                recordCoreInputLatency(enqueuedAt, SystemClock.uptimeMillis(), generation)
            }
        }
    }

    private fun updateAxisTrigger(
        view: GLRetroView,
        deviceId: Int,
        device: InputDevice?,
        port: Int,
        key: Int,
        pressed: Boolean
    ): Boolean {
        val source = deviceId to key
        val target = port to gamepadKey(key, device)
        val previous = if (pressed) axisCoreTargets.put(source, target) else axisCoreTargets.remove(source)
        if (key == KeyEvent.KEYCODE_BUTTON_R2 && pressed != (previous != null)) {
            speedKey(deviceId, key, pressed, axis = true)
        }
        var forwarded = false
        if (previous != null && previous != target) forwarded = syncCoreKey(view, previous)
        val targetForwarded = syncCoreKey(view, target, sampleMotionDeviceId = deviceId)
        if ((forwarded || targetForwarded) && currentInputTrace?.motionDeviceId == deviceId) {
            currentInputTrace?.markMotion(deviceId)
        }
        return forwarded || targetForwarded
    }

    private fun touchKey(action: Int, key: Int) {
        val view = controller.view ?: return
        if (turboEngine.isTurboKey(key)) {
            if (action == KeyEvent.ACTION_UP || gameplayInputActive()) {
                turboEngine.onKey(0, key, action == KeyEvent.ACTION_DOWN)
            }
            return
        }
        val source = PhysicalKeySource(Int.MIN_VALUE, key, GamepadInput.bindingId(key, 0))
        if (controller.consoleId == "neogeo" && key == KeyEvent.KEYCODE_BUTTON_SELECT) {
            // Neo Geo MVS BIOS debounces Coin 1 across multiple VBLANKs (~50ms); ensure quick taps
            // hold SELECT for at least 90ms so credits always register reliably.
            if (action == KeyEvent.ACTION_DOWN) {
                neogeoCoinReleaseRunnable?.let { comboHandler.removeCallbacks(it) }
                neogeoCoinReleaseRunnable = null
                if (controller.coreLoaded && controller.inputReady && !controller.menuOpen) {
                    neogeoCoinDownAtMs = SystemClock.uptimeMillis()
                    holdGamepadKey(view, source, 0 to key)
                }
            } else if (action == KeyEvent.ACTION_UP) {
                val elapsed = SystemClock.uptimeMillis() - neogeoCoinDownAtMs
                val remain = (90L - elapsed).coerceAtLeast(0L)
                if (remain == 0L) {
                    releaseGamepadKey(view, source)
                } else {
                    neogeoCoinReleaseRunnable?.let { comboHandler.removeCallbacks(it) }
                    val r = Runnable {
                        neogeoCoinReleaseRunnable = null
                        controller.view?.let { v -> releaseGamepadKey(v, source) }
                    }
                    neogeoCoinReleaseRunnable = r
                    comboHandler.postDelayed(r, remain)
                }
            }
            return
        }
        if (action == KeyEvent.ACTION_UP) releaseGamepadKey(view, source)
        else if (controller.coreLoaded && controller.inputReady && !controller.menuOpen) {
            holdGamepadKey(view, source, 0 to key)
        }
    }

    private fun touchMotion(source: Int, x: Float, y: Float) {
        val view = controller.view ?: return
        if ((x == 0f && y == 0f) ||
            (controller.coreLoaded && controller.inputReady && !controller.menuOpen)
        ) {
            if (source == GLRetroView.MOTION_SOURCE_ANALOG_LEFT && mirrorEnabled) {
                stickDirection[0] = StickDpad.of(x, y)
                sendMirror(view, 0)
            }
            updateMotion(view, Int.MIN_VALUE, 0, source, x, y)
        }
    }

    private fun coreMotionQueueFor(view: GLRetroView): CoalescingMotionQueue {
        coreMotionQueue?.takeIf { coreMotionView === view }?.let { return it }
        coreMotionQueue?.clear()
        return CoalescingMotionQueue(
            enqueue = { block -> view.queueEvent(block) },
            dispatch = { sample ->
                LibretroDroid.onMotionEvent(sample.port, sample.source, sample.x, sample.y)
                if (sample.trace?.claimQueueSample() == true) {
                    recordCoreInputLatency(sample.enqueuedAtMillis, SystemClock.uptimeMillis(),
                        sample.probeGeneration)
                }
            }
        ).also {
            coreMotionView = view
            coreMotionQueue = it
        }
    }

    private fun updateMotion(
        view: GLRetroView,
        deviceId: Int,
        port: Int,
        source: Int,
        x: Float,
        y: Float
    ) {
        usedPorts.add(port)
        val position = motionSources.update(deviceId, port, source, x, y)
        val target = port to source
        if (sentMotions[target] == position) return
        sentMotions[target] = position
        val queued = runCatching {
            val trace = currentInputTrace?.takeIf { it.motionDeviceId == deviceId }
            coreMotionQueueFor(view).submit(port, source, position.first, position.second,
                trace, SystemClock.uptimeMillis(),
                if (trace != null) coreInputLatencyProbe.currentGeneration() else 0L)
        }.isSuccess
        if (queued && currentInputTrace?.motionDeviceId == deviceId) currentInputTrace?.markMotion(deviceId)
    }

    private fun releaseDeviceInput(deviceId: Int) {
        controller.shoulders.clear()
        ports.seatFor(deviceId)?.let { port ->
            physicalDirection[port] = 0
            stickDirection[port] = 0
            controller.view?.let { sendMirror(it, port) }
        }
        gamepadNavigation.releaseDevice(deviceId)
        comboChecks.remove(deviceId)?.let { comboHandler.removeCallbacks(it) }
        val targets = (heldCoreTargets.filterKeys { it.deviceId == deviceId }.values +
            axisCoreTargets.filterKeys { it.first == deviceId }.values).toSet()
        heldCoreTargets.keys.removeAll { it.deviceId == deviceId }
        axisCoreTargets.keys.removeAll { it.first == deviceId }
        menuCombo.removeDevice(deviceId)
        physicalKeysDown.removeAll { it.deviceId == deviceId }
        blockedUntilUp.removeAll { it.deviceId == deviceId }
        menuConfirmDown.removeAll { it.deviceId == deviceId }
        rawAxisTriggers.removeAll { it.startsWith("axis:$deviceId:") }
        axisNeedsNeutral.removeAll { it.startsWith("axis:$deviceId:") }
        swappedDpadHeld.remove(deviceId)
        swappedRightVirtualKeysHeld.remove(deviceId)
        navigationGate.remove(deviceId)
        leftStickGate.remove(deviceId)
        rightStickGate.remove(deviceId)
        val motions = motionSources.removeDevice(deviceId)
        controller.view?.let { view ->
            targets.forEach { syncCoreKey(view, it) }
            motions.forEach { (target, position) ->
                sentMotions[target] = position
                runCatching {
                    coreMotionQueueFor(view).submit(target.first, target.second, position.first, position.second)
                }
            }
        }
    }

    private fun resetInput() {
        controller.shoulders.clear()
        physicalDirection.fill(0)
        stickDirection.fill(0)
        controller.view?.let { view -> for (port in sentDirection.indices) sendMirror(view, port) }
        sentDirection.fill(0)
        inputLatencyProbe.reset()
        coreInputLatencyProbe.reset()
        blockedUntilUp += physicalKeysDown
        menuConfirmDown.clear()
        axisNeedsNeutral += rawAxisTriggers
        navigationGate.reset()
        leftStickGate.reset()
        rightStickGate.reset()
        gamepadNavigation.reset()
        comboHandler.removeCallbacksAndMessages(null)
        comboChecks.clear()
        heldCoreTargets.clear()
        axisCoreTargets.clear()
        motionSources.clear()
        sentMotions.clear()
        coreMotionQueue?.clear()
        turboEngine.clear()
        pspVirtualKeysHeld.clear()
        swappedDpadHeld.clear()
        swappedRightVirtualKeysHeld.clear()
        rumbleController.stopAll(
            deviceForPort = { p -> ports.deviceIdForPort(p)?.let { id -> if (!PhonePadLan.isRemoteDevice(id) && id > 0) InputDevice.getDevice(id) else null } },
            isRemotePort = { p -> ports.deviceIdForPort(p)?.let(PhonePadLan::isRemoteDevice) == true }
        )
        clearMenuComboKeys()
        controller.releaseInput(usedPorts, pressedCoreKeys)
        pressedCoreKeys.clear()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() else resetInput()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        controller.captureForRecreation()
        // Process recreation must resume progress, not silently repeat a Start fresh boot.
        outState.putString("startup_choice", if (controller.writesAllowed) "resume" else retainedSession.choice)
        outState.putBoolean("startup_marked", retainedSession.markedPlayed)
        super.onSaveInstanceState(outState)
    }

    private fun portFor(id: Int, device: InputDevice?): Int? {
        if (!PhonePadLan.isRemoteDevice(id)) {
            return ports.seatFor(id) ?: ports.add(device, gamepadDevicePlayers[device?.descriptor]?.minus(1))
        }
        val preferred = gamepadDevicePlayers["phonepad:${PhonePadLan.seatOf(id)}"]?.minus(1)
        return ports.seatFor(id) ?: ports.add(id, preferred)
    }

    private fun isActivePad(id: Int): Boolean =
        !PhonePadLan.isRemoteDevice(id) || PhonePadLan.isActiveRemoteDevice(id)

    private var activePhoneSeats: Set<Int> = emptySet()

    private fun syncPhonePadSeats(seats: Map<Int, Boolean>) {
        if (!physicalPortsSeeded) return
        val activeNow = seats.filterValues { it }.keys.toSet()
        val added = (activeNow - activePhoneSeats).sorted()
        val removed = (activePhoneSeats - activeNow)
        activePhoneSeats = activeNow
        val leasedDevices = seats.keys.map(PhonePadLan::deviceId).toSet()
        ports.assignments().keys.filter { PhonePadLan.isRemoteDevice(it) && it !in leasedDevices }.forEach { id ->
            releaseDeviceInput(id)
            remotePad.forget(id)
            ports.release(id)
        }
        seats.filterValues { it }.keys.forEach { seat ->
            val preferred = gamepadDevicePlayers["phonepad:$seat"]?.minus(1)
            ports.add(PhonePadLan.deviceId(seat), preferred)
        }
        val joined = added.firstOrNull()
        if (joined != null) {
            val actualPort = ports.seatFor(PhonePadLan.deviceId(joined)) ?: joined
            Toast.makeText(this, getString(R.string.pad_connected_banner, actualPort + 1), Toast.LENGTH_SHORT).show()
        } else if (removed.isNotEmpty() && activeNow.isEmpty()) {
            Toast.makeText(this, getString(R.string.pad_disconnected_banner), Toast.LENGTH_SHORT).show()
            if (gamepadPauseOnDisconnect && gameplayInputActive()) {
                controller.onRequestPause?.invoke()
            }
        }
    }

    private val remotePad = RemotePadInput({ dispatchKeyEvent(it) }, ::dispatchRemoteSticks)

    private fun dispatchRemoteSticks(id: Int, frame: ByteArray, receivedAt: Long) {
        val leftActive = frame[3] != 0.toByte() || frame[4] != 0.toByte()
        val rightActive = frame[5] != 0.toByte() || frame[6] != 0.toByte()
        val gameplay = gameplayInputActive() && hasWindowFocus()
        val leftAllowed = leftStickGate.update(id, leftActive, !gameplay)
        val rightAllowed = rightStickGate.update(id, rightActive, !gameplay)
        val view = controller.view ?: return
        if (!gameplay) return
        val port = ports.seatFor(id) ?: if ((leftActive && leftAllowed) || (rightActive && rightAllowed)) {
            portFor(id, null) ?: return
        } else return
        dispatchMotionWithTiming(id, receivedAt) {
            if (mirrorEnabled) {
                stickDirection[port] = if (leftAllowed) StickDpad.of(frame[3] / 127f, frame[4] / 127f) else 0
                sendMirror(view, port)
            }
            if (leftAllowed) updateMotion(view, id, port, GLRetroView.MOTION_SOURCE_ANALOG_LEFT,
                frame[3] / 127f, frame[4] / 127f)
            if (rightAllowed) updateMotion(view, id, port, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT,
                frame[5] / 127f, frame[6] / 127f)
            true
        }
    }

    override fun onResume() {
        super.onResume()
        PhonePadLan.attach(this, {
            if (controller.coreLoaded && controller.inputReady && !controller.menuOpen)
                controller.consoleId + "/" + controller.romName.substringAfterLast('.', "").lowercase()
            else ""
        }, onPeersChanged = ::syncPhonePadSeats) { seat, frame, receivedAt ->
            if (hasWindowFocus() || com.retrobit.app.ui.screens.PhonePadLobby.showCode) remotePad.update(seat, frame, receivedAt)
        }
    }

    override fun onPause() {
        PhonePadLan.detach(this)
        remotePad.clear()
        resetInput()
        controller.captureForRecreation()
        controller.pauseForSave(useCapturedSession = true)
        super.onPause()
    }

    override fun onDestroy() {
        Log.i("RetroPlayer", "session_exit reason=$exitReason")
        resetInput()
        controller.view?.let { view ->
            runCatching { view.audioEnabled = false }
            runCatching { view.onPause() }
        }
        controller.onDisposeSurface?.invoke()
        controller.onDisposeSurface = null
        controller.dispose()
        controller.onInputReset = null
        controller.padCount = { 0 }
        controller.onSwapPlayers = null
        getSystemService(InputManager::class.java).unregisterInputDeviceListener(inputListener)
        comboHandler.removeCallbacksAndMessages(null)
        physicalKeysDown.clear()
        blockedUntilUp.clear()
        axisNeedsNeutral.clear()
        rawAxisTriggers.clear()
        navigationGate.clear()
        leftStickGate.clear()
        rightStickGate.clear()
        controller.menuOpen = false
        controller.inputReady = false
        controller.coreLoaded = false
        controller.view = null
        super.onDestroy()
    }

    private fun hideSystemBars() {
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
    }
}
