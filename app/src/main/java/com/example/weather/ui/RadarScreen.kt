package com.example.weather.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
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

private val RadarBlue = Color(0xFF5BA2FF)
private val RadarText = Color(0xFFF2F7FC)
private val RadarMuted = Color(0xFF9BAFC2)
private val RadarSoftBlue = Color(0xFF17283B)

@Composable
fun RadarScreen(location: WeatherLocation) {
    if (!location.isInJapan()) {
        Column(
            Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("雨雲レーダー", color = RadarText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF121A24)),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(location.name, color = RadarText, fontWeight = FontWeight.Bold)
                    Text("気象庁レーダーは日本国内の地点のみ対応", color = RadarMuted, fontSize = 12.sp)
                }
            }
        }
        return
    }

    var refreshKey by remember { mutableIntStateOf(0) }
    var zoom by remember(location) { mutableIntStateOf(DEFAULT_RADAR_ZOOM) }
    var tileOffsetX by remember(location) { mutableIntStateOf(0) }
    var tileOffsetY by remember(location) { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<RadarUiState>(RadarUiState.Loading) }

    LaunchedEffect(location, refreshKey, zoom, tileOffsetX, tileOffsetY) {
        state = RadarUiState.Loading
        state = runCatching { loadRadar(location, zoom, tileOffsetX, tileOffsetY) }
            .getOrElse { if (it is CancellationException) throw it else RadarUiState.Error("雨雲レーダーを取得できません") }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("雨雲レーダー", color = RadarText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text(location.name, color = RadarMuted, fontSize = 12.sp)
            }
            FilledIconButton(
                onClick = { refreshKey++ },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = RadarSoftBlue,
                    contentColor = RadarBlue,
                ),
            ) {
                Icon(Icons.Outlined.Refresh, "更新")
            }
        }

        when (val radar = state) {
            RadarUiState.Loading -> {
                Box(Modifier.fillMaxWidth().height(430.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = RadarBlue)
                }
            }
            is RadarUiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF3A1E22)),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text(radar.message, Modifier.padding(18.dp), color = MaterialTheme.colorScheme.error)
                }
            }
            is RadarUiState.Ready -> {
                RadarMapCard(radar, Modifier.fillMaxWidth().height(430.dp))
                RadarControls(
                    zoom = zoom,
                    onZoomIn = { zoom = (zoom + 2).coerceAtMost(MAX_RADAR_ZOOM) },
                    onZoomOut = { zoom = (zoom - 2).coerceAtLeast(MIN_RADAR_ZOOM) },
                    onMove = { dx, dy ->
                        tileOffsetX += dx
                        tileOffsetY += dy
                    },
                    onReset = {
                        zoom = DEFAULT_RADAR_ZOOM
                        tileOffsetX = 0
                        tileOffsetY = 0
                    },
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = RadarSoftBlue),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("気象庁レーダー（実況）", color = RadarText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("現在の降雨判定に最優先", color = RadarMuted, fontSize = 10.sp)
                        }
                        Text(radar.frame.validTime.toRadarDisplayTime(), color = RadarBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarMapCard(radar: RadarUiState.Ready, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF121A24)),
        shape = RoundedCornerShape(26.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            RadarTileGrid(radar, Modifier.fillMaxSize())
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF101820).copy(alpha = 0.94f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(RadarBlue))
                Spacer(Modifier.width(6.dp))
                Text("最新 ${radar.frame.validTime.toRadarDisplayTime()}", color = RadarText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Z${radar.zoom} · ${radar.centerLabel}",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF101820).copy(alpha = 0.94f))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                color = RadarMuted,
                fontSize = 10.sp,
            )
        }
    }
}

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
                    loadRadar(location, zoom, 0, 0)
                } catch (e: Exception) {
                    if (e is CancellationException || zoom != PREVIEW_RADAR_ZOOM) throw e
                    loadRadar(location, DEFAULT_RADAR_ZOOM, 0, 0)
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
private fun RadarControls(
    zoom: Int,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onReset: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF121A24)),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(onClick = onZoomOut, enabled = zoom > MIN_RADAR_ZOOM) { Text("−") }
                Text("ズーム $zoom", color = RadarText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                FilledTonalButton(onClick = onZoomIn, enabled = zoom < MAX_RADAR_ZOOM) { Text("＋") }
                FilledTonalButton(onClick = onReset) {
                    Icon(Icons.Outlined.MyLocation, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("現在地")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilledTonalButton(onClick = { onMove(-1, 0) }) { Text("←") }
                Spacer(Modifier.width(7.dp))
                FilledTonalButton(onClick = { onMove(0, -1) }) { Text("↑") }
                Spacer(Modifier.width(7.dp))
                FilledTonalButton(onClick = { onMove(0, 1) }) { Text("↓") }
                Spacer(Modifier.width(7.dp))
                FilledTonalButton(onClick = { onMove(1, 0) }) { Text("→") }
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
        // The pin marks the selected location itself; when the map is panned it moves
        // with the map instead of staying glued to the viewport centre.
        val pinX = originX + tileSize * (1f + radar.fractionX - radar.offsetX)
        val pinY = originY + tileSize * (1f + radar.fractionY - radar.offsetY)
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

private suspend fun loadRadar(location: WeatherLocation, zoom: Int, tileOffsetX: Int, tileOffsetY: Int): RadarUiState.Ready {
    val client = AppServices.radarClient
    require(zoom in listOf(6, 8, 10))
    val frame = client.latestFrame()
    val tileCount = 1 shl zoom
    val position = location.radarTilePosition(zoom)
    val centerX = (position.tileX + tileOffsetX).floorMod(tileCount)
    val centerY = (position.tileY + tileOffsetY).coerceIn(1, tileCount - 2)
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
        throw java.io.IOException(it)
    }
    return RadarUiState.Ready(
        frame = frame,
        zoom = zoom,
        centerLabel = centerLabel(tileOffsetX, tileOffsetY),
        tiles = tiles,
        fractionX = position.fractionX.toFloat(),
        fractionY = position.fractionY.toFloat(),
        offsetX = tileOffsetX.toFloat(),
        offsetY = (centerY - position.tileY).toFloat(),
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
        val centerLabel: String,
        val tiles: List<RadarTile>,
        val fractionX: Float,
        val fractionY: Float,
        val offsetX: Float,
        val offsetY: Float,
    ) : RadarUiState
}

private data class RadarTile(val dx: Int, val dy: Int, val base: Bitmap?, val radar: Bitmap?)

private fun centerLabel(offsetX: Int, offsetY: Int): String {
    if (offsetX == 0 && offsetY == 0) return "現在地"
    val eastWest = when {
        offsetX > 0 -> "東${offsetX}"
        offsetX < 0 -> "西${-offsetX}"
        else -> ""
    }
    val northSouth = when {
        offsetY > 0 -> "南${offsetY}"
        offsetY < 0 -> "北${-offsetY}"
        else -> ""
    }
    return listOf(northSouth, eastWest).filter { it.isNotBlank() }.joinToString(" ")
}

private fun Int.floorMod(divisor: Int): Int = ((this % divisor) + divisor) % divisor

private const val MIN_RADAR_ZOOM = 6
private const val DEFAULT_RADAR_ZOOM = 8
private const val MAX_RADAR_ZOOM = 10
internal const val PREVIEW_RADAR_ZOOM = 10

internal fun validateRadar(zoom: Int, centerLoaded: Boolean, loaded: Int): String? = when {
    zoom !in listOf(6, 8, 10) -> "対応外の縮尺"
    !centerLoaded || loaded == 0 -> "中心の雨雲データを取得できません"
    else -> null
}
