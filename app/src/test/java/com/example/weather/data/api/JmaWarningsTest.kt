package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class JmaWarningsTest {
    private fun document(vararg areas: Pair<String, List<Pair<String, String>>>) = Json.parseToJsonElement(
        areas.joinToString(prefix = """{"headlineText":"見出し","areaTypes":[{"areas":[""", postfix = "]}]}") {
            (areaCode, warnings) ->
            val items = warnings.joinToString { (code, status) -> """{"code":"$code","status":"$status"}""" }
            """{"code":"$areaCode","warnings":[$items]}"""
        },
    ).jsonObject

    private val tokyo = LocalWarningArea("東京地方", setOf("130010"), listOf("131"))

    @Test
    fun liftedWarningsAreIgnoredAndTakeTheHeadlineWithThem() {
        val summary = parseJmaWarnings(document("130010" to listOf("03" to "解除")), null)

        assertEquals(emptyList(), summary.activeWarnings)
        assertNull(summary.headline)
    }

    @Test
    fun emergencyWarningsComeBeforeWarningsAndAdvisories() {
        val summary = parseJmaWarnings(
            document("130010" to listOf("14" to "発表", "03" to "継続", "33" to "発表")),
            null,
        )

        assertEquals(listOf("大雨特別警報", "大雨警報", "雷注意報"), summary.activeWarnings)
        assertEquals("見出し", summary.headline)
    }

    @Test
    fun onlyTheLocalAreaCounts() {
        val summary = parseJmaWarnings(
            document("130020" to listOf("05" to "発表"), "1310100" to listOf("14" to "発表")),
            tokyo,
        )

        assertEquals(listOf("雷注意報"), summary.activeWarnings)
        assertEquals("東京地方", summary.areaName)
    }

    @Test
    fun anUnknownCodeIsStillShown() {
        val summary = parseJmaWarnings(document("130010" to listOf("99" to "発表")), null)

        assertEquals(listOf("警報・注意報99"), summary.activeWarnings)
    }

    @Test
    fun theNearestOfficeIsChosen() {
        assertEquals("270000", nearestJmaOffice(WeatherLocation("梅田", 34.70, 135.50, "JP")).code)
        assertEquals("016000", nearestJmaOffice(WeatherLocation("札幌", 43.07, 141.35, "JP")).code)
    }

    @Test
    fun tokyoIslandsAndMainlandHaveSeparateAreas() {
        val tokyoOffice = nearestJmaOffice(WeatherLocation("東京", 35.68, 139.77, "JP"))
        fun areaName(latitude: Double, longitude: Double) =
            localWarningArea(tokyoOffice, WeatherLocation("", latitude, longitude, "JP"))?.name

        assertEquals("東京地方", areaName(35.68, 139.77))
        assertEquals("伊豆諸島北部", areaName(34.75, 139.36))
        assertEquals("伊豆諸島南部", areaName(33.11, 139.79))
        assertEquals("小笠原諸島", areaName(27.09, 142.19))
    }

    @Test
    fun otherOfficesAreNotNarrowedDown() {
        val osaka = WeatherLocation("大阪", 34.69, 135.50, "JP")

        assertNull(localWarningArea(nearestJmaOffice(osaka), osaka))
    }
}
