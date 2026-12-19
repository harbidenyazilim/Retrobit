package com.retrobit.app.ui.minigames

import androidx.compose.foundation.layout.fillMaxHeight
import com.retrobit.app.ui.components.LocalUiEffects
import com.retrobit.app.data.UiEffect
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Canvas as ImageCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.ui.components.LocalIsTv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrobit.app.R
import com.retrobit.app.data.ImportProgress
import com.retrobit.app.ui.components.GamepadHint
import com.retrobit.app.ui.components.GamepadHintBar
import com.retrobit.app.ui.components.HintBlue
import com.retrobit.app.ui.components.HintGreen
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.RequestFocusOnWindowFocus
import com.retrobit.app.ui.components.RetroBackdrop
import com.retrobit.app.ui.components.RetroNavButton
import com.retrobit.app.ui.components.RetroPanel
import com.retrobit.app.ui.components.RetrobitMark
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.focusLift
import com.retrobit.app.ui.components.retroOnSurface
import com.retrobit.app.ui.theme.PixelFont
import com.retrobit.app.ui.theme.Display
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

private val BoardColor = Color(0xFF0B0B12)

/** Original, asset-free artwork; no library covers, licensed characters or network requests. */
@Composable
internal fun GameCornerArtwork(modifier: Modifier = Modifier, gameIndex: Int? = null) {
    if (gameIndex == null) {
        Image(
            androidx.compose.ui.res.painterResource(R.drawable.arcade_badge), null,
            modifier.padding(8.dp), contentScale = ContentScale.Fit
        )
    } else {
        Image(
            bitmap = arcadeScene(GameId.entries[gameIndex]),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High
        )
    }
}

/** One crisp pre-rendered cover texture per mini-game so focus animations stay 60fps. */
private val arcadeScenes = java.util.concurrent.ConcurrentHashMap<GameId, Lazy<ImageBitmap>>()

private fun arcadeScene(game: GameId): ImageBitmap = arcadeScenes.computeIfAbsent(game) {
    lazy {
        // Wide 640x300 aspect ratio matches the 2x2 hub cards so full boards never crop top/bottom.
        ImageBitmap(640, 300).also { image ->
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, ImageCanvas(image),
                Size(640f, 300f)) { drawArcadeScene(game) }
        }
    }
}.value

/** Standard TV has a static image and gradient. Keep one source-size texture
 * with the same crop and gradient instead of blending two 1080p surfaces. */
@Composable
internal fun TvCornerBackdrop(modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    BoxWithConstraints(modifier.fillMaxSize()) {
        val aspect = constraints.maxWidth.toFloat() / constraints.maxHeight.coerceAtLeast(1)
        val texture = remember(resources, aspect) {
            val options = android.graphics.BitmapFactory.Options().apply { inMutable = true }
            val bitmap = android.graphics.BitmapFactory.decodeResource(
                resources, R.drawable.arcade_after_hours, options
            ) ?: return@remember null
            val w = bitmap.width.toFloat()
            val visible = minOf(w, bitmap.height * aspect)
            val left = (w - visible) / 2f
            val image = bitmap.asImageBitmap()
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, ImageCanvas(image),
                Size(w, bitmap.height.toFloat())) {
                drawRect(Brush.horizontalGradient(
                    listOf(Color.Black.copy(alpha = 0.7f), Color.Black.copy(alpha = 0.35f)),
                    startX = left, endX = left + visible
                ))
            }
            image
        }
        if (texture == null) GameCornerBackdrop(scanlines = false)
        else Image(texture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun GameCornerBackdrop(modifier: Modifier = Modifier, scanlines: Boolean = true, dim: Float = 0.7f) {
    Box(modifier.fillMaxSize()) {
        Image(androidx.compose.ui.res.painterResource(R.drawable.arcade_after_hours), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = dim), Color.Black.copy(alpha = dim * 0.5f))))
            if (scanlines) {
                val step = 4.dp.toPx()
                var y = 0f
                while (y < size.height) {
                    drawLine(Color.Black.copy(alpha = 0.14f), Offset(0f, y), Offset(size.width, y))
                    y += step
                }
            }
        }
    }
}

private fun DrawScope.pixelRect(color: Color, x: Float, y: Float, w: Float, h: Float) =
    drawRect(color, Offset(x, y), Size(w, h))

private val PixelDigits = listOf(
    "111101101101111", "010110010010111", "111001111100111", "111001111001111",
    "101101111001001", "111100111001111", "111100111101111", "111001010010010",
    "111101111101111", "111101111001111"
)

private fun DrawScope.pixelNumber(value: Int, x: Float, y: Float, pixel: Float, ink: Color) {
    value.toString().forEachIndexed { digit, ch ->
        PixelDigits[ch.digitToInt()].forEachIndexed { i, bit ->
            if (bit == '1') pixelRect(ink, x + (digit * 4 + i % 3) * pixel, y + (i / 3) * pixel, pixel, pixel)
        }
    }
}

private fun DrawScope.pixelFruit(x: Float, y: Float, pixel: Float) {
    pixelRect(Color(0xFF618B36), x + pixel * 3, y, pixel * 2, pixel * 2)
    pixelRect(Color(0xFFE36B58), x + pixel, y + pixel * 2, pixel * 5, pixel * 4)
    pixelRect(Color(0xFFFFC091), x + pixel * 2, y + pixel * 2, pixel, pixel)
    pixelRect(Color(0xFF963E38), x + pixel * 2, y + pixel * 6, pixel * 3, pixel)
}

private fun DrawScope.bevelBlock(color: Color, x: Float, y: Float, w: Float, h: Float, edge: Float) {
    pixelRect(color, x, y, w, h)
    pixelRect(Color.White.copy(alpha = 0.3f), x, y, w, edge)
    pixelRect(Color.White.copy(alpha = 0.15f), x, y, edge, h)
    pixelRect(Color.Black.copy(alpha = 0.3f), x, y + h - edge, w, edge)
    pixelRect(Color.Black.copy(alpha = 0.2f), x + w - edge, y, edge, h)
}

