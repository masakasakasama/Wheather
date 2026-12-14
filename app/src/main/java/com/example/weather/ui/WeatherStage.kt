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
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color(0xB0061425), .42f to Color(0x80051324), 1f to Color(0x40030B18),
            )))
            if (landmark != Landmark.NONE) {
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color.Transparent, .19f to Color.Transparent,
                    .35f to Color(0x62040E1E), .51f to Color(0x26040E1E), 1f to Color.Transparent
                )))
            }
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
