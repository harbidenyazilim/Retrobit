package com.retrobit.app

import androidx.compose.ui.text.font.FontFamily
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.UiEffect
import com.retrobit.app.ui.components.hasTurkishDiacritics
import com.retrobit.app.ui.components.pixelFontSafe
import com.retrobit.app.ui.theme.PixelFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class P3qPerfAndStateFixesTest {

    @Test
    fun masterAnimationSwitchGatesWithoutOverwritingChildPreferences() {
        val disabled = setOf(UiEffect.CAROUSEL.key, UiEffect.BACKDROP_MOTION.key)
        val initial = SettingsData(
            supporterUnlocked = true,
            retroThemeTest = true,
            coolAnimations = true,
            disabledUiEffects = disabled,
            supporterAmbientFx = true,
            uiScanlines = true
        )

        // Child flags work when master is ON
        assertTrue(initial.animates(UiEffect.NAVIGATION))
        assertTrue(initial.animates(UiEffect.FOCUS))
        assertFalse(initial.animates(UiEffect.CAROUSEL))
        assertFalse(initial.animates(UiEffect.BACKDROP_MOTION))
        assertTrue(initial.effectiveAmbientFx)

        // Turning master OFF gates all effects without mutating child preferences or scanlines
        val masterOff = initial.copy(coolAnimations = false)
        UiEffect.entries.forEach { effect ->
            assertFalse("Expected $effect gated off when master is off", masterOff.animates(effect))
        }
        assertFalse(masterOff.effectiveAmbientFx)
        assertTrue(masterOff.isEffectEnabled(UiEffect.NAVIGATION))
        assertFalse(masterOff.isEffectEnabled(UiEffect.CAROUSEL))
        assertFalse(masterOff.isEffectEnabled(UiEffect.BACKDROP_MOTION))
        assertTrue(masterOff.supporterAmbientFx)
        assertTrue(masterOff.uiScanlines)
        assertEquals(disabled, masterOff.disabledUiEffects)

        // Turning master back ON restores exact prior per-effect choices
        val masterRestored = masterOff.copy(coolAnimations = true)
        assertTrue(masterRestored.animates(UiEffect.NAVIGATION))
        assertTrue(masterRestored.animates(UiEffect.FOCUS))
        assertFalse(masterRestored.animates(UiEffect.CAROUSEL))
        assertFalse(masterRestored.animates(UiEffect.BACKDROP_MOTION))
        assertTrue(masterRestored.effectiveAmbientFx)
        assertTrue(masterRestored.uiScanlines)
    }

    @Test
    fun pixelFontSafeFallsBackForTurkishDiacriticsAndKeepsPixelFontForAscii() {
        // Turkish headers with dotted/dotless/diacritic characters fall back to FontFamily.Default
        assertTrue(hasTurkishDiacritics("DESTEKÇİLERE ÖZEL"))
        assertTrue(hasTurkishDiacritics("ARAYÜZ BİÇİMİ"))
        assertTrue(hasTurkishDiacritics("GÖRSEL EFEKTLER"))
        assertTrue(hasTurkishDiacritics("Kısayollar"))
        assertTrue(hasTurkishDiacritics("Bağlı"))
        assertTrue(hasTurkishDiacritics("Işık"))

        assertEquals(FontFamily.Default, pixelFontSafe("DESTEKÇİLERE ÖZEL"))
        assertEquals(FontFamily.Default, pixelFontSafe("ARAYÜZ BİÇİMİ"))
        assertEquals(FontFamily.Default, pixelFontSafe("GÖRSEL EFEKTLER"))
        assertEquals(FontFamily.Default, pixelFontSafe("Kısayollar"))

        // Pure ASCII headers keep PixelFont
        assertFalse(hasTurkishDiacritics("RETROBIT"))
        assertFalse(hasTurkishDiacritics("SUPPORTER PERKS"))
        assertFalse(hasTurkishDiacritics("INTERFACE STYLE"))
        assertEquals(PixelFont, pixelFontSafe("RETROBIT"))
        assertEquals(PixelFont, pixelFontSafe("SUPPORTER PERKS"))
        assertEquals(PixelFont, pixelFontSafe("INTERFACE STYLE"))
    }
}
