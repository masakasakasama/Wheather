package com.example.weather.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun WeatherStage(live: WeatherScene, landmark: Landmark = Landmark.NONE, content: @Composable (() -> Unit) -> Unit) {
    var preview by remember { mutableStateOf<WeatherScene?>(null) }
    val scene = preview ?: live
    var reveal by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    var motion by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val distance = with(LocalDensity.current) { 240.dp.toPx() }
    fun settle(open: Boolean) {
        motion?.cancel()
        motion = scope.launch {
            animate(reveal, if (open) 1f else 0f, animationSpec = tween(230)) { value, _ -> reveal = value }
            closing = false
        }
    }
    val drag = rememberDraggableState { delta ->
        reveal = (reveal - delta / distance).coerceIn(0f, 1f)
    }
    val gesture = Modifier.draggable(
        state = drag, orientation = Orientation.Vertical,
        onDragStarted = { motion?.cancel(); closing = reveal > .8f },
        onDragStopped = { velocity ->
            settle(when {
                velocity < -distance -> true
                velocity > distance -> false
                else -> reveal >= (if (closing) .86f else .32f)
            })
        },
    )
    BackHandler(enabled = preview == null && reveal > 0f) { settle(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF101E32))) {
        if (resumed) {
            AndroidView(
                factory = { WeatherTexture(it) },
                modifier = Modifier.matchParentSize(),
                update = { it.scene = scene; it.landmark = landmark },
                onRelease = { it.dispose() },
            )
        }
        if (preview == null) {
            // A single scrim keeps the skyline visible between the header and the forecast.
            val scrim = if (landmark == Landmark.NONE) {
                Brush.verticalGradient(
                    0f to Color(0xB0061425), .42f to Color(0x80051324), 1f to Color(0x40030B18),
                )
            } else {
                Brush.verticalGradient(
                    0f to Color(0x90061425), .14f to Color(0x68061425),
                    .21f to Color(0x22061425), .30f to Color(0x30051324),
                    .39f to Color(0x52051324), .51f to Color(0x14030B18), 1f to Color(0x20030B18),
                )
            }
            Box(Modifier.matchParentSize().graphicsLayer { alpha = 1f - reveal }.background(scrim))
            Box(Modifier.matchParentSize().graphicsLayer {
                translationY = -size.height * reveal
                alpha = 1f - reveal
            }.then(if (reveal >= .99f) Modifier.clearAndSetSemantics {} else Modifier)) {
                CompositionLocalProvider(SkyClock provides rememberSkyClock()) {
                    content { preview = live }
                }
            }
            val full = reveal >= .99f
            if (full || closing) {
                Box(Modifier.matchParentSize().then(gesture).clickable(onClickLabel = "予報に戻る") { settle(false) })
            }
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .width(144.dp).height(48.dp).then(gesture)
                .semantics { contentDescription = if (full) "予報に戻る" else "上に引いて背景を全画面表示" }
                .clickable { settle(!full) }, contentAlignment = Alignment.Center) {
                Box(Modifier.width(64.dp).height(6.dp)
                    .background(Color(0x8008192D), RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(54.dp).height(4.dp)
                        .background(Color(0xDBE4F4FF), RoundedCornerShape(3.dp)))
                }
            }
        } else {
            BackHandler { preview = null }
            Column(
                Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp)
                    .background(Color(0xCC091629), RoundedCornerShape(24.dp)).padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${scene.label}  ·  ${scene.ordinal + 1} / ${WeatherScene.entries.size}", color = Color.White)
                Row {
                    TextButton({ preview = scene.step(-1) }) { Text("前へ", color = Color.White) }
                    TextButton({ preview = scene.step(1) }) { Text("次へ", color = Color.White) }
                    TextButton({ preview = null }) { Text("閉じる", color = Color.White) }
                }
            }
        }
    }
}
