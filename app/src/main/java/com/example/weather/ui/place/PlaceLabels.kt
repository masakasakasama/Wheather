package com.example.weather.ui.place

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.shortName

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

/** Older saved places can lack a country code. Resolve known cities by name and coordinates. */
internal fun WeatherLocation.flagEmoji(): String? {
    val code = when (landmarkFor(this)) {
        Landmark.SYDNEY -> "AU"
        Landmark.HEIDELBERG, Landmark.MUNICH -> "DE"
        Landmark.TOKYO -> "JP"
        Landmark.NONE -> countryCode?.takeIf { it.isNotBlank() } ?: if (isInJapan()) "JP" else null
    }
    return flagEmoji(code)
}

/** "DE" → 🇩🇪 (two regional indicator symbols). Null for anything that is not a 2-letter code. */
internal fun flagEmoji(countryCode: String?): String? {
    val code = countryCode?.trim()?.uppercase() ?: return null
    if (code.length != 2 || code.any { it !in 'A'..'Z' }) return null
    val first = Character.toChars(0x1F1E6 + (code[0] - 'A'))
    val second = Character.toChars(0x1F1E6 + (code[1] - 'A'))
    return String(first) + String(second)
}
