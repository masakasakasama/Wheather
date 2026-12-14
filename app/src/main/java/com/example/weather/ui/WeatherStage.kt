package com.example.weather.ui

import androidx.activity.compose.BackHandler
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
            Box(Modifier.matchParentSize().background(scrim))
            CompositionLocalProvider(SkyClock provides rememberSkyClock()) {
                content { preview = live }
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
