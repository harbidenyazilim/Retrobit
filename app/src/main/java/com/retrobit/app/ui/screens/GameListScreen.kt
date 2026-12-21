package com.retrobit.app.ui.screens

import android.view.InputDevice
import android.view.KeyEvent as AndroidKeyEvent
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import com.retrobit.app.data.GameMetadata
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.snapUrlFor
import com.retrobit.app.ui.components.ConsoleIcon
import com.retrobit.app.ui.components.ConsoleStyle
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
import com.retrobit.app.ui.components.RetroBackdrop
import com.retrobit.app.ui.components.RetroChip
import com.retrobit.app.ui.components.RetroClock
import com.retrobit.app.ui.components.RetroGameCard
import com.retrobit.app.ui.components.RetroNavButton
import com.retrobit.app.ui.components.RetroPanel
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.LocalUiEffects
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.LocalConstrained
import com.retrobit.app.ui.components.LocalReducedMotion
import com.retrobit.app.ui.components.GameMetadataCells
import com.retrobit.app.ui.components.playTimeLabel
import com.retrobit.app.ui.components.regionBadge
import com.retrobit.app.ui.components.romLanguages
import com.retrobit.app.ui.components.filterRegions
import com.retrobit.app.ui.components.GamepadInput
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
    preselectedGameId: String? = null,
    onBack: () -> Unit,
    onDetails: (LibraryGame) -> Unit,
    onFavorites: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val coverState = vm.coverUrls.collectAsStateWithLifecycle()
    val covers by coverState
    val metadataState = vm.gameMetadata.collectAsStateWithLifecycle()
    val metadataMap by metadataState
    val settings = LocalUiEffects.current
    val padUse = LocalPadUse.current
    var searchOpen by rememberSaveable(consoleId) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(consoleId) { mutableStateOf("") }
    var regionFilter by rememberSaveable(consoleId) { mutableStateOf<String?>(null) }
    var regionPickerOpen by rememberSaveable(consoleId) { mutableStateOf(false) }
    var restoreRegionFocus by remember { mutableStateOf(false) }
    val regionFocus = remember(consoleId) { FocusRequester() }
    val searchFocus = remember(consoleId) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val safe = LocalSafeArea.current
    val console = ConsoleCatalog.get(consoleId)
    val style = consoleStyle(console)

    val appLocale = LocalConfiguration.current.locales[0]
    val collator = remember(appLocale) {
        Collator.getInstance(appLocale).apply { strength = Collator.PRIMARY }
    }

    val consoleGames = remember(library, consoleId) {
        library.filter { it.consoleId == consoleId }
    }
    var regionsByGame by remember(consoleId) { mutableStateOf<Map<String, List<String>>?>(null) }
    LaunchedEffect(consoleGames) {
        regionsByGame = withContext(Dispatchers.Default) {
            consoleGames.associate { it.id to it.filterRegions(vm.catalogRegionFor(it)) }
        }
    }
    val regions = remember(regionsByGame) {
        regionsByGame?.values?.asSequence()?.flatten()?.distinct()?.sorted()?.toList().orEmpty()
    }
    val activeRegion = regionFilter?.takeIf { it in regions }
    LaunchedEffect(consoleId, consoleGames) {
        vm.preloadConsoleMetadata(consoleGames)
    }
    var webCoverSearchGame by remember { mutableStateOf<LibraryGame?>(null) }
    var restoreCoverFocusId by remember { mutableStateOf<String?>(null) }

    // Sort large console lists (1,000+ games) off the main thread using precomputed CollationKeys
    // so opening huge ROM collections never stalls UI composition.
    var games by remember(consoleId) { mutableStateOf<List<LibraryGame>>(emptyList()) }
    var gameIndex by remember(consoleId) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var sortedReady by remember(consoleId) { mutableStateOf(false) }
    var appliedSearchQuery by remember(consoleId) { mutableStateOf<String?>(null) }
    var appliedRegion by remember(consoleId) { mutableStateOf<String?>(null) }
    var randomReturnId by rememberSaveable(consoleId) { mutableStateOf<String?>(null) }
    val returningToRandom = randomReturnId != null
    var launchingRandom by remember(consoleId) { mutableStateOf(false) }
    val selection = rememberSaveable(consoleId) { mutableStateOf<String?>(null) }
    var selectedId by selection
    val liveFeaturedTitles by vm.liveFeaturedTitles.collectAsStateWithLifecycle()
    LaunchedEffect(consoleGames, favorites, settings.librarySort, searchQuery, regionsByGame, activeRegion, collator, liveFeaturedTitles) {
        val gameRegions = regionsByGame
        if (regionFilter != null && gameRegions == null) return@LaunchedEffect
        if (regionFilter != activeRegion) regionFilter = activeRegion
        val region = activeRegion
        val query = searchQuery
        val titleCollator = collator.clone() as Collator
        val (sorted, positions) = withContext(Dispatchers.Default) {
            val term = query.trim()
            val matches = consoleGames.filter { game ->
                (region == null || region in gameRegions?.get(game.id).orEmpty()) &&
                    (term.isEmpty() || game.title.contains(term, ignoreCase = true))
            }
            val keys = matches.associate { it.id to titleCollator.getCollationKey(it.title) }
            val byTitle = Comparator<LibraryGame> { a, b ->
                val ka = keys[a.id]
                val kb = keys[b.id]
                if (ka != null && kb != null) ka.compareTo(kb) else a.title.compareTo(b.title, ignoreCase = true)
            }
            val ordered = when (settings.librarySort) {
                SettingsData.SORT_RECENT -> matches.sortedWith(
                    compareByDescending<LibraryGame> { it.lastPlayedAt }.then(byTitle)
                )
                SettingsData.SORT_PLAYTIME -> matches.sortedWith(
                    compareByDescending<LibraryGame> { it.playSeconds }.then(byTitle)
                )
                SettingsData.SORT_TITLE -> matches.sortedWith(byTitle)
                else -> {
                    val currentFeatured = liveFeaturedTitles
                    val ranks = matches.associate { it.id to vm.featuredGameRank(it, currentFeatured) }
                    matches.sortedWith(compareByDescending<LibraryGame> { it.isFavorite(favorites) }
                        .thenBy { ranks[it.id] ?: Int.MAX_VALUE }.then(byTitle))
                }
            }
            ordered to ordered.indices.associateBy { ordered[it].id }
        }
        games = sorted
        gameIndex = positions
        appliedSearchQuery = query
        appliedRegion = region
        if (selectedId !in positions) {
            // A random launch lands on this list with its own game already picked.
            selectedId = randomReturnId?.takeIf { it in positions }
                ?: preselectedGameId?.takeIf { it in positions }
                ?: sorted.firstOrNull()?.id
        }
        sortedReady = true
    }
    // Read the selection at event time. Holding Down must not invalidate the list or
    // leave a shortcut pointing at last frame's game.
    fun selectedIndex() = gameIndex[selectedId] ?: 0
    fun selectedGame() = games.getOrNull(selectedIndex())
    val shelf = settings.effectiveLibraryShelf
    val filtering = activeRegion != null || (searchOpen && searchQuery.isNotBlank() && consoleGames.isNotEmpty())
    val requesters = remember { androidx.compose.runtime.mutableStateMapOf<String, FocusRequester>() }
    var entryFocusRequested by remember(consoleId, shelf) { mutableStateOf(false) }
    var gamesFocused by remember { mutableStateOf(false) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val backFocus = remember { FocusRequester() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = 0)
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = 0)
    LaunchedEffect(games, shelf) {
        snapshotFlow {
            if (shelf) gridState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index }
            else listState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index }
        }.collectLatest { lastVisible ->
            if (lastVisible == null) return@collectLatest
            delay(350)
            val first = (lastVisible + 1).coerceAtMost(games.size)
            vm.cacheNearbyCovers(games.subList(first, (first + 6).coerceAtMost(games.size)))
        }
    }
    var pendingFocusId by remember(consoleId) { mutableStateOf<String?>(null) }
    var lastSort by remember { mutableStateOf(settings.librarySort) }
    val openedAt = remember { android.os.SystemClock.uptimeMillis() }

    fun toggleSearch() {
        searchOpen = !searchOpen
        pendingFocusId = null
        if (!searchOpen) {
            searchQuery = ""
            entryFocusRequested = false
            keyboard?.hide()
        }
    }

    fun backOrCloseSearch() {
        if (searchOpen) toggleSearch() else onBack()
    }

    BackHandler(onBack = ::backOrCloseSearch)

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
    LaunchedEffect(games, shelf) {
        snapshotFlow { pendingFocusId }.collectLatest { targetId ->
            if (targetId == null) return@collectLatest
            val i = gameIndex[targetId]
            if (i != null) {
                if (shelf) {
                    if (gridState.layoutInfo.visibleItemsInfo.none { it.key == targetId }) gridState.scrollToItem(i)
                } else {
                    if (listState.layoutInfo.visibleItemsInfo.none { it.key == targetId }) listState.scrollToItem(i)
                }
                snapshotFlow { requesters[targetId] }.first { it != null }
                withFrameNanos { }
                if (pendingFocusId != targetId) return@collectLatest
                runCatching { requesters[targetId]?.requestFocus() }
            }
            pendingFocusId = null
        }
    }

    // Shoulder buttons skip to the next initial in A-Z sort, or page by 8 items in Recent/Playtime.
    fun jumpLetter(forward: Boolean) {
        if (games.isEmpty()) return
        val selectedIndex = selectedIndex()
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
        if (appliedSearchQuery != searchQuery || appliedRegion != activeRegion) return
        val game = games.randomOrNull() ?: return
        vm.playLibrary(game) {
            launchingRandom = true
            randomReturnId = game.id
            selectedId = game.id
            pendingFocusId = null
            keyboard?.hide()
        }
    }

    LaunchedEffect(consoleId, games, shelf, lifecycleState, windowFocused, searchOpen, appliedSearchQuery, appliedRegion) {
        if (lifecycleState != Lifecycle.State.RESUMED || !windowFocused) {
            launchingRandom = false
            return@LaunchedEffect
        }
        if (!sortedReady || appliedSearchQuery != searchQuery || appliedRegion != activeRegion) return@LaunchedEffect
        val returnId = randomReturnId
        if (returnId != null && !launchingRandom) {
            randomReturnId = null
            gameIndex[returnId]?.let {
                focusGame(it)
                return@LaunchedEffect
            }
        }
        if (searchOpen || entryFocusRequested) return@LaunchedEffect
        if (games.isNotEmpty()) {
            focusGame(selectedIndex())
        } else {
            withFrameNanos { }
            runCatching { backFocus.requestFocus() }
        }
    }

    LaunchedEffect(restoreCoverFocusId, windowFocused, gameIndex) {
        val id = restoreCoverFocusId
        if (id != null && windowFocused) {
            withFrameNanos { }
            gameIndex[id]?.let(::focusGame)
            restoreCoverFocusId = null
        }
    }

    LaunchedEffect(searchOpen, lifecycleState, windowFocused) {
        if (searchOpen && lifecycleState == Lifecycle.State.RESUMED && windowFocused && !returningToRandom) {
            withFrameNanos { }
            if (pendingFocusId == null) runCatching { searchFocus.requestFocus() }
        }
    }

    LaunchedEffect(restoreRegionFocus, windowFocused) {
        if (restoreRegionFocus && windowFocused) {
            withFrameNanos { }
            runCatching { regionFocus.requestFocus() }
            restoreRegionFocus = false
        }
    }

    // A game removed from its detail sheet must not leave the selection on a disposed card.
    LaunchedEffect(games) {
        if (!searchOpen && games.isNotEmpty() && selectedId !in gameIndex) {
            selectedId = games.first().id
            focusGame(0)
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (!searchOpen || event.key != Key.Escape) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) toggleSearch()
                true
            }
            .retroShortcuts(
                onX = { selectedGame()?.let { vm.toggleLibraryFavorite(it) } },
                onY = ::randomGame,
                onStart = onSettings,
                onSelect = ::toggleSearch,
                onL1 = { jumpLetter(false) },
                onR1 = { jumpLetter(true) }
            )
    ) {
        val narrow = maxWidth < 600.dp
        val ultraNarrow = maxWidth < 420.dp
        val shortLandscape = !narrow && maxHeight < 420.dp
        RetroBackdrop(consoleId, scanlines = settings.uiScanlines, dim = 0.18f)

        Column(Modifier.fillMaxSize().padding(safe).imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(top = if (shortLandscape) 2.dp else 6.dp, bottom = if (shortLandscape) 6.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (ultraNarrow) 6.dp else 10.dp)
            ) {
                RetroNavButton(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    null,
                    style.accent,
                    ::backOrCloseSearch,
                    modifier = Modifier.focusRequester(backFocus)
                        .focusProperties { canFocus = !padUse || consoleGames.isEmpty() }
                        .onFocusChanged {
                            if (it.isFocused && games.isEmpty()) entryFocusRequested = true
                        },
                    contentDescription = stringResource(R.string.hint_back)
                )
                if (!ultraNarrow) ConsoleIcon(consoleId, style.accent, Modifier.size(if (narrow) 22.dp else 28.dp))
                ConsoleWordmark(
                    console,
                    size = if (ultraNarrow) 17.sp else if (narrow) 20.sp else 26.sp,
                    showStrip = false,
                    modifier = Modifier
                        .then(if (ultraNarrow) Modifier.weight(1f) else Modifier)
                        .clearAndSetSemantics { contentDescription = style.wordmark }
                )
                if (!ultraNarrow) {
                    Text(
                        pluralStringResource(R.plurals.games_plural, games.size, games.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = style.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 6.dp)
                    )
                }
                RetroNavButton(
                    Icons.Rounded.Search,
                    null,
                    style.accent,
                    ::toggleSearch,
                    contentDescription = stringResource(R.string.search)
                )
                if (!narrow) RetroClock(Modifier.padding(start = 4.dp))
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewportHeight = maxHeight
            val sortFocus = remember { FocusRequester() }
            val coverColMin = when (settings.effectiveCoverSize) {
                SettingsData.COVER_SMALL -> 108.dp
                SettingsData.COVER_LARGE -> 160.dp
                else -> 132.dp
            }
            val searchBarContent: @Composable () -> Unit = {
                if (searchOpen) {
                    GameListSearchBar(searchQuery, { searchQuery = it }, style, searchFocus, ::toggleSearch)
                }
            }
            val sortBarContent: @Composable () -> Unit = {
                if (consoleGames.isNotEmpty()) {
                    FlowRow(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Re-selecting the active sort clears it and returns to favorites first.
                        val recentSelected = settings.librarySort == SettingsData.SORT_RECENT
                        RetroChip(
                            stringResource(R.string.library_sort_recent),
                            recentSelected,
                            style.accent,
                            onClick = {
                                vm.setLibrarySort(if (recentSelected) SettingsData.SORT_DEFAULT else SettingsData.SORT_RECENT)
                            },
                            modifier = Modifier
                                .semantics { selected = recentSelected }
                                .then(
                                    if (recentSelected || settings.librarySort == SettingsData.SORT_DEFAULT)
                                        Modifier.focusRequester(sortFocus) else Modifier
                                )
                        )
                        val titleSelected = settings.librarySort == SettingsData.SORT_TITLE
                        RetroChip(
                            stringResource(R.string.library_sort_title),
                            titleSelected,
                            style.accent,
                            onClick = {
                                vm.setLibrarySort(if (titleSelected) SettingsData.SORT_DEFAULT else SettingsData.SORT_TITLE)
                            },
                            modifier = Modifier
                                .semantics { selected = titleSelected }
                                .then(if (titleSelected) Modifier.focusRequester(sortFocus) else Modifier)
                        )
                        val playtimeSelected = settings.librarySort == SettingsData.SORT_PLAYTIME
                        RetroChip(
                            stringResource(R.string.library_sort_playtime),
                            playtimeSelected,
                            style.accent,
                            onClick = {
                                vm.setLibrarySort(if (playtimeSelected) SettingsData.SORT_DEFAULT else SettingsData.SORT_PLAYTIME)
                            },
                            modifier = Modifier
                                .semantics { selected = playtimeSelected }
                                .then(if (playtimeSelected) Modifier.focusRequester(sortFocus) else Modifier)
                        )
                        if (regions.isNotEmpty()) {
                            val regionLabel = stringResource(R.string.game_meta_region)
                            RetroChip(
                                activeRegion ?: regionLabel,
                                activeRegion != null,
                                style.accent,
                                onClick = { regionPickerOpen = true },
                                modifier = Modifier.focusRequester(regionFocus).semantics {
                                    contentDescription = listOfNotNull(regionLabel, activeRegion).joinToString(", ")
                                }
                            )
                        }
                    }
                }
            }
            if (narrow) {
                // Portrait: the screenshot/cover/description block and the sort chips are pinned
                // above the list, so only the games scroll and the selected game's details stay
                // readable. Short screens fall back to the compact hero; otherwise the fixed block
                // would leave the list no usable viewport.
                val compactHero = maxHeight < 720.dp
                Column(Modifier.fillMaxSize()) {
                    if (games.isNotEmpty() && (!searchOpen || viewportHeight >= 360.dp)) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            GamePreview(
                                vm, games, gameIndex, selection, coverState, metadataState, settings,
                                compact = compactHero,
                                availableHeight = (viewportHeight * 0.44f).coerceAtLeast(180.dp),
                                onSearchWebCover = { webCoverSearchGame = it }
                            )
                        }
                    }
                    searchBarContent()
                    sortBarContent()
                    if (games.isEmpty()) {
                        GameListEmpty(style, filtering, Modifier.fillMaxWidth())
                    } else {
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
                                RetroGameCard(
                                    game = game,
                                    onCoverUnavailable = { vm.recoverCatalogCover(game, it) },
                                    coverUrl = remember(game, settings) { derivedStateOf { vm.coverLink(game, settings, covers) } }.value,
                                    favorite = remember(game) { derivedStateOf { game.isFavorite(favorites) } }.value,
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
                                    onTap = { if (game.id == selectedId) vm.playLibrary(game) else focusGame(i) }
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
                                val isMulti by remember(game.id) { derivedStateOf { metadataMap[game.id]?.isMultiplayer == true } }
                                GameListRow(
                                    game = game,
                                    index = i,
                                    style = style,
                                    favorite = remember(game) { derivedStateOf { game.isFavorite(favorites) } }.value,
                                    selected = remember(selection, game.id) { derivedStateOf { game.id == selectedId } }.value,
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
                                    regionLabel = remember(game) { game.regionBadge(vm.catalogRegionFor(game)) }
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
                    GamePreview(
                        vm, games, gameIndex, selection, coverState, metadataState, settings,
                        compact = compact,
                        availableHeight = paneHeight,
                        onSearchWebCover = { webCoverSearchGame = it }
                    )
                }
                Column(Modifier.width(paneWidth - previewWidth).height(paneHeight)) {
                    searchBarContent()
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
                                    gridState.firstVisibleItemIndex == 0 && selectedIndex() < perRow
                                } else {
                                    listState.firstVisibleItemIndex == 0 && selectedIndex() == 0
                                }
                                if (atTop) {
                                    val target = if (searchOpen) searchFocus else sortFocus
                                    if (runCatching { target.requestFocus() }.isSuccess) return@onPreviewKeyEvent true
                                }
                            }
                            if (!shelf && event.key in listOf(Key.DirectionLeft, Key.DirectionRight)) {
                                if (event.type == KeyEventType.KeyDown) {
                                    val page = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                                    val direction = if (event.key == Key.DirectionRight) 1 else -1
                                    focusGame((selectedIndex() + direction * page).coerceIn(0, games.lastIndex))
                                }
                                true
                            } else false
                        }) {
                        when {
                            games.isEmpty() -> GameListEmpty(style, filtering, Modifier.align(Alignment.Center))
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
                                    RetroGameCard(
                                        game = game,
                                        onCoverUnavailable = { vm.recoverCatalogCover(game, it) },
                                        coverUrl = remember(game, settings) { derivedStateOf { vm.coverLink(game, settings, covers) } }.value,
                                        favorite = remember(game) { derivedStateOf { game.isFavorite(favorites) } }.value,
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
                                        onTap = { if (game.id == selectedId) vm.playLibrary(game) else focusGame(i) }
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
                                    val isMulti by remember(game.id) { derivedStateOf { metadataMap[game.id]?.isMultiplayer == true } }
                                    GameListRow(
                                        game = game,
                                        index = i,
                                        style = style,
                                        favorite = remember(game) { derivedStateOf { game.isFavorite(favorites) } }.value,
                                        selected = remember(selection, game.id) { derivedStateOf { game.id == selectedId } }.value,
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
                                        regionLabel = remember(game) { game.regionBadge(vm.catalogRegionFor(game)) }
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
                hints = buildList {
                    if (games.isNotEmpty()) {
                        add(GamepadHint("A", stringResource(R.string.play), HintGreen) { selectedGame()?.let { vm.playLibrary(it) } })
                    }
                    add(GamepadHint("B", stringResource(if (searchOpen) R.string.close else R.string.hint_back), HintRed, ::backOrCloseSearch))
                    if (games.isNotEmpty()) {
                        add(GamepadHint("X", stringResource(R.string.hint_favorite), HintBlue) {
                            selectedGame()?.let { vm.toggleLibraryFavorite(it) }
                        })
                        add(GamepadHint("Y", stringResource(R.string.hint_random), HintYellow, ::randomGame))
                    }
                    add(GamepadHint("SELECT", stringResource(R.string.search), style.accent, ::toggleSearch))
                    if (games.isNotEmpty()) {
                        add(GamepadHint("L/R", stringResource(R.string.hint_jump), retroOnSurface()) { jumpLetter(true) })
                    }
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

    if (regionPickerOpen && regions.isNotEmpty()) {
        fun closePicker() {
            regionPickerOpen = false
            restoreRegionFocus = true
        }
        RegionPicker(
            regions = regions,
            selectedRegion = activeRegion,
            style = style,
            onSelect = { region ->
                regionFilter = region
                closePicker()
            },
            onDismiss = ::closePicker
        )
    }

    webCoverSearchGame?.let { target ->
        CoverWebSearchDialog(
            vm = vm,
            game = target,
            onDismiss = {
                restoreCoverFocusId = target.id
                webCoverSearchGame = null
            }
        )
    }
}

@Composable
private fun RegionPicker(
    regions: List<String>,
    selectedRegion: String?,
    style: ConsoleStyle,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedFocus = remember { FocusRequester() }
    val options = listOf(null) + regions
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = options.indexOf(selectedRegion))
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth().onPreviewKeyEvent { event ->
                if (GamepadInput.canonicalKey(event.nativeKeyEvent.keyCode) != AndroidKeyEvent.KEYCODE_BUTTON_B) {
                    return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyUp && !event.nativeKeyEvent.isCanceled) onDismiss()
                true
            },
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.game_meta_region), style = MaterialTheme.typography.titleMedium)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 240.dp),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(options, key = { _, region -> region.orEmpty() }) { _, region ->
                        RetroChip(
                            label = region ?: stringResource(R.string.all),
                            selected = region == selectedRegion,
                            accent = style.accent,
                            onClick = { onSelect(region) },
                            modifier = (if (region == selectedRegion) Modifier.focusRequester(selectedFocus) else Modifier)
                                .fillMaxWidth()
                                .onPreviewKeyEvent { event ->
                                    if (event.nativeKeyEvent.keyCode != AndroidKeyEvent.KEYCODE_BUTTON_A &&
                                        event.nativeKeyEvent.keyCode != AndroidKeyEvent.KEYCODE_BUTTON_1
                                    ) return@onPreviewKeyEvent false
                                    if (event.type == KeyEventType.KeyUp && !event.nativeKeyEvent.isCanceled) onSelect(region)
                                    true
                                }
                        )
                    }
                }
            }
        }
        LaunchedEffect(selectedRegion) {
            withFrameNanos { }
            selectedFocus.requestFocus()
        }
    }
}

