package com.example.weather.data.cache

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.weatherDataStore by preferencesDataStore(name = "weather")

data class WidgetWeatherState(
    val selectedLocation: WeatherLocation,
    val snapshot: WeatherSnapshot?,
    val previous: Boolean,
    val failed: Boolean,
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

class WeatherCache(
    private val context: Context,
    private val json: Json,
) {
    private val snapshotKey = stringPreferencesKey("weather_snapshot")
    private val lastDevice = stringPreferencesKey("widget_last_device")
    private val lastPinned = stringPreferencesKey("widget_last_pinned")
    private val refreshFailed = booleanPreferencesKey("widget_refresh_failed")
    private val fixUnavailable = booleanPreferencesKey("widget_fix_unavailable")
    private val locationKey = stringPreferencesKey("selected_location")
    private val savedLocationsKey = stringPreferencesKey("saved_locations")
    private val notificationSettingsKey = stringPreferencesKey("notification_settings")
    private val temperatureAccuracyKey = stringPreferencesKey("temperature_accuracy")

    val snapshot: Flow<WeatherSnapshot?> = context.weatherDataStore.data.map { preferences ->
        preferences[snapshotKey]?.let(::decodeConsistentSnapshot)
    }

    private val storedLocation: Flow<WeatherLocation?> = context.weatherDataStore.data.map { preferences ->
        preferences[locationKey]?.let { runCatching { json.decodeFromString<WeatherLocation>(it) }.getOrNull() }
    }

    val selectedLocation: Flow<WeatherLocation> = storedLocation.map { it ?: PresetLocations.first() }

    // No explicit choice is different from pinning the first preset, even if a widget cached weather.
    suspend fun readStoredLocationOnce(): WeatherLocation? = storedLocation.first()

    val savedLocations: Flow<List<WeatherLocation>> = context.weatherDataStore.data.map { preferences ->
        preferences[savedLocationsKey]
            ?.let { runCatching { json.decodeFromString<List<WeatherLocation>>(it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?.canonicalizedSavedLocations()
            ?: PresetLocations
    }

    val notificationSettings: Flow<NotificationSettings> = context.weatherDataStore.data.map { preferences ->
        preferences[notificationSettingsKey]
            ?.let { runCatching { json.decodeFromString<NotificationSettings>(it) }.getOrNull() }
            ?: NotificationSettings()
    }

    suspend fun readSnapshotOnce(): WeatherSnapshot? = snapshot.first()

    private fun Preferences.selection() = this[locationKey]
        ?.let { runCatching { json.decodeFromString<WeatherLocation>(it) }.getOrNull() }
        ?: PresetLocations.first()

    // One atomic preferences read, independent of the network/refresh mutex. The normal
    // snapshot is also the upgrade path for widgets installed before this cache existed.
    val widgetWeather: Flow<WidgetWeatherState> = context.weatherDataStore.data.map { prefs ->
        val selected = prefs.selection()
        val latest = prefs[snapshotKey]?.let(::decodeConsistentSnapshot)
        val backup = if (latest?.location?.sameSavedPlaceAs(selected) == true) null else
            prefs[if (selected.isDeviceLocation()) lastDevice else lastPinned]?.let(::decodeConsistentSnapshot)
        widgetState(selected, latest, backup, prefs[refreshFailed] == true, prefs[fixUnavailable] == true)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    suspend fun markFailed(requested: WeatherLocation, locationFailure: Boolean = false) {
        context.weatherDataStore.edit { prefs ->
            if (prefs.selection() == requested) {
                prefs[if (locationFailure) fixUnavailable else refreshFailed] = true
            }
        }
    }

    suspend fun readLocationOnce(): WeatherLocation = selectedLocation.first()

    suspend fun readSavedLocationsOnce(): List<WeatherLocation> = savedLocations.first()

    suspend fun readNotificationSettingsOnce(): NotificationSettings = notificationSettings.first()

    suspend fun readTemperatureAccuracyOnce(): TemperatureAccuracyState = context.weatherDataStore.data.map { preferences ->
        preferences[temperatureAccuracyKey]
            ?.let { runCatching { json.decodeFromString<TemperatureAccuracyState>(it) }.getOrNull() }
            ?: TemperatureAccuracyState()
    }.first()

    suspend fun saveSnapshot(snapshot: WeatherSnapshot) {
        val consistentSnapshot = snapshot
            .enforcePrecipitationConsistency()
            .applyConsumerForecastProjection()
        context.weatherDataStore.edit { preferences ->
            preferences[snapshotKey] = json.encodeToString(consistentSnapshot)
        }
    }

    suspend fun saveSnapshotAndTemperatureAccuracy(
        requested: WeatherLocation,
        snapshot: WeatherSnapshot,
        accuracyState: TemperatureAccuracyState,
    ): Boolean {
        val consistentSnapshot = snapshot
            .enforcePrecipitationConsistency()
            .applyConsumerForecastProjection()
        var published = false
        context.weatherDataStore.edit { prefs ->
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
            prefs.remove(refreshFailed)
            published = true
        }
        return published
    }

    suspend fun saveLocation(location: WeatherLocation) {
        context.weatherDataStore.edit { preferences ->
            if (preferences.selection() != location) preferences.remove(refreshFailed)
            if (location.isDeviceLocation()) preferences.remove(fixUnavailable)
            preferences[locationKey] = json.encodeToString(location)
        }
    }

    suspend fun saveLocations(locations: List<WeatherLocation>) {
        context.weatherDataStore.edit { preferences ->
            preferences[savedLocationsKey] = json.encodeToString(locations.canonicalizedSavedLocations())
            for (key in listOf(lastDevice, lastPinned)) {
                val old = preferences[key]?.let(::decodeConsistentSnapshot)?.location ?: continue
                if (locations.none { it.sameSavedPlaceAs(old) }) preferences.remove(key)
            }
        }
    }

    suspend fun saveNotificationSettings(settings: NotificationSettings) {
        context.weatherDataStore.edit { preferences ->
            preferences[notificationSettingsKey] = json.encodeToString(settings)
        }
    }

    private fun decodeConsistentSnapshot(raw: String): WeatherSnapshot? =
        runCatching { json.decodeFromString<WeatherSnapshot>(raw) }
            .getOrNull()
            ?.enforcePrecipitationConsistency()
            ?.applyConsumerForecastProjection()
}
