package com.example.weather.data.model

import kotlinx.serialization.Serializable
import kotlin.math.round

@Serializable
data class WeatherLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val countryCode: String? = null,
)

private const val DeviceLocationName = "現在地"

fun WeatherLocation.isDeviceLocation(): Boolean = name == DeviceLocationName

fun WeatherLocation.isInJapan(): Boolean {
    countryCode?.trim()?.takeIf { it.isNotEmpty() }?.let {
        return it.equals("JP", ignoreCase = true)
    }
    return isWithinJapanCoordinateFallback()
}

private fun WeatherLocation.isWithinJapanCoordinateFallback(): Boolean =
    (latitude in 30.0..34.9 && longitude in 129.0..132.6) || // Kyushu and nearby islands
        (latitude in 32.5..36.1 && longitude in 132.0..137.6) || // Shikoku and western Honshu
        (latitude in 34.0..41.8 && longitude in 135.0..142.6) || // Central and northern Honshu
        (latitude in 41.0..46.6 && longitude in 139.0..146.1) || // Hokkaido
        (latitude in 33.8..34.8 && longitude in 128.8..130.0) || // Tsushima
        (latitude in 35.5..37.0 && longitude in 132.5..134.6) || // Oki Islands
        (latitude in 24.0..30.9 && longitude in 122.5..132.6) || // Nansei Islands
        (latitude in 20.0..28.6 && longitude in 136.0..154.5) // Ogasawara and remote islands

fun WeatherLocation.identityKey(): String {
    if (isDeviceLocation()) return "device-location"
    return "${latitude.coordinateKey()},${longitude.coordinateKey()}"
}

fun WeatherLocation.forecastAreaKey(): String {
    return "${latitude.areaCoordinateKey()},${longitude.areaCoordinateKey()}"
}

fun WeatherLocation.sameSavedPlaceAs(other: WeatherLocation): Boolean = identityKey() == other.identityKey()

fun WeatherLocation.sameForecastPlaceAs(other: WeatherLocation): Boolean {
    return if (isDeviceLocation() && other.isDeviceLocation()) {
        forecastAreaKey() == other.forecastAreaKey()
    } else {
        sameSavedPlaceAs(other)
    }
}

fun List<WeatherLocation>.canonicalizedSavedLocations(): List<WeatherLocation> {
    val canonical = mutableListOf<WeatherLocation>()
    forEach { location ->
        val existingIndex = canonical.indexOfFirst { it.sameSavedPlaceAs(location) }
        if (existingIndex < 0) {
            canonical += location
        } else if (location.isDeviceLocation()) {
            // Keep the original list position, but use the newest GPS coordinates.
            canonical[existingIndex] = location
        }
    }
    return canonical
}

/** Sorts by [keys] (identity keys). Places not named follow in their current order. */
fun List<WeatherLocation>.reorderedBy(keys: List<String>): List<WeatherLocation> {
    val rank = keys.withIndex().associate { (index, key) -> key to index }
    return sortedBy { rank[it.identityKey()] ?: keys.size }
}

private fun Double.coordinateKey(): Long = round(this * 10_000.0).toLong()

private fun Double.areaCoordinateKey(): Long = round(this * 100.0).toLong()

/** Short label for chips and headers: "シドニー (ニューサウスウェールズ州 / …)" -> "シドニー". */
fun WeatherLocation.shortName(): String =
    name.substringBefore(" (").substringBefore("（").trim().ifEmpty { name }

val PresetLocations = listOf(
    WeatherLocation("東京駅", 35.681236, 139.767125, countryCode = "JP"),
    WeatherLocation("東京", 35.6764, 139.6500, countryCode = "JP"),
    WeatherLocation("横浜", 35.4437, 139.6380, countryCode = "JP"),
    WeatherLocation("大阪", 34.6937, 135.5023, countryCode = "JP"),
    WeatherLocation("名古屋", 35.1815, 136.9066, countryCode = "JP"),
    WeatherLocation("福岡", 33.5902, 130.4017, countryCode = "JP"),
    WeatherLocation("札幌", 43.0618, 141.3545, countryCode = "JP"),
)
