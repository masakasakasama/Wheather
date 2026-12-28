package com.example.weather.data.cache

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.applyConsumerForecastProjection
import com.example.weather.data.model.canonicalizedSavedLocations
import com.example.weather.data.model.enforcePrecipitationConsistency
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.sameSavedPlaceAs
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.weatherDataStore by preferencesDataStore(name = "weather")

internal data class WidgetWeatherState(
    val selectedLocation: WeatherLocation?,
    val snapshot: WeatherSnapshot?,
    val previous: Boolean,
    val failed: Boolean,
    val mode: WidgetMode = WidgetMode.CURRENT,
    val devicePlaceName: String? = null,
)

/** Never relabel a previous reading as the newly selected city, even on network failure. */
internal fun widgetState(
    selected: WeatherLocation,
    latest: WeatherSnapshot?,
    backup: WeatherSnapshot?,
    failed: Boolean,
    locationUnavailable: Boolean,
    now: Long = System.currentTimeMillis(),
): WidgetWeatherState {
    val shown = latest?.takeIf { it.location.sameSavedPlaceAs(selected) }
        ?: backup?.takeIf { it.location.sameSavedPlaceAs(selected) }
        ?: latest
    val previous = shown != null && (
        shown.location != selected || failed ||
            (selected.isDeviceLocation() && locationUnavailable) ||
            now - shown.updatedAtMillis >= 2 * 60 * 60_000L
        )
    return WidgetWeatherState(selected, shown, previous, failed || locationUnavailable && selected.isDeviceLocation())
}

internal fun canPublish(
    selected: WeatherLocation,
    requested: WeatherLocation,
    incoming: WeatherSnapshot,
    latest: WeatherSnapshot?,
): Boolean = selected == requested && incoming.location == requested &&
    (latest == null || latest.updatedAtMillis <= incoming.updatedAtMillis)

