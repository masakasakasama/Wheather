package com.example.weather.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.sameSavedPlaceAs
import com.example.weather.ui.Landmark
import com.example.weather.ui.landmarkFor
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Horizontal offset of the forecast content while the user swipes between places. */
@Composable
internal fun rememberLocationSwipeOffset(): Animatable<Float, AnimationVector1D> = remember { Animatable(0f) }

/**
 * Swipe left/right anywhere on the home list to move to the next/previous saved place,
 * in tab order. Horizontal scrollers inside (place tabs, hourly forecast) keep their own
 * drags because they consume them first. At the first/last place the content only
 * rubber-bands. The content follows the finger via [locationSwipeShift].
 */
@Composable
internal fun Modifier.locationSwipe(
    offset: Animatable<Float, AnimationVector1D>,
    places: List<WeatherLocation>,
    selected: WeatherLocation,
    onSelect: (WeatherLocation) -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val currentPlaces by rememberUpdatedState(places)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val flingPxPerSecond = with(LocalDensity.current) { 700.dp.toPx() }

    fun target(direction: Int): WeatherLocation? {
        val index = currentPlaces.indexOfFirst { it.sameSavedPlaceAs(currentSelected) }
        return HomePresentation.swipeTargetIndex(index, currentPlaces.size, direction)?.let(currentPlaces::get)
    }

    return pointerInput(Unit) {
        val tracker = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking() },
            onDragCancel = { scope.launch { offset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) } },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                val next = offset.value + dragAmount
                // Resist when there is no place to move to in that direction.
                val direction = if (next < 0f) 1 else -1
                val factor = if (target(direction) != null) 1f else 0.25f
                scope.launch { offset.snapTo(offset.value + dragAmount * factor) }
            },
            onDragEnd = {
                val width = size.width.toFloat()
                val direction = HomePresentation.swipeDirection(
                    offsetPx = offset.value,
                    velocityPxPerSecond = tracker.calculateVelocity().x,
                    widthPx = width,
                    flingPxPerSecond = flingPxPerSecond,
                )
                val destination = target(direction)
                scope.launch {
                    if (destination == null) {
                        offset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                    } else {
                        offset.animateTo(-direction * width, tween(durationMillis = 160))
                        currentOnSelect(destination)
                        // Slide the new place in from the side the finger came from.
                        offset.snapTo(direction * width * 0.4f)
                        offset.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow))
                    }
                }
            },
        )
    }
}

/** Applies the swipe offset to one block of forecast content: slide and fade. */
internal fun Modifier.locationSwipeShift(offset: Animatable<Float, AnimationVector1D>): Modifier = graphicsLayer {
    val value = offset.value
    translationX = value
    alpha = 1f - (abs(value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f) * 0.7f
}

/** Older saved places can lack a country code. Resolve known cities by name and coordinates. */
internal fun WeatherLocation.flagEmoji(): String? {
    val code = when (landmarkFor(this)) {
        Landmark.SYDNEY -> "AU"
        Landmark.HEIDELBERG, Landmark.MUNICH -> "DE"
        Landmark.TOKYO -> "JP"
        Landmark.NONE -> countryCode?.takeIf { it.isNotBlank() } ?: if (isInJapan()) "JP" else null
    }
    return HomePresentation.flagEmoji(code)
}
