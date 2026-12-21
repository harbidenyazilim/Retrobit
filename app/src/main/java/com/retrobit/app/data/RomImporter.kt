package com.retrobit.app.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Why an import could not finish; content problems and low storage need different advice. */
enum class ImportIssue { TooManyEntries, TooLarge, LowStorage, ReadError }

/** Counters for one pass over the same archive; a retry keeps them apart instead of blending. */
data class ImportRound(
    val imported: Int,
    val skipped: Int,
    val failed: Int,
    val total: Int
)

data class ImportResult(
    val imported: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val total: Int = 0,
    val invalid: Boolean = false,
    val consoles: Map<String, Int> = emptyMap(),
    val issue: ImportIssue? = null,
    /** First-pass counters when a reader-failure retry ran; null otherwise. */
    val firstPass: ImportRound? = null,
    /** Retry-pass counters; null when no retry ran. */
    val retryPass: ImportRound? = null,
    /** ID of the last game committed; non-null only when exactly one game was imported. */
    val lastGameId: String? = null
)

data class ImportProgress(
    val current: Int = 0,
    val total: Int = 0,
    val fileName: String = "",
    val scanning: Boolean = false,
    /** Secondary line for work that runs inside the current step, e.g. an opening nested archive. */
    val note: String? = null,
    val archiveIndex: Int = 0,
    val archiveCount: Int = 0,
    val overallFraction: Float? = null
) {
    val fraction: Float?
        get() = overallFraction ?: if (!scanning && note == null && total > 0) {
            (current.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        } else null
}

/** Each selected archive owns one interval, including its nested archives and any staged retry. */
internal class ArchiveBatchProgress(private val count: Int) {
    private var highWater = 0f

    fun update(index: Int, step: ImportProgress): ImportProgress {
        val fraction = (index + (step.fraction ?: 0f)) / count
        highWater = maxOf(highWater, fraction.coerceAtMost(0.9999f))
        return step.copy(archiveIndex = index + 1, archiveCount = count, overallFraction = highWater)
    }

    fun completed(index: Int) = ImportProgress(archiveIndex = index + 1, archiveCount = count,
        overallFraction = (index + 1f) / count)
}

internal fun cartridgeArchiveEntries(entries: List<ArchiveEntry>, hint: String?): List<ArchiveEntry> =
    entries.filter { entry ->
        val extension = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val entryHint = ConsoleCatalog.consoleHint(entry.name) ?: hint
        extension in ConsoleCatalog.cartridgeExtensions ||
            (extension in setOf("prg", "p00", "abs", "cof", "o") &&
                ConsoleCatalog.consoleForExtension(extension, entryHint) != null) ||
            (extension in ConsoleCatalog.genericExtensions && entryHint != null &&
                entryHint !in ConsoleCatalog.discConsoleIds &&
                ConsoleCatalog.acceptsExtension(entryHint, extension))
    }

data class CompactionResult(val compacted: Int, val skipped: Int, val bytesSaved: Long)

internal object RomStorage {
    private val cartridgeSystems = setOf("gba", "snes", "n64", "nes", "gb", "genesis")

    fun cartridge(console: String, file: File) =
        console in cartridgeSystems && file.extension.lowercase(Locale.ROOT) in
            ConsoleCatalog.get(console)?.extensions.orEmpty() && file.length() > 128 * 1024

    fun eligible(game: LibraryGame, root: File): Boolean {
        if (game.isCloudRom || game.pendingEntry != null || game.filePath.startsWith("content://")) return false
        val file = File(game.filePath)
        val ext = file.extension.lowercase(Locale.ROOT)
        val supported = when (game.consoleId) {
            "neogeo" -> ext == "neo"
            "gba" -> ext == "gba"
            "snes" -> ext == "sfc" || ext == "smc"
            "n64" -> ext in setOf("n64", "z64", "v64")
            "nes" -> ext == "nes"
            "gb" -> ext == "gb" || ext == "gbc"
            "genesis" -> ext == "md" || ext == "bin"
            else -> false
        }
        return supported && file.isFile && !Files.isSymbolicLink(file.toPath()) &&
            file.canonicalFile.toPath().startsWith(root.canonicalFile.toPath())
    }

    fun keepNeoZip(source: File, target: File, owned: Boolean): String {
        require(!target.exists())
        if (!owned || !source.renameTo(target)) source.copyTo(target)
        return NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER
    }

    // Only publish a complete archive. Compaction also reads it back before switching a live row.
    suspend fun compress(raw: File, target: File, verify: Boolean): Boolean {
        val size = raw.length()
        if (size <= 0 || target.exists()) return false
        val job = currentCoroutineContext()
        val tmp = File.createTempFile(".pack-", ".tmp", raw.parentFile)
        try {
            val buffer = ByteArray(128 * 1024)
            val entry = ZipEntry(raw.name)
            FileOutputStream(tmp).use { file ->
                ZipOutputStream(file.buffered(buffer.size)).use { zip ->
                    zip.setLevel(Deflater.BEST_SPEED)
                    zip.putNextEntry(entry)
                    raw.inputStream().use { input ->
                        while (true) {
                            job.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            zip.write(buffer, 0, count)
                            if (file.channel.position() > size * 9 / 10) return false
                        }
                    }
                    zip.closeEntry()
                    zip.finish()
                    zip.flush()
                    if (verify) file.fd.sync()
                }
            }
            if (tmp.length() > size * 9 / 10 || entry.size != size) return false
            if (verify) ZipFile(tmp).use { zip ->
                val stored = zip.getEntry(raw.name) ?: return false
                if (zip.size() != 1 || stored.size != size || stored.crc != entry.crc) return false
                val crc = CRC32()
                var bytes = 0L
                zip.getInputStream(stored).use { input ->
                    while (true) {
                        job.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        crc.update(buffer, 0, count)
                        bytes += count
                    }
                }
                if (bytes != size || crc.value != stored.crc) return false
            }
            job.ensureActive()
            if (target.exists()) return false
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            return true
        } finally {
            tmp.delete()
        }
    }

    suspend fun compact(
        games: List<LibraryGame>, root: File, progress: (ImportProgress) -> Unit,
        publish: suspend (LibraryGame, LibraryGame) -> Boolean
    ): CompactionResult {
        var count = 0
        var saved = 0L
        val candidates = games.filter {
            currentCoroutineContext().ensureActive()
            eligible(it, root)
        }
        for ((index, game) in candidates.withIndex()) {
            currentCoroutineContext().ensureActive()
            val raw = File(game.filePath)
            progress(ImportProgress(index, candidates.size, raw.name))
            val size = raw.length()
            val zip = File(raw.parentFile, raw.name + ".zip")
            try {
                if (!compress(raw, zip, verify = true)) continue
            } catch (_: IOException) {
                continue // Disk full or unreadable source. Never discard the original.
            }
            var committed = false
            try {
                currentCoroutineContext().ensureActive()
                val updated = game.copy(filePath = zip.absolutePath, pendingEntry = raw.name, unpackedPath = null)
                // Once the row points to the ZIP, cancellation must never delete that ZIP.
                withContext(NonCancellable) {
                    committed = publish(game, updated)
                    if (committed && raw.delete()) {
                        count++
                        saved += size - zip.length()
                    } else if (committed && raw.isFile && publish(updated, game)) {
                        committed = false // The original couldn't be retired. Revert the row.
                    }
                }
            } finally {
                if (!committed) zip.delete()
            }
        }
        progress(ImportProgress(candidates.size, candidates.size))
        return CompactionResult(count, candidates.size - count, saved)
    }
}

internal class RomCacheLimitException(val tooLarge: Boolean) : IOException("Insufficient ROM cache space")

/** One LRU across local and cloud playback. Each top-level directory is an indivisible game set. */
internal class RomPlaybackCache(
    private val base: File, private val constrained: Boolean,
    private val available: () -> Long = { base.usableSpace }
) {
    val local = File(base, "rom_cache")
    val cloud = File(base, "cloud_roms")
    val lock = Mutex()
    val maxBytes = (if (constrained) 192L else 384L) * 1024 * 1024

    fun directory(id: String, remote: Boolean = false): File {
        require(id.isNotBlank() && id != "." && id != ".." && '/' !in id && '\\' !in id)
        val root = if (remote) cloud else local
        return File(root, id).also { require(it.canonicalFile.parentFile == root.canonicalFile) }
    }

    private fun bytes(path: File): Long = path.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun remove(path: File): Long {
        var freed = 0L
        path.walkBottomUp().forEach {
            val size = if (it.isFile) it.length() else 0L
            if (it.delete()) freed += size
        }
        return freed
    }

    fun clear(cloudOnly: Boolean = false): Long {
        if (!lock.tryLock()) return 0L
        try {
            return remove(cloud) + if (cloudOnly) 0L else
                remove(local) + remove(File(base, "neo-banked.neo")) + remove(File(base, "archive-play"))
        } finally {
            lock.unlock()
        }
    }

    fun reserve(active: File, incoming: Long) {
        require(incoming >= 0)
        val activeBytes = bytes(active)
        val others = (listOf(local, cloud).flatMap { it.listFiles().orEmpty().toList() } +
            listOf(File(base, "neo-banked.neo"), File(base, "archive-play")).filter { it.exists() })
            .filter { it != active }.sortedBy { it.lastModified() }
        var retainedBytes = others.sumOf { bytes(it) }
        val remainingBudget = maxBytes - activeBytes - incoming
        fun hasSpace() = incoming <= available() - DISK_HEADROOM
        // On small boxes keep only one prior local unpack, even for lots of tiny cartridges.
        var priorLocal = others.count { it.parentFile == local }
        val localLimit = if (active.parentFile == local) 1 else 2
        for (victim in others) {
            val tooManyLocal = constrained && priorLocal > localLimit && victim.parentFile == local
            if (retainedBytes <= remainingBudget && hasSpace() && !tooManyLocal) continue
            retainedBytes -= remove(victim)
            if (victim.parentFile == local && !victim.exists()) priorLocal--
        }
        if (incoming > 0 && !hasSpace()) {
            throw RomCacheLimitException(tooLarge = false)
        }
        if (active.exists()) active.setLastModified(System.currentTimeMillis())
    }

    fun readyFile(folder: File): File? {
        val marker = File(folder, ".ready")
        if (!marker.isFile) return null
        if (marker.length() !in 1..4096) return null
        val name = marker.readText()
        val target = File(folder, name).canonicalFile
        if (!target.path.startsWith(folder.canonicalPath + File.separator) || !target.isFile || target.length() <= 0) return null
        return target
    }

    fun hit(folder: File): File? {
        val target = readyFile(folder) ?: return null
        reserve(folder, 0)
        target.setLastModified(System.currentTimeMillis())
        return target
    }

    private companion object {
        const val DISK_HEADROOM = 128L * 1024 * 1024
    }
}

class RomImporter(
    private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val gameRepository: GameRepository,
    private val coverRepository: CoverRepository? = null
) {

    private sealed interface Outcome {
        data class Imported(val game: LibraryGame) : Outcome
        data object Skipped : Outcome
        data object Failed : Outcome
    }

    private val cartridgeExtensions = ConsoleCatalog.cartridgeExtensions
    private val discExtensions = ConsoleCatalog.discExtensions
    private val archiveExtensions = ConsoleCatalog.archiveExtensions
    private val importableExtensions = ConsoleCatalog.allExtensions + archiveExtensions
    private val skippedFolders = setOf(
        "bios", "saves", "save", "savestates", "states", "system", "cheats",
        "screenshots", "covers", "artwork", "media"
    )
    private val operationMutex = Mutex()
    internal val playbackCache by lazy { RomPlaybackCache(context.cacheDir, DeviceClass.isConstrained(context)) }

    fun clearUnpackedRomCache(): Long {
        var freed = playbackCache.clear()
        if (!operationMutex.tryLock()) return freed
        try {
            val cutoff = System.currentTimeMillis() - 6 * 60 * 60 * 1000L
            File(romsRoot(), ".import").listFiles()?.forEach {
                if (it.isFile && it.lastModified() < cutoff) {
                    val bytes = it.length()
                    if (it.delete()) freed += bytes
                }
            }
        } finally {
            operationMutex.unlock()
        }
        return freed
    }

    suspend fun compactLibraryRoms(onProgress: (ImportProgress) -> Unit = {}): CompactionResult =
        withOperationLock {
            RomStorage.compact(libraryRepository.library.value, romsRoot(), onProgress) { old, new ->
                if (libraryRepository.library.value.none { it.id == old.id && it.filePath == old.filePath }) {
                    false
                } else {
                    libraryRepository.updateGameStorage(old.id, new.filePath, new.pendingEntry)
                    libraryRepository.library.value.any { it.id == new.id && it.filePath == new.filePath }
                }
            }
        }

    private suspend fun <T> withOperationLock(block: suspend () -> T): T =
        withContext(Dispatchers.IO) {
            operationMutex.withLock {
                if (!libraryRepository.awaitLoad()) throw java.io.IOException("Library unavailable")
                block()
            }
        }

    private companion object {
        const val EXTRACT_CHUNK = 6
        const val MAX_NESTED_ARCHIVE_DEPTH = 2
        // Unpacking budget: a hostile or accidental archive must not fill app storage or wedge
        // the import for hours. Limits are checked against declared sizes before extraction and
        // against real written bytes afterwards, so wrong headers cannot opt out.
        const val MAX_ARCHIVE_ENTRIES = 20_000
        const val MAX_MEMBER_BYTES = 4L * 1024 * 1024 * 1024
        const val MAX_SESSION_BYTES = 24L * 1024 * 1024 * 1024
        const val MAX_STAGE_ARCHIVE_BYTES = 24L * 1024 * 1024 * 1024
        // Raised to 10,000 so large multi-console "zip inside a zip" collections (e.g. 4,700+ ROMs)
        // never silently drop games. The byte budget, MAX_MEMBER_BYTES and free-space checks stay active.
        const val MAX_NESTED_ARCHIVES = 10_000
        const val LOW_STORAGE_BUFFER = 256L * 1024 * 1024
        val CUE_FILE = Regex("(?im)^[\\t ]*FILE[\\t ]+(?:\"([^\"\\r\\n]+)\"|(\\S+))")
        val GDI_TRACK = Regex("(?m)^[\\t ]*\\d+[\\t ]+\\d+[\\t ]+\\d+[\\t ]+\\d+[\\t ]+([^\\r\\n]+?)[\\t ]+\\d+[\\t ]*$")
    }

    suspend fun importUris(
        uris: List<Uri>,
        onProgress: (ImportProgress) -> Unit = {}
    ): ImportResult = withOperationLock {
        importDocuments(uris.map { ImportDocument(it) }, onProgress)
    }

    suspend fun importFolder(
        uri: Uri,
        onProgress: (ImportProgress) -> Unit = {}
    ): ImportResult = withOperationLock {
        try {
            takePermission(uri)
        } catch (_: SecurityException) {
            // Some providers grant access only for the current activity session.
        }
        val root = DocumentFile.fromTreeUri(context, uri)
        if (root == null || !root.isDirectory || !root.canRead()) {
            return@withOperationLock ImportResult(issue = ImportIssue.ReadError)
        }
        onProgress(ImportProgress(scanning = true))
        val documents = mutableListOf<ImportDocument>()
        val folders = ArrayDeque<Pair<DocumentFile, String>>()
        val visited = mutableSetOf<Uri>()
        folders.addLast(root to root.name.orEmpty())
        val job = currentCoroutineContext()
        while (folders.isNotEmpty()) {
            job.ensureActive()
            val (folder, path) = folders.removeLast()
            if (!visited.add(folder.uri)) continue
            for (child in folder.listFiles()) {
                job.ensureActive()
                val name = child.name ?: continue
                val childPath = if (path.isEmpty()) name else "$path/$name"
                if (child.isDirectory) {
                    folders.addLast(child to childPath)
                } else if (child.isFile) {
                    val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        .ifBlank { extensionFromMime(child.type) }
                    if (extension in importableExtensions) {
                        documents += ImportDocument(child.uri, name, childPath)
                    }
                }
            }
        }
        importDocuments(documents, onProgress)
    }

    private data class ImportDocument(val uri: Uri, val name: String? = null, val path: String? = null)

    private suspend fun importDocuments(
        documents: List<ImportDocument>,
        onProgress: (ImportProgress) -> Unit
    ): ImportResult {
        val batch = Batch(libraryRepository.library.value, currentCoroutineContext())
        var total = 0
        try {
            documents.forEachIndexed { index, document ->
                currentCoroutineContext().ensureActive()
                val uri = document.uri
                val name = document.name ?: runCatching { queryDisplayName(uri) }.getOrNull().orEmpty()
                onProgress(ImportProgress(index, documents.size, name, false))
                if (document.path == null) runCatching { takePermission(uri) }
                val openStream = { runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() }
                val mime = { runCatching { context.contentResolver.getType(uri) }.getOrNull() }
                val outcomes = importOne(openStream, mime, name.takeIf { it.isNotBlank() }, document.path, batch)
                outcomes.forEach { outcome ->
                    when (outcome) {
                        is Outcome.Imported -> batch.pending += outcome.game
                        Outcome.Skipped -> batch.skipped++
                        Outcome.Failed -> batch.failed++
                    }
                }
                total += outcomes.size
                if (batch.shouldFlush()) withContext(NonCancellable) { commit(batch) }
                onProgress(ImportProgress(index + 1, documents.size, name, false))
            }
        } finally {
            // Publish completed files even if the user cancels before the batch fills up.
            withContext(NonCancellable) { commit(batch) }
        }
        onProgress(ImportProgress(documents.size, documents.size, "", false))
        return batch.result(total)
    }

    // Stage beside the library so publishing a download can be a same-volume rename.
    internal fun createExternalStagingFile(): File {
        val directory = File(romsRoot(), ".import").apply { mkdirs() }
        return File.createTempFile("download-", ".part", directory)
    }

    internal suspend fun importExternalFile(
        file: File,
        filename: String,
        consoleId: String,
        platform: String,
        multipart: Boolean,
        title: String? = null,
        coverUrl: String? = null
    ): ImportResult =
        withOperationLock {
            val batch = Batch(libraryRepository.library.value, currentCoroutineContext())
            try {
                val displayName = if (multipart) "$filename.zip" else filename
                val relativePath = "$platform/$displayName"
                val outcomes = if (displayName.substringAfterLast('.').lowercase(Locale.ROOT) in archiveExtensions) {
                    handleArchive(
                        file, displayName, consoleHint(relativePath), batch,
                        targetConsoleId = consoleId, primaryEntry = filename.takeIf { multipart }
                    )
                } else {
                    importOne({ file.inputStream() }, { null }, displayName, relativePath, batch,
                        targetConsoleId = consoleId, stagedDownload = file)
                }
                // A catalog entry describes one game. An archive with several members can have
                // only one new import when its other games are already in the library.
                val singleGame = outcomes.singleOrNull() as? Outcome.Imported
                outcomes.forEach { outcome ->
                    when (outcome) {
                        is Outcome.Imported -> batch.pending += if (outcome === singleGame) {
                            outcome.game.copy(
                                title = title?.takeIf(String::isNotBlank) ?: outcome.game.title,
                                coverUrl = coverUrl?.takeIf(String::isNotBlank) ?: outcome.game.coverUrl
                            )
                        } else outcome.game
                        Outcome.Skipped -> batch.skipped++
                        Outcome.Failed -> batch.failed++
                    }
                }
                withContext(NonCancellable) { commit(batch) }
                batch.result(outcomes.size)
            } finally {
                withContext(NonCancellable) { commit(batch) }
            }
        }

    /** A collection import stages a copy of the ZIP; an interrupted run must not fill storage. */
    fun clearStaleStaging(maxAgeMs: Long = 6 * 60 * 60 * 1000L) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        runCatching {
            val dir = File(romsRoot(), ".import")
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) file.delete()
            }
        }
        runCatching {
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    (file.name.startsWith("nested-peek-") || file.name.startsWith("nested-index-")) &&
                    file.lastModified() < cutoff
                ) {
                    file.delete()
                }
            }
        }
    }

    /**
     * Play builds cannot read shared storage directly, so the user hands over one ROMS.zip.
     * Normal mode owns each game (including compact chip sets and cartridge ZIPs).
     * Linked mode keeps the provider URI and extracts only the requested game.
     */
    suspend fun importCollection(
        uri: Uri,
        lowStorage: Boolean = false,
        onProgress: (ImportProgress) -> Unit = {}
    ): ImportResult = withOperationLock {
        onProgress(ImportProgress(scanning = true))
        val displayName = runCatching { queryDisplayName(uri) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "roms.zip"
        val permission = runCatching { takePermission(uri) }
            .onFailure { android.util.Log.w("RomImporter", "takePermission failed for $uri: ${it.javaClass.simpleName}: ${it.message}") }
            .isSuccess || runCatching {
                context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            }.getOrDefault(false)
        if (lowStorage && !permission) {
            android.util.Log.w("RomImporter", "lowStorage aborted: persistable permission unavailable for $uri")
            return@withOperationLock ImportResult(failed = 1, total = 1, issue = ImportIssue.ReadError)
        }
        if (!looksLikeArchive(uri)) return@withOperationLock ImportResult(invalid = true)
        val batch = Batch(libraryRepository.library.value, currentCoroutineContext())
        var source = (if (lowStorage) openDirectArchive(uri) else openArchive(uri, displayName, batch.budget))
            ?: return@withOperationLock ImportResult(
                failed = 1, total = 1, issue = batch.budget.issue ?: if (lowStorage) ImportIssue.ReadError else null
            )
        try {
            if (lowStorage) {
                val total = indexArchive(source, uri, batch, onProgress)
                commit(batch)
                onProgress(ImportProgress(total, total, "", false))
                return@withOperationLock batch.result(total)
            }
            // Prefer direct SeekableByteChannel access (works on Android 14/15 SAF & >4 GiB ZIP64
            // without staging a multi-GB copy); only stage if neither channel nor /proc/self/fd works.
            val canReadDirectChannel = !source.staged && source.hasDescriptor &&
                RomArchives.entriesDirect(source::openChannel, MAX_ARCHIVE_ENTRIES).isNotEmpty()
            if (!source.staged && !canReadDirectChannel && RomArchives.entries(source.file, MAX_ARCHIVE_ENTRIES).isEmpty()) {
                source.close()
                source = stageSource(uri, displayName, batch.budget, MAX_STAGE_ARCHIVE_BYTES)
                    ?: return@withOperationLock ImportResult(
                        failed = 1, total = 1, issue = batch.budget.issue
                    )
            }
            val progress = CollectionProgress(onProgress)
            progress.scanning()
            val directZipOpener = if (canReadDirectChannel) ({ RomArchives.openZipDirect(source::openChannel) }) else null
            val total = importArchiveCollection(source.file, batch, batch.seen, progress, 0,
                openDirectZip = directZipOpener, collectionName = displayName)
            commit(batch)
            var result = batch.result(total)
            var grandTotal = total
            // Only an unreadable descriptor is worth a second pass. Content failures (unsupported
            // members, quota, corrupt data) would repeat identically against a staged copy.
            if (result.failed > 0 && batch.budget.readerFailure &&
                batch.budget.issue == null && !source.staged
            ) {
                source.close()
                val staged = stageSource(uri, displayName, maxBytes = MAX_STAGE_ARCHIVE_BYTES)
                if (staged != null) {
                    source = staged
                    val retryProgress = CollectionProgress(onProgress)
                    retryProgress.scanning()
                    val retry = Batch(libraryRepository.library.value, currentCoroutineContext())
                    val retryTotal =
                        importArchiveCollection(source.file, retry, retry.seen, retryProgress, 0, collectionName = displayName)
                    commit(retry)
                    val retryResult = retry.result(retryTotal)
                    grandTotal = maxOf(grandTotal, retryTotal)
                    val firstPass = ImportRound(result.imported, result.skipped, result.failed, total)
                    val consoles = LinkedHashMap(result.consoles)
                    retryResult.consoles.forEach { (id, count) -> consoles.merge(id, count, Int::plus) }
                    // The staged copy is the fallback for an unreadable descriptor; if members
                    // still fail, say the archive could not be read instead of a generic error.
                    val issue = retryResult.issue ?: result.issue
                        ?: if (retryResult.failed > 0 && retry.budget.readerFailure) {
                            ImportIssue.ReadError
                        } else null
                    result = ImportResult(
                        imported = firstPass.imported + retryResult.imported,
                        // The retry re-reads the whole archive, so its final skip/fail counts
                        // already include everything the first pass could not finish; adding
                        // the passes would count earlier failures twice.
                        skipped = retryResult.skipped,
                        failed = retryResult.failed,
                        total = grandTotal,
                        consoles = consoles,
                        issue = issue,
                        firstPass = firstPass,
                        retryPass = ImportRound(
                            retryResult.imported, retryResult.skipped, retryResult.failed, retryTotal
                        )
                    )
                }
            }
            onProgress(ImportProgress(grandTotal, grandTotal, "", false))
            result
        } finally {
            source.close()
        }
    }

    private suspend fun stageSource(
        uri: Uri,
        displayName: String,
        budget: ImportBudget? = null,
        maxBytes: Long = MAX_STAGE_ARCHIVE_BYTES
    ): ArchiveSource? {
        val staged = stageFile(
            { runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() },
            displayName,
            budget,
            maxBytes
        ) ?: return null
        return ArchiveSource(staged, descriptor = null, staged = true)
    }

    private class ArchiveSource(
        val file: File,
        private val descriptor: ParcelFileDescriptor?,
        val staged: Boolean,
        private val reopenDescriptor: (() -> ParcelFileDescriptor?)? = null
    ) {
        val hasDescriptor: Boolean get() = descriptor != null

        fun openChannel(): java.nio.channels.SeekableByteChannel {
            // Open a fresh PFD per channel so concurrent readers (outer ZIP + nested reads)
            // never clobber each other's shared kernel file offset (unlike dup()).
            val fresh = reopenDescriptor?.invoke()
            val pfd = fresh ?: ParcelFileDescriptor.dup(requireNotNull(descriptor).fileDescriptor)
            return ParcelFileDescriptor.AutoCloseInputStream(pfd).channel
        }

        fun close() {
            runCatching { descriptor?.close() }
            if (staged) runCatching { file.delete() }
        }
    }

    private fun openDirectArchive(uri: Uri): ArchiveSource? {
        val descriptor = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }
            .onFailure { android.util.Log.w("RomImporter", "openDirectArchive PFD failed for $uri: ${it.message}") }
            .getOrNull() ?: return null
        val file = File("/proc/self/fd/${descriptor.fd}")
        val readable = runCatching {
            if (descriptor.statSize > 0L) true
            else if (file.isFile && file.length() > 0L) true
            else ParcelFileDescriptor.AutoCloseInputStream(
                ParcelFileDescriptor.dup(descriptor.fileDescriptor)
            ).channel.use { ch -> ch.size() > 0L }
        }.onFailure {
            android.util.Log.w("RomImporter", "openDirectArchive size check failed for $uri: ${it.message}")
        }.getOrDefault(false)
        if (readable) {
            return ArchiveSource(file, descriptor, staged = false) {
                runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            }
        }
        android.util.Log.w("RomImporter", "openDirectArchive rejected $uri (statSize=${descriptor.statSize})")
        runCatching { descriptor.close() }
        return null
    }

    /**
     * File Manager Plus and the Downloads provider hand over a descriptor for the real file, so the
     * archive is read in place instead of being copied into app storage first. Copying an 800 MB
     * ZIP doubled the disk traffic and made collection imports look frozen; providers that only
     * expose a stream still fall back to the staged copy.
     */
    private suspend fun openArchive(
        uri: Uri,
        displayName: String,
        budget: ImportBudget? = null
    ): ArchiveSource? {
        val descriptor = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }
            .getOrNull()
        if (descriptor != null) {
            val file = File("/proc/self/fd/${descriptor.fd}")
            if (runCatching { descriptor.statSize > 0L || (file.isFile && file.length() > 0L) }.getOrDefault(false)) {
                return ArchiveSource(file, descriptor, staged = false) {
                    runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
                }
            }
            runCatching { descriptor.close() }
        }
        val staged = stageFile(
            { runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() },
            displayName,
            budget
        ) ?: return null
        return ArchiveSource(staged, descriptor = null, staged = true)
    }

    /** Tracks one import session's unpacking budget; the first violation is the reported one. */
    private class ImportBudget(private val job: CoroutineContext) : WriteMeter {
        override fun checkActive() = job.ensureActive()
        var unpackedBytes = 0L
        var nestedArchives = 0
        var issue: ImportIssue? = null
        var readerFailure = false

        fun fail(reason: ImportIssue) {
            if (issue == null) issue = reason
        }

        /** Counts bytes while they are written, so a lying member header cannot overdraw. */
        override fun add(bytes: Long) {
            checkActive()
            unpackedBytes += bytes
            if (unpackedBytes > MAX_SESSION_BYTES) {
                fail(ImportIssue.TooLarge)
                throw ArchiveLimitException()
            }
        }
    }

    private class Batch(games: List<LibraryGame>, job: CoroutineContext) {
        val seen = GameIdentityIndex(games)
        val pending = mutableListOf<LibraryGame>()
        val budget = ImportBudget(job)
        var committed = 0
        var lastGameId: String? = null
        val consoles = LinkedHashMap<String, Int>()
        var skipped = 0
        var failed = 0
        var deadline = System.currentTimeMillis() + FLUSH_INTERVAL_MS

        fun shouldFlush(): Boolean =
            pending.size >= FLUSH_SIZE || (pending.isNotEmpty() && System.currentTimeMillis() >= deadline)

        fun result(total: Int) = ImportResult(
            imported = committed,
            skipped = skipped,
            failed = failed,
            total = total,
            consoles = LinkedHashMap(consoles),
            issue = budget.issue,
            lastGameId = if (committed == 1) lastGameId else null
        )

        companion object {
            const val FLUSH_SIZE = 64
            const val FLUSH_INTERVAL_MS = 1_500L
        }
    }

    private suspend fun commit(batch: Batch) {
        if (batch.pending.isEmpty()) return
        val games = batch.pending.toList()
        batch.pending.clear()
        batch.deadline = System.currentTimeMillis() + Batch.FLUSH_INTERVAL_MS
        val added = libraryRepository.addLibraryGames(games)
        batch.committed += added.size
        if (added.isNotEmpty()) batch.lastGameId = added.last().id
        added.forEach { batch.consoles.merge(it.consoleId, 1, Int::plus) }
    }

    private data class CollectionSet(
        val main: ArchiveEntry,
        val members: List<ArchiveEntry>
    )

    private data class CollectionItem(
        val console: ConsoleInfo,
        val fileName: String,
        val title: String,
        val mainEntry: String,
        val mainTarget: File,
        val targets: List<Pair<String, File>>,
        val folder: File?
    )

    /**
     * One counter for the whole collection. Nested archives extend the same total instead of
     * starting their own 1/N, so the bar never jumps back to a meaningless fraction mid-import.
     */
    internal class CollectionProgress(private val emit: (ImportProgress) -> Unit) {
        private var current = 0
        private var total = 0
        private var note: String? = null

        fun scanning() = emit(ImportProgress(scanning = true, note = note))

        fun expect(count: Int) {
            if (count > 0) total += count
        }

        fun opening(fileName: String) {
            note = fileName
            emit(ImportProgress(current, total, "", false, note))
        }

        fun advance(fileName: String) {
            current++
            note = null
            emit(ImportProgress(current, total, fileName, false))
        }

        // Reserve a single step for the child before opening it. Discovering its contents
        // must never grow the parent's denominator or finish the entire batch early.
        fun child() = CollectionProgress { step ->
            val withinChild = step.fraction ?: 0f
            emit(step.copy(overallFraction = (current + withinChild) / total.coerceAtLeast(1)))
        }
    }

    private suspend fun indexArchive(
        source: ArchiveSource,
        uri: Uri,
        batch: Batch,
        onProgress: (ImportProgress) -> Unit = {}
    ): Int {
        val archive = source.file
        val active = cancellationMeter()
        // Open the outer ZIP64 container ONCE and reuse it for listing, cue/gdi reads, and nested peeks.
        val openOuterZip = RomArchives.openZipDirect(source::openChannel)
        try {
            val entries = if (openOuterZip != null) {
                openOuterZip.entries.asSequence().filterNot { it.isDirectory }.take(MAX_ARCHIVE_ENTRIES + 1)
                    .map { ArchiveEntry(it.name.replace('\\', '/'), it.size.coerceAtLeast(0L), it.name) }
                    .toList()
            } else {
                RomArchives.entriesDirect(source::openChannel, MAX_ARCHIVE_ENTRIES)
            }
            if (entries.isEmpty()) { batch.budget.fail(ImportIssue.ReadError); return 0 }
            if (entries.size > MAX_ARCHIVE_ENTRIES) { batch.budget.fail(ImportIssue.TooManyEntries); return 0 }
            val valid = entries.map { it.copy(name = normalizeArchivePath(it.name)) }
                .filter { it.size > 0 && it.size <= MAX_MEMBER_BYTES && !skippedArchivePath(it.name) }
            val byLower = valid.associateBy { it.name.lowercase(Locale.ROOT) }
            val members = mutableSetOf<String>()
            val discs = valid.filter { it.extension in setOf("cue", "gdi") }.mapNotNull { main ->
                resolveDiscSet(main, valid, byLower, archive) { name ->
                    if (openOuterZip != null) {
                        RomArchives.readEntryTextFromOpenZip(openOuterZip, name, batch.budget)
                    } else {
                        RomArchives.readEntryTextDirect(source::openChannel, name)
                    }
                }?.let { set ->
                    set.forEach { members += it.name.lowercase(Locale.ROOT) }
                    main
                }
            }
            val discFolders = valid.filter { it.extension in setOf("cue", "gdi") }
                .map { it.name.substringBeforeLast('/', "").lowercase(Locale.ROOT) }.toSet()
            val singles = valid.filter { entry ->
                entry.name.lowercase(Locale.ROOT) !in members &&
                    entry.extension !in archiveExtensions && entry.extension !in setOf("cue", "gdi", "scummvm", "uae") &&
                    !(entry.extension in setOf("bin", "img") && entry.name.substringBeforeLast('/', "").lowercase(Locale.ROOT) in discFolders)
            }
            val candidates = (singles + discs).sortedBy { it.name.lowercase(Locale.ROOT) }
            val nestedArchives = valid.filter { it.extension in archiveExtensions }
            val nestedCap = nestedArchives.take(MAX_NESTED_ARCHIVES)
            val progressTotal = (candidates.size + nestedCap.size).coerceAtLeast(1)
            var total = 0
            for ((candIdx, entry) in candidates.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (candIdx == 0 || candIdx % 25 == 0) {
                    onProgress(ImportProgress(candIdx, progressTotal, entry.name.substringAfterLast('/'), false))
                }
                val console = if (entry.extension in setOf("cue", "gdi")) consoleForDiscEntry(entry, consoleHint(entry.name))
                    else collectionConsole(entry, null)
                if (console == null) continue
                total++
                val fileName = sanitizeFileName(entry.name.substringAfterLast('/'))
                if (!claim(console.id, fileName, batch.seen)) { batch.skipped++; continue }
                batch.pending += buildGame(cleanTitle(fileName.substringBeforeLast('.')), console,
                    archive, entry.name, fileName, uri.buildUpon().fragment(entry.name).build().toString(), openOuterZip)
                if (batch.shouldFlush()) withContext(NonCancellable) { commit(batch) }
            }
            val neoGeoConsole = ConsoleCatalog.get("neogeo")
            for ((idx, outer) in nestedCap.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (idx == 0 || idx % 15 == 0) {
                    onProgress(ImportProgress(candidates.size + idx, progressTotal, outer.name.substringAfterLast('/'), false))
                }
                if ("!/" in outer.name) { batch.skipped++; continue }
                val outerFileName = sanitizeFileName(outer.name.substringAfterLast('/'))
                if (outer.extension == "zip" && NeoGeoZipConverter.isNeoGeoBiosZip(outerFileName)) {
                    if (NeoGeoZipConverter.isInstallableBiosZip(outerFileName)) {
                        val dest = File(File(context.filesDir, "system").apply { mkdirs() }, outerFileName.lowercase(Locale.ROOT))
                        // Never overwrite a fuller installed BIOS pack (e.g. 1.8 MB neogeo.zip) with a smaller legacy zip.
                        if (!dest.isFile || outer.size > dest.length()) {
                            if (openOuterZip != null) {
                                RomArchives.extractFromOpenZip(openOuterZip, outer.name, dest, MAX_MEMBER_BYTES, active)
                            } else {
                                extractIndexedArchive(source, outer)?.let { tempBios ->
                                    try { installNeoGeoBiosZip(tempBios, outerFileName) } finally { tempBios.delete() }
                                }
                            }
                        }
                    }
                    batch.skipped++
                    continue
                }
                val nested: List<ArchiveEntry>? = if (openOuterZip != null && outer.extension == "zip") {
                    RomArchives.inspectNestedZipEntries(openOuterZip, outer.name, context.cacheDir, MAX_ARCHIVE_ENTRIES, meter = active)
                } else {
                    val temporary = extractIndexedArchive(source, outer)
                    if (temporary == null) {
                        null
                    } else {
                        try {
                            RomArchives.entries(temporary, MAX_ARCHIVE_ENTRIES)
                        } finally {
                            temporary.delete()
                        }
                    }
                }
                if (nested == null) { batch.failed++; continue }
                if (nested.size > MAX_ARCHIVE_ENTRIES) { batch.failed++; continue }
                val hint = consoleHint(outer.name)
                // Multi-chip Neo Geo .zip romsets (p/s/m/v/c chips) convert on-the-fly to .neo for Geolith.
                if (outer.extension == "zip" && neoGeoConsole != null &&
                    NeoGeoZipConverter.looksLikeNeoGeoZip(nested.map { it.name })
                ) {
                    val neoFileName = outerFileName.substringBeforeLast('.') + ".neo"
                    total++
                    if (!claim(neoGeoConsole.id, neoFileName, batch.seen)) { batch.skipped++; continue }
                    val pending = "${outer.name}!/${NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER}"
                    batch.pending += buildGame(
                        NeoGeoZipConverter.displayTitle(outerFileName),
                        neoGeoConsole,
                        archive,
                        pending,
                        neoFileName,
                        uri.buildUpon().fragment(pending).build().toString()
                    )
                    if (batch.shouldFlush()) withContext(NonCancellable) { commit(batch) }
                    continue
                }
                val cartridges = cartridgeArchiveEntries(nested, hint).filter {
                    it.size > 0 && it.size <= MAX_MEMBER_BYTES && !skippedArchivePath(normalizeArchivePath(it.name)) && "!/" !in it.name
                }
                if (cartridges.isEmpty()) { batch.skipped++; continue }
                for (inner in cartridges) {
                    val console = consoleForFile(inner.extension, consoleHint(inner.name) ?: hint) ?: continue
                    val fileName = sanitizeFileName(inner.name.substringAfterLast('/'))
                    total++
                    if (!claim(console.id, fileName, batch.seen)) { batch.skipped++; continue }
                    val pending = "${outer.name}!/${inner.name}"
                    batch.pending += buildGame(cleanTitle(fileName.substringBeforeLast('.')), console,
                        archive, pending, fileName, uri.buildUpon().fragment(pending).build().toString(), openOuterZip)
                    if (batch.shouldFlush()) withContext(NonCancellable) { commit(batch) }
                }
            }
            val unsupported = (nestedArchives.size - MAX_NESTED_ARCHIVES).coerceAtLeast(0) +
                valid.count { it.extension in setOf("scummvm", "uae") }
            batch.skipped += unsupported
            return total + unsupported
        } finally {
            runCatching { openOuterZip?.close() }
            withContext(NonCancellable) { commit(batch) }
        }
    }

    /** A nested container must be seekable; stage only that container and always delete it. */
    private suspend fun extractIndexedArchive(source: ArchiveSource, entry: ArchiveEntry): File? {
        if (!hasCacheSpaceFor(entry.size)) return null
        val temporary = runCatching { File.createTempFile("nested-index-", ".${entry.extension}", context.cacheDir) }.getOrNull() ?: return null
        var success = false
        try {
            val budget = ImportBudget(currentCoroutineContext())
            var sinceCheck = 0L
            val meter = object : WriteMeter {
                override fun checkActive() = budget.checkActive()
                override fun add(bytes: Long) {
                    budget.add(bytes)
                    sinceCheck += bytes
                    if (sinceCheck >= 2L * 1024 * 1024) {
                        sinceCheck = 0L
                        if (!hasCacheSpaceFor(2L * 1024 * 1024)) throw ArchiveLimitException()
                    }
                }
            }
            val done = RomArchives.extractEntriesDirect(source::openChannel,
                listOf(entry.name to temporary), MAX_MEMBER_BYTES, meter)
            success = done?.contains(entry.name) == true && temporary.length() > 0L
            return temporary.takeIf { success }
        } catch (_: ArchiveLimitException) {
            return null
        } finally { if (!success) temporary.delete() }
    }

    private suspend fun importArchiveCollection(
        archive: File,
        batch: Batch,
        seen: GameIdentityIndex,
        progress: CollectionProgress,
        depth: Int,
        parentHint: String? = null,
        openDirectZip: (() -> org.apache.commons.compress.archivers.zip.ZipFile?)? = null,
        collectionName: String? = null
    ): Int {
        val active = cancellationMeter()
        val unpublished = mutableSetOf<CollectionItem>()
        val openZip = openDirectZip?.invoke() ?: RomArchives.openZipFile(archive)
        try {
            val entries = if (openZip != null) {
                openZip.entries.asSequence().filterNot { it.isDirectory }.take(MAX_ARCHIVE_ENTRIES + 1)
                    .map { ArchiveEntry(it.name.replace('\\', '/'), it.size.coerceAtLeast(0L), it.name) }.toList()
            } else {
                RomArchives.entries(archive, MAX_ARCHIVE_ENTRIES)
            }
            if (entries.isEmpty()) return 0
            if (entries.size > MAX_ARCHIVE_ENTRIES) {
                batch.budget.fail(ImportIssue.TooManyEntries)
                return 0
            }
            val valid = entries
                .map { it.copy(name = normalizeArchivePath(it.name)) }
                .filter { it.size > 0L && !skippedArchivePath(it.name) }
            if (valid.isEmpty()) return 0
            if (valid.any { it.size > MAX_MEMBER_BYTES }) {
                batch.budget.fail(ImportIssue.TooLarge)
                return 0
            }
            if (collectionName != null && collectionName.endsWith(".zip", true) &&
                valid.none { it.extension in archiveExtensions } &&
                NeoGeoZipConverter.looksLikeNeoGeoZip(valid.map { it.name })
            ) {
                progress.expect(1)
                when (val outcome = importNeoGeoZip(archive, collectionName, batch)) {
                    is Outcome.Imported -> batch.pending += outcome.game
                    Outcome.Skipped -> batch.skipped++
                    Outcome.Failed -> batch.failed++
                }
                progress.advance(collectionName)
                return 1
            }
            // Only charge non-archive direct members up front; nested archives charge as each ROM is written.
            val directDeclaredBytes = valid.filter { it.extension !in archiveExtensions }.sumOf { it.size }
            if (batch.budget.unpackedBytes + directDeclaredBytes > MAX_SESSION_BYTES) {
                batch.budget.fail(ImportIssue.TooLarge)
                return 0
            }
            // Check free space per chunk below. The sum of raw cartridges is never resident.
            val byLower = valid.associateBy { it.name.lowercase(Locale.ROOT) }

            val sets = mutableListOf<CollectionSet>()
            val setMembers = mutableSetOf<String>()
            valid.filter { it.extension in setOf("scummvm", "uae") }
                .groupBy { it.name.substringBeforeLast('/', "") }.forEach { (directory, launchers) ->
                    val main = launchers.singleOrNull() ?: return@forEach
                    val prefix = if (directory.isBlank()) "" else "$directory/"
                    val members = valid.filter { it.name.startsWith(prefix) }
                    if (members.size < 2 || members.count { it.extension in setOf("scummvm", "uae") } != 1) return@forEach
                    sets += CollectionSet(main, members)
                    members.forEach { setMembers += it.name.lowercase(Locale.ROOT) }
                }
            val discSheetFolders = valid.filter { it.extension == "cue" || it.extension == "gdi" }
                .map { it.name.substringBeforeLast('/', "").lowercase(Locale.ROOT) }.toSet()
            valid.filter {
                (it.extension == "cue" || it.extension == "gdi") && it.name.lowercase(Locale.ROOT) !in setMembers
            }.forEach { main ->
                val members = resolveDiscSet(main, valid, byLower, archive,
                    if (openZip != null) ({ name -> RomArchives.readEntryTextFromOpenZip(openZip, name, active) }) else null)
                    ?: return@forEach
                sets += CollectionSet(main, members)
                members.forEach { setMembers += it.name.lowercase(Locale.ROOT) }
            }

            val items = mutableListOf<CollectionItem>()
            valid.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { entry ->
                if (entry.name.lowercase(Locale.ROOT) in setMembers) { return@forEach }
                if (entry.extension in archiveExtensions) return@forEach
                if (entry.extension == "cue" || entry.extension == "gdi") return@forEach
                // An incomplete disc set must not turn its surviving tracks into standalone games.
                if (entry.extension in setOf("bin", "img") &&
                    entry.name.substringBeforeLast('/', "").lowercase(Locale.ROOT) in discSheetFolders &&
                    (consoleHint(entry.name) ?: parentHint) in ConsoleCatalog.discConsoleIds
                ) return@forEach
                val console = collectionConsole(entry, parentHint) ?: return@forEach
                val entryName = entry.name.substringAfterLast('/')
                val fileName = sanitizeFileName(entryName)
                if (!claim(console.id, fileName, seen)) {
                    batch.skipped++
                    return@forEach
                }
                val destination = uniqueFile(consoleDirectory(console.id), fileName)
                items += CollectionItem(
                    console = console,
                    fileName = fileName,
                    title = cleanTitle(entryName.substringBeforeLast('.')),
                    mainEntry = entry.name,
                    mainTarget = destination,
                    targets = listOf(entry.name to destination),
                    folder = null
                )
            }

            sets.forEach { set ->
                val hint = consoleHint(set.main.name) ?: parentHint
                val console = if (set.main.extension in setOf("scummvm", "uae")) {
                    consoleForFile(set.main.extension, hint)
                } else {
                    consoleForDiscEntry(set.main, hint)
                } ?: return@forEach
                val mainName = set.main.name.substringAfterLast('/')
                val fileName = sanitizeFileName(mainName)
                if (!claim(console.id, fileName, seen)) {
                    batch.skipped++
                    return@forEach
                }
                val folder = uniqueDirectory(
                    consoleDirectory(console.id),
                    sanitizeFileName(mainName.substringBeforeLast('.'))
                )
                val root = folder.canonicalFile
                val prefix = set.main.name.substringBeforeLast('/', "").let {
                    if (it.isBlank()) "" else "$it/"
                }
                val targets = set.members.mapNotNull { member ->
                    val relative = member.name.removePrefix(prefix).trimStart('/')
                    val target = runCatching { File(root, relative).canonicalFile }.getOrNull()
                        ?: return@mapNotNull null
                    if (!target.path.startsWith(root.path + File.separator)) return@mapNotNull null
                    member.name to target
                }
                val mainTarget = targets.firstOrNull { it.first == set.main.name }?.second
                if (targets.size != set.members.size || mainTarget == null) {
                    runCatching { folder.deleteRecursively() }
                    batch.failed++
                    return@forEach
                }
                items += CollectionItem(
                    console = console,
                    fileName = fileName,
                    title = cleanTitle(mainName.substringBeforeLast('.')),
                    mainEntry = set.main.name,
                    mainTarget = mainTarget,
                    targets = targets,
                    folder = folder
                )
            }

            val nestedEntries = if (depth < MAX_NESTED_ARCHIVE_DEPTH) valid.filter {
                it.extension in archiveExtensions && it.name.lowercase(Locale.ROOT) !in setMembers
            } else emptyList()
            progress.expect(items.size + nestedEntries.size)
            val declaredSizes = valid.associate { it.name to it.size }
            unpublished += items
            for (chunk in items.chunked(EXTRACT_CHUNK)) {
                batch.budget.checkActive()
                if (batch.budget.issue != null) break
                val chunkBytes = chunk.flatMap { it.targets }
                    .sumOf { (name, _) -> declaredSizes[name] ?: 0L }
                if (!hasSpaceFor(minOf(chunkBytes, MAX_SESSION_BYTES - batch.budget.unpackedBytes))) {
                    batch.budget.fail(ImportIssue.LowStorage)
                    break
                }
                val extracted: Set<String>? = try {
                    if (openZip != null) {
                        val done = mutableSetOf<String>()
                        for ((entryName, target) in chunk.flatMap { it.targets }) {
                            if (RomArchives.extractFromOpenZip(openZip, entryName, target, MAX_MEMBER_BYTES, batch.budget)) {
                                done += entryName
                            }
                        }
                        done
                    } else {
                        RomArchives.extractEntries(
                            archive, chunk.flatMap { it.targets }, MAX_MEMBER_BYTES, batch.budget
                        )
                    }
                } catch (_: ArchiveLimitException) {
                    batch.budget.fail(ImportIssue.TooLarge)
                    chunk.forEach { item ->
                        cleanupFailedItem(item)
                        batch.failed++
                    }
                    break
                }
                if (extracted == null) {
                    // The container stopped mid-read; a staged retry may still succeed.
                    batch.budget.readerFailure = true
                    chunk.forEach { item ->
                        cleanupFailedItem(item)
                        batch.failed++
                    }
                    break
                }
                for (item in chunk) {
                    progress.advance(item.fileName)
                    val complete = item.mainEntry in extracted &&
                        item.mainTarget.isFile && item.mainTarget.length() > 0L &&
                        (item.folder == null || item.targets.all {
                            it.first in extracted && it.second.isFile && it.second.length() > 0L
                        })
                    if (!complete) {
                        cleanupFailedItem(item)
                        batch.failed++
                        continue
                    }
                    batch.pending += if (item.folder == null) {
                        storeCartridge(item.title, item.console, item.mainTarget)
                    } else buildGame(item.title, item.console, item.mainTarget, null, null)
                    unpublished.remove(item)
                    if (batch.shouldFlush()) withContext(NonCancellable) { commit(batch) }
                }
            }

            var nestedTotal = 0
            if (depth < MAX_NESTED_ARCHIVE_DEPTH && batch.budget.issue == null) {
                val staging = File(romsRoot(), ".import").apply { mkdirs() }
                for (entry in nestedEntries) {
                    batch.budget.checkActive()
                    if (batch.budget.issue != null) break
                    if (batch.budget.nestedArchives >= MAX_NESTED_ARCHIVES) {
                        batch.budget.fail(ImportIssue.TooManyEntries)
                        break
                    }
                    if (!hasSpaceFor(entry.size)) {
                        batch.budget.fail(ImportIssue.LowStorage)
                        break
                    }
                    batch.budget.nestedArchives++
                    val nestedName = sanitizeFileName(entry.name.substringAfterLast('/'))
                    try {
                        if (entry.extension == "zip" && NeoGeoZipConverter.isNeoGeoBiosZip(nestedName)) {
                            if (NeoGeoZipConverter.isInstallableBiosZip(nestedName)) {
                                val dest = File(File(context.filesDir, "system").apply { mkdirs() }, nestedName.lowercase(Locale.ROOT))
                                if (!dest.isFile || entry.size > dest.length()) {
                                    if (openZip != null) {
                                        RomArchives.extractFromOpenZip(openZip, entry.name, dest, MAX_MEMBER_BYTES, active)
                                    } else {
                                        RomArchives.extractEntry(archive, entry.name, dest, MAX_MEMBER_BYTES, active)
                                    }
                                }
                            }
                            batch.skipped++
                            continue
                        }
                        val nested = File(staging, "nested-${UUID.randomUUID()}.${entry.extension}")
                        progress.opening(nestedName)
                        val unpacked = try {
                            if (openZip != null) {
                                RomArchives.extractFromOpenZip(openZip, entry.name, nested, MAX_MEMBER_BYTES, active)
                            } else {
                                RomArchives.extractEntry(archive, entry.name, nested, MAX_MEMBER_BYTES, active)
                            }
                        } catch (_: ArchiveLimitException) {
                            batch.budget.fail(ImportIssue.TooLarge)
                            runCatching { nested.delete() }
                            batch.failed++
                            continue
                        }
                        if (!unpacked) {
                            batch.budget.readerFailure = true
                            batch.failed++
                            continue
                        }
                        try {
                            val nestedHint = consoleHint(entry.name) ?: parentHint
                            val innerEntries = if (entry.extension == "zip") {
                                RomArchives.entries(nested, MAX_ARCHIVE_ENTRIES)
                            } else emptyList()
                            if (entry.extension == "zip" && NeoGeoZipConverter.looksLikeNeoGeoZip(innerEntries.map { it.name })) {
                                val outcome = importNeoGeoZip(nested, nestedName, batch)
                                when (outcome) {
                                    is Outcome.Imported -> {
                                        batch.pending += outcome.game
                                        nestedTotal++
                                        if (batch.shouldFlush()) withContext(NonCancellable) { commit(batch) }
                                    }
                                    Outcome.Skipped -> {
                                        batch.skipped++
                                    }
                                    Outcome.Failed -> {
                                        batch.failed++
                                    }
                                }
                            } else {
                                nestedTotal += importArchiveCollection(
                                    nested, batch, seen, progress.child(), depth + 1, nestedHint
                                )
                            }
                        } finally {
                            runCatching { nested.delete() }
                        }
                    } finally {
                        progress.advance(nestedName)
                    }
                }
            }
            return items.size + nestedTotal
        } finally {
            unpublished.forEach(::cleanupFailedItem)
            runCatching { openZip?.close() }
            withContext(NonCancellable) { commit(batch) }
        }
    }

    private fun installNeoGeoBiosZip(source: File, fileName: String) {
        if (!NeoGeoZipConverter.isInstallableBiosZip(fileName)) return
        val systemDir = File(context.filesDir, "system").apply { mkdirs() }
        val dest = File(systemDir, fileName.lowercase(Locale.ROOT))
        // A larger archive can still lack the system ROM. Never downgrade an existing mode
        // during a library scan. Explicit replacements remain available in BIOS settings.
        val archive = NeoGeoFirmware.inspect(source)
        val current = NeoGeoFirmware.read(systemDir)
        val candidate = when (dest.name) {
            "neogeo.zip" -> current.copy(mvs = archive)
            "aes.zip" -> current.copy(aes = archive)
            else -> null
        }
        if (candidate != null) {
            if (archive.entries.isEmpty() || !candidate.ready.containsAll(current.ready)) return
            if (dest.isFile && candidate.ready == current.ready) return
        } else if (dest.isFile && dest.length() >= source.length()) return
        runCatching { AtomicFiles.write(dest) { out -> source.inputStream().use { it.copyTo(out) } } }
    }

    private fun importNeoGeoZip(source: File, fileName: String, batch: Batch): Outcome {
        if (NeoGeoZipConverter.isNeoGeoBiosZip(fileName)) {
            installNeoGeoBiosZip(source, fileName)
            return Outcome.Skipped
        }
        val console = ConsoleCatalog.get("neogeo") ?: return Outcome.Failed
        val neoName = sanitizeFileName(fileName.substringBeforeLast('.') + ".neo")
        if (!claim(console.id, neoName, batch.seen)) return Outcome.Skipped
        val destination = uniqueFile(consoleDirectory(console.id), neoName.removeSuffix(".neo") + ".zip")
        val owned = !Files.isSymbolicLink(source.toPath()) &&
            (insideFolder(source, File(romsRoot(), ".import")) ||
                insideFolder(source, File(context.cacheDir, "ext_import")))
        val marker = try {
            if (source.length() !in 1..MAX_MEMBER_BYTES) throw ArchiveLimitException()
            batch.budget.add(source.length())
            if (!owned && !hasSpaceFor(source.length())) {
                batch.budget.fail(ImportIssue.LowStorage)
                return Outcome.Failed
            }
            RomStorage.keepNeoZip(source, destination, owned)
        } catch (error: IOException) {
            if (error is ArchiveLimitException) batch.budget.fail(ImportIssue.TooLarge)
            destination.delete()
            return Outcome.Failed
        }
        return Outcome.Imported(buildGame(NeoGeoZipConverter.displayTitle(fileName), console, destination,
            marker, neoName))
    }

    private suspend fun storeCartridge(title: String, console: ConsoleInfo, raw: File): LibraryGame {
        if (RomStorage.cartridge(console.id, raw)) {
            // Resolve catalog/header metadata before replacing the raw file.
            val original = buildGame(title, console, raw, null, null)
            val zip = uniqueFile(raw.parentFile!!, raw.name + ".zip")
            val compressed = try {
                RomStorage.compress(raw, zip, verify = false)
            } catch (_: IOException) {
                false
            }
            if (compressed) {
                if (raw.delete()) return original.copy(filePath = zip.absolutePath, pendingEntry = raw.name)
                zip.delete()
            }
            return original
        }
        return buildGame(title, console, raw, null, null)
    }

    private fun cleanupFailedItem(item: CollectionItem) {
        if (item.folder != null) {
            runCatching { item.folder.deleteRecursively() }
        } else {
            runCatching { item.targets.forEach { target -> target.second.delete() } }
        }
    }

    /** Checks available storage via StatFs; falls back to allowing import only if StatFs fails. */
    private fun hasSpaceFor(required: Long): Boolean {
        val dir = runCatching {
            generateSequence(romsRoot()) { it.parentFile }.firstOrNull { it.exists() }
        }.getOrNull() ?: return true
        val available = runCatching { StatFs(dir.path).availableBytes }.getOrNull() ?: return true
        return available >= required + LOW_STORAGE_BUFFER
    }

    private fun hasCacheSpaceFor(required: Long): Boolean = runCatching {
        StatFs(context.cacheDir.path).availableBytes >= required + LOW_STORAGE_BUFFER
    }.getOrDefault(false)

    private fun collectionConsole(entry: ArchiveEntry, parentHint: String?): ConsoleInfo? {
        val hint = consoleHint(entry.name) ?: parentHint
        return when (entry.extension) {
            in ConsoleCatalog.genericExtensions -> hint?.let { consoleForFile(entry.extension, it) }
            "m3u", "cue", "gdi" -> null // Sheets and companions are resolved as a set.
            "prg", "p00", "abs", "cof", "o" -> consoleForFile(entry.extension, hint)
            in ConsoleCatalog.programExtensions -> null
            in cartridgeExtensions -> consoleForFile(entry.extension, hint)
            in discExtensions -> consoleForDiscEntry(entry, hint)
            else -> null
        }
    }

    /**
     * A cue/gdi is only useful with its track files. The references are read from the small
     * text member, so a collection import never guesses wrong and never drops a track.
     */
    private fun resolveDiscSet(
        main: ArchiveEntry,
        entries: List<ArchiveEntry>,
        byLower: Map<String, ArchiveEntry>,
        archive: File,
        readText: ((String) -> String?)? = null
    ): List<ArchiveEntry>? {
        val folder = main.name.substringBeforeLast('/', "")
        val refs = mutableListOf<String>()
        val text = if (readText != null) readText(main.name) else RomArchives.readEntryText(archive, main.name)
        if (!text.isNullOrBlank()) {
            when (main.extension) {
                "cue" -> CUE_FILE.findAll(text).forEach { match ->
                    refs += match.groupValues[1].ifBlank { match.groupValues[2] }
                }
                "m3u" -> text.lineSequence().map(String::trim)
                    .filter { it.isNotEmpty() && !it.startsWith("#") }.toCollection(refs)
                else -> GDI_TRACK.findAll(text).forEach { match ->
                    refs += match.groupValues[1].trim().trim('"')
                }
            }
        }
        val members = mutableListOf(main)
        if (refs.isEmpty()) {
            if (main.extension != "cue") return null
            val base = main.name.substringAfterLast('/').substringBeforeLast('.').lowercase(Locale.ROOT)
            entries.filter { entry ->
                entry !== main &&
                    entry.name.substringBeforeLast('/') == folder &&
                    entry.extension == "bin" &&
                    entry.name.substringAfterLast('/').substringBeforeLast('.')
                        .lowercase(Locale.ROOT) == base
            }.forEach { members += it }
            return members.takeIf { it.size > 1 }
        }
        refs.forEach { ref ->
            val resolved = resolveArchivePath(folder, ref) ?: return null
            members += byLower[resolved.lowercase(Locale.ROOT)] ?: return null
        }
        return members.distinctBy { it.name }
    }

    internal fun validateDownloadedDiscSet(main: File, files: List<File>): Boolean {
        if (main.extension.lowercase(Locale.ROOT) !in setOf("cue", "gdi", "m3u")) return true
        val entries = files.map { ArchiveEntry(it.name, it.length()) }
        val byName = entries.associateBy { it.name.lowercase(Locale.ROOT) }
        fun members(entry: ArchiveEntry) = resolveDiscSet(entry, entries, byName, main) { name ->
            File(main.parentFile, name).takeIf { it.length() <= 512 * 1024 }?.readText()
        }
        val set = members(byName.getValue(main.name.lowercase(Locale.ROOT))) ?: return false
        return set.none { it.extension == "cue" && it != set.first() && members(it) == null }
    }

    private fun normalizeArchivePath(name: String): String =
        name.replace('\\', '/').trimStart('/')

    private fun skippedArchivePath(path: String): Boolean {
        val segments = path.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return true
        if (segments.any { it.startsWith(".") || it.equals("__MACOSX", true) }) return true
        return segments.dropLast(1).any { it.lowercase(Locale.ROOT) in skippedFolders }
    }

    private fun resolveArchivePath(folder: String, ref: String): String? {
        val clean = normalizeArchivePath(ref).trim()
        if (clean.isBlank() || clean.contains("..")) return null
        return if (folder.isBlank()) clean else "$folder/$clean"
    }

    private fun looksLikeArchive(uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val head = RomArchives.readExactBytes(input, 6) ?: return@runCatching false
            when {
                head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() -> true
                head[0] == 0x37.toByte() && head[1] == 0x7A.toByte() -> true
                else -> false
            }
        } ?: false
    }.getOrDefault(false)

    private suspend fun importOne(
        openStream: () -> java.io.InputStream?,
        mime: () -> String?,
        displayNameHint: String?,
        relativePath: String?,
        batch: Batch,
        targetConsoleId: String? = null,
        stagedDownload: File? = null
    ): List<Outcome> {
        val displayName = displayNameHint ?: return listOf(Outcome.Failed)
        val rawExtension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val extension = rawExtension.ifBlank { extensionFromMime(mime()) }
        val hint = consoleHint(relativePath ?: displayName)

        if (extension in archiveExtensions) {
            val staged = stageFile(openStream, displayName, batch.budget) ?: return listOf(Outcome.Failed)
            return try {
                handleArchive(staged, displayName, hint, batch, targetConsoleId)
            } finally {
                runCatching { staged.delete() }
            }
        }
        if (extension !in importableExtensions) return listOf(Outcome.Failed)
        // Launchers and disc sheets must travel with their companion files.
        if (extension in setOf("scummvm", "uae", "cue", "gdi", "m3u")) return listOf(Outcome.Failed)

        val console = consoleForFile(extension, hint)
            ?: if (extension == "iso" && hint == null) detectIsoConsole(openStream) else null
        if (console == null || (targetConsoleId != null && console.id != targetConsoleId)) {
            return listOf(Outcome.Failed)
        }
        val safeName = sanitizeFileName(displayName)
        if (!claim(console.id, safeName, batch.seen)) return listOf(Outcome.Skipped)

        val destination = uniqueFile(consoleDirectory(console.id), safeName)
        val copied = try {
            val bytes = stagedDownload?.length() ?: 0L
            if (bytes > MAX_MEMBER_BYTES) throw ArchiveLimitException()
            if (stagedDownload != null && bytes > 0 && !java.nio.file.Files.isSymbolicLink(stagedDownload.toPath()) &&
                (insideFolder(stagedDownload, File(romsRoot(), ".import")) ||
                    insideFolder(stagedDownload, File(context.cacheDir, "ext_import"))) &&
                stagedDownload.renameTo(destination)
            ) {
                batch.budget.add(bytes)
                destination.length() == bytes
            } else {
                openStream()?.use { input ->
                    FileOutputStream(destination).use { output ->
                        RomArchives.copyBounded(input, output, MAX_MEMBER_BYTES, batch.budget)
                    }
                } != null
            }
        } catch (_: ArchiveLimitException) {
            batch.budget.fail(ImportIssue.TooLarge)
            false
        } catch (error: CancellationException) {
            destination.delete()
            throw error
        } catch (_: Exception) {
            false
        }
        if (!copied || destination.length() == 0L) {
            runCatching { destination.delete() }
            return listOf(Outcome.Failed)
        }

        val title = cleanTitle(displayName.substringBeforeLast('.'))
        return try {
            listOf(Outcome.Imported(storeCartridge(title, console, destination)))
        } catch (error: CancellationException) {
            destination.delete()
            throw error
        }
    }

    /**
     * Decides what an archive really holds and turns it into a library entry.
     * Cartridge ROMs are unpacked individually; disc archives are extracted with their companions.
     */
    private suspend fun handleArchive(
        archive: File,
        displayName: String,
        hint: String?,
        batch: Batch,
        targetConsoleId: String? = null,
        primaryEntry: String? = null
    ): List<Outcome> {
        val safeName = sanitizeFileName(displayName)
        if (safeName.substringAfterLast('.', "").equals("zip", ignoreCase = true) &&
            NeoGeoZipConverter.isNeoGeoBiosZip(safeName)
        ) {
            if (targetConsoleId != null) return listOf(Outcome.Failed)
            installNeoGeoBiosZip(archive, safeName)
            return listOf(Outcome.Skipped)
        }
        val entries = RomArchives.entries(archive, MAX_ARCHIVE_ENTRIES)
        if (entries.isEmpty()) {
            batch.budget.readerFailure = true
            return listOf(Outcome.Failed)
        }
        if (entries.size > MAX_ARCHIVE_ENTRIES) {
            batch.budget.fail(ImportIssue.TooManyEntries)
            return listOf(Outcome.Failed)
        }
        if (entries.any { it.size > MAX_MEMBER_BYTES }) {
            batch.budget.fail(ImportIssue.TooLarge)
            return listOf(Outcome.Failed)
        }
        if (safeName.substringAfterLast('.', "").equals("zip", ignoreCase = true) &&
            NeoGeoZipConverter.looksLikeNeoGeoZip(entries.map { it.name })
        ) {
            if (targetConsoleId != null && targetConsoleId != "neogeo") return listOf(Outcome.Failed)
            return listOf(importNeoGeoZip(archive, safeName, batch))
        }
        val declaredBytes = entries.sumOf { it.size }
        if (batch.budget.unpackedBytes + declaredBytes > MAX_SESSION_BYTES) {
            batch.budget.fail(ImportIssue.TooLarge)
            return listOf(Outcome.Failed)
        }
        if (!hasSpaceFor(if (entries.all { it.extension in cartridgeExtensions }) entries.maxOf { it.size } else declaredBytes)) {
            batch.budget.fail(ImportIssue.LowStorage)
            return listOf(Outcome.Failed)
        }

        val launchers = entries.filter { it.extension in setOf("scummvm", "uae") }
        if (launchers.isNotEmpty()) {
            val launcher = launchers.singleOrNull() ?: return listOf(Outcome.Failed)
            val console = consoleForFile(launcher.extension, consoleHint(launcher.name) ?: hint)
                ?: return listOf(Outcome.Failed)
            if (targetConsoleId != null && console.id != targetConsoleId) return listOf(Outcome.Failed)
            val prefix = launcher.name.substringBeforeLast('/', "").let {
                if (it.isBlank()) "" else "$it/"
            }
            if (entries.none { it != launcher && it.size > 0L && it.name.startsWith(prefix) }) {
                return listOf(Outcome.Failed)
            }
            val mainName = sanitizeFileName(launcher.name.substringAfterLast('/'))
            if (!claim(console.id, mainName, batch.seen)) return listOf(Outcome.Skipped)
            val folder = uniqueDirectory(
                consoleDirectory(console.id), sanitizeFileName(displayName.substringBeforeLast('.'))
            )
            val main = File(folder, launcher.name)
            val extracted = try {
                RomArchives.extractAll(archive, folder, MAX_MEMBER_BYTES, batch.budget)
            } catch (error: CancellationException) {
                folder.deleteRecursively()
                throw error
            } catch (_: ArchiveLimitException) {
                batch.budget.fail(ImportIssue.TooLarge)
                false
            }
            if (!extracted || !insideFolder(main, folder) || main.length() == 0L) {
                runCatching { folder.deleteRecursively() }
                return listOf(Outcome.Failed)
            }
            return listOf(
                Outcome.Imported(
                    buildGame(cleanTitle(mainName.substringBeforeLast('.')), console, main.canonicalFile, null, mainName)
                )
            )
        }

        val cartridges = cartridgeArchiveEntries(entries, hint).filter {
            (primaryEntry == null || primaryEntry == it.name) &&
                (targetConsoleId == null || consoleForFile(it.extension, consoleHint(it.name) ?: hint)?.id == targetConsoleId)
        }
        if (cartridges.isNotEmpty()) {
            val outcomes = ArrayList<Outcome>(cartridges.size)
            try {
                for (cartridge in cartridges) {
                    batch.budget.checkActive()
                    val console = consoleForFile(cartridge.extension, consoleHint(cartridge.name) ?: hint)
                    if (console == null) {
                        outcomes += Outcome.Failed
                        continue
                    }
                    val entryName = cartridge.name.substringAfterLast('/')
                    if (!claim(console.id, entryName, batch.seen)) {
                        outcomes += Outcome.Skipped
                        continue
                    }
                    if (!hasSpaceFor(cartridge.size)) {
                        batch.budget.fail(ImportIssue.LowStorage)
                        outcomes += Outcome.Failed
                        break
                    }
                    val destination = uniqueFile(consoleDirectory(console.id), sanitizeFileName(entryName))
                    var complete = false
                    try {
                        val unpacked = try {
                            RomArchives.extractEntry(
                                archive, cartridge.name, destination, MAX_MEMBER_BYTES, batch.budget
                            ) && destination.length() > 0L
                        } catch (_: ArchiveLimitException) {
                            batch.budget.fail(ImportIssue.TooLarge)
                            false
                        }
                        if (!unpacked) {
                            outcomes += Outcome.Failed
                            continue
                        }
                        outcomes += Outcome.Imported(
                            storeCartridge(cleanTitle(entryName.substringBeforeLast('.')), console, destination)
                        )
                        complete = true
                    } finally {
                        if (!complete) destination.delete()
                    }
                }
            } catch (error: CancellationException) {
                outcomes.filterIsInstance<Outcome.Imported>().forEach { batch.pending += it.game }
                throw error
            }
            return outcomes
        }

        val disc = if (primaryEntry == null) {
            chooseDiscEntry(entries, hint, targetConsoleId)
        } else {
            entries.firstOrNull { it.name == primaryEntry && consoleForDiscEntry(it, hint)?.id == targetConsoleId }
        }
        if (disc != null) {
            val console = consoleForDiscEntry(disc, consoleHint(disc.name) ?: hint)
                ?: return listOf(Outcome.Failed)
            if (targetConsoleId != null && disc.extension in setOf("cue", "m3u")) {
                val byName = entries.associateBy { it.name.lowercase(Locale.ROOT) }
                val references = resolveDiscSet(disc, entries, byName, archive) ?: return listOf(Outcome.Failed)
                if (disc.extension == "m3u" && references.filter { it.extension == "cue" }.any {
                        resolveDiscSet(it, entries, byName, archive) == null
                    }) return listOf(Outcome.Failed)
            }
            val mainName = disc.name.substringAfterLast('/')
            if (!claim(console.id, mainName, batch.seen)) {
                return listOf(Outcome.Skipped)
            }
            val folder = uniqueDirectory(
                consoleDirectory(console.id),
                sanitizeFileName(displayName.substringBeforeLast('.'))
            )
            val extracted = try {
                RomArchives.extractAll(archive, folder, MAX_MEMBER_BYTES, batch.budget) &&
                    insideFolder(File(folder, disc.name), folder)
            } catch (error: CancellationException) {
                folder.deleteRecursively()
                throw error
            } catch (_: ArchiveLimitException) {
                batch.budget.fail(ImportIssue.TooLarge)
                false
            }
            if (!extracted) {
                runCatching { folder.deleteRecursively() }
                return listOf(Outcome.Failed)
            }
            return listOf(
                Outcome.Imported(
                    buildGame(
                        title = cleanTitle(mainName.substringBeforeLast('.')),
                        console = console,
                        file = File(folder, disc.name).canonicalFile,
                        pendingEntry = null,
                        fileName = mainName
                    )
                )
            )
        }

        return listOf(Outcome.Failed)
    }

    suspend fun prepareRom(game: LibraryGame): File? = withOperationLock {
        // An activity may be holding a pre-compaction snapshot.
        val current = libraryRepository.library.value.firstOrNull { it.id == game.id } ?: game
        if (current.isCloudRom) return@withOperationLock null
        playbackCache.lock.withLock {
            val source = File(current.filePath)
            val pending = current.pendingEntry
            val folder = playbackCache.directory(current.id)
            if (pending == null) {
                if (!source.isFile || !source.canRead() || source.length() == 0L) return@withLock null
                return@withLock prepareNeoPlayback(current, source, folder)
            }
            playbackCache.hit(folder)?.let { return@withLock it }
            folder.deleteRecursively()
            if (!folder.mkdirs()) return@withLock null
            var ready = false
            try {
                val file = when {
                    current.filePath.startsWith("content://") -> prepareIndexedRom(current, folder)
                    source.isFile -> unpackForPlayback(current, source, folder, pending)
                    else -> current.unpackedPath?.let(::File)?.takeIf { it.isFile && it.length() > 0 }
                } ?: return@withLock null
                currentCoroutineContext().ensureActive()
                val main = prepareNeoPlayback(current, file, folder)
                if (insideFolder(main, folder)) {
                    val path = main.canonicalFile.relativeTo(folder.canonicalFile).path
                    playbackCache.reserve(folder, path.toByteArray().size.toLong())
                    File(folder, ".ready").writeText(path)
                    ready = true
                }
                main
            } finally {
                if (!ready) folder.deleteRecursively()
            }
        }
    }

    internal fun prepareNeoPlayback(game: LibraryGame, file: File, folder: File): File {
        if (game.consoleId != "neogeo" || !file.extension.equals("neo", true)) return file
        if (game.pendingEntry?.substringAfterLast("!/") != NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER &&
            !(game.isCloudRom && game.fileName.endsWith(".zip", true))
        ) {
            NeoGeoZipConverter.repairNeoCromsIfNeeded(file)
        }
        return NeoGeoZipConverter.forPlayback(file, folder) { playbackCache.reserve(folder, it) }
    }

    private suspend fun cancellationMeter(): WriteMeter {
        val job = currentCoroutineContext()
        return object : WriteMeter {
            override fun checkActive() = job.ensureActive()
            override fun add(bytes: Long) = checkActive()
        }
    }

    private suspend fun playbackMeter(limit: Long): WriteMeter {
        val active = cancellationMeter()
        var left = limit
        return object : WriteMeter {
            override fun checkActive() = active.checkActive()
            override fun add(bytes: Long) {
                checkActive()
                left -= bytes
                if (left < 0) throw ArchiveLimitException()
            }
        }
    }

    /** Used by local, nested and downloaded archives, with the cache lock held. */
    internal suspend fun unpackForPlayback(
        game: LibraryGame, source: File, folder: File, pending: String? = null,
        cacheEntry: File = folder
    ): File? {
        val job = currentCoroutineContext()
        val entries = RomArchives.entries(source, MAX_ARCHIVE_ENTRIES)
        if (entries.isEmpty() || entries.size > MAX_ARCHIVE_ENTRIES ||
            entries.any { it.size > MAX_MEMBER_BYTES }) return null
        if (game.consoleId == "neogeo" && (pending == NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER ||
                (pending == null && NeoGeoZipConverter.looksLikeNeoGeoZip(entries.map { it.name })))) {
            val target = File(folder, sanitizeFileName(game.fileName.substringBeforeLast('.')) + ".neo")
            return target.takeIf {
                NeoGeoZipConverter.convertZipToNeo(source, target, game.title,
                    reserve = { playbackCache.reserve(cacheEntry, it) }, checkActive = { job.ensureActive() })
            }
        }
        val main = if (pending != null) entries.firstOrNull { it.name == pending }
        else chooseDiscEntry(entries, game.consoleId, game.consoleId)
            ?: cartridgeArchiveEntries(entries, game.consoleId).firstOrNull {
                consoleForFile(it.extension, game.consoleId)?.id == game.consoleId
            }
        if (main == null || main.size == 0L) return null
        val companions = main.extension in setOf("cue", "gdi", "m3u", "uae", "scummvm")
        if (companions && game.isCloudRom && main.extension in setOf("cue", "gdi", "m3u")) {
            val byName = entries.associateBy { it.name.lowercase(Locale.ROOT) }
            val set = resolveDiscSet(main, entries, byName, source) ?: return null
            if (set.any { it.extension == "cue" && resolveDiscSet(it, entries, byName, source) == null }) return null
        }
        val required = if (companions) entries.sumOf { it.size } else main.size
        if (required > MAX_SESSION_BYTES) return null
        playbackCache.reserve(cacheEntry, required)
        val target = File(folder, main.name).canonicalFile
        if (!target.path.startsWith(folder.canonicalPath + File.separator)) return null
        val meter = playbackMeter(required)
        val ok = if (companions) RomArchives.extractAll(source, folder, MAX_MEMBER_BYTES, meter)
            else RomArchives.extractEntry(source, main.name, target, main.size, meter)
        job.ensureActive()
        return target.takeIf { ok && it.isFile && it.length() == main.size }
    }

    private suspend fun prepareIndexedRom(game: LibraryGame, folder: File): File? {
        val pending = game.pendingEntry ?: return null
        val sourceUri = Uri.parse(game.filePath).buildUpon().fragment(null).build()
        val source = openDirectArchive(sourceUri) ?: return null
        try {
            if ("!/" in pending) return prepareIndexedNested(source, game, pending, folder)
            val valid = RomArchives.entriesDirect(source::openChannel, MAX_ARCHIVE_ENTRIES)
                .map { it.copy(name = normalizeArchivePath(it.name)) }
                .filter { it.size > 0 && it.size <= MAX_MEMBER_BYTES && !skippedArchivePath(it.name) }
            if (valid.size > MAX_ARCHIVE_ENTRIES) return null
            val main = valid.firstOrNull { it.name == pending } ?: return null
            val members = if (main.extension in setOf("cue", "gdi")) {
                resolveDiscSet(main, valid, valid.associateBy { it.name.lowercase(Locale.ROOT) }, source.file) { name ->
                    RomArchives.readEntryTextDirect(source::openChannel, name)
                } ?: return null
            } else listOf(main)
            val required = members.sumOf { it.size }
            playbackCache.reserve(folder, required)
            val prefix = main.name.substringBeforeLast('/', "").let { if (it.isBlank()) "" else "$it/" }
            val canonical = folder.canonicalFile
            val targets = members.map { entry ->
                val relative = entry.name.removePrefix(prefix).trimStart('/')
                val target = File(canonical, relative).canonicalFile
                if (!target.path.startsWith(canonical.path + File.separator)) return null
                entry.name to target
            }
            val done = RomArchives.extractEntriesDirect(source::openChannel, targets,
                MAX_MEMBER_BYTES, playbackMeter(required)) ?: return null
            if (targets.any { (name, target) -> name !in done || !target.isFile || target.length() == 0L }) return null
            return targets.first { it.first == main.name }.second
        } catch (_: ArchiveLimitException) {
            return null
        } finally {
            source.close()
        }
    }

    private suspend fun prepareIndexedNested(
        source: ArchiveSource, game: LibraryGame, pending: String, folder: File
    ): File? {
        val outerName = pending.substringBefore("!/")
        val innerName = pending.substringAfter("!/")
        if (outerName.isBlank() || innerName.isBlank() || "!/" in innerName) return null
        val outer = RomArchives.entriesDirect(source::openChannel, MAX_ARCHIVE_ENTRIES)
            .firstOrNull { normalizeArchivePath(it.name) == outerName && it.extension in archiveExtensions &&
                it.size in 1..MAX_MEMBER_BYTES } ?: return null
        playbackCache.reserve(folder, outer.size)
        val nested = File.createTempFile("nested-", ".${outer.extension}", folder)
        try {
            val done = RomArchives.extractEntriesDirect(source::openChannel, listOf(outer.name to nested),
                outer.size, playbackMeter(outer.size))
            if (done?.contains(outer.name) != true || nested.length() != outer.size) return null
            if (innerName != NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER) {
                val hint = consoleHint(innerName) ?: consoleHint(outerName)
                if (skippedArchivePath(normalizeArchivePath(innerName)) ||
                    consoleForFile(innerName.substringAfterLast('.').lowercase(Locale.ROOT), hint)?.id != game.consoleId
                ) return null
            }
            return unpackForPlayback(game, nested, folder, innerName)
        } finally {
            nested.delete()
        }
    }

    private fun chooseDiscEntry(
        entries: List<ArchiveEntry>,
        hint: String?,
        targetConsoleId: String? = null
    ): ArchiveEntry? {
        val preferred = when (hint) {
            "psp" -> listOf("iso", "cso", "pbp", "chd")
            else -> listOf("cue", "chd", "pbp", "iso", "cso")
        }
        return (preferred + listOf("bin", "img")).firstNotNullOfOrNull { extension ->
            entries.firstOrNull {
                if (it.extension != extension) return@firstOrNull false
                val console = consoleForDiscEntry(it, consoleHint(it.name) ?: hint)
                console != null && (targetConsoleId == null || console.id == targetConsoleId)
            }
        }
    }

    private fun consoleForDiscEntry(entry: ArchiveEntry, hint: String?): ConsoleInfo? =
        ConsoleCatalog.consoleForExtension(entry.extension, hint)
            ?.takeIf { it.id in ConsoleCatalog.discConsoleIds }

    private suspend fun stageFile(
        openStream: () -> java.io.InputStream?,
        displayName: String,
        budget: ImportBudget? = null,
        maxBytes: Long = MAX_MEMBER_BYTES
    ): File? {
        val stagingRoot = File(romsRoot(), ".import").apply { mkdirs() }
        val extension = displayName.substringAfterLast('.', "").takeIf { it.length <= 4 } ?: "bin"
        val staged = File(stagingRoot, "import-${UUID.randomUUID()}.$extension")
        val active = cancellationMeter()
        var complete = false
        try {
            openStream()?.use { input ->
                FileOutputStream(staged).use { output ->
                    RomArchives.copyBounded(input, output, maxBytes, active)
                }
            } ?: return null
            complete = staged.length() > 0L
            return staged.takeIf { complete }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (error is ArchiveLimitException) budget?.fail(ImportIssue.TooLarge)
            return null
        } finally {
            if (!complete) staged.delete()
        }
    }

    private fun insideFolder(file: File, folder: File): Boolean = runCatching {
        val root = folder.canonicalPath
        val target = file.canonicalFile
        target.path.startsWith(root + File.separator) && target.isFile
    }.getOrDefault(false)

    private fun claim(consoleId: String, fileName: String, seen: GameIdentityIndex): Boolean =
        ImportTitle.claim(consoleId, fileName, seen)

    private fun buildGame(
        title: String,
        console: ConsoleInfo,
        file: File,
        pendingEntry: String?,
        fileName: String?,
        pathOverride: String? = null,
        openZip: org.apache.commons.compress.archivers.zip.ZipFile? = null
    ): LibraryGame {
        val localFile = if (pathOverride == null) file else null
        val effectiveFileName = fileName ?: file.name
        val headerTitle by lazy(LazyThreadSafetyMode.NONE) {
            if (openZip != null && pendingEntry != null) {
                RomHeaderReader.readZipTitle(openZip, pendingEntry, console.id)
            } else {
                RomHeaderReader.readTitle(context, pathOverride ?: file.absolutePath, effectiveFileName, console.id, pendingEntry)
            }
        }
        val headerFallback = if (title == "Unknown game" || title.all { it.isDigit() }) {
            headerTitle
        } else null
        val seedTitle = (headerFallback ?: title).let { candidate ->
            if (localFile != null &&
                effectiveFileName.endsWith(".pbp", ignoreCase = true) &&
                RomHeaderReader.isMultiDiscPbp(localFile)
            ) {
                RomHeaderReader.stripMisleadingDiscSuffix(candidate)
            } else {
                candidate
            }
        }
        val catalog = gameRepository.matchByTitle(seedTitle)
            ?.takeIf {
                it.consoleId == console.id &&
                    ImportTitle.gameIdentity(console.id, it.title) ==
                    ImportTitle.gameIdentity(console.id, seedTitle)
            }
        val canonicalTitle = if (catalog == null) {
            coverRepository?.canonicalTitleFor(
                consoleId = console.id,
                fileName = pendingEntry?.substringAfterLast("!/")?.takeUnless { it == NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER }?.substringAfterLast('/') ?: effectiveFileName,
                rawTitle = seedTitle,
                readHeader = { headerTitle }
            )
        } else null
        return libraryRepository.createLibraryGame(
            title = catalog?.title ?: canonicalTitle ?: seedTitle,
            consoleId = console.id,
            filePath = pathOverride ?: file.absolutePath,
            fileName = effectiveFileName,
            catalogId = catalog?.id,
            coverUrl = catalog?.cover,
            pendingEntry = pendingEntry
        )
    }

    private fun detectIsoConsole(openStream: () -> java.io.InputStream?): ConsoleInfo? =
        runCatching {
            openStream()?.use { stream ->
                val input = java.io.DataInputStream(stream)
                if (input.skipBytes(16 * 2048) != 16 * 2048) return@use null
                val header = ByteArray(40)
                input.readFully(header)
                ConsoleCatalog.consoleForIsoHeader(header)
            }
        }.getOrNull()

    private fun consoleForFile(extension: String, hint: String?): ConsoleInfo? =
        ConsoleCatalog.consoleForExtension(extension, hint)

    private fun consoleHint(path: String?): String? = ConsoleCatalog.consoleHint(path)

    private fun romsRoot(): File =
        context.getExternalFilesDir("roms") ?: File(context.filesDir, "roms").apply { mkdirs() }

    private fun consoleDirectory(consoleId: String): File =
        File(romsRoot(), consoleId).apply { mkdirs() }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            return uri.lastPathSegment?.substringAfterLast('/')
        }
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) cursor.getString(index) else null
                    } else null
                }
        }.getOrNull()?.let { return it }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun takePermission(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    }

    private fun extensionFromMime(mime: String?): String = when (mime) {
        "application/zip" -> "zip"
        "application/x-7z-compressed" -> "7z"
        "application/x-nes-rom" -> "nes"
        "application/x-snes-rom" -> "sfc"
        "application/x-n64-rom" -> "n64"
        "application/x-gameboy-rom" -> "gb"
        "application/x-gameboy-color-rom" -> "gbc"
        "application/x-gba-rom" -> "gba"
        "application/x-genesis-rom" -> "md"
        "application/x-psx-rom" -> "chd"
        "application/x-pc-engine-rom" -> "pce"
        "application/x-wonderswan-rom" -> "ws"
        else -> ""
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120).ifBlank { "game" }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isBlank()) "$base ($index)" else "$base ($index).$ext")
            index++
        }
        return candidate
    }

    private fun uniqueDirectory(dir: File, name: String): File {
        var candidate = File(dir, name)
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "$name (${index++})")
        }
        candidate.mkdirs()
        return candidate
    }

    private fun cleanTitle(value: String): String = ImportTitle.clean(value)

    private val ArchiveEntry.extension: String
        get() = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
}

