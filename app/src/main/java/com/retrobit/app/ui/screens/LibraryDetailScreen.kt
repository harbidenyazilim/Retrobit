package com.retrobit.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.ConsoleInfo
import com.retrobit.app.data.GameMetadata
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.ui.components.RetroPanel
import androidx.compose.ui.res.pluralStringResource
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.snapUrlFor
import com.retrobit.app.ui.components.ConsoleStyle
import com.retrobit.app.ui.components.ConsoleWordmark
import com.retrobit.app.ui.components.GamepadHint
import com.retrobit.app.ui.components.GamepadHintBar
import com.retrobit.app.ui.components.HintBlue
import com.retrobit.app.ui.components.HintGreen
import com.retrobit.app.ui.components.HintRed
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.LocalUiSounds
import com.retrobit.app.ui.components.MetaCell
import com.retrobit.app.ui.components.UiSound
import com.retrobit.app.ui.components.orionSpringPress
import com.retrobit.app.ui.components.PerformanceNote
import com.retrobit.app.ui.components.PreviewWithCover
import com.retrobit.app.ui.components.TurkishFlag
import com.retrobit.app.ui.components.RetroBackdrop
import com.retrobit.app.ui.components.RetroNavButton
import com.retrobit.app.ui.components.RetroTopBar
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.formatBytes
import com.retrobit.app.ui.components.GameMetadataCells
import com.retrobit.app.ui.components.regionBadge
import com.retrobit.app.ui.components.romLanguages
import androidx.compose.ui.platform.LocalUriHandler
import com.retrobit.app.ui.components.formatLabel
import com.retrobit.app.ui.components.onAccent
import com.retrobit.app.ui.components.playTimeLabel
import com.retrobit.app.ui.components.retroOnSurface
import com.retrobit.app.ui.components.retroShortcuts
import com.retrobit.app.ui.components.rememberLocalSnap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryDetailScreen(
    vm: AppViewModel,
    isTr: Boolean,
    libraryId: String,
    onBack: () -> Unit
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val covers by vm.coverUrls.collectAsStateWithLifecycle()
    val metadataState by vm.gameMetadata.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val installedCores by vm.installedCores.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val safe = LocalSafeArea.current
    val game = library.firstOrNull { it.id == libraryId }

    if (game == null) {
        Box(Modifier.fillMaxSize()) {
            RetroBackdrop(null, scanlines = settings.uiScanlines, dim = 0.4f)
            Column(Modifier.fillMaxSize().padding(safe)) {
                RetroTopBar(stringResource(R.string.details), null, HintBlue, onBack)
                Text(stringResource(R.string.error_generic), color = retroOnSurface())
            }
        }
        return
    }

    var confirmRemove by remember { mutableStateOf(false) }
    var webCover by remember { mutableStateOf(false) }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.setCustomCover(game.id, uri)
    }
    val playFocus = remember { FocusRequester() }
    val console = ConsoleCatalog.get(game.consoleId)
    val style = consoleStyle(console)
    var fileSize by remember { mutableLongStateOf(-2L) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val catalogPlatform = remember(game.id, game.pendingEntry, game.unpackedPath) { segaPlatform(vm, game) }
    var archivePlatform by remember(game.filePath) { mutableStateOf<String?>(null) }
    LaunchedEffect(game.filePath, game.consoleId, game.fileName, catalogPlatform) {
        if (game.consoleId != "genesis" || catalogPlatform != null || game.isCloudRom) return@LaunchedEffect
        val location = game.filePath
        if (game.fileName.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT) !in setOf("zip", "7z") &&
            location.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT) !in setOf("zip", "7z")) return@LaunchedEffect
        archivePlatform = withContext(Dispatchers.IO) {
            val entries = if (location.startsWith("content://")) {
                runCatching {
                    com.retrobit.app.data.RomArchives.entriesDirect({
                        val fd = checkNotNull(context.contentResolver.openFileDescriptor(android.net.Uri.parse(location), "r"))
                        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).channel
                    }, maxCount = 32)
                }.getOrDefault(emptyList())
            } else {
                com.retrobit.app.data.RomArchives.entries(java.io.File(location), maxCount = 32)
            }
            if (entries.size > 32) null else entries.mapNotNull { segaPlatformFromFilename(it.name) }.distinct().singleOrNull()
        }
    }
    val platformName = catalogPlatform ?: archivePlatform
    val isIndexedArchive = game.filePath.startsWith("content://")
    LaunchedEffect(game.filePath, game.pendingEntry) {
        fileSize = withContext(Dispatchers.IO) {
            if (game.isCloudRom) {
                vm.cloudRomSize(game) ?: -2L
            } else if (isIndexedArchive) {
                val uriText = game.filePath.substringBefore('#')
                val accessible = runCatching {
                    context.contentResolver.openFileDescriptor(android.net.Uri.parse(uriText), "r")?.use { true } ?: false
                }.getOrDefault(false)
                if (accessible) -2L else -1L
            } else {
                com.retrobit.app.data.romSizeOnDisk(game.filePath)
            }
        }
    }
    val exists = fileSize != -1L
    val favorite = game.isFavorite(favorites)
    val coverUrl = covers["lib:${game.id}"] ?: game.coverUrl
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val metadata = metadataState[game.id] ?: vm.metadataFor(game)
    LaunchedEffect(game.id, game.title, game.consoleId) { vm.ensureMetadata(game) }

    LaunchedEffect(game.id) { vm.ensureCover(game) }
    // A save-state capture shows where the player left off, so it outranks the stock screenshot.
    val snap: Any? = rememberLocalSnap(game.id, game.lastPlayedAt) ?: snapUrlFor(coverUrl)

    Box(
        Modifier
            .fillMaxSize()
            .retroShortcuts(onX = { vm.toggleLibraryFavorite(game) })
    ) {
        RetroBackdrop(game.consoleId, scanlines = settings.uiScanlines, dim = 0.25f)

        Column(Modifier.fillMaxSize().padding(safe)) {
            RetroTopBar(
                title = (platformName ?: console?.localizedName(isTr) ?: game.consoleId).uppercase(java.util.Locale.ROOT),
                subtitle = game.fileName.ifBlank { null },
                accent = style.accent,
                onBack = onBack
            )

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val wide = maxWidth >= 720.dp
                if (wide) {
                    // Opening this screen means the player is next; the first controller press should
                    // start the game. Only in the wide layout: on short phone screens the focus reveal
                    // would scroll past the artwork, so those screens open at the top instead.
                    LaunchedEffect(libraryId) {
                        delay(220)
                        runCatching { playFocus.requestFocus() }
                    }
                    val largeTablet = maxWidth >= 1000.dp
                    val wideCoverHeight = (maxHeight * if (largeTablet) 0.36f else 0.30f).coerceIn(190.dp, 320.dp)
                    val previewWeight = if (largeTablet) 0.50f else 0.46f
                    Row(Modifier.fillMaxSize()) {
                        PreviewWithCover(
                            onCoverUnavailable = { vm.recoverCatalogCover(game, it) },
                            snapUrl = snap,
                            console = console,
                            scanlines = settings.uiScanlines,
                            coverUrl = coverUrl,
                            title = game.title,
                            gameId = game.id,
                            framed = settings.supporterUnlocked,
                            coverHeight = wideCoverHeight,
                            modifier = Modifier.weight(previewWeight).fillMaxHeight().padding(end = 26.dp)
                        )
                        DetailBody(
                            vm = vm,
                            game = game,
                            library = library,
                            console = console,
                            platformName = platformName,
                            style = style,
                            metadata = metadata,
                            exists = exists,
                            favorite = favorite,
                            fileSize = fileSize,
                            settings = settings,
                            installedCores = installedCores,
                            isTr = isTr,
                            dateFormat = dateFormat,
                            playFocus = playFocus,
                            onPickCover = { runCatching { pickCover.launch("image/*") } },
                            onSearchWeb = { webCover = true },
                            onRequestRemove = { confirmRemove = true },
                            modifier = Modifier.weight(1f - previewWeight).fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                        )
                    }
                } else {
                    val coverHeight = (maxWidth * 0.40f).coerceIn(136.dp, 240.dp)
                    // The stacked layout scrolls, but the artwork should still fit the first
                    // screen and leave a hint of the title below instead of opening mid-hero.
                    val heroCap = maxHeight * 0.86f
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        PreviewWithCover(
                            onCoverUnavailable = { vm.recoverCatalogCover(game, it) },
                            snapUrl = snap,
                            console = console,
                            scanlines = settings.uiScanlines,
                            coverUrl = coverUrl,
                            title = game.title,
                            gameId = game.id,
                            framed = settings.supporterUnlocked,
                            coverHeight = coverHeight,
                            maxBlockHeight = heroCap,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(14.dp))
                        DetailBody(
                            vm = vm,
                            game = game,
                            library = library,
                            console = console,
                            platformName = platformName,
                            style = style,
                            metadata = metadata,
                            exists = exists,
                            favorite = favorite,
                            fileSize = fileSize,
                            settings = settings,
                            installedCores = installedCores,
                            isTr = isTr,
                            dateFormat = dateFormat,
                            playFocus = playFocus,
                            onPickCover = { runCatching { pickCover.launch("image/*") } },
                            onSearchWeb = { webCover = true },
                            onRequestRemove = { confirmRemove = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            GamepadHintBar(
                hints = listOf(
                    GamepadHint("A", stringResource(R.string.hint_select), HintGreen),
                    GamepadHint("B", stringResource(R.string.hint_back), HintRed, onBack),
                    GamepadHint("X", stringResource(R.string.hint_favorite), HintBlue) { vm.toggleLibraryFavorite(game) }
                ),
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
            )
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = {
                BindPhonePadDialog { confirmRemove = false }
                Text(stringResource(R.string.remove_from_library))
            },
            text = { Text(stringResource(R.string.remove_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeLibraryGame(game)
                    confirmRemove = false
                    onBack()
                }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (webCover) {
        CoverWebSearchDialog(vm = vm, game = game, onDismiss = { webCover = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailBody(
    vm: AppViewModel,
    game: LibraryGame,
    library: List<LibraryGame>,
    console: ConsoleInfo?,
    platformName: String?,
    style: ConsoleStyle,
    metadata: GameMetadata?,
    exists: Boolean,
    favorite: Boolean,
    fileSize: Long,
    settings: SettingsData,
    installedCores: Set<String>,
    isTr: Boolean,
    dateFormat: DateFormat,
    playFocus: FocusRequester,
    onPickCover: () -> Unit,
    onSearchWeb: () -> Unit,
    onRequestRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val sounds = LocalUiSounds.current
    val savingCloudGameId by vm.savingCloudGameId.collectAsStateWithLifecycle()
    val savingCloudProgress by vm.savingCloudProgress.collectAsStateWithLifecycle()
    val arcadeWallet by vm.arcadeWallet.collectAsStateWithLifecycle()
    val savingThisGame = savingCloudGameId == game.id
    val needsExternalPlayer = settings.playerMode == SettingsData.PLAYER_INTERNAL && console?.cores?.isEmpty() == true
    val canPlay = exists && !needsExternalPlayer
    Column(modifier) {
        ConsoleWordmark(console, size = 22.sp, showStrip = true)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                game.title,
                style = MaterialTheme.typography.headlineMedium,
                color = retroOnSurface(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (game.isTurkishRelease) {
                TurkishFlag(20.dp, Modifier.padding(start = 10.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        StatusLine(
            when {
                fileSize == -1L -> stringResource(R.string.file_missing)
                settings.playerMode != SettingsData.PLAYER_INTERNAL -> null
                needsExternalPlayer -> stringResource(R.string.external_player_required)
                game.consoleId in installedCores -> stringResource(R.string.rom_ready)
                else -> stringResource(R.string.rom_core_pending)
            },
            when {
                fileSize == -1L -> HintRed
                game.consoleId in installedCores -> HintGreen
                else -> HintRed
            }
        )
        PerformanceNote(game.consoleId)
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlayButton(
                label = stringResource(R.string.play),
                accent = style.accent,
                enabled = canPlay,
                onClick = { vm.playLibrary(game) },
                modifier = if (canPlay) Modifier.focusRequester(playFocus) else Modifier
            )
            RetroNavButton(
                if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
                style.accent,
                {
                    sounds.play(UiSound.Favorite)
                    vm.toggleLibraryFavorite(game)
                },
                modifier = (if (canPlay) Modifier else Modifier.focusRequester(playFocus)).height(48.dp)
            )
            if (game.isCloudRom) {
                val saveLabel = stringResource(
                    if (savingThisGame) R.string.cloud_save_permanent_progress else R.string.cloud_save_permanent
                )
                val cost = com.retrobit.app.data.ArcadeWalletRepository.COST_CLOUD_SAVE
                val spokenCost = if (arcadeWallet.hasUnlimitedPass) stringResource(R.string.arcade_tokens_unlimited)
                    else stringResource(R.string.arcade_tokens_cost, cost)
                RetroNavButton(
                    Icons.Rounded.Download,
                    saveLabel,
                    style.accent,
                    { if (!savingThisGame) vm.saveCloudGamePermanently(game) },
                    modifier = Modifier.height(48.dp),
                    contentDescription = if (savingThisGame) saveLabel else "$saveLabel, $spokenCost"
                ) { ink ->
                    if (!savingThisGame) {
                        Row(
                            Modifier.padding(start = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("·", color = ink)
                            if (arcadeWallet.hasUnlimitedPass) {
                                Text("∞", color = ink, style = MaterialTheme.typography.labelLarge)
                            } else {
                                ArcadeCoinIcon(16.dp)
                                Text(cost.toString(), color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (savingThisGame) {
            val progress = savingCloudProgress
            val bytes = progress?.downloadedBytes ?: 0L
            val total = progress?.totalBytes?.takeIf { it > 0L }
            Spacer(Modifier.height(10.dp))
            RetroPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val label = progress?.filename?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.cloud_save_permanent_progress)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            color = retroOnSurface(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val stats = if (total != null) {
                            val pct = ((progress?.fraction ?: 0f) * 100).toInt()
                            "${formatBytes(bytes)} / ${formatBytes(total)} ($pct%)"
                        } else if (bytes > 0L) {
                            formatBytes(bytes)
                        } else ""
                        if (stats.isNotEmpty()) {
                            Text(
                                stats,
                                style = MaterialTheme.typography.labelSmall,
                                color = style.accent,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                    if (total != null) {
                        LinearProgressIndicator(
                            progress = { progress?.fraction ?: 0f },
                            color = style.accent,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(
                            color = style.accent,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        var tags by remember(game) { mutableStateOf(emptyList<String>()) }
        LaunchedEffect(game) { tags = vm.catalogTagsFor(game) }
        if (tags.isNotEmpty()) {
            CatalogTags(tags, style.accent)
            Spacer(Modifier.height(8.dp))
        }
        GameMetadataCells(metadata, style.accent)
        val region = remember(game) { game.regionBadge(vm.catalogRegionFor(game)) }
        val languages = remember(game) { game.romLanguages() }
        if (region != null || languages.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            MetaCell(
                stringResource(R.string.game_meta_region), region.orEmpty(), style.accent,
                Modifier.fillMaxWidth(), languages = languages
            )
        }
        metadata?.players?.takeIf { it.isNotBlank() }?.let { players ->
            Spacer(Modifier.height(6.dp))
            MetaCell(stringResource(R.string.game_meta_players), players, style.accent, Modifier.fillMaxWidth())
        }
        metadata?.developer?.takeIf { it.isNotBlank() }?.let { developer ->
            Spacer(Modifier.height(6.dp))
            MetaCell(
                stringResource(R.string.game_meta_developer), developer, style.accent,
                Modifier.fillMaxWidth()
            )
        }
        if (metadata != null) {
            val sourceLabel = stringResource(
                if (metadata.source == "wikidata") R.string.game_metadata_source_wikidata
                else R.string.game_metadata_source_catalog
            )
            val sourceUrl = metadata.sourceUrl
            if (sourceUrl != null) {
                TextButton(onClick = { runCatching { uriHandler.openUri(sourceUrl) } }) {
                    Text(sourceLabel, style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Text(
                    sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = retroOnSurface(0.55f),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetaCell(stringResource(R.string.console), platformName ?: console?.shortName ?: game.consoleId, style.accent, Modifier.weight(1f))
            MetaCell(stringResource(R.string.meta_format), game.formatLabel(), style.accent, Modifier.weight(1f))
            MetaCell(
                stringResource(R.string.file_size),
                if (fileSize >= 0) formatBytes(fileSize) else "—",
                style.accent,
                Modifier.weight(1f)
            )
        }
        Text(
            stringResource(R.string.added_on) + ": " + dateFormat.format(Date(game.addedAt)),
            style = MaterialTheme.typography.labelSmall,
            color = retroOnSurface(0.55f),
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetaCell(stringResource(R.string.play_count), game.playCount.toString(), style.accent, Modifier.weight(1f))
            MetaCell(stringResource(R.string.stats_playtime), playTimeLabel(game.playSeconds), style.accent, Modifier.weight(1f))
            MetaCell(
                stringResource(R.string.last_played),
                if (game.lastPlayedAt > 0) dateFormat.format(Date(game.lastPlayedAt))
                else stringResource(R.string.never),
                style.accent,
                Modifier.weight(1f)
            )
        }
        val exportSave = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(com.retrobit.app.data.SaveBackupManager.SAVE_EXPORT_MIME)
        ) { uri -> uri?.let { vm.exportGameSave(game.id, it) } }
        val importSave = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri -> uri?.let { vm.importGameSave(game.id, it) } }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RetroNavButton(
                Icons.Rounded.Search,
                stringResource(R.string.cover_web_title),
                style.accent,
                onSearchWeb
            )
            RetroNavButton(
                Icons.Rounded.Save,
                stringResource(R.string.save_export_game),
                style.accent,
                onClick = {
                    val safeName = game.title.replace(Regex("[^A-Za-z0-9._ -]+"), "_").trim().ifBlank { game.id }
                    runCatching { exportSave.launch("$safeName.srm") }
                }
            )
            RetroNavButton(
                Icons.Rounded.Save,
                stringResource(R.string.save_import_game),
                style.accent,
                onClick = {
                    runCatching { importSave.launch(arrayOf("*/*")) }
                }
            )
            RetroNavButton(
                Icons.Rounded.Image,
                stringResource(R.string.cover_manager_pick),
                style.accent,
                onPickCover
            )
            if (settings.customCovers.containsKey(game.id)) {
                RetroNavButton(
                    Icons.Rounded.Delete,
                    stringResource(R.string.cover_manager_remove),
                    style.accent,
                    { vm.clearCustomCover(game.id) }
                )
            }
            RetroNavButton(
                Icons.Rounded.Delete,
                stringResource(R.string.remove_from_library),
                HintRed,
                onRequestRemove
            )
        }
        if (console != null) {
            Spacer(Modifier.height(16.dp))
            SystemPanel(console, game, library, style.accent, isTr)
        }
    }
}

/** The system the game belongs to, and how much of the player's time that system has had. */
@Composable
private fun SystemPanel(
    console: ConsoleInfo,
    game: LibraryGame,
    library: List<LibraryGame>,
    accent: Color,
    isTr: Boolean
) {
    val siblings = remember(library, console.id) { library.filter { it.consoleId == console.id } }
    val totalSeconds = remember(siblings) { siblings.sumOf { it.playSeconds } }
    RetroPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(accent))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.detail_about_system),
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 2.sp,
                    color = accent
                )
                Spacer(Modifier.weight(1f))
                Text(
                    listOf(console.maker, console.year.takeIf { it > 0 }?.toString())
                        .filterNotNull().filter { it.isNotBlank() }
                        .joinToString("  ·  ")
                        .uppercase(java.util.Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 2.sp,
                    color = retroOnSurface(0.6f)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                console.localizedName(isTr),
                style = MaterialTheme.typography.titleSmall,
                color = retroOnSurface()
            )
            Text(
                console.localizedDescription(androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language),
                style = MaterialTheme.typography.bodySmall,
                color = retroOnSurface(0.72f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.height(8.dp))
            val parts = buildList {
                add(pluralStringResource(R.plurals.games_plural, siblings.size, siblings.size))
                if (totalSeconds >= 60) add(stringResource(R.string.detail_system_total, playTimeLabel(totalSeconds)))
                if (game.playCount > 0 && game.playSeconds / game.playCount >= 60) {
                    add(stringResource(R.string.detail_avg_session, playTimeLabel(game.playSeconds / game.playCount)))
                }
            }
            Text(
                parts.joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
    }
}

@Composable
private fun StatusLine(text: String?, color: Color) {
    if (text == null) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = retroOnSurface(0.8f))
    }
}

@Composable
private fun PlayButton(
    label: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.PlayArrow
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val sounds = LocalUiSounds.current
    val shape = CircleShape
    val fill = if (enabled) accent else retroOnSurface(0.2f)
    Row(
        modifier
            .orionSpringPress(interaction, allowFocusLift = true)
            .height(50.dp)
            .clip(shape)
            .background(fill)
            .border(if (focused) 3.dp else 0.dp, if (focused) retroOnSurface() else Color.Transparent, shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                sounds.play(UiSound.Confirm)
                onClick()
            }
            .padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val content = if (enabled) onAccent(accent) else retroOnSurface(0.6f)
        Icon(icon, null, tint = content, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = content)
    }
}

private fun segaPlatform(vm: AppViewModel, game: LibraryGame): String? {
    if (game.consoleId != "genesis") return null
    val item = vm.catalogItemFor(game)
    val label = when (item?.platform?.lowercase(java.util.Locale.ROOT)) {
        "gamegear" -> "Game Gear"
        "mastersystem" -> "Master System"
        "sg1000" -> "SG-1000"
        "megadrive", "genesis" -> "Mega Drive"
        else -> null
    }
    return label ?: sequenceOf(game.pendingEntry, game.unpackedPath, item?.filename, game.fileName, game.filePath)
        .filterNotNull().firstNotNullOfOrNull(::segaPlatformFromFilename)
}

private fun segaPlatformFromFilename(path: String): String? =
    when (path.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)) {
        "gg" -> "Game Gear"
        "sms" -> "Master System"
        "sg" -> "SG-1000"
        "md", "gen", "smd", "68k", "sgd" -> "Mega Drive"
        else -> null
    }
