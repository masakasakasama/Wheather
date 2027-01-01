package com.example.weather.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindLabelTest {
    @Test
    fun kilometresPerHourAreShownAsWholeMetresPerSecond() {
        assertEquals("5m/s", windLabel(18.0))
        assertEquals("0m/s", windLabel(0.0))
        assertEquals("--", windLabel(null))
        assertEquals("最大5m/s・突風12m/s", dayWindLabel(18.0, 43.2))
        assertEquals("最大5m/s", dayWindLabel(18.0, null))
    }

    @Test
    fun tenMetresPerSecondIsStrong() {
        assertTrue(isStrongWind(36.0))
        assertFalse(isStrongWind(32.0))
        assertFalse(isStrongWind(null))
    }
}
