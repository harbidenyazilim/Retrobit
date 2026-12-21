package com.retrobit.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How far the box art rises over the screenshot's lower edge; the two stay visually attached. */
private val CoverOverlap = 42.dp

/** Use the retail shape for the slot and fit regional artwork inside it without cropping. */
fun coverAspectRatio(console: ConsoleInfo?): Float = when (console?.id) {
    "snes", "n64" -> 1.4f
    "nes", "genesis", "psp", "neogeo" -> 0.72f
    "gb", "gba", "pce", "ps1", "saturn", "segacd" -> 1f
    else -> if (console?.glyph == "disc") 1f else 0.74f
}

@Composable
internal fun CoverImage(
    url: String,
    title: String,
    modifier: Modifier,
    crossfade: Boolean,
    onUnavailable: (String) -> Unit = {},
    onState: (AsyncImagePainter.State) -> Unit
) {
    val context = LocalContext.current
    val source = url.trim()
    val request = remember(context, source, crossfade) {
        ImageRequest.Builder(context)
            .data(source)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCacheKey(source)
            .diskCacheKey(source)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .crossfade(if (crossfade) 100 else 0)
            .build()
    }
    var attempt by remember(request) { mutableIntStateOf(0) }
    var retry by remember(request) { mutableStateOf(false) }
    LaunchedEffect(request, retry) {
        if (retry && attempt == 0) {
            delay(500)
            retry = false
            attempt++
        }
    }
    // Keep retries local to this visible slot. Leaving composition cancels both work and retry.
    key(request, attempt) {
        AsyncImage(
            model = request,
            contentDescription = title,
            modifier = modifier,
            contentScale = ContentScale.Fit,
            onState = { state ->
                onState(state)
                if (state is AsyncImagePainter.State.Error) {
                    val error = state.result.throwable
                    val status = (error as? coil.network.HttpException)?.response?.code
                    if (status == 404 || status == 410) onUnavailable(source)
                    else if (error !is CancellationException && attempt == 0) retry = true
                }
            }
        )
    }
}

/**
 * Screenshot with the box art rising over its lower edge. A start-aligned cover follows the
 * picture's real left edge, and [beside] fills the strip to the right of that cover.
 */
@Composable
fun PreviewWithCover(
    snapUrl: Any?,
    console: ConsoleInfo?,
    scanlines: Boolean,
    coverUrl: String?,
    title: String,
    gameId: String,
    framed: Boolean,
    coverHeight: Dp,
    modifier: Modifier = Modifier,
    maxBlockHeight: Dp = Dp.Infinity,
    coverAtStart: Boolean = false,
    shareCover: Boolean = true,
    overlayCoverBottomLeft: Boolean = false,
    onCoverUnavailable: (String) -> Unit = {},
    beside: (@Composable () -> Unit)? = null
) {
    if (overlayCoverBottomLeft && beside == null) {
        BoxWithConstraints(modifier) {
            val ratio = coverAspectRatio(console)
            val isLandscapeBox = ratio > 1.15f
            val cap = listOf(maxHeight, maxBlockHeight).filter { it.value.isFinite() }.minOrNull() ?: Dp.Infinity
            val maxCoverWCap = if (maxWidth >= 500.dp) 240.dp else 156.dp
            val maxCoverW = (maxWidth * if (isLandscapeBox) 0.36f else 0.30f).coerceAtMost(maxCoverWCap)
            val rawSnapH = (maxWidth * 9f / 16f).coerceAtMost(cap)
            val maxCoverH = minOf(coverHeight, rawSnapH * if (isLandscapeBox) 0.48f else 0.58f).coerceAtLeast(48.dp)
            val coverH = minOf(maxCoverH, maxCoverW / ratio).coerceAtLeast(46.dp)
            val coverW = coverH * ratio
            val hangStart = (coverW * 0.22f).coerceIn(10.dp, 20.dp)
            val hangBottom = (coverH * 0.28f).coerceIn(10.dp, 22.dp)
            val snapW = (maxWidth - hangStart).coerceAtLeast(120.dp)
            val block = (snapW * 9f / 16f + hangBottom).coerceAtMost(cap)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(block)
                    .align(Alignment.TopCenter)
            ) {
                DetailCover(
                    url = coverUrl,
                    onUnavailable = onCoverUnavailable,
                    title = title,
                    console = console,
                    framed = framed,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .then(if (shareCover) Modifier.sharedCover(gameId) else Modifier)
                        .size(coverW, coverH)
                )
                CrtSnap(
                    snapUrl = snapUrl,
                    console = console,
                    scanlines = scanlines,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = hangStart, bottom = hangBottom)
                )
            }
        }
        return
    }
    BoxWithConstraints(modifier) {
        // The screenshot defines the block height so a column can top-align it. Short screens
        // shrink screenshot and cover together so the cover never outgrows the screenshot.
        val cap = listOf(maxHeight, maxBlockHeight).filter { it.value.isFinite() }.minOrNull() ?: Dp.Infinity
        val natural = maxWidth * 9f / 16f + coverHeight - if (beside == null) CoverOverlap else 0.dp
        val block = natural.coerceAtMost(cap)
        val scale = block / natural
        val cover = if (beside == null) coverHeight * scale else coverHeight.coerceAtMost(block * 0.65f)
        val overlap = if (beside == null) CoverOverlap * scale else 0.dp
        val coverWidth = cover * coverAspectRatio(console)
        val coverStart = if (coverAtStart) {
            4.dp
        } else {
            (maxWidth - coverWidth) / 2
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(block)
                .align(Alignment.TopCenter)
        ) {
            DetailCover(
                url = coverUrl,
                onUnavailable = onCoverUnavailable,
                title = title,
                console = console,
                framed = framed,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = coverStart.coerceAtLeast(0.dp))
                    .then(if (shareCover) Modifier.sharedCover(gameId) else Modifier)
                    .height(cover)
                    .aspectRatio(coverAspectRatio(console))
            )
            CrtSnap(
                snapUrl = snapUrl,
                console = console,
                scanlines = scanlines,
                modifier = Modifier.fillMaxSize().padding(bottom = cover - overlap)
            )
            if (beside != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = (coverStart + coverWidth + 14.dp).coerceAtLeast(0.dp))
                        .height(cover - overlap)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart
                ) { beside() }
            }
        }
    }
}

