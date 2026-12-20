package com.example.weather.ui

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInJapan

fun WeatherLocation.flagEmoji(): String? {
    val code = when (landmarkFor(this)) {
        Landmark.SYDNEY -> "AU"
        Landmark.HEIDELBERG, Landmark.MUNICH -> "DE"
        Landmark.TOKYO -> "JP"
        Landmark.NONE -> countryCode?.takeIf { it.isNotBlank() } ?: if (isInJapan()) "JP" else null
    }
    return HomePresentation.flagEmoji(code)
}
