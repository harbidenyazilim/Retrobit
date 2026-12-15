package com.retrobit.app.ui.player

import android.content.Context
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Drives physical gamepad rumble (InputDevice.vibratorManager on API 31+, legacy vibrator fallback)
 * and forwards rumble intensities to Wi-Fi PhonePad clients.
 */
class RumbleController(
    private val context: Context,
    private val onRemoteRumble: (port: Int, weak: Float, strong: Float) -> Unit = { _, _, _ -> }
) {
    @Volatile var enabled: Boolean = true
    @Volatile var strengthScale: Float = 1.0f

    private var lastApplied = mutableMapOf<Int, Pair<Int, Int>>()

    fun applyRumble(
        port: Int,
        weak: Float,
        strong: Float,
        deviceForPort: (Int) -> InputDevice?,
        isRemotePort: (Int) -> Boolean,
        fallbackToPhone: Boolean = false
    ) {
        if (!enabled || strengthScale <= 0.01f) {
            stopPort(port, deviceForPort, isRemotePort)
            return
        }
        val scaledWeak = (weak * strengthScale).coerceIn(0f, 1f)
        val scaledStrong = (strong * strengthScale).coerceIn(0f, 1f)
        val wByte = (scaledWeak * 255f).roundToInt().coerceIn(0, 255)
        val sByte = (scaledStrong * 255f).roundToInt().coerceIn(0, 255)
        if (lastApplied[port] == (wByte to sByte)) return
        lastApplied[port] = wByte to sByte

        if (isRemotePort(port)) {
            onRemoteRumble(port, scaledWeak, scaledStrong)
            return
        }

        val device = deviceForPort(port)
        val handledByPad = device != null && vibrateInputDevice(device, wByte, sByte)
        if (!handledByPad && fallbackToPhone && port == 0) {
            vibratePhoneFallback(maxOf(wByte, sByte))
        }
    }

    fun testVibrateDevice(device: InputDevice?): Boolean {
        if (device != null && vibrateInputDevice(device, 200, 255, durationMs = 280L)) return true
        vibratePhoneFallback(200, durationMs = 180L)
        return false
    }

    /** Returns true if [device] (or a sibling HID node of the same controller) exposes a vibrator. */
    fun hasDeviceRumble(device: InputDevice?): Boolean {
        if (device == null) return false
        return candidateRumbleDevices(device).any { candidate ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = runCatching { candidate.vibratorManager }.getOrNull()
                val hasIds = vm?.let { runCatching { it.vibratorIds.isNotEmpty() }.getOrDefault(false) } == true
                val hasDef = vm?.let { runCatching { it.defaultVibrator.hasVibrator() }.getOrDefault(false) } == true
                if (hasIds || hasDef) return@any true
            }
            @Suppress("DEPRECATION")
            runCatching { candidate.vibrator.hasVibrator() }.getOrDefault(false)
        }
    }

    fun stopAll(deviceForPort: (Int) -> InputDevice?, isRemotePort: (Int) -> Boolean) {
        for (port in 0 until ControllerPorts.MAX_PORTS) {
            stopPort(port, deviceForPort, isRemotePort)
        }
        lastApplied.clear()
    }

    private fun stopPort(port: Int, deviceForPort: (Int) -> InputDevice?, isRemotePort: (Int) -> Boolean) {
        if (lastApplied.remove(port) == null) return
        if (isRemotePort(port)) {
            onRemoteRumble(port, 0f, 0f)
        } else {
            deviceForPort(port)?.let { cancelInputDevice(it) }
        }
    }

    /**
     * Some Bluetooth/USB controllers (notably 8BitDo in X-Input / Switch / DualSense modes) expose
     * force-feedback on a sibling evdev InputDevice sharing the same vendorId & productId.
     */
    private fun candidateRumbleDevices(device: InputDevice): List<InputDevice> {
        val list = mutableListOf(device)
        val vid = device.vendorId
        val pid = device.productId
        if (vid > 0 && pid > 0) {
            runCatching {
                InputDevice.getDeviceIds().forEach { id ->
                    if (id == device.id) return@forEach
                    val other = InputDevice.getDevice(id) ?: return@forEach
                    if (other.vendorId == vid && other.productId == pid) list += other
                }
            }
        }
        return list
    }

    private fun buildOneShot(vibrator: Vibrator?, durationMs: Long, amp: Int): VibrationEffect {
        val supportsAmp = vibrator?.let { runCatching { it.hasAmplitudeControl() }.getOrDefault(false) } == true
        val effectiveAmp = if (supportsAmp) amp.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
        return VibrationEffect.createOneShot(durationMs, effectiveAmp)
    }

    private fun vibrateSingleVibrator(vibrator: Vibrator, durationMs: Long, amp: Int): Boolean {
        if (!runCatching { vibrator.hasVibrator() }.getOrDefault(false)) return false
        if (amp <= 0) {
            runCatching { vibrator.cancel() }
            return true
        }
        val effect = buildOneShot(vibrator, durationMs, amp)
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_MEDIA)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                vibrator.vibrate(effect)
            }
            true
        }.getOrDefault(false)
    }

    private fun vibrateInputDevice(device: InputDevice, weak: Int, strong: Int, durationMs: Long = 450L): Boolean {
        val amp = maxOf(weak, strong)
        for (target in candidateRumbleDevices(device)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = runCatching { target.vibratorManager }.getOrNull()
                if (vm != null) {
                    val ids = runCatching { vm.vibratorIds }.getOrNull() ?: IntArray(0)
                    if (ids.isNotEmpty()) {
                        if (amp <= 0) {
                            runCatching { vm.cancel() }
                            return true
                        }
                        val ok = runCatching {
                            val combined = if (ids.size >= 2) {
                                val builder = CombinedVibration.startParallel()
                                var added = false
                                val v0 = runCatching { vm.getVibrator(ids[0]) }.getOrNull()
                                val v1 = runCatching { vm.getVibrator(ids[1]) }.getOrNull()
                                if (strong > 0) {
                                    builder.addVibrator(ids[0], buildOneShot(v0, durationMs, strong))
                                    added = true
                                }
                                if (weak > 0) {
                                    builder.addVibrator(ids[1], buildOneShot(v1, durationMs, weak))
                                    added = true
                                }
                                if (!added) {
                                    builder.addVibrator(ids[0], buildOneShot(v0, durationMs, amp))
                                }
                                builder.combine()
                            } else {
                                val v0 = runCatching { vm.getVibrator(ids[0]) }.getOrNull()
                                CombinedVibration.createParallel(buildOneShot(v0, durationMs, amp))
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val attrs = VibrationAttributes.Builder()
                                    .setUsage(VibrationAttributes.USAGE_MEDIA)
                                    .build()
                                vm.vibrate(combined, attrs)
                            } else {
                                vm.vibrate(combined)
                            }
                            true
                        }.getOrDefault(false)
                        if (ok) return true
                    }
                    // Fallback 1 on API 31+: vm.defaultVibrator (many 8BitDo/BT pads expose defaultVibrator
                    // even when vibratorIds is empty or CombinedVibration fails).
                    val defVib = runCatching { vm.defaultVibrator }.getOrNull()
                    if (defVib != null && vibrateSingleVibrator(defVib, durationMs, amp)) {
                        return true
                    }
                }
            }
            // Fallback 2: legacy InputDevice.vibrator (still works on several BT HID stacks on Android 12-15).
            @Suppress("DEPRECATION")
            val legacy = runCatching { target.vibrator }.getOrNull()
            if (legacy != null && vibrateSingleVibrator(legacy, durationMs, amp)) {
                return true
            }
        }
        return false
    }

    private fun cancelInputDevice(device: InputDevice) {
        for (target in candidateRumbleDevices(device)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { target.vibratorManager.cancel() }
                runCatching { target.vibratorManager.defaultVibrator.cancel() }
            }
            @Suppress("DEPRECATION")
            runCatching { target.vibrator.cancel() }
        }
    }

    private fun vibratePhoneFallback(amp: Int, durationMs: Long = 120L) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !runCatching { vibrator.hasVibrator() }.getOrDefault(false)) return
        if (amp <= 0) {
            runCatching { vibrator.cancel() }
            return
        }
        runCatching { vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amp.coerceIn(1, 255))) }
    }
}

