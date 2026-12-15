package com.retrobit.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveGameTitleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun longTitleStaysOnOneLineAndReadable() {
        val title = "Very Long Game Title With Several Words And Extra Edition Names"
        compose.setContent {
            Box(Modifier.width(120.dp)) {
                AdaptiveGameTitle(title, MaterialTheme.typography.titleMedium, Color.White)
            }
        }
        val node = compose.onNodeWithText(title).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
        assertEquals(1, results.last().lineCount)
        assertTrue(results.last().layoutInput.style.fontSize.value >= 11f)
    }
}
