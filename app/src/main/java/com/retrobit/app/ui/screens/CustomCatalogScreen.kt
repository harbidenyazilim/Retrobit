package com.retrobit.app.ui.screens

import android.content.ClipboardManager
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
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
import com.retrobit.app.data.external.CatalogShelfSyncMode
import com.retrobit.app.data.external.CustomCatalogSource
import com.retrobit.app.data.external.ExternalImportHttpException
import com.retrobit.app.data.external.ExternalImportValidator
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
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.BreakIterator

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
    var pendingRemoval by remember { mutableStateOf<CustomCatalogSource?>(null) }
    var pendingSyncSource by remember { mutableStateOf<CustomCatalogSource?>(null) }
    val syncingCatalog by vm.syncingCatalog.collectAsStateWithLifecycle()
    val arcadeWallet by vm.arcadeWallet.collectAsStateWithLifecycle()
    val onBack = {
        when {
            adding -> adding = false
            selected != null && initialSource == null -> selected = null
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
                R.string.cloud_game_added,
                R.string.catalog_sync_done,
                R.string.catalog_sync_already_added,
                R.string.catalog_sync_failed,
                R.string.catalog_sync_cancelled,
                R.string.arcade_tokens_needed,
                R.string.arcade_purchase_success_tokens,
                R.string.arcade_purchase_success_pass,
                R.string.arcade_purchase_success_supporter_bonus,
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
                    ArcadeWalletPill(
                        wallet = arcadeWallet,
                        onClick = vm::openArcadeShop,
                        compact = true
                    )
                    if (!adding && selected != null) {
                        OutlinedButton(
                            onClick = { pendingSyncSource = selected },
                            enabled = !syncingCatalog,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp).catalogControl(scaleOnFocus = !constrained)
                        ) {
                            Text(
                                stringResource(R.string.catalog_sync_button),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                    TextButton(onClick = onBack, modifier = Modifier.focusRequester(closeFocus)
                        .focusProperties {
                            down = if (!adding && selected != null) searchFieldFocus else FocusRequester.Default
                        }
                        .catalogControl(scaleOnFocus = !constrained)) {
                        Text(stringResource(if (adding || (selected != null && initialSource == null)) R.string.catalog_back else R.string.catalog_close))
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
                                            onClick = { pendingRemoval = entry },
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
    pendingSyncSource?.let { syncSource ->
        val verifiedFocus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { pendingSyncSource = null },
            title = { Text(stringResource(R.string.catalog_sync_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(syncSource.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.cloud_play_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (LocalPadUse.current) RequestFocusOnWindowFocus(verifiedFocus)
                    Button(
                        onClick = {
                            pendingSyncSource = null
                            vm.syncCatalogToShelf(syncSource, CatalogShelfSyncMode.VERIFIED_ONLY)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().focusRequester(verifiedFocus)
                            .catalogControl(RoundedCornerShape(10.dp), scaleOnFocus = false)
                    ) { Text(stringResource(R.string.catalog_sync_verified)) }
                    OutlinedButton(
                        onClick = {
                            pendingSyncSource = null
                            vm.syncCatalogToShelf(syncSource, CatalogShelfSyncMode.ALL_ARCHIVE)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                            .catalogControl(RoundedCornerShape(10.dp), scaleOnFocus = false)
                    ) { Text(stringResource(R.string.catalog_sync_all)) }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { pendingSyncSource = null },
                    modifier = Modifier.catalogControl(scaleOnFocus = false)
                ) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    pendingRemoval?.let { source ->
        val cancelFocus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(stringResource(R.string.catalog_remove)) },
            text = { Text(source.displayName) },
            dismissButton = {
                if (LocalPadUse.current) RequestFocusOnWindowFocus(cancelFocus)
                TextButton(onClick = { pendingRemoval = null },
                    modifier = Modifier.focusRequester(cancelFocus).catalogControl(scaleOnFocus = !constrained)) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRemoval = null
                    vm.removeCustomCatalogSource(source)
                }, modifier = Modifier.catalogControl(scaleOnFocus = !constrained)) {
                    Text(stringResource(R.string.catalog_remove))
                }
            }
        )
    }
}

@Composable
private fun CatalogProgress(vm: AppViewModel) {
    val preparing by vm.preparingExternalImport.collectAsStateWithLifecycle()
    val progress by vm.externalImportProgress.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val syncProgress by vm.catalogSyncProgress.collectAsStateWithLifecycle()
    val syncing by vm.syncingCatalog.collectAsStateWithLifecycle()
    if (preparing) LinearProgressIndicator(Modifier.fillMaxWidth())
    syncProgress?.let { sync ->
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (sync.total > 0) stringResource(R.string.catalog_sync_progress, sync.fetchedSoFar, sync.total)
                else stringResource(R.string.catalog_sync_title),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (syncing) {
                TextButton(
                    onClick = vm::cancelCatalogSync,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.catalogControl(scaleOnFocus = false)
                ) {
                    Text(stringResource(R.string.cancel), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (sync.total > 0) {
            LinearProgressIndicator(
                progress = { (sync.fetchedSoFar.toFloat() / sync.total.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    progress?.let {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.catalog_progress, it.completedItems, it.totalItems, it.filename),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (importing) {
                TextButton(
                    onClick = vm::cancelImport,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.catalogControl(scaleOnFocus = false)
                ) {
                    Text(stringResource(R.string.cancel), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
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
    val context = LocalContext.current
    var url by remember { mutableStateOf(TextFieldValue()) }
    var name by remember { mutableStateOf(TextFieldValue()) }
    var syncMode by remember { mutableStateOf(CatalogShelfSyncMode.VERIFIED_ONLY) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val urlFocus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    val clearFocus = remember { FocusRequester() }
    // Auto-paste a copied catalog address when opening the add-source form.
    LaunchedEffect(Unit) {
        if (url.text.isEmpty()) {
            val clip = runCatching {
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
            }.getOrNull()
            if (!clip.isNullOrBlank() && (clip.startsWith("http://", true) ||
                    clip.startsWith("https://", true) || BareCatalogHost.containsMatchIn(clip))) {
                url = TextFieldValue(clip, TextRange(clip.length))
            }
        }
    }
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
                    val current = vm.settings.value
                    val validatedUrl = ExternalImportValidator(current.allowExternalLocalNetwork).validateUrl(normalized)
                    val savedName = name.text.ifBlank {
                        current.customCatalogSources.firstOrNull { it.url == validatedUrl }?.name.orEmpty()
                    }
                    val saved = vm.addCustomCatalogSource(validatedUrl, savedName)
                    if (syncMode != CatalogShelfSyncMode.NONE) {
                        vm.syncCatalogToShelf(saved, syncMode)
                    }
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
    val clearFields: () -> Unit = {
        url = TextFieldValue()
        name = TextFieldValue()
        errorRes = null
        runCatching { urlFocus.requestFocus() }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = url,
            onValueChange = updateUrl,
            label = { Text(stringResource(R.string.catalog_url)) },
            placeholder = { Text(stringResource(R.string.catalog_url_placeholder)) },
            singleLine = true,
            isError = errorRes != null,
            supportingText = errorRes?.let { resId -> { Text(stringResource(resId)) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { nameFocus.requestFocus() }),
            modifier = Modifier.fillMaxWidth().focusRequester(urlFocus).catalogField({ url }, updateUrl, down = nameFocus)
        )
        OutlinedTextField(
            value = name,
            onValueChange = updateName,
            label = { Text(stringResource(R.string.catalog_name_optional)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth().focusRequester(nameFocus)
                .catalogField(
                    { name },
                    updateName,
                    down = if (url.text.isNotBlank() && !saving) submitFocus else clearFocus
                )
        )
        Text(
            stringResource(R.string.catalog_sync_title),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 4.dp)
        )
        listOf(
            CatalogShelfSyncMode.VERIFIED_ONLY to R.string.catalog_sync_verified,
            CatalogShelfSyncMode.ALL_ARCHIVE to R.string.catalog_sync_all,
            CatalogShelfSyncMode.NONE to R.string.catalog_sync_none
        ).forEach { (mode, labelRes) ->
            val selectedMode = syncMode == mode
            Surface(
                selected = selectedMode,
                onClick = { syncMode = mode },
                shape = RoundedCornerShape(10.dp),
                color = if (selectedMode) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    if (selectedMode) 1.5.dp else 1.dp,
                    if (selectedMode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
                    .catalogControl(RoundedCornerShape(10.dp), scaleOnFocus = false)
            ) {
                Text(
                    stringResource(labelRes),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (selectedMode) FontWeight.Bold else FontWeight.Normal,
                    color = if (selectedMode) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }
        if (syncMode != CatalogShelfSyncMode.NONE) {
            Text(
                stringResource(R.string.cloud_play_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                enabled = url.text.isNotBlank() && !saving,
                onClick = submit,
                modifier = Modifier.focusRequester(submitFocus).catalogControl(scaleOnFocus = !constrained)
            ) { Text(stringResource(R.string.catalog_add)) }
            OutlinedButton(
                enabled = (url.text.isNotEmpty() || name.text.isNotEmpty()) && !saving,
                onClick = clearFields,
                modifier = Modifier.focusRequester(clearFocus).catalogControl(scaleOnFocus = !constrained)
            ) { Text(stringResource(R.string.catalog_clear)) }
        }
    }
}

private val BareCatalogHost = Regex("""^[\w.-]+\.[\w.-]+(?::\d+)?(?:[/?#]|$)""")

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Modifier.catalogField(
    value: () -> TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    rightAtEnd: Boolean = false,
    down: FocusRequester? = null
): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val padUse = LocalPadUse.current
    fun KeyEvent.hasModifiers() = isCtrlPressed || isAltPressed || isMetaPressed || isShiftPressed
    fun leaveField(event: KeyEvent): Boolean {
        if (!padUse || down == null || down == FocusRequester.Default || down == FocusRequester.Cancel ||
            event.key != Key.DirectionDown || event.type != KeyEventType.KeyDown || event.hasModifiers()) return false
        keyboard?.hide()
        runCatching { down.requestFocus() }
        return true
    }
    return onPreInterceptKeyBeforeSoftKeyboard(::leaveField).onPreviewKeyEvent { event ->
        if (event.hasModifiers()) return@onPreviewKeyEvent false
        if (event.key == Key.Backspace || event.key == Key.Delete) {
            // Apply hardware deletes to the current selection before the text field's IME key handling.
            if (event.type == KeyEventType.KeyDown) {
                val current = value()
                val edited = current.deleteCharacter(backward = event.key == Key.Backspace)
                if (edited != current) onValueChange(edited)
            }
            return@onPreviewKeyEvent true
        }
        if (leaveField(event)) return@onPreviewKeyEvent true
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

internal fun TextFieldValue.deleteCharacter(backward: Boolean): TextFieldValue {
    var start = selection.min.coerceIn(0, text.length)
    var end = selection.max.coerceIn(0, text.length)
    if (start == end) {
        if ((backward && start == 0) || (!backward && end == text.length)) return this
        val boundaries = BreakIterator.getCharacterInstance()
        boundaries.setText(text)
        if (backward) {
            val prev = boundaries.preceding(start)
            start = if (prev == BreakIterator.DONE) (start - 1).coerceAtLeast(0) else prev
            if (end < text.length && !boundaries.isBoundary(end)) end = boundaries.following(end)
        } else {
            val next = boundaries.following(end)
            end = if (next == BreakIterator.DONE) (end + 1).coerceAtMost(text.length) else next
            if (start > 0 && !boundaries.isBoundary(start)) start = boundaries.preceding(start)
        }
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

private data class CatalogLoadError(val label: Int, val detail: String? = null)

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
    var loadError by remember(source, console, query, localNetwork) { mutableStateOf<CatalogLoadError?>(null) }
    var footerFocused by remember { mutableStateOf(false) }
    val searchButtonFocus = remember { FocusRequester() }
    val searchInputFocus = remember { FocusRequester() }
    val tabsFocus = remember { FocusRequester() }
    val filtersFocus = remember { FocusRequester() }
    val footerFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val padUse = LocalPadUse.current
    var searchEditing by remember(source) { mutableStateOf(false) }
    var bulkMode by remember(source) { mutableStateOf(false) }
    val selectedBulk = remember(source) { mutableStateMapOf<String, OpenCatalogItem>() }
    val search = {
        query = input.text.trim()
        searchEditing = false
        keyboard?.hide()
        Unit
    }
    // Key LazyGridState per category/filter so switching categories never anchors to the "footer"
    // item while new rows load and always lands cleanly at the top of the ROM list.
    val grid = remember(source, console, query, section, localNetwork) { LazyGridState() }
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
            if (offset == 0) {
                grid.scrollToItem(0)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ExternalImportValidationException) {
            loadError = CatalogLoadError(error.messageResId)
        } catch (error: Exception) {
            val detail = when (error) {
                is ExternalImportHttpException -> "HTTP ${error.status}"
                is UnknownHostException, is ConnectException, is SocketTimeoutException -> error.localizedMessage
                else -> null
            }
            loadError = CatalogLoadError(R.string.catalog_load_failed, detail?.lineSequence()?.firstOrNull()?.take(140))
        } finally {
            loading = false
        }
    }
    val rowCount = when (section) {
        CatalogSection.ITEMS -> games.rows.size
        CatalogSection.PACKS -> packs.rows.size
        CatalogSection.BIOS -> bios.rows.size
    }
    val hasFooterAction = loadError != null || nextOffset != null
    var focusFooter by remember(source, console, query, section, localNetwork) { mutableStateOf(false) }
    LaunchedEffect(focusFooter, rowCount, hasFooterAction) {
        if (!focusFooter || !hasFooterAction) return@LaunchedEffect
        if (grid.layoutInfo.visibleItemsInfo.none { it.key == "footer" }) {
            grid.scrollToItem(rowCount)
            withFrameNanos { }
        }
        if (grid.layoutInfo.visibleItemsInfo.any { it.key == "footer" }) footerFocus.requestFocus()
        focusFooter = false
    }
    fun cardFocus(index: Int): Modifier {
        val lastRow = (rowCount - 1) / columns
        if (!hasFooterAction || index / columns != lastRow) return Modifier
        return Modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || event.key != Key.DirectionDown) return@onPreviewKeyEvent false
            focusFooter = true
            true
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val searchDown = if (wide) {
            if (choices.rows.isEmpty()) FocusRequester.Default else filtersFocus
        } else tabsFocus
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (padUse && !searchEditing) {
                Surface(
                    onClick = { searchEditing = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1f).height(36.dp)
                        .focusRequester(searchFieldFocus)
                        .focusProperties {
                            up = closeFocus
                            down = searchDown
                            right = searchButtonFocus
                        }
                        .catalogControl(RoundedCornerShape(10.dp), scaleOnFocus = false)
                ) {
                    Box(
                        Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            input.text.ifEmpty { stringResource(R.string.catalog_search) },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (input.text.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                var fieldFocusedOnce by remember(searchEditing) { mutableStateOf(false) }
                if (padUse && searchEditing) {
                    LaunchedEffect(searchEditing) {
                        withFrameNanos { }
                        runCatching { searchInputFocus.requestFocus() }
                        keyboard?.show()
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        if (searchEditing) 1.5.dp else 1.dp,
                        if (searchEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Box(
                        Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (input.text.isEmpty()) {
                            Text(
                                stringResource(R.string.catalog_search),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { search() }),
                            modifier = Modifier.fillMaxWidth()
                                .focusRequester(if (padUse) searchInputFocus else searchFieldFocus)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        fieldFocusedOnce = true
                                    } else if (padUse && searchEditing && fieldFocusedOnce) {
                                        searchEditing = false
                                        keyboard?.hide()
                                    }
                                }
                                .onPreviewKeyEvent { event ->
                                    if (padUse && searchEditing && event.type == KeyEventType.KeyDown &&
                                        (event.key == Key.Back || event.key == Key.Escape)) {
                                        searchEditing = false
                                        keyboard?.hide()
                                        true
                                    } else false
                                }
                                .focusProperties {
                                    up = closeFocus
                                    down = searchDown
                                    right = searchButtonFocus
                                }
                                .catalogField(
                                    { input },
                                    { input = it },
                                    rightAtEnd = true,
                                    down = searchDown.takeUnless { it == FocusRequester.Default }
                                )
                        )
                    }
                }
            }
            TextButton(
                onClick = search,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp).focusRequester(searchButtonFocus)
                    .focusProperties {
                        up = closeFocus
                        left = searchFieldFocus
                        right = if (wide) tabsFocus else FocusRequester.Default
                        down = searchDown
                    }
                    .catalogControl(scaleOnFocus = !constrained)
            ) {
                Text(stringResource(R.string.catalog_search), style = MaterialTheme.typography.labelMedium)
            }
            if (wide) {
                CatalogTabs(
                    selected = section,
                    constrained = constrained,
                    selectedTabFocus = tabsFocus,
                    upFocus = closeFocus,
                    leftFocus = searchButtonFocus,
                    downFocus = if (choices.rows.isEmpty()) FocusRequester.Default else filtersFocus,
                    modifier = Modifier.weight(0.95f)
                ) { section = it }
            }
        }
        if (!wide) {
            CatalogTabs(
                selected = section,
                constrained = constrained,
                selectedTabFocus = tabsFocus,
                upFocus = searchButtonFocus,
                leftFocus = FocusRequester.Default,
                downFocus = if (choices.rows.isEmpty()) FocusRequester.Default else filtersFocus,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            ) { section = it }
        }
        if (choices.rows.isNotEmpty() || section == CatalogSection.ITEMS) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().focusRequester(filtersFocus).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp)
            ) {
                if (section == CatalogSection.ITEMS) {
                    item("bulk_toggle", contentType = "filter") {
                        CatalogFilterPill(
                            label = stringResource(if (bulkMode) R.string.catalog_bulk_cancel else R.string.catalog_bulk_select),
                            selected = bulkMode,
                            constrained = constrained,
                            upFocus = tabsFocus,
                            onClick = {
                                bulkMode = !bulkMode
                                if (!bulkMode) selectedBulk.clear()
                            }
                        )
                    }
                }
                if (choices.rows.isNotEmpty()) {
                    item("all", contentType = "filter") {
                        CatalogFilterPill(
                            label = stringResource(R.string.catalog_all_consoles),
                            selected = console == null,
                            constrained = constrained,
                            upFocus = tabsFocus,
                            onClick = { console = null }
                        )
                    }
                    items(choices.rows, key = { it }, contentType = { "filter" }) { id ->
                        CatalogFilterPill(
                            label = ConsoleCatalog.get(id)?.shortName.orEmpty(),
                            selected = id == console,
                            constrained = constrained,
                            upFocus = tabsFocus,
                            onClick = { console = id }
                        )
                    }
                }
            }
        }
        if (rowCount == 0 && (loading || loadError != null)) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    loadError?.let { error ->
                        val summary = stringResource(error.label)
                        Text(
                            listOfNotNull(summary, error.detail).joinToString(" "),
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = {
                                loading = true
                                attempt++
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("catalog_retry")
                                .catalogControl(scaleOnFocus = false)
                        ) { Text(stringResource(R.string.catalog_retry)) }
                    }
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
                CatalogSection.ITEMS -> itemsIndexed(games.rows, key = { _, it -> "item:${it.id}" },
                    contentType = { _, _ -> "game" }) { index, item ->
                    val isSelected = bulkMode && selectedBulk.containsKey(item.id)
                    CatalogCard(
                        title = item.title,
                        consoleId = item.console,
                        size = item.size,
                        constrained = constrained,
                        modifier = cardFocus(index),
                        game = item,
                        localNetwork = localNetwork,
                        selected = isSelected,
                        detail = remember(item.year, item.region) {
                            listOfNotNull(item.year?.toString(), item.region?.takeIf(String::isNotBlank)).joinToString(" · ")
                        }
                    ) {
                        if (bulkMode) {
                            if (selectedBulk.containsKey(item.id)) selectedBulk.remove(item.id)
                            else selectedBulk[item.id] = item
                        } else {
                            vm.requestCatalogItem(
                                item.toPackItem(),
                                catalogUrl = source.url,
                                catalogBios = bios.rows.map(OpenCatalogBios::toPackItem)
                            )
                        }
                    }
                }
                CatalogSection.PACKS -> itemsIndexed(packs.rows, key = { _, it -> "pack:${it.id}" },
                    contentType = { _, _ -> "pack" }) { index, pack ->
                    CatalogCard(
                        title = pack.name, size = pack.size, constrained = constrained,
                        modifier = cardFocus(index),
                        badge = pluralStringResource(R.plurals.games_plural, pack.count, pack.count)
                    ) { vm.requestCatalogPack(source, pack) }
                }
                CatalogSection.BIOS -> itemsIndexed(bios.rows, key = { _, it -> "bios:${it.id}" },
                    contentType = { _, _ -> "bios" }) { index, entry ->
                    CatalogCard(
                        title = entry.title ?: entry.filename,
                        consoleId = entry.console,
                        size = entry.size,
                        constrained = constrained,
                        modifier = cardFocus(index),
                        detail = entry.filename.takeIf { entry.title != null && entry.title != it },
                        badge = if (entry.required) stringResource(R.string.catalog_required) else null
                    ) { vm.requestCatalogItem(entry.toPackItem()) }
                }
            }
            if (!loading && !hasFooterAction && rowCount == 0) {
                item("empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    Text(stringResource(R.string.catalog_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (rowCount > 0 && (loading || loadError != null || nextOffset != null)) {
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
                                    .focusRequester(footerFocus)
                                    .testTag(if (error != null) "catalog_retry" else "catalog_load_more")
                                    .onFocusChanged { footerFocused = it.isFocused }
                                    .catalogControl(scaleOnFocus = false)
                            ) { Text(stringResource(if (error != null) R.string.catalog_retry else R.string.catalog_load_more)) }
                        }
                        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (error != null) {
                            val summary = stringResource(error.label)
                            Text(listOfNotNull(summary, error.detail).joinToString(" "),
                                color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        if (bulkMode && section == CatalogSection.ITEMS) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        val picked = selectedBulk.values.map(OpenCatalogItem::toPackItem)
                        if (picked.isNotEmpty()) {
                            vm.addCloudItemsBulk(
                                items = picked,
                                catalogUrl = source.url,
                                catalogBios = bios.rows.map(OpenCatalogBios::toPackItem)
                            )
                            selectedBulk.clear()
                            bulkMode = false
                        }
                    },
                    enabled = selectedBulk.isNotEmpty(),
                    modifier = Modifier.weight(1f).catalogControl(scaleOnFocus = false)
                ) {
                    Text(stringResource(R.string.catalog_bulk_add, selectedBulk.size))
                }
                OutlinedButton(
                    onClick = {
                        selectedBulk.clear()
                        bulkMode = false
                    },
                    modifier = Modifier.catalogControl(scaleOnFocus = false)
                ) {
                    Text(stringResource(R.string.catalog_bulk_cancel))
                }
            }
        }
    }
}

@Composable
private fun CatalogFilterPill(
    label: String,
    selected: Boolean,
    constrained: Boolean,
    upFocus: FocusRequester,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Surface(
        selected = selected,
        onClick = onClick,
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .focusProperties { up = upFocus }
            .semantics { role = Role.Tab }
            .catalogControl(shape, scaleOnFocus = !constrained)
    ) {
        Box(Modifier.heightIn(min = 28.dp).padding(horizontal = 10.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun CatalogTabs(
    selected: CatalogSection,
    constrained: Boolean,
    selectedTabFocus: FocusRequester,
    upFocus: FocusRequester,
    leftFocus: FocusRequester,
    downFocus: FocusRequester,
    modifier: Modifier = Modifier,
    onSelect: (CatalogSection) -> Unit
) {
    val shape = MaterialTheme.shapes.small
    Row(modifier.selectableGroup().focusGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CatalogSection.entries.forEachIndexed { idx, section ->
            val active = selected == section
            val initialFocus = if (active) Modifier.focusRequester(selectedTabFocus) else Modifier
            Surface(
                selected = active,
                onClick = { onSelect(section) },
                shape = shape,
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                modifier = initialFocus.weight(1f)
                    .focusProperties {
                        up = upFocus
                        if (idx == 0 && leftFocus != FocusRequester.Default) left = leftFocus
                        down = downFocus
                    }
                    .semantics { role = Role.Tab }
                    .catalogControl(shape, scaleOnFocus = !constrained)
            ) {
                Box(Modifier.heightIn(min = 32.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(section.label), style = MaterialTheme.typography.labelMedium,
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
    modifier: Modifier = Modifier,
    consoleId: String? = null,
    game: OpenCatalogItem? = null,
    localNetwork: Boolean = false,
    selected: Boolean = false,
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
        modifier = modifier.fillMaxWidth().catalogControl(shape, scaleOnFocus = !constrained),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            Modifier.padding(12.dp).heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (game != null) {
                CatalogCover(
                    boxart = game.boxart,
                    snap = game.snap,
                    title = game.title,
                    consoleId = game.console,
                    shortName = console?.shortName ?: game.console,
                    accent = accent,
                    constrained = constrained,
                    localNetwork = localNetwork
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!detail.isNullOrBlank()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (selected) CatalogPill("✓", MaterialTheme.colorScheme.primary)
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

private val LibretroSystemRepo = mapOf(
    "nes" to "Nintendo_-_Nintendo_Entertainment_System",
    "snes" to "Nintendo_-_Super_Nintendo_Entertainment_System",
    "n64" to "Nintendo_-_Nintendo_64",
    "gb" to "Nintendo_-_Game_Boy",
    "gba" to "Nintendo_-_Game_Boy_Advance",
    "genesis" to "Sega_-_Mega_Drive_-_Genesis",
    "ps1" to "Sony_-_PlayStation",
    "psp" to "Sony_-_PlayStation_Portable",
    "neogeo" to "SNK_-_Neo_Geo"
)

private fun normalizeCoverUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return trimmed
        .replace(" ", "%20")
        .replace("(", "%28")
        .replace(")", "%29")
}

private fun libretroFallbackUrls(title: String, consoleId: String): List<String> {
    val repo = LibretroSystemRepo[consoleId] ?: return emptyList()
    val cleanTitle = title
        .replace(Regex("\\s*\\([^)]*\\)"), "")
        .replace(Regex("\\s*\\[[^]]*]"), "")
        .replace(Regex("[&*/:`<>?\\\\|\"]"), "_")
        .trim()
    if (cleanTitle.isBlank()) return emptyList()
    val base = "https://raw.githubusercontent.com/libretro-thumbnails/$repo/master/Named_Boxarts/"
    val encoded = android.net.Uri.encode(cleanTitle)
    return listOf(
        "$base$encoded%20%28USA%29.png",
        "$base$encoded%20%28World%29.png",
        "$base$encoded%20%28Europe%29.png"
    )
}

@Composable
private fun CatalogCover(
    boxart: String?,
    snap: String?,
    title: String,
    consoleId: String,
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
    val candidates = remember(boxart, snap, title, consoleId, localNetwork) {
        buildList {
            normalizeCoverUrl(boxart)?.takeIf(::allowed)?.let(::add)
            normalizeCoverUrl(snap)?.takeIf(::allowed)?.let(::add)
            libretroFallbackUrls(title, consoleId).forEach { if (allowed(it)) add(it) }
        }.distinct()
    }
    var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
    val url = candidates.getOrNull(candidateIndex)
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
                    .addHeader("User-Agent", "Retrobit/1.0")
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
                    if (candidateIndex + 1 < candidates.size) {
                        candidateIndex++
                    }
                }
            )
        }
    }
}
