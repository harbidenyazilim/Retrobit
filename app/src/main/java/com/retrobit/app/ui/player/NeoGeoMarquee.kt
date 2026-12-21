package com.retrobit.app.ui.player

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.abs

private val ObsidianTop = Color(0xFF050608)
private val ObsidianMid = Color(0xFF0E1016)
private val ObsidianEdge = Color(0xFF040406)
private val GoldLight = Color(0xFFF6E7BE)
private val GoldMid = Color(0xFFCFA75A)
private val GoldDeep = Color(0xFF7D5F2A)
private val CrimsonAccent = Color(0xFF9E2A32)
private val GraphiteFill = Color(0xFF151820)
private val GraphiteRim = Color(0xFF2D3340)
private val MutedText = Color(0xFFB5A382)

private val ChannelLabels = arrayOf("A", "B", "C", "D")

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val v = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

@Composable
internal fun NeoGeoMarquee(mvs: Boolean, constrained: Boolean, progress: () -> Float, modifier: Modifier) {
    val system = if (mvs) "MVS" else "AES"
    val fullName = if (mvs) "MULTI VIDEO SYSTEM  ·  MVS" else "ADVANCED ENTERTAINMENT SYSTEM  ·  AES"
    val latest = rememberUpdatedState(progress)
    val phase = remember(constrained) {
        derivedStateOf {
            val raw = latest.value().coerceIn(0f, 1f)
            if (constrained) (raw * 30).toInt() / 30f else raw
        }
    }
    Box(
        modifier
            .background(ObsidianTop)
            .semantics { contentDescription = "Neo Geo $system" }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val u = minOf(w / 64f, h / 36f)
                val cx = w / 2f
                val cy = h / 2f

                val bgBrush = Brush.radialGradient(
                    0f to ObsidianMid,
                    0.58f to ObsidianTop,
                    1f to ObsidianEdge,
                    center = Offset(cx, cy - 1.2f * u),
                    radius = maxOf(w, h) * 0.68f
                )
                val crimsonGlow = Brush.radialGradient(
                    0f to CrimsonAccent.copy(alpha = 0.22f),
                    0.55f to GoldDeep.copy(alpha = 0.08f),
                    1f to Color.Transparent,
                    center = Offset(cx, cy - 0.8f * u),
                    radius = 22f * u
                )
                val frameInsetX = (w - 50f * u).coerceAtLeast(u * 4f) / 2f
                val frameInsetY = (h - 26f * u).coerceAtLeast(u * 3f) / 2f
                val frameW = w - frameInsetX * 2f
                val frameH = h - frameInsetY * 2f
                val frameStroke = Stroke(width = (u * 0.075f).coerceAtLeast(1f))
                val innerStroke = Stroke(width = (u * 0.04f).coerceAtLeast(0.75f))

                val diamond = Path().apply {
                    val d = u * 0.58f
                    val dy = cy + 3.05f * u
                    moveTo(cx, dy - d)
                    lineTo(cx + d * 1.15f, dy)
                    lineTo(cx, dy + d)
                    lineTo(cx - d * 1.15f, dy)
                    close()
                }

                // Pre-bake faint architectural CRT scanline path once per viewport resize
                val scanlines = Path().apply {
                    val step = (u * 0.45f).coerceAtLeast(3f)
                    var sy = 0f
                    while (sy < h) {
                        moveTo(0f, sy)
                        lineTo(w, sy)
                        sy += step
                    }
                }
                val scanStroke = Stroke(width = 1f)

                val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    letterSpacing = 0.22f
                    textSize = u * 5.9f
                }
                val wordShadowPaint = Paint(wordPaint).apply {
                    color = 0xAA000000.toInt()
                }
                val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    letterSpacing = 0.34f
                    textSize = u * 1.12f
                }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    letterSpacing = 0.26f
                    textSize = u * 0.96f
                }
                val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    textSize = u * 1.05f
                }

                val wordY = cy + 0.95f * u
                val baseGoldShader = LinearGradient(
                    cx, wordY - 5.2f * u,
                    cx, wordY + 0.6f * u,
                    intArrayOf(GoldLight.toArgb(), GoldMid.toArgb(), GoldDeep.toArgb(), GoldLight.toArgb()),
                    floatArrayOf(0f, 0.42f, 0.56f, 1f),
                    Shader.TileMode.CLAMP
                )
                val barW = 24f * u
                val barH = (u * 0.16f).coerceAtLeast(1.5f)
                val barX = cx - barW / 2f
                val barY = cy + 10.6f * u
                val indicatorY = cy + 7.55f * u
                val indicatorGap = 4.6f * u
                val indicatorR = 1.48f * u
                val ringStroke = Stroke(width = (u * 0.085f).coerceAtLeast(1f))
                val cornerLen = 2.6f * u
                val cornerW = (u * 0.16f).coerceAtLeast(1.4f)

                val frameTopLeft = Offset(frameInsetX, frameInsetY)
                val frameSize = Size(frameW, frameH)
                val barSize = Size(barW, barH)

                onDrawBehind {
                    val t = phase.value
                    val reveal = smoothstep(0.0f, 0.34f, t)
                    val titleAlpha = (reveal * 255f).toInt().coerceIn(0, 255)
                    val frameAlpha = smoothstep(0.0f, 0.25f, t)
                    val specAlpha = smoothstep(0.18f, 0.48f, t)
                    val subAlpha = smoothstep(0.28f, 0.56f, t)
                    val sweep = ((t - 0.16f) / 0.52f).coerceIn(0f, 1f)
                    val sweepGlow = if (t in 0.16f..0.68f) kotlin.math.sin(sweep * Math.PI).toFloat() else 0f

                    drawRect(bgBrush)
                    drawRect(crimsonGlow, alpha = 0.55f + 0.45f * reveal)
                    drawPath(scanlines, Color.White.copy(alpha = 0.022f), style = scanStroke)

                    // Brushed-gold architectural frame & corner brackets
                    drawRoundRect(
                        color = GoldMid.copy(alpha = 0.24f * frameAlpha),
                        topLeft = frameTopLeft,
                        size = frameSize,
                        cornerRadius = CornerRadius(u * 0.5f, u * 0.5f),
                        style = frameStroke
                    )
                    drawRoundRect(
                        color = GoldLight.copy(alpha = 0.08f * frameAlpha),
                        topLeft = Offset(frameInsetX + u * 0.55f, frameInsetY + u * 0.55f),
                        size = Size(frameW - u * 1.1f, frameH - u * 1.1f),
                        cornerRadius = CornerRadius(u * 0.25f, u * 0.25f),
                        style = innerStroke
                    )
                    val bracketColor = GoldLight.copy(alpha = 0.72f * frameAlpha)
                    val right = frameInsetX + frameW
                    val bottom = frameInsetY + frameH
                    drawLine(bracketColor, Offset(frameInsetX, frameInsetY), Offset(frameInsetX + cornerLen, frameInsetY), cornerW)
                    drawLine(bracketColor, Offset(frameInsetX, frameInsetY), Offset(frameInsetX, frameInsetY + cornerLen), cornerW)
                    drawLine(bracketColor, Offset(right, frameInsetY), Offset(right - cornerLen, frameInsetY), cornerW)
                    drawLine(bracketColor, Offset(right, frameInsetY), Offset(right, frameInsetY + cornerLen), cornerW)
                    drawLine(bracketColor, Offset(frameInsetX, bottom), Offset(frameInsetX + cornerLen, bottom), cornerW)
                    drawLine(bracketColor, Offset(frameInsetX, bottom), Offset(frameInsetX, bottom - cornerLen), cornerW)
                    drawLine(bracketColor, Offset(right, bottom), Offset(right - cornerLen, bottom), cornerW)
                    drawLine(bracketColor, Offset(right, bottom), Offset(right, bottom - cornerLen), cornerW)

                    // Top micro-telemetry header
                    val nc = drawContext.canvas.nativeCanvas
                    val headerY = cy - 6.7f * u
                    specPaint.color = GoldLight.copy(alpha = 0.74f * specAlpha).toArgb()
                    nc.drawText("MAX 330 MEGA  ·  PRO-GEAR SPEC", cx, headerY, specPaint)
                    val hLineHalf = (4f + 10.5f * specAlpha) * u
                    drawLine(
                        GoldMid.copy(alpha = 0.36f * specAlpha),
                        Offset(cx - hLineHalf, headerY + u * 0.9f),
                        Offset(cx + hLineHalf, headerY + u * 0.9f),
                        strokeWidth = (u * 0.055f).coerceAtLeast(0.8f)
                    )

                    // Main sculpted metallic NEO·GEO wordmark
                    val drift = (1f - reveal) * u * 0.65f
                    translate(0f, drift) {
                        if (sweepGlow > 0.01f) {
                            val sx = cx + (sweep - 0.5f) * 28f * u
                            drawRect(
                                brush = Brush.radialGradient(
                                    0f to GoldLight.copy(alpha = 0.14f * sweepGlow * reveal),
                                    1f to Color.Transparent,
                                    center = Offset(sx, wordY - 2.1f * u),
                                    radius = 9f * u
                                ),
                                topLeft = Offset(cx - 20f * u, wordY - 6.2f * u),
                                size = Size(40f * u, 7.6f * u)
                            )
                        }
                        wordShadowPaint.alpha = (titleAlpha * 0.75f).toInt()
                        nc.drawText("NEO·GEO", cx, wordY + u * 0.24f, wordShadowPaint)
                        wordPaint.shader = baseGoldShader
                        wordPaint.alpha = titleAlpha
                        nc.drawText("NEO·GEO", cx, wordY, wordPaint)
                    }

                    // Center precision hairline divider with crimson-gold diamond
                    val divY = cy + 3.05f * u
                    val divSpan = (13.5f * subAlpha + 1.5f) * u
                    drawLine(
                        GoldMid.copy(alpha = 0.42f * subAlpha),
                        Offset(cx - divSpan, divY),
                        Offset(cx - u * 1.4f, divY),
                        strokeWidth = (u * 0.07f).coerceAtLeast(1f)
                    )
                    drawLine(
                        GoldMid.copy(alpha = 0.42f * subAlpha),
                        Offset(cx + u * 1.4f, divY),
                        Offset(cx + divSpan, divY),
                        strokeWidth = (u * 0.07f).coerceAtLeast(1f)
                    )
                    drawPath(diamond, CrimsonAccent.copy(alpha = 0.92f * subAlpha))
                    drawPath(diamond, GoldLight.copy(alpha = 0.72f * subAlpha), style = innerStroke)

                    // System nameplate
                    subPaint.color = MutedText.copy(alpha = 0.9f * subAlpha).toArgb()
                    nc.drawText(fullName, cx, cy + 5.25f * u, subPaint)

                    // Minimal dark-graphite backlit hardware channel indicators (A / B / C / D)
                    for (i in 0..3) {
                        val lit = smoothstep(0.24f + i * 0.11f, 0.36f + i * 0.11f, t)
                        val pulse = (1f - abs(lit - 0.8f) * 2.5f).coerceIn(0f, 1f) * 0.15f
                        val c = Offset(cx + (i - 1.5f) * indicatorGap, indicatorY)
                        drawCircle(GraphiteFill, indicatorR, c)
                        drawCircle(
                            color = if (lit > 0.05f) GoldMid.copy(alpha = 0.32f + 0.62f * lit) else GraphiteRim,
                            radius = indicatorR,
                            center = c,
                            style = ringStroke
                        )
                        if (lit > 0.05f) {
                            drawCircle(
                                color = GoldLight.copy(alpha = (0.14f + pulse) * lit),
                                radius = indicatorR * 0.82f,
                                center = c
                            )
                        }
                        keyPaint.color = if (lit > 0.2f) {
                            GoldLight.copy(alpha = 0.48f + 0.52f * lit).toArgb()
                        } else {
                            Color(0xFF565E70).toArgb()
                        }
                        nc.drawText(ChannelLabels[i], c.x, c.y + u * 0.36f, keyPaint)
                    }

                    // Precision gold boot progress bar
                    drawRoundRect(
                        color = GraphiteRim.copy(alpha = 0.55f * frameAlpha),
                        topLeft = Offset(barX, barY),
                        size = barSize,
                        cornerRadius = CornerRadius(barH, barH)
                    )
                    if (t > 0.01f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                0f to GoldDeep,
                                0.7f to GoldMid,
                                1f to GoldLight,
                                startX = barX,
                                endX = barX + barW
                            ),
                            topLeft = Offset(barX, barY),
                            size = Size(barW * t, barH),
                            cornerRadius = CornerRadius(barH, barH)
                        )
                    }
                }
            }
    )
}
