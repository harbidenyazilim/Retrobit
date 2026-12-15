package com.retrobit.app.ui.`import`

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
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
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val source = (request as? ExternalImportRequest.CatalogFeed)?.source
    val previewPack = request is ExternalImportRequest.Pack && request.manifest == null
    val items = when (request) {
        is ExternalImportRequest.Rom -> listOf(request.item)
        is ExternalImportRequest.Bios -> listOf(request.item)
        is ExternalImportRequest.Pack -> request.manifest?.entries.orEmpty()
        is ExternalImportRequest.CatalogFeed -> emptyList()
    }
    val target = when (request) {
        is ExternalImportRequest.Rom -> request.item.filename
        is ExternalImportRequest.Bios -> request.item.filename
        is ExternalImportRequest.Pack -> request.name
        is ExternalImportRequest.CatalogFeed -> request.source.displayName
    }
    val files = items.flatMap { it.files }
    val hosts = (files.map { it.url } + listOfNotNull(source?.url, (request as? ExternalImportRequest.Pack)?.manifestUrl))
        .mapNotNull { URI(it).host }.distinct().joinToString(", ")
    val consoleNames = items.mapNotNull { ConsoleCatalog.get(it.console)?.name }.distinct().joinToString(", ")
    val cancelFocus = remember(request) { FocusRequester() }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(if (source == null) R.string.external_import else R.string.catalog_source)) },
        text = {
            Column(
                Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ImportDetail(
                    stringResource(if (source == null) R.string.external_import_target else R.string.catalog_source),
                    target
                )
                ImportDetail(stringResource(R.string.external_import_host), hosts)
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
                    Text(stringResource(R.string.external_import_ownership), color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy, modifier = Modifier.tvFocus(scaleOnFocus = false)) {
                val action = when {
                    source != null -> R.string.catalog_add
                    previewPack -> R.string.external_import_review_pack
                    else -> R.string.external_import_confirm
                }
                Text(stringResource(action))
            }
        },
        dismissButton = {
            if (LocalPadUse.current) RequestFocusOnWindowFocus(cancelFocus)
            TextButton(
                onClick = onCancel,
                modifier = Modifier.focusRequester(cancelFocus).tvFocus(scaleOnFocus = false)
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
