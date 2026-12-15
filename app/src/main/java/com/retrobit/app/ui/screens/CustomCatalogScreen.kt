package com.retrobit.app.ui.screens

import android.icu.text.BreakIterator
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.external.CustomCatalogSource
import com.retrobit.app.data.external.ExternalImportValidationException
import com.retrobit.app.data.external.OpenCatalogBios
import com.retrobit.app.data.external.OpenCatalogItem
import com.retrobit.app.data.external.OpenCatalogPack
import com.retrobit.app.messageResId
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.RequestFocusOnWindowFocus
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.tvFocus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CustomCatalogScreen(
    vm: AppViewModel,
    initialSource: CustomCatalogSource? = null,
    onClose: () -> Unit
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val constrained = DeviceClass.isConstrained(context)
    val snackbar = remember { SnackbarHostState() }
    val closeFocus = remember { FocusRequester() }
    val searchFieldFocus = remember { FocusRequester() }
    var selected by remember(initialSource) { mutableStateOf(initialSource) }
    var adding by remember { mutableStateOf(false) }
    val onBack = {
        when {
            adding -> adding = false
            selected != null -> selected = null
            else -> onClose()
        }
    }
    LaunchedEffect(context) {
        vm.messages.collect { message ->
            when (message.resId) {
                R.string.external_import_invalid,
                R.string.external_import_local_http_disabled,
                R.string.external_import_https_required,
                R.string.external_import_result,
                R.string.import_error -> snackbar.showSnackbar(context.getString(message.resId, *message.args.toTypedArray()))
            }
        }
    }
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.imePadding().padding(horizontal = 12.dp).widthIn(max = 960.dp)
                .fillMaxWidth().fillMaxHeight(0.92f)
                .semantics { testTagsAsResourceId = true },
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (LocalPadUse.current) RequestFocusOnWindowFocus(closeFocus)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        selected?.displayName ?: stringResource(R.string.catalog_source),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = onBack, modifier = Modifier.focusRequester(closeFocus)
                        .focusProperties {
                            down = if (!adding && selected != null) searchFieldFocus else FocusRequester.Default
                        }
                        .catalogControl(scaleOnFocus = !constrained)) {
                        Text(stringResource(if (adding || selected != null) R.string.catalog_back else R.string.catalog_close))
                    }
                }
                HorizontalDivider()
                CatalogProgress(vm)
                Column(Modifier.weight(1f)) {
                    val source = selected
                    when {
                        adding -> CatalogSourceForm(vm, constrained) { saved ->
                            adding = false
                            selected = saved
                        }
                        source != null -> CatalogBrowser(
                            vm, source, settings.allowExternalLocalNetwork, constrained, closeFocus, searchFieldFocus
                        )
                        else -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(stringResource(R.string.catalog_local_network), Modifier.weight(1f))
                                val localNetworkLabel = stringResource(R.string.catalog_local_network)
                                Switch(
                                    checked = settings.allowExternalLocalNetwork,
                                    onCheckedChange = vm::setAllowExternalLocalNetwork,
                                    modifier = Modifier.catalogControl(scaleOnFocus = !constrained).then(
                                        Modifier.semantics { contentDescription = localNetworkLabel }
                                    )
                                )
                            }
                            Button(onClick = { adding = true }, modifier = Modifier.catalogControl(scaleOnFocus = !constrained)) {
                                Text(stringResource(R.string.catalog_add))
                            }
                            if (settings.customCatalogSources.isEmpty()) {
                                Text(
                                    stringResource(R.string.catalog_empty_sources),
                                    modifier = Modifier.padding(top = 12.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LazyColumn(contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(settings.customCatalogSources, key = { it.url }, contentType = { "source" }) { entry ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            onClick = { selected = entry },
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shape = MaterialTheme.shapes.medium,
                                            modifier = Modifier.weight(1f).catalogControl(MaterialTheme.shapes.medium,
                                                scaleOnFocus = !constrained)
                                        ) {
                                            Text(entry.displayName, Modifier.fillMaxWidth().padding(14.dp), maxLines = 2,
                                                overflow = TextOverflow.Ellipsis)
                                        }
                                        TextButton(
                                            onClick = { vm.removeCustomCatalogSource(entry) },
                                            modifier = Modifier.catalogControl(scaleOnFocus = !constrained)
                                        ) { Text(stringResource(R.string.catalog_remove)) }
                                    }
                                }
                            }
                        }
                    }
                }
                SnackbarHost(snackbar)
            }
        }
    }
}

