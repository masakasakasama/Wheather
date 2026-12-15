package com.example.weather.data.cache

import android.content.Context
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
import com.example.weather.data.model.sameForecastPlaceAs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.weatherDataStore by preferencesDataStore(name = "weather")

data class WidgetWeatherState(
    val selectedLocation: WeatherLocation,
    val snapshot: WeatherSnapshot?,
)

class WeatherCache(
    private val context: Context,
    private val json: Json,
) {
    private val snapshotKey = stringPreferencesKey("weather_snapshot")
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

    suspend fun readWidgetWeatherOnce(): WidgetWeatherState = context.weatherDataStore.data.map { preferences ->
        val selected = preferences[locationKey]
            ?.let { runCatching { json.decodeFromString<WeatherLocation>(it) }.getOrNull() }
            ?: PresetLocations.first()
        val matchingSnapshot = preferences[snapshotKey]
            ?.let(::decodeConsistentSnapshot)
            ?.takeIf { it.location.sameForecastPlaceAs(selected) }
        WidgetWeatherState(selected, matchingSnapshot)
    }.first()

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
        snapshot: WeatherSnapshot,
        accuracyState: TemperatureAccuracyState,
    ) {
        val consistentSnapshot = snapshot
            .enforcePrecipitationConsistency()
            .applyConsumerForecastProjection()
        context.weatherDataStore.edit { preferences ->
            preferences[snapshotKey] = json.encodeToString(consistentSnapshot)
            preferences[temperatureAccuracyKey] = json.encodeToString(accuracyState)
        }
    }

    suspend fun saveLocation(location: WeatherLocation) {
        context.weatherDataStore.edit { preferences ->
            preferences[locationKey] = json.encodeToString(location)
        }
    }

    suspend fun saveLocations(locations: List<WeatherLocation>) {
        context.weatherDataStore.edit { preferences ->
            preferences[savedLocationsKey] = json.encodeToString(locations.canonicalizedSavedLocations())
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
