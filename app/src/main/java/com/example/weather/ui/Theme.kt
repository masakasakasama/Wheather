package com.example.weather.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Dark-first palette aligned with the refreshed mobile weather experience. */
internal object WeatherPalette {
    val Background = Color(0xFF0B0F14)
    val Surface = Color(0xFF111821)
    val SurfaceVariant = Color(0xFF1B2633)
    val Outline = Color(0xFF2A3948)

    val Primary = Color(0xFF5BA2FF)
    val Secondary = Color(0xFF7CB8FF)
    val Tertiary = Color(0xFFFFB15C)

    val OnSurface = Color(0xFFF2F7FC)
    val OnSurfaceVariant = Color(0xFF9BAFC2)

    val Danger = Color(0xFFFF6B6B)
}

private val WeatherShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
internal fun WeatherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = WeatherPalette.Background,
            surface = WeatherPalette.Surface,
            surfaceVariant = WeatherPalette.SurfaceVariant,
            primary = WeatherPalette.Primary,
            onPrimary = Color(0xFF071522),
            secondary = WeatherPalette.Secondary,
            tertiary = WeatherPalette.Tertiary,
            onBackground = WeatherPalette.OnSurface,
            onSurface = WeatherPalette.OnSurface,
            onSurfaceVariant = WeatherPalette.OnSurfaceVariant,
            outline = WeatherPalette.Outline,
            error = WeatherPalette.Danger,
        ),
        shapes = WeatherShapes,
        content = content,
    )
}