private fun DrawScope.drawArcadeScene(game: GameId) {
    val w = size.width
    val h = size.height
    when (game) {
        GameId.SNAKE -> {
            // Emerald twilight retro-modern Snake cover
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF0A1F18), Color(0xFF103226), Color(0xFF071612)),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF4ADE80).copy(alpha = 0.24f), Color.Transparent)),
                radius = w * 0.45f,
                center = Offset(w * 0.35f, h * 0.48f)
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFF5A5F).copy(alpha = 0.26f), Color.Transparent)),
                radius = w * 0.26f,
                center = Offset(w * 0.77f, h * 0.56f)
            )
            // Subtle crisp grid
            val cell = 24f
            for (x in 0..(w / cell).toInt()) {
                drawLine(Color(0xFF4ADE80).copy(alpha = 0.08f), Offset(x * cell, 0f), Offset(x * cell, h), 1f)
            }
            for (y in 0..(h / cell).toInt()) {
                drawLine(Color(0xFF4ADE80).copy(alpha = 0.08f), Offset(0f, y * cell), Offset(w, y * cell), 1f)
            }
            // Smooth continuous glowing snake body framed inside central safe zone
            val snakePts = listOf(
                5 to 9, 6 to 9, 7 to 9, 8 to 9, 9 to 9,
                9 to 8, 9 to 7, 9 to 6, 9 to 5,
                10 to 5, 11 to 5, 12 to 5, 13 to 5, 14 to 5,
                14 to 4, 14 to 3, 15 to 3, 16 to 3
            )
            val rad = androidx.compose.ui.geometry.CornerRadius(9f)
            for (i in 0 until snakePts.lastIndex) {
                val (c1, r1) = snakePts[i]
                val (c2, r2) = snakePts[i + 1]
                val minC = min(c1, c2)
                val maxC = maxOf(c1, c2)
                val minR = min(r1, r2)
                val maxR = maxOf(r1, r2)
                val t = i.toFloat() / snakePts.size
                val segColor = Color(
                    red = 0.14f + 0.18f * t,
                    green = 0.56f + 0.34f * t,
                    blue = 0.32f + 0.20f * t
                )
                drawRoundRect(
                    color = segColor,
                    topLeft = Offset(minC * cell + 2f, minR * cell + 2f),
                    size = Size((maxC - minC) * cell + cell - 4f, (maxR - minR) * cell + cell - 4f),
                    cornerRadius = rad
                )
            }
            // Snake head with glossy highlight and expressive eyes
            val (hc, hr) = snakePts.last()
            drawRoundRect(
                color = Color(0xFF4ADE80),
                topLeft = Offset(hc * cell + 1f, hr * cell + 1f),
                size = Size(cell - 2f, cell - 2f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f)
            )
            drawCircle(Color.White, 3.6f, Offset(hc * cell + 15.5f, hr * cell + 7.5f))
            drawCircle(Color.White, 3.6f, Offset(hc * cell + 15.5f, hr * cell + 16.5f))
            drawCircle(Color(0xFF0A1F18), 1.9f, Offset(hc * cell + 16.6f, hr * cell + 7.5f))
            drawCircle(Color(0xFF0A1F18), 1.9f, Offset(hc * cell + 16.6f, hr * cell + 16.5f))
            // Gleaming ruby fruit with leaf
            val fx = 19.5f * cell
            val fy = 6.5f * cell
            drawCircle(Color(0xFFFF4D5A), 13f, Offset(fx, fy))
            drawCircle(Color(0xFFFFA5AC), 4f, Offset(fx - 4f, fy - 4.5f))
            drawRoundRect(
                color = Color(0xFF4ADE80),
                topLeft = Offset(fx - 1f, fy - 19f),
                size = Size(9f, 6f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f)
            )
        }
        GameId.G2048 -> {
            // Midnight-indigo & warm gold 2048 showcase (full 4x4 board clearly framed)
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF13152A), Color(0xFF1F2242), Color(0xFF121426)),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFF5C518).copy(alpha = 0.26f), Color.Transparent)),
                radius = w * 0.42f,
                center = Offset(w * 0.65f, h * 0.68f)
            )
            val boardSize = 256f
            val bx = (w - boardSize) / 2f
            val by = (h - boardSize) / 2f
            drawRoundRect(
                color = Color(0xFF252A4A),
                topLeft = Offset(bx, by),
                size = Size(boardSize, boardSize),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f)
            )
            val gap = 9f
            val tile = (boardSize - gap * 5f) / 4f
            val values = listOf(
                2, 4, 8, 16,
                4, 16, 32, 64,
                8, 64, 128, 256,
                0, 32, 512, 2048
            )
            values.forEachIndexed { i, value ->
                val tx = bx + gap + (i % 4) * (tile + gap)
                val ty = by + gap + (i / 4) * (tile + gap)
                val bg = if (value == 0) Color(0xFF1B1F3A) else tileColor(value)
                drawRoundRect(
                    color = bg,
                    topLeft = Offset(tx, ty),
                    size = Size(tile, tile),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f)
                )
                if (value > 0) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (value >= 512) 0.24f else 0.12f),
                        topLeft = Offset(tx + 2.5f, ty + 2.5f),
                        size = Size(tile - 5f, tile * 0.34f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f)
                    )
                    val digits = value.toString().length
                    val p = when {
                        digits <= 2 -> 4.0f
                        digits == 3 -> 3.2f
                        else -> 2.4f
                    }
                    val numW = (digits * 4 - 1) * p
                    val numH = 5 * p
                    pixelNumber(value, tx + (tile - numW) / 2f, ty + (tile - numH) / 2f, p, tileInk(value))
                }
            }
        }
        GameId.BRICKS -> {
            // Synthwave starfield Brick Breaker cover (full bricks + orb + paddle clearly framed)
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1029), Color(0xFF1B1A42), Color(0xFF0B132B))
                )
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFF87171).copy(alpha = 0.24f), Color.Transparent)),
                radius = w * 0.44f,
                center = Offset(w * 0.5f, h * 0.26f)
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.22f), Color.Transparent)),
                radius = w * 0.34f,
                center = Offset(w * 0.52f, h * 0.88f)
            )
            repeat(42) { i ->
                drawCircle(
                    Color.White.copy(alpha = if (i % 3 == 0) 0.55f else 0.25f),
                    radius = if (i % 4 == 0) 1.8f else 1.1f,
                    center = Offset(((i * 97 + 23) % 640).toFloat(), ((i * 53 + 17) % 300).toFloat())
                )
            }
            val bw = 54f
            val bh = 20f
            val gapX = 7f
            val gapY = 6f
            val startX = (w - (8 * bw + 7 * gapX)) / 2f
            repeat(4) { row ->
                repeat(8) { col ->
                    if (row == 3 && col in 3..4) return@repeat // broken bricks!
                    val x = startX + col * (bw + gapX)
                    val y = 26f + row * (bh + gapY)
                    drawRoundRect(
                        color = BRICK_COLORS[row],
                        topLeft = Offset(x, y),
                        size = Size(bw, bh),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f)
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.28f),
                        topLeft = Offset(x + 3f, y + 3f),
                        size = Size(bw - 6f, 4.5f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f)
                    )
                }
            }
            // Energy ball trail & glowing orb
            val trail = listOf(Offset(308f, 232f) to 0.16f, Offset(334f, 204f) to 0.30f, Offset(360f, 178f) to 0.50f)
            trail.forEach { (pt, a) -> drawCircle(Color(0xFF38BDF8).copy(alpha = a), 7.5f, pt) }
            drawCircle(Color(0xFFFFF4D6).copy(alpha = 0.32f), 18f, Offset(382f, 152f))
            drawCircle(Color(0xFFFFF8E1), 9.5f, Offset(382f, 152f))
            // Impact sparks
            listOf(Offset(352f, 120f), Offset(332f, 130f), Offset(364f, 134f)).forEach { sp ->
                drawCircle(Color(0xFFFACC15), 3.0f, sp)
            }
            // Sleek metallic cyan paddle clearly visible above bottom edge
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFFE0F2FE), Color(0xFF38BDF8))),
                topLeft = Offset(246f, 254f),
                size = Size(148f, 16f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f)
            )
        }
        GameId.BLOCKS -> {
            // Deep cobalt-violet Tetromino Blocks showcase (full 10x10 board clearly framed)
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF0D1428), Color(0xFF162140), Color(0xFF0A1020)),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF60A5FA).copy(alpha = 0.24f), Color.Transparent)),
                radius = w * 0.44f,
                center = Offset(w * 0.5f, h * 0.45f)
            )
            val cols = 10
            val rows = 10
            val cs = 25f
            val boardW = cols * cs
            val boardH = rows * cs
            val bx = (w - boardW) / 2f
            val by = (h - boardH) / 2f
            drawRoundRect(
                color = Color(0xFF0B1120),
                topLeft = Offset(bx - 7f, by - 7f),
                size = Size(boardW + 14f, boardH + 14f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(14f)
            )
            for (r in 0 until rows) for (c in 0 until cols) {
                drawRoundRect(
                    color = Color(0xFF1E2B4A).copy(alpha = 0.55f),
                    topLeft = Offset(bx + c * cs + 2f, by + r * cs + 2f),
                    size = Size(cs - 4f, cs - 4f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.5f)
                )
            }
            fun drawJewelBlock(c: Int, r: Int, color: Color, alpha: Float = 1f) {
                val x = bx + c * cs + 2f
                val y = by + r * cs + 2f
                val s = cs - 4f
                drawRoundRect(color.copy(alpha = alpha), Offset(x, y), Size(s, s), androidx.compose.ui.geometry.CornerRadius(5f))
                if (alpha >= 0.9f) {
                    drawRoundRect(
                        Color.White.copy(alpha = 0.30f),
                        Offset(x + 2.5f, y + 2.5f),
                        Size(s - 5f, s * 0.32f),
                        androidx.compose.ui.geometry.CornerRadius(2.5f)
                    )
                }
            }
            val settled = listOf(
                Triple(0, 9, Color(0xFF38BDF8)), Triple(1, 9, Color(0xFF38BDF8)),
                Triple(2, 9, Color(0xFF38BDF8)), Triple(3, 9, Color(0xFF38BDF8)),
                Triple(5, 9, Color(0xFFFACC15)), Triple(6, 9, Color(0xFFFACC15)),
                Triple(7, 9, Color(0xFF4ADE80)), Triple(8, 9, Color(0xFF4ADE80)), Triple(9, 9, Color(0xFFF87171)),
                Triple(0, 8, Color(0xFFFB923C)), Triple(1, 8, Color(0xFFFB923C)),
                Triple(5, 8, Color(0xFFFACC15)), Triple(6, 8, Color(0xFFFACC15)),
                Triple(7, 8, Color(0xFF4ADE80)), Triple(9, 8, Color(0xFFF87171)),
                Triple(0, 7, Color(0xFFFB923C)), Triple(8, 8, Color(0xFFF87171)), Triple(9, 7, Color(0xFFF87171))
            )
            settled.forEach { (c, r, col) -> drawJewelBlock(c, r, col) }
            // Ghost preview for falling purple T-piece
            listOf(3 to 8, 4 to 8, 5 to 8, 4 to 9).forEach { (c, r) ->
                if (r == 9 && c == 4 || r == 8 && c in 3..4) drawJewelBlock(c, r, Color(0xFFC084FC), 0.22f)
            }
            // Active falling purple T-piece
            listOf(3 to 2, 4 to 2, 5 to 2, 4 to 3).forEach { (c, r) -> drawJewelBlock(c, r, Color(0xFFC084FC)) }
        }
    }
}

internal enum class GameId(
    val nameRes: Int,
    val descRes: Int,
    val controlsRes: Int,
    val accent: Color,
    val portraitAspect: Float
) {
    SNAKE(
        R.string.arcade_snake_name,
        R.string.arcade_snake_desc,
        R.string.arcade_snake_controls,
        Color(0xFF4ADE80),
        1.5f
    ),
    G2048(
        R.string.arcade_2048_name,
        R.string.arcade_2048_desc,
        R.string.arcade_2048_controls,
        Color(0xFFF5C518),
        1f
    ),
    BRICKS(
        R.string.arcade_bricks_name,
        R.string.arcade_bricks_desc,
        R.string.arcade_bricks_controls,
        Color(0xFFF87171),
        0.85f
    ),
    BLOCKS(
        R.string.arcade_blocks_name,
        R.string.arcade_blocks_desc,
        R.string.arcade_blocks_controls,
        Color(0xFF60A5FA),
        0.72f
    )
}

@Composable
private fun gameName(game: GameId): String = stringResource(game.nameRes)

@Composable
private fun gameDescription(game: GameId): String = stringResource(game.descRes)

@Composable
private fun gameControls(game: GameId): String = stringResource(game.controlsRes)

// Six cozy Canvas mini-games; B goes game → hub → home.
@Composable
fun MiniGamesScreen(
    importing: Boolean,
    progress: ImportProgress?,
    onExit: () -> Unit,
    savedBests: Map<String, Int> = emptyMap(),
    onSaveBest: (String, Int) -> Unit = { _, _ -> }
) {
    var active by rememberSaveable { mutableStateOf<String?>(null) }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    val bests = remember { mutableStateMapOf<String, Int>().apply { putAll(savedBests) } }
    LaunchedEffect(savedBests) {
        for ((key, value) in savedBests) {
            if (value > (bests[key] ?: 0)) bests[key] = value
        }
    }
    val game = GameId.entries.firstOrNull { it.name == active }

    BackHandler {
        if (game != null) active = null else onExit()
    }

    if (game == null) {
        ArcadeHub(
            importing = importing,
            progress = progress,
            initialFocus = lastIndex.coerceIn(0, GameId.entries.lastIndex),
            onPlay = { id ->
                lastIndex = id.ordinal
                active = id.name
            },
            onExit = onExit
        )
        return
    }

    val onBest: (Int) -> Unit = { score ->
        if (score > (bests[game.name] ?: 0)) {
            bests[game.name] = score
            onSaveBest(game.name, score)
        }
    }
    val best = bests[game.name] ?: 0
    val back = { active = null }
    when (game) {
        GameId.SNAKE -> SnakeGame(best, importing, progress, onBest, back)
        GameId.G2048 -> TilesGame(best, importing, progress, onBest, back)
        GameId.BRICKS -> BricksGame(best, importing, progress, onBest, back)
        GameId.BLOCKS -> BlocksGame(best, importing, progress, onBest, back)
    }
}

internal fun arcadeGridTarget(index: Int, columns: Int, count: Int, key: Key): Int {
    val column = index % columns
    return when (key) {
        Key.DirectionLeft -> if (column > 0) index - 1 else index
        Key.DirectionRight -> if (column < columns - 1 && index + 1 < count) index + 1 else index
        Key.DirectionUp -> if (index >= columns) index - columns else index
        Key.DirectionDown -> if (index + columns < count) index + columns else index
        else -> index
    }
}