@Composable
private fun CatalogProgress(vm: AppViewModel) {
    val preparing by vm.preparingExternalImport.collectAsStateWithLifecycle()
    val progress by vm.externalImportProgress.collectAsStateWithLifecycle()
    if (preparing) LinearProgressIndicator(Modifier.fillMaxWidth())
    progress?.let {
        Text(stringResource(R.string.catalog_progress, it.completedItems, it.totalItems, it.filename),
            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (it.totalBytes != null && it.totalBytes > 0) {
            LinearProgressIndicator(
                progress = { (it.downloadedBytes.toDouble() / it.totalBytes).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CatalogSourceForm(vm: AppViewModel, constrained: Boolean, onSaved: (CustomCatalogSource) -> Unit) {
    var url by remember { mutableStateOf(TextFieldValue()) }
    var name by remember { mutableStateOf(TextFieldValue()) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val updateUrl: (TextFieldValue) -> Unit = {
        if (url.text != it.text) errorRes = null
        url = it
    }
    val updateName: (TextFieldValue) -> Unit = {
        if (name.text != it.text) errorRes = null
        name = it
    }
    val submit: () -> Unit = {
        if (url.text.isNotBlank() && !saving) {
            saving = true
            scope.launch {
                try {
                    val trimmed = url.text.trim()
                    val normalized = if (BareCatalogHost.containsMatchIn(trimmed)) {
                        "https://$trimmed"
                    } else trimmed
                    val saved = vm.addCustomCatalogSource(normalized, name.text)
                    onSaved(saved)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: ExternalImportValidationException) {
                    errorRes = error.messageResId
                } catch (_: Exception) {
                    errorRes = R.string.catalog_invalid_source
                } finally {
                    saving = false
                }
            }
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item("url", contentType = "address") {
            OutlinedTextField(
                value = url,
                onValueChange = updateUrl,
                label = { Text(stringResource(R.string.catalog_url)) },
                placeholder = { Text(stringResource(R.string.catalog_url_placeholder)) },
                singleLine = true,
                isError = errorRes != null,
                supportingText = errorRes?.let { resId -> { Text(stringResource(resId)) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                modifier = Modifier.fillMaxWidth().catalogField({ url }, updateUrl)
            )
        }
        item("name", contentType = "name") {
            OutlinedTextField(
                value = name,
                onValueChange = updateName,
                label = { Text(stringResource(R.string.catalog_name_optional)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().catalogField({ name }, updateName)
            )
        }
        item("save", contentType = "action") {
            Button(
                enabled = url.text.isNotBlank() && !saving,
                onClick = submit,
                modifier = Modifier.catalogControl(scaleOnFocus = !constrained)
            ) { Text(stringResource(R.string.catalog_add)) }
        }
    }
}

private val BareCatalogHost = Regex("""^[\w.-]+\.[\w.-]+(?::\d+)?(?:[/?#]|$)""")

@Composable
private fun Modifier.catalogField(
    value: () -> TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    rightAtEnd: Boolean = false
): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val padUse = LocalPadUse.current
    return onPreviewKeyEvent { event ->
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed || event.isShiftPressed) {
            return@onPreviewKeyEvent false
        }
        if (event.key == Key.Backspace || event.key == Key.Delete) {
            // Apply hardware deletes to the current selection before the text field's IME key handling.
            if (event.type == KeyEventType.KeyDown) {
                val current = value()
                val edited = current.deleteCharacter(backward = event.key == Key.Backspace)
                if (edited != current) onValueChange(edited)
            }
            return@onPreviewKeyEvent true
        }
        if (!padUse || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val direction = when (event.key) {
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionRight -> {
                val current = value()
                if (!rightAtEnd || current.selection != TextRange(current.text.length)) return@onPreviewKeyEvent false
                FocusDirection.Right
            }
            else -> return@onPreviewKeyEvent false
        }
        focusManager.moveFocus(direction).also { moved -> if (moved) keyboard?.hide() }
    }.tvFocus(scaleOnFocus = false)
}

private fun TextFieldValue.deleteCharacter(backward: Boolean): TextFieldValue {
    var start = selection.min
    var end = selection.max
    if (start == end) {
        if (backward && start == 0 || !backward && end == text.length) return this
        // Use character boundaries so a key press also removes an entire emoji or accented character.
        val boundaries = BreakIterator.getCharacterInstance().apply { setText(text) }
        if (backward || !boundaries.isBoundary(start)) start = boundaries.preceding(start)
        if (!backward || !boundaries.isBoundary(end)) end = boundaries.following(end)
    }
    return copy(text = text.removeRange(start, end), selection = TextRange(start), composition = null)
}

@Composable
private fun Modifier.catalogControl(
    shape: Shape = RoundedCornerShape(16.dp),
    scaleOnFocus: Boolean
): Modifier {
    // Material clickables normally depend on the dialog window leaving touch input mode.
    val padFocus = if (LocalPadUse.current) Modifier.focusProperties { canFocus = true } else Modifier
    return then(padFocus).tvFocus(shape, scaleOnFocus = scaleOnFocus)
}

private enum class CatalogSection(val label: Int) {
    ITEMS(R.string.catalog_items), PACKS(R.string.catalog_packs), BIOS(R.string.catalog_bios)
}

// Only check IDs from the new page. Earlier pages stay in place as the grid grows.
private class CatalogRows<T>(private val id: (T) -> String) {
    private val seen = HashSet<String>()
    val rows = mutableStateListOf<T>()

    fun append(page: List<T>) {
        rows.addAll(page.filter { seen.add(id(it)) })
    }
}

@Composable
private fun CatalogBrowser(
    vm: AppViewModel,
    source: CustomCatalogSource,
    localNetwork: Boolean,
    constrained: Boolean,
    closeFocus: FocusRequester,
    searchFieldFocus: FocusRequester
) {
    var input by remember(source) { mutableStateOf(TextFieldValue()) }
    var query by remember(source) { mutableStateOf("") }
    var console by remember(source) { mutableStateOf<String?>(null) }
    var section by remember(source) { mutableStateOf(CatalogSection.ITEMS) }
    var offset by remember(source, console, query, localNetwork) { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    val games = remember(source, console, query, localNetwork) { CatalogRows(OpenCatalogItem::id) }
    val packs = remember(source, console, query, localNetwork) { CatalogRows(OpenCatalogPack::id) }
    val bios = remember(source, console, query, localNetwork) { CatalogRows(OpenCatalogBios::id) }
    var nextOffset by remember(source, console, query, localNetwork) { mutableStateOf<Int?>(null) }
    val choices = remember(source) { CatalogRows<String> { it } }
    var loading by remember(source, console, query, localNetwork) { mutableStateOf(true) }
    var loadError by remember(source, console, query, localNetwork) { mutableStateOf<Int?>(null) }
    var footerFocused by remember { mutableStateOf(false) }
    val searchButtonFocus = remember { FocusRequester() }
    val tabsFocus = remember { FocusRequester() }
    val filtersFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val search = {
        query = input.text.trim()
        keyboard?.hide()
        Unit
    }
    val grid = rememberLazyGridState()
    val wide = LocalConfiguration.current.screenWidthDp >= 640
    val columns = if (wide || LocalIsTv.current) 2 else 1
    LaunchedEffect(source, console, query, section, localNetwork) { grid.scrollToItem(0) }
    LaunchedEffect(source, console, query, localNetwork, offset, attempt) {
        loading = true
        try {
            val page = vm.browseCatalog(source, console, query, offset)
            // The final page removes the footer. Transfer its focus before appending the results.
            if (footerFocused && page.nextOffset == null) focusManager.moveFocus(FocusDirection.Up)
            games.append(page.items)
            packs.append(page.packs.filter { it.name.contains(query, ignoreCase = true) })
            bios.append(page.bios.filter { (console == null || it.console == console) &&
                (it.title?.contains(query, true) == true || it.filename.contains(query, true)) })
            nextOffset = page.nextOffset
            choices.append(page.consoles + page.items.map { it.console } + page.bios.map { it.console })
            loadError = null
        } catch (error: CancellationException) {
            throw error
        } catch (error: ExternalImportValidationException) {
            loadError = error.messageResId
        } catch (_: Exception) {
            loadError = R.string.catalog_load_failed
        } finally {
            loading = false
        }
    }
    val empty = when (section) {
        CatalogSection.ITEMS -> games.rows.isEmpty()
        CatalogSection.PACKS -> packs.rows.isEmpty()
        CatalogSection.BIOS -> bios.rows.isEmpty()
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.catalog_search)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                modifier = Modifier.weight(1f).focusRequester(searchFieldFocus)
                    .focusProperties {
                        up = closeFocus
                        down = searchButtonFocus
                        right = searchButtonFocus
                    }
                    .catalogField({ input }, { input = it }, rightAtEnd = true)
            )
            TextButton(
                onClick = search,
                modifier = Modifier.focusRequester(searchButtonFocus)
                    .focusProperties {
                        up = searchFieldFocus
                        left = searchFieldFocus
                        down = tabsFocus
                    }
                    .catalogControl(scaleOnFocus = !constrained)
            ) {
                Text(stringResource(R.string.catalog_search))
            }
        }
        CatalogTabs(
            section, constrained, tabsFocus, searchButtonFocus,
            if (choices.rows.isEmpty()) FocusRequester.Default else filtersFocus
        ) { section = it }
        if (choices.rows.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().focusRequester(filtersFocus).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                item("all", contentType = "filter") {
                    FilterChip(selected = console == null, onClick = { console = null },
                        label = { Text(stringResource(R.string.catalog_all_consoles)) },
                        modifier = Modifier.focusProperties { up = tabsFocus }
                            .catalogControl(scaleOnFocus = !constrained))
                }
                items(choices.rows, key = { it }, contentType = { "filter" }) { id ->
                    FilterChip(selected = id == console, onClick = { console = id },
                        label = { Text(ConsoleCatalog.get(id)?.shortName.orEmpty()) },
                        modifier = Modifier.focusProperties { up = tabsFocus }
                            .catalogControl(scaleOnFocus = !constrained))
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.weight(1f),
            state = grid,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            when (section) {
                CatalogSection.ITEMS -> items(games.rows, key = { "item:${it.id}" }, contentType = { "game" }) { item ->
                    CatalogCard(
                        title = item.title,
                        consoleId = item.console,
                        size = item.size,
                        constrained = constrained,
                        game = item,
                        localNetwork = localNetwork,
                        detail = remember(item.year, item.region) {
                            listOfNotNull(item.year?.toString(), item.region?.takeIf(String::isNotBlank)).joinToString(" · ")
                        }
                    ) { vm.requestCatalogItem(item.toPackItem()) }
                }
                CatalogSection.PACKS -> items(packs.rows, key = { "pack:${it.id}" }, contentType = { "pack" }) { pack ->
                    CatalogCard(
                        title = pack.name, size = pack.size, constrained = constrained,
                        badge = pluralStringResource(R.plurals.games_plural, pack.count, pack.count)
                    ) { vm.requestCatalogPack(source, pack) }
                }
                CatalogSection.BIOS -> items(bios.rows, key = { "bios:${it.id}" }, contentType = { "bios" }) { entry ->
                    CatalogCard(
                        title = entry.title ?: entry.filename,
                        consoleId = entry.console,
                        size = entry.size,
                        constrained = constrained,
                        detail = entry.filename.takeIf { entry.title != null && entry.title != it },
                        badge = if (entry.required) stringResource(R.string.catalog_required) else null
                    ) { vm.requestCatalogItem(entry.toPackItem()) }
                }
            }
            if (!loading && loadError == null && empty) {
                item("empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    Text(stringResource(R.string.catalog_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (loading || loadError != null || nextOffset != null) {
                item("footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") {
                    Column {
                        val error = loadError
                        if (error != null || nextOffset != null) {
                            Button(
                                onClick = {
                                    if (!loading) when {
                                        loadError != null -> {
                                            loading = true
                                            attempt++
                                        }
                                        else -> nextOffset?.let {
                                            loading = true
                                            offset = it
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .testTag(if (error != null) "catalog_retry" else "catalog_load_more")
                                    .onFocusChanged { footerFocused = it.isFocused }
                                    .catalogControl(scaleOnFocus = false)
                            ) { Text(stringResource(if (error != null) R.string.catalog_retry else R.string.catalog_load_more)) }
                        }
                        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (error != null) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogTabs(
    selected: CatalogSection,
    constrained: Boolean,
    selectedTabFocus: FocusRequester,
    searchButtonFocus: FocusRequester,
    filtersFocus: FocusRequester,
    onSelect: (CatalogSection) -> Unit
) {
    val shape = MaterialTheme.shapes.small
    Row(Modifier.fillMaxWidth().selectableGroup().focusGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CatalogSection.entries.forEach { section ->
            val active = selected == section
            val initialFocus = if (active) Modifier.focusRequester(selectedTabFocus) else Modifier
            Surface(
                selected = active,
                onClick = { onSelect(section) },
                shape = shape,
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                modifier = initialFocus.weight(1f)
                    .focusProperties {
                        up = searchButtonFocus
                        down = filtersFocus
                    }
                    .semantics { role = Role.Tab }
                    .catalogControl(shape, scaleOnFocus = !constrained)
            ) {
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(section.label), style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun CatalogCard(
    title: String,
    size: Long?,
    constrained: Boolean,
    consoleId: String? = null,
    game: OpenCatalogItem? = null,
    localNetwork: Boolean = false,
    detail: String? = null,
    badge: String? = null,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val sizeLabel = remember(context, size) { size?.let { Formatter.formatFileSize(context, it) } }
    val console = remember(consoleId) { ConsoleCatalog.get(consoleId) }
    val accent = if (console == null) MaterialTheme.colorScheme.primary else remember(console) { consoleStyle(console).accent }
    val shape = MaterialTheme.shapes.medium
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().catalogControl(shape, scaleOnFocus = !constrained),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            Modifier.padding(12.dp).heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (game != null) {
                CatalogCover(game.boxart, game.snap, console?.shortName ?: game.console, accent, constrained, localNetwork)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!detail.isNullOrBlank()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (console != null) CatalogPill(console.shortName, accent)
                    if (badge != null) CatalogPill(badge, MaterialTheme.colorScheme.primary)
                    if (game?.turkish == true) CatalogPill("TR", MaterialTheme.colorScheme.tertiary)
                    if (game?.verified == true) {
                        val label = stringResource(R.string.catalog_verified)
                        CatalogPill("✓", MaterialTheme.colorScheme.primary,
                            Modifier.semantics { contentDescription = label })
                    }
                    if (sizeLabel != null) {
                        Text(sizeLabel, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogPill(text: String, accent: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.background(accent, RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 2.dp),
        color = if (accent.luminance() > 0.18f) Color.Black else Color.White,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

private val CoverSize = 64.dp
private val CoverShape = RoundedCornerShape(8.dp)

@Composable
private fun CatalogCover(
    boxart: String?,
    snap: String?,
    shortName: String,
    accent: Color,
    constrained: Boolean,
    localNetwork: Boolean
) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { CoverSize.roundToPx() }
    // The feed validator checks that any HTTP artwork uses a private IPv4 address.
    fun allowed(url: String) = url.startsWith("https://", ignoreCase = true) ||
        (localNetwork && url.startsWith("http://", ignoreCase = true))
    val fallback = snap?.takeIf(::allowed)
    var artwork by remember(boxart, snap, localNetwork) {
        mutableStateOf(boxart?.takeIf(::allowed) ?: fallback)
    }
    val url = artwork
    var loaded by remember(url, pixels) { mutableStateOf(false) }
    Box(
        Modifier.size(CoverSize).clip(CoverShape).background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        if (!loaded) {
            Text(shortName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (url != null) {
            val request = remember(context, url, pixels, constrained) {
                ImageRequest.Builder(context)
                    .data(url)
                    .size(pixels, pixels)
                    .precision(Precision.INEXACT)
                    .allowHardware(true)
                    .crossfade(!constrained)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize(),
                onSuccess = { loaded = true },
                onError = {
                    loaded = false
                    artwork = fallback?.takeUnless { it == url }
                }
            )
        }
    }
}
