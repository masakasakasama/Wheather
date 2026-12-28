package com.example.weather.ui.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.identityKey
import com.example.weather.data.model.reorderedBy

private const val PlaceRowPrefix = "place:"

/** LazyColumn key of a saved place; only rows with such a key are drop targets. */
internal fun placeRowKey(location: WeatherLocation): String = PlaceRowPrefix + location.identityKey()

/** A visible place row, in pixels from the top of the list. */
internal data class PlaceRowBounds(val key: String, val offset: Int, val size: Int)

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** False while the measured rows still show the order from before a swap. */
internal fun rowsFollowOrder(keys: List<String>, rows: List<PlaceRowBounds>): Boolean {
    val indices = rows.sortedBy { it.offset }.map { keys.indexOf(it.key) }.filter { it >= 0 }
    return indices.zipWithNext().all { (above, below) -> above < below }
}

/**
 * Index in [keys] where the dragged place belongs: that of the farthest visible row whose
 * centre the dragged centre has reached. Its current index when it has reached none.
 */
internal fun dropTargetIndex(
    keys: List<String>,
    draggedKey: String,
    draggedCenter: Float,
    rows: List<PlaceRowBounds>,
): Int {
    val from = keys.indexOf(draggedKey)
    if (from < 0 || !rowsFollowOrder(keys, rows)) return from
    val centres = rows.sortedBy { it.offset }
        .map { keys.indexOf(it.key) to it.offset + it.size / 2f }
        .filter { it.first >= 0 }
    return centres.lastOrNull { (index, centre) -> index > from && draggedCenter >= centre }?.first
        ?: centres.firstOrNull { (index, centre) -> index < from && draggedCenter <= centre }?.first
        ?: from
}

/**
 * Drag-and-drop order of the saved places inside a LazyColumn. The order is kept here
 * while dragging and until the saved list catches up; [onReorder] is called once per drop.
 * Places are identified by [identityKey].
 */
