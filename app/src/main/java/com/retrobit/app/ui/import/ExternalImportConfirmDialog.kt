package com.retrobit.app.ui.`import`

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.external.CatalogShelfSyncMode
import com.retrobit.app.data.external.ExternalImportRequest
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.RequestFocusOnWindowFocus
import com.retrobit.app.ui.components.tvFocus
import java.net.URI

@Composable
fun ExternalImportConfirmDialog(
    request: ExternalImportRequest,
    busy: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onAddCloud: (() -> Unit)? = null,
    onConfirmCatalog: ((CatalogShelfSyncMode, Set<String>) -> Unit)? = null,
    hasUnlimitedCloud: Boolean = false
) {
    val context = LocalContext.current
    val padUse = LocalPadUse.current
    val source = (request as? ExternalImportRequest.CatalogFeed)?.source
    var syncMode by remember(request) { mutableStateOf(CatalogShelfSyncMode.ALL_ARCHIVE) }
    var selectedConsoles by remember(request) { mutableStateOf(emptySet<String>()) }
    val previewPack = request is ExternalImportRequest.Pack && request.manifest == null
    val supportsCloud = onAddCloud != null && (
        request is ExternalImportRequest.Rom ||
            (request is ExternalImportRequest.Pack && !previewPack && request.manifest?.items?.isNotEmpty() == true)
    )
    val items = when (request) {
        is ExternalImportRequest.Rom -> listOf(request.item)
        is ExternalImportRequest.Bios -> listOf(request.item)
        is ExternalImportRequest.Pack -> request.manifest?.entries.orEmpty()
        is ExternalImportRequest.CatalogFeed -> emptyList()
    }
    val target = when (request) {
        is ExternalImportRequest.Rom -> request.item.title?.takeIf { it.isNotBlank() } ?: request.item.filename
        is ExternalImportRequest.Bios -> request.item.filename
        is ExternalImportRequest.Pack -> request.name
        is ExternalImportRequest.CatalogFeed -> request.source.displayName
    }
    val files = items.flatMap { it.files }
    val hosts = (files.map { it.url } + listOfNotNull(source?.url, (request as? ExternalImportRequest.Pack)?.manifestUrl))
        .mapNotNull { URI(it).host }.distinct().joinToString(", ")
    val consoleNames = items.mapNotNull { ConsoleCatalog.get(it.console)?.name }.distinct().joinToString(", ")
    val primaryFocus = remember(request) { FocusRequester() }
    val padMod = if (padUse) Modifier.focusProperties { canFocus = true } else Modifier
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(stringResource(if (source == null) R.string.external_import else R.string.catalog_source),
                modifier = Modifier.semantics { heading() })
        },
        text = {
            Column(
                Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ImportDetail(
                    stringResource(if (source == null) R.string.external_import_target else R.string.catalog_source),
                    target
                )
                ImportDetail(stringResource(R.string.external_import_host), hosts)
                if (source != null) {
                    CatalogSyncOptions(syncMode) { syncMode = it }
                    if (syncMode != CatalogShelfSyncMode.NONE) {
                        CatalogConsoleOptions(selectedConsoles) { selectedConsoles = it }
                    }
                }
                if (source == null) {
                    val size = if (files.isNotEmpty() && files.all { it.size != null }) {
                        Formatter.formatFileSize(context, files.sumOf { checkNotNull(it.size) })
                    } else {
                        stringResource(R.string.external_import_unknown)
                    }
                    ImportDetail(stringResource(R.string.external_import_size), size)
                    ImportDetail(stringResource(R.string.external_import_console),
                        consoleNames.ifEmpty { stringResource(R.string.external_import_unknown) })
                    if (request is ExternalImportRequest.Pack && !previewPack) {
                        Text(stringResource(R.string.external_import_file_count, files.size))
                    }
                    if (supportsCloud) {
                        Text(
                            stringResource(R.string.cloud_play_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text(stringResource(R.string.external_import_ownership), color = MaterialTheme.colorScheme.primary)
                }
                if (supportsCloud) {
                    if (padUse) RequestFocusOnWindowFocus(primaryFocus)
                    val isSingleGame = request is ExternalImportRequest.Rom
                    val playCostTag = when {
                        !isSingleGame -> "0 MB"
                        hasUnlimitedCloud -> "∞"
                        else -> stringResource(R.string.arcade_tokens_cost, 1)
                    }
                    val saveCost = when {
                        hasUnlimitedCloud -> 0
                        request is ExternalImportRequest.Pack -> minOf(10, (request.manifest?.items?.size ?: 1).coerceAtLeast(1) * 3)
                        else -> 3
                    }
                    val saveCostTag = if (saveCost == 0) "∞" else stringResource(R.string.arcade_tokens_cost, saveCost)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onAddCloud?.invoke() },
                            enabled = !busy,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).focusRequester(primaryFocus)
                                .then(padMod).tvFocus(RoundedCornerShape(12.dp), scaleOnFocus = false)
                        ) {
                            Text(
                                "${stringResource(if (isSingleGame) R.string.external_import_cloud_play else R.string.cloud_play_add)}\n($playCostTag)",
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        OutlinedButton(
                            onClick = onConfirm,
                            enabled = !busy,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                                .then(padMod).tvFocus(RoundedCornerShape(12.dp), scaleOnFocus = false)
                        ) {
                            Text(
                                "${stringResource(R.string.external_import_save_device)}\n($saveCostTag)",
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!supportsCloud) {
                TextButton(
                    onClick = {
                        if (source != null && onConfirmCatalog != null) onConfirmCatalog(syncMode, selectedConsoles)
                        else onConfirm()
                    },
                    enabled = !busy,
                    modifier = padMod.tvFocus(scaleOnFocus = false)
                ) {
                    val action = when {
                        source != null -> syncMode.actionLabel
                        previewPack -> R.string.external_import_review_pack
                        else -> R.string.external_import_confirm
                    }
                    Text(stringResource(action))
                }
            }
        },
        dismissButton = {
            if (!supportsCloud && padUse) RequestFocusOnWindowFocus(primaryFocus)
            TextButton(
                onClick = onCancel,
                modifier = (if (!supportsCloud) Modifier.focusRequester(primaryFocus) else Modifier)
                    .then(padMod).tvFocus(scaleOnFocus = false)
            ) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun ImportDetail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

internal val CatalogShelfSyncMode.actionLabel: Int
    get() = if (this == CatalogShelfSyncMode.NONE) R.string.catalog_browse else R.string.catalog_sync_button

@Composable
internal fun CatalogConsoleOptions(selected: Set<String>, onSelect: (Set<String>) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val consoles = ConsoleCatalog.consoles
    val all = stringResource(R.string.catalog_sync_all)
    val label = if (selected.isEmpty()) all else consoles
        .filter { it.id in selected }.joinToString(", ") { it.shortName }
    Column {
        Text(stringResource(R.string.external_import_console), style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(all) },
                leadingIcon = {
                    androidx.compose.material3.Checkbox(selected.isEmpty(), onCheckedChange = null)
                },
                onClick = { onSelect(emptySet()); expanded = false }
            )
            consoles.forEach { console ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(console.shortName) },
                    leadingIcon = {
                        androidx.compose.material3.Checkbox(console.id in selected, onCheckedChange = null)
                    },
                    onClick = {
                        onSelect(if (console.id in selected) selected - console.id else selected + console.id)
                    }
                )
            }
        }
    }
}

@Composable
internal fun CatalogSyncOptions(selected: CatalogShelfSyncMode, onSelect: (CatalogShelfSyncMode) -> Unit) {
    Text(stringResource(R.string.catalog_sync_title), style = MaterialTheme.typography.labelLarge)
    listOf(
        CatalogShelfSyncMode.ALL_ARCHIVE to R.string.catalog_sync_all,
        CatalogShelfSyncMode.VERIFIED_ONLY to R.string.catalog_sync_verified,
        CatalogShelfSyncMode.NONE to R.string.catalog_sync_none
    ).forEach { (mode, label) ->
        val active = mode == selected
        val shape = RoundedCornerShape(10.dp)
        val padMod = if (LocalPadUse.current) Modifier.focusProperties { canFocus = true } else Modifier
        Surface(
            selected = active,
            onClick = { onSelect(mode) },
            shape = shape,
            color = if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().then(padMod).tvFocus(shape, scaleOnFocus = false)
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.RadioButton(selected = active, onClick = null)
                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
    if (selected != CatalogShelfSyncMode.NONE) {
        Text(stringResource(R.string.cloud_play_notice), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary)
    }
}
