package com.example.weather.notification

import com.example.weather.data.model.PrecipitationPolicy
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isRainCode
import com.example.weather.data.model.isSnowCode
import com.example.weather.data.model.isThunderCode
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

    /**
     * The alert for the rest of today (local date of the forecast place). Uses the hourly
     * forecast from the current hour to midnight, so rain that already fell before the
     * alarm doesn't trigger it; the daily summary is used only when no such hours exist.
     */
    fun message(snapshot: WeatherSnapshot?, now: Long): String? {
        if (snapshot == null) return null
        val local = Instant.ofEpochMilli(now).atZone(snapshot.forecastZoneId())
        val date = local.toLocalDate().toString()
        val fromHour = "${date}T${local.hour.toString().padStart(2, '0')}:00"
        val hours = snapshot.hourly.filter { it.time.startsWith("${date}T") && it.time >= fromHour }
        val daily = if (hours.isEmpty()) snapshot.daily.firstOrNull { it.date == date } else null
        val codes = hours.mapNotNull { it.weatherCode } + listOfNotNull(daily?.weatherCode)
        val weather = when {
            codes.any { isThunderCode(it) } -> "雷雨"
            codes.any { isSnowCode(it) } -> "雪"
            codes.any { isRainCode(it) } -> "雨"
            PrecipitationPolicy.isMeasurable(daily?.precipitationSumMm) ||
                hours.any { PrecipitationPolicy.isMeasurable(it.precipitationMm) } -> "雨"
            else -> return null
        }
        return "今日は${weather}。傘を持っていって"
    }

    /** Where the user actually is: the device location when known, else the selected place. */
    fun place(saved: List<WeatherLocation>, selected: WeatherLocation): WeatherLocation =
        saved.firstOrNull { it.isDeviceLocation() } ?: selected
}
