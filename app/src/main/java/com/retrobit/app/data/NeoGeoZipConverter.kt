package com.retrobit.app.data

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.CRC32

/**
 * Pure-Kotlin, streaming TerraOnion `.neo` packager for Geolith (BSD-3-Clause).
 *
 * Detects standard Neo Geo AES/MVS multi-chip `.zip` romsets (P/S/M/V/C chips) and packs them
 * directly into the single-file `.neo` container that Geolith loads natively — including automatic
 * 2 MB P1 A20 half-swapping, 16-bit P-ROM endianness normalization, NGH ID extraction, and
 * odd/even C-ROM byte interleaving — using < 4 MB RAM.
 */
object NeoGeoZipConverter {

    const val PENDING_NEO_ZIP_MARKER = "__NEOGEO_ZIP__"
    private const val HEADER_SIZE = 4096
    private const val CHUNK_SIZE = 64 * 1024

    /** Canonical BIOS archives Geolith looks for directly inside `system/`. */
    val INSTALLABLE_BIOS_ZIPS: Set<String> = setOf("aes", "neogeo", "neocd", "neocdz")

    /** Additional Neo Geo BIOS ZIP names that must never be imported as games. */
    private val SKIPPED_BIOS_PREFIXES = listOf("neogeo", "nneogeo", "aes", "neocd")

    fun isInstallableBiosZip(fileName: String): Boolean {
        if (!fileName.endsWith(".zip", ignoreCase = true)) return false
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.').lowercase(Locale.ROOT)
        return base in INSTALLABLE_BIOS_ZIPS
    }

    fun isNeoGeoBiosZip(fileName: String): Boolean {
        if (!fileName.endsWith(".zip", ignoreCase = true)) return false
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.').lowercase(Locale.ROOT)
        return base in INSTALLABLE_BIOS_ZIPS ||
            SKIPPED_BIOS_PREFIXES.any { base == it || base.startsWith("$it ") || base.startsWith("${it}_") || base.startsWith("$it-") }
    }

    data class ChipSpec(
        val entryName: String,
        val kind: Char, // 'p', 's', 'm', 'v', 'c'
        val index: Int
    )

    data class ClassifiedRomset(
        val p: List<ChipSpec>,
        val s: List<ChipSpec>,
        val m: List<ChipSpec>,
        val v: List<ChipSpec>,
        val c: List<ChipSpec>
    ) {
        val isPlayable: Boolean
            get() = p.isNotEmpty() && m.isNotEmpty() && c.size >= 2 && c.size % 2 == 0
    }

    // Matches standard Neo Geo chip names:
    //  084-p1.rom, lb2_c3.rom, 263-v1.bin, 201-m1.m1, p1.rom, s1.s1, c1.c1, etc.
    private val CHIP_STEM_REGEX = Regex("""(?:^|[-_.\s])([psmvc])(\d{1,2})(?:[a-z]?)(?:\.[^.]+)?$""")
    private val CHIP_EXT_REGEX = Regex("""\.([psmvc])(\d{1,2})$""")

    fun classifyEntry(entryName: String): ChipSpec? {
        val base = entryName.replace('\\', '/').substringAfterLast('/').lowercase(Locale.ROOT)
        if (base.isEmpty() || base.endsWith("/")) return null
        val ext = base.substringAfterLast('.', "")
        // Never misclassify Neo Geo Pocket / handheld / doc files as Neo Geo chip ROMs.
        if (ext in setOf("ngp", "ngc", "npc", "neo", "nes", "sfc", "smc", "gba", "gb", "gbc", "n64", "z64", "v64", "md", "sms", "gg", "txt", "nfo", "xml", "png", "jpg")) {
            return null
        }
        val extMatch = CHIP_EXT_REGEX.find(base)
        if (extMatch != null) {
            val kind = extMatch.groupValues[1][0]
            val idx = extMatch.groupValues[2].toIntOrNull() ?: return null
            return ChipSpec(entryName, kind, idx)
        }
        if (ext !in setOf("rom", "bin", "sp1", "ep1", "ep2", "ep3", "ep4", "sfix", "lo", "")) return null
        val stemMatch = CHIP_STEM_REGEX.find(base) ?: return null
        val kind = stemMatch.groupValues[1][0]
        val idx = stemMatch.groupValues[2].toIntOrNull() ?: return null
        return ChipSpec(entryName, kind, idx)
    }

    fun classifyEntries(entryNames: Collection<String>): ClassifiedRomset {
        val p = mutableListOf<ChipSpec>()
        val s = mutableListOf<ChipSpec>()
        val m = mutableListOf<ChipSpec>()
        val v = mutableListOf<ChipSpec>()
        val c = mutableListOf<ChipSpec>()
        for (name in entryNames) {
            val spec = classifyEntry(name) ?: continue
            when (spec.kind) {
                'p' -> p += spec
                's' -> s += spec
                'm' -> m += spec
                'v' -> v += spec
                'c' -> c += spec
            }
        }
        val cmp = compareBy<ChipSpec>({ it.index }, { it.entryName.lowercase(Locale.ROOT) })
        return ClassifiedRomset(
            p = p.sortedWith(cmp),
            s = s.sortedWith(cmp),
            m = m.sortedWith(cmp),
            v = v.sortedWith(cmp),
            c = c.sortedWith(cmp)
        )
    }

    fun looksLikeNeoGeoZip(entryNames: Collection<String>): Boolean =
        classifyEntries(entryNames).isPlayable

