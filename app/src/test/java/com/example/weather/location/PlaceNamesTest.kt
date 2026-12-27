package com.example.weather.location

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceNamesTest {
    @Test
    fun placeLabelPrefersMunicipality() {
        assertEquals("渋谷区", placeLabel("渋谷区", "神南", null, "東京都"))
        assertEquals("神南", placeLabel(" ", "神南", null, "東京都"))
        assertEquals("東京都", placeLabel(null, null, "", "東京都"))
        assertNull(placeLabel(null, null, null, null))
    }
}
