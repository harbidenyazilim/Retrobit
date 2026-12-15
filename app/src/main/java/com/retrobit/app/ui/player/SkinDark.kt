package com.retrobit.app.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

fun isDarkColor(color: Color): Boolean = color.luminance() <= 0.20f

fun darkenBody(color: Color): Color {
    val nearBlack = color.luminance() < 0.03f
    val target = if (nearBlack) Color.White else Color(0xFF151518)
    return lerp(color, target.copy(alpha = color.alpha), if (nearBlack) 0.14f else 0.80f)
}

fun lightenBody(color: Color): Color =
    lerp(color, Color(0xFFE6E6EA).copy(alpha = color.alpha), 0.85f)

/** Keep the original ink when readable, otherwise tint it toward the more contrasting endpoint. */
fun readableCaption(caption: Color, surface: Color): Color {
    val body = surface.copy(alpha = 1f)
    val background = body.luminance()
    fun contrast(ink: Color): Float {
        val foreground = ink.compositeOver(body).luminance()
        return (maxOf(background, foreground) + 0.05f) / (minOf(background, foreground) + 0.05f)
    }
    if (contrast(caption) >= 4.5f) return caption
    val target = if (contrast(Color.White) > contrast(Color.Black)) Color.White else Color.Black
    val tinted = lerp(caption, target, if (target == Color.White) 0.65f else 0.75f)
    return if (contrast(tinted) >= 4.5f) tinted else target
}
