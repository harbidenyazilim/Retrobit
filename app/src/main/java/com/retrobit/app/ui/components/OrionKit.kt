/*
 * Orion-inspired expressive Material 3 primitives harmonized for Retrobit.
 * Portions derived from Orion Store (https://github.com/RookieEnough/Orion-Store),
 * Copyright (C) The Orion Store Authors, licensed under GPL-3.0-only.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.retrobit.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.retrobit.app.data.UiEffect
import com.retrobit.app.ui.theme.isLightSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot

val OrionCookie6: Shape = RoundedCornerShape(12.dp)
val OrionCookie9: Shape = CircleShape
val OrionCookie12: Shape = CircleShape
val OrionPill: Shape = CircleShape

/** Orion segmented row corners: 20dp outer ends, 4dp inner joints; selected rows round smoothly. */
fun orionSegmentedShape(index: Int, count: Int, selected: Boolean = false): Shape {
    val top = if (index == 0 || selected) 20.dp else 6.dp
    val bottom = if (index == count - 1 || selected) 20.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/**
 * Converts any saturated console/brand accent into a calm, legible Material 3 tonal
 * (container, foreground) pair that adapts automatically to light, dusk, dark, and OLED schemes.
 */
@Composable
fun orionTonalPair(accent: Color): Pair<Color, Color> {
    val light = MaterialTheme.colorScheme.isLightSurface
    return remember(accent, light) {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(accent.toArgb(), hsl)
        val container = Color.hsl(
            hsl[0],
            (hsl[1] * 0.68f).coerceAtMost(0.72f),
            if (light) 0.89f else 0.24f
        )
        val foreground = Color.hsl(
            hsl[0],
            hsl[1].coerceAtMost(0.80f),
            if (light) 0.28f else 0.86f
        )
        container to foreground
    }
}

/** Expressive scalloped badge that rotates a gentle quarter-turn with spring motion whenever [step] changes. */
@Composable
fun OrionMorphBadge(
    step: Int,
    size: Dp,
    containerColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = OrionCookie9,
    content: @Composable BoxScope.() -> Unit
) {
    val calm = LocalReducedMotion.current
    val rotation by animateFloatAsState(
        targetValue = (step % 8) * 45f,
        animationSpec = if (calm) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "orionBadgeSpin"
    )
    val animatedColor by animateColorAsState(
        targetValue = containerColor,
        animationSpec = if (calm) snap() else tween(260, easing = FastOutSlowInEasing),
        label = "orionBadgeColor"
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = rotation }
                .background(animatedColor, shape)
        )
        content()
    }
}

/** 40dp scalloped tonal icon emblem in Orion's Material 3 style. */
@Composable
fun OrionTonalIcon(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    shape: Shape = OrionCookie6
) {
    val (bg, fg) = orionTonalPair(accent)
    Box(
        modifier
            .size(size)
            .background(bg, shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(size * 0.52f), tint = fg)
    }
}

/** Orion's signature squash-on-press (0.94x) + subtle focus lift (1.04x) spring feel. */
@Composable
fun Modifier.orionSpringPress(
    interactionSource: InteractionSource,
    allowFocusLift: Boolean = false
): Modifier {
    val animate = LocalUiEffects.current.animates(UiEffect.FOCUS) && !LocalReducedMotion.current
    if (!animate) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val target = when {
        pressed -> 0.94f
        allowFocusLift && focused -> 1.04f
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "orionSpringPress"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Orion's calm staggered entrance: 45ms per item, capped at index 8 (<=360ms total),
 * runs once per item and skips immediately when reduced motion is enabled.
 */
@Composable
fun Modifier.orionReveal(index: Int = 0): Modifier {
    if (index > 8 || LocalReducedMotion.current || !LocalUiEffects.current.animates(UiEffect.NAVIGATION)) {
        return this
    }
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceIn(0, 8) * 45L)
        progress.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        )
        done = true
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 18.dp.toPx()
    }
}

/**
 * Orion's elongated-pill carousel indicator: the active position stretches smoothly into a pill
 * while neighbours rest as calm tonal dots.
 */
