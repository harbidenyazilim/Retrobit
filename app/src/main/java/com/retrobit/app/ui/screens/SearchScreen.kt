package com.retrobit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.GameRepository
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.ui.components.GamepadHint
import com.retrobit.app.ui.components.GamepadHintBar
import com.retrobit.app.ui.components.HintGreen
import com.retrobit.app.ui.components.HintRed
import com.retrobit.app.ui.components.HintYellow
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.LocalUiSounds
import com.retrobit.app.ui.components.OrionPill
import com.retrobit.app.ui.components.UiSound
import com.retrobit.app.ui.components.orionTonalPair
import com.retrobit.app.ui.components.RetroBackdrop
import com.retrobit.app.ui.components.RetroChip
import com.retrobit.app.ui.components.RetroGameCard
import com.retrobit.app.ui.components.coverAspectRatio
import com.retrobit.app.ui.components.RetroInk
import com.retrobit.app.ui.components.RetroPanel
import com.retrobit.app.ui.components.RetroTopBar
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.retroOnSurface
import com.retrobit.app.ui.components.retroShortcuts
import com.retrobit.app.ui.theme.PixelFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

private val kofQuery = Regex("""\bkof\s*(?=\d|\b)""")
private val fighterQuery = Regex("""\bking of fighters?\b""")

internal fun searchTitleKey(title: String): String =
    GameRepository.normalize(title)
        .replace(kofQuery, "king of fighters ")
        .replace(fighterQuery, "king of fighters").trim()

private const val NON_LETTER = '#'

private fun initialOf(title: String, locale: Locale): Char {
    val ch = title.trimStart().firstOrNull() ?: return NON_LETTER
    return if (ch.isLetter()) ch.toString().uppercase(locale).firstOrNull() ?: NON_LETTER else NON_LETTER
}