internal object ImportTitle {
    // "01 - Game" / "01.Game" are track numbers; "10-Yard Fight" and "1200-in-1" are names.
    private val trackPrefix = Regex("^\\d+\\s*(?:\\s-|-\\s|\\.)\\s*")
    private val legacyTrackPrefix = Regex("^\\d+\\s*[-.]\\s*")

    private val identityPunctuation = Regex("[^\\p{L}\\p{N}]+")
    private val mediaPart = Regex(
        "\\b(disc|disk|cd|side|part|track|tape|episode|chapter|volume)\\s*[-. ]*([0-9]+|[ivx]+|[a-z])\\b(?:\\s*(?:of|/)\\s*\\d+)?",
        RegexOption.IGNORE_CASE
    )

    fun clean(value: String): String = tidy(value, trackPrefix)

    /**
     * Canonical console-scoped title key: collapses spacing/punctuation ("All-Pro Basketball" ==
     * "AllProBasketball") and normalizes standalone Roman numerals ("Adventure Island II" ==
     * "Adventure Island 2") while keeping disc/side/part numbers intact.
     */
    fun gameIdentity(consoleId: String, stem: String, mediaStem: String = stem): String {
        val title = clean(stem)
        val baseText = (if (title == "Unknown game") stem else title)
            .replace(mediaPart, " ")
        val normalized = CoverRepository.normalizeRomanTokens(baseText)
            .replace(identityPunctuation, "")
            .trim()
        val mediaSource = mediaStem.replace('_', ' ')
            .takeIf { mediaPart.containsMatchIn(it) } ?: stem.replace('_', ' ')
        val parts = mediaPart.findAll(mediaSource).map { match ->
            val kind = when (val name = match.groupValues[1].lowercase(Locale.ROOT)) {
                "disk", "cd" -> "disc"
                else -> name
            }
            val number = match.groupValues[2].lowercase(Locale.ROOT)
            "$kind:${number.toIntOrNull()?.toString() ?: number}"
        }.distinct().sorted().joinToString(",")
        return "$consoleId|$normalized|$parts"
    }

