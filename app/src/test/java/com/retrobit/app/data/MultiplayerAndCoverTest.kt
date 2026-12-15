package com.retrobit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerAndCoverTest {

    @Test
    fun archiveCoverLookupUsesOriginalDiscNameBeforeSanitizedAndDisplayNames() {
        val game = LibraryGame(id = "1", title = "Crash Bandicoot", consoleId = "ps1",
            filePath = "content://provider/archive#game", fileName = "Crash Bandicoot (USA).cue",
            pendingEntry = "PS1/Crash Bandicoot (USA)/Crash Bandicoot (USA).cue")
        assertEquals(listOf("Crash Bandicoot (USA)", "Crash Bandicoot"), libraryCoverNames(game))
    }

    @Test
    fun maxPlayersCountParsesSingleRangesAndMissingValues() {
        assertEquals(1, GameMetadata(players = "1").maxPlayersCount())
        assertEquals(2, GameMetadata(players = "2").maxPlayersCount())
        assertEquals(2, GameMetadata(players = "1-2").maxPlayersCount())
        assertEquals(4, GameMetadata(players = "1–4").maxPlayersCount())
        assertEquals(4, GameMetadata(players = "2 to 4 players").maxPlayersCount())
        assertNull(GameMetadata(players = "").maxPlayersCount())
        assertNull(GameMetadata(players = null).maxPlayersCount())
    }

    @Test
    fun isMultiplayerReflectsTwoOrMorePlayersOnly() {
        assertFalse(GameMetadata(players = "1").isMultiplayer)
        assertFalse(GameMetadata(players = null).isMultiplayer)
        assertTrue(GameMetadata(players = "2").isMultiplayer)
        assertTrue(GameMetadata(players = "1-2").isMultiplayer)
        assertTrue(GameMetadata(players = "1-4").isMultiplayer)
    }

    @Test
    fun multiplayerHintForTitleMatchesFourPlayerAndTwoPlayerClassics() {
        val mk64 = GameMetadataRepository.multiplayerHintForTitle("Mario Kart 64 (USA)")
        assertEquals("1-4", mk64?.players)
        assertEquals(GameMetadataRepository.SOURCE_HINT, mk64?.source)
        assertTrue(mk64?.isMultiplayer == true)

        val contra = GameMetadataRepository.multiplayerHintForTitle("Contra (USA)")
        assertEquals("1-2", contra?.players)
        assertEquals(GameMetadataRepository.SOURCE_HINT, contra?.source)
        assertTrue(contra?.isMultiplayer == true)

        val zelda = GameMetadataRepository.multiplayerHintForTitle("The Legend of Zelda (USA)")
        assertNull(zelda)

        val microscope = GameMetadataRepository.multiplayerHintForTitle("Microscope Adventure (USA)")
        assertNull(microscope)

        val microMachines = GameMetadataRepository.multiplayerHintForTitle("Micro Machines (USA)")
        assertEquals("1-4", microMachines?.players)

        val smw = GameMetadataRepository.multiplayerHintForTitle("Super Mario World (USA)")
        assertEquals("1-2", smw?.players)
        assertTrue(smw?.isMultiplayer == true)

        val wars = GameMetadataRepository.multiplayerHintForTitle("Advance Wars (USA)")
        assertEquals("1-2", wars?.players)
        assertTrue(wars?.isMultiplayer == true)
    }

    @Test
    fun phonePadGuideDefaultsToWifiAndAssignsRolesByLayout() {
        assertEquals(PhonePadConnectionMethod.WIFI, PhonePadConnectionMethod.DEFAULT)

        val tvGuide = phonePadGuide(SettingsData.LAYOUT_TV)
        assertEquals(PhonePadRole.RECEIVER, tvGuide.role)
        assertTrue(tvGuide.showWifiStabilityNote)
        assertEquals(tvGuide.wifiSteps, tvGuide.steps)

        val phoneGuide = phonePadGuide(SettingsData.LAYOUT_PHONE)
        assertEquals(PhonePadRole.SENDER, phoneGuide.role)
        assertFalse(phoneGuide.showWifiStabilityNote)
        assertEquals(phoneGuide.wifiSteps, phoneGuide.steps)
    }
}
