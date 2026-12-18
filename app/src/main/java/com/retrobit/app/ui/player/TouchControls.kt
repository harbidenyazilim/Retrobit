package com.retrobit.app.ui.player

import android.content.ContextWrapper
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.retrobit.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.TouchElementIds
import com.retrobit.app.data.TouchElementPref
import com.retrobit.app.data.forPhonePad
import com.retrobit.app.data.TouchLayoutProfiles
import com.retrobit.app.data.TouchOrientationLayout
import com.retrobit.app.data.TouchScreenBounds
import com.retrobit.app.data.touchScreenBounds
import com.swordfish.libretrodroid.GLRetroView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2

/** A face button placed at a fraction of its cluster; [axis] buttons drive the right stick. */
private class TouchButton(
    val label: String,
    val x: Float,
    val y: Float,
    val size: Dp,
    val color: Color,
    val key: Int = 0,
    val axis: Offset? = null,
    val additionalKeys: Set<Int> = emptySet(),
    val hint: String? = null
) {
    val keys: Set<Int> = if (key == 0) additionalKeys else additionalKeys + key
}

private class TouchKeySpec(val label: String, val key: Int)

private class TouchLayout(
    val face: List<TouchButton>,
    val faceWidth: Dp,
    val faceHeight: Dp,
    val left: List<TouchKeySpec> = emptyList(),
    val right: List<TouchKeySpec> = emptyList(),
    val center: List<TouchKeySpec> = listOf(SELECT, START),
    val analog: Boolean = false,
    val dpad: Boolean = true
)

/** Console colours: [faceFill] null uses each button's own colour; [symbolColors] tints only the glyph. */
private class TouchTheme(
    val dpad: Color,
    val key: Color,
    val edge: Color,
    val faceFill: Color? = null,
    val glyph: Color? = null,
    val symbolColors: Boolean = false,
    val fillAlpha: Float = 1f
)

/**
 * [hit] scales the circle that presses a button, [snap] lets a touch that misses every circle press the
 * nearest one within that many radii, and [floatingStick] re-centres the stick where the thumb lands.
 */
private class TouchTuning(
    val hit: Float,
    val snap: Float,
    val dpadDeadZone: Float,
    val stickTravel: Float,
    val stickDeadZone: Float,
    val floatingStick: Boolean,
    val keyPad: Dp
)

private const val DPAD_HYSTERESIS_DEGREES = 8f
private const val MIN_TAP_HOLD_MS = 50L
private const val FACE_GRACE_RADIUS = 1.3f

private fun Modifier.edgeGestureZone(active: Boolean): Modifier =
    if (active && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) systemGestureExclusion() else this

private const val PS_TRIANGLE = "ps_triangle"
private const val PS_CIRCLE = "ps_circle"
private const val PS_CROSS = "ps_cross"
private const val PS_SQUARE = "ps_square"

// Invisible touch strip on the screen-edge sides of the D-pad and face cluster.
private val EDGE_REACH = 18.dp

private val MinimalTheme = TouchTheme(
    dpad = Color(0xFF26333B), key = Color(0xFF35424B), edge = Color(0xFFB3C1C8),
    faceFill = Color(0xFF29353E), glyph = Color(0xFFF4F7F8), fillAlpha = 0.84f
)

private val ArcadeCabinetSkin = TouchTheme(
    dpad = Color(0xFF1A1412), key = Color(0xFF2A211C), edge = Color(0xFFF59E0B),
    faceFill = Color(0xFF1F1916), glyph = Color(0xFFFFFBEB), fillAlpha = 0.94f
)

private val NeonGlassSkin = TouchTheme(
    dpad = Color(0xFF0E1426), key = Color(0xFF162038), edge = Color(0xFF38BDF8),
    faceFill = Color(0xFF111A30), glyph = Color(0xFFE0F2FE), fillAlpha = 0.72f
)

private val RetroMatteSkin = TouchTheme(
    dpad = Color(0xFF2B2D36), key = Color(0xFF3A3D49), edge = Color(0xFFD6D3D1),
    faceFill = Color(0xFF323540), glyph = Color(0xFFFAFAF9), fillAlpha = 0.90f
)

private fun touchThemeFor(consoleId: String, romName: String, setting: String): TouchTheme {
    when (setting) {
        SettingsData.TOUCH_THEME_MINIMAL -> return MinimalTheme
        SettingsData.TOUCH_THEME_ARCADE -> return ArcadeCabinetSkin
        SettingsData.TOUCH_THEME_NEON -> return NeonGlassSkin
        SettingsData.TOUCH_THEME_MATTE -> return RetroMatteSkin
        SettingsData.TOUCH_THEME_CONSOLE2 -> return console2ThemeFor(consoleId, romName)
    }
    return when (consoleId) {
        "nes" -> TouchTheme(Color(0xFF1C1C1E), Color(0xFF3F3F46), Color(0xFFD4D4D8), faceFill = Color(0xFFC52730))
        // The merged Game Boy card keeps the Color shell's purple pad for .gbc ROMs.
        "gb" -> if (romName.substringAfterLast('.', "").lowercase(Locale.ROOT) == "gbc") {
            TouchTheme(Color(0xFF231B45), Color(0xFF4C3A8C), Color(0xFFD6CCFF), faceFill = Color(0xFF7C4DDB))
        } else {
            TouchTheme(Color(0xFF29292E), Color(0xFF666670), Color(0xFF8B8B93),
                faceFill = Color(0xFFAA1555), glyph = Color(0xFFF2CBD9))
        }
        "gba" -> TouchTheme(Color(0xFF292730), Color(0xFFD0CFD5), Color(0xFFEEEAF5),
            faceFill = Color(0xFFD0CFD5), glyph = Color(0xFF35303F))
        "snes" -> TouchTheme(Color(0xFF2E2E38), Color(0xFF8C89A6), Color(0xFFDADAE3))
        "genesis" -> TouchTheme(
            Color(0xFF0F0F0F), Color(0xFF262626), Color(0xFFE5E5E5),
            faceFill = Color(0xFF232323), glyph = Color(0xFFEF4444)
        )
        "n64" -> TouchTheme(Color(0xFF3A3A40), Color(0xFF52525B), Color(0xFFE4E4E7))
        "ps1" -> TouchTheme(
            Color(0xFF4B4B53), Color(0xFF6B6B74), Color(0xFFE4E4E7),
            faceFill = Color(0xFF2A2A30), symbolColors = true
        )
        "psp" -> TouchTheme(
            Color(0xFF18181B), Color(0xFF27272A), Color(0xFFD4D4D8),
            faceFill = Color(0xFF1F1F23), symbolColors = true
        )
        "neogeo" -> TouchTheme(
            Color(0xFF16181D), Color(0xFF272A32), Color(0xFFFACC15),
            faceFill = Color(0xFF1E2028), symbolColors = true
        )
        else -> MinimalTheme
    }
}

/**
 * "Konsol renkleri 2": Arcadune-inspired tactile hardware console palettes with high-contrast
 * bezels, warm shell bodies, and vivid jewel button caps per platform.
 */
private fun console2ThemeFor(consoleId: String, romName: String): TouchTheme = when (consoleId) {
    "nes" -> TouchTheme(
        dpad = Color(0xFF1A1B1E), key = Color(0xFF47484F), edge = Color(0xFFEAE8E1),
        faceFill = Color(0xFFD1262E), glyph = Color(0xFFFFFBFB), fillAlpha = 0.96f
    )
    "gb" -> if (romName.substringAfterLast('.', "").lowercase(Locale.ROOT) == "gbc") {
        TouchTheme(
            dpad = Color(0xFF1E1A36), key = Color(0xFF564296), edge = Color(0xFFE5DCFF),
            faceFill = Color(0xFF8B5CF6), glyph = Color(0xFFFFFFFF), fillAlpha = 0.95f
        )
    } else {
        TouchTheme(
            dpad = Color(0xFF1E1F23), key = Color(0xFF6B6C72), edge = Color(0xFFD6D5CD),
            faceFill = Color(0xFF9C165B), glyph = Color(0xFFFFE5F1), fillAlpha = 0.96f
        )
    }
    "gba" -> TouchTheme(
        dpad = Color(0xFF332D4C), key = Color(0xFFD9D6E6), edge = Color(0xFFF5F3FA),
        faceFill = Color(0xFFDCD9EA), glyph = Color(0xFF2D2742), fillAlpha = 0.95f
    )
    "snes" -> TouchTheme(
        dpad = Color(0xFF36353D), key = Color(0xFF7B7792), edge = Color(0xFFE8E7EE),
        fillAlpha = 0.95f
    )
    "genesis" -> TouchTheme(
        dpad = Color(0xFF121318), key = Color(0xFF2A2D36), edge = Color(0xFFCBD5E1),
        faceFill = Color(0xFF1E2028), glyph = Color(0xFFF43F5E), fillAlpha = 0.95f
    )
    "n64" -> TouchTheme(
        dpad = Color(0xFF2B2E36), key = Color(0xFF595D69), edge = Color(0xFFE2E8F0),
        fillAlpha = 0.95f
    )
    "ps1" -> TouchTheme(
        dpad = Color(0xFF3A3C42), key = Color(0xFF6E717A), edge = Color(0xFFE5E7EB),
        faceFill = Color(0xFF272930), symbolColors = true, fillAlpha = 0.95f
    )
    "psp" -> TouchTheme(
        dpad = Color(0xFF12141A), key = Color(0xFF252935), edge = Color(0xFF94A3B8),
        faceFill = Color(0xFF171A23), symbolColors = true, fillAlpha = 0.92f
    )
    "neogeo" -> TouchTheme(
        dpad = Color(0xFF15161B), key = Color(0xFF292B34), edge = Color(0xFFF5B700),
        faceFill = Color(0xFF1C1E26), symbolColors = false, fillAlpha = 0.96f
    )
    else -> ArcadeCabinetSkin
}

private fun touchTuningFor(setting: String) = when (setting) {
    SettingsData.TOUCH_SENS_NORMAL -> TouchTuning(1.3f, 0f, 0.25f, 0.34f, 0.1f, false, 5.dp)
    SettingsData.TOUCH_SENS_MAX -> TouchTuning(1.7f, Float.MAX_VALUE, 0.12f, 0.22f, 0.04f, true, 10.dp)
    else -> TouchTuning(1.5f, 2.4f, 0.18f, 0.28f, 0.07f, true, 8.dp)
}

private fun contrastOn(color: Color) = if (color.luminance() > 0.5f) Color(0xFF111111) else Color.White

internal fun readableTouchGlyph(glyph: Color, fill: Color): Color =
    if (abs(glyph.luminance() - fill.luminance()) < 0.25f) contrastOn(fill) else glyph

internal fun touchUtilityIcon(id: String): ImageVector? = when (id) {
    TouchElementIds.MENU -> Icons.Rounded.Menu
    "hide_touch" -> Icons.Rounded.VisibilityOff
    TouchElementIds.EXIT -> Icons.Rounded.Close
    TouchElementIds.QUICK_SAVE -> Icons.Rounded.Save
    TouchElementIds.QUICK_LOAD -> Icons.Rounded.Restore
    else -> null
}

private val SELECT = TouchKeySpec("SELECT", KeyEvent.KEYCODE_BUTTON_SELECT)
private val START = TouchKeySpec("START", KeyEvent.KEYCODE_BUTTON_START)
private val L1 = TouchKeySpec("L", KeyEvent.KEYCODE_BUTTON_L1)
private val R1 = TouchKeySpec("R", KeyEvent.KEYCODE_BUTTON_R1)

private val Neutral = Color(0xFFE2E8F0)
private val Red = Color(0xFFF87171)
private val Yellow = Color(0xFFFACC15)
private val Blue = Color(0xFF60A5FA)
private val Green = Color(0xFF4ADE80)
private val Pink = Color(0xFFF472B6)

/** B sits lower-left and A upper-right, as on the NES and Game Boy pads. */
private fun twoButtons(low: String, high: String, color: Color) = listOf(
    TouchButton(low, 0.27f, 0.64f, 58.dp, color, KeyEvent.KEYCODE_BUTTON_B),
    TouchButton(high, 0.73f, 0.36f, 58.dp, color, KeyEvent.KEYCODE_BUTTON_A)
)

/** Game Boy family face buttons share the same larger, staggered pair. */
private fun handheldButtons(color: Color) = listOf(
    TouchButton("B", 0.30f, 0.77f, 62.5.dp, color, KeyEvent.KEYCODE_BUTTON_B),
    TouchButton("A", 0.70f, 0.23f, 62.5.dp, color, KeyEvent.KEYCODE_BUTTON_A)
)

/** RetroPad diamond: X top, Y left, A right, B bottom. */
private fun diamond(
    top: String, topColor: Color,
    left: String, leftColor: Color,
    right: String, rightColor: Color,
    bottom: String, bottomColor: Color
) = listOf(
    TouchButton(top, 0.5f, 0.18f, 52.dp, topColor, KeyEvent.KEYCODE_BUTTON_X),
    TouchButton(left, 0.18f, 0.5f, 52.dp, leftColor, KeyEvent.KEYCODE_BUTTON_Y),
    TouchButton(right, 0.82f, 0.5f, 52.dp, rightColor, KeyEvent.KEYCODE_BUTTON_A),
    TouchButton(bottom, 0.5f, 0.82f, 52.dp, bottomColor, KeyEvent.KEYCODE_BUTTON_B)
)

