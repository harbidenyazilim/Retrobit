package com.retrobit.app.data

import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceClassTest {
    private fun layout(signals: DeviceLayoutSignals, mode: String = SettingsData.LAYOUT_AUTO): String =
        classifyDeviceLayout(mode, signals)

    @Test
    fun explicitLayoutsWinOverAllDeviceSignals() {
        val tv = DeviceLayoutSignals(deviceUiMode = Configuration.UI_MODE_TYPE_TELEVISION)
        val phone = DeviceLayoutSignals(smallestScreenWidthDp = 360)
        listOf(SettingsData.LAYOUT_TV, SettingsData.LAYOUT_TABLET, SettingsData.LAYOUT_PHONE).forEach {
            assertEquals(it, layout(tv, it))
            assertEquals(it, layout(phone, it))
        }
    }

    @Test
    fun actualTelevisionModeWinsEvenWithTouchAndNormalAppConfiguration() {
        assertEquals(SettingsData.LAYOUT_TV, layout(DeviceLayoutSignals(
            deviceUiMode = Configuration.UI_MODE_TYPE_TELEVISION,
            configurationUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            hasTouchscreen = true, smallestScreenWidthDp = 360)))
    }

    @Test
    fun optionalLeanbackDoesNotTurnTouchPhonesOrTabletsIntoTv() {
        listOf(360 to SettingsData.LAYOUT_PHONE, 600 to SettingsData.LAYOUT_TABLET).forEach { (dp, expected) ->
            assertEquals(expected, layout(DeviceLayoutSignals(
                deviceUiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = true, hasTelevision = true, hasTouchscreen = true,
                smallestScreenWidthDp = dp)))
        }
    }

    @Test
    fun appTvOverrideDoesNotOverrideActualNormalDeviceMode() {
        assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals(
            deviceUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            configurationUiMode = Configuration.UI_MODE_TYPE_TELEVISION,
            smallestScreenWidthDp = 411)))
    }

    @Test
    fun configurationTvModeIsFallbackWhenManagerUnavailableOrUndefined() {
        listOf(null, Configuration.UI_MODE_TYPE_UNDEFINED).forEach { mode ->
            assertEquals(SettingsData.LAYOUT_TV, layout(DeviceLayoutSignals(
                deviceUiMode = mode,
                configurationUiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES)))
        }
    }

    @Test
    fun nonTouchTvFeaturesRecognizeBoxesButNoTouchAloneDoesNot() {
        assertEquals(SettingsData.LAYOUT_TV, layout(DeviceLayoutSignals(hasTouchscreen = false, hasLeanback = true)))
        assertEquals(SettingsData.LAYOUT_TV, layout(DeviceLayoutSignals(hasTouchscreen = false, hasTelevision = true)))
        assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals(hasTouchscreen = false)))
    }

    @Test
    fun smallestWidthThresholdIsInclusiveAndStableAcrossRotation() {
        assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals(smallestScreenWidthDp = 599)))
        listOf(1280 to 800, 800 to 1280).forEach { (width, height) ->
            assertEquals(SettingsData.LAYOUT_TABLET, layout(DeviceLayoutSignals(
                smallestScreenWidthDp = 600, maximumWindowWidthDp = width, maximumWindowHeightDp = height)))
            assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals(
                smallestScreenWidthDp = 411, maximumWindowWidthDp = width, maximumWindowHeightDp = height)))
        }
    }

    @Test
    fun deviceSmallestWidthKeepsTabletClassificationInNarrowActivityWindow() {
        assertEquals(SettingsData.LAYOUT_TABLET, layout(DeviceLayoutSignals(
            smallestScreenWidthDp = 400, deviceSmallestScreenWidthDp = 800)))
        assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals(
            smallestScreenWidthDp = 800, deviceSmallestScreenWidthDp = 411)))
    }

    @Test
    fun maximumWindowFallbackUsesShortSideOnlyWhenConfigurationsAreUnknown() {
        listOf(800 to 1280, 1280 to 800).forEach { (width, height) ->
            assertEquals(SettingsData.LAYOUT_TABLET, layout(DeviceLayoutSignals(
                maximumWindowWidthDp = width, maximumWindowHeightDp = height)))
        }
        assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals(
            maximumWindowWidthDp = 900, maximumWindowHeightDp = 400)))
        assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals()))
        assertEquals(SettingsData.LAYOUT_PHONE, layout(DeviceLayoutSignals(maximumWindowWidthDp = 1000)))
    }

    @Test
    fun unknownSettingFallsBackToAutomaticPolicy() {
        assertEquals(SettingsData.LAYOUT_TABLET, layout(DeviceLayoutSignals(smallestScreenWidthDp = 700), "invalid"))
    }
}
