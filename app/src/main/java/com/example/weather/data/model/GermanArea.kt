package com.example.weather.data.model

/** The provider name stored with a DWD measurement. */
internal const val DWD_PROVIDER = "ドイツ気象局"

/**
 * Where DWD's station forecasts and measurements are used. The device location has no country
 * code, so it is judged by a box around Germany.
 */
internal fun WeatherLocation.isInGermanForecastArea(): Boolean {
    countryCode?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.equals("DE", ignoreCase = true) }
    return latitude in 47.2..55.1 && longitude in 5.8..15.1
}