    /**
     * Streams a multi-chip Neo Geo `.zip` into a Geolith-compatible `.neo` file.
     * Returns true if conversion produced a valid non-empty `.neo` file.
     */
    fun convertZipToNeo(
        zipFile: File, outputNeo: File, title: String,
        reserve: (Long) -> Unit = {}, checkActive: () -> Unit = {}
    ): Boolean {
        return runCatching {
            ZipFile.builder().setFile(zipFile).get().use { zip ->
                val byName = LinkedHashMap<String, ZipArchiveEntry>()
                val e = zip.entries
                while (e.hasMoreElements()) {
                    val entry = e.nextElement()
                    if (!entry.isDirectory && entry.size > 0L) {
                        byName[entry.name.replace('\\', '/')] = entry
                    }
                }
                val romset = classifyEntries(byName.keys)
                if (!romset.isPlayable) return false

                // Read P-ROMs (typically 512 KB – 6 MB total) to normalize endianness, A20 half-swap, and NGH ID.
                val pEntries = romset.p.mapNotNull { byName[it.entryName] }
                val sEntries = romset.s.mapNotNull { byName[it.entryName] }
                val mEntries = romset.m.mapNotNull { byName[it.entryName] }
                val vEntries = romset.v.mapNotNull { byName[it.entryName] }
                val cEntries = romset.c.mapNotNull { byName[it.entryName] }
                if (pEntries.isEmpty() || mEntries.isEmpty() || cEntries.size < 2 || cEntries.size % 2 != 0) {
                    return false
                }

                // Bound allocations and streaming even if a chip's declared size is forged.
                val chips = pEntries + sEntries + mEntries + vEntries + cEntries
                if (chips.any { it.size > 128L * 1024 * 1024 } ||
                    chips.sumOf { it.size } > 192L * 1024 * 1024 || pEntries.first().size > 16L * 1024 * 1024
                ) return false
                fun chip(entry: ZipArchiveEntry): InputStream = object : java.io.FilterInputStream(zip.getInputStream(entry)) {
                    private var remaining = entry.size
                    private val crc = CRC32()
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        checkActive()
                        val count = super.read(b, off, len)
                        if (count < 0) {
                            check(remaining == 0L && crc.value == entry.crc)
                        } else {
                            remaining -= count
                            check(remaining >= 0)
                            crc.update(b, off, count)
                        }
                        return count
                    }
                }
                fun chipBytes(entry: ZipArchiveEntry): ByteArray = chip(entry).use { stream ->
                    ByteArray(entry.size.toInt()).also {
                        check(readFullyChunk(stream, it) == it.size)
                        check(stream.read(it, 0, 1) == -1)
                    }
                }

                // Read P1 first to detect A20 swap (2 MB P1 with header at 0x100100) and byte order.
                val p1Raw = chipBytes(pEntries[0])
                val p1Info = normalizeP1(p1Raw)
                val needByteSwapAllP = p1Info.wasBigEndian
                val ngh = p1Info.ngh

                val pSize = pEntries.sumOf { it.size }.toInt()
                val rawFixSize = sEntries.sumOf { it.size }.toInt()
                val banks = fixBanks(ngh, rawFixSize)
                val sSize = rawFixSize * banks
                val mSize = mEntries.sumOf { it.size }.toInt()
                val v1Size = vEntries.sumOf { it.size }.toInt()
                val cSize = cEntries.sumOf { it.size }.toInt()
                if (pSize <= 0 || cSize <= 0) return false

                reserve(HEADER_SIZE.toLong() + pSize + sSize + mSize + v1Size + cSize)
                outputNeo.parentFile?.mkdirs()
                BufferedOutputStream(FileOutputStream(outputNeo), CHUNK_SIZE).use { out ->
                    // 1. 4096-byte TerraOnion NEO\x01 header
                    out.write(buildHeader(pSize, sSize, mSize, v1Size, 0, cSize, ngh, title))

                    // 2. P-ROMs (P1 normalized + remaining P2..Pn in matching byte order)
                    out.write(p1Info.data)
                    for (i in 1 until pEntries.size) {
                        chip(pEntries[i]).use { input ->
                            copyStream(input, out, byteSwap16 = needByteSwapAllP)
                        }
                    }

                    // 3. S-ROM (Fix tiles)
                    repeat(banks) {
                        for (entry in sEntries) {
                            chip(entry).use { copyStream(it, out, byteSwap16 = false) }
                        }
                    }

                    // 4. M-ROM (Z80 sound CPU)
                    for (entry in mEntries) {
                        chip(entry).use { copyStream(it, out, byteSwap16 = false) }
                    }

                    // 5. V1-ROM (ADPCM audio samples)
                    for (entry in vEntries) {
                        chip(entry).use { copyStream(it, out, byteSwap16 = false) }
                    }

                    // 6. C-ROMs (Interleaved odd/even pairs: c1+c2, c3+c4, ...)
                    // Old NeoRageX 4 MB (32 Mbit) C-ROM dumps have their two 2 MB halves swapped
                    // (A21 inverted). Detect via canonical MAME/liblithogen CRC32s and unswap cleanly.
                    var idx = 0
                    while (idx + 1 < cEntries.size) {
                        val oddEntry = cEntries[idx]
                        val evenEntry = cEntries[idx + 1]
                        if (oddEntry.size == FOUR_MIB.toLong() && evenEntry.size == FOUR_MIB.toLong()) {
                            val oddBytes = chipBytes(oddEntry)
                            val evenBytes = chipBytes(evenEntry)
                            val oddSwap = needsHalfSwap4M(oddBytes)
                            val evenSwap = needsHalfSwap4M(evenBytes)
                            interleaveByteArrays(oddBytes, oddSwap, evenBytes, evenSwap, out)
                        } else {
                            chip(oddEntry).use { oddIn ->
                                chip(evenEntry).use { evenIn ->
                                    interleavePair(oddIn, evenIn, out)
                                }
                            }
                        }
                        idx += 2
                    }
                    out.flush()
                }
                outputNeo.isFile && outputNeo.length() == (HEADER_SIZE.toLong() + pSize + sSize + mSize + v1Size + cSize)
            }
        }.getOrElse {
            runCatching { outputNeo.delete() }
            if (it is kotlinx.coroutines.CancellationException || it is RomCacheLimitException) throw it
            false
        }
    }

    internal data class P1Normalized(
        val data: ByteArray,
        val wasBigEndian: Boolean,
        val ngh: Int
    )

    private val SIG_SWAPPED = byteArrayOf(0x45, 0x4E, 0x2D, 0x4F, 0x45, 0x47) // "EN-OEG"
    private val SIG_BIG = byteArrayOf(0x4E, 0x45, 0x4F, 0x2D, 0x47, 0x45)     // "NEO-GE"

    internal fun normalizeP1(raw: ByteArray): P1Normalized {
        var data = raw
        // Standard 2 MB P1 Neo Geo dumps (e.g. KOF '95) store the fixed 1 MB bank in the second half.
        if (data.size == 0x200000 && !hasNeoSig(data, 0x100) && hasNeoSig(data, 0x100100)) {
            val swapped = ByteArray(data.size)
            System.arraycopy(data, 0x100000, swapped, 0, 0x100000)
            System.arraycopy(data, 0, swapped, 0x100000, 0x100000)
            data = swapped
        }
        val isBig = matchesAt(data, 0x100, SIG_BIG)
        if (isBig) {
            swap16InPlace(data)
        }
        // In 16-bit byte-swapped layout ("EN-OEG"), the 16-bit big-endian NGH at 0x108 sits as [lo, hi].
        val ngh = if (data.size >= 0x10A && matchesAt(data, 0x100, SIG_SWAPPED)) {
            ((data[0x109].toInt() and 0xFF) shl 8) or (data[0x108].toInt() and 0xFF)
        } else 0
        return P1Normalized(data, wasBigEndian = isBig, ngh = ngh)
    }

    private fun hasNeoSig(data: ByteArray, offset: Int): Boolean =
        matchesAt(data, offset, SIG_SWAPPED) || matchesAt(data, offset, SIG_BIG)

    private fun matchesAt(data: ByteArray, offset: Int, pattern: ByteArray): Boolean {
        if (offset < 0 || offset + pattern.size > data.size) return false
        for (i in pattern.indices) {
            if (data[offset + i] != pattern[i]) return false
        }
        return true
    }

    private fun swap16InPlace(buf: ByteArray, length: Int = buf.size) {
        var i = 0
        while (i + 1 < length) {
            val tmp = buf[i]
            buf[i] = buf[i + 1]
            buf[i + 1] = tmp
            i += 2
        }
    }

    private fun copyStream(input: InputStream, out: BufferedOutputStream, byteSwap16: Boolean) {
        val buf = ByteArray(CHUNK_SIZE)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            if (byteSwap16) swap16InPlace(buf, read)
            out.write(buf, 0, read)
        }
    }

    // Geolith geo_neo.c selects line/tile banking for 0263/0271. geo_lspc.c can address
    // 4 x 4096 tiles of 32 B even on decrypted sets carrying a single 128 KiB FIX bank.
    // Mirror that bank so the following M/V bytes can never be interpreted as tiles.
    internal fun fixBanks(ngh: Int, size: Int): Int =
        if ((ngh == 0x263 || ngh == 0x271) && size == 0x20000) 4 else 1

    /** Older conversions and directly supplied .neo files keep their original bytes and save IDs. */
    fun forPlayback(source: File, cacheDir: File, reserve: (Long) -> Unit = {}): File {
        if (!source.extension.equals("neo", true) || source.length() <= HEADER_SIZE) return source
        return try {
            RandomAccessFile(source, "r").use { input ->
                val bytes = ByteArray(HEADER_SIZE)
                input.readFully(bytes)
                val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                if (header.getInt(0) != 0x014f454e) return source
                val id = header.getInt(40)
                val fixSize = header.getInt(8)
                val banks = fixBanks(id, fixSize)
                if (banks == 1) return source
                val sizes = (4..24 step 4).map { header.getInt(it).toLong() }
                if (sizes.any { it < 0 } || sizes.sum() + HEADER_SIZE != input.length()) return source
                header.putInt(8, banks * fixSize)
                val target = File(cacheDir, "neo-banked.neo")
                val expected = input.length() + (banks - 1) * fixSize
                if (target.isFile && target.length() == expected && target.lastModified() >= source.lastModified()) {
                    reserve(0)
                    return target
                }
                reserve(expected)
                AtomicFiles.write(target) { out ->
                    out.write(bytes)
                    val buffer = ByteArray(CHUNK_SIZE)
                    fun copyBytes(count: Long) {
                        var left = count
                        while (left > 0) {
                            val n = minOf(left, buffer.size.toLong()).toInt()
                            input.readFully(buffer, 0, n)
                            out.write(buffer, 0, n)
                            left -= n
                        }
                    }
                    copyBytes(sizes.first())
                    val fix = ByteArray(fixSize)
                    input.readFully(fix)
                    repeat(banks) { out.write(fix) }
                    copyBytes(input.length() - input.filePointer)
                }
                target
            }
        } catch (error: java.io.IOException) {
            if (error is RomCacheLimitException) throw error
            runCatching { android.util.Log.w("NeoGeoZip", "fix_bank_cache_unavailable") }
            source
        }
    }

    private const val FOUR_MIB = 4 * 1024 * 1024
    private const val TWO_MIB = 2 * 1024 * 1024

    /**
     * Checks whether a 4 MB C-ROM chip is a legacy NeoRageX dump whose first 2 MB and second 2 MB
     * halves are swapped (A21 inverted) relative to the canonical MAME/Geolith layout.
     */
    internal fun needsHalfSwap4M(data: ByteArray): Boolean {
        if (data.size != FOUR_MIB) return false
        val rawCrc = crc32(data, 0, FOUR_MIB)
        if (rawCrc in CANONICAL_4M_CROM_CRCS) return false
        val swappedCrc = crc32HalfSwapped(data, TWO_MIB)
        if (swappedCrc in CANONICAL_4M_CROM_CRCS) return true
        runCatching {
            android.util.Log.w("NeoGeoZip", "Unknown 4M C-ROM crc=0x%08X swapped=0x%08X".format(rawCrc, swappedCrc))
        }
        return false
    }

    /**
     * Auto-repairs previously converted `.neo` files on disk whose 8 MB interleaved C-ROM pairs
     * came from legacy half-swapped 4 MB NeoRageX C-ROMs (e.g. Metal Slug 1, Neo Bomberman).
     * Swapping the two 4 MB halves of an 8 MB interleaved pair is bit-identical to unswapping
     * both 4 MB chips before interleaving. Returns true if any pair was repaired.
     */
    fun repairNeoCromsIfNeeded(neoFile: File): Boolean {
        if (!neoFile.isFile || !neoFile.canRead() || !neoFile.canWrite() || neoFile.length() <= HEADER_SIZE) {
            return false
        }
        return runCatching {
            RandomAccessFile(neoFile, "rw").use { raf ->
                val header = ByteArray(44)
                raf.seek(0L)
                raf.readFully(header)
                if (header[0] != 'N'.code.toByte() || header[1] != 'E'.code.toByte() ||
                    header[2] != 'O'.code.toByte() || header[3] != 0x01.toByte()
                ) return@use false
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val pSize = bb.getInt(4).toLong() and 0xFFFFFFFFL
                val sSize = bb.getInt(8).toLong() and 0xFFFFFFFFL
                val mSize = bb.getInt(12).toLong() and 0xFFFFFFFFL
                val v1Size = bb.getInt(16).toLong() and 0xFFFFFFFFL
                val v2Size = bb.getInt(20).toLong() and 0xFFFFFFFFL
                val cSize = bb.getInt(24).toLong() and 0xFFFFFFFFL
                val cOffset = HEADER_SIZE.toLong() + pSize + sSize + mSize + v1Size + v2Size
                if (cSize < FOUR_MIB * 2L || cOffset + cSize > raf.length()) return@use false

                var repaired = false
                val pairSize = FOUR_MIB * 2L // 8 MB interleaved pair (4 MB odd + 4 MB even)
                val buf = ByteArray(CHUNK_SIZE * 2)
                val oddBuf = ByteArray(CHUNK_SIZE)
                val evenBuf = ByteArray(CHUNK_SIZE)
                var pos = 0L
                while (pos + pairSize <= cSize) {
                    val blockStart = cOffset + pos
                    val rawOdd = CRC32()
                    val rawEven = CRC32()
                    val swapOdd = CRC32()
                    val swapEven = CRC32()

                    // Pass 1: read first 4 MB (updates raw first half, swap second half after pass 2)
                    // To avoid holding 8 MB in RAM, compute CRC of first 4 MB and second 4 MB in two tiny passes:
                    // First half -> rawOdd/rawEven
                    var off = 0L
                    raf.seek(blockStart)
                    while (off < FOUR_MIB) {
                        val toRead = minOf(buf.size.toLong(), FOUR_MIB - off).toInt()
                        raf.readFully(buf, 0, toRead)
                        val pairs = toRead / 2
                        for (i in 0 until pairs) {
                            oddBuf[i] = buf[i * 2]
                            evenBuf[i] = buf[i * 2 + 1]
                        }
                        rawOdd.update(oddBuf, 0, pairs)
                        rawEven.update(evenBuf, 0, pairs)
                        off += toRead
                    }
                    // Second half -> completes rawOdd/rawEven AND starts swapOdd/swapEven
                    off = 0L
                    while (off < FOUR_MIB) {
                        val toRead = minOf(buf.size.toLong(), FOUR_MIB - off).toInt()
                        raf.readFully(buf, 0, toRead)
                        val pairs = toRead / 2
                        for (i in 0 until pairs) {
                            oddBuf[i] = buf[i * 2]
                            evenBuf[i] = buf[i * 2 + 1]
                        }
                        rawOdd.update(oddBuf, 0, pairs)
                        rawEven.update(evenBuf, 0, pairs)
                        swapOdd.update(oddBuf, 0, pairs)
                        swapEven.update(evenBuf, 0, pairs)
                        off += toRead
                    }
                    val rawOddCrc = rawOdd.value.toInt()
                    val rawEvenCrc = rawEven.value.toInt()
                    if (rawOddCrc !in CANONICAL_4M_CROM_CRCS && rawEvenCrc !in CANONICAL_4M_CROM_CRCS) {
                        // Finish swapOdd/swapEven with first 4 MB
                        off = 0L
                        raf.seek(blockStart)
                        while (off < FOUR_MIB) {
                            val toRead = minOf(buf.size.toLong(), FOUR_MIB - off).toInt()
                            raf.readFully(buf, 0, toRead)
                            val pairs = toRead / 2
                            for (i in 0 until pairs) {
                                oddBuf[i] = buf[i * 2]
                                evenBuf[i] = buf[i * 2 + 1]
                            }
                            swapOdd.update(oddBuf, 0, pairs)
                            swapEven.update(evenBuf, 0, pairs)
                            off += toRead
                        }
                        if (swapOdd.value.toInt() in CANONICAL_4M_CROM_CRCS &&
                            swapEven.value.toInt() in CANONICAL_4M_CROM_CRCS
                        ) {
                            // Swap the two 4 MB halves in place using 128 KB chunks (zero RAM spike)
                            val a = ByteArray(CHUNK_SIZE * 2)
                            val b = ByteArray(CHUNK_SIZE * 2)
                            var swapOff = 0L
                            while (swapOff < FOUR_MIB) {
                                val step = minOf(a.size.toLong(), FOUR_MIB - swapOff).toInt()
                                raf.seek(blockStart + swapOff)
                                raf.readFully(a, 0, step)
                                raf.seek(blockStart + FOUR_MIB + swapOff)
                                raf.readFully(b, 0, step)
                                raf.seek(blockStart + swapOff)
                                raf.write(b, 0, step)
                                raf.seek(blockStart + FOUR_MIB + swapOff)
                                raf.write(a, 0, step)
                                swapOff += step
                            }
                            repaired = true
                        }
                    }
                    pos += pairSize
                }
                repaired
            }
        }.getOrDefault(false)
    }

    private fun crc32(data: ByteArray, offset: Int, length: Int): Int {
        val crc = CRC32()
        crc.update(data, offset, length)
        return crc.value.toInt()
    }

    private fun crc32HalfSwapped(data: ByteArray, half: Int): Int {
        val crc = CRC32()
        crc.update(data, half, data.size - half)
        crc.update(data, 0, half)
        return crc.value.toInt()
    }

    private fun interleaveByteArrays(
        odd: ByteArray,
        oddHalfSwap: Boolean,
        even: ByteArray,
        evenHalfSwap: Boolean,
        out: BufferedOutputStream
    ) {
        val len = minOf(odd.size, even.size)
        val half = len / 2
        val outBuf = ByteArray(CHUNK_SIZE * 2)
        var pos = 0
        while (pos < len) {
            val step = minOf(CHUNK_SIZE, len - pos)
            var o = 0
            for (i in 0 until step) {
                val p = pos + i
                val oi = if (oddHalfSwap) (if (p < half) p + half else p - half) else p
                val ei = if (evenHalfSwap) (if (p < half) p + half else p - half) else p
                outBuf[o++] = odd[oi]
                outBuf[o++] = even[ei]
            }
            out.write(outBuf, 0, step * 2)
            pos += step
        }
    }

    private fun interleavePair(oddIn: InputStream, evenIn: InputStream, out: BufferedOutputStream) {
        val oddBuf = ByteArray(CHUNK_SIZE)
        val evenBuf = ByteArray(CHUNK_SIZE)
        val outBuf = ByteArray(CHUNK_SIZE * 2)
        while (true) {
            val oddRead = readFullyChunk(oddIn, oddBuf)
            val evenRead = readFullyChunk(evenIn, evenBuf)
            val count = minOf(oddRead, evenRead)
            if (count <= 0) break
            var o = 0
            for (i in 0 until count) {
                outBuf[o++] = oddBuf[i]
                outBuf[o++] = evenBuf[i]
            }
            out.write(outBuf, 0, count * 2)
        }
    }

    private fun readFullyChunk(input: InputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = input.read(buf, total, buf.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    internal fun buildHeader(
        pSize: Int,
        sSize: Int,
        mSize: Int,
        v1Size: Int,
        v2Size: Int,
        cSize: Int,
        ngh: Int,
        title: String,
        year: Int = 1995
    ): ByteArray {
        val header = ByteArray(HEADER_SIZE)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        bb.put('N'.code.toByte())
        bb.put('E'.code.toByte())
        bb.put('O'.code.toByte())
        bb.put(0x01.toByte())
        bb.putInt(pSize)
        bb.putInt(sSize)
        bb.putInt(mSize)
        bb.putInt(v1Size)
        bb.putInt(v2Size)
        bb.putInt(cSize)
        bb.putInt(year)
        bb.putInt(0) // Genre
        bb.putInt(0) // Screenshot
        bb.putInt(ngh)
        val nameBytes = title.take(32).toByteArray(Charsets.US_ASCII)
        System.arraycopy(nameBytes, 0, header, 44, minOf(nameBytes.size, 32))
        val manuBytes = "SNK".toByteArray(Charsets.US_ASCII)
        System.arraycopy(manuBytes, 0, header, 77, manuBytes.size)
        return header
    }

    fun displayTitle(fileName: String): String {
        val stem = fileName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.')
        val key = stem.lowercase(Locale.ROOT)
        KNOWN_TITLES[key]?.let { return it }
        return stem
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(' ')
            .joinToString(" ") { w -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() } }
            .ifBlank { stem }
    }

    private val KNOWN_TITLES: Map<String, String> = mapOf(
        "2020bb" to "2020 Super Baseball",
        "2020superbaseball" to "2020 Super Baseball",
        "3countb" to "3 Count Bout",
        "3countbout" to "3 Count Bout",
        "alpham2" to "Alpha Mission II",
        "alphamission2" to "Alpha Mission II",
        "androdun" to "Andro Dunos",
        "androdunos" to "Andro Dunos",
        "aodk" to "Aggressors of Dark Kombat",
        "aggressorsofdarkkombat" to "Aggressors of Dark Kombat",
        "aof" to "Art of Fighting",
        "artoffighting1" to "Art of Fighting",
        "aof2" to "Art of Fighting 2",
        "artoffighting2" to "Art of Fighting 2",
        "aof3" to "Art of Fighting 3",
        "artoffighting3" to "Art of Fighting 3",
        "b2b" to "Bang Bead",
        "bangbead" to "Bang Bead",
        "baseballstars2" to "Baseball Stars 2",
        "baseballstarsprofessional" to "Baseball Stars Professional",
        "battleflipshot" to "Battle Flip Shot",
        "bakatono" to "Bakatonosama Mahjong Manyuuki",
        "bakatonosmahjong" to "Bakatonosama Mahjong Manyuuki",
        "blazstar" to "Blazing Star",
        "blazingstar" to "Blazing Star",
        "bjourney" to "Blue's Journey",
        "bluesjourney" to "Blue's Journey",
        "breakers" to "Breakers",
        "breakrev" to "Breakers Revenge",
        "breakersrevenge" to "Breakers Revenge",
        "burningf" to "Burning Fight",
        "burningfight" to "Burning Fight",
        "ctomaday" to "Captain Tomaday",
        "captaintomaday" to "Captain Tomaday",
        "crossedswords" to "Crossed Swords",
        "cthd2003" to "Crouching Tiger Hidden Dragon 2003",
        "cthd2003superplus" to "Crouching Tiger Hidden Dragon 2003 Super Plus",
        "cyberlip" to "Cyber-Lip",
        "doubledr" to "Double Dragon",
        "doubledragon" to "Double Dragon",
        "eightman" to "Eight Man",
        "fatfury1" to "Fatal Fury",
        "fatalfury1" to "Fatal Fury",
        "fatfury2" to "Fatal Fury 2",
        "fatalfury2" to "Fatal Fury 2",
        "fatfursp" to "Fatal Fury Special",
        "fatalfuryspecial" to "Fatal Fury Special",
        "fatfury3" to "Fatal Fury 3",
        "fatalfury3" to "Fatal Fury 3",
        "fightfever" to "Fight Fever",
        "fbfrenzy" to "Football Frenzy",
        "footballfrenzy" to "Football Frenzy",
        "flipshot" to "Battle Flip Shot",
        "galaxyfg" to "Galaxy Fight",
        "galaxyfight" to "Galaxy Fight",
        "ganryu" to "Ganryu",
        "garou" to "Garou: Mark of the Wolves",
        "ghostlop" to "Ghostlop",
        "goalx3" to "Goal! Goal! Goal!",
        "gowcaizr" to "Voltage Fighter Gowcaizer",
        "gpilots" to "Ghost Pilots",
        "ghostpilots" to "Ghost Pilots",
        "gururin" to "Gururin",
        "ironclad" to "Ironclad",
        "kabukikl" to "Far East of Eden: Kabuki Klash",
        "karnovr" to "Karnov's Revenge",
        "karnovsrevenge" to "Karnov's Revenge",
        "kizuna" to "Kizuna Encounter",
        "kof94" to "The King of Fighters '94",
        "kingoffighters94" to "The King of Fighters '94",
        "kof95" to "The King of Fighters '95",
        "kingoffighters95" to "The King of Fighters '95",
        "kof96" to "The King of Fighters '96",
        "kingoffighters96" to "The King of Fighters '96",
        "kof97" to "The King of Fighters '97",
        "kingoffighters97" to "The King of Fighters '97",
        "kof98" to "The King of Fighters '98",
        "kingoffighters98" to "The King of Fighters '98",
        "kof99" to "The King of Fighters '99",
        "kingoffighters99" to "The King of Fighters '99",
        "kof2000" to "The King of Fighters 2000",
        "kingoffighters2000" to "The King of Fighters 2000",
        "kof2001" to "The King of Fighters 2001",
        "kingoffighters2001" to "The King of Fighters 2001",
        "kof2002" to "The King of Fighters 2002",
        "kingoffighters2002" to "The King of Fighters 2002",
        "kof2002plus" to "The King of Fighters 2002 Plus",
        "kof2002pluss2" to "The King of Fighters 2002 Magic Plus II",
        "kof2003" to "The King of Fighters 2003",
        "kingoffighters2003" to "The King of Fighters 2003",
        "kotm" to "King of the Monsters",
        "kingofthemonsters" to "King of the Monsters",
        "kotm2" to "King of the Monsters 2",
        "kingofthemonsters2" to "King of the Monsters 2",
        "lastblad" to "The Last Blade",
        "lastblade" to "The Last Blade",
        "thelastblade" to "The Last Blade",
        "lastbld2" to "The Last Blade 2",
        "lastblade2" to "The Last Blade 2",
        "thelastblade2" to "The Last Blade 2",
        "lresort" to "Last Resort",
        "lastresort" to "Last Resort",
        "lbowling" to "League Bowling",
        "leaguebowling" to "League Bowling",
        "magdrop2" to "Magical Drop II",
        "magicaldrop2" to "Magical Drop II",
        "magdrop3" to "Magical Drop III",
        "magicaldrop3" to "Magical Drop III",
        "maglord" to "Magician Lord",
        "magicianlord" to "Magician Lord",
        "matrim" to "Matrimelee",
        "miexchng" to "Money Puzzle Exchanger",
        "mslug" to "Metal Slug",
        "metalslug" to "Metal Slug",
        "metalslug1" to "Metal Slug",
        "mslug2" to "Metal Slug 2",
        "metalslug2" to "Metal Slug 2",
        "mslugx" to "Metal Slug X",
        "metalslugx" to "Metal Slug X",
        "mslug3" to "Metal Slug 3",
        "metalslug3" to "Metal Slug 3",
        "mslug4" to "Metal Slug 4",
        "metalslug4" to "Metal Slug 4",
        "metalslug4plus" to "Metal Slug 4 Plus",
        "mslug5" to "Metal Slug 5",
        "metalslug5" to "Metal Slug 5",
        "metalslug5plus" to "Metal Slug 5 Plus",
        "mutnat" to "Mutation Nation",
        "mutationnation" to "Mutation Nation",
        "nam1975" to "NAM-1975",
        "ncombat" to "Ninja Combat",
        "ninjacombat" to "Ninja Combat",
        "ncommand" to "Ninja Commando",
        "ninjacommando" to "Ninja Commando",
        "neobombe" to "Neo Bomberman",
        "neobomberman" to "Neo Bomberman",
        "neocup98" to "Neo-Geo Cup '98",
        "neodrift" to "Neo Drift Out",
        "neodriftout" to "Neo Drift Out",
        "neomrdo" to "Neo Mr. Do!",
        "ninjamas" to "Ninja Master's",
        "ninjamasters" to "Ninja Master's",
        "nitd" to "Nightmare in the Dark",
        "nightmareinthedark" to "Nightmare in the Dark",
        "overtop" to "Over Top",
        "panicbom" to "Panic Bomber",
        "panicbomber" to "Panic Bomber",
        "pbobblen" to "Puzzle Bobble",
        "puzzlebobble" to "Puzzle Bobble",
        "pbobbl2n" to "Puzzle Bobble 2",
        "puzzlebobble2" to "Puzzle Bobble 2",
        "pgoal" to "Pleasure Goal",
        "pleasuregoal" to "Pleasure Goal",
        "pnyaa" to "Pochi and Nyaa",
        "preisle2" to "Prehistoric Isle 2",
        "pulstar" to "Pulstar",
        "puzzledp" to "Puzzle De Pon!",
        "quizkof" to "Quiz King of Fighters",
        "quizkingoffighters" to "Quiz King of Fighters",
        "ragnagrd" to "Ragnagard",
        "rbff1" to "Real Bout Fatal Fury",
        "realboutfatalfury" to "Real Bout Fatal Fury",
        "rbff2" to "Real Bout Fatal Fury 2",
        "realboutfatalfury2" to "Real Bout Fatal Fury 2",
        "rbffspec" to "Real Bout Fatal Fury Special",
        "realboutfatalfuryspecial" to "Real Bout Fatal Fury Special",
        "ridhero" to "Riding Hero",
        "ridinghero" to "Riding Hero",
        "roboarmy" to "Robo Army",
        "rotd" to "Rage of the Dragons",
        "s1945p" to "Strikers 1945 Plus",
        "strikers1945plus" to "Strikers 1945 Plus",
        "samsho" to "Samurai Shodown",
        "samuraishodown" to "Samurai Shodown",
        "samuraishodown1" to "Samurai Shodown",
        "samsho2" to "Samurai Shodown II",
        "samuraishodown2" to "Samurai Shodown II",
        "samsho3" to "Samurai Shodown III",
        "samuraishodown3" to "Samurai Shodown III",
        "samsho4" to "Samurai Shodown IV",
        "samuraishodown4" to "Samurai Shodown IV",
        "samsho5" to "Samurai Shodown V",
        "samuraishodown5" to "Samurai Shodown V",
        "samsh5sp" to "Samurai Shodown V Special",
        "savagere" to "Savage Reign",
        "savagereign" to "Savage Reign",
        "sdodgeb" to "Super Dodge Ball",
        "superdodgeball" to "Super Dodge Ball",
        "sengoku" to "Sengoku",
        "sengoku1" to "Sengoku",
        "sengoku2" to "Sengoku 2",
        "sengoku3" to "Sengoku 3",
        "shocktro" to "Shock Troopers",
        "shocktroopers" to "Shock Troopers",
        "shocktr2" to "Shock Troopers: 2nd Squad",
        "shocktroopers2" to "Shock Troopers: 2nd Squad",
        "socbrawl" to "Soccer Brawl",
        "soccerbrawl" to "Soccer Brawl",
        "sonicwi2" to "Aero Fighters 2",
        "sonicwings2" to "Aero Fighters 2",
        "sonicwi3" to "Aero Fighters 3",
        "sonicwings3" to "Aero Fighters 3",
        "spinmast" to "Spin Master",
        "spinmaster" to "Spin Master",
        "ssideki" to "Super Sidekicks",
        "supersidekicks" to "Super Sidekicks",
        "ssideki2" to "Super Sidekicks 2",
        "supersidekicks2" to "Super Sidekicks 2",
        "ssideki3" to "Super Sidekicks 3",
        "supersidekicks3" to "Super Sidekicks 3",
        "ssideki4" to "The Ultimate 11",
        "stakwin" to "Stakes Winner",
        "stakwin2" to "Stakes Winner 2",
        "strhoop" to "Street Hoop",
        "streethoop" to "Street Hoop",
        "svc" to "SNK vs. Capcom: SVC Chaos",
        "tophuntr" to "Top Hunter",
        "tophunter" to "Top Hunter",
        "tpgolf" to "Top Player's Golf",
        "trally" to "Thrash Rally",
        "turfmast" to "Neo Turf Masters",
        "neoturfmasters" to "Neo Turf Masters",
        "twinspri" to "Twinkle Star Sprites",
        "twinklestarsprites" to "Twinkle Star Sprites",
        "viewpoin" to "Viewpoint",
        "viewpoint" to "Viewpoint",
        "wakuwak7" to "Waku Waku 7",
        "wakuwaku7" to "Waku Waku 7",
        "wh1" to "World Heroes",
        "worldheroes" to "World Heroes",
        "wh2" to "World Heroes 2",
        "worldheroes2" to "World Heroes 2",
        "wh2j" to "World Heroes 2 Jet",
        "worldheroes2jet" to "World Heroes 2 Jet",
        "whp" to "World Heroes Perfect",
        "worldheroesperfect" to "World Heroes Perfect",
        "wjammers" to "Windjammers",
        "windjammers" to "Windjammers",
        "zedblade" to "Zed Blade",
        "zupapa" to "Zupapa!"
    )

    // Canonical 4 MB (0x400000) Neo Geo C-ROM CRC32 table (BSD-3-Clause liblithogen / MAME sets).
    // Used solely to detect and unswap legacy NeoRageX A21 half-swapped 4 MB C-ROM dumps.
    private val CANONICAL_4M_CROM_CRCS: Set<Int> = hashSetOf(
        // HBMAME mslug4nd 263nd.c5 / c6 are already canonical in the reported dump.
        0x3348DC5Du.toInt(), 0xD90FC1A0u.toInt(),
        0x002FF8F3u.toInt(), 0x010FF4FDu.toInt(), 0x041FB8EEu.toInt(), 0x05A0CB22u.toInt(), 0x05B54F37u.toInt(), 0x07864E09u.toInt(),
        0x07A233BCu.toInt(), 0x0BA2C502u.toInt(), 0x0BE028C4u.toInt(), 0x0C549E2Du.toInt(), 0x0EB11A6Du.toInt(), 0x1053A455u.toInt(),
        0x10EED5EEu.toInt(), 0x119323CDu.toInt(), 0x14B90536u.toInt(), 0x172AB180u.toInt(), 0x186F8B43u.toInt(), 0x1BA80CEEu.toInt(),
        0x1C0FDE2Fu.toInt(), 0x1C737BB6u.toInt(), 0x1C7C2EFBu.toInt(), 0x1C98C54Bu.toInt(), 0x1CBA876Du.toInt(), 0x1F23D860u.toInt(),
        0x1F862A14u.toInt(), 0x226B1263u.toInt(), 0x2611BC2Au.toInt(), 0x29148BF7u.toInt(), 0x2A3BBD26u.toInt(), 0x2A9FAB01u.toInt(),
        0x2C393AA3u.toInt(), 0x321E362Cu.toInt(), 0x33604EF0u.toInt(), 0x33D0D589u.toInt(), 0x34FC4E51u.toInt(), 0x359510A4u.toInt(),
        0x35DEA6C9u.toInt(), 0x3687331Bu.toInt(), 0x3840C508u.toInt(), 0x3BBC0364u.toInt(), 0x3E164718u.toInt(), 0x3EDC8BD3u.toInt(),
        0x3FDB3542u.toInt(), 0x404FFF02u.toInt(), 0x43C182E1u.toInt(), 0x44CEF0E3u.toInt(), 0x44D30DC7u.toInt(), 0x456A073Au.toInt(),
        0x46AE5F16u.toInt(), 0x4C09BBFBu.toInt(), 0x4C66527Au.toInt(), 0x4E0700D2u.toInt(), 0x4FF4D47Bu.toInt(), 0x50CC21CFu.toInt(),
        0x50F43087u.toInt(), 0x5121456Au.toInt(), 0x51F6A8F8u.toInt(), 0x53EF41B5u.toInt(), 0x55F9EE1Eu.toInt(), 0x5649B015u.toInt(),
        0x585B7E47u.toInt(), 0x59E8525Fu.toInt(), 0x5A4050CBu.toInt(), 0x5A65A8CEu.toInt(), 0x5AD62102u.toInt(), 0x5B155037u.toInt(),
        0x5B3D4A16u.toInt(), 0x5DA735D6u.toInt(), 0x5F41A699u.toInt(), 0x5FB69C9Eu.toInt(), 0x5FE97BC4u.toInt(), 0x63AEB74Cu.toInt(),
        0x641868C3u.toInt(), 0x645077F3u.toInt(), 0x64989A65u.toInt(), 0x65E3F4C4u.toInt(), 0x661B7A52u.toInt(), 0x665C9F16u.toInt(),
        0x67FEC4DCu.toInt(), 0x685EFC32u.toInt(), 0x68D4AE76u.toInt(), 0x68F2ED95u.toInt(), 0x69788082u.toInt(), 0x6B0D6827u.toInt(),
        0x6B6DE0FFu.toInt(), 0x6CC4C6E1u.toInt(), 0x6D2BAC02u.toInt(), 0x70DBBD6Du.toInt(), 0x72813676u.toInt(), 0x728FBF11u.toInt(),
        0x74BAE5F8u.toInt(), 0x74F3CDF4u.toInt(), 0x77F9FDACu.toInt(), 0x7A413592u.toInt(), 0x7D6C2AF4u.toInt(), 0x7E402D39u.toInt(),
        0x7ECF4AA2u.toInt(), 0x7F5D03DBu.toInt(), 0x8221B712u.toInt(), 0x82C49540u.toInt(), 0x833C163Au.toInt(), 0x836D14DAu.toInt(),
        0x846E4E8Eu.toInt(), 0x8486AD9Eu.toInt(), 0x84F6D584u.toInt(), 0x8521ADD2u.toInt(), 0x86ED01F2u.toInt(), 0x886E0D66u.toInt(),
        0x888720F0u.toInt(), 0x89BAA1D7u.toInt(), 0x8A2AD708u.toInt(), 0x8B0EDE2Eu.toInt(), 0x8B793796u.toInt(), 0x8B9B65DFu.toInt(),
        0x8E7BF41Au.toInt(), 0x8ECEA2B5u.toInt(), 0x8FF444F5u.toInt(), 0x90C6A181u.toInt(), 0x91230075u.toInt(), 0x913611C4u.toInt(),
        0x9252EA02u.toInt(), 0x93D8619Bu.toInt(), 0x94BEEFCFu.toInt(), 0x96F62574u.toInt(), 0x98ABA1F9u.toInt(), 0x9A9D2F7Au.toInt(),
        0x9AA2B7DCu.toInt(), 0x9CFBB22Du.toInt(), 0x9D2BBA19u.toInt(), 0xA085BB61u.toInt(), 0xA25FC3D0u.toInt(), 0xA289D1E1u.toInt(),
        0xA4E65D1Bu.toInt(), 0xA5952CA4u.toInt(), 0xA5B39807u.toInt(), 0xA6E9AFF0u.toInt(), 0xA72CE7EDu.toInt(), 0xABD1BE07u.toInt(),
        0xADFC50E3u.toInt(), 0xAF0897C0u.toInt(), 0xAFBEA515u.toInt(), 0xB2594D56u.toInt(), 0xB49D980Eu.toInt(), 0xB5ABFC28u.toInt(),
        0xB5F40E7Fu.toInt(), 0xB9E909EBu.toInt(), 0xBC80DD2Du.toInt(), 0xBE79C5A8u.toInt(), 0xBEAFD091u.toInt(), 0xBFC99EFEu.toInt(),
        0xC1A30F69u.toInt(), 0xC1ACE468u.toInt(), 0xC1D47902u.toInt(), 0xC22C68EBu.toInt(), 0xC31500A4u.toInt(), 0xC6F3419Bu.toInt(),
        0xC75A753Cu.toInt(), 0xC91B40F4u.toInt(), 0xCA00191Fu.toInt(), 0xCD30ED9Bu.toInt(), 0xD0337328u.toInt(), 0xD0F86F0Du.toInt(),
        0xD1F328F8u.toInt(), 0xD2BD967Bu.toInt(), 0xD67FB15Au.toInt(), 0xD6C6183Du.toInt(), 0xD8FCEF90u.toInt(), 0xD9115327u.toInt(),
        0xD9B311F6u.toInt(), 0xDB60460Eu.toInt(), 0xDE07F997u.toInt(), 0xDE6F9B28u.toInt(), 0xE15F972Eu.toInt(), 0xE302F93Cu.toInt(),
        0xE6494B5Du.toInt(), 0xE73EA38Bu.toInt(), 0xEBAB05E2u.toInt(), 0xEE4FEA54u.toInt(), 0xF17B8D89u.toInt(), 0xF2CCFC9Eu.toInt(),
        0xF4AD59A3u.toInt(), 0xF4E97332u.toInt(), 0xF7DA64ABu.toInt(), 0xF9B15AB3u.toInt(), 0xFA1461ADu.toInt(), 0xFB1896E5u.toInt(),
        0xFDEE05CDu.toInt(), 0xFE087E32u.toInt()
    )
}
