package com.example.weather.data.model

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RainRadarVisibilityTest {
    private val now = LocalDateTime.parse("2026-12-09T23:05")
    private val nowMillis = now.atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()

    @Test
    fun noRainHidesRadar() {
        val shown = snapshot(
            radar = RadarPrecipitation(0.0, nowMillis - 60_000),
            hourly = listOf(hour("2026-12-10T01:00", 20, 0.0)),
        ).showsRainRadar(nowMillis, now)

        assertFalse(shown)
    }

    @Test
    fun rainLaterTodayDoesNotShowRadar() {
        val later = snapshot(
            radar = RadarPrecipitation(0.0, nowMillis - 60_000),
            hourly = listOf(hour("2026-12-10T06:00", 76, 0.2)),
        )

        assertFalse(later.showsRainRadar(nowMillis, now))
        assertEquals(
            "2026-12-10T06:00",
            later.nextExpectedPrecipitation(maxHours = 24, now = now, nowMillis = nowMillis)?.time,
        )
    }

    @Test
    fun rainWithinThreeHoursShowsRadar() {
        val shown = snapshot(
            radar = RadarPrecipitation(0.0, nowMillis - 60_000),
            hourly = listOf(hour("2026-12-10T01:00", 60, 0.5)),
        ).showsRainRadar(nowMillis, now)

        assertTrue(shown)
    }

    @Test
    fun rainingNowShowsRadar() {
        val shown = snapshot(
            radar = RadarPrecipitation(5.0, nowMillis - 60_000),
            hourly = emptyList(),
        ).showsRainRadar(nowMillis, now)

        assertTrue(shown)
    }

    @Test
    fun missingRadarOnADryDayHidesTheMap() {
        val shown = snapshot(radar = null, hourly = listOf(hour("2026-12-10T00:00", 0, 0.0)))
            .showsRainRadar(nowMillis, now, observation = null)

        assertFalse(shown)
    }

    @Test
    fun liveReadingShowsTheMapBeforeTheForecastCatchesUp() {
        val dry = snapshot(radar = null, hourly = listOf(hour("2026-12-10T00:00", 0, 0.0)))
        fun shown(echo: RadarEcho, intensity: Double?, ageMillis: Long = 60_000) = dry.showsRainRadar(
            nowMillis, now, RadarObservation(nowMillis - ageMillis, echo, intensity),
        )

        assertTrue(shown(RadarEcho.AT_POINT, 1.0))
        assertFalse(shown(RadarEcho.AT_POINT, 0.1))
        assertFalse(shown(RadarEcho.NEARBY, null))
        assertFalse(shown(RadarEcho.NOT_DETECTED, null))
        assertFalse(shown(RadarEcho.AT_POINT, 5.0, ageMillis = 60 * 60_000))
    }

    @Test
    fun overseasNeverShowsJmaRadar() {
        val shown = snapshot(radar = null, hourly = listOf(hour("2026-12-10T00:00", 80, 1.0)))
            .copy(location = WeatherLocation("シドニー", -33.87, 151.21, "AU"))
            .showsRainRadar(nowMillis, now)

        assertFalse(shown)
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
