package com.retrobit.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private const val OPAQUE_BLACK = -0x1000000
private const val MAX_FRAME_PIXELS = 8_388_608L
internal const val MAX_GAME_PREVIEW_DIMENSION = 1024

internal data class GameFrameBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

internal fun findGameFrameBounds(pixels: IntArray, width: Int, height: Int): GameFrameBounds? {
    val pixelCount = width.toLong() * height
    if (width <= 0 || height <= 0 || pixelCount != pixels.size.toLong() || pixelCount > MAX_FRAME_PIXELS) {
        return null
    }
    fun blackRow(y: Int): Boolean {
        val start = y * width
        for (x in 0 until width) if (pixels[start + x] != OPAQUE_BLACK) return false
        return true
    }
    fun blackColumn(x: Int, top: Int, bottom: Int): Boolean {
        for (y in top until bottom) if (pixels[y * width + x] != OPAQUE_BLACK) return false
        return true
    }
    var top = 0
    while (top < height && blackRow(top)) top++
    if (top == height) return null
    var bottom = height
    while (bottom > top && blackRow(bottom - 1)) bottom--
    var left = 0
    while (left < width && blackColumn(left, top, bottom)) left++
    var right = width
    while (right > left && blackColumn(right - 1, top, bottom)) right--
    if (left == 0 && top == 0 && right == width && bottom == height) return null

    // The renderer rectangle is unavailable: only balanced borders with substantial scene evidence are safe candidates.
    fun balanced(first: Int, second: Int, dimension: Int): Boolean =
        (first == 0 && second == 0) ||
            (first > 0 && second > 0 && abs(first - second) <= maxOf(2, dimension / 100))
    if (!balanced(left, width - right, width) || !balanced(top, height - bottom, height)) return null
    val bounds = GameFrameBounds(left, top, right, bottom)
    val interiorArea = bounds.width.toLong() * bounds.height
    if (bounds.width < minOf(32, width / 4) || bounds.height < minOf(32, height / 4) ||
        bounds.width.toLong() * 4 < width || bounds.height.toLong() * 4 < height ||
        interiorArea * 5 < pixelCount
    ) return null

    val columnsWithEvidence = BooleanArray(bounds.width)
    var rowsWithEvidence = 0
    var evidence = 0L
    for (y in top until bottom) {
        var rowHasEvidence = false
        for (x in left until right) {
            val pixel = pixels[y * width + x]
            if (pixel ushr 24 != 255) return null
            if ((pixel and 0xFF) >= 16 || ((pixel ushr 8) and 0xFF) >= 16 || ((pixel ushr 16) and 0xFF) >= 16) {
                evidence++
                rowHasEvidence = true
                columnsWithEvidence[x - left] = true
            }
        }
        if (rowHasEvidence) rowsWithEvidence++
    }
    if (evidence * 5 < interiorArea || rowsWithEvidence.toLong() * 4 < bounds.height.toLong() * 3 ||
        columnsWithEvidence.count { it }.toLong() * 4 < bounds.width.toLong() * 3
    ) return null
    return bounds
}

fun normalizeGameFrame(bitmap: Bitmap): Bitmap {
    if (bitmap.isRecycled || bitmap.config == Bitmap.Config.HARDWARE) return bitmap
    val width = bitmap.width
    val height = bitmap.height
    val pixelCount = width.toLong() * height
    if (width <= 0 || height <= 0 || pixelCount > MAX_FRAME_PIXELS) return bitmap
    return try {
        val pixels = IntArray(pixelCount.toInt())
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val bounds = findGameFrameBounds(pixels, width, height) ?: return bitmap
        Bitmap.createBitmap(bitmap, bounds.left, bounds.top, bounds.width, bounds.height)
    } catch (_: IllegalArgumentException) {
        bitmap
    } catch (_: IllegalStateException) {
        bitmap
    } catch (_: OutOfMemoryError) {
        bitmap
    }
}