@Composable
private fun ArcadeHub(
    importing: Boolean,
    progress: ImportProgress?,
    initialFocus: Int,
    onPlay: (GameId) -> Unit,
    onExit: () -> Unit
) {
    val games = GameId.entries
    val focuses = remember { List(games.size) { FocusRequester() } }
    val startFocus = remember { focuses[initialFocus] }
    var focusedIndex by remember { mutableIntStateOf(initialFocus) }
    LaunchedEffect(Unit) {
        withFrameMillis { }
        runCatching { startFocus.requestFocus() }
    }
    RequestFocusOnWindowFocus(startFocus)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val short = maxHeight < 440.dp
        val narrow = maxWidth < 620.dp
        val retro = LocalRetroTheme.current
        // Four games form a balanced 2x2 grid across TV, tablet, and phone.
        val columns = 2
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        Column(
            Modifier.fillMaxSize().padding(LocalSafeArea.current)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || event.nativeKeyEvent.repeatCount > 0) {
                        return@onPreviewKeyEvent false
                    }
                    when (event.key) {
                        Key.ButtonB, Key.Escape -> {
                            onExit()
                            true
                        }
                        Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            onPlay(games[focusedIndex])
                            true
                        }
                        else -> false
                    }
                }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RetroNavButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = null,
                    accent = games[focusedIndex].accent,
                    onClick = onExit,
                    contentDescription = stringResource(R.string.hint_back)
                )
                Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.arcade_badge),
                    contentDescription = null,
                    modifier = Modifier.size(if (short || narrow) 32.dp else 40.dp),
                    contentScale = ContentScale.Fit
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.arcade_title),
                        fontFamily = if (retro) PixelFont else Display,
                        fontWeight = FontWeight.Normal,
                        fontSize = if (short || narrow) 16.sp else 22.sp,
                        lineHeight = if (short || narrow) 22.sp else 28.sp,
                        color = retroOnSurface(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!narrow) ImportNote(importing, progress, games[focusedIndex].accent)
            }
            if (narrow && importing) ImportNote(importing, progress, games[focusedIndex].accent)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val rows = (games.size + columns - 1) / columns
                val gap = if (short) 4.dp else 8.dp
                val cardHeight = ((maxHeight - gap * (rows - 1)) / rows).coerceAtLeast(1.dp)
                val compactCard = short || cardHeight < 120.dp
                Column(
                    verticalArrangement = Arrangement.spacedBy(gap),
                    modifier = Modifier.fillMaxSize().testTag("mini_games_grid")
                ) {
                    games.chunked(columns).forEachIndexed { rowIndex, rowGames ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        ) {
                            rowGames.forEachIndexed { colIndex, game ->
                                val i = rowIndex * columns + colIndex
                                ArcadeCard(
                                    game = game,
                                    onPlay = { onPlay(game) },
                                    compact = compactCard,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .focusRequester(focuses[i])
                                        .onFocusChanged { if (it.isFocused) focusedIndex = i }
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            val isDirection = when (event.key) {
                                                Key.DirectionLeft, Key.DirectionRight,
                                                Key.DirectionUp, Key.DirectionDown -> true
                                                else -> false
                                            }
                                            if (!isDirection) return@onPreviewKeyEvent false
                                            val target = arcadeGridTarget(i, columns, games.size, event.key)
                                            if (target != i) focuses[target].requestFocus()
                                            true
                                        }
                                )
                            }
                            repeat(columns - rowGames.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            GamepadHintBar(
                hints = listOf(
                    GamepadHint("A", stringResource(R.string.arcade_start), HintGreen) { onPlay(games[focusedIndex]) },
                    GamepadHint("B", stringResource(R.string.arcade_back_hint), HintBlue, onExit)
                ),
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
    }
}

@Composable
private fun ArcadeCard(
    game: GameId,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val retro = LocalRetroTheme.current
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val cardBg = if (retro) cs.surfaceContainerHigh.copy(alpha = 0.72f) else cs.surfaceContainerHigh
    Column(
        modifier
            .then(if (!LocalUiEffects.current.animates(UiEffect.MINI_GAMES)) Modifier else
                Modifier.focusLift(focused, game.accent, shape, lift = 1.025f, spread = 5.dp))
            .clip(shape)
            .background(cardBg)
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) game.accent else cs.outlineVariant.copy(alpha = if (retro) 0.45f else 0.75f),
                shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null, onClick = onPlay)
            .padding(6.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(13.dp))
        ) {
            GameCornerArtwork(Modifier.fillMaxSize(), game.ordinal)
        }
        Text(
            gameName(game),
            fontFamily = if (retro) PixelFont else Display,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = if (compact) 11.sp else 13.sp,
            lineHeight = if (compact) 16.sp else 19.sp,
            color = if (focused) game.accent else cs.onSurface,
            minLines = 1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp, bottom = 2.dp)
        )
    }
}

