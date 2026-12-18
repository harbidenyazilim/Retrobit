package com.retrobit.app.data

import com.retrobit.app.ui.minigames.GameId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupporterDefaultsTest {
    @org.junit.Test fun onlyPlayPurchasesOrExplicitTestSourcesSurvive() {
        org.junit.Assert.assertTrue(SettingsData.acceptsSupporterSource("play", false))
        org.junit.Assert.assertTrue(SettingsData.acceptsSupporterSource("test", true))
        org.junit.Assert.assertFalse(SettingsData.acceptsSupporterSource("test", false))
        org.junit.Assert.assertFalse(SettingsData.acceptsSupporterSource("legacy", true))
        org.junit.Assert.assertFalse(SettingsData.acceptsSupporterSource(null, false))
    }


    @Test
    fun cloudPassGrantsPerksWithoutChangingPermanentOwnership() {
        val stored = SettingsData()
        val subscribed = stored.withCloudPass(true)
        assertTrue(subscribed.supporterViaCloudPass)
        assertTrue(subscribed.retroTheme)
        assertTrue(subscribed.effectiveLibraryShelf)
        assertEquals(SettingsData.SUPPORTER_SLOTS, subscribed.saveSlots)
        assertEquals(SettingsData.TOUCH_THEME_CONSOLE, subscribed.touchThemeFor("nes"))
        assertFalse(subscribed.supporterPackPurchased)
        assertFalse(stored.withCloudPass(false).supporterUnlocked)

        val purchased = stored.copy(supporterUnlocked = true, supporterSource = SettingsData.SUPPORTER_SOURCE_PLAY)
        assertTrue(purchased.withCloudPass(false).supporterPackPurchased)
        assertFalse(purchased.withCloudPass(true).supporterViaCloudPass)
    }

    @Test
    fun unlockedDefaultsActivateAllSupporterFeaturesInDataModel() {
        val base = SettingsData(
            supporterUnlocked = false,
            retroThemeTest = false,
            libraryShelf = false,
            coolAnimations = true,
            uiScanlines = false,
            supporterAmbientFx = true,
            materialPalette = "sage",
            touchTheme = SettingsData.TOUCH_THEME_MINIMAL
        )
        assertFalse(base.retroTheme)
        assertFalse(base.effectiveLibraryShelf)
        assertFalse(base.effectiveAmbientFx)
        assertEquals(SettingsData.PALETTE_ORION, base.effectiveMaterialPalette)
        assertEquals(SettingsData.BACKDROP_DEFAULT, base.backdropFor("nes"))

        val unlocked = base.copy(
            supporterUnlocked = true,
            retroThemeTest = true,
            libraryShelf = true,
            coolAnimations = true,
            uiScanlines = true,
            supporterAmbientFx = true,
            materialPalette = "sage",
            touchTheme = SettingsData.TOUCH_THEME_CONSOLE,
            consoleBackdrops = mapOf("nes" to SettingsData.BACKDROP_ART2, "snes" to "custom:snes_1.jpg")
        )
        assertTrue(unlocked.retroTheme)
        assertTrue(unlocked.effectiveLibraryShelf)
        assertTrue(unlocked.effectiveAmbientFx)
        assertEquals("sage", unlocked.effectiveMaterialPalette)
        assertEquals(SettingsData.BACKDROP_ART2, unlocked.backdropFor("nes"))
        assertEquals("custom:snes_1.jpg", unlocked.backdropFor("snes"))
        assertEquals(SettingsData.BACKDROP_DEFAULT, unlocked.backdropFor("ps1"))
        assertEquals(SettingsData.BACKDROP_DEFAULT, unlocked.backdropFor(null))
    }

    @Test
    fun refinedMiniGamesCatalogueHasFourGames() {
        assertEquals(4, GameId.entries.size)
        assertEquals(
            listOf(GameId.SNAKE, GameId.G2048, GameId.BRICKS, GameId.BLOCKS),
            GameId.entries
        )
    }
}
