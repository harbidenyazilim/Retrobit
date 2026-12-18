package com.retrobit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheatRepositoryTest {
    @get:org.junit.Rule val temp = org.junit.rules.TemporaryFolder()

    @Test fun bundledIndexMissDoesNotProbeMirrorsAndHitFetchesOneFile() = kotlinx.coroutines.runBlocking {
        val urls = mutableListOf<String>()
        val repo = CheatRepository(temp.root,
            bundledPaths = { java.io.File("src/main/assets/cheat_paths.zip").inputStream() },
            fetchText = { url ->
                urls += url
                "cheat0_desc = \"Test\"\ncheat0_code = \"1234\""
            })
        assertEquals(CheatRepository.Result.NotFound, repo.fetch("nes", "zzxxyy", "zzxxyy.nes"))
        assertEquals(0, urls.size)
        val found = repo.fetch("nes", "Super Mario Bros", "Super Mario Bros (USA).nes")
        assertEquals(true, found is CheatRepository.Result.Found)
        assertEquals(1, urls.size)
        assertEquals(true, urls.single().endsWith(".cht"))
    }

    @Test
    fun pickPrefersRomRegionAndSupportedFormat() {
        val files = listOf(
            "Nintendo - Game Boy/Super Mario Land (Japan).cht",
            "Nintendo - Game Boy/Super Mario Land (USA) (Action Replay).cht",
            "Nintendo - Game Boy/Super Mario Land (USA) (GameShark).cht",
            "Nintendo - Game Boy/Super Mario Land (Europe).cht"
        )
        val picked = CheatRepository.pick(
            files,
            listOf("Super Mario Land (USA).gb")
        )
        assertEquals("Nintendo - Game Boy/Super Mario Land (USA) (GameShark).cht", picked)
    }

    @Test fun shortTitleCanMatchExactlyWithoutProbingGuessedNames() {
        assertEquals("F1 (USA).cht", CheatRepository.pick(listOf("F1 (USA).cht"), listOf("F1.nes")))
        assertNull(CheatRepository.pick(listOf("F1 Race (USA).cht"), listOf("F1.nes")))
    }

    @Test
    fun pickReturnsNullWhenNothingMatchesWantedTitle() {
        val files = listOf(
            "Sony - PlayStation/Crash Bandicoot (USA).cht"
        )
        assertNull(CheatRepository.pick(files, listOf("Spyro the Dragon (USA).chd")))
    }

    @Test
    fun encodePathPreservesDirectorySeparatorsWhileEscapingSpaces() {
        val encoded = CheatRepository.encodePath("Sony - PlayStation/Crash Bandicoot (USA).cht")
        assertEquals("Sony%20-%20PlayStation/Crash%20Bandicoot%20%28USA%29.cht", encoded)
    }

    @Test
    fun pickHandlesBracketTagsTheInversionRomanNumeralsAndSubtitles() {
        val files = listOf(
            "Nintendo - Nintendo Entertainment System/Legend of Zelda, The (USA).cht",
            "Nintendo - Super Nintendo Entertainment System/Street Fighter II Turbo (USA).cht",
            "Nintendo - Game Boy/Pokemon - Red Version (USA, Europe).cht"
        )
        assertEquals(
            "Nintendo - Nintendo Entertainment System/Legend of Zelda, The (USA).cht",
            CheatRepository.pick(files, listOf("The Legend of Zelda (USA) [T+Tur].nes"))
        )
        assertEquals(
            "Nintendo - Super Nintendo Entertainment System/Street Fighter II Turbo (USA).cht",
            CheatRepository.pick(files, listOf("Street Fighter 2 Turbo [!].sfc"))
        )
        assertEquals(
            "Nintendo - Game Boy/Pokemon - Red Version (USA, Europe).cht",
            CheatRepository.pick(files, listOf("Pokemon Red (USA).gb"))
        )
    }
}