    private fun stem(fileName: String): String =
        fileName.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.')

    fun fileIdentity(consoleId: String, fileName: String): String =
        gameIdentity(consoleId, stem(fileName))

    fun gameIdentities(game: LibraryGame): Set<String> {
        val rawFile = game.pendingEntry?.takeUnless {
            game.isCloudRom || it.substringAfterLast("!/") == NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER
        } ?: game.fileName
        val fileStem = stem(rawFile)
        val mediaStem = fileStem.ifBlank { game.title }
        return buildSet {
            if (fileStem.isNotBlank()) add(gameIdentity(game.consoleId, fileStem, mediaStem))
            if (game.title.isNotBlank() && game.title != "Unknown game") {
                add(gameIdentity(game.consoleId, game.title, mediaStem))
            }
        }
    }

    /** Claims still remain reserved after a failed copy, just as filename claims did. */
    fun claim(consoleId: String, fileName: String, seen: GameIdentityIndex): Boolean {
        val key = fileIdentity(consoleId, fileName)
        if (seen.matches(key)) return false
        seen.add(key)
        return true
    }

    /** Only filters incoming inserts; existing entries (including old duplicates) are untouched. */
    fun newGames(existing: List<LibraryGame>, incoming: List<LibraryGame>): List<LibraryGame> {
        val seen = GameIdentityIndex(existing)
        return incoming.filter { game ->
            val keys = gameIdentities(game)
            if (keys.any(seen::matches)) {
                false
            } else {
                seen.addAll(keys)
                true
            }
        }
    }

