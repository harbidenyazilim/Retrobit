package com.retrobit.app.ui.components

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import com.retrobit.app.data.UiEffect
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleInfo
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.theme.Display
import com.retrobit.app.ui.theme.PixelFont
import com.retrobit.app.ui.theme.TechFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/** Overscan-safe padding for content drawn on top of full-bleed backdrops. */
val LocalSafeArea = compositionLocalOf { PaddingValues(0.dp) }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Lets the gamelist cover fly into the detail cover (and back). Outside a nav destination that
 * provides both scopes it is a no-op, so the same composable works on every screen.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCover(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalNavAnimScope.current ?: return this
    return with(shared) {
        this@sharedCover.sharedElement(
            rememberSharedContentState("cover-$key"),
            anim,
            boundsTransform = { _, _ -> tween(360, easing = FastOutSlowInEasing) }
        )
    }
}

/**
 * The console-themed look (backdrops, wordmarks, CRT) is a supporter perk. Free mode keeps the
 * same layout but draws flat Material surfaces so light themes stay readable.
 */
val LocalRetroTheme = compositionLocalOf { false }

/** Turns off continuous parallax and Ken Burns motion while keeping the retro art and focus cues. */
val LocalReducedMotion = compositionLocalOf { false }
internal val LocalConstrained = androidx.compose.runtime.staticCompositionLocalOf { false }
internal val LocalUiEffects = compositionLocalOf { com.retrobit.app.data.SettingsData() }

/** Whether an endless loop (breathing glow, spinning disc, blinking cursor) may run. */
@Composable
fun idleMotionAllowed(): Boolean = !LocalConstrained.current && !LocalReducedMotion.current &&
    LocalUiEffects.current.animates(UiEffect.BACKDROP_MOTION)

/** Ink that reads on the dark retro backdrop, or on the plain surface in free mode. */
@Composable
fun retroOnSurface(alpha: Float = 1f): Color =
    if (LocalRetroTheme.current) Color.White.copy(alpha = alpha)
    else MaterialTheme.colorScheme.onBackground.copy(alpha = alpha)

val RetroInk = Color(0xFF07070C)
val HintGreen = Color(0xFF34C759)
val HintRed = Color(0xFFFF453A)
val HintBlue = Color(0xFF0A84FF)
val HintYellow = Color(0xFFFFD60A)

@DrawableRes
fun consoleBackdropRes(
    consoleId: String?,
    variant: String = SettingsData.BACKDROP_DEFAULT
): Int? = when (consoleId) {
    "nes" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_nes_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_nes_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_nes_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_nes_art4
        else -> R.drawable.bg_nes_v2
    }
    "snes" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_snes_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_snes_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_snes_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_snes_art4
        else -> R.drawable.bg_snes
    }
    "n64" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_n64_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_n64_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_n64_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_n64_art4
        else -> R.drawable.bg_n64
    }
    "gb" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_gb_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_gb_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_gb_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_gb_art4
        else -> R.drawable.bg_gbc_v124
    }
    "gba" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_gba_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_gba_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_gba_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_gba_art4
        else -> R.drawable.bg_gba
    }
    "genesis" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_genesis_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_genesis_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_genesis_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_genesis_art4
        else -> R.drawable.bg_genesis_v124
    }
    "ps1" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_ps1_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_ps1_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_ps1_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_ps1_art4
        else -> R.drawable.bg_ps1_v124
    }
    "psp" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_psp_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_psp_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_psp_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_psp_art4
        else -> R.drawable.bg_psp_v2
    }
    "neogeo" -> when (variant) {
        SettingsData.BACKDROP_ART1 -> R.drawable.bg_neogeo_art1
        SettingsData.BACKDROP_ART2 -> R.drawable.bg_neogeo_art2
        SettingsData.BACKDROP_ART3 -> R.drawable.bg_neogeo_art3
        SettingsData.BACKDROP_ART4 -> R.drawable.bg_neogeo_art4
        else -> R.drawable.bg_neogeo
    }
    else -> null
}

fun consoleBackdropOptions(consoleId: String): List<Pair<String, Int>> =
    SettingsData.BACKDROP_PRESETS.mapNotNull { preset ->
        consoleBackdropRes(consoleId, preset)?.let { preset to it }
    }

fun consoleBackdropName(consoleId: String, variant: String, lang: String): String {
    val (en, tr, es) = when (consoleId) {
        "nes" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Red City", "Kızıl Şehir", "Ciudad Roja")
            SettingsData.BACKDROP_ART2 -> Triple("Canyon Fortress", "Kanyon Kalesi", "Fortaleza del Cañón")
            SettingsData.BACKDROP_ART3 -> Triple("Space Shooter", "Uzay Savaşı", "Batalla Espacial")
            SettingsData.BACKDROP_ART4 -> Triple("Haunted Mansion", "Perili Köşk", "Mansión Embrujada")
            else -> Triple("8-Bit Living Room", "8-Bit Oturma Odası", "Salón de 8 Bits")
        }
        "snes" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Waterfall Vista", "Şelale Manzarası", "Vista de Cascada")
            SettingsData.BACKDROP_ART2 -> Triple("Castle Sky", "Bulutlar Üstü Kale", "Castillo en el Cielo")
            SettingsData.BACKDROP_ART3 -> Triple("Forest Ruins", "Orman Harabeleri", "Ruinas del Bosque")
            SettingsData.BACKDROP_ART4 -> Triple("Snow Village", "Karlı Köy", "Pueblo Nevado")
            else -> Triple("16-Bit Pixel Valley", "16-Bit Piksel Vadi", "Valle de 16 Bits")
        }
        "n64" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Floating Islands", "Uçan Adalar", "Islas Flotantes")
            SettingsData.BACKDROP_ART2 -> Triple("Canyon Race", "Kanyon Yarışı", "Carrera en el Cañón")
            SettingsData.BACKDROP_ART3 -> Triple("Tower Grounds", "Kule Avlusu", "Patio de la Torre")
            SettingsData.BACKDROP_ART4 -> Triple("Forest Hills", "Orman Tepeleri", "Colinas del Bosque")
            else -> Triple("Polygon Castle", "Poligon Şatosu", "Castillo Poligonal")
        }
        "gb" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Green Hills", "Yeşil Tepeler", "Colinas Verdes")
            SettingsData.BACKDROP_ART2 -> Triple("Market Village", "Pazar Köyü", "Pueblo del Mercado")
            SettingsData.BACKDROP_ART3 -> Triple("Ancient Ruins", "Antik Harabeler", "Ruinas Antiguas")
            SettingsData.BACKDROP_ART4 -> Triple("Lakeside Dawn", "Göl Kıyısında Şafak", "Amanecer en el Lago")
            else -> Triple("Pocket Adventure", "Cep Macerası", "Aventura Portátil")
        }
        "gba" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Airship Fleet", "Hava Gemisi Filosu", "Flota Aérea")
            SettingsData.BACKDROP_ART2 -> Triple("Skyport", "Gökyüzü Limanı", "Puerto Celeste")
            SettingsData.BACKDROP_ART3 -> Triple("Crystal Cavern", "Kristal Mağara", "Caverna de Cristal")
            SettingsData.BACKDROP_ART4 -> Triple("Emerald Hills", "Zümrüt Tepeler", "Colinas Esmeralda")
            else -> Triple("Bright Horizon", "Parlak Ufuk", "Horizonte Brillante")
        }
        "genesis" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Neon Palms", "Neon Palmiyeler", "Palmeras Neón")
            SettingsData.BACKDROP_ART2 -> Triple("Coast Highway", "Sahil Otoyolu", "Autopista Costera")
            SettingsData.BACKDROP_ART3 -> Triple("Boardwalk Arcade", "İskele Atarisi", "Arcade del Muelle")
            SettingsData.BACKDROP_ART4 -> Triple("City Marathon", "Şehir Maratonu", "Maratón Urbano")
            else -> Triple("16-Bit Night Street", "16-Bit Gece Caddesi", "Calle Nocturna 16-Bit")
        }
        "ps1" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Secret Hangar", "Gizli Hangar", "Hangar Secreto")
            SettingsData.BACKDROP_ART2 -> Triple("Concrete Corridor", "Beton Koridor", "Corredor de Hormigón")
            SettingsData.BACKDROP_ART3 -> Triple("Rooftop Helipad", "Çatı Helikopter Pisti", "Helipuerto en Azotea")
            SettingsData.BACKDROP_ART4 -> Triple("Cargo Dock", "Kargo Rıhtımı", "Muelle de Carga")
            else -> Triple("CD-ROM Studio", "CD-ROM Stüdyosu", "Estudio CD-ROM")
        }
        "psp" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Train Window", "Tren Penceresi", "Ventana de Tren")
            SettingsData.BACKDROP_ART2 -> Triple("Midnight Drive", "Gece Yarısı Sürüşü", "Viaje de Medianoche")
            SettingsData.BACKDROP_ART3 -> Triple("Neon Tunnel", "Neon Tünel", "Túnel Neón")
            SettingsData.BACKDROP_ART4 -> Triple("Snow Summit", "Karlı Zirve", "Cumbre Nevada")
            else -> Triple("Night Express", "Gece Ekspresi", "Expreso Nocturno")
        }
        "neogeo" -> when (variant) {
            SettingsData.BACKDROP_ART1 -> Triple("Neon Backalley", "Neon Ara Sokak", "Callejón Neón")
            SettingsData.BACKDROP_ART2 -> Triple("Tournament Temple", "Turnuva Tapınağı", "Templo del Torneo")
            SettingsData.BACKDROP_ART3 -> Triple("Rooftop Night", "Gece Çatısı", "Azotea Nocturna")
            SettingsData.BACKDROP_ART4 -> Triple("Fight Arena", "Dövüş Arenası", "Arena de Combate")
            else -> Triple("Arcade Hall", "Atari Salonu", "Salón Arcade")
        }
        else -> Triple("Classic", "Klasik", "Clásico")
    }
    return when {
        lang.startsWith("tr", ignoreCase = true) -> tr
        lang.startsWith("es", ignoreCase = true) -> es
        else -> en
    }
}

