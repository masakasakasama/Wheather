package com.example.weather.data.model

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

/**
 * Exact Web Mercator position of a coordinate at a slippy-map zoom level.
 * [tileX]/[tileY] are the containing tile; [fractionX]/[fractionY] are the
 * position inside that tile in the range [0, 1).
 */
data class RadarTilePosition(
    val zoom: Int,
    val tileX: Int,
    val tileY: Int,
    val fractionX: Double,
    val fractionY: Double,
) {
    fun pixelX(tileSizePx: Int = 256): Int = floor(fractionX * tileSizePx).toInt()
    fun pixelY(tileSizePx: Int = 256): Int = floor(fractionY * tileSizePx).toInt()
}

fun radarTilePosition(latitude: Double, longitude: Double, zoom: Int): RadarTilePosition {
    val tileCount = 1 shl zoom
    val x = (longitude + 180.0) / 360.0 * tileCount
    val latitudeRadians = latitude * PI / 180.0
    val y = (1.0 - asinh(tan(latitudeRadians)) / PI) / 2.0 * tileCount
    val tileX = floor(x).toInt()
    val tileY = floor(y).toInt()
    return RadarTilePosition(
        zoom = zoom,
        tileX = tileX,
        tileY = tileY,
        fractionX = x - tileX,
        fractionY = y - tileY,
    )
}

fun WeatherLocation.radarTilePosition(zoom: Int): RadarTilePosition =
    radarTilePosition(latitude, longitude, zoom)

/** Short label for chips and headers: "シドニー (ニューサウスウェールズ州 / …)" -> "シドニー". */
fun WeatherLocation.shortName(): String =
    name.substringBefore(" (").substringBefore("（").trim().ifEmpty { name }
