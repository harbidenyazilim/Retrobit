package com.retrobit.app.ui.player

import android.graphics.Paint
import android.graphics.Typeface
import android.view.KeyEvent
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.retrobit.app.data.GamepadPrefs
import com.retrobit.app.ui.components.GamepadInput

private data class PadKey(val code: Int, val name: String, val x: Float, val y: Float)

private val buttons = listOf(
    PadKey(KeyEvent.KEYCODE_BUTTON_L2, "L2", 56f, 20f),
    PadKey(KeyEvent.KEYCODE_BUTTON_L1, "L1", 130f, 20f),
    PadKey(KeyEvent.KEYCODE_BUTTON_R1, "R1", 350f, 20f),
    PadKey(KeyEvent.KEYCODE_BUTTON_R2, "R2", 424f, 20f),
    PadKey(KeyEvent.KEYCODE_BUTTON_SELECT, "SELECT", 198f, 86f),
    PadKey(KeyEvent.KEYCODE_BUTTON_START, "START", 282f, 86f),
    PadKey(KeyEvent.KEYCODE_BUTTON_THUMBL, "L3", 160f, 151f),
    PadKey(KeyEvent.KEYCODE_BUTTON_THUMBR, "R3", 320f, 151f),
    PadKey(KeyEvent.KEYCODE_BUTTON_X, "X", 358f, 111f),
    PadKey(KeyEvent.KEYCODE_BUTTON_B, "B", 442f, 111f),
    PadKey(KeyEvent.KEYCODE_BUTTON_Y, "Y", 400f, 72f),
    PadKey(KeyEvent.KEYCODE_BUTTON_A, "A", 400f, 150f)
)

internal fun mappedConsoleKeys(console: String, rom: String, preset: String, prefs: GamepadPrefs,
                               deviceLayout: String? = null): Map<Int, String> {
    val mirror = StickDpad.shouldMirrorLeftStickToDpad(console, preset)
    val labels = consoleKeyLabels(console, rom, console == "ps1" && mirror)
    return buttons.associate { key ->
        val mapped = GamepadInput.mappedKey(key.code, deviceLayout ?: prefs.layout, prefs.mapping)
        val target = labels[mapped] ?: when (mapped) {
            KeyEvent.KEYCODE_BUTTON_THUMBL -> when {
                mirror && !prefs.swapDpadRightAnalog -> "D-PAD"
                console in listOf("n64", "psp") -> "LS"
                else -> "–"
            }
            KeyEvent.KEYCODE_BUTTON_THUMBR -> when {
                prefs.swapDpadRightAnalog -> "D-PAD"
                console == "n64" -> "C"
                else -> "–"
            }
            else -> "–"
        }
        key.code to if (mapped in prefs.turboKeys && target != "–") "$target ⚡" else target
    }
}

@Composable
internal fun ControllerDiagram(console: String, title: String, rom: String, preset: String,
                              prefs: GamepadPrefs, deviceLayout: String?, modifier: Modifier = Modifier) {
    val keys = remember(console, rom, preset, prefs, deviceLayout) {
        mappedConsoleKeys(console, rom, preset, prefs, deviceLayout)
    }
    val dpad = if (!prefs.swapDpadRightAnalog) "D-PAD" else if (console == "n64") "C" else "RS"
    val description = remember(title, keys, dpad) {
        "$title · D-PAD → $dpad · " + buttons.joinToString(", ") { "${it.name} → ${keys[it.code]}" }
    }
    Box(modifier.fillMaxWidth().aspectRatio(480f / 224f).semantics { contentDescription = description }
        .drawWithCache {
            val shell = android.graphics.Path().apply {
                moveTo(80f, 39f)
                lineTo(400f, 39f)
                cubicTo(464f, 39f, 470f, 103f, 476f, 179f)
                cubicTo(480f, 229f, 438f, 232f, 404f, 201f)
                lineTo(373f, 177f)
                lineTo(107f, 177f)
                lineTo(76f, 201f)
                cubicTo(42f, 232f, 0f, 229f, 4f, 179f)
                cubicTo(10f, 103f, 16f, 39f, 80f, 39f)
                close()
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
                strokeWidth = 2f
            }
            val base = 0xff171f33.toInt()
            val ink = 0xff080e1d.toInt()
            val edge = 0xff506585.toInt()
            val white = 0xffe2eafa.toInt()
            val cyan = 0xff61f5df.toInt()
            val muted = 0xff97a7be.toInt()
            onDrawBehind {
                val canvas = drawContext.canvas.nativeCanvas
                val saved = canvas.save()
                canvas.scale(size.width / 480, size.height / 224)
                fun label(text: String, x: Float, y: Float, color: Int, max: Float, font: Float = 15f) {
                    paint.color = color
                    paint.textSize = font
                    val w = paint.measureText(text)
                    if (w > max) paint.textSize = font * max / w
                    canvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)
                }
                paint.color = base
                canvas.drawPath(shell, paint)
                paint.style = Paint.Style.STROKE
                paint.color = edge
                canvas.drawPath(shell, paint)
                paint.style = Paint.Style.FILL
                label(title, 240f, 21f, cyan, 132f, 17f)
                paint.color = ink
                canvas.drawRoundRect(62f, 65f, 98f, 155f, 7f, 7f, paint)
                canvas.drawRoundRect(35f, 92f, 125f, 128f, 7f, 7f, paint)
                label("▲", 80f, 78f, muted, 20f)
                label("▼", 80f, 141f, muted, 20f)
                label(dpad, 80f, 110f, cyan, 74f)
                label("L1 + R1", 240f, 137f, muted, 100f, 14f)
                for (key in buttons) {
                    val target = keys.getValue(key.code)
                    val color = if (target == "–") muted else cyan
                    val x = key.x
                    val y = key.y
                    paint.color = ink
                    if (y == 20f) {
                        paint.color = base
                        canvas.drawRoundRect(x-35, y-16, x+35, y+17, 10f, 10f, paint)
                        label(key.name, x-17, y, white, 25f)
                        label(target, x+15, y, color, 31f, 17f)
                    } else {
                        val centerKey = y == 86f
                        if (centerKey) canvas.drawRoundRect(x-38, y-24, x+38, y+24, 14f, 14f, paint)
                        else canvas.drawCircle(x, y, if (y == 151f) 28f else 25f, paint)
                        label(key.name, x, y-9, white, 63f, 13f)
                        label(target, x, y+9, color, if (centerKey) 65f else 43f, 18f)
                    }
                }
                canvas.restoreToCount(saved)
            }
        })
}
