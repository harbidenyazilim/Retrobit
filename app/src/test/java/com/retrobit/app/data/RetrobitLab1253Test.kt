package com.retrobit.app.data

import android.view.KeyEvent
import com.retrobit.app.ui.components.GamepadInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RetrobitLab1253Test {

    @Test
    fun neoGeoDisplayTitleResolvesFullAndShortNames() {
        assertEquals("Metal Slug", NeoGeoZipConverter.displayTitle("metalslug1.zip"))
        assertEquals("Metal Slug", NeoGeoZipConverter.displayTitle("mslug.zip"))
        assertEquals("Neo Bomberman", NeoGeoZipConverter.displayTitle("neobomberman.zip"))
        assertEquals("Neo Bomberman", NeoGeoZipConverter.displayTitle("neobombe.zip"))
        assertEquals("Art of Fighting", NeoGeoZipConverter.displayTitle("artoffighting1.zip"))
        assertEquals("2020 Super Baseball", NeoGeoZipConverter.displayTitle("2020superbaseball.zip"))
    }

    @Test
    fun coverIndexVariantsNormalizeMashedAndRomanTitles() {
        val v10 = CoverRepository.indexLookupVariants("10YardFight")
        assertTrue("10yardfight" in v10)

        val vAof = CoverRepository.indexLookupVariants("Artoffighting1")
        assertTrue("artoffighting" in vAof)

        val vMs = CoverRepository.indexLookupVariants("metalslug1")
        assertTrue("metalslug" in vMs)

        val vSam = CoverRepository.indexLookupVariants("Samurai Shodown 2 (USA)")
        assertTrue("samuraishodownii" in vSam)

        val vZelda = CoverRepository.indexLookupVariants("Legend of Zelda, The (USA)")
        assertTrue("thelegendofzelda" in vZelda)
    }

    @Test
    fun freeGamepadSwapMaintainsCleanBijection() {
        val start = emptyMap<Int, Int>()
        val s1 = GamepadInput.swapButtons(start, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X)
        assertEquals(KeyEvent.KEYCODE_BUTTON_X, s1[KeyEvent.KEYCODE_BUTTON_A])
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, s1[KeyEvent.KEYCODE_BUTTON_X])
        assertEquals(2, s1.size)

        // Swapping back restores empty identity map.
        val s2 = GamepadInput.swapButtons(s1, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X)
        assertTrue(s2.isEmpty())

        // Materializing Nintendo layout produces A<->B and X<->Y.
        val nintendo = GamepadInput.materializeCustomMapping(SettingsData.GAMEPAD_NINTENDO, emptyMap())
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, nintendo[KeyEvent.KEYCODE_BUTTON_A])
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, nintendo[KeyEvent.KEYCODE_BUTTON_B])
        assertEquals(KeyEvent.KEYCODE_BUTTON_Y, nintendo[KeyEvent.KEYCODE_BUTTON_X])
        assertEquals(KeyEvent.KEYCODE_BUTTON_X, nintendo[KeyEvent.KEYCODE_BUTTON_Y])
    }

    @Test
    fun neoGeoZipConvertsCleanlyAndSkipsNormalNon4mRepair() {
        val dir = java.nio.file.Files.createTempDirectory("neogeo_test_").toFile()
        try {
            val zipFile = File(dir, "sample.zip")
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                fun put(name: String, bytes: ByteArray) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }
                val p1 = ByteArray(0x200).apply {
                    // "EN-OEG" signature + NGH 0x0201
                    val sig = byteArrayOf(0x45, 0x4E, 0x2D, 0x4F, 0x45, 0x47)
                    System.arraycopy(sig, 0, this, 0x100, sig.size)
                    this[0x108] = 0x01
                    this[0x109] = 0x02
                }
                put("201-p1.rom", p1)
                put("201-s1.rom", ByteArray(0x100))
                put("201-m1.rom", ByteArray(0x100))
                put("201-v1.rom", ByteArray(0x100))
                put("201-c1.rom", ByteArray(0x100) { 0x11 })
                put("201-c2.rom", ByteArray(0x100) { 0x22 })
            }
            val outNeo = File(dir, "sample.neo")
            assertTrue(NeoGeoZipConverter.convertZipToNeo(zipFile, outNeo, "Metal Slug"))
            assertEquals(4096L + 0x200 + 0x100 + 0x100 + 0x100 + 0x200, outNeo.length())
            assertFalse(NeoGeoZipConverter.repairNeoCromsIfNeeded(outNeo))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun spaceSavingNeoGeoGamesHaveDistinctIdentities() {
        val g1 = LibraryGame(
            id = "1", consoleId = "neogeo", title = "2020 Super Baseball",
            fileName = "2020superbaseball.neo", filePath = "content://x#a",
            pendingEntry = "rom set/Neo Geo/roms/2020superbaseball.zip!/${NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER}"
        )
        val g2 = LibraryGame(
            id = "2", consoleId = "neogeo", title = "3 Count Bout",
            fileName = "3countbout.neo", filePath = "content://x#b",
            pendingEntry = "rom set/Neo Geo/roms/3countbout.zip!/${NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER}"
        )
        val g3 = LibraryGame(
            id = "3", consoleId = "neogeo", title = "Metal Slug",
            fileName = "metalslug1.neo", filePath = "content://x#c",
            pendingEntry = "rom set/Neo Geo/roms/metalslug1.zip!/${NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER}"
        )
        val added = ImportTitle.newGames(listOf(g1), listOf(g2, g3))
        assertEquals(2, added.size)
        assertEquals(listOf("2", "3"), added.map { it.id })
        assertTrue(libraryCoverNames(g3).none { it == NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER })
    }

    @Test
    fun readExactBytesHandlesChunkedPartialStreams() {
        val payload = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x7F)
        val trickle = object : java.io.InputStream() {
            var pos = 0
            override fun read(): Int = if (pos < payload.size) payload[pos++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= payload.size) return -1
                b[off] = payload[pos++]
                return 1
            }
        }
        val head = RomArchives.readExactBytes(trickle, 6)
        assertTrue(head != null && head.size == 6 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte())
    }

    @Test
    fun backupFolderNameIsUnifiedRetrobitBackup() {
        assertEquals("Retrobit Backup", SaveBackupManager.BACKUP_FOLDER_NAME)
    }

    @Test
    fun bundledBoxartIndexAssetIsGzippedAndPopulated() {
        val asset = File("src/main/assets/boxart_index.bin")
        assertTrue("Expected bundled boxart_index.bin asset", asset.isFile)
        var lines = 0
        java.util.zip.GZIPInputStream(asset.inputStream()).bufferedReader(Charsets.UTF_8).use { reader ->
            while (reader.readLine() != null) lines++
        }
        assertTrue("Expected > 20,000 indexed titles, got $lines", lines > 20_000)
    }

    @Test
    fun coverMatcherHandlesMergedTypoRomanAndGluedRegions() {
        val vBasket = CoverRepository.indexLookupVariants("AllProBasketballUSA")
        assertTrue("allprobasketball" in vBasket)

        val vAdv = CoverRepository.indexLookupVariants("Adventure Island II (USA)")
        assertTrue("adventureisland2" in vAdv)

        val qTypo = CoverRepository.canonicalRomanKey("Adventura Island II")
        val target = CoverRepository.canonicalRomanKey("Adventure Island 2")
        assertEquals("adventuraisland2", qTypo)
        assertEquals("adventureisland2", target)
        assertEquals(1, CoverRepository.damerauLevenshteinBounded(qTypo, target, 2))
        assertTrue(CoverRepository.fuzzyAcceptable(qTypo, target, 1))
        assertEquals("All-Pro Basketball", CoverRepository.cleanIndexDisplayTitle("All-Pro Basketball (USA)"))
        assertEquals("The Legend of Zelda", CoverRepository.cleanIndexDisplayTitle("Legend of Zelda, The (USA)"))
    }

    @Test
    fun romHeaderReaderExtractsTitlesFromCartridgeHeaders() {
        // GB/GBC header (CGB flag 0x80 -> 11 chars at 0x0134)
        val gb = ByteArray(0x200)
        "ZELDA DX".toByteArray().copyInto(gb, 0x0134)
        gb[0x0143] = 0x80.toByte()
        assertEquals("ZELDA DX", RomHeaderReader.readTitleFromBytes(gb, "gb"))

        // GBA header (12 chars at 0x00A0)
        val gba = ByteArray(0x200)
        "POKEMON EMER".toByteArray().copyInto(gba, 0x00A0)
        assertEquals("POKEMON EMER", RomHeaderReader.readTitleFromBytes(gba, "gba"))

        // N64 .z64 big-endian & .v64 byte-swapped
        val z64 = ByteArray(0x100)
        byteArrayOf(0x80.toByte(), 0x37, 0x12, 0x40).copyInto(z64, 0)
        "SUPER MARIO 64".toByteArray().copyInto(z64, 0x20)
        assertEquals("SUPER MARIO 64", RomHeaderReader.readTitleFromBytes(z64, "n64"))

        val v64 = ByteArray(0x100)
        byteArrayOf(0x37, 0x80.toByte(), 0x40, 0x12).copyInto(v64, 0)
        val swapped = "SUPER MARIO 64      ".toByteArray()
        for (i in swapped.indices step 2) {
            val t = swapped[i]; swapped[i] = swapped[i + 1]; swapped[i + 1] = t
        }
        swapped.copyInto(v64, 0x20)
        assertEquals("SUPER MARIO 64", RomHeaderReader.readTitleFromBytes(v64, "n64"))

        // SNES LoROM with 512-byte SMC header + valid checksum complement
        val snes = ByteArray(0x8200)
        val base = 0x200 + 0x7FC0
        "CHRONO TRIGGER       ".toByteArray().copyInto(snes, base)
        snes[base + 0x1C] = 0x55
        snes[base + 0x1D] = 0xAA.toByte()
        snes[base + 0x1E] = 0xAA.toByte()
        snes[base + 0x1F] = 0x55
        assertEquals("CHRONO TRIGGER", RomHeaderReader.readTitleFromBytes(snes, "snes", hasSmcHeader = true))

        // Genesis overseas header
        val md = ByteArray(0x200)
        "SEGA".toByteArray().copyInto(md, 0x0100)
        "SONIC THE HEDGEHOG 2".toByteArray().copyInto(md, 0x0150)
        assertEquals("SONIC THE HEDGEHOG 2", RomHeaderReader.readTitleFromBytes(md, "genesis"))
    }
}
