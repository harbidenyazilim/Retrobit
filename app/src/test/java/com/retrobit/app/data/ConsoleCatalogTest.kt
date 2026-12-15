package com.retrobit.app.data

import com.retrobit.app.ui.player.playerPrefersLowLatencyAudio
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class ConsoleCatalogTest {
    private val activeIds = setOf(
        "nes", "genesis", "snes", "ps1", "n64", "gba", "psp", "gb", "neogeo"
    )
    private val removedIds = setOf(
        "gbc", "nds", "atari2600", "arcade", "mame", "pce", "wonderswan", "dos",
        "segacd", "sega32x", "saturn", "atari5200", "atari7800", "lynx", "jaguar", "fds",
        "virtualboy", "pokemonmini", "satellaview", "sufamiturbo", "ngp", "ngpc", "neogeocd",
        "pcecd", "supergrafx", "colecovision", "intellivision", "vectrex", "odyssey2", "channelf",
        "amiga", "c64", "vic20", "plus4", "zxspectrum", "amstradcpc", "msx", "msx2", "x68000",
        "pc98", "scummvm", "3do", "cdi"
    )

    private val androidNamespace = "http://schemas.android.com/apk/res/android"
    private val pathAttributes = setOf("path", "pathPrefix", "pathPattern", "pathAdvancedPattern", "pathSuffix")
    private val coreImportMimeTypes = setOf(
        "application/x-nes-rom", "application/x-snes-rom", "application/x-gameboy-rom",
        "application/x-gba-rom", "application/x-n64-rom", "application/x-genesis-rom",
        "application/x-psx-rom", "application/zip",
        "application/octet-stream"
    )

    @Test
    fun activeCatalogContainsExactlyNineSystems() {
        val ids = ConsoleCatalog.consoles.map { it.id }
        assertEquals(9, ids.size)
        assertEquals(activeIds, ids.toSet())
        assertEquals(ids.size, ids.toSet().size)
        assertNull(ConsoleCatalog.get(null))
        for (id in removedIds + setOf("ps2", "ps3", "pcsx2", "rpcs3", "kronos")) {
            assertNull(id, ConsoleCatalog.get(id))
        }
        ConsoleCatalog.consoles.forEach {
            assertTrue(it.name.isNotBlank())
            assertTrue(it.shortName.isNotBlank())
            assertTrue(it.year > 0)
            assertTrue(it.descEn.isNotBlank())
            assertTrue(it.descTr.isNotBlank())
            assertTrue(it.libretroSystem.orEmpty().isNotBlank())
        }
    }

    @Test
    fun consoleDescriptionsSupportAllLocalizedLanguages() {
        ConsoleCatalog.consoles.forEach { console ->
            assertTrue(console.id, console.descEs.isNotBlank())
            assertTrue(console.id, console.descPtBr.isNotBlank())
            assertTrue(console.id, console.descDe.isNotBlank())
            assertTrue(console.id, console.descFr.isNotBlank())
            assertTrue(console.id, console.descJa.isNotBlank())
            assertTrue(console.id, console.descIt.isNotBlank())
            assertEquals(console.descEn, console.localizedDescription(SettingsData.LANGUAGE_EN))
            assertEquals(console.descTr, console.localizedDescription(SettingsData.LANGUAGE_TR))
            assertEquals(console.descEs, console.localizedDescription(SettingsData.LANGUAGE_ES))
            assertEquals(console.descPtBr, console.localizedDescription(SettingsData.LANGUAGE_PT_BR))
            assertEquals(console.descDe, console.localizedDescription(SettingsData.LANGUAGE_DE))
            assertEquals(console.descFr, console.localizedDescription(SettingsData.LANGUAGE_FR))
            assertEquals(console.descJa, console.localizedDescription(SettingsData.LANGUAGE_JA))
            assertEquals(console.descIt, console.localizedDescription(SettingsData.LANGUAGE_IT))
            assertEquals(console.descEn, console.localizedDescription("ko"))
        }
    }

    @Test
    fun knownSuffixesRemainDeterministic() {
        val expected = mapOf(
            "nes" to "nes", "unf" to "nes", "unif" to "nes", "sfc" to "snes", "smc" to "snes",
            "fig" to "snes", "swc" to "snes", "n64" to "n64", "z64" to "n64", "v64" to "n64",
            "gb" to "gb", "gbc" to "gb", "gba" to "gba", "md" to "genesis",
            "gen" to "genesis", "smd" to "genesis", "68k" to "genesis",
            "sgd" to "genesis", "sms" to "genesis", "gg" to "genesis", "cso" to "psp"
        )
        expected.forEach { (extension, id) ->
            assertEquals(extension, id, ConsoleCatalog.consoleForExtension(extension)?.id)
        }
        assertEquals("gba", ConsoleCatalog.consoleForExtension(".GBA")?.id)
        assertNull(ConsoleCatalog.consoleForExtension("nds"))
        assertNull(ConsoleCatalog.consoleForExtension("a26"))
    }

    @Test
    fun isoVolumeHeadersIdentifyOnlySupportedSonyDiscs() {
        fun header(system: String): ByteArray = ByteArray(40).apply {
            this[0] = 1
            "CD001".toByteArray(Charsets.US_ASCII).copyInto(this, 1)
            this[6] = 1
            system.padEnd(32).toByteArray(Charsets.US_ASCII).copyInto(this, 8)
        }
        assertEquals("psp", ConsoleCatalog.consoleForIsoHeader(header("PSP GAME"))?.id)
        assertEquals("ps1", ConsoleCatalog.consoleForIsoHeader(header("PLAYSTATION"))?.id)
        assertNull(ConsoleCatalog.consoleForIsoHeader(header("PLAYSTATION2")))
        assertNull(ConsoleCatalog.consoleForIsoHeader(header("")))
        assertNull(ConsoleCatalog.consoleForIsoHeader(ByteArray(39)))
        assertNull(ConsoleCatalog.consoleForIsoHeader(header("PSP GAME").apply { this[0] = 2 }))
        assertNull(ConsoleCatalog.consoleForIsoHeader(header("PSP GAME").apply { this[1] = 0 }))
        assertNull(ConsoleCatalog.consoleForIsoHeader(header("PSP GAME").apply { this[6] = 0 }))
    }

    @Test
    fun sharedAndGenericSuffixesDoNotGuessAGamePlatform() {
        for (extension in listOf("rom", "bin", "img", "chd", "iso", "pbp", "zip", "dsk", "d64", "tap", "sna", "hdf", "exe")) {
            assertNull(extension, ConsoleCatalog.consoleForExtension(extension))
        }
        // Playlist/queue suffixes resolve only to PS1.
        assertEquals("ps1", ConsoleCatalog.consoleForExtension("cue")?.id)
        assertEquals("ps1", ConsoleCatalog.consoleForExtension("m3u")?.id)
        assertNull(ConsoleCatalog.consoleForExtension("rom", "arcade"))
        assertNull(ConsoleCatalog.consoleForExtension("img", "dos"))
        assertNull(ConsoleCatalog.consoleForExtension("unknown", "nes"))
    }

    @Test
    fun validHintsWinAndUnsupportedHintsNeverFallThrough() {
        ConsoleCatalog.consoles.forEach { console ->
            console.extensions.forEach { extension ->
                assertTrue("${console.id}:$extension", ConsoleCatalog.acceptsExtension(console.id, extension))
                assertEquals(console.id, ConsoleCatalog.consoleForExtension(extension, console.id)?.id)
            }
        }
        for (id in removedIds + setOf("ps2", "unknown")) {
            for (extension in ConsoleCatalog.allExtensions) {
                assertFalse("$id:$extension", ConsoleCatalog.acceptsExtension(id, extension))
                assertNull("$id:$extension", ConsoleCatalog.consoleForExtension(extension, id))
            }
        }
        assertEquals("gba", ConsoleCatalog.consoleForExtension("gba", "ps1")?.id)
        assertNull(ConsoleCatalog.consoleForExtension("iso", "nes"))
        assertNull(ConsoleCatalog.consoleForExtension("rom", "ps1"))
        assertFalse(ConsoleCatalog.acceptsExtension("genesis", "32x"))
    }

    @Test
    fun binRequiresAnExplicitValidHint() {
        assertNull(ConsoleCatalog.consoleForExtension("bin"))
        assertNull(ConsoleCatalog.consoleForExtension("bin", "atari2600"))
        assertNull(ConsoleCatalog.consoleForExtension("bin", "atari5200"))
        assertFalse(ConsoleCatalog.acceptsExtension("atari2600", "a26"))
        assertFalse(ConsoleCatalog.acceptsExtension("atari2600", "bin"))
        assertEquals("genesis", ConsoleCatalog.consoleForExtension("bin", "genesis")?.id)
        assertEquals("ps1", ConsoleCatalog.consoleForExtension("bin", "ps1")?.id)
    }

    @Test
    fun activeDiscsUseValidatedHints() {
        assertEquals(setOf("ps1", "psp"), ConsoleCatalog.discConsoleIds)
        for (id in listOf("ps1")) {
            assertEquals(id, id, ConsoleCatalog.consoleForExtension("cue", id)?.id)
            assertEquals(id, id, ConsoleCatalog.consoleForExtension("chd", id)?.id)
        }
        assertEquals("psp", ConsoleCatalog.consoleForExtension("chd", "psp")?.id)
        assertEquals("psp", ConsoleCatalog.consoleForExtension("pbp", "psp")?.id)
        assertEquals("ps1", ConsoleCatalog.consoleForExtension("pbp", "ps1")?.id)
        assertNull(ConsoleCatalog.consoleForExtension("cue", "sms"))
        assertNull(ConsoleCatalog.consoleForExtension("gdi", "psp"))
        assertNull(ConsoleCatalog.consoleForExtension("zip"))
        assertNull(ConsoleCatalog.consoleForExtension("zip", "arcade"))
    }

    @Test
    fun activeAliasesAndSimpleFolderDecorationsAreRecognized() {
        val expected = mapOf(
            "ROMS/Famicom/game.nes" to "nes",
            "ROMS/Super Famicom/game.sfc" to "snes",
            "ROMS/Nintendo - Nintendo 64/game.z64" to "n64",
            "ROMS/Nintendo - Game Boy Advance/game.gba" to "gba",
            "ROMS/Nintendo Game Boy/game.gb" to "gb",
            "ROMS/Nintendo Game Boy Color/game.gbc" to "gb",
            "ROMS/Gameboy Color/game.gbc" to "gb",
            "ROMS/Sony - PlayStation Portable/game.iso" to "psp",
            "ROMS/Sony - PlayStation/game.cue" to "ps1",
            "ROMS/Sega - Mega Drive - Genesis/game.md" to "genesis",
            "ROMS/Sega Mega Drive/game.bin" to "genesis",
            "ROMS/Sega - Master System - Mark III/game.sms" to "genesis",
            "ROMS/Master System/game.bin" to "genesis",
            "ROMS/Sega Game Gear/game.gg" to "genesis",
            "ROMS/GameGear/game.bin" to "genesis",
            "ROMS/GBA Games/game.gba" to "gba",
            "ROMS/Games PS1/game.cue" to "ps1",
            "rom set/Nintendo NES/roms/Lunar Pool (U).nes" to "nes",
            "rom set/Sega Mega Drive (Sega Genesis)/roms/Gargoyles (4) [!].bin" to "genesis",
            "ROMS/Neo Geo/Metal Slug.neo" to "neogeo",
            "ROMS/SNK Neo Geo/kof98.neo" to "neogeo"
        )
        expected.forEach { (path, id) -> assertEquals(path, id, ConsoleCatalog.consoleHint(path)) }
        assertNull(ConsoleCatalog.consoleHint("ROMS/Nintendo DS/game.nds"))
        assertNull(ConsoleCatalog.consoleHint("ROMS/Atari - 2600/game.bin"))
        assertNull(ConsoleCatalog.consoleHint("ROMS/Atari 2600 Games/game.bin"))
        ConsoleCatalog.consoles.forEach { console ->
            assertEquals(console.id, ConsoleCatalog.consoleHint("ROMS/${console.id}/game.bin"))
            assertEquals(console.id, ConsoleCatalog.consoleHint("ROMS/${console.libretroSystem}/game.bin"))
        }
        assertNull(ConsoleCatalog.consoleHint("C:\\ROMS\\ATARI_2600\\game.bin"))
        assertEquals("gba", ConsoleCatalog.consoleHint("ROMS/GB/GBA/game.gba"))
        assertEquals("gb", ConsoleCatalog.consoleHint("ROMS/GBA/Game Boy Games/game.gba"))
        assertEquals("gba", ConsoleCatalog.consoleHint("ROMS/NES/GBA Games/game.gba"))
    }

    @Test
    fun filenamesBroadManufacturersAndUnsupportedSiblingsAreNotHints() {
        for (path in listOf(
            "Sega/game.bin", "Sega Games/game.bin", "Sony/game.img", "Atari/game.rom",
            "gameboy.bin", "Sega Saturn.chd", "ROMS/mypspbackup/game.iso",
            "ROMS/PlayStation 2/game.iso", "ROMS/Sony PlayStation 3 Games/game.iso",
            "ROMS/PS Vita/game.bin", "ROMS/unknown/game.rom",
            "ROMS/Sega Mega Drive Sega CD Games/game.bin",
            "ROMS/Genesis/Sega CD/game.bin", "ROMS/PS1/PlayStation 2/game.iso",
            "ROMS/Genesis/segacd/game.bin", "ROMS/PS1/playstation2/game.iso",
            "ROMS/Unknown Disc/game.gdi",
            "ROMS/NES/Famicom Disk System/game.bin", "ROMS/SNES/Satellaview/game.sfc",
            "ROMS/SNES/sufamiturbo/game.sfc", "ROMS/Atari2600/atari7800/game.bin",
            "ROMS/Atari2600/Atari 7800/game.bin",
            "ROMS/Arcade Games/game.zip", "ROMS/SEGA/game.bin",
            "ROMS/FinalBurn Neo/game.zip", "ROMS/Philips CD-i/game.chd"
        )) assertNull(path, ConsoleCatalog.consoleHint(path))
        (removedIds - "gbc").forEach { id ->
            assertNull(id, ConsoleCatalog.consoleHint("ROMS/$id/game.bin"))
        }
        // The merged card keeps recognizing old Color folders.
        assertEquals("gb", ConsoleCatalog.consoleHint("ROMS/gbc/game.bin"))
        assertNull(ConsoleCatalog.consoleHint(null))
        assertNull(ConsoleCatalog.consoleHint(""))
    }

    @Test
    fun aliasAndExtensionMatchingDoesNotDependOnTurkishLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("genesis", ConsoleCatalog.consoleHint("ROMS/SEGA MEGA DRIVE/game.MD"))
            assertNull(ConsoleCatalog.consoleHint("ROMS/NINTENDO DS/game.NDS"))
            assertNull(ConsoleCatalog.consoleHint("ROMS/ATARI 2600/game.BIN"))
            assertNull(ConsoleCatalog.consoleForExtension("A26"))
            assertNull(ConsoleCatalog.consoleHint("ROMS/PHILIPS CD-I/game.CHD"))
            assertNull(ConsoleCatalog.consoleForExtension("MIN"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun cartridgeSetIsDerivedAndExcludesTracksArchivesAndPrograms() {
        val excluded = ConsoleCatalog.discExtensions + ConsoleCatalog.archiveExtensions +
            ConsoleCatalog.programExtensions + ConsoleCatalog.genericExtensions
        assertEquals(ConsoleCatalog.allExtensions - excluded, ConsoleCatalog.cartridgeExtensions)
        assertEquals(setOf(
            "nes", "unf", "unif", "sfc", "smc", "fig", "swc", "n64", "z64", "v64",
            "gb", "gbc", "gba", "md", "sms", "gg", "sg", "gen", "smd", "68k", "sgd", "neo"
        ), ConsoleCatalog.cartridgeExtensions)
        assertTrue(ConsoleCatalog.cartridgeExtensions.intersect(excluded).isEmpty())
        for (extension in listOf("adz", "hdz", "lha", "gz", "d6z", "rp9")) {
            assertFalse(extension, extension in ConsoleCatalog.allExtensions)
        }
    }

    @Test
    fun supportedSystemsRouteToTheirBundledCores() {
        val expected = mapOf(
            "nes" to "fceumm", "snes" to "bsnes_mercury_performance_openipl", "n64" to "mupen64plus_next_gles3",
            "gb" to "gambatte", "gba" to "mgba",
            "genesis" to "blastem", "ps1" to "pcsx_rearmed", "psp" to "ppsspp",
            "neogeo" to "geolith"
        )
        assertEquals(expected.keys, CoreManager.CORES.map { it.consoleId }.toSet())
        assertEquals("gambatte", CoreManager.coreFor("gb", "Pokemon.gbc")?.coreName)
        ConsoleCatalog.consoles.forEach { console ->
            assertEquals(console.id, expected[console.id], CoreManager.coreFor(console.id)?.coreName)
            assertEquals(console.id, console.cores.toSet(),
                CoreManager.CORES.filter { it.consoleId == console.id }.map { it.coreName }.toSet())
        }
        CoreManager.CORES.forEach {
            assertTrue(it.displayName.isNotBlank())
            assertTrue(it.author.isNotBlank())
        }
        for (id in removedIds + setOf("ps2", "ps3", "unknown")) assertNull(id, CoreManager.coreFor(id))
        assertNull(CoreManager.coreFor(null))
    }

    @Test
    fun segaCardPicksCoreByRomExtension() {
        for (name in listOf("Alex Kidd.sms", "Shinobi.GG", "/data/roms/Columns.gg")) {
            assertEquals(name, "gearsystem", CoreManager.coreFor("genesis", name)?.coreName)
        }
        for (name in listOf("Sonic.md", "Sonic.bin", "Sonic.gen", "Sonic.smd", "Sonic", null)) {
            assertEquals(name.toString(), "blastem", CoreManager.coreFor("genesis", name)?.coreName)
        }
        assertEquals("fceumm", CoreManager.coreFor("nes", "game.gg")?.coreName)
    }

    @Test
    fun gbaUsesBufferedAudioWithoutChangingOtherSystemsDevicePolicy() {
        for (constrained in listOf(false, true)) {
            assertFalse(playerPrefersLowLatencyAudio("gba", constrained))
            for (consoleId in activeIds - "gba") {
                assertEquals(consoleId, !constrained, playerPrefersLowLatencyAudio(consoleId, constrained))
            }
        }
    }

    @Test
    fun snesRoutesToTheBundledOpenIplCore() {
        val snes = requireNotNull(ConsoleCatalog.get("snes"))
        assertEquals(listOf("sfc", "smc", "fig", "swc"), snes.extensions)
        assertEquals(listOf("bsnes_mercury_performance_openipl"), snes.cores)
        for (extension in snes.extensions) {
            assertEquals("snes", ConsoleCatalog.consoleForExtension(extension)?.id)
            assertEquals("bsnes_mercury_performance_openipl", CoreManager.coreFor("snes", "Game.$extension")?.coreName)
        }
    }

    @Test
    fun pspRoutesToTheRestoredBundledCore() {
        val psp = requireNotNull(ConsoleCatalog.get("psp"))
        assertEquals(listOf("iso", "cso", "pbp", "chd"), psp.extensions)
        assertEquals(listOf("ppsspp"), psp.cores)
        for (extension in psp.extensions) {
            assertTrue(ConsoleCatalog.acceptsExtension("psp", extension))
            assertEquals("ppsspp", CoreManager.coreFor("psp", "Game.$extension")?.coreName)
        }
        assertEquals("psp", ConsoleCatalog.consoleForExtension("cso")?.id)
    }

    @Test
    fun bundledCoresHaveNoPlatformSpecificInputVariables() {
        CoreManager.CORES.forEach { core ->
            assertTrue(core.coreName, core.variables.keys.none { it.contains("input", ignoreCase = true) })
        }
        assertNull(CoreManager.coreFor("nds", "Game.nds"))
        assertNull(CoreManager.coreFor("atari2600", "Game.a26"))
    }

    @Test
    fun segaCardPicksThumbnailRepositoryByExtension() {
        assertEquals("Sega_-_Mega_Drive_-_Genesis", ConsoleCatalog.thumbnailSystem("genesis", "Sonic.md"))
        assertEquals("Sega_-_Mega_Drive_-_Genesis", ConsoleCatalog.thumbnailSystem("genesis", "Sonic.bin"))
        assertEquals("Sega_-_Master_System_-_Mark_III", ConsoleCatalog.thumbnailSystem("genesis", "Alex Kidd.SMS"))
        assertEquals("Sega_-_Game_Gear", ConsoleCatalog.thumbnailSystem("genesis", "Shinobi.gg"))
        assertEquals(ConsoleCatalog.get("nes")?.libretroSystem, ConsoleCatalog.thumbnailSystem("nes", "game.gg"))
    }

    @Test
    fun gbCardPicksThumbnailRepositoryByExtension() {
        assertEquals("Nintendo_-_Game_Boy", ConsoleCatalog.thumbnailSystem("gb", "Tetris.gb"))
        assertEquals("Nintendo_-_Game_Boy_Color", ConsoleCatalog.thumbnailSystem("gb", "Pokemon.gbc"))
    }

    @Test
    fun removedOnlySuffixesCannotBecomeImportCandidates() {
        for (extension in listOf(
            "32x", "fds", "a26", "nds", "a52", "a78", "lnx", "j64",
            "vb", "min", "ngp", "ngc", "pce", "sgx", "col", "int", "vec", "chf", "adf",
            "tzx", "cpr", "mx1", "mx2", "dim", "hdi", "bs", "st", "d64", "dsk", "tap",
            "com", "prg", "uae", "scummvm", "adz", "hdz", "lha", "gz", "d6z", "rp9",
            "gdi", "cdi", "mdx"
        )) {
            assertFalse(extension, extension in ConsoleCatalog.allExtensions)
            assertNull(extension, ConsoleCatalog.consoleForExtension(extension))
            activeIds.forEach { id -> assertFalse("$id:$extension", ConsoleCatalog.acceptsExtension(id, extension)) }
        }
    }

    @Test
    fun viewExtensionFiltersCoverExactlyImportableSuffixesInEveryCase() {
        val extensions = (ConsoleCatalog.allExtensions - setOf("cue", "m3u")) + ConsoleCatalog.archiveExtensions
        val expectedSuffixes = extensions.flatMap { extension ->
            casePermutations(extension).map { ".$it" }
        }.toSet()
        val expectedPatterns = extensions.flatMap { extension ->
            setOf(".*\\\\.$extension", ".*\\\\.${extension.uppercase(Locale.ROOT)}")
        }.toSet()
        val allPathFilters = mainActivityFilters().filter {
            "android.intent.action.VIEW" in it.androidValues("action", "name") && it.hasPathRestrictions()
        }
        val rbpackFilters = allPathFilters.filter {
            it.androidValues("data", "pathSuffix") == setOf(".rbpack", ".RBPACK")
        }
        assertEquals(2, rbpackFilters.size)
        val filters = allPathFilters - rbpackFilters.toSet()
        assertEquals(2, filters.size)
        assertEquals(setOf(emptySet<String>(), setOf("*/*")), filters.map {
            it.androidValues("data", "mimeType")
        }.toSet())
        filters.forEach { filter ->
            assertEquals(setOf("android.intent.action.VIEW"), filter.androidValues("action", "name"))
            assertEquals(setOf("android.intent.category.DEFAULT"), filter.androidValues("category", "name"))
            assertEquals(setOf("content", "file"), filter.androidValues("data", "scheme"))
            assertEquals(setOf("*"), filter.androidValues("data", "host"))
            assertEquals(expectedSuffixes, filter.androidValues("data", "pathSuffix"))
            assertEquals(expectedPatterns, filter.androidValues("data", "pathPattern"))
            val data = filter.children("data")
            assertEquals(expectedSuffixes.size, data.count { it.hasAttributeNS(androidNamespace, "pathSuffix") })
            assertEquals(expectedPatterns.size, data.count { it.hasAttributeNS(androidNamespace, "pathPattern") })
            for (attribute in pathAttributes - setOf("pathSuffix", "pathPattern") + setOf("port")) {
                assertTrue(attribute, filter.androidValues("data", attribute).isEmpty())
            }
        }
    }

    @Test
    fun viewMimeAliasesStaySpecificAndWildcardMimeRequiresExtensionRestrictions() {
        val expectedMimeTypes = coreImportMimeTypes + setOf(
            "application/x-gb-rom", "application/x-gameboy-color-rom", "application/x-gbc-rom",
            "application/x-megadrive-rom", "application/x-md-rom", "application/x-sms-rom",
            "application/x-gamegear-rom", "application/x-gg-rom",
            "application/x-iso9660-image", "application/x-chd",
            "application/x-cso", "application/x-pbp", "application/x-zip-compressed",
            "application/x-7z-compressed"
        )
        val viewFilters = mainActivityFilters().filter {
            "android.intent.action.VIEW" in it.androidValues("action", "name")
        }
        assertEquals(8, viewFilters.size)
        val deepLinkFilters = viewFilters.filter { it.androidValues("data", "scheme") == setOf("retrobit") }
        assertEquals(1, deepLinkFilters.size)
        assertEquals(setOf("import", "catalog"), deepLinkFilters.single().androidValues("data", "host"))
        val rbpackMimeFilters = viewFilters.filter {
            it.androidValues("data", "mimeType") == setOf("application/vnd.retrobit.pack+json")
        }
        assertEquals(1, rbpackMimeFilters.size)
        val mimeFilters = viewFilters.filterNot {
            it.hasPathRestrictions() || it in deepLinkFilters || it in rbpackMimeFilters
        }
        assertEquals(2, mimeFilters.size)
        assertEquals(setOf(setOf("content"), setOf("file")), mimeFilters.map {
            it.androidValues("data", "scheme")
        }.toSet())
        mimeFilters.forEach { filter ->
            assertEquals(expectedMimeTypes, filter.androidValues("data", "mimeType"))
            assertEquals(setOf("android.intent.action.VIEW"), filter.androidValues("action", "name"))
            assertEquals(setOf("android.intent.category.DEFAULT"), filter.androidValues("category", "name"))
            assertTrue(filter.androidValues("data", "host").isEmpty())
        }
        viewFilters.forEach { filter ->
            val wildcardTypes = filter.androidValues("data", "mimeType").filter { '*' in it }.toSet()
            if (wildcardTypes.isNotEmpty()) {
                assertEquals(setOf("*/*"), wildcardTypes)
                assertTrue(filter.hasPathRestrictions())
            }
            filter.children("data").forEach { data ->
                assertEquals(1, (0 until data.attributes.length).count {
                    data.attributes.item(it).namespaceURI == androidNamespace
                })
            }
        }
    }

    @Test
    fun launcherAndShareImportFiltersRemainUnchanged() {
        val filters = mainActivityFilters()
        val launcher = filters.single { "android.intent.action.MAIN" in it.androidValues("action", "name") }
        assertEquals(setOf("android.intent.action.MAIN"), launcher.androidValues("action", "name"))
        assertEquals(setOf("android.intent.category.LAUNCHER", "android.intent.category.LEANBACK_LAUNCHER"),
            launcher.androidValues("category", "name"))
        assertTrue(launcher.children("data").isEmpty())
        for (action in setOf("android.intent.action.SEND", "android.intent.action.SEND_MULTIPLE")) {
            val filter = filters.single { action in it.androidValues("action", "name") }
            assertEquals(setOf(action), filter.androidValues("action", "name"))
            assertEquals(setOf("android.intent.category.DEFAULT"), filter.androidValues("category", "name"))
            assertEquals(coreImportMimeTypes, filter.androidValues("data", "mimeType"))
            assertTrue(filter.androidValues("data", "scheme").isEmpty())
            assertTrue(filter.androidValues("data", "host").isEmpty())
            assertFalse(filter.hasPathRestrictions())
        }
    }

    @Test
    fun appNameIsRetrobitInEnglishTurkishAndSpanish() {
        val base = readMainXml("res/values/strings.xml").children("string").single {
            it.getAttribute("name") == "app_name"
        }
        assertEquals("Retrobit", base.textContent)
        assertEquals("false", base.getAttribute("translatable"))
        // Build types override the label ("Retrobit Test" for test builds), so locales
        // must not declare app_name at all.
        for (directory in listOf("values-tr", "values-es")) {
            val localized = readMainXml("res/$directory/strings.xml").children("string")
                .map { it.getAttribute("name") }
            assertFalse(directory, localized.contains("app_name"))
        }
        assertEquals("@string/app_name", readMainXml("AndroidManifest.xml").children("application").single()
            .getAttributeNS(androidNamespace, "label"))
    }

    private fun readMainXml(path: String): Element = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(File("src/main/$path")).documentElement

    private fun Element.children(tag: String): List<Element> = (0 until childNodes.length).mapNotNull {
        (childNodes.item(it) as? Element)?.takeIf { element -> element.tagName == tag }
    }

    private fun Element.androidValues(tag: String, attribute: String): Set<String> = children(tag)
        .map { it.getAttributeNS(androidNamespace, attribute) }.filter { it.isNotEmpty() }.toSet()

    private fun Element.hasPathRestrictions(): Boolean = children("data").any { data ->
        pathAttributes.any { data.hasAttributeNS(androidNamespace, it) }
    }

    private fun mainActivityFilters(): List<Element> = readMainXml("AndroidManifest.xml")
        .children("application").single().children("activity").single {
            it.getAttributeNS(androidNamespace, "name") == ".MainActivity"
        }.children("intent-filter")

    private fun casePermutations(value: String): Set<String> = value.fold(setOf("")) { prefixes, character ->
        prefixes.flatMap { prefix ->
            setOf(character.lowercaseChar(), character.uppercaseChar()).map { "$prefix$it" }
        }.toSet()
    }
}
