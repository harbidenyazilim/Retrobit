package com.retrobit.app.ui.screens

import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.retrobit.app.ui.components.GamepadInput

internal object PhonePadLobby {
    private var host: PhonePadLan.Host? = null
    var code by mutableStateOf<String?>(null)
        private set
    var showCode by mutableStateOf(false)
    var shortCode by mutableStateOf<String?>(null)
        private set

    var dialogKey: ((KeyEvent) -> Unit)? = null
    private val dialogHandlers = mutableListOf<(KeyEvent) -> Unit>()

    fun pushDialogHandler(handler: (KeyEvent) -> Unit) {
        dialogHandlers.removeAll { it === handler }
        dialogHandlers.add(handler)
    }

    fun popDialogHandler(handler: (KeyEvent) -> Unit) {
        dialogHandlers.removeAll { it === handler }
    }

    fun activeDialogHandler(): ((KeyEvent) -> Unit)? =
        if (showCode) dialogKey ?: dialogHandlers.lastOrNull()
        else dialogHandlers.lastOrNull()

    val hasActiveDialog: Boolean
        get() = showCode || dialogHandlers.isNotEmpty()

    fun start() {
        if (host == null || host?.isAlive != true) {
            runCatching { host?.close() }
            val secret = PhonePadLan.newCode()
            val short = PhonePadLan.newShortCode()
            host = PhonePadLan.Host(secret, short)
            code = secret
            shortCode = short
        }
        showCode = true
    }

    fun stop() {
        host?.close()
        host = null
        code = null
        shortCode = null
        showCode = false
    }
}

/**
 * Registers the enclosing Compose Dialog window so PhonePad D-pad, A, and B events route directly
 * into the dialog instead of leaking behind it to MainActivity/RetroPlayerActivity.
 */
@Composable
internal fun BindPhonePadDialog(onDismiss: (() -> Unit)? = null) {
    val view = LocalView.current
    val dismissRef by rememberUpdatedState(onDismiss)
    DisposableEffect(view) {
        val window = generateSequence(view.parent) { it.parent }
            .filterIsInstance<DialogWindowProvider>()
            .firstOrNull()
            ?.window
        val handler: (KeyEvent) -> Unit = { event ->
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_2,
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                        val cb = dismissRef
                        if (cb != null) cb()
                        else window?.decorView?.dispatchKeyEvent(GamepadInput.remap(event, KeyEvent.KEYCODE_BACK))
                    }
                }
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1 -> {
                    window?.decorView?.dispatchKeyEvent(GamepadInput.remap(event, KeyEvent.KEYCODE_DPAD_CENTER))
                }
                else -> {
                    window?.decorView?.dispatchKeyEvent(event)
                }
            }
        }
        PhonePadLobby.pushDialogHandler(handler)
        onDispose { PhonePadLobby.popDialogHandler(handler) }
    }
}

/** Converts whole remote reports to the same button edges consumed by Android HID. */
internal class RemotePadInput(
    private val key: (KeyEvent) -> Unit,
    private val axes: (Int, ByteArray, Long) -> Unit = { _, _, _ -> }
) {
    private val held = mutableMapOf<Int, Map<Int, Long>>()
    private var activeTarget: ((KeyEvent) -> Unit)? = null

    private fun releaseAllCanceled(target: (KeyEvent) -> Unit, receivedAt: Long, resetAxes: Boolean) {
        held.forEach { (heldDevice, keysDown) ->
            keysDown.forEach { (code, downTime) ->
                target(
                    KeyEvent(
                        downTime, receivedAt, KeyEvent.ACTION_UP, code, 0, 0,
                        heldDevice, 0, KeyEvent.FLAG_CANCELED, InputDevice.SOURCE_GAMEPAD
                    )
                )
            }
            if (resetAxes) {
                axes(heldDevice, PhonePadReport.encode(emptySet(), ByteArray(4)), receivedAt)
            }
        }
        held.clear()
    }

    fun update(seat: Int, frame: ByteArray, receivedAt: Long) {
        val device = PhonePadLan.deviceId(seat)
        val dialogHandler = PhonePadLobby.activeDialogHandler()
        val modal = dialogHandler != null
        val target: (KeyEvent) -> Unit = dialogHandler ?: key
        val next = PhonePadReport.decode(frame)
        if (target !== activeTarget) {
            // Cancel any held buttons cleanly on dialog open/close so they never fire phantom clicks or Back.
            val priorTarget = activeTarget ?: key
            if (held.isNotEmpty()) {
                releaseAllCanceled(priorTarget, receivedAt, resetAxes = priorTarget === key)
            }
            activeTarget = target
            // Seed currently held buttons on target switch so buttons held across dialog dismissal
            // do not immediately fire a spurious ACTION_DOWN on the underlying screen.
            if (next.isNotEmpty()) {
                held[device] = next.associateWith { receivedAt }
            }
            if (!modal) axes(device, frame, receivedAt)
            return
        }
        val previous = held[device].orEmpty()
        val canceled = PhonePadLan.consumeStaleRelease(seat)
        val upFlags = if (canceled) KeyEvent.FLAG_CANCELED else 0
        (previous.keys - next).forEach {
            target(KeyEvent(previous.getValue(it), receivedAt, KeyEvent.ACTION_UP, it, 0, 0, device, 0, upFlags, InputDevice.SOURCE_GAMEPAD))
        }
        (next - previous.keys).forEach {
            target(KeyEvent(receivedAt, receivedAt, KeyEvent.ACTION_DOWN, it, 0, 0, device, 0, 0, InputDevice.SOURCE_GAMEPAD))
        }
        if (next.isEmpty()) held.remove(device) else held[device] = next.associateWith { previous[it] ?: receivedAt }
        if (!modal) axes(device, frame, receivedAt)
    }

    fun clear() {
        held.clear()
        activeTarget = null
    }

    fun forget(deviceId: Int) {
        held.remove(deviceId)
    }
}
