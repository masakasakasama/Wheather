package com.example.weather.data.model

import kotlin.test.Test
import kotlin.test.assertEquals

class WeatherCodesTest {
    private data class Expected(val label: String, val snow: Boolean, val rain: Boolean, val thunder: Boolean)

    private fun dry(label: String) = Expected(label, snow = false, rain = false, thunder = false)
    private val drizzle = Expected("霧雨", snow = false, rain = true, thunder = false)
    private val rain = Expected("雨", snow = false, rain = true, thunder = false)
    private val shower = Expected("にわか雨", snow = false, rain = true, thunder = false)
    private val snow = Expected("雪", snow = true, rain = false, thunder = false)
    private val snowShower = Expected("にわか雪", snow = true, rain = false, thunder = false)
    private val storm = Expected("雷雨", snow = false, rain = false, thunder = true)

    private val table = mapOf(
        0 to dry("快晴"), 1 to dry("晴れ時々くもり"), 2 to dry("晴れ時々くもり"), 3 to dry("くもり"),
        45 to dry("霧"), 48 to dry("霧"),
        51 to drizzle, 53 to drizzle, 55 to drizzle, 56 to drizzle, 57 to drizzle,
        61 to rain, 63 to rain, 65 to rain, 66 to rain, 67 to rain,
        71 to snow, 73 to snow, 75 to snow, 77 to snow,
        80 to shower, 81 to shower, 82 to shower,
        85 to snowShower, 86 to snowShower,
        95 to storm, 96 to storm, 99 to storm,
    )

    @Test
    fun everyCodeHasTheExpectedLabelAndPrecipitationType() {
        for (code in (-1..100).toList() + null) {
            val expected = table[code] ?: dry("不明")
            val wet = expected.snow || expected.rain || expected.thunder

            assertEquals(expected.label, weatherLabel(code), "code=$code")
            assertEquals(expected.snow, isSnowCode(code), "code=$code")
            assertEquals(expected.rain, isRainCode(code), "code=$code")
            assertEquals(expected.thunder, isThunderCode(code), "code=$code")
            assertEquals(wet, code.isWetConditionCode(), "code=$code")
        }
    }
}
