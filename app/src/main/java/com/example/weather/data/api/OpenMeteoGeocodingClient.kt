package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.identityKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** Exact place name search with Japanese labels (Open-Meteo geocoding). */
class OpenMeteoGeocodingClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun search(query: String): List<WeatherLocation> = withContext(Dispatchers.IO) {
        val normalized = query.trim()
        if (normalized.length < 2) return@withContext emptyList()
        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", normalized)
            .addQueryParameter("count", "10")
            .addQueryParameter("language", "ja")
            .addQueryParameter("format", "json")
            .build()
            .toString()
        json.decodeFromString<GeocodingResponse>(httpClient.getText(url, "Open-Meteo geocoding"))
            .results
            .map { it.toWeatherLocation() }
            .distinctBy { it.identityKey() }
    }
}

@Serializable
internal data class GeocodingResponse(
    val results: List<GeocodingResult> = emptyList(),
)

@Serializable
internal data class GeocodingResult(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String? = null,
    @SerialName("country_code") val countryCode: String? = null,
    @SerialName("admin1") val admin1: String? = null,
    @SerialName("admin2") val admin2: String? = null,
)

internal fun GeocodingResult.toWeatherLocation(): WeatherLocation {
    val area = listOfNotNull(admin1, country).distinct().joinToString(" / ")
    val label = if (area.isBlank()) name else "$name ($area)"
    return WeatherLocation(label, latitude, longitude, countryCode)
}
