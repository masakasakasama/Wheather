package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JmaRadarClientTest {
    private val client = JmaRadarClient(noNetworkHttpClient(), Json { ignoreUnknownKeys = true })

    @Test
    fun overseasLocationDoesNotRequestJmaRadarTiles() = runBlocking {
        val result = client.latestPrecipitation(
            WeatherLocation("釜山", 35.1796, 129.0756, countryCode = "KR"),
        )

        assertNull(result)
    }

    @Test
    fun onlyAnEntirelyTransparentBlackTileIsBlank() {
        assertTrue(isBlankRadarTile(IntArray(16)))
        assertFalse(isBlankRadarTile(IntArray(16).also { it[7] = 0x00FFFFFF }))
        assertFalse(isBlankRadarTile(IntArray(0)))
    }

    private fun noNetworkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { throw AssertionError("Overseas location must not call JMA radar APIs") }
        .build()
}
