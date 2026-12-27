package com.example.weather.ui.home

import kotlin.test.Test
import kotlin.test.assertEquals

class HourlyAmountTest {
    @Test fun distinguishMissingDryTraceAndRain() {
        assertEquals("--", hourlyAmountLabel(null))
        assertEquals("--", hourlyAmountLabel(Double.NaN))
        assertEquals("0mm", hourlyAmountLabel(0.0))
        assertEquals("<0.1mm", hourlyAmountLabel(0.04))
        assertEquals("0.1mm", hourlyAmountLabel(0.1))
        assertEquals("1.2mm", hourlyAmountLabel(1.2))
        assertEquals("12.3mm", hourlyAmountLabel(12.3))
    }
}
