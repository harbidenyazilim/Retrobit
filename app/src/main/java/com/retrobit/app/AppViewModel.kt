package com.retrobit.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.retrobit.app.BuildConfig
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.ConsoleInfo
import com.retrobit.app.data.CorruptSettingsBackup
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.EmulatorInfo
import com.retrobit.app.data.EmulatorManager
import com.retrobit.app.data.GameMetadata
import com.retrobit.app.data.GameRepository
import com.retrobit.app.data.ImportProgress
import com.retrobit.app.data.ImportIssue
import com.retrobit.app.data.ImportResult
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.LibretroCore
import com.retrobit.app.data.SaveBackup
import com.retrobit.app.data.SaveOpFailure
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.snapUrlFor
import com.retrobit.app.data.StorageUsage
import com.retrobit.app.data.TouchOrientationLayout
import com.retrobit.app.data.external.CustomCatalogSource
import com.retrobit.app.data.external.ExternalImportProgress
import com.retrobit.app.data.external.ExternalImportRequest
import com.retrobit.app.data.external.ExternalImportValidationException
import com.retrobit.app.data.external.ExternalImportValidator
import com.retrobit.app.data.external.OpenCatalogPack
import com.retrobit.app.data.external.RbPackItem
import com.retrobit.app.billing.ArcadePrice
import com.retrobit.app.billing.ArcadeProducts
import com.retrobit.app.billing.ArcadeReviewTrigger
import com.retrobit.app.billing.ArcadeShopNavigator
import com.retrobit.app.billing.ArcadeStore
import com.retrobit.app.billing.ArcadeStoreResult
import com.retrobit.app.billing.SupporterInventory
import com.retrobit.app.billing.SupporterPurchaseResult
import com.retrobit.app.data.ArcadeWalletRepository
import com.retrobit.app.data.ArcadeWalletState
import com.retrobit.app.ui.player.RetroPlayerActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private const val PREFETCH_GAP_MS = 25L
private const val OPEN_CATALOG_METADATA = "open_catalog"
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Retrobit/1.0"

data class UiMessage(
    @StringRes val resId: Int,
    val args: List<Any> = emptyList(),
    /** When non-null, the snackbar shows a "Play" action that navigates to this game. */
    val playGameId: String? = null,
    val skippedInvalidCount: Int = 0
) {
    fun text(context: Context): String {
        val message = context.getString(resId, *args.toTypedArray())
        if (skippedInvalidCount == 0) return message
        val skipped = context.resources.getQuantityString(
            R.plurals.external_import_invalid_skipped, skippedInvalidCount, skippedInvalidCount
        )
        return "$message\n$skipped"
    }
}

