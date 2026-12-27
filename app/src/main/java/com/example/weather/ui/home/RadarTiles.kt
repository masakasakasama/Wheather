package com.example.weather.ui.home

import android.graphics.Bitmap
import android.util.LruCache
import com.example.weather.AppServices
import com.example.weather.data.api.RadarFrame
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.radarTilePosition
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException

internal suspend fun loadRadar(location: WeatherLocation, zoom: Int): RadarUiState.Ready {
    val client = AppServices.radarClient
    require(zoom in SupportedRadarZooms)
    val frame = client.latestFrame()
    val tileCount = 1 shl zoom
    val position = location.radarTilePosition(zoom)
    val centerX = position.tileX.floorMod(tileCount)
    val centerY = position.tileY
    val tiles = coroutineScope {
        (-1..1).flatMap { dy ->
            (-1..1).map { dx ->
                async {
                    val x = (centerX + dx).floorMod(tileCount)
                    val y = centerY + dy
                    val radarUrl = frame.tileTemplate
                        .replace("{z}", zoom.toString())
                        .replace("{x}", x.toString())
                        .replace("{y}", y.toString())
                    val overlay = async { client.fetchBitmap(radarUrl) }
                    RadarTile(
                        dx = dx + 1,
                        dy = dy + 1,
                        base = baseTile(zoom, x, y),
                        radar = overlay.await(),
                    )
                }
            }
        }.awaitAll()
    }
    val center = tiles.first { it.dx == 1 && it.dy == 1 }
    validateRadar(zoom, center.radar != null, tiles.count { it.radar != null })?.let {
        throw IOException(it)
    }
    return RadarUiState.Ready(
        frame = frame,
        zoom = zoom,
        tiles = tiles,
        fractionX = position.fractionX.toFloat(),
        fractionY = position.fractionY.toFloat(),
    )
}

/**
 * Base map tiles rarely change, and the OpenStreetMap tile policy requires clients to
 * cache them instead of re-downloading on every 10-minute weather refresh.
 */
private val baseTileCache = LruCache<String, Bitmap>(36)

private suspend fun baseTile(zoom: Int, x: Int, y: Int): Bitmap? {
    val url = "https://tile.openstreetmap.org/$zoom/$x/$y.png"
    baseTileCache.get(url)?.let { return it }
    return AppServices.radarClient.fetchBitmap(url)?.also { baseTileCache.put(url, it) }
}

internal sealed interface RadarUiState {
    data object Loading : RadarUiState
    data class Error(val message: String) : RadarUiState
    data class Ready(
        val frame: RadarFrame,
        val zoom: Int,
        val tiles: List<RadarTile>,
        val fractionX: Float,
        val fractionY: Float,
    ) : RadarUiState
}

internal data class RadarTile(val dx: Int, val dy: Int, val base: Bitmap?, val radar: Bitmap?)

private fun Int.floorMod(divisor: Int): Int = ((this % divisor) + divisor) % divisor

private const val OVERVIEW_RADAR_ZOOM = 6
internal const val DEFAULT_RADAR_ZOOM = 8
internal const val PREVIEW_RADAR_ZOOM = 10
private val SupportedRadarZooms = listOf(OVERVIEW_RADAR_ZOOM, DEFAULT_RADAR_ZOOM, PREVIEW_RADAR_ZOOM)

internal fun validateRadar(zoom: Int, centerLoaded: Boolean, loaded: Int): String? = when {
    zoom !in SupportedRadarZooms -> "対応外の縮尺"
    !centerLoaded || loaded == 0 -> "中心の雨雲データを取得できません"
    else -> null
}
