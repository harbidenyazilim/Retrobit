package com.retrobit.app.ui.components

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.retrobit.app.data.SettingsData
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

object GamepadInput {
    fun bindingId(keyCode: Int, scanCode: Int): String =
        if (scanCode > 0) "s:$scanCode" else "k:$keyCode"

    fun physicalKey(keyCode: Int, scanCode: Int, bindings: Map<String, Int>): Int =
        bindings[bindingId(keyCode, scanCode)] ?: keyCode

    fun canonicalKey(key: Int, isRealPad: Boolean = true): Int = when (key) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_1 -> KeyEvent.KEYCODE_BUTTON_A
        KeyEvent.KEYCODE_BUTTON_2 -> KeyEvent.KEYCODE_BUTTON_B
        KeyEvent.KEYCODE_BUTTON_3, KeyEvent.KEYCODE_BUTTON_C -> KeyEvent.KEYCODE_BUTTON_X
        KeyEvent.KEYCODE_BUTTON_4, KeyEvent.KEYCODE_BUTTON_Z -> KeyEvent.KEYCODE_BUTTON_Y
        KeyEvent.KEYCODE_BUTTON_5 -> KeyEvent.KEYCODE_BUTTON_L1
        KeyEvent.KEYCODE_BUTTON_6 -> KeyEvent.KEYCODE_BUTTON_R1
        KeyEvent.KEYCODE_L -> if (isRealPad) KeyEvent.KEYCODE_BUTTON_L1 else key
        KeyEvent.KEYCODE_R -> if (isRealPad) KeyEvent.KEYCODE_BUTTON_R1 else key
        KeyEvent.KEYCODE_BUTTON_7 -> KeyEvent.KEYCODE_BUTTON_L2
        KeyEvent.KEYCODE_BUTTON_8 -> KeyEvent.KEYCODE_BUTTON_R2
        KeyEvent.KEYCODE_BUTTON_9 -> KeyEvent.KEYCODE_BUTTON_SELECT
        KeyEvent.KEYCODE_BUTTON_10 -> KeyEvent.KEYCODE_BUTTON_START
        KeyEvent.KEYCODE_BUTTON_11 -> KeyEvent.KEYCODE_BUTTON_THUMBL
        KeyEvent.KEYCODE_BUTTON_12 -> KeyEvent.KEYCODE_BUTTON_THUMBR
        else -> key
    }

    fun mappedKey(key: Int, layout: String, custom: Map<Int, Int>): Int {
        val canonical = canonicalKey(key)
        if (layout == SettingsData.GAMEPAD_CUSTOM) {
            return custom[key] ?: custom[canonical] ?: canonical
        }
        val shoulderPartner = when (canonical) {
            KeyEvent.KEYCODE_BUTTON_L1 -> KeyEvent.KEYCODE_BUTTON_R1
            KeyEvent.KEYCODE_BUTTON_R1 -> KeyEvent.KEYCODE_BUTTON_L1
            KeyEvent.KEYCODE_BUTTON_L2 -> KeyEvent.KEYCODE_BUTTON_R2
            KeyEvent.KEYCODE_BUTTON_R2 -> KeyEvent.KEYCODE_BUTTON_L2
            else -> null
        }
        // Shoulder swaps apply on top of Xbox/Nintendo base layouts; arbitrary remaps use GAMEPAD_CUSTOM.
        if (shoulderPartner != null && custom[canonical] == shoulderPartner) {
            return shoulderPartner
        }
        if (layout != SettingsData.GAMEPAD_NINTENDO) return canonical
        return when (canonical) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
            KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
            KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
            else -> canonical
        }
    }

    val swapPairs: List<Pair<Int, Int>> = listOf(
        KeyEvent.KEYCODE_BUTTON_A to KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_X to KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1 to KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_L2 to KeyEvent.KEYCODE_BUTTON_R2
    )

    /** Every standard RetroPad action button available for free user-defined button swapping. */
    val remappableButtons: List<Pair<Int, String>> = listOf(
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
        KeyEvent.KEYCODE_BUTTON_SELECT to "SELECT",
        KeyEvent.KEYCODE_BUTTON_START to "START"
    )

    fun buttonLabel(keyCode: Int): String {
        val c = canonicalKey(keyCode)
        return remappableButtons.firstOrNull { it.first == c }?.second
            ?: KeyEvent.keyCodeToString(c).removePrefix("KEYCODE_BUTTON_")
    }

    /**
     * Swaps the RetroPad targets currently assigned to physical buttons [first] and [second].
     * Guarantees a clean bijection (no two physical buttons accidentally collide) and prunes
     * identity entries so the persisted map stays minimal.
     */
    fun swapButtons(mapping: Map<Int, Int>, first: Int, second: Int): Map<Int, Int> {
        val a = canonicalKey(first)
        val b = canonicalKey(second)
        if (a == b) return mapping
        val result = mapping.toMutableMap()
        val targetA = result[a] ?: a
        val targetB = result[b] ?: b
        if (targetB == a) result.remove(a) else result[a] = targetB
        if (targetA == b) result.remove(b) else result[b] = targetA
        return result
    }

    /** Expands a Nintendo/Xbox base layout into an explicit custom button map for free editing. */
    fun materializeCustomMapping(layout: String, custom: Map<Int, Int>): Map<Int, Int> {
        if (layout == SettingsData.GAMEPAD_CUSTOM) return custom.toMap()
        val out = mutableMapOf<Int, Int>()
        for ((code, _) in remappableButtons) {
            val mapped = mappedKey(code, layout, custom)
            if (mapped != code) out[code] = mapped
        }
        return out
    }

    fun pairSwapped(mapping: Map<Int, Int>, first: Int, second: Int): Boolean =
        mapping[first] == second && mapping[second] == first

    fun togglePair(mapping: Map<Int, Int>, first: Int, second: Int): Map<Int, Int> {
        val swapped = pairSwapped(mapping, first, second)
        val result = mapping.filterKeys { canonicalKey(it) != first && canonicalKey(it) != second }.toMutableMap()
        if (!swapped) {
            result[first] = second
            result[second] = first
        }
        return result
    }

    /** Triggers are reserved for gameplay; a shoulder chord fought with in-game actions. */
    fun menuPairHeld(keys: Set<Int>): Boolean =
        KeyEvent.KEYCODE_BUTTON_SELECT in keys && KeyEvent.KEYCODE_BUTTON_START in keys

    fun direction(x: Float, y: Float): Int = when {
        abs(x) < 0.5f && abs(y) < 0.5f -> 0
        abs(x) > abs(y) -> if (x < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        else -> if (y < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
    }

    fun deadzone(value: Float, flat: Float = 0.12f): Float =
        if (abs(value) <= maxOf(0.12f, flat)) 0f else value.coerceIn(-1f, 1f)

    fun isJoystick(event: MotionEvent): Boolean {
        val device = event.device ?: return false
        return com.retrobit.app.ui.player.ControllerPorts.isJoystickMotion(event.source,
            com.retrobit.app.ui.player.ControllerPorts.capabilities(device))
    }

    fun remap(event: KeyEvent, key: Int): KeyEvent = KeyEvent(
        event.downTime, event.eventTime, event.action, key, event.repeatCount,
        event.metaState, event.deviceId, event.scanCode, event.flags, event.source
    )
}

internal class PhysicalKeySource(
    val deviceId: Int,
    val keyCode: Int,
    val bindingId: String
) {
    override fun equals(other: Any?): Boolean =
        other is PhysicalKeySource && deviceId == other.deviceId && bindingId == other.bindingId

    override fun hashCode(): Int = 31 * deviceId + bindingId.hashCode()
}

internal class InputDispatchTrace(
    val keySource: PhysicalKeySource? = null,
    val motionDeviceId: Int? = null,
    val sampleLatency: Boolean = true
) {
    var forwarded = false
    private val queueSampleClaimed = AtomicBoolean(false)

    fun claimQueueSample(): Boolean = sampleLatency && queueSampleClaimed.compareAndSet(false, true)

    fun markKey(source: PhysicalKeySource) {
        if (keySource == source) forwarded = true
    }

    fun markMotion(deviceId: Int) {
        if (motionDeviceId == deviceId) forwarded = true
    }
}

internal sealed interface MenuComboAction {
    data class Forward(val source: PhysicalKeySource, val target: Pair<Int, Int>) : MenuComboAction
    data class Release(val source: PhysicalKeySource) : MenuComboAction
    data object Swallow : MenuComboAction
}

internal class ImmediateMenuCombo {
    private val forwarded = mutableMapOf<PhysicalKeySource, Pair<Int, Int>>()
    private val swallowed = mutableSetOf<PhysicalKeySource>()
    private val chordLatched = mutableSetOf<Int>()

    fun onKey(
        source: PhysicalKeySource,
        canonicalKey: Int,
        target: Pair<Int, Int>,
        pressed: Boolean,
        repeat: Boolean
    ): MenuComboAction {
        if (!pressed) {
            if (swallowed.remove(source)) {
                if (swallowed.none { it.deviceId == source.deviceId }) chordLatched.remove(source.deviceId)
                return MenuComboAction.Swallow
            }
            return if (forwarded.remove(source) != null) MenuComboAction.Release(source) else MenuComboAction.Swallow
        }
        if (source.deviceId in chordLatched) {
            swallowed += source
            return MenuComboAction.Swallow
        }
        if (repeat || source in forwarded || source in swallowed) return MenuComboAction.Swallow
        val partner = forwarded.keys.firstOrNull {
            it.deviceId == source.deviceId && GamepadInput.canonicalKey(it.keyCode) in menuComboKeys &&
                GamepadInput.canonicalKey(it.keyCode) != canonicalKey
        }
        if (partner != null) {
            forwarded.remove(partner)
            swallowed += partner
            swallowed += source
            chordLatched += source.deviceId
            return MenuComboAction.Release(partner)
        }
        forwarded[source] = target
        return MenuComboAction.Forward(source, target)
    }

    fun release(source: PhysicalKeySource): Boolean {
        val wasForwarded = forwarded.remove(source) != null
        if (swallowed.remove(source) && swallowed.none { it.deviceId == source.deviceId }) {
            chordLatched.remove(source.deviceId)
        }
        return wasForwarded
    }

    fun removeDevice(deviceId: Int) {
        forwarded.keys.removeAll { it.deviceId == deviceId }
        swallowed.removeAll { it.deviceId == deviceId }
        chordLatched.remove(deviceId)
    }

    fun clear() {
        forwarded.clear()
        swallowed.clear()
        chordLatched.clear()
    }

    private companion object {
        val menuComboKeys = setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START)
    }
}

