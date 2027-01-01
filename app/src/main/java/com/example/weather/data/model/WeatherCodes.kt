package com.example.weather.data.model

/** Every reading of a WMO weather code starts here, so the code numbers live in this file only. */
internal enum class WeatherScene {
    CLEAR, PARTLY, CLOUDY, FOG,
    DRIZZLE, RAIN, SHOWER, SNOW,
    SNOW_SHOWER, STORM, UNKNOWN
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

internal fun isSnowCode(code: Int?): Boolean =
    weatherScene(code).let { it == WeatherScene.SNOW || it == WeatherScene.SNOW_SHOWER }

internal fun isRainCode(code: Int?): Boolean = weatherScene(code).let {
    it == WeatherScene.DRIZZLE || it == WeatherScene.RAIN || it == WeatherScene.SHOWER
}

/** Freezing drizzle and freezing rain. */
internal fun isFreezingRainCode(code: Int?): Boolean = code == 56 || code == 57 || code == 66 || code == 67

internal fun isThunderCode(code: Int?): Boolean = weatherScene(code) == WeatherScene.STORM

internal fun Int?.isWetConditionCode(): Boolean = isSnowCode(this) || isRainCode(this) || isThunderCode(this)

internal fun weatherLabel(code: Int?): String = when (weatherScene(code)) {
    WeatherScene.CLEAR -> "快晴"
    WeatherScene.PARTLY -> "晴れ時々くもり"
    WeatherScene.CLOUDY -> "くもり"
    WeatherScene.FOG -> "霧"
    WeatherScene.DRIZZLE -> "霧雨"
    WeatherScene.RAIN -> "雨"
    WeatherScene.SNOW -> "雪"
    WeatherScene.SHOWER -> "にわか雨"
    WeatherScene.SNOW_SHOWER -> "にわか雪"
    WeatherScene.STORM -> "雷雨"
    WeatherScene.UNKNOWN -> "不明"
}

/** The one-colour icons of the lock screen widgets. Only a clear sky looks different at night. */
internal enum class MonoIcon { CLEAR_DAY, CLEAR_NIGHT, PARTLY, CLOUDY, FOG, RAIN, SNOW, THUNDER }

internal fun monoIcon(code: Int?, night: Boolean): MonoIcon? = when {
    isThunderCode(code) -> MonoIcon.THUNDER
    isSnowCode(code) -> MonoIcon.SNOW
    isRainCode(code) -> MonoIcon.RAIN
    else -> when (weatherScene(code)) {
        WeatherScene.CLEAR -> if (night) MonoIcon.CLEAR_NIGHT else MonoIcon.CLEAR_DAY
        WeatherScene.PARTLY -> MonoIcon.PARTLY
        WeatherScene.CLOUDY -> MonoIcon.CLOUDY
        WeatherScene.FOG -> MonoIcon.FOG
        else -> null
    }
}
