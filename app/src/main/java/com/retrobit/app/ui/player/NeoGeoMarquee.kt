package com.retrobit.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

// Seven rows of five-bit letters, cut into one path when the viewport changes.
private val marqueeLetters = arrayOf(
    intArrayOf(17,25,29,31,23,19,17), intArrayOf(31,16,16,30,16,16,31),
    intArrayOf(14,17,17,17,17,17,14), intArrayOf(15,16,16,23,17,17,15),
    intArrayOf(31,16,16,30,16,16,31), intArrayOf(14,17,17,17,17,17,14)
)
private val arcadeKeys = listOf(Color(0xFFFF4055), Color(0xFFFFCE38), Color(0xFF34D991), Color(0xFF439AFF))

@Composable
internal fun NeoGeoMarquee(mvs: Boolean, constrained: Boolean, progress: () -> Float, modifier: Modifier) {
    val system = if (mvs) "MVS" else "AES"
    val latest = rememberUpdatedState(progress)
    val phase = remember(constrained) {
        derivedStateOf {
            val raw = latest.value()
            if (constrained) (raw * 30).toInt() / 30f else raw
        }
    }
    Box(modifier.background(Color(0xFF090911)).semantics { contentDescription = "Neo Geo $system" }
        .drawWithCache {
            val u = minOf(size.width / 54, size.height / 31)
            val x = size.width / 2
            val y = size.height / 2
            val top = y - 5.4f * u
            val title = Path().apply {
                marqueeLetters.forEachIndexed { index, rows ->
                    val left = x + (index * 6 - 19 + if (index > 2) 3 else 0) * u
                    rows.forEachIndexed { row, bits ->
                        for (col in 0..4) if (bits and (16 shr col) != 0) {
                            addRect(androidx.compose.ui.geometry.Rect(left + col*u, top + row*u,
                                left + (col+1)*u, top + (row+0.96f)*u))
                        }
                    }
                }
            }
            val brass = Brush.verticalGradient(
                0f to Color(0xFFFFFCDE), .44f to Color(0xFFFFCE50), .5f to Color(0xFFFF9822),
                1f to Color(0xFFFFDD70), startY = top, endY = top + 7*u
            )
            val halo = Brush.radialGradient(listOf(Color(0xFF401721),Color.Transparent), Offset(x, y), 25*u)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.MONOSPACE
                isFakeBoldText = true
            }
            val rule = Stroke(u * .09f)
            onDrawBehind {
                val t = phase.value
                drawRect(halo)
                for (sign in -1..1 step 2) {
                    val lineY = y - 9*u
                    drawLine(Color(0xFFA63344),Offset(x+sign*10*u,lineY), Offset(x+sign*19*u,lineY),u*.25f)
                    drawLine(Color(0xFFE94A51),Offset(x+sign*10*u,lineY+u*.55f), Offset(x+sign*19*u,lineY+u*.55f),u*.1f)
                }
                paint.textSize = u * 1.55f
                paint.color = 0xffffdfae.toInt()
                drawContext.canvas.nativeCanvas.drawText("24-BIT   /   $system", x, y-8.25f*u, paint)
                val lift = (1f - t*3).coerceAtLeast(0f) * 1.5f*u
                translate(0f, lift) {
                    translate(.23f*u, .42f*u) { drawPath(title, Color(0xFFA52A22)) }
                    drawPath(title, brass)
                    drawCircle(Color(0xFFFF5350), .65f*u, Offset(x,top+3.5f*u))
                }
                paint.textSize = 1.65f*u
                arcadeKeys.forEachIndexed { i, shade ->
                    val lit = ((t - i*.15f)*6).coerceIn(0f,1f)
                    val c = Offset(x + (i - 1.5f)*5.3f*u,y + 7.3f*u)
                    drawCircle(shade.copy(alpha = .18f + .8f*lit),2.13f*u,c,style = rule)
                    drawCircle(shade.copy(alpha = .28f + .72f*lit),1.78f*u,c)
                    drawLine(Color.White.copy(alpha=.5f*lit),c+Offset(-.68f*u,-1.18f*u),c+Offset(.68f*u,-1.18f*u),u*.1f)
                    paint.color = 0xff120e16.toInt()
                    drawContext.canvas.nativeCanvas.drawText("ABCD", i, i+1, c.x,c.y+.57f*u,paint)
                }
            }
        })
}
