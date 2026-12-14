package com.example.weather.ui

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation

internal enum class Landmark(val layer: Float) { NONE(0f), TOKYO(1f), HEIDELBERG(2f) }

internal fun landmarkFor(place: WeatherLocation): Landmark {
    if (place.isDeviceLocation()) return Landmark.NONE
    val name = place.name.substringBefore('(').substringBefore('（').substringBefore(',')
        .substringBefore('、').trim().lowercase()
    return when {
        place.latitude in 35.5..35.87 && place.longitude in 139.50..139.96 &&
            name in setOf("東京", "東京都", "東京市", "東京23区", "tokyo", "tōkyō", "tokyo-to") -> Landmark.TOKYO
        place.latitude in 49.30..49.48 && place.longitude in 8.55..8.85 &&
            name in setOf("ハイデルベルク", "ハイデルベルグ", "ハイデルベルク市", "heidelberg") -> Landmark.HEIDELBERG
        else -> Landmark.NONE
    }
}
