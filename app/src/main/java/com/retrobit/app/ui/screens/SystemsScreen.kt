package com.retrobit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import com.retrobit.app.ui.components.LocalConstrained
import com.retrobit.app.ui.components.LocalUiEffects
import com.retrobit.app.data.UiEffect
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.ui.components.importStageLabel
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.ConsoleInfo
import kotlinx.coroutines.flow.collectLatest
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.components.BackdropImage
import com.retrobit.app.ui.components.ConsoleIcon
import com.retrobit.app.ui.components.ConsoleWordmark
import com.retrobit.app.ui.components.GamepadHint
import com.retrobit.app.ui.components.GamepadHintBar
import com.retrobit.app.ui.components.HintBlue
import com.retrobit.app.ui.components.HintGreen
import com.retrobit.app.ui.components.HintYellow
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.LocalUiSounds
import com.retrobit.app.ui.components.OrionCarouselDots
import com.retrobit.app.ui.components.OrionCookie6
import com.retrobit.app.ui.components.OrionMorphBadge
import com.retrobit.app.ui.components.RequestFocusOnWindowFocus
import com.retrobit.app.ui.components.UiSound
import com.retrobit.app.ui.components.orionTonalPair
import com.retrobit.app.ui.components.RetroBackdrop
import com.retrobit.app.ui.components.RetroClock
import com.retrobit.app.ui.components.RetroChip
import com.retrobit.app.ui.components.RetroNavButton
import com.retrobit.app.ui.components.RetroPanel
import com.retrobit.app.ui.components.RetrobitMark
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.focusGlow
import com.retrobit.app.ui.components.focusLift
import com.retrobit.app.ui.components.onAccent
import com.retrobit.app.ui.components.retroOnSurface
import com.retrobit.app.ui.components.rememberRomZipLauncher
import com.retrobit.app.ui.components.retroShortcuts
import com.retrobit.app.ui.theme.TechFont
import com.retrobit.app.ui.theme.PixelFont
import com.retrobit.app.ui.theme.Display
import com.retrobit.app.ui.minigames.GameCornerArtwork
import com.retrobit.app.ui.minigames.GameCornerBackdrop
import com.retrobit.app.ui.minigames.TvCornerBackdrop
import com.retrobit.app.ui.minigames.GameId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.abs

internal fun tvCarouselSlotCount(width: Dp): Int = when {
    width >= 800.dp -> 5
    width >= 460.dp -> 3
    else -> 1
}

/** Frontend destinations only: Mini Games must never become a ROM/core console. */
internal const val GAME_CORNER_ID = "__game_corner"

internal data class CarouselEntry(val console: ConsoleInfo?) {
    val id: String get() = console?.id ?: GAME_CORNER_ID
    val isGameCorner: Boolean get() = console == null
}

internal fun carouselDestinationIds(
    consoleIds: List<String>,
    showGameCorner: Boolean = true
): List<String> {
    val consoles = consoleIds.filterNot { it == GAME_CORNER_ID }.distinct()
    return if (showGameCorner) listOf(GAME_CORNER_ID) + consoles else consoles
}

internal fun carouselWrappedIndex(index: Int, size: Int): Int =
    ((index % size) + size) % size

