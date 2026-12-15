package com.retrobit.app.data

import android.util.Log
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.zip.ZipFile as CommonsZipFile
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

/** One unpackable member of a ROM archive, with the path stored inside the archive. */
data class ArchiveEntry(val name: String, val size: Long, val rawName: String = name)

/** Thrown mid-write when a member or the import session passes its byte cap. */
class ArchiveLimitException : java.io.IOException("Archive byte limit exceeded")

/** Charges bytes as they are written; throws [ArchiveLimitException] to stop the copy. */
fun interface WriteMeter {
    fun add(bytes: Long)
}

/**
 * Reads the two archive containers retro collections actually ship in. Scene packs label 7z
 * files as .zip, so the container is decided by its magic bytes instead of the extension.
 */
object RomArchives {

    enum class Kind { Zip, SevenZ }

    private val buffer = 128 * 1024

    /** SAF descriptors must be read directly: reopening /proc/self/fd can lose provider access. */
    private fun directKind(open: () -> java.nio.channels.SeekableByteChannel): Kind? = runCatching {
        open().use { channel ->
            val header = java.nio.ByteBuffer.allocate(6)
            channel.position(0)
            while (header.hasRemaining() && channel.read(header) > 0) { }
            val b = header.array()
            when {
                header.position() >= 6 && b[0] == 0x50.toByte() && b[1] == 0x4b.toByte() -> Kind.Zip
                header.position() >= 6 && b[0] == 0x37.toByte() && b[1] == 0x7a.toByte() -> Kind.SevenZ
                else -> null
            }
        }
    }.getOrNull()

    /** Opens a ZIP/ZIP64 container once over a seekable channel (e.g. SAF ParcelFileDescriptor). */
    fun openZipDirect(open: () -> java.nio.channels.SeekableByteChannel): CommonsZipFile? = runCatching {
        if (directKind(open) != Kind.Zip) return null
        val channel = open()
        try {
            CommonsZipFile.builder().setSeekableByteChannel(channel).get()
        } catch (t: Throwable) {
            runCatching { channel.close() }
            throw t
        }
    }.onFailure {
        Log.w("RomArchives", "openZipDirect failed (${it.javaClass.simpleName}: ${it.message})")
    }.getOrNull()

    /** Opens a local ZIP/ZIP64 file once via Commons Compress (handles >4 GiB archives cleanly). */
    fun openZipFile(file: File): CommonsZipFile? = runCatching {
        if (kindOf(file) != Kind.Zip) return null
        CommonsZipFile.builder().setFile(file).get()
    }.getOrNull()

    /** Extracts one named member from an already-open Commons Compress ZIP without reopening it. */
    fun extractFromOpenZip(
        zip: CommonsZipFile,
        entryName: String,
        target: File,
        memberLimit: Long = Long.MAX_VALUE,
        meter: WriteMeter? = null
    ): Boolean = try {
        val entry = zip.getEntry(entryName)
            ?: zip.entries.asSequence().firstOrNull { !it.isDirectory && it.name.replace('\\', '/') == entryName }
            ?: return false
        zip.getInputStream(entry).use { writeMember(it, target, memberLimit, meter) }
        true
    } catch (error: ArchiveLimitException) {
        throw error
    } catch (_: Exception) {
        false
    }

