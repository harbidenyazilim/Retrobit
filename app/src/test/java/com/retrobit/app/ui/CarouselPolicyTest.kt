package com.retrobit.app.ui

import com.retrobit.app.ui.screens.GAME_CORNER_ID
import com.retrobit.app.ui.screens.carouselDestinationIds
import com.retrobit.app.ui.screens.carouselSelectionIndex
import com.retrobit.app.ui.screens.carouselWrappedIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselPolicyTest {
    @Test
    fun gameCornerIsAlwaysFirstAndExactlyOnce() {
        assertEquals(listOf(GAME_CORNER_ID), carouselDestinationIds(emptyList()))
        assertEquals(listOf(GAME_CORNER_ID, "nes", "snes"),
            carouselDestinationIds(listOf("nes", GAME_CORNER_ID, "snes", GAME_CORNER_ID, "nes")))
    }

    @Test
    fun hidingGameCornerRemovesItWithoutChangingConsoleOrder() {
        assertEquals(listOf("nes", "snes"),
            carouselDestinationIds(listOf("nes", GAME_CORNER_ID, "snes", "nes"), showGameCorner = false))
        assertTrue(carouselDestinationIds(emptyList(), showGameCorner = false).isEmpty())
    }

    @Test
    fun sortingAndHideEmptyKeepGameCornerSelectedOnReturn() {
        for (consoles in listOf(listOf("nes", "snes"), listOf("snes", "nes"), listOf("snes"), emptyList())) {
            val ids = carouselDestinationIds(consoles)
            assertEquals(GAME_CORNER_ID, ids[carouselSelectionIndex(ids, GAME_CORNER_ID)])
            assertEquals(0, carouselSelectionIndex(ids, GAME_CORNER_ID))
        }
    }

    @Test
    fun visibleConsoleSelectionSurvivesGameCornerVisibilityAndSorting() {
        for (ids in listOf(
            carouselDestinationIds(listOf("nes", "snes")),
            carouselDestinationIds(listOf("snes", "nes")),
            carouselDestinationIds(listOf("snes", "nes"), showGameCorner = false)
        )) {
            assertEquals("nes", ids[carouselSelectionIndex(ids, "nes")])
        }
    }

    @Test
    fun loopingIncludesGameCornerAndWrapsInBothDirections() {
        val ids = carouselDestinationIds(listOf("nes", "snes"))
        assertEquals("snes", ids[carouselWrappedIndex(-1, ids.size)])
        assertEquals(GAME_CORNER_ID, ids[carouselWrappedIndex(ids.size, ids.size)])
        assertEquals("snes", ids[carouselWrappedIndex(-4, ids.size)])
        assertEquals(0, carouselWrappedIndex(1, carouselDestinationIds(emptyList()).size))
        assertEquals(0, carouselSelectionIndex(ids, "deleted"))
    }
}
