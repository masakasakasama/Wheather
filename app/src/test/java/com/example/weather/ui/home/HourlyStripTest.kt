package com.example.weather.ui.home

import com.example.weather.data.model.CurrentCondition
import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.RainNow
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HourlyStripTest {
    private val now = LocalDateTime.parse("2026-12-20T09:24")
    private val observedAt = LocalDateTime.parse("2026-12-20T09:20")
        .atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()

    @Test
    fun theObservationReplacesTheCurrentHourOnly() {
        val strip = hourlyStrip(
            snapshot(listOf(hour("2026-12-20T08:00"), hour("2026-12-20T09:00"), hour("2026-12-20T10:00"))),
            now,
            condition(RainNow.RAINING, 63),
        )

        assertEquals(
            HourlyColumn(
                clockLabel = "9:00",
                isNow = true,
                weatherCode = 63,
                night = false,
                temperatureC = 4.5,
                probabilityLabel = "実測",
                amountLabel = "雨あり",
                wet = true,
            ),
            strip.columns.first(),
        )
        val next = strip.columns[1]
        assertEquals("10:00", next.clockLabel)
        assertFalse(next.isNow)
        assertEquals(3, next.weatherCode)
        assertEquals(1.0, next.temperatureC)
        assertEquals("40%", next.probabilityLabel)
        assertEquals("0mm", next.amountLabel)
        assertEquals(2, strip.columns.size)
        assertEquals("今は実測 9:20・以降は予報", strip.subtitle)
    }

    @Test
    fun anObservationSaysDryRainOrSnow() {
        val hours = listOf(hour("2026-12-20T09:00", amount = 0.4))
        fun first(rain: RainNow, code: Int) = hourlyStrip(snapshot(hours), now, condition(rain, code)).columns.first()

        assertEquals("雨なし", first(RainNow.DRY, 3).amountLabel)
        assertFalse(first(RainNow.DRY, 3).wet)
        assertEquals("雨あり", first(RainNow.RAINING, 61).amountLabel)
        assertEquals("雪あり", first(RainNow.RAINING, 73).amountLabel)
        assertTrue(first(RainNow.RAINING, 73).wet)
    }

    @Test
    fun withoutAnObservationTheModelIsShown() {
        val snapshot = snapshot(listOf(hour("2026-12-20T09:00", code = 61, amount = 0.4)))
        for (condition in listOf(null, condition(RainNow.UNKNOWN, 3))) {
            val strip = hourlyStrip(snapshot, now, condition)

            val column = strip.columns.single()
            assertEquals(61, column.weatherCode)
            assertEquals("40%", column.probabilityLabel)
            assertEquals("0.4mm", column.amountLabel)
            assertTrue(column.wet)
            assertEquals("地点モデル", strip.subtitle)
        }
    }

    @Test
    fun anOldForecastSaysWhenItWasFetchedUnlessObserved() {
        val snapshot = snapshot(listOf(hour("2026-12-20T09:00")))
        fun subtitle(condition: CurrentCondition?) =
            hourlyStrip(snapshot, now, condition, "3時間前に取得した予報").subtitle

        assertEquals("3時間前に取得した予報", subtitle(null))
        assertEquals("3時間前に取得した予報", subtitle(condition(RainNow.UNKNOWN, 3)))
        assertEquals("今は実測 9:20・以降は予報", subtitle(condition(RainNow.DRY, 3)))
    }

    @Test
    fun midnightShowsTheDate() {
        val strip = hourlyStrip(
            snapshot(listOf(hour("2026-12-20T23:00"), hour("2026-12-21T00:00"))),
            now,
            null,
        )

        assertEquals(listOf("23:00", "12/21"), strip.columns.map { it.clockLabel })
        assertTrue(strip.columns.all { it.night })
    }

    @Test
    fun theAmountRowNeedsAnAmountOrAWetCode() {
        fun showAmount(code: Int, amount: Double?) =
            hourlyStrip(snapshot(listOf(hour("2026-12-20T10:00", code, amount))), now, null).showAmount

        assertFalse(showAmount(3, 0.0))
        assertFalse(showAmount(3, null))
        assertTrue(showAmount(3, 0.1))
        assertTrue(showAmount(61, 0.0))
        assertTrue(showAmount(71, null))
        assertTrue(showAmount(85, null))
    }

    @Test
    fun aWetCodeWithoutAnAmountReadsAsATrace() {
        val strip = hourlyStrip(
            snapshot(listOf(hour("2026-12-20T10:00", code = 95), hour("2026-12-20T11:00"))),
            now,
            null,
        )

        assertEquals(listOf("<0.1mm", "0mm"), strip.columns.map { it.amountLabel })
    }

    @Test
    fun atMostTwentyFourColumns() {
        val start = LocalDateTime.parse("2026-12-20T09:00")
        val hours = (0L until 30L).map { hour(start.plusHours(it).toString()) }

        assertEquals(24, hourlyStrip(snapshot(hours), now, null).columns.size)
    }

    @Test
    fun noHoursGiveNoColumns() {
        val strip = hourlyStrip(snapshot(emptyList()), now, null)

        assertTrue(strip.columns.isEmpty())
        assertFalse(strip.showAmount)
        assertEquals("地点モデル", strip.subtitle)
    }

    private fun condition(rain: RainNow, code: Int) = CurrentCondition(
        weatherCode = code,
        rain = rain,
        rateMmPerHour = null,
        observedAtMillis = if (rain == RainNow.UNKNOWN) null else observedAt,
    )

    private fun hour(time: String, code: Int = 3, amount: Double? = 0.0) = HourlyWeather(
        time = time,
        temperatureC = 1.0,
        precipitationProbability = 40,
        weatherCode = code,
        precipitationMm = amount,
    )

    private fun snapshot(hours: List<HourlyWeather>) = WeatherSnapshot(
        location = WeatherLocation("テスト", 35.0, 139.0),
        current = CurrentWeather(temperatureC = 4.5, weatherCode = 3, precipitationMm = 0.0, time = null),
        hourly = hours,
        daily = emptyList(),
        updatedAtMillis = 0L,
    )
}
