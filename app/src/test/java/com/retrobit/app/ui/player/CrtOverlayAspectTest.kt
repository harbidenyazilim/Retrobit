package com.retrobit.app.ui.player

import com.retrobit.app.data.SettingsData
import org.junit.Assert.assertEquals
import org.junit.Test

class CrtOverlayAspectTest {
    @Test fun neoGeoOriginalUsesGeolithViewport() {
        assertEquals(320f / 224f, crtOverlayAspect("neogeo", "game.neo", SettingsData.SCREEN_SIZE_ORIGINAL), 0f)
    }

    @Test fun honorsExplicitRatiosAndOtherConsoles() {
        assertEquals(4f / 3f, crtOverlayAspect("neogeo", "game.neo", SettingsData.SCREEN_SIZE_4_3), 0f)
        assertEquals(0f, crtOverlayAspect("neogeo", "game.neo", SettingsData.SCREEN_SIZE_STRETCH), 0f)
        assertEquals(
            touchScreenAspect("gba", "game.gba"),
            crtOverlayAspect("gba", "game.gba", SettingsData.SCREEN_SIZE_ORIGINAL),
            0f
        )
    }

    @Test fun segaAndNeoGeoShareSurfaceAndGlassGeometry() {
        for (rom in listOf("test.neo", "test.md", "test.sms", "test.gg")) {
            val id = if (rom.endsWith(".neo")) "neogeo" else "genesis"
            for (size in listOf(SettingsData.SCREEN_SIZE_ORIGINAL, SettingsData.SCREEN_SIZE_4_3, SettingsData.SCREEN_SIZE_STRETCH)) {
                assertEquals(crtOverlayAspect(id, rom, size), playerViewportAspect(id, rom, size, SettingsData.SHADER_CRT), 0f)
            }
        }
    }

    @Test fun gearHasNonZeroOriginalAspectEvenWithoutOverlay() {
        val original = SettingsData.SCREEN_SIZE_ORIGINAL
        val plain = SettingsData.SHADER_DEFAULT
        for (rom in listOf("game.sms", "game.SG")) {
            assertEquals(4f / 3f, playerViewportAspect("genesis", rom, original, plain), 0f)
        }
        assertEquals(160f / 144f, playerViewportAspect("genesis", "game.GG", original, plain), 0f)
        assertEquals(-1f, playerViewportAspect("genesis", "game.md", original, plain), 0f)
        assertEquals(true, isMvsMemoryTest(IntArray(48) { if (it < 27) 0x08ec18 else 0 }))
        assertEquals(false, isMvsMemoryTest(IntArray(48) { 0xffffff }))
    }
}
