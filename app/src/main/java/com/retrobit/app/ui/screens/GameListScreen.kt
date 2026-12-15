package com.retrobit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import java.text.Collator
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.snapUrlFor
import com.retrobit.app.ui.screens.openPhonepad
import com.retrobit.app.ui.components.ConsoleIcon
import com.retrobit.app.ui.components.ConsoleWordmark
import com.retrobit.app.ui.components.GameListRow
import com.retrobit.app.ui.components.AdaptiveGameTitle
import com.retrobit.app.ui.components.GamepadHint
import com.retrobit.app.ui.components.GamepadHintBar
import com.retrobit.app.ui.components.HintBlue
import com.retrobit.app.ui.components.HintGreen
import com.retrobit.app.ui.components.HintRed
import com.retrobit.app.ui.components.HintYellow
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.MetaCell
import com.retrobit.app.ui.components.PerformanceNote
import com.retrobit.app.ui.components.PixelBlink
import com.retrobit.app.ui.components.PreviewWithCover
import com.retrobit.app.ui.components.TurkishFlag
import com.retrobit.app.ui.components.genreLabel
import com.retrobit.app.ui.components.RetroBackdrop
import com.retrobit.app.ui.components.RetroChip
import com.retrobit.app.ui.components.RetroClock
import com.retrobit.app.ui.components.RetroGameCard
import com.retrobit.app.ui.components.RetroNavButton
import com.retrobit.app.ui.components.RetroPanel
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.LocalConstrained
import com.retrobit.app.ui.components.LocalReducedMotion
import com.retrobit.app.ui.components.GameMetadataCells
import com.retrobit.app.ui.components.playTimeLabel
import com.retrobit.app.ui.components.rememberEntryDelay
import com.retrobit.app.ui.components.retroOnSurface
import com.retrobit.app.ui.components.retroShortcuts
import com.retrobit.app.ui.components.rememberLocalSnap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameListScreen(
    vm: AppViewModel,
    isTr: Boolean,
    consoleId: String,
    onBack: () -> Unit,
    onDetails: (LibraryGame) -> Unit,
    onFavorites: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val covers by vm.coverUrls.collectAsStateWithLifecycle()
    val metadataMap by vm.gameMetadata.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)
    val safe = LocalSafeArea.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = com.retrobit.app.ui.components.LocalIsTv.current
    val console = ConsoleCatalog.get(consoleId)
    val style = consoleStyle(console)
    val constrained = LocalConstrained.current
    val connectedPhones = PhonePadLan.peerSeats.count { it.value }

    val appLocale = LocalConfiguration.current.locales[0]
    val collator = remember(appLocale) {
        Collator.getInstance(appLocale).apply { strength = Collator.PRIMARY }
    }

    val consoleGames = remember(library, consoleId) {
        library.filter { it.consoleId == consoleId }
    }
    LaunchedEffect(consoleId, consoleGames) {
        vm.preloadConsoleMetadata(consoleGames)
    }
    var multiplayerHighlight by rememberSaveable(consoleId) { mutableStateOf(false) }
    var webCoverSearchGame by remember { mutableStateOf<LibraryGame?>(null) }

    // Never call synchronous metadata lookups during composition on 1,000+ game lists; read only
    // from the asynchronously preloaded metadataMap.
    var multiplayerCount by remember(consoleId) { mutableIntStateOf(0) }
    LaunchedEffect(consoleGames, metadataMap) {
        val metadata = metadataMap
        multiplayerCount = withContext(Dispatchers.Default) {
            consoleGames.count { metadata[it.id]?.isMultiplayer == true }
        }
    }

    // Sort large console lists (1,000+ games) off the main thread using precomputed CollationKeys
    // so opening huge ROM collections never stalls UI composition.
    var games by remember(consoleId) { mutableStateOf<List<LibraryGame>>(emptyList()) }
    var gameIndex by remember(consoleId) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var sortedReady by remember(consoleId) { mutableStateOf(false) }
    var selectedId by rememberSaveable(consoleId) { mutableStateOf<String?>(null) }
    LaunchedEffect(consoleGames, settings.librarySort, collator) {
        val (sorted, positions) = withContext(Dispatchers.Default) {
            val keys = consoleGames.associate { it.id to collator.getCollationKey(it.title) }
            val byTitle = Comparator<LibraryGame> { a, b ->
                val ka = keys[a.id]
                val kb = keys[b.id]
                if (ka != null && kb != null) ka.compareTo(kb) else a.title.compareTo(b.title, ignoreCase = true)
            }
            val ordered = when (settings.librarySort) {
                SettingsData.SORT_RECENT -> consoleGames.sortedWith(
                    compareByDescending<LibraryGame> { it.lastPlayedAt }.then(byTitle)
                )
                SettingsData.SORT_PLAYTIME -> consoleGames.sortedWith(
                    compareByDescending<LibraryGame> { it.playSeconds }.then(byTitle)
                )
                else -> consoleGames.sortedWith(byTitle)
            }
            ordered to ordered.indices.associateBy { ordered[it].id }
        }
        games = sorted
        gameIndex = positions
        if (selectedId !in positions) {
            selectedId = sorted.firstOrNull()?.id
        }
        sortedReady = true
    }
    val selectedIndex = gameIndex[selectedId] ?: 0
    val selectedGame = games.getOrNull(selectedIndex)
    val selectedMissingCover = selectedGame?.let { vm.isMissingCover(it, settings, covers) } == true
    val shelf = settings.effectiveLibraryShelf
    // Rapid D-pad runs would reload the snapshot and cover for every row; the preview only needs
    // the row the focus settles on. Actions still use the immediate selection.
    var previewId by remember(consoleId) { mutableStateOf(selectedId) }
    LaunchedEffect(selectedId) {
        if (previewId == selectedId) return@LaunchedEffect
        delay(if (constrained) 150 else 90)
        previewId = selectedId
    }
    val previewGame = gameIndex[previewId]?.let(games::get) ?: selectedGame
    val selectedCover = previewGame?.let { covers["lib:${it.id}"] ?: it.coverUrl }
    val localSnap = rememberLocalSnap(previewGame?.id.orEmpty(), previewGame?.lastPlayedAt)
    // A save-state capture shows where the player left off, so it outranks the stock screenshot.
    val snap: Any? = localSnap.takeIf { previewGame != null } ?: snapUrlFor(selectedCover)

    val requesters = remember { androidx.compose.runtime.mutableStateMapOf<String, FocusRequester>() }
    var entryFocusRequested by remember(consoleId, shelf) { mutableStateOf(false) }
    var gamesFocused by remember { mutableStateOf(false) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val backFocus = remember { FocusRequester() }
    val navFocus = remember { FocusRequester() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = selectedIndex)
    var pendingFocusId by remember(consoleId) { mutableStateOf<String?>(null) }
    var lastSort by remember { mutableStateOf(settings.librarySort) }
    val openedAt = remember { android.os.SystemClock.uptimeMillis() }

    // A new sort reorders every card, so both scroll positions are meaningless afterwards.
    LaunchedEffect(settings.librarySort) {
        if (lastSort != settings.librarySort) {
            lastSort = settings.librarySort
            selectedId = null
            listState.scrollToItem(0)
            gridState.scrollToItem(0)
        }
    }

    fun focusGame(i: Int) {
        val target = games.getOrNull(i) ?: return
        selectedId = target.id
        pendingFocusId = target.id
    }

    // A newer target or changed library cancels the previous attachment wait.
    LaunchedEffect(pendingFocusId, games, shelf) {
        val targetId = pendingFocusId ?: return@LaunchedEffect
        val i = gameIndex[targetId] ?: -1
        if (i < 0) {
            pendingFocusId = null
            return@LaunchedEffect
        }
        if (requesters[targetId] == null) {
            if (shelf) gridState.scrollToItem(i) else listState.scrollToItem(i)
        }
        snapshotFlow { requesters[targetId] }.first { it != null }
        withFrameNanos { }
        if (pendingFocusId != targetId) return@LaunchedEffect
        runCatching { requesters[targetId]?.requestFocus() }
        pendingFocusId = null
    }

    // Shoulder buttons skip to the next initial in A-Z sort, or page by 8 items in Recent/Playtime.
    fun jumpLetter(forward: Boolean) {
        if (games.isEmpty()) return
        if (settings.librarySort != SettingsData.SORT_TITLE) {
            val step = if (forward) 8 else -8
            focusGame((selectedIndex + step).coerceIn(0, games.lastIndex))
            return
        }
        fun key(g: LibraryGame) = g.title.firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'
        val current = key(games[selectedIndex])
        val target = if (forward) {
            (selectedIndex + 1 until games.size).firstOrNull { key(games[it]) != current } ?: (games.size - 1)
        } else {
            val startOfGroup = (selectedIndex downTo 0).lastOrNull { key(games[it]) == current } ?: 0
            if (startOfGroup < selectedIndex) startOfGroup
            else {
                val prevKey = games.getOrNull(startOfGroup - 1)?.let(::key)
                if (prevKey == null) 0 else (startOfGroup - 1 downTo 0).last { key(games[it]) == prevKey }
            }
        }
        focusGame(target)
    }

    fun randomGame() {
        games.randomOrNull()?.let { vm.playLibrary(it) }
    }

    LaunchedEffect(consoleId, sortedReady, games.isEmpty(), shelf, lifecycleState, windowFocused) {
        if (!sortedReady || entryFocusRequested || lifecycleState != Lifecycle.State.RESUMED || !windowFocused) return@LaunchedEffect
        if (games.isNotEmpty()) {
            focusGame(selectedIndex)
        } else {
            withFrameNanos { }
            runCatching { backFocus.requestFocus() }
        }
    }

    // A game removed from its detail sheet must not leave the selection on a disposed card.
    LaunchedEffect(games) {
        if (games.isNotEmpty() && selectedId !in gameIndex) {
            selectedId = games.first().id
            focusGame(0)
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .retroShortcuts(
                onX = { selectedGame?.let { vm.toggleLibraryFavorite(it) } },
                onY = ::randomGame,
                onStart = onSettings,
                onSelect = {
                    val target = selectedGame
                    if (target != null && vm.isMissingCover(target, settings, covers)) {
                        webCoverSearchGame = target
                    } else {
                        onSearch()
                    }
                },
                onL1 = { jumpLetter(false) },
                onR1 = { jumpLetter(true) }
            )
    ) {
        val narrow = maxWidth < 600.dp
        RetroBackdrop(consoleId, scanlines = settings.uiScanlines, dim = 0.18f)

        Column(Modifier.fillMaxSize().padding(safe)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RetroNavButton(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    null,
                    style.accent,
                    onBack,
                    modifier = Modifier.focusRequester(backFocus).onFocusChanged {
                        if (it.isFocused && games.isEmpty()) entryFocusRequested = true
                    },
                    contentDescription = stringResource(R.string.hint_back)
                )
                ConsoleIcon(consoleId, style.accent, Modifier.size(if (narrow) 22.dp else 28.dp))
                ConsoleWordmark(
                    console,
                    size = if (narrow) 20.sp else 26.sp,
                    showStrip = false,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = style.wordmark }
                )
                Text(
                    pluralStringResource(R.plurals.games_plural, games.size, games.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = style.accent,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = 6.dp)
                )
                RetroNavButton(
                    Icons.Rounded.Favorite,
                    null,
                    style.accent,
                    onFavorites,
                    modifier = Modifier.focusRequester(navFocus),
                    contentDescription = stringResource(R.string.favorites)
                )
                RetroNavButton(
                    Icons.Rounded.SportsEsports,
                    if (narrow) null else stringResource(R.string.pad_title),
                    style.accent,
                    { context.openPhonepad(settings.layoutMode) },
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_phone_pad),
                    badge = connectedPhones.takeIf { it > 0 }?.toString(),
                    contentDescription = stringResource(R.string.pad_title)
                )
                RetroNavButton(
                    Icons.Rounded.Search,
                    null,
                    style.accent,
                    onSearch,
                    contentDescription = stringResource(R.string.search)
                )
                RetroNavButton(
                    Icons.Rounded.Settings,
                    null,
                    style.accent,
                    onSettings,
                    contentDescription = stringResource(R.string.settings)
                )
                if (!narrow) RetroClock(Modifier.padding(start = 4.dp))
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val sortFocus = remember { FocusRequester() }
            val coverColMin = when (settings.effectiveCoverSize) {
                SettingsData.COVER_SMALL -> 108.dp
                SettingsData.COVER_LARGE -> 160.dp
                else -> 132.dp
            }
            val sortBarContent: @Composable () -> Unit = {
                if (consoleGames.isNotEmpty()) {
                    FlowRow(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .onPreviewKeyEvent { event ->
                                if (event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown) {
                                    runCatching { navFocus.requestFocus() }
                                    true
                                } else false
                            },
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val recentSelected = settings.librarySort == SettingsData.SORT_RECENT
                        RetroChip(
                            stringResource(R.string.library_sort_recent),
                            recentSelected,
                            style.accent,
                            onClick = { vm.setLibrarySort(SettingsData.SORT_RECENT) },
                            modifier = Modifier
                                .semantics { selected = recentSelected }
                                .then(if (recentSelected) Modifier.focusRequester(sortFocus) else Modifier)
                        )
                        val titleSelected = settings.librarySort == SettingsData.SORT_TITLE
                        RetroChip(
                            stringResource(R.string.library_sort_title),
                            titleSelected,
                            style.accent,
                            onClick = { vm.setLibrarySort(SettingsData.SORT_TITLE) },
                            modifier = Modifier
                                .semantics { selected = titleSelected }
                                .then(if (titleSelected) Modifier.focusRequester(sortFocus) else Modifier)
                        )
                        val playtimeSelected = settings.librarySort == SettingsData.SORT_PLAYTIME
                        RetroChip(
                            stringResource(R.string.library_sort_playtime),
                            playtimeSelected,
                            style.accent,
                            onClick = { vm.setLibrarySort(SettingsData.SORT_PLAYTIME) },
                            modifier = Modifier
                                .semantics { selected = playtimeSelected }
                                .then(if (playtimeSelected) Modifier.focusRequester(sortFocus) else Modifier)
                        )
                        val multiLabel = stringResource(R.string.game_filter_multiplayer)
                        RetroChip(
                            if (multiplayerCount > 0) "$multiLabel · $multiplayerCount" else multiLabel,
                            multiplayerHighlight,
                            style.accent,
                            onClick = { multiplayerHighlight = !multiplayerHighlight },
                            modifier = Modifier.semantics { selected = multiplayerHighlight }
                        )
                    }
                }
            }
            if (narrow) {
                // Portrait: the screenshot/cover/description block and the sort chips are pinned
                // above the list, so only the games scroll and the selected game's details stay
                // readable. Short screens fall back to the compact hero; otherwise the fixed block
                // would leave the list no usable viewport.
                val compactHero = maxHeight < 720.dp
                when {
                    games.isEmpty() -> Column(Modifier.fillMaxSize()) {
                        RetroPanel(Modifier.fillMaxWidth(), style.cardShape) {
                            Column(Modifier.padding(22.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        stringResource(R.string.system_empty_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = retroOnSurface()
                                    )
                                    PixelBlink(style.accent, Modifier.padding(start = 8.dp))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    stringResource(R.string.system_empty_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = retroOnSurface(0.7f)
                                )
                            }
                        }
                    }
                    else -> Column(Modifier.fillMaxSize()) {
                        if (previewGame != null) {
                            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                                GamePreviewBody(
                                    vm = vm,
                                    game = previewGame,
                                    snap = snap,
                                    covers = covers,
                                    settings = settings,
                                    compact = compactHero,
                                    scrollable = false,
                                    onSearchWebCover = { webCoverSearchGame = previewGame }
                                )
                            }
                        }
                        sortBarContent()
                        if (shelf) LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(coverColMin),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                                .onFocusChanged { gamesFocused = it.hasFocus }
                        ) {
                            itemsIndexed(games, key = { _, g -> g.id }, contentType = { _, _ -> "cover" }) { i, game ->
                                val requester = remember(game.id) { FocusRequester() }
                                DisposableEffect(game.id) {
                                    requesters[game.id] = requester
                                    onDispose { requesters.remove(game.id) }
                                }
                                LaunchedEffect(game.id) { vm.ensureCover(game) }
                                val isMulti = metadataMap[game.id]?.isMultiplayer == true
                                RetroGameCard(
                                    game = game,
                                    coverUrl = vm.coverLink(game, settings, covers),
                                    favorite = game.isFavorite(favorites),
                                    showConsole = false,
                                    onPlay = { vm.playLibrary(game) },
                                    onDetails = { onDetails(game) },
                                    onFocused = {
                                        selectedId = game.id
                                        entryFocusRequested = true
                                    },
                                    modifier = Modifier.semantics(mergeDescendants = true) {
                                        contentDescription = game.title
                                    },
                                    focusRequester = requester,
                                    entryDelayMs = rememberEntryDelay(openedAt, i) { gridState.firstVisibleItemIndex },
                                    framed = settings.supporterUnlocked,
                                    onTap = { if (game.id == selectedGame?.id) vm.playLibrary(game) else focusGame(i) },
                                    highlighted = multiplayerHighlight && isMulti,
                                    dimmed = multiplayerHighlight && !isMulti
                                )
                            }
                        } else LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                                .onFocusChanged { gamesFocused = it.hasFocus }
                        ) {
                            itemsIndexed(games, key = { _, g -> g.id }, contentType = { _, _ -> "row" }) { i, game ->
                                val requester = remember(game.id) { FocusRequester() }
                                DisposableEffect(game.id) {
                                    requesters[game.id] = requester
                                    onDispose { requesters.remove(game.id) }
                                }
                                val isMulti = metadataMap[game.id]?.isMultiplayer == true
                                GameListRow(
                                    game = game,
                                    index = i,
                                    style = style,
                                    favorite = game.isFavorite(favorites),
                                    selected = game.id == selectedGame?.id,
                                    focusRequester = requester,
                                    onFocused = {
                                        selectedId = game.id
                                        entryFocusRequested = true
                                    },
                                    onPlay = { vm.playLibrary(game) },
                                    onDetails = { onDetails(game) },
                                    onSelectTap = { focusGame(i) },
                                    entryDelayMs = rememberEntryDelay(openedAt, i) { listState.firstVisibleItemIndex },
                                    multiplayer = isMulti,
                                    dimmed = multiplayerHighlight && !isMulti
                                )
                            }
                        }
                    }
                }
            } else {
            // Phone landscape leaves too little height for the metadata grid; the screenshot wins.
            val compact = maxHeight < 360.dp
            val paneHeight = maxHeight
            val paneWidth = maxWidth
            val previewWidth = paneWidth * (if (compact) 0.5f else 0.47f)
            FlowRow(Modifier.fillMaxSize()) {
                Column(Modifier.width(previewWidth).height(paneHeight).padding(end = 18.dp)) {
                    if (previewGame != null) {
                        GamePreview(
                            vm = vm,
                            game = previewGame,
                            snap = snap,
                            covers = covers,
                            settings = settings,
                            compact = compact,
                            onSearchWebCover = { webCoverSearchGame = previewGame }
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Column(Modifier.width(paneWidth - previewWidth).height(paneHeight)) {
                    sortBarContent()
                    Box(Modifier.weight(1f).fillMaxWidth()
                        .onFocusChanged { gamesFocused = it.hasFocus }
                        .onPreviewKeyEvent { event ->
                            if (!gamesFocused || games.isEmpty()) return@onPreviewKeyEvent false
                            if (event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown) {
                                // The lazy grid swallows UP on its top row, so hand focus to the
                                // active sort chip once the first row is reached.
                                val atTop = if (shelf) {
                                    val info = gridState.layoutInfo
                                    val first = info.visibleItemsInfo.firstOrNull()
                                    val perRow = if (first == null) 1 else {
                                        info.visibleItemsInfo.count { it.offset.y == first.offset.y }
                                    }
                                    gridState.firstVisibleItemIndex == 0 && selectedIndex < perRow
                                } else {
                                    listState.firstVisibleItemIndex == 0 && selectedIndex == 0
                                }
                                if (atTop) {
                                    runCatching { sortFocus.requestFocus() }
                                    return@onPreviewKeyEvent true
                                }
                            }
                            if (!shelf && event.key in listOf(Key.DirectionLeft, Key.DirectionRight)) {
                                if (event.type == KeyEventType.KeyDown) {
                                    val page = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                                    val direction = if (event.key == Key.DirectionRight) 1 else -1
                                    focusGame((selectedIndex + direction * page).coerceIn(0, games.lastIndex))
                                }
                                true
                            } else false
                        }) {
                        when {
                            games.isEmpty() -> RetroPanel(Modifier.align(Alignment.Center), style.cardShape) {
                                Column(Modifier.padding(22.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            stringResource(R.string.system_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = retroOnSurface()
                                        )
                                        PixelBlink(style.accent, Modifier.padding(start = 8.dp))
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        stringResource(R.string.system_empty_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = retroOnSurface(0.7f)
                                    )
                                }
                            }
                            shelf -> LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(coverColMin),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(games, key = { _, g -> g.id }, contentType = { _, _ -> "cover" }) { i, game ->
                                    val requester = remember(game.id) { FocusRequester() }
                                    DisposableEffect(game.id) {
                                        requesters[game.id] = requester
                                        onDispose { requesters.remove(game.id) }
                                    }
                                    LaunchedEffect(game.id) { vm.ensureCover(game) }
                                    val isMulti = metadataMap[game.id]?.isMultiplayer == true
                                    RetroGameCard(
                                        game = game,
                                        coverUrl = vm.coverLink(game, settings, covers),
                                        favorite = game.isFavorite(favorites),
                                        showConsole = false,
                                        onPlay = { vm.playLibrary(game) },
                                        onDetails = { onDetails(game) },
                                        onFocused = {
                                            selectedId = game.id
                                            entryFocusRequested = true
                                        },
                                        modifier = Modifier.semantics(mergeDescendants = true) {
                                            contentDescription = game.title
                                        },
                                        focusRequester = requester,
                                        entryDelayMs = rememberEntryDelay(openedAt, i) { gridState.firstVisibleItemIndex },
                                        framed = settings.supporterUnlocked,
                                        // First touch previews the screenshot; touching the selected card plays it.
                                        onTap = { if (game.id == selectedGame?.id) vm.playLibrary(game) else focusGame(i) },
                                        highlighted = multiplayerHighlight && isMulti,
                                        dimmed = multiplayerHighlight && !isMulti
                                    )
                                }
                            }
                            else -> LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(games, key = { _, g -> g.id }, contentType = { _, _ -> "row" }) { i, game ->
                                    val requester = remember(game.id) { FocusRequester() }
                                    DisposableEffect(game.id) {
                                        requesters[game.id] = requester
                                        onDispose { requesters.remove(game.id) }
                                    }
                                    val isMulti = metadataMap[game.id]?.isMultiplayer == true
                                    GameListRow(
                                        game = game,
                                        index = i,
                                        style = style,
                                        favorite = game.isFavorite(favorites),
                                        selected = game.id == selectedGame?.id,
                                        focusRequester = requester,
                                        onFocused = {
                                            selectedId = game.id
                                            entryFocusRequested = true
                                        },
                                        onPlay = { vm.playLibrary(game) },
                                        onDetails = { onDetails(game) },
                                        onSelectTap = { focusGame(i) },
                                        entryDelayMs = rememberEntryDelay(openedAt, i) { listState.firstVisibleItemIndex },
                                        multiplayer = isMulti,
                                        dimmed = multiplayerHighlight && !isMulti
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
            }

            GamepadHintBar(
                hints = if (games.isEmpty()) listOf(
                    GamepadHint("B", stringResource(R.string.hint_back), HintRed, onBack),
                    GamepadHint("START", stringResource(R.string.hint_menu), retroOnSurface(), onSettings)
                ) else buildList {
                    add(GamepadHint("A", stringResource(R.string.play), HintGreen) { selectedGame?.let { vm.playLibrary(it) } })
                    add(GamepadHint("B", stringResource(R.string.hint_back), HintRed, onBack))
                    add(GamepadHint("X", stringResource(R.string.hint_favorite), HintBlue) {
                        selectedGame?.let { vm.toggleLibraryFavorite(it) }
                    })
                    add(GamepadHint("Y", stringResource(R.string.hint_random), HintYellow, ::randomGame))
                    if (selectedMissingCover && selectedGame != null) {
                        add(GamepadHint("SELECT", stringResource(R.string.game_cover_search_short), style.accent) {
                            webCoverSearchGame = selectedGame
                        })
                    }
                    add(GamepadHint("L/R", stringResource(R.string.hint_jump), retroOnSurface()) { jumpLetter(true) })
                    add(GamepadHint("START", stringResource(R.string.hint_menu), retroOnSurface(), onSettings))
                },
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                trailing = {
                    if (games.isNotEmpty()) Text(
                        stringResource(R.string.hint_hold_details),
                        style = MaterialTheme.typography.labelSmall,
                        color = retroOnSurface(0.55f)
                    )
                }
            )
        }
    }

    webCoverSearchGame?.let { target ->
        CoverWebSearchDialog(
            vm = vm,
            game = target,
            onDismiss = { webCoverSearchGame = null }
        )
    }
}


@Composable
private fun androidx.compose.foundation.layout.ColumnScope.GamePreview(
    vm: AppViewModel,
    game: LibraryGame,
    snap: Any?,
    covers: Map<String, String?>,
    settings: SettingsData,
    compact: Boolean,
    onSearchWebCover: () -> Unit
) {
    GamePreviewBody(
        vm = vm,
        game = game,
        snap = snap,
        covers = covers,
        settings = settings,
        compact = compact,
        scrollable = true,
        onSearchWebCover = onSearchWebCover
    )
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.GamePreviewBody(
    vm: AppViewModel,
    game: LibraryGame,
    snap: Any?,
    covers: Map<String, String?>,
    settings: SettingsData,
    compact: Boolean,
    scrollable: Boolean,
    onSearchWebCover: () -> Unit
) {
    val console = ConsoleCatalog.get(game.consoleId)
    val style = consoleStyle(console)
    LaunchedEffect(game.id) { vm.ensureCover(game) }
    val cover = vm.coverLink(game, settings, covers)
    val missingCover = vm.isMissingCover(game, settings, covers)
    val metadataState by vm.gameMetadata.collectAsStateWithLifecycle()
    val metadata = metadataState[game.id]
    LaunchedEffect(game.id, game.title, game.consoleId) { vm.ensureMetadata(game) }
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    PreviewWithCover(
        snapUrl = snap,
        console = console,
        scanlines = settings.uiScanlines && !LocalConstrained.current,
        coverUrl = cover,
        title = game.title,
        gameId = game.id,
        framed = settings.supporterUnlocked,
        coverHeight = if (compact) 94.dp else 132.dp,
        maxBlockHeight = if (compact) 192.dp else 284.dp,
        coverAtStart = true,
        overlayCoverBottomLeft = true,
        shareCover = !LocalReducedMotion.current,
        modifier = Modifier.fillMaxWidth()
    )
    val infoMod = if (scrollable) {
        Modifier
            .weight(1f, fill = false)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = if (compact) 6.dp else 10.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
    }
    Column(infoMod) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AdaptiveGameTitle(
                game.title,
                style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(fontWeight = FontWeight.Bold),
                color = retroOnSurface(),
                modifier = Modifier.weight(1f)
            )
            if (game.isTurkishRelease) TurkishFlag(14.dp, Modifier.padding(start = 8.dp))
        }
        val devLine = metadata?.developer?.takeIf { it.isNotBlank() }
        if (devLine != null || compact) {
            val subtitle = if (compact) {
                listOfNotNull(
                    devLine,
                    genreLabel(metadata?.genre).takeIf { it.isNotBlank() },
                    metadata?.year?.toString()
                ).joinToString(" · ")
            } else {
                devLine.orEmpty()
            }
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = style.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (missingCover) {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(style.accent.copy(alpha = 0.16f))
                    .clickable(onClick = onSearchWebCover)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(14.dp), tint = style.accent)
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.game_cover_search_action),
                    style = MaterialTheme.typography.labelSmall,
                    color = style.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        PerformanceNote(game.consoleId, Modifier.padding(top = 6.dp))
        if (!compact) {
            Spacer(Modifier.height(8.dp))
            GameMetadataCells(metadata, style.accent)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetaCell(stringResource(R.string.play_count), game.playCount.toString(), style.accent, Modifier.weight(1f))
                MetaCell(stringResource(R.string.stats_playtime), playTimeLabel(game.playSeconds), style.accent, Modifier.weight(1f))
                MetaCell(
                    stringResource(R.string.last_played),
                    if (game.lastPlayedAt > 0) dateFormat.format(Date(game.lastPlayedAt)) else stringResource(R.string.never),
                    style.accent,
                    Modifier.weight(1f)
                )
            }
        } else {
            Spacer(Modifier.height(4.dp))
            val infoLine = listOfNotNull(
                metadata?.year?.toString(),
                genreLabel(metadata?.genre).takeIf { it.isNotBlank() },
                if (game.playCount > 0) "${game.playCount}x" else null
            ).joinToString(" · ")
            if (infoLine.isNotBlank()) {
                Text(
                    infoLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = retroOnSurface(0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
