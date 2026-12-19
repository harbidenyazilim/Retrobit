package com.retrobit.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrobit.app.ui.theme.AudiowideFont
import com.retrobit.app.ui.theme.BungeeFont
import com.retrobit.app.ui.theme.LilitaFont
import com.retrobit.app.ui.theme.MichromaFont
import com.retrobit.app.ui.theme.PixelFont
import com.retrobit.app.ui.theme.RussoFont
import com.retrobit.app.ui.theme.TechFont

/*
 * Original, type-driven system marks. Each one borrows only the era's general feel (pixel type,
 * 3D extrusion, chrome, LCD, neon) from OFL fonts and simple shapes; no manufacturer logo,
 * emblem or trade dress is redrawn.
 */

@Composable
internal fun RetroConsoleMark(
    id: String?,
    fallback: String,
    accent: Color,
    size: TextUnit,
    showStrip: Boolean,
    alignEnd: Boolean,
    modifier: Modifier
) {
    val em = with(LocalDensity.current) { size.toDp() }
    // Only the large hero mark animates; the animation switch alone decides.
    val live = size.value >= 40f && idleMotionAllowed()
    Column(
        modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(em * 0.16f)
    ) {
        when (id) {
            "nes" -> NesMark(size, em, showStrip)
            "snes" -> SnesMark(size, em, showStrip)
            "n64" -> N64Mark(size, em, showStrip)
            "gb" -> GameBoyMark(size, em, showStrip)
            "gba" -> AdvanceMark(size, em, showStrip)
            "genesis" -> MegaMark(size, em, showStrip)
            "ps1" -> DiscMark(size, em, showStrip, live)
            "psp" -> PortableMark(size, em, showStrip)
            "neogeo" -> NeoGeoMark(size, em, showStrip)
            else -> Line(
                fallback,
                base(TechFont, size, 0.04f, FontWeight.Black).copy(
                    brush = Brush.verticalGradient(
                        0f to Color.White, 0.5f to Color(0xFFE5E7EB), 0.52f to accent, 1f to accent
                    ),
                    shadow = Shadow(accent.copy(alpha = 0.7f), Offset.Zero, 26f)
                )
            )
        }
    }
}

private fun base(
    font: FontFamily,
    size: TextUnit,
    spacing: Float = 0f,
    weight: FontWeight? = null,
    skew: Float = 0f,
    color: Color = Color.White
) = TextStyle(
    fontFamily = font,
    fontWeight = weight,
    fontSize = size,
    lineHeight = size * 1.12f,
    letterSpacing = size * spacing,
    color = color,
    textGeometricTransform = if (skew != 0f) TextGeometricTransform(skewX = skew) else null
)

@Composable
private fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier) =
    Text(text, style = style, maxLines = 1, softWrap = false, modifier = modifier)

/** Hard-offset copies drawn behind the face: drop shadows and stepped 3D extrusions. */
@Composable
private fun Layered(text: String, face: TextStyle, layers: List<Triple<Dp, Dp, Color>>) {
    Box {
        layers.forEach { (x, y, c) ->
            Line(text, face.copy(color = c, shadow = null), Modifier.offset(x, y))
        }
        Line(text, face)
    }
}

private fun tagSize(size: TextUnit) = (size.value * 0.17f).coerceAtLeast(7f).sp