@Composable
fun OrionCarouselDots(
    count: Int,
    selectedIndex: Int,
    activeColor: Color,
    modifier: Modifier = Modifier,
    inactiveColor: Color = retroOnSurface(0.28f)
) {
    if (count <= 1) return
    val calm = LocalReducedMotion.current || !LocalUiEffects.current.animates(UiEffect.CAROUSEL)
    if (calm) {
        // A snap transition still starts two animation jobs for every changed dot.
        // The total width is constant, so paint the entire indicator in one pass.
        Canvas(modifier.size(24.dp + 13.dp * (count - 1), 7.dp)) {
            val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
            val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
            var offset = 0f
            repeat(count) { i ->
                val active = i == selectedIndex
                val width = if (active) 24.dp.toPx() else 7.dp.toPx()
                drawRoundRect(
                    if (active) activeColor else inactiveColor,
                    Offset(if (rtl) size.width - offset - width else offset, 0f),
                    Size(width, size.height), radius
                )
                offset += width + 6.dp.toPx()
            }
        }
        return
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { i ->
            val active = i == selectedIndex
            val width by animateDpAsState(
                targetValue = if (active) 24.dp else 7.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "dotW"
            )
            val color by animateColorAsState(
                targetValue = if (active) activeColor else inactiveColor,
                animationSpec = tween(200),
                label = "dotColor"
            )
            Box(
                Modifier
                    .width(width)
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/** Floating Orion-style rounded tonal snackbar card with scalloped accent emblem. */
@Composable
fun OrionSnackbarCard(
    data: SnackbarData,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerHigh,
        contentColor = cs.onSurface,
        shadowElevation = 8.dp,
        tonalElevation = 4.dp
    ) {
        Row(
            Modifier
                .border(1.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(cs.primaryContainer, OrionCookie6),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = cs.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            data.visuals.actionLabel?.let { label ->
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = { data.performAction() },
                    shape = OrionPill
                ) {
                    Text(
                        label,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private suspend fun captureWindowBitmap(view: View): ImageBitmap? {
    val w = view.width
    val h = view.height
    if (w <= 0 || h <= 0) return null
    val bmp = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val loc = IntArray(2).also(view::getLocationInWindow)
            val rect = Rect(loc[0], loc[1], loc[0] + w, loc[1] + h)
            val ok = suspendCancellableCoroutine<Boolean> { cont ->
                val handler = Handler(Looper.getMainLooper())
                runCatching {
                    PixelCopy.request(window, rect, bmp, { result ->
                        if (cont.isActive) cont.resumeWith(Result.success(result == PixelCopy.SUCCESS))
                    }, handler)
                }.onFailure {
                    if (cont.isActive) cont.resumeWith(Result.success(false))
                }
            }
            if (ok) return bmp.asImageBitmap()
            bmp.recycle()
            return null
        }
    }
    return runCatching {
        view.draw(android.graphics.Canvas(bmp))
        bmp.asImageBitmap()
    }.getOrElse {
        bmp.recycle()
        null
    }
}

/**
 * Circular reveal controller for theme and palette switches: captures a single frame on demand
 * via PixelCopy so regular scrolling frames never pay for an offscreen GPU layer.
 */
class ThemeRevealController(
    private val view: View,
    private val scope: CoroutineScope,
    private val instant: Boolean
) {
    internal var snapshot by mutableStateOf<ImageBitmap?>(null)
    internal var origin by mutableStateOf(Offset.Zero)
    internal val progress = Animatable(0f)

    fun run(at: Offset, change: () -> Unit) {
        if (instant || snapshot != null || view.width <= 0 || view.height <= 0) {
            change()
            return
        }
        scope.launch {
            snapshot = runCatching { withTimeoutOrNull(140) { captureWindowBitmap(view) } }.getOrNull()
            origin = if (at == Offset.Zero) Offset(view.width / 2f, view.height / 2f) else at
            change()
            progress.snapTo(0f)
            if (snapshot != null) {
                progress.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            }
            snapshot = null
        }
    }
}

val LocalThemeReveal = staticCompositionLocalOf<ThemeRevealController?> { null }

/** Hosts Orion's expanding circular theme transition over the root app tree. */
@Composable
fun ThemeRevealHost(content: @Composable () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val instant = LocalReducedMotion.current || !LocalUiEffects.current.animates(UiEffect.NAVIGATION)
    val controller = remember(view, instant) { ThemeRevealController(view, scope, instant) }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalThemeReveal provides controller, content = content)
        controller.snapshot?.let { img ->
            Canvas(Modifier.fillMaxSize()) {
                val maxR = hypot(size.width, size.height) * 1.05f
                val r = controller.progress.value * maxR
                val hole = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(controller.origin, r))
                }
                clipPath(hole, ClipOp.Difference) {
                    drawImage(img)
                }
            }
        }
    }
}

/** Records this element's root center coordinate for Orion circular theme reveals. */
fun Modifier.trackCenter(into: MutableState<Offset>): Modifier = onGloballyPositioned { coords ->
    into.value = coords.boundsInRoot().center
}
