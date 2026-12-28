package com.example.weather.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.place.flagEmoji
import kotlinx.coroutines.delay

@Composable
internal fun HomeHeader(
    state: WeatherUiState,
    name: String,
    nowMillis: Long,
    actions: HomeActions,
    onLocations: () -> Unit,
    onSettings: () -> Unit,
) {
    Column {
        GermanyClock()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 192.dp + scaledWidth(100)
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val unverified = state.isDeviceLocationUnverified || state.showsPreviousPlace
                        PlaceTitle(state.selectedLocation, name, unverified, stacked)
                        StatusLine(headerStatus(state, nowMillis))
                    }
                    if (!stacked) HeaderActions(state.isRefreshing, actions, onLocations, onSettings)
                }
                if (stacked) {
                    Box(Modifier.align(Alignment.End)) {
                        HeaderActions(state.isRefreshing, actions, onLocations, onSettings)
                    }
                }
            }
        }
        PlaceTabs(state.savedLocations, state.selectedLocation, actions.onSelectLocation)
    }
}

/** One-line German local time; ticks on minute boundaries only while the screen is visible. */
@Composable
private fun GermanyClock() {
    val owner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(HomePresentation.millisToNextMinute(System.currentTimeMillis()))
            }
        }
    }
    val label = HomePresentation.germanyTimeLabel(now)
    val description = "ドイツの現地時間 " + label.removePrefix("ドイツ ").replace("・", "、")
    Text(
        "${flagEmoji("DE")} $label",
        Modifier.padding(bottom = 4.dp).semantics { contentDescription = description },
        color = HomeColors.Muted,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun PlaceTitle(location: WeatherLocation, name: String, unverified: Boolean, stacked: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val flag = location.flagEmoji()
        if (flag != null) {
            FlagBadge(flag, size = if (stacked) 24.dp else 28.dp)
            Spacer(Modifier.width(8.dp))
        } else {
            Icon(Icons.Outlined.LocationOn, null, Modifier.size(16.dp), tint = HomeColors.Text)
            Spacer(Modifier.width(4.dp))
        }
        Text(name, Modifier.weight(1f, fill = false), color = Color.White, fontWeight = FontWeight.SemiBold,
            fontSize = if (stacked) 18.sp else 21.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        if (location.isDeviceLocation() && !unverified) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Outlined.MyLocation, "現在地", Modifier.size(14.dp), tint = HomeColors.Accent)
        }
    }
}

/** Always exactly one line, so nothing below moves when a refresh finishes. */
@Composable
private fun StatusLine(status: HeaderStatus) {
    Text(
        status.text,
        color = if (status.old) HomeColors.Warm else HomeColors.Muted,
        fontSize = 12.sp,
        fontWeight = if (status.old) FontWeight.SemiBold else null,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun HeaderActions(isRefreshing: Boolean, actions: HomeActions, onLocations: () -> Unit, onSettings: () -> Unit) {
    Row {
        HeaderButton(actions.onUseDeviceLocation) {
            Icon(Icons.Outlined.MyLocation, "現在地に切り替え", Modifier.size(22.dp))
        }
        HeaderButton(actions.onRefresh, enabled = !isRefreshing) {
            if (isRefreshing) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = HomeColors.Accent)
            } else {
                Icon(Icons.Outlined.Refresh, "更新", Modifier.size(20.dp))
            }
        }
        HeaderButton(onSettings) { Icon(Icons.Outlined.Settings, "設定", Modifier.size(22.dp)) }
        HeaderButton(onLocations) { Icon(Icons.Outlined.Add, "地点を追加・管理", Modifier.size(22.dp)) }
    }
}

/** The flag emoji in a frosted rounded tile, so it reads as a badge on any sky background. */
@Composable
private fun FlagBadge(flag: String, size: Dp) {
    Box(
        Modifier.size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(flag, fontSize = (size.value * 0.62f).sp, lineHeight = (size.value * 0.62f).sp)
    }
}

@Composable
private fun HeaderButton(onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = HomeColors.HeaderButton,
            contentColor = HomeColors.HeaderButtonContent,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = HomeColors.Muted,
        ),
        content = content,
    )
}
