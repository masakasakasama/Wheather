package com.example.weather.ui

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.shortName

internal enum class Landmark(val layer: Float) { NONE(0f), TOKYO(1f), HEIDELBERG(2f), SYDNEY(3f), MUNICH(4f) }

internal fun landmarkFor(place: WeatherLocation): Landmark {
    if (place.isDeviceLocation()) return Landmark.NONE
    val name = place.name.substringBefore('(').substringBefore('（').substringBefore(',')
        .substringBefore('、').trim().lowercase()
    return when {
        place.latitude in 35.5..35.87 && place.longitude in 139.50..139.96 &&
            name in setOf("東京", "東京都", "東京市", "東京23区", "tokyo", "tōkyō", "tokyo-to") -> Landmark.TOKYO
        place.latitude in 49.30..49.48 && place.longitude in 8.55..8.85 &&
            name in setOf("ハイデルベルク", "ハイデルベルグ", "ハイデルベルク市", "heidelberg") -> Landmark.HEIDELBERG
        place.latitude in -34.20..-33.55 && place.longitude in 150.70..151.40 &&
            name in setOf("シドニー", "シドニー市", "sydney", "city of sydney") -> Landmark.SYDNEY
        place.latitude in 48.02..48.27 && place.longitude in 11.35..11.82 &&
            name in setOf("ミュンヘン", "ミュンヘン市", "munich", "münchen", "muenchen", "munchen") -> Landmark.MUNICH
        else -> Landmark.NONE
    }
}

// Keep the stored name and coordinates intact for selection, cache keys and search.
internal fun WeatherLocation.displayCity(): String = when (landmarkFor(this)) {
    Landmark.HEIDELBERG -> "Heidelberg"
    Landmark.MUNICH -> "Munich"
    Landmark.SYDNEY -> "Sydney"
    else -> when (val city = shortName()) {
        "マニラ" -> "Manila"
        "ロンドン" -> "London"
        "パリ" -> "Paris"
        "ニューヨーク" -> "New York"
        "ベルリン" -> "Berlin"
        "フランクフルト" -> "Frankfurt"
        "ワルシャワ" -> "Warsaw"
        "ハノイ" -> "Hanoi"
        else -> city
    }
}

internal fun WeatherLocation.displayWithRegion(): String {
    val city = displayCity()
    return if (city == shortName()) name else city + name.removePrefix(shortName())
}
