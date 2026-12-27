package com.example.weather.ui.home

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.ui.MetricIcon
import com.example.weather.ui.MetricSymbol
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
            detail = HomePresentation.windDirectionLabel(current.windDirectionDeg)?.let { "${it}の風" } ?: "風向 --",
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