/** CRT power-on: tube warm-up, beam snap, live TV static snow while loading, and AV1 OSD. */
@Composable
fun CrtPowerOn(ready: Boolean = true, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val latestReady by rememberUpdatedState(ready)
    val progress = remember { Animatable(0f) }
    var staticTick by remember { mutableIntStateOf(1) }
    var snowFinished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtime()
        progress.animateTo(0.36f, tween(340, easing = LinearEasing))
        while (android.os.SystemClock.elapsedRealtime() - start < 3_000L) {
            staticTick++
            delay(80)
        }
        snowFinished = true
        while (!latestReady) delay(50)
        progress.animateTo(1f, tween(320, easing = LinearEasing))
        onDone()
    }
    val v = progress.value
    val tick = staticTick
    val osdAlpha = when {
        v < 0.18f -> 0f
        v < 0.28f -> (v - 0.18f) / 0.10f
        v < 0.78f -> 1f
        else -> (1f - (v - 0.78f) / 0.22f).coerceIn(0f, 1f)
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val cx = size.width / 2f
            when {
                v < 0.16f -> {
                    val warm = (v / 0.16f).coerceIn(0f, 1f)
                    drawRect(Color.Black)
                    drawCircle(
                        color = Color(0xFFD8F6FF).copy(alpha = 0.22f + 0.58f * warm),
                        radius = (3.dp.toPx() + 9.dp.toPx() * warm),
                        center = Offset(cx, cy)
                    )
                }
                else -> {
                    val beamWFrac = ((v - 0.16f) / 0.10f).coerceIn(0.08f, 1f)
                    val openFrac = ((v - 0.22f) / 0.14f).coerceIn(0.008f, 1f)
                    val curW = size.width * beamWFrac
                    val curH = size.height * openFrac
                    val topY = cy - curH / 2f
                    val botY = cy + curH / 2f
                    val leftX = cx - curW / 2f

                    // Outer dark tube curtains before the raster finishes expanding
                    if (topY > 0f) {
                        drawRect(Color.Black, topLeft = Offset.Zero, size = Size(size.width, topY))
                        drawRect(Color.Black, topLeft = Offset(0f, botY), size = Size(size.width, size.height - botY))
                    }
                    if (leftX > 0f) {
                        drawRect(Color.Black, topLeft = Offset(0f, topY), size = Size(leftX, curH))
                        drawRect(Color.Black, topLeft = Offset(cx + curW / 2f, topY), size = Size(leftX, curH))
                    }

                    // Keep an opaque dark CRT raster backing until the core/ROM is ready so
                    // uninitialized black/empty surface never peeks behind the static noise.
                    val tubeVeil = if (!latestReady || !snowFinished) {
                        0.92f
                    } else {
                        ((0.66f - v) / 0.30f).coerceIn(0f, 1f) * 0.72f
                    }
                    val flashAlpha = (1f - ((v - 0.16f) / 0.18f)).coerceIn(0f, 1f) * 0.75f
                    if (tubeVeil > 0.01f) {
                        drawRect(Color(0xFF0A0D12).copy(alpha = tubeVeil), topLeft = Offset(leftX, topY), size = Size(curW, curH))
                    }
                    if (flashAlpha > 0.01f) {
                        drawRect(Color(0xFFEAFBFF).copy(alpha = flashAlpha), topLeft = Offset(leftX, topY), size = Size(curW, curH))
                    }

                    // Retro RF TV snow / static noise while waiting and sweeping into live gameplay
                    val snowAlpha = when {
                        v < 0.20f -> 0f
                        !snowFinished -> 0.24f
                        else -> 0f
                    }
                    if (snowAlpha > 0.01f) {
                        val bandCount = 160
                        for (i in 0 until bandCount) {
                            val h1 = ((i * 73856093) xor (tick * 19349663)) and 0x7FFFFFFF
                            val h2 = ((i * 83492791) xor (tick * 29712150)) and 0x7FFFFFFF
                            val ny = topY + ((h1 % 1000) / 1000f) * curH
                            val nx = leftX + ((h2 % 1000) / 1000f) * curW
                            val nw = (6.dp.toPx() + (h1 % 44).dp.toPx()).coerceAtMost((leftX + curW) - nx)
                            val bright = if ((h2 and 1) == 0) Color.White else Color(0xFFB7C4CE)
                            val grainA = snowAlpha * (0.45f + 0.55f * ((h1 % 100) / 100f))
                            drawRect(
                                color = bright.copy(alpha = grainA),
                                topLeft = Offset(nx, ny),
                                size = Size(nw.coerceAtLeast(2f), 2.2.dp.toPx())
                            )
                        }
                        val scanY = topY + (((tick * 0.025f) % 1f)) * curH
                        drawRect(
                            color = Color.White.copy(alpha = snowAlpha * 0.55f),
                            topLeft = Offset(leftX, scanY),
                            size = Size(curW, 3.dp.toPx())
                        )
                    }
                }
            }
        }
        // After the ~2s static burst settles, only the AV1 OSD badge and a retro "loading" line stay
        // on the dark tube until the core is ready. The text matches the OSD's pixel-green CRT look.
        if (snowFinished && !latestReady) {
            Text(
                text = stringResource(R.string.crt_game_loading),
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                fontFamily = PixelFont,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = 1.5.sp,
                color = Color(0xFF4BFF3B).copy(alpha = 0.92f),
                style = TextStyle(
                    shadow = Shadow(
                        color = Color(0xFF1CE000).copy(alpha = 0.85f),
                        blurRadius = 10f
                    )
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        if (osdAlpha > 0.02f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(top = 18.dp, end = 24.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                Box(
                    Modifier
                        .background(Color(0xB8041406).copy(alpha = 0.78f * osdAlpha), RoundedCornerShape(4.dp))
                        .border(1.dp, Color(0xFF39FF14).copy(alpha = 0.7f * osdAlpha), RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.crt_osd_av1),
                        fontFamily = PixelFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 1.5.sp,
                        color = Color(0xFF4BFF3B).copy(alpha = osdAlpha),
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color(0xFF1CE000).copy(alpha = 0.85f * osdAlpha),
                                blurRadius = 8f
                            )
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** CRT power-off: vertical collapse into a bright line, collapsing to a dot and staying black. */
@Composable
fun CrtPowerOff(modifier: Modifier = Modifier, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    var doneCalled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(440, easing = LinearEasing))
        if (!doneCalled) {
            doneCalled = true
            onDone()
        }
    }
    val v = progress.value
    Canvas(modifier) {
        if (v >= 0.995f) {
            drawRect(Color.Black)
            return@Canvas
        }
        val cx = size.width / 2f
        val cy = size.height / 2f
        when {
            v < 0.48f -> {
                val t = (v / 0.48f).coerceIn(0f, 1f)
                val eased = t * t
                val openH = (size.height * (1f - eased * 0.992f)).coerceAtLeast(3.dp.toPx())
                val topY = cy - openH / 2f
                val botY = cy + openH / 2f
                drawRect(Color.Black, topLeft = Offset.Zero, size = Size(size.width, topY))
                drawRect(Color.Black, topLeft = Offset(0f, botY), size = Size(size.width, size.height - botY))
                drawRect(
                    Color(0xFFEAFBFF).copy(alpha = (0.18f + 0.78f * eased)),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, openH)
                )
            }
            v < 0.82f -> {
                val t = ((v - 0.48f) / 0.34f).coerceIn(0f, 1f)
                drawRect(Color.Black)
                val lineW = (size.width * (1f - t)).coerceAtLeast(8.dp.toPx())
                val lineH = (3.5.dp.toPx() * (1f - 0.35f * t))
                drawRect(
                    Color.White.copy(alpha = 0.95f),
                    topLeft = Offset(cx - lineW / 2f, cy - lineH / 2f),
                    size = Size(lineW, lineH)
                )
            }
            else -> {
                val t = ((v - 0.82f) / 0.18f).coerceIn(0f, 1f)
                drawRect(Color.Black)
                val radius = (6.dp.toPx() * (1f - t)).coerceAtLeast(0.5f)
                drawCircle(
                    color = Color.White.copy(alpha = (1f - t).coerceIn(0f, 1f)),
                    radius = radius,
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

/**
 * Handheld LCD power-on animation for pocket systems (GB/GBC, GBA, PSP, GG):
 * glowing power LED, smooth backlit LCD wake-up with dot-matrix shimmer, and a crisp
 * handheld system drop-in — no CRT static snow or TV AV1 OSD.
 */
@Composable
fun HandheldPowerOn(
    console: ConsoleInfo?,
    ready: Boolean = true,
    modifier: Modifier = Modifier,
    onDone: () -> Unit
) {
    val latestReady by rememberUpdatedState(ready)
    val style = consoleStyle(console)
    val progress = remember { Animatable(0f) }
    val lcdTint = when (console?.id) {
        "gb" -> Color(0xFF1A2818)
        "gba" -> Color(0xFF181938)
        "psp" -> Color(0xFF0A141A)
        else -> Color(0xFF121822)
    }
    val ledColor = when (console?.id) {
        "psp" -> Color(0xFF22E584)
        "gba" -> Color(0xFF39E66B)
        else -> Color(0xFF4ADE80)
    }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtime()
        progress.animateTo(0.68f, tween(480, easing = FastOutSlowInEasing))
        while (android.os.SystemClock.elapsedRealtime() - start < 560L || !latestReady) {
            delay(35)
        }
        progress.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        onDone()
    }
    val v = progress.value
    val panelAlpha = if (v < 0.72f) 1f else (1f - (v - 0.72f) / 0.28f).coerceIn(0f, 1f)
    val backlight = (v / 0.32f).coerceIn(0f, 1f)
    val logoDrop = ((v - 0.14f) / 0.34f).coerceIn(0f, 1f)
    val logoAlpha = when {
        v < 0.14f -> 0f
        v < 0.34f -> (v - 0.14f) / 0.20f
        v < 0.72f -> 1f
        else -> (1f - (v - 0.72f) / 0.24f).coerceIn(0f, 1f)
    }
    Box(modifier.graphicsLayer { alpha = panelAlpha }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFF06070B))
            // Backlit LCD glass wake-up glow
            val glowBrush = Brush.radialGradient(
                colors = listOf(
                    style.accent.copy(alpha = 0.28f * backlight),
                    lcdTint.copy(alpha = 0.92f * backlight),
                    Color(0xFF06070B)
                ),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = maxOf(size.width, size.height) * (0.45f + 0.45f * backlight)
            )
            drawRect(glowBrush)
            // Subtle LCD dot-matrix grid
            val step = 6.dp.toPx()
            val gridColor = Color.White.copy(alpha = 0.035f * backlight)
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
            // Diagonal backlight sheen sweep across the LCD glass
            val sheenX = size.width * (-0.3f + 1.6f * ((v - 0.22f) / 0.55f).coerceIn(0f, 1f))
            val bandW = size.width * 0.24f
            if (v in 0.22f..0.82f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent),
                        startX = sheenX - bandW,
                        endX = sheenX + bandW
                    )
                )
            }
            // Handheld POWER LED indicator
            val ledCenter = Offset(26.dp.toPx(), 26.dp.toPx())
            drawCircle(
                color = ledColor.copy(alpha = 0.32f * backlight),
                radius = 12.dp.toPx(),
                center = ledCenter
            )
            drawCircle(
                color = ledColor.copy(alpha = 0.95f * backlight),
                radius = 4.dp.toPx(),
                center = ledCenter
            )
        }
        // Classic handheld wordmark drop-in
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    alpha = logoAlpha
                    translationY = (1f - logoDrop) * (-34.dp.toPx())
                    val s = 0.92f + 0.08f * logoDrop
                    scaleX = s
                    scaleY = s
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConsoleIcon(console?.id ?: "gb", style.accent, Modifier.size(44.dp))
            Text(
                text = style.wordmark,
                fontFamily = style.headingFont,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 4.sp,
                color = Color.White
            )
            Box(
                Modifier
                    .width(96.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            if (style.palette.size >= 2) style.palette else listOf(style.accent, Color.White)
                        )
                    )
            )
        }
    }
}

