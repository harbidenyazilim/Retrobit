package com.retrobit.app.ui.screens

import android.view.KeyEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import android.graphics.Bitmap
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.retrobit.app.R
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.components.deviceLayout
import com.retrobit.app.ui.components.tvFocus
import java.net.Inet4Address
import kotlin.math.floor

internal object PhonePadQr {
    private const val LEGACY_PREFIX = "retrobit:phonepad:v1:"
    private const val ADDRESS_PREFIX = "retrobit:phonepad:v2:"
    private val hex = Regex("[0-9a-fA-F]{32}")
    private val ipv4 = Regex("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}")
    data class Ticket(val code: String, val address: String? = null)

    fun key(code: String): String? = code.trim().replace("-", "").takeIf(hex::matches)?.lowercase()
        ?: PhonePadShortCode.expand(code)
    fun parse(payload: String): Ticket? = when {
        payload.startsWith(LEGACY_PREFIX) ->
            payload.removePrefix(LEGACY_PREFIX).takeIf(hex::matches)?.let { Ticket(it.lowercase()) }
        payload.startsWith(ADDRESS_PREFIX) -> {
            val parts = payload.removePrefix(ADDRESS_PREFIX).split(':', limit = 2)
            val address = parts.getOrNull(1)?.takeIf(::isLocalAddress)
            parts[0].takeIf(hex::matches)?.let { code -> address?.let { Ticket(code.lowercase(), it) } }
        }
        else -> null
    }

    private fun isLocalAddress(address: String): Boolean {
        if (!ipv4.matches(address)) return false
        val octets = address.split('.').map(String::toInt)
        if (octets.any { it > 255 }) return false
        val (first, second) = octets
        return first == 10 || (first == 172 && second in 16..31) ||
            (first == 192 && second == 168) || (first == 169 && second == 254) ||
            (first == 100 && second in 64..127)
    }

    fun localAddress(context: Context): String? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val network = manager.activeNetwork ?: return null
        val capabilities = manager.getNetworkCapabilities(network) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return null
        return manager.getLinkProperties(network)?.linkAddresses
            ?.mapNotNull { (it.address as? Inet4Address)?.hostAddress }
            ?.firstOrNull(::isLocalAddress)
    }

    fun matrix(code: String, address: String? = null): com.google.zxing.common.BitMatrix {
        val normalizedCode = requireNotNull(key(code))
        val directAddress = address?.takeIf(::isLocalAddress)
        val payload = if (directAddress == null) LEGACY_PREFIX + normalizedCode
            else "$ADDRESS_PREFIX$normalizedCode:$directAddress"
        return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 1, 1)
    }

    fun read(bitmap: Bitmap): Ticket? {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        return parse(QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)
    }
}

@Composable
internal fun PhonePadPairingDialog() {
    val code = PhonePadLobby.code ?: return
    val shortCode = PhonePadLobby.shortCode ?: return
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!PhonePadLobby.showCode || lifecycle != Lifecycle.State.RESUMED) return
    val context = LocalContext.current
    val settings by (context.applicationContext as RetrobitApplication).container.settingsRepository.settings
        .collectAsState(initial = SettingsData())
    val address = remember(context, code) { PhonePadQr.localAddress(context) }
    var install by remember { mutableStateOf(false) }
    val pairLabel = stringResource(R.string.pad_lan_qr_scan)
    DisposableEffect(code) {
        val advertiser = PhonePadDiscovery.Advertiser(context, "Retrobit ${android.os.Build.MODEL}")
        onDispose { advertiser.close() }
    }
    val count = PhonePadLan.peerSeats.count { it.value }
    AlertDialog(
        onDismissRequest = { PhonePadLobby.showCode = false },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painterResource(R.drawable.ic_phone_pad), null, Modifier.size(28.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.primary)
                )
                Text(stringResource(R.string.pad_title), fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (count > 0) Color(0xFF4ADE80).copy(alpha = 0.2f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        if (count > 0) pluralStringResource(R.plurals.pad_lan_connected_count, count, count)
                        else stringResource(R.string.pad_waiting_phone),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (count > 0) Color(0xFF4ADE80) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(176.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (install) {
                        Image(painterResource(R.drawable.pad_play_qr), stringResource(R.string.pad_play), Modifier.fillMaxSize())
                    } else {
                        val matrix = remember(code, address) { PhonePadQr.matrix(code, address) }
                        Canvas(Modifier.fillMaxSize().semantics { contentDescription = pairLabel }) {
                            drawRect(Color.White)
                            val module = floor(size.minDimension / matrix.width)
                            val start = Offset((size.width - module * matrix.width) / 2, (size.height - module * matrix.height) / 2)
                            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                                if (matrix[x, y]) drawRect(Color.Black,
                                    start + Offset(x * module, y * module), Size(module, module))
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(if (install) R.string.pad_steps else R.string.pad_qr_compact_steps),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (!install) {
                        Text(
                            stringResource(R.string.pad_short_code, shortCode.chunked(4).joinToString("-")),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(stringResource(R.string.pad_hotspot_hint), style = MaterialTheme.typography.labelSmall)
                        PhonePadLan.peerSeats.filterValues { it }.keys.sorted().forEach { seat ->
                            Text(stringResource(R.string.pad_lan_connected_seat, seat + 1),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(onClick = { install = !install }, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.tvFocus()) {
                        Text(stringResource(if (install) R.string.pad_lan_qr_scan else R.string.pad_play))
                    }
                    TextButton(onClick = {
                        PhonePadLobby.showCode = false
                        context.startActivity(android.content.Intent(context, PhonePadActivity::class.java)
                            .putExtra("role", "bluetooth_receiver")
                            .putExtra("method", "bluetooth")
                            .putExtra("layout_mode", settings.layoutMode))
                    }, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.tvFocus()) {
                        Text(stringResource(R.string.pad_bluetooth_experimental))
                    }
                }
            }
        },
        confirmButton = {
            PhonePadCloseButton()
        },
        dismissButton = {
            TextButton(onClick = PhonePadLobby::stop, modifier = Modifier.tvFocus()) { Text(stringResource(R.string.pad_lan_stop)) }
        }
    )
}


@Composable
private fun PhonePadCloseButton() {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val view = LocalView.current
    DisposableEffect(view) {
        val window = generateSequence(view.parent) { it.parent }
            .filterIsInstance<DialogWindowProvider>()
            .firstOrNull()
            ?.window
        val handler: (KeyEvent) -> Unit = { event ->
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_2, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) PhonePadLobby.showCode = false
                }
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    val mapped = if (event.keyCode == KeyEvent.KEYCODE_BUTTON_A || event.keyCode == KeyEvent.KEYCODE_BUTTON_1) {
                        com.retrobit.app.ui.components.GamepadInput.remap(event, KeyEvent.KEYCODE_DPAD_CENTER)
                    } else event
                    val handled = window?.decorView?.dispatchKeyEvent(mapped) ?: false
                    if (!handled && event.action == KeyEvent.ACTION_UP && !event.isCanceled) PhonePadLobby.showCode = false
                }
                else -> {
                    window?.decorView?.dispatchKeyEvent(event)
                }
            }
        }
        PhonePadLobby.dialogKey = handler
        onDispose { if (PhonePadLobby.dialogKey === handler) PhonePadLobby.dialogKey = null }
    }
    LaunchedEffect(Unit) {
        withFrameMillis { }
        runCatching { focus.requestFocus() }
    }
    TextButton(modifier = Modifier.focusRequester(focus).tvFocus(), onClick = { PhonePadLobby.showCode = false }) {
        Text(stringResource(android.R.string.ok))
    }
}
