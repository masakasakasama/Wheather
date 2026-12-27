package com.example.weather.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class JapanForecastMergeTest {
    private val location = WeatherLocation("東京", 35.68, 139.76, "JP")

    private fun snapshot(
        current: CurrentWeather = CurrentWeather(20.0, weatherCode = 1, precipitationMm = 0.0, time = null),
        hourly: List<HourlyWeather> = emptyList(),
        daily: List<DailyWeather> = emptyList(),
        updatedAtMillis: Long = 1_000L,
    ) = WeatherSnapshot(
        location = location,
        current = current,
        hourly = hourly,
        daily = daily,
        updatedAtMillis = updatedAtMillis,
        timezone = "Asia/Tokyo",
    )

    private fun hour(time: String, temperature: Double?, probability: Int?) =
        HourlyWeather(time, temperature, probability, 1, 0.0)

    @Test
    fun jmaValuesWinAndBestMatchFillsTheGaps() {
        val jma = snapshot(
            current = CurrentWeather(21.0, weatherCode = null, precipitationMm = 0.0, time = null),
            hourly = listOf(hour("2026-08-01T10:00", 22.0, null)),
        )
        val bestMatch = snapshot(
            current = CurrentWeather(25.0, weatherCode = 3, precipitationMm = 0.0, time = null),
            hourly = listOf(hour("2026-08-01T10:00", 28.0, 40)),
            updatedAtMillis = 2_000L,
        )

        val merged = mergeJapanForecast(jma, bestMatch)

        assertEquals(21.0, merged.current.temperatureC)
        assertEquals(3, merged.current.weatherCode)
        assertEquals(22.0, merged.hourly.single().temperatureC)
        assertEquals(40, merged.hourly.single().precipitationProbability)
        assertEquals(2_000L, merged.updatedAtMillis)
    }

    @Test
    fun daysAndHoursOnlyBestMatchHasAreKeptInOrder() {
        val jma = snapshot(
            hourly = listOf(hour("2026-08-01T11:00", 22.0, 10)),
            daily = listOf(DailyWeather("2026-08-02", 1, 30.0, 20.0, 10)),
        )
        val bestMatch = snapshot(
            hourly = listOf(hour("2026-08-01T10:00", 21.0, 10)),
            daily = listOf(
                DailyWeather("2026-08-03", 2, 31.0, 21.0, 20),
                DailyWeather("2026-08-01", 3, 29.0, 19.0, 30),
            ),
        )

        val merged = mergeJapanForecast(jma, bestMatch)

        assertEquals(listOf("2026-08-01T10:00", "2026-08-01T11:00"), merged.hourly.map { it.time })
        assertEquals(listOf("2026-08-01", "2026-08-02", "2026-08-03"), merged.daily.map { it.date })
    }

    @Test
    fun withoutBestMatchTheJmaForecastIsUsedAsItIs() {
        val jma = snapshot(hourly = listOf(hour("2026-08-01T10:00", 22.0, null)))

        assertSame(jma, mergeJapanForecast(jma, null))
    }
}
