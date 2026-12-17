package com.retrobit.app.ui.components

import com.retrobit.app.data.LibraryGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameListRowTest {
    @Test
    fun usesCatalogRegionBeforeRomTagsAndFallsBackForUnknownValues() {
        val game = game(fileName = "Game (USA).nes", title = "Game (Japan)")
        assertEquals("EU", game.regionBadge(" Europe "))
        assertEquals("DE", game.regionBadge("de"))
        assertEquals("USA", game.regionBadge("unknown"))
        assertEquals("JP", game.copy(fileName = "Game.nes").regionBadge())
    }

    @Test
    fun readsArchiveEntriesAndRecognizesRegionTagsAmongOtherMetadata() {
        assertEquals("WORLD", game(fileName = "Game (World) (Rev 1).nes").regionBadge())
        assertEquals("JP/USA", game(fileName = "Game (Japan, USA).nes").regionBadge())
        val archived = game(fileName = "Collection (Europe).zip").copy(pendingEntry = "nes/Game (TR).nes")
        assertEquals("TR", archived.regionBadge())
        assertNull(game(fileName = "Game (Fr,De) (Disc 2) [!].nes").regionBadge())
    }

    @Test
    fun readsOnlyCompleteLanguageGroupsAndKeepsTheReleaseRegion() {
        val game = game(
            fileName = "Game (TR) (USA) (En, Fr,De,Es,It) (Rev A) (v1.1) [Ko].nes",
            title = "Game (En) (Ja,Pt,Ru,Zh,Ko,Nl,Sv,Pl) (Europe, Fr)"
        )
        assertEquals("USA", game.regionBadge())
        assertEquals(listOf("tr", "en", "fr", "de", "es", "it", "ja", "pt", "ru", "zh", "ko", "nl", "sv", "pl"), game.romLanguages())
        assertEquals(emptyList<String>(), game("Game (USA) (Europe) (Japan) (World) (Rev A) (v1.1).nes").romLanguages())
    }

    @Test
    fun keepsCloudAtTheTrailingEdgeAndUsesOneRegionSlot() {
        val cloud = game(fileName = "Game (USA).nes").copy(pendingEntry = LibraryGame.CLOUD_ROM_PREFIX)
        assertEquals(
            listOf(GameListBadge.FAVORITE, GameListBadge.MULTIPLAYER, GameListBadge.REGION, GameListBadge.CLOUD),
            cloud.gameListBadges(favorite = true, multiplayer = true, regionLabel = "USA")
        )
        assertEquals(
            listOf(GameListBadge.FAVORITE, GameListBadge.MULTIPLAYER, GameListBadge.TURKISH_FLAG, GameListBadge.CLOUD),
            cloud.copy(title = "Game (TR)").gameListBadges(favorite = true, multiplayer = true, regionLabel = "USA")
        )
        assertEquals(listOf(GameListBadge.CLOUD), cloud.gameListBadges(false, false, null))
        assertEquals(emptyList<GameListBadge>(), game("Game.nes").gameListBadges(false, false, null))
    }

    private fun game(fileName: String, title: String = "Game") = LibraryGame(
        id = "game",
        title = title,
        consoleId = "nes",
        filePath = "/roms/$fileName",
        fileName = fileName
    )
}