/** Arcadune-inspired ergonomic curved 4-button Neo Geo / Arcade thumb-arc. */
private fun arcadeFourArc() = listOf(
    TouchButton("A", 0.14f, 0.72f, 52.dp, Red, KeyEvent.KEYCODE_BUTTON_B),
    TouchButton("B", 0.38f, 0.44f, 52.dp, Yellow, KeyEvent.KEYCODE_BUTTON_A),
    TouchButton("C", 0.64f, 0.28f, 52.dp, Green, KeyEvent.KEYCODE_BUTTON_Y),
    TouchButton("D", 0.88f, 0.34f, 52.dp, Blue, KeyEvent.KEYCODE_BUTTON_X)
)

/** Arcadune-inspired slanted 6-button Capcom / Fighter 2x3 cabinet layout. */
private fun arcadeSixSlanted() = listOf(
    TouchButton("LP", 0.22f, 0.24f, 46.dp, Blue, KeyEvent.KEYCODE_BUTTON_Y),
    TouchButton("MP", 0.52f, 0.16f, 46.dp, Yellow, KeyEvent.KEYCODE_BUTTON_X),
    TouchButton("HP", 0.82f, 0.22f, 46.dp, Red, KeyEvent.KEYCODE_BUTTON_L1),
    TouchButton("LK", 0.18f, 0.74f, 48.dp, Green, KeyEvent.KEYCODE_BUTTON_B),
    TouchButton("MK", 0.48f, 0.66f, 48.dp, Yellow, KeyEvent.KEYCODE_BUTTON_A),
    TouchButton("HK", 0.78f, 0.72f, 48.dp, Red, KeyEvent.KEYCODE_BUTTON_R1)
)

/** Ergonomic radial thumb-arc for 4-button consoles when Radial preset is chosen. */
private fun radialFourButtons(
    top: String, topColor: Color,
    left: String, leftColor: Color,
    right: String, rightColor: Color,
    bottom: String, bottomColor: Color
) = listOf(
    TouchButton(left, 0.16f, 0.68f, 52.dp, leftColor, KeyEvent.KEYCODE_BUTTON_Y),
    TouchButton(bottom, 0.42f, 0.84f, 54.dp, bottomColor, KeyEvent.KEYCODE_BUTTON_B),
    TouchButton(right, 0.76f, 0.56f, 54.dp, rightColor, KeyEvent.KEYCODE_BUTTON_A),
    TouchButton(top, 0.56f, 0.20f, 50.dp, topColor, KeyEvent.KEYCODE_BUTTON_X)
)

internal fun consoleKeyLabels(console: String, rom: String, digital: Boolean): Map<Int, String> {
    val layout = touchLayoutFor(console, rom, if (digital) TouchLayoutProfiles.DIGITAL else "")
    return buildMap {
        layout.face.filter { it.key != 0 }.forEach {
            put(it.key, when (it.label) {
                PS_CROSS -> "×"
                PS_TRIANGLE -> "△"
                PS_CIRCLE -> "○"
                PS_SQUARE -> "□"
                else -> it.label
            })
        }
        (layout.left + layout.right + layout.center).forEach { put(it.key, it.label) }
        if (console == "genesis" && rom.endsWith(".sms", true)) put(KeyEvent.KEYCODE_BUTTON_START, "PAUSE")
    }
}

private fun touchLayoutFor(consoleId: String, romName: String, profile: String = ""): TouchLayout {
    val ext = romName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val useRadial = profile == SettingsData.TOUCH_PRESET_RADIAL
    return when (consoleId) {
        "nes" -> TouchLayout(twoButtons("B", "A", Red), 168.dp, 116.dp)
        "gb" -> TouchLayout(handheldButtons(Pink), 168.dp, 116.dp)
        "gba" -> TouchLayout(
            handheldButtons(Blue), 168.dp, 116.dp, left = listOf(L1), right = listOf(R1)
        )
        "snes" -> TouchLayout(
            if (useRadial) radialFourButtons("X", Blue, "Y", Green, "A", Red, "B", Yellow)
            else diamond("X", Blue, "Y", Green, "A", Red, "B", Yellow),
            168.dp, 160.dp,
            left = listOf(L1), right = listOf(R1)
        )
        // Master System and Game Gear only have buttons 1 and 2 plus Pause/Start.
        "genesis" -> if (ext == "sms" || ext == "gg" || ext == "sg") {
            TouchLayout(twoButtons("1", "2", Neutral), 168.dp, 116.dp, center = listOf(START))
        } else {
            TouchLayout(
                listOf(
                    TouchButton("X", 0.2f, 0.16f, 42.dp, Neutral, KeyEvent.KEYCODE_BUTTON_L1),
                    TouchButton("Y", 0.5f, 0.16f, 42.dp, Neutral, KeyEvent.KEYCODE_BUTTON_X),
                    TouchButton("Z", 0.8f, 0.16f, 42.dp, Neutral, KeyEvent.KEYCODE_BUTTON_R1),
                    TouchButton("A", 0.17f, 0.68f, 54.dp, Neutral, KeyEvent.KEYCODE_BUTTON_Y),
                    TouchButton("B", 0.5f, 0.68f, 54.dp, Neutral, KeyEvent.KEYCODE_BUTTON_B),
                    TouchButton("C", 0.83f, 0.68f, 54.dp, Neutral, KeyEvent.KEYCODE_BUTTON_A)
                ).filter { profile != TouchLayoutProfiles.THREE_BUTTON || it.label in setOf("A", "B", "C") },
                216.dp, 140.dp,
                center = if (profile == TouchLayoutProfiles.THREE_BUTTON) listOf(START)
                    else listOf(TouchKeySpec("MODE", KeyEvent.KEYCODE_BUTTON_SELECT), START)
            )
        }
        // Mupen64Plus reads the right stick as the C buttons.
        "n64" -> TouchLayout(
            listOf(
                TouchButton("A", 0.40f, 0.82f, 56.dp, Blue, KeyEvent.KEYCODE_BUTTON_B),
                TouchButton("B", 0.13f, 0.45f, 48.dp, Green, KeyEvent.KEYCODE_BUTTON_Y),
                TouchButton("C▲", 0.74f, 0.14f, 36.dp, Yellow, axis = Offset(0f, -1f)),
                TouchButton("C◀", 0.58f, 0.4f, 36.dp, Yellow, axis = Offset(-1f, 0f)),
                TouchButton("C▶", 0.9f, 0.4f, 36.dp, Yellow, axis = Offset(1f, 0f)),
                TouchButton("C▼", 0.74f, 0.66f, 36.dp, Yellow, axis = Offset(0f, 1f))
            ),
            216.dp, 176.dp,
            left = listOf(TouchKeySpec("Z", KeyEvent.KEYCODE_BUTTON_L2), L1),
            right = listOf(R1),
            center = listOf(START),
            analog = true
        )
        "ps1" -> TouchLayout(
            if (useRadial) radialFourButtons(PS_TRIANGLE, Green, PS_SQUARE, Pink, PS_CIRCLE, Red, PS_CROSS, Blue)
            else diamond(PS_TRIANGLE, Green, PS_SQUARE, Pink, PS_CIRCLE, Red, PS_CROSS, Blue),
            168.dp, 160.dp,
            left = buildList {
                add(TouchKeySpec("L2", KeyEvent.KEYCODE_BUTTON_L2))
                add(TouchKeySpec("L1", KeyEvent.KEYCODE_BUTTON_L1))
                if (profile != TouchLayoutProfiles.DIGITAL) add(TouchKeySpec("L3", KeyEvent.KEYCODE_BUTTON_THUMBL))
            },
            right = buildList {
                add(TouchKeySpec("R1", KeyEvent.KEYCODE_BUTTON_R1))
                add(TouchKeySpec("R2", KeyEvent.KEYCODE_BUTTON_R2))
                if (profile != TouchLayoutProfiles.DIGITAL) add(TouchKeySpec("R3", KeyEvent.KEYCODE_BUTTON_THUMBR))
            },
            analog = profile != TouchLayoutProfiles.DIGITAL
        )
        "psp" -> TouchLayout(
            if (useRadial) radialFourButtons(PS_TRIANGLE, Green, PS_SQUARE, Pink, PS_CIRCLE, Red, PS_CROSS, Blue)
            else diamond(PS_TRIANGLE, Green, PS_SQUARE, Pink, PS_CIRCLE, Red, PS_CROSS, Blue),
            168.dp, 160.dp,
            left = listOf(L1), right = listOf(R1),
            analog = true
        )
        "neogeo" -> TouchLayout(
            face = arcadeFourArc(),
            faceWidth = 224.dp,
            faceHeight = 152.dp,
            center = listOf(TouchKeySpec("COIN", KeyEvent.KEYCODE_BUTTON_SELECT), START),
            analog = true,
            dpad = false
        )
        "generic" -> TouchLayout(
            diamond("X", Neutral, "Y", Neutral, "A", Neutral, "B", Neutral), 160.dp, 160.dp
        )
        else -> TouchLayout(
            diamond("X", Neutral, "Y", Neutral, "A", Neutral, "B", Neutral), 160.dp, 160.dp,
            left = listOf(TouchKeySpec("L2", KeyEvent.KEYCODE_BUTTON_L2), TouchKeySpec("L1", KeyEvent.KEYCODE_BUTTON_L1)),
            right = listOf(TouchKeySpec("R1", KeyEvent.KEYCODE_BUTTON_R1), TouchKeySpec("R2", KeyEvent.KEYCODE_BUTTON_R2))
        )
    }
}

class PortraitStage(val panelHeight: Dp, val tint: Color)

private fun shellColor(id: String, romName: String, themeSetting: String = SettingsData.TOUCH_THEME_CONSOLE): Color {
    if (themeSetting == SettingsData.TOUCH_THEME_CONSOLE2) {
        return when (id) {
            "nes" -> Color(0xFFCDCBC2)
            "snes" -> Color(0xFF8D8D8E)
            "gb" -> if (romName.endsWith(".gbc", true)) Color(0xFF4D3D7B) else Color(0xFF8B8B89)
            "gba" -> Color(0xFF4B436C)
            "n64" -> Color(0xFF6F7071)
            "ps1" -> Color(0xFF8D8D8D)
            "psp" -> Color(0xFF1B1E26)
            "genesis" -> Color(0xFF20222A)
            "neogeo" -> Color(0xFF19181F)
            else -> Color(0xFF3A3E4A)
        }
    }
    return when (id) {
        "nes" -> Color(0xFFABA9A2)
        "snes" -> Color(0xFFC7C6D0)
        "gb" -> if (romName.endsWith(".gbc", true)) Color(0xFF654896) else Color(0xFFBDBDB2)
        "gba" -> Color(0xFF62538E)
        "n64" -> Color(0xFF979BA6)
        "ps1" -> Color(0xFFA8ACB3)
        "psp" -> Color(0xFF333941)
        "genesis" -> Color(0xFF35363C)
        "neogeo" -> Color(0xFF1C1E24)
        else -> Color(0xFF444854)
    }
}

fun portraitStageFor(consoleId: String, romName: String, height: Dp, fraction: Float): PortraitStage =
    PortraitStage(height * fraction.coerceIn(0.30f, 0.58f), shellColor(consoleId, romName))

fun touchScreenAspect(consoleId: String, romName: String): Float =
    when (consoleId) {
        "gb" -> 160f / 144f
        "gba" -> 1.5f
        "psp" -> 480f / 272f
        "genesis" -> if (romName.endsWith(".gg", true)) 160f / 144f else 4f / 3f
        else -> 4f / 3f
    }

internal fun touchControlsVisible(overlayVisible: Boolean, padPresent: Boolean, touchForced: Boolean): Boolean =
    overlayVisible && (!padPresent || touchForced)

fun touchLandscapeInset(consoleId: String, romName: String, themeSetting: String): Float =
    if (themeSetting != SettingsData.TOUCH_THEME_MINIMAL &&
        (consoleId in setOf("gb", "gba", "n64", "ps1", "psp") ||
            (consoleId == "genesis" && romName.endsWith(".gg", true)))) 0.20f else 0f

private fun touchScaleFor(sizeSetting: String) = when (sizeSetting) {
    SettingsData.TOUCH_SIZE_SMALL -> 0.85f
    SettingsData.TOUCH_SIZE_LARGE -> 1.15f
    SettingsData.TOUCH_SIZE_XLARGE -> 1.3f
    else -> 1f
}

private fun touchAlphaFor(opacitySetting: String) = when (opacitySetting) {
    SettingsData.TOUCH_OPACITY_LOW -> 0.45f
    SettingsData.TOUCH_OPACITY_HIGH -> 1f
    else -> 0.75f
}

/** Drag/selection hooks shared by the studio diagram and the phone pad's input-free editor. */
data class TouchPadEdit(
    val selected: String? = null,
    val accent: Color = Color.White,
    val onSelect: (String) -> Unit = {},
    val onDragStart: (String) -> Unit = onSelect,
    val onDrag: (id: String, dxDp: Float, dyDp: Float) -> Unit = { _, _, _ -> },
    val onDragEnd: (id: String) -> Unit = {}
)

/**
 * Drag-to-move for the studio diagram; the selected element gets a highlight ring.
 * The gesture key stays on [id] because selecting or dragging recomposes while the finger is down.
 */
@Composable
private fun Modifier.editableElement(id: String, edit: TouchPadEdit?): Modifier {
    if (edit == null) return this
    val current by rememberUpdatedState(edit)
    return pointerInput(id) {
        detectDragGestures(
            onDragStart = { current.onDragStart(id) },
            onDrag = { change, drag ->
                change.consume()
                current.onDrag(id, drag.x / density, drag.y / density)
            },
            onDragEnd = { current.onDragEnd(id) },
            onDragCancel = { current.onDragEnd(id) }
        )
    }.pointerInput(id) {
        detectTapGestures { current.onSelect(id) }
    }.then(
        if (edit.selected == id) Modifier.border(1.5.dp, edit.accent, RoundedCornerShape(10.dp))
        else Modifier
    )
}

