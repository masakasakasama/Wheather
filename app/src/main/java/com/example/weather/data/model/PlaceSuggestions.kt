package com.example.weather.data.model

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A place proposed by a typo-tolerant search (Photon / platform geocoder) when the
 * exact Open-Meteo name search found nothing, e.g. "hiderberg" -> Heidelberg.
 * [searchName] is the spelling to re-query Open-Meteo with, so the saved place gets
 * the same Japanese label as an exact search would give.
 */
data class PlaceCandidate(
    val searchName: String,
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
    val countryCode: String?,
    val adminArea: String? = null,
    val countryName: String? = null,
)

/** Result of a location search: [isSuggestion] is true when the results are spelling suggestions. */
data class LocationSearchResult(
    val locations: List<WeatherLocation>,
    val isSuggestion: Boolean = false,
)

/** Candidates closer than this are the same place found by two sources. */
const val SamePlaceDistanceKm = 10.0

/** Keeps the first candidate of each place, in source order, dropping later near-duplicates. */
fun mergePlaceCandidates(vararg sources: List<PlaceCandidate>, limit: Int = 8): List<PlaceCandidate> {
    val merged = mutableListOf<PlaceCandidate>()
    sources.forEach { source ->
        source.forEach { candidate ->
            val duplicate = merged.any {
                distanceKm(it.latitude, it.longitude, candidate.latitude, candidate.longitude) < SamePlaceDistanceKm
            }
            if (!duplicate) merged += candidate
        }
    }
    return merged.take(limit)
}

/**
 * The saved location for [candidate]: the nearest Open-Meteo result for the corrected
 * spelling (Japanese label, same as an exact search) when one lies within
 * [SamePlaceDistanceKm]; otherwise a label built from the candidate itself.
 */
fun PlaceCandidate.toWeatherLocation(openMeteoMatches: List<WeatherLocation>): WeatherLocation {
    openMeteoMatches
        .map { it to distanceKm(latitude, longitude, it.latitude, it.longitude) }
        .filter { (_, km) -> km < SamePlaceDistanceKm }
        .minByOrNull { (_, km) -> km }
        ?.let { (match, _) -> return match }
    val country = countryName?.takeIf { it.isNotBlank() } ?: japaneseCountryName(countryCode)
    val area = listOfNotNull(adminArea?.takeIf { it.isNotBlank() }, country)
        .distinct()
        .filter { it != displayName }
        .joinToString(" / ")
    val label = if (area.isBlank()) displayName else "$displayName ($area)"
    return WeatherLocation(label, latitude, longitude, countryCode?.uppercase(Locale.ROOT))
}

fun japaneseCountryName(countryCode: String?): String? {
    val code = countryCode?.trim()?.takeIf { it.length == 2 } ?: return null
    return Locale("", code.uppercase(Locale.ROOT)).getDisplayCountry(Locale.JAPAN)
        .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
}

fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * 6371.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
