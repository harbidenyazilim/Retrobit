/*
 * Calming Material 3 tonal palettes (Light, Dusk, Dark, OLED).
 * Portions derived from Orion Store (https://github.com/RookieEnough/Orion-Store),
 * Copyright (C) The Orion Store Authors, licensed under GPL-3.0-only.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.retrobit.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

class OrionPalette(
    val id: String,
    val label: String,
    val seedPrimary: Color,
    val seedTertiary: Color,
    val light: ColorScheme,
    val dark: ColorScheme,
    val dusk: ColorScheme,
    val oled: ColorScheme
) {
    fun scheme(mode: String): ColorScheme = when (mode) {
        "light" -> light
        "dusk" -> dusk
        "oled" -> oled
        else -> dark
    }
}

val OrionSafe = Color(0xFF10B981)
val OrionCaution = Color(0xFFF59E0B)

val ColorScheme.isLightSurface: Boolean
    get() = (0.299f * background.red + 0.587f * background.green + 0.114f * background.blue) > 0.5f

private val OrionLight = lightColorScheme(
    primary = Color(0xFF4C4ECD), onPrimary = Color(0xFFFBF7FF),
    primaryContainer = Color(0xFF7478F8), onPrimaryContainer = Color(0xFF000000),
    inversePrimary = Color(0xFF8083FF),
    secondary = Color(0xFF5C5D78), onSecondary = Color(0xFFFBF7FF),
    secondaryContainer = Color(0xFFE1E0FF), onSecondaryContainer = Color(0xFF4F4F6A),
    tertiary = Color(0xFF456900), onTertiary = Color(0xFFEFFFD1),
    tertiaryContainer = Color(0xFFCCFE82), onTertiaryContainer = Color(0xFF406200),
    background = Color(0xFFFCF8FE), onBackground = Color(0xFF32323B),
    surface = Color(0xFFFCF8FE), onSurface = Color(0xFF32323B),
    surfaceVariant = Color(0xFFE4E1ED), onSurfaceVariant = Color(0xFF5F5E68),
    surfaceTint = Color(0xFF4C4ECD),
    inverseSurface = Color(0xFF0E0E12), inverseOnSurface = Color(0xFF9E9CA2),
    error = Color(0xFFA8364B), onError = Color(0xFFFFF7F7),
    errorContainer = Color(0xFFF97386), onErrorContainer = Color(0xFF6E0523),
    outline = Color(0xFF7B7984), outlineVariant = Color(0xFFB3B0BC),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFCF8FE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F2FB),
    surfaceContainer = Color(0xFFF0ECF6),
    surfaceContainerHigh = Color(0xFFEAE7F1),
    surfaceContainerHighest = Color(0xFFE4E1ED),
    surfaceDim = Color(0xFFDBD8E4)
)

private val OrionDark = darkColorScheme(
    primary = Color(0xFFC0C1FF), onPrimary = Color(0xFF2A29AD),
    primaryContainer = Color(0xFF3F40C0), onPrimaryContainer = Color(0xFFE2E0FF),
    inversePrimary = Color(0xFF4C4ECD),
    secondary = Color(0xFFC5C4E3), onSecondary = Color(0xFF3D3E58),
    secondaryContainer = Color(0xFF393953), onSecondaryContainer = Color(0xFFBDBCDC),
    tertiary = Color(0xFFF1FFD4), onTertiary = Color(0xFF456900),
    tertiaryContainer = Color(0xFFCAFB80), onTertiaryContainer = Color(0xFF3F6000),
    background = Color(0xFF0E0E12), onBackground = Color(0xFFE7E4F0),
    surface = Color(0xFF0E0E12), onSurface = Color(0xFFE7E4F0),
    surfaceVariant = Color(0xFF25252E), onSurfaceVariant = Color(0xFFACAAB5),
    surfaceTint = Color(0xFFC0C1FF),
    inverseSurface = Color(0xFFFCF8FE), inverseOnSurface = Color(0xFF55545A),
    error = Color(0xFFF97386), onError = Color(0xFF490013),
    errorContainer = Color(0xFF871C34), onErrorContainer = Color(0xFFFF97A3),
    outline = Color(0xFF76747F), outlineVariant = Color(0xFF484750),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2C2B34),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF131318),
    surfaceContainer = Color(0xFF191920),
    surfaceContainerHigh = Color(0xFF1F1F26),
    surfaceContainerHighest = Color(0xFF25252E),
    surfaceDim = Color(0xFF0E0E12)
)

private val IndigoDefaultPalette = OrionPalette(
    id = "indigo", label = "Indigo",
    seedPrimary = Color(0xFF6366F1), seedTertiary = Color(0xFFA3E635),
    light = OrionLight, dark = OrionDark,
    dusk = OrionDark.copy(
        background = Color(0xFF1E1E2E), surface = Color(0xFF1E1E2E), surfaceDim = Color(0xFF1E1E2E),
        surfaceBright = Color(0xFF4A4A5B), surfaceContainerLowest = Color(0xFF161625),
        surfaceContainerLow = Color(0xFF242434), surfaceContainer = Color(0xFF2A2B3B),
        surfaceContainerHigh = Color(0xFF333344), surfaceContainerHighest = Color(0xFF3C3C4D),
        surfaceVariant = Color(0xFF3C3C4D), onSurfaceVariant = Color(0xFFBAB9D5),
        outlineVariant = Color(0xFF4E4E66)
    ),
    oled = OrionDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0E0E12),
        surfaceContainer = Color(0xFF151519), surfaceContainerHigh = Color(0xFF1B1B20),
        surfaceContainerHighest = Color(0xFF242328), surfaceVariant = Color(0xFF242328),
        surfaceBright = Color(0xFF303035)
    )
)

private val OceanLight = lightColorScheme(
    primary = Color(0xFF006592), onPrimary = Color(0xFFF5F9FF),
    primaryContainer = Color(0xFF31B8FF), onPrimaryContainer = Color(0xFF00324A),
    inversePrimary = Color(0xFF31B8FF),
    secondary = Color(0xFF4A6274), onSecondary = Color(0xFFF5F9FF),
    secondaryContainer = Color(0xFFCDE6FB), onSecondaryContainer = Color(0xFF3D5466),
    tertiary = Color(0xFF9C414F), onTertiary = Color(0xFFFFF7F7),
    tertiaryContainer = Color(0xFFFD8D9A), onTertiaryContainer = Color(0xFF5D1021),
    background = Color(0xFFF8F9FD), onBackground = Color(0xFF2C3339),
    surface = Color(0xFFF8F9FD), onSurface = Color(0xFF2C3339),
    surfaceVariant = Color(0xFFDDE3EB), onSurfaceVariant = Color(0xFF596066),
    surfaceTint = Color(0xFF006592),
    inverseSurface = Color(0xFF0B0F11), inverseOnSurface = Color(0xFF9B9DA1),
    error = Color(0xFFA83836), onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFFA746F), onErrorContainer = Color(0xFF6E0A12),
    outline = Color(0xFF757B82), outlineVariant = Color(0xFFACB3BA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF8F9FD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4F9),
    surfaceContainer = Color(0xFFEAEEF4),
    surfaceContainerHigh = Color(0xFFE3E9EF),
    surfaceContainerHighest = Color(0xFFDDE3EB),
    surfaceDim = Color(0xFFD4DBE2)
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFF89CEFF), onPrimary = Color(0xFF004564),
    primaryContainer = Color(0xFF00A8EE), onPrimaryContainer = Color(0xFF002335),
    inversePrimary = Color(0xFF006591),
    secondary = Color(0xFFB1CADE), onSecondary = Color(0xFF2B4354),
    secondaryContainer = Color(0xFF263E4F), onSecondaryContainer = Color(0xFFAAC2D7),
    tertiary = Color(0xFFFFA2AB), onTertiary = Color(0xFF6A1B2A),
    tertiaryContainer = Color(0xFFFD8D9A), onTertiaryContainer = Color(0xFF5D1021),
    background = Color(0xFF0B0F11), onBackground = Color(0xFFDFE6EE),
    surface = Color(0xFF0B0F11), onSurface = Color(0xFFDFE6EE),
    surfaceVariant = Color(0xFF20272C), onSurfaceVariant = Color(0xFFA5ACB3),
    surfaceTint = Color(0xFF89CEFF),
    inverseSurface = Color(0xFFF8F9FD), inverseOnSurface = Color(0xFF525559),
    error = Color(0xFFFA746F), onError = Color(0xFF490006),
    errorContainer = Color(0xFF871F21), onErrorContainer = Color(0xFFFF9993),
    outline = Color(0xFF6F767D), outlineVariant = Color(0xFF42494F),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF262D33),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0F1418),
    surfaceContainer = Color(0xFF151A1E),
    surfaceContainerHigh = Color(0xFF1B2025),
    surfaceContainerHighest = Color(0xFF20272C),
    surfaceDim = Color(0xFF0B0F11)
)

private val OceanPalette = OrionPalette(
    id = "ocean", label = "Ocean",
    seedPrimary = Color(0xFF0EA5E9), seedTertiary = Color(0xFFFB7185),
    light = OceanLight, dark = OceanDark,
    dusk = OceanDark.copy(
        background = Color(0xFF13212B), surface = Color(0xFF13212B), surfaceDim = Color(0xFF13212B),
        surfaceBright = Color(0xFF3F4D58), surfaceContainerLowest = Color(0xFF0B1923),
        surfaceContainerLow = Color(0xFF192731), surfaceContainer = Color(0xFF202E38),
        surfaceContainerHigh = Color(0xFF293641), surfaceContainerHighest = Color(0xFF313F4A),
        surfaceVariant = Color(0xFF313F4A), onSurfaceVariant = Color(0xFFA9BED0),
        outlineVariant = Color(0xFF3E5262)
    ),
    oled = OceanDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0B0F11),
        surfaceContainer = Color(0xFF131619), surfaceContainerHigh = Color(0xFF191C1F),
        surfaceContainerHighest = Color(0xFF212427), surfaceVariant = Color(0xFF212427),
        surfaceBright = Color(0xFF2E3134)
    )
)

private val ForestLight = lightColorScheme(
    primary = Color(0xFF196D33), onPrimary = Color(0xFFE9FFE6),
    primaryContainer = Color(0xFFA2F6AB), onPrimaryContainer = Color(0xFF005F27),
    inversePrimary = Color(0xFFAAFEB3),
    secondary = Color(0xFF4D654E), onSecondary = Color(0xFFE9FFE6),
    secondaryContainer = Color(0xFFCEEACD), onSecondaryContainer = Color(0xFF405741),
    tertiary = Color(0xFF865400), onTertiary = Color(0xFFFFF7F3),
    tertiaryContainer = Color(0xFFFFAD3B), onTertiaryContainer = Color(0xFF543300),
    background = Color(0xFFF8FAF3), onBackground = Color(0xFF2D342C),
    surface = Color(0xFFF8FAF3), onSurface = Color(0xFF2D342C),
    surfaceVariant = Color(0xFFDDE5D9), onSurfaceVariant = Color(0xFF596158),
    surfaceTint = Color(0xFF196D33),
    inverseSurface = Color(0xFF0C0F0B), inverseOnSurface = Color(0xFF9B9E98),
    error = Color(0xFFA73B21), onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFFD795A), onErrorContainer = Color(0xFF6E1400),
    outline = Color(0xFF757D73), outlineVariant = Color(0xFFACB4A9),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF8FAF3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5EC),
    surfaceContainer = Color(0xFFEAF0E6),
    surfaceContainerHigh = Color(0xFFE4EAE0),
    surfaceContainerHighest = Color(0xFFDDE5D9),
    surfaceDim = Color(0xFFD4DCD1)
)

private val ForestDark = darkColorScheme(
    primary = Color(0xFF87D991), onPrimary = Color(0xFF004B1D),
    primaryContainer = Color(0xFF016027), onPrimaryContainer = Color(0xFFA3F6AC),
    inversePrimary = Color(0xFF196D33),
    secondary = Color(0xFFB3CEB1), onSecondary = Color(0xFF2F4631),
    secondaryContainer = Color(0xFF2A412C), onSecondaryContainer = Color(0xFFACC6AA),
    tertiary = Color(0xFFFFC073), onTertiary = Color(0xFF613C00),
    tertiaryContainer = Color(0xFFFFAD3B), onTertiaryContainer = Color(0xFF543300),
    background = Color(0xFF0C0F0B), onBackground = Color(0xFFE0E8DC),
    surface = Color(0xFF0C0F0B), onSurface = Color(0xFFE0E8DC),
    surfaceVariant = Color(0xFF202820), onSurfaceVariant = Color(0xFFA5ADA2),
    surfaceTint = Color(0xFF87D991),
    inverseSurface = Color(0xFFF8FAF3), inverseOnSurface = Color(0xFF525651),
    error = Color(0xFFF97758), onError = Color(0xFF450900),
    errorContainer = Color(0xFF85230A), onErrorContainer = Color(0xFFFF9B82),
    outline = Color(0xFF70786E), outlineVariant = Color(0xFF424A41),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF272E26),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF101510),
    surfaceContainer = Color(0xFF151B15),
    surfaceContainerHigh = Color(0xFF1B211B),
    surfaceContainerHighest = Color(0xFF202820),
    surfaceDim = Color(0xFF0C0F0B)
)

private val ForestPalette = OrionPalette(
    id = "forest", label = "Forest",
    seedPrimary = Color(0xFF16A34A), seedTertiary = Color(0xFFF59E0B),
    light = ForestLight, dark = ForestDark,
    dusk = ForestDark.copy(
        background = Color(0xFF152316), surface = Color(0xFF152316), surfaceDim = Color(0xFF152316),
        surfaceBright = Color(0xFF404F40), surfaceContainerLowest = Color(0xFF0D1B0F),
        surfaceContainerLow = Color(0xFF1B291C), surfaceContainer = Color(0xFF212F22),
        surfaceContainerHigh = Color(0xFF2A382A), surfaceContainerHighest = Color(0xFF334133),
        surfaceVariant = Color(0xFF334133), onSurfaceVariant = Color(0xFFAAC2A9),
        outlineVariant = Color(0xFF415541)
    ),
    oled = ForestDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0C0F0B),
        surfaceContainer = Color(0xFF131713), surfaceContainerHigh = Color(0xFF191D18),
        surfaceContainerHighest = Color(0xFF212520), surfaceVariant = Color(0xFF212520),
        surfaceBright = Color(0xFF2E312D)
    )
)

private val SunsetLight = lightColorScheme(
    primary = Color(0xFF9E4400), onPrimary = Color(0xFFFFF7F5),
    primaryContainer = Color(0xFFF77F37), onPrimaryContainer = Color(0xFF3F1700),
    inversePrimary = Color(0xFFF77F37),
    secondary = Color(0xFF7C5743), onSecondary = Color(0xFFFFF7F5),
    secondaryContainer = Color(0xFFFFDBCA), onSecondaryContainer = Color(0xFF6D4937),
    tertiary = Color(0xFF6950A4), onTertiary = Color(0xFFFDF7FF),
    tertiaryContainer = Color(0xFFBA9FFA), onTertiaryContainer = Color(0xFF371B70),
    background = Color(0xFFFFF8F6), onBackground = Color(0xFF3D2F29),
    surface = Color(0xFFFFF8F6), onSurface = Color(0xFF3D2F29),
    surfaceVariant = Color(0xFFF5DED3), onSurfaceVariant = Color(0xFF6D5C54),
    surfaceTint = Color(0xFF9E4400),
    inverseSurface = Color(0xFF130D0A), inverseOnSurface = Color(0xFFA79A95),
    error = Color(0xFFA73B21), onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFFD795A), onErrorContainer = Color(0xFF6E1400),
    outline = Color(0xFF89776E), outlineVariant = Color(0xFFC3AEA4),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFF8F6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1EB),
    surfaceContainer = Color(0xFFFEEAE1),
    surfaceContainerHigh = Color(0xFFF9E4DB),
    surfaceContainerHighest = Color(0xFFF5DED3),
    surfaceDim = Color(0xFFECD5CB)
)

private val SunsetDark = darkColorScheme(
    primary = Color(0xFFFFB690), onPrimary = Color(0xFF6E2D00),
    primaryContainer = Color(0xFFB54E00), onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF9E4400),
    secondary = Color(0xFFEDBCA4), onSecondary = Color(0xFF593827),
    secondaryContainer = Color(0xFF543422), onSecondaryContainer = Color(0xFFE5B59D),
    tertiary = Color(0xFFC6AFFF), onTertiary = Color(0xFF41277B),
    tertiaryContainer = Color(0xFFBA9FFA), onTertiaryContainer = Color(0xFF371B70),
    background = Color(0xFF130D0A), onBackground = Color(0xFFF8E1D6),
    surface = Color(0xFF130D0A), onSurface = Color(0xFFF8E1D6),
    surfaceVariant = Color(0xFF30231C), onSurfaceVariant = Color(0xFFBCA79D),
    surfaceTint = Color(0xFFFFB690),
    inverseSurface = Color(0xFFFFF8F6), inverseOnSurface = Color(0xFF5D534E),
    error = Color(0xFFF97758), onError = Color(0xFF450900),
    errorContainer = Color(0xFF85230A), onErrorContainer = Color(0xFFFF9B82),
    outline = Color(0xFF847269), outlineVariant = Color(0xFF54453D),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF372922),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF1A120D),
    surfaceContainer = Color(0xFF211712),
    surfaceContainerHigh = Color(0xFF281D18),
    surfaceContainerHighest = Color(0xFF30231C),
    surfaceDim = Color(0xFF130D0A)
)

private val SunsetPalette = OrionPalette(
    id = "sunset", label = "Sunset",
    seedPrimary = Color(0xFFF97316), seedTertiary = Color(0xFF8B5CF6),
    light = SunsetLight, dark = SunsetDark,
    dusk = SunsetDark.copy(
        background = Color(0xFF2E1B10), surface = Color(0xFF2E1B10), surfaceDim = Color(0xFF2E1B10),
        surfaceBright = Color(0xFF5F4639), surfaceContainerLowest = Color(0xFF251309),
        surfaceContainerLow = Color(0xFF352116), surfaceContainer = Color(0xFF3C271C),
        surfaceContainerHigh = Color(0xFF463024), surfaceContainerHighest = Color(0xFF50382C),
        surfaceVariant = Color(0xFF50382C), onSurfaceVariant = Color(0xFFDEB29D),
        outlineVariant = Color(0xFF694938)
    ),
    oled = SunsetDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF130D0A),
        surfaceContainer = Color(0xFF1B1411), surfaceContainerHigh = Color(0xFF211A16),
        surfaceContainerHighest = Color(0xFF2A221E), surfaceVariant = Color(0xFF2A221E),
        surfaceBright = Color(0xFF372F2B)
    )
)

private val RoseLight = lightColorScheme(
    primary = Color(0xFFA3356A), onPrimary = Color(0xFFFFF7F7),
    primaryContainer = Color(0xFFFB7BB3), onPrimaryContainer = Color(0xFF54002F),
    inversePrimary = Color(0xFFFB7BB3),
    secondary = Color(0xFF795562), onSecondary = Color(0xFFFFF7F7),
    secondaryContainer = Color(0xFFFFD9E4), onSecondaryContainer = Color(0xFF6A4855),
    tertiary = Color(0xFF006B60), onTertiary = Color(0xFFE2FFF8),
    tertiaryContainer = Color(0xFF8DFFEC), onTertiaryContainer = Color(0xFF006258),
    background = Color(0xFFFFF8F8), onBackground = Color(0xFF3C2F33),
    surface = Color(0xFFFFF8F8), onSurface = Color(0xFF3C2F33),
    surfaceVariant = Color(0xFFF2DDE3), onSurfaceVariant = Color(0xFF6B5B60),
    surfaceTint = Color(0xFFA3356A),
    inverseSurface = Color(0xFF130D0F), inverseOnSurface = Color(0xFFA69A9D),
    error = Color(0xFFA8364B), onError = Color(0xFFFFF7F7),
    errorContainer = Color(0xFFF97386), onErrorContainer = Color(0xFF6E0523),
    outline = Color(0xFF87767B), outlineVariant = Color(0xFFC0ADB2),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFF8F8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF0F3),
    surfaceContainer = Color(0xFFFCE9EE),
    surfaceContainerHigh = Color(0xFFF7E3E8),
    surfaceContainerHighest = Color(0xFFF2DDE3),
    surfaceDim = Color(0xFFEAD5DA)
)

private val RoseDark = darkColorScheme(
    primary = Color(0xFFFFB0CD), onPrimary = Color(0xFF7B124A),
    primaryContainer = Color(0xFF93285D), onPrimaryContainer = Color(0xFFFFDAE5),
    inversePrimary = Color(0xFFA3356A),
    secondary = Color(0xFFE8BBC9), onSecondary = Color(0xFF573743),
    secondaryContainer = Color(0xFF52323E), onSecondaryContainer = Color(0xFFE0B3C2),
    tertiary = Color(0xFFE5FFF9), onTertiary = Color(0xFF006B60),
    tertiaryContainer = Color(0xFF8DFFEC), onTertiaryContainer = Color(0xFF006258),
    background = Color(0xFF130D0F), onBackground = Color(0xFFF5E0E6),
    surface = Color(0xFF130D0F), onSurface = Color(0xFFF5E0E6),
    surfaceVariant = Color(0xFF2F2227), onSurfaceVariant = Color(0xFFB9A6AB),
    surfaceTint = Color(0xFFFFB0CD),
    inverseSurface = Color(0xFFFFF8F8), inverseOnSurface = Color(0xFF5C5355),
    error = Color(0xFFF97386), onError = Color(0xFF490013),
    errorContainer = Color(0xFF871C34), onErrorContainer = Color(0xFFFF97A3),
    outline = Color(0xFF827176), outlineVariant = Color(0xFF524449),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF35292D),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF191114),
    surfaceContainer = Color(0xFF20171A),
    surfaceContainerHigh = Color(0xFF271D20),
    surfaceContainerHighest = Color(0xFF2F2227),
    surfaceDim = Color(0xFF130D0F)
)

private val RosePalette = OrionPalette(
    id = "rose", label = "Rose",
    seedPrimary = Color(0xFFEC4899), seedTertiary = Color(0xFF14B8A6),
    light = RoseLight, dark = RoseDark,
    dusk = RoseDark.copy(
        background = Color(0xFF2D1A21), surface = Color(0xFF2D1A21), surfaceDim = Color(0xFF2D1A21),
        surfaceBright = Color(0xFF5C454D), surfaceContainerLowest = Color(0xFF241219),
        surfaceContainerLow = Color(0xFF342027), surfaceContainer = Color(0xFF3B262E),
        surfaceContainerHigh = Color(0xFF442F36), surfaceContainerHighest = Color(0xFF4E373F),
        surfaceVariant = Color(0xFF4E373F), onSurfaceVariant = Color(0xFFD9B1BE),
        outlineVariant = Color(0xFF664753)
    ),
    oled = RoseDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF130D0F),
        surfaceContainer = Color(0xFF1A1416), surfaceContainerHigh = Color(0xFF211A1C),
        surfaceContainerHighest = Color(0xFF292224), surfaceVariant = Color(0xFF292224),
        surfaceBright = Color(0xFF362E31)
    )
)

private val GrapeLight = lightColorScheme(
    primary = Color(0xFF6B48BC), onPrimary = Color(0xFFFDF7FF),
    primaryContainer = Color(0xFFA986FE), onPrimaryContainer = Color(0xFF250060),
    inversePrimary = Color(0xFFA986FE),
    secondary = Color(0xFF635B77), onSecondary = Color(0xFFFDF7FF),
    secondaryContainer = Color(0xFFE9DDFF), onSecondaryContainer = Color(0xFF564D69),
    tertiary = Color(0xFF96426E), onTertiary = Color(0xFFFFF7F8),
    tertiaryContainer = Color(0xFFFF99CA), onTertiaryContainer = Color(0xFF641844),
    background = Color(0xFFFDF7FE), onBackground = Color(0xFF34313A),
    surface = Color(0xFFFDF7FE), onSurface = Color(0xFF34313A),
    surfaceVariant = Color(0xFFE7E0EC), onSurfaceVariant = Color(0xFF615D67),
    surfaceTint = Color(0xFF6B48BC),
    inverseSurface = Color(0xFF0F0D12), inverseOnSurface = Color(0xFFA09BA1),
    error = Color(0xFFA8364B), onError = Color(0xFFFFF7F7),
    errorContainer = Color(0xFFF97386), onErrorContainer = Color(0xFF6E0523),
    outline = Color(0xFF7E7983), outlineVariant = Color(0xFFB6B0BB),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFDF7FE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F1FA),
    surfaceContainer = Color(0xFFF2ECF5),
    surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE7E0EC),
    surfaceDim = Color(0xFFDED7E4)
)

private val GrapeDark = darkColorScheme(
    primary = Color(0xFFD0BCFF), onPrimary = Color(0xFF4B249B),
    primaryContainer = Color(0xFF5E3AAE), onPrimaryContainer = Color(0xFFEADEFF),
    inversePrimary = Color(0xFF6B48BC),
    secondary = Color(0xFFCDC1E2), onSecondary = Color(0xFF443C56),
    secondaryContainer = Color(0xFF3F3751), onSecondaryContainer = Color(0xFFC5BADA),
    tertiary = Color(0xFFFFAFD3), onTertiary = Color(0xFF70224E),
    tertiaryContainer = Color(0xFFFF99CA), onTertiaryContainer = Color(0xFF641844),
    background = Color(0xFF0F0D12), onBackground = Color(0xFFEAE3EF),
    surface = Color(0xFF0F0D12), onSurface = Color(0xFFEAE3EF),
    surfaceVariant = Color(0xFF27242D), onSurfaceVariant = Color(0xFFAFA9B4),
    surfaceTint = Color(0xFFD0BCFF),
    inverseSurface = Color(0xFFFDF7FE), inverseOnSurface = Color(0xFF575459),
    error = Color(0xFFF97386), onError = Color(0xFF490013),
    errorContainer = Color(0xFF871C34), onErrorContainer = Color(0xFFFF97A3),
    outline = Color(0xFF78737E), outlineVariant = Color(0xFF4A4650),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2E2B34),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF141218),
    surfaceContainer = Color(0xFF1B181F),
    surfaceContainerHigh = Color(0xFF211E26),
    surfaceContainerHighest = Color(0xFF27242D),
    surfaceDim = Color(0xFF0F0D12)
)

private val GrapePalette = OrionPalette(
    id = "grape", label = "Grape",
    seedPrimary = Color(0xFF8B5CF6), seedTertiary = Color(0xFFF472B6),
    light = GrapeLight, dark = GrapeDark,
    dusk = GrapeDark.copy(
        background = Color(0xFF221D2D), surface = Color(0xFF221D2D), surfaceDim = Color(0xFF221D2D),
        surfaceBright = Color(0xFF4E495A), surfaceContainerLowest = Color(0xFF1A1524),
        surfaceContainerLow = Color(0xFF282333), surfaceContainer = Color(0xFF2E2A3A),
        surfaceContainerHigh = Color(0xFF373243), surfaceContainerHighest = Color(0xFF403B4C),
        surfaceVariant = Color(0xFF403B4C), onSurfaceVariant = Color(0xFFC1B7D3),
        outlineVariant = Color(0xFF544C64)
    ),
    oled = GrapeDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0F0D12),
        surfaceContainer = Color(0xFF161519), surfaceContainerHigh = Color(0xFF1D1B1F),
        surfaceContainerHighest = Color(0xFF252328), surfaceVariant = Color(0xFF252328),
        surfaceBright = Color(0xFF322F34)
    )
)

private val MintLight = lightColorScheme(
    primary = Color(0xFF006D4A), onPrimary = Color(0xFFE6FFEE),
    primaryContainer = Color(0xFF89F5C1), onPrimaryContainer = Color(0xFF005C3E),
    inversePrimary = Color(0xFF89F5C1),
    secondary = Color(0xFF486555), onSecondary = Color(0xFFE6FFEE),
    secondaryContainer = Color(0xFFC9EAD6), onSecondaryContainer = Color(0xFF3A5848),
    tertiary = Color(0xFF5557A2), onTertiary = Color(0xFFFBF7FF),
    tertiaryContainer = Color(0xFFAAACFD), onTertiaryContainer = Color(0xFF282972),
    background = Color(0xFFF7FAF5), onBackground = Color(0xFF2B352F),
    surface = Color(0xFFF7FAF5), onSurface = Color(0xFF2B352F),
    surfaceVariant = Color(0xFFDBE5DD), onSurfaceVariant = Color(0xFF58615B),
    surfaceTint = Color(0xFF006D4A),
    inverseSurface = Color(0xFF0B0F0D), inverseOnSurface = Color(0xFF9A9E9A),
    error = Color(0xFFA83836), onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFFA746F), onErrorContainer = Color(0xFF6E0A12),
    outline = Color(0xFF737D76), outlineVariant = Color(0xFFAAB4AD),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF7FAF5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5EF),
    surfaceContainer = Color(0xFFE8F0E9),
    surfaceContainerHigh = Color(0xFFE2EAE3),
    surfaceContainerHighest = Color(0xFFDBE5DD),
    surfaceDim = Color(0xFFD2DDD4)
)

private val MintDark = darkColorScheme(
    primary = Color(0xFF6FDBA9), onPrimary = Color(0xFF004A31),
    primaryContainer = Color(0xFF038B5F), onPrimaryContainer = Color(0xFF000000),
    inversePrimary = Color(0xFF006D4A),
    secondary = Color(0xFFADCEBA), onSecondary = Color(0xFF294637),
    secondaryContainer = Color(0xFF244133), onSecondaryContainer = Color(0xFFA6C7B3),
    tertiary = Color(0xFFBABBFF), onTertiary = Color(0xFF32347C),
    tertiaryContainer = Color(0xFFAAACFD), onTertiaryContainer = Color(0xFF282972),
    background = Color(0xFF0B0F0D), onBackground = Color(0xFFDEE8DF),
    surface = Color(0xFF0B0F0D), onSurface = Color(0xFFDEE8DF),
    surfaceVariant = Color(0xFF1F2822), onSurfaceVariant = Color(0xFFA3AEA6),
    surfaceTint = Color(0xFF6FDBA9),
    inverseSurface = Color(0xFFF7FAF5), inverseOnSurface = Color(0xFF525652),
    error = Color(0xFFFA746F), onError = Color(0xFF490006),
    errorContainer = Color(0xFF871F21), onErrorContainer = Color(0xFFFF9993),
    outline = Color(0xFF6E7871), outlineVariant = Color(0xFF414A44),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF252E29),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0F1511),
    surfaceContainer = Color(0xFF141B17),
    surfaceContainerHigh = Color(0xFF1A211D),
    surfaceContainerHighest = Color(0xFF1F2822),
    surfaceDim = Color(0xFF0B0F0D)
)

private val MintPalette = OrionPalette(
    id = "mint", label = "Mint",
    seedPrimary = Color(0xFF10B981), seedTertiary = Color(0xFF6366F1),
    light = MintLight, dark = MintDark,
    dusk = MintDark.copy(
        background = Color(0xFF12231A), surface = Color(0xFF12231A), surfaceDim = Color(0xFF12231A),
        surfaceBright = Color(0xFF3D4F45), surfaceContainerLowest = Color(0xFF091B13),
        surfaceContainerLow = Color(0xFF182920), surfaceContainer = Color(0xFF1E3026),
        surfaceContainerHigh = Color(0xFF27392F), surfaceContainerHighest = Color(0xFF304238),
        surfaceVariant = Color(0xFF304238), onSurfaceVariant = Color(0xFFA6C2B1),
        outlineVariant = Color(0xFF3C5648)
    ),
    oled = MintDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0B0F0D),
        surfaceContainer = Color(0xFF121714), surfaceContainerHigh = Color(0xFF181D1A),
        surfaceContainerHighest = Color(0xFF202522), surfaceVariant = Color(0xFF202522),
        surfaceBright = Color(0xFF2D312E)
    )
)

private val MidnightLight = lightColorScheme(
    primary = Color(0xFF295DB1), onPrimary = Color(0xFFF9F8FF),
    primaryContainer = Color(0xFF6A97F0), onPrimaryContainer = Color(0xFF00193F),
    inversePrimary = Color(0xFF6A97F0),
    secondary = Color(0xFF545F78), onSecondary = Color(0xFFF9F8FF),
    secondaryContainer = Color(0xFFD8E2FF), onSecondaryContainer = Color(0xFF47526A),
    tertiary = Color(0xFF735D00), onTertiary = Color(0xFFFFF8EE),
    tertiaryContainer = Color(0xFFF9D147), onTertiaryContainer = Color(0xFF594700),
    background = Color(0xFFFAF9FE), onBackground = Color(0xFF2F323A),
    surface = Color(0xFFFAF9FE), onSurface = Color(0xFF2F323A),
    surfaceVariant = Color(0xFFE0E2ED), onSurfaceVariant = Color(0xFF5C5F68),
    surfaceTint = Color(0xFF295DB1),
    inverseSurface = Color(0xFF0D0E12), inverseOnSurface = Color(0xFF9C9CA2),
    error = Color(0xFFA83836), onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFFA746F), onErrorContainer = Color(0xFF6E0A12),
    outline = Color(0xFF787A84), outlineVariant = Color(0xFFAFB1BC),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFAF9FE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3FA),
    surfaceContainer = Color(0xFFEDEDF6),
    surfaceContainerHigh = Color(0xFFE7E7F1),
    surfaceContainerHighest = Color(0xFFE0E2ED),
    surfaceDim = Color(0xFFD8D9E4)
)

private val MidnightDark = darkColorScheme(
    primary = Color(0xFFADC6FF), onPrimary = Color(0xFF003D88),
    primaryContainer = Color(0xFF1650A3), onPrimaryContainer = Color(0xFFD9E3FF),
    inversePrimary = Color(0xFF295DB1),
    secondary = Color(0xFFBCC6E3), onSecondary = Color(0xFF364057),
    secondaryContainer = Color(0xFF313B52), onSecondaryContainer = Color(0xFFB4BFDC),
    tertiary = Color(0xFFFFE083), onTertiary = Color(0xFF645000),
    tertiaryContainer = Color(0xFFF9D147), onTertiaryContainer = Color(0xFF594700),
    background = Color(0xFF0D0E12), onBackground = Color(0xFFE3E5F0),
    surface = Color(0xFF0D0E12), onSurface = Color(0xFFE3E5F0),
    surfaceVariant = Color(0xFF23262D), onSurfaceVariant = Color(0xFFA9ABB5),
    surfaceTint = Color(0xFFADC6FF),
    inverseSurface = Color(0xFFFAF9FE), inverseOnSurface = Color(0xFF545559),
    error = Color(0xFFFA746F), onError = Color(0xFF490006),
    errorContainer = Color(0xFF871F21), onErrorContainer = Color(0xFFFF9993),
    outline = Color(0xFF73757E), outlineVariant = Color(0xFF454850),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF292C34),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF111318),
    surfaceContainer = Color(0xFF17191F),
    surfaceContainerHigh = Color(0xFF1D1F26),
    surfaceContainerHighest = Color(0xFF23262D),
    surfaceDim = Color(0xFF0D0E12)
)

private val MidnightPalette = OrionPalette(
    id = "midnight", label = "Midnight",
    seedPrimary = Color(0xFF3B82F6), seedTertiary = Color(0xFFFACC15),
    light = MidnightLight, dark = MidnightDark,
    dusk = MidnightDark.copy(
        background = Color(0xFF191F2D), surface = Color(0xFF191F2D), surfaceDim = Color(0xFF191F2D),
        surfaceBright = Color(0xFF454B5B), surfaceContainerLowest = Color(0xFF111725),
        surfaceContainerLow = Color(0xFF1F2634), surfaceContainer = Color(0xFF262C3A),
        surfaceContainerHigh = Color(0xFF2E3543), surfaceContainerHighest = Color(0xFF373E4D),
        surfaceVariant = Color(0xFF373E4D), onSurfaceVariant = Color(0xFFB2BBD4),
        outlineVariant = Color(0xFF475065)
    ),
    oled = MidnightDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0D0E12),
        surfaceContainer = Color(0xFF141519), surfaceContainerHigh = Color(0xFF1A1B1F),
        surfaceContainerHighest = Color(0xFF222428), surfaceVariant = Color(0xFF222428),
        surfaceBright = Color(0xFF2F3035)
    )
)

private val CyberLight = lightColorScheme(
    primary = Color(0xFF00687B), onPrimary = Color(0xFFEFFBFF),
    primaryContainer = Color(0xFF00D9FD), onPrimaryContainer = Color(0xFF004754),
    inversePrimary = Color(0xFF00D9FD),
    secondary = Color(0xFF44646D), onSecondary = Color(0xFFEFFBFF),
    secondaryContainer = Color(0xFFC6E8F3), onSecondaryContainer = Color(0xFF37565F),
    tertiary = Color(0xFF8D3F96), onTertiary = Color(0xFFFFF7FA),
    tertiaryContainer = Color(0xFFF199F7), onTertiaryContainer = Color(0xFF5E106A),
    background = Color(0xFFF6FAFB), onBackground = Color(0xFF2B3437),
    surface = Color(0xFFF6FAFB), onSurface = Color(0xFF2B3437),
    surfaceVariant = Color(0xFFDAE4E8), onSurfaceVariant = Color(0xFF576164),
    surfaceTint = Color(0xFF00687B),
    inverseSurface = Color(0xFF0A0F10), inverseOnSurface = Color(0xFF999D9F),
    error = Color(0xFFA83836), onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFFA746F), onErrorContainer = Color(0xFF6E0A12),
    outline = Color(0xFF737C80), outlineVariant = Color(0xFFAAB4B7),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF6FAFB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF4F7),
    surfaceContainer = Color(0xFFE8EFF2),
    surfaceContainerHigh = Color(0xFFE1E9EC),
    surfaceContainerHighest = Color(0xFFDAE4E8),
    surfaceDim = Color(0xFFD2DCDF)
)

private val CyberDark = darkColorScheme(
    primary = Color(0xFF74E3FF), onPrimary = Color(0xFF00515F),
    primaryContainer = Color(0xFF00D9FD), onPrimaryContainer = Color(0xFF004754),
    inversePrimary = Color(0xFF00687B),
    secondary = Color(0xFFABCCD6), onSecondary = Color(0xFF24454D),
    secondaryContainer = Color(0xFF1F4048), onSecondaryContainer = Color(0xFFA3C5CF),
    tertiary = Color(0xFFFBABFF), onTertiary = Color(0xFF691D74),
    tertiaryContainer = Color(0xFFF199F7), onTertiaryContainer = Color(0xFF5E106A),
    background = Color(0xFF0A0F10), onBackground = Color(0xFFDDE7EB),
    surface = Color(0xFF0A0F10), onSurface = Color(0xFFDDE7EB),
    surfaceVariant = Color(0xFF1E272A), onSurfaceVariant = Color(0xFFA3ADB0),
    surfaceTint = Color(0xFF74E3FF),
    inverseSurface = Color(0xFFF6FAFB), inverseOnSurface = Color(0xFF515657),
    error = Color(0xFFFA746F), onError = Color(0xFF490006),
    errorContainer = Color(0xFF871F21), onErrorContainer = Color(0xFFFF9993),
    outline = Color(0xFF6D777A), outlineVariant = Color(0xFF40494C),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF242E30),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0E1416),
    surfaceContainer = Color(0xFF141B1D),
    surfaceContainerHigh = Color(0xFF192123),
    surfaceContainerHighest = Color(0xFF1E272A),
    surfaceDim = Color(0xFF0A0F10)
)

private val CyberPalette = OrionPalette(
    id = "cyber", label = "Cyber",
    seedPrimary = Color(0xFF06B6D4), seedTertiary = Color(0xFFD946EF),
    light = CyberLight, dark = CyberDark,
    dusk = CyberDark.copy(
        background = Color(0xFF0F2227), surface = Color(0xFF0F2227), surfaceDim = Color(0xFF0F2227),
        surfaceBright = Color(0xFF3B4E54), surfaceContainerLowest = Color(0xFF061A1F),
        surfaceContainerLow = Color(0xFF15282E), surfaceContainer = Color(0xFF1C2F34),
        surfaceContainerHigh = Color(0xFF25383D), surfaceContainerHighest = Color(0xFF2E4146),
        surfaceVariant = Color(0xFF2E4146), onSurfaceVariant = Color(0xFFA3C0C9),
        outlineVariant = Color(0xFF39545C)
    ),
    oled = CyberDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0A0F10),
        surfaceContainer = Color(0xFF121618), surfaceContainerHigh = Color(0xFF181C1E),
        surfaceContainerHighest = Color(0xFF202426), surfaceVariant = Color(0xFF202426),
        surfaceBright = Color(0xFF2D3133)
    )
)

private val MonoLight = lightColorScheme(
    primary = Color(0xFF5D5F64), onPrimary = Color(0xFFF8F9FF),
    primaryContainer = Color(0xFFE1E2E8), onPrimaryContainer = Color(0xFF4F5257),
    inversePrimary = Color(0xFFF2F3FA),
    secondary = Color(0xFF5D5F64), onSecondary = Color(0xFFF8F9FF),
    secondaryContainer = Color(0xFFE1E2E8), onSecondaryContainer = Color(0xFF4F5257),
    tertiary = Color(0xFF5D5F64), onTertiary = Color(0xFFF8F9FF),
    tertiaryContainer = Color(0xFFF2F3FA), onTertiaryContainer = Color(0xFF595C61),
    background = Color(0xFFF9F9FE), onBackground = Color(0xFF2E333A),
    surface = Color(0xFFF9F9FE), onSurface = Color(0xFF2E333A),
    surfaceVariant = Color(0xFFDFE2EC), onSurfaceVariant = Color(0xFF5B5F67),
    surfaceTint = Color(0xFF5D5F64),
    inverseSurface = Color(0xFF0C0E12), inverseOnSurface = Color(0xFF9C9DA1),
    error = Color(0xFFA83836), onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFFA746F), onErrorContainer = Color(0xFF6E0A12),
    outline = Color(0xFF767B83), outlineVariant = Color(0xFFAEB2BB),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF9F9FE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F3FA),
    surfaceContainer = Color(0xFFEBEEF5),
    surfaceContainerHigh = Color(0xFFE5E8F0),
    surfaceContainerHighest = Color(0xFFDFE2EC),
    surfaceDim = Color(0xFFD6DAE4)
)

private val MonoDark = darkColorScheme(
    primary = Color(0xFFC5C6CC), onPrimary = Color(0xFF3E4045),
    primaryContainer = Color(0xFF505258), onPrimaryContainer = Color(0xFFE2E3E9),
    inversePrimary = Color(0xFF5D5F64),
    secondary = Color(0xFFC5C6CC), onSecondary = Color(0xFF3E4045),
    secondaryContainer = Color(0xFF393B40), onSecondaryContainer = Color(0xFFBDBFC5),
    tertiary = Color(0xFFF8F9FF), onTertiary = Color(0xFF5D5F64),
    tertiaryContainer = Color(0xFFEAEBF1), onTertiaryContainer = Color(0xFF54575C),
    background = Color(0xFF0C0E12), onBackground = Color(0xFFE2E5EF),
    surface = Color(0xFF0C0E12), onSurface = Color(0xFFE2E5EF),
    surfaceVariant = Color(0xFF21262D), onSurfaceVariant = Color(0xFFA7ABB4),
    surfaceTint = Color(0xFFC5C6CC),
    inverseSurface = Color(0xFFF9F9FE), inverseOnSurface = Color(0xFF535559),
    error = Color(0xFFFA746F), onError = Color(0xFF490006),
    errorContainer = Color(0xFF871F21), onErrorContainer = Color(0xFFFF9993),
    outline = Color(0xFF71767E), outlineVariant = Color(0xFF444850),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF282C34),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF111418),
    surfaceContainer = Color(0xFF161A1F),
    surfaceContainerHigh = Color(0xFF1C2026),
    surfaceContainerHighest = Color(0xFF21262D),
    surfaceDim = Color(0xFF0C0E12)
)

private val MonoPalette = OrionPalette(
    id = "mono", label = "Mono",
    seedPrimary = Color(0xFF64748B), seedTertiary = Color(0xFF94A3B8),
    light = MonoLight, dark = MonoDark,
    dusk = MonoDark.copy(
        background = Color(0xFF1D2024), surface = Color(0xFF1D2024), surfaceDim = Color(0xFF1D2024),
        surfaceBright = Color(0xFF494B51), surfaceContainerLowest = Color(0xFF15181C),
        surfaceContainerLow = Color(0xFF23262B), surfaceContainer = Color(0xFF292C31),
        surfaceContainerHigh = Color(0xFF32353A), surfaceContainerHighest = Color(0xFF3B3E43),
        surfaceVariant = Color(0xFF3B3E43), onSurfaceVariant = Color(0xFFBABBC1),
        outlineVariant = Color(0xFF4E5055)
    ),
    oled = MonoDark.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0C0E12),
        surfaceContainer = Color(0xFF141619), surfaceContainerHigh = Color(0xFF1A1C1F),
        surfaceContainerHighest = Color(0xFF222427), surfaceVariant = Color(0xFF222427),
        surfaceBright = Color(0xFF2E3034)
    )
)

val ORION_PALETTES: List<OrionPalette> = listOf(
    IndigoDefaultPalette,
    OceanPalette,
    ForestPalette,
    SunsetPalette,
    RosePalette,
    GrapePalette,
    MintPalette,
    MidnightPalette,
    CyberPalette,
    MonoPalette
)

fun orionPaletteById(id: String): OrionPalette =
    ORION_PALETTES.firstOrNull { it.id == id } ?: IndigoDefaultPalette
