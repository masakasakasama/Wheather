package com.example.weather.data.model

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CurrentConditionTest {
    private val now = LocalDateTime.parse("2026-12-27T13:14")
    private val nowMillis = now.atZone(ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli()
    private val observedAt = nowMillis - 2 * 60_000L

    @Test
    fun dryRadarOverrulesModelDrizzle() {
        val condition = snapshot(radar = RadarPrecipitation(0.0, observedAt)).currentCondition(nowMillis)

        assertEquals(RainNow.DRY, condition.rain)
        assertEquals(3, condition.weatherCode)
        assertEquals(observedAt, condition.observedAtMillis)
    }

    @Test
    fun newerDryReadingBeatsStoredRain() {
        val condition = snapshot(radar = RadarPrecipitation(5.0, observedAt - 60_000L)).currentCondition(
            nowMillis, RadarObservation(observedAt, RadarEcho.NOT_DETECTED),
        )

        assertEquals(RainNow.DRY, condition.rain)
    }

    @Test
    fun staleReadingsAreIgnored() {
        val condition = snapshot(radar = RadarPrecipitation(5.0, nowMillis - 60 * 60_000L)).currentCondition(
            nowMillis, RadarObservation(nowMillis - 60 * 60_000L, RadarEcho.AT_POINT, 5.0),
        )

        assertEquals(RainNow.UNKNOWN, condition.rain)
        assertNull(condition.observedAtMillis)
    }

    @Test
    fun liveReadingCountsForFifteenMinutesBetweenPolls() {
        fun condition(ageMinutes: Int) = snapshot(radar = null).currentCondition(
            nowMillis, RadarObservation(nowMillis - ageMinutes * 60_000L, RadarEcho.NOT_DETECTED),
        )

        assertEquals(RainNow.DRY, condition(12).rain)
        assertEquals(3, condition(12).weatherCode)
        assertEquals(RainNow.UNKNOWN, condition(16).rain)
        assertEquals(RainNow.UNKNOWN, condition(-1).rain)
    }

    @Test
    fun withoutRadarARainCodeNeedsAMeasurableAmount() {
        assertEquals(3, snapshot(radar = null, amount = 0.0).currentCondition(nowMillis).weatherCode)
        assertEquals(61, snapshot(radar = null, amount = 0.1).currentCondition(nowMillis).weatherCode)
    }

    @Test
    fun radarKeepsTheModelSnowPhase() {
        val condition = snapshot(radar = RadarPrecipitation(2.0, observedAt), code = 75).currentCondition(nowMillis)

        assertEquals(RainNow.RAINING, condition.rain)
        assertEquals(75, condition.weatherCode)
    }

    @Test
    fun dryRadarAndNowcastClearTheHourInProgress() {
        val projected = snapshot(radar = RadarPrecipitation(0.0, observedAt), nowcast = nowcast(rainInMinutes = null))
            .applyConsumerForecastProjection(now)

        val current = projected.hourly.first()
        assertEquals(0.0, current.precipitationMm)
        assertNull(current.precipitationProbability)
        assertEquals(3, current.weatherCode)
        assertEquals(20, projected.daily.single().maxPrecipitationProbability)
    }

    @Test
    fun rainInTheNowcastLeavesTheHourUntouched() {
        val projected = snapshot(radar = RadarPrecipitation(0.0, observedAt), nowcast = nowcast(rainInMinutes = 20))
            .applyConsumerForecastProjection(now)

        assertEquals(93, projected.hourly.first().precipitationProbability)
        assertEquals(61, projected.hourly.first().weatherCode)
    }

    @Test
    fun withoutRadarTheForecastIsUnchanged() {
        val projected = snapshot(radar = null).applyConsumerForecastProjection(now)

        assertEquals(hours, projected.hourly)
        assertEquals(93, projected.daily.single().maxPrecipitationProbability)
    }

    private val hours = listOf(
        HourlyWeather("2026-12-27T13:00", 5.0, 93, 61, 0.1),
        HourlyWeather("2026-12-27T14:00", 5.0, 20, 3, 0.0),
    )

    private fun nowcast(rainInMinutes: Int?) = RadarNowcast(
        baseTimeMillis = observedAt,
        steps = (5..60 step 5).map { minutes ->
            val rain = rainInMinutes != null && minutes >= rainInMinutes
            RadarNowcastStep(observedAt + minutes * 60_000L, if (rain) 1.0 else 0.0)
        },
    )

    private fun snapshot(
        radar: RadarPrecipitation?,
        nowcast: RadarNowcast? = null,
        code: Int = 61,
        amount: Double = 0.1,
    ) = WeatherSnapshot(
        location = WeatherLocation("Heidelberg", 49.40, 8.69, "DE"),
        current = CurrentWeather(5.0, weatherCode = code, precipitationMm = amount, time = "2026-12-27T13:00"),
        hourly = hours,
        daily = listOf(DailyWeather("2026-12-27", 61, 6.0, 2.0, 93, precipitationSumMm = 0.1)),
        updatedAtMillis = nowMillis,
        timezone = "Europe/Berlin",
        radarPrecipitation = radar,
        radarNowcast = nowcast,
    )
}
