package com.retrobit.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.retrobit.app.data.SettingsData

/** Enriches bespoke dark retro schemes with a smooth Material 3 surfaceContainer elevation ladder. */
private fun ColorScheme.withTonalSurfaceLadder(): ColorScheme = copy(
    surfaceDim = background,
    surfaceContainerLowest = lerp(background, Color.Black, 0.35f),
    surfaceContainerLow = lerp(background, surface, 0.55f),
    surfaceContainer = surface,
    surfaceContainerHigh = lerp(surface, surfaceVariant, 0.55f),
    surfaceContainerHighest = surfaceVariant,
    surfaceBright = lerp(surfaceVariant, onSurface, 0.08f)
)

private val AmberScheme = darkColorScheme(
    primary = Color(0xFFFFB000),
    onPrimary = Color(0xFF241700),
    primaryContainer = Color(0xFF3A2500),
    onPrimaryContainer = Color(0xFFFFE0A8),
    secondary = Color(0xFFFF8A00),
    onSecondary = Color(0xFF241000),
    secondaryContainer = Color(0xFF3D2000),
    onSecondaryContainer = Color(0xFFFFD59A),
    tertiary = Color(0xFFFFD166),
    onTertiary = Color(0xFF2A1D00),
    background = Color(0xFF0A0600),
    onBackground = Color(0xFFFFD79A),
    surface = Color(0xFF140D00),
    onSurface = Color(0xFFFFD79A),
    surfaceVariant = Color(0xFF221600),
    onSurfaceVariant = Color(0xFFC99A4D),
    outline = Color(0xFF6B4A00),
    outlineVariant = Color(0xFF3A2800),
    error = Color(0xFFFF6B5C),
    onError = Color(0xFF2A0500)
).withTonalSurfaceLadder()

private val GreenScheme = darkColorScheme(
    primary = Color(0xFF45FF7A),
    onPrimary = Color(0xFF00220B),
    primaryContainer = Color(0xFF0A3D1C),
    onPrimaryContainer = Color(0xFFB7FFC9),
    secondary = Color(0xFF00C853),
    onSecondary = Color(0xFF00210C),
    secondaryContainer = Color(0xFF063A18),
    onSecondaryContainer = Color(0xFF9CFFB8),
    tertiary = Color(0xFFB6FF9E),
    onTertiary = Color(0xFF0A2A00),
    background = Color(0xFF000800),
    onBackground = Color(0xFFB7FFC9),
    surface = Color(0xFF021400),
    onSurface = Color(0xFFB7FFC9),
    surfaceVariant = Color(0xFF062400),
    onSurfaceVariant = Color(0xFF6FBF84),
    outline = Color(0xFF1F5A30),
    outlineVariant = Color(0xFF0F3319),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF2A000A)
).withTonalSurfaceLadder()

private val NintendoScheme = darkColorScheme(
    primary = Color(0xFFE60012),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5A0007),
    onPrimaryContainer = Color(0xFFFFD9DB),
    secondary = Color(0xFF00A0E9),
    onSecondary = Color(0xFF00131F),
    secondaryContainer = Color(0xFF003A57),
    onSecondaryContainer = Color(0xFFC2E9FF),
    tertiary = Color(0xFFFFC400),
    onTertiary = Color(0xFF2A2000),
    background = Color(0xFF0C0C11),
    onBackground = Color(0xFFF4F4F8),
    surface = Color(0xFF17171E),
    onSurface = Color(0xFFF4F4F8),
    surfaceVariant = Color(0xFF232330),
    onSurfaceVariant = Color(0xFFB0B0C0),
    outline = Color(0xFF3A3A4A),
    outlineVariant = Color(0xFF262633),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF2A000A)
).withTonalSurfaceLadder()

private val SegaScheme = darkColorScheme(
    primary = Color(0xFF1E90FF),
    onPrimary = Color(0xFF00142B),
    primaryContainer = Color(0xFF073A6B),
    onPrimaryContainer = Color(0xFFCBE6FF),
    secondary = Color(0xFFFFB300),
    onSecondary = Color(0xFF2A1D00),
    secondaryContainer = Color(0xFF4A3200),
    onSecondaryContainer = Color(0xFFFFE3A8),
    tertiary = Color(0xFFFF4D6D),
    onTertiary = Color(0xFF2A000A),
    background = Color(0xFF050B18),
    onBackground = Color(0xFFE9F1FF),
    surface = Color(0xFF0C1526),
    onSurface = Color(0xFFE9F1FF),
    surfaceVariant = Color(0xFF14223A),
    onSurfaceVariant = Color(0xFF9DB2D0),
    outline = Color(0xFF29405F),
    outlineVariant = Color(0xFF172B45),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF2A000A)
).withTonalSurfaceLadder()

private val PsxScheme = darkColorScheme(
    primary = Color(0xFF4A9BFF),
    onPrimary = Color(0xFF001B3D),
    primaryContainer = Color(0xFF0B3B78),
    onPrimaryContainer = Color(0xFFD3E6FF),
    secondary = Color(0xFFB6C2D4),
    onSecondary = Color(0xFF15202E),
    secondaryContainer = Color(0xFF2E3A4C),
    onSecondaryContainer = Color(0xFFE1E8F2),
    tertiary = Color(0xFFE60012),
    onTertiary = Color.White,
    background = Color(0xFF0A0A10),
    onBackground = Color(0xFFEDEFF5),
    surface = Color(0xFF14141C),
    onSurface = Color(0xFFEDEFF5),
    surfaceVariant = Color(0xFF20202B),
    onSurfaceVariant = Color(0xFFA7A9B8),
    outline = Color(0xFF3A3A48),
    outlineVariant = Color(0xFF24242F),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF2A000A)
).withTonalSurfaceLadder()

@Composable
fun RetrobitTheme(
    themeId: String = SettingsData.THEME_DUSK,
    paletteId: String = SettingsData.PALETTE_ORION,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val scheme = remember(themeId, paletteId, systemDark) {
        val palette = orionPaletteById(paletteId)
        when (themeId) {
            SettingsData.THEME_LIGHT -> palette.light
            SettingsData.THEME_DUSK -> palette.dusk
            SettingsData.THEME_DARK -> palette.dark
            SettingsData.THEME_OLED -> palette.oled
            SettingsData.THEME_SYSTEM -> if (systemDark) palette.dark else palette.light
            SettingsData.THEME_AMBER -> AmberScheme
            SettingsData.THEME_GREEN -> GreenScheme
            SettingsData.THEME_NINTENDO -> NintendoScheme
            SettingsData.THEME_SEGA -> SegaScheme
            SettingsData.THEME_PSX -> PsxScheme
            else -> palette.dusk
        }
    }
    val lightBars = scheme.isLightSurface
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = RetroTypography,
        content = content
    )
}
