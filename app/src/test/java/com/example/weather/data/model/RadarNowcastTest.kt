package com.example.weather.data.model

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RadarNowcastTest {
    private val now = LocalDateTime.parse("2026-07-28T10:15")
    private val nowMillis = now.atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()
    private val oneMinute = 60_000L

    @Test
    fun nowcastRainBeatsModelTiming() {
        val snapshot = snapshot(
            nowcast = nowcast(dryMinutes = listOf(5, 10, 15), wet = 20 to 1.0),
            minutely = listOf(minute("2026-07-28T11:00", 80, 0.5)),
        )

        val result = snapshot.nextExpectedPrecipitation(now = now, nowMillis = nowMillis)

        assertEquals(PrecipitationSource.NOWCAST, result?.source)
        assertEquals("2026-07-28T10:35", result?.time)
        assertEquals(1.0, result?.amountMm)
    }

    @Test
    fun dryNowcastSuppressesModelRainInsideItsCoverage() {
        val snapshot = snapshot(
            nowcast = nowcast(dryMinutes = (1..12).map { it * 5 }),
            minutely = listOf(
                minute("2026-07-28T10:30", 90, 0.3), // inside the dry nowcast hour
                minute("2026-07-28T12:00", 60, 0.4), // after it
            ),
        )

        val result = snapshot.nextExpectedPrecipitation(now = now, nowMillis = nowMillis)

        assertEquals(PrecipitationSource.MODEL, result?.source)
        assertEquals("2026-07-28T12:00", result?.time)
    }

    @Test
    fun unreadableStepEndsCoverageInsteadOfCountingAsDry() {
        val nowcast = RadarNowcast(
            baseTimeMillis = nowMillis - 2 * oneMinute,
            steps = listOf(
                RadarNowcastStep(nowMillis + 5 * oneMinute, 0.0),
                RadarNowcastStep(nowMillis + 10 * oneMinute, null),
                RadarNowcastStep(nowMillis + 15 * oneMinute, 0.0),
            ),
        )
        val snapshot = snapshot(
            nowcast = nowcast,
            minutely = listOf(minute("2026-07-28T10:30", 90, 0.3)),
        )

        val outlook = nowcast.outlook(nowMillis)
        val result = snapshot.nextExpectedPrecipitation(now = now, nowMillis = nowMillis)

        assertEquals(nowMillis + 5 * oneMinute, outlook?.coveredUntilMillis)
        assertEquals("2026-07-28T10:30", result?.time)
        assertEquals(PrecipitationSource.MODEL, result?.source)
    }

    @Test
    fun staleNowcastIsIgnored() {
        val stale = nowcast(dryMinutes = (1..12).map { it * 5 }).copy(baseTimeMillis = nowMillis - 20 * oneMinute)
        val snapshot = snapshot(
            nowcast = stale,
            minutely = listOf(minute("2026-07-28T10:30", 90, 0.3)),
        )

        assertNull(snapshot.freshRadarNowcast(nowMillis))
        assertEquals("2026-07-28T10:30", snapshot.nextExpectedPrecipitation(now = now, nowMillis = nowMillis)?.time)
    }

    @Test
    fun traceEchoIsNotRainOnset() {
        val snapshot = snapshot(
            nowcast = nowcast(dryMinutes = listOf(5), wet = 10 to 0.05),
            minutely = emptyList(),
        )

        assertNull(snapshot.freshRadarNowcast(nowMillis)?.outlook(nowMillis)?.firstRain)
    }

    private fun nowcast(dryMinutes: List<Int>, wet: Pair<Int, Double>? = null) = RadarNowcast(
        baseTimeMillis = nowMillis - 2 * oneMinute,
        steps = dryMinutes.map { RadarNowcastStep(nowMillis + it * oneMinute, 0.0) } +
            listOfNotNull(wet?.let { (offset, intensity) -> RadarNowcastStep(nowMillis + offset * oneMinute, intensity) }),
    )

    private fun snapshot(nowcast: RadarNowcast?, minutely: List<MinutelyWeather>) = WeatherSnapshot(
        location = WeatherLocation("東京", 35.68, 139.69, "JP"),
        current = CurrentWeather(null, weatherCode = 1, precipitationMm = 0.0, time = "2026-07-28T10:15"),
        minutely15 = minutely,
        hourly = emptyList(),
        daily = emptyList(),
        updatedAtMillis = 0L,
        radarNowcast = nowcast,
    )

    private fun minute(time: String, probability: Int, amount: Double) =
        MinutelyWeather(time, null, probability, 61, amount)
}
