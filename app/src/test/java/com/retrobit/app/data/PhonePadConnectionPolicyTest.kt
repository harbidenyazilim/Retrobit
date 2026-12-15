package com.retrobit.app.data

import com.retrobit.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonePadConnectionPolicyTest {
    @Test
    fun wifiIsDefaultAndUnknownPreferencesFallBackToWifi() {
        assertEquals(PhonePadConnectionMethod.WIFI, PhonePadConnectionMethod.DEFAULT)
        assertEquals(PhonePadConnectionMethod.WIFI, PhonePadConnectionMethod.fromStoredValue(null))
        assertEquals(PhonePadConnectionMethod.WIFI, PhonePadConnectionMethod.fromStoredValue("unknown"))
        assertEquals(PhonePadConnectionMethod.BLUETOOTH, PhonePadConnectionMethod.fromStoredValue("bluetooth"))
    }

    @Test
    fun phoneUsesSenderInstructionsAndHostsUseReceiverInstructions() {
        listOf(SettingsData.LAYOUT_PHONE, SettingsData.LAYOUT_TABLET, SettingsData.LAYOUT_TV).forEach { layout ->
            val wifi = phonePadGuide(layout)
            val bluetooth = phonePadGuide(layout, PhonePadConnectionMethod.BLUETOOTH)
            val phone = layout == SettingsData.LAYOUT_PHONE
            assertEquals(if (phone) PhonePadRole.SENDER else PhonePadRole.RECEIVER, wifi.role)
            assertEquals(wifi.role, bluetooth.role)
            assertEquals(if (phone) R.string.pad_phone_steps else R.string.pad_host_steps, wifi.steps)
            assertEquals(if (phone) R.string.pad_phone_bluetooth else R.string.pad_host_bluetooth, bluetooth.steps)
        }
    }

    @Test
    fun wifiStabilityNoteAppearsOnlyOnTv() {
        assertTrue(phonePadGuide(SettingsData.LAYOUT_TV).showWifiStabilityNote)
        assertFalse(phonePadGuide(SettingsData.LAYOUT_TABLET).showWifiStabilityNote)
        assertFalse(phonePadGuide(SettingsData.LAYOUT_PHONE).showWifiStabilityNote)
    }
}
