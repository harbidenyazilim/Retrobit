package com.retrobit.app.ui.components

import android.view.InputDevice
import android.view.KeyEvent
import com.retrobit.app.data.SettingsData
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign

enum class ControllerVendor(val label: String, val defaultLayout: String) {
    XBOX("Xbox", SettingsData.GAMEPAD_XBOX),
    PLAYSTATION("PlayStation", SettingsData.GAMEPAD_XBOX),
    NINTENDO("Nintendo", SettingsData.GAMEPAD_NINTENDO),
    EIGHT_BIT_DO("8BitDo", SettingsData.GAMEPAD_XBOX),
    LOGITECH("Logitech", SettingsData.GAMEPAD_XBOX),
    MOBILE_PAD("Mobile Pad", SettingsData.GAMEPAD_XBOX),
    GENERIC("USB / BT", SettingsData.GAMEPAD_XBOX)
}

data class AnalogTuning(
    val deadzone: Float = 0.12f,
    val outerSaturation: Float = 0.96f,
    val curve: String = CURVE_LINEAR,
    val triggerThreshold: Float = 0.45f,
    val invertLeftX: Boolean = false,
    val invertLeftY: Boolean = false,
    val invertRightX: Boolean = false,
    val invertRightY: Boolean = false
) {
    companion object {
        const val CURVE_LINEAR = "linear"
        const val CURVE_SMOOTH = "smooth"
        const val CURVE_SHARP = "sharp"
    }
}

/**
 * Hardware vendor detection, radial analog tuning, console-specific physical gamepad presets,
 * physical keyboard gameplay profile, and unified frontend menu key translation.
 */
object GamepadProfiles {
    const val KEYBOARD_DESCRIPTOR = "keyboard:primary"
    const val KEYBOARD_DEVICE_ID = -900

    const val PRESET_DEFAULT = "default"
    const val PRESET_N64_C_STICK = "n64_cstick"
    const val PRESET_N64_R_MOD = "n64_rmod"
    const val PRESET_PSP_RSTICK_DPAD = "psp_rstick_dpad"
    const val PRESET_PSP_RSTICK_FACE = "psp_rstick_face"
    const val PRESET_PS1_DUALSHOCK = "ps1_dualshock"
    const val PRESET_PS1_DIGITAL = "ps1_digital"
    const val PRESET_GENESIS_6BTN = "genesis_6btn"
    const val PRESET_GENESIS_3BTN = "genesis_3btn"
    const val PRESET_MAME_6BTN = "mame_6btn"
    const val PRESET_MAME_4BTN = "mame_4btn"

    fun presetsForConsole(consoleId: String?): List<String> = when (consoleId) {
        "n64" -> listOf(PRESET_N64_C_STICK, PRESET_N64_R_MOD)
        "psp" -> listOf(PRESET_DEFAULT, PRESET_PSP_RSTICK_DPAD, PRESET_PSP_RSTICK_FACE)
        "ps1" -> listOf(PRESET_PS1_DIGITAL, PRESET_PS1_DUALSHOCK)
        "genesis" -> listOf(PRESET_GENESIS_6BTN, PRESET_GENESIS_3BTN)
        "mame" -> listOf(PRESET_MAME_6BTN, PRESET_MAME_4BTN)
        else -> listOf(PRESET_DEFAULT)
    }

    fun defaultPresetForConsole(consoleId: String?): String =
        presetsForConsole(consoleId).first()

    fun detectVendor(vendorId: Int, productId: Int, name: String?): ControllerVendor {
        val lower = name.orEmpty().lowercase(Locale.ROOT)
        // Explicit VID detection first
        when (vendorId) {
            0x045E -> return ControllerVendor.XBOX
            0x054C -> return ControllerVendor.PLAYSTATION
            0x057E -> return ControllerVendor.NINTENDO
            0x2DC8 -> return if ("sn30" in lower || "sf30" in lower || "n30" in lower || "switch" in lower) {
                ControllerVendor.NINTENDO
            } else {
                ControllerVendor.EIGHT_BIT_DO
            }
            0x046D -> return ControllerVendor.LOGITECH
            0x1532, 0x358A, 0x3537 -> return ControllerVendor.MOBILE_PAD // Razer, Backbone, GameSir
        }
        // Name fallback for Bluetooth bridges or generic HID wrappers
        return when {
            "nintendo" in lower || "pro controller" in lower || "joy-con" in lower || "switch" in lower ->
                ControllerVendor.NINTENDO
            "dualsense" in lower || "dualshock" in lower || "wireless controller" in lower || "ps4" in lower || "ps5" in lower ->
                ControllerVendor.PLAYSTATION
            "xbox" in lower || "xinput" in lower || "x-box" in lower ->
                ControllerVendor.XBOX
            "8bitdo" in lower -> ControllerVendor.EIGHT_BIT_DO
            "logitech" in lower || "f310" in lower || "f710" in lower -> ControllerVendor.LOGITECH
            "backbone" in lower || "kishi" in lower || "gamesir" in lower || "razer" in lower ->
                ControllerVendor.MOBILE_PAD
            else -> ControllerVendor.GENERIC
        }
    }