/**
 * Autofire oscillator for buttons enabled in [turboKeys]. Integrates with ref-counted core input
 * so releasing a held turbo key or pausing the game always emits a clean UP edge with zero stuck keys.
 */
class TurboEngine(
    private val scope: CoroutineScope,
    private val onPulse: (port: Int, keyCode: Int, pressed: Boolean) -> Unit
) {
    @Volatile var rateHz: Int = 10
    @Volatile var turboKeys: Set<Int> = emptySet()

    private val active = linkedMapOf<Pair<Int, Int>, Boolean>() // (port, keyCode) -> currentHigh
    private var job: Job? = null

    fun isTurboKey(keyCode: Int): Boolean = keyCode in turboKeys

    /** Returns true if TurboEngine intercepted this key event. */
    @Synchronized
    fun onKey(port: Int, keyCode: Int, pressed: Boolean): Boolean {
        if (keyCode !in turboKeys && (port to keyCode) !in active) return false
        val target = port to keyCode
        if (pressed) {
            if (target in active) return true
            active[target] = true
            onPulse(port, keyCode, true)
            ensureRunning()
        } else {
            val wasHigh = active.remove(target) ?: return false
            if (wasHigh) onPulse(port, keyCode, false)
            if (active.isEmpty()) stopLoop()
        }
        return true
    }

    @Synchronized
    fun releasePort(port: Int) {
        val toDrop = active.keys.filter { it.first == port }
        for (target in toDrop) {
            if (active.remove(target) == true) {
                onPulse(target.first, target.second, false)
            }
        }
        if (active.isEmpty()) stopLoop()
    }

    @Synchronized
    fun clear() {
        val snapshot = active.entries.toList()
        active.clear()
        stopLoop()
        for ((target, wasHigh) in snapshot) {
            if (wasHigh) onPulse(target.first, target.second, false)
        }
    }

    private fun ensureRunning() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                val halfPeriodMs = (500L / rateHz.coerceIn(4, 25)).coerceAtLeast(20L)
                delay(halfPeriodMs)
                tick()
            }
        }
    }

    @Synchronized
    private fun tick() {
        if (active.isEmpty()) {
            stopLoop()
            return
        }
        for (target in active.keys.toList()) {
            val next = !(active[target] ?: false)
            active[target] = next
            onPulse(target.first, target.second, next)
        }
    }

    private fun stopLoop() {
        job?.cancel()
        job = null
    }
}
