package com.example.weather.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Line graph whose points sit exactly under each hourly column (same cell width, same
 * scroll container), with the temperature written above each point.
 */
@Composable
internal fun TemperatureGraph(values: List<Double?>, modifier: Modifier) {
    val known = values.filterNotNull()
    if (known.isEmpty()) {
        Spacer(modifier)
        return
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = HomeColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val min = known.min()
    val max = known.max()
    Canvas(modifier) {
        val cell = size.width / values.size
        val top = 20.sp.toPx() + 5.dp.toPx()
        val bottom = size.height - 8.dp.toPx()
        fun pointAt(index: Int, value: Double) = Offset(
            x = cell * index + cell / 2f,
            y = bottom - HomePresentation.rangeFraction(value, min, max) * (bottom - top),
        )
        var previous: Offset? = null
        values.forEachIndexed { index, value ->
            if (value == null) {
                previous = null
            } else {
                val point = pointAt(index, value)
                previous?.let { drawLine(HomeColors.Warm, it, point, 1.35.dp.toPx(), cap = StrokeCap.Round) }
                previous = point
            }
        }
        values.forEachIndexed { index, value ->
            if (value != null) {
                val point = pointAt(index, value)
                drawCircle(HomeColors.Warm, radius = 2.25.dp.toPx(), center = point)
                val layout = measurer.measure(HomePresentation.temperatureLabel(value), labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(point.x - layout.size.width / 2f, point.y - layout.size.height - 5.dp.toPx()),
                )
            }
        }
    }
}
