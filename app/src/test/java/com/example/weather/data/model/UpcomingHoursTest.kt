package com.example.weather.data.model

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class UpcomingHoursTest {
    private val now = LocalDateTime.parse("2026-12-20T09:59:30")

    @Test
    fun theRunningHourCountsWhateverTheMinute() {
        val hours = listOf(hour("2026-12-20T08:00"), hour("2026-12-20T09:00"), hour("2026-12-20T10:00"))

        assertEquals(listOf("2026-12-20T09:00", "2026-12-20T10:00"), hours.fromHourOf(now).map { it.time })
    }

    @Test
    fun unreadableTimesAreDroppedAndTheOrderIsKept() {
        val hours = listOf(hour("2026-12-21T00:00"), hour("broken"), hour("2026-12-20T09:00"))

        assertEquals(listOf("2026-12-21T00:00", "2026-12-20T09:00"), hours.fromHourOf(now).map { it.time })
    }

    private fun hour(time: String) = HourlyWeather(time, 1.0, null, null, null)
}
