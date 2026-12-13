package com.example.weather.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class GlobeWeatherTest {
    @Test
    fun mapsAllSupportedCodes() {
        val groups = mapOf(
            GlobeWeather.CLEAR to listOf(0),
            GlobeWeather.PARTLY to listOf(1, 2),
            GlobeWeather.CLOUDY to listOf(3),
            GlobeWeather.FOG to listOf(45, 48),
            GlobeWeather.DRIZZLE to listOf(51, 53, 55, 56, 57),
            GlobeWeather.RAIN to listOf(61, 63, 65, 66, 67),
            GlobeWeather.SHOWER to listOf(80, 81, 82),
            GlobeWeather.SNOW to listOf(71, 73, 75, 77),
            GlobeWeather.SNOW_SHOWER to listOf(85, 86),
            GlobeWeather.STORM to listOf(95, 96, 99),
        )
        groups.forEach { (weather, codes) ->
            codes.forEach { assertEquals(weather, globeWeather(it), "code=$it") }
        }
    }

    @Test
    fun missingOrUnsupportedCodeDoesNotImplySunshine() {
        listOf(null, -1, 4, 100).forEach { assertEquals(GlobeWeather.UNKNOWN, globeWeather(it)) }
    }
}
