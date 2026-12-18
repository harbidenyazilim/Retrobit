package com.retrobit.app.ui.minigames

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.retrobit.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class MiniGamesUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun catalogDisplaysGameNames() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MiniGamesScreen(importing = false, progress = null, onExit = {})
        }
        compose.onNodeWithTag("mini_games_grid").assertIsDisplayed()
        GameId.entries.forEach { game ->
            compose.onNodeWithText(context.getString(game.nameRes)).assertIsDisplayed()
        }
    }

    @Test
    fun gameAndHubBackReturnOneLevelAtATime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = context.resources.configuration
        assumeTrue(configuration.screenWidthDp >= 320)
        val title = context.getString(R.string.arcade_title)
        val snake = context.getString(R.string.arcade_snake_name)
        var exits = 0

        compose.setContent {
            MiniGamesScreen(importing = false, progress = null, onExit = { exits++ })
        }

        compose.onNodeWithText(snake).performTouchInput { click(center) }
        compose.onNodeWithTag("mini_game_board").assertIsDisplayed()
        compose.onRoot().performKeyInput { keyClick(Key.ButtonB) }
        compose.onNodeWithText(title).assertIsDisplayed()

        compose.onNodeWithText(snake).performTouchInput { click(center) }
        compose.onNodeWithTag("mini_game_board").assertIsDisplayed()
        compose.onRoot().performKeyInput { keyClick(Key.ButtonB) }
        compose.onNodeWithText(title).assertIsDisplayed()
        pressBack()

        assertEquals(1, exits)
    }

    @Test
    fun everyCatalogEntryOpensWithTouchAndReturnsToTheHub() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MiniGamesScreen(importing = false, progress = null, onExit = {})
        }

        GameId.entries.forEach { game ->
            val name = context.getString(game.nameRes)
            compose.onNodeWithText(name).performTouchInput { click(center) }
            compose.onNodeWithTag("mini_game_board").assertIsDisplayed()
            compose.onRoot().performKeyInput { keyClick(Key.ButtonB) }
            compose.onNodeWithTag("mini_games_grid").assertIsDisplayed()
        }
    }

    @Test
    fun readyPanelStartsBricksAndBackReturnsToHub() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bricks = context.getString(GameId.BRICKS.nameRes)
        val ready = context.getString(R.string.arcade_ready)
        compose.setContent {
            MiniGamesScreen(importing = false, progress = null, onExit = {})
        }

        compose.onNodeWithText(bricks).performTouchInput { click(center) }
        compose.onNodeWithText(bricks).assertIsDisplayed()
        compose.onNodeWithText(ready).assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText(ready).performClick()
            compose.mainClock.advanceTimeBy(100)
            compose.onNodeWithText(ready).assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onRoot().performKeyInput { keyClick(Key.ButtonB) }
        compose.onNodeWithTag("mini_games_grid").assertIsDisplayed()
    }

    @Test
    fun snakeWaitsForStartBeforeAdvancing() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val snake = context.getString(R.string.arcade_snake_name)
        val ready = context.getString(R.string.arcade_ready)
        val gameOver = context.getString(R.string.arcade_game_over)
        compose.setContent {
            MiniGamesScreen(importing = false, progress = null, onExit = {})
        }

        compose.onNodeWithText(snake).performTouchInput { click(center) }
        val readyNode = compose.onNodeWithText(ready)
        readyNode.assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            compose.mainClock.advanceTimeBy(1_000)
            readyNode.assertIsDisplayed()
            compose.onNodeWithText(gameOver).assertDoesNotExist()
            readyNode.performClick()
            compose.mainClock.advanceTimeBy(100)
            readyNode.assertDoesNotExist()
            compose.onNodeWithText(gameOver).assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onRoot().performKeyInput { keyClick(Key.ButtonB) }
        compose.onNodeWithTag("mini_games_grid").assertIsDisplayed()
    }

    @Test
    fun minesGamepadMovesFlagsAndRevealsThroughTheFocusedBoard() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val game = GameId.entries.firstOrNull { it.name == "MINES" }
        org.junit.Assume.assumeNotNull(game)
        val mines = context.getString(requireNotNull(game).nameRes)
        val ready = context.getString(R.string.arcade_ready)
        compose.setContent {
            MiniGamesScreen(importing = false, progress = null, onExit = {})
        }

        compose.onNodeWithText(mines).performTouchInput { click(center) }
        compose.onNodeWithText(ready).assertIsDisplayed()
        compose.onRoot().performKeyInput { keyClick(Key.ButtonA) }
        compose.onNodeWithText(ready).assertDoesNotExist()
        compose.onRoot().performKeyInput { keyClick(Key.DirectionRight) }
        compose.onRoot().performKeyInput { keyClick(Key.ButtonY) }
        compose.onRoot().performKeyInput { keyClick(Key.ButtonA) }
        compose.onNodeWithTag("mini_game_score").assertScore(0)
        compose.onRoot().performKeyInput { keyClick(Key.ButtonY) }
        compose.onRoot().performKeyInput { keyClick(Key.ButtonA) }
        compose.onNodeWithTag("mini_game_score").assertScoreAtLeast(10)
    }

    @Test
    fun minesDirectTouchLongPressFlagsAndTapReveals() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val game = GameId.entries.firstOrNull { it.name == "MINES" }
        org.junit.Assume.assumeNotNull(game)
        val mines = context.getString(requireNotNull(game).nameRes)
        val ready = context.getString(R.string.arcade_ready)
        compose.setContent {
            MiniGamesScreen(importing = false, progress = null, onExit = {})
        }

        compose.onNodeWithText(mines).performTouchInput { click(center) }
        val board = compose.onNodeWithTag("mini_game_board")
        board.performTouchInput { click(center) }
        compose.onNodeWithText(ready).assertDoesNotExist()
        board.performTouchInput { longClick(center) }
        compose.onNodeWithTag("mini_game_score").assertScore(0)
        compose.onRoot().performKeyInput { keyClick(Key.ButtonY) }
        board.performTouchInput { click(center) }
        compose.onNodeWithTag("mini_game_score").assertScoreAtLeast(10)
    }

    @Test
    fun sharedControlsRouteSwipeAimPressGamepadAndTerminalConfirm() {
        var mode by mutableStateOf(TouchMode.Swipe)
        var over by mutableStateOf(false)
        val directions = mutableListOf<Key>()
        val aims = mutableListOf<Float>()
        var confirms = 0
        var marks = 0
        compose.setContent {
            GameScaffold(
                game = GameId.SNAKE,
                score = 0,
                best = 0,
                gameOver = over,
                newBest = false,
                importing = false,
                progress = null,
                onConfirm = { confirms++; over = false },
                onDirection = { directions += it },
                onBack = {},
                touch = mode,
                onAim = { aims += it },
                onMark = { marks++ },
                markLabel = "Mark"
            ) { modifier -> Box(modifier) }
        }

        val board = compose.onNodeWithTag("mini_game_board")
        board.performTouchInput {
            swipe(start = Offset(center.x - 80f, center.y), end = Offset(center.x + 80f, center.y))
        }
        compose.runOnIdle { assertEquals(listOf(Key.DirectionRight), directions) }

        compose.runOnIdle { mode = TouchMode.Aim }
        board.performTouchInput {
            down(center)
            moveTo(Offset(center.x * 1.2f, center.y))
            up()
        }
        compose.runOnIdle { assertTrue(aims.any { it > 0.6f }) }

        compose.runOnIdle { mode = TouchMode.Press }
        board.performTouchInput { click(center) }
        compose.onRoot().performKeyInput { keyClick(Key.ButtonA) }
        compose.onRoot().performKeyInput { keyClick(Key.ButtonY) }
        compose.onRoot().performKeyInput { keyClick(Key.DirectionDown) }
        compose.runOnIdle {
            assertEquals(2, confirms)
            assertEquals(1, marks)
            assertEquals(Key.DirectionDown, directions.last())
        }

        val gameOver = compose.onNodeWithText(
            InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.arcade_game_over)
        )
        compose.runOnIdle { over = true }
        gameOver.assertIsDisplayed()
        compose.onRoot().performKeyInput { keyClick(Key.ButtonA) }
        gameOver.assertDoesNotExist()
        compose.runOnIdle { assertEquals(3, confirms) }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertScore(expected: Int) {
        assertScoreAtLeast(expected)
        val actual = fetchSemanticsNode().config[SemanticsProperties.Text].single().text.toInt()
        assertEquals(expected, actual)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertScoreAtLeast(minimum: Int) {
        val actual = fetchSemanticsNode().config[SemanticsProperties.Text].single().text.toInt()
        assertTrue("Score $actual must be at least $minimum", actual >= minimum)
    }

    private fun androidx.compose.ui.test.KeyInjectionScope.keyClick(key: Key) {
        keyDown(key)
        keyUp(key)
    }
}
