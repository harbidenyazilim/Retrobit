package com.retrobit.app

import android.app.Activity
import android.app.Application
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
import com.retrobit.app.data.SupporterKeys
import com.retrobit.app.data.TouchOrientationLayout
import com.retrobit.app.data.external.CustomCatalogSource
import com.retrobit.app.data.external.ExternalImportProgress
import com.retrobit.app.data.external.ExternalImportRequest
import com.retrobit.app.data.external.ExternalImportValidationException
import com.retrobit.app.data.external.ExternalImportValidator
import com.retrobit.app.data.external.OpenCatalogPack
import com.retrobit.app.data.external.RbPackItem
import com.retrobit.app.billing.SupporterPurchase
import com.retrobit.app.billing.SupporterPurchaseGateway
import com.retrobit.app.billing.SupporterPurchaseResult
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private const val PREFETCH_GAP_MS = 25L
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Retrobit/1.0"

data class UiMessage(
    @StringRes val resId: Int,
    val args: List<Any> = emptyList(),
    /** When non-null, the snackbar shows a "Play" action that navigates to this game. */
    val playGameId: String? = null
)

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
    private val coverRepository = container.coverRepository
    private val importer = container.romImporter
    private val coreManager = container.coreManager
    private val externalImporter = container.externalDownloadImporter

    val consoles: List<ConsoleInfo> = ConsoleCatalog.consoles

    /** Last visited Settings tab, restored when the screen is opened again. */
    var lastSettingsTab: Int = 0

    val settings: StateFlow<SettingsData> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsData())

    val settingsLoaded: StateFlow<Boolean> = settingsRepository.settings
        .map { true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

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

    private val billingGateway: SupporterPurchaseGateway =
        SupporterPurchase.create(app) { result -> handlePurchaseResult(result) }

    private val coverLoading = mutableSetOf<String>()
    private var prefetchJob: Job? = null

    private val _gameMetadata = MutableStateFlow<Map<String, com.retrobit.app.data.GameMetadata>>(emptyMap())
    val gameMetadata: StateFlow<Map<String, com.retrobit.app.data.GameMetadata>> = _gameMetadata.asStateFlow()
    fun metadataFor(game: LibraryGame): com.retrobit.app.data.GameMetadata? =
        _gameMetadata.value[game.id] ?: container.gameMetadataRepository.localFor(game)

    /** Preloads local, cached, and known-multiplayer metadata for the visible console list off the UI thread. */
    fun preloadConsoleMetadata(games: List<LibraryGame>) {
        if (_importing.value || games.isEmpty()) return
        viewModelScope.launch(Dispatchers.Default) {
            val loaded = container.gameMetadataRepository.preloadLocalAndCached(games)
            if (loaded.isNotEmpty()) {
                _gameMetadata.update { current ->
                    val merged = HashMap(current)
                    loaded.forEach { (id, meta) ->
                        val prev = merged[id]
                        merged[id] = when {
                            prev == null -> meta
                            prev.source == "catalog_hint" && meta.source != "catalog_hint" -> {
                                if (meta.players.isNullOrBlank() && !prev.players.isNullOrBlank()) {
                                    meta.copy(players = prev.players)
                                } else meta
                            }
                            meta.players.isNullOrBlank() && !prev.players.isNullOrBlank() -> prev
                            else -> prev
                        }
                    }
                    merged
                }
            }
        }
    }

    fun preloadAllMetadata() {
        preloadConsoleMetadata(library.value)
    }

    /** Only the selected preview/detail requests remote metadata, never every row in a ROM set. */
    suspend fun ensureMetadata(game: LibraryGame) {
        val existing = _gameMetadata.value[game.id] ?: container.gameMetadataRepository.localFor(game)
        if (_importing.value || (existing != null && existing.source != "catalog_hint")) return
        // Called from the selection's LaunchedEffect: scrolling away cancels queued work.
        kotlinx.coroutines.delay(180)
        val metadata = container.gameMetadataRepository.metadataForLibrary(game)
        if (metadata != null) {
            val resolved = if (metadata.players.isNullOrBlank() && !existing?.players.isNullOrBlank()) {
                metadata.copy(players = existing?.players)
            } else metadata
            _gameMetadata.update { it + (game.id to resolved) }
        }
    }

    private val vmErrorHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("AppViewModel", "Unhandled coroutine error", throwable)
    }

    init {
        refreshBiosFiles()
        refreshEmulators()
        refreshStorage()
        refreshCorruptSettings()
        runCatching { billingGateway.start() }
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
        // The test toggle may have unlocked the same package before this build was installed;
        // a non-test build must never inherit that state (no billing event is required).
        viewModelScope.launch {
            val current = settingsRepository.settings.first()
            if (current.supporterUnlocked &&
                current.supporterSource == SettingsData.SUPPORTER_SOURCE_TEST &&
                !BuildConfig.SUPPORTER_TEST_UNLOCK
            ) {
                settingsRepository.setSupporter(false, "")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { billingGateway.close() }
    }

    // region library

    fun consoleGameCount(consoleId: String): Int = library.value.count { it.consoleId == consoleId }

    fun ensureCover(game: LibraryGame) {
        if (_importing.value) return
        val key = "lib:${game.id}"
        val custom = settings.value.customCovers[game.id]?.takeIf { it.isNotBlank() }
        if (custom != null) {
            if (_coverUrls.value[key] != custom) _coverUrls.update { it + (key to custom) }
            return
        }
        if (game.coverUrl != null) return
        val (known, cached) = coverRepository.peekLibraryCover(game)
        if (known) {
            if (_coverUrls.value[key] != cached || !_coverUrls.value.containsKey(key)) {
                _coverUrls.update { it + (key to cached) }
            }
            return
        }
        if (_coverUrls.value.containsKey(key) || !coverLoading.add(key)) return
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

    /** Seeds cached hits, custom covers, and instant offline-indexed covers off the UI thread. */
    fun hydrateKnownCovers() {
        val snapshot = library.value
        if (snapshot.isEmpty() || _importing.value) return
        val customMap = settings.value.customCovers
        viewModelScope.launch(Dispatchers.Default + vmErrorHandler) {
            coverRepository.ensureCacheLoaded()
            val currentCovers = _coverUrls.value
            val batch = HashMap<String, String?>()
            for (game in snapshot) {
                val key = "lib:${game.id}"
                val custom = customMap[game.id]?.takeIf { File(it).exists() }
                if (custom != null) {
                    if (currentCovers[key] != custom) batch[key] = custom
                    continue
                }
                if (game.coverUrl != null) continue
                val (known, url) = coverRepository.peekLibraryCover(game)
                if (known && (!currentCovers.containsKey(key) || currentCovers[key] != url)) {
                    batch[key] = url
                }
            }
            if (batch.isNotEmpty()) _coverUrls.update { it + batch }
        }
    }

    fun isMissingCover(
        game: LibraryGame,
        currentSettings: SettingsData = settings.value,
        covers: Map<String, String?> = _coverUrls.value
    ): Boolean {
        val custom = currentSettings.customCovers[game.id]
        if (!custom.isNullOrBlank()) return false
        if (!game.coverUrl.isNullOrBlank()) return false
        return covers["lib:${game.id}"].isNullOrBlank()
    }

    /** Pure in-memory lookup of the best known cover link (no main-thread File.exists syscalls). */
    fun coverLink(
        game: LibraryGame,
        currentSettings: SettingsData = settings.value,
        covers: Map<String, String?> = _coverUrls.value
    ): String? =
        currentSettings.customCovers[game.id]?.takeIf { it.isNotBlank() }
            ?: covers["lib:${game.id}"]
            ?: game.coverUrl

    /**
     * Resolves covers for the entire library in one ~40 ms offline batch against the bundled
     * 24,262-title Libretro-Thumbnails index (zero HTTP HEAD storms on large 3,700+ ROM sets).
     * Games absent from the index still fall back lazily via [ensureCover] when visible on screen.
     */
    fun prefetchCovers() {
        hydrateKnownCovers()
        if (prefetchJob?.isActive == true || _importing.value) return
        prefetchJob = viewModelScope.launch(Dispatchers.Default) {
            val snapshot = library.first { it.isNotEmpty() }
            if (!isActive || _importing.value) return@launch
            val resolved = coverRepository.resolveIndexedBatch(snapshot)
            if (resolved.isNotEmpty()) {
                _coverUrls.update { current ->
                    val merged = HashMap(current)
                    for ((k, v) in resolved) {
                        if (merged[k].isNullOrBlank()) merged[k] = v
                    }
                    merged
                }
            }
            _coverScanAt.value = System.currentTimeMillis()
        }
    }

    fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
    }

    /** Re-runs artwork lookup for one game; returns true when a cover was found. */
    suspend fun retryCover(game: LibraryGame): Boolean {
        val key = "lib:${game.id}"
        coverRepository.forgetLibraryCover(game.id, game.catalogId)
        val url = runCatching { coverRepository.coverForLibrary(game) }.getOrNull()
        _coverUrls.update { it + (key to url) }
        _coverScanAt.value = System.currentTimeMillis()
        if (!url.isNullOrBlank()) warmImageCache(url)
        return !url.isNullOrBlank()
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
                uris.partition { uri ->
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

    suspend fun addCustomCatalogSource(url: String, name: String): CustomCatalogSource {
        val source = ExternalImportValidator(settings.value.allowExternalLocalNetwork).source(url, name)
        settingsRepository.addCustomCatalogSource(source)
        return source
    }

    fun consumeOpenCatalogSource() {
        _openCatalogSource.value = null
    }

    fun removeCustomCatalogSource(source: CustomCatalogSource) {
        viewModelScope.launch(vmErrorHandler) { settingsRepository.removeCustomCatalogSource(source) }
    }

    fun setAllowExternalLocalNetwork(allowed: Boolean) {
        viewModelScope.launch(vmErrorHandler) { settingsRepository.setAllowExternalLocalNetwork(allowed) }
    }

    suspend fun browseCatalog(source: CustomCatalogSource, console: String?, query: String, offset: Int) =
        externalImporter.fetchCatalog(source, settings.value.allowExternalLocalNetwork, console,
            query.trim().takeIf { it.isNotEmpty() }, offset = offset,
            limit = if (DeviceClass.isConstrained(app)) 30 else 50)

    fun requestCatalogPack(source: CustomCatalogSource, pack: OpenCatalogPack) = prepareExternalImport {
        val manifest = externalImporter.fetchCatalogPack(source, pack, settings.value.allowExternalLocalNetwork)
        ExternalImportRequest.Pack(manifest.name, manifest = manifest)
    }

    fun requestCatalogItem(item: RbPackItem) = prepareExternalImport {
        val validated = ExternalImportValidator(settings.value.allowExternalLocalNetwork).validateItem(item, item.type)
        if (validated.type == "bios") ExternalImportRequest.Bios(validated) else ExternalImportRequest.Rom(validated)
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

    fun confirmExternalImport(request: ExternalImportRequest) {
        if (_pendingExternalImport.value !== request || _importing.value) return
        cancelExternalImport(request)
        if (request is ExternalImportRequest.CatalogFeed) {
            viewModelScope.launch(vmErrorHandler) {
                val saved = addCustomCatalogSource(request.source.url, request.source.name.orEmpty())
                _openCatalogSource.value = saved
                emit(R.string.catalog_source_added)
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
        _importing.value = true
        _importProgress.value = ImportProgress(scanning = true)
        viewModelScope.launch {
            try {
                val result = externalImporter.import(request, settings.value.allowExternalLocalNetwork) { progress ->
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
            } catch (error: CancellationException) {
                throw error
            } catch (error: ExternalImportValidationException) {
                emit(error.messageResId)
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                _externalImportProgress.value = null
                _importProgress.value = null
                _importing.value = false
                refreshBiosFiles()
            }
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (_importing.value) {
            emit(R.string.import_library_locked)
            return
        }
        completeOnboarding()
        _importing.value = true
        _importProgress.value = ImportProgress(scanning = true)
        viewModelScope.launch {
            try {
                val result = importer.importUris(uris) { _importProgress.value = it }
                finishImport(result)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                _importing.value = false
                _importProgress.value = null
                refreshBiosFiles()
                if (library.value.isNotEmpty()) prefetchCovers()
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
        _importing.value = true
        _importProgress.value = ImportProgress(scanning = true)
        viewModelScope.launch(vmErrorHandler) {
            try {
                var merged: ImportResult? = null
                for (uri in uris) {
                    val pass = importer.importCollection(uri, lowStorage) { _importProgress.value = it }
                    merged = merged?.let { acc -> mergeZipImportResults(acc, pass) } ?: pass
                }
                merged?.let(::finishZipImport)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emit(R.string.import_error)
            } finally {
                _importing.value = false
                _importProgress.value = null
                refreshBiosFiles()
                if (library.value.isNotEmpty()) prefetchCovers()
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

    fun playLibrary(game: LibraryGame) {
        if (_importing.value) {
            emit(R.string.import_library_locked)
            return
        }
        val console = ConsoleCatalog.get(game.consoleId)
        if (console == null) {
            emit(R.string.launch_failed)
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
            launchInternalPlayer(game.id)
            return
        }
        viewModelScope.launch {
            val preferred = settings.value.defaultEmulator
                .takeIf { it.isNotBlank() && EmulatorManager.supportsConsole(it, game.consoleId) }
                ?: EmulatorManager.preferredFor(app, game.consoleId)
            val result = withContext(Dispatchers.IO) {
                val file = if (game.filePath.startsWith("content://")) importer.prepareRom(game) else File(game.filePath)
                if (file == null) EmulatorManager.LaunchResult.MISSING_FILE
                else EmulatorManager.launchFile(app, file, game.consoleId, preferred)
            }
            when (result) {
                EmulatorManager.LaunchResult.STARTED -> libraryRepository.markPlayed(game.id)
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

    private fun launchInternalPlayer(libraryId: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        val prev = lastInternalLaunchMs.get()
        if (now - prev < 2000L || !lastInternalLaunchMs.compareAndSet(prev, now)) return
        val intent = Intent(app, RetroPlayerActivity::class.java)
            .putExtra(RetroPlayerActivity.EXTRA_LIBRARY_ID, libraryId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { app.startActivity(intent) }
            .onFailure {
                lastInternalLaunchMs.set(0L)
                emit(R.string.launch_failed)
            }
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

    fun setPs1EnhancedRes(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPs1EnhancedRes(enabled) }
    }

    fun clearGamepadForGame(gameId: String) {
        viewModelScope.launch { settingsRepository.clearGamepadForGame(gameId) }
    }

    // region supporter

    fun refreshBilling() {
        runCatching { billingGateway.refresh() }
    }

    fun purchaseSupporter(activity: Activity) {
        runCatching { billingGateway.purchase(activity) }
            .onFailure { emit(R.string.supporter_purchase_failed) }
    }

    fun restoreSupporter() {
        runCatching { billingGateway.restore() }
            .onFailure { emit(R.string.supporter_store_unavailable) }
    }

    /** Validates offline on a worker thread; the KDF takes long enough to stall the UI thread. */
    fun redeemSupporterKey(key: String, onResult: (Boolean) -> Unit) {
        if (!BuildConfig.CD_KEY_ENTRY) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) { SupporterKeys.isValid(key) }
            if (valid) {
                settingsRepository.setSupporter(true, SettingsData.SUPPORTER_SOURCE_KEY)
                emit(R.string.supporter_unlocked_msg)
            }
            onResult(valid)
        }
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
                viewModelScope.launch {
                    val wasUnlocked = settings.value.supporterUnlocked
                    settingsRepository.setSupporter(true, result.source)
                    preview?.themeId?.let { settingsRepository.setTheme(it) }
                    preview?.paletteId?.let { settingsRepository.setMaterialPalette(it) }
                    if (!wasUnlocked) emit(R.string.supporter_unlocked_msg)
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
                    viewModelScope.launch {
                        val current = settings.value
                        val stalePlayUnlock = current.supporterSource == SettingsData.SUPPORTER_SOURCE_PLAY &&
                            !BuildConfig.SUPPORTER_TEST_UNLOCK
                        // A sideload key unlock must not survive installing the store build over it.
                        val staleKeyUnlock = current.supporterSource == SettingsData.SUPPORTER_SOURCE_KEY &&
                            !BuildConfig.CD_KEY_ENTRY
                        if (current.supporterUnlocked && (stalePlayUnlock || staleKeyUnlock)) {
                            settingsRepository.setSupporter(false, "")
                        }
                    }
                }
            }
            is SupporterPurchaseResult.Failed -> emit(R.string.supporter_purchase_failed)
        }
    }

    // endregion

    val saveBackupManager = container.saveBackupManager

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

    private fun emit(@StringRes resId: Int, vararg args: Any) {
        _messages.tryEmit(UiMessage(resId, args.toList()))
    }

    // endregion
}
