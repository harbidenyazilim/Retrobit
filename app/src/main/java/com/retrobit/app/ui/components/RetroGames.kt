package com.retrobit.app.ui.components

import com.retrobit.app.data.UiEffect
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.ConsoleInfo
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.GameMetadata
import com.retrobit.app.ui.theme.TechFont
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

fun onAccent(accent: Color): Color = if (accent.luminance() > 0.45f) RetroInk else Color.White

/** Fit to one line without going below 11sp; truncate when the readable minimum is insufficient. */
@Composable
fun AdaptiveGameTitle(title: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    if (LocalConstrained.current) {
        Text(title, style = style, color = color, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis, modifier = modifier.fillMaxWidth())
        return
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val available = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val start = style.fontSize.value.takeIf { it.isFinite() && it > 0f } ?: 14f
        val minimum = minOf(start, 11f)
        val size = remember(title, style, available, density) {
            var candidate = start
            while (candidate > minimum && measurer.measure(
                    text = title, style = style.copy(fontSize = candidate.sp),
                    maxLines = 1, softWrap = false, constraints = Constraints(maxWidth = available)
                ).didOverflowWidth) {
                candidate = (candidate - 0.5f).coerceAtLeast(minimum)
            }
            candidate.sp
        }
        Text(title, style = style.copy(fontSize = size, lineHeight = size * 1.25f), color = color,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Newest save-slot capture the player wrote for [gameId]; [refreshKey] re-reads it after a session.
 * The refresh key changes when play starts, before the exit-time capture exists, so returning to
 * this screen also re-reads: otherwise the preview would keep showing the pre-session image.
 */
@Composable
fun rememberLocalSnap(gameId: String, refreshKey: Any?): File? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var snap by remember(gameId) { mutableStateOf<File?>(null) }
    LaunchedEffect(gameId, refreshKey, resumeTick) {
        snap = withContext(Dispatchers.IO) {
            File(context.filesDir, "saves")
                .listFiles { f ->
                    f.isFile && (f.name == "${gameId}_auto.png" ||
                        (f.name.startsWith("${gameId}_slot") && f.name.endsWith(".png")))
                }
                ?.maxByOrNull { it.lastModified() }
        }
    }
    return snap
}

/** Staggered slide-in for the first rows of a list; a negative delay draws the item in place. */
@Composable
fun Modifier.entryMotion(delayMs: Int): Modifier {
    if (delayMs < 0 || !LocalUiEffects.current.animates(UiEffect.NAVIGATION)) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        progress.animateTo(1f, tween(175, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 6.dp.toPx()
    }
}

/** Delay for the item at [index] while its screen is still opening, otherwise -1. */
@Composable
fun rememberEntryDelay(screenOpenedAt: Long, index: Int, firstVisible: () -> Int = { 0 }): Int = remember {
    val slot = index - androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation(firstVisible)
    if (slot in 0..13 && android.os.SystemClock.uptimeMillis() - screenOpenedAt < 450) slot * 32 else -1
}

/** Favourite hearts bounce in with a spring when they appear; instant when motion is off. */
@Composable
fun Modifier.heartPop(active: Boolean): Modifier {
    if (!active || LocalReducedMotion.current) return this
    val scale = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f))
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Arcade-style blinking cursor for empty states; steady when motion is off. */
@Composable
fun PixelBlink(color: Color, modifier: Modifier = Modifier) {
    val transition = if (idleMotionAllowed()) rememberInfiniteTransition(label = "blink") else null
    val alpha by (transition?.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(530, easing = LinearEasing), RepeatMode.Reverse),
        label = "blinkAlpha"
    ) ?: remember { mutableStateOf(1f) })
    Box(
        modifier
            .graphicsLayer { this.alpha = alpha }
            .size(8.dp, 14.dp)
            .background(color)
    )
}

