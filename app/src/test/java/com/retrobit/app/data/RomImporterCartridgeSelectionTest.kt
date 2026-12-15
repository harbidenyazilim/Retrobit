package com.retrobit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale

class RomImporterCartridgeSelectionTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test fun keepsEveryCartridgeInsteadOfOnlyTheLargestMember() {
        val entries = listOf(
            ArchiveEntry("ROMS/GBA/alpha.gba", 8),
            ArchiveEntry("ROMS/GBA/beta.gba", 64),
            ArchiveEntry("ROMS/NES/gamma.nes", 32),
            ArchiveEntry("ROMS/GBA/readme.txt", 1)
        )

        assertEquals(
            listOf("ROMS/GBA/alpha.gba", "ROMS/GBA/beta.gba", "ROMS/NES/gamma.nes"),
            cartridgeArchiveEntries(entries, null).map { it.name }
        )
    }

    @Test fun genericBinRequiresAValidConsoleHintAndRemovedConsolesNeverMatch() {
        val entries = listOf(
            ArchiveEntry("ROMS/game.bin", 16),
            ArchiveEntry("ROMS/nds/game.nds", 16),
            ArchiveEntry("ROMS/atari/game.a26", 16)
        )

        assertEquals(emptyList<ArchiveEntry>(), cartridgeArchiveEntries(entries, null))
        assertEquals(
            listOf("ROMS/game.bin"),
            cartridgeArchiveEntries(entries, "genesis").map { it.name }
        )
        assertEquals(emptyList<ArchiveEntry>(), cartridgeArchiveEntries(entries, "nds"))
        assertEquals(emptyList<ArchiveEntry>(), cartridgeArchiveEntries(entries, "atari2600"))
    }

    @Test fun turkishLocaleDoesNotBreakUppercaseRomExtensions() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))
        try {
            val entries = listOf(
                ArchiveEntry("ROMS/SNES/pilot.FIG", 16),
                ArchiveEntry("ROMS/NES/chip.UNIF", 16),
                ArchiveEntry("ROMS/GENESIS/sonic.BIN", 16)
            )
            assertEquals(
                listOf("ROMS/SNES/pilot.FIG", "ROMS/NES/chip.UNIF", "ROMS/GENESIS/sonic.BIN"),
                cartridgeArchiveEntries(entries, null).map { it.name }
            )
            assertEquals("ps1", ConsoleCatalog.consoleForExtension("ISO", "ps1")?.id)
            assertEquals("ps1", ConsoleCatalog.consoleForExtension("IMG", "ps1")?.id)
            assertEquals("ps1", ConsoleCatalog.consoleForExtension("CUE", "ps1")?.id)
            assertEquals("psp", ConsoleCatalog.consoleForExtension("ISO", "psp")?.id)
            assertEquals("genesis", ConsoleCatalog.consoleForExtension("BIN", "genesis")?.id)

            val track = File(temp.root, "TRACK01.BIN").apply { writeBytes(ByteArray(32)) }
            val cue = File(temp.root, "DISC.CUE").apply { writeText("FILE \"TRACK01.BIN\" BINARY\n") }
            val size = romSizeOnDisk(cue.absolutePath)
            assertTrue(size >= cue.length() + track.length())
        } finally {
            Locale.setDefault(previous)
        }
    }
}