/** Handheld LCD power-off: calm backlight fade and power LED extinguishing. */
@Composable
fun HandheldPowerOff(
    console: ConsoleInfo?,
    modifier: Modifier = Modifier,
    onDone: () -> Unit
) {
    val style = consoleStyle(console)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        onDone()
    }
    val v = progress.value
    Canvas(modifier) {
        drawRect(Color.Black.copy(alpha = (0.25f + 0.75f * v).coerceIn(0f, 1f)))
        val glowAlpha = ((1f - v) * 0.22f).coerceIn(0f, 1f)
        if (glowAlpha > 0.005f) {
            drawRect(
                Brush.radialGradient(
                    listOf(style.accent.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = maxOf(size.width, size.height) * 0.55f
                )
            )
        }
        val ledAlpha = (1f - v * 1.4f).coerceIn(0f, 1f)
        if (ledAlpha > 0.01f) {
            drawCircle(
                color = Color(0xFF4ADE80).copy(alpha = ledAlpha),
                radius = 4.dp.toPx(),
                center = Offset(26.dp.toPx(), 26.dp.toPx())
            )
        }
    }
}

/** One CRT-style scan band sweeps down on each route change; decorative only, never eats input. */
@Composable
fun RouteSweep(routeKey: String?, modifier: Modifier = Modifier) {
    if (!LocalUiEffects.current.animates(UiEffect.NAVIGATION)) return
    val retro = LocalRetroTheme.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(routeKey) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(520, easing = LinearEasing))
    }
    val p = progress.value
    if (p >= 1f) return
    Canvas(modifier) {
        val y = size.height * p
        val band = size.height * 0.11f
        val fade = 1f - p
        val beamAlpha = if (retro) 0.11f else 0.05f
        val lineAlpha = if (retro) 0.22f else 0.10f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = beamAlpha * fade), Color.Transparent),
                startY = y - band,
                endY = y + band
            ),
            topLeft = Offset(0f, y - band),
            size = Size(size.width, band * 2f)
        )
        drawLine(
            Color.White.copy(alpha = lineAlpha * fade),
            Offset(0f, y), Offset(size.width, y),
            strokeWidth = 2.5f
        )
    }
}