/** File extension, or the archive entry's when the ROM still sits inside a zip. */
fun LibraryGame.formatLabel(): String {
    val name = pendingEntry ?: fileName.ifBlank { filePath }
    return name.substringAfterLast('.', "").uppercase(java.util.Locale.ROOT).take(5).ifBlank { "—" }
}

@Composable
fun playTimeLabel(seconds: Long): String {
    val totalMinutes = seconds / 60
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        seconds <= 0L -> "—"
        hours > 0 -> stringResource(R.string.stats_time_hm, hours.toInt(), minutes.toInt())
        minutes > 0 -> stringResource(R.string.stats_time_m, minutes.toInt())
        else -> stringResource(R.string.stats_time_lt)
    }
}

/**
 * One line of a gamelist. Short confirm plays, holding confirm opens the details; on a touch
 * screen the first tap selects the row so the preview can be read, the second one plays.
 */
@Composable
fun GameListRow(
    game: LibraryGame,
    index: Int,
    style: ConsoleStyle,
    favorite: Boolean,
    selected: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onSelectTap: () -> Unit,
    modifier: Modifier = Modifier,
    entryDelayMs: Int = -1,
    multiplayer: Boolean = false,
    dimmed: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val accent = style.accent
    val retro = LocalRetroTheme.current
    val cs = MaterialTheme.colorScheme
    val constrained = LocalConstrained.current
    val rowShape = if (retro) style.shape else RoundedCornerShape(16.dp)
    val textColor = when {
        focused -> if (retro) onAccent(accent) else cs.onPrimary
        selected && !retro -> cs.onSecondaryContainer
        else -> retroOnSurface()
    }
    val caret by animateFloatAsState(
        if (focused) 1f else 0f,
        tween(if (LocalUiEffects.current.animates(UiEffect.FOCUS)) 120 else 0),
        label = "rowCaret"
    )
    Row(
        modifier
            .entryMotion(entryDelayMs)
            .then(if (dimmed) Modifier.graphicsLayer { alpha = if (focused) 0.55f else 0.26f } else Modifier)
            .fillMaxWidth()
            .height(46.dp)
            .clip(rowShape)
            .background(
                when {
                    constrained && retro -> SolidColor(when {
                        focused -> accent
                        selected -> accent.copy(alpha = 0.34f)
                        else -> cs.surfaceContainer.copy(alpha = 0.52f)
                    })
                    focused && retro -> Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.78f)))
                    focused -> SolidColor(cs.primary)
                    selected && retro -> Brush.horizontalGradient(listOf(accent.copy(alpha = 0.34f), cs.surfaceContainerHigh.copy(alpha = 0.22f)))
                    selected -> SolidColor(cs.secondaryContainer)
                    retro -> Brush.horizontalGradient(listOf(cs.surfaceContainer.copy(alpha = 0.56f), cs.surfaceContainer.copy(alpha = 0.26f)))
                    else -> SolidColor(cs.surfaceContainerHigh.copy(alpha = 0.72f))
                }
            )
            .then(
                if (focused && retro) Modifier.border(1.2.dp, Color.White.copy(alpha = 0.42f), rowShape)
                else Modifier
            )
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .gamepadClickable(
                onClick = onPlay,
                onLongClick = onDetails,
                onTap = { if (selected) onPlay() else onSelectTap() }
            )
            .padding(start = 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Pixel cursor in the style of ES-DE/XMB selectors; it slides in as the row takes focus.
        Box(
            Modifier
                .width(10.dp)
                .height(12.dp)
                .graphicsLayer {
                    alpha = caret
                    translationX = (caret - 1f) * 6.dp.toPx()
                }
                .drawBehind {
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width * 0.7f, size.height / 2f)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(path, textColor)
                }
        )
        Text(
            (index + 1).toString().padStart(3, '0'),
            fontFamily = TechFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = if (focused) textColor.copy(alpha = 0.7f) else accent.copy(alpha = 0.85f),
            modifier = Modifier.width(36.dp)
        )
        AdaptiveGameTitle(
            game.title,
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
            modifier = Modifier.weight(1f).graphicsLayer { translationX = caret * 4.dp.toPx() }
        )
        if (multiplayer) {
            Text(
                stringResource(R.string.game_multiplayer_short),
                fontFamily = TechFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = if (focused) textColor else accent,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .background(
                        (if (focused) textColor else accent).copy(alpha = 0.16f),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Text(
            game.formatLabel(),
            fontFamily = TechFont,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = if (focused) textColor.copy(alpha = 0.65f) else retroOnSurface(0.5f),
            modifier = Modifier.padding(start = 8.dp)
        )
        if (game.isTurkishRelease) {
            TurkishFlag(12.dp, Modifier.padding(start = 8.dp))
        }
        if (favorite) {
            Icon(
                Icons.Rounded.Favorite,
                contentDescription = stringResource(R.string.favorites),
                tint = if (focused) textColor else Color(0xFFFF5CA8),
                modifier = Modifier.padding(start = 8.dp).size(15.dp).heartPop(favorite)
            )
        }
    }
}

/** Box-art tile themed after its console; used by shelf mode, favourites and search. */
@Composable
fun RetroGameCard(
    game: LibraryGame,
    coverUrl: String?,
    favorite: Boolean,
    showConsole: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    entryDelayMs: Int = -1,
    framed: Boolean = LocalRetroTheme.current,
    onTap: (() -> Unit)? = null,
    // Mixed-console shelves (search "all", favourites) share one cover slot so titles line up.
    coverSlot: Float? = null,
    highlighted: Boolean = false,
    dimmed: Boolean = false
) {
    val console = ConsoleCatalog.get(game.consoleId)
    val style = consoleStyle(console)
    val retro = LocalRetroTheme.current
    val cs = MaterialTheme.colorScheme
    val coverShape = RoundedCornerShape(if (retro) 10.dp else 16.dp)
    val coverRatio = coverAspectRatio(console)
    val slot = coverSlot?.takeIf { it < coverRatio }
    var focused by remember { mutableStateOf(false) }
    val titleStyle = MaterialTheme.typography.labelLarge
    Column(
        modifier
            .entryMotion(entryDelayMs)
            .then(if (dimmed) Modifier.graphicsLayer { alpha = if (focused) 0.55f else 0.24f } else Modifier)
            .then(
                if (LocalReducedMotion.current) Modifier
                else Modifier.focusLift(focused, style.accent, coverShape, lift = 1.025f, spread = 5.dp)
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .gamepadClickable(onClick = onPlay, onLongClick = onDetails, onTap = onTap)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(slot ?: coverRatio),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .then(if (slot != null) Modifier.fillMaxHeight().aspectRatio(coverRatio) else Modifier.fillMaxSize())
                    .background(
                        if (retro) Color.Black.copy(alpha = 0.5f)
                        else cs.surfaceContainerHigh,
                        coverShape
                    )
                    .then(
                        when {
                            focused -> Modifier.border(2.5.dp, if (retro) style.accent else cs.primary, coverShape)
                            highlighted -> Modifier.border(1.8.dp, style.accent.copy(alpha = 0.9f), coverShape)
                            else -> Modifier.border(1.dp, cs.outlineVariant.copy(alpha = 0.35f), coverShape)
                        }
                    )
            ) {
                GameCover(
                    url = coverUrl,
                    title = game.title,
                    console = console,
                    modifier = Modifier.fillMaxSize().padding(3.dp),
                    corner = 4.dp,
                    framed = framed && !focused && !LocalConstrained.current
                )
                // No player-count badge over the box art; the multiplayer filter keeps its border.
            }
        }
        if (showConsole) {
            Text(
                console?.shortName ?: game.consoleId.uppercase(java.util.Locale.ROOT),
                fontFamily = TechFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = style.accent,
                modifier = Modifier.padding(top = 5.dp, start = 2.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 7.dp, start = 2.dp, end = 2.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdaptiveGameTitle(
                game.title,
                style = titleStyle,
                color = retroOnSurface(if (focused) 1f else 0.82f),
                modifier = Modifier.weight(1f)
            )
            if (game.isTurkishRelease) {
                TurkishFlag(11.dp, Modifier.padding(top = 3.dp))
            }
            if (favorite) {
                Icon(
                    Icons.Rounded.Favorite,
                    contentDescription = stringResource(R.string.favorites),
                    tint = Color(0xFFFF5CA8),
                    modifier = Modifier.size(16.dp).heartPop(favorite)
                )
            }
        }
    }
}

private fun localSnapFile(snap: Any?): File? = when (snap) {
    is File -> snap
    is Uri -> if (snap.scheme == "file") snap.path?.let(::File) else null
    is String -> if (snap.isBlank()) null else {
        val uri = Uri.parse(snap)
        when (uri.scheme) {
            null -> File(snap)
            "file" -> uri.path?.let(::File)
            else -> null
        }
    }
    else -> null
}

/** One shared frame for every capture: external snaps are 4:3, local ones follow the device. */
private const val SnapFrameRatio = 16f / 9f

/** In-game capture inside a tube-shaped bezel; falls back to the system mark when none exists. */
@Composable
fun CrtSnap(
    snapUrl: Any?,
    console: ConsoleInfo?,
    scanlines: Boolean,
    modifier: Modifier = Modifier
) {
    val style = consoleStyle(console)
    val retro = LocalRetroTheme.current
    val reduced = LocalReducedMotion.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(if (retro) 12.dp else 8.dp)
    val file = remember(snapUrl) { localSnapFile(snapUrl) }
    val constrained = LocalConstrained.current
    val previewLimit = if (constrained) 640 else MAX_GAME_PREVIEW_DIMENSION
    val image = rememberGameFramePreview(file, maxDimension = previewLimit)
    var externalReady by remember(snapUrl) { mutableStateOf(false) }
    val externalRequest = remember(snapUrl, file, context, reduced, previewLimit) {
        if (file == null && snapUrl != null) {
            ImageRequest.Builder(context)
                .data(snapUrl)
                .size(previewLimit, previewLimit)
                .scale(Scale.FIT)
                .precision(Precision.EXACT)
                .crossfade(if (reduced) 0 else 100)
                .build()
        } else null
    }
    val ready = image != null || externalReady
    val imageAlpha by animateFloatAsState(
        if (image != null) 1f else 0f,
        tween(if (reduced) 0 else 100),
        label = "snapAlpha"
    )
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Fixed frame: a 4:3 snap and a 20:9 phone capture land in exactly the same box.
        val frameWidth = minOf(maxWidth, maxHeight * SnapFrameRatio)
        val frameHeight = frameWidth / SnapFrameRatio
        Box(
            Modifier
                .width(frameWidth)
                .height(frameHeight)
                .clip(shape)
                .background(if (retro) Color.Black else MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    1.dp,
                    if (retro) style.accent.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outlineVariant,
                    shape
                )
        ) {
            // Ambient crop fills the side gaps behind a narrower source, so no dead bars appear.
            if (!constrained && image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    alignment = Alignment.Center,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f * imageAlpha }
                )
            } else if (!constrained && externalRequest != null) {
                AsyncImage(
                    model = externalRequest,
                    contentDescription = null,
                    alignment = Alignment.Center,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f }
                )
            }
            if (ready && !constrained) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.34f),
                            0.5f to Color.Black.copy(alpha = 0.52f),
                            1f to Color.Black.copy(alpha = 0.34f)
                        )
                    )
                )
            }
            if (!ready) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ConsoleGlyph(
                        console?.glyph,
                        Modifier.size(34.dp),
                        tint = if (retro) style.accent.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Text(
                        stringResource(R.string.no_snap),
                        style = MaterialTheme.typography.labelSmall,
                        color = retroOnSurface(0.45f)
                    )
                }
            }
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    alignment = Alignment.Center,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = imageAlpha }
                )
            } else if (externalRequest != null) {
                AsyncImage(
                    model = externalRequest,
                    contentDescription = null,
                    alignment = Alignment.Center,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                    onState = { state ->
                        externalReady = state is AsyncImagePainter.State.Success
                    }
                )
            }
            if (retro && !constrained) {
                // Tube scanlines only for home systems; pocket captures get the LCD matrix instead.
                Box(
                    Modifier.fillMaxSize()
                        .then(if (ConsoleCatalog.isHandheld(console?.id)) Modifier.lcdOverlay() else Modifier.crtOverlay(scanlines))
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 0.08f),
                            0.35f to Color.Transparent,
                            1f to Color.Transparent
                        )
                    )
                )
            }
        }
    }
}

