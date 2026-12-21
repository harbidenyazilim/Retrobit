package com.retrobit.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.retrobit.app.ui.components.ConsoleIcon
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.ui.components.EmptyState
import com.retrobit.app.ui.components.GameCover
import com.retrobit.app.ui.components.RetroPanel
import com.retrobit.app.ui.components.ScreenHeader
import com.retrobit.app.ui.components.toast
import com.retrobit.app.ui.components.tvFocus
import kotlinx.coroutines.launch
import java.text.Collator

/**
 * One place for the games whose artwork never arrived, plus the custom images the user set.
 * Retrying is free; picking or removing an image is mirrored from the detail screen's
 * supporter gate.
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun CoverManagerScreen(
    vm: AppViewModel,
    isTr: Boolean,
    onBack: () -> Unit
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val covers by vm.coverUrls.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val appLocale = LocalConfiguration.current.locales[0]
    val collator = remember(appLocale) {
        Collator.getInstance(appLocale).apply { strength = Collator.PRIMARY }
    }

    val custom = settings.customCovers
    val missing = remember(library, settings, covers, collator) {
        library.filter { vm.isMissingCover(it, settings, covers) }
            .sortedWith { a, b -> collator.compare(a.title, b.title) }
    }
    val customRows = remember(library, custom, covers, collator) {
        library.filter { game -> custom[game.id] != null && !vm.isMissingCover(game, settings, covers) }
            .sortedWith { a, b -> collator.compare(a.title, b.title) }
    }
    val pending = remember(library, settings, covers) {
        library.count {
            vm.isMissingCover(it, settings, covers) && !covers.containsKey("lib:${it.id}")
        }
    }
    val scanTime = coverScanLabel(vm)
    val covered = (library.size - missing.size).coerceAtLeast(0)
    var consoleFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val cloudGames = remember(library) { library.filter { it.isCloudRom && !it.coverUrl.isNullOrBlank() } }
    val filterConsoles = remember(missing, customRows, cloudGames) {
        val ids = (missing.map { it.consoleId } + customRows.map { it.consoleId } + cloudGames.map { it.consoleId }).toSet()
        ConsoleCatalog.consoles.filter { it.id in ids }
    }
    LaunchedEffect(consoleFilter, filterConsoles) {
        if (consoleFilter != null && filterConsoles.none { it.id == consoleFilter }) {
            consoleFilter = null
        }
    }
    val shownMissing = remember(missing, consoleFilter) {
        if (consoleFilter == null) missing else missing.filter { it.consoleId == consoleFilter }
    }
    val shownCustom = remember(customRows, consoleFilter) {
        if (consoleFilter == null) customRows else customRows.filter { it.consoleId == consoleFilter }
    }

    var selected by remember { mutableStateOf<LibraryGame?>(null) }
    var webSearchFor by remember { mutableStateOf<LibraryGame?>(null) }
    var pickedFor by remember { mutableStateOf<String?>(null) }
    var retryingAll by remember { mutableStateOf(false) }
    var retriedCount by remember { mutableIntStateOf(0) }
    var retryTotal by remember { mutableIntStateOf(0) }
    val audited = remember { mutableSetOf<String>() }
    var auditOffset by remember { mutableIntStateOf(0) }
    val auditBatch = remember(cloudGames, consoleFilter, auditOffset) {
        cloudGames.asSequence().filter { (consoleFilter == null || it.consoleId == consoleFilter) && it.id !in audited }
            .take(36).toList()
    }

    LaunchedEffect(Unit) {
        vm.hydrateKnownCovers()
        vm.prefetchCovers()
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = pickedFor
        pickedFor = null
        if (uri != null && id != null) {
            vm.setCustomCover(id, uri)
            selected = null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        item {
            ScreenHeader(
                title = stringResource(R.string.cover_manager_title),
                subtitle = listOfNotNull(stringResource(R.string.cover_manager_summary, covered, library.size), scanTime).joinToString(" · "),
                onBack = onBack
            )
        }

        if (library.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Collections,
                    title = stringResource(R.string.cover_manager_title),
                    description = stringResource(R.string.cover_manager_empty_library)
                )
            }
        } else {
            item {
                RetroPanel(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        OutlinedButton(
                            onClick = {
                                val targets = missing.toList()
                                if (targets.isEmpty()) return@OutlinedButton
                                retryTotal = targets.size
                                retriedCount = 0
                                retryingAll = true
                                scope.launch {
                                    try {
                                        for (game in targets) {
                                            vm.retryCover(game)
                                            retriedCount += 1
                                        }
                                    } finally {
                                        retryingAll = false
                                    }
                                }
                            },
                            enabled = missing.isNotEmpty() && !retryingAll,
                            modifier = Modifier.tvFocus(RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.cover_manager_retry_all),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        if (cloudGames.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    retryTotal = auditBatch.size
                                    retriedCount = 0
                                    retryingAll = true
                                    scope.launch {
                                        try {
                                            for (game in auditBatch) {
                                                if (!vm.auditCloudCover(game)) break
                                                audited += game.id
                                                retriedCount++
                                            }
                                        } finally {
                                            auditOffset++
                                            retryingAll = false
                                        }
                                    }
                                },
                                enabled = auditBatch.isNotEmpty() && !retryingAll,
                                modifier = Modifier.tvFocus(RoundedCornerShape(12.dp))
                            ) {
                                Text(stringResource(R.string.cover_manager_check_cloud))
                            }
                        }
                        if (retryingAll) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(
                                        R.string.cover_manager_retry_progress,
                                        retriedCount.coerceAtMost(retryTotal),
                                        retryTotal
                                    ),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        } else if (pending > 0) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.cover_manager_scanning, pending),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.cover_manager_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (filterConsoles.isNotEmpty()) {
                stickyHeader(key = "console_filters") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "all") {
                            FilterChip(
                                selected = consoleFilter == null,
                                onClick = { consoleFilter = null },
                                modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                                leadingIcon = if (consoleFilter == null) {
                                    { Icon(Icons.Rounded.Check, null, Modifier.size(15.dp)) }
                                } else null,
                                label = { Text("${stringResource(R.string.cover_filter_all)} (${missing.size})") }
                            )
                        }
                        items(filterConsoles, key = { it.id }) { console ->
                            val count = missing.count { it.consoleId == console.id }
                            FilterChip(
                                selected = consoleFilter == console.id,
                                onClick = { consoleFilter = console.id },
                                modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                                leadingIcon = {
                                    ConsoleIcon(console.id, LocalContentColor.current, Modifier.size(15.dp))
                                },
                                label = { Text("${console.shortName} ($count)") }
                            )
                        }
                    }
                }
            }

            if (missing.isEmpty() && customRows.isEmpty() && pending == 0) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.CheckCircle,
                        title = stringResource(R.string.cover_manager_all_covered),
                        description = stringResource(R.string.cover_manager_all_covered_desc)
                    )
                }
            }

            if (shownMissing.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.cover_manager_missing), shownMissing.size) }
                items(shownMissing, key = { "m:${it.id}" }) { game ->
                    val checked = covers.containsKey("lib:${game.id}")
                    CoverRow(
                        game = game,
                        isTr = isTr,
                        badge = stringResource(
                            if (checked) R.string.cover_manager_badge_missing
                            else R.string.cover_manager_searching
                        ),
                        badgeColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        coverUrl = null,
                        onClick = { selected = game }
                    )
                }
            }

            if (shownCustom.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.cover_manager_custom), shownCustom.size) }
                items(shownCustom, key = { "c:${it.id}" }) { game ->
                    CoverRow(
                        game = game,
                        isTr = isTr,
                        badge = stringResource(R.string.cover_manager_badge_custom),
                        badgeColor = MaterialTheme.colorScheme.primary,
                        coverUrl = custom[game.id],
                        onClick = { selected = game }
                    )
                }
            }
        }
    }

    val target = selected
    if (target != null) {
        CoverActionsDialog(
            game = target,
            isTr = isTr,
            customPath = custom[target.id],
            onDismiss = { selected = null },
            onRetry = { vm.retryCover(target) },
            onPick = {
                pickedFor = target.id
                runCatching { pickImage.launch("image/*") }
                    .onFailure { toast(context, R.string.file_picker_missing) }
            },
            onSearchWeb = {
                selected = null
                webSearchFor = target
            },
            onRemove = { vm.replaceCustomCoverWithLookup(target) }
        )
    }

    webSearchFor?.let { game ->
        CoverWebSearchDialog(
            vm = vm,
            game = game,
            onDismiss = { webSearchFor = null }
        )
    }
}

@Composable
private fun SectionLabel(text: String, count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CoverRow(
    game: LibraryGame,
    isTr: Boolean,
    badge: String,
    badgeColor: Color,
    coverUrl: String?,
    onClick: () -> Unit
) {
    val console = ConsoleCatalog.get(game.consoleId)
    val shape = RoundedCornerShape(14.dp)
    val file = game.fileName.ifBlank { game.filePath.substringAfterLast('/') }
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(shape)
            .background(
                if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
            )
            .onFocusChanged { focused = it.isFocused }
            .tvFocus(shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GameCover(
            url = coverUrl,
            title = game.title,
            console = console,
            modifier = Modifier.width(52.dp).height(72.dp),
            corner = 8.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                game.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${console?.localizedName(isTr) ?: game.consoleId} · $file",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = badgeColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.32f))
        ) {
            Text(
                badge,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun CoverActionsDialog(
    game: LibraryGame,
    isTr: Boolean,
    customPath: String?,
    onDismiss: () -> Unit,
    onRetry: suspend () -> Boolean,
    onPick: () -> Unit,
    onSearchWeb: () -> Unit,
    onRemove: suspend () -> Boolean
) {
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    var searching by remember(game.id) { mutableStateOf(false) }
    var found by remember(game.id) { mutableStateOf<Boolean?>(null) }
    val console = ConsoleCatalog.get(game.consoleId)

    LaunchedEffect(game.id) {
        withFrameNanos { }
        runCatching { firstFocus.requestFocus() }
    }
    // Searching hides the action rows for a moment; bring focus back when they return.
    LaunchedEffect(searching) {
        if (!searching) {
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BindPhonePadDialog(onDismiss = onDismiss)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
        RetroPanel(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp)) {
            Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState())) {
                Text(
                    game.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    console?.localizedName(isTr) ?: game.consoleId,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                if (searching) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.cover_manager_searching),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    found?.let { hit ->
                        Text(
                            stringResource(
                                if (hit) R.string.cover_manager_found
                                else R.string.cover_manager_not_found
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hit) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    ActionRow(icon = Icons.Rounded.Search, label = stringResource(R.string.cover_web_title), modifier = Modifier.focusRequester(firstFocus)) {
                        onSearchWeb()
                    }
                    ActionRow(
                        icon = Icons.Rounded.Refresh,
                        label = stringResource(R.string.cover_manager_retry)
                    ) {
                        searching = true
                        scope.launch {
                            val hit = onRetry()
                            searching = false
                            found = hit
                            if (hit) onDismiss()
                        }
                    }
                    ActionRow(icon = Icons.Rounded.Image, label = stringResource(R.string.cover_manager_pick)) {
                        onPick()
                    }
                    if (customPath != null) {
                        ActionRow(
                            icon = Icons.Rounded.Delete,
                            label = stringResource(R.string.cover_manager_remove),
                            tint = MaterialTheme.colorScheme.error
                        ) {
                            searching = true
                            scope.launch {
                                val hit = onRemove()
                                searching = false
                                found = hit
                                onDismiss()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.cover_manager_actions_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .tvFocus(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint ?: LocalContentColor.current)
        Spacer(Modifier.width(9.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint ?: LocalContentColor.current
        )
    }
}

@Composable
internal fun coverScanLabel(vm: AppViewModel): String? {
    val at by vm.coverScanAt.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(at, locale) {
        at?.let { java.text.SimpleDateFormat("HH:mm", locale).format(java.util.Date(it)) }
    }
    return time?.let { stringResource(R.string.cover_snapshot, it) }
}
