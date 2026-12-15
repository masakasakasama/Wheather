package com.example.weather.location

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.nextAlignedWeatherRefreshDelay
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val DEVICE_REFRESH_MILLIS = 15 * 60_000L

internal data class DeviceFix(val location: WeatherLocation, val approximate: Boolean)

// Elapsed realtime is monotonic; changing the wall clock cannot turn an old fix into a fresh one.
// Allow approximate permission without accepting a city-scale uncertainty radius.
internal fun usableFix(nowNanos: Long, fixNanos: Long, accuracyMetres: Float): Boolean =
    fixNanos > 0L && nowNanos - fixNanos in 0L..30_000_000_000L &&
        accuracyMetres > 0f && accuracyMetres <= 3_000f

internal sealed interface RefreshTarget {
    data object Locating : RefreshTarget
    data class Unavailable(val previous: WeatherLocation?) : RefreshTarget
    data class Current(val fix: DeviceFix) : RefreshTarget
    data class Pinned(val location: WeatherLocation) : RefreshTarget
}

/**
 * One collection per visible session. Re-read selection on every tick; forecast freshness
 * (including background widget refreshes) says nothing about the age of a device fix.
 */
internal fun foregroundTargets(
    requestDevice: Boolean,
    selected: suspend () -> WeatherLocation?,
    locate: suspend () -> DeviceFix?,
    wait: suspend (Long) -> Unit = { delay(it) },
    elapsedMillis: () -> Long = { System.nanoTime() / 1_000_000L },
): Flow<RefreshTarget> = flow {
    var explicitRequest = requestDevice
    while (true) {
        val previous = selected()
        if (explicitRequest || previous == null || previous.isDeviceLocation()) {
            explicitRequest = false
            val started = elapsedMillis()
            emit(RefreshTarget.Locating)
            val fix = locate()
            emit(if (fix == null) RefreshTarget.Unavailable(previous) else RefreshTarget.Current(fix))
            // Count acquisition and persistence time toward the interval, not on top of it.
            val remaining = DEVICE_REFRESH_MILLIS - (elapsedMillis() - started)
            wait(remaining.coerceAtLeast(1L))
        } else {
            emit(RefreshTarget.Pinned(previous))
            wait(nextAlignedWeatherRefreshDelay(System.currentTimeMillis()))
        }
    }
}