@Composable
private fun GameListSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    style: ConsoleStyle,
    focusRequester: FocusRequester,
    onClose: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val closeFocus = remember { FocusRequester() }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.gamelist_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = style.accent) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = style.accent, cursorColor = style.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                focusManager.moveFocus(FocusDirection.Down)
            }),
            modifier = Modifier.weight(1f).focusRequester(focusRequester).onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                    Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                    Key.DirectionRight -> {
                        val fromPad = event.nativeKeyEvent.isFromSource(InputDevice.SOURCE_DPAD) ||
                            event.nativeKeyEvent.isFromSource(InputDevice.SOURCE_GAMEPAD)
                        (fromPad || query.isEmpty()) && runCatching { closeFocus.requestFocus() }.isSuccess
                    }
                    else -> false
                }
            }
        )
        RetroNavButton(
            Icons.Rounded.Close,
            null,
            style.accent,
            onClose,
            modifier = Modifier.focusRequester(closeFocus).focusProperties { left = focusRequester },
            contentDescription = stringResource(R.string.close)
        )
    }
}

@Composable
private fun GameListEmpty(style: ConsoleStyle, filtering: Boolean, modifier: Modifier = Modifier) {
    RetroPanel(modifier, style.cardShape) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (filtering) R.string.search_empty_title else R.string.system_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = retroOnSurface()
                )
                PixelBlink(style.accent, Modifier.padding(start = 8.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(if (filtering) R.string.search_empty_desc else R.string.system_empty_desc),
                style = MaterialTheme.typography.bodySmall,
                color = retroOnSurface(0.7f)
            )
        }
    }
}

