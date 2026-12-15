package com.retrobit.app.ui

import com.retrobit.app.ui.player.SkinBox
import com.retrobit.app.ui.player.SkinSpread
import com.retrobit.app.ui.player.StickDpad
import com.retrobit.app.ui.player.buttonsForConsole
import com.retrobit.app.ui.player.isPreDualShockPs1Game
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickDpadAndSkinSpreadTest {
    @Test fun stickRequiresRadialEdgeAndUsesEightSectors() {
        fun check(x: Float, y: Float, dx: Int, dy: Int) {
            val dir = StickDpad.of(x, y)
            assertEquals(dx, StickDpad.dx(dir))
            assertEquals(dy, StickDpad.dy(dir))
        }
        check(0.79999f, 0f, 0, 0)
        check(0.55f, -0.55f, 0, 0)
        check(0.8f, 0f, 1, 0)
        val xs = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
        val ys = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
        for (sector in xs.indices) for (side in intArrayOf(-1, 1)) {
            val angle = Math.toRadians(sector * 45.0 + side * 22.499)
            check(cos(angle).toFloat(), sin(angle).toFloat(), xs[sector], ys[sector])
        }
    }

    @Test fun onlyDigitalControllersMirror() {
        for (id in listOf("nes", "snes", "gb", "gba", "genesis", "neogeo")) {
            assertTrue(StickDpad.shouldMirrorLeftStickToDpad(id, "default"))
        }
        assertTrue(StickDpad.shouldMirrorLeftStickToDpad("ps1", "ps1_digital"))
        assertTrue(StickDpad.shouldMirrorLeftStickToDpad("ps1", "auto"))
        assertFalse(StickDpad.shouldMirrorLeftStickToDpad("ps1", "ps1_dualshock"))
        assertFalse(StickDpad.shouldMirrorLeftStickToDpad("psp", "default"))
        assertFalse(StickDpad.shouldMirrorLeftStickToDpad("n64", "n64_cstick"))
    }

    @Test fun eachConsoleHasDistinctControls() {
        for (id in listOf("nes", "gb", "gba", "snes", "genesis", "n64", "ps1", "psp", "neogeo")) {
            val buttons = buttonsForConsole(id)
            assertTrue(id, buttons.isNotEmpty())
            assertEquals(id, buttons.size, buttons.distinctBy { it.label }.size)
            assertEquals(id, buttons.size, buttons.distinctBy { it.retroKeyCode }.size)
        }
    }

    @Test fun digitalCompatibilityRecognizesTitleAndFilename() {
        assertTrue(isPreDualShockPs1Game("Crash Bandicoot 1", ""))
        assertTrue(isPreDualShockPs1Game("", "Crash_Bandicoot (USA).chd"))
        assertTrue(isPreDualShockPs1Game("Castlevania - Symphony of the Night", ""))
        assertFalse(isPreDualShockPs1Game("Crash Bandicoot 3: Warped", "Crash Bandicoot - Warped.chd"))
        assertFalse(isPreDualShockPs1Game("Ape Escape", "Ape Escape (USA).cue"))
    }

    @Test fun scalingMovesGroupsTogetherAndFindsLargestFittingSize() {
        val stock = listOf(SkinBox("B", 12f, 12f, 12f, 12f, "face"),
            SkinBox("A", 28f, 12f, 12f, 12f, "face"), SkinBox("R", 48f, 12f, 14f, 12f, "shoulder"))
        val fitted = requireNotNull(SkinSpread.fit(stock, 68f, 24f, 3f))
        val scale = fitted.first().w / stock.first().w
        assertEquals((68f - SkinSpread.SPREAD_GAP_DP) / 42f, scale, 0.001f)
        assertEquals(16f * scale, fitted[1].cx - fitted[0].cx, 0.001f)
        for ((i, a) in fitted.withIndex()) {
            assertTrue(a.cx - a.w / 2 >= -0.001f && a.cx + a.w / 2 <= 68.001f)
            assertTrue(a.cy - a.h / 2 >= -0.001f && a.cy + a.h / 2 <= 24.001f)
            for (b in fitted.drop(i + 1)) {
                assertTrue(abs(a.cx - b.cx) >= (a.w + b.w) / 2 || abs(a.cy - b.cy) >= (a.h + b.h) / 2)
            }
        }
    }
}