    fun detectVendor(device: InputDevice?): ControllerVendor =
        if (device == null) ControllerVendor.GENERIC
        else detectVendor(device.vendorId, device.productId, device.name)

    /** Resolves effective face-button layout: explicit device override -> game/console custom -> vendor auto -> global. */
    fun effectiveLayoutForDevice(
        device: InputDevice?,
        deviceLayouts: Map<String, String>,
        fallbackLayout: String
    ): String {
        val descriptor = device?.descriptor
        if (descriptor != null) {
            deviceLayouts[descriptor]?.let { return it }
        }
        if (fallbackLayout == SettingsData.GAMEPAD_CUSTOM) return fallbackLayout
        val vendor = detectVendor(device)
        if (vendor == ControllerVendor.NINTENDO && fallbackLayout == SettingsData.GAMEPAD_XBOX) {
            return SettingsData.GAMEPAD_NINTENDO
        }
        return fallbackLayout
    }

    /**
     * Radial deadzone with smooth rescaling from [deadzone..outerSaturation] to [0..1], plus
     * sensitivity response curve and axis inversion. Prevents square-axis deadzone snap/jumps.
     */
    fun applyRadialStick(
        rawX: Float,
        rawY: Float,
        tuning: AnalogTuning,
        isRight: Boolean,
        deviceFlat: Float = 0f
    ): Pair<Float, Float> {
        val dz = maxOf(tuning.deadzone.coerceIn(0f, 0.4f), deviceFlat.coerceIn(0f, 0.2f))
        val sat = tuning.outerSaturation.coerceIn((dz + 0.1f).coerceAtMost(0.99f), 1f)
        val mag = hypot(rawX.toDouble(), rawY.toDouble()).toFloat()
        if (mag <= dz || mag < 1e-5f) return 0f to 0f

        val normalized = ((mag - dz) / (sat - dz)).coerceIn(0f, 1f)
        val curved = when (tuning.curve) {
            AnalogTuning.CURVE_SMOOTH -> normalized.pow(1.65f)
            AnalogTuning.CURVE_SHARP -> normalized.pow(0.72f)
            else -> normalized
        }
        val scale = curved / mag
        var outX = (rawX * scale).coerceIn(-1f, 1f)
        var outY = (rawY * scale).coerceIn(-1f, 1f)
        val invX = if (isRight) tuning.invertRightX else tuning.invertLeftX
        val invY = if (isRight) tuning.invertRightY else tuning.invertLeftY
        if (invX) outX = -outX
        if (invY) outY = -outY
        return outX to outY
    }

    /**
     * Normalizes an analog trigger value across [0..1] XInput triggers and [-1..1] DirectInput/BT triggers
     * where rest position is -1.0.
     */
    fun normalizeTrigger(raw: Float, rangeMin: Float, rangeMax: Float): Float {
        if (rangeMax <= rangeMin) return raw.coerceIn(0f, 1f)
        return if (rangeMin < -0.5f && rangeMax > 0.5f) {
            ((raw - rangeMin) / (rangeMax - rangeMin)).coerceIn(0f, 1f)
        } else {
            (raw / rangeMax).coerceIn(0f, 1f)
        }
    }

