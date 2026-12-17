package com.retrobit.app.ui.screens

import android.Manifest
import android.bluetooth.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.net.wifi.WifiManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalConfiguration
import com.retrobit.app.data.PhonePadConnectionMethod
import com.retrobit.app.data.PhonePadLayoutEditor
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.phonePadGuide
import com.retrobit.app.ui.components.deviceLayout
import com.retrobit.app.data.TouchElementIds
import com.retrobit.app.ui.player.TouchPadEdit
import com.retrobit.app.ui.player.remotePadMove
import com.retrobit.app.ui.player.touchPadGroups
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.UUID
import com.retrobit.app.R

import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalView
import com.retrobit.app.ui.components.tvFocus
import androidx.core.os.BundleCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.retrobit.app.ui.player.TouchControlSurface
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.ui.player.PhoneConsoleLink
import com.retrobit.app.ui.player.TouchControlsOverlay
import com.retrobit.app.ui.theme.RetrobitTheme
import com.swordfish.libretrodroid.GLRetroView

internal fun Context.openPhonepad(layoutMode: String = SettingsData.LAYOUT_AUTO) {
    val host = deviceLayout(layoutMode) != SettingsData.LAYOUT_PHONE
    if (host) {
        runCatching { PhonePadLobby.start() }
            .onFailure { android.widget.Toast.makeText(this, R.string.pad_lan_error, android.widget.Toast.LENGTH_SHORT).show() }
    } else {
        startActivity(Intent(this, PhonePadActivity::class.java)
            .putExtra("role", "sender")
            .putExtra("method", PhonePadConnectionMethod.WIFI.storedValue)
            .putExtra("layout_mode", layoutMode))
    }
}

internal data class PhonePadConnectionState(
    val registered: Boolean = false,
    val connected: Boolean = false,
    val hasConnectedBefore: Boolean = false
) {
    val controlsVisible: Boolean get() = hasConnectedBefore

    fun registrationChanged(registered: Boolean, connected: Boolean = false) = copy(
        registered = registered,
        connected = connected,
        hasConnectedBefore = hasConnectedBefore || connected
    )

    fun connectionChanged(connected: Boolean) = copy(
        connected = connected,
        hasConnectedBefore = hasConnectedBefore || connected
    )
}

internal fun phonePadReconnectDelay(attempt: Int): Long =
    (800L shl attempt.coerceIn(0, 3)).coerceAtMost(5_000L)

internal const val PHONE_PAD_MAX_REGISTRATION_RETRIES = 3
internal const val PHONE_PAD_MAX_RECONNECT_ATTEMPTS = 5
internal const val PHONE_PAD_MAX_TRANSITIONAL_POLLS = 5
internal const val PHONE_PAD_MAX_REPORT_RETRIES = 5
internal const val PHONE_PAD_REPORT_WARMUP_MILLIS = 250L

internal fun phonePadReportWarmupRemaining(readyAtMillis: Long, nowMillis: Long): Long =
    (readyAtMillis - nowMillis).coerceAtLeast(0L)

internal fun phonePadRegistrationRemainingMillis(
    totalMillis: Long,
    startedAtMillis: Long,
    nowMillis: Long
): Long = (totalMillis - (nowMillis - startedAtMillis)).coerceAtLeast(0L)

internal fun phonePadRegistrationRetryAllowed(attempt: Int): Boolean =
    attempt < PHONE_PAD_MAX_REGISTRATION_RETRIES

internal fun phonePadReconnectAllowed(attempt: Int): Boolean =
    attempt < PHONE_PAD_MAX_RECONNECT_ATTEMPTS

internal fun phonePadTransitionalPollAllowed(polls: Int): Boolean =
    polls < PHONE_PAD_MAX_TRANSITIONAL_POLLS

internal enum class PhoneHidConnectResult {
    CONNECTED,
    IN_PROGRESS,
    STARTED,
    FAILED,
    BLOCKED,
    UNAVAILABLE
}

internal fun phonePadReconnectConsumesAttempt(result: PhoneHidConnectResult): Boolean =
    result == PhoneHidConnectResult.STARTED || result == PhoneHidConnectResult.FAILED

internal fun phonePadReconnectNextDelay(
    result: PhoneHidConnectResult,
    attempt: Int,
    transitionalPolls: Int = 0
): Long? = when (result) {
    PhoneHidConnectResult.CONNECTED, PhoneHidConnectResult.BLOCKED -> null
    PhoneHidConnectResult.IN_PROGRESS, PhoneHidConnectResult.UNAVAILABLE ->
        if (phonePadTransitionalPollAllowed(transitionalPolls)) 800L else null
    PhoneHidConnectResult.STARTED -> phonePadReconnectDelay((attempt - 1).coerceAtLeast(0))
    PhoneHidConnectResult.FAILED ->
        if (phonePadReconnectAllowed(attempt)) phonePadReconnectDelay((attempt - 1).coerceAtLeast(0)) else null
}

internal fun phonePadTerminalAwareMessage(current: Int, terminal: Boolean, status: Int): Int =
    if (terminal && status in setOf(R.string.pad_wait, R.string.pad_pair_hint, R.string.pad_reconnecting)) current
    else status

internal fun phonePadReportRetryAllowed(attempt: Int): Boolean =
    attempt < PHONE_PAD_MAX_REPORT_RETRIES

internal enum class PhonePadReportHostState { CONNECTED, DISCONNECTED, UNKNOWN }

internal fun phonePadHidConnectionState(query: () -> Int): Int? =
    try { query() } catch (_: IllegalStateException) { null }

internal fun phonePadReportHostState(connectionState: Int?): PhonePadReportHostState = when (connectionState) {
    null -> PhonePadReportHostState.UNKNOWN
    BluetoothProfile.STATE_DISCONNECTED -> PhonePadReportHostState.DISCONNECTED
    else -> PhonePadReportHostState.CONNECTED
}

internal enum class PhonePadReportFailureAction { IGNORE, WAIT_FOR_RESUME, RETRY, DISCONNECTED, KEEP_CONNECTED }

internal fun phonePadReportFailureAction(
    attempt: Int,
    foreground: Boolean,
    closed: Boolean,
    hostState: PhonePadReportHostState
): PhonePadReportFailureAction = when {
    closed -> PhonePadReportFailureAction.IGNORE
    !foreground -> PhonePadReportFailureAction.WAIT_FOR_RESUME
    phonePadReportRetryAllowed(attempt) -> PhonePadReportFailureAction.RETRY
    hostState == PhonePadReportHostState.DISCONNECTED -> PhonePadReportFailureAction.DISCONNECTED
    else -> PhonePadReportFailureAction.KEEP_CONNECTED
}

internal fun phonePadRegistrationFailureStatus(canRegisterAgain: Boolean): Int =
    if (canRegisterAgain) R.string.pad_reconnecting else R.string.pad_bluetooth

internal fun phonePadRegistrationLost(
    wasRegistered: Boolean,
    registered: Boolean,
    canRegisterAgain: Boolean
): Boolean = !registered && (wasRegistered || canRegisterAgain)

internal fun phonePadAutomaticRegistrationAllowed(retries: Int, terminal: Boolean): Boolean =
    !terminal && phonePadRegistrationRetryAllowed(retries)

internal fun phonePadRegistrationTerminalMessage(current: Int): Int = when (current) {
    R.string.pad_intro, R.string.pad_wait, R.string.pad_pair_hint, R.string.pad_reconnecting ->
        R.string.pad_connect_failed
    else -> current
}

