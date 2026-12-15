package com.retrobit.app.ui

import com.retrobit.app.ui.player.LightGunGames.isLightGunGame
import com.retrobit.app.ui.player.ScreenSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcadunePhase2BTest {
    @Test fun screenSizeMapsStoredPresetsToAspectRatios() {
        assertEquals(-1f, ScreenSize.ratioOf("original"), 0f)
        assertEquals(0f, ScreenSize.ratioOf("stretch"), 0f)
        assertEquals(4f / 3f, ScreenSize.ratioOf("4_3"), 0f)
        assertEquals(16f / 9f, ScreenSize.ratioOf("16_9"), 0f)
        assertEquals(3f / 2f, ScreenSize.ratioOf("3_2"), 0f)
        assertEquals(1f, ScreenSize.ratioOf("1_1"), 0f)
        assertEquals(-1f, ScreenSize.ratioOf("unknown"), 0f)
    }

    @Test fun nesAndSnesMatchWholeWordsInTitleOrFileName() {
        assertTrue(isLightGunGame("nes", "Duck Hunt", "game.nes"))
        assertTrue(isLightGunGame("nes", "Compilation", "Super Mario Bros + DUCK-HUNT.nes"))
        assertFalse(isLightGunGame("nes", "Super Mario Bros", "Super Mario Bros.nes"))
        assertFalse(isLightGunGame("nes", "Duck Hunter", "game.nes"))
        assertTrue(isLightGunGame("snes", "Yoshi's Safari", "game.sfc"))
        assertFalse(isLightGunGame("gba", "Duck Hunt", "Duck Hunt.gba"))
    }

    @Test fun genesisMatchesOnlyLeadingMasterSystemGunTitles() {
        assertTrue(isLightGunGame("genesis", "Safari Hunt", "game.sms"))
        assertTrue(isLightGunGame("genesis", "Unknown", "Safari Hunt (USA).SMS"))
        assertFalse(isLightGunGame("genesis", "Hang-On & Safari Hunt", "Hang-On & Safari Hunt.sms"))
        assertFalse(isLightGunGame("genesis", "Safari Hunter", "game.sms"))
        assertFalse(isLightGunGame("genesis", "Safari Hunt", "Safari Hunt.md"))
        assertFalse(isLightGunGame("genesis", "Safari Hunt", "Safari Hunt.gg"))
    }
}