data class ConsoleStyle(
    val accent: Color,
    val palette: List<Color>,
    val wordmark: String,
    /** Shape used by list rows and cards: hard cut corners for the 8/16-bit era, soft for later. */
    val shape: Shape,
    val cardShape: Shape,
    val headingFont: FontFamily
)

private val cut = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
private val cutCard = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)
private val pixelRow = RoundedCornerShape(2.dp)
private val soft = RoundedCornerShape(14.dp)
private val softCard = RoundedCornerShape(18.dp)
private val tech = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)

private val catalogStyles by lazy {
    com.retrobit.app.data.ConsoleCatalog.consoles.associate { it.id to createConsoleStyle(it) }
}
private val fallbackStyle by lazy { createConsoleStyle(null) }

fun consoleStyle(console: ConsoleInfo?): ConsoleStyle =
    if (console == null) fallbackStyle else catalogStyles[console.id] ?: createConsoleStyle(console)

private fun createConsoleStyle(console: ConsoleInfo?): ConsoleStyle {
    val accent = Color(console?.color ?: 0xFF8B7CFF)
    fun c(v: Long) = Color(v)
    return when (console?.id) {
        "nes" -> ConsoleStyle(accent, listOf(c(0xFFE4572E), c(0xFF2B2B2B), c(0xFFBDBDBD)),
            "NES", pixelRow, pixelRow, PixelFont)
        "snes" -> ConsoleStyle(accent, listOf(c(0xFFE5484D), c(0xFFF5C518), c(0xFF3B82F6), c(0xFF22C55E)),
            "SNES", cut, cutCard, PixelFont)
        "n64" -> ConsoleStyle(accent, listOf(c(0xFFEF4444), c(0xFF22C55E), c(0xFF3B82F6), c(0xFFEAB308)),
            "N64", tech, tech, TechFont)
        "gb" -> ConsoleStyle(accent, listOf(c(0xFF2DD4BF), c(0xFFE11D48), c(0xFFF5C518), c(0xFF84CC16), c(0xFF8B5CF6)),
            "GBC", pixelRow, cutCard, PixelFont)
        "gba" -> ConsoleStyle(accent, listOf(c(0xFFA855F7), c(0xFF6366F1), c(0xFFE879F9)),
            "GBA", tech, tech, TechFont)
        "genesis" -> ConsoleStyle(accent, listOf(c(0xFF2563EB), c(0xFFE5E7EB), c(0xFFDC2626)),
            "SEGA", cut, cutCard, TechFont)
        "ps1" -> ConsoleStyle(c(0xFFCBD5E1), listOf(c(0xFF94A3B8), c(0xFFEF4444), c(0xFF22C55E), c(0xFF3B82F6)),
            "PS1", tech, tech, TechFont)
        "psp" -> ConsoleStyle(accent, listOf(c(0xFF0F766E), c(0xFF2DD4BF), c(0xFFE2E8F0)),
            "PSP", soft, softCard, Display)
        "neogeo" -> ConsoleStyle(accent, listOf(c(0xFFEAB308), c(0xFF14B8A6), c(0xFFEF4444), c(0xFF38BDF8)),
            "NEOGEO", cut, cutCard, TechFont)
        else -> ConsoleStyle(accent, listOf(accent, Color.White.copy(alpha = 0.7f)),
            (console?.shortName ?: "RETRO").uppercase(Locale.ROOT), tech, tech, TechFont)
    }
}

/**
 * Original type-only system marks (see ConsoleMarks.kt). The free theme keeps plain text.
 */
@Composable
fun ConsoleWordmark(
    console: ConsoleInfo?,
    modifier: Modifier = Modifier,
    size: TextUnit = 56.sp,
    showStrip: Boolean = true,
    alignEnd: Boolean = false
) {
    val style = consoleStyle(console)
    val text = style.wordmark
    if (LocalConstrained.current && LocalRetroTheme.current) {
        Text(text, modifier = modifier, fontFamily = TechFont, fontWeight = FontWeight.Black,
            fontSize = size * 0.88f, lineHeight = size, color = Color.White, maxLines = 1, softWrap = false)
        return
    }
    if (!LocalRetroTheme.current) {
        Column(modifier, horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
            Text(
                text,
                fontWeight = FontWeight.Bold,
                fontSize = size * 0.72f,
                lineHeight = size * 0.9f,
                letterSpacing = size * 0.05f,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false
            )
        }
        return
    }
    RetroConsoleMark(console?.id, text, style.accent, size, showStrip, alignEnd, modifier)
}

@Composable
fun BackdropImage(
    consoleId: String?,
    modifier: Modifier = Modifier,
    widthPx: Int = 1792,
    variantOverride: String? = null
) {
    if (!LocalRetroTheme.current && variantOverride == null) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        return
    }
    val selectedKey = variantOverride ?: LocalUiEffects.current.backdropFor(consoleId)
    val constrained = LocalConstrained.current
    val targetWidth = if (constrained) widthPx.coerceAtMost(864) else widthPx
    val modelData: Any? = remember(consoleId, selectedKey) {
        selectedKey.takeIf { it.startsWith(SettingsData.BACKDROP_CUSTOM_PREFIX) }
            ?.removePrefix(SettingsData.BACKDROP_CUSTOM_PREFIX)
            ?.let(::File)
            ?.takeIf { it.isFile } ?: consoleBackdropRes(consoleId, selectedKey)
    }
    val accent = consoleStyle(com.retrobit.app.data.ConsoleCatalog.get(consoleId)).accent
    if (modelData == null) {
        Box(
            modifier.background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.55f), RetroInk, accent.copy(alpha = 0.25f))
                )
            )
        )
    } else {
        val context = LocalContext.current
        AsyncImage(
            model = remember(context, modelData, targetWidth) {
                ImageRequest.Builder(context)
                    .data(modelData)
                    .size(targetWidth, targetWidth * 1024 / 1792)
                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                    .build()
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = if (constrained) FilterQuality.Low else FilterQuality.High,
            modifier = modifier
        )
    }
}

