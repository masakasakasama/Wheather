package com.example.weather.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable
internal fun WeatherGlobe(code: Int?) {
    val live = globeWeather(code)
    var preview by remember { mutableStateOf(false) }
    GlobeArt(
        live,
        Modifier.size(104.dp)
            .semantics { contentDescription = "現在の天気、${live.label}" }
            .clickable(role = Role.Button, onClickLabel = "天気のプレビューを開く") { preview = true },
    )
    if (preview) {
        var index by remember { mutableIntStateOf(live.ordinal) }
        val patterns = GlobeWeather.entries
        AlertDialog(
            onDismissRequest = { preview = false },
            title = { Text("天気のプレビュー") },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    GlobeArt(patterns[index], Modifier.size(184.dp))
                    Text("${patterns[index].label}  ·  ${index + 1} / ${patterns.size}")
                    Row {
                        TextButton(onClick = { index = (index + patterns.lastIndex) % patterns.size }) { Text("前へ") }
                        TextButton(onClick = { index = (index + 1) % patterns.size }) { Text("次へ") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { preview = false }) { Text("閉じる") } },
        )
    }
}

@Composable
private fun GlobeArt(weather: GlobeWeather, modifier: Modifier) {
    val motion = rememberInfiniteTransition(label = "Globe")
    val drift = motion.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(4200), RepeatMode.Reverse), label = "Drift",
    )
    // Both layers share a 100-unit square. Move the recorded layers independently.
    Box(modifier) {
        Canvas(Modifier.matchParentSize().graphicsLayer { rotationZ = -13f + drift.value * 4f }) {
            scale(size.minDimension / 100f, pivot = Offset.Zero) { drawEarth() }
        }
        Canvas(Modifier.matchParentSize().graphicsLayer { translationY = size.height * .018f * drift.value }) {
            scale(size.minDimension / 100f, pivot = Offset.Zero) { drawCondition(weather) }
        }
    }
}

private val cyan = Color(0xFF69F7FF)
private val ocean = Color(0xFF030C28)

private fun DrawScope.drawEarth() {
    val c = Offset(50f, 50f)
    drawCircle(Brush.radialGradient(listOf(cyan.copy(.62f), Color.Transparent), c, 50f), 50f, c)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF146597), Color(0xFF072653), ocean), Offset(32f, 25f), 65f),
        40f, c,
    )
    // Orthographic projection centred on 120°E, looking north of the equator.
    val tilt = .38f
    fun project(lon: Int, lat: Int): Offset? {
        val a = Math.toRadians((lon - 120).toDouble()).toFloat()
        val b = Math.toRadians(lat.toDouble()).toFloat()
        val z = cos(b) * cos(a)
        if (z * cos(tilt) + sin(b) * sin(tilt) < 0f) return null
        return c + Offset(cos(b) * sin(a), z * sin(tilt) - sin(b) * cos(tilt)) * 40f
    }
    val grid = Path()
    fun curve(points: IntProgression, point: (Int) -> Offset?) {
        var connected = false
        for (i in points) {
            val p = point(i)
            if (p != null) {
                if (connected) grid.lineTo(p.x, p.y) else grid.moveTo(p.x, p.y)
            }
            connected = p != null
        }
    }
    for (lon in -60 until 300 step 20) curve(-90..90 step 3) { project(lon, it) }
    for (lat in -80..80 step 20) curve(-60..300 step 3) { project(it, lat) }
    drawPath(grid, cyan.copy(.29f), style = Stroke(.36f))

    // Stylised land scanlines at 4° intervals, from Siberia to Australia.
    fun land(north: Int, vararg rows: IntRange) {
        rows.forEachIndexed { row, range ->
            val lat = north - 4 * row
            for (lon in range step 4) {
                val p = project(lon, lat) ?: continue
                val city = (lon * 13 + lat * 7) % 23 == 0
                if (city) drawCircle(Color(0x44FFAF47), 1.9f, p)
                drawCircle(if (city) Color(0xFFFFDB89) else cyan.copy(.76f), .79f, p)
            }
        }
    }
    land(72, 66..138, 54..168, 50..178, 46..166, 46..162, 50..142, 54..138,
        58..134, 62..130, 62..126, 66..122, 70..122, 70..118, 74..110, 74..86, 78..82)
    land(20, 98..110, 98..106, 102..106, 102..102, 102..106, 102..106)
    land(44, 142..146, 142..142, 138..142, 130..134)
    land(16, 122..122, 122..126, 126..126)
    land(4, 114..118, 110..118, 114..122, 106..122)
    land(-4, 134..142, 138..150)
    land(-12, 130..134, 122..142, 118..146, 114..150, 114..150, 118..150, 138..146)
    drawCircle(
        Brush.radialGradient(0f to Color.Transparent, .82f to Color.Transparent,
            .95f to Color(0x55109AFF), 1f to cyan, center = c, radius = 40f),
        40f, c,
    )
    drawCircle(cyan.copy(.86f), 40f, c, style = Stroke(.65f))
}

