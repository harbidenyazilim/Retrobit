package com.retrobit.app.ui.screens

import android.hardware.input.InputManager
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import com.retrobit.app.ui.components.tvFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.retrobit.app.R
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.components.GamepadInput
import com.retrobit.app.ui.components.GamepadNavigation
import com.retrobit.app.ui.components.GamepadProfiles
import com.retrobit.app.ui.components.HintBlue
import com.retrobit.app.ui.components.HintGreen
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.RetroTopBar
import com.retrobit.app.ui.components.deviceLayout
import com.retrobit.app.ui.player.ControllerPorts
import com.retrobit.app.ui.player.RumbleController
import com.retrobit.app.ui.theme.RetrobitTheme
import com.retrobit.app.ui.theme.TechFont
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

class GamepadTestActivity : AppCompatActivity(), InputManager.InputDeviceListener {
    private var devices by mutableStateOf<List<InputDevice>>(emptyList())
    private var keyReport by mutableStateOf("")
    private var axisReport by mutableStateOf("")
    private var activeRetroKeys by mutableStateOf<Set<Int>>(emptySet())
    private var rawLeftX by mutableFloatStateOf(0f)
    private var rawLeftY by mutableFloatStateOf(0f)
    private var rawRightX by mutableFloatStateOf(0f)
    private var rawRightY by mutableFloatStateOf(0f)
    private var liveTriggerL by mutableFloatStateOf(0f)
    private var liveTriggerR by mutableFloatStateOf(0f)
    private var settings by mutableStateOf(SettingsData())
    private var seats by mutableStateOf<Map<Int, Int>>(emptyMap())
    private val ports = ControllerPorts()
    private lateinit var rumbleController: RumbleController
    private var captureDeviceId by mutableStateOf<Int?>(null)
    private var captureDescriptor: String? = null
    private var captureStep by mutableStateOf(0)
    private var captureHeldKeys by mutableStateOf<Set<String>>(emptySet())
    private var capturePendingKey: String? = null
    private var captureAdvanceOnRelease = false
    private val captureDraft = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    private var captureWarning by mutableStateOf("")
    private var learningReport by mutableStateOf("")
    private var rumbleReport by mutableStateOf("")
    private var liveTestLocked by mutableStateOf(false)
    private var bindingsSaving by mutableStateOf(false)
    private val pressedKeys = mutableMapOf<Int, MutableSet<String>>()
    private val consumedKeys = mutableMapOf<Int, MutableSet<String>>()
    private val navigation = GamepadNavigation { dispatchKeyEvent(it) }
    private val remotePad = RemotePadInput({ dispatchKeyEvent(it) })
    private val inputManager by lazy { getSystemService(InputManager::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rumbleController = RumbleController(this)
        enableEdgeToEdge()
        hideSystemBars()
        lifecycleScope.launch {
            (application as RetrobitApplication).container.settingsRepository.settings.collect {
                val seatsChanged = settings.gamepadDevicePlayers != it.gamepadDevicePlayers
                settings = it
                if (seatsChanged) {
                    navigation.reset()
                    updateSeats(reseed = true)
                }
            }
        }
        setContent {
            val isTv = remember(settings.layoutMode) { deviceLayout(settings.layoutMode) == SettingsData.LAYOUT_TV }
            RetrobitTheme(themeId = settings.effectiveTheme) {
                CompositionLocalProvider(
                    LocalIsTv provides isTv,
                    com.retrobit.app.ui.components.LocalPadUse provides true,
                    LocalRetroTheme provides settings.retroTheme,
                    LocalSafeArea provides PaddingValues(horizontal = if (isTv) 40.dp else 16.dp, vertical = if (isTv) 22.dp else 12.dp)
                ) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(LocalSafeArea.current)) {
                        val keyPanelFocus = remember { FocusRequester() }
                        val cancelFocus = remember { FocusRequester() }
                        val listState = rememberLazyListState()
                        LaunchedEffect(captureDeviceId) {
                            if (captureDeviceId != null) listState.scrollToItem(1)
                            withFrameNanos { }
                            runCatching {
                                if (captureDeviceId != null) cancelFocus.requestFocus() else keyPanelFocus.requestFocus()
                            }
                        }
                        RetroTopBar(
                            title = stringResource(R.string.gamepad_test),
                            subtitle = stringResource(R.string.gamepad_test_local),
                            accent = HintBlue,
                            onBack = { finish() }
                        )
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                Text(
                                    stringResource(R.string.gamepad_test_help),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            item {
                                Surface(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().focusRequester(keyPanelFocus).tvFocus().focusable(captureDeviceId == null)) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (captureDeviceId != null) {
                                            Text(devices.firstOrNull { it.id == captureDeviceId }?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                stringResource(R.string.gamepad_test_learning_prompt, targetName(learningTargets[captureStep]), captureStep + 1, learningTargets.size),
                                                color = HintBlue,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(stringResource(R.string.gamepad_test_learning_help), style = MaterialTheme.typography.bodySmall)
                                            if (captureWarning.isNotEmpty()) {
                                                Text(captureWarning, color = MaterialTheme.colorScheme.error)
                                            }
                                            if (captureHeldKeys.isNotEmpty()) {
                                                Text(stringResource(R.string.gamepad_test_learning_release))
                                            }
                                            if (captureDraft.isNotEmpty()) {
                                                val boundSummary = learningTargets
                                                    .filter { it in captureDraft.values }
                                                    .joinToString(" · ") { "${targetName(it)} ✓" }
                                                Text(
                                                    boundSummary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = HintGreen
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                if (captureStep > 0) {
                                                    Button(
                                                        onClick = { if (captureDeviceId != null && captureHeldKeys.isEmpty()) stepBackCapture() },
                                                        enabled = captureHeldKeys.isEmpty(),
                                                        modifier = Modifier.tvFocus()
                                                    ) { Text(stringResource(R.string.hint_back)) }
                                                }
                                                Button(
                                                    onClick = { if (captureDeviceId != null && captureHeldKeys.isEmpty()) advanceCapture() },
                                                    enabled = captureHeldKeys.isEmpty(),
                                                    modifier = Modifier.tvFocus()
                                                ) { Text(stringResource(R.string.gamepad_test_learning_skip)) }
                                                Button(
                                                    onClick = { cancelCapture(R.string.gamepad_test_learning_cancelled) },
                                                    modifier = Modifier.focusRequester(cancelFocus).tvFocus()
                                                ) { Text(stringResource(R.string.cancel)) }
                                            }
                                        }
                                         if (learningReport.isNotEmpty()) Text(learningReport, color = HintBlue)
                                        if (rumbleReport.isNotEmpty()) Text(rumbleReport, color = HintGreen, style = MaterialTheme.typography.bodySmall)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = { liveTestLocked = !liveTestLocked },
                                                enabled = captureDeviceId == null,
                                                modifier = Modifier.tvFocus()
                                            ) {
                                                Text(
                                                    stringResource(
                                                        if (liveTestLocked) R.string.gamepad_test_unlock_dpad
                                                        else R.string.gamepad_test_lock_dpad
                                                    )
                                                )
                                            }
                                            Text(
                                                stringResource(
                                                    if (liveTestLocked) R.string.gamepad_test_locked_hint
                                                    else R.string.gamepad_test_unlocked_hint
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (liveTestLocked) HintGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        LiveVisualTesterPanel(
                                            activeKeys = activeRetroKeys,
                                            rawLeftX = rawLeftX,
                                            rawLeftY = rawLeftY,
                                            rawRightX = rawRightX,
                                            rawRightY = rawRightY,
                                            triggerL = liveTriggerL,
                                            triggerR = liveTriggerR,
                                            tuning = settings.effectiveAnalogTuning("", "")
                                        )
                                        Text(stringResource(R.string.gamepad_test_keys), color = HintBlue)
                                        Text(keyReport.ifEmpty { "—" }, style = MaterialTheme.typography.bodyMedium)
                                        Text(stringResource(R.string.gamepad_test_axes), color = HintBlue)
                                        Text(axisReport.ifEmpty { "—" }, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            if (devices.isEmpty()) item {
                                Text(
                                    stringResource(R.string.gamepad_test_no_device),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            items(devices, key = { it.id }) { device ->
                                Surface(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        val vendor = GamepadProfiles.detectVendor(device)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(device.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = HintBlue.copy(alpha = 0.18f)
                                            ) {
                                                Text(
                                                    vendor.label,
                                                    fontFamily = TechFont,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = HintBlue,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            stringResource(
                                                R.string.gamepad_test_player,
                                                (seats[device.id] ?: 0) + 1
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = HintBlue
                                        )
                                        Text(
                                            "ID ${device.id} · VID ${device.vendorId.toString(16)} · PID ${device.productId.toString(16)} · source 0x${device.sources.toString(16)}",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text(
                                            device.motionRanges.filter { it.source and InputDevice.SOURCE_CLASS_JOYSTICK != 0 }
                                                .joinToString(" · ") { MotionEvent.axisToString(it.axis).removePrefix("AXIS_") },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        val bindings = settings.gamepadDeviceBindings[device.descriptor].orEmpty()
                                        Text(stringResource(R.string.gamepad_test_bound_count, bindings.size), style = MaterialTheme.typography.labelMedium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { beginCapture(device) },
                                                enabled = captureDeviceId == null && !bindingsSaving,
                                                modifier = Modifier.tvFocus()
                                            ) { Text(stringResource(R.string.gamepad_test_learn)) }
                                            Button(
                                                onClick = {
                                                    val ok = rumbleController.testVibrateDevice(device)
                                                    rumbleReport = if (ok) {
                                                        getString(R.string.gamepad_test_rumble_sent, device.name)
                                                    } else {
                                                        getString(R.string.gamepad_test_rumble_unsupported, device.name)
                                                    }
                                                },
                                                enabled = captureDeviceId == null,
                                                modifier = Modifier.tvFocus()
                                            ) { Text(stringResource(R.string.gamepad_test_rumble)) }
                                            if (bindings.isNotEmpty()) {
                                                Button(
                                                    onClick = { clearBindings(device) },
                                                    enabled = captureDeviceId == null && !bindingsSaving,
                                                    modifier = Modifier.tvFocus()
                                                ) { Text(stringResource(R.string.gamepad_test_clear_bindings)) }
                                            }
                                        }
                                    }
                                }
                            }
                            val activePhones = PhonePadLan.peerSeats.filterValues { it }.keys.sorted()
                            if (activePhones.isNotEmpty()) item {
                                Surface(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(stringResource(R.string.pad_title), style = MaterialTheme.typography.titleMedium, color = HintGreen)
                                        activePhones.forEach { seat ->
                                            Text(
                                                "PhonePad #${seat + 1} · Wi-Fi LAN",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        inputManager.registerInputDeviceListener(this, null)
        refreshDevices()
    }

    override fun onResume() {
        PhonePadLan.attach(this, sink = remotePad::update)
        super.onResume()
    }

    override fun onPause() {
        PhonePadLan.detach(this)
        remotePad.clear()
        super.onPause()
    }

    override fun onStop() {
        cancelCapture(R.string.gamepad_test_learning_cancelled)
        pressedKeys.clear()
        navigation.reset()
        inputManager.unregisterInputDeviceListener(this)
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() else navigation.reset()
    }

    private fun hideSystemBars() {
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val descriptor = event.device?.descriptor
        val identity = GamepadInput.bindingId(event.keyCode, event.scanCode)
        if (event.action == KeyEvent.ACTION_DOWN) {
            pressedKeys.getOrPut(event.deviceId) { mutableSetOf() }.add(identity)
        } else if (event.action == KeyEvent.ACTION_UP) {
            pressedKeys[event.deviceId]?.remove(identity)
            if (pressedKeys[event.deviceId]?.isEmpty() == true) pressedKeys.remove(event.deviceId)
        }
        val layout = GamepadProfiles.effectiveLayoutForDevice(event.device, settings.gamepadDeviceLayouts, settings.gamepadLayout)
        val physical = GamepadInput.physicalKey(event.keyCode, event.scanCode, settings.gamepadDeviceBindings[descriptor].orEmpty())
        val mapped = GamepadInput.mappedKey(physical, layout, settings.gamepadCustomMapping)
        if (event.action == KeyEvent.ACTION_DOWN) {
            activeRetroKeys = activeRetroKeys + mapped
        } else if (event.action == KeyEvent.ACTION_UP) {
            activeRetroKeys = activeRetroKeys - mapped
        }
        val player = (seats[event.deviceId] ?: 0) + 1
        keyReport = "${getString(R.string.settings_controller_player, player, event.device?.name ?: event.deviceId.toString())} · ${KeyEvent.keyCodeToString(event.keyCode)} (${event.keyCode}) · scan ${event.scanCode} · ${if (event.action == KeyEvent.ACTION_DOWN) "DOWN" else "UP"}\nRetroPad → ${KeyEvent.keyCodeToString(mapped)} · source 0x${event.source.toString(16)} · ID ${event.deviceId} · device source 0x${event.device?.sources?.toString(16)} · controller ${event.device?.controllerNumber}"
        if (event.deviceId == captureDeviceId) {
            if (descriptor == captureDescriptor && event.device != null) {
                captureKey(event, identity)
                return true
            }
            cancelCapture(R.string.gamepad_test_learning_device_lost)
        }
        if (consumedKeys[event.deviceId]?.contains(identity) == true) {
            if (event.action == KeyEvent.ACTION_UP) releaseConsumedKey(event.deviceId, identity)
            return true
        }
        // In Live Test Lock mode, consume all gamepad / D-pad / face button events so testing
        // D-pad or B never steals UI focus or accidentally exits the screen. Holding START+SELECT
        // (or pressing keyboard Escape / non-gamepad Back) cleanly unlocks navigation.
        if (liveTestLocked) {
            if (GamepadInput.menuPairHeld(activeRetroKeys)) {
                liveTestLocked = false
                navigation.reset()
                return true
            }
            val isPadSource = event.device?.let(ControllerPorts::isPad) == true ||
                (event.source and (InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK)) != 0
            if (isPadSource || event.keyCode in setOf(
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A,
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
                    KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1,
                    KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2,
                    KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_START,
                    KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_THUMBL,
                    KeyEvent.KEYCODE_BUTTON_THUMBR
                )
            ) {
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                if (event.action == KeyEvent.ACTION_UP) liveTestLocked = false
                return true
            }
        }
        val translated = GamepadProfiles.translateFrontendKey(event, settings)
        val canonicalUi = GamepadInput.canonicalKey(translated.keyCode)
        if (canonicalUi == KeyEvent.KEYCODE_BUTTON_B) {
            if (translated.action == KeyEvent.ACTION_UP && !translated.isCanceled) {
                onBackPressedDispatcher.onBackPressed()
            }
            return true
        }
        val uiKey = when (canonicalUi) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_DPAD_CENTER
            else -> translated.keyCode
        }
        return super.dispatchKeyEvent(if (uiKey == translated.keyCode) translated else GamepadInput.remap(translated, uiKey))
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (GamepadInput.isJoystick(event)) {
            rawLeftX = event.getAxisValue(MotionEvent.AXIS_X)
            rawLeftY = event.getAxisValue(MotionEvent.AXIS_Y)
            val rx = event.getAxisValue(MotionEvent.AXIS_Z).takeIf { kotlin.math.abs(it) > 0.01f } ?: event.getAxisValue(MotionEvent.AXIS_RX)
            val ry = event.getAxisValue(MotionEvent.AXIS_RZ).takeIf { kotlin.math.abs(it) > 0.01f } ?: event.getAxisValue(MotionEvent.AXIS_RY)
            rawRightX = rx
            rawRightY = ry
            val lRange = event.device?.getMotionRange(MotionEvent.AXIS_LTRIGGER, event.source)
                ?: event.device?.getMotionRange(MotionEvent.AXIS_BRAKE, event.source)
            val rRange = event.device?.getMotionRange(MotionEvent.AXIS_RTRIGGER, event.source)
                ?: event.device?.getMotionRange(MotionEvent.AXIS_GAS, event.source)
            liveTriggerL = lRange?.let { GamepadProfiles.normalizeTrigger(event.getAxisValue(it.axis), it.min, it.max) } ?: 0f
            liveTriggerR = rRange?.let { GamepadProfiles.normalizeTrigger(event.getAxisValue(it.axis), it.min, it.max) } ?: 0f
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val hatKeys = buildSet {
                if (hatX < -0.5f) add(KeyEvent.KEYCODE_DPAD_LEFT)
                if (hatX > 0.5f) add(KeyEvent.KEYCODE_DPAD_RIGHT)
                if (hatY < -0.5f) add(KeyEvent.KEYCODE_DPAD_UP)
                if (hatY > 0.5f) add(KeyEvent.KEYCODE_DPAD_DOWN)
                if (liveTriggerL > settings.gamepadTriggerThreshold) add(KeyEvent.KEYCODE_BUTTON_L2)
                if (liveTriggerR > settings.gamepadTriggerThreshold) add(KeyEvent.KEYCODE_BUTTON_R2)
            }
            activeRetroKeys = (activeRetroKeys - setOf(
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2
            )) + hatKeys
            axisReport = "${event.device?.name ?: event.deviceId} · " + axes.joinToString(" · ") {
                "${MotionEvent.axisToString(it).removePrefix("AXIS_")}: ${String.format(Locale.ROOT, "%.2f", event.getAxisValue(it))}"
            }
            if (liveTestLocked) return true
        }
        if (event.deviceId == captureDeviceId) {
            if (event.device?.descriptor != captureDescriptor) cancelCapture(R.string.gamepad_test_learning_device_lost)
            return true
        }
        return navigation.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    private fun beginCapture(device: InputDevice) {
        if (captureDeviceId != null || bindingsSaving) return
        if (InputDevice.getDevice(device.id)?.descriptor != device.descriptor) {
            learningReport = getString(R.string.gamepad_test_learning_device_lost)
            return
        }
        navigation.reset()
        captureDescriptor = device.descriptor
        captureStep = 0
        captureDraft.clear()
        capturePendingKey = null
        captureAdvanceOnRelease = false
        captureWarning = ""
        learningReport = ""
        captureHeldKeys = pressedKeys[device.id].orEmpty().toSet()
        consumedKeys.getOrPut(device.id) { mutableSetOf() }.addAll(captureHeldKeys)
        captureDeviceId = device.id
    }

    private fun captureKey(event: KeyEvent, identity: String) {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                val wasHolding = captureHeldKeys.isNotEmpty()
                captureHeldKeys = captureHeldKeys + identity
                consumedKeys.getOrPut(event.deviceId) { mutableSetOf() }.add(identity)
                if (wasHolding || event.repeatCount != 0) return
                capturePendingKey = identity
                val target = learningTargets[captureStep]
                val previous = captureDraft[identity]
                captureAdvanceOnRelease = previous == null || previous == target
                if (!captureAdvanceOnRelease) {
                    captureWarning = getString(R.string.gamepad_test_learning_duplicate, targetName(requireNotNull(previous)))
                } else {
                    captureDraft[identity] = target
                    captureWarning = ""
                }
            }
            KeyEvent.ACTION_UP -> {
                val wasHeld = identity in captureHeldKeys
                captureHeldKeys = captureHeldKeys - identity
                releaseConsumedKey(event.deviceId, identity)
                if (capturePendingKey == identity) {
                    capturePendingKey = null
                    if (event.isCanceled) {
                        if (captureAdvanceOnRelease) captureDraft.remove(identity)
                        captureAdvanceOnRelease = false
                    }
                }
                if (wasHeld && captureHeldKeys.isEmpty() && capturePendingKey == null && captureAdvanceOnRelease) {
                    captureAdvanceOnRelease = false
                    advanceCapture()
                }
            }
        }
    }

    private fun releaseConsumedKey(deviceId: Int, identity: String) {
        consumedKeys[deviceId]?.remove(identity)
        if (consumedKeys[deviceId]?.isEmpty() == true) consumedKeys.remove(deviceId)
    }

    private fun stepBackCapture() {
        if (captureDeviceId == null || captureStep <= 0) return
        if (captureHeldKeys.isNotEmpty() || capturePendingKey != null) return
        captureStep--
        val previousTarget = learningTargets[captureStep]
        captureDraft.entries.removeAll { it.value == previousTarget }
        captureWarning = ""
    }

    private fun advanceCapture() {
        val deviceId = captureDeviceId ?: return
        val descriptor = captureDescriptor ?: return
        if (captureHeldKeys.isNotEmpty() || capturePendingKey != null) return
        if (InputDevice.getDevice(deviceId)?.descriptor != descriptor) {
            cancelCapture(R.string.gamepad_test_learning_device_lost)
            return
        }
        captureWarning = ""
        if (captureStep < learningTargets.lastIndex) {
            captureStep++
        } else {
            val bindings = captureDraft.toMap()
            leaveCapture()
            persistBindings(descriptor, bindings, R.string.gamepad_test_bindings_saved)
        }
    }

    private fun leaveCapture() {
        captureDeviceId = null
        captureDescriptor = null
        captureHeldKeys = emptySet()
        capturePendingKey = null
        captureAdvanceOnRelease = false
        captureDraft.clear()
        captureWarning = ""
    }

    private fun cancelCapture(message: Int) {
        if (captureDeviceId == null) return
        leaveCapture()
        learningReport = getString(message)
    }

    private fun clearBindings(device: InputDevice) {
        if (captureDeviceId != null || bindingsSaving) return
        persistBindings(device.descriptor, emptyMap(), R.string.gamepad_test_bindings_cleared)
    }

    private fun persistBindings(descriptor: String, bindings: Map<String, Int>, successMessage: Int) {
        bindingsSaving = true
        learningReport = getString(R.string.gamepad_test_bindings_saving)
        lifecycleScope.launch {
            try {
                (application as RetrobitApplication).container.settingsRepository.setGamepadDeviceBindings(descriptor, bindings)
                learningReport = getString(successMessage)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                learningReport = getString(R.string.gamepad_test_bindings_failed)
            } finally {
                bindingsSaving = false
            }
        }
    }

    private fun targetName(keyCode: Int): String = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> getString(R.string.gamepad_test_target_up)
        KeyEvent.KEYCODE_DPAD_DOWN -> getString(R.string.gamepad_test_target_down)
        KeyEvent.KEYCODE_DPAD_LEFT -> getString(R.string.gamepad_test_target_left)
        KeyEvent.KEYCODE_DPAD_RIGHT -> getString(R.string.gamepad_test_target_right)
        else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_BUTTON_")
    }

    private fun refreshDevices() {
        val connectedIds = InputDevice.getDeviceIds().toSet()
        devices = connectedIds.mapNotNull(InputDevice::getDevice)
            .filter(ControllerPorts::isPad)
            .sortedWith(compareBy({ if (it.controllerNumber > 0) it.controllerNumber else Int.MAX_VALUE }, { it.id }))
        if (captureDeviceId != null && devices.none { it.id == captureDeviceId && it.descriptor == captureDescriptor }) {
            cancelCapture(R.string.gamepad_test_learning_device_lost)
        }
        pressedKeys.keys.retainAll(connectedIds)
        consumedKeys.keys.retainAll(connectedIds)
        updateSeats()
    }

    /** Mirrors the in-game seating so the diagnostics labels match the player ports. */
    private fun updateSeats(reseed: Boolean = false) {
        if (reseed) ports.clear()
        val connectedIds = devices.map { it.id }.toSet()
        ports.assignments().keys.filter { it !in connectedIds }.forEach { ports.release(it) }
        ports.seed(devices, settings.gamepadDevicePlayers.mapValues { it.value - 1 })
        seats = ports.assignments()
    }

    override fun onInputDeviceAdded(deviceId: Int) = refreshDevices()
    override fun onInputDeviceChanged(deviceId: Int) {
        if (deviceId == captureDeviceId) cancelCapture(R.string.gamepad_test_learning_device_lost)
        pressedKeys.remove(deviceId)
        consumedKeys.remove(deviceId)
        navigation.reset()
        refreshDevices()
    }
    override fun onInputDeviceRemoved(deviceId: Int) {
        if (deviceId == captureDeviceId) cancelCapture(R.string.gamepad_test_learning_device_lost)
        pressedKeys.remove(deviceId)
        consumedKeys.remove(deviceId)
        navigation.reset()
        refreshDevices()
    }

    companion object {
        private val learningTargets = listOf(
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )
        private val axes = listOf(
            MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY,
            MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveVisualTesterPanel(
    activeKeys: Set<Int>,
    rawLeftX: Float,
    rawLeftY: Float,
    rawRightX: Float,
    rawRightY: Float,
    triggerL: Float,
    triggerR: Float,
    tuning: com.retrobit.app.ui.components.AnalogTuning
) {
    val scaledL = GamepadProfiles.applyRadialStick(rawLeftX, rawLeftY, tuning, isRight = false)
    val scaledR = GamepadProfiles.applyRadialStick(rawRightX, rawRightY, tuning, isRight = true)
    val buttons = listOf(
        KeyEvent.KEYCODE_DPAD_UP to "↑",
        KeyEvent.KEYCODE_DPAD_DOWN to "↓",
        KeyEvent.KEYCODE_DPAD_LEFT to "←",
        KeyEvent.KEYCODE_DPAD_RIGHT to "→",
        KeyEvent.KEYCODE_BUTTON_A to "A",
        KeyEvent.KEYCODE_BUTTON_B to "B",
        KeyEvent.KEYCODE_BUTTON_X to "X",
        KeyEvent.KEYCODE_BUTTON_Y to "Y",
        KeyEvent.KEYCODE_BUTTON_L1 to "L1",
        KeyEvent.KEYCODE_BUTTON_R1 to "R1",
        KeyEvent.KEYCODE_BUTTON_L2 to "L2",
        KeyEvent.KEYCODE_BUTTON_R2 to "R2",
        KeyEvent.KEYCODE_BUTTON_THUMBL to "L3",
        KeyEvent.KEYCODE_BUTTON_THUMBR to "R3",
        KeyEvent.KEYCODE_BUTTON_SELECT to "SEL",
        KeyEvent.KEYCODE_BUTTON_START to "STA"
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            buttons.forEach { (code, label) ->
                val held = code in activeKeys
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (held) HintGreen else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, if (held) Color.White else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontFamily = TechFont,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (held) Color(0xFF06120A) else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StickPlot("L", rawLeftX, rawLeftY, scaledL.first, scaledL.second, tuning.deadzone)
            StickPlot("R", rawRightX, rawRightY, scaledR.first, scaledR.second, tuning.deadzone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TriggerBar("L2", triggerL, tuning.triggerThreshold)
                TriggerBar("R2", triggerR, tuning.triggerThreshold)
            }
        }
    }
}

@Composable
private fun StickPlot(label: String, rawX: Float, rawY: Float, outX: Float, outY: Float, deadzone: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.size(74.dp)) {
            val r = size.minDimension / 2f - 2.dp.toPx()
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color(0xFF141824), radius = r, center = c)
            drawCircle(Color.White.copy(alpha = 0.25f), radius = r, center = c, style = Stroke(1.5.dp.toPx()))
            // Radial deadzone circle
            drawCircle(Color(0xFFF59E0B).copy(alpha = 0.45f), radius = r * deadzone.coerceIn(0.05f, 0.4f), center = c, style = Stroke(1.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.14f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)
            drawLine(Color.White.copy(alpha = 0.14f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)
            // Raw vector dot
            drawCircle(Color.White.copy(alpha = 0.45f), radius = 3.dp.toPx(), center = Offset(c.x + rawX * r, c.y + rawY * r))
            // Post-deadzone scaled dot
            drawCircle(HintGreen, radius = 5.dp.toPx(), center = Offset(c.x + outX * r, c.y + outY * r))
        }
        Text(
            "$label (${String.format(Locale.ROOT, "%.2f", outX)}, ${String.format(Locale.ROOT, "%.2f", outY)})",
            fontFamily = TechFont,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun TriggerBar(label: String, value: Float, threshold: Float) {
    val active = value > threshold
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "$label · ${String.format(Locale.ROOT, "%.0f%%", value * 100f)}",
            fontFamily = TechFont,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) HintGreen else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF161B26))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(value.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(if (active) HintGreen else HintBlue)
            )
        }
    }
}
