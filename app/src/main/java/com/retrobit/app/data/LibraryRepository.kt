package com.retrobit.app.data

import android.content.Context
import android.util.Log
import com.retrobit.app.data.db.RetrobitDatabase
import com.retrobit.app.data.external.CloudRoms
import com.retrobit.app.data.external.decodeHtmlEntities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.util.UUID

class LibraryRepository(private val context: Context) {

    private companion object {
        const val TAG = "LibraryRepository"
    }

    private val db = RetrobitDatabase(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val root = File(context.filesDir, "data").apply { mkdirs() }
    private val libraryFile = File(root, "library.json")
    private val favoritesFile = File(root, "favorites.json")

    private val _library = MutableStateFlow<List<LibraryGame>>(emptyList())
    val library: StateFlow<List<LibraryGame>> = _library.asStateFlow()

    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _loadError = MutableStateFlow(false)
    val loadError: StateFlow<Boolean> = _loadError.asStateFlow()

    /** True while an old JSON source is still waiting to be fully moved into the database. */
    private val _migrationWarning = MutableStateFlow(false)
    val migrationWarning: StateFlow<Boolean> = _migrationWarning.asStateFlow()
    private val mutationLock = Any()
    private val identityIndex = GameIdentityIndex()

    private fun rebuildIdentityIndex(games: List<LibraryGame>) {
        identityIndex.clear()
        for (game in games) {
            identityIndex.addAll(ImportTitle.gameIdentities(game))
        }
    }

    init {
        // The JSON migration and first DB read used to block Application.onCreate. On a 2 GB
        // box a large library delays the first frame, so load it on IO and let the UI wait.
        load()
    }

    fun retryLoad() {
        if (_loaded.value) return
        _loadError.value = false
        load()
    }

    private fun load() {
        scope.launch {
            synchronized(mutationLock) {
                if (_loaded.value) return@synchronized
                var migrationComplete = true
                runCatching {
                    migrationComplete = migrateFromJsonIfNeeded()
                    db.remapConsole("gbc", "gb")
                    val games = reconcileTitles(db.getAllGames())
                    rebuildIdentityIndex(games)
                    _library.value = games
                    _favorites.value = db.getAllFavorites()
                    _migrationWarning.value = !migrationComplete
                    // A failed migration keeps its source JSON, so retryLoad can still recover
                    // it. Only block the UI when that also left the library genuinely empty.
                    if (migrationComplete || games.isNotEmpty()) {
                        _loaded.value = true
                    } else {
                        _loadError.value = true
                    }
                }.onFailure {
                    _loadError.value = true
                }
            }
        }
    }

    /** Re-runs the legacy JSON transfer; the source file is kept until every row is present. */
    suspend fun retryMigration(): Boolean = withContext(Dispatchers.IO) {
        synchronized(mutationLock) {
            val complete = runCatching { migrateFromJsonIfNeeded() }.getOrElse { false }
            _migrationWarning.value = !complete
            if (complete) {
                runCatching {
                    val games = reconcileTitles(db.getAllGames())
                    rebuildIdentityIndex(games)
                    _library.value = games
                    _favorites.value = db.getAllFavorites()
                }
            }
            complete
        }
    }

    internal suspend fun awaitLoad(): Boolean {
        if (loaded.value) return true
        combine(loaded, loadError) { ready, failed -> ready || failed }.first { it }
        return loaded.value
    }

    private suspend fun <T> mutate(block: () -> T): T {
        if (!awaitLoad()) throw java.io.IOException("Library unavailable")
        return withContext(Dispatchers.IO) { synchronized(mutationLock, block) }
    }

    /** Repairs legacy import titles and persists the corrected display titles. */
    private fun reconcileTitles(games: List<LibraryGame>): List<LibraryGame> {
        val updates = mutableMapOf<String, String>()
        games.forEach { game ->
            val repaired = reconciledLibraryTitle(game)
            if (repaired != game.title) updates[game.id] = repaired
        }
        if (updates.isEmpty()) return games
        db.updateTitles(updates)
        return games.map { game -> updates[game.id]?.let { game.copy(title = it) } ?: game }
    }

    /** Returns false when an existing legacy file could not be fully transferred and kept. */
    private fun migrateFromJsonIfNeeded(): Boolean {
        var complete = true
        if (libraryFile.exists() && libraryFile.length() > 0L) {
            complete = migrateLibraryJson() && complete
        }
        if (favoritesFile.exists() && favoritesFile.length() > 0L) {
            complete = migrateFavoritesJson() && complete
        }
        return complete
    }

    private fun migrateLibraryJson(): Boolean {
        val legacy = runCatching { json.decodeFromString<List<LibraryGame>>(libraryFile.readText()) }
            .getOrElse {
                Log.w(TAG, "library.json decode failed (${it.javaClass.simpleName}); source kept")
                return false
            }
        val transferred = runCatching {
            if (legacy.isNotEmpty()) db.insertGames(legacy)
            val ids = db.getAllGames().mapTo(HashSet()) { it.id }
            check(legacy.all { it.id in ids }) { "library rows missing after transfer" }
            true
        }.getOrElse {
            Log.w(TAG, "library.json transfer failed (${it.javaClass.simpleName}); source kept")
            false
        }
        if (!transferred) return false
        return archiveMigratedSource(libraryFile, "library.json.bak")
    }

    private fun migrateFavoritesJson(): Boolean {
        val legacy = runCatching { json.decodeFromString<Set<String>>(favoritesFile.readText()) }
            .getOrElse {
                Log.w(TAG, "favorites.json decode failed (${it.javaClass.simpleName}); source kept")
                return false
            }
        val transferred = runCatching {
            if (legacy.isNotEmpty()) db.insertFavorites(legacy)
            check(db.getAllFavorites().containsAll(legacy)) { "favorites missing after transfer" }
            true
        }.getOrElse {
            Log.w(TAG, "favorites.json transfer failed (${it.javaClass.simpleName}); source kept")
            false
        }
        if (!transferred) return false
        return archiveMigratedSource(favoritesFile, "favorites.json.bak")
    }

    private fun archiveMigratedSource(source: File, backupName: String): Boolean {
        val backup = File(root, backupName)
        runCatching { if (backup.exists()) backup.delete() }
        if (source.renameTo(backup)) return true
        return runCatching {
            source.copyTo(backup, overwrite = true)
            check(source.delete()) { "source not removable" }
            true
        }.getOrElse {
            Log.w(TAG, "${source.name} could not be archived (${it.javaClass.simpleName}); source kept")
            false
        }
    }

    // region library

    suspend fun addLibraryGames(games: List<LibraryGame>): List<LibraryGame> = mutate {
        if (games.isEmpty()) return@mutate emptyList()
        val pending = GameIdentityIndex()
        val uniqueIncoming = ArrayList<LibraryGame>(games.size)
        for (incoming in games) {
            val title = decodeHtmlEntities(incoming.title)
            val game = if (title == incoming.title) incoming else incoming.copy(title = title)
            val keys = ImportTitle.gameIdentities(game)
            if (keys.any(identityIndex::matches) || keys.any(pending::matches)) continue
            pending.addAll(keys)
            uniqueIncoming += game
        }
        val inserted = if (uniqueIncoming.isEmpty()) emptyList() else db.insertGames(uniqueIncoming)
        // INSERT OR IGNORE can return a strict subset, even after title filtering.
        if (inserted.isNotEmpty()) {
            for (row in inserted) identityIndex.addAll(ImportTitle.gameIdentities(row))
            _library.update { current ->
                val sortedNew = if (inserted.size > 1) inserted.sortedByDescending { it.addedAt } else inserted
                val newestExisting = current.firstOrNull()?.addedAt ?: Long.MIN_VALUE
                if (current.isEmpty() || sortedNew.last().addedAt >= newestExisting) {
                    ArrayList<LibraryGame>(sortedNew.size + current.size).apply {
                        addAll(sortedNew)
                        addAll(current)
                    }
                } else {
                    (sortedNew + current).sortedByDescending { it.addedAt }
                }
            }
        }
        inserted
    }

    suspend fun removeLibraryGame(id: String) = mutate {
        db.deleteGame(id)
        val games = db.getAllGames()
        rebuildIdentityIndex(games)
        _library.value = games
    }

    suspend fun removeLibrarySelection(consoleId: String?) = mutate {
        db.deleteLibrarySelection(consoleId)
        val games = db.getAllGames()
        rebuildIdentityIndex(games)
        _library.value = games
    }

    suspend fun removeCloudGamesFromCatalog(catalogUrl: String) = mutate {
        val ids = cloudGameIdsFromCatalog(_library.value, catalogUrl)
        if (ids.isNotEmpty()) {
            db.deleteCloudGames(ids)
            val games = db.getAllGames()
            rebuildIdentityIndex(games)
            _library.value = games
        }
    }

    suspend fun clearLibrary() = mutate {
        db.clearAllGames()
        identityIndex.clear()
        _library.value = emptyList()
    }

    /** Returns every filePath and unpackedPath stored in the DB, including hidden legacy consoles. */
    suspend fun allReferencedPaths(): Set<String> = mutate {
        db.getAllGames().flatMapTo(HashSet()) { game ->
            listOfNotNull(game.filePath.takeIf { it.isNotBlank() }, game.unpackedPath?.takeIf { it.isNotBlank() })
        }
    }

    suspend fun markPlayed(id: String) = mutate {
        db.markPlayed(id, System.currentTimeMillis())
        _library.update { games ->
            games.map {
                if (it.id == id) it.copy(lastPlayedAt = System.currentTimeMillis(), playCount = it.playCount + 1) else it
            }
        }
    }

    suspend fun addPlayTime(id: String, seconds: Long) = mutate {
        db.addPlayTime(id, seconds)
        _library.update { games ->
            games.map { if (it.id == id) it.copy(playSeconds = it.playSeconds + seconds) else it }
        }
    }

    /** Fire-and-forget flush for a closing player, where the caller's scope is already dying. */
    fun recordPlayTime(id: String, seconds: Long) {
        if (seconds <= 0L) return
        scope.launch { addPlayTime(id, seconds) }
    }

    /** Remembers where a lazily unpacked archive entry was written, keeping the archive as the source. */
    suspend fun markUnpacked(id: String, unpackedPath: String) = mutate {
        db.markUnpacked(id, unpackedPath)
        _library.update { games ->
            games.map { if (it.id == id) it.copy(unpackedPath = unpackedPath) else it }
        }
    }

    /** Atomically repoints a compacted ROM to its compressed archive while preserving id, saves and metadata. */
    suspend fun updateGameStorage(id: String, filePath: String, pendingEntry: String?) = mutate {
        db.updateGameStorage(id, filePath, pendingEntry)
        val updated = _library.value.map {
            if (it.id == id) it.copy(filePath = filePath, pendingEntry = pendingEntry, unpackedPath = null) else it
        }
        _library.value = updated
        rebuildIdentityIndex(updated)
    }

    fun createLibraryGame(
        title: String,
        consoleId: String,
        filePath: String,
        fileName: String,
        catalogId: String? = null,
        coverUrl: String? = null,
        pendingEntry: String? = null
    ): LibraryGame = LibraryGame(
        id = UUID.randomUUID().toString(),
        title = title,
        consoleId = consoleId,
        filePath = filePath,
        fileName = fileName,
        catalogId = catalogId,
        coverUrl = coverUrl,
        pendingEntry = pendingEntry
    )

    // endregion

    // region favorites

    suspend fun toggleLibraryFavorite(libraryId: String, catalogId: String?): Boolean = mutate {
        val key = if (catalogId != null) favoriteKey(catalogId) else "lib:$libraryId"
        val nowFavorite = db.toggleFavorite(key)
        if (catalogId != null) {
            if (nowFavorite) db.insertFavorites(listOf("lib:$libraryId"))
            else {
                if (db.isFavorite("lib:$libraryId")) db.toggleFavorite("lib:$libraryId")
            }
        }
        _favorites.value = db.getAllFavorites()
        nowFavorite
    }

    fun favoriteKey(catalogId: String) = "catalog:$catalogId"

    // endregion
}

internal fun cloudGameIdsFromCatalog(games: List<LibraryGame>, catalogUrl: String): List<String> {
    fun sourceKey(url: String): String {
        val address = url.toHttpUrlOrNull() ?: return url
        // The payload stores the source URL itself. Explicit query parameters can identify different feeds.
        return address.newBuilder()
            .encodedPath(address.encodedPath.trimEnd('/').ifEmpty { "/" })
            .encodedQuery(address.encodedQuery?.takeIf(String::isNotEmpty))
            .build().toString()
    }

    val source = sourceKey(catalogUrl)
    return games.mapNotNull { game ->
        if (!game.isCloudRom) return@mapNotNull null
        val url = CloudRoms.decode(game.pendingEntry)?.catalogUrl ?: return@mapNotNull null
        game.id.takeIf { sourceKey(url) == source }
    }
}

internal fun reconciledLibraryTitle(game: LibraryGame): String {
    val base = game.fileName.substringBeforeLast('.')
    val title = if (game.title == ImportTitle.legacy(base)) ImportTitle.clean(base) else game.title
    return decodeHtmlEntities(title)
}
