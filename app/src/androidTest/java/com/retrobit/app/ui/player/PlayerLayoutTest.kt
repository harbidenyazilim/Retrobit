package com.retrobit.app.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.GamepadPrefs
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.screens.CarouselEntry
import com.retrobit.app.ui.screens.SystemCarousel
import com.retrobit.app.ui.theme.RetrobitTheme
import org.junit.Rule
import org.junit.Test

class PlayerLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun phoneShowsTwoWholeNeighborsAndLiveLayout() {
        val entries = listOf("genesis", "neogeo", "snes").map { CarouselEntry(checkNotNull(ConsoleCatalog.get(it))) }
        compose.setContent {
            RetrobitTheme {
                CompositionLocalProvider(LocalIsTv provides false, LocalRetroTheme provides true) {
                    Column(Modifier.width(370.dp)) {
                        SystemCarousel(entries, emptyMap(), 1, true, remember { mutableStateMapOf<String, FocusRequester>() },
                            {}, {}, {}, Modifier.width(370.dp).height(142.dp))
                        ControllerDiagram("neogeo", "Neo Geo", "game.neo", "default", GamepadPrefs(), null)
                    }
                }
            }
        }
        compose.waitForIdle()
        val bounds = entries.map {
            compose.onNodeWithContentDescription("${it.console!!.name}, 0").fetchSemanticsNode().boundsInRoot
        }
        check(bounds.first().width > bounds[1].width * .82f && bounds.last().width > bounds[1].width * .82f)
        check(bounds.zipWithNext().all { (left, right) -> left.right <= right.left })
        compose.onNodeWithContentDescription("A → B", substring = true).assertExists()
        val runner = InstrumentationRegistry.getInstrumentation()
        if (runner.targetContext.packageName == "com.retrobit.testlab") {
            val image = checkNotNull(runner.uiAutomation.takeScreenshot())
            java.io.File(runner.targetContext.filesDir, "layout.png").outputStream().use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, it)
            }
            image.recycle()
        }
    }
}
