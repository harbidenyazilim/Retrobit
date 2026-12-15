package com.retrobit.app.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.RequiresApi
import com.retrobit.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.CRC32
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

sealed class SramReadResult {
    data object Missing : SramReadResult()
    data class Loaded(val bytes: ByteArray) : SramReadResult()
    data class ReadError(val cause: Throwable) : SramReadResult()
}

data class SaveBackup(
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val file: File? = null,
    val uri: Uri? = null
)

data class BackupResult(val backup: SaveBackup, val fileCount: Int)

/** Why a save backup or restore stopped; shown to the user instead of a generic failure. */
enum class SaveOpFailure { NoSaves, StorageFull, AccessDenied, CorruptBackup, Failed }

data class BackupOutcome(val result: BackupResult?, val failure: SaveOpFailure? = null)
data class RestoreSaveOutcome(val count: Int, val failure: SaveOpFailure? = null)

class SaveBackupManager(private val context: Context, private val savesDir: File) {

    /**
     * The store build cannot write to public Downloads with a plain File, so it creates the
     * same visible folder through MediaStore instead.
     */
    private val useMediaStore: Boolean =
        !BuildConfig.ALL_FILES_ACCESS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    private val relativePath: String =
        "${Environment.DIRECTORY_DOWNLOADS}/$BACKUP_FOLDER_NAME/"

    private val legacyRelativePath: String =
        "${Environment.DIRECTORY_DOWNLOADS}/$LEGACY_BACKUP_FOLDER_NAME/"

    val defaultBackupFolder: File
        get() {
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val dir = File(downloads, BACKUP_FOLDER_NAME)
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

    private val legacyBackupFolder: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            LEGACY_BACKUP_FOLDER_NAME
        )

    suspend fun listBackups(): List<SaveBackup> = withContext(Dispatchers.IO) {
        runCatching {
            if (useMediaStore) mediaStoreBackups() else fileBackups()
        }.getOrDefault(emptyList())
    }

    suspend fun createBackup(): BackupResult? = createBackupOutcome().result

    suspend fun createBackupOutcome(): BackupOutcome = withContext(Dispatchers.IO) {
        try {
            if (!savesDir.exists()) return@withContext BackupOutcome(null, SaveOpFailure.NoSaves)
            val files = savesDir.walkTopDown()
                .filter { it.isFile && !it.name.startsWith(".write-") }.toList()
            if (files.isEmpty()) return@withContext BackupOutcome(null, SaveOpFailure.NoSaves)
            if (!hasBackupSpace(files.sumOf { it.length() })) {
                return@withContext BackupOutcome(null, SaveOpFailure.StorageFull)
            }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val name = "retrobit_saves_backup_${timestamp}_${UUID.randomUUID()}.zip"
            val result = if (useMediaStore) createInDownloads(name, files) else createInFolder(name, files)
            if (result == null) BackupOutcome(null, SaveOpFailure.Failed) else BackupOutcome(result)
        } catch (failure: Throwable) {
            BackupOutcome(null, classify(failure))
        }
    }

    suspend fun restoreBackup(backup: SaveBackup): Int = restoreBackupOutcome(backup).count

    suspend fun restoreBackupOutcome(backup: SaveBackup): RestoreSaveOutcome =
        withContext(Dispatchers.IO) {
            try {
                val input = openInput(backup)
                    ?: return@withContext RestoreSaveOutcome(0, SaveOpFailure.CorruptBackup)
                when (val outcome = SaveRestoreTransaction.restoreOutcome(savesDir, input)) {
                    is RestoreOutcome.Restored -> RestoreSaveOutcome(outcome.count)
                    RestoreOutcome.Empty -> RestoreSaveOutcome(0, SaveOpFailure.NoSaves)
                    RestoreOutcome.Corrupt -> RestoreSaveOutcome(0, SaveOpFailure.CorruptBackup)
                    RestoreOutcome.StorageFull -> RestoreSaveOutcome(0, SaveOpFailure.StorageFull)
                    RestoreOutcome.AccessDenied -> RestoreSaveOutcome(0, SaveOpFailure.AccessDenied)
                    RestoreOutcome.Failed -> RestoreSaveOutcome(0, SaveOpFailure.Failed)
                }
            } catch (failure: Throwable) {
                RestoreSaveOutcome(0, classify(failure))
            }
        }