@Composable
private fun Tag(
    text: String,
    size: TextUnit,
    bg: Color,
    fg: Color,
    font: FontFamily = PixelFont,
    shape: Shape = RectangleShape,
    outline: Color? = null
) {
    val fontSize = tagSize(size)
    val lineHeight = fontSize * 1.4f
    val em = with(LocalDensity.current) { size.toDp() }
    val horizontalPadding = if (shape === Parallelogram) {
        (with(LocalDensity.current) { lineHeight.toDp() } + em * 0.14f) * 0.6f + 1.dp
    } else em * 0.16f
    Box(
        Modifier
            .clip(shape)
            .background(bg)
            .then(if (outline != null) Modifier.border(1.dp, outline, shape) else Modifier)
            .padding(horizontal = horizontalPadding, vertical = em * 0.07f)
    ) {
        Text(
            text,
            fontFamily = font,
            fontSize = fontSize,
            lineHeight = lineHeight,
            letterSpacing = fontSize * 0.08f,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun loop(live: Boolean, millis: Int, label: String): State<Float> =
    if (live) {
        rememberInfiniteTransition(label).animateFloat(
            0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing)), label
        )
    } else {
        remember { mutableFloatStateOf(0.125f) }
    }

private val Parallelogram = GenericShape { s, _ ->
    val lean = s.height * 0.6f
    moveTo(lean, 0f)
    lineTo(s.width, 0f)
    lineTo(s.width - lean, s.height)
    lineTo(0f, s.height)
    close()
}

// 8-bit: chunky pixel type, hard black drop and the grey stripe band of a late-80s front panel.
@Composable
private fun NesMark(size: TextUnit, em: Dp, strip: Boolean) {
    Layered(
        "NES",
        base(PixelFont, size * 0.7f, 0.04f, color = Color(0xFFE4572E)),
        listOf(
            Triple(em * 0.09f, em * 0.09f, Color.Black),
            Triple(em * 0.045f, em * 0.045f, Color(0xFF7A1E0E))
        )
    )
    if (strip) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag("8-BIT", size, Color(0xFF1F1F1F), Color(0xFFD4D4D4))
            Spacer(Modifier.width(em * 0.2f))
            Column(verticalArrangement = Arrangement.spacedBy(em * 0.05f)) {
                repeat(3) {
                    Box(Modifier.width(em * 1.6f).height(em * 0.05f).background(Color(0xFFBDBDBD).copy(alpha = 0.85f - it * 0.2f)))
                }
            }
        }
    }
}

// 16-bit: rounded, friendly lavender-to-purple face with a soft stepped extrusion.
@Composable
private fun SnesMark(size: TextUnit, em: Dp, strip: Boolean) {
    Layered(
        "SNES",
        base(LilitaFont, size * 1.02f, 0.03f).copy(
            brush = Brush.verticalGradient(
                0f to Color(0xFFF5F3FF), 0.45f to Color(0xFFC4B5FD), 1f to Color(0xFF7C5CC4)
            )
        ),
        listOf(
            Triple(em * 0.03f, em * 0.12f, Color.Black.copy(alpha = 0.55f)),
            Triple(0.dp, em * 0.08f, Color(0xFF2E1A5E)),
            Triple(0.dp, em * 0.04f, Color(0xFF4C2F8F))
        )
    )
    if (strip) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(em * 0.12f)) {
            Tag("16-BIT", size, Color(0xFFC4B5FD), Color(0xFF2E1A5E), LilitaFont, CircleShape)
            Box(Modifier.size(em * 0.5f, em * 0.18f).background(Color(0xFF7C5CC4), CircleShape))
            Box(Modifier.size(em * 0.5f, em * 0.18f).background(Color(0xFFDDD6FE), CircleShape))
        }
    }
}

// 64-bit: blocky type pushed out into a stepped multi-colour 3D extrusion.
@Composable
private fun N64Mark(size: TextUnit, em: Dp, strip: Boolean) {
    Layered(
        "N64",
        base(BungeeFont, size * 0.92f, 0.02f).copy(
            brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFFDE68A)))
        ),
        listOf(
            Triple(em * 0.16f, em * 0.16f, Color.Black.copy(alpha = 0.5f)),
            Triple(em * 0.12f, em * 0.12f, Color(0xFF2563EB)),
            Triple(em * 0.08f, em * 0.08f, Color(0xFF16A34A)),
            Triple(em * 0.04f, em * 0.04f, Color(0xFFDC2626))
        )
    )
    if (strip) Tag("64-BIT", size, Color(0xFFEAB308), Color(0xFF111111), BungeeFont, RoundedCornerShape(3.dp))
}

