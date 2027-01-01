package com.example.weather.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.WeatherSnapshot
import kotlin.math.roundToInt

@Composable
internal fun MetricsSection(snapshot: WeatherSnapshot) {
    val current = snapshot.current
    AdaptiveTiles { tile ->
        MetricTile(
            symbol = MetricSymbol.HUMIDITY,
            label = "湿度",
            value = current.humidityPercent?.let { "$it%" } ?: "--",
            detail = "相対湿度",
            modifier = tile,
        )
        MetricTile(
            symbol = MetricSymbol.WIND,
            label = "風",
            value = current.windSpeedKmh?.let { "${formatNumber(it / 3.6)}m/s" } ?: "--",
            detail = listOfNotNull(
                HomePresentation.windDirectionLabel(current.windDirectionDeg)?.let { "${it}の風" } ?: "風向 --",
                current.windGustsKmh?.let { "突風${windLabel(it)}" },
            ).joinToString("・"),
            modifier = tile,
        )
        MetricTile(
            symbol = MetricSymbol.PRESSURE,
            label = "気圧",
            value = current.pressureHpa?.roundToInt()?.let { "$it" } ?: "--",
            detail = "hPa（海面）",
            modifier = tile,
        )
    }
}

@Composable
private fun MetricTile(symbol: MetricSymbol, label: String, value: String, detail: String, modifier: Modifier) {
    Column(
        modifier
            .glassPanel()
            .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetricIcon(symbol, Modifier.size(23.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = HomeColors.Muted, fontSize = 12.sp)
        }
        Text(value, color = HomeColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text(detail, color = HomeColors.Muted, fontSize = 10.sp)
    }
}

@Composable
private fun AdaptiveTiles(content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = Arrangement.spacedBy(12.dp)
        if (maxWidth < scaledWidth(304)) {
            Column(verticalArrangement = gap) { content(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) { content(Modifier.weight(1f)) }
        }
    }
}

private val ice = Color(0xFFA2E2FF)
private val outline = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.dash(x: Float, y: Float, endX: Float, endY: Float, tint: Color = ice) {
    drawLine(tint, Offset(x, y), Offset(endX, endY), 1.8f, StrokeCap.Round)
}

private enum class MetricSymbol { HUMIDITY, WIND, PRESSURE }

@Composable
private fun MetricIcon(symbol: MetricSymbol, modifier: Modifier) {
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
                    val face = listOf(Color(0xFF547BA2), Color(0xFF14253D))
                    drawCircle(Brush.radialGradient(face, Offset(12f,10f), 18f), 13f, Offset(16f,16f))
                    drawCircle(ice, 13f, Offset(16f, 16f), style = outline)
                    dash(16f, 19f, 22f, 11f, Color(0xFFFFBB85))
                    drawCircle(ice, 2f, Offset(16f, 19f))
                }
            }
        }
    }
}