/** Source identities are physical (device + axis/digital alias), never mapped output keys. */
internal data class CoreMotionSample(
    val port: Int,
    val source: Int,
    val x: Float,
    val y: Float,
    val trace: InputDispatchTrace? = null,
    val enqueuedAtMillis: Long = 0L,
    val probeGeneration: Long = 0L
)

/** Keeps only the newest sample per core axis without reordering it across queued key events. */
internal class CoalescingMotionQueue(
    private val enqueue: (() -> Unit) -> Unit,
    private val dispatch: (CoreMotionSample) -> Unit
) {
    private class Batch {
        val samples = linkedMapOf<Pair<Int, Int>, CoreMotionSample>()
        var scheduled = false
    }

    private var current = Batch()
    private val batches = mutableSetOf<Batch>()

    fun submit(
        port: Int,
        source: Int,
        x: Float,
        y: Float,
        trace: InputDispatchTrace? = null,
        enqueuedAtMillis: Long = 0L,
        probeGeneration: Long = 0L
    ) {
        val (batch, needsEnqueue) = synchronized(this) {
            val batch = current
            batch.samples[port to source] = CoreMotionSample(port, source, x, y, trace,
                enqueuedAtMillis, probeGeneration)
            batch to schedule(batch)
        }
        if (needsEnqueue) enqueueBatch(batch)
    }

    /** Seals pending motion before a key event so later samples cannot jump ahead of that key. */
    fun flush() {
        val (batch, needsEnqueue) = synchronized(this) {
            if (current.samples.isEmpty()) return
            val batch = current
            current = Batch()
            batch to schedule(batch)
        }
        if (needsEnqueue) enqueueBatch(batch)
    }

    fun clear() {
        synchronized(this) {
            batches.forEach { it.samples.clear() }
            current = Batch()
        }
    }

    private fun schedule(batch: Batch): Boolean {
        if (batch.scheduled) return false
        batch.scheduled = true
        batches += batch
        return true
    }

    private fun enqueueBatch(batch: Batch) {
        if (!batch.scheduled) return
        try {
            enqueue { drain(batch) }
        } catch (failure: Throwable) {
            synchronized(this) {
                batch.samples.clear()
                batches.remove(batch)
                batch.scheduled = false
                if (current === batch) current = Batch()
            }
            throw failure
        }
    }

    private fun drain(batch: Batch) {
        val samples = synchronized(this) {
            if (current === batch) current = Batch()
            val samples = batch.samples.values.toList()
            batch.samples.clear()
            batches.remove(batch)
            batch.scheduled = false
            samples
        }
        samples.forEach(dispatch)
    }
}