@Composable
private fun ImportNote(importing: Boolean, progress: ImportProgress?, accent: Color) {
    if (!importing) return
    val fraction = progress?.fraction
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier.width(196.dp),
        shape = shape,
        color = cs.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                if (fraction != null) {
                    stringResource(R.string.arcade_importing, (fraction * 100).toInt())
                } else {
                    stringResource(R.string.arcade_importing_scan)
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val barMod = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50))
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = barMod,
                    color = accent,
                    trackColor = cs.surfaceVariant
                )
            } else {
                LinearProgressIndicator(
                    modifier = barMod,
                    color = accent,
                    trackColor = cs.surfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun GameScaffold(
    game: GameId,
    score: Int,
    best: Int,
    gameOver: Boolean,
    newBest: Boolean,
    won: Boolean = false,
    importing: Boolean,
    progress: ImportProgress?,
    onConfirm: () -> Unit,
    onDirection: (Key) -> Unit,
    onBack: () -> Unit,
    waitingForStart: Boolean = false,
    touch: TouchMode = TouchMode.Swipe,
    onAim: (Float) -> Unit = {},
    playConfirmHint: String? = null,
    onMark: (() -> Unit)? = null,
    markLabel: String? = null,
    repeatDirections: Boolean = false,
    directGridTouch: Boolean = false,
    content: @Composable (Modifier) -> Unit
) {
    val currentConfirm by androidx.compose.runtime.rememberUpdatedState(onConfirm)
    val currentDirection by androidx.compose.runtime.rememberUpdatedState(onDirection)
    val currentAim by androidx.compose.runtime.rememberUpdatedState(onAim)
    val currentMark by androidx.compose.runtime.rememberUpdatedState(onMark)
    val overState = androidx.compose.runtime.rememberUpdatedState(gameOver)
    val overSince = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val sounds = com.retrobit.app.ui.components.LocalUiSounds.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var pausedOnBackground by remember(game) { mutableStateOf(false) }
    val currentWaiting by androidx.compose.runtime.rememberUpdatedState(waitingForStart)
    val currentOver by androidx.compose.runtime.rememberUpdatedState(gameOver)
    DisposableEffect(lifecycle, game) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE && !currentWaiting && !currentOver) {
                pausedOnBackground = true
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(gameOver, waitingForStart) {
        if (gameOver || waitingForStart) pausedOnBackground = false
    }
    DisposableEffect(sounds) {
        val endGameplay = sounds.beginGameplay()
        onDispose { endGameplay() }
    }
    LaunchedEffect(gameOver, won) {
        if (gameOver) {
            overSince.longValue = android.os.SystemClock.uptimeMillis()
            delay(65) // Leave a little room after the collision transient.
            sounds.play(if (won) GameSound.Confirm else GameSound.GameOver)
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(40)
        runCatching { focus.requestFocus() }
    }
    RequestFocusOnWindowFocus(focus)
    val name = gameName(game)
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val compact = configuration.screenWidthDp < 480 || configuration.screenHeightDp < 440
    val retro = LocalRetroTheme.current
    val cs = MaterialTheme.colorScheme

    Box(Modifier.fillMaxSize()) {
        if (retro) {
            GameCornerBackdrop(dim = 0.86f)
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                cs.background,
                                game.accent.copy(alpha = 0.08f),
                                cs.surfaceContainerLow
                            )
                        )
                    )
            )
        }
        Column(Modifier.fillMaxSize().padding(LocalSafeArea.current)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RetroNavButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = null,
                    accent = game.accent,
                    onClick = onBack,
                    contentDescription = stringResource(R.string.hint_back)
                )
                Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
                if (!compact) {
                    GameCornerArtwork(
                        Modifier
                            .size(56.dp, 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, game.accent.copy(alpha = 0.75f), RoundedCornerShape(10.dp)),
                        game.ordinal
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        name,
                        fontFamily = if (retro) PixelFont else Display,
                        fontWeight = FontWeight.Normal,
                        fontSize = if (compact) 13.sp else 20.sp,
                        lineHeight = if (compact) 19.sp else 26.sp,
                        color = retroOnSurface(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        gameControls(game),
                        style = MaterialTheme.typography.labelMedium,
                        color = game.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!compact) ImportNote(importing, progress, game.accent)
                Spacer(Modifier.width(if (compact) 12.dp else 22.dp))
                ScoreBlock(stringResource(R.string.arcade_score), score, game.accent, compact, "mini_game_score")
                Spacer(Modifier.width(if (compact) 12.dp else 22.dp))
                ScoreBlock(stringResource(R.string.arcade_best), best, retroOnSurface(0.85f), compact, "mini_game_best")
            }
            if (compact && importing) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                    ImportNote(importing, progress, game.accent)
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        if (lifecycle.currentState != androidx.lifecycle.Lifecycle.State.RESUMED) {
                            return@onPreviewKeyEvent true
                        }
                        if (pausedOnBackground) {
                            when (event.key) {
                                Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonStart -> {
                                    pausedOnBackground = false
                                    return@onPreviewKeyEvent true
                                }
                                Key.ButtonB, Key.Escape -> {
                                    onBack()
                                    return@onPreviewKeyEvent true
                                }
                                else -> return@onPreviewKeyEvent true
                            }
                        }
                        val mayRepeat = game == GameId.BRICKS || repeatDirections
                        if (event.nativeKeyEvent.repeatCount > 0 &&
                            (!mayRepeat || event.key !in ARROW_KEYS)
                        ) {
                            return@onPreviewKeyEvent event.key in ARROW_KEYS
                        }
                        when (event.key) {
                            Key.DirectionLeft, Key.DirectionRight,
                            Key.DirectionUp, Key.DirectionDown -> {
                                currentDirection(event.key)
                                true
                            }
                            Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                currentConfirm()
                                true
                            }
                            Key.ButtonY, Key.Spacebar -> {
                                val mark = currentMark
                                if (mark == null) false else { mark(); true }
                            }
                            Key.ButtonB, Key.Escape -> {
                                onBack()
                                true
                            }
                            else -> false
                        }
                    }
                    .focusable(),
                contentAlignment = Alignment.Center
            ) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // Upright boards use each game's own tall aspect instead of a letterboxed strip.
                    val aspect = if (maxHeight > maxWidth) game.portraitAspect else 16f / 9f
                    val boardWidth = minOf((maxWidth - 12.dp).coerceAtLeast(1.dp),
                        (maxHeight - 12.dp).coerceAtLeast(1.dp) * aspect)
                    val boardHeight = boardWidth / aspect
                    val boardShape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier
                            .size(boardWidth + 12.dp, boardHeight + 12.dp)
                            .testTag("mini_game_board")
                            .clip(boardShape)
                            .background(if (retro) cs.surfaceContainerHigh.copy(alpha = 0.88f) else cs.surfaceContainerHigh)
                            .border(2.dp, game.accent.copy(alpha = 0.65f), boardShape)
                            .drawWithContent {
                                drawContent()
                                // Static tube texture; reduced motion never creates a shimmer here.
                                if (retro) {
                                    val step = 4.dp.toPx()
                                    var y = 0f
                                    while (y < size.height) {
                                        drawRect(Color.Black.copy(alpha = 0.12f), Offset(0f, y), Size(size.width, step / 3))
                                        y += step
                                    }
                                }
                            }
                            .then(if (directGridTouch) Modifier else Modifier.pointerInput(touch) {
                                touchControls(
                                    touch,
                                    onTap = {
                                        if (pausedOnBackground) {
                                            pausedOnBackground = false
                                            return@touchControls
                                        }
                                        // A finger still on the glass at the crash must not restart at once.
                                        val settled = android.os.SystemClock.uptimeMillis() - overSince.longValue > 450
                                        if (!overState.value || settled) currentConfirm()
                                    },
                                    onSwipe = { if (!overState.value && !pausedOnBackground) currentDirection(it) },
                                    onAim = { if (!overState.value && !pausedOnBackground) currentAim(it) }
                                )
                            })
                    ) {
                    CompositionLocalProvider(LocalMiniGamePaused provides pausedOnBackground) {
                        content(
                            Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BoardColor)
                        )
                    }
                    if (pausedOnBackground && !waitingForStart && !gameOver) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(boardShape)
                                .background(Color.Black.copy(alpha = 0.58f))
                                .pointerInput(Unit) {
                                    detectTapGestures { pausedOnBackground = false }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            RetroPanel(
                                Modifier.padding(12.dp).clickable { pausedOnBackground = false },
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(
                                    stringResource(R.string.arcade_paused_resume),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = game.accent,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                    if (waitingForStart && !gameOver) {
                        Box(
                            Modifier.fillMaxSize().then(
                                if (directGridTouch) Modifier.pointerInput(Unit) {
                                    detectTapGestures { currentConfirm() }
                                } else Modifier
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            RetroPanel(
                                Modifier.padding(12.dp).clickable(onClick = currentConfirm),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(
                                    stringResource(R.string.arcade_ready),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = game.accent,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                    if (gameOver) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(boardShape)
                                .background(Color.Black.copy(alpha = 0.58f))
                                .then(if (directGridTouch) Modifier.pointerInput(Unit) {
                                    detectTapGestures {
                                        val settled = android.os.SystemClock.uptimeMillis() - overSince.longValue > 450
                                        if (settled) currentConfirm()
                                    }
                                } else Modifier),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (retro) cs.surfaceContainerHigh.copy(alpha = 0.94f) else cs.surfaceContainerHigh,
                                border = BorderStroke(1.5.dp, game.accent.copy(alpha = 0.55f))
                            ) {
                                Column(
                                    Modifier.padding(horizontal = if (compact) 16.dp else 28.dp, vertical = if (compact) 12.dp else 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        stringResource(if (won) R.string.arcade_win else R.string.arcade_game_over),
                                        fontFamily = if (retro) PixelFont else Display,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = if (compact) 14.sp else 20.sp,
                                        color = game.accent
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "${stringResource(R.string.arcade_score)}: $score",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = retroOnSurface()
                                    )
                                    if (newBest) {
                                        Text(
                                            stringResource(R.string.arcade_new_best),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = HintGreen
                                        )
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        stringResource(R.string.arcade_restart),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = retroOnSurface(0.8f)
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val hints = buildList {
                if (gameOver || waitingForStart) {
                    add(GamepadHint("A", stringResource(if (gameOver) R.string.arcade_restart else R.string.arcade_start), HintGreen, onConfirm))
                } else if (playConfirmHint != null) {
                    add(GamepadHint("A", playConfirmHint, HintGreen, onConfirm))
                }
                if (!gameOver && onMark != null && markLabel != null) {
                    add(GamepadHint("Y", markLabel, game.accent, onMark))
                }
                add(GamepadHint("B", stringResource(R.string.arcade_back_hint), HintBlue, onBack))
            }
            GamepadHintBar(hints = hints)
        }
    }
}

private val ARROW_KEYS = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

internal enum class TouchMode {
    /** One direction per swipe, a short tap confirms. */
    Swipe,
    /** Every stretch of a drag can turn again without lifting the finger. */
    Steer,
    /** The finger's horizontal position steers; a short tap confirms. */
    Aim,
    /** Confirms the moment the finger lands. */
    Press
}

private suspend fun PointerInputScope.touchControls(
    mode: TouchMode,
    onTap: () -> Unit,
    onSwipe: (Key) -> Unit,
    onAim: (Float) -> Unit
) {
    val swipeDistance = 28.dp.toPx()
    val tapSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown()
        when (mode) {
            TouchMode.Press -> onTap()
            TouchMode.Aim -> onAim(down.position.x / size.width)
            else -> Unit
        }
        var anchor = down.position
        var travelled = 0f
        var swiped = false
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            travelled = maxOf(travelled, (change.position - down.position).getDistance())
            if (mode == TouchMode.Aim) {
                onAim(change.position.x / size.width)
                change.consume()
                continue
            }
            if (mode == TouchMode.Press || swiped && mode == TouchMode.Swipe) continue
            val delta = change.position - anchor
            if (delta.getDistance() >= swipeDistance) {
                onSwipe(
                    if (abs(delta.x) > abs(delta.y)) {
                        if (delta.x > 0) Key.DirectionRight else Key.DirectionLeft
                    } else {
                        if (delta.y > 0) Key.DirectionDown else Key.DirectionUp
                    }
                )
                swiped = true
                anchor = change.position
                change.consume()
            }
        }
        if (mode != TouchMode.Press && !swiped && travelled <= tapSlop) onTap()
    }
}

internal data class MiniGridGeometry(
    val columns: Int,
    val rows: Int,
    val left: Float,
    val top: Float,
    val cell: Float,
    val gap: Float
) {
    fun indexAt(offset: Offset): Int? {
        if (cell <= 0f) return null
        val localX = offset.x - left
        val localY = offset.y - top
        if (localX < 0f || localY < 0f) return null
        val col = (localX / (cell + gap)).toInt()
        val row = (localY / (cell + gap)).toInt()
        if (col !in 0 until columns || row !in 0 until rows) return null
        if (localX - col * (cell + gap) > cell || localY - row * (cell + gap) > cell) return null
        return row * columns + col
    }

    companion object {
        fun create(size: Size, columns: Int, rows: Int, hudFraction: Float, gapFraction: Float = 0f): MiniGridGeometry {
            val hud = size.height * hudFraction
            val gap = size.minDimension * gapFraction
            val cell = min(
                (size.width - gap * (columns + 1)) / columns,
                (size.height - hud - gap * (rows + 1)) / rows
            ).coerceAtLeast(0f)
            return MiniGridGeometry(
                columns = columns,
                rows = rows,
                left = (size.width - cell * columns - gap * (columns - 1)) / 2f,
                top = hud + (size.height - hud - cell * rows - gap * (rows - 1)) / 2f,
                cell = cell,
                gap = gap
            )
        }
    }
}

private fun Modifier.gridTouch(
    enabled: Boolean,
    columns: Int,
    rows: Int,
    hudFraction: Float,
    onTap: (Int) -> Unit,
    onLongPress: ((Int) -> Unit)? = null,
    gapFraction: Float = 0f
): Modifier {
    if (!enabled) return this
    return pointerInput(columns, rows, hudFraction, gapFraction, onTap, onLongPress) {
        detectTapGestures(
            onTap = { offset ->
                MiniGridGeometry.create(Size(size.width.toFloat(), size.height.toFloat()), columns, rows, hudFraction, gapFraction)
                    .indexAt(offset)?.let(onTap)
            },
            onLongPress = onLongPress?.let { mark ->
                { offset: Offset ->
                    MiniGridGeometry.create(Size(size.width.toFloat(), size.height.toFloat()), columns, rows, hudFraction, gapFraction)
                        .indexAt(offset)?.let(mark)
                }
            }
        )
    }
}

@Composable
private fun ScoreBlock(label: String, value: Int, color: Color, compact: Boolean = false, tag: String? = null) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = retroOnSurface(0.55f),
            letterSpacing = 1.sp
        )
        Text(
            value.toString(),
            modifier = tag?.let { Modifier.testTag(it) } ?: Modifier,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 20.sp else 26.sp,
            color = color
        )
    }
}

/* ---------------------------------------------------------------------------------------------
 * Snake
 * ------------------------------------------------------------------------------------------- */

private const val SNAKE_COLS = 24
private const val SNAKE_ROWS = 15
private const val SNAKE_TICK = 0.122f

internal data class SnakeState(
    val body: List<Int> = listOf(75, 74, 73),
    val pending: Int = 1,
    val started: Boolean = false,
    val food: Int = 5 * SNAKE_COLS + 17,
    val score: Int = 0,
    val alive: Boolean = true,
    val won: Boolean = false,
    val foodsEaten: Int = 0,
    val bonusFood: Boolean = false,
    val queued: Int? = null
) {
    /** Wrap-aware travel direction between head and neck so edge wrapping never breaks turn checks. */
    private fun currentDirection(): Int {
        if (body.size < 2) return pending
        val hCol = body[0] % SNAKE_COLS
        val hRow = body[0] / SNAKE_COLS
        val nCol = body[1] % SNAKE_COLS
        val nRow = body[1] / SNAKE_COLS
        val dx = when {
            hCol == (nCol + 1) % SNAKE_COLS -> 1
            nCol == (hCol + 1) % SNAKE_COLS -> -1
            else -> 0
        }
        val dy = when {
            hRow == (nRow + 1) % SNAKE_ROWS -> SNAKE_COLS
            nRow == (hRow + 1) % SNAKE_ROWS -> -SNAKE_COLS
            else -> 0
        }
        return if (dx != 0) dx else if (dy != 0) dy else pending
    }

    fun turn(next: Int): SnakeState {
        if (!alive) return this
        val current = currentDirection()
        if (!started) {
            if (next == -current) return this
            return copy(pending = next, queued = null, started = true)
        }
        if (pending == current) {
            if (next == current || next == -current) return this
            return copy(pending = next, queued = null)
        }
        // A valid first turn is already pending for this tick; buffer a second non-reversing turn
        // for the next tick so fast U-turns feel crisp without ever reversing into the neck.
        if (next == pending || next == -pending) return this
        return copy(queued = next)
    }

    fun tick(): SnakeState {
        if (!alive || !started) return this
        val step = pending
        val nextPending = queued ?: step
        val head = body.first()
        val col = (head % SNAKE_COLS + when (step) {
            -1 -> -1
            1 -> 1
            else -> 0
        } + SNAKE_COLS) % SNAKE_COLS
        val row = (head / SNAKE_COLS + when (step) {
            -SNAKE_COLS -> -1
            SNAKE_COLS -> 1
            else -> 0
        } + SNAKE_ROWS) % SNAKE_ROWS
        val next = row * SNAKE_COLS + col
        // The tail frees up in the same tick, so chasing it is legal.
        val blocking = if (next == food) body else body.dropLast(1)
        if (next in blocking) return copy(alive = false)
        val grown = listOf(next) + body
        return if (next == food) {
            val free = (0 until SNAKE_COLS * SNAKE_ROWS).filter { it !in grown }
            val completed = free.isEmpty()
            val nextEaten = foodsEaten + 1
            val points = if (bonusFood) 3 else 1
            copy(
                body = grown,
                pending = nextPending,
                queued = null,
                food = free.randomOrNull() ?: -1,
                score = score + points,
                alive = !completed,
                won = completed,
                foodsEaten = nextEaten,
                bonusFood = !completed && nextEaten % 5 == 4
            )
        } else {
            copy(body = grown.dropLast(1), pending = nextPending, queued = null)
        }
    }
}

@Composable
private fun SnakeGame(
    best: Int,
    importing: Boolean,
    progress: ImportProgress?,
    onBest: (Int) -> Unit,
    onBack: () -> Unit
) {
    var state by remember { mutableStateOf(SnakeState()) }
    var newBest by remember { mutableStateOf(false) }
    val reducedMotion = !LocalUiEffects.current.animates(UiEffect.MINI_GAMES)
    val sounds = com.retrobit.app.ui.components.LocalUiSounds.current
    val effects = remember { MiniEffects() }
    var previousBody by remember { mutableStateOf(state.body) }
    var travelDir by remember { mutableIntStateOf(1) }
    val tickPhase = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    LaunchedEffect(state.alive, state.won) {
        if (!state.alive) {
            newBest = state.score > best
            onBest(state.score)
        } else {
            newBest = false
        }
    }

    GameScaffold(
        game = GameId.SNAKE,
        score = state.score,
        best = maxOf(best, state.score),
        gameOver = !state.alive,
        newBest = newBest,
        won = state.won,
        waitingForStart = state.alive && !state.started,
        importing = importing,
        progress = progress,
        onConfirm = {
            when {
                !state.alive -> {
                    state = SnakeState()
                    previousBody = state.body
                    travelDir = 1
                    tickPhase.floatValue = 0f
                    effects.clear()
                    sounds.play(GameSound.Confirm)
                }
                !state.started -> {
                    state = state.copy(started = true)
                    tickPhase.floatValue = SNAKE_TICK * 0.9f
                    sounds.play(GameSound.Confirm)
                }
            }
        },
        onDirection = { key ->
            val turn = when (key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                Key.DirectionUp -> -SNAKE_COLS
                Key.DirectionDown -> SNAKE_COLS
                else -> 0
            }
            if (turn != 0) {
                val wasStarted = state.started
                val next = state.turn(turn)
                if (next != state) {
                    if (!wasStarted && next.started) tickPhase.floatValue = SNAKE_TICK * 0.9f
                    sounds.play(GameSound.Move)
                }
                state = next
            }
        },
        onBack = onBack,
        touch = TouchMode.Steer
    ) { modifier ->
        GameFrames(state.alive && state.started || (!reducedMotion && effects.active)) { dt ->
            if (reducedMotion) effects.clear() else effects.step(dt)
            if (state.alive && state.started) {
                tickPhase.floatValue += dt
                while (tickPhase.floatValue >= SNAKE_TICK && state.alive) {
                    tickPhase.floatValue -= SNAKE_TICK
                    val before = state
                    travelDir = before.pending
                    val next = before.tick()
                    previousBody = before.body
                    state = next
                    if (next.score > before.score) {
                        sounds.play(GameSound.Score)
                        if (!reducedMotion) {
                            effects.burst(
                                (before.food % SNAKE_COLS + 0.5f) / SNAKE_COLS,
                                (before.food / SNAKE_COLS + 0.5f) / SNAKE_ROWS,
                                if (before.bonusFood) Color(0xFFFACC15) else Color(0xFFFF6B6B)
                            )
                        }
                    } else if (!next.alive && !next.won) {
                        previousBody = next.body
                        tickPhase.floatValue = 0f
                        sounds.play(GameSound.Collision)
                    }
                }
            }
        }
        Canvas(modifier) {
            val cw = size.width / SNAKE_COLS
            val ch = size.height / SNAKE_ROWS
            drawRect(Color(0xFFB9C98B))
            for (row in 0 until SNAKE_ROWS) {
                for (col in 0 until SNAKE_COLS) {
                    drawRect(Color(0xFF536C39).copy(alpha = 0.13f),
                        Offset(col * cw, row * ch), Size(cw * 0.92f, ch * 0.92f))
                }
            }
            if (state.food >= 0) {
                val fCol = state.food % SNAKE_COLS
                val fRow = state.food / SNAKE_COLS
                val pixel = min(cw, ch) / 8f
                if (state.bonusFood) {
                    bevelBlock(
                        Color(0xFFFACC15),
                        fCol * cw + cw * 0.14f,
                        fRow * ch + ch * 0.14f,
                        cw * 0.72f,
                        ch * 0.72f,
                        min(cw, ch) / 9f
                    )
                    drawCircle(
                        Color(0xFFFFF8DC),
                        min(cw, ch) * 0.16f,
                        Offset((fCol + 0.5f) * cw, (fRow + 0.5f) * ch)
                    )
                } else {
                    pixelFruit(fCol * cw + (cw - pixel * 7) / 2,
                        fRow * ch + (ch - pixel * 7) / 2, pixel)
                }
            }
            if (!reducedMotion) effects.draw(this)
            val blend = if (reducedMotion || !state.started || !state.alive) 1f
            else (tickPhase.floatValue / SNAKE_TICK).coerceIn(0f, 1f)
            val body = state.body
            val padX = cw * 0.08f
            val padY = ch * 0.08f
            val segW = cw - padX * 2f
            val segH = ch - padY * 2f
            val corner = androidx.compose.ui.geometry.CornerRadius(min(cw, ch) * 0.22f)

            fun drawJoint(c1: Float, r1: Float, c2: Float, r2: Float, color: Color) {
                if (abs(c2 - c1) > 1.2f || abs(r2 - r1) > 1.2f) return
                val minC = min(c1, c2)
                val maxC = maxOf(c1, c2)
                val minR = min(r1, r2)
                val maxR = maxOf(r1, r2)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(minC * cw + padX, minR * ch + padY),
                    size = Size((maxC - minC) * cw + segW, (maxR - minR) * ch + segH),
                    cornerRadius = corner
                )
            }

            // 1. Retracting tail segment (only when snake did not just grow on this tick)
            val grew = body.size > previousBody.size
            if (!grew && previousBody.isNotEmpty() && body.isNotEmpty()) {
                val oldTail = previousBody.last()
                val newTail = body.last()
                val oc = (oldTail % SNAKE_COLS).toFloat()
                val or = (oldTail / SNAKE_COLS).toFloat()
                val nc = (newTail % SNAKE_COLS).toFloat()
                val nr = (newTail / SNAKE_COLS).toFloat()
                if (abs(nc - oc) <= 1f && abs(nr - or) <= 1f) {
                    val tc = oc + (nc - oc) * blend
                    val tr = or + (nr - or) * blend
                    drawJoint(tc, tr, nc, nr, Color(0xFF324A2E).copy(alpha = 0.78f))
                }
            }

            // 2. Stationary continuous body segments bridging every 90-degree corner with zero gaps
            for (i in body.lastIndex downTo 1) {
                val cell = body[i]
                val c = (cell % SNAKE_COLS).toFloat()
                val r = (cell / SNAKE_COLS).toFloat()
                val fade = 1f - 0.35f * (i.toFloat() / body.size.coerceAtLeast(1))
                val segColor = Color(0xFF2D472B).copy(alpha = 0.72f + 0.28f * fade)
                if (i + 1 < body.size) {
                    val tailSide = body[i + 1]
                    drawJoint(c, r, (tailSide % SNAKE_COLS).toFloat(), (tailSide / SNAKE_COLS).toFloat(), segColor)
                }
                drawRoundRect(
                    color = segColor,
                    topLeft = Offset(c * cw + padX, r * ch + padY),
                    size = Size(segW, segH),
                    cornerRadius = corner
                )
            }

            // 3. Smoothly advancing head segment bridged cleanly to the neck
            if (body.isNotEmpty()) {
                val headCell = body[0]
                val prevHead = previousBody.firstOrNull() ?: headCell
                val prevC = (prevHead % SNAKE_COLS).toFloat()
                val prevR = (prevHead / SNAKE_COLS).toFloat()
                val nextC = (headCell % SNAKE_COLS).toFloat()
                val nextR = (headCell / SNAKE_COLS).toFloat()
                val wrapped = abs(nextC - prevC) > 1f || abs(nextR - prevR) > 1f
                val headC = if (wrapped) nextC else prevC + (nextC - prevC) * blend
                val headR = if (wrapped) nextR else prevR + (nextR - prevR) * blend
                val headColor = Color(0xFF1B3525)
                if (!wrapped) {
                    drawJoint(prevC, prevR, headC, headR, Color(0xFF264229))
                }
                if (body.size > 1) {
                    val neck = body[1]
                    val neckC = (neck % SNAKE_COLS).toFloat()
                    val neckR = (neck / SNAKE_COLS).toFloat()
                    drawJoint(neckC, neckR, headC, headR, Color(0xFF264229))
                }
                bevelBlock(
                    headColor,
                    headC * cw + padX * 0.8f,
                    headR * ch + padY * 0.8f,
                    cw - padX * 1.6f,
                    ch - padY * 1.6f,
                    min(cw, ch) / 10f
                )
                // Directional eyes following actual travel direction
                val eyeSize = min(cw, ch) * 0.17f
                val (e1, e2) = when (travelDir) {
                    -1 -> Pair(Offset(0.24f, 0.24f), Offset(0.24f, 0.62f))
                    -SNAKE_COLS -> Pair(Offset(0.24f, 0.22f), Offset(0.62f, 0.22f))
                    SNAKE_COLS -> Pair(Offset(0.24f, 0.62f), Offset(0.62f, 0.62f))
                    else -> Pair(Offset(0.60f, 0.24f), Offset(0.60f, 0.62f))
                }
                listOf(e1, e2).forEach { rel ->
                    val ex = headC * cw + rel.x * cw
                    val ey = headR * ch + rel.y * ch
                    drawRect(Color(0xFFE8F0B8), Offset(ex, ey), Size(eyeSize, eyeSize))
                    drawRect(Color(0xFF102018), Offset(ex + eyeSize * 0.3f, ey + eyeSize * 0.3f), Size(eyeSize * 0.48f, eyeSize * 0.48f))
                }
            }
        }
    }
}

/* ---------------------------------------------------------------------------------------------
 * 2048
 * ------------------------------------------------------------------------------------------- */

internal data class TileSlide(val from: Int, val to: Int, val value: Int)

internal data class Tiles2048(
    val cells: IntArray,
    val score: Int = 0,
    val over: Boolean = false,
    val slides: List<TileSlide> = emptyList(),
    val merges: Set<Int> = emptySet(),
    val spawned: Int = -1
) {
    companion object {
        fun newGame(): Tiles2048 {
            var cells = IntArray(16)
            cells = spawn(cells)
            cells = spawn(cells)
            return Tiles2048(cells)
        }

        private fun spawn(cells: IntArray): IntArray {
            val free = cells.indices.filter { cells[it] == 0 }
            if (free.isEmpty()) return cells
            val next = cells.copyOf()
            next[free.random()] = if (Random.nextInt(10) == 0) 4 else 2
            return next
        }

        private fun isOver(cells: IntArray): Boolean {
            for (i in cells.indices) {
                if (cells[i] == 0) return false
                val row = i / 4
                val col = i % 4
                if (col < 3 && cells[i] == cells[i + 1]) return false
                if (row < 3 && cells[i] == cells[i + 4]) return false
            }
            return true
        }
    }

    fun move(dx: Int, dy: Int): Tiles2048 {
        if (over || dx == 0 && dy == 0) return this
        val next = IntArray(16)
        val travel = ArrayList<TileSlide>(16)
        val mergedCells = HashSet<Int>(8)
        var gained = 0
        for (line in 0 until 4) {
            val order = IntArray(4) { position ->
                val p = if (dx < 0 || dx == 0 && dy < 0) position else 3 - position
                if (dx != 0) line * 4 + p else p * 4 + line
            }
            val occupied = order.filter { cells[it] != 0 }
            var source = 0
            var destination = 0
            while (source < occupied.size) {
                val from = occupied[source]
                val to = order[destination++]
                val value = cells[from]
                travel.add(TileSlide(from, to, value))
                if (source + 1 < occupied.size && value == cells[occupied[source + 1]]) {
                    travel.add(TileSlide(occupied[source + 1], to, value))
                    next[to] = value * 2
                    gained += value * 2
                    mergedCells.add(to)
                    source += 2 // Each input tile merges once; never chain a newly merged tile.
                } else {
                    next[to] = value
                    source++
                }
            }
        }
        if (next.contentEquals(cells)) return this
        val spawnedCells = spawn(next)
        val spawnIndex = next.indices.firstOrNull { next[it] == 0 && spawnedCells[it] != 0 } ?: -1
        return Tiles2048(spawnedCells, score + gained, isOver(spawnedCells), travel, mergedCells, spawnIndex)
    }
}

private fun tileColor(value: Int): Color = when (value) {
    2 -> Color(0xFF37465A)
    4 -> Color(0xFF425B68)
    8 -> Color(0xFF536C69)
    16 -> Color(0xFF807648)
    32 -> Color(0xFFA38242)
    64 -> Color(0xFFC58D44)
    128 -> Color(0xFFD9A154)
    256 -> Color(0xFFE9B662)
    512 -> Color(0xFFF3C775)
    1024 -> Color(0xFFF7D58D)
    2048 -> Color(0xFFFFE5A8)
    else -> Color(0xFF7753A6)
}

private fun tileInk(value: Int): Color =
    if (value >= 128) Color(0xFF222A38) else Color(0xFFFFE5A8)

@Composable
private fun TilesGame(
    best: Int,
    importing: Boolean,
    progress: ImportProgress?,
    onBest: (Int) -> Unit,
    onBack: () -> Unit
) {
    var state by remember { mutableStateOf(Tiles2048.newGame()) }
    var newBest by remember { mutableStateOf(false) }
    val reducedMotion = !LocalUiEffects.current.animates(UiEffect.MINI_GAMES)
    val sounds = com.retrobit.app.ui.components.LocalUiSounds.current
    val motion = remember { androidx.compose.runtime.mutableFloatStateOf(0.24f) }
    var queued by remember { mutableStateOf<Key?>(null) }
    fun move(key: Key) {
        val moved = when (key) {
            Key.DirectionLeft -> state.move(-1, 0)
            Key.DirectionRight -> state.move(1, 0)
            Key.DirectionUp -> state.move(0, -1)
            Key.DirectionDown -> state.move(0, 1)
            else -> state
        }
        if (moved !== state) {
            sounds.play(if (moved.score > state.score) GameSound.Score else GameSound.Move)
            state = moved
            motion.floatValue = if (reducedMotion) 0.24f else 0f
        }
    }
    GameFrames(!reducedMotion && motion.floatValue < 0.24f) { dt ->
        motion.floatValue = (motion.floatValue + dt).coerceAtMost(0.24f)
        if (motion.floatValue >= 0.24f) {
            queued?.let { key -> queued = null; move(key) }
        }
    }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            motion.floatValue = 0.24f
            queued?.let { key -> queued = null; move(key) }
        }
    }
    LaunchedEffect(state.over) {
        if (state.over) {
            newBest = state.score > best
            onBest(state.score)
        } else {
            newBest = false
        }
    }
    GameScaffold(
        game = GameId.G2048,
        score = state.score,
        best = maxOf(best, state.score),
        gameOver = state.over && (reducedMotion || motion.floatValue >= 0.24f),
        newBest = newBest,
        importing = importing,
        progress = progress,
        onConfirm = {
            if (state.over) {
                state = Tiles2048.newGame()
                queued = null
                motion.floatValue = 0.24f
                sounds.play(GameSound.Confirm)
            }
        },
        onDirection = { key ->
            // One buffered direction prevents overlapping slides without an unbounded input queue.
            if (!reducedMotion && motion.floatValue < 0.24f) queued = key else move(key)
        },
        onBack = onBack
    ) { modifier ->
        Canvas(modifier.padding(10.dp)) {
            val side = min(size.width, size.height)
            val gap = side * 0.022f
            val tile = (side - gap * 5f) / 4f
            val left = (size.width - side) / 2f
            val top = (size.height - side) / 2f
            drawRect(Color(0xFF1E2338))
            for (i in 0 until 16) {
                bevelBlock(Color(0xFF30384B), left + gap + (i % 4) * (tile + gap),
                    top + gap + (i / 4) * (tile + gap), tile, tile, tile / 24f)
            }
            fun drawTile(value: Int, col: Float, row: Float, scale: Float = 1f) {
                val x = left + gap + col * (tile + gap)
                val y = top + gap + row * (tile + gap)
                val inset = tile * (1f - scale) / 2f
                bevelBlock(tileColor(value), x + inset, y + inset,
                    tile * scale, tile * scale, tile * scale / 24f)
                val digits = value.toString().length
                val pixel = tile * scale / if (digits > 3) 22f else if (digits > 2) 18f else 14f
                pixelNumber(value, x + (tile - (digits * 4 - 1) * pixel) / 2,
                    y + (tile - 5 * pixel) / 2, pixel, tileInk(value))
            }
            val elapsed = if (reducedMotion) 0.24f else motion.floatValue
            if (elapsed < 0.105f && state.slides.isNotEmpty()) {
                val t = (elapsed / 0.105f).coerceIn(0f, 1f)
                val ease = 1f - (1f - t) * (1f - t) * (1f - t)
                // Both original tiles converge on their merge target before showing the new value.
                state.slides.forEach { slide ->
                    drawTile(slide.value,
                        slide.from % 4 + (slide.to % 4 - slide.from % 4) * ease,
                        slide.from / 4 + (slide.to / 4 - slide.from / 4) * ease)
                }
            } else {
                val pulse = ((elapsed - 0.105f) / 0.135f).coerceIn(0f, 1f)
                for (i in state.cells.indices) {
                    val value = state.cells[i]
                    if (value == 0) continue
                    val scale = when {
                        reducedMotion -> 1f
                        i == state.spawned -> 0.72f + 0.28f * pulse + 0.08f * kotlin.math.sin(pulse * kotlin.math.PI).toFloat()
                        i in state.merges -> 1f + 0.15f * kotlin.math.sin(pulse * kotlin.math.PI).toFloat()
                        else -> 1f
                    }
                    drawTile(value, (i % 4).toFloat(), (i / 4).toFloat(), scale)
                }
            }
        }
    }
}

