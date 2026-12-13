package com.example.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.weather.data.model.weatherLabel
import java.time.LocalTime

// Forecast timestamps, sunrise and sunset are all local to the forecast location.
internal fun nightAt(time: LocalTime, sunrise: String?, sunset: String?): Boolean {
    fun parse(value: String?, fallbackHour: Int): LocalTime =
        runCatching { LocalTime.parse(value?.substringAfter('T')) }.getOrNull() ?: LocalTime.of(fallbackHour, 0)
    val start = parse(sunrise, 6)
    val end = parse(sunset, 18)
    return if (start <= end) time < start || time >= end else time in end..<start
}

private val ice = Color(0xFFA2E2FF)
private val sunlight = Color(0xFFFFD397)
private val outline = Stroke(1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)

@Composable
internal fun ForecastIcon(code: Int?, modifier: Modifier, night: Boolean = false) {
    val scene = weatherScene(code)
    Canvas(modifier.semantics { contentDescription = weatherLabel(code) }) {
        scale(size.minDimension / 32f, pivot = Offset.Zero) {
            when (scene) {
                WeatherScene.CLEAR -> skyLight(night)
                WeatherScene.UNKNOWN -> dash(10f, 16f, 22f, 16f)
                else -> {
                    if (scene == WeatherScene.PARTLY || scene == WeatherScene.SHOWER || scene == WeatherScene.SNOW_SHOWER) {
                        translate(-6f, -6f) { scale(.62f, pivot = Offset(16f, 16f)) { skyLight(night) } }
                    }
                    val dry = scene == WeatherScene.PARTLY || scene == WeatherScene.CLOUDY
                    translate(top = if (dry) 4f else 0f) { cloud() }
                    when (scene) {
                        WeatherScene.FOG -> {
                            dash(5f, 24f, 24f, 24f)
                            dash(10f, 28f, 27f, 28f)
                        }
                        WeatherScene.STORM -> drawPath(Path().apply {
                            moveTo(17f, 17f)
                            lineTo(11f, 25f)
                            lineTo(16f, 25f)
                            lineTo(14f, 31f)
                            lineTo(22f, 22f)
                            lineTo(17f, 22f)
                            lineTo(20f, 17f)
                            close()
                        }, sunlight)
                        WeatherScene.SNOW, WeatherScene.SNOW_SHOWER -> {
                            for (x in listOf(10f, 21f)) {
                                repeat(3) { rotate(it * 60f, Offset(x, 26f)) { dash(x - 3, 26f, x + 3, 26f) } }
                            }
                        }
                        WeatherScene.DRIZZLE, WeatherScene.RAIN, WeatherScene.SHOWER -> {
                            for (x in listOf(10f, 17f, 24f)) {
                                if (scene == WeatherScene.DRIZZLE) drawCircle(ice, 1.45f, Offset(x, 25f))
                                else dash(x, 23.5f, x - 2, if (x == 17f) 30f else 28f)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

private fun DrawScope.dash(x: Float, y: Float, endX: Float, endY: Float, tint: Color = ice) {
    drawLine(tint, Offset(x, y), Offset(endX, endY), 1.8f, StrokeCap.Round)
}

private fun DrawScope.skyLight(night: Boolean) {
    val center = Offset(16f, 16f)
    if (night) {
        drawPath(Path().apply {
            moveTo(15f, 4f)
            cubicTo(-1f, 10f, 6f, 35f, 25f, 24f)
            cubicTo(14f, 24f, 10f, 12f, 15f, 4f)
            close()
        }, ice, style = outline)
        dash(20f, 10f, 26f, 10f)
        dash(23f, 7f, 23f, 13f)
    } else {
        drawCircle(sunlight, 7f, center, style = outline)
        repeat(8) { rotate(it * 45f, center) { dash(16f, 2f, 16f, 5f, sunlight) } }
    }
}

private fun DrawScope.cloud() {
    val cloud = Path().apply {
        moveTo(9f, 20f)
        cubicTo(1f, 20f, 1f, 10f, 8.5f, 10f)
        cubicTo(11f, .5f, 23f, 3f, 23.5f, 10f)
        cubicTo(31f, 10f, 31f, 20f, 24f, 20f)
        close()
    }
    drawPath(cloud, Color(0xFF263D53))
    drawPath(cloud, Color.White, style = outline)
}

internal enum class MetricSymbol { HUMIDITY, WIND, PRESSURE }

@Composable
internal fun MetricIcon(symbol: MetricSymbol, modifier: Modifier) {
    Canvas(modifier) {
        scale(size.minDimension / 32f, pivot = Offset.Zero) {
            when (symbol) {
                MetricSymbol.HUMIDITY -> drawPath(Path().apply {
                    moveTo(16f, 3f)
                    cubicTo(13f, 9f, 6f, 14f, 6f, 19f)
                    cubicTo(6f, 32f, 26f, 32f, 26f, 19f)
                    cubicTo(26f, 14f, 19f, 9f, 16f, 3f)
                }, ice, style = outline)
                MetricSymbol.WIND -> {
                    for (i in 0..2) {
                        val x = if (i == 1) 25f else 17f
                        val y = 10f + 6 * i
                        val dy = if (i == 2) 6f else -6f
                        drawPath(Path().apply {
                            moveTo(3f, y)
                            lineTo(x, y)
                            cubicTo(x + 5, y, x + 5, y + dy, x, y + dy)
                            lineTo(x - 2, y + dy)
                        }, ice, style = outline)
                    }
                }
                MetricSymbol.PRESSURE -> {
                    drawCircle(ice, 12f, Offset(16f, 16f), style = outline)
                    dash(16f, 19f, 22f, 11f)
                    drawCircle(ice, 2f, Offset(16f, 19f))
                }
            }
        }
    }
}