@get:StringRes
internal val ExternalImportValidationException.messageResId: Int
    get() = when (reason) {
        ExternalImportValidationException.Reason.LOCAL_HTTP_DISABLED -> R.string.external_import_local_http_disabled
        ExternalImportValidationException.Reason.HTTPS_REQUIRED -> R.string.external_import_https_required
    }

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val container = (application as RetrobitApplication).container
    private val settingsRepository = container.settingsRepository
    private val libraryRepository = container.libraryRepository
    private val coverRepository get() = container.coverRepository
    private val importer get() = container.romImporter
    private val coreManager = container.coreManager
    private val externalImporter get() = container.externalDownloadImporter

    val consoles: List<ConsoleInfo> = ConsoleCatalog.consoles

    /** Last visited Settings tab, restored when the screen is opened again. */
    var lastSettingsTab: Int = 0

    private val currentSettings = MutableStateFlow(SettingsData())
    val settings = currentSettings.asStateFlow()
    private val receivedSettings = MutableStateFlow(false)
    val settingsLoaded = receivedSettings.asStateFlow()

    val isTr: StateFlow<Boolean> = settings
        .map { settings ->
            when (settings.language) {
                SettingsData.LANGUAGE_TR -> true
                SettingsData.LANGUAGE_EN, SettingsData.LANGUAGE_ES -> false
                else -> Locale.getDefault().language == "tr"
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            Locale.getDefault().language == "tr"
        )

    val favorites: StateFlow<Set<String>> = libraryRepository.favorites
    val libraryLoaded: StateFlow<Boolean> = libraryRepository.loaded
    val libraryError: StateFlow<Boolean> = libraryRepository.loadError
    val migrationWarning: StateFlow<Boolean> = libraryRepository.migrationWarning

    fun retryLibraryLoad() = libraryRepository.retryLoad()

    fun retryMigration() {
        viewModelScope.launch {
            val complete = libraryRepository.retryMigration()
            emit(if (complete) R.string.migration_retry_success else R.string.migration_retry_failed)
        }
    }

    private val _coverUrls = MutableStateFlow<Map<String, String?>>(emptyMap())
    private val _coverScanAt = MutableStateFlow<Long?>(null)
    val coverScanAt = _coverScanAt.asStateFlow()
    val coverUrls: StateFlow<Map<String, String?>> = _coverUrls.asStateFlow()

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    val library: StateFlow<List<LibraryGame>> = combine(libraryRepository.library, importing) { games, busy ->
        if (busy) emptyList() else games.filter { ConsoleCatalog.get(it.consoleId) != null }
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _importProgress = MutableStateFlow<ImportProgress?>(null)
    val importProgress: StateFlow<ImportProgress?> = _importProgress.asStateFlow()
    private val externalRequests = ArrayDeque<ExternalImportRequest>()
    private val _pendingExternalImport = MutableStateFlow<ExternalImportRequest?>(null)
    val pendingExternalImport = _pendingExternalImport.asStateFlow()
    private val _externalImportProgress = MutableStateFlow<ExternalImportProgress?>(null)
    val externalImportProgress = _externalImportProgress.asStateFlow()
    private val _preparingExternalImport = MutableStateFlow(false)
    val preparingExternalImport = _preparingExternalImport.asStateFlow()
    private val _openCatalogSource = MutableStateFlow<CustomCatalogSource?>(null)
    val openCatalogSource = _openCatalogSource.asStateFlow()

    private val _installedCores = MutableStateFlow(coreManager.installedConsoleIds())
    val installedCores: StateFlow<Set<String>> = _installedCores.asStateFlow()

    private val _legacyCoresBytes = MutableStateFlow(coreManager.legacyDownloadsSize())
    val legacyCoresBytes: StateFlow<Long> = _legacyCoresBytes.asStateFlow()

    private val _neoFirmware = MutableStateFlow(com.retrobit.app.data.NeoGeoFirmware())
    val neoFirmware = _neoFirmware.asStateFlow()
    private val _biosChecklist = MutableStateFlow<List<com.retrobit.app.data.BiosStatus>>(emptyList())
    val biosChecklist = _biosChecklist.asStateFlow()
    private val _biosFiles = MutableStateFlow<List<String>>(emptyList())
    val biosFiles: StateFlow<List<String>> = _biosFiles.asStateFlow()

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _storageUsage = MutableStateFlow(StorageUsage())
    val storageUsage: StateFlow<StorageUsage> = _storageUsage.asStateFlow()
    private var storageRefreshJob: Job? = null

    private val _corruptSettings = MutableStateFlow<List<CorruptSettingsBackup>>(emptyList())
    val corruptSettings: StateFlow<List<CorruptSettingsBackup>> = _corruptSettings.asStateFlow()

    private val _emulators = MutableStateFlow<List<EmulatorInfo>>(emptyList())
    val emulators: StateFlow<List<EmulatorInfo>> = _emulators.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _supporterPrice = MutableStateFlow<String?>(null)
    val supporterPrice: StateFlow<String?> = _supporterPrice.asStateFlow()

    private val _supporterPending = MutableStateFlow(false)
    val supporterPending: StateFlow<Boolean> = _supporterPending.asStateFlow()

    data class SupporterLivePreview(
        val themeId: String? = null,
        val paletteId: String? = null,
        val label: String = "",
        val secondsRemaining: Int = 12
    )

    private val _livePreview = MutableStateFlow<SupporterLivePreview?>(null)
    val livePreview: StateFlow<SupporterLivePreview?> = _livePreview.asStateFlow()
    private var livePreviewJob: Job? = null

    private val wallet = ArcadeWalletRepository.get(app)
    val arcadeWallet: StateFlow<ArcadeWalletState> = wallet.state
    private val _arcadePrices = MutableStateFlow<Map<String, ArcadePrice>>(emptyMap())
    val arcadePrices: StateFlow<Map<String, ArcadePrice>> = _arcadePrices.asStateFlow()
    private val _arcadeShopVisible = MutableStateFlow(false)
    val arcadeShopVisible: StateFlow<Boolean> = _arcadeShopVisible.asStateFlow()
    val pendingInAppReview: StateFlow<Boolean> = ArcadeReviewTrigger.pending

    private val arcadeStore = ArcadeStore.create(app, ::handleArcadeResult).also { gateway ->
        (gateway as? SupporterInventory)?.onSupporterAbsent = {
            handlePurchaseResult(SupporterPurchaseResult.EntitlementSynced(active = false))
        }
    }

    private val coverLoading = mutableSetOf<String>()
    private val unavailableCatalogCovers = mutableSetOf<String>()
    private var prefetchJob: Job? = null
    private var prefetchBatchJob: Job? = null
    private val coverWorkMutex = Mutex()
    private var coverWorkActive = false
    private var coverScreenKey: String? = null
    private var coverQuietMs = 750L
    private var coverBatchSize = 64
    private var coverIdleUntil = 0L
    private var coverSnapshot: List<LibraryGame> = emptyList()
    private var coverCustomSnapshot: Map<String, String> = emptyMap()
    private var coverCursor = 0
    private var foregroundCoverOperations = 0
    private var nearbyCoverUrls: List<String> = emptyList()
    private var nearbyCoverCursor = 0

    private val _gameMetadata = MutableStateFlow<Map<String, GameMetadata>>(emptyMap())
    val gameMetadata: StateFlow<Map<String, GameMetadata>> = _gameMetadata.asStateFlow()

    fun catalogItemFor(game: LibraryGame): RbPackItem? =
        if (game.isCloudRom) externalImporter.decodeCloudPayload(game.pendingEntry)?.item else null

    suspend fun catalogTagsFor(game: LibraryGame): List<String> = withContext(Dispatchers.IO) {
        catalogItemFor(game)?.tags ?: externalImporter.snapshotTags(game.consoleId, game.fileName)
    }

    fun catalogRegionFor(game: LibraryGame): String? =
        catalogItemFor(game)?.region?.takeIf(String::isNotBlank)

    private fun RbPackItem?.mergeMetadata(metadata: GameMetadata?): GameMetadata? {
        val genre = this?.genre?.takeIf(String::isNotBlank)
        val year = this?.year
        if (genre == null && year == null) return metadata
        if (metadata == null) return GameMetadata(year = year, genre = genre, source = OPEN_CATALOG_METADATA)
        if ((genre == null || genre == metadata.genre) && (year == null || year == metadata.year)) return metadata
        return metadata.copy(year = year ?: metadata.year, genre = genre ?: metadata.genre)
    }

    fun metadataFor(game: LibraryGame): GameMetadata? = catalogItemFor(game).mergeMetadata(
        _gameMetadata.value[game.id] ?: container.gameMetadataRepository.localFor(game)
    )

    /** Preloads local, cached, and known-multiplayer metadata for the visible console list off the UI thread. */
    fun preloadConsoleMetadata(games: List<LibraryGame>) {
        if (_importing.value || games.isEmpty()) return
        viewModelScope.launch(Dispatchers.Default) {
            val loaded = container.gameMetadataRepository.preloadLocalAndCached(games)
            val catalogItems = buildMap {
                games.forEach { game ->
                    catalogItemFor(game)?.let { put(game.id, it) }
                }
            }
            _gameMetadata.update { current ->
                val merged = HashMap(current)
                for (id in loaded.keys + catalogItems.keys) {
                    val meta = loaded[id]
                    val prev = current[id]
                    val base = when {
                        meta == null -> prev
                        prev == null || prev.source == OPEN_CATALOG_METADATA -> meta
                        prev.source == "catalog_hint" && meta.source != "catalog_hint" -> {
                            if (meta.players.isNullOrBlank() && !prev.players.isNullOrBlank()) {
                                meta.copy(players = prev.players)
                            } else meta
                        }
                        else -> prev
                    }
                    catalogItems[id].mergeMetadata(base)?.let { merged[id] = it }
                }
                merged
            }
        }
    }

    fun preloadAllMetadata() {
        preloadConsoleMetadata(library.value)
    }

    /** Only the selected preview/detail requests remote metadata, never every row in a ROM set. */
    suspend fun ensureMetadata(game: LibraryGame) {
        val item = catalogItemFor(game)
        val existing = _gameMetadata.value[game.id] ?: container.gameMetadataRepository.localFor(game)
        if (item != null) {
            _gameMetadata.update { current ->
                val merged = item.mergeMetadata(current[game.id] ?: existing)
                if (merged != null) current + (game.id to merged) else current
            }
        }
        if (_importing.value || (existing != null &&
                existing.source != "catalog_hint" && existing.source != OPEN_CATALOG_METADATA)
        ) return
        // Called from the selection's LaunchedEffect: scrolling away cancels queued work.
        kotlinx.coroutines.delay(180)
        val metadata = container.gameMetadataRepository.metadataForLibrary(game)
        if (metadata != null) {
            _gameMetadata.update { current ->
                val players = (current[game.id] ?: existing)?.players
                val resolved = if (metadata.players.isNullOrBlank() && !players.isNullOrBlank()) {
                    metadata.copy(players = players)
                } else metadata
                current + (game.id to checkNotNull(item.mergeMetadata(resolved)))
            }
        }
    }

    private val vmErrorHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("AppViewModel", "Unhandled coroutine error", throwable)
    }

    init {
        // One decode per DataStore change. Publish readiness after the matching value.
        viewModelScope.launch(vmErrorHandler) {
            settingsRepository.settings.collect {
                currentSettings.value = it
                receivedSettings.value = true
            }
        }
        runCatching { arcadeStore.start() }
        viewModelScope.launch(vmErrorHandler) {
            while (isActive) {
                wallet.refreshDailyRefill()
                delay((arcadeWallet.value.nextRefillEpochMs - System.currentTimeMillis()).coerceIn(1000L, 86_400_000L))
            }
        }
        viewModelScope.launch(Dispatchers.IO + vmErrorHandler) {
            runCatching { coreManager.ensureSavesRecovered() }
            runCatching { coverRepository.ensureCacheLoaded() }
            runCatching { importer.clearStaleStaging() }
        }
        viewModelScope.launch(vmErrorHandler) {
            migrationWarning.collect { warning ->
                if (warning) emit(R.string.library_migration_warning)
            }
        }
        viewModelScope.launch(vmErrorHandler) { settingsRepository.removeUnsupportedEntitlement() }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { arcadeStore.close() }
    }

    // region library

    private val FEATURED_DIACRITICS = Regex("\\p{M}+")
    private val FEATURED_PUNCTUATION = Regex("[^a-z0-9]+")
    private val featuredTitles by lazy {
        runCatching {
            app.assets.open("featured-games.json").bufferedReader().use { parseFeaturedTitles(it.readText()) }
        }.getOrDefault(emptyMap())
    }

    private val _liveFeaturedTitles = MutableStateFlow<Map<String, List<Pair<String, Int>>>?>(null)
    val liveFeaturedTitles = _liveFeaturedTitles.asStateFlow()
    private var featuredAttemptAt = -600_000L

    private fun parseFeaturedTitles(body: String): Map<String, List<Pair<String, Int>>> {
        val json = org.json.JSONObject(body)
        return json.keys().asSequence().associateWith { console ->
            val titles = json.getJSONArray(console)
            require(titles.length() <= 500)
            (0 until titles.length()).map { index ->
                featuredKey(titles.getString(index)).also { require(it.isNotBlank()) } to index + 1
            }.sortedByDescending { it.first.length }
        }.also { require(it.isNotEmpty() && it.keys.all { id -> ConsoleCatalog.get(id) != null }) }
    }

    suspend fun refreshFeaturedTitles() {
        if (library.value.none { it.isCloudRom }) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - featuredAttemptAt < 600_000L) return
        featuredAttemptAt = now
        val live = withContext(Dispatchers.IO) {
            val disk = android.util.AtomicFile(File(app.cacheDir, "official-featured-games.json"))
            if (_liveFeaturedTitles.value == null) {
                runCatching { parseFeaturedTitles(disk.readFully().decodeToString()) }.getOrNull()
                    ?.let { _liveFeaturedTitles.value = it }
            }
            val request = okhttp3.Request.Builder()
                .url("https://retrobit-rom.pages.dev/featured-games.json")
                .build()
            try {
                container.httpClient.newCall(request).execute().use { response ->
                    val source = response.body?.source() ?: return@use null
                    if (!response.isSuccessful || response.request.url.host != "retrobit-rom.pages.dev" ||
                        source.request(128L * 1024L + 1)) return@use null
                    val text = source.readUtf8()
                    val ranks = parseFeaturedTitles(text)
                    runCatching {
                        val stream = disk.startWrite()
                        try {
                            stream.write(text.encodeToByteArray())
                            disk.finishWrite(stream)
                        } catch (error: java.io.IOException) {
                            disk.failWrite(stream)
                            throw error
                        }
                    }
                    ranks
                }
            } catch (_: java.io.IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: org.json.JSONException) {
                null
            }
        }
        if (live != null) _liveFeaturedTitles.value = live
    }

    private fun featuredKey(title: String): String =
        java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFKD)
            .replace(FEATURED_DIACRITICS, "")
            .lowercase(Locale.ROOT).replace("&", " and ")
            .replace(FEATURED_PUNCTUATION, " ").trim().removePrefix("the ")

    fun featuredGameRank(
        game: LibraryGame,
        live: Map<String, List<Pair<String, Int>>>? = _liveFeaturedTitles.value
    ): Int {
        fun match(title: String, index: Map<String, List<Pair<String, Int>>>): Int {
            val key = featuredKey(title)
            return index[game.consoleId]?.firstOrNull { (prefix, _) ->
                key == prefix || (key.startsWith("$prefix ") &&
                    !GameRepository.SEQUEL_START.containsMatchIn(key.substring(prefix.length + 1)))
            }?.second ?: Int.MAX_VALUE
        }
        if (game.isCloudRom) {
            val payload = externalImporter.decodeCloudPayload(game.pendingEntry)
            val source = payload?.catalogUrl ?: payload?.item?.url
            val uri = source?.let { runCatching { java.net.URI(it) }.getOrNull() }
            val official = uri?.scheme.equals("https", true) &&
                uri?.host.equals("retrobit-rom.pages.dev", true) && uri?.port in listOf(-1, 443)
            if (official && live != null) return match(payload?.item?.title ?: game.title, live)
            payload?.item?.featuredRank?.takeIf { it > 0 }?.let { return it }
        }
        return match(game.title, featuredTitles)
    }

    fun consoleGameCount(consoleId: String): Int = library.value.count { it.consoleId == consoleId }

    fun ensureCover(game: LibraryGame) {
        if (_importing.value) return
        onCoverNavigation()
        val key = "lib:${game.id}"
        val custom = settings.value.customCovers[game.id]?.takeIf { it.isNotBlank() }
        if (custom != null) {
            if (_coverUrls.value[key] != custom) _coverUrls.update { it + (key to custom) }
            return
        }
        val (known, cached) = coverRepository.peekLibraryCover(game)
        if (known) {
            if (cached != null && cached == game.coverUrl?.trim()) return
            if (_coverUrls.value[key] != cached || !_coverUrls.value.containsKey(key)) {
                _coverUrls.update { it + (key to cached) }
            }
            return
        }
        if (!coverLoading.add(key)) return
        viewModelScope.launch(vmErrorHandler) {
            try {
                val url = coverRepository.coverForLibrary(game)
                _coverUrls.update { it + (key to url) }
                _coverScanAt.value = System.currentTimeMillis()
            } finally {
                coverLoading.remove(key)
            }
        }
    }

    fun recoverCatalogCover(game: LibraryGame, failedUrl: String) {
        val key = "lib:${game.id}"
        if (!game.isCloudRom || game.coverUrl?.trim() != failedUrl.trim() ||
            !settings.value.customCovers[game.id].isNullOrBlank() || _importing.value ||
            key in coverLoading || !unavailableCatalogCovers.add(key)
        ) return
        onCoverNavigation()
        coverLoading.add(key)
        viewModelScope.launch(vmErrorHandler) {
            try {
                val replacement = coverRepository.coverForLibrary(game.copy(coverUrl = null))
                _coverUrls.update { it + (key to replacement?.takeUnless { url -> url == failedUrl }) }
                _coverScanAt.value = System.currentTimeMillis()
            } finally {
                coverLoading.remove(key)
            }
        }
    }

    /** Check a small, user-requested batch through the same image cache as the shelf. */
    suspend fun auditCloudCover(game: LibraryGame): Boolean {
        if (_importing.value || !game.isCloudRom) return false
        val url = coverLink(game)?.trim() ?: return true
        if (!url.startsWith("https://", ignoreCase = true)) return true
        val result = app.imageLoader.execute(
            ImageRequest.Builder(app).data(url).diskCacheKey(url).size(160)
                .memoryCachePolicy(CachePolicy.DISABLED).build()
        )
        val failure = (result as? coil.request.ErrorResult)?.throwable
        val status = (failure as? coil.network.HttpException)?.response?.code
        if (status == 404 || status == 410) recoverCatalogCover(game, url)
        return failure == null || status != null
    }

    fun hydrateKnownCovers() = prefetchCovers()

    fun setCoverWorkActive(active: Boolean, constrained: Boolean, screenKey: String?) {
        coverQuietMs = if (constrained) 750L else 350L
        coverBatchSize = if (constrained) 64 else 128
        if (coverScreenKey != screenKey) {
            coverScreenKey = screenKey
            nearbyCoverUrls = emptyList()
            nearbyCoverCursor = 0
        }
        coverWorkActive = active
        if (active) {
            onCoverNavigation()
            prefetchCovers()
        } else {
            cancelPrefetch()
        }
    }

    fun onCoverNavigation() {
        coverIdleUntil = android.os.SystemClock.uptimeMillis() + coverQuietMs
        prefetchBatchJob?.cancel()
    }

    fun isMissingCover(
        game: LibraryGame,
        currentSettings: SettingsData = settings.value,
        covers: Map<String, String?> = _coverUrls.value
    ): Boolean {
        val custom = currentSettings.customCovers[game.id]
        if (!custom.isNullOrBlank()) return false
        if (!covers.containsKey("lib:${game.id}") && !game.coverUrl.isNullOrBlank()) return false
        return covers["lib:${game.id}"].isNullOrBlank()
    }

    /** Pure in-memory lookup of the best known cover link (no main-thread File.exists syscalls). */
    fun coverLink(
        game: LibraryGame,
        currentSettings: SettingsData = settings.value,
        covers: Map<String, String?> = _coverUrls.value
    ): String? =
        currentSettings.customCovers[game.id]?.takeIf { it.isNotBlank() }
            ?: "lib:${game.id}".let { key -> if (covers.containsKey(key)) covers[key] else game.coverUrl }

    fun prefetchCovers() {
        if (_importing.value || _syncingCatalog.value) return
        val snapshot = library.value
        val customMap = settings.value.customCovers
        val changed = snapshot !== coverSnapshot || customMap != coverCustomSnapshot
        if (changed) cancelPrefetch()
        if (!coverWorkActive || (!changed && prefetchJob?.isActive == true) ||
            (!changed && coverCursor >= snapshot.size && nearbyCoverCursor >= nearbyCoverUrls.size)
        ) return
        val previous = prefetchJob
        prefetchJob = viewModelScope.launch(vmErrorHandler) {
            // A cancelled IO batch must finish unwinding before its replacement starts.
            previous?.join()
            var reconcile = changed
            while (coverWorkActive && !_importing.value && !_syncingCatalog.value) {
                val remaining = coverIdleUntil - android.os.SystemClock.uptimeMillis()
                if (remaining > 0 || coverLoading.isNotEmpty() || foregroundCoverOperations > 0) {
                    delay(if (remaining > 0) remaining else coverQuietMs)
                    continue
                }
                if (reconcile) {
                    val previousSnapshot = coverSnapshot
                    val sameLibrary = snapshot === previousSnapshot || withContext(Dispatchers.Default) {
                        snapshot == previousSnapshot
                    }
                    if (!sameLibrary || customMap != coverCustomSnapshot) coverCursor = 0
                    coverSnapshot = snapshot
                    coverCustomSnapshot = customMap
                    if (snapshot.isEmpty()) {
                        nearbyCoverUrls = emptyList()
                        nearbyCoverCursor = 0
                    }
                    reconcile = false
                    continue
                }
                val nearby = nearbyCoverUrls
                val nearbyUrl = nearby.getOrNull(nearbyCoverCursor)
                val first = coverCursor
                if (nearbyUrl == null && first >= snapshot.size) break
                val end = (first + coverBatchSize).coerceAtMost(snapshot.size)
                var completed = false
                val work = launch(Dispatchers.IO) batchWork@ {
                    coverWorkMutex.withLock {
                        currentCoroutineContext().ensureActive()
                        if (nearbyUrl != null) {
                            app.imageLoader.execute(
                                ImageRequest.Builder(app).data(nearbyUrl)
                                    .diskCacheKey(nearbyUrl).size(192)
                                    .memoryCachePolicy(CachePolicy.DISABLED).build()
                            )
                        } else {
                            coverRepository.ensureCacheLoaded()
                            val currentCovers = _coverUrls.value
                            val batch = HashMap<String, String?>()
                            val candidates = ArrayList<LibraryGame>(end - first)
                            for (index in first until end) {
                                currentCoroutineContext().ensureActive()
                                val game = snapshot[index]
                                val key = "lib:${game.id}"
                                val custom = customMap[game.id]?.takeIf { File(it).exists() }
                                if (custom != null) {
                                    if (currentCovers[key] != custom) batch[key] = custom
                                    continue
                                }
                                val (known, url) = coverRepository.peekLibraryCover(game)
                                if (url != game.coverUrl?.trim() || url.isNullOrBlank()) {
                                    if (known && (!currentCovers.containsKey(key) || currentCovers[key] != url)) {
                                        batch[key] = url
                                    }
                                }
                                val effective = if (batch.containsKey(key)) batch[key] else currentCovers[key]
                                if (customMap[game.id].isNullOrBlank() &&
                                    url.isNullOrBlank() && effective.isNullOrBlank()
                                ) candidates += game
                            }
                            if (candidates.isNotEmpty()) {
                                val resolved = coverRepository.resolveIndexedBatch(candidates)
                                for ((key, url) in resolved) {
                                    val effective = if (batch.containsKey(key)) batch[key] else currentCovers[key]
                                    if (effective.isNullOrBlank()) batch[key] = url
                                }
                            }
                            currentCoroutineContext().ensureActive()
                            if (library.value !== snapshot || settings.value.customCovers != customMap ||
                                _importing.value || _syncingCatalog.value
                            ) return@batchWork
                            if (batch.isNotEmpty()) _coverUrls.update { current ->
                                val updates = batch.filter { (key, url) ->
                                    current[key] == currentCovers[key] &&
                                        current.containsKey(key) == currentCovers.containsKey(key) &&
                                        (!current.containsKey(key) || current[key] != url)
                                }
                                if (updates.isEmpty()) current else current + updates
                            }
                        }
                        currentCoroutineContext().ensureActive()
                        completed = true
                    }
                }
                prefetchBatchJob = work
                try {
                    work.join()
                } finally {
                    prefetchBatchJob = null
                }
                if (completed) {
                    if (nearbyUrl != null) {
                        if (nearbyCoverUrls === nearby) nearbyCoverCursor++
                    } else {
                        coverCursor = end
                        if (end == snapshot.size) _coverScanAt.value = System.currentTimeMillis()
                    }
                }
                delay(PREFETCH_GAP_MS)
            }
        }
    }

    fun cancelPrefetch() {
        prefetchBatchJob?.cancel()
        prefetchJob?.cancel()
    }

    /** Re-runs artwork lookup for one game; returns true when a cover was found. */
    suspend fun retryCover(game: LibraryGame): Boolean {
        onCoverNavigation()
        foregroundCoverOperations++
        try {
            val key = "lib:${game.id}"
            coverRepository.forgetLibraryCover(game.id, game.catalogId)
            val source = if (game.isCloudRom && isMissingCover(game)) game.copy(coverUrl = null) else game
            val url = try {
                coverRepository.coverForLibrary(source)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            _coverUrls.update { it + (key to url) }
            _coverScanAt.value = System.currentTimeMillis()
            if (!url.isNullOrBlank()) warmImageCache(url)
            return !url.isNullOrBlank()
        } finally {
            foregroundCoverOperations--
        }
    }

    private fun warmImageCache(link: String) {
        runCatching {
            app.imageLoader.enqueue(
                ImageRequest.Builder(app)
                    .data(if (link.startsWith("/")) File(link) else link)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .build()
            )
        }
    }

    /** Warm only the next row of already-resolved covers while the list is idle. */
    suspend fun cacheNearbyCovers(games: List<LibraryGame>) {
        if (!coverWorkActive || _importing.value || _syncingCatalog.value) return
        val covers = _coverUrls.value
        val prefs = settings.value
        val urls = games.mapNotNull { coverLink(it, prefs, covers)?.trim() }
            .filter { it.startsWith("https://", ignoreCase = true) }.distinct()
        if (urls == nearbyCoverUrls) return
        nearbyCoverUrls = urls
        nearbyCoverCursor = 0
        prefetchBatchJob?.cancel()
        prefetchCovers()
    }

    fun setCustomCover(gameId: String, uri: Uri) {
        viewModelScope.launch {
            val oldPath = settings.value.customCovers[gameId]
            val target = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        storeCustomCoverBytes(gameId, input, oldPath)
                    }
                }.getOrNull()
            }
            if (target == null) {
                emit(R.string.supporter_cover_failed)
                return@launch
            }
            settingsRepository.setCustomCover(gameId, target)
            _coverUrls.update { it + ("lib:$gameId" to target) }
            emit(R.string.supporter_cover_saved)
        }
    }

    /** Image results for the cover picker; scraped from the public image search page, no API key. */
    suspend fun searchCoverImages(query: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val term = query.trim()
            val withSuffix = if (term.lowercase(Locale.ROOT).endsWith("box art")) term else "$term box art"
            val encoded = URLEncoder.encode(withSuffix, "UTF-8")
            val connection = (URL("https://www.bing.com/images/search?q=$encoded&form=HDRSC2")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val html = try {
                connection.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(8192)
                    val out = StringBuilder()
                    while (out.length < 1_024_000) {
                        val read = reader.read(buffer)
                        if (read < 0) break
                        out.append(buffer, 0, read)
                    }
                    out.toString()
                }
            } finally {
                connection.disconnect()
            }
            Regex("murl&quot;:&quot;(.*?)&quot;")
                .findAll(html)
                .map {
                    it.groupValues[1]
                        .replace("&amp;", "&")
                        .replace("\\u0026", "&")
                        .trim()
                }
                .filter { it.startsWith("https://", ignoreCase = true) }
                .distinct()
                .take(24)
                .toList()
        }.getOrDefault(emptyList())
    }

    /** Downloads a web image and stores it as the game's custom cover. */
    fun setCustomCoverFromUrl(gameId: String, url: String) {
        viewModelScope.launch {
            val oldPath = settings.value.customCovers[gameId]
            val target = withContext(Dispatchers.IO) {
                if (!url.startsWith("https://", ignoreCase = true)) return@withContext null
                runCatching {
                    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 15_000
                        setRequestProperty("User-Agent", USER_AGENT)
                    }
                    try {
                        val type = connection.contentType?.lowercase(Locale.ROOT)
                        if (type != null && !type.startsWith("image/")) return@runCatching null
                        connection.inputStream.use { input ->
                            storeCustomCoverBytes(gameId, input, oldPath)
                        }
                    } finally {
                        connection.disconnect()
                    }
                }.getOrNull()
            }
            if (target == null) {
                emit(R.string.supporter_cover_failed)
                return@launch
            }
            settingsRepository.setCustomCover(gameId, target)
            _coverUrls.update { it + ("lib:$gameId" to target) }
            emit(R.string.supporter_cover_saved)
        }
    }

    private fun storeCustomCoverBytes(
        gameId: String,
        input: java.io.InputStream,
        oldPath: String?
    ): String? = storeScaledImageBytes(
        dirName = "covers",
        filePrefix = "custom_${gameId}_",
        input = input,
        maxDim = 1024,
        jpegQuality = 90,
        oldPath = oldPath
    )

    private fun storeScaledImageBytes(
        dirName: String,
        filePrefix: String,
        input: java.io.InputStream,
        maxDim: Int,
        jpegQuality: Int,
        oldPath: String?
    ): String? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        val maxBytes = 12 * 1024 * 1024
        while (true) {
            val read = input.read(buf)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        val bytes = out.toByteArray()
        if (bytes.size < 64) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        val largest = maxOf(decoded.width, decoded.height)
        val scaled = if (largest > maxDim) {
            val ratio = maxDim.toFloat() / largest.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            decoded
        }
        try {
            val dir = File(app.filesDir, dirName).apply { mkdirs() }
            val file = File(dir, "${filePrefix}${System.currentTimeMillis()}.jpg")
            com.retrobit.app.data.AtomicFiles.write(file) { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, stream)
            }
            if (oldPath != null && oldPath != file.absolutePath) {
                runCatching { File(oldPath).delete() }
            }
            return file.absolutePath
        } finally {
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
        }
    }

    fun clearCustomCover(gameId: String) {
        viewModelScope.launch {
            val old = settings.value.customCovers[gameId]
            settingsRepository.setCustomCover(gameId, null)
            _coverUrls.update { it - "lib:$gameId" }
            if (old != null) withContext(Dispatchers.IO) { runCatching { File(old).delete() } }
            emit(R.string.supporter_cover_cleared)
        }
    }

    /** Clears a custom cover and immediately looks for online art in its place. */
    suspend fun replaceCustomCoverWithLookup(game: LibraryGame): Boolean {
        val old = settings.value.customCovers[game.id]
        settingsRepository.setCustomCover(game.id, null)
        if (old != null) withContext(Dispatchers.IO) { runCatching { File(old).delete() } }
        _coverUrls.update { it - "lib:${game.id}" }
        return retryCover(game)
    }

    fun handleExternalLink(link: String) = prepareExternalImport {
        ExternalImportValidator(settings.value.allowExternalLocalNetwork).parseUri(link)
    }

    fun handleImportFiles(uris: List<Uri>, mimeType: String?) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val (packs, roms) = withContext(Dispatchers.IO) {
                uris.mapNotNull { com.retrobit.app.data.external.safeImportUri(it, app.packageName) }
                    .distinct().partition { uri ->
                        mimeType.equals(ExternalImportValidator.PACK_MIME_TYPE, true) ||
                            uri.lastPathSegment.orEmpty().endsWith(".rbpack", true) ||
                            (uri.scheme == "content" && isPackDocument(uri))
                    }
            }
            packs.forEach { uri ->
                prepareExternalImport {
                    val pack = externalImporter.readPack(uri, settings.value.allowExternalLocalNetwork)
                    ExternalImportRequest.Pack(pack.name, manifest = pack)
                }
            }
            if (roms.isNotEmpty()) importUris(roms)
        }
    }

    private fun isPackDocument(uri: Uri): Boolean {
        val resolver = app.contentResolver
        val type = runCatching { resolver.getType(uri) }.getOrNull()
        if (type.equals(ExternalImportValidator.PACK_MIME_TYPE, true)) return true
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { it.moveToFirst() && it.getString(0).orEmpty().endsWith(".rbpack", true) }
        }.getOrNull() == true
    }

    private val catalogLibraryMutex = Mutex()

    suspend fun addCustomCatalogSource(url: String, name: String): CustomCatalogSource {
        val source = ExternalImportValidator(settings.value.allowExternalLocalNetwork).source(url, name)
        catalogLibraryMutex.withLock { settingsRepository.addCustomCatalogSource(source) }
        return source
    }

    fun consumeOpenCatalogSource() {
        _openCatalogSource.value = null
    }

    fun removeCustomCatalogSource(source: CustomCatalogSource) {
        viewModelScope.launch(vmErrorHandler) {
            catalogLibraryMutex.withLock {
                libraryRepository.removeCloudGamesFromCatalog(source.url)
                settingsRepository.removeCustomCatalogSource(source)
                if (_openCatalogSource.value?.url == source.url) _openCatalogSource.value = null
            }
            refreshStorage()
        }
    }

    private suspend fun addCatalogCloudGames(games: List<LibraryGame>, catalogUrl: String?): List<LibraryGame>? =
        catalogLibraryMutex.withLock {
            if (catalogUrl != null && !settingsRepository.hasCustomCatalogSource(catalogUrl)) return@withLock null
            libraryRepository.addLibraryGames(games)
        }

    fun setAllowExternalLocalNetwork(allowed: Boolean) {
        viewModelScope.launch(vmErrorHandler) { settingsRepository.setAllowExternalLocalNetwork(allowed) }
    }

    suspend fun browseCatalog(
        source: CustomCatalogSource, console: String?, query: String, offset: Int, tag: String? = null
    ) =
        externalImporter.fetchCatalog(source, settings.value.allowExternalLocalNetwork, console,
            query.trim().takeIf { it.isNotEmpty() }, offset = offset, tag = tag,
            limit = if (DeviceClass.isConstrained(app)) 30 else 50)

    fun requestCatalogPack(source: CustomCatalogSource, pack: OpenCatalogPack) = prepareExternalImport {
        val manifest = externalImporter.fetchCatalogPack(source, pack, settings.value.allowExternalLocalNetwork)
        ExternalImportRequest.Pack(manifest.name, manifest = manifest, catalogUrl = source.url)
    }

    fun requestCatalogItem(
        item: RbPackItem,
        catalogUrl: String? = null,
        catalogBios: List<RbPackItem> = emptyList()
    ) = prepareExternalImport {
        val validated = ExternalImportValidator(settings.value.allowExternalLocalNetwork).validateItem(item, item.type)
        if (validated.type == "bios") ExternalImportRequest.Bios(validated)
        else ExternalImportRequest.Rom(validated, catalogUrl = catalogUrl, catalogBios = catalogBios)
    }

    private var preparingExternalCount = 0

    private fun prepareExternalImport(load: suspend () -> ExternalImportRequest) {
        preparingExternalCount++
        _preparingExternalImport.value = true
        viewModelScope.launch {
            try {
                settingsLoaded.first { it }
                val request = withContext(Dispatchers.IO) { load() }
                if (_pendingExternalImport.value == null) _pendingExternalImport.value = request
                else externalRequests.addLast(request)
            } catch (error: CancellationException) {
                throw error
            } catch (error: ExternalImportValidationException) {
                emit(error.messageResId)
            } catch (_: Exception) {
                emit(R.string.external_import_invalid)
            } finally {
                preparingExternalCount--
                _preparingExternalImport.value = preparingExternalCount > 0
            }
        }
    }

    fun cancelExternalImport(request: ExternalImportRequest) {
        if (_pendingExternalImport.value === request) _pendingExternalImport.value = externalRequests.removeFirstOrNull()
    }

    fun addCloudExternalImport(request: ExternalImportRequest) {
        if (_pendingExternalImport.value !== request || _importing.value) return
        cancelExternalImport(request)
        val entries: List<Triple<RbPackItem, String?, List<RbPackItem>>> = when (request) {
            is ExternalImportRequest.Rom -> listOf(Triple(request.item, request.catalogUrl, request.catalogBios))
            is ExternalImportRequest.Pack -> {
                val manifest = request.manifest ?: return
                manifest.items.map { Triple(it, request.catalogUrl, manifest.bios) }
            }
            else -> return
        }
        if (entries.isEmpty()) return
        completeOnboarding()
        viewModelScope.launch(vmErrorHandler) {
            val games = withContext(Dispatchers.IO) {
                val validator = ExternalImportValidator(settings.value.allowExternalLocalNetwork)
                entries.mapNotNull { (rawItem, catalogUrl, catalogBios) ->
                    runCatching {
                        val item = validator.validateItem(rawItem, "rom")
                        val payload = com.retrobit.app.data.external.CloudRomPayload(
                            item = item,
                            catalogUrl = catalogUrl,
                            bios = catalogBios.filter { it.console == item.console }
                        )
                        val title = item.title?.trim()?.takeIf { it.isNotEmpty() }
                            ?: item.filename.substringBeforeLast('.')
                        val cloudPath = "cloud://${item.console}/${item.filename.lowercase(java.util.Locale.ROOT)}:${item.url.hashCode()}"
                        val id = "cloud_" + java.security.MessageDigest.getInstance("SHA-256")
                            .digest(cloudPath.toByteArray())
                            .take(8).joinToString("") { "%02x".format(it) }
                        LibraryGame(
                            id = id,
                            title = title,
                            consoleId = item.console,
                            filePath = cloudPath,
                            fileName = item.filename,
                            coverUrl = item.boxart,
                            pendingEntry = externalImporter.encodeCloudPayload(payload)
                        )
                    }.getOrNull()
                }
            }
            val skippedInvalidCount = entries.size - games.size
            if (games.isNotEmpty()) {
                val added = addCatalogCloudGames(games, entries.first().second) ?: return@launch
                val targetGame = added.firstOrNull() ?: games.first()
                emit(R.string.cloud_game_added, if (added.isNotEmpty()) added.size else games.size,
                    skippedInvalidCount = skippedInvalidCount)
                refreshStorage()
                if (request is ExternalImportRequest.Rom) {
                    playLibrary(targetGame)
                }
            } else {
                emit(R.string.external_import_invalid, skippedInvalidCount = skippedInvalidCount)
            }
        }
    }

    fun addCloudItemsBulk(
        items: List<RbPackItem>,
        catalogUrl: String?,
        catalogBios: List<RbPackItem>
    ) {
        if (items.isEmpty() || _importing.value) return
        completeOnboarding()
        viewModelScope.launch(vmErrorHandler) {
            val games = withContext(Dispatchers.IO) {
                val validator = ExternalImportValidator(settings.value.allowExternalLocalNetwork)
                items.mapNotNull { rawItem ->
                    runCatching {
                        val item = validator.validateItem(rawItem, "rom")
                        val payload = com.retrobit.app.data.external.CloudRomPayload(
                            item = item,
                            catalogUrl = catalogUrl,
                            bios = catalogBios.filter { it.console == item.console }
                        )
                        val title = item.title?.trim()?.takeIf { it.isNotEmpty() }
                            ?: item.filename.substringBeforeLast('.')
                        val cloudPath = "cloud://${item.console}/${item.filename.lowercase(java.util.Locale.ROOT)}:${item.url.hashCode()}"
                        val id = "cloud_" + java.security.MessageDigest.getInstance("SHA-256")
                            .digest(cloudPath.toByteArray())
                            .take(8).joinToString("") { "%02x".format(it) }
                        LibraryGame(
                            id = id,
                            title = title,
                            consoleId = item.console,
                            filePath = cloudPath,
                            fileName = item.filename,
                            coverUrl = item.boxart,
                            pendingEntry = externalImporter.encodeCloudPayload(payload)
                        )
                    }.getOrNull()
                }
            }
            val skippedInvalidCount = items.size - games.size
            if (games.isNotEmpty()) {
                val added = addCatalogCloudGames(games, catalogUrl) ?: return@launch
                emit(R.string.cloud_game_added, if (added.isNotEmpty()) added.size else games.size,
                    skippedInvalidCount = skippedInvalidCount)
                refreshStorage()
            } else {
                emit(R.string.external_import_invalid, skippedInvalidCount = skippedInvalidCount)
            }
        }
    }

    private val _savingCloudGameId = MutableStateFlow<String?>(null)
    val savingCloudGameId: StateFlow<String?> = _savingCloudGameId.asStateFlow()

    private val _savingCloudProgress = MutableStateFlow<com.retrobit.app.data.external.CloudLoadProgress?>(null)
    val savingCloudProgress: StateFlow<com.retrobit.app.data.external.CloudLoadProgress?> = _savingCloudProgress.asStateFlow()

    fun cloudRomSize(game: LibraryGame): Long? {
        if (!game.isCloudRom) return null
        val payload = externalImporter.decodeCloudPayload(game.pendingEntry) ?: return null
        val partSizes = payload.item.files.mapNotNull { it.size?.takeIf { s -> s > 0L } }
        return when {
            partSizes.isNotEmpty() -> partSizes.sum()
            payload.item.size != null && payload.item.size > 0L -> payload.item.size
            else -> null
        }
    }

    fun saveCloudGamePermanently(game: LibraryGame) {
        if (!game.isCloudRom || _savingCloudGameId.value != null || _importing.value) return
        _savingCloudGameId.value = game.id
        _savingCloudProgress.value = com.retrobit.app.data.external.CloudLoadProgress(
            stage = com.retrobit.app.data.external.CloudLoadStage.GAME,
            filename = game.fileName,
            downloadedBytes = 0L,
            totalBytes = cloudRomSize(game)
        )
        viewModelScope.launch(vmErrorHandler) {
            try {
                wallet.refreshDailyRefill()
                val cost = if (arcadeWallet.value.hasUnlimitedPass) 0 else ArcadeWalletRepository.COST_CLOUD_SAVE
                val allowed = wallet.withCharge(cost) { commit ->
                    val permanent = externalImporter.persistCloudRomToLibrary(
                        game = game,
                        allowLocalNetwork = settings.value.allowExternalLocalNetwork,
                        onProgress = { _savingCloudProgress.value = it }
                    )
                    libraryRepository.updateGameStorage(game.id, permanent.absolutePath, null)
                    commit()
                }
                if (!allowed) {
                    showInsufficientTokens(cost)
                    return@launch
                }
                refreshStorage()
                emit(R.string.cloud_save_permanent_done)
            } catch (error: CancellationException) {
                throw error
            } catch (_: com.retrobit.app.data.external.CloudOfflineException) {
                emit(R.string.cloud_error_offline)
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                _savingCloudGameId.value = null
                _savingCloudProgress.value = null
            }
        }
    }

    private val _compactingStorage = MutableStateFlow(false)
    val compactingStorage: StateFlow<Boolean> = _compactingStorage.asStateFlow()

    fun compactLibraryStorage() {
        if (_compactingStorage.value || _importing.value) return
        _compactingStorage.value = true
        activeImportJob = viewModelScope.launch(vmErrorHandler) {
            try {
                val result = importer.compactLibraryRoms { _importProgress.value = it }
                if (result.compacted > 0) {
                    val freed = android.text.format.Formatter.formatShortFileSize(app, result.bytesSaved)
                    emit(R.string.storage_compact_result, result.compacted, freed)
                } else {
                    emit(R.string.storage_compact_none)
                }
            } catch (error: CancellationException) {
                if (importCancelledByUser) emit(R.string.import_cancelled)
                throw error
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                importCancelledByUser = false
                activeImportJob = null
                _importProgress.value = null
                _compactingStorage.value = false
                refreshStorage()
            }
        }
    }

    fun clearRomCache() {
        viewModelScope.launch(Dispatchers.IO) {
            importer.clearUnpackedRomCache()
            externalImporter.clearCloudRomCache()
            refreshStorage()
            emit(R.string.storage_cache_cleared)
        }
    }

    private val _catalogSyncProgress = MutableStateFlow<com.retrobit.app.data.external.CatalogShelfSyncProgress?>(null)
    val catalogSyncProgress: StateFlow<com.retrobit.app.data.external.CatalogShelfSyncProgress?> = _catalogSyncProgress.asStateFlow()

    private val _syncingCatalog = MutableStateFlow(false)
    val syncingCatalog: StateFlow<Boolean> = _syncingCatalog.asStateFlow()

    private val _catalogSyncFinished = MutableStateFlow(false)
    val catalogSyncFinished = _catalogSyncFinished.asStateFlow()

    fun consumeCatalogSyncFinished() {
        _catalogSyncFinished.value = false
    }

    private var catalogSyncJob: kotlinx.coroutines.Job? = null
    private var catalogSyncCancelledByUser = false

    fun syncCatalogToShelf(
        source: CustomCatalogSource,
        mode: com.retrobit.app.data.external.CatalogShelfSyncMode,
        consoles: Set<String> = emptySet()
    ) {
        if (mode == com.retrobit.app.data.external.CatalogShelfSyncMode.NONE || _syncingCatalog.value) return
        cancelPrefetch()
        _syncingCatalog.value = true
        catalogSyncCancelledByUser = false
        _catalogSyncProgress.value = com.retrobit.app.data.external.CatalogShelfSyncProgress(0, 0, 0)
        catalogSyncJob = viewModelScope.launch(vmErrorHandler) {
            var totalAdded = 0
            try {
                val skippedInvalidCount = externalImporter.fetchCatalogShelfPages(
                    source = source,
                    allowLocalNetwork = settings.value.allowExternalLocalNetwork,
                    verifiedOnly = mode == com.retrobit.app.data.external.CatalogShelfSyncMode.VERIFIED_ONLY,
                    consoles = consoles
                ) { batch, fetchedSoFar, total ->
                    val added = addCatalogCloudGames(batch, source.url)
                        ?: throw CancellationException("Catalog source was removed")
                    totalAdded += added.size
                    _catalogSyncProgress.value = com.retrobit.app.data.external.CatalogShelfSyncProgress(
                        addedSoFar = totalAdded,
                        fetchedSoFar = fetchedSoFar,
                        total = total
                    )
                }
                completeOnboarding()
                _catalogSyncFinished.value = true
                if (totalAdded > 0) {
                    emit(R.string.catalog_sync_done, totalAdded, skippedInvalidCount = skippedInvalidCount)
                } else {
                    emit(R.string.catalog_sync_already_added, skippedInvalidCount = skippedInvalidCount)
                }
            } catch (error: CancellationException) {
                if (catalogSyncCancelledByUser) emit(R.string.catalog_sync_cancelled)
                throw error
            } catch (_: Exception) {
                emit(R.string.catalog_sync_failed)
            } finally {
                if (totalAdded > 0) refreshStorage()
                catalogSyncCancelledByUser = false
                catalogSyncJob = null
                _catalogSyncProgress.value = null
                _syncingCatalog.value = false
            }
        }
    }

    fun cancelCatalogSync() {
        catalogSyncCancelledByUser = true
        catalogSyncJob?.cancel()
    }

    fun confirmExternalImport(
        request: ExternalImportRequest,
        catalogSyncMode: com.retrobit.app.data.external.CatalogShelfSyncMode = com.retrobit.app.data.external.CatalogShelfSyncMode.NONE,
        catalogConsoles: Set<String> = emptySet()
    ) {
        if (_pendingExternalImport.value !== request || _importing.value) return
        cancelExternalImport(request)
        if (request is ExternalImportRequest.CatalogFeed) {
            viewModelScope.launch(vmErrorHandler) {
                val saved = addCustomCatalogSource(request.source.url, request.source.name.orEmpty())
                if (catalogSyncMode == com.retrobit.app.data.external.CatalogShelfSyncMode.NONE) {
                    _openCatalogSource.value = saved
                    emit(R.string.catalog_source_added)
                } else {
                    syncCatalogToShelf(saved, catalogSyncMode, catalogConsoles)
                }
            }
            return
        }
        if (request is ExternalImportRequest.Pack && request.manifest == null) {
            prepareExternalImport {
                val manifest = externalImporter.fetchPack(
                    checkNotNull(request.manifestUrl), settings.value.allowExternalLocalNetwork
                )
                request.copy(name = manifest.name, manifest = manifest)
            }
            return
        }
        completeOnboarding()
        cancelPrefetch()
        _importing.value = true
        _importProgress.value = ImportProgress(scanning = true)
        activeImportJob = viewModelScope.launch {
            try {
                val cost = if (request is ExternalImportRequest.Rom || request is ExternalImportRequest.Pack) {
                    wallet.refreshDailyRefill()
                    wallet.externalImportCost(request, arcadeWallet.value.hasUnlimitedPass)
                } else 0
                val allowed = wallet.withCharge(cost) { commit ->
                    val result = externalImporter.import(
                        request, settings.value.allowExternalLocalNetwork, onFirstImported = commit
                    ) { progress ->
                        _externalImportProgress.value = progress
                        // Byte updates only affect the catalog's download bar.
                        val current = _importProgress.value
                        if (current?.current != progress.completedItems || current.fileName != progress.filename ||
                            current.total != progress.totalItems) {
                            _importProgress.value = ImportProgress(
                                progress.completedItems, progress.totalItems, progress.filename
                            )
                        }
                    }
                    emit(R.string.external_import_result, result.imported, result.skipped, result.failed)
                }
                if (!allowed) showInsufficientTokens(cost)
            } catch (error: CancellationException) {
                if (importCancelledByUser) emit(R.string.import_cancelled)
                throw error
            } catch (error: ExternalImportValidationException) {
                emit(error.messageResId)
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                importCancelledByUser = false
                activeImportJob = null
                _externalImportProgress.value = null
                _importProgress.value = null
                _importing.value = false
                refreshBiosFiles()
            }
        }
    }

    private var activeImportJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var importCancelledByUser: Boolean = false

    fun cancelImport() {
        val job = activeImportJob ?: return
        if (!job.isActive) return
        importCancelledByUser = true
        job.cancel()
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importLibrary { onProgress -> importer.importUris(uris, onProgress) }
    }

    fun importRomFolder(uri: Uri) {
        importLibrary { onProgress -> importer.importFolder(uri, onProgress) }
    }

    private fun importLibrary(runImport: suspend ((ImportProgress) -> Unit) -> ImportResult) {
        if (_importing.value) {
            emit(R.string.import_library_locked)
            return
        }
        completeOnboarding()
        cancelPrefetch()
        _importing.value = true
        _importProgress.value = ImportProgress(scanning = true)
        activeImportJob = viewModelScope.launch {
            try {
                val result = runImport { _importProgress.value = it }
                finishImport(result)
            } catch (error: CancellationException) {
                if (importCancelledByUser) emit(R.string.import_cancelled)
                throw error
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                importCancelledByUser = false
                activeImportJob = null
                _importing.value = false
                _importProgress.value = null
                refreshBiosFiles()
            }
        }
    }

    fun importRomZip(uri: Uri) = importRomZips(listOf(uri))

    fun importRomZips(uris: List<Uri>, lowStorage: Boolean = false) {
        if (uris.isEmpty()) return
        if (_importing.value) {
            emit(R.string.import_library_locked)
            return
        }
        // The main UI opens as soon as a ZIP is picked; the import keeps running in the
        // background with a non-blocking status pill instead of holding the user hostage.
        completeOnboarding()
        cancelPrefetch()
        _importing.value = true
        _importProgress.value = ImportProgress(scanning = true)
        activeImportJob = viewModelScope.launch(vmErrorHandler) {
            try {
                var merged: ImportResult? = null
                val progress = com.retrobit.app.data.ArchiveBatchProgress(uris.size)
                for ((index, uri) in uris.withIndex()) {
                    val pass = importer.importCollection(uri, lowStorage) {
                        _importProgress.value = progress.update(index, it)
                    }
                    _importProgress.value = progress.completed(index)
                    merged = merged?.let { acc -> mergeZipImportResults(acc, pass) } ?: pass
                }
                merged?.let(::finishZipImport)
            } catch (error: CancellationException) {
                if (importCancelledByUser) emit(R.string.import_cancelled)
                throw error
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                importCancelledByUser = false
                activeImportJob = null
                _importing.value = false
                _importProgress.value = null
                refreshBiosFiles()
            }
        }
    }

    private fun mergeZipImportResults(first: ImportResult, next: ImportResult): ImportResult {
        val consoles = LinkedHashMap(first.consoles)
        next.consoles.forEach { (id, count) -> consoles.merge(id, count, Int::plus) }
        return ImportResult(
            imported = first.imported + next.imported,
            skipped = first.skipped + next.skipped,
            failed = first.failed + next.failed,
            total = first.total + next.total,
            invalid = first.invalid && next.invalid,
            consoles = consoles,
            issue = next.issue ?: first.issue
        )
    }

    fun completeOnboarding() {
        viewModelScope.launch { settingsRepository.setOnboardingDone(true) }
    }

    /** One-shot trigger so the About screen can ask the root composable to re-show the intro. */
    private val _replayIntro = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val replayIntro = _replayIntro.asSharedFlow()

    fun replayIntroNow() {
        _replayIntro.tryEmit(Unit)
    }

    suspend fun markIntroShown() {
        settingsRepository.setIntroShown(true)
    }

    private fun emitImported(result: ImportResult, rejected: Int) {
        val singleConsole = result.consoles.size == 1
        val label = result.consoles.entries.joinToString(", ") { (id, count) ->
            val console = ConsoleCatalog.get(id)
            val name = if (singleConsole) console?.name ?: id else console?.shortName ?: id
            if (singleConsole) name else "$name ($count)"
        }
        val first = result.firstPass
        val retry = result.retryPass
        when {
            first != null && retry != null -> emit(
                R.string.import_summary_retried,
                result.imported, label,
                first.imported, first.skipped, first.failed,
                retry.imported, retry.skipped, retry.failed
            )
            rejected > 0 -> emit(R.string.import_summary_partial, result.imported, rejected, label)
            result.imported == 1 -> {
                val msg = UiMessage(R.string.import_success, listOf(label), result.lastGameId)
                _messages.tryEmit(msg)
            }
            else -> emit(R.string.import_summary, result.imported, label)
        }
    }

    private fun emitImportIssue(issue: ImportIssue): Boolean {
        val message = when (issue) {
            ImportIssue.TooManyEntries -> R.string.import_issue_entries
            ImportIssue.TooLarge -> R.string.import_issue_large
            ImportIssue.LowStorage -> R.string.import_issue_storage
            ImportIssue.ReadError -> R.string.import_issue_read
        }
        emit(message)
        return true
    }

    private fun finishImport(result: ImportResult) {
        refreshStorage()
        val rejected = result.skipped + result.failed
        when {
            result.imported > 0 -> emitImported(result, rejected)
            result.issue != null -> emitImportIssue(result.issue)
            result.skipped > 0 && result.failed == 0 -> emit(R.string.zip_import_already)
            result.failed > 0 -> emit(R.string.import_error)
            result.total == 0 -> emit(R.string.import_empty)
            else -> emit(R.string.import_error)
        }
    }

    private fun finishZipImport(result: ImportResult) {
        refreshStorage()
        val rejected = result.skipped + result.failed
        when {
            result.invalid -> emit(R.string.zip_import_invalid)
            result.imported > 0 -> emitImported(result, rejected)
            result.issue != null -> emitImportIssue(result.issue)
            result.skipped > 0 && result.failed == 0 -> emit(R.string.zip_import_already)
            result.total == 0 -> emit(R.string.zip_import_empty)
            else -> emit(R.string.import_error)
        }
    }

    fun removeLibraryGame(game: LibraryGame) {
        viewModelScope.launch {
            libraryRepository.removeLibraryGame(game.id)
            refreshStorage()
        }
    }

    fun removeLibrarySelection(consoleId: String?) {
        if (_importing.value || _syncingCatalog.value || _savingCloudGameId.value != null) return
        viewModelScope.launch(vmErrorHandler) {
            libraryRepository.removeLibrarySelection(consoleId)
            if (consoleId == null) {
                settingsRepository.clearCustomCatalogSources()
                _openCatalogSource.value = null
                withContext(Dispatchers.IO) { externalImporter.clearCloudRomCache() }
            }
            refreshStorage()
        }
    }

    fun clearLibrary() {
        viewModelScope.launch {
            libraryRepository.clearLibrary()
            refreshStorage()
        }
    }

    fun cleanUnusedRoms() {
        if (_importing.value) {
            emit(R.string.import_library_locked)
            return
        }
        viewModelScope.launch {
            val ready = kotlinx.coroutines.withTimeoutOrNull(15_000) {
                combine(libraryRepository.loaded, libraryRepository.loadError) { loaded, error ->
                    loaded to error
                }.first { (loaded, error) -> loaded || error }.first
            } == true
            if (!ready) {
                emit(R.string.library_load_error_desc)
                return@launch
            }
            val deleted = withContext(Dispatchers.IO) {
                val referenced = libraryRepository.allReferencedPaths().mapTo(HashSet()) { path ->
                    runCatching { File(path).canonicalPath }.getOrElse { File(path).absolutePath }
                }
                val roots = listOfNotNull(app.getExternalFilesDir("roms"), File(app.filesDir, "roms"))
                var count = 0
                for (rawRoot in roots) {
                    if (!rawRoot.isDirectory) continue
                    val root = runCatching { rawRoot.canonicalFile }.getOrElse { rawRoot.absoluteFile }
                    val keptTopEntries = HashSet<String>()
                    for (ref in referenced) {
                        val prefix = root.path + File.separator
                        if (!ref.startsWith(prefix)) continue
                        val rel = ref.removePrefix(prefix)
                        val segments = rel.split(File.separatorChar).filter { it.isNotEmpty() }
                        val keepPath = when {
                            segments.size >= 2 -> File(File(root, segments[0]), segments[1]).path
                            segments.size == 1 -> File(root, segments[0]).path
                            else -> null
                        }
                        if (keepPath != null) keptTopEntries += keepPath
                    }
                    val consoleDirs = root.listFiles() ?: continue
                    for (child in consoleDirs) {
                        if (child.name == ".import") continue
                        if (!child.isDirectory) {
                            if (child.path !in keptTopEntries && runCatching { child.delete() }.getOrDefault(false)) {
                                count++
                            }
                            continue
                        }
                        val entries = child.listFiles() ?: continue
                        for (entry in entries) {
                            if (entry.name.startsWith(".prepare-")) continue
                            if (entry.path in keptTopEntries) continue
                            if (entry.isDirectory) {
                                val fileCount = entry.walkTopDown().count { it.isFile }
                                if (runCatching { entry.deleteRecursively() }.getOrDefault(false)) {
                                    count += fileCount
                                }
                            } else if (runCatching { entry.delete() }.getOrDefault(false)) {
                                count++
                            }
                        }
                    }
                }
                count
            }
            refreshStorage()
            if (deleted > 0) emit(R.string.storage_unused_roms_cleaned, deleted)
            else emit(R.string.storage_no_unused_roms)
        }
    }

    fun playLibrary(game: LibraryGame, onLaunched: () -> Unit = {}) {
        if (_importing.value) {
            emit(R.string.import_library_locked)
            return
        }
        val console = ConsoleCatalog.get(game.consoleId)
        if (console == null) {
            emit(R.string.launch_failed)
            return
        }
        if (game.isCloudRom) {
            if (console.cores.isEmpty()) {
                emit(R.string.external_player_required)
                return
            }
            if (launchInternalPlayer(game.id)) onLaunched()
            return
        }
        if (!game.filePath.startsWith("content://") && !File(game.filePath).exists()) {
            emit(R.string.file_missing)
            return
        }
        if (useInternalPlayer()) {
            if (console.cores.isEmpty()) {
                emit(R.string.external_player_required)
                return
            }
            if (launchInternalPlayer(game.id)) onLaunched()
            return
        }
        viewModelScope.launch {
            val preferred = settings.value.defaultEmulator
                .takeIf { it.isNotBlank() && EmulatorManager.supportsConsole(it, game.consoleId) }
                ?: EmulatorManager.preferredFor(app, game.consoleId)
            val result = withContext(Dispatchers.IO) {
                val file = if (game.filePath.startsWith("content://") || game.pendingEntry != null) {
                    importer.prepareRom(game)
                } else {
                    File(game.filePath)
                }
                if (file == null) EmulatorManager.LaunchResult.MISSING_FILE
                else EmulatorManager.launchFile(app, file, game.consoleId, preferred)
            }
            when (result) {
                EmulatorManager.LaunchResult.STARTED -> {
                    onLaunched()
                    libraryRepository.markPlayed(game.id)
                }
                EmulatorManager.LaunchResult.MISSING_FILE -> emit(R.string.file_missing)
                EmulatorManager.LaunchResult.NO_TARGET -> emit(R.string.no_emulator_title)
                EmulatorManager.LaunchResult.FAILED -> emit(R.string.launch_failed)
            }
        }
    }

    /** Launches a game by library ID; used by the post-import snackbar action. */
    fun launchGame(gameId: String) {
        val game = library.value.find { it.id == gameId } ?: return
        playLibrary(game)
    }

    private fun useInternalPlayer(): Boolean =
        settings.value.playerMode == SettingsData.PLAYER_INTERNAL

    private val lastInternalLaunchMs = java.util.concurrent.atomic.AtomicLong(0L)

    private fun launchInternalPlayer(libraryId: String): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        val prev = lastInternalLaunchMs.get()
        if (now - prev < 2000L || !lastInternalLaunchMs.compareAndSet(prev, now)) return false
        val intent = Intent(app, RetroPlayerActivity::class.java)
            .putExtra(RetroPlayerActivity.EXTRA_LIBRARY_ID, libraryId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { app.startActivity(intent) }
            .onFailure {
                lastInternalLaunchMs.set(0L)
                emit(R.string.launch_failed)
            }.isSuccess
    }

    val builtinCores: List<LibretroCore> = com.retrobit.app.data.CoreManager.CORES

    fun refreshCores() {
        _installedCores.value = coreManager.installedConsoleIds()
        _legacyCoresBytes.value = coreManager.legacyDownloadsSize()
    }

    fun removeLegacyCores() {
        viewModelScope.launch {
            coreManager.deleteLegacyDownloads()
            refreshCores()
            refreshStorage()
            emit(R.string.cores_removed)
        }
    }

    // endregion

    // region favorites

    fun toggleLibraryFavorite(game: LibraryGame) {
        viewModelScope.launch {
            val now = libraryRepository.toggleLibraryFavorite(game.id, game.catalogId)
            emit(if (now) R.string.favorite_added else R.string.favorite_removed)
        }
    }

    // endregion


    // region settings and system

    fun setLanguage(language: String) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
        }
    }

    fun startLiveThemePreview(themeId: String, label: String, durationSeconds: Int = 12) {
        if (settings.value.supporterUnlocked) {
            setTheme(themeId)
            return
        }
        startLivePreview(SupporterLivePreview(themeId = themeId, label = label, secondsRemaining = durationSeconds))
    }

    fun startLivePalettePreview(paletteId: String, label: String, durationSeconds: Int = 12) {
        if (settings.value.supporterUnlocked) {
            setMaterialPalette(paletteId)
            return
        }
        startLivePreview(SupporterLivePreview(paletteId = paletteId, label = label, secondsRemaining = durationSeconds))
    }

    private fun startLivePreview(initial: SupporterLivePreview) {
        livePreviewJob?.cancel()
        _livePreview.value = initial
        livePreviewJob = viewModelScope.launch {
            var remaining = initial.secondsRemaining
            while (remaining > 0) {
                delay(1_000L)
                remaining--
                if (remaining > 0) {
                    _livePreview.update { it?.copy(secondsRemaining = remaining) }
                }
            }
            _livePreview.value = null
        }
    }

    fun clearLivePreview() {
        livePreviewJob?.cancel()
        livePreviewJob = null
        _livePreview.value = null
    }

    fun markReviewPrompted(nowMs: Long) {
        viewModelScope.launch { settingsRepository.markReviewPrompted(nowMs) }
    }

    fun clearPendingReviewPrompt() {
        viewModelScope.launch { settingsRepository.clearPendingReviewPrompt() }
    }

    fun setTheme(themeId: String) {
        clearLivePreview()
        viewModelScope.launch { settingsRepository.setTheme(themeId) }
    }

    fun setMaterialPalette(paletteId: String) {
        if (!settings.value.supporterUnlocked && paletteId != SettingsData.PALETTE_ORION) return
        clearLivePreview()
        viewModelScope.launch { settingsRepository.setMaterialPalette(paletteId) }
    }

    fun setDefaultEmulator(packageName: String) {
        viewModelScope.launch { settingsRepository.setDefaultEmulator(packageName) }
    }

    fun setPlayerMode(mode: String) {
        viewModelScope.launch {
            settingsRepository.setPlayerMode(mode)
            emit(R.string.saved)
        }
    }

    fun setLayoutMode(mode: String) {
        viewModelScope.launch { settingsRepository.setLayoutMode(mode) }
    }

    fun setDefaultShader(shader: String) {
        if (shader in SettingsData.SUPPORTER_SHADERS && !settings.value.supporterUnlocked) return
        viewModelScope.launch { settingsRepository.setDefaultShader(shader) }
    }

    fun setGamepadDeadzone(value: Float) {
        viewModelScope.launch { settingsRepository.setGamepadDeadzone(value) }
    }

    fun setGamepadAnalogCurve(curve: String) {
        viewModelScope.launch { settingsRepository.setGamepadAnalogCurve(curve) }
    }

    fun setGamepadTriggerThreshold(value: Float) {
        viewModelScope.launch { settingsRepository.setGamepadTriggerThreshold(value) }
    }

    fun setGamepadAxisInvert(leftX: Boolean, leftY: Boolean, rightX: Boolean, rightY: Boolean) {
        viewModelScope.launch { settingsRepository.setGamepadAxisInvert(leftX, leftY, rightX, rightY) }
    }

    fun setGamepadRumble(enabled: Boolean, strength: Float) {
        viewModelScope.launch { settingsRepository.setGamepadRumble(enabled, strength) }
    }

    fun setGamepadTurbo(rateHz: Int, keys: Set<Int>) {
        viewModelScope.launch { settingsRepository.setGamepadTurbo(rateHz, keys) }
    }

    fun setGamepadConsolePreset(consoleId: String, preset: String) {
        viewModelScope.launch { settingsRepository.setGamepadConsolePreset(consoleId, preset) }
    }

    fun setGamepadPauseOnDisconnect(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setGamepadPauseOnDisconnect(enabled) }
    }

    fun setKeyboardPlayerEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeyboardPlayerEnabled(enabled) }
    }

    fun setTouchFloatingDpad(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTouchFloatingDpad(enabled) }
    }

    fun setPs1BiosMode(mode: String) {
        viewModelScope.launch { settingsRepository.setPs1BiosMode(mode) }
    }

    fun setNeoGeoBiosMode(mode: String) {
        viewModelScope.launch { settingsRepository.setNeoGeoBiosMode(mode) }
    }

    fun clearGamepadForGame(gameId: String) {
        viewModelScope.launch { settingsRepository.clearGamepadForGame(gameId) }
    }

    // region Arcade and supporter

    fun openArcadeShop() { _arcadeShopVisible.value = true }
    fun closeArcadeShop() { _arcadeShopVisible.value = false }
    fun consumeInAppReview() = ArcadeReviewTrigger.consume()

    fun checkPendingReviewAndShop() {
        if (ArcadeShopNavigator.consume()) openArcadeShop()
    }

    private fun showInsufficientTokens(cost: Int) {
        emit(R.string.arcade_tokens_needed, cost)
        openArcadeShop()
    }

    fun refreshBilling() {
        checkPendingReviewAndShop()
        refreshArcadeStore()
    }

    fun refreshArcadeStore() {
        viewModelScope.launch(vmErrorHandler) { wallet.refreshDailyRefill() }
        runCatching { arcadeStore.refresh() }
    }

    fun buyArcadeProduct(activity: Activity, offerKey: String) {
        runCatching { arcadeStore.purchase(activity, offerKey) }
            .onFailure { emit(R.string.supporter_purchase_failed) }
    }

    fun restoreArcadePurchases() {
        runCatching { arcadeStore.restore() }
            .onFailure { emit(R.string.supporter_store_unavailable) }
    }

    fun debugArcadeGrantTokens(delta: Int) {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        viewModelScope.launch(vmErrorHandler) { wallet.debugGrantTokens(delta) }
    }

    fun debugArcadeSetTokens(value: Int) {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        viewModelScope.launch(vmErrorHandler) { wallet.debugSetTokens(value) }
    }

    fun debugArcadeToggleUnlimited() {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        viewModelScope.launch(vmErrorHandler) { wallet.debugToggleUnlimited() }
    }

    fun debugArcadeReset() {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        viewModelScope.launch(vmErrorHandler) { wallet.debugResetWallet() }
    }

    private fun handleArcadeResult(result: ArcadeStoreResult) {
        when (result) {
            is ArcadeStoreResult.Prices -> {
                _arcadePrices.value = result.offers
                _supporterPrice.value = result.offers[ArcadeProducts.SUPPORTER_PACK]?.formatted
            }
            is ArcadeStoreResult.TokensPurchased -> emit(R.string.arcade_purchase_success_tokens, result.amount)
            is ArcadeStoreResult.CloudPassSynced -> viewModelScope.launch(vmErrorHandler) {
                if (wallet.syncCloudPass(result.active)) emit(R.string.arcade_purchase_success_pass)
            }
            is ArcadeStoreResult.SupporterPurchased ->
                handlePurchaseResult(SupporterPurchaseResult.Purchased(SettingsData.SUPPORTER_SOURCE_PLAY))
            ArcadeStoreResult.Pending -> {
                // Play already presents its pending-payment sheet. The Supporter screen's
                // pending label must only be used for a pending supporter_pack.
                if ((arcadeStore as? SupporterInventory)?.supporterPending == true) {
                    handlePurchaseResult(SupporterPurchaseResult.Pending)
                }
            }
            ArcadeStoreResult.StoreUnavailable -> emit(R.string.supporter_store_unavailable)
            ArcadeStoreResult.RestoredNone -> emit(R.string.supporter_restore_not_found)
            is ArcadeStoreResult.Failed -> emit(R.string.supporter_purchase_failed)
        }
    }

    fun purchaseSupporter(activity: Activity) {
        buyArcadeProduct(activity, ArcadeProducts.SUPPORTER_PACK)
    }

    fun restoreSupporter() {
        restoreArcadePurchases()
    }

    /** Toggles Supporter state in -PsupporterTestUnlock=true QA builds so both locked and unlocked paths stay testable. */
    fun setTestSupporterUnlocked(unlocked: Boolean) {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        viewModelScope.launch {
            settingsRepository.setSupporter(
                unlocked,
                if (unlocked) SettingsData.SUPPORTER_SOURCE_TEST else ""
            )
            if (unlocked) emit(R.string.supporter_unlocked_msg)
        }
    }

    fun setSupporterName(name: String, listed: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSupporterName(name, listed)
            emit(R.string.saved)
        }
    }

    fun setLibraryShelf(enabled: Boolean) {
        if (!settings.value.supporterUnlocked) return
        viewModelScope.launch { settingsRepository.setLibraryShelf(enabled) }
    }

    fun setCoverSize(size: String) {
        if (!settings.value.supporterUnlocked) return
        viewModelScope.launch { settingsRepository.setCoverSize(size) }
    }

    fun setAttractMode(enabled: Boolean) {
        if (!settings.value.supporterUnlocked) return
        viewModelScope.launch { settingsRepository.setAttractMode(enabled) }
    }

    fun setUiScanlines(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setUiScanlines(enabled) }
    }

    fun setSupporterAmbientFx(enabled: Boolean) {
        if (!settings.value.supporterUnlocked) return
        viewModelScope.launch { settingsRepository.setSupporterAmbientFx(enabled) }
    }

    fun setConsoleBackdropPreset(consoleId: String, preset: String) {
        if (!settings.value.supporterUnlocked) return
        com.retrobit.app.data.SessionBackdropRoll.override(consoleId, preset)
        viewModelScope.launch {
            val current = settings.value.consoleBackdrops[consoleId]
            val oldCustom = current?.takeIf { it.startsWith(SettingsData.BACKDROP_CUSTOM_PREFIX) }
                ?.removePrefix(SettingsData.BACKDROP_CUSTOM_PREFIX)
            settingsRepository.setConsoleBackdrop(consoleId, preset)
            if (oldCustom != null) {
                withContext(Dispatchers.IO) { runCatching { File(oldCustom).delete() } }
            }
        }
    }

    fun setRandomBackdropOnLaunch(enabled: Boolean) {
        if (!settings.value.supporterUnlocked) return
        if (enabled) com.retrobit.app.data.SessionBackdropRoll.reroll()
        viewModelScope.launch { settingsRepository.setRandomBackdropOnLaunch(enabled) }
    }

    fun importCustomConsoleBackdrop(consoleId: String, uri: Uri) {
        if (!settings.value.supporterUnlocked) return
        viewModelScope.launch {
            val current = settings.value.consoleBackdrops[consoleId]
            val oldCustom = current?.takeIf { it.startsWith(SettingsData.BACKDROP_CUSTOM_PREFIX) }
                ?.removePrefix(SettingsData.BACKDROP_CUSTOM_PREFIX)
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        storeScaledImageBytes(
                            dirName = "custom_backdrops",
                            filePrefix = "backdrop_${consoleId}_",
                            input = input,
                            maxDim = 1600,
                            jpegQuality = 88,
                            oldPath = oldCustom
                        )
                    }
                }.getOrNull()
            }
            if (savedPath == null) {
                emit(R.string.supporter_backdrop_failed)
                return@launch
            }
            settingsRepository.setConsoleBackdrop(consoleId, SettingsData.BACKDROP_CUSTOM_PREFIX + savedPath)
            emit(R.string.supporter_backdrop_saved)
        }
    }

    fun clearCustomConsoleBackdrop(consoleId: String) {
        viewModelScope.launch {
            val current = settings.value.consoleBackdrops[consoleId]
            val oldCustom = current?.takeIf { it.startsWith(SettingsData.BACKDROP_CUSTOM_PREFIX) }
                ?.removePrefix(SettingsData.BACKDROP_CUSTOM_PREFIX)
            settingsRepository.setConsoleBackdrop(consoleId, null)
            if (oldCustom != null) {
                withContext(Dispatchers.IO) { runCatching { File(oldCustom).delete() } }
            }
            emit(R.string.supporter_backdrop_reset)
        }
    }

    fun setRetroThemeTest(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setRetroThemeTest(enabled) }
    }

    internal fun setUiEffect(effect: com.retrobit.app.data.UiEffect, enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setUiEffect(effect, enabled) }
    }

    fun setCoolAnimations(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCoolAnimations(enabled) }
    }

    fun setHideEmptyConsoles(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHideEmptyConsoles(enabled) }
    }

    fun setShowGameCorner(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowGameCorner(enabled) }
    }

    fun setTouchSize(size: String) {
        viewModelScope.launch { settingsRepository.setTouchSize(size) }
    }

    fun setTouchOpacity(opacity: String) {
        viewModelScope.launch { settingsRepository.setTouchOpacity(opacity) }
    }

    fun setTouchHaptics(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTouchHaptics(enabled) }
    }

    fun setTouchHapticsRelease(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTouchHapticsRelease(enabled) }
    }

    fun setPortraitFill(fill: String) {
        viewModelScope.launch { settingsRepository.setPortraitFill(fill) }
    }

    fun setConsoleTouchTheme(consoleId: String, theme: String?) {
        if (theme != null && theme != SettingsData.TOUCH_THEME_MINIMAL && !settings.value.supporterUnlocked) return
        viewModelScope.launch { settingsRepository.setConsoleTouchTheme(consoleId, theme) }
    }

    fun setTouchTheme(theme: String) {
        if (theme != SettingsData.TOUCH_THEME_MINIMAL && !settings.value.supporterUnlocked) return
        viewModelScope.launch { settingsRepository.setTouchTheme(theme) }
    }

    fun setTouchSensitivity(sensitivity: String) {
        viewModelScope.launch { settingsRepository.setTouchSensitivity(sensitivity) }
    }

    fun setTouchPreset(consoleId: String, preset: String) {
        viewModelScope.launch { settingsRepository.setTouchPreset(consoleId, preset) }
    }

    fun setTouchLayout(consoleId: String, portrait: Boolean, layout: TouchOrientationLayout) {
        viewModelScope.launch { settingsRepository.setTouchLayout(consoleId, portrait, layout) }
    }

    fun setUiSounds(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setUiSounds(enabled) }
    }

    fun recordMiniGameScore(gameId: String, score: Int) {
        viewModelScope.launch { settingsRepository.recordMiniGameScore(gameId, score) }
    }

    private fun handlePurchaseResult(result: SupporterPurchaseResult) {
        when (result) {
            is SupporterPurchaseResult.Price -> _supporterPrice.value = result.label
            is SupporterPurchaseResult.Purchased -> {
                _supporterPending.value = false
                val preview = _livePreview.value
                clearLivePreview()
                viewModelScope.launch(vmErrorHandler) {
                    val current = settingsRepository.storedSettings.first()
                    if (!current.supporterUnlocked || current.supporterSource != result.source) {
                        settingsRepository.setSupporter(true, result.source)
                    }
                    preview?.themeId?.let { settingsRepository.setTheme(it) }
                    preview?.paletteId?.let { settingsRepository.setMaterialPalette(it) }
                    if (result.source == SettingsData.SUPPORTER_SOURCE_PLAY && wallet.claimSupporterCampaignBonusOnce()) {
                        emit(R.string.arcade_purchase_success_supporter_bonus)
                    } else if (!current.supporterUnlocked) {
                        emit(R.string.supporter_unlocked_msg)
                    }
                }
            }
            SupporterPurchaseResult.Pending -> {
                _supporterPending.value = true
                emit(R.string.supporter_purchase_pending)
            }
            SupporterPurchaseResult.NotFound -> emit(R.string.supporter_restore_not_found)
            SupporterPurchaseResult.StoreUnavailable -> {
                _supporterPrice.value = null
                emit(R.string.supporter_store_unavailable)
            }
            SupporterPurchaseResult.Unavailable -> _supporterPrice.value = null
            is SupporterPurchaseResult.EntitlementSynced -> {
                if (!result.active) {
                    _supporterPending.value = false
                    viewModelScope.launch(vmErrorHandler) {
                        val current = settingsRepository.storedSettings.first()
                        val stalePlayUnlock = current.supporterSource == SettingsData.SUPPORTER_SOURCE_PLAY &&
                            !BuildConfig.SUPPORTER_TEST_UNLOCK
                        if (current.supporterUnlocked && stalePlayUnlock) {
                            settingsRepository.setSupporter(false, "")
                        }
                    }
                }
            }
            is SupporterPurchaseResult.Failed -> emit(R.string.supporter_purchase_failed)
        }
    }

    // endregion

    val saveBackupManager get() = container.saveBackupManager

    private val _saveBackups = MutableStateFlow<List<SaveBackup>>(emptyList())
    val saveBackups: StateFlow<List<SaveBackup>> = _saveBackups.asStateFlow()

    fun refreshSaveBackups() {
        viewModelScope.launch {
            _saveBackups.value = saveBackupManager.listBackups()
        }
    }

    fun backupSaves() {
        viewModelScope.launch {
            val outcome = saveBackupManager.createBackupOutcome()
            val result = outcome.result
            if (result != null) {
                refreshSaveBackups()
                emit(R.string.backup_success, result.backup.name)
            } else {
                val message = when (outcome.failure) {
                    SaveOpFailure.NoSaves -> R.string.backup_no_saves
                    SaveOpFailure.StorageFull -> R.string.backup_failed_storage
                    SaveOpFailure.AccessDenied -> R.string.backup_failed_access
                    else -> R.string.backup_failed
                }
                emit(message)
            }
        }
    }

    fun restoreSaves(backup: SaveBackup) {
        viewModelScope.launch {
            val hasSaves = withContext(Dispatchers.IO) {
                container.coreManager.savesDirectory.walkTopDown().any { it.isFile }
            }
            if (hasSaves) {
                // The safety backup is a precondition: never replace saves without one.
                val safety = saveBackupManager.createBackupOutcome()
                if (safety.result == null) {
                    val message = when (safety.failure) {
                        SaveOpFailure.StorageFull -> R.string.backup_failed_storage
                        SaveOpFailure.AccessDenied -> R.string.backup_failed_access
                        else -> R.string.backup_failed
                    }
                    emit(message)
                    return@launch
                }
            }
            val outcome = saveBackupManager.restoreBackupOutcome(backup)
            if (outcome.count > 0) {
                refreshStorage()
                emit(R.string.restore_success, outcome.count)
            } else {
                val message = when (outcome.failure) {
                    SaveOpFailure.NoSaves -> R.string.restore_empty
                    SaveOpFailure.CorruptBackup -> R.string.restore_failed_corrupt
                    SaveOpFailure.StorageFull -> R.string.restore_failed_storage
                    SaveOpFailure.AccessDenied -> R.string.restore_failed_access
                    else -> R.string.restore_failed_transaction
                }
                emit(message)
            }
        }
    }

    fun setGamepadLayout(layout: String) {
        viewModelScope.launch { settingsRepository.setGamepadLayout(layout) }
    }

    fun setGamepadDeviceLayout(descriptor: String, layout: String?) {
        viewModelScope.launch { settingsRepository.setGamepadDeviceLayout(descriptor, layout) }
    }

    fun setGamepadDevicePlayer(descriptor: String, player: Int?) {
        viewModelScope.launch { settingsRepository.setGamepadDevicePlayer(descriptor, player) }
    }

    fun setGamepadCustomMapping(mapping: Map<Int, Int>) {
        viewModelScope.launch {
            settingsRepository.setGamepadCustomMapping(mapping)
            emit(R.string.gamepad_remap_saved)
        }
    }

    fun setConsoleGamepadMapping(consoleId: String, mapping: Map<Int, Int>) {
        viewModelScope.launch {
            val existing = settings.value.gamepadConsoleOverrides[consoleId]
                ?: com.retrobit.app.data.GamepadPrefs()
            settingsRepository.applyGamepadToConsole(consoleId, existing.copy(mapping = mapping), emptyList())
            emit(R.string.gamepad_remap_saved)
        }
    }

    fun setConfirmExit(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setConfirmExit(enabled) }
    }

    fun setScreenSize(value: String) {
        viewModelScope.launch { settingsRepository.setScreenSize(value) }
    }

    fun setViewportAlignment(value: String) {
        viewModelScope.launch { settingsRepository.setViewportAlignment(value) }
    }

    fun setSmoothSound(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSmoothSound(enabled) }
    }

    fun setFfAudioMode(mode: Int) {
        viewModelScope.launch { settingsRepository.setFfAudioMode(mode) }
    }

    fun exportGameSave(gameId: String, targetUri: Uri) {
        viewModelScope.launch {
            val ok = com.retrobit.app.data.SaveBackupManager.exportGameSave(
                app, coreManager.savesDirectory, gameId, targetUri
            )
            emit(if (ok) R.string.save_export_game_ok else R.string.save_import_game_failed)
        }
    }

    fun importGameSave(gameId: String, sourceUri: Uri) {
        viewModelScope.launch {
            val ok = com.retrobit.app.data.SaveBackupManager.importGameSave(
                app, coreManager.savesDirectory, gameId, sourceUri
            )
            emit(if (ok) R.string.save_import_game_ok else R.string.save_import_game_failed)
        }
    }

    fun deleteBiosFile(fileName: String) {
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) { coreManager.deleteBios(fileName) }
            if (removed) {
                refreshBiosFiles()
            }
        }
    }

    fun refreshBiosFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            val names = coreManager.installedBiosNames()
            val firmware = com.retrobit.app.data.NeoGeoFirmware.read(coreManager.systemDirectory)
            _biosChecklist.value = coreManager.biosChecklist(names, firmware)
            _biosFiles.value = names
            _neoFirmware.value = firmware
        }
    }

    fun importBiosFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = coreManager.importBiosUris(app, uris)
            refreshBiosFiles()
            if (imported > 0) emit(R.string.bios_import_success, imported)
            else emit(R.string.bios_import_failed)
        }
    }

    fun refreshEmulators() {
        viewModelScope.launch(Dispatchers.IO + vmErrorHandler) {
            _emulators.value = EmulatorManager.installedEmulators(app)
        }
    }

    fun refreshStorage() {
        storageRefreshJob?.cancel()
        storageRefreshJob = viewModelScope.launch {
            val usage = withContext(Dispatchers.IO) {
                val roots = listOfNotNull(app.getExternalFilesDir("roms"), File(app.filesDir, "roms"))
                StorageUsage(
                    coresBytes = coreManager.bundledSize() + coreManager.legacyDownloadsSize(),
                    savesBytes = folderBytes(coreManager.savesDirectory),
                    coversBytes = folderBytes(File(app.cacheDir, "image_cache")),
                    romsBytes = roots.sumOf { folderBytes(it) }
                )
            }
            _storageBytes.value = usage.romsBytes
            _storageUsage.value = usage
        }
    }

    fun refreshCorruptSettings() {
        viewModelScope.launch {
            _corruptSettings.value = runCatching {
                settingsRepository.corruptSettingsBackups()
            }.getOrDefault(emptyList())
        }
    }

    fun restoreCorruptSetting(id: String) {
        viewModelScope.launch {
            val restored = runCatching { settingsRepository.restoreCorruptSetting(id) }
                .getOrDefault(false)
            refreshCorruptSettings()
            emit(if (restored) R.string.corrupt_setting_restored else R.string.corrupt_setting_action_failed)
        }
    }

    fun deleteCorruptSetting(id: String) {
        viewModelScope.launch {
            val deleted = runCatching { settingsRepository.deleteCorruptSetting(id) }.isSuccess
            refreshCorruptSettings()
            emit(if (deleted) R.string.corrupt_setting_deleted else R.string.corrupt_setting_action_failed)
        }
    }

    /** Only the app's own cover cache is cleared; saves, cores and ROM files are left untouched. */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearCoverCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val loader = coil.Coil.imageLoader(app)
                loader.memoryCache?.clear()
                val cache = loader.diskCache
                if (cache != null) cache.clear() else File(app.cacheDir, "image_cache").deleteRecursively()
            }
            refreshStorage()
            emit(R.string.storage_covers_cleared)
        }
    }

    fun setStartupBehavior(value: String) {
        viewModelScope.launch { container.settingsRepository.setStartupBehavior(value) }
    }

    fun setAutoSaveState(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSaveState(enabled) }
    }

    fun setLibrarySort(sort: String) {
        viewModelScope.launch { settingsRepository.setLibrarySort(sort) }
    }

    fun setConsoleSort(sort: String) {
        viewModelScope.launch { settingsRepository.setConsoleSort(sort) }
    }

    fun setConsoleCustomOrder(ids: List<String>) {
        viewModelScope.launch { settingsRepository.setConsoleCustomOrder(ids) }
    }

    private suspend fun folderBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        val context = currentCoroutineContext()
        return dir.walkTopDown().sumOf { entry ->
            context.ensureActive()
            if (entry.isFile) entry.length() else 0L
        }
    }

    private fun emit(@StringRes resId: Int, vararg args: Any, skippedInvalidCount: Int = 0) {
        _messages.tryEmit(UiMessage(resId, args.toList(), skippedInvalidCount = skippedInvalidCount))
    }

    // endregion
}
