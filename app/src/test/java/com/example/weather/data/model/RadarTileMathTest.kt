package com.example.weather.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RadarTileMathTest {
    @Test
    fun tokyoResolvesToExactTileAndSubTilePosition() {
        val position = radarTilePosition(35.6895, 139.6917, 9)

        assertEquals(454, position.tileX)
        assertEquals(201, position.tileY)
        assertEquals(0.6726, position.fractionX, 0.0005)
        assertEquals(0.5999, position.fractionY, 0.0005)
        assertEquals(172, position.pixelX())
        assertEquals(153, position.pixelY())
    }

    @Test
    fun subTilePositionIsNotTheTileCentre() {
        // Regression: the radar preview used to draw the pin in the middle of the tile,
        // which (combined with a squashed 3x3 grid) put "Tokyo" ~110 km north, near Utsunomiya.
        val position = radarTilePosition(35.6895, 139.6917, 8)
        val offCentreX = kotlin.math.abs(position.fractionX - 0.5)
        val offCentreY = kotlin.math.abs(position.fractionY - 0.5)
        assertTrue(offCentreX > 0.1 || offCentreY > 0.1)
    }

    @Test
    fun fractionsStayInsideTheTile() {
        listOf(
            24.3448 to 124.1572, // Ishigaki
            26.2124 to 127.6809, // Naha
            43.0621 to 141.3544, // Sapporo
            -33.8679 to 151.2073, // Sydney
        ).forEach { (lat, lon) ->
            for (zoom in 4..12) {
                val position = radarTilePosition(lat, lon, zoom)
                assertTrue(position.fractionX >= 0.0 && position.fractionX < 1.0)
                assertTrue(position.fractionY >= 0.0 && position.fractionY < 1.0)
                assertTrue(position.pixelX() in 0..255 && position.pixelY() in 0..255)
            }
        }
    }

    @Test
    fun shortNameDropsRegionSuffix() {
        assertEquals(
            "シドニー",
            WeatherLocation("シドニー (ニューサウスウェールズ州 / オーストラリア)", -33.87, 151.21, "AU").shortName(),
        )
        assertEquals("東京", WeatherLocation("東京", 35.68, 139.69, "JP").shortName())
        assertEquals("大阪", WeatherLocation("大阪（大阪府）", 34.69, 135.50, "JP").shortName())
    }
}
