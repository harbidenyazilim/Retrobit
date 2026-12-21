package com.retrobit.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrobit.app.R
import com.retrobit.app.ui.theme.TechFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashBgTop = Color(0xFF060812)
private val SplashBgBottom = Color(0xFF0D1124)
private val SplashCyan = Color(0xFF4FC3F7)
private val SplashViolet = Color(0xFF9B7BFF)
private val SplashGold = Color(0xFFFFD166)
private val SplashRose = Color(0xFFFF5E7E)
private val SplashOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * Branded cold-start splash animation using Retrobit's emblem and slogan ("Every Era. One Universe.").
 * Adapts duration on reduced-motion/constrained TV hardware and dismisses immediately on any input.
 */
@Composable
fun RetrobitSplashOverlay(onFinished: () -> Unit, waitingForLibrary: Boolean = false) {
    val reducedMotion = LocalReducedMotion.current
    val constrained = LocalConstrained.current
    val isTv = LocalIsTv.current
    val focusRequester = remember { FocusRequester() }

    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(if (reducedMotion) 1f else 0.78f) }
    val glowAlpha = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkShift = remember { Animatable(if (reducedMotion) 0f else 18f) }
    val dividerWidth = remember { Animatable(0f) }
    val sloganAlpha = remember { Animatable(0f) }
    val sweepProgress = remember { Animatable(-0.35f) }
    val exitAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        if (waitingForLibrary) {
            logoAlpha.snapTo(1f)
            logoScale.snapTo(1f)
            wordmarkAlpha.snapTo(1f)
            wordmarkShift.snapTo(0f)
            sloganAlpha.snapTo(1f)
            dividerWidth.snapTo(1f)
            return@LaunchedEffect
        }
        if (reducedMotion) {
            launch { logoAlpha.animateTo(1f, tween(220)) }
            launch { glowAlpha.animateTo(0.85f, tween(260)) }
            launch { wordmarkAlpha.animateTo(1f, tween(260)) }
            launch { dividerWidth.animateTo(1f, tween(260)) }
            launch { sloganAlpha.animateTo(1f, tween(300)) }
            delay(850)
            exitAlpha.animateTo(0f, tween(220))
            onFinished()
            return@LaunchedEffect
        }

        launch {
            logoAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(1f, tween(520, easing = SplashOut))
        }
        launch {
            glowAlpha.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
        }
        delay(170)
        launch {
            wordmarkAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
        launch {
            wordmarkShift.animateTo(0f, tween(420, easing = SplashOut))
        }
        delay(140)
        launch {
            dividerWidth.animateTo(1f, tween(420, easing = SplashOut))
        }
        if (!constrained) launch {
            sweepProgress.animateTo(1.35f, tween(680, easing = LinearEasing))
        }
        delay(150)
        sloganAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        delay(560)
        exitAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        onFinished()
    }

    val logoSize = if (isTv) 126.dp else 108.dp
    val titleSize = if (isTv) 36.sp else 30.sp
    val sloganSize = if (isTv) 13.5.sp else 11.5.sp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(Brush.verticalGradient(listOf(SplashBgTop, SplashBgBottom)))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    onFinished()
                    true
                } else false
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.45f)
            val maxDim = maxOf(size.width, size.height)
            if (glowAlpha.value > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            SplashViolet.copy(alpha = 0.28f * glowAlpha.value),
                            SplashCyan.copy(alpha = 0.10f * glowAlpha.value),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxDim * 0.44f
                    ),
                    radius = maxDim * 0.44f,
                    center = center
                )
            }
            if (!constrained && sweepProgress.value in -0.2f..1.2f) {
                val x = size.width * sweepProgress.value
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            SplashCyan.copy(alpha = 0.16f),
                            SplashGold.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        start = Offset(x - 140f, 0f),
                        end = Offset(x + 140f, size.height)
                    ),
                    start = Offset(x - 100f, 0f),
                    end = Offset(x + 100f, size.height),
                    strokeWidth = 120f
                )
            }
            if (!constrained) {
                var y = 0f
                val step = 6f
                while (y < size.height) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.018f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += step
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(logoSize + 44.dp)
                        .graphicsLayer { alpha = glowAlpha.value }
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    SplashCyan.copy(alpha = 0.28f),
                                    SplashViolet.copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "Retrobit",
                    modifier = Modifier
                        .size(logoSize)
                        .graphicsLayer {
                            alpha = logoAlpha.value
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                        }
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "RETROBIT",
                fontFamily = TechFont,
                fontWeight = FontWeight.Black,
                fontSize = titleSize,
                letterSpacing = if (isTv) 8.sp else 6.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value
                    translationY = wordmarkShift.value
                }
            )

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .width(if (isTv) 220.dp else 180.dp)
                    .height(2.5.dp)
                    .graphicsLayer {
                        scaleX = dividerWidth.value.coerceAtLeast(0.01f)
                        alpha = dividerWidth.value
                    }
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, SplashCyan, SplashGold, SplashRose, Color.Transparent)
                        )
                    )
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "EVERY ERA. ONE UNIVERSE.",
                fontFamily = TechFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = sloganSize,
                letterSpacing = if (isTv) 3.8.sp else 2.8.sp,
                color = SplashGold.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = sloganAlpha.value }
            )
        }
    }
}
