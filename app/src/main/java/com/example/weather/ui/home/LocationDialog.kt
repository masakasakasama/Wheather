package com.example.weather.ui.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.identityKey
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.place.displayWithRegion
import com.example.weather.widget.WidgetConfigActivity

@Composable
internal fun LocationDialog(
    state: WeatherUiState,
    onDismiss: () -> Unit,
    onSearchLocations: (String) -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onReorderLocations: (List<String>) -> Unit,
    onDeleteLocation: (WeatherLocation) -> Unit,
    onUseDeviceLocation: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val reorder = rememberPlaceReorderState(listState, state.savedLocations, onReorderLocations)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("地点") },
        text = {
            val places = reorder.places
            LazyColumn(
                modifier = Modifier.heightIn(max = 520.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "query") {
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
                if (state.isSearchingLocation) item(key = "searching") { CircularProgressIndicator(Modifier.size(22.dp)) }
                state.locationSearchMessage?.let { item(key = "message") { Text(it, color = HomeColors.Muted, fontSize = 11.sp) } }
                itemsIndexed(state.searchResults.take(8), key = { index, _ -> "search:$index" }) { _, location ->
                    SearchResultRow(location, onClick = { onSelectLocation(location) })
                }
                item(key = "divider") { HorizontalDivider() }
                item(key = "actions") {
                    val context = LocalContext.current
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = onUseDeviceLocation) { Text("現在地を使う") }
                        TextButton(onClick = { context.startActivity(Intent(context, WidgetConfigActivity::class.java)) }) {
                            Text("ウィジェット設定")
                        }
                    }
                }
                if (places.size >= 2) {
                    item(key = "hint") { Text("≡ をドラッグして並べ替え", color = HomeColors.Muted, fontSize = 11.sp) }
                }
                itemsIndexed(places, key = { _, location -> placeRowKey(location) }) { index, location ->
                    val key = location.identityKey()
                    val rowModifier = if (reorder.draggedKey == key) {
                        val shape = RoundedCornerShape(12.dp)
                        Modifier
                            .zIndex(1f)
                            .graphicsLayer { translationY = reorder.translationY(key) }
                            .shadow(8.dp, shape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
                    } else if (reorder.draggedKey != null) {
                        Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                    } else {
                        // Always on, a row pushed out by search results would animate for ever.
                        Modifier
                    }
                    SavedPlaceRow(
                        location = location,
                        reorder = reorder,
                        canMoveUp = index > 0,
                        canMoveDown = index < places.lastIndex,
                        onSelect = { onSelectLocation(location) },
                        onDelete = { onDeleteLocation(location) },
                        modifier = rowModifier,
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
private fun SavedPlaceRow(
    location: WeatherLocation,
    reorder: PlaceReorderState,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val key = location.identityKey()
    val name = location.displayWithRegion()
    val haptics = LocalHapticFeedback.current
    // TalkBack cannot drag, so the same move is offered as actions.
    val moveActions = Modifier.semantics(mergeDescendants = true) {
        customActions = buildList {
            if (canMoveUp) add(CustomAccessibilityAction("上へ移動") { reorder.move(key, -1); true })
            if (canMoveDown) add(CustomAccessibilityAction("下へ移動") { reorder.move(key, 1); true })
        }
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(48.dp).dragHandle(reorder, key, haptics).then(moveActions),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.DragHandle, "${name}を並べ替え", tint = HomeColors.Muted)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(onClick = onSelect)
                // After clickable, so a long press consumes the release before it counts as a tap.
                .dragAfterLongPress(reorder, key, haptics)
                .then(moveActions),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlagPrefix(location, fontSize = 16.sp, gap = 8.dp)
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = onDelete) { Text("削除") }
    }
}
