package com.retrobit.app.data

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.InputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

/**
 * Extracts internal game titles embedded inside cartridge ROM headers (GB/GBC, GBA, N64, SNES,
 * Genesis/Mega Drive). Used as a fast (<0.5 ms) fallback when a ROM filename is garbled, numeric,
 * merged, or misspelled so cover lookup and import naming can still recognize the real game.
 */
object RomHeaderReader {

    private val discSuffix = Regex("""(?i)\s*(?:\(\s*dis[ck]\s+\d+(?:\s+of\s+\d+)?\s*\)|\bdis[ck]\s+\d+\s+of\s+\d+)\s*$""")

    fun stripMisleadingDiscSuffix(title: String): String = title.replace(discSuffix, "").trimEnd()

    fun isMultiDiscPbp(file: File): Boolean = try {
        RandomAccessFile(file, "r").use { input ->
            if (input.readInt() != 0x00504250) return@use false
            input.seek(0x24)
            val offset = Integer.toUnsignedLong(Integer.reverseBytes(input.readInt()))
            val signature = "PSTITLEIMG".toByteArray(Charsets.US_ASCII)
            if (offset !in 0x28L..(input.length() - signature.size)) return@use false
            input.seek(offset)
            val actual = ByteArray(signature.size)
            input.readFully(actual)
            actual.contentEquals(signature)
        }
    } catch (_: java.io.IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private const val MAX_HEADER_READ = 0x10240 // Covers SNES HiROM (0xFFC0) + 512B SMC header

    private val PLACEHOLDER_TITLES = setOf(
        "GAME TITLE",
        "TEST",
        "TEST ROM",
        "DEMO",
        "UNTITLED",
        "UNKNOWN",
        "NO TITLE",
        "PROGRAM",
        "SAMPLE"
    )

    fun readTitle(context: Context, game: LibraryGame): String? {
        val unpacked = game.unpackedPath?.let(::File)
        if (unpacked?.isFile == true) return readTitle(unpacked, game.consoleId)
        return readTitle(context, game.filePath, game.fileName, game.consoleId, game.pendingEntry)
    }

    fun readTitle(context: Context, path: String, name: String, consoleId: String, member: String?): String? {
        if (headerLimit(consoleId) == 0 || !isRawRom(name)) return null
        if (!path.startsWith("content://")) return if (member == null) readTitle(File(path), consoleId) else null
        val uri = Uri.parse(path)
        return runCatching {
            val entryName = member ?: uri.fragment
            if (entryName == null) {
                context.contentResolver.openInputStream(uri)?.use { readStream(it, consoleId) }
            } else {
                val archive = uri.buildUpon().fragment(null).build()
                RomArchives.openZipDirect {
                    val fd = requireNotNull(context.contentResolver.openFileDescriptor(archive, "r"))
                    ParcelFileDescriptor.AutoCloseInputStream(fd).channel
                }?.use { readZipTitle(it, entryName, consoleId) }
            }
        }.getOrNull()
    }

    internal fun readZipTitle(zip: ZipFile, member: String, consoleId: String): String? {
        if (headerLimit(consoleId) == 0) return null
        val outer = member.substringBefore("!/")
        val entry = zip.getEntry(outer) ?: zip.entries.asSequence().firstOrNull { it.name.replace('\\', '/') == outer }
            ?: return null
        return runCatching {
            zip.getInputStream(entry).use { stream ->
                if (outer == member) return@use readStream(stream, consoleId, entry.size)
                java.util.zip.ZipInputStream(stream).use innerZip@{ nested ->
                    val innerName = member.substringAfter("!/")
                    // Only look past small ancillary files. Never inflate a large sibling ROM for art.
                    var skipped = 0L
                    while (true) {
                        val inner = nested.nextEntry ?: break
                        if (inner.name.replace('\\', '/') == innerName) return@innerZip readStream(nested, consoleId, inner.size)
                        if (inner.size < 0 || inner.size > MAX_HEADER_READ - skipped) break
                        skipped += inner.size
                    }
                    null
                }
            }
        }.getOrNull()
    }

    private fun isRawRom(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT) !in
        setOf("zip", "7z", "rar", "chd", "iso", "cso", "pbp", "cue", "gdi", "m3u", "neo")

    private fun headerLimit(consoleId: String): Int = when (consoleId) {
        "gb", "gbc" -> 0x144
        "gba" -> 0xac
        "n64" -> 0x34
        "genesis" -> 0x180
        "nes", "snes" -> MAX_HEADER_READ
        else -> 0
    }

    internal fun readStream(input: InputStream, consoleId: String, size: Long = -1): String? {
        val limit = headerLimit(consoleId)
        if (limit == 0) return null
        val bytes = ByteArray(limit)
        var used = 0
        while (used < limit) {
            val end = if (consoleId == "nes" && used < 4) 4 else limit
            val n = input.read(bytes, used, end - used)
            if (n <= 0) break
            used += n
            // iNES and NES 2.0 have no internal title. UNIF has an optional NAME chunk.
            if (consoleId == "nes" && used >= 4 && !isUnif(bytes)) return null
        }
        val header = if (used == limit) bytes else bytes.copyOf(used)
        val smc = size >= 0 && size % 1024 == 512L
        return readTitleFromBytes(header, consoleId, smc)
            ?: if (consoleId == "snes" && size < 0) readTitleFromBytes(header, consoleId, true) else null
    }

    fun readTitle(file: File, consoleId: String): String? {
        if (headerLimit(consoleId) == 0 || !isRawRom(file.name) || !file.isFile) return null
        return runCatching { file.inputStream().use { readStream(it, consoleId, file.length()) } }.getOrNull()
    }

    private fun isUnif(bytes: ByteArray) = bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "UNIF"

    private fun parseNes(bytes: ByteArray): String? {
        if (!isUnif(bytes)) return null
        var offset = 32
        while (offset + 8 <= bytes.size) {
            val length = java.nio.ByteBuffer.wrap(bytes, offset + 4, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
            if (length !in 0..(bytes.size - offset - 8)) return null
            if (String(bytes, offset, 4, Charsets.US_ASCII) == "NAME") {
                return readAscii(bytes, offset + 8, minOf(length, 128))
            }
            offset += 8 + length
        }
        return null
    }

    /** Pure in-memory parser so unit tests can verify every cartridge header format directly. */
    fun readTitleFromBytes(
        bytes: ByteArray,
        consoleId: String,
        hasSmcHeader: Boolean = false
    ): String? {
        val raw = when (consoleId) {
            "nes" -> parseNes(bytes)
            "gb", "gbc" -> parseGameBoy(bytes)
            "gba" -> parseGba(bytes)
            "n64" -> parseN64(bytes)
            "snes" -> parseSnes(bytes, hasSmcHeader)
            "genesis" -> parseGenesis(bytes)
            else -> null
        } ?: return null
        return sanitizeHeaderTitle(raw)
    }

    private fun parseGameBoy(bytes: ByteArray): String? {
        if (bytes.size < 0x0144) return null
        val cgbFlag = bytes[0x0143].toInt() and 0xFF
        val len = if (cgbFlag == 0x80 || cgbFlag == 0xC0) 11 else 15
        return readAscii(bytes, 0x0134, len)
    }

    private fun parseGba(bytes: ByteArray): String? {
        if (bytes.size < 0x00AC) return null
        return readAscii(bytes, 0x00A0, 12)
    }

    private fun parseN64(bytes: ByteArray): String? {
        if (bytes.size < 0x0034) return null
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val titleBytes = bytes.copyOfRange(0x0020, 0x0034)
        when {
            // .z64 big-endian
            b0 == 0x80 && b1 == 0x37 && b2 == 0x12 && b3 == 0x40 -> Unit
            // .v64 byte-swapped (16-bit pairs)
            b0 == 0x37 && b1 == 0x80 && b2 == 0x40 && b3 == 0x12 -> {
                var i = 0
                while (i + 1 < titleBytes.size) {
                    val t = titleBytes[i]
                    titleBytes[i] = titleBytes[i + 1]
                    titleBytes[i + 1] = t
                    i += 2
                }
            }
            // .n64 little-endian (32-bit words)
            b0 == 0x40 && b1 == 0x12 && b2 == 0x37 && b3 == 0x80 -> {
                var i = 0
                while (i + 3 < titleBytes.size) {
                    val t0 = titleBytes[i]
                    val t1 = titleBytes[i + 1]
                    titleBytes[i] = titleBytes[i + 3]
                    titleBytes[i + 1] = titleBytes[i + 2]
                    titleBytes[i + 2] = t1
                    titleBytes[i + 3] = t0
                    i += 4
                }
            }
            else -> return null
        }
        return readAscii(titleBytes, 0, titleBytes.size)
    }

    private fun parseSnes(bytes: ByteArray, hasSmcHeader: Boolean): String? {
        val smc = if (hasSmcHeader) 0x200 else 0
        val candidates = listOf(smc + 0x7FC0, smc + 0xFFC0)
        // First prefer a header whose checksum + complement == 0xFFFF.
        for (base in candidates) {
            if (bytes.size >= base + 0x20 && snesChecksumValid(bytes, base)) {
                val title = readAscii(bytes, base, 21)
                if (!title.isNullOrBlank()) return title
            }
        }
        // Fallback: accept a clearly printable LoROM/HiROM header if checksum was patched by a hack.
        for (base in candidates) {
            if (bytes.size >= base + 0x20) {
                val title = readAscii(bytes, base, 21)
                if (title != null && title.count { it.isLetter() } >= 4) return title
            }
        }
        return null
    }

    private fun snesChecksumValid(bytes: ByteArray, base: Int): Boolean {
        val comp = (bytes[base + 0x1C].toInt() and 0xFF) or ((bytes[base + 0x1D].toInt() and 0xFF) shl 8)
        val sum = (bytes[base + 0x1E].toInt() and 0xFF) or ((bytes[base + 0x1F].toInt() and 0xFF) shl 8)
        return (comp xor sum) == 0xFFFF && (comp != 0 || sum != 0)
    }

    private fun parseGenesis(bytes: ByteArray): String? {
        if (bytes.size < 0x0180) return null
        val magic = readAscii(bytes, 0x0100, 4) ?: return null
        if (!magic.startsWith("SEGA", ignoreCase = true)) return null
        // Overseas title (0x0150..0x017F) is usually the clean English name; fall back to domestic.
        val overseas = readAscii(bytes, 0x0150, 48)?.takeIf { it.count(Char::isLetter) >= 3 }
        return overseas ?: readAscii(bytes, 0x0120, 48)
    }

    private fun readAscii(bytes: ByteArray, offset: Int, length: Int): String? {
        if (offset < 0 || offset + length > bytes.size) return null
        val sb = StringBuilder(length)
        var nonPrintable = 0
        for (i in offset until offset + length) {
            val v = bytes[i].toInt() and 0xFF
            if (v == 0) break
            if (v in 0x20..0x7E) {
                sb.append(v.toChar())
            } else {
                nonPrintable++
                if (nonPrintable > 2) return null
            }
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    internal fun sanitizeHeaderTitle(raw: String): String? {
        val cleaned = raw
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.length < 3) return null
        val letters = cleaned.count { it.isLetter() }
        if (letters < 3) return null
        val upper = cleaned.uppercase(Locale.ROOT)
        if (upper in PLACEHOLDER_TITLES) return null
        // Reject raw serial/hex-like codes such as "AXVE01" or "NSMJ".
        if (!cleaned.contains(' ') && cleaned.length <= 5 && cleaned.any { it.isDigit() }) return null
        return cleaned
    }
}
