package com.example.weather.ui.place

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceLabelsTest {
    @Test
    fun flagEmojiFromCountryCode() {
        assertEquals("\uD83C\uDDE9\uD83C\uDDEA", flagEmoji("DE"))
        assertEquals("\uD83C\uDDEF\uD83C\uDDF5", flagEmoji("jp"))
        assertNull(flagEmoji(null))
        assertNull(flagEmoji("DEU"))
        assertNull(flagEmoji("1A"))
    }
}
