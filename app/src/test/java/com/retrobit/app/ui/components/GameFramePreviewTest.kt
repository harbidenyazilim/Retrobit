package com.retrobit.app.ui.components

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameFramePreviewTest {
    private val black = -0x1000000
    private val scene = 0xFF4080A0.toInt()

    private fun frame(width: Int, height: Int, bounds: GameFrameBounds, color: Int = scene): IntArray =
        IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            if (x in bounds.left until bounds.right && y in bounds.top until bounds.bottom) color else black
        }

    @Test
    fun cropsCenteredPortraitLetterboxWithoutMutatingPixels() {
        val expected = GameFrameBounds(0, 200, 320, 440)
        val pixels = frame(320, 640, expected)
        val original = pixels.copyOf()
        assertEquals(expected, findGameFrameBounds(pixels, 320, 640))
        assertArrayEquals(original, pixels)
    }

    @Test
    fun cropsCenteredPillarboxAndFourSidedBorders() {
        val pillarbox = GameFrameBounds(160, 0, 480, 240)
        assertEquals(pillarbox, findGameFrameBounds(frame(640, 240, pillarbox), 640, 240))
        val windowbox = GameFrameBounds(160, 160, 480, 480)
        assertEquals(windowbox, findGameFrameBounds(frame(640, 640, windowbox), 640, 640))
    }

    @Test
    fun permitsOnePixelRoundingDifference() {
        val expected = GameFrameBounds(0, 199, 320, 439)
        assertEquals(expected, findGameFrameBounds(frame(320, 639, expected), 320, 639))
    }

    @Test
    fun preservesAllBlackAndAlreadyUnborderedFrames() {
        assertNull(findGameFrameBounds(IntArray(320 * 240) { black }, 320, 240))
        assertNull(findGameFrameBounds(IntArray(320 * 240) { scene }, 320, 240))
    }

    @Test
    fun preservesNearBlackAndTransparentBlackEdges() {
        val bounds = GameFrameBounds(0, 200, 320, 440)
        listOf(0xFF000001.toInt(), 0xFE000000.toInt(), 0).forEach { edge ->
            val pixels = frame(320, 640, bounds)
            for (x in 0 until 320) pixels[x] = edge
            assertNull(findGameFrameBounds(pixels, 320, 640))
        }
    }

    @Test
    fun preservesFramesWithNonBlackEdgeContamination() {
        val pixels = frame(320, 640, GameFrameBounds(0, 200, 320, 440))
        pixels[160] = scene
        assertNull(findGameFrameBounds(pixels, 320, 640))
    }

    @Test
    fun preservesTinyBrightLogoOnBlack() {
        val logo = GameFrameBounds(144, 308, 176, 332)
        assertNull(findGameFrameBounds(frame(320, 640, logo, -1), 320, 640))
    }

    @Test
    fun preservesLargerLogoWithInsufficientRetainedArea() {
        val logo = GameFrameBounds(96, 272, 224, 368)
        assertNull(findGameFrameBounds(frame(320, 640, logo, -1), 320, 640))
    }

    @Test
    fun preservesSparseDarkSceneEvenWithWideContentBounds() {
        val pixels = IntArray(320 * 640) { black }
        listOf(200, 439).forEach { y ->
            listOf(0, 319).forEach { x -> pixels[y * 320 + x] = -1 }
        }
        assertNull(findGameFrameBounds(pixels, 320, 640))
    }

    @Test
    fun preservesDenseButVeryDarkAmbiguousScene() {
        val bounds = GameFrameBounds(0, 200, 320, 440)
        assertNull(findGameFrameBounds(frame(320, 640, bounds, 0xFF080808.toInt()), 320, 640))
    }

    @Test
    fun acceptsSubstantialDimSceneWithoutUsingNearBlackAsBorder() {
        val bounds = GameFrameBounds(0, 200, 320, 440)
        assertEquals(bounds, findGameFrameBounds(frame(320, 640, bounds, 0xFF101010.toInt()), 320, 640))
    }

    @Test
    fun preservesAsymmetricAndOneSidedBorders() {
        listOf(GameFrameBounds(0, 120, 320, 360), GameFrameBounds(0, 0, 320, 240)).forEach { bounds ->
            assertNull(findGameFrameBounds(frame(320, 640, bounds), 320, 640))
        }
    }

    @Test
    fun preservesTransparentInterior() {
        val pixels = frame(320, 640, GameFrameBounds(0, 200, 320, 440))
        pixels[320 * 320 + 160] = 0
        assertNull(findGameFrameBounds(pixels, 320, 640))
    }

    @Test
    fun requiresSceneEvidenceAcrossBothAxesNotJustArea() {
        val bounds = GameFrameBounds(0, 200, 320, 440)
        val pixels = frame(320, 640, bounds, 0xFF010101.toInt())
        for (y in 260 until 380) {
            for (x in 80 until 240) pixels[y * 320 + x] = scene
        }
        assertNull(findGameFrameBounds(pixels, 320, 640))
    }

    @Test
    fun preservesInternalBlackRowsAndColumns() {
        val bounds = GameFrameBounds(0, 200, 320, 440)
        val pixels = frame(320, 640, bounds)
        for (x in 0 until 320) pixels[320 * 320 + x] = black
        for (y in 200 until 440) pixels[y * 320 + 160] = black
        assertEquals(bounds, findGameFrameBounds(pixels, 320, 640))
    }

    @Test
    fun rejectsInvalidOrOversizedPixelLayoutsWithoutThrowing() {
        assertNull(findGameFrameBounds(intArrayOf(), 0, 0))
        assertNull(findGameFrameBounds(intArrayOf(), -1, -1))
        assertNull(findGameFrameBounds(intArrayOf(black), 320, 240))
        assertNull(findGameFrameBounds(intArrayOf(black, black), 1, 1))
        assertNull(findGameFrameBounds(intArrayOf(), Int.MAX_VALUE, Int.MAX_VALUE))
    }

    @Test
    fun croppedContentIsIdempotent() {
        val bounds = GameFrameBounds(0, 200, 320, 440)
        val pixels = frame(320, 640, bounds)
        val cropped = IntArray(bounds.width * bounds.height) { index ->
            pixels[(bounds.top + index / bounds.width) * 320 + bounds.left + index % bounds.width]
        }
        assertNull(findGameFrameBounds(cropped, bounds.width, bounds.height))
    }

    @Test
    fun normalizesDownsampledBackdropWithoutClippingSparseLogo() {
        val bounds = GameFrameBounds(0, 12, 32, 36)
        assertEquals(bounds, findGameFrameBounds(frame(32, 48, bounds), 32, 48))
        assertNull(findGameFrameBounds(frame(32, 48, GameFrameBounds(12, 21, 20, 27)), 32, 48))
    }

    @Test
    fun previewSamplingBoundsPortraitLandscapeAndExtremeDimensions() {
        assertEquals(1, gameFramePreviewSampleSize(320, 640, 1024))
        assertEquals(4, gameFramePreviewSampleSize(1080, 2400, 1024))
        assertEquals(4, gameFramePreviewSampleSize(3840, 2160, 1024))
        listOf(1 to 1, 1025 to 1025, 1080 to 2400, Int.MAX_VALUE to 1).forEach { (width, height) ->
            listOf(-1, 64, 1024, Int.MAX_VALUE).forEach { requested ->
                val sample = gameFramePreviewSampleSize(width, height, requested)
                val limit = requested.coerceIn(32, 1024)
                assertTrue(sample > 0 && sample and (sample - 1) == 0)
                assertTrue((width.toLong() + sample - 1) / sample <= limit)
                assertTrue((height.toLong() + sample - 1) / sample <= limit)
            }
        }
    }

    @Test
    fun portraitGameFrameCropsNearBlackAndAsymmetricStage() {
        // Top-aligned portrait game viewport with slight near-black shader border
        val expected = GameFrameBounds(0, 40, 320, 280)
        val nearBlack = 0xFF060606.toInt()
        val pixels = IntArray(320 * 720) { idx ->
            val y = idx / 320
            if (y in expected.top until expected.bottom) scene else nearBlack
        }
        assertEquals(expected, findPortraitGameFrameBounds(pixels, 320, 720, 4f / 3f))
        // Landscape input returns null (no portrait crop needed)
        assertNull(findPortraitGameFrameBounds(IntArray(320 * 240) { scene }, 320, 240, 4f / 3f))
    }
}
