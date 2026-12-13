package com.example.weather.ui

internal enum class WeatherScene(val label: String) {
    CLEAR("快晴"), PARTLY("晴れ時々くもり"), CLOUDY("くもり"), FOG("霧"),
    DRIZZLE("霧雨"), RAIN("雨"), SHOWER("にわか雨"), SNOW("雪"),
    SNOW_SHOWER("にわか雪"), STORM("雷雨"), UNKNOWN("不明")
}

internal fun weatherScene(code: Int?): WeatherScene = when (code) {
    0 -> WeatherScene.CLEAR
    1, 2 -> WeatherScene.PARTLY
    3 -> WeatherScene.CLOUDY
    45, 48 -> WeatherScene.FOG
    51, 53, 55, 56, 57 -> WeatherScene.DRIZZLE
    61, 63, 65, 66, 67 -> WeatherScene.RAIN
    80, 81, 82 -> WeatherScene.SHOWER
    71, 73, 75, 77 -> WeatherScene.SNOW
    85, 86 -> WeatherScene.SNOW_SHOWER
    95, 96, 99 -> WeatherScene.STORM
    else -> WeatherScene.UNKNOWN
}

internal val WeatherScene.hasRain: Boolean
    get() = this == WeatherScene.DRIZZLE || this == WeatherScene.RAIN ||
        this == WeatherScene.SHOWER || this == WeatherScene.STORM

internal fun WeatherScene.step(delta: Int): WeatherScene {
    val scenes = WeatherScene.entries
    return scenes[Math.floorMod(ordinal + delta, scenes.size)]
}
