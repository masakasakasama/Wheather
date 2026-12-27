package com.example.weather.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.sameSavedPlaceAs
import com.example.weather.data.model.shortName
import com.example.weather.ui.place.flagEmoji
import com.example.weather.ui.place.rememberDisplayPlaceName

@Composable
internal fun PlaceTabs(places: List<WeatherLocation>, location: WeatherLocation, onSelect: (WeatherLocation) -> Unit) {
    val tabs = rememberLazyListState()
    val selectedIndex = places.indexOfFirst { it.sameSavedPlaceAs(location) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) tabs.scrollToItem(selectedIndex)
    }
    LazyRow(state = tabs, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(places) { place ->
            val selected = place.sameSavedPlaceAs(location)
            Box(
                Modifier.selectable(selected, role = Role.Tab) { onSelect(place) }
                    .heightIn(min = 48.dp).widthIn(min = 48.dp).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.padding(vertical = 10.dp).alpha(if (selected) 1f else .75f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlagPrefix(place, fontSize = 14.sp, gap = 5.dp)
                    Text(
                        if (place.isDeviceLocation()) place.shortName() else rememberDisplayPlaceName(place),
                        color = Color.White,
                        fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
                if (selected) {
                    Spacer(Modifier.align(Alignment.BottomCenter).width(24.dp).height(2.dp)
                        .background(HomeColors.Accent, RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}

/** The flag and its gap ahead of a place name; nothing for a place without a known country. */
@Composable
internal fun FlagPrefix(place: WeatherLocation, fontSize: TextUnit, gap: Dp) {
    place.flagEmoji()?.let { flag ->
        Text(flag, fontSize = fontSize)
        Spacer(Modifier.width(gap))
    }
}
