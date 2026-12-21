package com.example.weather.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WidgetArtTest {
    @Test fun wideWidgetKeepsExistingWeatherIconIndices() {
        assertEquals(0, artIndex(0))
        assertEquals(7, artIndex(0, true))
        assertEquals(2, artIndex(3))
        assertEquals(3, artIndex(61))
        assertEquals(4, artIndex(71))
        assertEquals(6, artIndex(95))
        assertNull(artIndex(null))
    }
}
