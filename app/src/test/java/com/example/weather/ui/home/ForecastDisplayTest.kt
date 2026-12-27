package com.example.weather.ui.home

import com.example.weather.ui.sky.artIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ForecastDisplayTest {
    @Test fun previewUsesNativeZoomAndRejectsMissingCenter() {
        assertEquals(10, PREVIEW_RADAR_ZOOM)
        for (zoom in listOf(6, 8, 10)) {
            assertNull(validateRadar(zoom, true, 9))
            assertNotNull(validateRadar(zoom, false, 8))
            assertNotNull(validateRadar(zoom, false, 0))
        }
        assertNotNull(validateRadar(9, true, 9))
    }

    @Test fun dayNightAndPrecipitation() {
        assertEquals(0, artIndex(0))
        assertEquals(7, artIndex(0, true))
        assertEquals(2, artIndex(3))
        assertEquals(3, artIndex(61))
        assertEquals(4, artIndex(71))
        assertEquals(6, artIndex(95))
        assertNull(artIndex(null))
    }
}
