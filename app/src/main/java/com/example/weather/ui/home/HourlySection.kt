package com.example.weather.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.CurrentCondition
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.ui.sky.ForecastIcon
import java.time.LocalDateTime

internal fun hourlyCellPixels(available: Int, minimum: Int): Int {
    val columns = (available / minimum).coerceAtLeast(1)
    return available / columns
}

@Composable
internal fun HourlySection(
    snapshot: WeatherSnapshot,
    forecastTime: LocalDateTime,
    condition: CurrentCondition?,
    fetchedText: String?,
) {
    val strip = hourlyStrip(snapshot, forecastTime, condition, fetchedText)
    SectionCard {
        SectionTitle(
            "1時間ごとの予報",
            subtitle = strip.subtitle,
            trailing = if (strip.showAmount) "降水確率・量・風" else "気温・降水確率・風",
            clock = true,
        )
        if (strip.columns.isEmpty()) {
            Text("時間予報を取得できません", Modifier.padding(horizontal = 16.dp), color = HomeColors.Muted)
            return@SectionCard
        }
        HourlyColumns(strip)
    }
}

/** Fit the longest real label at the current font scale instead of reserving a wide fixed column. */
@Composable
private fun rememberMinimumColumnPixels(strip: HourlyStrip): Int {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    return remember(strip.columns, density, strip.showAmount) {
        val width = strip.columns.maxOf { column ->
            val labels = buildList {
                add(column.clockLabel to 12.sp)
                add(column.probabilityLabel to 12.sp)
                add(column.windLabel to 11.sp)
                add(HomePresentation.temperatureLabel(column.temperatureC) to 13.sp)
                if (strip.showAmount) add(column.amountLabel to 11.sp)
            }
            labels.maxOf { (label, font) ->
                measurer.measure(label, TextStyle(fontSize = font, fontWeight = FontWeight.SemiBold)).size.width
            }
        }
        with(density) { maxOf(42.dp.roundToPx(), width + 5.dp.roundToPx()) }
    }
}

/** The horizontally scrolled rows; only whole columns are visible. */
@Composable
private fun HourlyColumns(strip: HourlyStrip) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        val density = LocalDensity.current
        val cellPx = hourlyCellPixels(constraints.maxWidth, rememberMinimumColumnPixels(strip))
        val cell = with(density) { cellPx.toDp() }
        val viewport = cell * (constraints.maxWidth / cellPx.coerceAtLeast(1))
        val graphHeight = with(density) { 43.dp + 20.sp.toDp() }
        Column(
            Modifier.width(viewport).align(Alignment.Center).horizontalScroll(rememberScrollState())
                .drawBehind {
                    if (strip.columns.first().isNow) {
                        drawRoundRect(HomeColors.NowColumn, size = Size(cellPx.toFloat(), size.height),
                            cornerRadius = CornerRadius(14.dp.toPx()))
                    }
                }
                .padding(vertical = 6.dp),
        ) {
            ClockAndIconRow(strip.columns, cell)
            TemperatureGraph(
                values = strip.columns.map { it.temperatureC },
                modifier = Modifier.width(cell * strip.columns.size).height(graphHeight),
            )
            ProbabilityRow(strip.columns, cell)
            if (strip.showAmount) {
                Spacer(Modifier.height(3.dp))
                AmountRow(strip.columns, cell)
            }
            Spacer(Modifier.height(3.dp))
            WindRow(strip.columns, cell)
        }
    }
}

@Composable
private fun ClockAndIconRow(columns: List<HourlyColumn>, cell: Dp) {
    Row {
        columns.forEach { column ->
            Column(
                Modifier.width(cell),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    if (column.isNow) "今" else column.clockLabel,
                    color = if (column.isNow) Color.White else HomeColors.Muted,
                    fontSize = 12.sp,
                    fontWeight = if (column.isNow) FontWeight.SemiBold else FontWeight.Normal,
                )
                ForecastIcon(column.weatherCode, Modifier.size(28.dp), column.night)
            }
        }
    }
}

@Composable
private fun ProbabilityRow(columns: List<HourlyColumn>, cell: Dp) {
    Row {
        columns.forEach { column ->
            Text(
                column.probabilityLabel,
                Modifier.width(cell), color = HomeColors.Accent, fontSize = 12.sp,
                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AmountRow(columns: List<HourlyColumn>, cell: Dp) {
    Row {
        columns.forEach { column ->
            Text(
                column.amountLabel, Modifier.width(cell),
                color = if (column.wet) HomeColors.RainAmount else HomeColors.Muted,
                fontSize = 11.sp, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center, maxLines = 1,
            )
        }
    }
}

@Composable
private fun WindRow(columns: List<HourlyColumn>, cell: Dp) {
    Row {
        columns.forEach { column ->
            Text(
                column.windLabel, Modifier.width(cell),
                color = if (column.strongWind) HomeColors.Warm else HomeColors.Muted,
                fontSize = 11.sp, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center, maxLines = 1,
            )
        }
    }
}
