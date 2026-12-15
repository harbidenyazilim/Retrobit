package com.retrobit.app.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MenuOverflowTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun bothColumnsReachTheirLastRowOnShortScreens() {
        compose.setContent {
            MenuOverflowBody(Modifier.width(600.dp).height(160.dp)) {
                Row {
                    repeat(2) { column ->
                        Column(Modifier.weight(1f)) {
                            repeat(10) { row ->
                                Text("column $column row $row", Modifier.height(48.dp))
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("column 1 row 9").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("column 0 row 0").performScrollTo().assertIsDisplayed()
    }
}
