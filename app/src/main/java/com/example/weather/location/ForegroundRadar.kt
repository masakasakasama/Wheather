package com.example.weather.location

import com.example.weather.data.model.LIVE_RADAR_INTERVAL_MILLIS
import com.example.weather.data.model.LiveRadar
import com.example.weather.data.model.RadarObservation
import com.example.weather.data.model.WeatherLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Each visible, verified location gets its own poller, independent of model forecast and GPS. */
internal suspend fun pollForegroundRadar(
    location: WeatherLocation,
    previous: LiveRadar?,
    observe: suspend (WeatherLocation) -> RadarObservation?,
    publish: (LiveRadar) -> Unit,
    nowMillis: () -> Long = System::currentTimeMillis,
    elapsedMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    wait: suspend (Long) -> Unit = { delay(it) },
) {
    var state = previous?.takeIf { it.location == location } ?: LiveRadar(location)
    publish(state)
    while (true) {
        val started = elapsedMillis()
        val observed = try {
            observe(location)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        state = state.updated(observed, nowMillis())
        publish(state)
        wait((LIVE_RADAR_INTERVAL_MILLIS - (elapsedMillis() - started)).coerceAtLeast(1L))
    }
}
