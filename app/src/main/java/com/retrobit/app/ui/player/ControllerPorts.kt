package com.retrobit.app.ui.player

import android.os.Build
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent

internal data class PadCapabilities(
    val sources: Int = 0,
    val controllerNumber: Int = 0,
    val hasJoystickAxes: Boolean = false,
    val buttonCount: Int = 0,
    val isAlphabeticKeyboard: Boolean = false,
    val isVirtual: Boolean = false,
    val isExternal: Boolean = true
)

/** Existing seats stay stable when another pad disconnects; fixed preferences win over arrival order. */
class ControllerPorts(private val maxPorts: Int = MAX_PORTS) {
    private val ports = linkedMapOf<Int, Int>()
    private data class CachedCapabilities(
        val descriptor: String,
        val sources: Int,
        val value: PadCapabilities,
        val pad: Boolean
    )
    private val capabilityCache = mutableMapOf<Int, CachedCapabilities>()

    private fun capabilitiesFor(device: InputDevice): CachedCapabilities {
        val cached = capabilityCache[device.id]
        if (cached != null && cached.descriptor == device.descriptor && cached.sources == device.sources) {
            return cached
        }
        val value = capabilities(device)
        return CachedCapabilities(device.descriptor, device.sources, value, isPad(value)).also {
            capabilityCache[device.id] = it
        }
    }

    fun isPadCached(device: InputDevice): Boolean = capabilitiesFor(device).pad

    fun isJoystickCached(source: Int, device: InputDevice?): Boolean =
        device != null && isJoystickMotion(source, capabilitiesFor(device).value)

    fun isPadKeyCached(source: Int, device: InputDevice?): Boolean =
        device != null && hasPadInputEvidence(source, capabilitiesFor(device).value)

    /** preferred: InputDevice descriptor -> fixed player seat (0-based). */
    fun seed(devices: List<InputDevice>, preferred: Map<String, Int> = emptyMap()) {
        val pads = devices.filter(::isPadCached)
            .sortedWith(compareBy({ if (it.controllerNumber > 0) it.controllerNumber else Int.MAX_VALUE }, { it.id }))
        seedSeats(pads.map { it.id to preferred[it.descriptor] })
    }

    internal fun seedSeats(devices: List<Pair<Int, Int?>>) {
        // Fixed seats are reserved first so an unassigned pad never takes a preferred seat.
        devices.filter { (_, seat) -> seat != null && seat in 0 until maxPorts }
            .forEach { (id, seat) -> add(id, seat) }
        devices.forEach { (id, _) -> add(id, null) }
    }

    fun portFor(device: InputDevice?): Int {
        if (device == null || !isPadCached(device)) return 0
        return ports[device.id] ?: add(device.id, null) ?: 0
    }

    /** Returns the port the new pad took, or null when it is not a pad or was already seated. */
    fun add(device: InputDevice?, preferredSeat: Int? = null): Int? {
        if (device == null || !isPadCached(device)) return null
        return add(device.id, preferredSeat)
    }

    internal fun add(deviceId: Int, preferredSeat: Int?): Int? {
        if (deviceId in ports) return null
        val seat = preferredSeat?.takeIf { it in 0 until maxPorts && it !in ports.values }
        val port = seat ?: freeSeat() ?: return null
        ports[deviceId] = port
        return port
    }

    fun deviceIdForPort(port: Int): Int? =
        ports.entries.firstOrNull { it.value == port }?.key

    fun invalidate(deviceId: Int) {
        capabilityCache.remove(deviceId)
    }

    fun release(deviceId: Int): Int? {
        invalidate(deviceId)
        return ports.remove(deviceId)
    }

    val padCount: Int get() = ports.size

    fun seatFor(deviceId: Int): Int? = ports[deviceId]

    fun assignments(): Map<Int, Int> = ports.toMap()

    /** Rotates seats so every pad moves one player forward; with two pads P1 and P2 swap. */
    fun rotate(active: (Int) -> Boolean = { true }): Boolean {
        val rotating = ports.entries.filter { active(it.key) }
        if (rotating.size < 2) return false
        val seats = rotating.map { it.value }.sorted()
        rotating.forEach { entry -> entry.setValue(seats[(seats.indexOf(entry.value) + 1) % seats.size]) }
        return true
    }

    /** Only explicit preference changes should clear the connected seats before seeding again. */
    fun clear() {
        ports.clear()
        capabilityCache.clear()
    }

    private fun freeSeat(): Int? =
        (0 until maxPorts).firstOrNull { it !in ports.values }

