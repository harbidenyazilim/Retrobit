package com.retrobit.app.data

import com.retrobit.app.artworkDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverRepositoryTest {
    private val cloud = LibraryGame(
        id = "cloud", title = "Example", consoleId = "gb", filePath = "cloud://gb/example",
        fileName = "Example (USA).gbc",
        pendingEntry = LibraryGame.CLOUD_ROM_PREFIX + """{"url":"https://unit.invalid/private/game.zip?token=secret"}"""
    )

    @Test fun cloudCoverIsUsableWithoutResolvingTheCatalogEntry() {
        val url = "https://unit.invalid/art/front.jpg?size=320"
        assertEquals(url, cloud.copy(coverUrl = " $url ").directCover())
        assertNull(cloud.copy(coverUrl = " ").directCover())
    }

    @Test fun cloudMatchingUsesTheRomExtensionAndNeverProbesPayloadText() {
        assertEquals("Example (USA).gbc", cloud.coverFileName())
        assertEquals(listOf("Example (USA)", "Example"), libraryCoverNames(cloud))
    }

    @Test fun localArchivesStillPreferInnerRomNames() {
        val game = cloud.copy(filePath = "content://archive", fileName = "Bundle.zip",
            pendingEntry = "Bundle.zip!/folder/Example (Europe).gbc")
        assertEquals(listOf("Example (Europe)", "Bundle", "Example"), libraryCoverNames(game))
    }

    @Test fun snesPrefersLandscapeAndNesAcceptsSquareAndPortrait() {
        assertTrue(CoverRepository.preferredCoverDimensions("snes", 256, 180))
        assertFalse(CoverRepository.preferredCoverDimensions("snes", 180, 180))
        assertFalse(CoverRepository.preferredCoverDimensions("snes", 180, 256))
        assertTrue(CoverRepository.preferredCoverDimensions("nes", 180, 256))
        assertTrue(CoverRepository.preferredCoverDimensions("nes", 180, 180))
        assertFalse(CoverRepository.preferredCoverDimensions("nes", 256, 180))
    }

    @Test fun artworkHasIndependentHostLimitsEvenOnConstrainedDevices() {
        val small = artworkDispatcher(constrained = true)
        val normal = artworkDispatcher(constrained = false)
        assertNotSame(small, normal)
        assertEquals(6, small.maxRequestsPerHost)
        assertEquals(16, small.maxRequests)
        assertEquals(12, normal.maxRequestsPerHost)
        assertEquals(48, normal.maxRequests)
    }
}
