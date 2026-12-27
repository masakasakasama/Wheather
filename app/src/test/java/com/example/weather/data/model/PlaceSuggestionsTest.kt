package com.example.weather.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceSuggestionsTest {
    private val heidelbergDe = PlaceCandidate("Heidelberg", "Heidelberg", 49.4093, 8.6937, "DE", "Baden-Württemberg")
    private val heidelbergZa = PlaceCandidate("Heidelberg", "Heidelberg", -26.5017, 28.3592, "ZA", "Gauteng")

    @Test
    fun mergeKeepsSourceOrderAndDropsSamePlaceFromSecondSource() {
        val platform = listOf(heidelbergDe.copy(displayName = "ハイデルベルク", latitude = 49.3988, longitude = 8.6724))
        val photon = listOf(heidelbergDe, heidelbergZa)

        val merged = mergePlaceCandidates(platform, photon)

        assertEquals(listOf("ハイデルベルク", "Heidelberg"), merged.map { it.displayName })
        assertEquals(listOf("DE", "ZA"), merged.map { it.countryCode })
    }

    @Test
    fun correctedSpellingUsesNearestOpenMeteoLabel() {
        val openMeteo = listOf(
            WeatherLocation("ハイデルベルク (ハウテン州 / 南アフリカ)", -26.5, 28.35, "ZA"),
            WeatherLocation("ハイデルベルク (バーデン＝ヴュルテンベルク州 / ドイツ)", 49.40768, 8.69079, "DE"),
        )

        val location = heidelbergDe.toWeatherLocation(openMeteo)

        assertEquals("ハイデルベルク (バーデン＝ヴュルテンベルク州 / ドイツ)", location.name)
        assertEquals("DE", location.countryCode)
    }

    @Test
    fun withoutOpenMeteoMatchLabelUsesJapaneseCountryName() {
        val location = heidelbergDe.toWeatherLocation(emptyList())

        assertEquals("Heidelberg (Baden-Württemberg / ドイツ)", location.name)
        assertEquals(49.4093, location.latitude)
    }

    @Test
    fun farAwayOpenMeteoResultIsNotUsed() {
        val openMeteo = listOf(WeatherLocation("ハイデルベルク (ハウテン州 / 南アフリカ)", -26.5, 28.35, "ZA"))

        val location = heidelbergDe.toWeatherLocation(openMeteo)

        assertEquals("Heidelberg (Baden-Württemberg / ドイツ)", location.name)
    }

    @Test
    fun countryNameIsNullForMalformedCodesAndIgnoresCase() {
        assertNull(japaneseCountryName("1!"))
        assertNull(japaneseCountryName(""))
        assertNull(japaneseCountryName(null))
        assertEquals("不明な地域", japaneseCountryName("ZZ"))
        assertEquals("ドイツ", japaneseCountryName("de"))
        assertEquals("ドイツ", japaneseCountryName(" De "))
    }
}
