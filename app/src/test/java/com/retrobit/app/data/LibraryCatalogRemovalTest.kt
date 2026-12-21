package com.retrobit.app.data

import com.retrobit.app.data.external.CloudRomPayload
import com.retrobit.app.data.external.CloudRoms
import com.retrobit.app.data.external.RbPackItem
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryCatalogRemovalTest {
    @Test
    fun removingCatalogSelectsOnlyMatchingCloudRows() {
        val source = "https://catalog.test/feed?collection=nes"
        val romUrl = "https://catalog.test/game.nes"
        val item = RbPackItem("rom", "nes", filename = "game.nes", url = romUrl)
        fun cloud(id: String, catalogUrl: String?) = LibraryGame(
            id, "Game", "nes", "cloud://nes/$id", fileName = item.filename,
            pendingEntry = CloudRoms.encode(CloudRomPayload(item, catalogUrl))
        )
        val games = listOf(
            cloud("same-feed", source),
            cloud("trailing-slash", "https://CATALOG.test:443/feed/?collection=nes"),
            cloud("other-query", "https://catalog.test/feed?collection=snes"),
            cloud("other-feed", "https://catalog.test/other?collection=nes"),
            cloud("standalone", null),
            LibraryGame("local", "Game", "nes", "/roms/game.nes", fileName = item.filename, coverUrl = source),
            LibraryGame("local-zip", "Game", "nes", "/roms/games.zip", pendingEntry = item.filename)
        )

        val removed = cloudGameIdsFromCatalog(games, source)
        assertEquals(listOf("same-feed", "trailing-slash"), removed)
        val remaining = games.filterNot { it.id in removed }
        assertEquals(listOf("other-query", "other-feed", "standalone", "local", "local-zip"), remaining.map { it.id })
        assertEquals(emptyList<String>(), cloudGameIdsFromCatalog(remaining, source))
    }
}
