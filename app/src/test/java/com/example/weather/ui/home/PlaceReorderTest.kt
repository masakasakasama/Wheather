package com.example.weather.ui.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaceReorderTest {
    private val keys = listOf("a", "b", "c")

    // Rows 48px high with 10px gaps, below other items of the dialog.
    private val rows = listOf(
        PlaceRowBounds("a", 100, 48),
        PlaceRowBounds("b", 158, 48),
        PlaceRowBounds("c", 216, 48),
    )

    @Test
    fun movingAnItemShiftsTheOthers() {
        assertEquals(listOf("b", "c", "a"), keys.moved(0, 2))
        assertEquals(listOf("c", "a", "b"), keys.moved(2, 0))
        assertEquals(keys, keys.moved(1, 1))
        assertEquals(keys, keys.moved(0, 3))
        assertEquals(keys, keys.moved(-1, 0))
    }

    @Test
    fun draggingDownSwapsOnceTheNextCentreIsReached() {
        assertEquals(0, dropTargetIndex(keys, "a", 181f, rows))
        assertEquals(1, dropTargetIndex(keys, "a", 182f, rows))
        assertEquals(2, dropTargetIndex(keys, "a", 240f, rows))
    }

    @Test
    fun draggingUpSwapsOnceThePreviousCentreIsReached() {
        assertEquals(2, dropTargetIndex(keys, "c", 183f, rows))
        assertEquals(1, dropTargetIndex(keys, "c", 182f, rows))
        assertEquals(0, dropTargetIndex(keys, "c", 124f, rows))
    }

    @Test
    fun theFirstAndLastPlaceAreTheLimits() {
        assertEquals(0, dropTargetIndex(keys, "a", -500f, rows))
        assertEquals(2, dropTargetIndex(keys, "c", 900f, rows))
    }

    @Test
    fun rowsThatAreNotPlacesAreNeverTargets() {
        val withOthers = listOf(PlaceRowBounds("actions", 42, 48)) + rows

        assertEquals(0, dropTargetIndex(keys, "b", 0f, withOthers))
    }

    @Test
    fun aLayoutFromBeforeTheSwapDoesNotMoveTheRowBack() {
        val swapped = listOf("b", "a", "c")

        assertFalse(rowsFollowOrder(swapped, rows))
        assertEquals(1, dropTargetIndex(swapped, "a", 182f, rows))
        assertTrue(rowsFollowOrder(keys, rows))
    }
}
