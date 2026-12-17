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
}
