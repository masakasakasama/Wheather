package com.example.weather.ui

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecentSnapshotsTest {
    private val tokyo = WeatherLocation("東京", 35.69, 139.69, "JP")
    private val osaka = WeatherLocation("大阪", 34.69, 135.50, "JP")
    private val sapporo = WeatherLocation("札幌", 43.06, 141.35, "JP")

    @Test
    fun aNewerForecastOfTheSamePlaceReplacesTheOldOne() {
        val recent = RecentSnapshots(limit = 2)
        recent.remember(snapshot(tokyo, 1L))
        recent.remember(snapshot(osaka, 2L))
        recent.remember(snapshot(tokyo, 3L))

        assertEquals(3L, recent.latestFor(tokyo)?.updatedAtMillis)
        // Replacing did not use up a second slot.
        assertEquals(2L, recent.latestFor(osaka)?.updatedAtMillis)
    }

    @Test
    fun theLimitDropsTheOldestPlace() {
        val recent = RecentSnapshots(limit = 2)
        recent.remember(snapshot(tokyo, 1L))
        recent.remember(snapshot(osaka, 2L))
        recent.remember(snapshot(sapporo, 3L))

        assertNull(recent.latestFor(tokyo))
        assertEquals(2L, recent.latestFor(osaka)?.updatedAtMillis)
        assertEquals(3L, recent.latestFor(sapporo)?.updatedAtMillis)
    }

    @Test
    fun anUnknownPlaceHasNoForecast() {
        assertNull(RecentSnapshots(limit = 2).latestFor(tokyo))
    }

    private fun snapshot(location: WeatherLocation, updatedAt: Long) = WeatherSnapshot(
        location = location,
        current = CurrentWeather(null, weatherCode = null, precipitationMm = null, time = null),
        hourly = emptyList(),
        daily = emptyList(),
        updatedAtMillis = updatedAt,
    )
}
