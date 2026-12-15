package com.retrobit.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiEffectTest {
    @Test
    fun legacyMasterSwitchAndIndividualPreferencesWorkIndependently() {
        val defaults = SettingsData()
        assertTrue(UiEffect.entries.all(defaults::animates))
        val customized = defaults.copy(disabledUiEffects = setOf(UiEffect.CAROUSEL.key))
        assertFalse(customized.animates(UiEffect.CAROUSEL))
        assertTrue(customized.animates(UiEffect.CONSOLE_DETAILS))
        val paused = customized.copy(coolAnimations = false)
        assertTrue(UiEffect.entries.none(paused::animates))
        assertFalse(paused.copy(coolAnimations = true).animates(UiEffect.CAROUSEL))
    }
}