    private fun hasBackupSpace(required: Long): Boolean {
        val dir = runCatching {
            if (useMediaStore) {
                Environment.getExternalStorageDirectory()
            } else {
                generateSequence(defaultBackupFolder) { it.parentFile }.firstOrNull { it.exists() }
            }
        }.getOrNull() ?: return true
        val available = runCatching { StatFs(dir.path).availableBytes }.getOrNull() ?: return true
        return available >= required + 16L * 1024 * 1024
    }

    fun backupFromUri(uri: Uri): SaveBackup {
        var displayName: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "backup.zip"
        return SaveBackup(
            name = displayName?.takeIf { it.isNotBlank() } ?: fallbackName,
            sizeBytes = size,
            modifiedAt = System.currentTimeMillis(),
            uri = uri
        )
    }

    private fun classify(failure: Throwable): SaveOpFailure {
        val chain = generateSequence(failure) { it.cause }.toList()
        return when {
            chain.any { it is SecurityException } -> SaveOpFailure.AccessDenied
            chain.any {
                val message = it.message?.lowercase(Locale.ROOT) ?: return@any false
                "enospc" in message || "no space left" in message
            } -> SaveOpFailure.StorageFull
            else -> SaveOpFailure.Failed
        }
    }

    /** Startup hook: finishes or rolls back a restore killed mid-commit. */
    suspend fun recoverInterruptedRestore(): Int = withContext(Dispatchers.IO) {
        runCatching { SaveRestoreTransaction.recoverInterruptedRestore(savesDir) }.getOrDefault(0)
    }