@Composable
fun genreLabel(genre: String?): String {
    val codes = remember(genre) { GenreLabels.resolve(genre) }
    return codes.map { code ->
        stringResource(
            when (code) {
                "platform" -> R.string.game_genre_platform
                "adventure" -> R.string.game_genre_adventure
                "rpg" -> R.string.game_genre_rpg
                "racing" -> R.string.game_genre_racing
                "fighting" -> R.string.game_genre_fighting
                "shooter" -> R.string.game_genre_shooter
                "puzzle" -> R.string.game_genre_puzzle
                "strategy" -> R.string.game_genre_strategy
                "sim" -> R.string.game_genre_sim
                "run" -> R.string.game_genre_run
                "beat" -> R.string.game_genre_beat
                "action" -> R.string.game_genre_action
                "horror" -> R.string.game_genre_horror
                "rhythm" -> R.string.game_genre_rhythm
                "arcade" -> R.string.game_genre_arcade
                "sports" -> R.string.game_genre_sports
                "action_adventure" -> R.string.game_genre_action_adventure
                "jrpg" -> R.string.game_genre_jrpg
                "shoot_em_up" -> R.string.game_genre_shoot_em_up
                else -> error("Unmapped canonical genre: $code")
            }
        )
    }.joinToString(" / ")
}

