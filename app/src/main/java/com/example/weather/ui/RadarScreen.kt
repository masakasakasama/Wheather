package com.example.weather.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.AppServices
import com.example.weather.data.model.RadarFrame
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.radarTilePosition
import com.example.weather.data.model.toRadarDisplayTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import kotlin.math.roundToInt

private val RadarBlue = Color(0xFF5BA2FF)
private val RadarText = Color(0xFFF2F7FC)
private val RadarMuted = Color(0xFF9BAFC2)
private val RadarSoftBlue = Color(0xFF17283B)

@Composable
internal fun RadarScreen(location: WeatherLocation, refreshKey: Int, active: Boolean, modifier: Modifier = Modifier) {
    var viewport by remember(location) { mutableStateOf(RadarViewport()) }
    var radar by remember(location, viewport) { mutableStateOf<RadarUiState.Ready?>(null) }
    var failed by remember(location, viewport) { mutableStateOf(false) }
    var pending by remember(location, viewport) { mutableStateOf(true) }
    LaunchedEffect(location, refreshKey, active, viewport) {
        if (!active) return@LaunchedEffect
        while (true) {
            pending = true
            try {
                val next = loadRadar(location, viewport.zoom, viewport.x, viewport.y)
                val previous = radar
                if (previous == null || next.frame.validTime >= previous.frame.validTime) {
                    radar = next
                    failed = false
                } else {
                    failed = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
            pending = false
            delay(RADAR_UPDATE_MILLIS)
        }
    }

    val shown = radar
    fun pan(dx: Int, dy: Int) { viewport = viewport.move(dx, dy) }
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().weight(1f).clipToBounds().background(Color(0xFF0C1219)),
            contentAlignment = Alignment.Center,
        ) {
            if (shown != null) {
                RadarTileGrid(
                    shown,
                    Modifier.fillMaxSize()
                        .semantics {
                            contentDescription = "気象庁の雨雲レーダー地図"
                            customActions = listOf(
                                CustomAccessibilityAction("地図を西へ") { pan(-1, 0); true },
                                CustomAccessibilityAction("地図を北へ") { pan(0, -1); true },
                                CustomAccessibilityAction("地図を南へ") { pan(0, 1); true },
                                CustomAccessibilityAction("地図を東へ") { pan(1, 0); true },
                            )
                        }
                        .pointerInput(viewport) {
                            var drag = Offset.Zero
                            detectDragGestures(
                                onDragStart = { drag = Offset.Zero },
                                onDragEnd = {
                                    val step = (maxOf(size.width, size.height) / 2f).coerceAtLeast(1f)
                                    val (dx, dy) = radarPanSteps(drag.x, drag.y, step)
                                    if (dx != 0 || dy != 0) pan(dx, dy)
                                },
                            ) { change, amount ->
                                change.consume()
                                drag += amount
                            }
                        },
                )
                Column(
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color(0xED101820))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                ) {
                    Text("気象庁 · ${shown.frame.validTime.toRadarDisplayTime()} JST", color = RadarText, fontSize = 12.sp)
                    if (failed) Text("更新できません · 前回の地図", color = Color(0xFFFFD598), fontSize = 11.sp)
                }
            } else if (pending) {
                CircularProgressIndicator(color = RadarBlue)
            } else {
                Text("雨雲レーダーを取得できません。更新をお試しください。", Modifier.padding(20.dp), color = RadarText)
            }

            // Alternative zoom levels may have coverage when the initial scale fails.
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RadarTool(Icons.Outlined.Add, "拡大", viewport.zoom < MAX_RADAR_ZOOM) { viewport = viewport.zoomBy(2) }
                RadarTool(Icons.Outlined.Remove, "縮小", viewport.zoom > MIN_RADAR_ZOOM) { viewport = viewport.zoomBy(-2) }
                RadarTool(Icons.Outlined.MyLocation, "選択した地点へ戻る", viewport.x != 0 || viewport.y != 0) {
                    viewport = viewport.copy(x = 0, y = 0)
                }
            }
        }
        RadarLegend(Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}

@Composable
private fun RadarTool(image: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick, enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = RadarSoftBlue, contentColor = RadarText,
            disabledContainerColor = Color(0xDD17283B), disabledContentColor = RadarMuted,
        ),
    ) {
        Icon(image, description)
    }
}

/** JMA high-resolution nowcast palette, in mm/h. */
private val RadarLegendStops = listOf(
    Color(0xFFF2F2FF) to "0",
    Color(0xFFA0D2FF) to "1",
    Color(0xFF218CFF) to "5",
    Color(0xFF0041FF) to "10",
    Color(0xFFFAF500) to "20",
    Color(0xFFFF9900) to "30",
    Color(0xFFFF2800) to "50",
    Color(0xFFB40068) to "80",
)

@Composable
private fun RadarLegend(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
            .semantics { contentDescription = "降水の強さ。薄い青から濃い青、黄、オレンジ、赤、紫の順に強くなります。" }) {
            RadarLegendStops.forEach { (color, _) -> Box(Modifier.weight(1f).fillMaxHeight().background(color)) }
        }
        Row(Modifier.fillMaxWidth()) {
            RadarLegendStops.forEach { (_, label) ->
                Text(label, Modifier.weight(1f), color = RadarMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
        Text("降水の強さ（mm/h）", color = RadarMuted, fontSize = 11.sp)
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
    data class Ready(
        val frame: RadarFrame,
        val tiles: List<RadarTile>,
        val fractionX: Float,
        val fractionY: Float,
        val offsetX: Float,
        val offsetY: Float,
    ) : RadarUiState
}

private data class RadarTile(val dx: Int, val dy: Int, val base: Bitmap?, val radar: Bitmap?)

private fun Int.floorMod(divisor: Int): Int = ((this % divisor) + divisor) % divisor

private const val MIN_RADAR_ZOOM = 6
private const val MAX_RADAR_ZOOM = 10
private const val RADAR_UPDATE_MILLIS = 5 * 60_000L

internal data class RadarViewport(
    val zoom: Int = MAX_RADAR_ZOOM,
    val x: Int = 0,
    val y: Int = 0,
) {
    fun zoomBy(step: Int): RadarViewport {
        val next = (zoom + step).coerceIn(MIN_RADAR_ZOOM, MAX_RADAR_ZOOM)
        return if (next == zoom) this else RadarViewport(next)
    }

    fun move(dx: Int, dy: Int): RadarViewport {
        val limit = (1 shl zoom) / 2
        return copy(x = (x + dx).coerceIn(-limit, limit), y = (y + dy).coerceIn(-limit, limit))
    }
}

internal fun radarPanSteps(dx: Float, dy: Float, viewportTilePixels: Float): Pair<Int, Int> {
    fun steps(delta: Float): Int = if (abs(delta) < viewportTilePixels / 4) 0
        else if (delta > 0) -(delta / viewportTilePixels).roundToInt().coerceAtLeast(1)
        else (-delta / viewportTilePixels).roundToInt().coerceAtLeast(1)
    return steps(dx) to steps(dy)
}

internal fun validateRadar(zoom: Int, centerLoaded: Boolean, loaded: Int): String? = when {
    zoom !in listOf(6, 8, 10) -> "対応外の縮尺"
    !centerLoaded || loaded == 0 -> "中心の雨雲データを取得できません"
    else -> null
}