internal enum class PhonePadWifiState {
    IDLE, SEARCHING, CONNECTED, RECONNECTING;

    val controlsVisible: Boolean get() = this == CONNECTED || this == RECONNECTING

    fun onAck(connected: Boolean): PhonePadWifiState = when {
        this == IDLE -> IDLE
        connected -> CONNECTED
        controlsVisible -> RECONNECTING
        else -> SEARCHING
    }
}

class PhonePadActivity : ComponentActivity() {
    private var lanClient by mutableStateOf<PhonePadLan.Client?>(null)
    private var lanState by mutableStateOf(PhonePadWifiState.IDLE)
    private var lanLayout by mutableStateOf("")
    private var lanSessionCode: String? = null
    private var lanSessionAddress: String = ""
    private var lanSessionFallback: Boolean = false
    private var lanPairing by mutableStateOf(true)
    private var lanError by mutableStateOf(false)
    private var lanQrError by mutableStateOf(false)
    private var multicastLock: WifiManager.MulticastLock? = null
    private val receiverRemotePad = RemotePadInput({ event ->
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_2 -> {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    onBackPressedDispatcher.onBackPressed()
                }
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1 -> {
                window.decorView.dispatchKeyEvent(
                    com.retrobit.app.ui.components.GamepadInput.remap(event, KeyEvent.KEYCODE_DPAD_CENTER)
                )
            }
            else -> {
                window.decorView.dispatchKeyEvent(event)
            }
        }
    })
    private var receiver by mutableStateOf(false)
    private var method by mutableStateOf(PhonePadConnectionMethod.DEFAULT)
    private var methodChosen = false
    private var layout by mutableStateOf(SettingsData.LAYOUT_AUTO)
    private var peer by mutableStateOf<BluetoothDevice?>(null)
    private var afterReceiverPermission: (() -> Unit)? = null
    private val receiverPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val next = afterReceiverPermission
        afterReceiverPermission = null
        if (granted) (next ?: ::openAccessories).invoke() else message = R.string.pad_permission
    }
    private fun openAccessories() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (_: android.content.ActivityNotFoundException) {
            // Some Google TV builds expose Bluetooth only under Remotes & Accessories.
            Log.i("PhonePad", "transport=hid event=accessories_settings_fallback")
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            catch (_: android.content.ActivityNotFoundException) { message = R.string.pad_host_wait }
        }
    }

    private var sender by mutableStateOf(false)
    private var message by mutableIntStateOf(R.string.pad_intro)
    private var session: PhoneHid? = null
    private var waiting by mutableStateOf(emptyList<BluetoothDevice>())
    private var waitingScanned by mutableStateOf(false)
    private val hidUuid: UUID = UUID.fromString("00001124-0000-1000-8000-00805f9b34fb")
    private val uuidReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothDevice.ACTION_UUID) {
                waiting = hidPhones()
                waitingScanned = true
            }
        }
    }
    private var connection by mutableStateOf(PhonePadConnectionState())
    private var lanQuality by mutableStateOf<PhonePadQuality?>(null)
    private var discoveredHosts by mutableStateOf<List<DiscoveredPhonePadHost>>(emptyList())
    private var selectedHostAddress by mutableStateOf("")
    private var ready by mutableStateOf(false)
    private var foreground = false
    private var hidRegistrationRemainingMillis = 0L
    private var hidRegistrationStartedAt = 0L
    private var hidRegistrationDeadline = 0L
    private var registrationRetries = 0
    private var registrationTerminal = false
    private var uuidReceiverRegistered = false
    private val retryHid = Runnable {
        if (Build.VERSION.SDK_INT < 28 || !foreground || receiver || registrationTerminal ||
            !phonePadRegistrationRetryAllowed(registrationRetries)
        ) return@Runnable
        val lost = session?.takeIf { it.registrationLost } ?: return@Runnable
        if (!lost.canRegisterAgain()) {
            message = R.string.pad_bluetooth
            return@Runnable
        }
        registrationRetries++
        Log.i("PhonePad", "Restarting HID registration attempt=$registrationRetries")
        lost.close()
        openHidSession(lost.adapter)
    }
    private val hidTimeout = Runnable {
        clearHidRegistrationTimer()
        if (Build.VERSION.SDK_INT >= 28 && foreground && !isDestroyed && !ready && message == R.string.pad_wait) {
            registrationTerminal = true
            window.decorView.removeCallbacks(retryHid)
            if (connection.controlsVisible && peer != null) {
                message = R.string.pad_connect_failed
            } else {
                closeHidSession()
                message = R.string.pad_unsupported
            }
        }
    }
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.isNotEmpty() && it.values.all { granted -> granted }) startSender(resetRetries = false)
        else message = R.string.pad_permission
    }
    private val discover = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!connection.connected && it.resultCode == RESULT_CANCELED) message = R.string.pad_pair_hint
    }
    private val advertisePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching {
                discover.launch(
                    Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                        .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                )
            }.onFailure { message = R.string.pad_pair_hint }
        } else {
            message = R.string.pad_pair_hint
        }
    }
    private val enable = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) startSender(resetRetries = false) else message = R.string.pad_bluetooth
    }

    private val qrPhoto by lazy { java.io.File(cacheDir, "phonepad_qr/pairing.jpg") }
    private val scanPairingQr = registerForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        if (!captured) {
            qrPhoto.delete()
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val ticket = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    if (!qrPhoto.isFile || qrPhoto.length() <= 0L) return@withContext null
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(qrPhoto.absolutePath, bounds)
                    val options = android.graphics.BitmapFactory.Options().apply {
                        while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize.coerceAtLeast(1) > 1600)
                            inSampleSize = inSampleSize.coerceAtLeast(1) * 2
                    }
                    android.graphics.BitmapFactory.decodeFile(qrPhoto.absolutePath, options)?.let { bitmap ->
                        try { PhonePadQr.read(bitmap) } finally { bitmap.recycle() }
                    }
                } catch (_: com.google.zxing.ReaderException) { null }
                finally { qrPhoto.delete() }
            }
            if (ticket == null) showLanQrError()
            else connectLan(ticket.code, ticket.address.orEmpty(), discoveryFallback = true)
        }
    }

    private fun capturePairingQr() {
        lanQrError = false
        try {
            qrPhoto.parentFile?.mkdirs()
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", qrPhoto)
            scanPairingQr.launch(uri)
        } catch (_: android.content.ActivityNotFoundException) {
            showLanQrError()
        }
    }

    private fun showLanQrError() {
        lanPairing = true
        lanQrError = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        val requestedRole = intent.getStringExtra("role")
        layout = deviceLayout(intent.getStringExtra("layout_mode") ?: SettingsData.LAYOUT_AUTO)
        val defaultReceiver = layout != SettingsData.LAYOUT_PHONE
        receiver = savedInstanceState?.getBoolean(STATE_RECEIVER) ?: when (requestedRole) {
            "receiver", "bluetooth_receiver" -> true
            "sender" -> false
            else -> defaultReceiver
        }
        method = PhonePadConnectionMethod.fromStoredValue(
            savedInstanceState?.getString(STATE_METHOD) ?: intent.getStringExtra("method")
        )
        val useStoredMethod = savedInstanceState == null && intent.getStringExtra("method") == null
        sender = savedInstanceState?.getBoolean(STATE_SENDER) ?: !receiver
        registrationRetries = savedInstanceState?.getInt(STATE_REGISTRATION_RETRIES) ?: 0
        registrationTerminal = savedInstanceState?.getBoolean(STATE_REGISTRATION_TERMINAL) == true
        message = savedInstanceState?.getInt(STATE_MESSAGE) ?: R.string.pad_intro
        connection = PhonePadConnectionState(
            hasConnectedBefore = savedInstanceState?.getBoolean(STATE_CONTROLS_VISIBLE) == true
        )
        if (savedInstanceState != null) {
            peer = BundleCompat.getParcelable(savedInstanceState, STATE_PEER_DEVICE, BluetoothDevice::class.java)
        }
        if (peer == null) {
            savedInstanceState?.getString(STATE_PEER_ADDRESS)?.let { address ->
                peer = runCatching {
                    getSystemService(BluetoothManager::class.java)?.adapter?.getRemoteDevice(address)
                }.getOrElse {
                    if (it is SecurityException) {
                        Log.w("PhonePad", "Restored HID peer address requires Bluetooth permission")
                    }
                    null
                }
            }
        }
        if (savedInstanceState != null) {
            val savedCode = savedInstanceState.getString(STATE_LAN_CODE)
            val savedAddr = savedInstanceState.getString(STATE_LAN_ADDRESS).orEmpty()
            val savedFallback = savedInstanceState.getBoolean(STATE_LAN_FALLBACK, true)
            if (!savedCode.isNullOrBlank() && !receiver && method == PhonePadConnectionMethod.WIFI) {
                connectLan(savedCode, savedAddr, discoveryFallback = savedFallback)
            }
        }
        updateReceiverRegistration()
        if (sender && session == null && method == PhonePadConnectionMethod.BLUETOOTH) {
            if (phonePadAutomaticRegistrationAllowed(registrationRetries, registrationTerminal)) {
                startSender(resetRetries = false)
            } else {
                registrationTerminal = true
                message = phonePadRegistrationTerminalMessage(message)
            }
        }
        if (useStoredMethod) {
            lifecycleScope.launch {
                val saved = (application as RetrobitApplication).container
                    .settingsRepository.settings.first().phonePadMethod
                val next = PhonePadConnectionMethod.fromStoredValue(saved)
                if (methodChosen || next == method) return@launch
                method = next
                updateReceiverRegistration()
                if (sender && next == PhonePadConnectionMethod.BLUETOOTH && session == null) {
                    startSender()
                }
            }
        }
        setContent {
            val store = (application as RetrobitApplication).container.settingsRepository
            val prefs by store.settings.collectAsState(initial = SettingsData())
            RetrobitTheme(prefs.effectiveTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (lanState.controlsVisible || (connection.controlsVisible && peer != null)) Controls(prefs) else Box(Modifier.fillMaxSize().background(
                        androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface))
                    ), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.widthIn(max = 820.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.52f), RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), RoundedCornerShape(16.dp)).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier.size(46.dp).background(
                                    MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painterResource(R.drawable.ic_phone_pad), null, Modifier.size(28.dp),
                                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onPrimary)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.pad_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(if (receiver) R.string.pad_receiver else R.string.pad_sender),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        val tv = layout == SettingsData.LAYOUT_TV
                        PhonePadMethodSelector(method, ::selectMethod, tv)
                        val guideLayout = if (!receiver) SettingsData.LAYOUT_PHONE
                            else if (layout == SettingsData.LAYOUT_PHONE) SettingsData.LAYOUT_TABLET else layout
                        if (!receiver && method == PhonePadConnectionMethod.WIFI) {
                            if (lanState == PhonePadWifiState.SEARCHING) {
                                Text(stringResource(R.string.pad_lan_search))
                                TextButton(onClick = ::returnToLanPairing) { Text(stringResource(android.R.string.cancel)) }
                            }
                            if (lanPairing) LanPairing()
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = ::capturePairingQr) {
                                    Text(stringResource(R.string.pad_lan_qr_scan))
                                }
                                TextButton(onClick = { lanPairing = !lanPairing }) {
                                    Text(stringResource(R.string.pad_lan_enter_code))
                                }
                            }
                            if (lanQrError) Text(stringResource(R.string.pad_lan_qr_error))
                        }
                        PadStepsCard(stepsText = stringResource(phonePadGuide(guideLayout, method).steps))
                        if (layout == SettingsData.LAYOUT_TV) {
                            Text(
                                stringResource(R.string.pad_wifi_preferred),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        if (receiver) {
                            when (method) {
                                PhonePadConnectionMethod.WIFI -> {
                                    val qrFocus = remember { FocusRequester() }
                                    val buttonShape = RoundedCornerShape(50)
                                    Button(
                                        onClick = {
                                            lanError = !runCatching { PhonePadLobby.start() }.isSuccess
                                            if (!lanError) finish()
                                        },
                                        modifier = if (tv) Modifier.focusRequester(qrFocus).tvFocus(buttonShape) else Modifier,
                                        shape = buttonShape,
                                    ) { Text(stringResource(R.string.pad_lan_host)) }
                                    if (tv) LaunchedEffect(qrFocus) { qrFocus.requestFocus() }
                                }
                                PhonePadConnectionMethod.BLUETOOTH -> WaitingPhones()
                            }
                        } else if (method == PhonePadConnectionMethod.BLUETOOTH) {
                            Text(stringResource(message))
                            if (!sender || (!ready && message != R.string.pad_wait)) {
                                Button(onClick = {
                                    closeHidSession()
                                    startSender()
                                }) { Text(stringResource(R.string.pad_bluetooth_start)) }
                            } else if (ready && Build.VERSION.SDK_INT >= 28) {
                                Button(onClick = {
                                    if (Build.VERSION.SDK_INT >= 31 &&
                                        checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        advertisePermission.launch(Manifest.permission.BLUETOOTH_ADVERTISE)
                                    } else {
                                        runCatching {
                                            discover.launch(
                                                Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                                                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                                            )
                                        }.onFailure { message = R.string.pad_pair_hint }
                                    }
                                }) { Text(stringResource(R.string.pad_visible)) }
                            }
                        }
                        if (lanError) Text(stringResource(R.string.pad_lan_error))
                    }
                    }
                }
            }
        }
    }

    private fun selectMethod(next: PhonePadConnectionMethod) {
        if (method == next) return
        methodChosen = true
        method = next
        if (next == PhonePadConnectionMethod.WIFI) {
            lanClient?.close()
            lanClient = null
            lanState = PhonePadWifiState.IDLE
            closeHidSession()
        } else {
            PhonePadLobby.stop()
            sender = !receiver
            if (sender) startSender()
        }
        updateReceiverRegistration()
        lifecycleScope.launch {
            (application as RetrobitApplication).container
                .settingsRepository.setPhonePadMethod(next.storedValue)
        }
    }

    private fun updateReceiverRegistration() {
        val observeBluetooth = receiver && method == PhonePadConnectionMethod.BLUETOOTH
        if (observeBluetooth != uuidReceiverRegistered) {
            if (observeBluetooth) {
                ContextCompat.registerReceiver(
                    // Bluetooth broadcasts can originate in the privileged Bluetooth app.
                    this, uuidReceiver, IntentFilter(BluetoothDevice.ACTION_UUID), ContextCompat.RECEIVER_EXPORTED
                )
                uuidReceiverRegistered = true
            } else {
                runCatching { unregisterReceiver(uuidReceiver) }
                uuidReceiverRegistered = false
            }
        }
        if (observeBluetooth) {
            if (foreground) refreshWaitingPhones()
        }
    }

    private fun connectReceiverPhone() {
        Log.i("PhonePad", "transport=hid event=host_settings_requested")
        openAccessories()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_RECEIVER, receiver)
        outState.putBoolean(STATE_SENDER, sender)
        outState.putString(STATE_METHOD, method.storedValue)
        outState.putInt(STATE_REGISTRATION_RETRIES, registrationRetries)
        outState.putBoolean(STATE_REGISTRATION_TERMINAL, registrationTerminal)
        outState.putInt(STATE_MESSAGE, message)
        outState.putBoolean(STATE_CONTROLS_VISIBLE, connection.controlsVisible)
        outState.putParcelable(STATE_PEER_DEVICE, peer)
        if (lanClient != null && !lanSessionCode.isNullOrBlank()) {
            outState.putString(STATE_LAN_CODE, lanSessionCode)
            outState.putString(STATE_LAN_ADDRESS, lanSessionAddress)
            outState.putBoolean(STATE_LAN_FALLBACK, lanSessionFallback)
        }
        super.onSaveInstanceState(outState)
    }

    private fun deviceLabel(device: BluetoothDevice): String? = try {
        device.name ?: device.address
    } catch (_: SecurityException) { null }

    private fun hidPhones(): List<BluetoothDevice> = try {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        adapter.bondedDevices
            .filter { device ->
                // Some Samsung phones expose a wearable class while acting as HID devices.
                val major = device.bluetoothClass?.majorDeviceClass
                val isPhoneLike = major == BluetoothClass.Device.Major.PHONE ||
                    major == BluetoothClass.Device.Major.COMPUTER ||
                    major == BluetoothClass.Device.Major.WEARABLE
                isPhoneLike && device.uuids?.any { it == hidUuid } == true
            }
            .sortedBy(::deviceLabel)
    } catch (_: SecurityException) { emptyList() }

    private fun refreshWaitingPhones() {
        waiting = hidPhones()
        waitingScanned = true
        try {
            val adapter = getSystemService(BluetoothManager::class.java)?.adapter
            val canQuery = Build.VERSION.SDK_INT < 31 ||
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            if (adapter != null && canQuery && adapter.isEnabled) {
                adapter.bondedDevices.forEach { runCatching { it.fetchUuidsWithSdp() } }
            }
        } catch (_: SecurityException) { }
    }

    private fun requestAccessories() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            afterReceiverPermission = ::openAccessories
            receiverPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else openAccessories()
    }

    private fun ensureBluetoothPermissions(): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val missing = listOf(Manifest.permission.BLUETOOTH_CONNECT)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) return true
        permissions.launch(missing.toTypedArray())
        return false
    }

    private fun startSender(resetRetries: Boolean = true) {
        if (lanClient != null) returnToLanPairing()
        sender = true
        if (!resetRetries && !phonePadAutomaticRegistrationAllowed(registrationRetries, registrationTerminal)) {
            registrationTerminal = true
            message = phonePadRegistrationTerminalMessage(message)
            return
        }
        if (resetRetries) {
            registrationRetries = 0
            registrationTerminal = false
        }
        receiver = false
        updateReceiverRegistration()
        if (Build.VERSION.SDK_INT < 28) {
            message = R.string.pad_unsupported
            return
        }
        if (!ensureBluetoothPermissions()) return
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            message = R.string.pad_unsupported
            return
        }
        if (!adapter.isEnabled) {
            runCatching { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                .onFailure { message = R.string.pad_bluetooth }
            return
        }
        if (session == null || session?.isRegistered == false) {
            session?.close()
            session = null
            openHidSession(adapter)
        }
    }

    @RequiresApi(28)
    private fun openHidSession(adapter: BluetoothAdapter) {
        sender = true
        ready = false
        message = phonePadTerminalAwareMessage(
            message, registrationTerminal, R.string.pad_wait
        )
        hidRegistrationRemainingMillis = 10_000L
        hidRegistrationStartedAt = 0L
        hidRegistrationDeadline = 0L
        val hid = PhoneHid(this, adapter) { registered, host, status ->
            window.decorView.removeCallbacks(hidTimeout)
            clearHidRegistrationTimer()
            ready = registered
            connection = if (host == null && !registered) {
                connection.registrationChanged(false)
            } else if (host != null) {
                connection.registrationChanged(registered, connected = true)
            } else {
                connection.registrationChanged(registered)
            }
            if (registered) {
                registrationRetries = 0
                registrationTerminal = false
            }
            if (host != null) {
                peer = host
            }
            message = phonePadTerminalAwareMessage(
                message, registrationTerminal, status
            )
            if (connection.connected) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            scheduleHidRetry()
            waitForHost()
        }
        hid.setForeground(foreground)
        session = hid
        scheduleHidTimeout()
        hid.start()
    }

    private fun scheduleHidTimeout() {
        window.decorView.removeCallbacks(hidTimeout)
        if (Build.VERSION.SDK_INT < 28 || !foreground || receiver || session == null ||
            hidRegistrationRemainingMillis == 0L || ready
        ) return
        val now = SystemClock.uptimeMillis()
        if (hidRegistrationStartedAt == 0L) hidRegistrationStartedAt = now
        val remaining = phonePadRegistrationRemainingMillis(
            hidRegistrationRemainingMillis, hidRegistrationStartedAt, now
        )
        hidRegistrationDeadline = hidRegistrationStartedAt + hidRegistrationRemainingMillis
        window.decorView.postDelayed(hidTimeout, remaining)
    }

    private fun pauseHidRegistrationTimer() {
        if (hidRegistrationDeadline == 0L) return
        hidRegistrationRemainingMillis = phonePadRegistrationRemainingMillis(
            hidRegistrationRemainingMillis, hidRegistrationStartedAt, SystemClock.uptimeMillis()
        )
        hidRegistrationStartedAt = 0L
        hidRegistrationDeadline = 0L
    }

    private fun clearHidRegistrationTimer() {
        hidRegistrationRemainingMillis = 0L
        hidRegistrationStartedAt = 0L
        hidRegistrationDeadline = 0L
    }

    private fun scheduleHidRetry() {
        window.decorView.removeCallbacks(retryHid)
        if (Build.VERSION.SDK_INT < 28 || !foreground || receiver || registrationTerminal) return
        val lost = session?.takeIf { it.registrationLost } ?: return
        if (!lost.canRegisterAgain()) {
            registrationTerminal = true
            message = R.string.pad_bluetooth
        } else if (phonePadRegistrationRetryAllowed(registrationRetries)) {
            window.decorView.postDelayed(retryHid, 600L * (registrationRetries + 1))
        } else {
            registrationTerminal = true
            message = R.string.pad_connect_failed
        }
    }

    private fun waitForHost() {
        if (connection.registered && !connection.connected) {
            message = R.string.pad_host_wait
            Log.i("PhonePad", "transport=hid event=waiting_for_host")
        }
    }

    private fun retryConnection() {
        if (Build.VERSION.SDK_INT < 28) {
            message = R.string.pad_unsupported
            return
        }
        window.decorView.removeCallbacks(retryHid)
        registrationRetries = 0
        registrationTerminal = false
        val host = peer
        val hid = session
        when {
            hid == null -> startSender(resetRetries = false)
            hid.registrationLost -> {
                if (!ensureBluetoothPermissions()) return
                scheduleHidRetry()
            }
            host != null && (connection.registered || connection.controlsVisible) -> {
                if (hid.isRegistered) {
                    waitForHost()
                } else {
                    if (!ensureBluetoothPermissions()) return
                    hid.close()
                    openHidSession(hid.adapter)
                }
            }
            else -> message = R.string.pad_connect_failed
        }
    }

    private fun closeHidSession() {
        window.decorView.removeCallbacks(retryHid)
        window.decorView.removeCallbacks(hidTimeout)
        clearHidRegistrationTimer()
        if (Build.VERSION.SDK_INT >= 28) session?.close()
        session = null
        ready = false
        connection = PhonePadConnectionState()
        peer = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        foreground = true
        if (receiver) {
            PhonePadLan.attach(this, sink = receiverRemotePad::update)
        }
        val activeLan = lanClient
        val savedCode = lanSessionCode
        if (activeLan != null && !activeLan.isAlive && !savedCode.isNullOrBlank()) {
            connectLan(savedCode, lanSessionAddress, discoveryFallback = true)
        } else if (activeLan != null) {
            if (lanState != PhonePadWifiState.CONNECTED && multicastLock?.isHeld != true) {
                multicastLock = holdMulticastLock()
            }
            activeLan.wake()
        }
        if (lanState == PhonePadWifiState.CONNECTED || connection.connected) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= 28) session?.setForeground(true)
        scheduleHidTimeout()
        scheduleHidRetry()
        waitForHost()
        if (receiver && method == PhonePadConnectionMethod.BLUETOOTH) {
            refreshWaitingPhones()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onPause() {
        if (receiver) {
            PhonePadLan.detach(this)
            receiverRemotePad.clear()
        }
        lanClient?.neutral()
        foreground = false
        if (Build.VERSION.SDK_INT >= 28) {
            session?.neutral()
            session?.setForeground(false)
        }
        window.decorView.removeCallbacks(retryHid)
        window.decorView.removeCallbacks(hidTimeout)
        pauseHidRegistrationTimer()
        super.onPause()
    }

    override fun onDestroy() {
        lanClient?.close()
        multicastLock?.let { if (it.isHeld) it.release() }
        multicastLock = null
        closeHidSession()
        receiver = false
        updateReceiverRegistration()
        super.onDestroy()
    }

    @Composable
    private fun WaitingPhones() {
        val shape = RoundedCornerShape(12.dp)
        LaunchedEffect(Unit) { refreshWaitingPhones() }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.pad_waiting_title),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = ::refreshWaitingPhones, modifier = Modifier.tvFocus(shape)) {
                    Text(stringResource(R.string.pad_refresh_devices))
                }
            }
            if (waiting.isEmpty()) {
                Text(
                    stringResource(if (waitingScanned) R.string.pad_waiting_empty else R.string.pad_wait),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                for (device in waiting) {
                    Surface(
                        onClick = { connectReceiverPhone() },
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth().tvFocus(shape)
                    ) {
                        Text(
                            deviceLabel(device) ?: device.address,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = ::requestAccessories,
                shape = shape,
                modifier = Modifier.fillMaxWidth().tvFocus(shape)
            ) {
                Text(stringResource(R.string.pad_pair_new))
            }
        }
    }

    @Composable
    private fun LanPairing() {
        val store = remember { (application as RetrobitApplication).container.settingsRepository }
        val prefs by store.settings.collectAsState(initial = SettingsData())
        var code by remember { mutableStateOf("") }
        DisposableEffect(Unit) {
            val browser = PhonePadDiscovery.Browser(this@PhonePadActivity) { hosts ->
                discoveredHosts = hosts
                if (selectedHostAddress.isBlank() && hosts.size == 1) {
                    selectedHostAddress = hosts.first().hostAddress
                }
            }
            onDispose { browser.close() }
        }
        if (prefs.phonePadLastHost.isNotBlank() && prefs.phonePadLastCode.isNotBlank()) {
            Button(
                onClick = { connectLan(prefs.phonePadLastCode, prefs.phonePadLastHost, discoveryFallback = true) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.pad_quick_reconnect, prefs.phonePadLastHost))
            }
        }
        if (discoveredHosts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.pad_discovered_tvs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    discoveredHosts.forEach { host ->
                        val chosen = selectedHostAddress == host.hostAddress
                        FilterChip(
                            selected = chosen,
                            onClick = { selectedHostAddress = if (chosen) "" else host.hostAddress },
                            label = { Text("${host.serviceName} (${host.hostAddress})") }
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.take(64) },
            label = { Text(stringResource(R.string.pad_lan_code)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters
            )
        )
        Button(
            enabled = PhonePadQr.key(code) != null,
            onClick = { connectLan(code, selectedHostAddress, discoveryFallback = true) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.pad_lan_join))
        }
    }

    private fun vibrateRemoteRumble(weak: Int, strong: Int) {
        val amp = maxOf(weak, strong).coerceIn(0, 255)
        if (amp <= 0) return
        val vibrator: android.os.Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(android.os.Vibrator::class.java)
        }
        if (vibrator != null && runCatching { vibrator.hasVibrator() }.getOrDefault(false)) {
            runCatching {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(45L, amp.coerceIn(1, 255)))
            }
        }
    }

    private fun connectLan(code: String, address: String, discoveryFallback: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 28) closeHidSession()
        sender = false
        returnToLanPairing()
        lanSessionCode = code
        lanSessionAddress = address
        lanSessionFallback = discoveryFallback
        lanError = false
        lanQrError = false
        lanQuality = null
        lanState = PhonePadWifiState.SEARCHING
        multicastLock = holdMulticastLock()
        lanClient = runCatching {
            PhonePadLan.Client(
                code = code,
                address = address,
                discoveryFallback = discoveryFallback,
                onError = {
                    lanClient?.close()
                    lanClient = null
                    lanState = PhonePadWifiState.IDLE
                    lanError = true
                },
                onQuality = { q -> lanQuality = q },
                onRumble = { weak, strong -> vibrateRemoteRumble(weak, strong) },
                onUnicastLocked = { resolvedIp ->
                    lanSessionAddress = resolvedIp
                    // Release Wi-Fi multicast lock once unicast host endpoint is known to save battery.
                    releaseMulticastLock()
                    lifecycleScope.launch {
                        (application as RetrobitApplication).container.settingsRepository
                            .setPhonePadLastSession(resolvedIp, code)
                    }
                }
            ) { connected, layout ->
                if (!connected && lanState == PhonePadWifiState.CONNECTED) lanClient?.neutral()
                lanState = lanState.onAck(connected)
                if (connected) {
                    lanLayout = layout
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    hideSystemBars()
                } else {
                    lanQuality = null
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    if (foreground && multicastLock?.isHeld != true) {
                        multicastLock = holdMulticastLock()
                    }
                }
            }
        }.getOrElse {
            lanState = PhonePadWifiState.IDLE
            lanError = true
            null
        }
    }

    private fun holdMulticastLock(): WifiManager.MulticastLock? {
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        val lock = if (Build.VERSION.SDK_INT >= 34) {
            runCatching { wifi.createMulticastLock("retrobit-pad") }.getOrNull()
        } else {
            runCatching {
                WifiManager::class.java.getMethod("createMulticastLock", String::class.java)
                    .invoke(wifi, "retrobit-pad") as? WifiManager.MulticastLock
            }.getOrNull()
        }
        return runCatching { lock?.also { if (!it.isHeld) it.acquire() } }
            .getOrElse {
                Log.w("PhonePad", "Could not acquire Wi-Fi multicast lock", it)
                null
            }
    }

    private fun releaseMulticastLock() {
        multicastLock?.let { if (it.isHeld) runCatching { it.release() } }
        multicastLock = null
    }

    private fun returnToLanPairing() {
        lanClient?.neutral()
        lanClient?.close()
        lanClient = null
        lanSessionCode = null
        lanSessionAddress = ""
        lanSessionFallback = false
        releaseMulticastLock()
        lanState = PhonePadWifiState.IDLE
        lanLayout = ""
        lanPairing = true
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun disconnectSender() {
        lanClient?.neutral()
        lanClient?.close()
        lanClient = null
        if (Build.VERSION.SDK_INT >= 28) session?.neutral()
        closeHidSession()
        finish()
    }

    @Composable
    private fun PadStepsCard(stepsText: String) {
        val lines = remember(stepsText) {
            stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            lines.forEachIndexed { idx, line ->
                val clean = line.replaceFirst(Regex("^\\d+[.)]\\s*"), "")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            (idx + 1).toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Text(
                        clean,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    @Composable
    private fun Controls(prefs: SettingsData) {
        var lastBack by remember { mutableStateOf(0L) }
        BackHandler {
            val now = android.os.SystemClock.elapsedRealtime()
            if (lastBack != 0L && now - lastBack < 2000L) disconnectSender()
            else {
                lastBack = now
                android.widget.Toast.makeText(this, R.string.pad_back_again, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        if (!receiver) {
            LaunchedEffect(Unit) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
            }
            DisposableEffect(Unit) {
                onDispose { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            }
        }
        val device = if (lanClient == null) peer else null
        val hid: PhonePadOutput? = lanClient ?: session
        var console by rememberSaveable(device) { mutableStateOf("") }
        var variant by rememberSaveable(device) { mutableStateOf("") }
        var menuFallback by rememberSaveable(device) { mutableStateOf(false) }
        DisposableEffect(device, hid) {
            if (Build.VERSION.SDK_INT >= 28 && device != null && hid is PhoneHid) {
                val link = PhoneConsoleLink.follow(device) { id, ext ->
                    if (id != console || ext != variant) {
                        hid.neutral()
                        // Keep the user's fallback until the host actually changes its layout.
                        menuFallback = false
                        console = id
                        variant = ext
                    }
                }
                onDispose { link.close(); hid.neutral() }
            } else {
                onDispose {}
            }
        }
        LaunchedEffect(lanLayout) {
            if (lanClient != null) {
                hid?.neutral()
                console = lanLayout.substringBefore('/')
                variant = lanLayout.substringAfter('/', "")
                menuFallback = false
            }
        }
        val navigation = console.isEmpty() || menuFallback
        val id = if (navigation) "generic" else console
        val config = LocalConfiguration.current
        val portrait = config.screenHeightDp > config.screenWidthDp
        key(device, hid, id, variant, navigation, portrait) {
            val inputEnabled = lanState == PhonePadWifiState.CONNECTED || connection.connected
            PadLayoutControls(prefs, hid, id, variant, navigation, portrait,
                console.isNotEmpty(), menuFallback, inputEnabled) {
                hid?.neutral()
                menuFallback = !menuFallback
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun PadLayoutControls(
        prefs: SettingsData, hid: PhonePadOutput?, id: String, variant: String, navigation: Boolean,
        portrait: Boolean, canSwitch: Boolean, menuFallback: Boolean, inputEnabled: Boolean,
        switchLayout: () -> Unit
    ) {
        val store = (application as RetrobitApplication).container.settingsRepository
        val scope = rememberCoroutineScope()
        val saved = prefs.phonePadLayout(id, variant, navigation, portrait)
        var editor by remember { mutableStateOf<PhonePadLayoutEditor?>(null) }
        var selected by remember { mutableStateOf<String?>(null) }
        var dragging by remember { mutableStateOf(emptyMap<String, String>()) }
        var saving by remember { mutableStateOf(false) }
        var saveFailed by remember { mutableStateOf(false) }
        val editing = editor != null
        val layout = editor?.draft ?: saved
        fun cancel() {
            hid?.neutral()
            editor = null
            selected = null
            dragging = emptyMap()
            saveFailed = false
        }
        BackHandler(enabled = editing) { if (!saving) cancel() }
        DisposableEffect(hid, editing, saved, portrait) {
            hid?.neutral()
            onDispose { hid?.neutral() }
        }
        val groupLabels = mapOf(
            TouchElementIds.FACE to R.string.pad_face_group,
            TouchElementIds.LEFT to R.string.pad_left_group,
            TouchElementIds.RIGHT to R.string.pad_right_group,
            TouchElementIds.CENTER to R.string.pad_center_group
        )
        val groups = touchPadGroups(id, "pad.$variant")
        Column(Modifier.fillMaxSize().background(Color(0xFF171C24)).displayCutoutPadding()) {
            if (!editing) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (navigation) stringResource(R.string.pad_menu_controls)
                                else ConsoleCatalog.get(id)?.shortName ?: "RETROBIT",
                                color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            lanQuality?.let { q ->
                                val qColor = when (q.level) {
                                    PhonePadQuality.Level.EXCELLENT -> Color(0xFF4ADE80)
                                    PhonePadQuality.Level.GOOD -> Color(0xFF38BDF8)
                                    PhonePadQuality.Level.FAIR -> Color(0xFFFACC15)
                                    PhonePadQuality.Level.POOR -> Color(0xFFF87171)
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = qColor.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        "${q.rttMs} ms",
                                        color = qColor,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(stringResource(R.string.pad_hold_hint), color = Color.LightGray,
                            style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    @Composable
                    fun HoldButton(label: String, action: () -> Unit) {
                        Text(label, color = Color.White, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .border(1.dp, Color.LightGray, RoundedCornerShape(50))
                                .semantics { role = Role.Button }
                                .combinedClickable(
                                    onClick = {
                                        android.widget.Toast.makeText(this@PhonePadActivity,
                                            R.string.pad_hold_hint, android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    onLongClick = action
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                    HoldButton(stringResource(R.string.pad_disconnect), ::disconnectSender)
                    HoldButton(stringResource(R.string.pad_edit_layout)) {
                        hid?.neutral()
                        editor = PhonePadLayoutEditor(saved)
                        selected = null
                        saveFailed = false
                    }
                    if (canSwitch) HoldButton(stringResource(if (menuFallback) R.string.pad_game_controls else R.string.pad_menu_controls)) { switchLayout() }
                    HoldButton(stringResource(if (prefs.touchHaptics) R.string.pad_haptic_on else R.string.pad_haptic_off)) {
                        scope.launch { store.setTouchHaptics(!prefs.touchHaptics) }
                    }
                    if (!navigation) HoldButton(stringResource(if (prefs.phonePadFloatingDpad) R.string.pad_float_on else R.string.pad_float_off)) {
                        scope.launch { store.setPhonePadFloatingDpad(!prefs.phonePadFloatingDpad) }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !saving, onClick = {
                        val draft = editor ?: return@Button
                        saving = true
                        saveFailed = false
                        hid?.neutral()
                        scope.launch {
                            try {
                                store.setPhonePadLayout(id, variant, navigation, portrait, draft.finish(save = true))
                                cancel()
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                saveFailed = true
                            } finally {
                                saving = false
                            }
                        }
                    }) { Text(stringResource(R.string.pad_save_layout)) }
                    TextButton(enabled = !saving, onClick = ::cancel) { Text(stringResource(R.string.pad_cancel_layout)) }
                    TextButton(enabled = !saving, onClick = {
                        editor = editor?.reset()
                        selected = null
                    }) { Text(stringResource(R.string.pad_reset_layout)) }
                    Text(stringResource(if (saveFailed) R.string.pad_save_failed else R.string.pad_edit_hint),
                        color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val sel = selected
                    val name = when {
                        sel == null -> stringResource(R.string.pad_all_controls)
                        sel == TouchElementIds.DPAD -> stringResource(R.string.pad_direction_control)
                        sel == TouchElementIds.STICK -> stringResource(R.string.pad_left_stick)
                        sel == TouchElementIds.RIGHT_STICK -> stringResource(R.string.pad_right_stick)
                        sel == TouchElementIds.MENU -> "≡"
                        groupLabels.containsKey(sel) -> stringResource(groupLabels[sel] ?: R.string.pad_all_controls)
                        else -> when (val label = sel.substringAfter('.')) {
                            "ps_triangle" -> "△"
                            "ps_circle" -> "○"
                            "ps_cross" -> "×"
                            "ps_square" -> "□"
                            else -> label
                        }
                    }
                    val sizeLabel = stringResource(R.string.pad_control_size, name)
                    Text(sizeLabel, color = Color.White,
                        style = MaterialTheme.typography.labelSmall, maxLines = 2, modifier = Modifier.width(72.dp))
                    Slider(value = if (sel == null) layout.buttonScale else layout.pref(sel).scale,
                        onValueChange = { editor = editor?.resize(sel, it) },
                        valueRange = 0.7f..(if (sel == null) 1.3f else 1.5f),
                        enabled = !saving, modifier = Modifier.width(120.dp).semantics { contentDescription = sizeLabel })
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = sel == null, enabled = !saving, onClick = { selected = null },
                            label = { Text(stringResource(R.string.pad_all_controls)) })
                        groups.values.distinct().forEach { group ->
                            val labelRes = groupLabels[group] ?: R.string.pad_all_controls
                            FilterChip(selected = sel == group, enabled = !saving, onClick = { selected = group },
                                label = { Text(stringResource(labelRes)) })
                        }
                    }
                }
            }
            if (!inputEnabled && !editing) {
                val wifiReconnecting = lanState == PhonePadWifiState.RECONNECTING
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(if (wifiReconnecting) R.string.pad_lan_reconnecting else message),
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        if (wifiReconnecting) {
                            TextButton(onClick = ::returnToLanPairing) {
                                Text(stringResource(R.string.pad_lan_pair_again))
                            }
                        } else {
                            TextButton(onClick = ::retryConnection) { Text(stringResource(R.string.pad_retry)) }
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val w = maxWidth.value
                val h = maxHeight.value
                val edit = if (!editing) null else TouchPadEdit(
                    selected = selected, accent = MaterialTheme.colorScheme.primary,
                    onSelect = { if (!saving) selected = it },
                    onDragStart = { child ->
                        if (!saving) {
                            val target = selected?.takeIf { it == groups[child] } ?: child
                            dragging = dragging + (child to target)
                            selected = target
                        }
                    },
                    onDrag = { child, dx, dy ->
                        if (!saving && w >= 200f && h >= 100f) {
                            val target = dragging[child] ?: child
                            val before = editor ?: return@TouchPadEdit
                            editor = before.copy(draft = remotePadMove(id, "pad.$variant", navigation,
                                w, h, before.draft, target, dx, dy))
                        }
                    }, onDragEnd = { child -> dragging = dragging - child })
                TouchControlsOverlay(view = LocalView.current, consoleId = id, romName = "pad.$variant",
                    sizeSetting = prefs.touchSize, opacitySetting = prefs.touchOpacity,
                    haptics = inputEnabled && !editing && prefs.touchHaptics,
                    hapticsRelease = prefs.touchHapticsRelease,
                    themeSetting = prefs.touchThemeFor(id), sensitivitySetting = prefs.touchSensitivity,
                    onKey = { action, code ->
                        if (inputEnabled && !editing) PhonePadReport.labelForKey(code)?.let { hid?.key(it, action == KeyEvent.ACTION_DOWN) }
                    }, onMotion = { source, x, y ->
                        if (inputEnabled && !editing) hid?.axis(if (source == GLRetroView.MOTION_SOURCE_ANALOG_RIGHT) 1 else 0, x, y)
                    }, portrait = portrait, custom = layout, onMenu = {}, onExit = null,
                    surface = if (navigation) TouchControlSurface.REMOTE_NAVIGATION else TouchControlSurface.REMOTE_GAME,
                    remoteEdit = edit, remoteInputEnabled = inputEnabled,
                    remoteFloatingDpad = prefs.phonePadFloatingDpad)
            }
        }
    }

    private companion object {
        const val STATE_RECEIVER = "phonepad.receiver"
        const val STATE_METHOD = "phonepad.method"
        const val STATE_SENDER = "phonepad.sender"
        const val STATE_REGISTRATION_RETRIES = "phonepad.registrationRetries"
        const val STATE_REGISTRATION_TERMINAL = "phonepad.registrationTerminal"
        const val STATE_MESSAGE = "phonepad.message"
        const val STATE_CONTROLS_VISIBLE = "phonepad.controlsVisible"
        const val STATE_PEER_ADDRESS = "phonepad.peer"
        const val STATE_PEER_DEVICE = "phonepad.peerDevice"
        const val STATE_LAN_CODE = "phonepad.lanCode"
        const val STATE_LAN_ADDRESS = "phonepad.lanAddress"
        const val STATE_LAN_FALLBACK = "phonepad.lanFallback"
    }
}

@RequiresApi(28)
private class PhoneHid(
    private val context: Context,
    val adapter: BluetoothAdapter,
    private val notify: (Boolean, BluetoothDevice?, Int) -> Unit
) : BluetoothProfile.ServiceListener, PhonePadOutput {
    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var closed = false
    private var registered = false
    private var registrationGeneration = 0
    var registrationLost = false
        private set
    val isRegistered: Boolean get() = registered

    fun canRegisterAgain(): Boolean = try {
        (Build.VERSION.SDK_INT < 31 ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) &&
            adapter.isEnabled
    } catch (_: SecurityException) {
        false
    }
    private val pressed = mutableSetOf<String>()
    private val axes = ByteArray(4)

    fun start() {
        try {
            if (!adapter.getProfileProxy(context, this, BluetoothProfile.HID_DEVICE))
                notify(false, null, R.string.pad_unsupported)
        } catch (_: SecurityException) { permissionLost() }
        catch (_: IllegalStateException) { notify(false, null, R.string.pad_bluetooth) }
    }

    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
        if (closed) {
            adapter.closeProfileProxy(profile, proxy)
            return
        }
        hid = proxy as BluetoothHidDevice
        val generation = ++registrationGeneration
        fun current() = !closed && hid === proxy && registrationGeneration == generation
        val sdp = BluetoothHidDeviceAppSdpSettings("Retrobit", "Gamepad", "Retrobit",
            BluetoothHidDevice.SUBCLASS2_GAMEPAD, PhonePadReport.descriptor())
        val callback = object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                if (!current()) return
                registrationLost = phonePadRegistrationLost(
                    this@PhoneHid.registered, registered, canRegisterAgain()
                )
                this@PhoneHid.registered = registered
                Log.i("PhonePad", "transport=hid event=sdp_callback ready=$registered foreground=$foreground")
                if (registered) {
                    val previousHost = host
                    try {
                        val connectedDevices = proxy.connectedDevices
                        val connectedHost = pluggedDevice?.takeIf { it in connectedDevices }
                            ?: previousHost?.takeIf { it in connectedDevices }
                            ?: connectedDevices.singleOrNull()
                        host = connectedHost
                        if (connectedHost != null) markHostConnected(connectedHost) else neutral()
                    } catch (_: SecurityException) {
                        permissionLost()
                        return
                    }
                } else {
                    host = null
                    neutral()
                }
                if (current()) {
                    Log.i("PhonePad", "HID registration=$registered connected=${host != null}")
                    notify(registered, host, when {
                        registered -> R.string.pad_pair_hint
                        registrationLost -> R.string.pad_reconnecting
                        canRegisterAgain() -> R.string.pad_unsupported
                        else -> R.string.pad_bluetooth
                    })
                }
            }
            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                if (!current() || !registered) return
                Log.i("PhonePad", "transport=hid event=host_state state=$state foreground=$foreground")
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        host = device
                        markHostConnected(device)
                        if (current()) notify(true, host, R.string.pad_pair_hint)
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        if (host == null || host == device) {
                            host = null
                            neutral()
                            notify(true, null, R.string.pad_reconnecting)
                        }
                    }
                }
            }
            override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
                if (current() && registered && host == device && type == BluetoothHidDevice.REPORT_TYPE_INPUT &&
                    id.toInt() == PhonePadReport.ID) {
                    try { proxy.replyReport(device, type, id, report()) }
                    catch (_: SecurityException) { permissionLost() }
                }
            }
        }
        try {
            val submitted = proxy.registerApp(sdp, null, null, context.mainExecutor, callback)
            Log.i("PhonePad", "transport=hid event=sdp_request submitted=$submitted")
            if (!submitted) registrationRejected()
        } catch (_: SecurityException) { permissionLost() }
        catch (_: IllegalStateException) {
            Log.w("PhonePad", "HID registration rejected by the Bluetooth stack")
            registrationRejected()
        }
    }

    private fun registrationRejected() {
        registered = false
        host = null
        registrationLost = canRegisterAgain()
        neutral()
        notify(false, null, phonePadRegistrationFailureStatus(registrationLost))
    }

    private fun permissionLost() {
        registrationGeneration++
        registered = false
        registrationLost = false
        host = null
        neutral()
        if (!closed) notify(false, null, R.string.pad_permission)
    }

    override fun onServiceDisconnected(profile: Int) {
        if (closed) return
        registrationGeneration++
        registered = false
        registrationLost = true
        host = null
        neutral()
        Log.w("PhonePad", "HID profile service disconnected")
        notify(false, null, R.string.pad_reconnecting)
    }

    override fun key(label: String, down: Boolean) {
        if (if (down) pressed.add(label) else pressed.remove(label)) send()
    }
    private fun report() = PhonePadReport.encode(pressed, axes)
    override fun axis(index: Int, x: Float, y: Float) {
        val horizontal = (x * 127).toInt().toByte()
        val vertical = (y * 127).toInt().toByte()
        if (axes[index * 2] == horizontal && axes[index * 2 + 1] == vertical) return
        axes[index * 2] = horizontal
        axes[index * 2 + 1] = vertical
        send()
    }
    private val pending = java.util.ArrayDeque<ByteArray>()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val retry = Runnable { flush() }
    private var reportRetries = 0
    private var reportReadyAt = 0L
    private var foreground = true
    fun setForeground(value: Boolean) {
        if (foreground != value) {
            Log.i("PhonePad", "transport=hid event=visibility foreground=$value registered=$registered")
        }
        foreground = value
        if (value) flush() else handler.removeCallbacks(retry)
    }
    private fun markHostConnected(device: BluetoothDevice) {
        host = device
        // Some Samsung stacks report CONNECTED before the interrupt L2CAP CID is usable.
        reportReadyAt = SystemClock.uptimeMillis() + PHONE_PAD_REPORT_WARMUP_MILLIS
        neutral()
    }
    private fun send() {
        if (host == null) return
        // Bound latency after a stalled transport. The newest full report reconciles every key.
        if (pending.size >= 16) pending.clear()
        pending.addLast(report())
        flush()
    }
    private fun reportFailed(device: BluetoothDevice) {
        val hostState = if (!closed && foreground && !phonePadReportRetryAllowed(reportRetries)) {
            val proxy = hid
            when {
                proxy == null -> PhonePadReportHostState.DISCONNECTED
                else -> try {
                    phonePadReportHostState(proxy.getConnectionState(device))
                } catch (_: SecurityException) {
                    permissionLost()
                    return
                } catch (_: IllegalStateException) {
                    PhonePadReportHostState.UNKNOWN
                }
            }
        } else PhonePadReportHostState.UNKNOWN
        when (phonePadReportFailureAction(reportRetries, foreground, closed, hostState)) {
            PhonePadReportFailureAction.IGNORE -> Unit
            PhonePadReportFailureAction.WAIT_FOR_RESUME -> handler.removeCallbacks(retry)
            PhonePadReportFailureAction.RETRY -> {
                reportRetries++
                handler.postDelayed(retry, 16)
            }
            PhonePadReportFailureAction.DISCONNECTED -> {
                resetInput()
                host = null
                notify(true, null, R.string.pad_connect_failed)
            }
            PhonePadReportFailureAction.KEEP_CONNECTED -> {
                resetInput()
                Log.w("PhonePad", "HID reports stalled while the host remains connected")
            }
        }
    }
    private fun flush() {
        handler.removeCallbacks(retry)
        if (!registered || (!foreground && !closed)) return
        val device = host ?: return
        val warmupRemaining = phonePadReportWarmupRemaining(reportReadyAt, SystemClock.uptimeMillis())
        if (warmupRemaining > 0L) {
            if (!closed) handler.postDelayed(retry, warmupRemaining)
            return
        }
        try {
            while (pending.isNotEmpty()) {
                if (hid?.sendReport(device, PhonePadReport.ID, pending.first) != true) {
                    reportFailed(device)
                    return
                }
                pending.removeFirst()
                reportRetries = 0
            }
        } catch (_: SecurityException) { permissionLost() }
        catch (_: IllegalStateException) {
            Log.w("PhonePad", "HID report rejected by the Bluetooth stack")
            reportFailed(device)
        }
    }
    private fun resetInput() {
        handler.removeCallbacks(retry)
        pending.clear()
        reportRetries = 0
        pressed.clear()
        axes.fill(0)
    }

    override fun neutral() {
        resetInput()
        send()
    }
    fun close() {
        closed = true
        neutral()
        hid?.let { proxy ->
            try {
                host?.let { proxy.disconnect(it) }
                proxy.unregisterApp()
            } catch (_: SecurityException) { permissionLost() }
            catch (_: IllegalStateException) { Log.w("PhonePad", "HID profile already closed") }
            finally { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy) }
        }
        hid = null
        host = null
    }
}