// Colour handheld: teal shell type with the five launch tints spelling COLOR.
@Composable
private fun GameBoyMark(size: TextUnit, em: Dp, strip: Boolean) {
    val teal = Color(0xFF2DD4BF)
    val deepTeal = Color(0xFF0F766E)
    val tints = listOf(
        Color(0xFFE11D48), Color(0xFFF5C518), Color(0xFF84CC16), Color(0xFF2DD4BF), Color(0xFF8B5CF6)
    )
    Layered(
        "GAME BOY",
        base(PixelFont, size * 0.48f, 0.03f, color = teal),
        listOf(
            Triple(em * 0.06f, em * 0.06f, Color.Black),
            Triple(em * 0.03f, em * 0.03f, deepTeal)
        )
    )
    Row(horizontalArrangement = Arrangement.spacedBy(em * 0.07f)) {
        "COLOR".forEachIndexed { i, ch ->
            Line(ch.toString(), base(PixelFont, size * 0.34f, 0f, color = tints[i]))
        }
    }
    if (strip) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(em * 0.1f)) {
            Tag("1998", size, Color(0xFF134E4A), teal)
            tints.forEach { tint ->
                Box(Modifier.size(em * 0.22f).background(tint))
            }
        }
    }
}

// 32-bit handheld: italic tech type in an indigo-to-violet sheen, trailing speed lines.
@Composable
private fun AdvanceMark(size: TextUnit, em: Dp, strip: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(em * 0.08f)) {
            listOf(0.8f, 0.55f, 0.3f).forEachIndexed { i, w ->
                Box(
                    Modifier.width(em * w).height(em * 0.07f)
                        .background(Color(0xFFA78BFA).copy(alpha = 0.9f - i * 0.25f), Parallelogram)
                )
            }
        }
        Spacer(Modifier.width(em * 0.14f))
        Line(
            "GBA",
            base(AudiowideFont, size * 0.98f, 0.05f, skew = -0.22f).copy(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF818CF8), Color(0xFFC084FC), Color(0xFFF0ABFC))
                ),
                shadow = Shadow(Color(0xFF7C3AED).copy(alpha = 0.85f), Offset.Zero, 24f)
            )
        )
    }
    if (strip) Tag("32-BIT", size, Color(0xFF4338CA), Color(0xFFE0E7FF), AudiowideFont, Parallelogram)
}

// 16-bit attitude: slanted heavy type with a chrome horizon split and red slash marks.
@Composable
private fun MegaMark(size: TextUnit, em: Dp, strip: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Layered(
            "SEGA",
            base(RussoFont, size * 0.8f, 0.03f, skew = -0.18f).copy(
                brush = Brush.verticalGradient(
                    0f to Color.White, 0.46f to Color(0xFFCBD5E1),
                    0.5f to Color(0xFF1D4ED8), 1f to Color(0xFF7DD3FC)
                )
            ),
            listOf(
                Triple(em * 0.06f, em * 0.07f, Color.Black),
                Triple(em * 0.03f, em * 0.035f, Color(0xFFDC2626))
            )
        )
        Spacer(Modifier.width(em * 0.14f))
        Row(horizontalArrangement = Arrangement.spacedBy(em * 0.04f)) {
            repeat(3) {
                Box(
                    Modifier.size(em * 0.2f, em * 0.5f)
                        .background(Color(0xFFDC2626).copy(alpha = 1f - it * 0.3f), Parallelogram)
                )
            }
        }
    }
    if (strip) Tag("MD · SMS · GG", size, Color(0xFFDC2626), Color.White, RussoFont, Parallelogram)
}

// CD era: an iridescent compact-disc sheen across both the disc glyph and the name.
@Composable
private fun DiscMark(size: TextUnit, em: Dp, strip: Boolean, live: Boolean) {
    val sheen = listOf(
        Color(0xFFE2E8F0), Color(0xFFA5F3FC), Color(0xFFFBCFE8),
        Color(0xFFFDE68A), Color(0xFFC4B5FD), Color(0xFFE2E8F0)
    )
    val phase = loop(live, 9000, "discSpin")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(em * 0.86f)) {
            val r = this.size.minDimension / 2f
            rotate(phase.value * 360f) { drawCircle(Brush.sweepGradient(sheen, center), r) }
            drawCircle(Color.White.copy(alpha = 0.35f), r, style = Stroke(r * 0.06f))
            drawCircle(Color(0xFF94A3B8), r * 0.3f)
            drawCircle(RetroInk, r * 0.16f)
        }
        Spacer(Modifier.width(em * 0.2f))
        Line(
            "PS1",
            base(TechFont, size * 0.96f, 0.05f, FontWeight.Black).copy(
                brush = Brush.linearGradient(sheen),
                shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 4f), 10f)
            )
        )
    }
    if (strip) Tag("32-BIT CD", size, Color(0xFF334155), Color(0xFFE2E8F0))
}