internal fun carouselSelectionIndex(ids: List<String>, selectedId: String): Int =
    ids.indexOf(selectedId).coerceAtLeast(0)

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun SystemsScreen(
    vm: AppViewModel,
    isTr: Boolean,
    onOpenSystem: (String) -> Unit,
    onOpenSystemGame: (consoleId: String, gameId: String) -> Unit,
    onFavorites: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onArcade: () -> Unit,
    onSelectRomFolder: (() -> Unit)?,
    onCustomCatalog: () -> Unit = {}
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val settings = LocalUiEffects.current
    val importing by vm.importing.collectAsStateWithLifecycle()
    val migrationWarning by vm.migrationWarning.collectAsStateWithLifecycle()
    val safe = LocalSafeArea.current
    val context = LocalContext.current
    val hostView = LocalView.current
    val pickZip = rememberRomZipLauncher(vm)
    val constrained = LocalConstrained.current
    val reducedMotion = !settings.animates(UiEffect.CONSOLE_DETAILS)
    val fixedTvRow = useFixedTvRow()

    val counts = remember(library, importing) {
        if (importing) emptyMap() else library.groupingBy { it.consoleId }.eachCount()
    }
    val lastByConsole = remember(library) {
        buildMap<String, com.retrobit.app.data.LibraryGame> {
            for (game in library) {
                if (game.lastPlayedAt > (get(game.consoleId)?.lastPlayedAt ?: 0L)) put(game.consoleId, game)
            }
        }
    }
    val sortedConsoles = remember(counts, settings.consoleSort, settings.consoleCustomOrder, settings.hideEmptyConsoles, isTr) {
        val stocked = ConsoleCatalog.consoles.filter { (counts[it.id] ?: 0) > 0 }
        // An empty library (or a running import) keeps every console so the carousel is never blank.
        val visible = if (settings.hideEmptyConsoles && stocked.isNotEmpty()) stocked else ConsoleCatalog.consoles
        ConsoleCatalog.sortSystems(
            visible,
            settings.consoleSort,
            settings.consoleCustomOrder,
            counts,
            isTr
        )
    }
    val systemIds = remember(sortedConsoles, settings.showGameCorner) {
        carouselDestinationIds(sortedConsoles.map { it.id }, settings.showGameCorner)
    }
    val systems = remember(systemIds, sortedConsoles) {
        val consolesById = sortedConsoles.associateBy { it.id }
        systemIds.map { CarouselEntry(consolesById[it]) }
    }
    val visibleGameCount = if (importing) 0 else library.size
    val showWallet = settings.customCatalogSources.isNotEmpty() || remember(library) { library.any { it.isCloudRom } }
    val favoriteCount = remember(library, favorites, importing) {
        if (importing) 0 else library.count { it.isFavorite(favorites) }
    }
    var selectedId by rememberSaveable {
        mutableStateOf(
            library.maxByOrNull { it.lastPlayedAt }?.takeIf { it.lastPlayedAt > 0 }?.consoleId
                ?: systems.firstOrNull { (counts[it.id] ?: 0) > 0 }?.id
                ?: systems.firstOrNull()?.id.orEmpty()
        )
    }
    // Read the selection inside the affected subcompositions, not at screen scope.
    val index by remember(systemIds) { derivedStateOf { carouselSelectionIndex(systemIds, selectedId) } }
    val selected by remember(systems) { derivedStateOf { systems[index] } }
    val gameCornerSelected by remember(systems) { derivedStateOf { selected.isGameCorner } }

    val screenFocus = remember { FocusRequester() }
    val carouselFocus = remember { FocusRequester() }
    val cardRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    var pendingCardFocusId by remember { mutableStateOf<String?>(null) }
    val favoritesFocus = remember { FocusRequester() }
    val walletFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val arcadeWallet by vm.arcadeWallet.collectAsStateWithLifecycle()
    val settingsFocus = remember { FocusRequester() }
    val phonepadFocus = remember { FocusRequester() }
    val bannerPlayFocus = remember { FocusRequester() }
    val selectHintFocus = remember { FocusRequester() }
    val heroFocus = remember { FocusRequester() }
    val padUse = LocalPadUse.current
    var carouselFocused by remember { mutableStateOf(false) }
    var focusedCardId by remember { mutableStateOf<String?>(null) }
    var headerFocused by remember { mutableStateOf(false) }
    var screenFocused by remember { mutableStateOf(false) }
    var confirmDown by remember { mutableStateOf(false) }

    // Several key edges can arrive in one frame, before the carousel recomposes.
    fun currentIndex() = carouselSelectionIndex(systemIds, selectedId)

    fun focusCarouselCard(targetId: String = systems[currentIndex()].id) {
        if (carouselFocused && focusedCardId == targetId) return
        pendingCardFocusId = targetId
        val requester = cardRequesters[targetId]
        if (requester != null) runCatching { requester.requestFocus() }
        if (!carouselFocused || focusedCardId != targetId) {
            runCatching { carouselFocus.requestFocus() }
        }
    }

    BackHandler(enabled = true) {
        if (!carouselFocused) focusCarouselCard()
    }
    BackHandler(enabled = importing) {
        Toast.makeText(
            context,
            context.getString(R.string.import_back_hint),
            Toast.LENGTH_SHORT
        ).show()
    }
    val currentImporting by rememberUpdatedState(importing)
    val sounds = LocalUiSounds.current

    fun focusHeader() {
        runCatching { if (currentImporting) bannerPlayFocus.requestFocus() else favoritesFocus.requestFocus() }
    }

    fun focusSelectedAction() {
        val target = when {
            padUse -> selectHintFocus
            currentImporting -> bannerPlayFocus
            else -> heroFocus
        }
        runCatching { target.requestFocus() }
    }

    fun select(i: Int, requestFocus: Boolean = false) {
        val nextId = systems[carouselWrappedIndex(i, systems.size)].id
        if (nextId != selectedId) {
            selectedId = nextId
            sounds.play(UiSound.CarouselStep)
        }
        if (requestFocus) {
            // The fixed TV row already has every card. Let the frame callback
            // below transfer focus together with placement. A synchronous transfer
            // would run a full accessibility diff before the selection is drawn.
            if (!fixedTvRow && constrained && carouselFocused) {
                val requester = cardRequesters[nextId]
                if (requester != null) {
                    pendingCardFocusId = null
                    runCatching { requester.requestFocus() }
                    if (focusedCardId == nextId) return
                }
            }
            pendingCardFocusId = nextId
        }
    }

    fun moveSelection(delta: Int) {
        select(currentIndex() + delta, requestFocus = true)
    }

    fun openSelected() {
        val current = systems[currentIndex()]
        if (currentImporting) {
            // Library entries are still changing. The import banner offers Mini Games and Settings.
            if (current.isGameCorner) onArcade() else runCatching { bannerPlayFocus.requestFocus() }
            return
        }
        if (current.isGameCorner) onArcade() else onOpenSystem(current.id)
    }

    fun randomGame() {
        if (currentImporting) return
        val pick = library.randomOrNull() ?: return
        // Leave the matching console list underneath the player so exiting lands on that game.
        onOpenSystemGame(pick.consoleId, pick.id)
        vm.playLibrary(pick)
    }

    LaunchedEffect(systems) {
        snapshotFlow { pendingCardFocusId }.collectLatest { targetId ->
            if (targetId == null) return@collectLatest
            if (systems.any { it.id == targetId }) {
                snapshotFlow { cardRequesters[targetId] }.first { it != null }
                withFrameNanos { }
                if (pendingCardFocusId != targetId) return@collectLatest
                runCatching { cardRequesters[targetId]?.requestFocus() }
            }
            pendingCardFocusId = null
        }
    }

    LaunchedEffect(importing) {
        if (importing) {
            // Focus the Mini Games button on the import banner and park selection on Game Corner if present.
            if (systems.any { it.isGameCorner }) selectedId = GAME_CORNER_ID
            delay(80)
            runCatching { bannerPlayFocus.requestFocus() }
        }
    }
    // Sorting, filtering or a deleted last game can drop the selected system from the carousel.
    var hadAnyGames by rememberSaveable { mutableStateOf(library.isNotEmpty()) }
    LaunchedEffect(library.size, systems) {
        if (!hadAnyGames && library.isNotEmpty()) {
            hadAnyGames = true
            if ((counts[selectedId] ?: 0) == 0) {
                selectedId = systems.firstOrNull { !it.isGameCorner && (counts[it.id] ?: 0) > 0 }?.id
                    ?: selectedId
            }
        }
        if (systems.isNotEmpty() && systems.none { it.id == selectedId }) selectedId = systems.first().id
    }
    RequestFocusOnWindowFocus(if (importing) bannerPlayFocus else carouselFocus)

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    LaunchedEffect(lifecycleState, systems.isNotEmpty(), importing) {
        if (lifecycleState != Lifecycle.State.RESUMED || importing || systems.isEmpty()) return@LaunchedEffect
        if (!hostView.hasFocus()) hostView.requestFocus()
        withFrameNanos { }
        focusCarouselCard(selectedId)
        // Keep an active key target while the selected card attaches or the outgoing route disposes.
        if (!carouselFocused && !headerFocused) runCatching { screenFocus.requestFocus() }

        fun retryFocus() {
            if (carouselFocused || headerFocused) return
            if (!hostView.hasFocus()) hostView.requestFocus()
            focusCarouselCard(selectedId)
            if (!carouselFocused && !headerFocused) runCatching { carouselFocus.requestFocus() }
            if (!carouselFocused && !headerFocused) runCatching { screenFocus.requestFocus() }
        }
        delay(180)
        retryFocus()
        delay(220)
        retryFocus()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || !screenFocused || currentImporting) {
                    return@onPreviewKeyEvent false
                }
                val key = event.key
                if (key != Key.DirectionLeft && key != Key.DirectionRight && key != Key.DirectionUp && key != Key.DirectionDown) {
                    return@onPreviewKeyEvent false
                }
                if (!hostView.hasFocus()) hostView.requestFocus()
                when (key) {
                    Key.DirectionLeft -> moveSelection(-1)
                    Key.DirectionRight -> moveSelection(1)
                    Key.DirectionUp -> focusHeader()
                    Key.DirectionDown -> focusCarouselCard(selectedId)
                }
                true
            }
            .retroShortcuts(
                onX = { if (!currentImporting) onFavorites() },
                onY = ::randomGame,
                onStart = onSettings,
                onSelect = { if (!currentImporting) onSearch() },
                onL1 = { if (!currentImporting) moveSelection(-1) },
                onR1 = { if (!currentImporting) moveSelection(1) }
            )
            .focusRequester(screenFocus)
            .onFocusChanged { screenFocused = it.isFocused }
            .focusable()
    ) {
        val narrow = maxWidth < 600.dp
        val ultraNarrow = maxWidth < 420.dp
        val compactHeader = maxWidth < 1000.dp
        val isTv = LocalIsTv.current
        // Landscape phones are wide but short: give the carousel less room so the console
        // description never collides with it.
        val shortScreen = maxHeight < 480.dp
        val carouselHeight = when {
            maxHeight < 360.dp -> 86.dp
            shortScreen -> 96.dp
            else -> 150.dp
        }
        val standardTv = isTv && constrained && !LocalRetroTheme.current
        // Standard TV uses a solid surface and theme colours. Only the favourites
        // badge uses the console accent in a wide header.
        val style = consoleStyle(if (standardTv && !importing && (compactHeader || favoriteCount == 0))
            null else selected.console)
        var lastConsoleBackdrop by remember { mutableStateOf(selected.console?.id) }
        if (!constrained) LaunchedEffect(selected.console?.id) {
            selected.console?.id?.let { lastConsoleBackdrop = it }
        }
        val backdrop: @Composable (Boolean) -> Unit = { gameCorner ->
            if (gameCorner) GameCornerBackdrop(scanlines = !constrained && settings.uiScanlines)
            else RetroBackdrop(selected.console?.id ?: lastConsoleBackdrop, scanlines = settings.uiScanlines, order = systemIds)
        }
        if (standardTv) {
            // Keep the game corner WebP decoded across D-pad steps. The layer is
            // disposed with the screen and is never allocated when the corner is hidden.
            RetroBackdrop(null)
            if (settings.showGameCorner) {
                TvCornerBackdrop(Modifier.graphicsLayer { alpha = if (gameCornerSelected) 1f else 0f })
            }
        } else if (settings.animates(UiEffect.BACKDROP_TRANSITION) && LocalRetroTheme.current) {
            Crossfade(selected.isGameCorner, animationSpec = tween(200), label = "gameCornerBackdrop", content = backdrop)
        } else {
            backdrop(gameCornerSelected)
        }

        val libraryCountText = pluralStringResource(R.plurals.games_plural, visibleGameCount, visibleGameCount) +
            " · " +
            pluralStringResource(R.plurals.systems_plural, counts.size, counts.size)
        Column(
            Modifier.fillMaxSize().padding(safe)
        ) {
            val headerDown = when {
                importing -> bannerPlayFocus
                standardTv && !headerFocused -> carouselFocus
                else -> cardRequesters[selected.id] ?: carouselFocus
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp)
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.DirectionDown || event.type != KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent false
                        }
                        if (currentImporting) runCatching { bannerPlayFocus.requestFocus() }
                        else focusCarouselCard()
                        true
                    }
                    .onFocusChanged {
                        headerFocused = it.hasFocus
                        if (headerFocused) pendingCardFocusId = null
                    }
                    .focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (ultraNarrow) 6.dp else 10.dp)
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    RetrobitMark(accent = style.accent, compact = narrow, showSlogan = !shortScreen)
                    if (!narrow) {
                        Spacer(Modifier.width(if (compactHeader) 10.dp else 16.dp))
                        Text(
                            libraryCountText,
                            style = MaterialTheme.typography.labelMedium,
                            color = retroOnSurface(0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!importing) {
                    if (showWallet) {
                        ArcadeWalletPill(
                            wallet = arcadeWallet,
                            onClick = vm::openArcadeShop,
                            compact = ultraNarrow || compactHeader,
                            modifier = Modifier.headerFocus(walletFocus, headerDown, next = favoritesFocus)
                        )
                    }
                    RetroNavButton(
                        Icons.Rounded.Favorite,
                        if (compactHeader) null else stringResource(R.string.favorites),
                        style.accent,
                        onFavorites,
                        modifier = Modifier.headerFocus(
                            favoritesFocus,
                            headerDown,
                            previous = if (showWallet) walletFocus else FocusRequester.Default,
                            next = searchFocus
                        ),
                        badge = favoriteCount.takeIf { it > 0 && !compactHeader }?.toString(),
                        contentDescription = stringResource(R.string.favorites)
                    )
                    RetroNavButton(
                        Icons.Rounded.Search,
                        if (compactHeader) null else stringResource(R.string.search),
                        style.accent,
                        onSearch,
                        modifier = Modifier.headerFocus(searchFocus, headerDown, previous = favoritesFocus, next = phonepadFocus),
                        contentDescription = stringResource(R.string.search)
                    )
                    PhonePadButton(
                        compactHeader, style.accent, settings.layoutMode,
                        Modifier.headerFocus(phonepadFocus, headerDown, previous = searchFocus, next = settingsFocus)
                    )
                }
                RetroNavButton(
                    Icons.Rounded.Settings,
                    null,
                    style.accent,
                    onSettings,
                    modifier = Modifier.headerFocus(
                        settingsFocus,
                        headerDown,
                        previous = if (importing) FocusRequester.Cancel else phonepadFocus
                    ),
                    contentDescription = stringResource(R.string.settings)
                )
                if (!compactHeader) {
                    Spacer(Modifier.width(4.dp))
                    RetroClock()
                }
            }
            if (narrow && libraryCountText.isNotBlank()) {
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .clip(CircleShape)
                        .background(retroOnSurface(0.10f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        libraryCountText,
                        style = MaterialTheme.typography.labelSmall,
                        color = retroOnSurface(0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (importing) {
                ScanBanner(
                    vm = vm,
                    onCancel = vm::cancelImport,
                    accent = style.accent,
                    onPlay = onArcade,
                    onSettings = onSettings.takeIf { isTv },
                    playFocus = bannerPlayFocus,
                    onUp = { runCatching { settingsFocus.requestFocus() } },
                    onDown = { focusCarouselCard() },
                    compact = shortScreen || ultraNarrow,
                    modifier = Modifier.padding(top = if (shortScreen) 6.dp else 12.dp)
                )
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val style = consoleStyle(if (standardTv) null else selected.console)
                val bannerMaxHeight = maxHeight
                // Mini Games has no library banner. Keep the console layout stable
                // on TV so visiting Mini Games doesn't resize every console label.
                val retainBanner = standardTv && reducedMotion
                val showMigrationBanner = migrationWarning && (retainBanner || !gameCornerSelected)
                val showEmptyBanner = !showMigrationBanner && library.isEmpty() && !importing &&
                    (retainBanner || !gameCornerSelected)
                val hasBanner = showMigrationBanner || showEmptyBanner
                val bannerSlot = if (retainBanner && hasBanner) Modifier.layout { measurable, constraints ->
                    if (gameCornerSelected) {
                        layout(0, 0) {}
                    } else {
                        val item = measurable.measure(constraints)
                        layout(item.width, item.height) { item.placeRelative(0, 0) }
                    }
                } else Modifier
                val compactInfo = maxHeight < 300.dp || (hasBanner && maxHeight < 390.dp)
                val tinyInfo = maxHeight < 215.dp || (hasBanner && maxHeight < 305.dp)
                val microInfo = maxHeight < 135.dp || (hasBanner && maxHeight < 215.dp)
                val immediate = reducedMotion
                if (!narrow && maxHeight >= if (hasBanner) 310.dp else 270.dp) {
                    // Fit the year in the free space right of the info column.
                    val yearSize = with(LocalDensity.current) {
                        minOf(150.dp, (maxWidth - 520.dp).coerceAtLeast(180.dp) / 3.3f, maxHeight * 0.62f).toSp()
                    }
                    val yearModifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 6.dp)
                    // The 150sp year is the costliest layout on the screen.
                    val yearImmediate = immediate
                    if (yearImmediate) {
                        selected.console?.takeIf { it.year > 0 }?.let { console ->
                            Box(yearModifier) { YearMark(console, yearSize) }
                        }
                    } else {
                        AnimatedContent(
                            targetState = selected,
                            transitionSpec = {
                                (fadeIn(tween(160)) togetherWith fadeOut(tween(110)))
                                    .using(null)
                            },
                            contentAlignment = Alignment.CenterEnd,
                            label = "systemYear",
                            modifier = yearModifier
                        ) { system ->
                            system.console?.takeIf { it.year > 0 }?.let { YearMark(it, yearSize) }
                        }
                    }
                }
                Column(
                    Modifier
                        .align(if (narrow && !shortScreen) Alignment.CenterStart else Alignment.BottomStart)
                        .widthIn(max = if (hasBanner && !narrow) 620.dp else 560.dp)
                        .padding(bottom = if (compactInfo) 6.dp else 14.dp)
                ) {
                    val showInfo: @Composable (CarouselEntry) -> Unit = { system ->
                        if (system.isGameCorner) GameCornerInfo(
                            compact = bannerMaxHeight < 300.dp,
                            tiny = bannerMaxHeight < 215.dp,
                            micro = bannerMaxHeight < 135.dp
                        )
                        else system.console?.let {
                            SystemInfo(
                                it,
                                lastByConsole[it.id],
                                counts[it.id] ?: 0,
                                isTr,
                                compact = compactInfo,
                                tiny = tinyInfo,
                                micro = microInfo
                            )
                        }
                    }
                    val heroClickModifier = Modifier
                        .weight(1f, fill = false)
                        .focusRequester(heroFocus)
                        .onPreviewKeyEvent { event ->
                            if (event.key != Key.DirectionUp && event.key != Key.DirectionDown) {
                                return@onPreviewKeyEvent false
                            }
                            if (event.type == KeyEventType.KeyDown) {
                                if (event.key == Key.DirectionUp) focusHeader() else focusCarouselCard()
                            }
                            true
                        }
                        .clickable(
                            enabled = !importing,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = ::openSelected
                        )
                    if (standardTv && immediate) {
                        // The labels are bounded by the console catalog. Measure just
                        // the active one and keep previously measured text for reuse.
                        Layout(
                            modifier = heroClickModifier,
                            content = {
                                systems.forEach { entry ->
                                    key(entry.id) {
                                        val label = if (entry.isGameCorner) {
                                            val extra = if (compactInfo && bannerMaxHeight >= 300.dp) 8.dp else 0.dp
                                            Modifier.widthIn(max = 560.dp).padding(bottom = extra)
                                        } else Modifier
                                        Box(label) { showInfo(entry) }
                                    }
                                }
                            }
                        ) { labels, constraints ->
                            val label = labels[index].measure(constraints)
                            layout(label.width, label.height) { label.placeRelative(0, 0) }
                        }
                    } else if (immediate) {
                        Box(heroClickModifier) { showInfo(selected) }
                    } else {
                        AnimatedContent(
                            targetState = selected,
                            transitionSpec = {
                                (fadeIn(tween(160)) togetherWith fadeOut(tween(110)))
                                    .using(null)
                            },
                            label = "systemInfo",
                            modifier = heroClickModifier
                        ) { showInfo(it) }
                    }
                    if (showMigrationBanner) {
                        Spacer(bannerSlot.height(if (tinyInfo) 6.dp else 12.dp))
                        RetroPanel(bannerSlot.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = if (tinyInfo) 8.dp else 12.dp)) {
                                Text(
                                    stringResource(R.string.library_migration_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = retroOnSurface(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (bannerMaxHeight >= 150.dp) {
                                    Text(
                                        stringResource(R.string.library_migration_warning),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = retroOnSurface(0.7f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else if (showEmptyBanner) {
                        Spacer(bannerSlot.height(if (tinyInfo) 6.dp else 10.dp))
                        RetroPanel(bannerSlot.fillMaxWidth()) {
                            FlowRow(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = if (tinyInfo) 8.dp else 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val folderAction = onSelectRomFolder.takeUnless { isTv }
                                Column(
                                    (if (folderAction != null && narrow) Modifier.fillMaxWidth() else Modifier.weight(1f))
                                        .align(Alignment.CenterVertically)
                                ) {
                                    Text(
                                        stringResource(R.string.home_empty_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = retroOnSurface(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (bannerMaxHeight >= 155.dp) {
                                        Text(
                                            stringResource(R.string.home_empty_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = retroOnSurface(0.72f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                RetroChip(
                                    stringResource(R.string.home_empty_action),
                                    selected = false,
                                    accent = style.accent,
                                    onClick = pickZip
                                )
                                RetroChip(
                                    stringResource(R.string.catalog_source),
                                    selected = false,
                                    accent = style.accent,
                                    onClick = onCustomCatalog
                                )
                                if (folderAction != null) {
                                    RetroChip(
                                        stringResource(R.string.import_rom_folder),
                                        selected = false,
                                        accent = style.accent,
                                        onClick = folderAction
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LauncherCarousel(
                systems = systems,
                counts = counts,
                selection = { index },
                focused = carouselFocused,
                cardRequesters = cardRequesters,
                onCardFocused = { i ->
                    focusedCardId = systems.getOrNull(i)?.id
                    val pendingId = pendingCardFocusId
                    if (!importing && i in systems.indices && (pendingId == null || systems[i].id == pendingId)) {
                        select(i)
                    }
                },
                onTapPanel = { i ->
                    if (importing) {
                        if (systems.getOrNull(i)?.isGameCorner == true) onArcade()
                        else runCatching { bannerPlayFocus.requestFocus() }
                    } else {
                        if (i == currentIndex()) openSelected() else select(i, requestFocus = true)
                    }
                },
                onSettle = { i -> if (!importing && i in systems.indices) select(i) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(carouselHeight)
                    .then(if (importing) Modifier.graphicsLayer { alpha = 0.45f } else Modifier)
                    .focusRequester(carouselFocus)
                    .onFocusChanged {
                        if (!it.hasFocus) {
                            confirmDown = false
                            if (carouselFocused) pendingCardFocusId = null
                        }
                        carouselFocused = it.hasFocus
                    }
                    .onPreviewKeyEvent { event ->
                        if (importing) {
                            when (event.key) {
                                Key.DirectionUp -> {
                                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                        focusHeader()
                                    }
                                    true
                                }
                                Key.DirectionDown -> {
                                    if (event.type == KeyEventType.KeyDown) focusSelectedAction()
                                    true
                                }
                                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                    if (event.type == KeyEventType.KeyUp) onArcade()
                                    true
                                }
                                Key.ButtonStart, Key.Menu -> false // Let the screen open Settings.
                                else -> true
                            }
                        } else when (event.key) {
                            Key.DirectionLeft -> {
                                if (event.type == KeyEventType.KeyDown) moveSelection(-1)
                                true
                            }
                            Key.DirectionRight -> {
                                if (event.type == KeyEventType.KeyDown) moveSelection(1)
                                true
                            }
                            Key.DirectionUp -> {
                                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                    focusHeader()
                                }
                                true
                            }
                            Key.DirectionDown -> {
                                if (event.type == KeyEventType.KeyDown) focusSelectedAction()
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                when (event.type) {
                                    KeyEventType.KeyDown -> confirmDown = true
                                    // Opening on key-up keeps the release away from the gamelist rows.
                                    KeyEventType.KeyUp -> if (confirmDown) {
                                        confirmDown = false
                                        openSelected()
                                    }
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    .focusGroup()
            )

            if (!shortScreen && systems.size > 1) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SelectionDots(systems.size, { index }, style.accent)
                }
            }

            GamepadHintBar(
                hints = if (importing) {
                    listOf(
                        GamepadHint("A", stringResource(R.string.arcade_title), HintGreen, onArcade),
                        GamepadHint("START", stringResource(R.string.hint_menu), retroOnSurface(), onSettings)
                    )
                } else buildList {
                    add(GamepadHint("A", stringResource(R.string.hint_select), HintGreen, ::openSelected))
                    add(GamepadHint("X", stringResource(R.string.favorites), HintBlue, onFavorites))
                    if (library.isNotEmpty()) add(GamepadHint("Y", stringResource(R.string.hint_random), HintYellow, ::randomGame))
                    // Short TVs keep the primary hints on one line; shortcuts still work.
                    if (!shortScreen) {
                        add(GamepadHint("SELECT", stringResource(R.string.search), retroOnSurface(), onSearch))
                        add(GamepadHint("START", stringResource(R.string.hint_menu), retroOnSurface(), onSettings))
                    }
                },
                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                firstActionModifier = Modifier.focusRequester(selectHintFocus)
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.DirectionUp) return@onPreviewKeyEvent false
                        if (event.type == KeyEventType.KeyDown) focusCarouselCard()
                        true
                    }
            )
        }
    }
}

/** Keep horizontal focus inside the header, including at the ends of the row. */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.headerFocus(
    requester: FocusRequester,
    carouselFocusRequester: FocusRequester,
    previous: FocusRequester = FocusRequester.Cancel,
    next: FocusRequester = FocusRequester.Cancel
): Modifier = focusRequester(requester).focusProperties {
    start = previous
    end = next
    down = carouselFocusRequester
}

@Composable
internal fun PhonePadButton(compact: Boolean, accent: Color, layoutMode: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val connectedPhones = PhonePadLan.peerSeats.count { it.value }
    val title = stringResource(R.string.pad_title)
    RetroNavButton(
        Icons.Rounded.SportsEsports,
        if (compact) null else title,
        accent,
        { context.openPhonepad(layoutMode) },
        modifier = modifier,
        painter = painterResource(R.drawable.ic_phone_pad),
        badge = connectedPhones.takeIf { it > 0 }?.toString(),
        contentDescription = title
    )
}

@Composable
private fun YearMark(system: ConsoleInfo, fontSize: androidx.compose.ui.unit.TextUnit) {
    val retro = LocalRetroTheme.current
    val accent = if (retro) consoleStyle(system).accent else MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val strokePx = with(density) { 2.5.dp.toPx() }
    val face = remember(fontSize) {
        TextStyle(
            fontFamily = TechFont,
            fontWeight = FontWeight.Black,
            fontSize = fontSize,
            lineHeight = fontSize * 1.05f,
            letterSpacing = fontSize * 0.02f
        )
    }
    val text = remember(system.year) { system.year.toString() }
    if (LocalConstrained.current) {
        Text(text, style = face, color = accent.copy(alpha = if (retro) 0.58f else 0.28f), maxLines = 1)
        return
    }
    // One measured layout, drawn nine times: a stroked 150sp text and a blurred halo each
    // cost tens of ms per carousel step on TV SoCs.
    val measurer = rememberTextMeasurer()
    val layout = remember(text, face) { measurer.measure(text, style = face, maxLines = 1) }
    val outline = accent.copy(alpha = if (retro) 0.85f else 0.4f)
    val fill = accent.copy(alpha = if (retro) 0.24f else 0.1f)
    val halo = if (retro) Offset(strokePx * 2.4f, strokePx * 2.4f) else Offset.Zero
    Spacer(
        Modifier
            .size(with(density) { layout.size.width.toDp() }, with(density) { layout.size.height.toDp() })
            .drawBehind {
                val o = strokePx / 2f
                if (retro) drawText(layout, color = Color.Black.copy(alpha = 0.6f), topLeft = halo)
                for (dx in -1..1) for (dy in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    drawText(layout, color = outline, topLeft = Offset(dx * o, dy * o))
                }
                drawText(layout, color = fill)
            }
    )
}

@Composable
private fun GameCornerInfo(compact: Boolean, tiny: Boolean, micro: Boolean = false) {
    val accent = consoleStyle(null).accent
    val games = GameId.entries
    Column(verticalArrangement = Arrangement.spacedBy(if (tiny) 5.dp else 8.dp)) {
        if (!micro) Text(
            pluralStringResource(R.plurals.arcade_builtin, games.size, games.size)
                .uppercase(LocalConfiguration.current.locales[0]),
            style = MaterialTheme.typography.labelLarge,
            color = accent
        )
        Text(
            stringResource(R.string.arcade_title),
            fontFamily = if (LocalRetroTheme.current) PixelFont else Display,
            fontWeight = FontWeight.Normal,
            fontSize = if (micro) 16.sp else if (tiny) 20.sp else if (compact) 26.sp else 34.sp,
            lineHeight = if (micro) 22.sp else if (tiny) 26.sp else if (compact) 32.sp else 40.sp,
            color = retroOnSurface(),
            maxLines = if (micro) 1 else 2,
            overflow = TextOverflow.Ellipsis
        )
        if (!tiny) Text(
            stringResource(R.string.arcade_hint_idle, games.size),
            style = MaterialTheme.typography.bodyMedium,
            color = retroOnSurface(0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!micro) Text(
            games.map { stringResource(it.nameRes) }.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SystemInfo(
    system: ConsoleInfo,
    last: com.retrobit.app.data.LibraryGame?,
    count: Int,
    isTr: Boolean,
    compact: Boolean = false,
    tiny: Boolean = false,
    micro: Boolean = false
) {
    val style = consoleStyle(system)
    val locale = LocalConfiguration.current.locales[0]
    Column {
        if (!micro) {
            ConsoleIcon(
                system.id,
                style.accent,
                Modifier.size(if (tiny) 22.dp else if (compact) 30.dp else 56.dp),
                cacheAtDisplaySize = LocalIsTv.current && LocalConstrained.current
            )
            Spacer(Modifier.height(if (tiny) 2.dp else if (compact) 4.dp else 8.dp))
            Text(
                remember(system) {
                    listOfNotNull(system.maker.takeIf { it.isNotBlank() }, system.year.takeIf { it > 0 })
                        .joinToString("  ·  ").uppercase(java.util.Locale.ROOT)
                },
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = if (tiny) 2.sp else 3.sp,
                color = style.accent,
                maxLines = 1
            )
            Spacer(Modifier.height(if (tiny) 2.dp else if (compact) 3.dp else 10.dp))
        }
        val wordmarkSize = if (micro) 24.sp else if (tiny) 28.sp else if (compact) 36.sp else 60.sp
        ConsoleWordmark(
            system,
            size = wordmarkSize,
            showStrip = !micro && system.id != "snes",
            modifier = Modifier.clearAndSetSemantics { contentDescription = style.wordmark }
        )
        if (!micro && count > 0 && system.id == "snes" && LocalRetroTheme.current) {
            val eraTag = "16-BIT"
            if (eraTag.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFC4B5FD))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        eraTag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2E1A5E),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(if (micro) 2.dp else if (tiny) 2.dp else if (compact) 4.dp else 14.dp))
        Text(
            system.localizedName(isTr),
            style = if (micro || tiny) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            color = retroOnSurface(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        // Very short landscape screens keep only the essentials so nothing is cut mid-glyph.
        // Empty consoles suppress the historical flavour blurb so empty-state guidance stays immediate.
        if (!micro && !tiny && count > 0) {
            Text(
                remember(system, locale) { system.localizedDescription(locale.language) },
                style = MaterialTheme.typography.bodyMedium,
                color = retroOnSurface(0.72f),
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(Modifier.height(if (micro) 4.dp else if (tiny) 5.dp else 12.dp))
        val (countBg, countFg) = orionTonalPair(style.accent)
        val countLabel = pluralStringResource(R.plurals.games_plural, count, count).uppercase(locale)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (countLabel.isNotBlank()) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (count > 0) countBg else retroOnSurface(0.14f))
                        .border(
                            1.dp,
                            if (count > 0) style.accent.copy(alpha = 0.45f) else Color.Transparent,
                            CircleShape
                        )
                        .padding(
                            horizontal = if (micro || tiny) 10.dp else 14.dp,
                            vertical = if (micro || tiny) 4.dp else 7.dp
                        )
                ) {
                    Text(
                        countLabel,
                        fontFamily = TechFont.takeIf { !isTr },
                        style = if (micro) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (count > 0) countFg else retroOnSurface()
                    )
                }
            }
            if (count > 0 && !micro && !tiny && last != null) {
                Text(
                    "${stringResource(R.string.last_played)}: ${last.title}",
                    style = MaterialTheme.typography.labelMedium,
                    color = retroOnSurface(0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SelectionDots(count: Int, selection: () -> Int, accent: Color) {
    OrionCarouselDots(
        count = count,
        selectedIndex = selection(),
        activeColor = if (LocalRetroTheme.current) accent else MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun useFixedTvRow() = LocalIsTv.current &&
    !LocalUiEffects.current.animates(UiEffect.CAROUSEL) &&
    LocalConfiguration.current.touchscreen == android.content.res.Configuration.TOUCHSCREEN_NOTOUCH

/** TV has a small, bounded catalog of consoles. Keep their focus targets attached
 * and reposition the row in placement, without a lazy-list composition per key.
 * Touch layouts and animated carousels retain their existing drag/snap behaviour.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LauncherCarousel(
    systems: List<CarouselEntry>,
    counts: Map<String, Int>,
    selection: () -> Int,
    focused: Boolean,
    cardRequesters: MutableMap<String, FocusRequester>,
    onCardFocused: (Int) -> Unit,
    onTapPanel: (Int) -> Unit,
    onSettle: (Int) -> Unit,
    modifier: Modifier
) {
    if (!useFixedTvRow()) {
        SystemCarousel(systems, counts, selection(), focused, cardRequesters,
            onCardFocused, onTapPanel, onSettle, modifier)
        return
    }
    // Publish one value to placement, semantics and layers in the same snapshot.
    val displayed by rememberUpdatedState(selection())
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val slots = tvCarouselSlotCount(maxWidth)
        val spacing = 16.dp
        val gaps = spacing * (slots - 1)
        val width = minOf(210.dp, (maxWidth - gaps).coerceAtLeast(3.dp) / slots)
        val height = (maxHeight - 16.dp).coerceIn(64.dp, 118.dp)
        val stride = with(LocalDensity.current) { width.roundToPx() + spacing.roundToPx() }
        val settle by rememberUpdatedState(onSettle)
        val current by rememberUpdatedState(selection)
        val wheel = remember(systems.size, stride) { mutableStateOf(0f) }
        val scroll = rememberScrollableState { delta ->
            val total = wheel.value - delta
            val steps = (total / stride).toInt()
            val next = (current() + steps).coerceIn(systems.indices)
            wheel.value = if (steps == 0) total else total % stride
            if (next != current()) settle(next)
            delta
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides SelectionDrivenCarousel) {
            Layout(
                modifier = Modifier.width(width * slots + gaps).fillMaxHeight().clipToBounds()
                    .scrollable(scroll, Orientation.Horizontal),
                content = {
                    systems.forEachIndexed { i, entry ->
                        key(entry.id) {
                            val requester = remember { FocusRequester() }
                            DisposableEffect(entry.id) {
                                cardRequesters[entry.id] = requester
                                onDispose { cardRequesters.remove(entry.id) }
                            }
                            SystemPanel(
                                console = entry,
                                count = if (entry.isGameCorner) GameId.entries.size else counts[entry.id] ?: 0,
                                distance = 0,
                                focused = focused,
                                focusRequester = requester,
                                onFocused = { onCardFocused(i) },
                                onTap = { onTapPanel(i) },
                                height = height,
                                compact = false,
                                modifier = Modifier.width(width),
                                tvDistance = { abs(i - displayed) }
                            )
                        }
                    }
                }
            ) { measurables, constraints ->
                val cards = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val center = displayed
                    cards.forEachIndexed { i, card ->
                        card.placeRelativeWithLayer(
                            (constraints.maxWidth - card.width) / 2 + (i - center) * stride,
                            (constraints.maxHeight - card.height) / 2
                        )
                    }
                }
            }
        }
    }
}

// TV's default focus pivot puts the left edge at 30% of the row, which
// competes with scrollToItem and leaves two half-cards after focus returns.
@OptIn(ExperimentalFoundationApi::class)
private object SelectionDrivenCarousel : BringIntoViewSpec {
    // onCardFocused updates the selection. Let the one LazyList effect below
    // move it, even when several D-pad events arrive during a scroll.
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SystemCarousel(
    systems: List<CarouselEntry>,
    counts: Map<String, Int>,
    index: Int,
    focused: Boolean,
    cardRequesters: MutableMap<String, FocusRequester>,
    onCardFocused: (Int) -> Unit,
    onTapPanel: (Int) -> Unit,
    onSettle: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = index)
    val reducedMotion = !LocalUiEffects.current.animates(UiEffect.CAROUSEL)
    var dragged by remember { mutableStateOf(false) }
    LaunchedEffect(index, systems, reducedMotion) {
        // The first composition already starts at the selected card. Avoid a second
        // measure pass (and a no-op snap animation) when focus returns to that same item.
        if (!dragged && (listState.firstVisibleItemIndex != index || listState.firstVisibleItemScrollOffset != 0)) {
            if (reducedMotion) listState.requestScrollToItem(index)
            else listState.animateScrollToItem(index)
        }
    }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) dragged = true }
    }
    val currentOnSettle by rememberUpdatedState(onSettle)
    LaunchedEffect(listState) {
        snapshotFlow {
            if (!dragged) return@snapshotFlow null
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            listState.isScrollInProgress to
                info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
        }.collect { result ->
            val (scrolling, centered) = result ?: return@collect
            centered?.let { currentOnSettle(it) }
            if (!scrolling) dragged = false
        }
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val tv = LocalIsTv.current
        val spacing = if (tv) 16.dp else 8.dp
        val slots = if (tv) tvCarouselSlotCount(maxWidth) else if (maxWidth >= 800.dp) 5 else 3
        val gaps = spacing * (slots - 1)
        val panelWidth = minOf(210.dp, (maxWidth - gaps).coerceAtLeast(3.dp) / slots)
        val rowWidth = panelWidth * slots + gaps
        val available = (maxHeight - 16.dp).coerceIn(64.dp, 118.dp)
        val panelHeight = if (tv) available else minOf(available, (panelWidth * 0.68f).coerceAtLeast(64.dp))
        val side = ((rowWidth - panelWidth) / 2).coerceAtLeast(0.dp)
        CompositionLocalProvider(LocalBringIntoViewSpec provides SelectionDrivenCarousel) {
            LazyRow(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(listState),
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(rowWidth).fillMaxHeight()
            ) {
                itemsIndexed(systems, key = { _, c -> c.id }, contentType = { _, _ -> "system" }) { i, console ->
                    val requester = remember(console.id) { FocusRequester() }
                    DisposableEffect(console.id) {
                        cardRequesters[console.id] = requester
                        onDispose { cardRequesters.remove(console.id) }
                    }
                    SystemPanel(
                        console = console,
                        count = if (console.isGameCorner) GameId.entries.size else counts[console.id] ?: 0,
                        distance = abs(i - index).coerceAtMost(2),
                        focused = focused && i == index,
                        focusRequester = requester,
                        onFocused = { onCardFocused(i) },
                        onTap = { onTapPanel(i) },
                        height = panelHeight,
                        compact = !tv && panelWidth < 155.dp,
                        modifier = Modifier.width(panelWidth)
                    )
                }
            }
        }
    }
}

private fun panelScale(distance: Int, tv: Boolean): Float = when (distance) {
    0 -> if (tv) 1.10f else 1.045f
    1 -> 0.93f
    else -> 0.86f
}

private fun panelOpacity(distance: Int, count: Int): Float = when {
    distance == 0 -> 1f
    count == 0 -> 0.36f
    distance == 1 -> 0.7f
    else -> 0.46f
}

@Composable
private fun SystemPanel(
    console: CarouselEntry,
    count: Int,
    distance: Int,
    focused: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onTap: () -> Unit,
    height: Dp,
    compact: Boolean,
    modifier: Modifier = Modifier,
    tvDistance: (() -> Int)? = null
) {
    val style = consoleStyle(console.console)
    val retro = LocalRetroTheme.current
    val selected = tvDistance == null && distance == 0
    val reducedMotion = !LocalUiEffects.current.animates(UiEffect.CAROUSEL)
    val constrained = LocalConstrained.current
    val tv = LocalIsTv.current
    val targetScale = panelScale(distance, tv)
    val targetAlpha = panelOpacity(distance, count)
    val scale = if (reducedMotion) null else animateFloatAsState(targetScale, tween(160), label = "panelScale")
    val opacity = if (reducedMotion) null else animateFloatAsState(targetAlpha, tween(160), label = "panelAlpha")
    val glow = if (!retro || reducedMotion) null else
        animateFloatAsState(if (selected) 1f else 0f, tween(160), label = "panelGlow")
    val shape = remember(compact) { RoundedCornerShape(if (compact) 14.dp else 24.dp) }
    val inset = if (compact) 5.dp else 8.dp
    val caption = if (compact) 7.dp else 12.dp
    val cs = MaterialTheme.colorScheme
    val (tonalBg, tonalFg) = orionTonalPair(style.accent)
    val title = if (console.isGameCorner) stringResource(R.string.arcade_title)
    else console.console?.name ?: console.id
    Box(
        modifier
            .height(height)
            .graphicsLayer {
                // Combine the rounded clip and scale in the same RenderNode.
                if (constrained) {
                    this.shape = shape
                    clip = true
                }
                val position = tvDistance?.invoke()
                scaleX = if (position != null) panelScale(position, tv) else scale?.value ?: targetScale
                scaleY = scaleX
                alpha = if (position != null) panelOpacity(position, count) else opacity?.value ?: targetAlpha
                // Cards overlap image, gradient and border; per-draw alpha skips a saveLayer each.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .then(if (retro && !constrained) Modifier.focusGlow({ glow?.value ?: if (selected) 1f else 0f }, style.accent, shape, 14.dp) else Modifier)
            .then(if (constrained) Modifier else Modifier.clip(shape))
            .then(if (constrained && !retro) Modifier else Modifier.background(if (retro) Color.Black else cs.surfaceContainerHigh))
            .then(
                if (tvDistance != null) {
                    val ink = when {
                        focused -> if (retro) retroOnSurface() else cs.primary
                        retro -> style.accent
                        else -> cs.primary.copy(alpha = 0.72f)
                    }
                    Modifier.drawWithContent {
                        drawContent()
                        if (tvDistance() == 0) {
                            val stroke = 3.dp.toPx()
                            val insetPx = stroke / 2f
                            drawRoundRect(ink, Offset(insetPx, insetPx),
                                Size(size.width - stroke, size.height - stroke),
                                CornerRadius(24.dp.toPx() - insetPx), style = Stroke(stroke))
                        }
                    }
                } else if (constrained && !selected) Modifier else Modifier.border(
                    if (selected) 3.dp else 1.dp,
                    when {
                        focused -> if (retro) retroOnSurface() else cs.primary
                        selected -> if (retro) style.accent else cs.primary.copy(alpha = 0.72f)
                        retro -> Color.White.copy(alpha = 0.16f)
                        else -> cs.outlineVariant.copy(alpha = 0.6f)
                    },
                    shape
                )
            )
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .semantics(mergeDescendants = true) {
                contentDescription = "$title, $count"
                this.selected = tvDistance?.let { it() == 0 } ?: selected
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap
            )
    ) {
        Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        if (console.isGameCorner) GameCornerArtwork(Modifier.fillMaxSize())
        else if (retro || !constrained) BackdropImage(console.id, Modifier.fillMaxSize(), widthPx = if (constrained) 384 else 640)
        if (constrained) {
            val tint = if (retro) Color.Black.copy(alpha = 0.4f)
                else if (selected) tonalBg else cs.surfaceContainerHigh
            Box(Modifier.fillMaxSize().drawBehind {
                val color = if (!retro && tvDistance?.invoke() == 0) tonalBg else tint
                drawRect(if (console.isGameCorner) color.copy(alpha = 0.35f) else color)
            })
        } else if (retro) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.25f),
                        1f to Color.Black.copy(alpha = 0.88f)
                    )
                )
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(
                            tonalBg.copy(alpha = if (selected) 0.55f else 0.28f),
                            cs.surfaceContainerHigh.copy(alpha = 0.92f)
                        )
                    )
                )
            )
        }
        if (!compact && (count > 0 || console.isGameCorner)) Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(inset)
                .background(if (retro) Color.Black.copy(alpha = 0.56f) else tonalBg, remember { RoundedCornerShape(10.dp) })
                .padding(horizontal = 6.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            if (console.isGameCorner) Text(
                GameId.entries.size.toString(),
                fontFamily = TechFont,
                color = if (retro) style.accent else tonalFg
            )
            else ConsoleIcon(console.id, if (retro) style.accent else tonalFg, Modifier.size(22.dp))
        }
        if (console.isGameCorner) {
            Text(
                stringResource(R.string.arcade_title),
                fontFamily = if (retro) PixelFont else Display,
                fontWeight = FontWeight.Normal,
                fontSize = 11.sp,
                color = if (retro) Color.White else retroOnSurface(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = caption, bottom = caption, end = caption)
            )
        } else ConsoleWordmark(
            console.console,
            size = if (compact) 13.sp else 22.sp,
            showStrip = false,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = caption, bottom = caption, end = caption)
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(inset)
                .background(
                    if (count > 0) tonalBg
                    else if (retro) Color.Black.copy(alpha = 0.6f)
                    else cs.surfaceContainerLowest.copy(alpha = 0.85f),
                    CircleShape
                )
                .padding(horizontal = inset, vertical = 2.dp)
        ) {
                Text(
                    count.toString(),
                    fontFamily = TechFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = if (count > 0) tonalFg else retroOnSurface(0.7f)
                )
            }
        }
    }
}

@Composable
private fun ScanBanner(
    vm: AppViewModel,
    onCancel: () -> Unit,
    accent: Color,
    onPlay: () -> Unit,
    onSettings: (() -> Unit)?,
    playFocus: FocusRequester,
    onUp: () -> Unit = {},
    onDown: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val progress = vm.importProgress.collectAsStateWithLifecycle().value
    val processed = progress?.overallFraction?.let { "${(it * 100).toInt()}%" }
        ?: stringResource(R.string.import_processed, progress?.current ?: 0)
    val counting = progress == null || progress.scanning
    val cancel: @Composable () -> Unit = {
        RetroChip(
            stringResource(R.string.cancel), selected = false, accent = accent, onClick = onCancel,
            modifier = Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) when (event.key) {
                    Key.DirectionUp -> { onUp(); true }
                    Key.DirectionDown -> { onDown(); true }
                    else -> false
                } else false
            }
        )
    }
    if (compact) {
        RetroPanel(modifier.widthIn(max = 560.dp).fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = accent)
                Column(Modifier.weight(1f)) {
                    Text(
                        importStageLabel(progress),
                        style = MaterialTheme.typography.labelSmall,
                        color = retroOnSurface(), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(processed,
                        style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
                }
                RetroChip(
                    stringResource(R.string.wait_play), selected = false, accent = accent, onClick = onPlay,
                    modifier = Modifier.focusRequester(playFocus).onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) when (event.key) {
                            Key.DirectionUp -> { onUp(); true }
                            Key.DirectionDown -> { onDown(); true }
                            else -> false
                        } else false
                    }
                )
                cancel()
            }
        }
        return
    }
    RetroPanel(modifier.widthIn(max = 560.dp).fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = accent)
                Text(
                    importStageLabel(progress),
                    style = MaterialTheme.typography.labelLarge,
                    color = retroOnSurface(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp).weight(1f)
                )
                Text(
                    processed,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    maxLines = 1
                )
            }
            val fraction = progress?.fraction
            val barModifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp).clip(CircleShape)
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = barModifier,
                    color = accent,
                    trackColor = retroOnSurface(0.12f)
                )
            } else {
                LinearProgressIndicator(modifier = barModifier, color = accent, trackColor = retroOnSurface(0.12f))
            }
            val detailLine = when {
                progress?.note != null -> stringResource(R.string.import_opening, progress.note)
                counting || progress?.total == 0 -> stringResource(R.string.import_prepare_detail)
                else -> stringResource(R.string.import_progress, progress?.current ?: 0, progress?.total ?: 0) +
                    (progress?.fileName?.takeIf { it.isNotBlank() }?.let { "  ·  $it" }.orEmpty())
            }
            Text(
                detailLine,
                style = MaterialTheme.typography.labelSmall,
                color = if (progress?.note != null) accent else retroOnSurface(0.6f),
                maxLines = 1,
                minLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
            Text(
                stringResource(R.string.import_library_locked),
                style = MaterialTheme.typography.labelSmall,
                color = retroOnSurface(0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            Spacer(Modifier.height(9.dp))
            val shape = RoundedCornerShape(50)
            var playFocused by remember { mutableStateOf(false) }
            val fill = if (playFocused) accent else accent.copy(alpha = 0.16f)
            val ink = if (playFocused) onAccent(accent) else accent
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier
                        .focusRequester(playFocus)
                        .onFocusChanged { playFocused = it.isFocused }
                        .focusLift(playFocused, accent, shape, lift = 1.08f, spread = 9.dp)
                        .border(
                            if (playFocused) 2.dp else 1.dp,
                            if (playFocused) retroOnSurface() else accent.copy(alpha = 0.7f),
                            shape
                        )
                        .clip(shape)
                        .background(fill)
                        .clickable(onClick = onPlay)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) when (event.key) {
                                Key.DirectionUp -> { onUp(); true }
                                Key.DirectionDown -> { onDown(); true }
                                else -> false
                            } else false
                        }
                        .padding(start = 14.dp, end = if (playFocused) 6.dp else 14.dp)
                        .height(34.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.wait_play),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = ink
                    )
                    if (playFocused) {
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier.size(22.dp).clip(CircleShape).background(HintGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("A", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                color = Color.White)
                        }
                    }
                }
                cancel()
                if (onSettings != null) RetroChip(stringResource(R.string.settings), selected = false, accent = accent, onClick = onSettings)
            }
        }
    }
}