/**
 * Finds the active game viewport inside a portrait-oriented capture (where retro console content
 * sits between top/bottom letterbox bars or shader margins) so saved thumbnails match native
 * horizontal/square console geometry instead of tall portrait strips.
 */
internal fun findPortraitGameFrameBounds(
    pixels: IntArray,
    width: Int,
    height: Int,
    expectedAspect: Float = 4f / 3f
): GameFrameBounds? {
    if (width <= 0 || height <= width) return null
    val pixelCount = width.toLong() * height
    if (pixelCount != pixels.size.toLong() || pixelCount > MAX_FRAME_PIXELS) return null
    fun nearBlackRow(y: Int): Boolean {
        val start = y * width
        for (x in 0 until width) {
            val p = pixels[start + x]
            if ((p ushr 24) == 0) continue
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            if (r > 14 || g > 14 || b > 14) return false
        }
        return true
    }
    var top = 0
    while (top < height && nearBlackRow(top)) top++
    var bottom = height
    while (bottom > top && nearBlackRow(bottom - 1)) bottom--
    val aspect = expectedAspect.coerceIn(1.0f, 2.0f)
    val targetH = (width / aspect).roundToInt().coerceIn(minOf(32, height), height)
    val bandH = bottom - top
    return when {
        bandH in (width / 3)..width -> GameFrameBounds(0, top, width, bottom)
        bandH > width -> {
            val centerY = (top + bottom) / 2
            val cropTop = (centerY - targetH / 2).coerceIn(0, height - targetH)
            GameFrameBounds(0, cropTop, width, cropTop + targetH)
        }
        else -> {
            val cropTop = ((height - targetH) / 2).coerceIn(0, height - targetH)
            GameFrameBounds(0, cropTop, width, cropTop + targetH)
        }
    }
}

fun cropPortraitGameFrame(bitmap: Bitmap, expectedAspect: Float = 4f / 3f): Bitmap {
    if (bitmap.isRecycled || bitmap.config == Bitmap.Config.HARDWARE) return bitmap
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= width) return bitmap
    val pixelCount = width.toLong() * height
    if (pixelCount > MAX_FRAME_PIXELS) return bitmap
    return try {
        val pixels = IntArray(pixelCount.toInt())
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val bounds = findPortraitGameFrameBounds(pixels, width, height, expectedAspect) ?: return bitmap
        Bitmap.createBitmap(bitmap, bounds.left, bounds.top, bounds.width, bounds.height)
    } catch (_: IllegalArgumentException) {
        bitmap
    } catch (_: IllegalStateException) {
        bitmap
    } catch (_: OutOfMemoryError) {
        bitmap
    }
}

internal fun gameFramePreviewSampleSize(width: Int, height: Int, maxDimension: Int): Int {
    require(width > 0 && height > 0)
    val limit = maxDimension.coerceIn(32, MAX_GAME_PREVIEW_DIMENSION)
    var sample = 1
    while ((width.toLong() + sample - 1) / sample > limit ||
        (height.toLong() + sample - 1) / sample > limit
    ) sample *= 2
    return sample
}

fun decodeGameFramePreview(file: File, maxDimension: Int = MAX_GAME_PREVIEW_DIMENSION): Bitmap? {
    if (!file.isFile || file.length() <= 0L) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = gameFramePreviewSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        val limit = maxDimension.coerceIn(32, MAX_GAME_PREVIEW_DIMENSION)
        if (decoded.width > limit || decoded.height > limit) {
            decoded.recycle()
            return null
        }
        val normalized = normalizeGameFrame(decoded)
        if (normalized !== decoded) decoded.recycle()
        val finalFrame = if (normalized.height > normalized.width) {
            val cropped = cropPortraitGameFrame(normalized)
            if (cropped !== normalized) normalized.recycle()
            cropped
        } else normalized
        finalFrame
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}
