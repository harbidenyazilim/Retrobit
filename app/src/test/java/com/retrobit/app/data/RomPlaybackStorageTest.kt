package com.retrobit.app.data

import com.retrobit.app.data.external.CloudRomPayload
import com.retrobit.app.data.external.CloudRoms
import com.retrobit.app.data.external.RbPackItem
import com.retrobit.app.data.external.RbPackPart
import com.retrobit.app.data.external.writeExternalParts
import com.retrobit.app.ui.player.lightweightGeolith
import com.retrobit.app.ui.player.playerPrefersLowLatencyAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class RomPlaybackStorageTest {
    @get:Rule val temp = TemporaryFolder()
    private val root get() = temp.root
    private val diskHeadroom = 128L shl 20
    private val rom = RbPackItem("rom", "gba", filename = "game.gba", size = 64,
        url = "https://example.org/game.gba")
    private val bios = RbPackItem("bios", "neogeo", filename = "neogeo.zip",
        url = "https://example.org/neogeo.zip")
    private fun game(file: File, console: String = "gba") = LibraryGame(
        id = "saved", title = "Test", consoleId = console, filePath = file.path, fileName = file.name,
        playCount = 80, playSeconds = 234, catalogId = "cover", coverUrl = "https://example.org/art"
    )

    private fun writeZip(file: File, names: List<String>) {
        ZipOutputStream(file.outputStream()).use { zip ->
            for (name in names) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(ByteArray(512))
                zip.closeEntry()
            }
        }
    }

    @Test fun cacheCountsSetsAcrossRootsAndEvictsOldestFirst() {
        val oldest = File(root, "cloud_roms/old")
        val cache = RomPlaybackCache(root, true) { diskHeadroom + if (oldest.exists()) 20 else 50 }
        assertEquals(192L shl 20, cache.maxBytes)
        assertEquals(384L shl 20, RomPlaybackCache(root, false).maxBytes)
        fun add(id: String, age: Long, remote: Boolean = false) = cache.directory(id, remote).apply {
            mkdirs()
            File(this, "rom").writeBytes(ByteArray(30))
            setLastModified(age)
        }
        val active = add("current", 1000)
        val old = add("old", 2000, true)
        val recent = add("recent", 3000)
        cache.reserve(active, 30)
        assertFalse(old.exists())
        assertTrue(recent.exists())
        assertTrue(active.exists())
        assertTrue(active.lastModified() > recent.lastModified())
    }

    @Test fun constrainedCacheKeepsTwoRecentLocalGamesEvenWhenTiny() {
        val cache = RomPlaybackCache(root, true) { 2L shl 30 }
        val folders = (1..3).map { id ->
            cache.directory(id.toString()).apply {
                mkdirs()
                File(this, "game").writeText("tiny")
                setLastModified(id * 1000L)
            }
        }
        cache.reserve(folders.last(), 1)
        assertFalse(folders.first().exists())
        assertTrue(folders.drop(1).all { it.isDirectory })
    }

    @Test fun cacheRefusesUnsafeWritesAndPreservesRequestedSet() {
        val cache = RomPlaybackCache(root, true) { diskHeadroom + 50 }
        val active = cache.directory("current").apply { mkdirs() }
        assertThrows(IOException::class.java) { cache.reserve(active, 51) }
        assertTrue(active.exists())
        assertThrows(IllegalArgumentException::class.java) { cache.directory("../saves") }
        File(active, ".ready").writeText("../../saves")
        File(root, "saves").writeText("outside")
        assertNull(cache.hit(active))
    }

    @Test fun largeActiveGameEvictsOlderSetsAndFitsWithDiskHeadroom() {
        val needed = 400L shl 20
        for (constrained in listOf(true, false)) {
            val cache = RomPlaybackCache(root, constrained) { needed + diskHeadroom }
            val active = cache.directory("current", true).apply { mkdirs() }
            val old = cache.directory("older").apply { mkdirs() }
            File(active, "current.part").writeText("keep")
            File(old, "earlier-rom").writeText("evict")

            cache.reserve(active, needed)

            assertTrue(needed > cache.maxBytes)
            assertFalse(old.exists())
            assertEquals("keep", File(active, "current.part").readText())
        }
    }

    @Test fun largeActiveGameRequiresTheFreeSpaceReserve() {
        val needed = 400L shl 20
        val cache = RomPlaybackCache(root, true) { needed + diskHeadroom - 1 }
        val active = cache.directory("current", true).apply { mkdirs() }
        val failure = assertThrows(RomCacheLimitException::class.java) { cache.reserve(active, needed) }
        assertFalse(failure.tooLarge)
        assertTrue(active.isDirectory)
    }

    @Test fun cacheHitProtectsRequestedGameWhenFreeSpaceShrinks() {
        var available = 1000L
        val cache = RomPlaybackCache(root, true) { available }
        val current = cache.directory("current").apply { mkdirs() }
        val target = File(current, "game.neo").apply { writeBytes(ByteArray(150)) }
        File(current, ".ready").writeText(target.name)
        val other = cache.directory("previous", true).apply { mkdirs() }
        File(other, "other.neo").writeBytes(ByteArray(100))
        available = 80
        assertEquals(target.canonicalFile, cache.hit(current))
        assertFalse(other.exists())
    }

    @Test fun cacheClearReturnsDeletedBytesAndLeavesUnrelatedFiles() {
        val cache = RomPlaybackCache(root, true)
        listOf(cache.local, cache.cloud, File(root, "archive-play")).forEach {
            it.mkdirs()
            File(it, "data").writeBytes(ByteArray(10))
        }
        File(root, "neo-banked.neo").writeBytes(ByteArray(7))
        val save = File(root, "save").apply { writeText("leave") }
        assertEquals(10L, cache.clear(cloudOnly = true))
        assertTrue(cache.local.isDirectory)
        assertEquals(27L, cache.clear())
        assertEquals(0L, cache.clear())
        assertTrue(save.exists())
    }

    @Test fun neoChipZipStaysByteIdenticalUntilPlayback() {
        val staged = temp.newFile("nested.zip")
        writeZip(staged, listOf("043-p1.rom", "043-s1.rom", "043-m1.rom", "043-v1.rom", "043-c1.rom", "043-c2.rom"))
        val before = staged.readBytes()
        val stored = File(root, "game.zip")
        val marker = RomStorage.keepNeoZip(staged, stored, true)
        assertEquals(NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER, marker)
        assertArrayEquals(before, stored.readBytes())
        assertFalse(staged.exists())
        assertTrue(root.listFiles()!!.none { it.extension == "neo" })
        val target = File(root, "rom_cache/id/game.neo")
        var reserved = 0L
        assertTrue(NeoGeoZipConverter.convertZipToNeo(stored, target, "Game", reserve = { reserved = it }))
        assertEquals(target.length(), reserved)
        assertArrayEquals(before, stored.readBytes())
        val first = game(stored, "neogeo").copy(fileName = "mslug.neo", pendingEntry = marker)
        val second = first.copy(fileName = "kof97.neo", title = "Other")
        assertTrue(ImportTitle.gameIdentities(first).intersect(ImportTitle.gameIdentities(second)).isEmpty())
    }

    @Test fun conversionAbortsBeforeCreatingOversizeOutput() {
        val source = temp.newFile("chips.zip")
        writeZip(source, listOf("043-p1.rom", "043-m1.rom", "043-c1.rom", "043-c2.rom"))
        val target = File(root, "game.neo")
        assertThrows(RomCacheLimitException::class.java) {
            NeoGeoZipConverter.convertZipToNeo(source, target, "Game",
                reserve = { throw RomCacheLimitException(true) })
        }
        assertFalse(target.exists())
        assertTrue(source.isFile)
    }

    @Test fun cartridgeThresholdAndDiscExclusions() {
        val file = temp.newFile("game.gba")
        file.writeBytes(ByteArray(128 * 1024))
        assertFalse(RomStorage.cartridge("gba", file))
        file.appendBytes(byteArrayOf(1))
        assertTrue(RomStorage.cartridge("gba", file))
        for (ext in listOf("chd", "cso", "pbp", "zip", "7z")) {
            val other = file.copyTo(File(root, "game.$ext"))
            assertFalse(RomStorage.cartridge("gba", other))
        }
    }

    @Test fun cartridgeCompressionRoundTripsAndRejectsIncompressibleInput() = runBlocking {
        val raw = temp.newFile("game.gba")
        val zip = File(root, "game.zip")
        raw.writeBytes(Random(7).nextBytes(256 * 1024))
        assertFalse(RomStorage.compress(raw, zip, false))
        assertFalse(zip.exists())
        raw.writeBytes(ByteArray(256 * 1024) { (it % 16).toByte() })
        assertTrue(RomStorage.compress(raw, zip, false))
        assertTrue(zip.length() <= raw.length() * 9 / 10)
        ZipFile(zip).use {
            assertEquals(1, it.size())
            assertArrayEquals(raw.readBytes(), it.getInputStream(it.getEntry(raw.name)).readBytes())
        }
    }

    @Test fun compactLibraryRomsVerifiesBeforeRetiringOriginalAndPreservesMetadata() = runBlocking {
        val raw = temp.newFile("big.neo").apply { writeBytes(ByteArray(300000)) }
        val original = game(raw, "neogeo").copy(unpackedPath = "old")
        var row = original
        val result = RomStorage.compact(listOf(original), root, {}) { old, updated ->
            assertEquals(original, old)
            assertTrue(raw.exists())
            ZipFile(updated.filePath).use {
                assertArrayEquals(raw.readBytes(), it.getInputStream(it.getEntry(updated.pendingEntry)).readBytes())
            }
            row = updated
            true
        }
        assertEquals(original.copy(filePath = row.filePath, pendingEntry = raw.name, unpackedPath = null), row)
        assertEquals(CompactionResult(1, 0, 300000L - File(row.filePath).length()), result)
        assertFalse(raw.exists())
        assertFalse(RomStorage.eligible(row, root))
    }

    @Test fun compactionRollbackAndCancellationNeverOrphanRow() {
        val raw = temp.newFile("game.gba").apply { writeBytes(ByteArray(300000)) }
        val games = listOf(game(raw))
        val result = runBlocking { RomStorage.compact(games, root, {}) { _, _ -> false } }
        assertEquals(CompactionResult(0, 1, 0), result)
        assertThrows(CancellationException::class.java) {
            runBlocking { RomStorage.compact(games, root, { cancel() }) { _, _ -> error("cancelled") } }
        }
        assertEquals(listOf(raw), root.listFiles()!!.toList())
    }

    @Test fun compactionSkipsLinkedCloudDiscAndOutOfTreeFiles() {
        val roms = temp.newFolder("roms")
        val track = File(roms, "track.bin").apply { writeText("track") }
        val md = game(track, "genesis")
        assertTrue(RomStorage.eligible(md, roms))
        assertFalse(RomStorage.eligible(md.copy(consoleId = "ps1"), roms))
        assertFalse(RomStorage.eligible(md.copy(filePath = "content://docs/track.bin"), roms))
        assertFalse(RomStorage.eligible(md.copy(pendingEntry = CloudRoms.encode(CloudRomPayload(rom))), roms))
        assertFalse(RomStorage.eligible(game(temp.newFile("raw.gba")), roms))
    }

    @Test fun cloudPayloadRoundTripsAndRejectsInvalidMarkers() {
        val payload = CloudRomPayload(rom, "https://example.org/catalog", listOf(bios))
        val value = CloudRoms.encode(payload)
        assertTrue(value.startsWith(LibraryGame.CLOUD_ROM_PREFIX))
        assertEquals(payload, CloudRoms.decode(value))
        assertNull(CloudRoms.decode(null))
        assertNull(CloudRoms.decode("game.gba"))
        assertNull(CloudRoms.decode(LibraryGame.CLOUD_ROM_PREFIX + "{"))
    }

    @Test fun cloudCacheRequiresCompleteMatchingItemAndUnmodifiedFiles() {
        val cache = RomPlaybackCache(root, true)
        val folder = cache.directory("cloud", true).apply { mkdirs() }
        val file = File(folder, rom.filename).apply { writeBytes(ByteArray(64)) }
        assertNull(CloudRoms.cached(cache, folder, rom))
        CloudRoms.publish(cache, rom, folder, file)
        folder.setLastModified(1000)
        assertEquals(file.canonicalFile, CloudRoms.cached(cache, folder, rom))
        assertTrue(folder.lastModified() > 1000)
        assertNull(CloudRoms.cached(cache, folder, rom.copy(size = 63)))
        file.writeBytes(ByteArray(12))
        assertNull(CloudRoms.cached(cache, folder, rom))
    }

    @Test fun multipartCacheCountsWireBytesAndInvalidatesMissingCompanion() = runBlocking {
        val cache = RomPlaybackCache(root, true)
        val folder = cache.directory("disc", true).apply { mkdirs() }
        val parts = listOf(RbPackPart("disc.cue", rom.url, 3), RbPackPart("track.bin", rom.url, 7))
        val item = rom.copy(console = "ps1", filename = "disc.cue", size = 3, parts = parts)
        val zip = File(folder, "set.zip")
        cache.reserve(folder, 10L)
        writeExternalParts(parts, zip.outputStream(), 10) { index, part, output, previous ->
            assertEquals(if (index == 0) 0L else 3L, previous)
            val size = requireNotNull(part.size)
            output.write(ByteArray(size.toInt()))
            size
        }
        val content = File(folder, "content")
        assertTrue(RomArchives.extractAll(zip, content))
        assertTrue(zip.delete())
        val main = File(content, "disc.cue")
        CloudRoms.publish(cache, item, folder, main)
        assertEquals(main.canonicalFile, CloudRoms.cached(cache, folder, item))
        assertTrue(File(content, "track.bin").delete())
        assertNull(CloudRoms.cached(cache, folder, item))
    }

    @Test fun autoBiosAcceptsEitherNeoModeOrSignedPs1ImageOnly() {
        val manager = CoreManager(root, root) { error("No assets") }
        val system = manager.systemDirectory.apply { mkdirs() }
        assertFalse(CloudRoms.needsBios("gba", manager))
        assertTrue(CloudRoms.needsBios("neogeo", manager))
        writeZip(File(system, "aes.zip"), listOf("000-lo.lo", "neo-epo.bin"))
        assertFalse(CloudRoms.needsBios("neogeo", manager))
        val ps1 = File(system, "scph5501.bin")
        ps1.writeBytes(ByteArray(512 * 1024))
        assertTrue(CloudRoms.needsBios("ps1", manager))
        ps1.writeBytes(ByteArray(512 * 1024).also { "PS compatible".toByteArray().copyInto(it, 0x12c) })
        assertFalse(CloudRoms.needsBios("ps1", manager))
        assertEquals(listOf(bios), CloudRoms.candidates("neogeo", listOf(rom, bios, bios.copy(filename = "neocd.zip"))))
    }

    @Test fun constrainedGeolithUsesHardwareSpriteLimitAndBufferedAudio() {
        assertTrue(lightweightGeolith("neogeo", true))
        assertFalse(lightweightGeolith("neogeo", false))
        assertFalse(lightweightGeolith("gba", true))
        assertFalse(playerPrefersLowLatencyAudio("neogeo", true))
        val variables = NeoGeoFirmware().runtimeVariables(SettingsData.NEOGEO_BIOS_AUTO)
        assertEquals("96", variables["geolith_sprlimit"])
        assertEquals("off", variables["geolith_oc"])
        assertEquals("on", variables["geolith_memcard"])
        assertEquals("off", variables["geolith_disable_adpcm_wrap"])
    }
}