/** Remote surfaces never inherit game-overlay placement, mirroring, opacity or tuning preferences. */
enum class TouchControlSurface { GAME_OVERLAY, REMOTE_GAME, REMOTE_NAVIGATION }

/** Per-console on-screen pad; it shrinks to fit narrow screens and stacks the stick in portrait. */
@Composable
fun TouchControlsOverlay(
    view: android.view.View,
    consoleId: String,
    romName: String,
    sizeSetting: String,
    opacitySetting: String,
    haptics: Boolean,
    hapticsRelease: Boolean = false,
    themeSetting: String,
    sensitivitySetting: String,
    onKey: (Int, Int) -> Unit,
    onMotion: (Int, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    preset: String = SettingsData.TOUCH_PRESET_CLASSIC,
    portrait: Boolean,
    custom: TouchOrientationLayout,
    onMenu: () -> Unit,
    onExit: (() -> Unit)?,
    onQuickSave: (() -> Unit)? = null,
    onQuickLoad: (() -> Unit)? = null,
    onHideTouch: (() -> Unit)? = null,
    speed: Int = 1,
    onCycleSpeed: (() -> Unit)? = null,
    surface: TouchControlSurface = TouchControlSurface.GAME_OVERLAY,
    remoteEdit: TouchPadEdit? = null,
    remoteInputEnabled: Boolean = true,
    remoteFloatingDpad: Boolean = true,
    localFloatingDpad: Boolean = false,
    ps1Digital: Boolean = true
) {
    val tuning = remember(sensitivitySetting) { touchTuningFor(sensitivitySetting) }
    val host = LocalView.current
    val pressEnabled by rememberUpdatedState(haptics)
    val releaseEnabled by rememberUpdatedState(haptics && hapticsRelease)
    val vibrator = remember(host) {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            host.context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else {
            host.context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        }
    }
    val press = {
        if (pressEnabled) {
            val played = surface != TouchControlSurface.GAME_OVERLAY && runCatching {
                if (vibrator?.hasVibrator() == true) {
                    vibrator.vibrate(android.os.VibrationEffect.createOneShot(15, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                    true
                } else false
            }.getOrDefault(false)
            if (!played) host.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        Unit
    }
    val release = { if (releaseEnabled) host.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); Unit }
    if (surface != TouchControlSurface.GAME_OVERLAY) {
        RemoteControlDeck(consoleId, romName, surface == TouchControlSurface.REMOTE_NAVIGATION,
            themeSetting, view, modifier, press, release, onKey, onMotion, custom, remoteEdit,
            sensitivitySetting, remoteInputEnabled, remoteFloatingDpad)
        return
    }
    DisposableEffect(host) {
        var context = host.context
        while (context is ContextWrapper && context !is RetroPlayerActivity) context = context.baseContext
        val player = context as? RetroPlayerActivity
        player?.touchPointerDispatch(true)
        onDispose { player?.touchPointerDispatch(false) }
    }
    val playerLayout = custom.forPlayer(consoleId, ps1Digital)
    ControlDeck(consoleId, romName, preset, sizeSetting, opacitySetting, themeSetting, portrait,
        playerLayout, modifier, null, view, tuning, press, release, onKey, onMotion, onMenu, onExit,
        onQuickSave, onQuickLoad, onHideTouch, localFloatingDpad, speed, onCycleSpeed)
}

@Composable
private fun HoldTouchButton(
    icon: ImageVector, description: String, theme: TouchTheme,
    onStart: () -> Unit, onEnd: () -> Unit, portrait: Boolean,
    width: Dp, height: Dp, modifier: Modifier = Modifier, depth: Boolean = false
) {
    var down by remember { mutableStateOf(false) }
    val currentStart by rememberUpdatedState(onStart)
    val currentEnd by rememberUpdatedState(onEnd)
    Box(
        modifier
            .size(width, height)
            .semantics { contentDescription = description }
            .pointerInput(portrait, width, height) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    down = true
                    val end = currentEnd
                    try {
                        currentStart()
                        waitForUpOrCancellation()
                    } finally {
                        down = false
                        end()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        PreviewKey(TouchKeySpec("", 0), width, height, RoundedCornerShape(50), theme, down, depth, icon = icon)
    }
}

/** The studio uses an empty profile for dual analog. Keep that convention out of the player default. */
internal fun TouchOrientationLayout.forPlayer(consoleId: String, ps1Digital: Boolean = true): TouchOrientationLayout {
    if (consoleId != "ps1") return this
    val active = if (ps1Digital) TouchLayoutProfiles.DIGITAL else ""
    return if (profile == active) this else copy(profile = active)
}

/** Parts the console pad actually draws, so the studio does not list invisible elements. */
fun touchPadElementIds(
    consoleId: String, romName: String, enabledButtons: Set<String> = emptySet(),
    profile: String = if (consoleId == "ps1") TouchLayoutProfiles.DIGITAL else ""
): Set<String> {
    val layout = touchLayoutFor(consoleId, romName, profile)
    return buildSet {
        add(TouchElementIds.SCREEN)
        addAll(enabledButtons.intersect(TouchElementIds.OPTIONAL) - TouchElementIds.FAST_FORWARD)
        if (layout.dpad) add(TouchElementIds.DPAD)
        add(TouchElementIds.FACE)
        add(TouchElementIds.CENTER)
        add(TouchElementIds.MENU)
        add(TouchElementIds.EXIT)
        (layout.left + layout.right + layout.center).forEach { add(TouchElementIds.key(it.label)) }
        if (consoleId in setOf("ps1", "generic") && layout.analog) add(TouchElementIds.RIGHT_STICK)
        if (layout.analog) add(TouchElementIds.STICK)
        if (layout.left.isNotEmpty()) add(TouchElementIds.LEFT)
        if (layout.right.isNotEmpty()) add(TouchElementIds.RIGHT)
        layout.face.forEach { add(TouchElementIds.face(it.label)) }
    }
}

internal fun touchPadGroups(consoleId: String, romName: String, profile: String = ""): Map<String, String> {
    val layout = touchLayoutFor(consoleId, romName, profile)
    return buildMap {
        layout.face.forEach { put(TouchElementIds.face(it.label), TouchElementIds.FACE) }
        layout.center.forEach { put(TouchElementIds.key(it.label), TouchElementIds.CENTER) }
        layout.left.forEach { put(TouchElementIds.key(it.label), TouchElementIds.LEFT) }
        layout.right.forEach { put(TouchElementIds.key(it.label), TouchElementIds.RIGHT) }
    }
}

/** Scales a logical player viewport into either gallery thumbnails or the interactive editor. */
@Composable
fun TouchPadPreview(
    consoleId: String, romName: String, preset: String, sizeSetting: String,
    opacitySetting: String, themeSetting: String, modifier: Modifier = Modifier,
    portrait: Boolean = false, custom: TouchOrientationLayout = TouchOrientationLayout(),
    edit: TouchPadEdit? = null,
    sensitivity: String = SettingsData.TOUCH_SENS_HIGH
) {
    val config = LocalConfiguration.current
    val logicalWidth = if (portrait) minOf(config.screenWidthDp, config.screenHeightDp)
        else maxOf(config.screenWidthDp, config.screenHeightDp)
    BoxWithConstraints(modifier) {
        if (maxWidth <= 0.dp || maxHeight <= 0.dp) return@BoxWithConstraints
        val fit = maxWidth / logicalWidth.coerceAtLeast(1).dp
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * fit, density.fontScale)) {
            ControlDeck(consoleId, romName, preset, sizeSetting, opacitySetting, themeSetting, portrait,
                custom, Modifier.fillMaxSize(), edit, tuning = remember(sensitivity) { touchTuningFor(sensitivity) })
        }
    }
}

internal data class RemotePadRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    val cx: Float get() = x + width / 2f
    val cy: Float get() = y + height / 2f
}

internal data class RemotePadGeometry(
    val direction: RemotePadRect?, val face: RemotePadRect, val faceScale: Float,
    val stick: RemotePadRect?, val rightStick: RemotePadRect?,
    val leftKeys: List<RemotePadRect>, val rightKeys: List<RemotePadRect>, val centerKeys: List<RemotePadRect>,
    val menu: RemotePadRect? = null
)

/** Dp-only policy: shoulders/footer have their own rows, sticks their own lanes; no emulator rails. */
internal fun remotePadGeometry(
    width: Float, height: Float, faceWidth: Float, faceHeight: Float, analog: Boolean,
    rightAnalog: Boolean = false, stickAbove: Boolean = false,
    leftKeys: Int = 0, rightKeys: Int = 0, centerKeys: Int = 2, utilities: Boolean = false,
    dpad: Boolean = true
): RemotePadGeometry {
    val edge = 4f
    val gap = 4f
    val lane = (width - edge * 2 - gap) / 2f
    val keyH = minOf(48f, height * 0.20f)
    val shoulders = leftKeys > 0 || rightKeys > 0
    // Reserve a centre pocket in the top row for the menu button.
    // Shoulders occupy only the outer pockets, even on narrow Sony layouts (no second cramped row).
    val utilityW = minOf(48f, (width - edge * 2) / 3f)
    val reservedHalf = if (utilities) utilityW / 2f + gap else gap / 2f
    val shoulderLane = width / 2f - reservedHalf - edge
    val bodyY = edge + if (shoulders || utilities) keyH + gap else 0f
    val bodyH = height - edge - keyH - gap - bodyY
    val left = RemotePadRect(edge, bodyY, lane, bodyH)
    val right = RemotePadRect(edge + lane + gap, bodyY, lane, bodyH)
    fun centered(zone: RemotePadRect, w: Float, h: Float) =
        RemotePadRect(zone.cx - w / 2f, zone.cy - h / 2f, w, h)
    fun split(zone: RemotePadRect, outer: Boolean): Pair<RemotePadRect, RemotePadRect> {
        if (width < height) {
            val upperH = (zone.height - gap) * 0.62f
            return RemotePadRect(zone.x, zone.y, zone.width, upperH) to
                RemotePadRect(zone.x, zone.y + upperH + gap, zone.width, zone.height - upperH - gap)
        }
        val mainW = (zone.width - gap) * 0.64f
        val stickW = zone.width - gap - mainW
        return if (outer) RemotePadRect(zone.x, zone.y, mainW, zone.height) to
            RemotePadRect(zone.x + mainW + gap, zone.y, stickW, zone.height)
        else RemotePadRect(zone.x + stickW + gap, zone.y, mainW, zone.height) to
            RemotePadRect(zone.x, zone.y, stickW, zone.height)
    }
    val (directionZone, stickZone) = when {
        !dpad && analog -> null to left
        analog -> split(left, true)
        else -> left to null
    }
    val (faceZone, rightStickZone) = if (rightAnalog) split(right, false) else right to null
    val dirZone = if (dpad && stickAbove && stickZone != null) stickZone else directionZone
    val analogZone = if (dpad && stickAbove) directionZone else stickZone
    val dirTarget = dirZone?.let { minOf(198f, it.width, it.height) } ?: 0f
    fun stickIn(zone: RemotePadRect?, primary: Boolean = false): RemotePadRect? = zone?.let {
        if (primary) {
            val d = minOf(164f, it.width, it.height)
            centered(it, d, d)
        } else {
            val d = minOf(104f, it.width, it.height)
            RemotePadRect(it.cx - d / 2f, it.y + it.height - d, d, d)
        }
    }
    val scale = minOf(1.5f, faceZone.width / faceWidth, faceZone.height / faceHeight)
    fun keys(count: Int, zone: RemotePadRect): List<RemotePadRect> {
        if (count == 0) return emptyList()
        val kw = minOf(88f, (zone.width - gap * (count - 1)) / count)
        val total = kw * count + gap * (count - 1)
        return List(count) { i -> RemotePadRect(zone.cx - total / 2f + i * (kw + gap), zone.y, kw, keyH) }
    }
    return RemotePadGeometry(dirZone?.let { centered(it, dirTarget, dirTarget) },
        centered(faceZone, faceWidth * scale, faceHeight * scale), scale,
        if (analog) stickIn(analogZone, primary = !dpad) else null, stickIn(rightStickZone),
        keys(leftKeys, RemotePadRect(edge, edge, shoulderLane, keyH)),
        keys(rightKeys, RemotePadRect(width - edge - shoulderLane, edge, shoulderLane, keyH)),
        keys(centerKeys, RemotePadRect(edge, height - edge - keyH, width - edge * 2, keyH)),
        if (utilities) RemotePadRect(width / 2f - utilityW / 2f, edge, utilityW, keyH) else null)
}

private fun navigationLayout(confirm: String = "", back: String = "") = TouchLayout(
    // Physical Android/HID A confirms, B goes back. Gameplay keeps the RetroPad diamond unchanged.
    listOf(TouchButton("Y", 0.5f, 0.18f, 52.dp, Yellow, KeyEvent.KEYCODE_BUTTON_Y),
        TouchButton("X", 0.18f, 0.5f, 52.dp, Blue, KeyEvent.KEYCODE_BUTTON_X),
        TouchButton("B", 0.82f, 0.5f, 52.dp, Red, KeyEvent.KEYCODE_BUTTON_B, hint = back),
        TouchButton("A", 0.5f, 0.82f, 52.dp, Green, KeyEvent.KEYCODE_BUTTON_A, hint = confirm)),
    160.dp, 160.dp
)

internal fun remoteFaceMappings(consoleId: String, romName: String, navigation: Boolean): Map<String, Int> =
    (if (navigation) navigationLayout() else touchLayoutFor(consoleId, romName)).face.associate { it.label to it.key }

/** Reconcile independent touch sources before sending a physical key edge. */
internal class RemotePadKeySources {
    private val sources = mutableMapOf<String, Set<Int>>()
    private var closed = false
    fun held(source: String): Set<Int> = sources[source].orEmpty()
    fun update(source: String, next: Set<Int>): Pair<Set<Int>, Set<Int>> {
        if (closed) return emptySet<Int>() to emptySet()
        val before = sources.values.flatten().toSet()
        if (next.isEmpty()) sources.remove(source) else sources[source] = next
        val after = sources.values.flatten().toSet()
        return (before - after) to (after - before)
    }
    fun releaseAll(): Set<Int> {
        val held = sources.values.flatten().toSet()
        sources.clear()
        return held
    }
    fun close(): Set<Int> {
        closed = true
        return releaseAll()
    }
}

internal fun remoteUtilityKeys(id: String): Set<Int> = when (id) {
    TouchElementIds.MENU -> setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START)
    else -> emptySet()
}