@Composable
private fun GamePreview(
    vm: AppViewModel,
    games: List<LibraryGame>,
    positions: Map<String, Int>,
    selection: State<String?>,
    covers: State<Map<String, String?>>,
    metadataMap: State<Map<String, GameMetadata>>,
    settings: SettingsData,
    compact: Boolean,
    availableHeight: androidx.compose.ui.unit.Dp,
    onSearchWebCover: (LibraryGame) -> Unit
) {
    if (games.isEmpty()) return
    val constrained = LocalConstrained.current
    var previewId by remember(selection) { mutableStateOf(selection.value) }
    LaunchedEffect(selection, constrained) {
        snapshotFlow { selection.value }.collectLatest { id ->
            if (id != previewId) {
                delay(if (constrained) 150 else 90)
                previewId = id
            }
        }
    }
    val game = games[positions[previewId] ?: 0]
    val localSnap = rememberLocalSnap(game.id, game.lastPlayedAt)
    val stockCover by remember(game, covers) {
        val key = "lib:${game.id}"
        derivedStateOf { covers.value[key] ?: game.coverUrl }
    }
    val snap = localSnap ?: remember(stockCover) { snapUrlFor(stockCover) }
    val console = ConsoleCatalog.get(game.consoleId)
    val style = consoleStyle(console)
    LaunchedEffect(game.id) { vm.ensureCover(game) }
    val cover by remember(game, settings, covers) { derivedStateOf { vm.coverLink(game, settings, covers.value) } }
    val missingCover by remember(game, settings, covers) { derivedStateOf { vm.isMissingCover(game, settings, covers.value) } }
    val metadata by remember(game.id, metadataMap) { derivedStateOf { metadataMap.value[game.id] } }
    LaunchedEffect(game.id, game.title, game.consoleId) { vm.ensureMetadata(game) }
    val locale = LocalConfiguration.current.locales[0]
    val lastPlayed = remember(locale, game.lastPlayedAt) {
        if (game.lastPlayedAt > 0) DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(game.lastPlayedAt)) else null
    }

    val tight = compact || availableHeight < 440.dp
    val veryTight = availableHeight < 300.dp
    val largeViewport = !compact && availableHeight >= 520.dp
    val previewMaxHeight = if (largeViewport) {
        (availableHeight * 0.56f).coerceIn(220.dp, 420.dp)
    } else {
        (availableHeight * if (veryTight) 0.40f else if (tight) 0.45f else 0.50f).coerceIn(104.dp, 240.dp)
    }
    val coverHeight = if (largeViewport) {
        (previewMaxHeight * 0.52f).coerceIn(112.dp, 210.dp)
    } else {
        (previewMaxHeight * 0.48f).coerceIn(60.dp, 118.dp)
    }

    PreviewWithCover(
        onCoverUnavailable = { vm.recoverCatalogCover(game, it) },
        snapUrl = snap,
        console = console,
        scanlines = settings.uiScanlines && !LocalConstrained.current,
        coverUrl = cover,
        title = game.title,
        gameId = game.id,
        framed = settings.supporterUnlocked,
        coverHeight = coverHeight,
        maxBlockHeight = previewMaxHeight,
        coverAtStart = true,
        overlayCoverBottomLeft = true,
        shareCover = !LocalReducedMotion.current,
        modifier = Modifier.fillMaxWidth()
    )
    val infoMod = Modifier.fillMaxWidth().padding(top = if (tight) 6.dp else 8.dp)
    Column(infoMod, verticalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AdaptiveGameTitle(
                game.title,
                style = (if (tight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                    .copy(fontWeight = FontWeight.Bold),
                color = retroOnSurface(),
                modifier = Modifier.weight(1f)
            )
            if (game.isTurkishRelease) TurkishFlag(14.dp, Modifier.padding(start = 8.dp))
        }
        val devLine = metadata?.developer?.takeIf { it.isNotBlank() }
        if (devLine != null) {
            Text(
                devLine,
                style = MaterialTheme.typography.labelSmall,
                color = style.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val regionText = remember(game) { game.regionBadge(vm.catalogRegionFor(game)) }
        val languages = remember(game) { game.romLanguages() }
        GameMetadataCells(metadata, style.accent, compact = true, regionLabel = regionText, languages = languages)
        if (!veryTight) {
            if (!tight) {
                Row(
                    Modifier.fillMaxWidth().height(36.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MetaCell(
                        stringResource(R.string.play_count),
                        game.playCount.toString(),
                        style.accent,
                        Modifier.weight(1f).fillMaxHeight(),
                        compact = true
                    )
                    MetaCell(
                        stringResource(R.string.stats_playtime),
                        playTimeLabel(game.playSeconds),
                        style.accent,
                        Modifier.weight(1f).fillMaxHeight(),
                        compact = true
                    )
                    MetaCell(
                        stringResource(R.string.last_played),
                        lastPlayed ?: stringResource(R.string.never),
                        style.accent,
                        Modifier.weight(1f).fillMaxHeight(),
                        compact = true
                    )
                }
            } else {
                val statsLine = listOfNotNull(
                    "${stringResource(R.string.play_count)}: ${game.playCount}",
                    playTimeLabel(game.playSeconds).takeIf { game.playSeconds > 0 },
                    lastPlayed
                ).joinToString(" · ")
                Text(
                    statsLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = retroOnSurface(0.66f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (missingCover && !veryTight) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(style.accent.copy(alpha = 0.16f))
                    .clickable { onSearchWebCover(game) }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(13.dp), tint = style.accent)
                Spacer(Modifier.width(5.dp))
                Text(
                    stringResource(R.string.game_cover_search_action),
                    style = MaterialTheme.typography.labelSmall,
                    color = style.accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!veryTight) PerformanceNote(game.consoleId)
    }
}
