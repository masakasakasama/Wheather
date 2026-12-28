package com.example.weather.notification

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.enforcePrecipitationConsistency
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    @Test fun rainThatEndedBeforeTheAlarmDoesNotTrigger() {
        // Alarm 07:00 JST, alert 07:05: rain at 03:00 is over, the rest of the day is dry.
        val early = HourlyWeather("2026-12-15T03:00", 7.0, 80, 61, 1.2)
        val later = (7..23).map { HourlyWeather("2026-12-15T%02d:00".format(it), 9.0, 10, 3, 0.0) }
        val forecast = sample(61, 1.2).copy(hourly = listOf(early) + later)
        assertNull(UmbrellaPolicy.message(forecast, now))
        // Rain in the current hour (07:00-08:00) still counts.
        val wetNow = forecast.copy(hourly = listOf(early, later[0].copy(weatherCode = 61, precipitationMm = 0.4)) + later.drop(1))
        assertEquals("今日は雨。傘を持っていって", UmbrellaPolicy.message(wetNow, now))
    }

    @Test fun rainCodesWithoutAnyRainGiveNoMessage() {
        val hours = (7..23).map { HourlyWeather("2026-12-15T%02d:00".format(it), 9.0, 60, 61, 0.0) }
        val dry = sample(61, 0.0).copy(hourly = hours)
        assertNull(UmbrellaPolicy.message(dry.enforcePrecipitationConsistency(), now))
        val wet = dry.copy(hourly = hours.dropLast(1) + hours.last().copy(precipitationMm = 0.3))
        assertEquals("今日は雨。傘を持っていって", UmbrellaPolicy.message(wet.enforcePrecipitationConsistency(), now))
    }

    @Test fun usesDeviceLocationWhenKnown() {
        val selected = WeatherLocation("シドニー", -33.87, 151.21, "AU")
        val device = WeatherLocation("現在地", 35.66, 139.70)
        val tokyo = WeatherLocation("東京", 35.68, 139.76, "JP")
        assertEquals(device, UmbrellaPolicy.place(listOf(tokyo, device, selected), selected))
        assertEquals(selected, UmbrellaPolicy.place(listOf(tokyo, selected), selected))
    }
}