/** Clamp the entire target, including its scaled hit area, not merely its centre. */
internal fun remotePadPlacement(
    rect: RemotePadRect, pref: TouchElementPref, width: Float, height: Float, scale: Float = 1f
): RemotePadRect {
    val clean = TouchOrientationLayout(elements = mapOf("dpad" to pref)).forPhonePad().pref("dpad")
    val fit = minOf(clean.scale * scale, width / rect.width, height / rect.height)
    val w = minOf(width, rect.width * fit)
    val h = minOf(height, rect.height * fit)
    return RemotePadRect((rect.cx + clean.dx - w / 2f).coerceIn(0f, width - w),
        (rect.cy + clean.dy - h / 2f).coerceIn(0f, height - h), w, h)
}

private fun remoteLayout(consoleId: String, romName: String, navigation: Boolean,
    confirm: String = "", back: String = ""): TouchLayout {
    val base = if (navigation) navigationLayout(confirm, back) else touchLayoutFor(consoleId, romName)
    return TouchLayout(base.face.map { button ->
        val size = if (button.axis != null) button.size else maxOf(52.dp, button.size)
        TouchButton(button.label, button.x, button.y, size, button.color,
            button.key, button.axis, button.additionalKeys, button.hint)
    }, base.faceWidth, base.faceHeight, base.left, base.right, base.center, base.analog, base.dpad)
}

private fun remoteUnion(rects: Collection<RemotePadRect>): RemotePadRect {
    val x = rects.minOf { it.x }
    val y = rects.minOf { it.y }
    return RemotePadRect(x, y, rects.maxOf { it.x + it.width } - x, rects.maxOf { it.y + it.height } - y)
}

private const val REMOTE_FACE_HIT_SCALE = 1.06f
private const val REMOTE_FACE_HIT_PADDING = 4f

private fun remoteFaceTargets(layout: TouchLayout): Map<String, RemotePadRect> {
    val caps = layout.face.associate { button ->
        val d = button.size.value * REMOTE_FACE_HIT_SCALE + REMOTE_FACE_HIT_PADDING
        TouchElementIds.face(button.label) to RemotePadRect(
            layout.faceWidth.value * button.x - d / 2f,
            layout.faceHeight.value * button.y - d / 2f, d, d)
    }
    val rects = caps.values.toList()
    // Keep the existing thumb arc while fitting the hit targets of tight diamonds and rows.
    val scale = rects.indices.fold(1f) { limit, index ->
        rects.drop(index + 1).fold(limit) { pairLimit, b ->
            val a = rects[index]
            val distance = maxOf(abs(a.cx - b.cx), abs(a.cy - b.cy))
            minOf(pairLimit, (distance - 2f) / ((a.width + b.width) / 2f))
        }
    }
    return caps.mapValues { (_, rect) ->
        val d = rect.width * scale
        RemotePadRect(rect.cx - d / 2f, rect.cy - d / 2f, d, d)
    }
}

private fun remoteGroupScales(
    groups: Map<String, RemotePadRect>, width: Float, height: Float, requested: Float
): Map<String, Float> {
    if (requested <= 1f) return groups.mapValues { requested }
    val scales = groups.mapValues { (_, rect) ->
        minOf(requested, 2f * minOf(rect.cx, width - rect.cx) / rect.width,
            2f * minOf(rect.cy, height - rect.cy) / rect.height).coerceAtLeast(1f)
    }.toMutableMap()
    val entries = groups.entries.toList()
    entries.forEachIndexed { index, (id, a) ->
        entries.drop(index + 1).forEach { (otherId, b) ->
            // Use whichever axis leaves more room. Preserve part of the stock gutter for rounding.
            val x = (abs(a.cx - b.cx) - 2f) / ((a.width + b.width) / 2f)
            val y = (abs(a.cy - b.cy) - 2f) / ((a.height + b.height) / 2f)
            val limit = maxOf(1f, x, y)
            scales[id] = minOf(scales.getValue(id), limit)
            scales[otherId] = minOf(scales.getValue(otherId), limit)
        }
    }
    return scales
}

internal fun remotePadBounds(
    consoleId: String, romName: String, navigation: Boolean, width: Float, height: Float,
    custom: TouchOrientationLayout = TouchOrientationLayout()
): Map<String, RemotePadRect> = remotePadBounds(remoteLayout(consoleId, romName, navigation),
    consoleId, navigation, width, height, custom)

/** Rebase from the visible position so a saved offset clamped after rotation can still be dragged. */
internal fun remotePadMove(
    consoleId: String, romName: String, navigation: Boolean, width: Float, height: Float,
    custom: TouchOrientationLayout, id: String, dx: Float, dy: Float
): TouchOrientationLayout {
    val pref = custom.pref(id)
    val anchored = custom.copy(elements = custom.elements + (id to pref.copy(dx = 0f, dy = 0f)))
    val anchor = remotePadBounds(consoleId, romName, navigation, width, height, anchored)[id] ?: return custom
    val visible = remotePadBounds(consoleId, romName, navigation, width, height, custom).getValue(id)
    val moved = pref.copy(dx = visible.cx + dx - anchor.cx, dy = visible.cy + dy - anchor.cy)
    val candidate = custom.copy(elements = custom.elements + (id to moved)).forPhonePad()
    val clamped = remotePadBounds(consoleId, romName, navigation, width, height, candidate).getValue(id)
    return candidate.copy(elements = candidate.elements +
        (id to moved.copy(dx = clamped.cx - anchor.cx, dy = clamped.cy - anchor.cy))).forPhonePad()
}

/** Same policy drives gameplay, the live editor and the bounds regression tests. */
private fun remotePadBounds(
    layout: TouchLayout, consoleId: String, navigation: Boolean, width: Float, height: Float,
    custom: TouchOrientationLayout
): Map<String, RemotePadRect> {
    val faceTargets = remoteFaceTargets(layout)
    val faceBounds = remoteUnion(faceTargets.values)
    val g = remotePadGeometry(width, height, faceBounds.width, faceBounds.height, layout.analog,
        !navigation && consoleId == "ps1" && layout.analog, consoleId == "n64",
        layout.left.size, layout.right.size, layout.center.size, utilities = !navigation, dpad = layout.dpad)
    val prefs = custom.forPhonePad()
    val singles = listOfNotNull(
        g.direction?.let { TouchElementIds.DPAD to it },
        g.stick?.let { TouchElementIds.STICK to it },
        g.rightStick?.let { TouchElementIds.RIGHT_STICK to it },
        g.menu?.let { TouchElementIds.MENU to it }
    ).toMap()
    fun keyTargets(specs: List<TouchKeySpec>, rects: List<RemotePadRect>) =
        specs.zip(rects).associate { (spec, rect) -> TouchElementIds.key(spec.label) to rect }
    val groups = mapOf(
        TouchElementIds.FACE to faceTargets.mapValues { (_, rect) ->
            RemotePadRect(g.face.x + (rect.x - faceBounds.x) * g.faceScale,
                g.face.y + (rect.y - faceBounds.y) * g.faceScale,
                rect.width * g.faceScale, rect.height * g.faceScale)
        },
        TouchElementIds.LEFT to keyTargets(layout.left, g.leftKeys),
        TouchElementIds.RIGHT to keyTargets(layout.right, g.rightKeys),
        TouchElementIds.CENTER to keyTargets(layout.center, g.centerKeys)
    ).filterValues { it.isNotEmpty() }
    val groupBounds = groups.mapValues { (_, children) -> remoteUnion(children.values) }
    val placed = buildMap {
        singles.forEach { (id, rect) ->
            put(id, mapOf(id to remotePadPlacement(rect, prefs.pref(id), width, height)))
        }
        groups.forEach { (id, children) ->
            val original = groupBounds.getValue(id)
            val moved = remotePadPlacement(original, prefs.pref(id), width, height)
            val scale = moved.width / original.width
            put(id, children.mapValues { (child, rect) ->
                val transformed = RemotePadRect(moved.x + (rect.x - original.x) * scale,
                    moved.y + (rect.y - original.y) * scale, rect.width * scale, rect.height * scale)
                remotePadPlacement(transformed, prefs.pref(child), width, height)
            })
        }
    }
    val placedBounds = placed.mapValues { (_, children) -> remoteUnion(children.values) }
    val stockScales = remoteGroupScales(singles + groupBounds, width, height, prefs.buttonScale)
    val editedScales = remoteGroupScales(placedBounds, width, height, prefs.buttonScale)
    return buildMap {
        placed.forEach { (id, children) ->
            val bounds = placedBounds.getValue(id)
            val scale = minOf(stockScales.getValue(id), editedScales.getValue(id))
            val scaled = if (scale == 1f) children else children.mapValues { (_, rect) ->
                RemotePadRect(bounds.cx + (rect.x - bounds.cx) * scale, bounds.cy + (rect.y - bounds.cy) * scale,
                    rect.width * scale, rect.height * scale)
            }
            putAll(scaled)
            if (id in groups) put(id, remoteUnion(scaled.values))
        }
    }
}

