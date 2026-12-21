package com.retrobit.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class RomArchiveIntegrityTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext.also {
        check(it.packageName != "com.retrobit.app") { "Test package required" }
    }
    @get:Rule val temp = TemporaryFolder(context.cacheDir)

    @Test fun storedPayloadCorruptionIsRejectedByEveryExtractionPath() {
        val bytes = zipBytes(stored = true)
        bytes[localDataOffset(bytes)] = (bytes[localDataOffset(bytes)].toInt() xor 1).toByte()
        assertRejected(bytes)
    }

    @Test fun wrongCentralCrcIsRejectedForStoredAndDeflatedMembers() {
        for (stored in listOf(true, false)) {
            val bytes = zipBytes(stored)
            val central = signature(bytes, 0x02014b50)
            put32(bytes, central + 16, get32(bytes, central + 16) xor 1)
            assertRejected(bytes)
        }
    }

    @Test fun shorterAndLongerCentralSizesAreRejected() {
        for (stored in listOf(true, false)) for (delta in listOf(-1, 1)) {
            val bytes = zipBytes(stored)
            val central = signature(bytes, 0x02014b50)
            put32(bytes, central + 24, get32(bytes, central + 24) + delta)
            assertRejected(bytes)
        }
    }

    @Test fun truncatedStoredAndDeflatedMemberStreamsAreRejected() {
        for (stored in listOf(true, false)) {
            val bytes = zipBytes(stored)
            val central = signature(bytes, 0x02014b50)
            put32(bytes, central + 20, get32(bytes, central + 20) - 2)
            assertRejected(bytes)
        }
    }

    @Test fun physicallyTruncatedArchiveNeverCreatesATarget() {
        val bytes = zipBytes(stored = false)
        assertRejected(bytes.copyOf(localDataOffset(bytes) + 1))
    }

    @Test fun validStoredAndDeflatedMembersPublishExactBytes() {
        for (stored in listOf(true, false)) {
            val source = source(zipBytes(stored))
            val target = File(temp.newFolder(), "fixture.bin")
            assertTrue(RomArchives.extractEntry(source, "fixture.bin", target))
            assertArrayEquals(payload, target.readBytes())
            assertEquals(setOf("fixture.bin"), RomArchives.extractEntriesDirect(
                { source.inputStream().channel }, listOf("fixture.bin" to target), payload.size.toLong(), null))
            assertArrayEquals(payload, target.readBytes())
            assertNoTemporaryFiles(target.parentFile!!)
        }
    }

    @Test fun nestedStreamingRejectsWrongOuterCrcAndCorruptStoredInnerPayload() {
        val inner = zipBytes(stored = true)
        val outer = zipBytes(stored = true, name = "nested.zip", content = inner)
        val central = signature(outer, 0x02014b50)
        put32(outer, central + 16, get32(outer, central + 16) xor 1)
        assertNestedRejected(outer)

        inner[localDataOffset(inner)] = (inner[localDataOffset(inner)].toInt() xor 1).toByte()
        assertNestedRejected(zipBytes(stored = true, name = "nested.zip", content = inner))
    }

    @Test fun nestedStreamingRejectsTruncatedInnerMember() {
        val inner = zipBytes(stored = false)
        assertNestedRejected(zipBytes(stored = true, name = "nested.zip",
            content = inner.copyOf(localDataOffset(inner) + 1)))
    }

    @Test fun nestedStreamingReadsDescriptorSizesAndKeepsEntryCapSentinel() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for (name in listOf("a.bin", "b.bin", "c.bin")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(payload)
                zip.closeEntry()
            }
        }
        val source = source(zipBytes(stored = false, name = "nested.zip", content = bytes.toByteArray()))
        val cache = temp.newFolder()
        RomArchives.openZipFile(source)!!.use { zip ->
            assertEquals(listOf(ArchiveEntry("a.bin", payload.size.toLong()),
                ArchiveEntry("b.bin", payload.size.toLong()), ArchiveEntry("c.bin", payload.size.toLong())),
                RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10))
            assertEquals(2, RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 1)!!.size)
        }
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    @Test fun nestedStoredDescriptorsUseVerifiedMemoryAndDiskFallbacks() {
        for (signed in listOf(true, false)) for (zip64 in listOf(true, false)) {
            val inner = storedDescriptorZip(signed = signed, zip64 = zip64)
            val fixture = source(inner)
            RomArchives.openZipFile(fixture)!!.use { zip ->
                val target = File(temp.newFolder(), "fixture.bin")
                assertTrue(RomArchives.extractFromOpenZip(zip, "fixture.bin", target))
                assertArrayEquals(payload, target.readBytes())
            }
            for (storedOuter in listOf(true, false)) for (memoryLimit in listOf(0L, 8L * 1024 * 1024)) {
                val source = source(zipBytes(storedOuter, name = "nested.zip", content = inner))
                val cache = temp.newFolder()
                RomArchives.openZipFile(source)!!.use { zip ->
                    assertEquals("signed=$signed zip64=$zip64 storedOuter=$storedOuter memoryLimit=$memoryLimit",
                        listOf(ArchiveEntry("fixture.bin", payload.size.toLong())),
                        RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10, memoryLimit))
                }
                assertTrue(cache.listFiles()!!.isEmpty())
            }
        }
    }

    @Test fun nestedStoredDescriptorsAfterDeflatedMemberUseVerifiedFallbacks() {
        for (signed in listOf(true, false)) for (zip64 in listOf(true, false)) {
            val inner = storedDescriptorZip(signed = signed, zip64 = zip64, leadingDeflated = true)
            for (memoryLimit in listOf(0L, 8L * 1024 * 1024)) {
                val source = source(zipBytes(false, "nested.zip", inner))
                val cache = temp.newFolder()
                RomArchives.openZipFile(source)!!.use { zip ->
                    assertEquals("signed=$signed zip64=$zip64 memoryLimit=$memoryLimit",
                        listOf(ArchiveEntry("deflated.bin", payload.size.toLong()),
                            ArchiveEntry("fixture.bin", payload.size.toLong())),
                        RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10, memoryLimit))
                    assertEquals(2, RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 1, memoryLimit)!!.size)
                }
                assertTrue(cache.listFiles()!!.isEmpty())
            }
        }
    }

    @Test fun nestedStreamingRejectsPartialLocalHeaderAfterDeflatedMember() {
        val inner = storedDescriptorZip(leadingDeflated = true)
        val firstCentral = signature(inner, 0x02014b50)
        val secondCentral = firstCentral + 46 + get16(inner, firstCentral + 28)
        val secondLocal = get32(inner, secondCentral + 42).toInt()
        for (length in listOf(4, 9, 29, 30, 31)) {
            assertNestedRejected(zipBytes(true, "nested.zip", inner.copyOf(secondLocal + length)))
        }
    }

    @Test fun nestedStreamingDoesNotRetryDeflatedIntegrityFailureBeforeStoredDescriptor() {
        val inner = storedDescriptorZip(leadingDeflated = true)
        put16(inner, 6, 0)
        put32(inner, 14, CRC32().apply { update(payload) }.value xor 1)
        put32(inner, 18, get32(inner, signature(inner, 0x02014b50) + 20))
        put32(inner, 22, payload.size.toLong())
        put16(inner, signature(inner, 0x02014b50) + 8, 0)
        assertNestedRejected(zipBytes(true, "nested.zip", inner))
    }

    @Test fun nestedStoredDescriptorFallbackRejectsPayloadAndCentralMetadataCorruption() {
        for (zip64 in listOf(true, false)) {
            val inner = storedDescriptorZip(zip64 = zip64)
            val central = signature(inner, 0x02014b50)
            val data = localDataOffset(inner)
            val corruptions = listOf(
                inner.copyOf().apply { this[data] = (this[data].toInt() xor 1).toByte() },
                inner.copyOf().apply { put32(this, central + 16, get32(this, central + 16) xor 1) },
                inner.copyOf().apply { put32(this, central + 24, payload.size.toLong() - 1) },
                inner.copyOf().apply { put32(this, central + 24, payload.size.toLong() + 1) },
                inner.copyOf().apply { put32(this, central + 20, payload.size.toLong() - 2) },
                inner.copyOf(data + payload.size - 1)
            )
            for (corrupt in corruptions) assertNestedRejected(zipBytes(true, "nested.zip", corrupt))
        }
    }

    @Test fun nestedStoredDescriptorFallbackRejectsCorruptAndTruncatedDescriptors() {
        for (signed in listOf(true, false)) for (zip64 in listOf(true, false)) {
            val inner = storedDescriptorZip(signed = signed, zip64 = zip64)
            val descriptor = localDataOffset(inner) + payload.size
            val start = descriptor + if (signed) 4 else 0
            for (offset in listOf(0, 4, if (zip64) 12 else 8)) {
                val corrupt = inner.copyOf()
                put32(corrupt, start + offset, get32(corrupt, start + offset) xor 1)
                assertNestedRejected(zipBytes(true, "nested.zip", corrupt))
            }
            val descriptorLength = (if (signed) 4 else 0) + (if (zip64) 20 else 12)
            val retained = start - descriptor + 4
            val truncated = inner.copyOfRange(0, descriptor + retained) +
                inner.copyOfRange(descriptor + descriptorLength, inner.size)
            val end = signature(truncated, 0x06054b50)
            put32(truncated, end + 16, get32(truncated, end + 16) - (descriptorLength - retained))
            assertNestedRejected(zipBytes(true, "nested.zip", truncated))
        }
    }

    @Test fun nestedIntegrityFailureBeforeUnsupportedMemberIsNotRetried() {
        val inner = storedDescriptorZip(listOf("first.bin", "second.bin"))
        put16(inner, 6, 0)
        put32(inner, 14, CRC32().apply { update(payload) }.value xor 1)
        put32(inner, 18, payload.size.toLong())
        put32(inner, 22, payload.size.toLong())
        val central = signature(inner, 0x02014b50)
        put16(inner, central + 8, 0)
        assertNestedRejected(zipBytes(true, "nested.zip", inner))
    }

    @Test fun nestedStoredDescriptorFallbackRejectsOuterCrcAndLengthFailures() {
        for (stored in listOf(true, false)) {
            val outer = zipBytes(stored, "nested.zip", storedDescriptorZip())
            val central = signature(outer, 0x02014b50)
            val corruptCrc = outer.copyOf()
            put32(corruptCrc, central + 16, get32(corruptCrc, central + 16) xor 1)
            assertNestedRejected(corruptCrc)
            for (delta in listOf(-1, 1)) {
                val corruptSize = outer.copyOf()
                put32(corruptSize, central + 24, get32(corruptSize, central + 24) + delta)
                assertNestedRejected(corruptSize)
            }
            val truncated = outer.copyOf()
            put32(truncated, central + 20, get32(truncated, central + 20) - 2)
            assertNestedRejected(truncated)
        }
    }

    @Test fun nestedStoredDescriptorFallbackKeepsEntryCapSentinel() {
        val names = listOf("a.bin", "b.bin", "c.bin")
        val source = source(zipBytes(true, "nested.zip", storedDescriptorZip(names)))
        for (memoryLimit in listOf(0L, 8L * 1024 * 1024)) {
            val cache = temp.newFolder()
            RomArchives.openZipFile(source)!!.use { zip ->
                assertEquals(names.map { ArchiveEntry(it, payload.size.toLong()) },
                    RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10, memoryLimit))
                assertEquals(2, RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 1, memoryLimit)!!.size)
            }
            assertTrue(cache.listFiles()!!.isEmpty())
        }
    }

    @Test fun nestedStoredDescriptorFallbackCancelsDuringCopyAndVerificationWithoutLeaks() {
        val inner = storedDescriptorZip()
        val source = source(zipBytes(true, "nested.zip", inner))
        for (memoryLimit in listOf(0L, 8L * 1024 * 1024)) for (duringVerification in listOf(true, false)) {
            val cache = temp.newFolder()
            val cancelled = CancellationException("nested fallback")
            val threshold = if (duringVerification) inner.size.toLong() else 0L
            var written = 0L
            val meter = object : WriteMeter {
                override fun add(bytes: Long) { written += bytes }
                override fun checkActive() {
                    if (written > threshold) throw cancelled
                }
            }
            RomArchives.openZipFile(source)!!.use { zip ->
                assertSame(cancelled, assertThrows(CancellationException::class.java) {
                    RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10, memoryLimit, meter)
                })
            }
            assertTrue(cache.listFiles()!!.isEmpty())
        }
    }

    @Test fun nestedStoredDescriptorFallbackHonorsMeterLimitsAndCleansDiskFiles() {
        val inner = storedDescriptorZip()
        val source = source(zipBytes(true, "nested.zip", inner))
        for (memoryLimit in listOf(0L, 8L * 1024 * 1024)) for (duringVerification in listOf(true, false)) {
            val cache = temp.newFolder()
            val threshold = if (duringVerification) inner.size.toLong() else 0L
            var written = 0L
            RomArchives.openZipFile(source)!!.use { zip ->
                assertNull(RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10, memoryLimit,
                    WriteMeter { written += it; if (written > threshold) throw ArchiveLimitException() }))
            }
            assertTrue(cache.listFiles()!!.isEmpty())
        }
    }

    @Test fun corruptedSmallTextIsRejectedByFileDirectAndOpenZipReaders() {
        val bytes = zipBytes(stored = true, name = "fixture.cue", content = "FILE fixture.bin BINARY".toByteArray())
        bytes[localDataOffset(bytes)] = (bytes[localDataOffset(bytes)].toInt() xor 1).toByte()
        val source = source(bytes)
        assertNull(RomArchives.readEntryText(source, "fixture.cue"))
        assertNull(RomArchives.readEntryTextDirect({ source.inputStream().channel }, "fixture.cue"))
        RomArchives.openZipFile(source)!!.use { zip ->
            assertNull(RomArchives.readEntryTextFromOpenZip(zip, "fixture.cue"))
        }
    }

    @Test fun cancellationPropagatesAndPreservesTargetsAcrossEveryExtractionPath() {
        val source = source(zipBytes(stored = true, content = ByteArray(400_000) { it.toByte() }))
        for (path in ExtractionPath.values()) {
            val root = temp.newFolder()
            val target = File(root, "fixture.bin").apply { writeBytes(previous) }
            val cancelled = CancellationException("synthetic cancellation")
            var written = 0L
            val meter = object : WriteMeter {
                override fun add(bytes: Long) { written += bytes }
                override fun checkActive() { if (written > 0) throw cancelled }
            }
            val thrown = assertThrows(CancellationException::class.java) {
                extract(path, source, target, meter)
            }
            assertSame(cancelled, thrown)
            assertArrayEquals(previous, target.readBytes())
            assertNoTemporaryFiles(root)
        }
    }

    @Test fun cancellationBeforeReadDoesNotTouchTheInput() {
        val cancelled = CancellationException("before read")
        val input = object : InputStream() {
            override fun read(): Int = error("Input must not be read")
        }
        val meter = object : WriteMeter {
            override fun add(bytes: Long) {}
            override fun checkActive() { throw cancelled }
        }
        assertSame(cancelled, assertThrows(CancellationException::class.java) {
            RomArchives.copyBounded(input, ByteArrayOutputStream(), 100, meter)
        })
    }

    @Test fun limitsAndWriterFailuresCleanTemporaryFilesWithoutReplacingTargets() {
        val source = source(zipBytes(stored = true))
        val root = temp.newFolder()
        val target = File(root, "fixture.bin").apply { writeBytes(previous) }
        assertThrows(ArchiveLimitException::class.java) {
            RomArchives.extractEntry(source, "fixture.bin", target, payload.size.toLong() - 1)
        }
        assertFalse(RomArchives.extractEntry(source, "fixture.bin", target,
            meter = WriteMeter { throw IOException("synthetic writer failure") }))
        assertArrayEquals(previous, target.readBytes())
        assertNoTemporaryFiles(root)
    }

    @Test fun cancellationKeepsEarlierCompletedMembersAndDoesNotPublishTheCurrentMember() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for (name in listOf("a.bin", "b.bin")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(payload)
                zip.closeEntry()
            }
        }
        val source = source(bytes.toByteArray())
        val root = temp.newFolder()
        val first = File(root, "a.bin")
        val second = File(root, "b.bin")
        var written = 0L
        val cancelled = CancellationException("second member")
        assertSame(cancelled, assertThrows(CancellationException::class.java) {
            RomArchives.extractEntries(source, listOf("a.bin" to first, "b.bin" to second),
                meter = WriteMeter { written += it; if (written > payload.size) throw cancelled })
        })
        assertArrayEquals(payload, first.readBytes())
        assertFalse(second.exists())
        assertNoTemporaryFiles(root)
    }

    @Test fun nestedInspectionPropagatesCancellationWithoutLeavingCacheFiles() {
        val source = source(zipBytes(stored = true, name = "nested.zip", content = zipBytes(false)))
        val cache = temp.newFolder()
        val cancelled = CancellationException("nested scan")
        RomArchives.openZipFile(source)!!.use { zip ->
            assertSame(cancelled, assertThrows(CancellationException::class.java) {
                RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10,
                    meter = WriteMeter { throw cancelled })
            })
        }
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    private enum class ExtractionPath { File, Batch, All, Direct, Open }

    private fun extract(path: ExtractionPath, source: File, target: File, meter: WriteMeter? = null): Boolean =
        when (path) {
            ExtractionPath.File -> RomArchives.extractEntry(source, "fixture.bin", target, meter = meter)
            ExtractionPath.Batch -> RomArchives.extractEntries(source, listOf("fixture.bin" to target),
                meter = meter)?.contains("fixture.bin") == true
            ExtractionPath.All -> RomArchives.extractAll(source, target.parentFile!!, meter = meter)
            ExtractionPath.Direct -> RomArchives.extractEntriesDirect({ source.inputStream().channel },
                listOf("fixture.bin" to target), Long.MAX_VALUE, meter)?.contains("fixture.bin") == true
            ExtractionPath.Open -> RomArchives.openZipFile(source)?.use {
                RomArchives.extractFromOpenZip(it, "fixture.bin", target, meter = meter)
            } == true
        }

    private fun assertRejected(bytes: ByteArray) {
        val source = source(bytes)
        for (path in ExtractionPath.values()) {
            val root = temp.newFolder()
            val target = File(root, "fixture.bin").apply { writeBytes(previous) }
            assertFalse(path.name, extract(path, source, target))
            assertArrayEquals(previous, target.readBytes())
            assertNoTemporaryFiles(root)
        }
    }

    private fun assertNestedRejected(bytes: ByteArray) {
        val source = source(bytes)
        val cache = temp.newFolder()
        RomArchives.openZipFile(source)!!.use { zip ->
            for (memoryLimit in listOf(0L, 8L * 1024 * 1024)) {
                assertNull(RomArchives.inspectNestedZipEntries(zip, "nested.zip", cache, 10, memoryLimit))
                assertTrue(cache.listFiles()!!.isEmpty())
            }
        }
    }

    private fun assertNoTemporaryFiles(root: File) {
        assertFalse(root.walkTopDown().any { it.name.startsWith(".extract-") })
    }

    private fun source(bytes: ByteArray) = temp.newFile().apply { writeBytes(bytes) }

    private fun zipBytes(stored: Boolean, name: String = "fixture.bin", content: ByteArray = payload): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            val entry = ZipEntry(name)
            if (stored) {
                entry.method = ZipEntry.STORED
                entry.size = content.size.toLong()
                entry.compressedSize = content.size.toLong()
                entry.crc = CRC32().apply { update(content) }.value
            }
            zip.putNextEntry(entry)
            zip.write(content)
            zip.closeEntry()
        }
        return bytes.toByteArray()
    }

    private fun storedDescriptorZip(
        names: List<String> = listOf("fixture.bin"),
        signed: Boolean = true,
        zip64: Boolean = false,
        leadingDeflated: Boolean = false
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val directory = ByteArrayOutputStream()
        if (leadingDeflated) {
            val prefix = zipBytes(false, "deflated.bin")
            val central = signature(prefix, 0x02014b50)
            val end = signature(prefix, 0x06054b50)
            output.write(prefix, 0, central)
            directory.write(prefix, central, end - central)
        }
        val crc = CRC32().apply { update(payload) }.value
        val version = if (zip64) 45 else 20
        for (name in names) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val offset = output.size()
            val extra = if (zip64) ByteArray(20).apply {
                put16(this, 0, 1)
                put16(this, 2, 16)
                put32(this, 4, payload.size.toLong())
                put32(this, 12, payload.size.toLong())
            } else ByteArray(0)
            val local = ByteArray(30).apply {
                put32(this, 0, 0x04034b50)
                put16(this, 4, version)
                put16(this, 6, 8)
                if (zip64) {
                    put32(this, 18, 0xffffffffL)
                    put32(this, 22, 0xffffffffL)
                }
                put16(this, 26, nameBytes.size)
                put16(this, 28, extra.size)
            }
            output.write(local)
            output.write(nameBytes)
            output.write(extra)
            output.write(payload)
            val descriptor = ByteArray((if (signed) 4 else 0) + (if (zip64) 20 else 12)).apply {
                val start = if (signed) 4 else 0
                if (signed) put32(this, 0, 0x08074b50)
                put32(this, start, crc)
                put32(this, start + 4, payload.size.toLong())
                put32(this, start + (if (zip64) 12 else 8), payload.size.toLong())
            }
            output.write(descriptor)
            val central = ByteArray(46).apply {
                put32(this, 0, 0x02014b50)
                put16(this, 4, version)
                put16(this, 6, version)
                put16(this, 8, 8)
                put32(this, 16, crc)
                put32(this, 20, payload.size.toLong())
                put32(this, 24, payload.size.toLong())
                put16(this, 28, nameBytes.size)
                put32(this, 42, offset.toLong())
            }
            directory.write(central)
            directory.write(nameBytes)
        }
        val directoryOffset = output.size()
        output.write(directory.toByteArray())
        output.write(ByteArray(22).apply {
            put32(this, 0, 0x06054b50)
            put16(this, 8, names.size + if (leadingDeflated) 1 else 0)
            put16(this, 10, names.size + if (leadingDeflated) 1 else 0)
            put32(this, 12, directory.size().toLong())
            put32(this, 16, directoryOffset.toLong())
        })
        return output.toByteArray()
    }

    private fun localDataOffset(bytes: ByteArray) = 30 + get16(bytes, 26) + get16(bytes, 28)

    private fun signature(bytes: ByteArray, value: Long): Int =
        (0..bytes.size - 4).first { get32(bytes, it) == value }

    private fun get16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 255) or ((bytes[offset + 1].toInt() and 255) shl 8)

    private fun get32(bytes: ByteArray, offset: Int): Long =
        (0..3).fold(0L) { value, index -> value or ((bytes[offset + index].toLong() and 255) shl (8 * index)) }

    private fun put16(bytes: ByteArray, offset: Int, value: Int) {
        for (index in 0..1) bytes[offset + index] = (value ushr (8 * index)).toByte()
    }

    private fun put32(bytes: ByteArray, offset: Int, value: Long) {
        for (index in 0..3) bytes[offset + index] = (value ushr (8 * index)).toByte()
    }

    private companion object {
        val payload = ByteArray(4096) { (it * 37).toByte() }
        val previous = byteArrayOf(3, 1, 4, 1, 5)
    }
}
