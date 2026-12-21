package com.retrobit.app.data

import android.util.Log
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.zip.ZipFile as CommonsZipFile
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** One unpackable member of a ROM archive, with the path stored inside the archive. */
data class ArchiveEntry(val name: String, val size: Long, val rawName: String = name)

/** Thrown mid-write when a member or the import session passes its byte cap. */
class ArchiveLimitException : java.io.IOException("Archive byte limit exceeded")

/** Charges bytes as they are written; throws [ArchiveLimitException] to stop the copy. */
fun interface WriteMeter {
    fun add(bytes: Long)
    fun checkActive() {}
}

/**
 * Reads the two archive containers retro collections actually ship in. Scene packs label 7z
 * files as .zip, so the container is decided by its magic bytes instead of the extension.
 */
object RomArchives {

    enum class Kind { Zip, SevenZ }

    private val buffer = 128 * 1024
    private val discardOutput = object : java.io.OutputStream() {
        override fun write(value: Int) {}
        override fun write(bytes: ByteArray, offset: Int, length: Int) {}
    }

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
        verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { writeMember(it, target, memberLimit, meter) }
        true
    } catch (error: CancellationException) {
        throw error
    } catch (error: ArchiveLimitException) {
        throw error
    } catch (_: Exception) {
        false
    }

    /** Streams nested ZIPs, using a verified seekable reader for unsupported STORED descriptors. */
    fun inspectNestedZipEntries(
        outerZip: CommonsZipFile,
        entryName: String,
        cacheDir: File,
        maxCount: Int,
        maxInMemoryBytes: Long = 8L * 1024 * 1024,
        meter: WriteMeter? = null
    ): List<ArchiveEntry>? = runCatching {
        val outerEntry = outerZip.getEntry(entryName)
            ?: outerZip.entries.asSequence().firstOrNull { !it.isDirectory && it.name.replace('\\', '/') == entryName }
            ?: return null
        val memberLimit = 4L * 1024 * 1024 * 1024
        val expandedLimit = 24L * 1024 * 1024 * 1024
        if (outerEntry.size > memberLimit) throw ArchiveLimitException()
        val limit = if (maxCount == Int.MAX_VALUE) maxCount else maxCount + 1
        var nestedZip = false
        meter?.checkActive()
        try {
            verifiedZipInput(outerZip.getInputStream(outerEntry), outerEntry.size, outerEntry.crc).use { raw ->
                val buffered = java.io.BufferedInputStream(raw, 16 * 1024)
                buffered.mark(4)
                val sig0 = buffered.read()
                val sig1 = buffered.read()
                buffered.reset()
                nestedZip = sig0 == 0x50 && sig1 == 0x4B
                if (nestedZip) {
                    val found = ArrayList<ArchiveEntry>()
                    NestedZipInputStream(buffered, meter).use { zis ->
                        var expanded = 0L
                        while (found.size < limit) {
                            meter?.checkActive()
                            val inner = zis.nextEntry ?: break
                            if (!inner.isDirectory && found.size == maxCount) {
                                found += ArchiveEntry(inner.name.replace('\\', '/'), inner.size.coerceAtLeast(1L), inner.name)
                                return found
                            }
                            val bytes = copyBounded(zis, discardOutput, minOf(memberLimit, expandedLimit - expanded), meter)
                            expanded += bytes
                            if (!inner.isDirectory) {
                                found += ArchiveEntry(inner.name.replace('\\', '/'), bytes, inner.name)
                            }
                        }
                        // An over-cap list is rejected by the caller without reading the rest of the archive.
                        if (found.size < limit) copyBounded(buffered, discardOutput, memberLimit, meter)
                    }
                    return found.takeIf { it.isNotEmpty() }
                }
            }
        } catch (_: StoredZipDescriptorException) {
            // Only a structurally detected unsupported header can reach the verified fallback.
        }

        val declaredSize = outerEntry.size
        if (declaredSize in 1L..minOf(maxInMemoryBytes, Int.MAX_VALUE.toLong())) {
            val bytes = verifiedZipInput(outerZip.getInputStream(outerEntry), outerEntry.size, outerEntry.crc).use { input ->
                val out = ByteArrayOutputStream(declaredSize.toInt().coerceAtLeast(1024))
                copyBounded(input, out, minOf(maxInMemoryBytes, memberLimit), meter)
                out.toByteArray()
            }
            if (nestedZip) {
                SeekableInMemoryByteChannel(bytes).use { mem ->
                    CommonsZipFile.builder().setSeekableByteChannel(mem).get().use { inner ->
                        return inspectVerifiedNestedZip(inner, mem, maxCount, meter)
                    }
                }
            }
        }
        meter?.checkActive()
        val tmp = File.createTempFile("nested-peek-", ".tmp", cacheDir)
        try {
            verifiedZipInput(outerZip.getInputStream(outerEntry), outerEntry.size, outerEntry.crc).use { input ->
                writeMember(input, tmp, memberLimit, meter)
            }
            if (nestedZip) {
                Files.newByteChannel(tmp.toPath()).use { channel ->
                    CommonsZipFile.builder().setSeekableByteChannel(channel).get().use { inner ->
                        inspectVerifiedNestedZip(inner, channel, maxCount, meter)
                    }
                }
            } else entries(tmp, maxCount)
        } finally {
            runCatching { tmp.delete() }
        }
    }.getOrElse { error -> if (error is CancellationException) throw error else null }

    private class StoredZipDescriptorException : java.io.IOException()

    private class NestedZipInputStream(input: InputStream, private val meter: WriteMeter?) :
        java.util.zip.ZipInputStream(input) {
        override fun getNextEntry(): java.util.zip.ZipEntry? {
            meter?.checkActive()
            closeEntry()
            // Peek inside the reader's pushback stream to include inflater read-ahead.
            val source = `in` as java.io.PushbackInputStream
            val header = ByteArray(30)
            var count = 0
            while (count < header.size) {
                meter?.checkActive()
                val read = source.read(header, count, header.size - count)
                meter?.checkActive()
                if (read < 0) break
                count += read
            }
            source.unread(header, 0, count)
            if (count >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4b.toByte() &&
                header[2] == 3.toByte() && header[3] == 4.toByte()) {
                if (count < header.size) throw ZipException("Truncated ZIP local header")
                if ((header[6].toInt() and 8) != 0 && header[8] == 0.toByte() && header[9] == 0.toByte()) {
                    throw StoredZipDescriptorException()
                }
            }
            return super.getNextEntry()
        }
    }

    private fun inspectVerifiedNestedZip(
        zip: CommonsZipFile,
        channel: java.nio.channels.SeekableByteChannel,
        maxCount: Int,
        meter: WriteMeter?
    ): List<ArchiveEntry>? {
        val found = ArrayList<ArchiveEntry>()
        var expanded = 0L
        val memberLimit = 4L * 1024 * 1024 * 1024
        val expandedLimit = 24L * 1024 * 1024 * 1024
        val members = zip.entries
        while (members.hasMoreElements()) {
            meter?.checkActive()
            val entry = members.nextElement()
            if (!entry.isDirectory && found.size == maxCount) {
                found += ArchiveEntry(entry.name.replace('\\', '/'), entry.size.coerceAtLeast(1L), entry.name)
                return found
            }
            verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { input ->
                val bytes = copyBounded(input, discardOutput, minOf(memberLimit, expandedLimit - expanded), meter)
                expanded += bytes
                if (!entry.isDirectory) found += ArchiveEntry(entry.name.replace('\\', '/'), bytes, entry.name)
            }
            if (entry.generalPurposeBit.usesDataDescriptor()) {
                verifyNestedDescriptor(channel, entry, meter)
            }
        }
        return found.takeIf { it.isNotEmpty() }
    }

    private fun verifyNestedDescriptor(
        channel: java.nio.channels.SeekableByteChannel,
        entry: org.apache.commons.compress.archivers.zip.ZipArchiveEntry,
        meter: WriteMeter?
    ) {
        if (entry.dataOffset < 0 || entry.compressedSize < 0 ||
            entry.compressedSize > channel.size() - entry.dataOffset) throw ZipException("Truncated ZIP member")
        channel.position(entry.dataOffset + entry.compressedSize)
        val bytes = java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        while (bytes.hasRemaining()) {
            meter?.checkActive()
            if (channel.read(bytes) < 0) break
        }
        fun matches(offset: Int, zip64: Boolean): Boolean {
            val length = if (zip64) 20 else 12
            if (bytes.position() < offset + length) return false
            val crc = bytes.getInt(offset).toLong() and 0xffffffffL
            val compressed = if (zip64) bytes.getLong(offset + 4) else bytes.getInt(offset + 4).toLong() and 0xffffffffL
            val size = if (zip64) bytes.getLong(offset + 12) else bytes.getInt(offset + 8).toLong() and 0xffffffffL
            return crc == entry.crc && compressed == entry.compressedSize && size == entry.size
        }
        val signed = bytes.position() >= 4 && bytes.getInt(0) == 0x08074b50
        if (!matches(0, false) && !matches(0, true) &&
            !(signed && (matches(4, false) || matches(4, true)))) throw ZipException("ZIP data descriptor mismatch")
    }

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

    fun readEntryTextFromOpenZip(zip: CommonsZipFile, name: String, meter: WriteMeter? = null): String? =
        runCatching {
            val entry = zip.getEntry(name)
                ?: zip.entries.asSequence().firstOrNull { !it.isDirectory && it.name.replace('\\', '/') == name }
                ?: return null
            verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use {
                String(it.readAtMost(512 * 1024, meter), Charsets.UTF_8)
            }
        }.getOrElse { error -> if (error is CancellationException) throw error else null }

    fun readEntryTextDirect(open: () -> java.nio.channels.SeekableByteChannel, name: String): String? =
        runCatching {
            when (directKind(open)) {
                Kind.Zip -> open().use { channel ->
                    org.apache.commons.compress.archivers.zip.ZipFile.builder().setSeekableByteChannel(channel).get().use { zip ->
                        val entry = zip.entries.asSequence().firstOrNull { !it.isDirectory && it.name.replace('\\', '/') == name }
                            ?: return null
                        verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { String(it.readAtMost(512 * 1024), Charsets.UTF_8) }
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
                            meter?.checkActive()
                            val name = entry.name.replace('\\', '/')
                            val target = wanted[name] ?: return@forEach
                            verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { writeMember(it, target, memberLimit, meter) }
                            done += name
                        }
                    }
                }
                Kind.SevenZ -> open().use { channel ->
                    SevenZFile.builder().setSeekableByteChannel(channel).get().use { archive ->
                        var entry = archive.nextEntry
                        while (entry != null) {
                            meter?.checkActive()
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
        } catch (error: CancellationException) {
            throw error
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
                    verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { input ->
                        writeMember(input, target, memberLimit, meter)
                    }
                }
                true
            }.getOrElse { error -> if (error is ArchiveLimitException || error is CancellationException) throw error else false }

            Kind.SevenZ -> runCatching {
                SevenZFile(source).use { archive ->
                    var entry = archive.nextEntry
                    while (entry != null) {
                        meter?.checkActive()
                        if (entry.name.replace('\\', '/') == entryName) {
                            writeMember(archive, target, memberLimit, meter)
                            return@runCatching true
                        }
                        entry = archive.nextEntry
                    }
                    false
                }
            }.getOrElse { error -> if (error is ArchiveLimitException || error is CancellationException) throw error else false }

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
                        meter?.checkActive()
                        val name = entry.name.replace('\\', '/')
                        val target = wanted[name] ?: return@forEach
                        verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { input ->
                            writeMember(input, target, memberLimit, meter)
                        }
                        done += name
                    }
                }

                Kind.SevenZ -> SevenZFile(source).use { archive ->
                    var entry = archive.nextEntry
                    while (entry != null) {
                        meter?.checkActive()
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
        }.getOrElse { error -> if (error is ArchiveLimitException || error is CancellationException) throw error else null }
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
                    verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { it.readAtMost(maxBytes) }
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

    private fun java.io.InputStream.readAtMost(limit: Int, meter: WriteMeter? = null): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var remaining = limit
        while (remaining > 0) {
            meter?.checkActive()
            val read = read(chunk, 0, minOf(chunk.size, remaining))
            if (read <= 0) break
            output.write(chunk, 0, read)
            remaining -= read
        }
        if (remaining == 0 && limit > 0) {
            meter?.checkActive()
            read()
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
                    meter?.checkActive()
                    val target = File(root, entry.name.replace('\\', '/')).canonicalFile
                    if (!inside(target.path, root.path + File.separator)) return@forEach
                    verifiedZipInput(zip.getInputStream(entry), entry.size, entry.crc).use { input ->
                        writeMember(input, target, memberLimit, meter)
                    }
                }
            }

            Kind.SevenZ -> SevenZFile(source).use { archive ->
                var entry = archive.nextEntry
                while (entry != null) {
                    meter?.checkActive()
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
    }.getOrElse { error -> if (error is ArchiveLimitException || error is CancellationException) throw error else false }

    private class VerifiedZipInputStream(input: InputStream, private val size: Long, private val expectedCrc: Long) :
        FilterInputStream(input) {
        private val crc = CRC32()
        private var count = 0L

        init {
            if (size < 0 || expectedCrc !in 0L..0xffffffffL) throw ZipException("Missing ZIP member metadata")
        }

        private fun checked(read: Int): Int {
            if (read < 0) {
                if (count != size || crc.value != expectedCrc) throw ZipException("ZIP member integrity mismatch")
            } else {
                count += read
                if (count > size) throw ZipException("ZIP member length mismatch")
            }
            return read
        }

        override fun read(): Int {
            val value = `in`.read()
            if (value < 0) checked(-1) else {
                crc.update(value)
                checked(1)
            }
            return value
        }

        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            val read = `in`.read(bytes, offset, length)
            if (read > 0) crc.update(bytes, offset, read)
            return checked(read)
        }

        override fun skip(bytes: Long): Long {
            val chunk = ByteArray(16 * 1024)
            var skipped = 0L
            while (skipped < bytes) {
                val read = read(chunk, 0, minOf(chunk.size.toLong(), bytes - skipped).toInt())
                if (read < 0) break
                skipped += read
            }
            return skipped
        }
    }

    private fun verifiedZipInput(input: InputStream, size: Long, crc: Long): InputStream =
        try { VerifiedZipInputStream(input, size, crc) } catch (error: Exception) {
            input.close()
            throw error
        }

    private fun writeMember(input: InputStream, target: File, memberLimit: Long, meter: WriteMeter?) =
        writeTarget(target, meter) { output -> copyBounded(input, output, memberLimit, meter) }

    private fun writeMember(input: SevenZFile, target: File, memberLimit: Long, meter: WriteMeter?) =
        writeTarget(target, meter) { output -> input.copyBounded(output, memberLimit, meter) }

    private fun writeTarget(target: File, meter: WriteMeter?, write: (FileOutputStream) -> Unit) {
        meter?.checkActive()
        val parent = requireNotNull(target.absoluteFile.parentFile)
        check(parent.isDirectory || parent.mkdirs()) { "Cannot create extraction directory" }
        val temporary = File.createTempFile(".extract-", ".tmp", parent)
        try {
            FileOutputStream(temporary).use(write)
            meter?.checkActive()
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.delete()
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
            meter?.checkActive()
            val read = input.read(chunk)
            meter?.checkActive()
            if (read < 0) break
            if (read.toLong() > memberLimit - total) throw ArchiveLimitException()
            total += read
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
            meter?.checkActive()
            val read = read(chunk)
            meter?.checkActive()
            if (read < 0) break
            if (read.toLong() > memberLimit - total) throw ArchiveLimitException()
            total += read
            meter?.add(read.toLong())
            output.write(chunk, 0, read)
        }
        return total
    }

    private fun inside(path: String, prefix: String): Boolean = path.startsWith(prefix)
}
