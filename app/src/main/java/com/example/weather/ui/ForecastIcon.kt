package com.example.weather.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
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
import com.example.weather.R
import com.example.weather.data.model.WeatherScene
import com.example.weather.data.model.weatherLabel
import com.example.weather.data.model.weatherScene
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
private val outline = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

internal val WeatherScene.isSnow: Boolean
    get() = this == WeatherScene.SNOW || this == WeatherScene.SNOW_SHOWER

internal fun artIndex(code: Int?, night: Boolean = false): Int? = when (weatherScene(code)) {
    WeatherScene.CLEAR -> if (night) 7 else 0
    WeatherScene.PARTLY -> if (night) 8 else 1
    WeatherScene.CLOUDY -> 2
    WeatherScene.RAIN -> 3
    WeatherScene.SNOW -> 4
    WeatherScene.FOG -> 5
    WeatherScene.STORM -> 6
    WeatherScene.DRIZZLE -> 9
    WeatherScene.SHOWER -> if (night) 12 else 10
    WeatherScene.SNOW_SHOWER -> if (night) 13 else 11
    WeatherScene.UNKNOWN -> null
}

internal object ForecastArt {
    private val icons = LruCache<Int, Bitmap>(16)
    private var sheet: Bitmap? = null

    @Synchronized fun get(context: Context, index: Int): Bitmap {
        icons.get(index)?.let { return it }
        val image = sheet ?: BitmapFactory.decodeResource(
            context.resources, R.drawable.forecast_art
        ).also { sheet = it }
        val side = image.width / 4
        return Bitmap.createBitmap(image, index % 4 * side, index / 4 * side, side, side)
            .also { icons.put(index, it) }
    }
}

@Composable
internal fun ForecastIcon(code: Int?, modifier: Modifier, night: Boolean = false) {
    val index = artIndex(code, night)
    if (index == null) {
        Canvas(modifier.semantics { contentDescription = "予報なし" }) {
            drawLine(ice, Offset(size.width*.32f, center.y), Offset(size.width*.68f, center.y), 4f, StrokeCap.Round)
        }
        return
    }
    AnimatedSkySymbol(weatherScene(code), night, modifier.semantics { contentDescription = weatherLabel(code) })
}

private fun DrawScope.dash(x: Float, y: Float, endX: Float, endY: Float, tint: Color = ice) {
    drawLine(tint, Offset(x, y), Offset(endX, endY), 1.8f, StrokeCap.Round)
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
                }, Brush.radialGradient(listOf(Color.White, ice, Color(0xFF228BEF)), Offset(12f,14f), 16f))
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
                        }, Brush.horizontalGradient(listOf(Color(0xFF67DCCB), Color.White), 2f, 30f), style = outline)
                    }
                }
                MetricSymbol.PRESSURE -> {
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF547BA2), Color(0xFF14253D)), Offset(12f,10f), 18f), 13f, Offset(16f,16f))
                    drawCircle(ice, 13f, Offset(16f, 16f), style = outline)
                    dash(16f, 19f, 22f, 11f, Color(0xFFFFBB85))
                    drawCircle(ice, 2f, Offset(16f, 19f))
                }
            }
        }
    }
}