/** Stable slots: missing or unrecognised metadata stays blank, never an inferred or filler value. */
@Composable
fun GameMetadataCells(
    metadata: GameMetadata?,
    accent: Color,
    modifier: Modifier = Modifier,
    showPlayers: Boolean = false
) {
    Row(modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MetaCell(
            stringResource(R.string.game_meta_genre),
            genreLabel(metadata?.genre),
            accent,
            Modifier.weight(1f).fillMaxHeight()
        )
        MetaCell(
            stringResource(R.string.game_meta_year),
            metadata?.year?.toString().orEmpty(),
            accent,
            Modifier.weight(1f).fillMaxHeight()
        )
        if (showPlayers) {
            val players = metadata?.players?.takeIf { it.isNotBlank() } ?: stringResource(R.string.game_players_single)
            MetaCell(
                stringResource(R.string.game_meta_players),
                players,
                accent,
                Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
fun MetaCell(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val retro = LocalRetroTheme.current
    val cs = MaterialTheme.colorScheme
    val (_, tonalFg) = orionTonalPair(accent)
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(
                if (retro) cs.surfaceContainer.copy(alpha = 0.62f)
                else cs.surfaceContainerHigh
            )
            .border(
                1.dp,
                if (retro) Color.White.copy(alpha = 0.1f) else cs.outlineVariant.copy(alpha = 0.45f),
                shape
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            label.uppercase(LocalConfiguration.current.locales[0]),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            color = if (retro) accent else tonalFg,
            maxLines = 1
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            color = retroOnSurface(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
