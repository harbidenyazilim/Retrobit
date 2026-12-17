package com.retrobit.app.data

import com.retrobit.app.data.CheatRepository.CheatEntry
import com.retrobit.app.data.CheatRepository.CheatPack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArcadunePhase1DataTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun constrainedCoreDefaultsPreserveAccuracyAndHonorValidatedOverrides() {
        val manager = manager()
        val n64 = manager.runtimeInitVariables("n64", constrained = true)
        assertEquals("320x240", n64["mupen64plus-43screensize"])
        assertEquals("dynamic_recompiler", n64["mupen64plus-cpucore"])
        assertEquals("standard", n64["mupen64plus-BilinearMode"])
        assertEquals("False", n64["mupen64plus-HybridFilter"])
        assertEquals("True", n64["mupen64plus-FrameDuping"])
        assertEquals("True", n64["mupen64plus-EnableFBEmulation"])
        assertEquals("True", n64["mupen64plus-EnableLODEmulation"])
        val specs = CoreManager.exposedOptionsFor("n64", constrained = true)
        for (spec in specs.filter { it.key in n64 }) {
            assertEquals(n64[spec.key], spec.defaultValue)
        }
        assertEquals("3point", manager.runtimeInitVariables("n64")["mupen64plus-BilinearMode"])
        val settings = SettingsData(consoleCoreOptions = mapOf(
            "n64" to mapOf("mupen64plus-43screensize" to "640x480"),
            "psp" to mapOf("ppsspp_cpu_core" to "IR JIT", "ppsspp_internal_resolution" to "960x544")
        ))
        assertEquals("640x480", manager.runtimeInitVariables("n64", settings, constrained = true)["mupen64plus-43screensize"])
        val psp = manager.runtimeInitVariables("psp", settings, constrained = true,
            performanceMode = GamePerformancePolicy.PERFORMANCE,
            userOptions = mapOf("ppsspp_internal_resolution" to "1440x816", "ppsspp_texture_scaling_level" to "invalid"))
        assertEquals("IR JIT", psp["ppsspp_cpu_core"])
        assertEquals("1440x816", psp["ppsspp_internal_resolution"])
        assertEquals("disabled", psp["ppsspp_texture_scaling_level"])
        assertEquals("1", psp["ppsspp_frameskip"])
        val ps1 = manager.runtimeInitVariables("ps1", constrained = true)
        assertEquals("auto", ps1["pcsx_rearmed_gpu_slow_llists"])
        assertEquals("disabled", ps1["pcsx_rearmed_exception_emulation"])
        assertEquals("enabled", ps1["pcsx_rearmed_icache_emulation"])
        assertEquals("disabled", ps1["pcsx_rearmed_nosmccheck"])
        assertEquals("disabled", ps1["pcsx_rearmed_frameskip_type"])
        assertEquals("gaussian", ps1["pcsx_rearmed_spu_interpolation"])
        val x86 = manager.runtimeInitVariables("ps1", constrained = true, armDynarec = false)
        assertFalse(x86.containsKey("pcsx_rearmed_nosmccheck"))
        assertEquals("auto", x86["pcsx_rearmed_gpu_slow_llists"])
        assertEquals("enabled", manager.runtimeInitVariables("ps1")["pcsx_rearmed_gpu_slow_llists"])
        assertEquals("0", manager.runtimeInitVariables("gba")["mgba_frameskip"])
        assertEquals("96", manager.runtimeInitVariables("neogeo")["geolith_sprlimit"])
    }

    private fun manager() = CoreManager(folder.root, folder.root) { error("Unexpected asset request") }

    @Test fun gbaHookFilterRecognizesDescriptionsAndPlaintextRecords() {
        val cheats = CheatRepository(folder.root)
        for (name in listOf("(M)", "Master Code (USA)", "Enable Code", "Must Be On")) {
            val entry = CheatEntry(0, name, "12345678")
            assertTrue(cheats.isMasterOrHookCode("gba", entry))
            assertFalse(cheats.isMasterOrHookCode("gb", entry))
        }
        for (code in listOf("00001234+0007", "10001234 0007", "12345678 001DC0DE",
            "F1234567 00000000", "C4001234 00000000", "DEADFACE 12345678")) {
            assertTrue(code, cheats.isMasterOrHookCode("gba", CheatEntry(0, "Setup", code)))
        }
        assertFalse(cheats.isMasterOrHookCode("gba", CheatEntry(0, "Master sword", "82001234+0001")))
    }

    @Test fun disableTwinRunsOnceAfterActiveCodesWithContiguousCoreSlots() {
        val cheats = CheatRepository(folder.root)
        val off = CheatEntry(9, "Extra lives [Enable]", "ABC")
        val on = CheatEntry(15, "Other", " DEF + GHI ", true)
        for (desc in listOf("Extra lives [Disable]", "(Disable) Extra lives")) {
            val undo = CheatEntry(1, desc, "UNDO")
            val pack = CheatPack("", "", listOf(off, undo, on))
            assertEquals(undo, cheats.findDisableTwin(pack, off))
            assertEquals(listOf(0 to "DEF", 1 to "GHI", 2 to "UNDO"), cheats.activeCodesToApply("nes", pack, off))
            val enabled = pack.copy(entries = listOf(on, undo.copy(enabled = true)))
            assertEquals(3, cheats.activeCodesToApply("nes", enabled, off).size)
        }
        val hook = CheatEntry(0, "Must be on", "12345678", true)
        assertTrue(cheats.activeCodesToApply("gba", CheatPack("", "", listOf(hook))).isEmpty())
        assertEquals(listOf("A+B"), cheats.splitCodeForCore("gba", "A+B"))
        assertTrue(cheats.splitCodeForCore("nes", "X".repeat(256)).isEmpty())
    }

    @Test fun recoveryOnlyDisablesMarkedGameAndSurvivesRepositoryRecreation() = runBlocking {
        val cheats = CheatRepository(folder.root)
        val pack = CheatPack("source", "file", listOf(CheatEntry(4, "Lives", "AB", true)))
        cheats.store("first", pack)
        cheats.store("second", pack)
        cheats.markApplying("first")
        cheats.markSessionActive("second")
        val restarted = CheatRepository(folder.root)
        assertFalse(restarted.checkCrashAndDisableCheats("unrelated"))
        assertTrue(restarted.checkCrashAndDisableCheats("first"))
        assertFalse(restarted.load("first")!!.entries.single().enabled)
        assertEquals(pack, restarted.load("second"))
        assertTrue(restarted.checkCrashAndDisableCheats("second"))
        assertFalse(restarted.checkCrashAndDisableCheats("first"))
        assertFalse(restarted.checkCrashAndDisableCheats("second"))
        cheats.store("first", pack)
        cheats.markApplying("first")
        cheats.clearApplying()
        cheats.markSessionActive("first")
        cheats.clearSessionActive()
        assertFalse(restarted.checkCrashAndDisableCheats("first"))
        assertEquals(pack, restarted.load("first"))
    }

    @Test fun sramReadDistinguishesAbsentEmptyReadableAndUnreadable() {
        val file = File(folder.root, "test.srm")
        assertSame(SramReadResult.Missing, SaveBackupManager.readSramSafely(file))
        for (bytes in listOf(byteArrayOf(), byteArrayOf(0, -1, 42))) {
            file.writeBytes(bytes)
            assertArrayEquals(bytes, (SaveBackupManager.readSramSafely(file) as SramReadResult.Loaded).bytes)
        }
        val failure = SaveBackupManager.readSramSafely(folder.newFolder("directory.srm")) as SramReadResult.ReadError
        assertTrue(failure.cause is IOException)
    }

    @Test fun sramBackupKeepsLastNonemptyCopy() {
        val saves = folder.newFolder("saves")
        val sram = File(saves, "game.srm")
        val backup = File(folder.root, "saves-previous/game.srm")
        SaveBackupManager.backupSramBeforeOverwrite(saves, sram)
        assertFalse(backup.exists())
        for (text in listOf("first", "second", "")) {
            sram.writeText(text)
            SaveBackupManager.backupSramBeforeOverwrite(saves, sram)
            assertEquals(text.ifEmpty { "second" }, backup.readText())
        }
    }

    private fun archive(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((name, value) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(value.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test fun singleGameImportValidatesBeforePublishingAndPreservesOtherGames() {
        val saves = folder.newFolder("saves")
        val sram = File(saves, "game.srm")
        val rtc = File(saves, "game.rtc")
        val other = File(saves, "other.srm").apply { writeText("untouched") }
        assertTrue(SaveBackupManager.importSave(saves, "game", "raw".byteInputStream()))
        val pair = archive("save.srm" to "paired", "save.rtc" to "clock")
        assertTrue(SaveBackupManager.importSave(saves, "game", pair.inputStream()))
        for (bad in listOf(archive("save.srm" to "partial", "save.rtc" to ""),
            archive("save.srm" to "partial", "../save.rtc" to "outside"))) {
            assertFalse(SaveBackupManager.importSave(saves, "game", bad.inputStream()))
        }
        for (bytes in listOf(byteArrayOf(), ByteArray(16 * 1024 * 1024 + 1))) {
            assertThrows(IOException::class.java) { SaveBackupManager.importSave(saves, "game", bytes.inputStream()) }
        }
        assertEquals("paired", sram.readText())
        assertEquals("clock", rtc.readText())
        assertEquals("untouched", other.readText())
        assertEquals("raw", File(folder.root, "saves-previous/game.srm").readText())
    }

    @Test fun multiDiscPbpUsesUnsignedPsarOffsetAndExactMagic() {
        val header = ByteBuffer.allocate(0x158).order(ByteOrder.LITTLE_ENDIAN)
        header.put(byteArrayOf(0, 80, 66, 80))
        header.putInt(0x24, 0x140)
        val file = folder.newFile("game.pbp")
        fun matches(): Boolean {
            file.writeBytes(header.array())
            return RomHeaderReader.isMultiDiscPbp(file)
        }
        header.position(0x140)
        header.put("PSISOIMG".toByteArray())
        assertFalse(matches())
        header.position(0x140)
        header.put("PSTITLEIMG".toByteArray())
        assertTrue(matches())
        header.putInt(0x24, -1)
        assertFalse(matches())
        header.putInt(0x24, 0x140)
        header.put(0, 1.toByte())
        assertFalse(matches())
        file.writeBytes(byteArrayOf(0, 80, 66, 80))
        assertFalse(RomHeaderReader.isMultiDiscPbp(file))
    }

    @Test fun stripsOnlyTrailingDiscDesignations() {
        for (title in listOf("Saga (Disc 1 of 3)", "Saga Disc 2 of 3", "Saga (Disk 3)")) {
            assertEquals("Saga", RomHeaderReader.stripMisleadingDiscSuffix(title))
        }
        assertEquals("Discworld (USA)", RomHeaderReader.stripMisleadingDiscSuffix("Discworld (USA)"))
        assertEquals("Disk 1 of 2 Remix", RomHeaderReader.stripMisleadingDiscSuffix("Disk 1 of 2 Remix"))
    }

    @Test fun optionsRespectGpuDimensionsAndConsoleSpeedLimits() {
        assertEquals(6, CoreManager.maxFastForwardSpeed("n64"))
        assertEquals(4, CoreManager.maxFastForwardSpeed("psp"))
        for (id in listOf("nes", "gb", "gba", "ps1")) assertEquals(8, CoreManager.maxFastForwardSpeed(id))
        val psp = CoreManager.exposedOptionsFor("psp", 1024).associateBy { it.key }
        assertEquals(listOf("480x272", "960x544"), psp.getValue("ppsspp_internal_resolution").values)
        assertEquals(listOf("disabled", "2x"), psp.getValue("ppsspp_texture_scaling_level").values)
        assertTrue(psp.getValue("ppsspp_cpu_core").restartRequired)
        val n64 = CoreManager.exposedOptionsFor("n64", 320).single { it.key.endsWith("43screensize") }
        assertEquals(listOf("320x240"), n64.values)
        assertEquals("320x240", n64.defaultValue)
        assertEquals(GpuLimits.SAFE_SIZE, GpuLimits.maxTextureSize())
    }

    @Test fun runtimeOptionsKeepSafetyDefaultsAndValidateOverrides() {
        val manager = manager()
        assertEquals("none", manager.runtimeInitVariables("ps1")["pcsx_rearmed_memcard2"])
        assertEquals("enabled", manager.runtimeInitVariables("psp")["ppsspp_frame_duplication"])
        assertEquals("GB - Pocket", manager.runtimeInitVariables("gb")["gambatte_gb_internal_palette"])
        assertEquals("disabled", manager.runtimeInitVariables("gba", smoothSound = false)["mgba_audio_low_pass_filter"])
        val gba = manager.runtimeInitVariables("gba", userOptions = mapOf(
            "mgba_solar_sensor_level" to "7", "mgba_audio_low_pass_range" to "100", "other" to "1"))
        assertEquals("7", gba["mgba_solar_sensor_level"])
        assertEquals("60", gba["mgba_audio_low_pass_range"])
        assertFalse(gba.containsKey("other"))
    }

    @Test fun ps1BiosModeMatchesTheCaseSensitiveCoreOption() {
        val manager = manager()
        assertEquals("auto", manager.runtimeInitVariables("ps1")["pcsx_rearmed_bios"])
        assertEquals("auto", SettingsData.normalizePs1Bios("unknown"))
        val settings = SettingsData(ps1BiosMode = SettingsData.PS1_BIOS_HLE)
        assertEquals("HLE", manager.runtimeInitVariables("ps1", settings)["pcsx_rearmed_bios"])
    }

    @Test fun biosChecklistUpdatesAfterDeletionAndRejectsTraversal() {
        val manager = manager()
        manager.systemDirectory.mkdir()
        val bios = File(manager.systemDirectory, "gba_bios.bin").apply { writeText("test fixture") }
        val outside = folder.newFile("outside.bin")
        assertEquals(BiosStatus("gba", bios.name, false, true), manager.biosChecklist().single { it.fileName == bios.name })
        assertTrue(manager.biosChecklist().single { it.fileName == "neogeo.zip" }.required)
        for (name in listOf("../outside.bin", "..\\outside.bin", outside.absolutePath, ".", "..", "", "nested/gba_bios.bin")) {
            assertFalse(manager.deleteBios(name))
        }
        assertTrue(outside.isFile)
        assertTrue(manager.deleteBios(bios.name))
        assertFalse(manager.biosChecklist().single { it.fileName == bios.name }.installed)
        assertFalse(manager.deleteBios(bios.name))
    }
}