/** +1 / -1 for the short way round a wrapping carousel, 0 when either id is unknown. */
fun carouselDirection(order: List<String>?, from: String?, to: String?): Int {
    if (order == null) return 0
    val a = order.indexOf(from)
    val b = order.indexOf(to)
    if (a < 0 || b < 0 || a == b) return 0
    val ahead = (b - a + order.size) % order.size
    return if (ahead <= order.size / 2) 1 else -1
}

/** Baked backdrop = one textured quad per frame; the gradients alone cost more than the art on old boxes. */
private data class BackdropRecipe(
    val consoleId: String?,
    val backdropKey: String,
    val width: Int,
    val height: Int,
    val handheld: Boolean,
    val accentArgb: Int,
    val dim: Float,
    val scanlines: Boolean,
    val compact: Boolean
) {
    val key: String = "$consoleId|$backdropKey|${width}x$height|$handheld|${accentArgb.toUInt()}|$dim|$scanlines|$compact"
}

private val bakedBackdrops = android.util.LruCache<String, ImageBitmap>(4)

private fun black(alpha: Float) = (alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24

private fun alpha(argb: Int, alpha: Float) = (argb and 0x00FFFFFF) or black(alpha)

private fun computeInSampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
    var sample = 1
    while (srcW / (sample * 2) >= reqW && srcH / (sample * 2) >= reqH) {
        sample *= 2
    }
    return sample
}

private fun decodeBackdropArt(context: Context, consoleId: String?, backdropKey: String, w: Int, h: Int): Bitmap? {
    val customPath = backdropKey.takeIf { it.startsWith(SettingsData.BACKDROP_CUSTOM_PREFIX) }
        ?.removePrefix(SettingsData.BACKDROP_CUSTOM_PREFIX)
    if (customPath != null && File(customPath).isFile) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(customPath, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val options = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, w, h)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            return BitmapFactory.decodeFile(customPath, options)
        }
    }
    val res = consoleBackdropRes(consoleId, backdropKey) ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(context.resources, res, bounds)
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
        val options = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, w, h)
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeResource(context.resources, res, options)
    }
    // Layer-list art cannot be sampled; draw it once instead.
    val drawable = ContextCompat.getDrawable(context, res) ?: return null
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        drawable.setBounds(0, 0, w, h)
        drawable.draw(android.graphics.Canvas(it))
    }
}

