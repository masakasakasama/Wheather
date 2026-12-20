package com.example.weather.widget

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastZoneId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SquareForecastDayTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val berlin = ZoneId.of("Europe/Berlin")
    private val hours = listOf(
        hour("2026-12-20T06:00", 2.0, 100, 61),
        hour("2026-12-20T21:00", 3.0, 90, 61),
        hour("2026-12-21T00:00", 8.0, 15, 0),
        hour("2026-12-21T11:00", 10.0, 0, 1),
        hour("2026-12-21T12:00", 12.0, 65, 71),
        hour("2026-12-21T23:00", 7.0, 80, 71),
        hour("2026-12-22T00:00", -40.0, 100, 95),
    )

    @Test fun beforeSixKeepsTodayAtSixUsesTomorrowAndMidnightOnlyChangesLabel() {
        val before = day("2026-12-20T08:59:59Z")
        assertEquals("今日 12/20", before.dateLabel)
        assertFalse(before.tomorrow)
        assertEquals("2°", before.halves.first().range)

        val expected = listOf(HalfDay("午前", "晴れ", "8–10°", "15%"), HalfDay("午後", "雪", "7–12°", "80%"))
        for (at in listOf("2026-12-20T09:00:00Z", "2026-12-20T11:59:00Z", "2026-12-20T14:59:59Z")) {
            val evening = day(at)
            assertTrue(evening.tomorrow, at)
            assertEquals("明日 12/21", evening.dateLabel, at)
            assertEquals(LocalDate.of(2026, 12, 21), evening.date, at)
            assertEquals(expected, evening.halves, at)
        }

        val midnight = day("2026-12-20T15:00:00Z")
        assertEquals("今日 12/21", midnight.dateLabel)
        assertEquals(expected, midnight.halves)
    }

    @Test fun noTomorrowNeverReusesTodayAndPartialDataStaysPartial() {
        val at = Instant.parse("2026-12-20T12:00:00Z")
        val invalid = hour("2026-12-21T99:00", -40.0, 100, 95)
        val absent = squareForecastDay(hours.take(2) + invalid, tokyo, at)
        assertEquals("明日 12/21", absent.dateLabel)
        assertEquals(listOf(
            HalfDay("午前", "予報なし", "–", "–"), HalfDay("午後", "予報なし", "–", "–"),
        ), absent.halves)

        val partial = squareForecastDay(hours.take(3), tokyo, at)
        assertEquals(HalfDay("午前", "晴れ", "8°", "15%"), partial.halves.first())
        assertEquals(absent.halves.last(), partial.halves.last())
    }

    @Test fun currentAndBaseCanUseDifferentForecastTimezonesAndInvalidZoneUsesTokyo() {
        val now = Instant.parse("2026-12-20T11:59:00Z")
        assertEquals("明日 12/21", squareForecastDay(hours, tokyo, now).dateLabel)
        assertEquals("今日 12/20", squareForecastDay(hours, berlin, now).dateLabel)
        val invalidTimezone = WeatherSnapshot(
            location = WeatherLocation(name = "東京", latitude = 35.7, longitude = 139.7),
            current = CurrentWeather(null, weatherCode = null, precipitationMm = null, time = null),
            hourly = hours,
            daily = emptyList(),
            updatedAtMillis = 0,
            timezone = "not/a-timezone",
        )
        assertEquals(tokyo, invalidTimezone.forecastZoneId())
        assertEquals("明日 12/21", squareForecastDay(hours, invalidTimezone.forecastZoneId(), now).dateLabel)
    }

    @Test fun nextRefreshUsesEarliestBoundariesAndLocalDaylightSaving() {
        assertNull(nextSquareWidgetBoundary(Instant.EPOCH, emptyList()))
        assertEquals(Instant.parse("2026-12-20T09:00:00Z"), nextSquareWidgetBoundary(
            Instant.parse("2026-12-20T08:59:59Z"), listOf(berlin, tokyo),
        ))
        assertEquals(Instant.parse("2026-12-20T15:00:00Z"), nextSquareWidgetBoundary(
            Instant.parse("2026-12-20T09:00:00Z"), listOf(berlin, tokyo),
        ))
        assertEquals(Instant.parse("2026-12-20T17:00:00Z"), nextSquareWidgetBoundary(
            Instant.parse("2026-12-20T15:00:00Z"), listOf(berlin, tokyo),
        ))
        assertEquals(Instant.parse("2027-03-28T16:00:00Z"), nextSquareWidgetBoundary(
            Instant.parse("2027-03-27T23:00:00Z"), listOf(berlin),
        ))
    }

    @Test fun crossesMonthAndYearInForecastLocalCalendar() {
        assertEquals("明日 1/1", day("2026-12-31T09:00:00Z").dateLabel)
        assertEquals("今日 1/1", day("2026-12-31T15:00:00Z").dateLabel)
    }

    private fun day(utc: String) = squareForecastDay(hours, tokyo, Instant.parse(utc))

    private fun hour(at: String, temp: Double, chance: Int, code: Int) =
        HourlyWeather(at, temp, chance, code, null)
}