/* ---------------------------------------------------------------------------------------------
 * Bricks
 * ------------------------------------------------------------------------------------------- */

private const val BRICK_COLS = 8
private const val BRICK_ROWS = 4
private const val BRICK_LEFT = 0.05f
private const val BRICK_RIGHT = 0.95f
private const val BRICK_GAP = 0.008f
private const val BRICK_TOP = 0.07f
private const val BRICK_HEIGHT = 0.042f
private const val PADDLE_Y = 0.88f
private const val PADDLE_HALF = 0.09f
private const val PADDLE_HEIGHT = 0.024f
private const val BALL_RADIUS = 0.017f

private fun brickWidth() =
    (BRICK_RIGHT - BRICK_LEFT - BRICK_GAP * (BRICK_COLS - 1)) / BRICK_COLS

internal data class BrickDrop(val x: Float, val y: Float, val wide: Boolean)

internal data class BricksState(
    val paddleX: Float = 0.5f,
    val paddleTarget: Float = 0.5f,
    val ballX: Float = 0.5f,
    val ballY: Float = PADDLE_Y - PADDLE_HEIGHT / 2 - BALL_RADIUS - 0.004f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val bricks: BooleanArray = BooleanArray(BRICK_COLS * BRICK_ROWS) { true },
    val score: Int = 0,
    val lives: Int = 3,
    val started: Boolean = false,
    val over: Boolean = false,
    val hitBricks: List<Int> = emptyList(),
    val collisionCount: Int = 0,
    val drops: List<BrickDrop> = emptyList(),
    val wideTimer: Float = 0f
) {
    val activePaddleHalf: Float get() = if (wideTimer > 0f) PADDLE_HALF * 1.45f else PADDLE_HALF

    fun movePaddle(delta: Float): BricksState {
        if (over) return this
        val half = activePaddleHalf
        val x = (paddleTarget + delta).coerceIn(half + 0.01f, 1f - half - 0.01f)
        return copy(paddleTarget = x)
    }

    fun launch(): BricksState {
        if (over) return BricksState()
        if (started) return this
        return copy(
            started = true,
            paddleX = paddleTarget,
            vx = if (Random.nextBoolean()) 0.30f else -0.30f,
            vy = -0.52f,
            ballX = paddleTarget,
            ballY = PADDLE_Y - PADDLE_HEIGHT / 2 - BALL_RADIUS - 0.004f
        )
    }

    fun step(dt: Float, smoothPaddle: Boolean = true): BricksState {
        if (over) return this
        val time = dt.coerceIn(0f, 0.05f)
        val half = activePaddleHalf
        val x = (if (!smoothPaddle || abs(paddleTarget - paddleX) < 0.0005f) paddleTarget else
            paddleX + (paddleTarget - paddleX) * min(1f, time * 20f))
            .coerceIn(half + 0.01f, 1f - half - 0.01f)
        var dropBonus = 0
        var nextWide = (wideTimer - time).coerceAtLeast(0f)
        val nextDrops = if (!started || drops.isEmpty()) emptyList() else buildList {
            drops.forEach { d ->
                val ny = d.y + 0.34f * time
                if (ny >= PADDLE_Y - 0.01f && ny <= PADDLE_Y + PADDLE_HEIGHT + 0.02f &&
                    abs(d.x - x) <= half + 0.025f
                ) {
                    if (d.wide) nextWide = 10f else dropBonus += 35
                } else if (ny <= 1.03f) {
                    add(d.copy(y = ny))
                }
            }
        }
        var state = copy(
            paddleX = x,
            ballX = if (started) ballX else x,
            hitBricks = emptyList(),
            score = score + dropBonus,
            drops = nextDrops,
            wideTimer = nextWide
        )
        if (!started) return state
        var left = time
        while (left > 0f && state.started && !state.over) {
            val slice = min(left, 0.008f)
            left -= slice
            state = state.integrate(slice)
        }
        return state
    }

    private fun integrate(dt: Float): BricksState {
        var x = ballX + vx * dt
        var y = ballY + vy * dt
        var dx = vx
        var dy = vy
        var collisions = collisionCount
        var hits = hitBricks
        var spawnedDrops = drops
        if (x - BALL_RADIUS < 0f) {
            x = BALL_RADIUS
            dx = abs(dx)
            collisions++
        }
        if (x + BALL_RADIUS > 1f) {
            x = 1f - BALL_RADIUS
            dx = -abs(dx)
            collisions++
        }
        if (y - BALL_RADIUS < 0f) {
            y = BALL_RADIUS
            dy = abs(dy)
            collisions++
        }
        var rack = bricks
        var gained = 0
        val width = brickWidth()
        for (i in bricks.indices) {
            if (!bricks[i]) continue
            val col = i % BRICK_COLS
            val row = i / BRICK_COLS
            val bx = BRICK_LEFT + col * (width + BRICK_GAP)
            val by = BRICK_TOP + row * (BRICK_HEIGHT + BRICK_GAP)
            if (x + BALL_RADIUS > bx && x - BALL_RADIUS < bx + width &&
                y + BALL_RADIUS > by && y - BALL_RADIUS < by + BRICK_HEIGHT
            ) {
                if (rack === bricks) rack = bricks.copyOf()
                rack[i] = false
                gained += (BRICK_ROWS - row) * 10
                if (hits.size < 8) hits = hits + i
                collisions++
                if (collisions % 4 == 0 && spawnedDrops.size < 2) {
                    spawnedDrops = spawnedDrops + BrickDrop(
                        x = bx + width / 2f,
                        y = by + BRICK_HEIGHT / 2f,
                        wide = (collisions / 4) % 2 == 1
                    )
                }
                val penetrationX = min(x + BALL_RADIUS - bx, bx + width - (x - BALL_RADIUS))
                val penetrationY = min(y + BALL_RADIUS - by, by + BRICK_HEIGHT - (y - BALL_RADIUS))
                if (penetrationX < penetrationY) {
                    dx = if (ballX < bx) -abs(dx) else abs(dx)
                    x = if (dx < 0f) bx - BALL_RADIUS else bx + width + BALL_RADIUS
                } else {
                    dy = if (ballY < by) -abs(dy) else abs(dy)
                    y = if (dy < 0f) by - BALL_RADIUS else by + BRICK_HEIGHT + BALL_RADIUS
                }
                break
            }
        }
        val half = activePaddleHalf
        if (dy > 0f && y + BALL_RADIUS >= PADDLE_Y &&
            y - BALL_RADIUS <= PADDLE_Y + PADDLE_HEIGHT &&
            abs(x - paddleX) <= half + BALL_RADIUS
        ) {
            y = PADDLE_Y - BALL_RADIUS
            dx = ((x - paddleX) / half).coerceIn(-1f, 1f) * 0.5f
            dy = -abs(dy)
            collisions++
        }
        var scoreNow = score + gained
        if (rack.all { !it }) {
            rack = BooleanArray(BRICK_COLS * BRICK_ROWS) { true }
            scoreNow += 50
        }
        if (y - BALL_RADIUS > 1f) {
            val leftLives = lives - 1
            return if (leftLives <= 0) {
                copy(ballX = x, ballY = y, bricks = rack, score = scoreNow, lives = 0, over = true,
                    hitBricks = hits, collisionCount = collisions, drops = emptyList(), wideTimer = 0f)
            } else {
                copy(
                    ballX = paddleX,
                    ballY = PADDLE_Y - PADDLE_HEIGHT / 2 - BALL_RADIUS - 0.004f,
                    vx = 0f,
                    vy = 0f,
                    bricks = rack,
                    score = scoreNow,
                    lives = leftLives,
                    started = false,
                    hitBricks = hits,
                    collisionCount = collisions,
                    drops = emptyList(),
                    wideTimer = 0f
                )
            }
        }
        return copy(ballX = x, ballY = y, vx = dx, vy = dy, bricks = rack, score = scoreNow,
            hitBricks = hits, collisionCount = collisions, drops = spawnedDrops)
    }
}