    private fun createInFolder(name: String, files: List<File>): BackupResult? {
        val folder = defaultBackupFolder
        if (!folder.isDirectory && !folder.mkdirs()) return null
        val target = File(folder, name)
        return try {
            val count = writeZip(FileOutputStream(target), files)
            BackupResult(
                SaveBackup(
                    name = name,
                    sizeBytes = target.length(),
                    modifiedAt = target.lastModified(),
                    file = target
                ),
                count
            )
        } catch (t: Throwable) {
            target.delete()
            throw t
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun createInDownloads(name: String, files: List<File>): BackupResult? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            val stream = resolver.openOutputStream(uri)
                ?: throw IOException("Cannot open pending backup output")
            val count = writeZip(stream, files)
            val published = resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                null,
                null
            )
            // A provider that ignores the publish leaves the ZIP pending and invisible in
            // Downloads; treat that as a failure instead of reporting a backup that is hidden.
            if (published <= 0) throw IOException("Backup stayed pending")
            val meta = readMeta(uri)
            return BackupResult(
                SaveBackup(
                    name = meta?.first ?: name,
                    sizeBytes = meta?.second ?: 0L,
                    modifiedAt = meta?.third ?: System.currentTimeMillis(),
                    uri = uri
                ),
                count
            )
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    private fun writeZip(output: OutputStream, files: List<File>): Int {
        var fileCount = 0
        ZipOutputStream(BufferedOutputStream(output)).use { zos ->
            for (file in files) {
                val relPath = file.relativeTo(savesDir).path.replace('\\', '/')
                zos.putNextEntry(ZipEntry(relPath))
                file.inputStream().use { input -> input.copyTo(zos) }
                zos.closeEntry()
                fileCount++
            }
        }
        return fileCount
    }

    private fun fileBackups(): List<SaveBackup> {
        val folders = listOf(defaultBackupFolder, legacyBackupFolder).distinctBy { it.absolutePath }
        val seen = HashSet<String>()
        return folders
            .filter { it.exists() && it.isDirectory }
            .flatMap { folder ->
                folder.listFiles { file -> file.isFile && file.name.endsWith(".zip", ignoreCase = true) }
                    ?.toList().orEmpty()
            }
            .sortedByDescending { it.lastModified() }
            .filter { seen.add("${it.name}|${it.length()}") }
            .map { SaveBackup(it.name, it.length(), it.lastModified(), file = it) }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun mediaStoreBackups(): List<SaveBackup> {
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_MODIFIED
        )
        val selection =
            "(${MediaStore.Downloads.RELATIVE_PATH}=? OR ${MediaStore.Downloads.RELATIVE_PATH}=?) AND ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
        val args = arrayOf(relativePath, legacyRelativePath, "%.zip")
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val result = mutableListOf<SaveBackup>()
        val seen = HashSet<String>()
        context.contentResolver.query(
            collection,
            projection,
            selection,
            args,
            "${MediaStore.Downloads.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
            val dateIndex = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex) ?: continue
                val size = cursor.getLong(sizeIndex)
                if (!seen.add("$name|$size")) continue
                result += SaveBackup(
                    name = name,
                    sizeBytes = size,
                    modifiedAt = cursor.getLong(dateIndex) * 1000L,
                    uri = ContentUris.withAppendedId(collection, cursor.getLong(idIndex))
                )
            }
        }
        return result
    }

    companion object {
        const val SAVE_EXPORT_MIME = "application/x-retrobit-save"
        private const val MAX_SAVE_BYTES = 16 * 1024 * 1024

        fun readSramSafely(file: File): SramReadResult {
            return try {
                if (!file.exists()) return SramReadResult.Missing
                var attemptsLeft = 3
                while (true) {
                    try {
                        return SramReadResult.Loaded(file.readBytes())
                    } catch (failure: IOException) {
                        if (--attemptsLeft == 0) throw failure
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                SramReadResult.Missing
            } catch (failure: IOException) {
                SramReadResult.ReadError(failure)
            } catch (failure: SecurityException) {
                SramReadResult.ReadError(failure)
            }
        }

        private fun backupExisting(savesDir: File, sramFile: File) {
            synchronized(AtomicFiles) {
                if (!sramFile.isFile || sramFile.length() == 0L) return
                val previous = File(savesDir.absoluteFile.parentFile, "saves-previous/${sramFile.name}")
                AtomicFiles.write(previous) { output -> sramFile.inputStream().use { it.copyTo(output) } }
            }
        }

        fun backupSramBeforeOverwrite(savesDir: File, sramFile: File) {
            try {
                backupExisting(savesDir, sramFile)
            } catch (failure: Exception) {
                Log.w("SaveBackupManager", "Could not back up the previous SRAM", failure)
            }
        }

        private fun validGameId(id: String) =
            id.isNotBlank() && !id.startsWith('.') && id.none { it == '/' || it == '\\' || it == ':' || it.isISOControl() }

        private fun InputStream.copyBounded(output: OutputStream, limit: Int): Long {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val count = read(buffer)
                if (count < 0) break
                total += count
                if (total > limit) throw IOException("Save exceeds size limit")
                output.write(buffer, 0, count)
            }
            if (total == 0L) throw IOException("Empty save")
            return total
        }

        suspend fun exportGameSave(context: Context, savesDir: File, gameId: String, targetUri: Uri): Boolean =
            withContext(Dispatchers.IO) {
                try {
                    if (!validGameId(gameId)) return@withContext false
                    synchronized(AtomicFiles) {
                        val sram = File(savesDir, "$gameId.srm")
                        val rtc = File(savesDir, "$gameId.rtc").takeIf { it.exists() }
                        val files = listOfNotNull(sram, rtc)
                        if (!files.all { it.isFile && it.length() in 1L..MAX_SAVE_BYTES.toLong() }) return@synchronized false
                        val stream = context.contentResolver.openOutputStream(targetUri, "wt") ?: return@synchronized false
                        stream.use { output ->
                            if (rtc == null) sram.inputStream().use { it.copyBounded(output, MAX_SAVE_BYTES) }
                            else ZipOutputStream(output).use { zip ->
                                for (file in files) {
                                    zip.putNextEntry(ZipEntry("save.${file.extension}"))
                                    file.inputStream().use { it.copyBounded(zip, MAX_SAVE_BYTES) }
                                    zip.closeEntry()
                                }
                            }
                        }
                        true
                    }
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                } catch (_: IllegalArgumentException) {
                    false
                }
            }

        suspend fun importGameSave(context: Context, savesDir: File, gameId: String, sourceUri: Uri): Boolean =
            withContext(Dispatchers.IO) {
                if (!validGameId(gameId)) return@withContext false
                try {
                    context.contentResolver.openInputStream(sourceUri)?.use { importSave(savesDir, gameId, it) } ?: false
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                } catch (_: IllegalArgumentException) {
                    false
                } catch (_: IllegalStateException) {
                    false
                }
            }

        internal fun importSave(savesDir: File, gameId: String, source: InputStream): Boolean {
            require(validGameId(gameId))
            val input = source.buffered()
            input.mark(4)
            val paired = input.read() == 0x50 && input.read() == 0x4b && input.read() == 3 && input.read() == 4
            input.reset()
            val sram = File(savesDir, "$gameId.srm")
            if (!paired) {
                val bytes = ByteArrayOutputStream()
                input.copyBounded(bytes, MAX_SAVE_BYTES)
                synchronized(AtomicFiles) {
                    backupExisting(savesDir, sram)
                    AtomicFiles.write(sram) { bytes.writeTo(it) }
                }
                return true
            }

            // Reuse the full restore journal so an interrupted two-file import cannot split the pair.
            val archive = File.createTempFile("single-save-", ".zip", savesDir.absoluteFile.parentFile)
            try {
                archive.outputStream().use { input.copyBounded(it, 2 * MAX_SAVE_BYTES + 65536) }
                return SaveRestoreTransaction.restoreOutcome(savesDir, archive.inputStream(), extractArchive = { file, staged ->
                    ZipFile(file).use { zip ->
                        val entries = zip.entries().asSequence().take(3).toList()
                        require(entries.size == 2 && entries.map { it.name }.toSet() == setOf("save.srm", "save.rtc"))
                        for (entry in entries) {
                            require(entry.size in 1L..MAX_SAVE_BYTES.toLong())
                            val output = File(staged, "$gameId.${entry.name.substringAfterLast('.')}")
                            AtomicFiles.write(output) { stream ->
                                val crc = CRC32()
                                zip.getInputStream(entry).use { raw ->
                                    val count = java.util.zip.CheckedInputStream(raw, crc).copyBounded(stream, MAX_SAVE_BYTES)
                                    require(count == entry.size && crc.value == entry.crc)
                                }
                            }
                        }
                        backupExisting(savesDir, sram)
                        entries.size
                    }
                }) is RestoreOutcome.Restored
            } finally {
                archive.delete()
            }
        }

        const val BACKUP_FOLDER_NAME = "Retrobit Backup"
        private const val LEGACY_BACKUP_FOLDER_NAME = "Retrobit_Backups"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun readMeta(uri: Uri): Triple<String, Long, Long>? {
        val projection = arrayOf(
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_MODIFIED
        )
        return context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            Triple(
                cursor.getString(0) ?: return@use null,
                cursor.getLong(1),
                cursor.getLong(2) * 1000L
            )
        }
    }

    private fun openInput(backup: SaveBackup): InputStream? {
        backup.uri?.let { uri ->
            return runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        }
        val file = backup.file ?: return null
        if (!file.isFile) return null
        return FileInputStream(file)
    }
}
