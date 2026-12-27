package com.example.weather.data.repository

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import com.example.weather.data.api.AirQualityClient
import com.example.weather.data.api.DwdRadarClient
import com.example.weather.data.api.JmaAmedasClient
import com.example.weather.data.api.JmaRadarClient
import com.example.weather.data.api.OpenMeteoClient
import com.example.weather.data.api.PhotonGeocodingClient
import com.example.weather.data.api.PlatformPlaceSearch
import com.example.weather.data.cache.WeatherCache
import com.example.weather.data.cache.WidgetMode
import com.example.weather.location.LocationProvider
import com.example.weather.widget.installedWeatherWidgets
import com.example.weather.data.model.LocationSearchResult
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.applyConsumerForecastProjection
import com.example.weather.data.model.canonicalizedSavedLocations
import com.example.weather.data.model.decisionDiagnostics
import com.example.weather.data.model.enforcePrecipitationConsistency
import com.example.weather.data.model.identityKey
import com.example.weather.data.model.isCoveredByDwdRadar
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.mergePlaceCandidates
import com.example.weather.data.model.toWeatherLocation
import com.example.weather.ui.resolvePlaceName
import com.example.weather.widget.SquareWidgetClock
import com.example.weather.widget.WeatherSquareWidget
import com.example.weather.widget.WeatherWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WeatherRepository(
    private val context: Context,
    private val openMeteoClient: OpenMeteoClient,
    private val airQualityClient: AirQualityClient,
    private val amedasClient: JmaAmedasClient,
    private val radarClient: JmaRadarClient,
    private val cache: WeatherCache,
    private val temperatureConsensusEngine: TemperatureConsensusEngine = TemperatureConsensusEngine(),
    private val photonClient: PhotonGeocodingClient? = null,
    private val platformPlaceSearch: PlatformPlaceSearch? = null,
    private val dwdRadarClient: DwdRadarClient? = null,
) {
    private val savedLocationsMutex = Mutex()
    private val refreshMutex = Mutex()

    internal suspend fun storedLocationOnce(): WeatherLocation? = cache.readStoredLocationOnce()

    val weather: Flow<WeatherSnapshot?> = cache.snapshot
    val selectedLocation: Flow<WeatherLocation> = cache.selectedLocation
    val savedLocations: Flow<List<WeatherLocation>> = cache.savedLocations
    val notificationSettings: Flow<NotificationSettings> = cache.notificationSettings

    suspend fun selectedLocationOnce(): WeatherLocation = cache.readLocationOnce()

    /** A fresh forecast without changing the selected place, forecast cache or widgets. */
    internal suspend fun umbrellaForecast(location: WeatherLocation): WeatherSnapshot =
        openMeteoClient.fetchForecast(location).enforcePrecipitationConsistency()

    suspend fun cachedWeatherOnce(): WeatherSnapshot? = cache.readSnapshotOnce()

    private suspend fun fetch(location: WeatherLocation): TemperatureConsensusResult = coroutineScope {
        val useJmaServices = location.isInJapan()
        val forecast = async { openMeteoClient.fetchForecast(location) }
        val temperatureModels = async {
            runCatching { openMeteoClient.fetchTemperatureModels(location) }.getOrNull()
        }
        val observation = async {
            if (useJmaServices) {
                runCatching {
                    amedasClient.latestTemperature(location) { forecast.await().locationElevationM }
                }.getOrNull()
            } else {
                null
            }
        }
        val airQuality = async {
            runCatching { airQualityClient.fetchAirQuality(location) }.getOrNull()
        }
        val radar = async {
            if (useJmaServices) {
                runCatching { radarClient.latestPrecipitation(location) }.getOrNull()
            } else {
                null
            }
        }
        val nowcast = async {
            if (useJmaServices) {
                runCatching { radarClient.latestNowcast(location) }.getOrNull()
            } else {
                null
            }
        }
        val dwdRadar = async {
            if (!useJmaServices && location.isCoveredByDwdRadar()) {
                runCatching { dwdRadarClient?.latest(location) }.getOrNull()
            } else {
                null
            }
        }
        val accuracy = async { cache.readTemperatureAccuracyOnce() }
        val consensus = temperatureConsensusEngine.apply(
            base = forecast.await(),
            modelForecast = temperatureModels.await(),
            observation = observation.await(),
            previousAccuracyState = accuracy.await(),
        )
        consensus.copy(
            snapshot = consensus.snapshot.copy(
                airQuality = airQuality.await(),
                radarPrecipitation = if (useJmaServices) radar.await() else dwdRadar.await()?.precipitation,
                radarNowcast = if (useJmaServices) nowcast.await() else dwdRadar.await()?.nowcast,
            ),
        )
    }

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
                val result = fetch(location)
                val snapshot = result.snapshot
                    .enforcePrecipitationConsistency()
                    .applyConsumerForecastProjection()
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
            updateWidgets()
            if (publishWidget && location.isDeviceLocation()) refreshWidgetName()
            attempt
        }

    /** Refresh each requested source once, independently, never changing the app or notifications. */
    internal suspend fun refreshWidgets(refreshing: WeatherLocation? = null) = coroutineScope {
        val ids = installedWeatherWidgets(context).keys
        if (ids.isEmpty()) return@coroutineScope
        val widgets = cache.widgets
        val settings = widgets.settings()
        // Resolve a cached/legacy reading in parallel with the fix. In particular,
        // a background location denial must not block names or a same-point retry.
        if (ids.any { settings.mode(it) == WidgetMode.CURRENT }) launch { refreshWidgetName() }
        for (mode in settings.needed(ids, refreshing)) launch {
            val request = widgets.begin(mode) ?: return@launch
            var target = request.base
            val snapshot = try {
                if (mode == WidgetMode.CURRENT) {
                    target = LocationProvider(context).current()?.location
                    if (target != null && widgets.markPreviousIfMoved(request, target)) updateWidgets()
                }
                target?.let { fetch(it).snapshot.enforcePrecipitationConsistency().applyConsumerForecastProjection() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            widgets.finish(request, target, snapshot)
            updateWidgets()
            if (mode == WidgetMode.CURRENT && snapshot != null) refreshWidgetName()
        }
    }

    // The first render never waits for Geocoder. Republish only a successfully
    // matched name, including when Glance has already ended its live composition.
    private suspend fun refreshWidgetName() {
        if (cache.widgets.resolveCurrentName { resolvePlaceName(context, it) }) updateWidgets()
    }

    internal suspend fun locationUnavailable(previous: WeatherLocation) {
        cache.markFailed(previous)
        updateWidgets()
        refreshWidgetName()
    }

    suspend fun saveLocation(location: WeatherLocation) {
        cache.saveLocation(location)
        addSavedLocation(location)
        updateWidgets()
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
        updateWidgets()
        val selected = cache.readLocationOnce()
        if (selected.identityKey() == location.identityKey()) {
            val replacement = next.firstOrNull() ?: current.first()
            cache.saveLocation(replacement)
            updateWidgets()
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

    /**
     * Exact Open-Meteo name search first. When it finds nothing (typically a misspelling
     * such as "hiderberg"), ask typo-tolerant searches (the phone's geocoder and Photon)
     * for the intended place, then re-query Open-Meteo with the corrected spelling so the
     * place gets the usual Japanese label.
     */
    suspend fun searchLocations(query: String): Result<LocationSearchResult> = runCatching {
        val exact = runCatching { openMeteoClient.searchLocations(query) }
        exact.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return@runCatching LocationSearchResult(it) }

        val suggestions = coroutineScope {
            val platform = async { runCatching { platformPlaceSearch?.search(query).orEmpty() }.getOrDefault(emptyList()) }
            val photon = async { runCatching { photonClient?.search(query).orEmpty() }.getOrDefault(emptyList()) }
            mergePlaceCandidates(platform.await(), photon.await())
        }
        if (suggestions.isEmpty()) {
            // Surface a network failure of the main search instead of "not found".
            exact.getOrThrow()
            return@runCatching LocationSearchResult(emptyList())
        }
        val matchesByName = coroutineScope {
            suggestions.map { it.searchName }.distinct().associateWith { name ->
                async { runCatching { openMeteoClient.searchLocations(name) }.getOrDefault(emptyList()) }
            }.mapValues { (_, pending) -> pending.await() }
        }
        val locations = suggestions
            .map { it.toWeatherLocation(matchesByName[it.searchName].orEmpty()) }
            .distinctBy { it.identityKey() }
        LocationSearchResult(locations, isSuggestion = true)
    }

    private suspend fun updateWidgets() {
        WeatherWidget().updateAll(context)
        WeatherSquareWidget().updateAll(context)
        SquareWidgetClock.schedule(context)
    }

    private companion object {
        const val DIAGNOSTIC_TAG = "WeatherDecision"
    }
}