private val BRICK_COLORS = listOf(
    Color(0xFFF87171),
    Color(0xFFFB923C),
    Color(0xFFFACC15),
    Color(0xFF4ADE80)
)

@Composable
private fun BricksGame(
    best: Int,
    importing: Boolean,
    progress: ImportProgress?,
    onBest: (Int) -> Unit,
    onBack: () -> Unit
) {
    var state by remember { mutableStateOf(BricksState()) }
    var newBest by remember { mutableStateOf(false) }
    val reducedMotion = !LocalUiEffects.current.animates(UiEffect.MINI_GAMES)
    val sounds = com.retrobit.app.ui.components.LocalUiSounds.current
    val effects = remember { MiniEffects() }
    GameFrames(
        !state.over && (state.started || state.paddleTarget != state.paddleX) ||
            (!reducedMotion && effects.active)
    ) { dt ->
        if (reducedMotion) effects.clear() else effects.step(dt)
        val before = state
        val next = before.step(dt, smoothPaddle = !reducedMotion)
        state = next
        if (next.lives < before.lives) {
            effects.clear() // Never draw a trail connecting the lost ball to its respawn.
            sounds.play(GameSound.Collision)
        } else if (next.score > before.score) {
            sounds.play(GameSound.Score)
        } else if (next.collisionCount != before.collisionCount) {
            sounds.play(GameSound.Collision)
        }
        if (!reducedMotion && !before.over) {
            next.hitBricks.forEach { i ->
                val row = i / BRICK_COLS
                effects.burst(
                    BRICK_LEFT + (i % BRICK_COLS) * (brickWidth() + BRICK_GAP) + brickWidth() / 2f,
                    BRICK_TOP + row * (BRICK_HEIGHT + BRICK_GAP) + BRICK_HEIGHT / 2f,
                    BRICK_COLORS[row], count = 6
                )
            }
            if (next.started && !next.over) effects.trail(next.ballX, next.ballY)
        }
    }
    LaunchedEffect(state.over) {
        if (state.over) {
            newBest = state.score > best
            onBest(state.score)
        } else {
            newBest = false
        }
    }

    GameScaffold(
        game = GameId.BRICKS,
        score = state.score,
        best = maxOf(best, state.score),
        gameOver = state.over,
        newBest = newBest,
        importing = importing,
        progress = progress,
        onConfirm = {
            val next = state.launch()
            if (next !== state) {
                effects.clear()
                sounds.play(GameSound.Confirm)
                state = next
            }
        },
        onDirection = { key ->
            val delta = when (key) {
                Key.DirectionLeft -> -0.09f
                Key.DirectionRight -> 0.09f
                else -> 0f
            }
            if (delta != 0f) {
                val next = state.movePaddle(delta)
                if (next.paddleTarget != state.paddleTarget) sounds.play(GameSound.Move)
                state = next
            }
        },
        onBack = onBack,
        waitingForStart = !state.started,
        touch = TouchMode.Aim,
        onAim = { x -> state = state.movePaddle(x - state.paddleTarget) }
    ) { modifier ->
        Canvas(modifier) {
            drawRect(Color(0xFF121B38))
            repeat(36) { i ->
                drawRect(Color(0xFF718ABA), Offset((i * 37 % 160) * size.width / 160,
                    (i * 19 % 120) * size.height / 120), Size(size.width / 320, size.height / 240))
            }
            repeat(8) { i ->
                drawLine(Color(0xFF273D68), Offset(0f, size.height * (0.5f + i * 0.06f)),
                    Offset(size.width, size.height * (0.5f + i * 0.06f)), size.height / 240)
                drawLine(Color(0xFF273D68), Offset(size.width / 2, size.height * 0.5f),
                    Offset(i * size.width / 7, size.height), size.width / 320)
            }
            val width = brickWidth()
            for (i in state.bricks.indices) {
                val col = i % BRICK_COLS
                val row = i / BRICK_COLS
                val x = BRICK_LEFT + col * (width + BRICK_GAP)
                val y = BRICK_TOP + row * (BRICK_HEIGHT + BRICK_GAP)
                val color = BRICK_COLORS[row % BRICK_COLORS.size]
                if (state.bricks[i]) bevelBlock(color, x * size.width, y * size.height,
                    width * size.width, BRICK_HEIGHT * size.height, size.minDimension / 180f)
            }
            // Lives as small pips in the bottom-left corner.
            repeat(3) { i ->
                drawRect(
                    if (i < state.lives) Color(0xFFB7D4EC) else Color(0xFF35455E),
                    Offset(size.width * 0.025f + i * size.minDimension * 0.045f, size.height * 0.945f),
                    Size(size.minDimension * 0.024f, size.minDimension * 0.024f)
                )
            }
            state.drops.forEach { drop ->
                val dropColor = if (drop.wide) Color(0xFF5EEAD4) else Color(0xFFFACC15)
                val dw = size.minDimension * 0.048f
                val dh = size.minDimension * 0.026f
                bevelBlock(
                    dropColor,
                    drop.x * size.width - dw / 2f,
                    drop.y * size.height - dh / 2f,
                    dw,
                    dh,
                    dw * 0.18f
                )
            }
            val paddleHalf = state.activePaddleHalf
            val paddleLeft = (state.paddleX - paddleHalf) * size.width
            val paddleColor = if (state.wideTimer > 0f) Color(0xFF7DD3FC) else Color(0xFFB7D4EC)
            bevelBlock(paddleColor, paddleLeft, PADDLE_Y * size.height,
                paddleHalf * 2 * size.width, PADDLE_HEIGHT * size.height, size.minDimension / 180f)
            if (!reducedMotion) effects.draw(this, GameId.BRICKS.accent, BALL_RADIUS)
            val ballWidth = BALL_RADIUS * size.width * 2f
            val ballHeight = BALL_RADIUS * size.height * 2f
            bevelBlock(Color(0xFFFFF4D6), state.ballX * size.width - ballWidth / 2,
                state.ballY * size.height - ballHeight / 2, ballWidth, ballHeight, minOf(ballWidth, ballHeight) / 5)
        }
    }
}

