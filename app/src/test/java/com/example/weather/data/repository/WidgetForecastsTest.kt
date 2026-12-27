package com.example.weather.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.example.weather.data.api.AirQualityClient
import com.example.weather.data.api.JmaAmedasClient
import com.example.weather.data.api.OpenMeteoClient
import com.example.weather.data.api.RainRadars
import com.example.weather.data.cache.WeatherCache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

class WidgetForecastsTest {
    private val preferences = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
    private val cache = WeatherCache(preferences, Json)
    private var redraws = 0
    private var fixes = 0

    private fun widgetForecasts(vararg ids: Int): WidgetForecasts {
        val httpClient = OkHttpClient.Builder()
            .addInterceptor { throw AssertionError("No forecast is requested without a location") }
            .build()
        val host = object : WidgetHost {
            override fun installedIds() = ids.toSet()

            override suspend fun redraw() {
                redraws++
            }
        }
        return WidgetForecasts(
            host = host,
            store = cache.widgets,
            forecasts = ForecastFetcher(
                OpenMeteoClient(httpClient, Json),
                AirQualityClient(httpClient, Json),
                JmaAmedasClient(httpClient, Json),
                RainRadars(emptyList()),
                TemperatureConsensusEngine(),
                cache::readTemperatureAccuracyOnce,
            ),
            currentLocation = {
                fixes++
                null
            },
            placeName = { null },
        )
    }

    @Test
    fun nothingIsRequestedWithoutAnInstalledWidget() = runBlocking {
        widgetForecasts().refreshWidgets(null)

        assertEquals(0, fixes)
        assertEquals(0, redraws)
    }

    @Test
    fun aMissingFixMarksTheCurrentWidgetFailedAndRedraws() = runBlocking {
        widgetForecasts(1).refreshWidgets(null)

        assertEquals(1, fixes)
        assertEquals(1, redraws)
        assertTrue(cache.widgets.state(1).first().failed)
    }
}