private fun DrawScope.drawCondition(weather: GlobeWeather) {
    if (weather == GlobeWeather.UNKNOWN) return
    fun orb(x: Float, y: Float, r: Float, light: Color, mid: Color, shade: Color) {
        val highlight = Offset(x - .34f * r, y - .48f * r)
        drawCircle(Brush.radialGradient(listOf(light, mid, shade), highlight, r * 1.55f), r, Offset(x, y))
    }
    val clear = weather == GlobeWeather.CLEAR
    if (clear || weather == GlobeWeather.PARTLY || weather == GlobeWeather.SHOWER ||
        weather == GlobeWeather.SNOW_SHOWER
    ) {
        val sun = if (clear) Offset(72f, 58f) else Offset(57f, 48f)
        val r = if (clear) 17f else 12f
        val gold = Color(0xFFFFC336)
        drawCircle(Brush.radialGradient(listOf(gold, Color.Transparent), sun, r * 1.65f), r * 1.65f, sun)
        repeat(12) {
            rotate(it * 30f, sun) {
                drawLine(gold, sun - Offset(0f, r + 3), sun - Offset(0f, r + 6), 1.8f, StrokeCap.Round)
            }
        }
        orb(sun.x, sun.y, r, Color(0xFFFFFFDA), gold, Color(0xFFFF730B))
        if (clear) return
    }
    val storm = weather == GlobeWeather.STORM
    val shadow = if (storm) Color(0xFF343A69) else Color(0xFF739BCF)
    val pearl = if (storm) Color(0xFF899ACC) else Color(0xFFE3F5FF)
    fun puff(x: Float, y: Float, r: Float) =
        orb(x, y, r, Color.White, pearl, shadow)
    puff(58f, 61f, 10f)
    puff(73f, 54f, 15f)
    puff(86f, 61f, 10f)
    drawRoundRect(
        Brush.verticalGradient(listOf(pearl, shadow), 59f, 72f),
        Offset(54f, 59f), androidx.compose.ui.geometry.Size(36f, 13f),
        androidx.compose.ui.geometry.CornerRadius(6.5f),
    )
    puff(66f, 61f, 10f)
    when (weather) {
        GlobeWeather.FOG -> repeat(3) {
            val start = Offset(if (it == 1) 50f else 58f, 75f + it * 5)
            drawLine(pearl.copy(.85f), start, start + Offset(32f, 0f), 2.5f, StrokeCap.Round)
        }
        GlobeWeather.SNOW, GlobeWeather.SNOW_SHOWER -> repeat(3) {
            val p = Offset(57f + it * 14, if (it == 1) 87f else 80f)
            repeat(3) { arm ->
                rotate(60f * arm, p) {
                    drawLine(Color.White, p - Offset(4f, 0f), p + Offset(4f, 0f), 1.6f, StrokeCap.Round)
                }
            }
            drawCircle(cyan, 1.3f, p)
        }
        GlobeWeather.STORM -> {
            val bolt = Path().apply {
                moveTo(71f, 67f)
                lineTo(62f, 82f)
                lineTo(70f, 82f)
                lineTo(66f, 95f)
                lineTo(84f, 76f)
                lineTo(75f, 76f)
                lineTo(82f, 67f)
                close()
            }
            drawPath(bolt, Brush.verticalGradient(listOf(Color.White, Color.Yellow, Color(0xFFFF9010)), 67f, 95f))
        }
        GlobeWeather.DRIZZLE, GlobeWeather.RAIN, GlobeWeather.SHOWER -> {
            val r = if (weather == GlobeWeather.DRIZZLE) 1.6f else 3.2f
            repeat(3) {
                val x = 56f + it * 14
                val y = if (it == 1) 87f else 81f
                rotate(18f, Offset(x, y)) {
                    val tip = Path().apply {
                        moveTo(x - r, y)
                        lineTo(x, y - 2.5f * r)
                        lineTo(x + r, y)
                        close()
                    }
                    drawPath(tip, cyan)
                    orb(x, y, r, Color.White, cyan, Color(0xFF1474EA))
                }
            }
        }
        else -> Unit
    }
}
