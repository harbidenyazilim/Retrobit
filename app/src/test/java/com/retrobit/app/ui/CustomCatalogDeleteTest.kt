package com.retrobit.app.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.retrobit.app.ui.screens.deleteCharacter
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomCatalogDeleteTest {
    @Test
    fun backspaceAndForwardDeleteAtEachEndAndInTheMiddle() {
        verify("abc", 0, true, "abc", 0)
        verify("abc", 0, false, "bc", 0)
        verify("abc", 1, true, "bc", 0)
        verify("abc", 1, false, "ac", 1)
        verify("abc", 3, true, "ab", 2)
        verify("abc", 3, false, "abc", 3)
        verify("", 0, true, "", 0)
        verify("", 0, false, "", 0)
    }

    @Test
    fun removesSelectionsInEitherDirectionAndClearsComposition() {
        val selected = TextFieldValue("catalog", selection = TextRange(5, 2), composition = TextRange(2, 5))
        for (backward in listOf(false, true)) {
            assertEquals(TextFieldValue("caog", TextRange(2)), selected.deleteCharacter(backward))
        }
        val clamped = TextFieldValue("abc", selection = TextRange(90, 1))
        assertEquals(TextFieldValue("a", TextRange(1)), clamped.deleteCharacter(backward = false))
    }

    @Test
    fun removesWholeEmojiAndCombiningSequences() {
        val emoji = "\u2764\uFE0F"
        val text = "a${emoji}b"
        verify(text, 1 + emoji.length, true, "ab", 1)
        verify(text, 1, false, "ab", 1)
        verify(text, 2, true, "ab", 1)
        verify(text, 2, false, "ab", 1)
        verify("a\uD83D\uDE00", 3, true, "a", 1)
        verify("e\u0301", 0, false, "", 0)
    }

    private fun verify(text: String, cursor: Int, backward: Boolean, expected: String, expectedCursor: Int) {
        val value = TextFieldValue(text, selection = TextRange(cursor))
        assertEquals(TextFieldValue(expected, selection = TextRange(expectedCursor)), value.deleteCharacter(backward))
    }
}