// Glossy mid-2000s: wide-tracked silver type over a teal line and a faint floor reflection.
@Composable
private fun PortableMark(size: TextUnit, em: Dp, strip: Boolean) {
    val teal = Color(0xFF2DD4BF)
    val face = base(MichromaFont, size * 0.78f, 0.34f).copy(
        brush = Brush.verticalGradient(listOf(Color.White, Color(0xFF94A3B8))),
        shadow = Shadow(teal.copy(alpha = 0.55f), Offset.Zero, 18f)
    )
    Column(Modifier.width(IntrinsicSize.Max)) {
        Line("PSP", face)
        Box(
            Modifier.fillMaxWidth().height(2.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, teal, Color.Transparent)))
        )
        if (strip) {
            Box(Modifier.height(em * 0.4f).clipToBounds()) {
                Line("PSP", face.copy(shadow = null), Modifier.graphicsLayer { scaleY = -1f; alpha = 0.18f })
            }
        }
    }
}

/** Synthwave beveled chrome arcade wordmark inspired by classic Neo Geo cabinet marquees. */
@Composable
private fun NeoGeoMark(size: TextUnit, em: Dp, showStrip: Boolean) {
    val chrome = Brush.verticalGradient(
        0.0f to Color(0xFFFFD6F6),
        0.18f to Color(0xFFFF2EC4),
        0.48f to Color(0xFF7B3FE4),
        0.74f to Color(0xFF1CC5FF),
        1.0f to Color(0xFFD8FFFF)
    )
    val face = base(BungeeFont, size * 0.94f, 0.06f)
    Box(Modifier.width(IntrinsicSize.Max)) {
        // Deep violet 3D drop extrusion
        Line(
            "NEOGEO",
            face.copy(
                color = Color(0xFF1A0738),
                shadow = Shadow(Color(0xFF9333EA).copy(alpha = 0.72f), Offset.Zero, 22f)
            ),
            Modifier.offset(em * 0.055f, em * 0.065f)
        )
        // Dark metallic bevel rim
        Line("NEOGEO", face.copy(color = Color(0xFF2B1055)), Modifier.offset(em * 0.025f, em * 0.03f))
        // Bright specular top rim
        Line("NEOGEO", face.copy(color = Color.White.copy(alpha = 0.55f)), Modifier.offset(-em * 0.014f, -em * 0.014f))
        // Magenta-to-cyan chrome fill
        Line("NEOGEO", face.copy(brush = chrome))
    }
    if (showStrip) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(Color(0xFFFF2EC4), Color(0xFF8B5CF6), Color(0xFF22D3EE), Color(0xFFFACC15)).forEach { c ->
                Box(Modifier.size(em * 0.36f, 4.dp).clip(RoundedCornerShape(2.dp)).background(c))
            }
        }
    }
}

/**
 * Hardware icons inspired by classic retro controllers, handhelds, and arcade cabinets.
 * Crisp at any size from small chips to hero headers, blending iconic silhouettes with vivid accents.
 */
@Composable
fun ConsoleIcon(id: String?, tint: Color, modifier: Modifier = Modifier) {
    ConsoleIcon(id, tint, modifier, cacheAtDisplaySize = false)
}

