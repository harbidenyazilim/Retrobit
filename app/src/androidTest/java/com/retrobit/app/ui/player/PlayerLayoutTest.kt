package com.retrobit.app.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.GamepadPrefs
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.components.LocalConstrained
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.LocalUiEffects
import com.retrobit.app.ui.screens.CarouselEntry
import com.retrobit.app.ui.screens.LauncherCarousel
import com.retrobit.app.ui.screens.SystemCarousel
import com.retrobit.app.ui.theme.RetrobitTheme
import org.junit.Rule
import org.junit.Test

class PlayerLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tvCardsStayCenteredThroughWrapAndFocusChanges() {
        val config = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration
        org.junit.Assume.assumeTrue(config.touchscreen == android.content.res.Configuration.TOUCHSCREEN_NOTOUCH)
        val entries = ConsoleCatalog.consoles.map { CarouselEntry(it) }
        val cards = mutableStateMapOf<String, FocusRequester>()
        val index = mutableIntStateOf(0)
        val scrollEvents = mutableListOf<Int>()
        compose.setContent {
            RetrobitTheme {
                CompositionLocalProvider(
                    LocalIsTv provides true,
                    LocalConstrained provides true,
                    LocalRetroTheme provides false,
                    LocalUiEffects provides SettingsData(coolAnimations = false)
                ) {
                    LauncherCarousel(
                        entries, emptyMap(), { index.intValue }, true, cards,
                        onCardFocused = { index.intValue = it },
                        onTapPanel = { index.intValue = it },
                        onSettle = { scrollEvents.add(it) },
                        modifier = Modifier.width(820.dp).height(150.dp)
                    )
                }
            }
        }
        var center: Float? = null
        for (i in listOf(0, entries.lastIndex, 0) + entries.indices + entries.indices.reversed()) {
            val entry = entries[i]
            compose.runOnIdle { cards.getValue(entry.id).requestFocus() }
            compose.waitForIdle()
            val node = compose.onNodeWithContentDescription("${entry.console!!.name}, 0")
            node.assertIsFocused().assertIsSelected()
            val x = node.fetchSemanticsNode().boundsInRoot.center.x
            val target = center ?: x.also { center = it }
            check(kotlin.math.abs(x - target) < 2f && x > 0f)
            check(scrollEvents.isEmpty()) { "Focus also moved the scroll position: $scrollEvents" }
        }
    }

    @Test fun phoneShowsTwoWholeNeighborsAndLiveLayout() {
        val entries = listOf("genesis", "neogeo", "snes").map { CarouselEntry(checkNotNull(ConsoleCatalog.get(it))) }
        val cards = mutableStateMapOf<String, FocusRequester>()
        compose.setContent {
            RetrobitTheme {
                CompositionLocalProvider(LocalIsTv provides false, LocalRetroTheme provides true) {
                    Column(Modifier.width(370.dp)) {
                        SystemCarousel(entries, emptyMap(), 1, true, cards,
                            {}, {}, {}, Modifier.width(370.dp).height(142.dp))
                        ControllerDiagram("neogeo", "Neo Geo", "game.neo", "default", GamepadPrefs(), null)
                    }
                }
            }
        }
        compose.runOnIdle { cards.getValue("neogeo").requestFocus() }
        compose.waitForIdle()
        val bounds = entries.map {
            compose.onNodeWithContentDescription("${it.console!!.name}, 0").fetchSemanticsNode().boundsInRoot
        }
        check(kotlin.math.abs(bounds[1].center.x - (bounds[0].center.x + bounds[2].center.x) / 2f) < 3f)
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
