package com.example.weather.notification

import com.example.weather.data.model.PrecipitationPolicy
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastZoneId
import java.time.Instant
import java.time.ZoneId

internal object UmbrellaPolicy {
    const val DELAY = 5 * 60_000L
    private const val GRACE = 30 * 60_000L

    // Once the clock rings, getNextAlarmClock normally advances to tomorrow or null.
    // Keep the already-fired alarm through its delivery window, including cold starts.
    fun target(armed: Long, next: Long?, now: Long): Long = when {
        armed > 0 && now >= armed && now < armed + DELAY + GRACE -> armed
        next != null && next > now -> next
        else -> 0L
    }

    fun day(millis: Long, zone: ZoneId) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun due(wake: Long, now: Long, lastDay: String?, zone: ZoneId): Boolean {
        if (wake <= 0 || now - wake !in DELAY until (DELAY + GRACE)) return false
        val date = day(now, zone)
        return date == day(wake + DELAY, zone) && date.toString() != lastDay
    }

    fun message(snapshot: WeatherSnapshot?, now: Long): String? {
        if (snapshot == null) return null
        val date = day(now, snapshot.forecastZoneId()).toString()
        val daily = snapshot.daily.firstOrNull { it.date == date }
        val hours = snapshot.hourly.filter { it.time.startsWith("${date}T") }
        val codes = hours.mapNotNull { it.weatherCode } + listOfNotNull(daily?.weatherCode)
        val weather = when {
            codes.any { it == 95 || it == 96 || it == 99 } -> "雷雨"
            codes.any { it in 71..77 || it == 85 || it == 86 } -> "雪"
            codes.any { it in 51..57 || it in 61..67 || it in 80..82 } -> "雨"
            PrecipitationPolicy.isMeasurable(daily?.precipitationSumMm) ||
                hours.any { PrecipitationPolicy.isMeasurable(it.precipitationMm) } -> "雨"
            else -> return null
        }
        return "今日は${weather}。傘を持っていって"
    }
}