@Composable
private fun RemoteControlDeck(
    consoleId: String, romName: String, navigation: Boolean, themeSetting: String,
    view: android.view.View, modifier: Modifier,
    buzz: () -> Unit, release: () -> Unit, onKey: (Int, Int) -> Unit, onMotion: (Int, Float, Float) -> Unit,
    custom: TouchOrientationLayout, edit: TouchPadEdit?, sensitivity: String, inputEnabled: Boolean,
    floatingDpad: Boolean
) {
    val confirm = stringResource(R.string.pad_confirm)
    val back = stringResource(R.string.pad_back)
    val layout = remember(consoleId, romName, navigation, confirm, back) {
        remoteLayout(consoleId, romName, navigation, confirm, back)
    }
    val theme = remember(consoleId, romName, navigation, themeSetting) {
        if (navigation) TouchTheme(Color(0xFF202730), Color(0xFF343D49), Color(0xFFB6C0CC))
        else touchThemeFor(consoleId, romName, themeSetting)
    }
    val tuning = remember(sensitivity) {
        when (sensitivity) {
            SettingsData.TOUCH_SENS_MAX -> TouchTuning(1.22f, 0.08f, 0.14f, 0.28f, 0.055f, false, 8.dp)
            SettingsData.TOUCH_SENS_NORMAL -> TouchTuning(1.10f, 0.02f, 0.19f, 0.30f, 0.08f, false, 6.dp)
            else -> TouchTuning(1.16f, 0.05f, 0.16f, 0.29f, 0.065f, false, 7.dp)
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        // Recreate gestures on every layout/edit/viewport transition. Old sources are sealed before disposal.
        val inputView = view.takeIf { edit == null && inputEnabled }
        androidx.compose.runtime.key(layout, if (edit == null) custom else null, edit != null,
            inputEnabled, maxWidth, maxHeight) {
            val currentKey by rememberUpdatedState(onKey)
            val currentMotion by rememberUpdatedState(onMotion)
            val sources = remember { RemotePadKeySources() }
            fun keys(source: String, next: Set<Int>) {
                if (edit != null) return
                val (released, pressed) = sources.update(source, next)
                released.forEach { currentKey(KeyEvent.ACTION_UP, it) }
                pressed.forEach { currentKey(KeyEvent.ACTION_DOWN, it) }
            }
            fun key(source: String, action: Int, code: Int) {
                val held = sources.held(source)
                keys(source, if (action == KeyEvent.ACTION_DOWN) held + code else held - code)
            }
            DisposableEffect(sources) {
                onDispose {
                    sources.close().forEach { currentKey(KeyEvent.ACTION_UP, it) }
                    currentMotion(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f)
                    currentMotion(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, 0f, 0f)
                }
            }
            if (maxWidth >= 200.dp && maxHeight >= (if (edit != null) 100.dp else 150.dp)) {
                val bounds = remember(layout, consoleId, navigation, maxWidth, maxHeight, custom) {
                    remotePadBounds(layout, consoleId, navigation, maxWidth.value, maxHeight.value, custom)
                }
                Box(Modifier.fillMaxSize().drawBehind {
                    drawRemoteBackdrop(consoleId, romName, navigation || themeSetting == SettingsData.TOUCH_THEME_MINIMAL)
                })
                @Composable
                fun position(id: String): Modifier {
                    val rect = bounds.getValue(id)
                    return Modifier.offset(rect.x.dp, rect.y.dp).editableElement(id, edit)
                }
                bounds[TouchElementIds.DPAD]?.let { direction ->
                    val reach = minOf(EDGE_REACH.value, direction.width * 0.2f).dp
                    val dirSize = direction.width.dp - reach
                    if (edit != null) DpadVisual(dirSize, theme, position(TouchElementIds.DPAD), reach)
                    else TouchDpad(inputView, dirSize, theme, tuning, {}, {},
                        { action, code -> key("dpad", action, code) }, position(TouchElementIds.DPAD), depth = true,
                        edgeReach = reach, floating = !navigation && floatingDpad)
                }
                @Composable
                fun stick(id: String, source: Int, digitalArcade: Boolean = false) {
                    bounds[id]?.let { rect ->
                        val d = minOf(rect.width, rect.height).dp
                        if (edit != null) StickVisual(d, theme, position(id))
                        else TouchStick(
                            inputView, d, theme, tuning, onMotion, position(id), source, depth = true,
                            onDigitalKey = if (digitalArcade) ({ action, code -> key("dpad", action, code) }) else null,
                            floating = digitalArcade && !navigation && floatingDpad
                        )
                    }
                }
                stick(TouchElementIds.STICK, GLRetroView.MOTION_SOURCE_ANALOG_LEFT, digitalArcade = !layout.dpad)
                stick(TouchElementIds.RIGHT_STICK, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT)
                val face = bounds.getValue(TouchElementIds.FACE)
                val caps = layout.face.map { button ->
                    val rect = bounds.getValue(TouchElementIds.face(button.label))
                    FaceCap(button, rect.cx.dp, rect.cy.dp,
                        (minOf(rect.width, rect.height) /
                            (REMOTE_FACE_HIT_SCALE + REMOTE_FACE_HIT_PADDING / button.size.value)).dp, 1f)
                }
                TouchFace(caps, face.x.dp, face.y.dp, theme, tuning, inputView, buzz, release,
                    { action, code -> key("face", action, code) }, onMotion,
                    position(TouchElementIds.FACE).size(face.width.dp, face.height.dp), edit, depth = true)
                @Composable
                fun remoteKeys(specs: List<TouchKeySpec>) {
                    specs.forEach { spec ->
                        val id = TouchElementIds.key(spec.label)
                        val rect = bounds.getValue(id)
                        val pad = minOf(tuning.keyPad.value, rect.width / 4f, rect.height / 4f).dp
                        val w = rect.width.dp - pad * 2
                        val h = rect.height.dp - pad * 2
                        val keyTuning = TouchTuning(tuning.hit, tuning.snap, tuning.dpadDeadZone,
                            tuning.stickTravel, tuning.stickDeadZone, tuning.floatingStick, pad)
                        Box(position(id)) {
                            if (inputView == null) Box(Modifier.padding(pad)) {
                                PreviewKey(spec, w, h, RoundedCornerShape(50), theme, depth = true)
                            } else TouchKey(spec, w, h, RoundedCornerShape(50), theme, keyTuning,
                                inputView, buzz, release, { action, code -> key(id, action, code) }, depth = true)
                        }
                    }
                }
                remoteKeys(layout.left)
                remoteKeys(layout.right)
                remoteKeys(layout.center)
                // Selected shoulder/system groups get one drag surface over their individual keys.
                val selectedGroup = edit?.selected
                if (selectedGroup != null && selectedGroup in setOf(TouchElementIds.LEFT, TouchElementIds.RIGHT, TouchElementIds.CENTER)) {
                    bounds[selectedGroup]?.let { rect -> Box(position(selectedGroup).size(rect.width.dp, rect.height.dp)) }
                }
                @Composable
                fun utility(id: String, icon: ImageVector, description: String) {
                    bounds[id]?.let { rect ->
                        val pos = position(id)
                        if (inputView == null) Box(pos.semantics { contentDescription = description }) {
                            PreviewKey(TouchKeySpec("", 0), rect.width.dp, rect.height.dp,
                                RoundedCornerShape(50), theme, depth = true, icon = icon)
                        } else HoldTouchButton(icon, description, theme,
                            onStart = { keys(id, remoteUtilityKeys(id)); buzz() },
                            onEnd = { keys(id, emptySet()); release() }, portrait = false,
                            width = rect.width.dp, height = rect.height.dp, modifier = pos, depth = true)
                    }
                }
                utility(TouchElementIds.MENU, Icons.Rounded.Menu, stringResource(R.string.pad_hold_menu))
            }
        }
    }
}

private fun DrawScope.drawRemoteBackdrop(consoleId: String, romName: String, navigation: Boolean) {
    val base = if (navigation) Color(0xFF38454C) else if (consoleId == "genesis") Color(0xFF191A1D)
        else shellColor(consoleId, romName)
    drawRect(Brush.linearGradient(listOf(lerp(base, Color.White, 0.16f), base, lerp(base, Color.Black, 0.40f))))
    val ink = Color.Black.copy(alpha = 0.22f)
    if (!navigation) when (consoleId) {
        "nes" -> {
            drawRoundRect(Color(0xFF323438), Offset(size.width * 0.015f, size.height * 0.20f),
                Size(size.width * 0.97f, size.height * 0.56f), CornerRadius(10.dp.toPx()))
            repeat(5) { i ->
                val y = size.height * 0.82f + i * 4.dp.toPx()
                drawLine(ink, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
            }
        }
        "gb", "gba", "psp", "genesis" -> repeat(5) { i ->
            val x = size.width * 0.48f + i * 6.dp.toPx()
            drawLine(ink, Offset(x, size.height * 0.12f), Offset(x - 6.dp.toPx(), size.height * 0.20f), 2.dp.toPx())
        }
    }
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.40f), Color.Transparent,
        Color.Black.copy(alpha = 0.65f))), cornerRadius = CornerRadius(18.dp.toPx()), style = Stroke(6.dp.toPx()))
}

@Composable
private fun ControlDeck(
    consoleId: String, romName: String, preset: String, sizeSetting: String, opacitySetting: String,
    themeSetting: String, portrait: Boolean, custom: TouchOrientationLayout, modifier: Modifier,
    edit: TouchPadEdit?, view: android.view.View? = null, tuning: TouchTuning = touchTuningFor(SettingsData.TOUCH_SENS_HIGH),
    buzz: () -> Unit = {}, release: () -> Unit = {}, onKey: (Int, Int) -> Unit = { _, _ -> },
    onMotion: (Int, Float, Float) -> Unit = { _, _, _ -> }, onMenu: (() -> Unit)? = null, onExit: (() -> Unit)? = null,
    onQuickSave: (() -> Unit)? = null, onQuickLoad: (() -> Unit)? = null,
    onHideTouch: (() -> Unit)? = null,
    floatingDpad: Boolean = false,
    speed: Int = 1,
    onCycleSpeed: (() -> Unit)? = null
) {
    val effectiveProfile = effectiveTouchProfile(custom, preset)
    val layout = remember(consoleId, romName, effectiveProfile) { touchLayoutFor(consoleId, romName, effectiveProfile) }
    val rawTheme = remember(consoleId, romName, themeSetting) { touchThemeFor(consoleId, romName, themeSetting) }
    val scheme = MaterialTheme.colorScheme
    // Harmonize the default minimal skin with the active Material 3 palette for a cohesive ergonomic feel.
    val theme = remember(rawTheme, scheme.surfaceContainerHigh, scheme.primary, scheme.onSurface) {
        if (rawTheme === MinimalTheme) {
            TouchTheme(
                dpad = scheme.surfaceContainerHigh,
                key = scheme.surfaceContainerHigh,
                edge = scheme.primary.copy(alpha = 0.78f),
                faceFill = scheme.surfaceContainerHigh,
                glyph = scheme.onSurface,
                fillAlpha = 0.68f
            )
        } else rawTheme
    }
    val railInset = if (portrait) 0f else touchLandscapeInset(consoleId, romName, themeSetting)
    val shell = rawTheme !== MinimalTheme && (portrait || railInset > 0f)
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val w = maxWidth
        val h = maxHeight
        if (w <= 0.dp || h <= 0.dp) return@BoxWithConstraints
        val deckH = if (portrait) h * custom.deckFraction else h
        val top = h - deckH
        val screen = touchScreenBounds(w.value, h.value, portrait, custom,
            touchScreenAspect(consoleId, romName), railInset)

        val plan = remember(layout, w, h, consoleId, preset, sizeSetting, portrait, railInset, shell,
            custom, tuning, onHideTouch != null, onCycleSpeed != null) {
            controlDeckPlan(layout, consoleId, w, h, portrait, railInset, shell, preset, sizeSetting, custom,
                tuning.keyPad, onHideTouch != null, onCycleSpeed != null)
        }
        val alpha = touchAlphaFor(opacitySetting) * custom.opacity
        val keyShape = RoundedCornerShape(50)
        Box(Modifier.fillMaxSize().drawBehind {
            drawDeckBackdrop(consoleId, romName, themeSetting, portrait, shell, top.toPx(), railInset, screen, view == null)
        })
        if (view == null) ScreenPlaceholder(consoleId, romName, screen,
            custom.pref(TouchElementIds.SCREEN).alpha, edit)

        fun position(box: SkinBox): Modifier {
            val groupAlpha = if (box.groupId == box.id) 1f else custom.pref(box.groupId).alpha
            return Modifier.offset((box.cx - box.w / 2f).dp, (box.cy - box.h / 2f).dp)
                .graphicsLayer { this.alpha = alpha * custom.pref(box.id).alpha * groupAlpha }
        }

        val face = custom.pref(TouchElementIds.FACE)
        val caps = layout.face.map { button ->
            val box = plan.getValue(TouchElementIds.face(button.label))
            FaceCap(button, box.cx.dp, box.cy.dp, box.w.dp, custom.pref(box.id).alpha)
        }
        val x0 = (caps.minOf { it.x - it.d / 2 } - EDGE_REACH).coerceAtLeast(0.dp)
        val y0 = (caps.minOf { it.y - it.d / 2 } - EDGE_REACH).coerceAtLeast(0.dp)
        val x1 = (caps.maxOf { it.x + it.d / 2 } + EDGE_REACH).coerceAtMost(w)
        val y1 = (caps.maxOf { it.y + it.d / 2 } + EDGE_REACH).coerceAtMost(h)
        // Give the individual controls precedence over the face layer's generous swipe envelope.
        TouchFace(caps, x0, y0, theme, tuning, view, buzz, release, onKey, onMotion,
            Modifier.offset(x0, y0).size(x1 - x0, y1 - y0)
                .graphicsLayer { this.alpha = alpha * face.alpha }.editableElement(TouchElementIds.FACE, edit), edit)

        plan[TouchElementIds.DPAD]?.let { box ->
            val reach = minOf(EDGE_REACH, box.w.dp * 0.35f)
            val extent = box.w.dp - reach
            val pos = position(box).editableElement(box.id, edit)
            if (view == null) DpadVisual(extent, theme, pos, reach)
            else TouchDpad(view, extent, theme, tuning, buzz, release, onKey, pos,
                edgeReach = reach, floating = floatingDpad)
        }
        plan[TouchElementIds.STICK]?.let { box ->
            val pos = position(box).editableElement(box.id, edit)
            if (view == null) StickVisual(box.w.dp, theme, pos)
            else TouchStick(view, box.w.dp, theme, tuning, onMotion, pos,
                onDigitalKey = if (!layout.dpad) onKey else null,
                buzz = if (!layout.dpad) buzz else ({}),
                buzzRelease = if (!layout.dpad) release else ({}),
                floating = !layout.dpad && floatingDpad)
        }
        plan[TouchElementIds.RIGHT_STICK]?.let { box ->
            val pos = position(box).editableElement(box.id, edit)
            if (view == null) StickVisual(box.w.dp, theme, pos)
            else TouchStick(view, box.w.dp, theme, tuning, onMotion, pos, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT)
        }

        @Composable
        fun Keys(keys: List<TouchKeySpec>) {
            keys.forEach { key ->
                val box = plan.getValue(TouchElementIds.key(key.label))
                val pad = minOf(tuning.keyPad, box.w.dp / 4, box.h.dp / 4)
                val kw = box.w.dp - pad * 2
                val kh = box.h.dp - pad * 2
                val keyTuning = TouchTuning(tuning.hit, tuning.snap, tuning.dpadDeadZone, tuning.stickTravel,
                    tuning.stickDeadZone, tuning.floatingStick, pad)
                Box(position(box).editableElement(box.id, edit)) {
                    if (view == null) Box(Modifier.padding(pad)) { PreviewKey(key, kw, kh, keyShape, theme) }
                    else TouchKey(key, kw, kh, keyShape, theme, keyTuning, view, buzz, release, onKey)
                }
            }
        }
        Keys(layout.left)
        Keys(layout.right)
        Keys(layout.center)

        @Composable
        fun Utility(id: String, description: String, action: (() -> Unit)?,
            label: String = "", hold: Boolean = false, active: Boolean = false) {
            val box = plan[id] ?: return
            val gesture = when {
                action == null || edit != null -> Modifier
                hold -> Modifier.pointerInput(action) {
                    detectTapGestures(onLongPress = { buzz(); action() })
                }
                else -> Modifier.clickable(onClick = { buzz(); action() })
            }
            Box(position(box).editableElement(id, edit).semantics { contentDescription = description }.then(gesture)) {
                PreviewKey(TouchKeySpec(label, 0), box.w.dp, box.h.dp, keyShape, theme,
                    down = active, icon = touchUtilityIcon(id))
            }
        }
        Utility(TouchElementIds.MENU, stringResource(R.string.hint_menu), onMenu)
        val speedLabel = "${speed}x"
        Utility("speed_toggle", stringResource(R.string.player_speed_row, speedLabel), onCycleSpeed,
            label = speedLabel, active = speed > 1)
        Utility("hide_touch", stringResource(R.string.player_hide_controls), onHideTouch)
        Utility(TouchElementIds.EXIT, stringResource(R.string.player_exit), onExit, hold = true)
        Utility(TouchElementIds.QUICK_SAVE, stringResource(R.string.player_save_state), onQuickSave)
        Utility(TouchElementIds.QUICK_LOAD, stringResource(R.string.player_load_state), onQuickLoad)
    }
}

