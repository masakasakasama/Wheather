package com.example.weather.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.freshRadarNowcast
import com.example.weather.data.model.hasRainRadar
import com.example.weather.data.model.isAged
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.radarProviderName
import com.example.weather.ui.WeatherUiState
import java.time.Instant

@Composable
internal fun SourcesSection(snapshot: WeatherSnapshot, state: WeatherUiState, nowMillis: Long) {
    SectionCard {
        SectionTitle("データについて")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (snapshot.location.hasRainRadar()) {
                val reading = state.readingForSelectedLocation()
                SourceRow("雨雲レーダー実況", reading?.statusText(nowMillis) ?: radarStatusWithoutReading(state))
                SourceRow(
                    "1時間以内の雨",
                    when {
                        snapshot.freshRadarNowcast() == null -> "ナウキャスト取得失敗・予報モデルで判断"
                        snapshot.location.isInJapan() -> "気象庁 高解像度降水ナウキャスト（5分ごと）"
                        else -> "ドイツ気象局 レーダー予測（5分ごと）"
                    },
                )
                if (!snapshot.location.isInJapan()) SourceRow("雨の実測", "ドイツ気象局（DWD）/ Bright Sky")
            } else {
                SourceRow("雨の実測", "この地域はレーダー対象外・予報モデルで判断")
            }
            SourceRow(
                "現在の気温",
                // The replaced value of an aged forecast came from neither the station nor the models named.
                if (snapshot.isAged(nowMillis)) {
                    "${fetchedForecastText(snapshot.updatedAtMillis, nowMillis)}の値"
                } else {
                    temperatureSourceDetail(snapshot)
                },
            )
            SourceRow("予報", snapshot.forecastSource)
            if (snapshot.location.isInJapan()) SourceRow("地図", "© OpenStreetMap contributors / 雨雲: 気象庁")
            SourceRow(
                "最終更新",
                Instant.ofEpochMilli(snapshot.updatedAtMillis).atZone(snapshot.forecastZoneId()).format(DateMinuteFormat),
            )
        }
    }
}

@Composable
private fun SourceRow(title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(title, Modifier.width(92.dp), color = HomeColors.Muted, fontSize = 11.sp)
        Text(detail, Modifier.weight(1f), color = HomeColors.Text, fontSize = 11.sp)
    }
}

private fun radarStatusWithoutReading(state: WeatherUiState): String = when {
    !state.selectionLoaded -> "地点を確認中"
    state.radarTarget() == null -> "現在地の確認待ち"
    else -> "${state.selectedLocation.radarProviderName().orEmpty()}レーダーを確認中"
}
