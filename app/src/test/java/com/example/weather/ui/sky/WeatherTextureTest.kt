package com.example.weather.ui.sky

import kotlin.test.Test
import kotlin.test.assertEquals

class WeatherTextureTest {
    @Test
    fun limitsShortEdgeWithoutUpscaling() {
        assertEquals(540 to 1200, bufferSize(1080, 2400))
        assertEquals(960 to 540, bufferSize(1920, 1080))
        assertEquals(360 to 720, bufferSize(360, 720))
    }
}