@Composable
internal fun ConsoleIcon(id: String?, tint: Color, modifier: Modifier, cacheAtDisplaySize: Boolean) {
    val chassis = remember(id) {
        Path().apply {
            when (id) {
                "nes" -> {
                    // Iconic rectangular NES controller
                    moveTo(5f, 17f); lineTo(59f, 17f)
                    quadraticTo(61f, 17f, 61f, 20f)
                    lineTo(61f, 45f); quadraticTo(61f, 48f, 59f, 48f)
                    lineTo(5f, 48f); quadraticTo(3f, 48f, 3f, 45f)
                    lineTo(3f, 20f); quadraticTo(3f, 17f, 5f, 17f); close()
                }
                "snes" -> {
                    // Iconic dogbone SNES controller
                    moveTo(16f, 17f); lineTo(48f, 17f)
                    quadraticTo(61f, 17f, 61f, 32f)
                    quadraticTo(61f, 47f, 48f, 47f)
                    lineTo(42f, 47f); quadraticTo(32f, 43f, 22f, 47f)
                    lineTo(16f, 47f); quadraticTo(3f, 47f, 3f, 32f)
                    quadraticTo(3f, 17f, 16f, 17f); close()
                }
                "n64" -> {
                    // Iconic 3-prong trident N64 controller
                    moveTo(17f, 11f); lineTo(47f, 11f)
                    quadraticTo(56f, 14f, 59f, 28f)
                    lineTo(60f, 44f); quadraticTo(60f, 50f, 54f, 50f)
                    quadraticTo(49f, 49f, 46f, 39f)
                    lineTo(42f, 38f); lineTo(38f, 54f)
                    quadraticTo(32f, 59f, 26f, 54f)
                    lineTo(22f, 38f); lineTo(18f, 39f)
                    quadraticTo(15f, 49f, 10f, 50f)
                    quadraticTo(4f, 50f, 4f, 44f)
                    lineTo(5f, 28f); quadraticTo(8f, 14f, 17f, 11f); close()
                }
                "gb" -> {
                    // Atomic purple Game Boy Color handheld
                    moveTo(16f, 5f); lineTo(48f, 5f)
                    quadraticTo(52f, 5f, 52f, 9f)
                    lineTo(52f, 52f); quadraticTo(52f, 59f, 44f, 59f)
                    lineTo(17f, 59f); quadraticTo(12f, 59f, 12f, 54f)
                    lineTo(12f, 9f); quadraticTo(12f, 5f, 16f, 5f); close()
                }
                "gba" -> {
                    // Wide indigo Game Boy Advance
                    moveTo(14f, 14f); lineTo(50f, 14f)
                    quadraticTo(61f, 16f, 62f, 32f)
                    quadraticTo(61f, 47f, 50f, 49f)
                    lineTo(14f, 49f); quadraticTo(3f, 47f, 2f, 32f)
                    quadraticTo(3f, 16f, 14f, 14f); close()
                }
                "genesis" -> {
                    // Curved 6-button Mega Drive / Genesis pad
                    moveTo(19f, 14f); quadraticTo(32f, 11f, 45f, 14f)
                    quadraticTo(59f, 18f, 61f, 33f)
                    quadraticTo(61f, 48f, 49f, 50f)
                    quadraticTo(40f, 50f, 36f, 43f)
                    lineTo(28f, 43f); quadraticTo(24f, 50f, 15f, 50f)
                    quadraticTo(3f, 48f, 3f, 33f)
                    quadraticTo(5f, 18f, 19f, 14f); close()
                }
                "ps1" -> {
                    // Classic dual-handle PlayStation controller
                    moveTo(15f, 14f); lineTo(24f, 14f); lineTo(27f, 19f)
                    lineTo(37f, 19f); lineTo(40f, 14f); lineTo(49f, 14f)
                    quadraticTo(58f, 17f, 61f, 39f)
                    quadraticTo(62f, 52f, 53f, 52f)
                    quadraticTo(47f, 52f, 43f, 41f)
                    lineTo(21f, 41f); quadraticTo(17f, 52f, 11f, 52f)
                    quadraticTo(2f, 52f, 3f, 39f)
                    quadraticTo(6f, 17f, 15f, 14f); close()
                }
                "psp" -> {
                    // Wide sleek PlayStation Portable
                    moveTo(13f, 16f); lineTo(51f, 16f)
                    quadraticTo(62f, 16f, 62f, 32f)
                    quadraticTo(62f, 48f, 51f, 48f)
                    lineTo(13f, 48f); quadraticTo(2f, 48f, 2f, 32f)
                    quadraticTo(2f, 16f, 13f, 16f); close()
                }
                "neogeo" -> {
                    // Classic Neo Geo MVS arcade cabinet profile
                    moveTo(20f, 5f); lineTo(41f, 5f)
                    lineTo(48f, 13f); lineTo(44f, 20f)
                    lineTo(44f, 32f); lineTo(52f, 36f)
                    lineTo(52f, 42f); lineTo(47f, 44f)
                    lineTo(47f, 59f); lineTo(15f, 59f)
                    lineTo(15f, 12f); close()
                }
                else -> {
                    moveTo(16f, 19f); lineTo(48f, 19f)
                    quadraticTo(55f, 19f, 57f, 28f)
                    lineTo(61f, 42f); quadraticTo(63f, 52f, 54f, 50f)
                    lineTo(43f, 42f); lineTo(21f, 42f); lineTo(10f, 50f)
                    quadraticTo(1f, 52f, 3f, 42f)
                    lineTo(7f, 28f); quadraticTo(9f, 19f, 16f, 19f); close()
                }
            }
        }
    }
    val outline = Color(0xFF14141D)
    val baseFill = when (id) {
        "nes" -> Color(0xFFD9DCE3)
        "snes" -> Color(0xFFC9CCD6)
        "n64" -> Color(0xFFA7AEB8)
        "gb" -> Color(0xFF8B5CF6)
        "gba" -> Color(0xFF4F46E5)
        "genesis" -> Color(0xFF4B5563)
        "ps1" -> Color(0xFFB5BAC4)
        "psp" -> Color(0xFF2B303A)
        "neogeo" -> Color(0xFFFACC15)
        else -> tint.copy(alpha = 1f)
    }
    val rimLight = lerp(baseFill, Color.White, 0.35f)
    val paintIcon: DrawScope.() -> Unit = icon@{
        val unit = size.minDimension / 64f
        if (unit <= 0f || tint.alpha <= 0f) return@icon
        withTransform({
            translate((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f)
            scale(unit, unit, Offset.Zero)
        }) {
            fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color = outline) =
                drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))
            fun dot(x: Float, y: Float, r: Float, color: Color = outline) =
                drawCircle(color, r, Offset(x, y))
            fun pad(x: Float, y: Float, arm: Float, color: Color = outline) {
                rr(x - arm, y - 2.1f, arm * 2f, 4.2f, 0.9f, color)
                rr(x - 2.1f, y - arm, 4.2f, arm * 2f, 0.9f, color)
            }

            drawPath(chassis, baseFill)
            drawPath(chassis, rimLight.copy(alpha = 0.5f), style = Stroke(1.3f))
            drawPath(chassis, outline, style = Stroke(2.4f))
            when (id) {
                "nes" -> {
                    // Inner charcoal faceplate, D-pad, Select/Start pills, red A & B buttons
                    rr(6.5f, 22f, 51f, 22.5f, 1.8f, Color(0xFF262730))
                    pad(15.5f, 33.5f, 5.8f, Color(0xFF0E0F14))
                    rr(25f, 24.5f, 13f, 4f, 1.2f, Color(0xFF6B7280))
                    rr(25f, 30.5f, 13f, 3.2f, 1f, Color(0xFFEF4444))
                    rr(24.5f, 36.5f, 14f, 6f, 1.5f, Color(0xFFD9DCE3))
                    rr(26.5f, 38.5f, 4f, 2f, 1f, outline)
                    rr(32.5f, 38.5f, 4f, 2f, 1f, outline)
                    rr(41f, 30.5f, 7f, 10f, 1.8f, Color(0xFFD9DCE3))
                    rr(49.5f, 30.5f, 7f, 10f, 1.8f, Color(0xFFD9DCE3))
                    dot(44.5f, 35.5f, 2.8f, Color(0xFFDC2626))
                    dot(53f, 35.5f, 2.8f, Color(0xFFDC2626))
                }
                "snes" -> {
                    // Left D-pad, center Select/Start slashes, right purple 4-button circle
                    pad(16f, 32f, 5.5f, Color(0xFF1F232C))
                    rr(25f, 36f, 5.5f, 2.2f, 1f, Color(0xFF374151))
                    rr(33f, 36f, 5.5f, 2.2f, 1f, Color(0xFF374151))
                    dot(47.5f, 32f, 10.5f, Color(0xFF7B8192))
                    dot(47.5f, 25.5f, 2.7f, Color(0xFF818CF8))
                    dot(41.5f, 31.5f, 2.7f, Color(0xFF818CF8))
                    dot(53.5f, 31.5f, 2.7f, Color(0xFF4F46E5))
                    dot(47.5f, 37.5f, 2.7f, Color(0xFF4F46E5))
                }
                "n64" -> {
                    // Left D-pad, center analog + red Start, right yellow C-cluster + green B / blue A
                    pad(15.5f, 27.5f, 4.6f, Color(0xFF232730))
                    dot(32f, 24f, 3.2f, Color(0xFFEF4444))
                    dot(32f, 36f, 4.8f, Color(0xFF374151))
                    dot(32f, 36f, 2.4f, Color(0xFFD1D5DB))
                    dot(49f, 20f, 2.1f, Color(0xFFFACC15))
                    dot(49f, 28f, 2.1f, Color(0xFFFACC15))
                    dot(45f, 24f, 2.1f, Color(0xFFFACC15))
                    dot(53f, 24f, 2.1f, Color(0xFFFACC15))
                    dot(40f, 29f, 2.4f, Color(0xFF22C55E))
                    dot(44.5f, 33f, 2.4f, Color(0xFF3B82F6))
                }
                "gb" -> {
                    // Dark screen bezel, sage LCD, orange-red LED, rainbow dots, D-pad & A/B
                    rr(16f, 9f, 32f, 24f, 2.4f, Color(0xFF1F1D2B))
                    rr(20.5f, 12.5f, 23f, 16f, 1.2f, Color(0xFF8B9B8E))
                    dot(18f, 18f, 1.5f, Color(0xFFFB7185))
                    listOf(Color(0xFFEF4444), Color(0xFF3B82F6), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF38BDF8)).forEachIndexed { i, c ->
                        dot(33f + i * 2.5f, 30.8f, 1.1f, c)
                    }
                    pad(22f, 43.5f, 4.8f, Color(0xFF161620))
                    dot(38.5f, 45.5f, 2.6f, Color(0xFF161620))
                    dot(44.5f, 41.5f, 2.6f, Color(0xFF161620))
                    rr(26f, 52.5f, 4.5f, 1.8f, 0.9f, Color(0xFF161620))
                    rr(33f, 52.5f, 4.5f, 1.8f, 0.9f, Color(0xFF161620))
                }
                "gba" -> {
                    // Grey shoulder bumpers, wide bezel LCD, green LED, left D-pad, right A/B
                    rr(9f, 14f, 13f, 3.5f, 1.5f, Color(0xFFC4C9D4))
                    rr(42f, 14f, 13f, 3.5f, 1.5f, Color(0xFFC4C9D4))
                    rr(18f, 18.5f, 28f, 25f, 2.6f, Color(0xFF1C1E2B))
                    rr(21f, 21.5f, 22f, 16.5f, 1.2f, Color(0xFF8A9A8E))
                    dot(48.5f, 21f, 1.8f, Color(0xFF4ADE80))
                    pad(10.5f, 29.5f, 4.2f, Color(0xFFD1D5DB))
                    dot(50.5f, 33f, 2.5f, Color(0xFFD1D5DB))
                    dot(56f, 28f, 2.5f, Color(0xFFD1D5DB))
                }
                "genesis" -> {
                    // Curved 6-button Genesis pad: circular D-pad + 2 rows of 3 buttons
                    dot(16.5f, 31f, 6.8f, Color(0xFF1F242D))
                    pad(16.5f, 31f, 4.8f, Color(0xFF111318))
                    rr(29f, 33f, 6f, 2.4f, 1.2f, Color(0xFFD1D5DB))
                    listOf(40.5f to 28f, 46.5f to 25.5f, 52.5f to 23.5f).forEach { (x, y) ->
                        dot(x, y, 2.2f, Color(0xFF9CA3AF))
                    }
                    listOf(42f to 35.5f, 48f to 33f, 54f to 31f).forEach { (x, y) ->
                        dot(x, y, 2.4f, Color(0xFF111318))
                    }
                }
                "ps1" -> {
                    // Classic grey PlayStation pad with iconic colored face buttons
                    pad(16.5f, 29f, 4.8f, Color(0xFF1F232C))
                    rr(26f, 30f, 4.5f, 2.2f, 1f, Color(0xFF374151))
                    rr(33.5f, 30f, 4.5f, 2.2f, 1f, Color(0xFF374151))
                    dot(47.5f, 23f, 2.3f, Color(0xFF2DD4BF))
                    dot(53.5f, 29f, 2.3f, Color(0xFFFB7185))
                    dot(47.5f, 35f, 2.3f, Color(0xFF60A5FA))
                    dot(41.5f, 29f, 2.3f, Color(0xFFF472B6))
                }
                "psp" -> {
                    // Sleek black PSP with wide bright LCD, D-pad, nub, 4 diamond buttons, bottom bar
                    rr(16f, 20f, 32f, 22f, 2f, Color(0xFF111318))
                    rr(18f, 22f, 28f, 18f, 1.2f, Color(0xFF8C979E))
                    pad(9.5f, 28f, 3.6f, Color(0xFF111318))
                    dot(9.5f, 39f, 2.4f, Color(0xFF4B5563))
                    dot(54.5f, 24.5f, 1.9f, Color(0xFF111318))
                    dot(54.5f, 33.5f, 1.9f, Color(0xFF111318))
                    dot(50f, 29f, 1.9f, Color(0xFF111318))
                    dot(59f, 29f, 1.9f, Color(0xFF111318))
                    rr(25f, 44f, 4f, 1.8f, 0.9f, Color(0xFFD1D5DB))
                    rr(30.5f, 44f, 4f, 1.8f, 0.9f, Color(0xFFD1D5DB))
                    rr(36f, 44f, 4f, 1.8f, 0.9f, Color(0xFFD1D5DB))
                }
                "neogeo" -> {
                    // Yellow & red MVS arcade cabinet with CRT screen, marquee, red ball-top stick & coin door
                    rr(25f, 10f, 18f, 25f, 1.5f, Color(0xFF991B1B))
                    rr(28f, 15f, 13f, 16f, 1.5f, Color(0xFF475569))
                    rr(29f, 8f, 15f, 4.5f, 1f, Color(0xFFFEF08A))
                    // Control deck & red ball-top joystick
                    rr(31f, 34f, 19f, 5.5f, 1.2f, Color(0xFFDC2626))
                    drawLine(Color(0xFFE5E7EB), Offset(38f, 34f), Offset(38f, 29f), strokeWidth = 1.8f)
                    dot(38f, 28f, 3f, Color(0xFFEF4444))
                    // Lower coin door
                    rr(28f, 43f, 17f, 13f, 1.5f, Color(0xFF1F232C))
                    rr(31f, 46f, 4f, 5f, 0.8f, Color(0xFFF59E0B))
                    rr(37f, 46f, 4f, 5f, 0.8f, Color(0xFFF59E0B))
                }
                else -> {
                    pad(16f, 31f, 5f, outline)
                    dot(47f, 28f, 2.8f, outline)
                    dot(53f, 34f, 2.8f, outline)
                }
            }
        }
    }
    val layer = modifier.graphicsLayer { alpha = tint.alpha }
    if (cacheAtDisplaySize) {
        // Static TV labels never zoom. Rasterize paths at the actual output size,
        // once per layout, to avoid first-use path shader compilation on the GPU.
        Spacer(layer.drawWithCache {
            val w = size.width.toInt()
            val h = size.height.toInt()
            if (w in 1..256 && h in 1..256) {
                val bitmap = ImageBitmap(w, h)
                CanvasDrawScope().draw(this, layoutDirection,
                    androidx.compose.ui.graphics.Canvas(bitmap), size, paintIcon)
                onDrawBehind { drawImage(bitmap) }
            } else onDrawBehind(paintIcon)
        })
    } else Canvas(layer, onDraw = paintIcon)
}
