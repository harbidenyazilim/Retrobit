package com.retrobit.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.retrobit.app.ui.player.darkenBody
import com.retrobit.app.ui.player.isDarkColor
import com.retrobit.app.ui.player.lightenBody
import com.retrobit.app.ui.player.readableCaption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinDarkTest {
    @Test
    fun brightBodyTakesOnCharcoalTint() {
        val original = Color(0xFFCBC9D6)
        val dark = darkenBody(original)
        assertFalse(isDarkColor(original))
        assertTrue(isDarkColor(dark))
        assertEquals(lerp(original, Color(0xFF151518), 0.80f), dark)
    }

    @Test
    fun blackControlsAreLiftedSlightly() {
        val lifted = darkenBody(Color.Black)
        assertTrue(lifted.luminance() > 0f)
        assertTrue(lifted.luminance() < 0.03f)
    }

    @Test
    fun darkConsoleGetsLightBody() {
        val original = Color(0xFF21212A)
        val light = lightenBody(original)
        assertTrue(isDarkColor(original))
        assertFalse(isDarkColor(light))
        assertEquals(lerp(original, Color(0xFFE6E6EA), 0.85f), light)
    }

    @Test
    fun captionsContrastWithDarkLightAndIntermediateSurfaces() {
        for (surface in listOf(Color(0xFF151518), Color(0xFFE6E6EA), Color(0xFF767676))) {
            for (caption in listOf(surface, Color.Transparent, Color.White, Color.Black)) {
                val ink = readableCaption(caption, surface).compositeOver(surface).luminance()
                val body = surface.luminance()
                assertTrue((maxOf(ink, body) + 0.05f) / (minOf(ink, body) + 0.05f) >= 4.5f)
            }
        }
        assertEquals(Color.White, readableCaption(Color.White, Color.Black))
        assertEquals(Color.Black, readableCaption(Color.Black, Color.White))
    }
}
