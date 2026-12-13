package com.example.weather.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class WeatherSceneTest {
    @Test
    fun mapsAllSupportedCodes() {
        val groups = mapOf(
            WeatherScene.CLEAR to listOf(0),
            WeatherScene.PARTLY to listOf(1, 2),
            WeatherScene.CLOUDY to listOf(3),
            WeatherScene.FOG to listOf(45, 48),
            WeatherScene.DRIZZLE to listOf(51, 53, 55, 56, 57),
            WeatherScene.RAIN to listOf(61, 63, 65, 66, 67),
            WeatherScene.SHOWER to listOf(80, 81, 82),
            WeatherScene.SNOW to listOf(71, 73, 75, 77),
            WeatherScene.SNOW_SHOWER to listOf(85, 86),
            WeatherScene.STORM to listOf(95, 96, 99),
        )
        groups.forEach { (weather, codes) ->
            codes.forEach { assertEquals(weather, weatherScene(it), "code=$it") }
        }
    }

    @Test
    fun missingOrUnsupportedCodeDoesNotImplySunshine() {
        listOf(null, -1, 4, 100).forEach { assertEquals(WeatherScene.UNKNOWN, weatherScene(it)) }
    }

    @Test
    fun shaderModeOrderAndPreviewWrap() {
        val scenes = listOf(0, 1, 3, 45, 51, 61, 80, 71, 85, 95, null).map(::weatherScene)
        assertEquals(WeatherScene.entries.toList(), scenes)
        assertEquals(listOf(4, 5, 6, 9), scenes.filter { it.hasRain }.map { it.ordinal })
        assertEquals(scenes.last(), scenes.first().step(-1))
        assertEquals(scenes.first(), scenes.last().step(1))
    }

    @Test
    fun limitsShortEdgeWithoutUpscaling() {
        assertEquals(540 to 1200, bufferSize(1080, 2400))
        assertEquals(960 to 540, bufferSize(1920, 1080))
        assertEquals(360 to 720, bufferSize(360, 720))
    }
}
