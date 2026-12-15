package com.retrobit.app.data

import com.retrobit.app.R

internal enum class PhonePadConnectionMethod(val storedValue: String) {
    WIFI("wifi"),
    BLUETOOTH("bluetooth");

    companion object {
        val DEFAULT = WIFI

        fun fromStoredValue(value: String?): PhonePadConnectionMethod =
            entries.firstOrNull { it.storedValue == value } ?: DEFAULT
    }
}

internal enum class PhonePadRole { SENDER, RECEIVER }

internal data class PhonePadGuide(
    val role: PhonePadRole,
    val steps: Int,
    val wifiSteps: Int,
    val bluetoothSteps: Int,
    val showWifiStabilityNote: Boolean,
)

internal fun phonePadGuide(
    layout: String,
    method: PhonePadConnectionMethod = PhonePadConnectionMethod.DEFAULT,
): PhonePadGuide {
    val host = layout != SettingsData.LAYOUT_PHONE
    return PhonePadGuide(
        role = if (host) PhonePadRole.RECEIVER else PhonePadRole.SENDER,
        steps = if (method == PhonePadConnectionMethod.WIFI) {
            if (host) R.string.pad_host_steps else R.string.pad_phone_steps
        } else {
            if (host) R.string.pad_host_bluetooth else R.string.pad_phone_bluetooth
        },
        wifiSteps = if (host) R.string.pad_host_steps else R.string.pad_phone_steps,
        bluetoothSteps = if (host) R.string.pad_host_bluetooth else R.string.pad_phone_bluetooth,
        showWifiStabilityNote = layout == SettingsData.LAYOUT_TV,
    )
}
