package com.example.weather.ui

internal enum class GlobeWeather(val label: String) {
    CLEAR("快晴"), PARTLY("晴れ時々くもり"), CLOUDY("くもり"), FOG("霧"),
    DRIZZLE("霧雨"), RAIN("雨"), SHOWER("にわか雨"), SNOW("雪"),
    SNOW_SHOWER("にわか雪"), STORM("雷雨"), UNKNOWN("不明")
}

internal fun globeWeather(code: Int?): GlobeWeather = when (code) {
    0 -> GlobeWeather.CLEAR
    1, 2 -> GlobeWeather.PARTLY
    3 -> GlobeWeather.CLOUDY
    45, 48 -> GlobeWeather.FOG
    51, 53, 55, 56, 57 -> GlobeWeather.DRIZZLE
    61, 63, 65, 66, 67 -> GlobeWeather.RAIN
    80, 81, 82 -> GlobeWeather.SHOWER
    71, 73, 75, 77 -> GlobeWeather.SNOW
    85, 86 -> GlobeWeather.SNOW_SHOWER
    95, 96, 99 -> GlobeWeather.STORM
    else -> GlobeWeather.UNKNOWN
}
