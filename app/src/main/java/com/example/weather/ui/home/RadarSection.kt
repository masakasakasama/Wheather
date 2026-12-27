package com.example.weather.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.WeatherLocation

@Composable
internal fun RadarSection(location: WeatherLocation, name: String, updatedAt: Long) {
    SectionCard {
        SectionTitle(
            title = "雨雲レーダー",
            subtitle = "${name}周辺・気象庁の実況（5分ごと）",
        )
        RadarPreview(
            location = location,
            refreshKey = updatedAt,
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(230.dp),
        )
        RadarLegend(Modifier.padding(horizontal = 16.dp))
    }
}

/** JMA high-resolution nowcast palette (the same colours the tiles use), mm/h. */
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
        Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) {
            RadarLegendStops.forEach { (color, _) -> Box(Modifier.weight(1f).fillMaxHeight().background(color)) }
        }
        Row(Modifier.fillMaxWidth()) {
            RadarLegendStops.forEach { (_, label) ->
                Text(label, Modifier.weight(1f), color = HomeColors.Muted, fontSize = 9.sp)
            }
        }
        Text("mm/h（色は1時間あたりの降水の強さ）", color = HomeColors.Muted, fontSize = 9.sp)
    }
}
