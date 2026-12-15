package com.retrobit.app

import com.retrobit.app.ui.canOpenRouteDuringImport
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiBox1256FixesTest {
    @Test
    fun settingsHelpAndExistingHomeDestinationsRemainAccessibleDuringImport() {
        for (route in listOf("settings", "settings/library", "help", "about", "systems", "arcade")) {
            assertTrue(route, canOpenRouteDuringImport(route))
        }
    }

    @Test
    fun libraryAndPhonepadDestinationsStayGatedDuringImport() {
        for (route in listOf("search", "favorites", "phonepad", "system/ps1", "libgame/123")) {
            assertFalse(route, canOpenRouteDuringImport(route))
        }
    }
}
