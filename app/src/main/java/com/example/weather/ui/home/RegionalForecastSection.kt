package com.example.weather.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.api.JmaRegionalForecast
import com.example.weather.data.model.TokyoZone
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.weatherScene
import com.example.weather.ui.sky.isSnow
import java.time.Instant
import java.time.LocalDateTime

@Composable
internal fun RegionalSnowHeadsUp(snapshot: WeatherSnapshot, regional: JmaRegionalForecast, now: LocalDateTime) {
    val today = now.toLocalDate()
    val notices = listOf("今日" to today, "明日" to today.plusDays(1)).mapNotNull { (label, date) ->
        val code = snapshot.daily.firstOrNull { it.date == date.toString() }?.weatherCode
        val modelSnow = weatherScene(code).isSnow ||
            rainSnowSummary(snapshot.hourly, date, now) != null
        regionalSnowNotice(regional.weatherByDate[date], modelSnow)?.let { "$label：$it" }
    }
    if (notices.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().background(HomeColors.SnowNotice, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("気象庁・${regional.areaName}", color = HomeColors.Accent, fontSize = 11.sp)
        notices.forEach { Text(it, color = HomeColors.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
internal fun OfficialRegionalSection(forecast: JmaRegionalForecast, nowMillis: Long) {
    val localToday = Instant.ofEpochMilli(nowMillis).atZone(TokyoZone).toLocalDate()
    val days = listOf("今日" to localToday, "明日" to localToday.plusDays(1)).mapNotNull { (label, date) ->
        forecast.weatherByDate[date]?.let { label to it }
    }
    if (days.isEmpty()) return
    val issued = Instant.ofEpochMilli(forecast.issuedAtMillis).atZone(TokyoZone)
        .format(DateMinuteFormat)
    val uriHandler = LocalUriHandler.current
    SectionCard {
        SectionTitle("気象庁の広域予報", subtitle = "${forecast.areaName} ・ $issued 発表")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            days.forEach { (label, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, color = HomeColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text, color = HomeColors.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }
            Text("区域全体の予報。地点ごとの時間別予報とは別です。", color = HomeColors.Muted, fontSize = 11.sp)
        }
        TextButton(
            onClick = { runCatching { uriHandler.openUri(forecast.sourceUrl) } },
            modifier = Modifier.padding(horizontal = 5.dp),
        ) {
            Text("出典：気象庁ホームページ", color = HomeColors.Accent, fontSize = 12.sp)
        }
    }
}