private fun bakeBackdrop(context: Context, recipe: BackdropRecipe): ImageBitmap {
    val w = recipe.width.coerceAtLeast(8)
    val h = recipe.height.coerceAtLeast(8)
    val wf = w.toFloat()
    val hf = h.toFloat()
    // Flatten the art and all translucent effects into one opaque texture. At 864x486
    // each constrained cache entry is ~820 KiB, including the dimming and vignette.
    val bitmap = Bitmap.createBitmap(w, h, if (recipe.compact) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(RetroInk.toArgb())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    val art = runCatching {
        decodeBackdropArt(context, recipe.consoleId, recipe.backdropKey, w, h)
    }.getOrNull()
    if (art != null) {
        val scale = maxOf(wf / art.width, hf / art.height)
        val drawWidth = art.width * scale
        val drawHeight = art.height * scale
        val left = (wf - drawWidth) / 2f
        val top = (hf - drawHeight) / 2f
        canvas.drawBitmap(art, null, RectF(left, top, left + drawWidth, top + drawHeight), paint)
    } else {
        paint.shader = LinearGradient(
            0f, 0f, wf, hf,
            intArrayOf(alpha(recipe.accentArgb, 0.55f), RetroInk.toArgb(), alpha(recipe.accentArgb, 0.25f)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, wf, hf, paint)
    }
    paint.shader = LinearGradient(
        0f, 0f, wf, 0f,
        intArrayOf(black(0.82f), black(0.35f), black(0.10f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, wf, hf, paint)
    paint.shader = LinearGradient(
        0f, 0f, 0f, hf,
        intArrayOf(black(0.45f), 0, 0, black(0.92f)), floatArrayOf(0f, 0.25f, 0.62f, 1f), Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, wf, hf, paint)
    if (DeviceClass.isConstrained(context)) {
        if (recipe.dim > 0f) canvas.drawColor(black(recipe.dim))
        return bitmap.asImageBitmap()
    }
    val reach = maxOf(w, h).toFloat()
    paint.shader = RadialGradient(
        wf * 0.12f, hf, reach * 0.6f,
        intArrayOf(alpha(recipe.accentArgb, 0.26f), 0), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, wf, hf, paint)
    paint.shader = if (recipe.handheld) {
        RadialGradient(
            wf * 0.5f, hf * 0.38f, reach * 0.7f,
            intArrayOf(Color.White.copy(alpha = 0.08f).toArgb(), 0), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
    } else {
        RadialGradient(
            wf / 2f, hf / 2f, reach * 0.72f,
            intArrayOf(0, black(0.55f)), floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, wf, hf, paint)
    paint.shader = null
    if (recipe.scanlines) {
        // Baked at half resolution: every third row here is every sixth on screen.
        paint.color = black(0.26f)
        var y = 0
        while (y < h) {
            canvas.drawRect(0f, y.toFloat(), wf, y + 1f, paint)
            y += 3
        }
    }
    if (recipe.dim > 0f) canvas.drawColor(black(recipe.dim))
    bitmap.prepareToDraw()
    return bitmap.asImageBitmap()
}

private val backdropWorker = Dispatchers.IO.limitedParallelism(1)

private suspend fun bakedBackdrop(context: Context, recipe: BackdropRecipe): ImageBitmap =
    withContext(if (DeviceClass.isConstrained(context)) backdropWorker else Dispatchers.IO) {
        bakedBackdrops.get(recipe.key) ?: bakeBackdrop(context, recipe).also { bakedBackdrops.put(recipe.key, it) }
    }

/** Scanlines alone, for layers whose vignette is already baked into the art below. */
fun Modifier.crtScanlines(): Modifier = drawWithCache {
    val lines = ShaderBrush(ImageShader(scanlineTile, TileMode.Repeated, TileMode.Repeated))
    onDrawWithContent {
        drawContent()
        drawRect(lines)
    }
}

/**
 * Darker on the left and bottom, where text sits, and lightly vignetted like a tube. [order]
 * preloads neighbouring artwork so the crossfade can start without a blank frame.
 */
@Composable
fun RetroBackdrop(
    consoleId: String?,
    modifier: Modifier = Modifier,
    scanlines: Boolean = true,
    dim: Float = 0f,
    order: List<String>? = null
) {
    val constrained = LocalConstrained.current
    if (!LocalRetroTheme.current) {
        val cs = MaterialTheme.colorScheme
        val base = cs.background
        if (constrained) {
            Box(modifier.fillMaxSize().background(base))
            return
        }
        val primary = cs.primary
        val tertiary = cs.tertiary
        val targetAccent = if (order == null || consoleId == null) primary else
            androidx.compose.ui.graphics.lerp(primary, consoleStyle(com.retrobit.app.data.ConsoleCatalog.get(consoleId)).accent, 0.36f)
        val accent by animateColorAsState(
            targetAccent,
            tween(if (LocalUiEffects.current.animates(UiEffect.BACKDROP_TRANSITION)) 320 else 0, easing = FastOutSlowInEasing),
            label = "standardBackdropColor"
        )
        val motion = if (order != null && idleMotionAllowed())
            rememberInfiniteTransition(label = "standardBackdrop")
        else null
        val drift = motion?.animateFloat(
            0.74f, 0.86f, infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "standardGlowX"
        )
        Box(modifier.fillMaxSize().background(base).drawWithCache {
            val primaryGlow = Brush.radialGradient(
                listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(size.width * 0.80f, size.height * 0.24f),
                radius = (size.maxDimension * 0.78f).coerceAtLeast(1f)
            )
            val secondaryGlow = Brush.radialGradient(
                listOf(tertiary.copy(alpha = 0.11f), Color.Transparent),
                center = Offset(size.width * 0.32f, size.height * 0.85f),
                radius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
            )
            onDrawBehind {
                val dx = size.width * ((drift?.value ?: 0.80f) - 0.80f)
                val extra = size.width * 0.07f
                val bounds = Size(size.width + 2 * extra, size.height)
                translate(dx) { drawRect(primaryGlow, Offset(-extra, 0f), bounds) }
                translate(-0.85f * dx) { drawRect(secondaryGlow, Offset(-extra, 0f), bounds) }
            }
        })
        return
    }
    val effects = LocalUiEffects.current
    val transitionEnabled = !constrained && effects.animates(UiEffect.BACKDROP_TRANSITION)
    val handheld = com.retrobit.app.data.ConsoleCatalog.isHandheld(consoleId)
    val animateIdle = idleMotionAllowed()
    val ambientEnabled = effects.effectiveAmbientFx && animateIdle
    val drift = if (animateIdle) rememberInfiniteTransition(label = "drift") else null
    val t: State<Float>? = drift?.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(if (handheld) 18_000 else 14_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftT"
    )
    val glare: State<Float>? = if (handheld) drift?.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Restart),
        label = "lcdGlareT"
    ) else null
    val context = LocalContext.current
    val activeStyle = consoleStyle(com.retrobit.app.data.ConsoleCatalog.get(consoleId))
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(8)
        val heightPx = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(8)
        // Keep a 2x decode sample for 1792x1024 art and bound the four-entry TV cache.
        val bakeScale = if (constrained) {
            minOf(1f, 864f / maxOf(widthPx, heightPx))
        } else {
            minOf(1.04f, 1920f / maxOf(widthPx, heightPx))
        }
        val bakeWidth = (widthPx * bakeScale).toInt().coerceAtLeast(8)
        val bakeHeight = (heightPx * bakeScale).toInt().coerceAtLeast(8)
        val bakeLines = scanlines && !constrained
        fun recipeFor(id: String?) = BackdropRecipe(
            id,
            effects.backdropFor(id),
            bakeWidth,
            bakeHeight,
            com.retrobit.app.data.ConsoleCatalog.isHandheld(id),
            consoleStyle(com.retrobit.app.data.ConsoleCatalog.get(id)).accent.toArgb(),
            dim,
            scanlines = bakeLines && !com.retrobit.app.data.ConsoleCatalog.isHandheld(id),
            compact = constrained
        )
        // Neighbours are baked ahead so a carousel step never shows an unbaked frame.
        if (!constrained && order != null) LaunchedEffect(consoleId, order, effects.consoleBackdrops, effects.randomBackdropOnLaunch, bakeWidth, bakeHeight, dim, scanlines) {
            val at = order.indexOf(consoleId).coerceAtLeast(0)
            listOfNotNull(order.getOrNull(at - 1), order.getOrNull(at + 1), order.getOrNull(at + 2))
                .forEach { bakedBackdrop(context, recipeFor(it)) }
        }
        val artModifier = if (constrained) Modifier.fillMaxSize() else Modifier.fillMaxSize().graphicsLayer {
            val p = t?.value ?: 0.5f
            val s = if (handheld) 1.03f + 0.04f * p else 1.05f + 0.06f * p
            scaleX = s
            scaleY = s
            translationX = size.width * ((p - 0.5f) * (if (handheld) 0.025f else 0.055f))
            translationY = (0.5f - p) * size.height * (if (handheld) 0.014f else 0.028f)
        }
        val recipe = remember(consoleId, constrained, effects.supporterUnlocked, effects.consoleBackdrops, effects.randomBackdropOnLaunch, bakeWidth, bakeHeight, dim, bakeLines) {
            recipeFor(consoleId)
        }
        var readyArtwork by remember { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(recipe) {
            val cached = bakedBackdrops.get(recipe.key)
            // Skip transient selections during key repeat. Keep the previous image until ready.
            if (constrained && order != null && cached == null && readyArtwork != null) delay(90)
            readyArtwork = cached ?: bakedBackdrop(context, recipe)
        }
        val artwork = readyArtwork
        if (artwork == null) Spacer(Modifier.fillMaxSize().background(RetroInk))
        if (transitionEnabled) {
            Crossfade(artwork, modifier = artModifier, animationSpec = tween(220), label = "backdrop") { image ->
                image?.let { BakedBackdropImage(it) }
            }
        } else {
            Box(artModifier) { artwork?.let { BakedBackdropImage(it) } }
        }
        if (ambientEnabled) {
            SupporterAmbientLayer(
                accent = activeStyle.accent,
                palette = activeStyle.palette,
                driftPhase = t,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (handheld && !constrained) {
            Box(Modifier.fillMaxSize().lcdGrid())
            // Pale backlight band crossing the panel now and then, the pocket-screen tell.
            glare?.let { g ->
                Box(Modifier.fillMaxSize().drawWithCache {
                    val band = size.width * 0.22f
                    val sheen = Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.065f), Color.Transparent),
                        startX = -band, endX = band
                    )
                    onDrawBehind {
                        translate(size.width * (g.value * 1.5f - 0.35f)) {
                            drawRect(sheen, Offset(-band, 0f), Size(2f * band, size.height))
                        }
                    }
                })
            }
        }
    }
}

/**
 * Lightweight 60fps supporter atmosphere layer: drifting palette-tinted phosphor motes and
 * a soft breathing corner aura on devices with idle motion enabled.
 */
@Composable
private fun SupporterAmbientLayer(
    accent: Color,
    palette: List<Color>,
    driftPhase: State<Float>?,
    modifier: Modifier = Modifier
) {
    val cycle = rememberInfiniteTransition(label = "supporterAmbient")
    val phase by cycle.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart),
        label = "ambientPhase"
    )
    val count = 24
    val colors = remember(palette, accent) {
        if (palette.isNotEmpty()) palette else listOf(accent)
    }
    Spacer(modifier.drawWithCache {
        val w = size.width
        val h = size.height
        val glow = Brush.radialGradient(
            listOf(accent.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(w * 0.12f, h * 0.88f),
            radius = (maxOf(w, h) * 0.48f).coerceAtLeast(1f)
        )
        onDrawBehind {
            val pulse = 0.72f + 0.28f * sin((driftPhase?.value ?: 0f) * PI.toFloat())
            drawRect(glow, alpha = pulse)
            for (i in 0 until count) {
                val seed = (i * 0.371f) % 1f
                val baseX = ((i * 0.6180339f) % 1f) * w
                val speed = 0.55f + (i % 4) * 0.25f
                val prog = (phase * speed + seed) % 1f
                val y = h * (1.04f - prog * 1.12f)
                val sway = sin((phase * 2f * PI + i).toDouble()).toFloat() * w * 0.018f
                val x = (baseX + sway).coerceIn(0f, w)
                val edgeFade = (sin(prog * PI.toFloat()).coerceIn(0f, 1f))
                val radius = (2.2f + (i % 3) * 1.3f).dp.toPx()
                val moteColor = colors[i % colors.size].copy(alpha = 0.34f * edgeFade)
                drawCircle(moteColor, radius, Offset(x, y))
            }
        }
    })
}

@Composable
private fun BakedBackdropImage(image: ImageBitmap) {
    Image(
        bitmap = image,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        filterQuality = if (LocalConstrained.current) FilterQuality.Low else FilterQuality.High,
        modifier = Modifier.fillMaxSize()
    )
}

/**
 * Focus lift shared by the retro screens: a small scale-up plus a soft accent halo drawn as
 * stacked outlines, so it needs no blur and works below API 28 where shadow colours are ignored.
 */
@Composable
fun Modifier.focusLift(
    focused: Boolean,
    accent: Color,
    shape: Shape,
    lift: Float = 1.05f,
    spread: Dp = 10.dp
): Modifier {
    if (LocalConstrained.current) return this
    val p by animateFloatAsState(
        if (focused) 1f else 0f,
        tween(if (LocalUiEffects.current.animates(UiEffect.FOCUS)) 140 else 0,
            easing = FastOutSlowInEasing),
        label = "focusLift"
    )
    val glow = LocalRetroTheme.current
    return this
        .graphicsLayer {
            val s = 1f + (lift - 1f) * p
            scaleX = s
            scaleY = s
        }
        .then(if (glow) Modifier.focusGlow({ p }, accent, shape, spread) else Modifier)
}

fun Modifier.focusGlow(progress: () -> Float, color: Color, shape: Shape, spread: Dp): Modifier = drawBehind {
    val p = progress()
    if (p <= 0.01f) return@drawBehind
    val total = spread.toPx()
    val steps = 4
    // Each stroke covers the band a filled outline would; the stacked fills mostly hid behind the
    // card, and that blending cost frames on the TV box.
    for (i in steps downTo 1) {
        val grow = total * i / steps
        val outline = shape.createOutline(
            Size(size.width + grow, size.height + grow),
            layoutDirection,
            this
        )
        translate(-grow / 2, -grow / 2) {
            drawOutline(outline, color.copy(alpha = 0.11f * p), style = Stroke(grow))
        }
    }
}

// One dark row out of three; built once and shared, so every overlay is a single bitmap-shader rect.
private val scanlineTile: ImageBitmap by lazy {
    val bmp = Bitmap.createBitmap(1, 3, Bitmap.Config.ARGB_8888)
    bmp.setPixel(0, 0, android.graphics.Color.argb(66, 0, 0, 0))
    bmp.asImageBitmap()
}

/** Scanlines every 3 px plus a soft vignette. */
fun Modifier.crtOverlay(scanlines: Boolean = true): Modifier = drawWithCache {
    val lines = ShaderBrush(ImageShader(scanlineTile, TileMode.Repeated, TileMode.Repeated))
    val vignette = Brush.radialGradient(
        0.55f to Color.Transparent,
        1f to Color.Black.copy(alpha = 0.55f),
        center = Offset(size.width / 2f, size.height / 2f),
        radius = size.maxDimension * 0.72f
    )
    onDrawWithContent {
        drawContent()
        if (scanlines) drawRect(lines)
        drawRect(vignette)
    }
}

// One dark pixel inside a 4x4 cell: an LCD matrix rather than tube scanlines.
private val lcdTile: ImageBitmap by lazy {
    val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    bmp.setPixel(1, 1, android.graphics.Color.argb(40, 0, 0, 0))
    bmp.asImageBitmap()
}

/** Pocket-screen finish: fine pixel grid and a soft backlight bloom, no tube vignette. */
fun Modifier.lcdOverlay(): Modifier = drawWithCache {
    val grid = ShaderBrush(ImageShader(lcdTile, TileMode.Repeated, TileMode.Repeated))
    val bloom = Brush.radialGradient(
        0f to Color.White.copy(alpha = 0.08f),
        1f to Color.Transparent,
        center = Offset(size.width * 0.5f, size.height * 0.38f),
        radius = size.maxDimension * 0.7f
    )
    onDrawWithContent {
        drawContent()
        drawRect(grid)
        drawRect(bloom)
    }
}

/** The pixel grid alone, for a backdrop whose bloom is baked in. */
fun Modifier.lcdGrid(): Modifier = drawWithCache {
    val grid = ShaderBrush(ImageShader(lcdTile, TileMode.Repeated, TileMode.Repeated))
    onDrawWithContent {
        drawContent()
        drawRect(grid)
    }
}

/** A small "PRESS"-style button cap: the controller face button letter in its usual colour. */
@Composable
fun ButtonCap(label: String, color: Color, modifier: Modifier = Modifier) {
    val wide = label.length > 1
    Box(
        modifier
            .height(22.dp)
            .widthIn(min = 22.dp)
            .clip(if (wide) RoundedCornerShape(11.dp) else CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.5.dp, color, if (wide) RoundedCornerShape(11.dp) else CircleShape)
            .padding(horizontal = if (wide) 7.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontFamily = TechFont,
            fontWeight = FontWeight.Black,
            fontSize = if (wide) 9.sp else 11.sp,
            color = color,
            maxLines = 1
        )
    }
}

data class GamepadHint(
    val button: String,
    val label: String,
    val color: Color,
    val onClick: (() -> Unit)? = null
)

/** Tappable controller legend with an optional first action in the directional focus chain. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamepadHintBar(
    hints: List<GamepadHint>,
    modifier: Modifier = Modifier,
    firstActionModifier: Modifier? = null,
    trailing: @Composable () -> Unit = {}
) {
    if (!LocalPadUse.current) return
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            hints.forEachIndexed { index, hint ->
                val onClick = hint.onClick
                val focusAction = firstActionModifier.takeIf { index == 0 && onClick != null }
                val shape = RoundedCornerShape(12.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = (focusAction ?: Modifier)
                        .then(if (focusAction != null) Modifier.tvFocus(shape, scaleOnFocus = false) else Modifier)
                        .clip(shape)
                        // One node per hint; text nodes cost accessibility bounds work on every layout.
                        .clearAndSetSemantics { contentDescription = "${hint.button} ${hint.label}" }
                        .then(
                            when {
                                onClick == null -> Modifier
                                focusAction != null -> Modifier.focusProperties { canFocus = true }.clickable(onClick = onClick)
                                else -> Modifier.pointerInput(onClick) { detectTapGestures { onClick() } }
                            }
                        )
                        .padding(horizontal = 2.dp, vertical = 3.dp)
                ) {
                    ButtonCap(hint.button, hint.color)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        hint.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = retroOnSurface(0.88f),
                        maxLines = 1
                    )
                }
            }
        }
        trailing()
    }
}

@Composable
fun RetroClock(modifier: Modifier = Modifier) {
    val format = remember { SimpleDateFormat("HH:mm", Locale.ROOT) }
    var label by remember { mutableStateOf(format.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            label = format.format(Date())
        }
    }
    Text(
        label,
        modifier = modifier,
        fontFamily = TechFont,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        letterSpacing = 2.sp,
        color = retroOnSurface(0.9f)
    )
}

/** Pill button for the top bar, harmonized with Orion's tactile spring press and tonal surface. */
@Composable
fun RetroNavButton(
    icon: ImageVector,
    label: String?,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    painter: Painter? = null,
    contentDescription: String? = null,
    trailingContent: (@Composable (Color) -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val retro = LocalRetroTheme.current
    val padUse = LocalPadUse.current
    val sounds = LocalUiSounds.current
    val cs = MaterialTheme.colorScheme
    val (tonalBg, tonalFg) = orionTonalPair(accent)
    val shape = CircleShape
    val clickAction = {
        sounds.play(UiSound.Confirm)
        onClick()
    }
    val accessibleName = contentDescription ?: label
    val targetFill = when {
        focused -> if (retro) accent else cs.primary
        retro -> cs.surfaceContainerHigh.copy(alpha = 0.72f)
        else -> cs.surfaceContainerHigh
    }
    val fill = if (LocalConstrained.current || !LocalUiEffects.current.animates(UiEffect.FOCUS)) targetFill
        else animateColorAsState(targetFill, tween(150), label = "navFill").value
    val ink = when {
        focused -> if (retro) onAccent(accent) else cs.onPrimary
        retro -> Color.White.copy(alpha = 0.94f)
        else -> cs.onSurface
    }
    Row(
        modifier
            .orionSpringPress(interaction)
            .focusLift(focused, if (retro) accent else cs.primary, shape, lift = 1.06f, spread = 7.dp)
            .height(42.dp)
            .clip(shape)
            .background(fill)
            .border(
                if (focused) 2.5.dp else 1.dp,
                when {
                    focused -> if (retro) Color.White else cs.primary
                    retro -> Color.White.copy(alpha = 0.16f)
                    else -> cs.outlineVariant.copy(alpha = 0.6f)
                },
                shape
            )
            .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = clickAction)
            .clearAndSetSemantics {
                role = Role.Button
                accessibleName?.let { this.contentDescription = it }
                onClick { clickAction(); true }
            }
            .padding(horizontal = if (label == null) 11.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (painter != null) {
            Icon(painter, contentDescription = null, tint = ink, modifier = Modifier.size(19.dp))
        } else {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(19.dp))
        }
        if (label != null) {
            Spacer(Modifier.width(7.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = ink,
                maxLines = if (trailingContent == null) 1 else 2,
                modifier = if (trailingContent == null) Modifier else Modifier.weight(1f, fill = false)
            )
        }
        trailingContent?.invoke(ink)
        if (badge != null) {
            Spacer(Modifier.width(7.dp))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (focused) ink.copy(alpha = 0.18f) else tonalBg)
                    .padding(horizontal = 7.dp, vertical = 1.dp)
            ) {
                Text(
                    badge,
                    fontFamily = TechFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (focused) ink else tonalFg
                )
            }
        }
    }
}

/** Pill filter & sort chip harmonized with Orion's calming Material 3 tonal pills. */
@Composable
fun RetroChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val retro = LocalRetroTheme.current
    val sounds = LocalUiSounds.current
    val cs = MaterialTheme.colorScheme
    val (tonalBg, tonalFg) = orionTonalPair(accent)
    val shape = CircleShape
    val targetFill = when {
        focused -> if (retro) accent else cs.primary
        selected -> if (retro) tonalBg.copy(alpha = 0.88f) else cs.secondaryContainer
        retro -> cs.surfaceContainerHigh.copy(alpha = 0.68f)
        else -> cs.surfaceContainerHigh
    }
    val fill = if (LocalConstrained.current || !LocalUiEffects.current.animates(UiEffect.FOCUS)) targetFill
        else animateColorAsState(targetFill, tween(160), label = "chipFill").value
    val textColor = when {
        focused -> if (retro) onAccent(accent) else cs.onPrimary
        selected -> if (retro) tonalFg else cs.onSecondaryContainer
        retro -> Color.White.copy(alpha = 0.92f)
        else -> cs.onSurface
    }
    Box(
        modifier
            .orionSpringPress(interaction)
            .focusLift(focused, if (retro) accent else cs.primary, shape, lift = 1.05f, spread = 6.dp)
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(fill)
            .border(
                if (focused) 2.5.dp else 1.dp,
                when {
                    focused -> if (retro) Color.White else cs.primary
                    selected -> if (retro) accent.copy(alpha = 0.72f) else cs.secondary.copy(alpha = 0.45f)
                    retro -> Color.White.copy(alpha = 0.15f)
                    else -> cs.outlineVariant.copy(alpha = 0.55f)
                },
                shape
            )
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clickable(interactionSource = interaction, indication = null) {
                sounds.play(UiSound.Confirm)
                onClick()
            }
            .padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Face-button shortcuts for a whole screen. Only fresh presses count, so holding a button does
 * not fire a stream of random games or favourite toggles.
 */
fun Modifier.retroShortcuts(
    onX: (() -> Unit)? = null,
    onY: (() -> Unit)? = null,
    onStart: (() -> Unit)? = null,
    onSelect: (() -> Unit)? = null,
    onL1: (() -> Unit)? = null,
    onR1: (() -> Unit)? = null
): Modifier = onKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown || event.nativeKeyEvent.repeatCount > 0) return@onKeyEvent false
    val action = when (event.key) {
        Key.ButtonX -> onX
        Key.ButtonY -> onY
        Key.ButtonStart, Key.Menu -> onStart
        Key.ButtonSelect -> onSelect
        Key.ButtonL1 -> onL1
        Key.ButtonR1 -> onR1
        else -> null
    } ?: return@onKeyEvent false
    action()
    true
}

