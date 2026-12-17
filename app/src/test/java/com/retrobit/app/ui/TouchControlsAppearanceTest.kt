package com.retrobit.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.retrobit.app.data.TouchElementIds
import com.retrobit.app.ui.player.readableTouchGlyph
import com.retrobit.app.ui.player.touchUtilityIcon
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchControlsAppearanceTest {
    @Test fun genesisLabelsStayReadableOnNeutralAndHarmonizedFills() {
        val segaNeutral = Color(0xFFE2E8F0)
        val white = Color.White
        val darkSurface = Color(0xFF2B2930)

        assertTrue(abs(white.luminance() - segaNeutral.luminance()) < 0.25f)
        assertTrue(abs(readableTouchGlyph(white, segaNeutral).luminance() - segaNeutral.luminance()) >= 0.25f)
        assertEquals(white, readableTouchGlyph(white, darkSurface))
    }

    @Test fun utilityButtonsUseMaterialVectors() {
        val utilities = mapOf(
            TouchElementIds.MENU to Icons.Rounded.Menu,
            "hide_touch" to Icons.Rounded.VisibilityOff,
            TouchElementIds.EXIT to Icons.Rounded.Close,
            TouchElementIds.QUICK_SAVE to Icons.Rounded.Save,
            TouchElementIds.QUICK_LOAD to Icons.Rounded.Restore
        )
        utilities.forEach { (id, vector) ->
            val icon = requireNotNull(touchUtilityIcon(id))
            assertEquals(vector, icon)
            assertFalse('?' in icon.name)
        }
    }
}
