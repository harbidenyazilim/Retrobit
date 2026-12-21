package com.retrobit.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.retrobit.app.data.ArcadeWalletState
import com.retrobit.app.data.SettingsData
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val SparkGold = Color(0xFFFFD365)
private val CoinRim = Color(0xFFFFA42B)
private val CoinShine = Color(0xFFFFF2AF)
private const val TAU = 6.2831855f

@Composable
internal fun rememberShopClock(enabled: Boolean): State<Float>? {
    if (!enabled) return null
    val transition = rememberInfiniteTransition(label = "arcadeShop")
    return transition.animateFloat(0f, 1f, infiniteRepeatable(tween(6_400, easing = LinearEasing)), label = "shopClock")
}

// Frame state is read during drawing or layer updates so the storefront layout can stay idle.
internal fun Modifier.metallicShimmer(clock: State<Float>?, highlight: Color): Modifier {
    if (clock == null) return this
    return drawWithCache {
        val width = size.width * 0.65f
        val band = Size(width, size.height)
        val brush = Brush.linearGradient(
            0f to Color.Transparent,
            0.45f to highlight.copy(alpha = 0.08f),
            0.53f to highlight.copy(alpha = 0.25f),
            0.61f to highlight.copy(alpha = 0.07f),
            1f to Color.Transparent,
            start = Offset(width * 0.22f, 0f),
            end = Offset(width * 0.82f, size.height * 0.27f)
        )
        onDrawWithContent {
            drawContent()
            val t = clock.value
            if (t < 0.38f) {
                val x = -width + (size.width + width) * (t / 0.38f)
                val fade = (minOf(t, 0.38f - t) / 0.045f).coerceIn(0f, 1f)
                translate(left = x) { drawRect(brush, size = band, alpha = fade) }
            }
        }
    }
}

internal fun Modifier.shopBadgePulse(clock: State<Float>?): Modifier {
    if (clock == null) return this
    return drawWithContent {
        val pulse = (1f + cos(clock.value * TAU * 2)) / 2
        drawRect(Color.White, alpha = pulse * 0.28f)
        drawContent()
    }
}

internal fun Modifier.shopArtGlow(accent: Color): Modifier = drawWithCache {
    val glow = Brush.radialGradient(
        0f to accent.copy(alpha = 0.34f),
        1f to Color.Transparent,
        center = Offset(size.width / 2f, size.height / 2f),
        radius = (size.minDimension * 0.64f).coerceAtLeast(1f)
    )
    onDrawBehind { drawRect(glow) }
}

private data class Star(val x: Float, val y: Float, val phase: Float, val size: Float)

@Composable
internal fun ShopStarlight(modifier: Modifier, clock: State<Float>?) {
    val stars = remember(clock == null) {
        val random = Random(172)
        List(if (clock == null) 7 else 23) {
            Star(random.nextFloat(), random.nextFloat(), random.nextFloat() * TAU, 1.2f + random.nextFloat() * 2.8f)
        }
    }
    Canvas(modifier) {
        val t = (clock?.value ?: 0f) * TAU
        for (star in stars) {
            val phase = t + star.phase
            val center = Offset(
                size.width * (0.04f + star.x * 0.92f) + sin(phase) * 9.dp.toPx(),
                size.height * (0.08f + star.y * 0.84f) + cos(phase) * 12.dp.toPx()
            )
            val radius = star.size.dp.toPx()
            val alpha = 0.28f + 0.62f * ((sin(phase * 2) + 1f) / 2f)
            drawCircle(SparkGold, radius * 2.8f, center, alpha = alpha * 0.12f)
            drawCircle(CoinShine, radius * 0.52f, center, alpha = alpha)
            if (star.size > 2.8f) {
                val horizontal = Offset(radius, 0f)
                val vertical = Offset(0f, radius * 1.4f)
                drawLine(SparkGold, center - horizontal, center + horizontal, strokeWidth = 1.dp.toPx(), alpha = alpha)
                drawLine(SparkGold, center - vertical, center + vertical, strokeWidth = 1.dp.toPx(), alpha = alpha)
            }
        }
    }
}