/** The Retrobit mark used in the top-left of every frontend screen (clean icon, no backing). */
@Composable
fun RetrobitMark(
    modifier: Modifier = Modifier,
    accent: Color = HintBlue,
    compact: Boolean = false,
    showSlogan: Boolean = false
) {
    val retro = LocalRetroTheme.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(com.retrobit.app.R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(if (showSlogan && !compact) 52.dp else 38.dp)
        )
        if (!compact) Spacer(Modifier.width(if (showSlogan) 11.dp else 9.dp))
        if (!compact) {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    "RETROBIT",
                    fontFamily = TechFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    letterSpacing = 3.5.sp,
                    color = if (retro) retroOnSurface() else MaterialTheme.colorScheme.onBackground
                )
                if (showSlogan) {
                    Text(
                        androidx.compose.ui.res.stringResource(R.string.app_slogan),
                        fontFamily = TechFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.5.sp,
                        letterSpacing = 1.6.sp,
                        maxLines = 1,
                        color = if (retro) accent.copy(alpha = 0.88f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
fun RetroTopBar(
    title: String,
    subtitle: String?,
    accent: Color,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backFocus: androidx.compose.ui.focus.FocusRequester? = null,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RetroNavButton(
            androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack,
            null,
            accent,
            onBack,
            modifier = if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier,
            contentDescription = androidx.compose.ui.res.stringResource(R.string.hint_back)
        )
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            val retro = LocalRetroTheme.current
            Text(
                title.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]),
                fontFamily = if (retro) PixelFont else FontFamily.Default,
                fontWeight = if (retro) FontWeight.Normal else FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                color = retroOnSurface(),
                style = if (retro) TextStyle(shadow = Shadow(accent, Offset(4f, 4f), 0f)) else TextStyle(),
                maxLines = 1
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        actions()
        RetroClock(Modifier.padding(start = 4.dp))
    }
}

@Composable
fun RetroPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable () -> Unit
) {
    val retro = LocalRetroTheme.current
    val cs = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(shape)
            .background(
                if (retro) cs.surfaceContainer.copy(alpha = 0.72f)
                else cs.surfaceContainerHigh
            )
            .border(
                1.dp,
                if (retro) Color.White.copy(alpha = 0.14f) else cs.outlineVariant.copy(alpha = 0.55f),
                shape
            )
    ) { content() }
}
