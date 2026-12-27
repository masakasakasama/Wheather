package com.example.weather.ui.sky

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

@Composable
internal fun ForecastIcon(code: Int?, modifier: Modifier, night: Boolean = false) {
    val index = artIndex(code, night)
    if (index == null) {
        Canvas(modifier.semantics { contentDescription = "予報なし" }) {
            val start = Offset(size.width * .32f, center.y)
            drawLine(ice, start, Offset(size.width * .68f, center.y), 4f, StrokeCap.Round)
        }
        return
    }
    AnimatedSkySymbol(weatherScene(code), night, modifier.semantics { contentDescription = weatherLabel(code) })
}
