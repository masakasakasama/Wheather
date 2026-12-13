package com.example.weather.data.api

import com.example.weather.data.model.PlaceCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Typo-tolerant worldwide place search (Photon by komoot, OpenStreetMap data).
 * Used only when Open-Meteo's exact name search finds nothing, so a misspelling
 * such as "hiderberg" still finds Heidelberg.
 */
class PhotonGeocodingClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun search(query: String): List<PlaceCandidate> = withContext(Dispatchers.IO) {
        val normalized = query.trim()
        if (normalized.length < 2) return@withContext emptyList()
        val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", normalized)
            .addQueryParameter("limit", "15")
            .addQueryParameter("lang", "en")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PersonalWeather/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Photon request failed: HTTP ${response.code}")
            val body = response.body?.string() ?: throw IOException("Photon response was empty")
            parsePhotonPlaces(json, body)
        }
    }
}

/** Settlements and administrative areas only: no shops, streets or POIs named like the query. */
private val PlaceValues = setOf(
    "city", "town", "village", "hamlet", "municipality", "borough", "suburb", "quarter",
    "county", "district", "state", "province", "region", "island", "locality",
)

internal fun parsePhotonPlaces(json: Json, body: String): List<PlaceCandidate> =
    json.decodeFromString<PhotonResponse>(body).features.mapNotNull { feature ->
        val properties = feature.properties
        val name = properties.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val isPlace = (properties.osmKey == "place" && properties.osmValue in PlaceValues) ||
            (properties.osmKey == "boundary" && properties.osmValue == "administrative")
        if (!isPlace) return@mapNotNull null
        val coordinates = feature.geometry?.coordinates ?: return@mapNotNull null
        if (coordinates.size < 2) return@mapNotNull null
        PlaceCandidate(
            searchName = name,
            displayName = name,
            latitude = coordinates[1],
            longitude = coordinates[0],
            countryCode = properties.countryCode,
            adminArea = properties.state,
        )
    }

@Serializable
private data class PhotonResponse(val features: List<PhotonFeature> = emptyList())

@Serializable
private data class PhotonFeature(
    val geometry: PhotonGeometry? = null,
    val properties: PhotonProperties = PhotonProperties(),
)

@Serializable
private data class PhotonGeometry(val coordinates: List<Double> = emptyList())

@Serializable
private data class PhotonProperties(
    val name: String? = null,
    val state: String? = null,
    @SerialName("countrycode") val countryCode: String? = null,
    @SerialName("osm_key") val osmKey: String? = null,
    @SerialName("osm_value") val osmValue: String? = null,
)
