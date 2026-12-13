package com.example.weather.widget

import com.example.weather.data.model.HourlyWeather
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DaySummaryTest {
    private val date = LocalDate.of(2026, 12, 14)
    private fun hour(at: String, t: Double?, chance: Int?, code: Int?) =
        HourlyWeather(at, t, chance, code, null)

    @Test fun localDayAndNoon() {
        val data = listOf(
            hour("2026-12-13T23:00", -9.0, 100, 95),
            hour("${date}T00:00", 2.0, 10, 0),
            hour("${date}T11:00", 9.0, 0, 1),
            hour("${date}T12:00", 12.0, 80, 61),
            hour("${date}T23:00", 6.0, 10, 0),
            hour("2026-12-15T00:00", 0.0, 100, 95)
        )
        assertEquals(listOf(HalfDay("午前", "晴れ", "2–9°", "10%"),
            HalfDay("午後", "雨", "6–12°", "80%")), summarizeDay(data, date))
    }

    @Test fun missingIsDifferentFromZero() {
        val result = summarizeDay(listOf(hour("${date}T12:00", 0.0, 0, 3)), date)
        assertEquals(HalfDay("午前", "予報なし", "–", "–"), result.first())
        assertEquals(HalfDay("午後", "曇り", "0°", "0%"), result.last())
    }

    @Test fun coloursFollowWeatherWhenPeriodsSwap() {
        fun palette(am: Int, pm: Int) = summarizeDay(listOf(
            hour("${date}T09:00", 9.0, null, am), hour("${date}T15:00", 13.0, null, pm)
        ), date).map { skyStyle(it.condition) }
        assertEquals(palette(0, 61).reversed(), palette(61, 0))
        assertEquals(2, palette(61, 0).map { it.accent }.distinct().size)
        assertEquals(1, palette(61, 63).distinct().size)
    }
}