private fun effectiveTouchProfile(custom: TouchOrientationLayout, preset: String): String = custom.profile.ifBlank {
    if (preset in setOf(SettingsData.TOUCH_PRESET_RADIAL, SettingsData.TOUCH_PRESET_ARCADE4,
            SettingsData.TOUCH_PRESET_ARCADE6)) preset else ""
}

/** Uses the same dimensions and hit targets that ControlDeck renders. */
internal fun controlDeckBounds(
    consoleId: String, romName: String, width: Float, height: Float, portrait: Boolean,
    theme: String, custom: TouchOrientationLayout = TouchOrientationLayout(),
    preset: String = SettingsData.TOUCH_PRESET_CLASSIC, size: String = SettingsData.TOUCH_SIZE_MEDIUM
): Map<String, SkinBox> {
    val railInset = if (portrait) 0f else touchLandscapeInset(consoleId, romName, theme)
    val layout = custom.forPlayer(consoleId)
    return controlDeckPlan(touchLayoutFor(consoleId, romName, effectiveTouchProfile(layout, preset)),
        consoleId, width.dp, height.dp, portrait, railInset,
        touchThemeFor(consoleId, romName, theme) !== MinimalTheme && (portrait || railInset > 0f),
        preset, size, layout, touchTuningFor(SettingsData.TOUCH_SENS_HIGH).keyPad, showHide = true, showSpeed = true)
}

private fun controlDeckPlan(
    layout: TouchLayout, consoleId: String, w: Dp, h: Dp, portrait: Boolean, railInset: Float,
    shell: Boolean, preset: String, sizeSetting: String, custom: TouchOrientationLayout, keyPad: Dp,
    showHide: Boolean, showSpeed: Boolean
): Map<String, SkinBox> {
    fun boxes(prefs: TouchOrientationLayout): List<SkinBox> = buildList {
        val rails = railInset > 0f
        val deckH = if (portrait) h * prefs.deckFraction else h
        val top = h - deckH
        val shortLandscape = !portrait && h < 430.dp
        val mirror = preset == SettingsData.TOUCH_PRESET_MIRROR
        val inset = if (preset == SettingsData.TOUCH_PRESET_INSET) { if (rails) 0.012f else 0.065f } else 0f
        val left = if (portrait) 0.24f else if (rails) railInset / 2f else 0.135f
        fun anchor(x: Float) = w * (if (mirror) 1f - x else x)
        val lx = anchor(left + inset)
        val rx = anchor((if (portrait) 0.76f else 1f - left) - inset)
        val viewportScale = (if (portrait) w else h) / 400.dp
        val desired = touchScaleFor(sizeSetting) * prefs.buttonScale * viewportScale
        val scale = minOf(desired, w * (if (rails) railInset * 0.94f else 0.46f) / layout.faceWidth,
            deckH * (if (rails && consoleId == "ps1") 0.28f else if (portrait && consoleId == "ps1") 0.36f
                else if (layout.analog && shortLandscape) 0.36f else if (layout.analog) 0.43f else 0.57f) / layout.faceHeight)
        fun place(id: String, cx: Dp, cy: Dp, width: Dp, height: Dp, group: String = id) {
            val pref = prefs.pref(id)
            add(SkinBox(id, (cx + pref.dx.dp).value, (cy + pref.dy.dp).value,
                width.value * pref.scale, height.value * pref.scale, group))
        }

        val dualLeftControls = layout.dpad && layout.analog
        val footerRow = if (portrait && !dualLeftControls) 0.84f else if (rails) 0.93f else 0.91f
        val mainY = top + deckH * (if (portrait) 0.48f else if (rails) 0.58f else 0.66f)
        val edgeReach = minOf(EDGE_REACH, h * 0.06f)
        val utilityW = minOf(46.dp * viewportScale, w * (if (rails) 0.078f else 0.125f))
        val utilityH = minOf(32.dp, deckH * (if (portrait) 0.105f else 0.08f))
        val menuY = if (portrait) top + deckH * 0.09f else if (rails) h * 0.94f else minOf(28.dp, h * 0.13f)
        val upperRow = if (rails) 0.40f else if (shortLandscape) 0.46f else 0.37f
        val lowerRow = if (rails) 0.72f else if (shortLandscape) 0.81f else 0.72f
        val stickAbove = consoleId == "n64"
        val dirY = if (!dualLeftControls) mainY else top + deckH * (if (stickAbove) lowerRow else upperRow)
        val dirSize = minOf((if (shell) 164.dp else 146.dp) * scale,
            w * (if (rails) railInset * 0.84f else 0.34f),
            deckH * (if (dualLeftControls && rails) 0.25f else if (dualLeftControls && shortLandscape) 0.27f
                else if (dualLeftControls) 0.31f else 0.49f))
        val stickSize = if (!layout.dpad && layout.analog) {
            minOf(dirSize, 152.dp * scale, deckH * (if (portrait) 0.42f else 0.46f))
        } else {
            minOf(dirSize, 112.dp * scale, deckH * (if (portrait) 0.24f else 0.30f))
        }
        if (layout.dpad) {
            val dirBounds = dirSize + edgeReach
            place(TouchElementIds.DPAD, lx - edgeReach / 2, dirY + edgeReach / 2, dirBounds, dirBounds)
        }
        if (layout.analog) {
            val stickY = if (!layout.dpad) mainY else top + deckH * (if (stickAbove) upperRow else lowerRow)
            place(TouchElementIds.STICK, lx, stickY, stickSize, stickSize)
        }
        if (consoleId in setOf("ps1", "generic") && layout.analog) {
            place(TouchElementIds.RIGHT_STICK, rx, top + deckH * lowerRow, stickSize, stickSize)
        }

        val face = prefs.pref(TouchElementIds.FACE)
        val fw = layout.faceWidth * scale * face.scale
        val fh = layout.faceHeight * scale * face.scale
        val faceY = when {
            rails -> h * when (consoleId) {
                "ps1", "psp" -> 0.48f
                "n64" -> 0.51f
                else -> 0.53f
            }
            consoleId == "ps1" -> top + deckH * (if (shortLandscape) upperRow else 0.40f)
            else -> mainY
        }
        layout.face.forEach { button ->
            val d = button.size * scale * face.scale
            place(TouchElementIds.face(button.label), rx + fw * (button.x - 0.5f) + face.dx.dp,
                faceY + fh * (button.y - 0.5f) + face.dy.dp, d, d, TouchElementIds.FACE)
        }

        val shoulderY = if (portrait) top + deckH * 0.09f else if (rails) h * 0.085f else minOf(34.dp, h * 0.16f)
        val keyH = 26.dp * scale
        fun keys(id: String, keys: List<TouchKeySpec>, cx: Dp, cy: Dp, width: Dp) {
            val group = prefs.pref(id)
            val stride = width * group.scale + keyPad * 2
            keys.forEachIndexed { index, key ->
                place(TouchElementIds.key(key.label), cx + group.dx.dp + (stride + 2.dp) * (index - (keys.size - 1) / 2f),
                    cy + group.dy.dp, stride, keyH * group.scale + keyPad * 2, id)
            }
        }
        val shoulderCount = maxOf(layout.left.size, layout.right.size, 1)
        val shoulderW = minOf(68.dp * scale,
            (w * (if (rails) railInset else 0.30f) / shoulderCount - keyPad * 2).coerceAtLeast(12.dp))
        keys(TouchElementIds.LEFT, layout.left, if (portrait) anchor(0.15f) else lx, shoulderY, shoulderW)
        keys(TouchElementIds.RIGHT, layout.right, if (portrait) anchor(0.85f) else rx, shoulderY, shoulderW)
        val centerW = minOf(56.dp * scale,
            (w * (if (rails) railInset else 0.42f) / layout.center.size.coerceAtLeast(1) - keyPad * 2).coerceAtLeast(12.dp))
        keys(TouchElementIds.CENTER, layout.center, if (rails) rx else w / 2, top + deckH * footerRow, centerW)

        fun utility(id: String, x: Float, y: Dp) = place(id, anchor(x), y, utilityW, utilityH)
        utility(TouchElementIds.MENU, if (portrait) 0.40f else if (rails) 0.055f else 0.43f, menuY)
        if (showSpeed) utility("speed_toggle", if (portrait) 0.60f else if (rails) 0.145f else 0.56f, menuY)
        val upperUtilityY = minOf(28.dp, h * 0.13f)
        if (showHide) utility("hide_touch", if (portrait) 0.08f else if (rails) 0.055f else 0.31f,
            if (rails) h * 0.20f else upperUtilityY)
        // In rails mode, the shoulder row is on the outside of the screen at its top edge.
        utility(TouchElementIds.EXIT, if (portrait) 0.92f else if (rails) 0.74f else 0.69f, upperUtilityY)
        if (TouchElementIds.QUICK_SAVE in prefs.enabledButtons) {
            utility(TouchElementIds.QUICK_SAVE,
                if (portrait) { if (layout.analog) 0.50f else 0.48f } else if (rails) 0.145f else 0.50f,
                if (portrait) top + deckH * (if (layout.analog) 0.28f else 0.18f) else h * 0.20f)
        }
        if (TouchElementIds.QUICK_LOAD in prefs.enabledButtons) {
            utility(TouchElementIds.QUICK_LOAD,
                if (portrait) { if (layout.analog) 0.50f else 0.60f } else if (rails) 0.86f else 0.60f,
                if (portrait) top + deckH * (if (layout.analog) 0.70f else 0.18f) else h * 0.20f)
        }
    }

    val requested = boxes(custom)
    val fitted = SkinSpread.fit(requested, w.value, h.value, 1f)
        // Legacy editor layouts can put two controls at exactly the same coordinates.
        ?: SkinSpread.fit(requested.map { it.copy(groupId = it.id) }, w.value, h.value, 1f)
            ?.mapIndexed { index, box -> box.copy(groupId = requested[index].groupId) }
        ?: boxes(custom.copy(elements = emptyMap())).map { box ->
            val halfW = minOf(box.w, w.value) / 2f
            val halfH = minOf(box.h, h.value) / 2f
            box.copy(cx = box.cx.coerceIn(halfW, w.value - halfW), cy = box.cy.coerceIn(halfH, h.value - halfH),
                w = halfW * 2f, h = halfH * 2f)
        }
    val exit = fitted.first { it.id == TouchElementIds.EXIT }
    // Never expose a hold-to-exit hit target over a system or shoulder key, even on a fallback layout.
    val blocked = fitted.any { box ->
        box.groupId in setOf(TouchElementIds.CENTER, TouchElementIds.LEFT, TouchElementIds.RIGHT) &&
            abs(exit.cx - box.cx) < (exit.w + box.w) / 2f && abs(exit.cy - box.cy) < (exit.h + box.h) / 2f
    }
    return fitted.filterNot { blocked && it.id == TouchElementIds.EXIT }.associateBy { it.id }
}

private fun DrawScope.drawDeckBackdrop(
    consoleId: String, romName: String, themeSetting: String, portrait: Boolean, shell: Boolean,
    deckTop: Float, railInset: Float, screen: TouchScreenBounds, preview: Boolean
) {
    val rect = Rect(screen.left.dp.toPx(), screen.top.dp.toPx(),
        (screen.left + screen.width).dp.toPx(), (screen.top + screen.height).dp.toPx())
    val hole = Path().apply { addRect(rect) }
    fun outside(path: Path) = Path().apply { op(path, hole, PathOperation.Difference) }
    val canvas = Path().apply { addRect(Rect(Offset.Zero, size)) }
    if (preview || !portrait) drawPath(outside(canvas), Color.Black)
    if (shell) {
        val color = shellColor(consoleId, romName, themeSetting)
        val hardware = Path().apply {
            if (portrait) addRect(Rect(0f, maxOf(0f, deckTop - 20.dp.toPx()), size.width, size.height))
            else {
                addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(18.dp.toPx())))
                val middle = Path().apply {
                    addRect(Rect(size.width * railInset, 0f, size.width * (1f - railInset), size.height))
                }
                op(this, middle, PathOperation.Difference)
            }
        }
        val visibleHardware = outside(hardware)
        drawPath(visibleHardware, Brush.linearGradient(
            listOf(lerp(color, Color.White, 0.20f), color, lerp(color, Color.Black, 0.22f)),
            start = Offset(0f, if (portrait) deckTop else 0f), end = Offset(size.width, size.height)))
        clipPath(visibleHardware) {
            val sh = size.height - deckTop
            if (portrait) {
                drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, deckTop + 2.dp.toPx()),
                    Offset(size.width, deckTop + 2.dp.toPx()), 1.dp.toPx())
                when (consoleId) {
                    "nes" -> drawRoundRect(Color(0xFF393B40), Offset(size.width * 0.027f, deckTop + sh * 0.22f),
                        Size(size.width * 0.946f, sh * 0.57f), CornerRadius(8.dp.toPx()))
                    "gb", "gba", "psp", "genesis" -> repeat(5) { index ->
                        val x = size.width * (0.75f + index * 0.018f)
                        drawLine(Color.Black.copy(alpha = 0.24f), Offset(x, deckTop + sh * 0.70f),
                            Offset(x + size.width * 0.025f, deckTop + sh * 0.61f), 3.dp.toPx())
                    }
                }
            } else {
                listOf(railInset, 1f - railInset).forEach { edge ->
                    val x = size.width * edge
                    drawLine(Color.Black.copy(alpha = 0.40f), Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
                }
                listOf(0.025f, 0.975f).forEach { edge ->
                    val x = size.width * edge
                    drawLine(Color.White.copy(alpha = 0.12f), Offset(x, size.height * 0.08f),
                        Offset(x, size.height * 0.90f), 1.dp.toPx())
                }
            }
        }
    }
    if (portrait && (preview || shell)) {
        val band = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, deckTop,
                bottomLeftCornerRadius = CornerRadius(18.dp.toPx()),
                bottomRightCornerRadius = CornerRadius(18.dp.toPx())))
        }
        drawPath(outside(band), Color.Black)
    }
    if (shell || portrait) {
        val bezel = Path().apply {
            addRoundRect(RoundRect(rect.left - 5.dp.toPx(), rect.top - 5.dp.toPx(),
                rect.right + 5.dp.toPx(), rect.bottom + 5.dp.toPx(), CornerRadius(7.dp.toPx())))
        }
        drawPath(outside(bezel), Brush.verticalGradient(listOf(Color(0xFF393C43), Color(0xFF08090C))))
    }
}