/* ---------------------------------------------------------------------------------------------
 * Blocks (Cozy Falling Blocks)
 * ------------------------------------------------------------------------------------------- */

internal enum class Tetromino(
    val color: Color,
    val cells: List<List<Pair<Int, Int>>>
) {
    I(Color(0xFF5EEAD4), listOf(
        listOf(0 to 1, 1 to 1, 2 to 1, 3 to 1),
        listOf(2 to 0, 2 to 1, 2 to 2, 2 to 3),
        listOf(0 to 2, 1 to 2, 2 to 2, 3 to 2),
        listOf(1 to 0, 1 to 1, 1 to 2, 1 to 3)
    )),
    O(Color(0xFFFACC15), listOf(
        listOf(1 to 0, 2 to 0, 1 to 1, 2 to 1)
    )),
    T(Color(0xFFC084FC), listOf(
        listOf(1 to 0, 0 to 1, 1 to 1, 2 to 1),
        listOf(1 to 0, 1 to 1, 2 to 1, 1 to 2),
        listOf(0 to 1, 1 to 1, 2 to 1, 1 to 2),
        listOf(1 to 0, 0 to 1, 1 to 1, 1 to 2)
    )),
    S(Color(0xFF4ADE80), listOf(
        listOf(1 to 0, 2 to 0, 0 to 1, 1 to 1),
        listOf(1 to 0, 1 to 1, 2 to 1, 2 to 2),
        listOf(1 to 1, 2 to 1, 0 to 2, 1 to 2),
        listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2)
    )),
    Z(Color(0xFFF87171), listOf(
        listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1),
        listOf(2 to 0, 1 to 1, 2 to 1, 1 to 2),
        listOf(0 to 1, 1 to 1, 1 to 2, 2 to 2),
        listOf(1 to 0, 0 to 1, 1 to 1, 0 to 2)
    )),
    J(Color(0xFF60A5FA), listOf(
        listOf(0 to 0, 0 to 1, 1 to 1, 2 to 1),
        listOf(1 to 0, 2 to 0, 1 to 1, 1 to 2),
        listOf(0 to 1, 1 to 1, 2 to 1, 2 to 2),
        listOf(1 to 0, 1 to 1, 0 to 2, 1 to 2)
    )),
    L(Color(0xFFFB923C), listOf(
        listOf(2 to 0, 0 to 1, 1 to 1, 2 to 1),
        listOf(1 to 0, 1 to 1, 1 to 2, 2 to 2),
        listOf(0 to 1, 1 to 1, 2 to 1, 0 to 2),
        listOf(0 to 0, 1 to 0, 1 to 1, 1 to 2)
    ));

    fun blocks(rot: Int): List<Pair<Int, Int>> = cells[((rot % cells.size) + cells.size) % cells.size]
}

