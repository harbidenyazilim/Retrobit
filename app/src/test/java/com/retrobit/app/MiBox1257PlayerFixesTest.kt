package com.retrobit.app

import com.retrobit.app.data.CoreManager
import com.retrobit.app.data.NeoGeoFirmware
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.player.needsMvsBootMask
import com.retrobit.app.ui.player.neoGeoBootDuration
import com.retrobit.app.ui.screens.searchTitleKey
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.retrobit.app.data.NeoGeoZipConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32

class MiBox1257PlayerFixesTest {
    @Test
    fun neoGeoSelfTestMaskRunsLongOnlyOnFirstColdMvsBoot() {
        assertEquals(2_400L, neoGeoBootDuration(mvs = true, firstPlay = true, restoring = false))
        for (firstPlay in listOf(true, false)) {
            assertEquals(950L, neoGeoBootDuration(mvs = true, firstPlay = firstPlay, restoring = true))
            assertEquals(950L, neoGeoBootDuration(mvs = false, firstPlay = firstPlay, restoring = false))
        }
        assertEquals(950L, neoGeoBootDuration(mvs = true, firstPlay = false, restoring = false))
    }

    @Test
    fun metalslug4Canonical4mCromDoesNotSwapAndHalfSwappedDoesSwap() {
        val canonicalCrcs = listOf(0x3348DC5Du.toInt(), 0xD90FC1A0u.toInt())
        for (targetCrc in canonicalCrcs) {
            val canonical = buildFourMiBWithCrc(targetCrc)
            assertEquals(targetCrc, crc32(canonical))
            assertFalse(
                "Canonical 4 MiB C-ROM 0x%08X should not require half-swap".format(targetCrc),
                NeoGeoZipConverter.needsHalfSwap4M(canonical)
            )

            val halfSwapped = swapHalves(canonical)
            assertTrue(
                "Half-swapped 4 MiB C-ROM for canonical 0x%08X must be detected for unswap".format(targetCrc),
                NeoGeoZipConverter.needsHalfSwap4M(halfSwapped)
            )
        }
    }

    @Test
    fun unknown4mCromReturnsFalseWithoutThrowing() {
        val unknown = ByteArray(FOUR_MIB)
        assertFalse(NeoGeoZipConverter.needsHalfSwap4M(unknown))
    }

