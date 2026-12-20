package com.example.weather.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.WeatherUiState
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.widget.WidgetConfigActivity

/** The previously saved GPS fix is not presented as the current map position. */
internal fun WeatherUiState.radarMapLocation(): WeatherLocation? = selectedLocation.takeIf {
    selectionLoaded && it.isInJapan() && (!it.isDeviceLocation() || it == verifiedLocation)
}

@Composable
fun HomeScreen(
    state: WeatherUiState,
    appVersionName: String,
    onRefreshLocation: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onSearchLocations: (String) -> Unit,
    onMoveLocation: (WeatherLocation, Int) -> Unit,
    onDeleteLocation: (WeatherLocation) -> Unit,
    onUpdateNotificationSettings: (NotificationSettings) -> Unit,
    onCheckUpdate: () -> Unit,
    onDismissUpdateCheckMessage: () -> Unit,
    onDismissInstallError: () -> Unit,
) {
    var showLocations by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val location = state.radarMapLocation()
    val selected = state.selectedLocation
    val placeName = if (state.selectionLoaded && (!selected.isDeviceLocation() || selected == state.verifiedLocation)) {
        rememberDisplayPlaceName(selected)
    } else if (state.selectionLoaded) "現在地" else ""

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text("雨雲レーダー", style = MaterialTheme.typography.titleMedium)
                if (placeName.isNotEmpty()) {
                    Text(
                        placeName, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = {
                    if (location != null) refreshKey++ else onRefreshLocation()
                },
                enabled = location != null || (state.selectionLoaded && selected.isDeviceLocation() && !state.isLocating),
            ) {
                Icon(Icons.Outlined.Refresh, "レーダーを更新")
            }
            IconButton(onClick = { showLocations = true }) { Icon(Icons.Outlined.LocationOn, "地点を変更") }
            IconButton(onClick = { showSettings = true }) { Icon(Icons.Outlined.Settings, "設定") }
        }

        if (location != null) {
            RadarScreen(location, refreshKey, state.foregroundActive, Modifier.weight(1f))
        } else {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    !state.selectionLoaded || state.isLocating -> CircularProgressIndicator()
                    else -> Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!selected.isInJapan() && (!selected.isDeviceLocation() ||
                                selected == state.verifiedLocation)
                        ) {
                            Text("気象庁の雨雲レーダーは日本国内のみ対応しています。")
                            FilledTonalButton(onClick = { showLocations = true }) { Text("地点を変更") }
                        } else {
                            Text(state.locationError ?: "現在地を取得できませんでした。")
                            FilledTonalButton(onClick = onUseDeviceLocation) { Text("現在地を再取得") }
                            TextButton(onClick = { showLocations = true }) { Text("地点を変更") }
                        }
                    }
                }
            }
        }
    }

    if (showLocations) {
        RadarLocationDialog(
            state = state,
            onDismiss = { showLocations = false },
            onSearchLocations = onSearchLocations,
            onSelectLocation = {
                onSelectLocation(it)
                showLocations = false
            },
            onMoveLocation = onMoveLocation,
            onDeleteLocation = onDeleteLocation,
            onUseDeviceLocation = {
                onUseDeviceLocation()
                showLocations = false
            },
        )
    }

    if (showSettings) {
        RadarSettingsDialog(
            settings = state.notificationSettings,
            appVersionName = appVersionName,
            isCheckingUpdate = state.isCheckingUpdate,
            updateCheckMessage = state.updateCheckMessage,
            onCheckUpdate = onCheckUpdate,
            onDismiss = {
                showSettings = false
                onDismissUpdateCheckMessage()
            },
            onSave = {
                onUpdateNotificationSettings(it)
                showSettings = false
                onDismissUpdateCheckMessage()
            },
        )
    }

    // Keep installer failures visible without returning a non-radar card to the home.
    if (state.installError != null) {
        AlertDialog(
            onDismissRequest = onDismissInstallError,
            text = { Text(state.installError) },
            confirmButton = { TextButton(onClick = onDismissInstallError) { Text("閉じる") } },
        )
    }
}

@Composable
private fun RadarLocationDialog(
    state: WeatherUiState,
    onDismiss: () -> Unit,
    onSearchLocations: (String) -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onMoveLocation: (WeatherLocation, Int) -> Unit,
    onDeleteLocation: (WeatherLocation) -> Unit,
    onUseDeviceLocation: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("地点") },
        text = {
            LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("都市を検索") },
                        placeholder = { Text("Heidelberg, Berlin, 東京") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            FilledIconButton(onClick = { onSearchLocations(query) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Outlined.Search, "検索")
                            }
                        },
                    )
                }
                if (state.isSearchingLocation) item { CircularProgressIndicator(Modifier.size(22.dp)) }
                state.locationSearchMessage?.let { item { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp) } }
                items(state.searchResults.take(8)) { location ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { onSelectLocation(location) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        location.flagEmoji()?.let { flag ->
                            Text(flag, fontSize = 18.sp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(location.displayWithRegion(), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                item { HorizontalDivider() }
                item {
                    val context = LocalContext.current
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = onUseDeviceLocation) { Text("現在地を使う") }
                        TextButton(onClick = { context.startActivity(Intent(context, WidgetConfigActivity::class.java)) }) {
                            Text("ウィジェット設定")
                        }
                    }
                }
                items(state.savedLocations) { location ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).clickable { onSelectLocation(location) }, verticalAlignment = Alignment.CenterVertically) {
                            location.flagEmoji()?.let { flag ->
                                Text(flag, fontSize = 16.sp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(location.displayWithRegion(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { onMoveLocation(location, -1) }) { Text("↑") }
                        TextButton(onClick = { onMoveLocation(location, 1) }) { Text("↓") }
                        TextButton(onClick = { onDeleteLocation(location) }) { Text("削除") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

@Composable
private fun RadarSettingsDialog(
    settings: NotificationSettings,
    appVersionName: String,
    isCheckingUpdate: Boolean,
    updateCheckMessage: String?,
    onCheckUpdate: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (NotificationSettings) -> Unit,
) {
    var draft by remember(settings) { mutableStateOf(settings) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SettingSwitch("雨の接近通知", draft.rainNotificationsEnabled) { draft = draft.copy(rainNotificationsEnabled = it) }
                SettingSwitch("重要な気象情報", draft.disasterNotificationsEnabled) { draft = draft.copy(disasterNotificationsEnabled = it) }
                HorizontalDivider()
                Text("雨の通知条件", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text("${draft.rainLookAheadHours}時間以内 / ${draft.rainProbabilityThreshold}%以上 / ${draft.rainAmountThresholdMm.toString().removeSuffix(".0")}mm以上", fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    TextButton(onClick = { draft = draft.copy(rainLookAheadHours = (draft.rainLookAheadHours - 1).coerceAtLeast(1)) }) { Text("時間−") }
                    TextButton(onClick = { draft = draft.copy(rainLookAheadHours = (draft.rainLookAheadHours + 1).coerceAtMost(12)) }) { Text("時間＋") }
                    TextButton(onClick = { draft = draft.copy(rainProbabilityThreshold = (draft.rainProbabilityThreshold + 10).coerceAtMost(100)) }) { Text("確率＋") }
                }
                HorizontalDivider()
                Text("v$appVersionName", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                OutlinedButton(onClick = onCheckUpdate, enabled = !isCheckingUpdate) {
                    Text(if (isCheckingUpdate) "確認中" else "アップデートを確認")
                }
                updateCheckMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