private fun KeyEvent.isDownPress() = key == Key.DirectionDown && type == KeyEventType.KeyDown

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    vm: AppViewModel,
    isTr: Boolean,
    onBack: () -> Unit,
    onDetails: (LibraryGame) -> Unit,
    onSettings: () -> Unit
) {
    var searchText by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val query = searchText.text
    var consoleFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var letter by rememberSaveable { mutableStateOf<Char?>(null) }
    val selection = rememberSaveable { mutableStateOf<String?>(null) }
    var focusedId by selection
    val requesters = remember { HashMap<String, FocusRequester>() }
    val gridState = rememberLazyGridState()
    val library by vm.library.collectAsStateWithLifecycle()
    val coverState = vm.coverUrls.collectAsStateWithLifecycle()
    val favoriteState = vm.favorites.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val safe = LocalSafeArea.current
    val isTv = LocalIsTv.current
    val configuration = LocalConfiguration.current
    val narrow = configuration.screenWidthDp < 600
    val appLocale = configuration.locales[0]
    val collator = remember(appLocale) {
        Collator.getInstance(appLocale).apply { strength = Collator.PRIMARY }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = isTv) {
        keyboard?.hide()
        onBack()
    }
    val fieldFocus = remember { FocusRequester() }
    val consoleFocus = remember { FocusRequester() }
    val letterFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    fun updateSearchText(value: TextFieldValue) {
        if (value.text != searchText.text) {
            letter = null
            consoleFilter = null
            focusedId = null
        }
        searchText = value
    }

    val present = remember(library) {
        val presentIds = library.mapTo(HashSet()) { it.consoleId }
        ConsoleCatalog.consoles.filter { it.id in presentIds }
    }
    // Precompute normalized titles and CollationKeys off the main thread so opening Search with
    // 3,700+ games never freezes the UI thread.
    var normalizedTitles by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(library) {
        normalizedTitles = withContext(Dispatchers.Default) {
            library.associate { it.id to searchTitleKey(it.title) }
        }
    }
    var letters by remember { mutableStateOf<List<Char>>(emptyList()) }
    LaunchedEffect(library, consoleFilter, appLocale, collator) {
        val titleCollator = collator.clone() as Collator
        letters = withContext(Dispatchers.Default) {
            library.asSequence()
                .filter { consoleFilter == null || it.consoleId == consoleFilter }
                .map { initialOf(it.title, appLocale) }
                .distinct()
                .sortedWith { a, b ->
                    when {
                        a == b -> 0
                        a == NON_LETTER -> -1
                        b == NON_LETTER -> 1
                        else -> titleCollator.compare(a.toString(), b.toString())
                    }
                }
                .toList()
        }
    }
    var suggestions by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<LibraryGame>>(emptyList()) }
    LaunchedEffect(query, consoleFilter, letter, library, normalizedTitles, appLocale, collator) {
        if (query.isNotEmpty()) delay(50)
        val text = query
        val system = consoleFilter
        val initial = letter
        val keysById = normalizedTitles
        val titleCollator = collator.clone() as Collator
        val (matches, approximate) = withContext(Dispatchers.Default) {
            val wanted = searchTitleKey(text)
            val single = text.trim().singleOrNull()
            val candidates = library.asSequence()
                .filter { system == null || it.consoleId == system }
                .filter { initial == null || initialOf(it.title, appLocale) == initial }
            fun key(game: LibraryGame) = keysById[game.id] ?: searchTitleKey(game.title)
            val filtered = candidates.filter {
                when {
                    single != null -> it.title.trimStart().startsWith(single, ignoreCase = true)
                    wanted.isBlank() -> text.isBlank() || it.title.contains(text.trim(), ignoreCase = true)
                    else -> key(it).contains(wanted) || it.title.contains(text.trim(), ignoreCase = true)
                }
            }.toList()
            if (filtered.isEmpty() && wanted.length in 4..80) {
                val limit = if (wanted.length >= 9) 2 else 1
                val numbers = wanted.filter(Char::isDigit)
                val near = candidates.mapNotNull { game ->
                    val title = key(game)
                    if (numbers != title.filter(Char::isDigit)) return@mapNotNull null
                    val distance = com.retrobit.app.data.CoverRepository.damerauLevenshteinBounded(wanted, title, limit)
                    if (distance in 1..limit) distance to game else null
                }.sortedBy { it.first }.take(6).map { it.second }.toList()
                return@withContext near to near.isNotEmpty()
            }
            val keys = filtered.associate { it.id to titleCollator.getCollationKey(it.title) }
            filtered.sortedWith { a, b ->
                val ka = keys[a.id]
                val kb = keys[b.id]
                if (ka != null && kb != null) ka.compareTo(kb) else a.title.compareTo(b.title, ignoreCase = true)
            } to false
        }
        results = matches
        suggestions = approximate
    }
    val positions = remember(results) { results.indices.associateBy { results[it].id } }
    fun requestFocus(requester: FocusRequester?) =
        requester != null && runCatching { requester.requestFocus() }.isSuccess

    fun focusResults(): Boolean {
        val first = results.firstOrNull() ?: return focusManager.moveFocus(FocusDirection.Down)
        if (!requestFocus(requesters[first.id])) {
            scope.launch {
                if (results.firstOrNull()?.id != first.id) return@launch
                gridState.scrollToItem(0)
                withFrameNanos { }
                if (!requestFocus(requesters[first.id])) focusManager.moveFocus(FocusDirection.Down)
            }
        }
        return true
    }

    fun leaveSearchField(): Boolean {
        keyboard?.hide()
        return requestFocus(consoleFocus) || requestFocus(letterFocus) || focusResults()
    }
    fun focusedGame() = positions[focusedId]?.let { results.getOrNull(it) }
    val backdrop by remember(results, positions, selection, consoleFilter) {
        derivedStateOf {
            positions[selection.value]?.let { results.getOrNull(it)?.consoleId } ?: consoleFilter
        }
    }
    val accent = consoleStyle(ConsoleCatalog.get(backdrop)).accent

    // Start TV navigation on the letter strip when there is no result focus to restore.
    LaunchedEffect(Unit) {
        delay(150)
        val index = results.indexOfFirst { it.id == focusedId }
        if (index >= 0 && requesters[focusedId] == null) gridState.scrollToItem(index)
        if (index >= 0) withFrameNanos { }
        runCatching {
            requesters[focusedId]?.requestFocus()
                ?: if (isTv && letters.isNotEmpty()) letterFocus.requestFocus() else fieldFocus.requestFocus()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .retroShortcuts(
                onX = { focusedGame()?.let { vm.toggleLibraryFavorite(it) } },
                onY = { results.randomOrNull()?.let { vm.playLibrary(it) } },
                onStart = onSettings
            )
    ) {
        RetroBackdrop(backdrop, scanlines = settings.uiScanlines, dim = 0.35f)
        val sounds = LocalUiSounds.current
        Column(Modifier.fillMaxSize().padding(safe).imePadding()) {
            val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
                val cs = MaterialTheme.colorScheme
                val retro = LocalRetroTheme.current
                val (searchBg, searchFg) = orionTonalPair(if (retro) accent else cs.primary)
                OutlinedTextField(
                    value = searchText,
                    onValueChange = ::updateSearchText,
                    placeholder = { Text(stringResource(R.string.search_hint), color = retroOnSurface(0.55f)) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (retro) accent else cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = {
                                sounds.play(UiSound.Confirm)
                                updateSearchText(TextFieldValue())
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cancel), tint = retroOnSurface())
                            }
                        }
                    },
                    singleLine = true,
                    shape = OrionPill,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { leaveSearchField() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = retroOnSurface(),
                        unfocusedTextColor = retroOnSurface(),
                        focusedContainerColor = if (retro) cs.surfaceContainerHigh.copy(alpha = 0.85f)
                        else cs.surfaceContainerHigh,
                        unfocusedContainerColor = if (retro) cs.surfaceContainer.copy(alpha = 0.72f)
                        else cs.surfaceContainerHigh.copy(alpha = 0.86f),
                        focusedBorderColor = if (retro) accent else cs.primary,
                        unfocusedBorderColor = if (retro) Color.White.copy(alpha = 0.18f)
                        else cs.outlineVariant.copy(alpha = 0.55f),
                        cursorColor = if (retro) accent else cs.primary
                    ),
                    modifier = fieldModifier
                        .focusRequester(fieldFocus)
                        .textFieldDeleteKeys({ searchText }, ::updateSearchText)
                        .onPreInterceptKeyBeforeSoftKeyboard { it.isDownPress() && leaveSearchField() }
                        .onPreviewKeyEvent { it.isDownPress() && leaveSearchField() }
                )
            }
            val filtersActive = query.isNotBlank() || consoleFilter != null || letter != null
            RetroTopBar(
                title = stringResource(R.string.search),
                subtitle = if (suggestions) stringResource(R.string.search_close_titles) else if (filtersActive && results.size < library.size) {
                    "${results.size} / ${library.size}"
                } else pluralStringResource(R.plurals.games_plural, results.size, results.size),
                accent = accent,
                onBack = onBack
            ) {
                if (!narrow) searchField(Modifier.widthIn(max = 420.dp))
            }
            if (narrow) {
                searchField(Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
            if (present.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.onPreviewKeyEvent {
                        it.isDownPress() && (requestFocus(letterFocus) || focusResults())
                    },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    item {
                        RetroChip(
                            stringResource(R.string.all), consoleFilter == null, accent,
                            onClick = {
                                consoleFilter = null
                                letter = null
                            },
                            modifier = Modifier.focusRequester(consoleFocus)
                        )
                    }
                    items(present, key = { it.id }) { console ->
                        RetroChip(
                            console.shortName,
                            consoleFilter == console.id,
                            consoleStyle(console).accent,
                            {
                                consoleFilter = if (consoleFilter == console.id) null else console.id
                                letter = null
                            }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.onPreviewKeyEvent { it.isDownPress() && focusResults() },
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    items(letters.size, key = { letters[it] }) { i ->
                        val ch = letters[i]
                        LetterKey(
                            ch,
                            selected = letter == ch,
                            accent = accent,
                            onClick = { letter = if (letter == ch) null else ch },
                            modifier = if (i == 0) Modifier.focusRequester(letterFocus) else Modifier
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (results.isEmpty()) {
                    RetroPanel(Modifier.align(Alignment.Center)) {
                        Column(Modifier.padding(24.dp)) {
                            Text(
                                stringResource(R.string.search_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = retroOnSurface()
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.search_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = retroOnSurface(0.7f)
                            )
                            if (filtersActive) {
                                Spacer(Modifier.height(14.dp))
                                RetroChip(
                                    stringResource(R.string.search_empty_action),
                                    selected = false,
                                    accent = accent,
                                    onClick = {
                                        searchText = TextFieldValue()
                                        consoleFilter = null
                                        letter = null
                                    }
                                )
                            }
                        }
                    }
                } else {
                    val coverSlot = remember(results) {
                        results.minOf { coverAspectRatio(ConsoleCatalog.get(it.consoleId)) }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(132.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(results, key = { _, g -> g.id }, contentType = { _, _ -> "cover" }) { _, game ->
                            val requester = remember(game.id) { FocusRequester() }
                            DisposableEffect(game.id) {
                                requesters[game.id] = requester
                                onDispose { requesters.remove(game.id) }
                            }
                            LaunchedEffect(game.id) { vm.ensureCover(game) }
                            RetroGameCard(
                                game = game,
                                onCoverUnavailable = { vm.recoverCatalogCover(game, it) },
                                coverUrl = remember(game, coverState) {
                                    derivedStateOf { coverState.value["lib:${game.id}"] ?: game.coverUrl }
                                }.value,
                                favorite = remember(game, favoriteState) {
                                    derivedStateOf { game.isFavorite(favoriteState.value) }
                                }.value,
                                showConsole = true,
                                onPlay = { vm.playLibrary(game) },
                                onDetails = { onDetails(game) },
                                onFocused = { focusedId = game.id },
                                focusRequester = requester,
                                coverSlot = coverSlot
                            )
                        }
                    }
                }
            }
            GamepadHintBar(
                hints = buildList {
                    if (results.isNotEmpty()) {
                        add(GamepadHint("A", stringResource(R.string.play), HintGreen) {
                            focusedGame()?.let { vm.playLibrary(it) }
                        })
                    }
                    add(GamepadHint("B", stringResource(R.string.hint_back), HintRed, onBack))
                    if (results.isNotEmpty()) {
                        add(GamepadHint("Y", stringResource(R.string.hint_random), HintYellow) {
                            results.randomOrNull()?.let { vm.playLibrary(it) }
                        })
                    }
                    add(GamepadHint("START", stringResource(R.string.hint_menu), retroOnSurface(), onSettings))
                },
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                trailing = {
                    if (results.isNotEmpty()) {
                        Text(
                            stringResource(R.string.hint_hold_details),
                            style = MaterialTheme.typography.labelSmall,
                            color = retroOnSurface(0.55f)
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun LetterKey(
    ch: Char,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val retro = LocalRetroTheme.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .size(32.dp)
            .semantics { this.selected = selected }
            .clip(shape)
            .background(
                when {
                    focused -> accent
                    selected -> accent.copy(alpha = 0.35f)
                    retro -> Color.Black.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .border(
                if (focused) 2.dp else 1.dp,
                when {
                    focused || selected -> retroOnSurface()
                    retro -> Color.White.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                shape
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            ch.toString(),
            fontFamily = PixelFont,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            color = if (focused) RetroInk else retroOnSurface()
        )
    }
}
