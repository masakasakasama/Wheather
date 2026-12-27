package com.example.weather.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ForecastPeriodsTest {
    // Open-Meteo: the 13:00 sample describes the rain that fell from 12:00 to 13:00.
    private val hours = listOf(
        HourlyWeather("2026-12-27T12:00", 4.0, 10, 3, 0.0, humidityPercent = 80),
        HourlyWeather("2026-12-27T13:00", 5.0, 93, 61, 1.0, humidityPercent = 90),
        HourlyWeather("2026-12-27T14:00", 6.0, 5, 2, 0.0, humidityPercent = 70),
    )

    @Test
    fun rainMovesToTheHourItFallsIn() {
        val (noon, one) = hours.toPeriodStart()

        assertEquals(1.0, noon.precipitationMm)
        assertEquals(93, noon.precipitationProbability)
        assertEquals(61, noon.weatherCode)
        assertEquals(0.0, one.precipitationMm)
        assertEquals(5, one.precipitationProbability)
        assertEquals(2, one.weatherCode)
        assertEquals(listOf(4.0, 5.0, 6.0), hours.toPeriodStart().map { it.temperatureC })
        assertEquals(listOf(80, 90, 70), hours.toPeriodStart().map { it.humidityPercent })
    }

    @Test
    fun lastHourHasNoPeriodData() {
        val last = hours.toPeriodStart().last()
        assertNull(last.precipitationMm)
        assertNull(last.precipitationProbability)
        assertEquals(2, last.weatherCode)

        assertNull(hours.take(2).toPeriodStart().last().weatherCode)
    }

    @Test
    fun minutelyDropsTheLastSample() {
        val minutes = listOf(
            MinutelyWeather("2026-12-27T12:00", 4.0, 10, 3, 0.0),
            MinutelyWeather("2026-12-27T12:15", 4.5, 90, 61, 0.3),
        ).toPeriodStart()

        assertEquals(listOf(MinutelyWeather("2026-12-27T12:00", 4.0, 90, 61, 0.3)), minutes)
    }
}