class WeatherCache internal constructor(
    private val store: DataStore<Preferences>,
    private val json: Json,
    private val archive: ForecastArchive? = null,
) {
    // Outside backups because it holds coordinates, and outside the cache directory so cleaning keeps it.
    constructor(context: Context, json: Json) : this(
        context.weatherDataStore,
        json,
        ForecastArchive(File(context.noBackupFilesDir, "forecasts"), json),
    )

    internal val widgets = WidgetStore(store, json, ::places, ::decodeConsistentSnapshot)
    private val snapshotKey = stringPreferencesKey("weather_snapshot")
    private val lastDevice = stringPreferencesKey("widget_last_device")
    private val lastPinned = stringPreferencesKey("widget_last_pinned")
    private val locationKey = stringPreferencesKey("selected_location")
    private val savedLocationsKey = stringPreferencesKey("saved_locations")
    private val notificationSettingsKey = stringPreferencesKey("notification_settings")
    private val temperatureAccuracyKey = stringPreferencesKey("temperature_accuracy")

    val snapshot: Flow<WeatherSnapshot?> = store.data.map { preferences ->
        preferences[snapshotKey]?.let(::decodeConsistentSnapshot)
    }

    private val storedLocation: Flow<WeatherLocation?> = store.data.map { preferences ->
        preferences[locationKey]?.let { runCatching { json.decodeFromString<WeatherLocation>(it) }.getOrNull() }
    }

    val selectedLocation: Flow<WeatherLocation> = storedLocation.map { it ?: PresetLocations.first() }

    // No explicit choice is different from pinning the first preset, even if a widget cached weather.
    suspend fun readStoredLocationOnce(): WeatherLocation? = storedLocation.first()

    val savedLocations: Flow<List<WeatherLocation>> = store.data.map { places(it) }

    private fun places(preferences: Preferences) =
        preferences[savedLocationsKey]
            ?.let { runCatching { json.decodeFromString<List<WeatherLocation>>(it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?.canonicalizedSavedLocations()
            ?: PresetLocations

    val notificationSettings: Flow<NotificationSettings> = store.data.map { preferences ->
        preferences[notificationSettingsKey]
            ?.let { runCatching { json.decodeFromString<NotificationSettings>(it) }.getOrNull() }
            ?: NotificationSettings()
    }

    private fun Preferences.selection() = this[locationKey]
        ?.let { runCatching { json.decodeFromString<WeatherLocation>(it) }.getOrNull() }
        ?: PresetLocations.first()

    suspend fun markFailed(requested: WeatherLocation) {
        store.edit { prefs ->
            if (prefs.selection() == requested) {
                widgets.onAppResult(prefs, requested, null)
            }
        }
    }

    suspend fun readLocationOnce(): WeatherLocation = selectedLocation.first()

    suspend fun readSavedLocationsOnce(): List<WeatherLocation> = savedLocations.first()

    suspend fun readNotificationSettingsOnce(): NotificationSettings = notificationSettings.first()

    suspend fun readTemperatureAccuracyOnce(): TemperatureAccuracyState = store.data.map { preferences ->
        preferences[temperatureAccuracyKey]
            ?.let { runCatching { json.decodeFromString<TemperatureAccuracyState>(it) }.getOrNull() }
            ?: TemperatureAccuracyState()
    }.first()

    suspend fun saveSnapshotAndTemperatureAccuracy(
        requested: WeatherLocation,
        snapshot: WeatherSnapshot,
        accuracyState: TemperatureAccuracyState,
        publishWidget: Boolean = true,
    ): Boolean {
        val consistentSnapshot = snapshot
            .enforcePrecipitationConsistency()
            .applyConsumerForecastProjection()
        var published = false
        store.edit { prefs ->
            val raw = prefs[snapshotKey]
            val latest = raw?.let(::decodeConsistentSnapshot)
            // Re-check inside the write transaction: a location change can race network completion.
            if (!canPublish(prefs.selection(), requested, snapshot, latest)) return@edit
            if (raw != null && latest != null && !latest.location.sameSavedPlaceAs(requested)) {
                val old = latest.location
                val saved = prefs[savedLocationsKey]?.let {
                    runCatching { json.decodeFromString<List<WeatherLocation>>(it) }.getOrNull()
                } ?: PresetLocations
                if (saved.any { it.sameSavedPlaceAs(old) }) {
                    prefs[if (old.isDeviceLocation()) lastDevice else lastPinned] = raw
                }
            }
            prefs[snapshotKey] = json.encodeToString(consistentSnapshot)
            prefs[temperatureAccuracyKey] = json.encodeToString(accuracyState)
            if (publishWidget) widgets.onAppResult(prefs, requested, consistentSnapshot)
            published = true
        }
        if (published) rememberForecast(consistentSnapshot)
        return published
    }

    suspend fun rememberForecast(snapshot: WeatherSnapshot) {
        archive?.remember(snapshot)
    }

    suspend fun previousForecast(location: WeatherLocation): WeatherSnapshot? = archive?.latestFor(location)

    suspend fun saveLocation(location: WeatherLocation) {
        store.edit { preferences ->
            if (location.isDeviceLocation()) widgets.deviceMoved(preferences, location)
            preferences[locationKey] = json.encodeToString(location)
        }
    }

    suspend fun saveLocations(locations: List<WeatherLocation>) {
        store.edit { preferences ->
            preferences[savedLocationsKey] = json.encodeToString(locations.canonicalizedSavedLocations())
            widgets.removeMissingBase(preferences)
            for (key in listOf(lastDevice, lastPinned)) {
                val old = preferences[key]?.let(::decodeConsistentSnapshot)?.location ?: continue
                if (locations.none { it.sameSavedPlaceAs(old) }) preferences.remove(key)
            }
        }
        archive?.retainOnly(locations)
    }

    suspend fun saveNotificationSettings(settings: NotificationSettings) {
        store.edit { preferences ->
            preferences[notificationSettingsKey] = json.encodeToString(settings)
        }
    }

    private fun decodeConsistentSnapshot(raw: String): WeatherSnapshot? =
        runCatching { json.decodeFromString<WeatherSnapshot>(raw) }
            .getOrNull()
            ?.enforcePrecipitationConsistency()
            ?.applyConsumerForecastProjection()
}
