package com.example.weather.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomePresentationTest {
    @Test
    fun placeLabelPrefersMunicipality() {
        assertEquals("渋谷区", HomePresentation.placeLabel("渋谷区", "神南", null, "東京都"))
        assertEquals("神南", HomePresentation.placeLabel(" ", "神南", null, "東京都"))
        assertEquals("東京都", HomePresentation.placeLabel(null, null, "", "東京都"))
        assertNull(HomePresentation.placeLabel(null, null, null, null))
    }

    @Test
    fun flagEmojiFromCountryCode() {
        assertEquals("\uD83C\uDDE9\uD83C\uDDEA", HomePresentation.flagEmoji("DE"))
        assertEquals("\uD83C\uDDEF\uD83C\uDDF5", HomePresentation.flagEmoji("jp"))
        assertNull(HomePresentation.flagEmoji(null))
        assertNull(HomePresentation.flagEmoji("DEU"))
        assertNull(HomePresentation.flagEmoji("1A"))
    }
}
