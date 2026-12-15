package com.retrobit.app

import android.view.KeyEvent
import com.retrobit.app.ui.components.GamepadInput
import com.retrobit.app.ui.components.HatDpad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class P3qInputFixesTest {

    @Test
    fun keyboardLAndRPassThroughUnmodified() {
        assertEquals(KeyEvent.KEYCODE_L, GamepadInput.canonicalKey(KeyEvent.KEYCODE_L, isRealPad = false))
        assertEquals(KeyEvent.KEYCODE_R, GamepadInput.canonicalKey(KeyEvent.KEYCODE_R, isRealPad = false))
    }

    @Test
    fun realPadShoulderKeysStillCanonicalize() {
        assertEquals(KeyEvent.KEYCODE_BUTTON_L1, GamepadInput.canonicalKey(KeyEvent.KEYCODE_L, isRealPad = true))
        assertEquals(KeyEvent.KEYCODE_BUTTON_R1, GamepadInput.canonicalKey(KeyEvent.KEYCODE_R, isRealPad = true))
        assertEquals(KeyEvent.KEYCODE_BUTTON_L1, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_5, isRealPad = true))
        assertEquals(KeyEvent.KEYCODE_BUTTON_R1, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_6, isRealPad = true))
        assertEquals(KeyEvent.KEYCODE_BUTTON_L1, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_L1, isRealPad = false))
        assertEquals(KeyEvent.KEYCODE_BUTTON_R1, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_R1, isRealPad = false))
    }

    @Test
    fun hatDpadEmitsEdgeTriggeredDownAndUpEvents() {
        val hat = HatDpad()
        val events = mutableListOf<Triple<Int, Int, Long>>()
        val emit: (Int, Int, Long) -> Unit = { action, key, downTime ->
            events += Triple(action, key, downTime)
        }

        // Neutral -> no events
        assertFalse(hat.update(0f, 0f, 100L, emit))
        assertTrue(events.isEmpty())

        // Press right -> ACTION_DOWN DPAD_RIGHT
        assertTrue(hat.update(1f, 0f, 200L, emit))
        assertEquals(listOf(Triple(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, 200L)), events)

        // Steady hold -> no duplicate events
        events.clear()
        assertFalse(hat.update(1f, 0f, 250L, emit))
        assertTrue(events.isEmpty())

        // Reversal right -> left emits UP(RIGHT) then DOWN(LEFT)
        assertTrue(hat.update(-1f, 0f, 300L, emit))
        assertEquals(
            listOf(
                Triple(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT, 200L),
                Triple(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, 300L)
            ),
            events
        )

        // Release to neutral -> ACTION_UP DPAD_LEFT
        events.clear()
        assertTrue(hat.update(0f, 0f, 400L, emit))
        assertEquals(listOf(Triple(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT, 300L)), events)

        // Vertical axis press + release
        events.clear()
        assertTrue(hat.update(0f, -1f, 500L, emit))
        assertTrue(hat.update(0f, 0f, 600L, emit))
        assertEquals(
            listOf(
                Triple(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, 500L),
                Triple(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP, 500L)
            ),
            events
        )
    }
}