    /** What imports before 1.11.0 stored, so damaged titles can be recognised and repaired. */
    fun legacy(value: String): String = tidy(value, legacyTrackPrefix)

    private val spaces = Regex("\\s+")
    private val importTags = Regex("\\s*[\\(\\[].*?[\\)\\]]")
    private fun tidy(value: String, prefix: Regex): String =
        value.replace('_', ' ')
            .replace(prefix, " ")
            .replace(importTags, " ")
            .replace(spaces, " ")
            .trim()
            .ifBlank { "Unknown game" }
}

private val SHEET_CUE_FILE = Regex("(?im)^[\\t ]*FILE[\\t ]+(?:\"([^\"\\r\\n]+)\"|(\\S+))")
private val SHEET_GDI_TRACK = Regex("(?m)^[\\t ]*\\d+[\\t ]+\\d+[\\t ]+\\d+[\\t ]+\\d+[\\t ]+([^\\r\\n]+?)[\\t ]+\\d+[\\t ]*$")

/** Bytes on disk for a game; cue/gdi/m3u sheets add up the tracks or discs they reference. */
fun romSizeOnDisk(path: String, depth: Int = 0): Long {
    val file = java.io.File(path)
    if (!file.isFile) return -1L
    val ext = file.extension.lowercase(Locale.ROOT)
    if (ext !in setOf("cue", "gdi", "m3u") || depth > 1) return file.length()
    val text = runCatching { file.readText() }.getOrNull() ?: return file.length()
    val refs = when (ext) {
        "cue" -> SHEET_CUE_FILE.findAll(text).map { it.groupValues[1].ifBlank { it.groupValues[2] } }
        "gdi" -> SHEET_GDI_TRACK.findAll(text).map { it.groupValues[1].trim('"') }
        else -> text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    }.distinct().toList()
    val dir = file.parentFile ?: return file.length()
    val prefix = dir.canonicalPath + java.io.File.separator
    val total = refs.sumOf { ref ->
        val target = java.io.File(dir, ref.replace('\\', '/'))
        if (target.isFile && target.canonicalPath.startsWith(prefix)) {
            romSizeOnDisk(target.path, depth + 1).coerceAtLeast(0L)
        } else {
            0L
        }
    }
    return file.length() + total
}