class PhysicalTriggerSources {
    private val sources = mutableMapOf<Int, MutableSet<String>>()
    fun update(physicalKey: Int, source: String, pressed: Boolean): Boolean {
        val key = GamepadInput.canonicalKey(physicalKey)
        val held = sources.getOrPut(key) { mutableSetOf() }
        if (pressed) held.add(source) else held.remove(source)
        return held.isNotEmpty()
    }
    fun held(key: Int): Boolean = sources[GamepadInput.canonicalKey(key)]?.isNotEmpty() == true
    fun clear() { sources.clear() }
}

internal class HatDpad {
    private class Axis(val negative: Int, val positive: Int) {
        var held = 0
        var downTime = 0L

        fun update(value: Float, time: Long, emit: (Int, Int, Long) -> Unit): Boolean {
            val next = when {
                value <= -0.5f -> negative
                value >= 0.5f -> positive
                else -> 0
            }
            if (held == next) return false
            if (held != 0) emit(KeyEvent.ACTION_UP, held, downTime)
            held = next
            if (next != 0) {
                downTime = time
                emit(KeyEvent.ACTION_DOWN, next, time)
            }
            return true
        }
    }

    private val horizontal = Axis(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
    private val vertical = Axis(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)

    fun update(x: Float, y: Float, time: Long, emit: (Int, Int, Long) -> Unit): Boolean {
        val changedX = horizontal.update(x, time, emit)
        val changedY = vertical.update(y, time, emit)
        return changedX || changedY
    }
}

class GamepadNavigation(
    private val holdUp: Boolean = false,
    private val dispatch: (KeyEvent) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var direction = 0
    private var deviceId = -1
    private var downTime = 0L
    private var repeatCount = 0
    private val repeat = object : Runnable {
        override fun run() {
            if (direction == 0) return
            sendStep()
            if (direction != 0) handler.postDelayed(this, 110L)
        }
    }

    fun onMotion(event: MotionEvent, joystick: Boolean = GamepadInput.isJoystick(event), includeHat: Boolean = true): Boolean {
        if (!joystick || event.action != MotionEvent.ACTION_MOVE) return false
        val next = directionFor(event, includeHat)
        if (next == 0 && (event.deviceId != deviceId || direction == 0)) return includeHat
        if (next != direction || event.deviceId != deviceId) {
            reset()
            direction = next
            deviceId = event.deviceId
            if (direction != 0) {
                sendStep()
                if (direction != 0) handler.postDelayed(repeat, 350L)
            }
        }
        return true
    }

    private fun sendStep() {
        val now = SystemClock.uptimeMillis()
        if (holdUp && direction == KeyEvent.KEYCODE_DPAD_UP) {
            if (repeatCount == 0) downTime = now
            dispatch(KeyEvent(downTime, now, KeyEvent.ACTION_DOWN, direction, repeatCount++, 0,
                deviceId, 0, 0, InputDevice.SOURCE_DPAD))
        } else {
            dispatch(KeyEvent(now, now, KeyEvent.ACTION_DOWN, direction, 0, 0, deviceId, 0, 0, InputDevice.SOURCE_DPAD))
            dispatch(KeyEvent(now, now, KeyEvent.ACTION_UP, direction, 0, 0, deviceId, 0, 0, InputDevice.SOURCE_DPAD))
        }
    }

    fun releaseDevice(deviceId: Int) {
        if (this.deviceId == deviceId) reset()
    }

    fun reset() {
        handler.removeCallbacks(repeat)
        val release = if (holdUp && direction == KeyEvent.KEYCODE_DPAD_UP && repeatCount > 0) {
            KeyEvent(
                downTime, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, direction, 0, 0,
                deviceId, 0, 0, InputDevice.SOURCE_DPAD
            )
        } else {
            null
        }
        direction = 0
        deviceId = -1
        downTime = 0L
        repeatCount = 0
        release?.let(dispatch)
    }

    companion object {
        internal fun directionFor(event: MotionEvent, includeHat: Boolean = true): Int {
            val hat = if (includeHat) GamepadInput.direction(
                event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            ) else 0
            if (hat != 0) return hat

            val left = GamepadInput.direction(centered(event, MotionEvent.AXIS_X), centered(event, MotionEvent.AXIS_Y))
            if (left != 0) return left
            val right = GamepadInput.direction(centered(event, MotionEvent.AXIS_RX), centered(event, MotionEvent.AXIS_RY))
            if (right != 0) return right
            return GamepadInput.direction(centered(event, MotionEvent.AXIS_Z), centered(event, MotionEvent.AXIS_RZ))
        }

        private fun centered(event: MotionEvent, axis: Int): Float {
            val device = event.device ?: return 0f
            val range = device.getMotionRange(axis, event.source) ?: device.getMotionRange(axis) ?: return 0f
            // Z/RZ may be unipolar triggers on controllers that also report a right stick.
            if (range.min >= 0f || range.max <= 0f) return 0f
            return GamepadInput.deadzone(event.getAxisValue(axis), range.flat)
        }
    }
}

internal data class InputLatencySnapshot(
    val generation: Long,
    val sampleCount: Long,
    val invalidAgeCount: Long,
    val p50: Long,
    val p95: Long,
    val max: Long
)

internal class InputLatencyReport(
    val generation: Long,
    val sampleCount: Long,
    val samples: LongArray
) {
    fun snapshot(): InputLatencySnapshot {
        val sorted = samples.filter { it >= 0L }.sorted()
        return InputLatencySnapshot(
            generation = generation,
            sampleCount = sampleCount,
            invalidAgeCount = samples.count { it < 0L }.toLong(),
            p50 = sorted.percentile(50),
            p95 = sorted.percentile(95),
            max = sorted.lastOrNull() ?: 0L
        )
    }

    private fun List<Long>.percentile(percent: Int): Long =
        if (isEmpty()) 0L else this[(size * percent + 99) / 100 - 1]
}

internal class InputLatencyProbe {
    private val samples = LongArray(CAPACITY)
    private var nextIndex = 0
    private var sampleCount = 0L
    private var generation = 0L

