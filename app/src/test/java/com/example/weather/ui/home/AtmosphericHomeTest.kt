package com.example.weather.ui.home

import com.example.weather.ui.sky.nightAt
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AtmosphericHomeTest {
    @Test
    fun usesLocalSunriseAndSunsetBoundaries() {
        fun night(time: String) = nightAt(LocalTime.parse(time), "2026-12-13T06:42", "2026-12-13T16:29")
        assertTrue(night("06:41"))
        assertFalse(night("06:42"))
        assertFalse(night("16:28"))
        assertTrue(night("16:29"))
        assertTrue(nightAt(LocalTime.MIDNIGHT, null, null))
        assertFalse(nightAt(LocalTime.NOON, "", "invalid"))
    }

    @Test
    fun hourlyStripFitsWholeColumnsAcrossWidthsAndFontScales() {
        for (width in listOf(268, 307, 720, 1027, 1440)) {
            for (minimum in listOf(52, 108, 163, 320)) {
                val cell = hourlyCellPixels(width, minimum)
                val count = (width / minimum).coerceAtLeast(1)
                assertEquals(count, width / cell)
                assertTrue(width - cell * count in 0 until count)
            }
        }
    }
}
