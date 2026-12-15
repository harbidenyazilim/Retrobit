package com.retrobit.app.ui.minigames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MiniGameStateTest {
    @Test
    fun rapidTurnsCannotReverseIntoSnakesNeck() {
        val snake = SnakeState().turn(-24).turn(-1)
        assertEquals(-24, snake.pending)
        assertTrue(snake.tick().alive)
        assertEquals(51, snake.tick().body.first())
    }

    @Test
    fun snakeCanTurnAfterThePreviousTurnHasExecuted() {
        val snake = SnakeState().turn(-24).tick().turn(-1).tick()
        assertTrue(snake.alive)
        assertEquals(50, snake.body.first())
    }

    @Test
    fun snakeRejectsDirectReversal() {
        assertEquals(1, SnakeState().turn(-1).pending)
    }

    @Test
    fun snakeRejectsDirectReversalAcrossHorizontalWrap() {
        // Head just wrapped from col 23 to col 0 on row 3 (cell 72 -> neck cell 95)
        val wrapped = SnakeState(body = listOf(72, 95, 94), pending = 1, started = true)
        assertEquals(1, wrapped.turn(-1).pending)
        assertTrue(wrapped.turn(-1).tick().alive)
    }

    @Test
    fun snakeWaitsForAStartActionBeforeMoving() {
        val idle = SnakeState()
        assertSame(idle, idle.tick())
        val started = idle.turn(1)
        assertTrue(started.started)
        assertEquals(76, started.tick().body.first())
    }

    @Test
    fun snakeWinsWhenItFillsTheBoard() {
        val almostFull = (0 until 359).reversed().toList()
        val won = SnakeState(body = almostFull, pending = 1, started = true, food = 359).tick()
        assertEquals(1, won.score)
        assertEquals(-1, won.food)
        assertFalse(won.alive)
        assertTrue(won.won)
        assertEquals(360, won.body.size)
        assertSame(won, won.tick())
    }

    @Test
    fun tiles2048MergesEachPairOnlyOnceAndStopsOnAFullBoard() {
        val single = Tiles2048(IntArray(16).also { it[0] = 2; it[1] = 2 }).move(-1, 0)
        assertEquals(4, single.cells[0])
        assertEquals(2, single.cells.count { it > 0 })
        assertTrue(single.cells[single.spawned] in setOf(2, 4))
        assertEquals(4 + single.cells[single.spawned], single.cells.sum())
        assertEquals(4, single.score)

        val chainedInput = Tiles2048(IntArray(16).also {
            it[0] = 2; it[1] = 2; it[2] = 4
        }).move(-1, 0)
        assertEquals(4, chainedInput.cells[0])
        assertEquals(4, chainedInput.cells[1])
        assertEquals(3, chainedInput.cells.count { it > 0 })
        assertTrue(chainedInput.cells[chainedInput.spawned] in setOf(2, 4))
        assertEquals(8 + chainedInput.cells[chainedInput.spawned], chainedInput.cells.sum())
        assertEquals(4, chainedInput.score)

        val checkerboard = IntArray(16) { index ->
            if (index / 4 % 2 == 0) if (index % 4 % 2 == 0) 2 else 4
            else if (index % 4 % 2 == 0) 4 else 2
        }
        val terminal = Tiles2048(checkerboard, over = true)
        assertSame(terminal, terminal.move(-1, 0))
        assertSame(terminal, terminal.move(0, 1))
    }

    @Test
    fun arcadeHubDpadStaysInsideItsGridColumn() {
        assertEquals(9, arcadeGridTarget(5, 4, 10, Key.DirectionDown))
        assertEquals(6, arcadeGridTarget(6, 4, 10, Key.DirectionDown))
        assertEquals(8, arcadeGridTarget(8, 4, 10, Key.DirectionDown))
        assertEquals(4, arcadeGridTarget(4, 4, 10, Key.DirectionLeft))
        assertEquals(7, arcadeGridTarget(7, 4, 10, Key.DirectionRight))
        assertEquals(1, arcadeGridTarget(5, 4, 10, Key.DirectionUp))
        assertEquals(1, arcadeGridTarget(0, 2, 6, Key.DirectionRight))
        assertEquals(1, arcadeGridTarget(1, 2, 6, Key.DirectionRight))
        assertEquals(3, arcadeGridTarget(2, 2, 6, Key.DirectionRight))
        assertEquals(0, arcadeGridTarget(0, 1, 4, Key.DirectionUp))
        assertEquals(2, arcadeGridTarget(1, 1, 4, Key.DirectionDown))
        assertEquals(3, arcadeGridTarget(3, 1, 4, Key.DirectionDown))
    }

    @Test
    fun bricksBouncesSideAndTopHitsOnTheirOwnAxes() {
        val width = (0.95f - 0.05f - 0.008f * 7) / 8
        val bricks = BooleanArray(32).also { it[0] = true; it[31] = true }
        val fromLeft = BricksState(
            ballX = 0.05f - 0.017f - 0.001f,
            ballY = 0.07f + 0.042f / 2,
            vx = 0.3f,
            vy = 0f,
            bricks = bricks,
            started = true
        ).step(0.01f)
        assertFalse(fromLeft.bricks[0])
        assertTrue(fromLeft.bricks[31])
        assertEquals(-0.3f, fromLeft.vx, 0.0001f)
        assertEquals(0f, fromLeft.vy, 0.0001f)
        assertEquals(1, fromLeft.collisionCount)

        val fromTop = BricksState(
            ballX = 0.05f + width / 2,
            ballY = 0.07f - 0.017f - 0.001f,
            vx = 0.2f,
            vy = 0.3f,
            bricks = bricks,
            started = true
        ).step(0.01f)
        assertFalse(fromTop.bricks[0])
        assertTrue(fromTop.bricks[31])
        assertEquals(0.2f, fromTop.vx, 0.0001f)
        assertEquals(-0.3f, fromTop.vy, 0.0001f)
        assertEquals(1, fromTop.collisionCount)
    }

    @Test
    fun bricksLaunchStepAndLifeLossStayDeterministic() {
        val noBricks = BooleanArray(32)
        val ready = BricksState(paddleTarget = 0.5f, bricks = noBricks)
        assertEquals(ready.ballY, ready.step(0.05f).ballY, 0.0001f)
        val launched = ready.launch()
        assertTrue(launched.started)
        assertEquals(-0.52f, launched.vy, 0f)
        val moving = launched.step(0.02f)
        assertTrue(moving.ballY < launched.ballY)

        val falling = BricksState(
            paddleX = 0.1f,
            paddleTarget = 0.1f,
            ballX = 0.9f,
            ballY = 1.04f,
            vx = 0f,
            vy = 0.5f,
            bricks = noBricks,
            started = true,
            lives = 1
        ).step(0.05f)
        assertTrue(falling.over)
        assertEquals(0, falling.lives)
        val respawn = falling.copy(ballY = 1.04f, vy = 0.5f, lives = 2, over = false).step(0.05f)
        assertFalse(respawn.over)
        assertFalse(respawn.started)
        assertEquals(1, respawn.lives)
        assertEquals(0f, respawn.vy, 0f)
    }

    @Test
    fun bricksRapidAimLaunchesFromTheTargetAndTerminalConfirmStartsFresh() {
        val aimed = BricksState(paddleX = 0.2f, paddleTarget = 0.8f).launch()
        assertEquals(0.8f, aimed.paddleX, 0.0001f)
        assertEquals(0.8f, aimed.ballX, 0.0001f)
        assertTrue(aimed.started)

        val terminal = aimed.copy(over = true, score = 240, lives = 0)
        val fresh = terminal.launch()
        assertFalse(fresh.over)
        assertFalse(fresh.started)
        assertEquals(0, fresh.score)
        assertEquals(3, fresh.lives)
        assertEquals(0.5f, fresh.paddleX, 0.0001f)
    }

    @Test
    fun gridTouchUsesTheVisibleCenteredBoardAndRejectsHudAndGaps() {
        val board = MiniGridGeometry.create(Size(900f, 300f), 4, 4, 0.09f)
        for (index in 0 until 16) {
            val center = Offset(
                board.left + (index % 4 + 0.5f) * board.cell,
                board.top + (index / 4 + 0.5f) * board.cell
            )
            assertEquals(index, board.indexAt(center))
        }
        assertNull(board.indexAt(Offset(board.left, board.top / 2f)))
        val signals = MiniGridGeometry.create(Size(800f, 300f), 2, 2, 0.12f, 0.035f)
        assertNull(signals.indexAt(Offset(signals.left + signals.cell + signals.gap / 2f, signals.top)))
        assertNull(signals.indexAt(Offset(signals.left, signals.top / 2f)))
    }

    @Test
    fun snakeWrapsAroundEdgesAndBonusFoodScoresThree() {
        val atRightEdge = SnakeState(body = listOf(23, 22, 21), pending = 1, started = true, food = 200)
        val wrapped = atRightEdge.tick()
        assertTrue(wrapped.alive)
        assertEquals(0, wrapped.body.first())

        val beforeBonus = SnakeState(
            body = listOf(26, 25, 24),
            pending = 1,
            started = true,
            food = 27,
            foodsEaten = 4,
            bonusFood = true
        )
        val scored = beforeBonus.tick()
        assertEquals(3, scored.score)
        assertFalse(scored.bonusFood)
    }

    @Test
    fun blocksStartsShiftsRotatesAndClearsFullLine() {
        val ready = BlocksState(piece = Tetromino.T, nextPiece = Tetromino.O)
        assertSame(ready, ready.move(1))
        val playing = ready.start()
        assertEquals(MiniPhase.PLAYING, playing.phase)
        assertEquals(4, playing.move(1).px)
        assertEquals(1, playing.rotate().rot)

        // Fill bottom row except the middle column for a 1-wide I drop.
        val board = IntArray(BlocksState.COLS * BlocksState.ROWS) { -1 }
        val bottom = (BlocksState.ROWS - 1) * BlocksState.COLS
        for (c in 0 until BlocksState.COLS) {
            if (c != 5) board[bottom + c] = 0
        }
        // Build vertical I piece at col 5 (local dx=2 when px=3, rot=1).
        val oneGap = BlocksState(
            board = board,
            piece = Tetromino.I,
            nextPiece = Tetromino.T,
            rot = 1,
            px = 3,
            py = 10,
            phase = MiniPhase.PLAYING
        )
        val dropped = oneGap.hardDrop(Random(1))
        assertEquals(1, dropped.lines)
        assertTrue(dropped.score >= 100)
        // Bottom row must now contain remaining vertical segments above the cleared line (3 segments instead of 4).
        val remainingBlocks = dropped.board.count { it >= 0 }
        assertEquals(3, remainingBlocks)
    }

    @Test
    fun blocksEndsGameWhenSpawnIsBlocked() {
        val board = IntArray(BlocksState.COLS * BlocksState.ROWS) { idx ->
            if (idx % BlocksState.COLS in 3..6) 0 else -1
        }
        val blocked = BlocksState(
            board = board,
            piece = Tetromino.O,
            nextPiece = Tetromino.O,
            px = 3,
            py = 0,
            phase = MiniPhase.PLAYING
        ).stepDown(random = Random(2))
        assertEquals(MiniPhase.FINISHED, blocked.phase)
    }

    @Test
    fun arcadeSixGameGridNavigationMatchesBalanced3x2() {
        assertEquals(3, arcadeGridTarget(0, 3, 6, Key.DirectionDown))
        assertEquals(5, arcadeGridTarget(2, 3, 6, Key.DirectionDown))
        assertEquals(1, arcadeGridTarget(0, 3, 6, Key.DirectionRight))
        assertEquals(3, arcadeGridTarget(3, 3, 6, Key.DirectionLeft))
    }
}
