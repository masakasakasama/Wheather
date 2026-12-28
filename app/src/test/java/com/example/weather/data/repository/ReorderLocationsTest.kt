package com.example.weather.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.example.weather.data.api.AirQualityClient
import com.example.weather.data.api.JmaAmedasClient
import com.example.weather.data.api.OpenMeteoClient
import com.example.weather.data.api.OpenMeteoGeocodingClient
import com.example.weather.data.api.PhotonGeocodingClient
import com.example.weather.data.api.PlatformPlaceSearch
import com.example.weather.data.api.RainRadars
import com.example.weather.data.cache.WeatherCache
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.identityKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

class ReorderLocationsTest {
    private var writes = 0
    private val preferences = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also {
                data.value = it
                writes++
            }
    }
    private val cache = WeatherCache(preferences, Json)
    private val tokyo = WeatherLocation("東京", 35.6764, 139.6500)
    private val osaka = WeatherLocation("大阪", 34.6937, 135.5023)

    private fun repository(): WeatherRepository {
        val httpClient = OkHttpClient.Builder()
            .addInterceptor { throw AssertionError("Reordering needs no network") }
            .build()
        val forecasts = ForecastFetcher(
            OpenMeteoClient(httpClient, Json),
            AirQualityClient(httpClient, Json),
            JmaAmedasClient(httpClient, Json),
            RainRadars(emptyList()),
            TemperatureConsensusEngine(),
            cache::readTemperatureAccuracyOnce,
        )
        val host = object : WidgetHost {
            override fun installedIds() = emptySet<Int>()

            override suspend fun redraw() = throw AssertionError("Widgets are not touched")
        }
        return WeatherRepository(
            cache,
            forecasts,
            PlaceSearch(
                OpenMeteoGeocodingClient(httpClient, Json),
                PhotonGeocodingClient(httpClient, Json),
                PlatformPlaceSearch(android.content.ContextWrapper(null)),
            ),
            WidgetForecasts(host, cache.widgets, forecasts, currentLocation = { null }, placeName = { null }),
        )
    }

    @Test
    fun theNewOrderIsStoredAndAnUnchangedOneIsNotWritten() = runBlocking {
        cache.saveLocations(listOf(tokyo, osaka))
        val repository = repository()
        writes = 0

        repository.reorderLocations(listOf(osaka.identityKey(), tokyo.identityKey()))
        repository.reorderLocations(listOf(osaka.identityKey(), tokyo.identityKey()))

        assertEquals(listOf(osaka, tokyo), cache.readSavedLocationsOnce())
        assertEquals(1, writes)
    }
}