    /**
     * Reads inner entries of a nested ZIP inside an already-open outer ZIP without reopening the outer ZIP.
     * Streams central/local ZIP headers directly via [java.util.zip.ZipInputStream] using ~16 KiB RAM and
     * zero temp disk space regardless of nested archive size; falls back to temp-file inspection only when
     * the nested archive is non-ZIP (e.g. a 7z container with a .zip extension).
     */
    fun inspectNestedZipEntries(
        outerZip: CommonsZipFile,
        entryName: String,
        cacheDir: File,
        maxCount: Int,
        maxInMemoryBytes: Long = 8L * 1024 * 1024
    ): List<ArchiveEntry>? = runCatching {
        val outerEntry = outerZip.getEntry(entryName)
            ?: outerZip.entries.asSequence().firstOrNull { !it.isDirectory && it.name.replace('\\', '/') == entryName }
            ?: return null
        val limit = if (maxCount == Int.MAX_VALUE) maxCount else maxCount + 1
        // Fast zero-disk, constant-memory streaming pass for standard nested ZIPs.
        val streamed = runCatching {
            outerZip.getInputStream(outerEntry).use { raw ->
                val buffered = java.io.BufferedInputStream(raw, 16 * 1024)
                buffered.mark(4)
                val sig0 = buffered.read()
                val sig1 = buffered.read()
                buffered.reset()
                if (sig0 == 0x50 && sig1 == 0x4B) {
                    val found = ArrayList<ArchiveEntry>()
                    java.util.zip.ZipInputStream(buffered).use { zis ->
                        while (found.size < limit) {
                            val inner = zis.nextEntry ?: break
                            if (!inner.isDirectory) {
                                // Local ZIP headers may omit size (-1) when data descriptors are used;
                                // keep a positive sentinel (1L) so low-storage indexing never drops valid entries.
                                val entrySize = if (inner.size >= 0L) inner.size else 1L
                                found += ArchiveEntry(inner.name.replace('\\', '/'), entrySize, inner.name)
                            }
                        }
                    }
                    found.takeIf { it.isNotEmpty() }
                } else null
            }
        }.getOrNull()
        if (streamed != null) return streamed

        val declaredSize = outerEntry.size
        if (declaredSize in 1L..maxInMemoryBytes) {
            val bytes = outerZip.getInputStream(outerEntry).use { input ->
                val out = ByteArrayOutputStream(declaredSize.toInt().coerceAtLeast(1024))
                copyBounded(input, out, maxInMemoryBytes)
                out.toByteArray()
            }
            if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                SeekableInMemoryByteChannel(bytes).use { mem ->
                    CommonsZipFile.builder().setSeekableByteChannel(mem).get().use { inner ->
                        return inner.entries.asSequence().filterNot { it.isDirectory }.take(limit)
                            .map { ArchiveEntry(it.name.replace('\\', '/'), it.size.coerceAtLeast(0L), it.name) }
                            .toList()
                    }
                }
            }
        }
        val tmp = File.createTempFile("nested-peek-", ".tmp", cacheDir)
        try {
            outerZip.getInputStream(outerEntry).use { input ->
                writeMember(input, tmp, 4L * 1024 * 1024 * 1024, null)
            }
            entries(tmp, maxCount)
        } finally {
            runCatching { tmp.delete() }
        }
    }.getOrNull()

    fun entriesDirect(open: () -> java.nio.channels.SeekableByteChannel, maxCount: Int): List<ArchiveEntry> =
        runCatching {
            val limit = if (maxCount == Int.MAX_VALUE) maxCount else maxCount + 1
            when (directKind(open)) {
                Kind.Zip -> open().use { channel ->
                    org.apache.commons.compress.archivers.zip.ZipFile.builder().setSeekableByteChannel(channel).get().use { zip ->
                        zip.entries.asSequence().filterNot { it.isDirectory }.take(limit)
                            .map { ArchiveEntry(it.name.replace('\\', '/'), it.size.coerceAtLeast(0), it.name) }.toList()
                    }
                }
                Kind.SevenZ -> open().use { channel ->
                    SevenZFile.builder().setSeekableByteChannel(channel).get().use { archive ->
                        archive.entries.asSequence().filterNot { it.isDirectory }.take(limit)
                            .map { ArchiveEntry(it.name.replace('\\', '/'), it.size.coerceAtLeast(0), it.name) }.toList()
                    }
                }
                null -> emptyList()
            }
        }.getOrDefault(emptyList())

    fun readEntryTextDirect(open: () -> java.nio.channels.SeekableByteChannel, name: String): String? =
        runCatching {
            when (directKind(open)) {
                Kind.Zip -> open().use { channel ->
                    org.apache.commons.compress.archivers.zip.ZipFile.builder().setSeekableByteChannel(channel).get().use { zip ->
                        val entry = zip.entries.asSequence().firstOrNull { !it.isDirectory && it.name.replace('\\', '/') == name }
                            ?: return null
                        zip.getInputStream(entry).use { String(it.readAtMost(512 * 1024), Charsets.UTF_8) }
                    }
                }
                Kind.SevenZ -> open().use { channel ->
                    SevenZFile.builder().setSeekableByteChannel(channel).get().use { archive ->
                        var entry = archive.nextEntry
                        while (entry != null && entry.name.replace('\\', '/') != name) entry = archive.nextEntry
                        if (entry == null) return null
                        String(archive.readAtMost(512 * 1024), Charsets.UTF_8)
                    }
                }
                null -> null
            }
        }.getOrNull()

    fun extractEntriesDirect(open: () -> java.nio.channels.SeekableByteChannel, targets: List<Pair<String, File>>,
        memberLimit: Long, meter: WriteMeter?): Set<String>? {
        val wanted = targets.toMap()
        val done = mutableSetOf<String>()
        return try {
            when (directKind(open)) {
                Kind.Zip -> open().use { channel ->
                    org.apache.commons.compress.archivers.zip.ZipFile.builder().setSeekableByteChannel(channel).get().use { zip ->
                        zip.entries.asSequence().filterNot { it.isDirectory }.forEach { entry ->
                            val name = entry.name.replace('\\', '/')
                            val target = wanted[name] ?: return@forEach
                            zip.getInputStream(entry).use { writeMember(it, target, memberLimit, meter) }
                            done += name
                        }
                    }
                }
                Kind.SevenZ -> open().use { channel ->
                    SevenZFile.builder().setSeekableByteChannel(channel).get().use { archive ->
                        var entry = archive.nextEntry
                        while (entry != null) {
                            val name = entry.name.replace('\\', '/')
                            val target = wanted[name]
                            if (!entry.isDirectory && target != null) {
                                writeMember(archive, target, memberLimit, meter)
                                done += name
                            }
                            entry = archive.nextEntry
                        }
                    }
                }
                null -> return null
            }
            done
        } catch (error: ArchiveLimitException) {
            throw error
        } catch (error: SecurityException) {
            Log.w("RomArchives", "Direct extraction access denied", error)
            null
        } catch (error: Exception) {
            Log.w("RomArchives", "Direct extraction failed (${error.javaClass.simpleName})")
            null
        }
    }

    /** Reads exactly [length] bytes across partial stream reads; returns null on premature EOF. */
    internal fun readExactBytes(input: java.io.InputStream, length: Int): ByteArray? {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read <= 0) return null
            offset += read
        }
        return buf
    }

    fun kindOf(file: File): Kind? = runCatching {
        file.inputStream().use { input ->
            val head = readExactBytes(input, 6) ?: return null
            when {
                head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() -> Kind.Zip
                head[0] == 0x37.toByte() && head[1] == 0x7A.toByte() -> Kind.SevenZ
                else -> null
            }
        }
    }.getOrNull()

    /**
     * Lists members without ever holding more than [maxCount] + 1 of them, so a hostile archive
     * with millions of entries cannot exhaust memory before the import budget rejects it.
     */
    fun entries(file: File, maxCount: Int = Int.MAX_VALUE): List<ArchiveEntry> =
        when (kindOf(file)) {
            Kind.Zip -> runCatching {
                ZipFile(file).use { zip ->
                    zip.entries().asSequence()
                        .filterNot { it.isDirectory }
                        .take(if (maxCount == Int.MAX_VALUE) Int.MAX_VALUE else maxCount + 1)
                        .map {
                            ArchiveEntry(
                                it.name.replace('\\', '/'),
                                it.size.coerceAtLeast(0L),
                                it.name
                            )
                        }
                        .toList()
                }
            }.getOrDefault(emptyList())

            Kind.SevenZ -> runCatching {
                SevenZFile(file).use { archive ->
                    archive.entries.asSequence()
                        .filterNot { it.isDirectory }
                        .take(if (maxCount == Int.MAX_VALUE) Int.MAX_VALUE else maxCount + 1)
                        .map {
                            ArchiveEntry(
                                it.name.replace('\\', '/'),
                                it.size.coerceAtLeast(0L),
                                it.name
                            )
                        }
                        .toList()
                }
            }.getOrDefault(emptyList())

            null -> emptyList()
        }

    fun extractEntry(
        source: File,
        entryName: String,
        target: File,
        memberLimit: Long = Long.MAX_VALUE,
        meter: WriteMeter? = null
    ): Boolean =
        when (kindOf(source)) {
            Kind.Zip -> runCatching {
                ZipFile(source).use { zip ->
                    val entry = zip.getEntry(entryName)
                        ?: zip.entries().asSequence().firstOrNull {
                            !it.isDirectory && it.name.replace('\\', '/') == entryName
                        }
                        ?: return@runCatching false
                    zip.getInputStream(entry).use { input ->
                        writeMember(input, target, memberLimit, meter)
                    }
                }
                true
            }.getOrElse { error -> if (error is ArchiveLimitException) throw error else false }

            Kind.SevenZ -> runCatching {
                SevenZFile(source).use { archive ->
                    var entry = archive.nextEntry
                    while (entry != null) {
                        if (entry.name.replace('\\', '/') == entryName) {
                            writeMember(archive, target, memberLimit, meter)
                            return@runCatching true
                        }
                        entry = archive.nextEntry
                    }
                    false
                }
            }.getOrElse { error -> if (error is ArchiveLimitException) throw error else false }

            null -> false
        }

    /**
     * Unpacks several members in one pass. Collection imports need this because reopening a
     * multi-gigabyte zip once per member makes a ROMS.zip import crawl on TV boxes.
     * A null result means the container could not be read at all (a retry may help); an empty
     * set means it was read but none of the requested members were present (content issue).
     */
    fun extractEntries(
        source: File,
        targets: List<Pair<String, File>>,
        memberLimit: Long = Long.MAX_VALUE,
        meter: WriteMeter? = null
    ): Set<String>? {
        if (targets.isEmpty()) return emptySet()
        val wanted = targets.associate { it.first.replace('\\', '/') to it.second }
        val done = mutableSetOf<String>()
        return runCatching {
            when (kindOf(source)) {
                Kind.Zip -> ZipFile(source).use { zip ->
                    zip.entries().asSequence().filterNot { it.isDirectory }.forEach { entry ->
                        val name = entry.name.replace('\\', '/')
                        val target = wanted[name] ?: return@forEach
                        zip.getInputStream(entry).use { input ->
                            writeMember(input, target, memberLimit, meter)
                        }
                        done += name
                    }
                }

                Kind.SevenZ -> SevenZFile(source).use { archive ->
                    var entry = archive.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        val target = wanted[name]
                        if (target != null && !entry.isDirectory) {
                            writeMember(archive, target, memberLimit, meter)
                            done += name
                        }
                        entry = archive.nextEntry
                    }
                }

                null -> return null
            }
            done
        }.getOrElse { error -> if (error is ArchiveLimitException) throw error else null }
    }

    /** Reads a small text member (cue/gdi) without unpacking the whole archive. */
    fun readEntryText(source: File, entryName: String, maxBytes: Int = 512 * 1024): String? =
        runCatching {
            val bytes = when (kindOf(source)) {
                Kind.Zip -> ZipFile(source).use { zip ->
                    val entry = zip.getEntry(entryName)
                        ?: zip.entries().asSequence().firstOrNull {
                            !it.isDirectory && it.name.replace('\\', '/') == entryName
                        }
                        ?: return null
                    zip.getInputStream(entry).use { it.readAtMost(maxBytes) }
                }

                Kind.SevenZ -> SevenZFile(source).use { archive ->
                    var entry = archive.nextEntry
                    while (entry != null && entry.name.replace('\\', '/') != entryName) {
                        entry = archive.nextEntry
                    }
                    if (entry == null) return null
                    archive.readAtMost(maxBytes)
                }

                null -> return null
            }
            String(bytes, Charsets.UTF_8)
        }.getOrNull()

    private fun java.io.InputStream.readAtMost(limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var remaining = limit
        while (remaining > 0) {
            val read = read(chunk, 0, minOf(chunk.size, remaining))
            if (read <= 0) break
            output.write(chunk, 0, read)
            remaining -= read
        }
        return output.toByteArray()
    }

    private fun SevenZFile.readAtMost(limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var remaining = limit
        while (remaining > 0) {
            val read = read(chunk, 0, minOf(chunk.size, remaining))
            if (read <= 0) break
            output.write(chunk, 0, read)
            remaining -= read
        }
        return output.toByteArray()
    }

    fun extractAll(
        source: File,
        destination: File,
        memberLimit: Long = Long.MAX_VALUE,
        meter: WriteMeter? = null
    ): Boolean = runCatching {
        destination.mkdirs()
        val root = destination.canonicalFile
        when (kindOf(source)) {
            Kind.Zip -> ZipFile(source).use { zip ->
                zip.entries().asSequence().filterNot { it.isDirectory }.forEach { entry ->
                    val target = File(root, entry.name.replace('\\', '/')).canonicalFile
                    if (!inside(target.path, root.path + File.separator)) return@forEach
                    zip.getInputStream(entry).use { input ->
                        writeMember(input, target, memberLimit, meter)
                    }
                }
            }

            Kind.SevenZ -> SevenZFile(source).use { archive ->
                var entry = archive.nextEntry
                while (entry != null) {
                    val current = entry
                    val target = File(root, current.name.replace('\\', '/')).canonicalFile
                    if (!current.isDirectory &&
                        inside(target.path, root.path + File.separator)
                    ) {
                        writeMember(archive, target, memberLimit, meter)
                    }
                    entry = archive.nextEntry
                }
            }

            null -> return false
        }
        true
    }.getOrElse { error -> if (error is ArchiveLimitException) throw error else false }

    /**
     * Copies one member with a hard byte cap. A limit hit deletes the partial target before the
     * exception reaches the caller, so a lying header never leaves a half-written file behind.
     */
    private fun writeMember(input: java.io.InputStream, target: File, memberLimit: Long, meter: WriteMeter?) {
        target.parentFile?.mkdirs()
        try {
            FileOutputStream(target).use { output -> copyBounded(input, output, memberLimit, meter) }
        } catch (error: ArchiveLimitException) {
            runCatching { target.delete() }
            throw error
        }
    }

    private fun writeMember(input: SevenZFile, target: File, memberLimit: Long, meter: WriteMeter?) {
        target.parentFile?.mkdirs()
        try {
            FileOutputStream(target).use { output -> input.copyBounded(output, memberLimit, meter) }
        } catch (error: ArchiveLimitException) {
            runCatching { target.delete() }
            throw error
        }
    }

    /**
     * The single write path shared by staging, raw ROM copies and archive extraction. Bytes are
     * counted as they are read, so a member that declares a small size but expands past the cap
     * stops immediately instead of after the whole file reached the disk.
     */
    fun copyBounded(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        memberLimit: Long,
        meter: WriteMeter? = null
    ): Long {
        val chunk = ByteArray(buffer)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > memberLimit) throw ArchiveLimitException()
            meter?.add(read.toLong())
            output.write(chunk, 0, read)
        }
        return total
    }

    private fun SevenZFile.copyBounded(
        output: FileOutputStream,
        memberLimit: Long,
        meter: WriteMeter?
    ): Long {
        val chunk = ByteArray(buffer)
        var total = 0L
        while (true) {
            val read = read(chunk)
            if (read < 0) break
            total += read
            if (total > memberLimit) throw ArchiveLimitException()
            meter?.add(read.toLong())
            output.write(chunk, 0, read)
        }
        return total
    }

    private fun inside(path: String, prefix: String): Boolean = path.startsWith(prefix)
}
