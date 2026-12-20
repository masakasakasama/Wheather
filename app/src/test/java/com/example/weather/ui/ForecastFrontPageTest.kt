package com.example.weather.ui

import com.example.weather.data.model.HourlyWeather
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ForecastFrontPageTest {
    private val now = LocalDateTime.parse("2026-12-20T09:24")
    private val today = now.toLocalDate()

    @Test fun `rain then snow follows the actual time order, even for light or trace snow`() {
        assertEquals("雨のち雪", rainSnowSummary(listOf(hour(15, 71), hour(10, 61), hour(14, 77)), today, now))
    }

    @Test fun `snow then rain and alternating precipitation do not claim the same sequence`() {
        assertEquals("雪のち雨", rainSnowSummary(listOf(hour(10, 85), hour(13, 63)), today, now))
        assertEquals("雨・雪", rainSnowSummary(listOf(hour(10, 61), hour(12, 73), hour(16, 61)), today, now))
    }

    @Test fun `duplicate conflicting hours do not become an invented chronological switch`() {
        assertEquals("雨・雪", rainSnowSummary(listOf(hour(10, 61), hour(10, 71)), today, now))
    }

    @Test fun `no snowfall is inferred from cold rain or a cold uncoded hour`() {
        assertNull(rainSnowSummary(listOf(hour(10, 61), hour(13, 63), hour(15, null)), today, now))
    }

    @Test fun `past and tomorrow snowfall do not end up in the remaining forecast for today`() {
        val tomorrow = hour(0, 86, date = "2026-12-21")
        val entries = listOf(hour(8, 71), hour(9, 71), hour(10, 61), tomorrow)
        assertNull(rainSnowSummary(entries, today, now))
        assertEquals("雪の時間あり", rainSnowSummary(entries, today.plusDays(1), now))
    }

    @Test fun `a separate regional snow forecast is highlighted when the point model has only rain`() {
        assertEquals("雨か雪", regionalSnowNotice("雨か雪", modelReportsSnow = false))
        assertEquals("広域予報に雪の記載", regionalSnowNotice("雪か雨　昼前　から　くもり　後　晴れ", modelReportsSnow = false))
        assertNull(regionalSnowNotice("雨か雪", modelReportsSnow = true))
        assertNull(regionalSnowNotice("雨", modelReportsSnow = false))
        assertNull(regionalSnowNotice(null, modelReportsSnow = false)) // No matching fresh regional bulletin.
    }

    private fun hour(hour: Int, code: Int?, date: String = "2026-12-20") = HourlyWeather(
        time = "${date}T${hour.toString().padStart(2, '0')}:00",
        temperatureC = -1.0,
        precipitationProbability = 70,
        weatherCode = code,
        precipitationMm = 0.0,
    )
}