@Composable
private fun ScreenPlaceholder(
    consoleId: String, romName: String,
    screen: TouchScreenBounds, alpha: Float, edit: TouchPadEdit?
) {
    val lcd = consoleId == "gb" && !romName.endsWith(".gbc", true)
    val color = if (lcd) Color(0xFF273B3B) else Color(0xFF202E4C)
    Box(Modifier.offset(screen.left.dp, screen.top.dp).size(screen.width.dp, screen.height.dp)
        .graphicsLayer { this.alpha = alpha }
        .clip(RoundedCornerShape(2.dp))
        .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.08f), color, lerp(color, Color.Black, 0.20f))))
        .drawBehind {
            val step = maxOf(2.dp.toPx(), size.width / if (lcd) 160f else 240f)
            val grid = Color(0xFF94B1D4).copy(alpha = if (lcd) 0.09f else 0.045f)
            repeat((size.width / step).toInt()) { index ->
                val x = (index + 1) * step
                drawLine(grid, Offset(x, 0f), Offset(x, size.height), 0.4.dp.toPx())
            }
            repeat((size.height / step).toInt()) { index ->
                val y = (index + 1) * step
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 0.4.dp.toPx())
            }
        }.editableElement(TouchElementIds.SCREEN, edit))
}

private data class FaceCap(val button: TouchButton, val x: Dp, val y: Dp, val d: Dp, val alpha: Float)

private fun Modifier.keySurface(theme: TouchTheme, shape: Shape, down: Boolean = false, depth: Boolean = false): Modifier {
    val minimal = theme === MinimalTheme
    val fill = if (down) lerp(theme.key, theme.edge, 0.42f).copy(alpha = (theme.fillAlpha + 0.16f).coerceAtMost(0.95f))
    else theme.key.copy(alpha = theme.fillAlpha)
    return (if (depth) graphicsLayer { translationY = if (down) 2.dp.toPx() else 0f } else this)
        .shadow(if (minimal) 0.dp else if (down) 1.dp else if (depth) 6.dp else 3.dp, shape, clip = false)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(
            lerp(fill, Color.White.copy(alpha = fill.alpha), if (down) 0.08f else 0.18f),
            fill,
            lerp(fill, Color.Black.copy(alpha = fill.alpha), 0.22f)
        )))
        .drawBehind {
            if (!minimal) drawOval(Color.White.copy(alpha = if (down) 0.07f else 0.16f),
                Offset(size.width * 0.15f, size.height * 0.07f), Size(size.width * 0.70f, size.height * 0.26f))
        }
        .border(if (down) 1.8.dp else 1.25.dp, theme.edge.copy(alpha = if (down) 0.95f else 0.58f), shape)
}

@Composable
private fun PreviewKey(spec: TouchKeySpec, width: Dp, height: Dp, shape: Shape, theme: TouchTheme,
    down: Boolean = false, depth: Boolean = false, icon: ImageVector? = null) {
    Box(
        Modifier
            .size(width, height)
            .keySurface(theme, shape, down, depth),
        contentAlignment = Alignment.Center
    ) {
        val tint = (theme.glyph ?: contrastOn(theme.key)).copy(alpha = 0.92f)
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(minOf(width, height) * 0.65f), tint = tint)
        } else Text(
            spec.label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun DpadVisual(extent: Dp, theme: TouchTheme, modifier: Modifier = Modifier, edgeReach: Dp = EDGE_REACH) {
    Box(
        modifier
            .size(extent + edgeReach)
            .drawWithCache {
                val reach = edgeReach.toPx()
                onDrawBehind {
                    translate(left = reach) { drawDpad(extent.toPx(), theme, emptySet()) }
                }
            }
    )
}

@Composable
private fun StickVisual(extent: Dp, theme: TouchTheme, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(extent)
            .drawBehind {
                val radius = size.minDimension / 2f
                drawCircle(theme.dpad.copy(alpha = theme.fillAlpha * 0.75f), radius, center)
                drawCircle(theme.edge.copy(alpha = 0.6f), radius, center, style = Stroke(1.5.dp.toPx()))
                drawCircle(theme.edge.copy(alpha = 0.8f), radius * 0.36f, center)
                drawCircle(theme.dpad.copy(alpha = 0.5f), radius * 0.36f, center, style = Stroke(1.5.dp.toPx()))
            }
    )
}

/** One surface for all face buttons so sliding and two-finger chords are tracked together. */
@Composable
private fun TouchFace(
    caps: List<FaceCap>, x0: Dp, y0: Dp, theme: TouchTheme, tuning: TouchTuning, view: android.view.View?,
    buzz: () -> Unit, buzzRelease: () -> Unit, onKey: (Int, Int) -> Unit,
    onMotion: (Int, Float, Float) -> Unit, modifier: Modifier, edit: TouchPadEdit?, depth: Boolean = false
) {
    val buttons = caps.map { it.button }
    var pressed by remember(buttons) { mutableStateOf(emptySet<Int>()) }
    val input = if (view == null) Modifier else Modifier.pointerInput(view, caps, x0, y0, tuning) {
        val usesAxis = buttons.any { it.axis != null }
        val centers = caps.map { Offset((it.x - x0).toPx(), (it.y - y0).toPx()) }
        val drawn = caps.map { it.d.toPx() / 2f }
        val handler = Handler(Looper.getMainLooper())
        val downAt = LongArray(buttons.size)
        val pending = arrayOfNulls<Runnable>(buttons.size)
        var current = emptySet<Int>()
        fun update(next: Set<Int>) {
            if (next == current) return
            val released = current.any { it !in next }
            val currentKeys = current.flatMap { buttons[it].keys }.toSet()
            val nextKeys = next.flatMap { buttons[it].keys }.toSet()
            (currentKeys - nextKeys).forEach { key -> runCatching { onKey(KeyEvent.ACTION_UP, key) } }
            (nextKeys - currentKeys).forEach { key -> runCatching { onKey(KeyEvent.ACTION_DOWN, key) } }
            val added = next - current
            if (usesAxis) {
                var x = 0f
                var y = 0f
                next.forEach { i -> buttons[i].axis?.let { x += it.x; y += it.y } }
                runCatching {
                    onMotion(
                        GLRetroView.MOTION_SOURCE_ANALOG_RIGHT,
                        x.coerceIn(-1f, 1f),
                        y.coerceIn(-1f, 1f)
                    )
                }
            }
            if (released) buzzRelease()
            if (added.any { buttons[it].keys.isNotEmpty() }) buzz()
            current = next
            pressed = next
        }
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val next = HashSet<Int>()
                    event.changes.forEach { change ->
                        if (change.pressed) {
                            var second = -1
                            var secondRatio = Float.MAX_VALUE
                            var nearest = -1
                            var nearestRatio = Float.MAX_VALUE
                            centers.forEachIndexed { i, c ->
                                val distance = (change.position - c).getDistance()
                                val ratio = distance / drawn[i]
                                if (ratio < nearestRatio) {
                                    second = nearest
                                    secondRatio = nearestRatio
                                    nearestRatio = ratio
                                    nearest = i
                                } else if (ratio < secondRatio) {
                                    second = i
                                    secondRatio = ratio
                                }
                            }
                            if (nearest >= 0 && nearestRatio <= maxOf(FACE_GRACE_RADIUS, tuning.hit, tuning.snap)) {
                                next += nearest
                                if (second >= 0 && secondRatio <= FACE_GRACE_RADIUS &&
                                    secondRatio - nearestRatio <= 0.25f &&
                                    buttons[nearest].keys.isNotEmpty() && buttons[second].keys.isNotEmpty()
                                ) next += second
                            }
                        }
                        change.consume()
                    }
                    val now = SystemClock.uptimeMillis()
                    for (i in buttons.indices) {
                        if (i in next) {
                            pending[i]?.let { handler.removeCallbacks(it) }
                            if (i !in current || pending[i] != null) downAt[i] = now
                            pending[i] = null
                        } else if (i in current && now < downAt[i] + MIN_TAP_HOLD_MS) {
                            if (pending[i] == null) {
                                val release = Runnable {
                                    pending[i] = null
                                    update(current - i)
                                }
                                pending[i] = release
                                handler.postAtTime(release, downAt[i] + MIN_TAP_HOLD_MS)
                            }
                            next += i
                        }
                    }
                    update(next)
                }
            }
        } finally {
            handler.removeCallbacksAndMessages(null)
            update(emptySet())
        }
    }
    Box(modifier.edgeGestureZone(view != null).then(input)) {
        caps.forEachIndexed { i, cap ->
            FaceVisual(cap.button, theme, cap.d, i in pressed, Modifier
                .offset(cap.x - x0 - cap.d / 2, cap.y - y0 - cap.d / 2)
                .graphicsLayer { alpha = cap.alpha }
                .editableElement(TouchElementIds.face(cap.button.label), edit), depth)
        }
    }
}

