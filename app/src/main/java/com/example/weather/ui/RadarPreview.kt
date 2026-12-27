package com.example.weather.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.AppServices
import com.example.weather.data.model.RadarFrame
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.radarTilePosition
import com.example.weather.data.model.toRadarDisplayTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException

private val RadarBlue = Color(0xFF5BA2FF)
private val RadarText = Color(0xFFF2F7FC)

@Composable
fun RadarPreview(location: WeatherLocation, refreshKey: Long, modifier: Modifier = Modifier) {
    if (!location.isInJapan()) return
    var state by remember(location) { mutableStateOf<RadarUiState>(RadarUiState.Loading) }
    var retry by remember(location) { mutableIntStateOf(0) }
    var zoom by remember(location) { mutableIntStateOf(PREVIEW_RADAR_ZOOM) }
    LaunchedEffect(location, refreshKey, retry, zoom) {
        state = RadarUiState.Loading
        while (true) {
            state = try {
                try {
                    loadRadar(location, zoom)
                } catch (e: Exception) {
                    if (e is CancellationException || zoom != PREVIEW_RADAR_ZOOM) throw e
                    loadRadar(location, DEFAULT_RADAR_ZOOM)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RadarUiState.Error("雨雲データを取得できません")
            }
            delay(300_000L)
        }
    }
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF121A24)), contentAlignment = Alignment.Center) {
        when (val radar = state) {
            RadarUiState.Loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = RadarBlue)
            is RadarUiState.Error -> FilledTonalButton(onClick = { retry++ }) {
                Text("${radar.message} ・ 再試行", fontSize = 12.sp)
            }
            is RadarUiState.Ready -> {
                RadarTileGrid(radar, Modifier.fillMaxSize())
                Row(Modifier.align(Alignment.TopEnd).padding(6.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color(0xE6112439)),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (radar.zoom == 10) "広域" else "詳細",
                        Modifier.clickable { zoom = if (radar.zoom == 10) 8 else 10; retry++ }
                            .padding(horizontal = 14.dp, vertical = 10.dp), color = RadarText, fontSize = 12.sp)
                    Icon(Icons.Outlined.Refresh, "レーダー更新",
                        Modifier.clickable { retry++ }.padding(10.dp).size(18.dp), tint = RadarText)
                }
                Text(
                    "気象庁レーダー ${radar.frame.validTime.toRadarDisplayTime()}",
                    modifier = Modifier.align(Alignment.BottomStart).background(Color(0xFF101820).copy(alpha = 0.94f)).padding(7.dp),
                    color = RadarText,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun RadarTileGrid(radar: RadarUiState.Ready, modifier: Modifier) {
    BoxWithConstraints(modifier.clipToBounds().background(Color(0xFF0C1219))) {
        // Tiles are laid out so that the exact view-centre coordinate (not the centre of
        // its tile) sits in the middle of the viewport. With tiles at least half the
        // viewport's longer side, a 3x3 grid always covers the whole viewport.
        val tileSize = maxOf(maxWidth, maxHeight) / 2
        val originX = maxWidth / 2 - tileSize * (1f + radar.fractionX)
        val originY = maxHeight / 2 - tileSize * (1f + radar.fractionY)
        radar.tiles.forEach { tile ->
            val tileModifier = Modifier
                .offset(originX + tileSize * tile.dx, originY + tileSize * tile.dy)
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(tileSize)
            tile.base?.let {
                Image(it.asImageBitmap(), null, modifier = tileModifier, contentScale = ContentScale.FillBounds)
            }
            tile.radar?.let {
                Image(it.asImageBitmap(), null, modifier = tileModifier.alpha(0.78f), contentScale = ContentScale.FillBounds)
            }
        }
        val warning = when {
            radar.tiles.any { it.radar == null } -> "一部の雨雲データ未取得"
            radar.tiles.any { it.base == null } -> "一部の地図未取得"
            else -> null
        }
        if (warning != null) Text(warning, Modifier.align(Alignment.CenterStart)
            .background(Color(0xDD142538)).padding(5.dp), color = Color(0xFFFFD598), fontSize = 10.sp)
        // The pin marks the selected location itself.
        val pinX = originX + tileSize * (1f + radar.fractionX)
        val pinY = originY + tileSize * (1f + radar.fractionY)
        Box(
            Modifier
                .offset(pinX - 13.dp, pinY - 13.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.95f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Color(0xFF1A73E8)))
        }
        Text(
            "© OpenStreetMap contributors",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .background(Color.White.copy(alpha = 0.78f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
            color = Color(0xFF333333),
            fontSize = 8.sp,
        )
    }
}

private suspend fun loadRadar(location: WeatherLocation, zoom: Int): RadarUiState.Ready {
    val client = AppServices.radarClient
    require(zoom in listOf(6, 8, 10))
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

private sealed interface RadarUiState {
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

private data class RadarTile(val dx: Int, val dy: Int, val base: Bitmap?, val radar: Bitmap?)

private fun Int.floorMod(divisor: Int): Int = ((this % divisor) + divisor) % divisor

private const val DEFAULT_RADAR_ZOOM = 8
internal const val PREVIEW_RADAR_ZOOM = 10

internal fun validateRadar(zoom: Int, centerLoaded: Boolean, loaded: Int): String? = when {
    zoom !in listOf(6, 8, 10) -> "対応外の縮尺"
    !centerLoaded || loaded == 0 -> "中心の雨雲データを取得できません"
    else -> null
}