internal class PlaceReorderState(
    private val listState: LazyListState,
    private val saved: State<List<WeatherLocation>>,
    private val onReorder: State<(List<String>) -> Unit>,
) {
    var draggedKey by mutableStateOf<String?>(null)
        private set

    private var localOrder by mutableStateOf<List<String>?>(null)
    private var orderBeforeDrag: List<String>? = null
    private var keysAtStart = emptyList<String>()

    /** Where the finger holds the row's top, before clamping. */
    private var fingerTop by mutableFloatStateOf(0f)
    private var travel = 0f

    val places: List<WeatherLocation>
        get() = localOrder?.let { saved.value.reorderedBy(it) } ?: saved.value

    private fun keys(): List<String> = places.map { it.identityKey() }

    private fun visibleRows(): List<PlaceRowBounds> = listState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
        (item.key as? String)?.takeIf { it.startsWith(PlaceRowPrefix) }
            ?.let { PlaceRowBounds(it.removePrefix(PlaceRowPrefix), item.offset, item.size) }
    }

    fun start(key: String): Boolean {
        if (draggedKey != null) return false
        val row = visibleRows().firstOrNull { it.key == key } ?: return false
        keysAtStart = keys()
        orderBeforeDrag = localOrder
        fingerTop = row.offset.toFloat()
        travel = 0f
        draggedKey = key
        return true
    }

    fun drag(key: String, deltaY: Float) {
        if (draggedKey != key) return
        fingerTop += deltaY
        travel += deltaY
        swapIfReached()
    }

    fun end(key: String) {
        if (draggedKey != key) return
        swapIfReached()
        draggedKey = null
        val result = keys()
        if (result == saved.value.reorderedBy(keysAtStart).map { it.identityKey() }) {
            restoreOrder()
        } else {
            onReorder.value(result)
        }
    }

    fun cancel(key: String) {
        if (draggedKey != key) return
        draggedKey = null
        restoreOrder()
    }

    /** One step without dragging, for accessibility actions. */
    fun move(key: String, step: Int) {
        if (draggedKey != null) return
        val keys = keys()
        val from = keys.indexOf(key)
        val next = keys.moved(from, from + step)
        if (next == keys) return
        show(next)
        onReorder.value(next)
    }

    fun onSavedChanged() {
        val dragged = draggedKey
        if (dragged != null) {
            if (dragged !in keys()) cancel(dragged)
            return
        }
        val order = localOrder ?: return
        // The saved list has caught up with the dropped order.
        if (saved.value.reorderedBy(order) == saved.value) localOrder = null
    }

    /** Offset of the dragged row from the slot the list has given it. */
    fun translationY(key: String): Float {
        val rows = visibleRows()
        val row = rows.firstOrNull { it.key == key } ?: return 0f
        return draggedTop(rows, row.size) - row.offset
    }

    /** Scrolls while the row is held near the top or bottom edge. Runs until the drag ends. */
    suspend fun autoScroll(density: Density) {
        val speed = with(density) { 600.dp.toPx() }
        var previous = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - previous) / 1_000_000_000f
            previous = now
            val key = draggedKey ?: return
            val keys = keys()
            val rows = visibleRows()
            if (!rowsFollowOrder(keys, rows)) continue
            swapIfReached()
            val size = rows.firstOrNull { it.key == key }?.size ?: continue
            val info = listState.layoutInfo
            val up = travel < 0f && fingerTop < info.viewportStartOffset + size / 2f
            val down = travel > 0f && fingerTop + size * 1.5f > info.viewportEndOffset
            if (!up && !down) continue
            val depth = if (up) {
                info.viewportStartOffset + size / 2f - fingerTop
            } else {
                fingerTop + size * 1.5f - info.viewportEndOffset
            }
            // Never past the outermost place: the dragged row would leave the list and be disposed.
            val edgeKey = if (up) keys.first() else keys.last()
            val edge = rows.firstOrNull { it.key == edgeKey }
            val room = when {
                edge == null -> Float.MAX_VALUE
                up -> (info.viewportStartOffset - edge.offset).toFloat()
                else -> (edge.offset + edge.size - info.viewportEndOffset).toFloat()
            }
            val amount = minOf(speed * seconds * (depth / size).coerceIn(0f, 1f), room)
            if (amount <= 0f) continue
            listState.scrollBy(if (up) -amount else amount)
            swapIfReached()
        }
    }

    private fun draggedTop(rows: List<PlaceRowBounds>, size: Int): Float {
        val keys = keys()
        val info = listState.layoutInfo
        var top = fingerTop
            .coerceAtMost((info.viewportEndOffset - size).toFloat())
            .coerceAtLeast(info.viewportStartOffset.toFloat())
        rows.firstOrNull { it.key == keys.firstOrNull() }?.let { top = maxOf(top, it.offset.toFloat()) }
        rows.firstOrNull { it.key == keys.lastOrNull() }?.let { top = minOf(top, (it.offset + it.size - size).toFloat()) }
        return top
    }

    private fun swapIfReached() {
        val key = draggedKey ?: return
        val rows = visibleRows()
        val size = rows.firstOrNull { it.key == key }?.size ?: return
        val keys = keys()
        val from = keys.indexOf(key)
        val to = dropTargetIndex(keys, key, draggedTop(rows, size) + size / 2f, rows)
        if (to != from) show(keys.moved(from, to))
    }

    private fun show(order: List<String>) {
        // LazyColumn follows the first visible key; hold the position so a swap there does not scroll.
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        localOrder = order
    }

    private fun restoreOrder() {
        localOrder = orderBeforeDrag
        onSavedChanged()
    }
}

@Composable
internal fun rememberPlaceReorderState(
    listState: LazyListState,
    savedLocations: List<WeatherLocation>,
    onReorder: (List<String>) -> Unit,
): PlaceReorderState {
    val saved = rememberUpdatedState(savedLocations)
    val currentOnReorder = rememberUpdatedState(onReorder)
    val state = remember(listState) { PlaceReorderState(listState, saved, currentOnReorder) }
    val density = LocalDensity.current
    LaunchedEffect(savedLocations) { state.onSavedChanged() }
    LaunchedEffect(state.draggedKey) {
        if (state.draggedKey != null) state.autoScroll(density)
    }
    return state
}

/** Drags the place as soon as it is touched. */
internal fun Modifier.dragHandle(state: PlaceReorderState, key: String, haptics: HapticFeedback): Modifier =
    pointerInput(state, key) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            if (!state.start(key)) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            var dropped = false
            try {
                dropped = drag(down.id) { change ->
                    state.drag(key, change.positionChange().y)
                    change.consume()
                }
            } finally {
                if (dropped) state.end(key) else state.cancel(key)
            }
        }
    }

/** Drags the place after a long press, leaving taps and scroll swipes alone. */
internal fun Modifier.dragAfterLongPress(state: PlaceReorderState, key: String, haptics: HapticFeedback): Modifier =
    pointerInput(state, key) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                if (state.start(key)) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            onDrag = { change, amount ->
                change.consume()
                state.drag(key, amount.y)
            },
            onDragEnd = { state.end(key) },
            onDragCancel = { state.cancel(key) },
        )
    }
