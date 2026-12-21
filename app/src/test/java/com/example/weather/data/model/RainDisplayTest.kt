package com.example.weather.data.model

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RainDisplayTest {
    private val now = LocalDateTime.parse("2026-12-09T23:05")
    private val nowMillis = now.atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()

    @Test
    fun noRainHidesPanelAndRadar() {
        val display = snapshot(
            radar = RadarPrecipitation(0.0, nowMillis - 60_000),
            hourly = listOf(hour("2026-12-10T01:00", 20, 0.0)),
        ).rainDisplay(nowMillis, now)

        assertFalse(display.showPanel)
        assertFalse(display.showRadar)
        assertFalse(display.showNowcastStrip)
    }

    @Test
    fun rainLaterTodayShowsPanelButNotRadar() {
        val display = snapshot(
            radar = RadarPrecipitation(0.0, nowMillis - 60_000),
            hourly = listOf(hour("2026-12-10T06:00", 76, 0.2)),
        ).rainDisplay(nowMillis, now)

        assertTrue(display.showPanel)
        assertFalse(display.showNow)
        assertFalse(display.showRadar)
        assertEquals("2026-12-10T06:00", display.nextRain?.time)
    }

    @Test
    fun rainWithinThreeHoursShowsRadar() {
        val display = snapshot(
            radar = RadarPrecipitation(0.0, nowMillis - 60_000),
            hourly = listOf(hour("2026-12-10T01:00", 60, 0.5)),
        ).rainDisplay(nowMillis, now)

        assertTrue(display.showPanel)
        assertTrue(display.showRadar)
    }

    @Test
    fun rainingNowShowsEverything() {
        val display = snapshot(
            radar = RadarPrecipitation(5.0, nowMillis - 60_000),
            hourly = emptyList(),
        ).rainDisplay(nowMillis, now)

        assertTrue(display.showPanel)
        assertTrue(display.showNow)
        assertTrue(display.showNowcastStrip)
        assertTrue(display.showRadar)
    }

    @Test
    fun missingRadarOnADryDayHidesTheMap() {
        val display = snapshot(radar = null, hourly = listOf(hour("2026-12-10T00:00", 0, 0.0)))
            .rainDisplay(nowMillis, now, observation = null)

        assertFalse(display.showRadar)
    }

    @Test
    fun liveReadingShowsTheMapBeforeTheForecastCatchesUp() {
        val dry = snapshot(radar = null, hourly = listOf(hour("2026-12-10T00:00", 0, 0.0)))
        fun shown(echo: RadarEcho, intensity: Double?, ageMillis: Long = 60_000) = dry.rainDisplay(
            nowMillis, now, RadarObservation(nowMillis - ageMillis, echo, intensity),
        ).showRadar

        assertTrue(shown(RadarEcho.AT_POINT, 1.0))
        assertFalse(shown(RadarEcho.AT_POINT, 0.1))
        assertFalse(shown(RadarEcho.NEARBY, null))
        assertFalse(shown(RadarEcho.NOT_DETECTED, null))
        assertFalse(shown(RadarEcho.AT_POINT, 5.0, ageMillis = 60 * 60_000))
    }

    @Test
    fun overseasNeverShowsJmaRadar() {
        val display = snapshot(radar = null, hourly = listOf(hour("2026-12-10T00:00", 80, 1.0)))
            .copy(location = WeatherLocation("シドニー", -33.87, 151.21, "AU"))
            .rainDisplay(nowMillis, now)

        assertTrue(display.showPanel)
        assertFalse(display.showRadar)
    }

    private fun snapshot(radar: RadarPrecipitation?, hourly: List<HourlyWeather>) = WeatherSnapshot(
        location = WeatherLocation("東京", 35.68, 139.69, "JP"),
        current = CurrentWeather(null, weatherCode = 3, precipitationMm = 0.0, time = "2026-12-09T23:00"),
        hourly = hourly,
        daily = emptyList(),
        updatedAtMillis = 0L,
        radarPrecipitation = radar,
    )

    private fun hour(time: String, probability: Int, amount: Double) =
        HourlyWeather(time, null, probability, 61, amount)
}
