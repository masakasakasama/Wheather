package com.example.weather.location

private const val FOREGROUND_REFRESH_INTERVAL_MILLIS = 10 * 60 * 1000L
private const val FOREGROUND_REFRESH_OFFSET_MILLIS = 5 * 60 * 1000L
private const val MIN_FOREGROUND_INITIAL_DELAY_MILLIS = 60 * 1000L

internal fun nextAlignedWeatherRefreshDelay(nowMillis: Long): Long {
    val remainder = Math.floorMod(nowMillis, FOREGROUND_REFRESH_INTERVAL_MILLIS)
    val candidate = Math.floorMod(FOREGROUND_REFRESH_OFFSET_MILLIS - remainder, FOREGROUND_REFRESH_INTERVAL_MILLIS)
    return if (candidate < MIN_FOREGROUND_INITIAL_DELAY_MILLIS) {
        candidate + FOREGROUND_REFRESH_INTERVAL_MILLIS
    } else {
        candidate
    }
}