    @Synchronized
    fun record(
        eventTimeMillis: Long,
        receivedAtMillis: Long,
        expectedGeneration: Long? = null
    ): InputLatencyReport? {
        if (expectedGeneration != null && expectedGeneration != generation) return null
        samples[nextIndex] = receivedAtMillis - eventTimeMillis
        nextIndex = (nextIndex + 1) % CAPACITY
        sampleCount++
        return if (sampleCount % REPORT_INTERVAL == 0L) {
            InputLatencyReport(generation, sampleCount, currentWindow())
        } else {
            null
        }
    }

    fun currentGeneration(): Long = synchronized(this) { generation }

    fun snapshot(): InputLatencySnapshot {
        val report = synchronized(this) {
            InputLatencyReport(generation, sampleCount, currentWindow())
        }
        return report.snapshot()
    }

    fun logIfCurrent(report: InputLatencyReport, log: (InputLatencySnapshot) -> Unit) {
        val snapshot = report.snapshot()
        val current = synchronized(this) { report.generation == generation }
        if (current) log(snapshot)
    }

    @Synchronized
    fun reset() {
        nextIndex = 0
        sampleCount = 0L
        generation++
    }

    private fun currentWindow(): LongArray {
        val size = minOf(sampleCount, CAPACITY.toLong()).toInt()
        if (size == 0) return LongArray(0)
        val offset = if (sampleCount > CAPACITY) nextIndex else 0
        return LongArray(size) { samples[(offset + it) % CAPACITY] }
    }

    private companion object {
        const val CAPACITY = 128
        const val REPORT_INTERVAL = 64L
    }
}
