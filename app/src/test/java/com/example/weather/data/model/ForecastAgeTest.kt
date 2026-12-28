package com.example.weather.data.model

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ForecastAgeTest {
    private val minute = 60_000L
    private val fetched = millis("2026-12-20T09:00")

    private val snapshot = WeatherSnapshot(
        location = WeatherLocation("テスト", 35.0, 139.0),
        current = CurrentWeather(
            temperatureC = 4.5,
            apparentTemperatureC = 2.0,
            humidityPercent = 90,
            weatherCode = 0,
            precipitationMm = 0.0,
            windSpeedKmh = 3.0,
            windDirectionDeg = 10,
            pressureHpa = 1013.0,
            time = "2026-12-20T09:00",
            modelTemperatureC = 4.0,
        ),
        hourly = listOf(
            HourlyWeather("2026-12-20T09:00", 4.0, 0, 0, 0.0),
            HourlyWeather("2026-12-20T12:00", 9.0, 70, 61, 1.2, 60, 18.0, 180),
            HourlyWeather("2026-12-21T01:00", -1.0, 80, 71, 0.5),
        ),
        daily = listOf(
            DailyWeather("2026-12-20", 0, 9.0, 1.0, 10),
            DailyWeather("2026-12-21", 0, 7.0, -2.0, 10),
        ),
        updatedAtMillis = fetched,
    )

    @Test
    fun staleFromFifteenMinutes() {
        assertFalse(snapshot.isStale(fetched + 15 * minute - 1))
        assertTrue(snapshot.isStale(fetched + 15 * minute))
    }

    @Test
    fun underAnHourNothingChanges() {
        assertSame(snapshot, snapshot.agedTo(fetched + 60 * minute - 1))
    }

    @Test
    fun threeHoursOnTheCurrentValuesAreTheForecastForThatHour() {
        val aged = snapshot.agedTo(millis("2026-12-20T12:10"))

        assertEquals(
            CurrentWeather(
                temperatureC = 9.0,
                humidityPercent = 60,
                weatherCode = 61,
                precipitationMm = 1.2,
                windSpeedKmh = 18.0,
                windDirectionDeg = 180,
                time = "2026-12-20T12:00",
            ),
            aged.current,
        )
        assertEquals(fetched, aged.updatedAtMillis)
        assertEquals(61, aged.currentCondition(millis("2026-12-20T12:10")).weatherCode)
    }

    @Test
    fun afterMidnightTodayIsTheNewDay() {
        val aged = snapshot.agedTo(millis("2026-12-21T01:30"))
        val today = aged.today(LocalDateTime.parse("2026-12-21T01:30").toLocalDate())

        assertEquals("2026-12-21", today?.date)
        assertEquals(73, today?.weatherCode)
        assertEquals(80, today?.maxPrecipitationProbability)
        assertEquals(listOf("2026-12-21T01:00"), aged.hourly.map { it.time })
    }

    @Test
    fun withoutTheCurrentHourThereAreNoCurrentValues() {
        val aged = snapshot.agedTo(millis("2026-12-20T15:00"))

        assertEquals(CurrentWeather(null, weatherCode = null, precipitationMm = null, time = null), aged.current)
        assertNull(aged.currentCondition(millis("2026-12-20T15:00")).weatherCode)
    }

    private fun millis(local: String) =
        LocalDateTime.parse(local).atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()
}