    companion object {
        const val MAX_PORTS = 4

        fun isPad(device: InputDevice): Boolean = isPad(capabilities(device))

        internal fun capabilities(device: InputDevice): PadCapabilities {
            val capabilities = PadCapabilities(
                sources = device.sources,
                controllerNumber = device.controllerNumber,
                hasJoystickAxes = device.motionRanges.any {
                    it.source and InputDevice.SOURCE_CLASS_JOYSTICK != 0 &&
                        it.axis in joystickAxes && it.max > it.min
                },
                isAlphabeticKeyboard = device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC,
                isVirtual = device.isVirtual,
                isExternal = Build.VERSION.SDK_INT < 29 || device.isExternal
            )
            if (capabilities.isVirtual || (!capabilities.isExternal && !capabilities.hasJoystickAxes) ||
                capabilities.isAlphabeticKeyboard || isPad(capabilities) ||
                (!advertisesPad(capabilities.sources) && isPointerMotion(capabilities.sources))) return capabilities
            return capabilities.copy(buttonCount = device.hasKeys(*padButtons).count { it })
        }

        internal fun isPad(capabilities: PadCapabilities): Boolean = with(capabilities) {
            if (isVirtual || (!isExternal && !hasJoystickAxes)) return false
            val advertised = advertisesPad(sources)
            if (controllerNumber > 0 && hasJoystickAxes) return true
            // Alphabetic key maps can claim every button without being controllers.
            if (isAlphabeticKeyboard) return advertised && hasJoystickAxes
            if (!advertised && isPointerMotion(sources)) return false
            (advertised && hasJoystickAxes) || buttonCount >= 2
        }

        internal fun hasPadCapabilities(sources: Int, controllerNumber: Int, hasJoystickAxes: Boolean): Boolean =
            isPad(PadCapabilities(sources, controllerNumber, hasJoystickAxes))

        internal fun hasPadInputEvidence(source: Int, capabilities: PadCapabilities): Boolean =
            isPad(capabilities) || (!capabilities.isVirtual && !capabilities.isAlphabeticKeyboard &&
                (capabilities.isExternal || capabilities.hasJoystickAxes) && advertisesPad(source) &&
                (capabilities.hasJoystickAxes || capabilities.buttonCount >= 2))

        internal fun isJoystickMotion(source: Int, capabilities: PadCapabilities): Boolean {
            if (!hasPadInputEvidence(source, capabilities) || isPointerMotion(source)) return false
            if (advertisesPad(source)) return true
            if (source and InputDevice.SOURCE_KEYBOARD == InputDevice.SOURCE_KEYBOARD ||
                source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD) return false
            return capabilities.hasJoystickAxes
        }

        private fun advertisesPad(source: Int): Boolean =
            source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
                source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK

        private fun isPointerMotion(source: Int): Boolean = pointerSources.any { source and it == it }

        private val pointerSources = intArrayOf(InputDevice.SOURCE_MOUSE, InputDevice.SOURCE_TOUCHSCREEN,
            InputDevice.SOURCE_TOUCHPAD, InputDevice.SOURCE_STYLUS, InputDevice.SOURCE_TRACKBALL)
        private val joystickAxes = setOf(MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z,
            MotionEvent.AXIS_RX, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X,
            MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
            MotionEvent.AXIS_GAS, MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_THROTTLE, MotionEvent.AXIS_RUDDER)
        // TV remotes map vendor keys to BUTTON_1..16; numbered-only pads need gameplay axes.
        internal val padButtons = intArrayOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_C, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_Z, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_THUMBL,
            KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT)
    }
}

internal class ControllerMotionSources {
    private val values = linkedMapOf<Pair<Int, Int>, Triple<Int, Float, Float>>()

    fun update(deviceId: Int, port: Int, source: Int, x: Float, y: Float): Pair<Float, Float> {
        values.remove(deviceId to source)
        if (x != 0f || y != 0f) values[deviceId to source] = Triple(port, x, y)
        return position(port, source)
    }

    fun removeDevice(deviceId: Int): Map<Pair<Int, Int>, Pair<Float, Float>> {
        val targets = values.filterKeys { it.first == deviceId }
            .map { (key, value) -> value.first to key.second }.toSet()
        values.keys.removeAll { it.first == deviceId }
        return targets.associateWith { (port, source) -> position(port, source) }
    }

    fun clear() = values.clear()

    private fun position(port: Int, source: Int): Pair<Float, Float> = values.entries
        .lastOrNull { it.key.second == source && it.value.first == port }
        ?.value?.let { it.second to it.third } ?: (0f to 0f)
}