internal data class BlocksState(
    val board: IntArray = IntArray(COLS * ROWS) { -1 },
    val piece: Tetromino = Tetromino.T,
    val nextPiece: Tetromino = Tetromino.I,
    val rot: Int = 0,
    val px: Int = 3,
    val py: Int = 0,
    val score: Int = 0,
    val lines: Int = 0,
    val phase: MiniPhase = MiniPhase.READY,
    val lastClearedRows: List<Int> = emptyList(),
    val lockSerial: Int = 0
) {
    companion object {
        const val COLS = 10
        const val ROWS = 18

        fun newGame(random: Random = Random): BlocksState {
            val entries = Tetromino.entries
            val first = entries[random.nextInt(entries.size)]
            val next = entries[random.nextInt(entries.size)]
            return BlocksState(piece = first, nextPiece = next, px = 3, py = 0)
        }
    }

    val tickInterval: Float get() = (0.72f - (lines / 5) * 0.045f).coerceAtLeast(0.28f)

    fun start(): BlocksState = if (phase == MiniPhase.READY) copy(phase = MiniPhase.PLAYING) else this

    fun fits(piece: Tetromino = this.piece, rot: Int = this.rot, x: Int = px, y: Int = py): Boolean =
        piece.blocks(rot).all { (dx, dy) ->
            val col = x + dx
            val row = y + dy
            col in 0 until COLS && row in 0 until ROWS && board[row * COLS + col] < 0
        }

    fun ghostY(): Int {
        var gy = py
        while (fits(x = px, y = gy + 1)) gy++
        return gy
    }

    fun move(dx: Int): BlocksState {
        if (phase != MiniPhase.PLAYING || dx == 0) return this
        val nx = px + dx
        return if (fits(x = nx)) copy(px = nx, lastClearedRows = emptyList()) else this
    }

    fun rotate(): BlocksState {
        if (phase != MiniPhase.PLAYING) return this
        val nextRot = (rot + 1) % piece.cells.size
        for (kick in listOf(0, -1, 1, -2, 2)) {
            if (fits(rot = nextRot, x = px + kick)) {
                return copy(rot = nextRot, px = px + kick, lastClearedRows = emptyList())
            }
        }
        return this
    }

    fun stepDown(softBonus: Boolean = false, random: Random = Random): BlocksState {
        if (phase != MiniPhase.PLAYING) return this
        if (fits(y = py + 1)) {
            return copy(py = py + 1, score = score + if (softBonus) 1 else 0, lastClearedRows = emptyList())
        }
        return lockAndSpawn(bonus = 0, random = random)
    }

    fun hardDrop(random: Random = Random): BlocksState {
        if (phase != MiniPhase.PLAYING) return this
        val gy = ghostY()
        val dropped = (gy - py).coerceAtLeast(0)
        return copy(py = gy).lockAndSpawn(bonus = dropped * 2, random = random)
    }

    private fun lockAndSpawn(bonus: Int, random: Random): BlocksState {
        val nextBoard = board.copyOf()
        piece.blocks(rot).forEach { (dx, dy) ->
            val col = px + dx
            val row = py + dy
            if (col in 0 until COLS && row in 0 until ROWS) {
                nextBoard[row * COLS + col] = piece.ordinal
            }
        }
        val cleared = ArrayList<Int>(4)
        for (r in 0 until ROWS) {
            val rowStart = r * COLS
            if ((0 until COLS).all { c -> nextBoard[rowStart + c] >= 0 }) {
                cleared.add(r)
            }
        }
        val collapsed = IntArray(COLS * ROWS) { -1 }
        var dstRow = ROWS - 1
        for (r in ROWS - 1 downTo 0) {
            if (r in cleared) continue
            for (c in 0 until COLS) {
                collapsed[dstRow * COLS + c] = nextBoard[r * COLS + c]
            }
            dstRow--
        }
        val linePoints = when (cleared.size) {
            1 -> 100
            2 -> 300
            3 -> 500
            4 -> 800
            else -> 0
        }
        val nextUpcoming = Tetromino.entries[random.nextInt(Tetromino.entries.size)]
        val spawned = nextPiece
        val canSpawn = spawned.blocks(0).all { (dx, dy) ->
            val col = 3 + dx
            val row = dy
            col in 0 until COLS && row in 0 until ROWS && collapsed[row * COLS + col] < 0
        }
        return copy(
            board = collapsed,
            piece = spawned,
            nextPiece = nextUpcoming,
            rot = 0,
            px = 3,
            py = 0,
            score = score + bonus + linePoints,
            lines = lines + cleared.size,
            phase = if (canSpawn) MiniPhase.PLAYING else MiniPhase.FINISHED,
            lastClearedRows = cleared,
            lockSerial = lockSerial + 1
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BlocksState) return false
        return board.contentEquals(other.board) && piece == other.piece && nextPiece == other.nextPiece &&
            rot == other.rot && px == other.px && py == other.py && score == other.score &&
            lines == other.lines && phase == other.phase && lastClearedRows == other.lastClearedRows &&
            lockSerial == other.lockSerial
    }

    override fun hashCode(): Int {
        var result = board.contentHashCode()
        result = 31 * result + piece.hashCode()
        result = 31 * result + nextPiece.hashCode()
        result = 31 * result + rot
        result = 31 * result + px
        result = 31 * result + py
        result = 31 * result + score
        result = 31 * result + lines
        result = 31 * result + phase.hashCode()
        result = 31 * result + lockSerial
        return result
    }
}

@Composable
private fun BlocksGame(
    best: Int,
    importing: Boolean,
    progress: ImportProgress?,
    onBest: (Int) -> Unit,
    onBack: () -> Unit
) {
    var state by remember { mutableStateOf(BlocksState.newGame()) }
    var newBest by remember { mutableStateOf(false) }
    val reducedMotion = !LocalUiEffects.current.animates(UiEffect.MINI_GAMES)
    val sounds = com.retrobit.app.ui.components.LocalUiSounds.current
    val effects = remember { MiniEffects() }
    val tickPhase = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    fun handleFeedback(before: BlocksState, next: BlocksState) {
        if (next.lastClearedRows.isNotEmpty()) {
            sounds.play(GameSound.Score)
            if (!reducedMotion) {
                next.lastClearedRows.forEach { r ->
                    effects.burst(0.45f, (r + 0.5f) / BlocksState.ROWS, GameId.BLOCKS.accent, count = 8)
                }
            }
        } else if (next.phase == MiniPhase.FINISHED && before.phase != MiniPhase.FINISHED) {
            sounds.play(GameSound.Collision)
        } else if (next.lockSerial > before.lockSerial) {
            sounds.play(GameSound.Move)
        }
    }

    GameFrames(state.phase == MiniPhase.PLAYING || (!reducedMotion && effects.active)) { dt ->
        if (reducedMotion) effects.clear() else effects.step(dt)
        if (state.phase == MiniPhase.PLAYING) {
            tickPhase.floatValue += dt
            val interval = state.tickInterval
            if (tickPhase.floatValue >= interval) {
                tickPhase.floatValue -= interval
                val before = state
                val next = before.stepDown()
                state = next
                handleFeedback(before, next)
            }
        }
    }
    LaunchedEffect(state.phase) {
        if (state.phase == MiniPhase.FINISHED) {
            newBest = state.score > best
            onBest(state.score)
        } else {
            newBest = false
        }
    }

    GameScaffold(
        game = GameId.BLOCKS,
        score = state.score,
        best = maxOf(best, state.score),
        gameOver = state.phase == MiniPhase.FINISHED,
        newBest = newBest,
        waitingForStart = state.phase == MiniPhase.READY,
        importing = importing,
        progress = progress,
        playConfirmHint = stringResource(R.string.arcade_action_rotate),
        markLabel = stringResource(R.string.arcade_action_drop),
        repeatDirections = true,
        onMark = {
            if (state.phase == MiniPhase.PLAYING) {
                val before = state
                val next = before.hardDrop()
                tickPhase.floatValue = 0f
                state = next
                handleFeedback(before, next)
            }
        },
        onConfirm = {
            when (state.phase) {
                MiniPhase.READY -> {
                    state = state.start()
                    tickPhase.floatValue = 0f
                    sounds.play(GameSound.Confirm)
                }
                MiniPhase.FINISHED -> {
                    state = BlocksState.newGame().start()
                    tickPhase.floatValue = 0f
                    effects.clear()
                    sounds.play(GameSound.Confirm)
                }
                MiniPhase.PLAYING -> {
                    val next = state.rotate()
                    if (next !== state) sounds.play(GameSound.Move)
                    state = next
                }
            }
        },
        onDirection = { key ->
            val before = state.start()
            val next = when (key) {
                Key.DirectionLeft -> before.move(-1)
                Key.DirectionRight -> before.move(1)
                Key.DirectionUp -> before.rotate()
                Key.DirectionDown -> before.stepDown(softBonus = true)
                else -> before
            }
            if (next !== state) {
                if (next.lockSerial == before.lockSerial) sounds.play(GameSound.Move)
                state = next
                handleFeedback(before, next)
            }
        },
        onBack = onBack,
        touch = TouchMode.Swipe
    ) { modifier ->
        Canvas(modifier) {
            drawRect(Color(0xFF10192D))
            val cell = min((size.width * 0.66f) / BlocksState.COLS, (size.height * 0.90f) / BlocksState.ROWS)
            val boardWidth = cell * BlocksState.COLS
            val boardHeight = cell * BlocksState.ROWS
            val left = (size.width - boardWidth) * 0.36f
            val top = (size.height - boardHeight) / 2f

            drawRect(Color(0xFF16223C), Offset(left - 2f, top - 2f), Size(boardWidth + 4f, boardHeight + 4f))
            for (r in 0 until BlocksState.ROWS) {
                for (c in 0 until BlocksState.COLS) {
                    val cx = left + c * cell
                    val cy = top + r * cell
                    drawRect(Color(0xFF1F2F52).copy(alpha = 0.45f), Offset(cx + 1f, cy + 1f), Size(cell - 2f, cell - 2f))
                    val value = state.board[r * BlocksState.COLS + c]
                    if (value >= 0) {
                        val color = Tetromino.entries[value].color
                        bevelBlock(color, cx + 1f, cy + 1f, cell - 2f, cell - 2f, cell * 0.14f)
                    }
                }
            }
            if (state.phase != MiniPhase.FINISHED) {
                val gy = state.ghostY()
                if (gy > state.py) {
                    state.piece.blocks(state.rot).forEach { (dx, dy) ->
                        val col = state.px + dx
                        val row = gy + dy
                        if (col in 0 until BlocksState.COLS && row in 0 until BlocksState.ROWS) {
                            drawRect(
                                state.piece.color.copy(alpha = 0.24f),
                                Offset(left + col * cell + 2f, top + row * cell + 2f),
                                Size(cell - 4f, cell - 4f)
                            )
                        }
                    }
                }
                state.piece.blocks(state.rot).forEach { (dx, dy) ->
                    val col = state.px + dx
                    val row = state.py + dy
                    if (col in 0 until BlocksState.COLS && row in 0 until BlocksState.ROWS) {
                        bevelBlock(
                            state.piece.color,
                            left + col * cell + 1f,
                            top + row * cell + 1f,
                            cell - 2f,
                            cell - 2f,
                            cell * 0.14f
                        )
                    }
                }
            }

            // Next-piece preview card to the right of the well.
            val previewX = left + boardWidth + size.width * 0.055f
            val previewCell = cell * 0.72f
            val boxSize = previewCell * 4.5f
            if (previewX + boxSize <= size.width) {
                bevelBlock(Color(0xFF192642), previewX, top, boxSize, boxSize, 4f)
                state.nextPiece.blocks(0).forEach { (dx, dy) ->
                    bevelBlock(
                        state.nextPiece.color,
                        previewX + previewCell * 0.25f + dx * previewCell,
                        top + previewCell * 0.6f + dy * previewCell,
                        previewCell - 2f,
                        previewCell - 2f,
                        previewCell * 0.14f
                    )
                }
                val pSize = (previewCell * 0.22f).coerceAtLeast(1.5f)
                pixelNumber(state.lines, previewX, top + boxSize + previewCell * 0.8f, pSize, GameId.BLOCKS.accent)
            }
            if (!reducedMotion) effects.draw(this, GameId.BLOCKS.accent, 0.014f)
        }
    }
}

/* ---------------------------------------------------------------------------------------------
 * Memory Match
 * ------------------------------------------------------------------------------------------- */

internal enum class MiniPhase { READY, PLAYING, FINISHED }

