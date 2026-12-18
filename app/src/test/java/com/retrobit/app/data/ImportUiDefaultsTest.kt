package com.retrobit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportUiDefaultsTest {
    @Test fun nestedArchivesEachOccupyOneStepInTheParent() {
        val batch = ArchiveBatchProgress(1)
        val values = mutableListOf<Float>()
        val parent = RomImporter.CollectionProgress { values += batch.update(0, it).fraction!! }
        parent.expect(2)
        parent.opening("first.zip")
        val child = parent.child()
        child.expect(2)
        child.advance("one.nes")
        child.advance("two.nes")
        parent.advance("first.zip")
        parent.opening("second.zip")
        assertEquals(listOf(0f, 0.25f, 0.5f, 0.5f, 0.5f), values)
    }

    @Test fun archiveBatchIncludesScanningAndNeverFinishesEarly() {
        val batch = ArchiveBatchProgress(2)
        assertEquals(0.25f, batch.update(0, ImportProgress(1, 2)).fraction!!, 0f)
        assertEquals(0.5f, batch.update(0, ImportProgress(2, 2)).fraction!!, 0f)
        assertEquals(0.5f, batch.update(1, ImportProgress(scanning = true)).fraction!!, 0f)
        assertEquals(0.75f, batch.update(1, ImportProgress(1, 2)).fraction!!, 0f)
        assertEquals(0.75f, batch.update(1, ImportProgress(scanning = true)).fraction!!, 0f)
        assertTrue(batch.update(1, ImportProgress(2, 2)).fraction!! < 1f)
        assertEquals(1f, batch.completed(1).fraction!!, 0f)
    }


    @Test
    fun firstRunLanguageFollowsSystem() {
        assertEquals(SettingsData.LANGUAGE_SYSTEM, SettingsData().language)
    }

    @Test
    fun explicitLanguageSelectionsArePreserved() {
        for (language in listOf(SettingsData.LANGUAGE_TR, SettingsData.LANGUAGE_ES, SettingsData.LANGUAGE_SYSTEM)) {
            assertEquals(language, SettingsData(language = language).language)
        }
    }

    @Test
    fun artworkDefaultsOnForSupporters() {
        assertTrue(SettingsData().retroThemeTest)
        assertTrue(SettingsData(supporterUnlocked = true).retroTheme)
    }

    @Test
    fun shelfDefaultsOnForSupportersAndStaysLockedOtherwise() {
        assertTrue(SettingsData(supporterUnlocked = true).effectiveLibraryShelf)
        assertFalse(SettingsData().effectiveLibraryShelf)
        assertFalse(SettingsData(supporterUnlocked = true, libraryShelf = false).effectiveLibraryShelf)
    }

    @Test
    fun artworkRemainsLockedWithoutSupporter() {
        assertFalse(SettingsData().retroTheme)
    }

    @Test
    fun explicitStandardSelectionIsPreserved() {
        assertFalse(SettingsData(supporterUnlocked = true, retroThemeTest = false).retroTheme)
    }

    @Test
    fun uiSoundsAreEnabledByDefault() {
        assertTrue(SettingsData().uiSounds)
    }

    @Test
    fun explicitSilentSelectionIsPreserved() {
        assertFalse(SettingsData(uiSounds = false).uiSounds)
    }

    @Test
    fun gameCornerIsVisibleByDefaultAndCanBeHidden() {
        assertTrue(SettingsData().showGameCorner)
        assertFalse(SettingsData(showGameCorner = false).showGameCorner)
    }

    @Test
    fun consoleControlsDefaultToOpaqueWithoutReplacingExplicitTranslucency() {
        assertEquals(SettingsData.TOUCH_OPACITY_HIGH, SettingsData().touchOpacity)
        assertEquals(SettingsData.TOUCH_OPACITY_MEDIUM, SettingsData(touchOpacity = SettingsData.TOUCH_OPACITY_MEDIUM).touchOpacity)
    }

    @Test
    fun automaticShaderIsDefaultWithoutReplacingExplicitUnfilteredChoice() {
        assertEquals(SettingsData.SHADER_AUTO, SettingsData().defaultShader)
        assertEquals(SettingsData.SHADER_DEFAULT, SettingsData(defaultShader = SettingsData.SHADER_DEFAULT).defaultShader)
    }

    @Test
    fun constrainedAutoShaderSkipsFragmentEffects() {
        for (console in listOf("neogeo", "gba", "n64", "psp", "ps1")) {
            assertEquals(SettingsData.SHADER_DEFAULT, SettingsData.automaticShader(console, "", constrained = true))
        }
    }

    @Test
    fun automaticShaderUsesLcdForGbAndGba() {
        for ((consoleId, romName) in listOf("gb" to "test.gb", "gba" to "test.gba")) {
            assertEquals(consoleId, SettingsData.SHADER_LCD, SettingsData.automaticShader(consoleId, romName))
        }
    }

    @Test
    fun automaticShaderUsesSharpForPsp() {
        assertEquals(SettingsData.SHADER_SHARP, SettingsData.automaticShader("psp", "test.iso"))
    }

    @Test
    fun automaticShaderUsesLcdForGenesisGameGearFilesIgnoringExtensionCase() {
        for (romName in listOf("test.gg", "test.GG", "folder/test.Gg")) {
            assertEquals(romName, SettingsData.SHADER_LCD, SettingsData.automaticShader("genesis", romName))
        }
    }

    @Test
    fun automaticShaderUsesCrtForGenesisMegaDriveFiles() {
        for (romName in listOf("test.md", "test.MD")) {
            assertEquals(romName, SettingsData.SHADER_CRT, SettingsData.automaticShader("genesis", romName))
        }
    }

    @Test
    fun automaticShaderUsesCrtForHomeConsoles() {
        val games = listOf("nes" to "test.nes", "snes" to "test.sfc", "n64" to "test.z64",
            "ps1" to "test.cue", "genesis" to "test.sms")
        for ((consoleId, romName) in games) {
            assertEquals(consoleId, SettingsData.SHADER_CRT, SettingsData.automaticShader(consoleId, romName))
        }
    }

    @Test
    fun removedConsolesHaveNoBundledCore() {
        assertNull(CoreManager.coreFor("nds", "Game.nds"))
        assertNull(CoreManager.coreFor("atari2600", "Game.a26"))
    }

    @Test
    fun unknownTotalsHaveNoFraction() {
        assertNull(ImportProgress(scanning = true).fraction)
        assertNull(ImportProgress(current = 1, total = -1).fraction)
    }

    @Test
    fun nestedArchiveOpeningHasNoFractionEvenAfterKnownItemsFinish() {
        assertNull(ImportProgress(current = 296, total = 296, note = "game.7z").fraction)
        assertNull(ImportProgress(current = 1, total = 2, scanning = true).fraction)
    }

    @Test
    fun progressReflectsCompletedItems() {
        assertEquals(0f, ImportProgress(current = 0, total = 1).fraction!!, 0f)
        assertEquals(0.5f, ImportProgress(current = 1, total = 2).fraction!!, 0f)
        assertEquals(1f, ImportProgress(current = 2, total = 2).fraction!!, 0f)
    }

    @Test
    fun progressStaysWithinIndicatorBounds() {
        assertEquals(0f, ImportProgress(current = -1, total = 2).fraction!!, 0f)
        assertEquals(1f, ImportProgress(current = 3, total = 2).fraction!!, 0f)
    }
}