    @Test
    fun coreManagerRecognizesNeoGeoArchivesAndValidPs1Images() {
        val neo = listOf("neogeo.zip", "aes.zip", "neocd.zip", "neocdz.zip")
        val ps1 = listOf("psxonpsp660.bin", "scph5501.bin", "scph5502.bin")
        for (name in neo + ps1) {
            assertTrue(name in CoreManager.KNOWN_BIOS)
            assertTrue(CoreManager.isKnownBiosFileName("folder/" + name.uppercase()))
        }
        assertFalse(CoreManager.isKnownBiosFileName("unibios.zip"))
        val root = Files.createTempDirectory("retrobit-coremanager-test").toFile()
        try {
            val manager = CoreManager(
                filesDir = root,
                nativeDirectory = File(root, "native"),
                openAsset = { ByteArrayInputStream(ByteArray(0)) }
            )
            manager.systemDirectory.mkdirs()
            for (name in neo) {
                ZipOutputStream(File(manager.systemDirectory, name).outputStream()).use { zip ->
                    for (entry in listOf("000-lo.lo", "sfix.sfix", "sm1.sm1", "sp-s2.sp1", "neo-epo.bin")) {
                        zip.putNextEntry(ZipEntry(entry))
                        zip.write(1)
                        zip.closeEntry()
                    }
                }
            }
            val image = ByteArray(512 * 1024)
            File(manager.systemDirectory, ps1.first()).writeBytes(image)
            assertFalse(manager.hasPs1Bios())
            byteArrayOf(0, 8, 0x3c, 0x3f).copyInto(image, 1)
            for (name in ps1) File(manager.systemDirectory, name).writeBytes(image)
            assertTrue(manager.hasPs1Bios())
            val checklist = manager.biosChecklist()
            assertEquals(neo.toSet(), checklist.filter { it.consoleId == "neogeo" && it.installed }.map { it.fileName }.toSet())
            assertEquals(ps1.toSet(), checklist.filter { it.consoleId == "ps1" && it.installed }.map { it.fileName }.toSet())
            val ps1Entries = checklist.filter { it.consoleId == "ps1" }
            assertTrue(ps1Entries.isNotEmpty())
            assertTrue(ps1Entries.all { it.recommended && !it.required })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun neoBiosModesUseCoreFilenamesAndTheExactOptionValue() {
        val support = setOf("000-lo.lo", "sfix.sfix", "sm1.sm1")
        val incomplete = NeoGeoFirmware(
            mvs = NeoGeoFirmware.Archive(1, support + "sp-j3.sp1"),
            aes = NeoGeoFirmware.Archive(1, setOf("neo-epo.bin", "000-lo.lo"))
        )
        assertEquals(setOf("aes"), incomplete.ready)
        assertEquals("aes", incomplete.variables(SettingsData.NEOGEO_BIOS_AUTO)["geolith_system_type"])
        assertEquals("auto", SettingsData.normalizeNeoGeoBios("unibios"))
        val mvs = incomplete.copy(mvs = NeoGeoFirmware.Archive(1, support + "sp-u2.sp1"))
        assertEquals("mvs", mvs.variables(SettingsData.NEOGEO_BIOS_AUTO)["geolith_system_type"])
        assertEquals("us", mvs.variables(SettingsData.NEOGEO_BIOS_MVS)["geolith_region"])
        val auto = mvs.variables(SettingsData.NEOGEO_BIOS_AUTO)
        assertTrue(needsMvsBootMask("neogeo", auto))
        assertFalse(needsMvsBootMask("ps1", auto))
        assertFalse(needsMvsBootMask("neogeo", mvs.variables(SettingsData.NEOGEO_BIOS_AES)))
        for (option in listOf("geolith_settingmode", "geolith_oc", "geolith_sprlimit", "geolith_disable_adpcm_wrap")) {
            assertEquals("off", auto[option])
        }
        assertEquals("off", incomplete.variables(SettingsData.NEOGEO_BIOS_AES)["geolith_settingmode"])
    }

    @Test
    fun replacedArchiveIsReadAgainAndNestedOrEmptyEntriesAreNotUsable() {
        val root = Files.createTempDirectory("retrobit-bios-archive").toFile()
        try {
            val archive = File(root, "neogeo.zip")
            fun writeArchive(complete: Boolean) {
                ZipOutputStream(archive.outputStream()).use { zip ->
                    for (name in listOf("000-lo.lo", "SFIX.SFIX", "sm1.sm1", "sp-s2.sp1")) {
                        zip.putNextEntry(ZipEntry(if (!complete && name == "sp-s2.sp1") "inner/$name" else name))
                        if (complete || name != "sm1.sm1") zip.write(1)
                        zip.closeEntry()
                    }
                }
            }
            writeArchive(false)
            val first = NeoGeoFirmware.read(root)
            assertFalse("mvs" in first.ready)
            assertTrue("sm1.sm1" in first.missing("mvs"))
            writeArchive(true)
            val replaced = NeoGeoFirmware.read(root)
            assertTrue("mvs" in replaced.ready)
            assertEquals(setOf("mvs"), replaced.ready)
            assertEquals("eu", replaced.variables(SettingsData.NEOGEO_BIOS_AUTO)["geolith_region"])
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun bankMirroringKeepsTheOriginalAndFollowingSectionsIntact() {
        val root = Files.createTempDirectory("retrobit-fix-banks").toFile()
        try {
            val source = File(root, "synthetic.neo")
            val bank = ByteArray(0x20000) { (it % 251).toByte() }
            val tail = ByteArray(32) { (it + 10).toByte() }
            val header = NeoGeoZipConverter.buildHeader(4, bank.size, 8, 8, 0, 16, 0x263, "Synthetic")
            val original = header + ByteArray(4) + bank + tail
            source.writeBytes(original)
            val prepared = NeoGeoZipConverter.forPlayback(source, root).readBytes()
            assertTrue(source.readBytes().contentEquals(original))
            val start = 4096 + 4
            for (i in 0..3) {
                assertTrue(bank.contentEquals(prepared.copyOfRange(start + i * bank.size, start + (i + 1) * bank.size)))
            }
            assertTrue(tail.contentEquals(prepared.copyOfRange(start + bank.size * 4, prepared.size)))
            assertEquals(1, NeoGeoZipConverter.fixBanks(0x263, 0x80000))
            assertEquals(1, NeoGeoZipConverter.fixBanks(0x232, 0x20000))
            assertEquals(4, NeoGeoZipConverter.fixBanks(0x271, 0x20000))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun titleAliasesPreserveTheEditionNumber() {
        val expected = searchTitleKey("The King of Fighters 2003")
        for (text in listOf("kof 2003", "KOF2003", "king of fighter 2003")) {
            assertEquals(expected, searchTitleKey(text))
        }
        assertFalse(expected == searchTitleKey("KOF 2002"))
    }

    private companion object {
        const val FOUR_MIB = 4 * 1024 * 1024
        const val TWO_MIB = 2 * 1024 * 1024

        val CRC_TABLE: IntArray = IntArray(256) { i ->
            var c = i
            repeat(8) {
                c = if ((c and 1) != 0) (c ushr 1) xor 0xEDB88320.toInt() else (c ushr 1)
            }
            c
        }

        val TOP_BYTE_TO_INDEX: IntArray = IntArray(256).apply {
            for (i in 0 until 256) {
                this[(CRC_TABLE[i] ushr 24) and 0xFF] = i
            }
        }

        fun crc32(data: ByteArray): Int {
            val crc = CRC32()
            crc.update(data)
            return crc.value.toInt()
        }

        fun swapHalves(data: ByteArray): ByteArray {
            val out = ByteArray(data.size)
            System.arraycopy(data, TWO_MIB, out, 0, TWO_MIB)
            System.arraycopy(data, 0, out, TWO_MIB, TWO_MIB)
            return out
        }

        fun buildFourMiBWithCrc(targetCrc: Int): ByteArray {
            val buf = ByteArray(FOUR_MIB)
            val prefixCrc = CRC32().apply { update(buf, 0, FOUR_MIB - 4) }.value.toInt()
            val s4 = targetCrc xor -1
            val idx3 = TOP_BYTE_TO_INDEX[(s4 ushr 24) and 0xFF]
            val u3 = (s4 xor CRC_TABLE[idx3]) shl 8
            val idx2 = TOP_BYTE_TO_INDEX[(u3 ushr 24) and 0xFF]
            val u2 = (u3 xor CRC_TABLE[idx2]) shl 8
            val idx1 = TOP_BYTE_TO_INDEX[(u2 ushr 24) and 0xFF]
            val u1 = (u2 xor CRC_TABLE[idx1]) shl 8
            val idx0 = TOP_BYTE_TO_INDEX[(u1 ushr 24) and 0xFF]

            var s = prefixCrc xor -1
            val indices = intArrayOf(idx0, idx1, idx2, idx3)
            for (k in 0 until 4) {
                val idx = indices[k]
                buf[FOUR_MIB - 4 + k] = ((s xor idx) and 0xFF).toByte()
                s = (s ushr 8) xor CRC_TABLE[idx]
            }
            return buf
        }
    }
}