    /** Translates a physical keyboard keyCode to a canonical RetroPad button for keyboard gameplay. */
    fun keyboardToRetroKey(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> KeyEvent.KEYCODE_DPAD_UP
        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> KeyEvent.KEYCODE_DPAD_DOWN
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> KeyEvent.KEYCODE_DPAD_LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> KeyEvent.KEYCODE_DPAD_RIGHT
        KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_J -> KeyEvent.KEYCODE_BUTTON_B
        KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_K -> KeyEvent.KEYCODE_BUTTON_A
        KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_U -> KeyEvent.KEYCODE_BUTTON_Y
        KeyEvent.KEYCODE_V, KeyEvent.KEYCODE_I -> KeyEvent.KEYCODE_BUTTON_X
        KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_O -> KeyEvent.KEYCODE_BUTTON_L1
        KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_P -> KeyEvent.KEYCODE_BUTTON_R1
        KeyEvent.KEYCODE_1 -> KeyEvent.KEYCODE_BUTTON_L2
        KeyEvent.KEYCODE_3 -> KeyEvent.KEYCODE_BUTTON_R2
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KeyEvent.KEYCODE_BUTTON_START
        KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_SPACE -> KeyEvent.KEYCODE_BUTTON_SELECT
        else -> null
    }

    /** Converts a right-stick direction vector into virtual digital key presses for PSP camera presets. */
    fun pspRightStickVirtualKeys(x: Float, y: Float, preset: String, threshold: Float = 0.45f): Set<Int> {
        if (preset != PRESET_PSP_RSTICK_DPAD && preset != PRESET_PSP_RSTICK_FACE) return emptySet()
        val out = mutableSetOf<Int>()
        if (preset == PRESET_PSP_RSTICK_DPAD) {
            if (x < -threshold) out += KeyEvent.KEYCODE_DPAD_LEFT
            if (x > threshold) out += KeyEvent.KEYCODE_DPAD_RIGHT
            if (y < -threshold) out += KeyEvent.KEYCODE_DPAD_UP
            if (y > threshold) out += KeyEvent.KEYCODE_DPAD_DOWN
        } else {
            if (x < -threshold) out += KeyEvent.KEYCODE_BUTTON_Y
            if (x > threshold) out += KeyEvent.KEYCODE_BUTTON_A
            if (y < -threshold) out += KeyEvent.KEYCODE_BUTTON_X
            if (y > threshold) out += KeyEvent.KEYCODE_BUTTON_B
        }
        return out
    }

    /**
     * Unified frontend menu key remapper shared across MainActivity, GamepadTestActivity, and dialogs.
     * Applies per-device learned bindings and Nintendo face swap consistently so menus match controller markings.
     */
    fun translateFrontendKey(
        event: KeyEvent,
        settings: SettingsData
    ): KeyEvent {
        // PhonePad already labels on-screen A (Confirm) and B (Back) explicitly; never apply
        // physical-gamepad Nintendo A/B swap or stale controller bindings to PhonePad or TV remotes.
        val device = event.device
        val isRealPad = event.deviceId > 0 && device != null &&
            !com.retrobit.app.ui.screens.PhonePadLan.isRemoteDevice(event.deviceId) &&
            com.retrobit.app.ui.player.ControllerPorts.isPad(device)
        if (!isRealPad || event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
            val canonical = GamepadInput.canonicalKey(event.keyCode, isRealPad)
            return if (canonical == event.keyCode) event else GamepadInput.remap(event, canonical)
        }
        val descriptor = device?.descriptor
        val bindings = descriptor?.let { settings.gamepadDeviceBindings[it] }.orEmpty()
        val physical = GamepadInput.physicalKey(event.keyCode, event.scanCode, bindings)
        val canonical = GamepadInput.canonicalKey(physical)
        val layout = effectiveLayoutForDevice(device, settings.gamepadDeviceLayouts, settings.gamepadLayout)
        val menuKey = when {
            layout == SettingsData.GAMEPAD_NINTENDO && canonical == KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
            layout == SettingsData.GAMEPAD_NINTENDO && canonical == KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
            else -> canonical
        }
        return if (menuKey == event.keyCode) event else GamepadInput.remap(event, menuKey)
    }

    /** Maps a 1D signed axis cleanly for legacy tests or single-axis sliders. */
    fun apply1DAxis(raw: Float, deadzone: Float): Float {
        val dz = deadzone.coerceIn(0f, 0.4f)
        val mag = abs(raw)
        if (mag <= dz) return 0f
        return (sign(raw) * ((mag - dz) / (1f - dz))).coerceIn(-1f, 1f)
    }
}
