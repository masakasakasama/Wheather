package com.example.weather.data.repository

import android.util.Log
import com.example.weather.data.cache.WeatherCache
import com.example.weather.data.model.LocationSearchResult
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.canonicalizedSavedLocations
import com.example.weather.data.model.decisionDiagnostics
import com.example.weather.data.model.identityKey
import com.example.weather.data.model.isDeviceLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WeatherRepository internal constructor(
    private val cache: WeatherCache,
    private val forecasts: ForecastFetcher,
    private val placeSearch: PlaceSearch,
    private val widgetForecasts: WidgetForecasts,
) {
    private val savedLocationsMutex = Mutex()
    private val refreshMutex = Mutex()

    internal suspend fun storedLocationOnce(): WeatherLocation? = cache.readStoredLocationOnce()

    val weather: Flow<WeatherSnapshot?> = cache.snapshot
    val selectedLocation: Flow<WeatherLocation> = cache.selectedLocation
    val savedLocations: Flow<List<WeatherLocation>> = cache.savedLocations
    val notificationSettings: Flow<NotificationSettings> = cache.notificationSettings

    suspend fun selectedLocationOnce(): WeatherLocation = cache.readLocationOnce()

    /** The last forecast seen for [location], to show while a new one is on its way. */
    internal suspend fun previousForecast(location: WeatherLocation): WeatherSnapshot? =
        cache.previousForecast(location)

    internal suspend fun rememberForecast(snapshot: WeatherSnapshot) = cache.rememberForecast(snapshot)

    /** A fresh forecast without changing the selected place, forecast cache or widgets. */
    internal suspend fun umbrellaForecast(location: WeatherLocation): WeatherSnapshot = forecasts.fetchBasic(location)

    // Scheduled forecasts use stored coordinates. They must not make an old GPS fix look new.
    suspend fun refresh(): Result<WeatherSnapshot> {
        val location = cache.readLocationOnce()
        return refresh(location, publishWidget = !location.isDeviceLocation())
    }

    suspend fun refresh(location: WeatherLocation, publishWidget: Boolean = true): Result<WeatherSnapshot> =
        refreshMutex.withLock {
            if (cache.readLocationOnce() != location) {
                return@withLock Result.failure(IllegalStateException("Selection changed before refresh"))
            }
            val attempt = runCatching {
                val result = forecasts.fetch(location)
                val snapshot = result.snapshot
                Log.d(DIAGNOSTIC_TAG, snapshot.decisionDiagnostics())
                if (!cache.saveSnapshotAndTemperatureAccuracy(location, snapshot, result.accuracyState, publishWidget)) {
                    return@withLock Result.failure(IllegalStateException("Discarded obsolete forecast"))
                }
                snapshot
            }
            attempt.exceptionOrNull()?.let {
                if (it is CancellationException) throw it
                if (publishWidget) cache.markFailed(location)
            }
            widgetForecasts.updateWidgets()
            if (publishWidget && location.isDeviceLocation()) widgetForecasts.refreshWidgetName()
            attempt
        }

    internal suspend fun refreshWidgets(refreshing: WeatherLocation? = null) =
        widgetForecasts.refreshWidgets(refreshing)

    internal suspend fun locationUnavailable(previous: WeatherLocation) {
        cache.markFailed(previous)
        widgetForecasts.updateWidgets()
        widgetForecasts.refreshWidgetName()
    }

    suspend fun saveLocation(location: WeatherLocation) {
        cache.saveLocation(location)
        addSavedLocation(location)
        widgetForecasts.updateWidgets()
    }

    suspend fun addSavedLocation(location: WeatherLocation) = savedLocationsMutex.withLock {
        val current = cache.readSavedLocationsOnce().canonicalizedSavedLocations()
        val existingIndex = current.indexOfFirst { it.identityKey() == location.identityKey() }
        if (existingIndex >= 0) {
            if (location.isDeviceLocation() && current[existingIndex] != location) {
                cache.saveLocations(current.toMutableList().apply { set(existingIndex, location) })
            }
            return@withLock
        }
        cache.saveLocations(current + location)
    }

    suspend fun moveLocation(location: WeatherLocation, direction: Int) = savedLocationsMutex.withLock {
        val current = cache.readSavedLocationsOnce().toMutableList()
        val index = current.indexOfFirst { it.identityKey() == location.identityKey() }
        if (index < 0) return@withLock
        val target = (index + direction).coerceIn(0, current.lastIndex)
        if (index == target) return@withLock
        val item = current.removeAt(index)
        current.add(target, item)
        cache.saveLocations(current)
    }

    suspend fun deleteLocation(location: WeatherLocation): WeatherLocation? = savedLocationsMutex.withLock {
        val current = cache.readSavedLocationsOnce()
        val next = current.filterNot { it.identityKey() == location.identityKey() }
        cache.saveLocations(next.ifEmpty { current.take(1) })
        widgetForecasts.updateWidgets()
        val selected = cache.readLocationOnce()
        if (selected.identityKey() == location.identityKey()) {
            val replacement = next.firstOrNull() ?: current.first()
            cache.saveLocation(replacement)
            widgetForecasts.updateWidgets()
            replacement
        } else {
            null
        }
    }

    suspend fun saveNotificationSettings(settings: NotificationSettings) {
        cache.saveNotificationSettings(
            settings.copy(
                rainLookAheadHours = settings.rainLookAheadHours.coerceIn(1, 12),
                rainProbabilityThreshold = settings.rainProbabilityThreshold.coerceIn(10, 100),
                rainAmountThresholdMm = settings.rainAmountThresholdMm.coerceIn(0.0, 10.0),
            ),
        )
    }

    suspend fun searchLocations(query: String): Result<LocationSearchResult> = placeSearch.search(query)

    private companion object {
        const val DIAGNOSTIC_TAG = "WeatherDecision"
    }
}