@Composable
internal fun rememberWalletNudge(tokens: Int, loaded: Boolean, animate: Boolean): State<Float> {
    val scale = remember { Animatable(1f) }
    val lastBalance = remember { WalletBalance() }
    LaunchedEffect(tokens, loaded, animate) {
        val previous = lastBalance.tokens
        lastBalance.tokens = tokens.takeIf { loaded }
        if (animate && previous != null && tokens > previous) {
            scale.snapTo(1.11f)
            scale.animateTo(1f, animationSpec = spring(dampingRatio = 0.55f))
        } else {
            scale.snapTo(1f)
        }
    }
    return scale.asState()
}

private class WalletBalance(var tokens: Int? = null)

private data class CelebrationSnapshot(
    val loaded: Boolean,
    val tokens: Int,
    val passActive: Boolean,
    val permanentSupporter: Boolean,
    val supporterPurchased: Boolean
) {
    fun gainedSince(previous: CelebrationSnapshot): Boolean = loaded && previous.loaded &&
        (tokens > previous.tokens || passActive && !previous.passActive ||
            permanentSupporter && !previous.permanentSupporter || supporterPurchased && !previous.supporterPurchased)
}

private data class BurstParticle(
    val velocity: Offset,
    val size: Float,
    val spin: Float,
    val color: Color,
    val coin: Boolean
)

@Composable
internal fun ShopCelebration(
    wallet: State<ArcadeWalletState>,
    settings: State<SettingsData>,
    settingsLoaded: State<Boolean>,
    constrained: Boolean,
    reduceMotion: Boolean
) {
    val progress = remember { Animatable(1f) }
    val particles = remember(constrained, reduceMotion) {
        val random = Random(952)
        val colors = listOf(SparkGold, Color(0xFFFF739E), Color(0xFF63E9FF), Color(0xFF69EEAA), CoinShine)
        List(if (reduceMotion) 12 else if (constrained) 24 else 56) { i ->
            val angle = random.nextFloat() * TAU
            val speed = 0.24f + random.nextFloat() * 0.47f
            BurstParticle(
                velocity = Offset(cos(angle) * speed, sin(angle) * speed * 0.77f - 0.28f),
                size = 3f + random.nextFloat() * 4f,
                spin = random.nextFloat() * TAU,
                color = colors[i % colors.size],
                coin = i % 3 == 0
            )
        }
    }
    LaunchedEffect(wallet, settings, settingsLoaded, constrained, reduceMotion) {
        var previous: CelebrationSnapshot? = null
        snapshotFlow {
            val currentWallet = wallet.value
            val currentSettings = settings.value
            CelebrationSnapshot(
                currentWallet.loaded && settingsLoaded.value,
                currentWallet.tokens,
                currentWallet.hasUnlimitedPass,
                currentSettings.supporterUnlocked && !currentSettings.supporterViaCloudPass,
                currentSettings.supporterPackPurchased
            )
        }.filter { current ->
            val gained = previous?.let(current::gainedSince) == true
            previous = current
            gained
        }.collectLatest {
            // The lifetime unlock and its wallet credit arrive through separate flows.
            delay(110)
            progress.snapTo(0f)
            val duration = if (reduceMotion) 480 else if (constrained) 820 else 1_180
            progress.animateTo(1f, tween(duration, easing = LinearEasing))
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val distance = if (reduceMotion) 0.46f else t
        val unit = size.minDimension
        val origin = Offset(size.width / 2f, size.height * 0.32f)
        val gravity = distance * distance * unit * 0.75f
        val alpha = ((1f - t) * 1.7f).coerceIn(0f, 1f)
        for (particle in particles) {
            val center = origin + particle.velocity * (distance * unit) + Offset(0f, gravity)
            val radius = particle.size.dp.toPx()
            val flip = (0.28f + 0.72f * kotlin.math.abs(cos(particle.spin + distance * 14f)))
            val width = radius * flip
            val bounds = Size(width * 2, radius * 2)
            if (particle.coin) {
                drawOval(CoinRim, center - Offset(width, radius), bounds, alpha)
                drawOval(SparkGold, center - Offset(width, radius) * 0.72f, bounds * 0.72f, alpha)
                drawCircle(CoinShine, width * 0.27f, center, alpha)
            } else {
                drawRect(particle.color, center - Offset(width, radius), Size(bounds.width, radius), alpha)
            }
        }
    }
}
