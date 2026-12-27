package com.example.weather.ui.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.WeatherLocation
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.place.displayWithRegion
import com.example.weather.widget.WidgetConfigActivity

@Composable
internal fun LocationDialog(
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
                state.locationSearchMessage?.let { item { Text(it, color = HomeColors.Muted, fontSize = 11.sp) } }
                items(state.searchResults.take(8)) { location ->
                    SearchResultRow(location, onClick = { onSelectLocation(location) })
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
                    SavedPlaceRow(
                        location = location,
                        onSelect = { onSelectLocation(location) },
                        onMove = { direction -> onMoveLocation(location, direction) },
                        onDelete = { onDeleteLocation(location) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

@Composable
private fun SearchResultRow(location: WeatherLocation, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HomeColors.SoftBlue)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlagPrefix(location, fontSize = 18.sp, gap = 10.dp)
        Text(location.displayWithRegion(), color = HomeColors.Text)
    }
}

@Composable
private fun SavedPlaceRow(location: WeatherLocation, onSelect: () -> Unit, onMove: (Int) -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable(onClick = onSelect), verticalAlignment = Alignment.CenterVertically) {
            FlagPrefix(location, fontSize = 16.sp, gap = 8.dp)
            Text(location.displayWithRegion(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = { onMove(-1) }) { Text("↑") }
        TextButton(onClick = { onMove(1) }) { Text("↓") }
        TextButton(onClick = onDelete) { Text("削除") }
    }
}
