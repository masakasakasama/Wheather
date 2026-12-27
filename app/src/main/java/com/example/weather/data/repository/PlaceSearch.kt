package com.example.weather.data.repository

import com.example.weather.data.api.OpenMeteoGeocodingClient
import com.example.weather.data.api.PhotonGeocodingClient
import com.example.weather.data.api.PlatformPlaceSearch
import com.example.weather.data.model.LocationSearchResult
import com.example.weather.data.model.identityKey
import com.example.weather.data.model.mergePlaceCandidates
import com.example.weather.data.model.toWeatherLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal class PlaceSearch(
    private val openMeteo: OpenMeteoGeocodingClient,
    private val photon: PhotonGeocodingClient,
    private val platform: PlatformPlaceSearch,
) {
    /**
     * Exact Open-Meteo name search first. When it finds nothing (typically a misspelling
     * such as "hiderberg"), ask typo-tolerant searches (the phone's geocoder and Photon)
     * for the intended place, then re-query Open-Meteo with the corrected spelling so the
     * place gets the usual Japanese label.
     */
    suspend fun search(query: String): Result<LocationSearchResult> = runCatching {
        val exact = runCatching { openMeteo.search(query) }
        exact.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return@runCatching LocationSearchResult(it) }

        val suggestions = coroutineScope {
            val platformPlaces = async { runCatching { platform.search(query) }.getOrDefault(emptyList()) }
            val photonPlaces = async { runCatching { photon.search(query) }.getOrDefault(emptyList()) }
            mergePlaceCandidates(platformPlaces.await(), photonPlaces.await())
        }
        if (suggestions.isEmpty()) {
            // Surface a network failure of the main search instead of "not found".
            exact.getOrThrow()
            return@runCatching LocationSearchResult(emptyList())
        }
        val matchesByName = coroutineScope {
            suggestions.map { it.searchName }.distinct().associateWith { name ->
                async { runCatching { openMeteo.search(name) }.getOrDefault(emptyList()) }
            }.mapValues { (_, pending) -> pending.await() }
        }
        val locations = suggestions
            .map { it.toWeatherLocation(matchesByName[it.searchName].orEmpty()) }
            .distinctBy { it.identityKey() }
        LocationSearchResult(locations, isSuggestion = true)
    }
}
