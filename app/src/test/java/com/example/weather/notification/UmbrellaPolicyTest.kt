package com.example.weather.notification

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import java.time.Instant
import java.time.ZoneId
import kotlin.test.*

class UmbrellaPolicyTest {
    private val wake = Instant.parse("2026-12-14T22:00:00Z").toEpochMilli()
    private val now = wake + 300_000L
    private val zone = ZoneId.of("Asia/Tokyo")
    private val tomorrow = wake + 86_400_000L
    private val date = "2026-12-15"

    private fun sample(code: Int?, amount: Double? = null) = WeatherSnapshot(
        location = WeatherLocation("東京", 35.68, 139.76, "JP"),
        current = CurrentWeather(temperatureC = 6.0, weatherCode = 3, precipitationMm = 0.0, time = null),
        hourly = emptyList(),
        daily = listOf(DailyWeather(date, code, 10.0, 5.0, 100, amount)),
        updatedAtMillis = now,
        timezone = zone.id,
    )

    @Test fun noClockCancelledClockAndChangedClock() {
        assertEquals(0L, UmbrellaPolicy.target(0, null, wake - 1))
        assertEquals(0L, UmbrellaPolicy.target(wake, null, wake - 1))
        assertEquals(tomorrow, UmbrellaPolicy.target(wake, tomorrow, wake - 1))
        assertEquals(wake, UmbrellaPolicy.target(0, wake, wake - 1))
        assertFalse(UmbrellaPolicy.due(0, now, null, zone))
    }

    @Test fun rolloverDoesNotCancelFiveMinuteReminder() {
        assertEquals(wake, UmbrellaPolicy.target(wake, null, wake))
        assertEquals(wake, UmbrellaPolicy.target(wake, tomorrow, now))
        assertFalse(UmbrellaPolicy.due(wake, now - 1, null, zone))
        assertTrue(UmbrellaPolicy.due(wake, now, null, zone))
        assertFalse(UmbrellaPolicy.due(wake, now, date, zone))
        assertFalse(UmbrellaPolicy.due(wake, now + 1_800_000, null, zone))
        assertEquals(tomorrow, UmbrellaPolicy.target(wake, tomorrow, now + 1_800_000))
    }

    @Test fun noFailedMissingOrDryForecastEvenWithHighProbability() {
        assertNull(UmbrellaPolicy.message(null, now))
        for (code in listOf(null, 0, 1, 2, 3, 45, 48)) {
            assertNull(UmbrellaPolicy.message(sample(code, 0.0), now))
        }
        assertNull(UmbrellaPolicy.message(sample(null, Double.NaN), now))
        assertNull(UmbrellaPolicy.message(sample(61).copy(daily = emptyList()), now))
    }

    @Test fun precipitationTypesAndAmount() {
        for (code in listOf(51, 57, 61, 63, 67, 80, 82)) {
            assertEquals("今日は雨。傘を持っていって", UmbrellaPolicy.message(sample(code), now))
        }
        for (code in listOf(71, 73, 75, 77, 85, 86)) {
            assertEquals("今日は雪。傘を持っていって", UmbrellaPolicy.message(sample(code), now))
        }
        for (code in listOf(95, 96, 99)) {
            assertEquals("今日は雷雨。傘を持っていって", UmbrellaPolicy.message(sample(code), now))
        }
        assertEquals("今日は雨。傘を持っていって", UmbrellaPolicy.message(sample(3, 0.1), now))
    }

    @Test fun hourlyOverridesDrySummaryOnlyOnSelectedLocalDate() {
        val rain = HourlyWeather("2026-12-15T17:00", 9.0, 30, 61, 0.5)
        val forecast = sample(0).copy(hourly = listOf(rain))
        assertEquals("今日は雨。傘を持っていって", UmbrellaPolicy.message(forecast, now))
        assertNull(UmbrellaPolicy.message(forecast.copy(timezone = "Europe/Berlin"), now))
        assertNull(UmbrellaPolicy.message(forecast.copy(hourly = listOf(rain.copy(time = "2026-12-16T00:00"))), now))
    }
}