@Composable
private fun DetailCover(
    url: String?,
    title: String,
    console: ConsoleInfo?,
    framed: Boolean,
    onUnavailable: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = consoleColor(console)
    val shape = RoundedCornerShape(7.dp)
    // Compose the cover's Coil request before the larger snapshot, but draw it above the snapshot.
    Box(
        modifier
            .zIndex(1f)
            .clip(shape)
            .background(Color(0xFF0E1016))
            .padding(1.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.72f), Color(0xFF1F222C), accent.copy(alpha = 0.42f))
                    )
                )
                .padding(1.5.dp)
        ) {
            GameCover(
                url = url?.trim(),
                title = title,
                console = console,
                modifier = Modifier.fillMaxSize(),
                corner = 5.dp,
                onUnavailable = onUnavailable,
                framed = framed
            )
        }
    }
}

private val PerformanceConsoles = setOf("n64", "ps1", "psp")

@Composable
fun PerformanceNote(consoleId: String, modifier: Modifier = Modifier.padding(top = 10.dp)) {
    if (consoleId !in PerformanceConsoles) return
    Row(modifier, verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Info, null, tint = HintBlue, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            stringResource(R.string.performance_note),
            style = MaterialTheme.typography.labelSmall,
            color = retroOnSurface(0.75f)
        )
    }
}

private val FlagRed = Color(0xFFE30A17)

/** Turkish flag drawn from its construction ratios, so no bitmap or emoji font is needed. */
@Composable
fun TurkishFlag(height: Dp, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.turkish_release)
    Canvas(
        modifier
            .semantics { contentDescription = label }
            .height(height)
            .aspectRatio(1.5f)
            .clip(RoundedCornerShape(2.dp))
    ) {
        val g = size.height
        drawRect(FlagRed)
        drawCircle(Color.White, radius = g * 0.25f, center = Offset(g * 0.5f, g * 0.5f))
        drawCircle(FlagRed, radius = g * 0.2f, center = Offset(g * 0.5625f, g * 0.5f))
        val star = Path()
        val cx = g * 0.9f
        val cy = g * 0.5f
        val outer = g * 0.125f
        val inner = outer * 0.382f
        for (i in 0 until 10) {
            val angle = PI + i * PI / 5
            val r = if (i % 2 == 0) outer else inner
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, Color.White)
    }
}