@Composable
private fun FaceVisual(button: TouchButton, theme: TouchTheme, diameter: Dp, down: Boolean, modifier: Modifier,
    depth: Boolean = false) {
    val fill = theme.faceFill ?: button.color
    val glyph = when {
        theme.glyph != null -> theme.glyph
        theme.symbolColors -> button.color
        theme === MinimalTheme -> button.color
        else -> contrastOn(fill)
    }
    val ring = if (theme.symbolColors) button.color else theme.edge
    Box(
        modifier
            .size(diameter)
            .semantics { contentDescription = listOfNotNull(button.label, button.hint).joinToString(" ") }
            .drawBehind {
                if (depth) {
                    drawCircle(Color.Black.copy(alpha = 0.7f), size.minDimension / 2f + 2.dp.toPx())
                    drawCircle(Brush.verticalGradient(listOf(Color.Black, Color.White.copy(alpha = 0.35f))),
                        size.minDimension / 2f + 2.dp.toPx(), style = Stroke(2.dp.toPx()))
                }
            }
    ) {
        Box(Modifier.fillMaxSize()
            .graphicsLayer {
                translationY = if (depth && down) 2.dp.toPx() else 0f
                val s = if (down) 0.9f else 1f
                scaleX = s
                scaleY = s
            }
            .shadow(if (down) 1.dp else 4.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(Brush.verticalGradient(
                if (theme === MinimalTheme) listOf(lerp(fill, Color.White, if (down) 0.24f else 0.12f), fill)
                else listOf(lerp(fill, Color.White, if (down) 0.02f else 0.25f),
                    fill, lerp(fill, Color.Black, if (down) 0.12f else 0.32f))
            ))
            .drawBehind {
                if (theme !== MinimalTheme) {
                    drawOval(Color.White.copy(alpha = if (down) 0.08f else 0.22f),
                        Offset(size.width * 0.17f, size.height * 0.08f), Size(size.width * 0.66f, size.height * 0.32f))
                    drawCircle(Color.Black.copy(alpha = 0.16f), size.minDimension * 0.46f,
                        style = Stroke(1.dp.toPx()))
                }
            }
            .border(if (down) 2.5.dp else 2.dp, ring.copy(alpha = if (down) 1f else 0.85f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val tint = readableTouchGlyph(if (down && theme === MinimalTheme) Color.White else glyph, fill)
        when (button.label) {
            PS_TRIANGLE, PS_CIRCLE, PS_CROSS, PS_SQUARE -> Box(
                Modifier
                    .size(diameter * 0.4f)
                    .drawBehind { drawPsGlyph(button.label, tint) }
            )
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(button.label, color = tint, fontWeight = FontWeight.Bold,
                    fontSize = ((if (button.label.length > 2) 11f else 16f) * diameter.value / 52f).sp,
                    maxLines = 1)
                button.hint?.takeIf { it.isNotEmpty() }?.let { hint ->
                    Text(hint, color = tint, fontSize = (9f * diameter.value / 52f).sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        }
    }
}

private fun DrawScope.drawPsGlyph(label: String, color: Color) {
    val stroke = Stroke(width = size.minDimension * 0.14f)
    val inset = stroke.width / 2f
    val w = size.width
    val h = size.height
    when (label) {
        PS_CIRCLE -> drawCircle(color, radius = size.minDimension / 2f - inset, style = stroke)
        PS_SQUARE -> drawRect(color, Offset(inset, inset), Size(w - stroke.width, h - stroke.width), style = stroke)
        PS_TRIANGLE -> drawPath(
            Path().apply {
                moveTo(w / 2f, inset)
                lineTo(w - inset, h * 0.9f)
                lineTo(inset, h * 0.9f)
                close()
            },
            color,
            style = stroke
        )
        PS_CROSS -> {
            drawLine(color, Offset(inset, inset), Offset(w - inset, h - inset), stroke.width)
            drawLine(color, Offset(w - inset, inset), Offset(inset, h - inset), stroke.width)
        }
    }
}

/** Cardinals own 60° each and diagonals 30°, so aiming at one direction rarely adds a second. */
private fun dpadKeys(position: Offset, center: Offset, radius: Float, deadZone: Float, current: Set<Int>): Set<Int> {
    val dx = position.x - center.x
    val dy = position.y - center.y
    val dead = radius * if (current.isEmpty()) deadZone else (deadZone * 0.68f).coerceAtLeast(0.10f)
    if (dx * dx + dy * dy < dead * dead) return emptySet()
    var angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    if (angle < 0f) angle += 360f
    val up = KeyEvent.KEYCODE_DPAD_UP
    val down = KeyEvent.KEYCODE_DPAD_DOWN
    val left = KeyEvent.KEYCODE_DPAD_LEFT
    val right = KeyEvent.KEYCODE_DPAD_RIGHT
    if (current.isNotEmpty()) {
        val previous = when {
            right in current -> if (up in current) 315f else if (down in current) 45f else 0f
            left in current -> if (up in current) 225f else if (down in current) 135f else 180f
            up in current -> 270f
            else -> 90f
        }
        val halfWidth = if (current.size == 1) 30f else 15f
        val delta = kotlin.math.abs((angle - previous + 540f) % 360f - 180f)
        if (delta <= halfWidth + DPAD_HYSTERESIS_DEGREES) return current
    }
    return when {
        angle < 30f || angle >= 330f -> setOf(right)
        angle < 60f -> setOf(right, down)
        angle < 120f -> setOf(down)
        angle < 150f -> setOf(down, left)
        angle < 210f -> setOf(left)
        angle < 240f -> setOf(left, up)
        angle < 300f -> setOf(up)
        else -> setOf(up, right)
    }
}

/** A single cross surface: the finger may roll between directions without lifting. */
@Composable
private fun TouchDpad(
    view: android.view.View?,
    extent: Dp,
    theme: TouchTheme,
    tuning: TouchTuning,
    buzz: () -> Unit,
    buzzRelease: () -> Unit,
    onKey: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    depth: Boolean = false,
    edgeReach: Dp = EDGE_REACH,
    floating: Boolean = false
) {
    var pressed by remember { mutableStateOf(emptySet<Int>()) }
    var displacement by remember { mutableStateOf(Offset.Zero) }
    val directionDescription = stringResource(R.string.pad_direction_control)
    val input = if (view == null) Modifier else Modifier.pointerInput(view, tuning, extent, edgeReach, floating) {
        val reach = edgeReach.toPx()
        val radius = extent.toPx() / 2f
        val center = Offset(reach + radius, radius)
        var anchor: Offset? = null
        var owner: PointerId? = null
        var current = emptySet<Int>()
        fun update(next: Set<Int>) {
            if (next == current) return
            val released = current - next
            released.forEach { runCatching { onKey(KeyEvent.ACTION_UP, it) } }
            val added = next - current
            added.forEach { runCatching { onKey(KeyEvent.ACTION_DOWN, it) } }
            if (released.isNotEmpty()) buzzRelease()
            if (added.isNotEmpty()) buzz()
            current = next
            pressed = next
        }
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (owner == null) owner = event.changes.firstOrNull { it.pressed && !it.previousPressed }?.id
                    val finger = event.changes.firstOrNull { it.id == owner && it.pressed }
                    if (finger == null) owner = null
                    event.changes.forEach { it.consume() }
                    if (floating && finger != null && anchor == null) {
                        anchor = finger.position
                        displacement = finger.position - center
                    } else if (finger == null) {
                        anchor = null
                        displacement = Offset.Zero
                    }
                    update(
                        if (finger == null) emptySet()
                        else dpadKeys(finger.position, anchor ?: center, radius, tuning.dpadDeadZone, current)
                    )
                }
            }
        } finally {
            update(emptySet())
            displacement = Offset.Zero
        }
    }
    Box(
        modifier
            .size(extent + edgeReach)
            .edgeGestureZone(view != null)
            .semantics { contentDescription = directionDescription }
            .then(input)
            .drawWithCache {
                val reach = edgeReach.toPx()
                onDrawBehind {
                    translate(left = reach + displacement.x, top = displacement.y) { drawDpad(extent.toPx(), theme, pressed, depth) }
                }
            }
    )
}

private fun DrawScope.drawDpad(extent: Float, theme: TouchTheme, pressed: Set<Int>, depth: Boolean = false) {
    if (depth) {
        val c = Offset(extent / 2f, extent / 2f)
        drawCircle(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.70f), theme.dpad.copy(alpha = 0.35f))),
            extent * 0.49f, c)
        drawCircle(Brush.verticalGradient(listOf(Color.Black, Color.White.copy(alpha = 0.30f))),
            extent * 0.49f, c, style = Stroke(2.dp.toPx()))
    }
    val arm = extent * 0.36f
    val off = (extent - arm) / 2f
    val corner = CornerRadius(arm * 0.25f)
    val cross = Path().apply {
        op(
            Path().apply { addRoundRect(RoundRect(off, 0f, off + arm, extent, corner)) },
            Path().apply { addRoundRect(RoundRect(0f, off, extent, off + arm, corner)) },
            PathOperation.Union
        )
    }
    val outline = Stroke(1.dp.toPx())
    val a = arm * 0.2f
    val c = extent / 2f
    val tip = off * 0.28f
    fun arrow(p0: Offset, p1: Offset, p2: Offset) = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    val arrows = mapOf(
        KeyEvent.KEYCODE_DPAD_UP to arrow(Offset(c, tip), Offset(c - a, tip + a), Offset(c + a, tip + a)),
        KeyEvent.KEYCODE_DPAD_DOWN to arrow(Offset(c, extent - tip), Offset(c - a, extent - tip - a), Offset(c + a, extent - tip - a)),
        KeyEvent.KEYCODE_DPAD_LEFT to arrow(Offset(tip, c), Offset(tip + a, c - a), Offset(tip + a, c + a)),
        KeyEvent.KEYCODE_DPAD_RIGHT to arrow(Offset(extent - tip, c), Offset(extent - tip - a, c - a), Offset(extent - tip - a, c + a))
    )
    val arms = mapOf(
        KeyEvent.KEYCODE_DPAD_UP to (Offset(off, 0f) to Size(arm, off)),
        KeyEvent.KEYCODE_DPAD_DOWN to (Offset(off, off + arm) to Size(arm, off)),
        KeyEvent.KEYCODE_DPAD_LEFT to (Offset(0f, off) to Size(off, arm)),
        KeyEvent.KEYCODE_DPAD_RIGHT to (Offset(off + arm, off) to Size(off, arm))
    )
    val body = (if (depth && pressed.isNotEmpty()) lerp(theme.dpad, Color.Black, 0.25f) else theme.dpad)
        .copy(alpha = theme.fillAlpha)
    val lit = theme.edge.copy(alpha = 0.32f)
    if (theme !== MinimalTheme) {
        translate(top = 3.dp.toPx()) { drawPath(cross, Color.Black.copy(alpha = 0.45f)) }
        drawPath(cross, Color.Black.copy(alpha = 0.65f), style = Stroke(3.dp.toPx()))
    }
    drawPath(cross, Brush.verticalGradient(if (theme === MinimalTheme) listOf(body, body) else listOf(
        lerp(body, Color.White, 0.20f), body, lerp(body, Color.Black, 0.22f))))
    if (theme !== MinimalTheme) {
        clipPath(cross) {
            translate(top = 1.dp.toPx()) {
                drawPath(cross, Color.White.copy(alpha = 0.18f), style = Stroke(2.dp.toPx()))
            }
        }
        drawCircle(Color.Black.copy(alpha = 0.28f), arm * 0.26f, Offset(c, c))
        drawCircle(theme.edge.copy(alpha = 0.22f), arm * 0.26f, Offset(c, c), style = Stroke(1.dp.toPx()))
    } else drawCircle(theme.edge.copy(alpha = 0.15f), arm * 0.23f, Offset(c, c))
    if (pressed.isNotEmpty()) {
        clipPath(cross) {
            pressed.forEach { key ->
                arms[key]?.let { (topLeft, area) -> drawRect(lit, topLeft, area) }
            }
        }
    }
    drawPath(cross, theme.edge.copy(alpha = 0.3f), style = outline)
    arrows.forEach { (key, path) ->
        drawPath(path, theme.edge.copy(alpha = if (key in pressed) 1f else 0.8f))
    }
}

/**
 * Full deflection needs only a short thumb travel. With a floating stick the base jumps to where the
 * thumb lands, so a touch slightly off-centre never starts with an unwanted push.
 */
@Composable
private fun TouchStick(
    view: android.view.View?,
    extent: Dp,
    theme: TouchTheme,
    tuning: TouchTuning,
    onMotion: (Int, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    source: Int = GLRetroView.MOTION_SOURCE_ANALOG_LEFT,
    depth: Boolean = false,
    onDigitalKey: ((Int, Int) -> Unit)? = null,
    buzz: () -> Unit = {},
    buzzRelease: () -> Unit = {},
    floating: Boolean = false
) {
    var base by remember { mutableStateOf<Offset?>(null) }
    var thumb by remember { mutableStateOf(Offset.Zero) }
    val stickDescription = stringResource(R.string.pad_left_stick)
    val input = if (view == null) Modifier else Modifier.pointerInput(view, tuning, source, extent, onDigitalKey != null, floating) {
        val home = Offset(size.width / 2f, size.height / 2f)
        val limit = size.width * tuning.stickTravel
        var currentKeys = emptySet<Int>()
        fun updateDigital(next: Set<Int>) {
            val digital = onDigitalKey ?: return
            if (next == currentKeys) return
            val released = currentKeys - next
            released.forEach { runCatching { digital(KeyEvent.ACTION_UP, it) } }
            val added = next - currentKeys
            added.forEach { runCatching { digital(KeyEvent.ACTION_DOWN, it) } }
            if (released.isNotEmpty()) buzzRelease()
            if (added.isNotEmpty()) buzz()
            currentKeys = next
        }
        fun release() {
            base = null
            thumb = Offset.Zero
            if (onDigitalKey != null) updateDigital(emptySet())
            else runCatching { onMotion(source, 0f, 0f) }
        }
        fun move(origin: Offset, position: Offset) {
            val delta = position - origin
            val distance = delta.getDistance()
            val reach = (distance / limit).coerceAtMost(1f)
            val direction = if (distance > 0f) delta / distance else Offset.Zero
            val dead = tuning.stickDeadZone
            val magnitude = if (reach < dead) 0f else (reach - dead) / (1f - dead)
            thumb = direction * (reach * limit)
            if (onDigitalKey != null) {
                updateDigital(dpadKeys(position, origin, limit, tuning.dpadDeadZone, currentKeys))
            } else {
                runCatching {
                    onMotion(
                        source,
                        direction.x * magnitude,
                        direction.y * magnitude
                    )
                }
            }
        }
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val finger = event.changes.firstOrNull { it.pressed }
                    event.changes.forEach { it.consume() }
                    if (finger == null) {
                        release()
                    } else {
                        val origin = base ?: (if (tuning.floatingStick || floating) finger.position else home)
                            .also { base = it }
                        move(origin, finger.position)
                    }
                }
            }
        } finally {
            release()
        }
    }
    Box(
        modifier
            .size(extent)
            .edgeGestureZone(view != null)
            .semantics { contentDescription = stickDescription }
            .then(input)
            .drawBehind {
                val radius = size.minDimension / 2f
                val origin = base ?: center
                val touching = base != null
                if (depth) drawCircle(Brush.verticalGradient(listOf(Color.Black, theme.dpad)), radius, center)
                else drawCircle(theme.dpad.copy(alpha = theme.fillAlpha * 0.75f), radius, center)
                drawCircle(theme.edge.copy(alpha = 0.6f), radius, center, style = Stroke(1.5.dp.toPx()))
                // The overlay layer clips to this box, so drawn parts are kept inside the base disc.
                fun inside(point: Offset, room: Float): Offset {
                    val offset = point - center
                    val distance = offset.getDistance()
                    return if (distance <= room) point else center + offset * (room / distance)
                }
                if (touching && origin != center) {
                    drawCircle(theme.edge.copy(alpha = 0.18f), radius * 0.62f, inside(origin, radius * 0.38f), style = Stroke(1.dp.toPx()))
                }
                val knob = inside(origin + thumb, radius * 0.64f)
                if (depth) {
                    drawCircle(Color.Black.copy(alpha = 0.65f), radius * 0.38f, knob + Offset(0f, 3.dp.toPx()))
                    drawCircle(Brush.verticalGradient(listOf(lerp(theme.dpad, Color.White, 0.26f), theme.dpad,
                        Color.Black)), radius * 0.36f, knob)
                } else drawCircle(theme.edge.copy(alpha = if (touching) 0.9f else 0.8f), radius * 0.36f, knob)
                drawCircle(theme.dpad.copy(alpha = 0.5f), radius * 0.36f, knob, style = Stroke(1.5.dp.toPx()))
            }
    )
}

/** Shoulder and system keys; the touch target is padded beyond the drawn key. */
@Composable
private fun TouchKey(
    spec: TouchKeySpec,
    width: Dp,
    height: Dp,
    shape: Shape,
    theme: TouchTheme,
    tuning: TouchTuning,
    view: android.view.View,
    buzz: () -> Unit,
    buzzRelease: () -> Unit,
    onKey: (Int, Int) -> Unit,
    depth: Boolean = false
) {
    var down by remember { mutableStateOf(false) }
    Box(
        Modifier
            .edgeGestureZone(true)
            .pointerInput(view, spec.key) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    down = true
                    runCatching { onKey(KeyEvent.ACTION_DOWN, spec.key) }
                    buzz()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        down = false
                        runCatching { onKey(KeyEvent.ACTION_UP, spec.key) }
                        buzzRelease()
                    }
                }
            }
            .padding(tuning.keyPad)
    ) {
        Box(
            Modifier
                .size(width, height)
                .keySurface(theme, shape, down, depth),
            contentAlignment = Alignment.Center
        ) {
            Text(
                spec.label,
                style = MaterialTheme.typography.labelSmall,
                color = (theme.glyph ?: contrastOn(theme.key)).copy(alpha = 0.92f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
