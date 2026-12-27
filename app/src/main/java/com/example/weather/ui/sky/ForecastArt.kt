package com.example.weather.ui.sky

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.example.weather.R
import com.example.weather.data.model.WeatherScene
import com.example.weather.data.model.weatherScene

internal val WeatherScene.isSnow: Boolean
    get() = this == WeatherScene.SNOW || this == WeatherScene.SNOW_SHOWER

internal fun artIndex(code: Int?, night: Boolean = false): Int? = when (weatherScene(code)) {
    WeatherScene.CLEAR -> if (night) 7 else 0
    WeatherScene.PARTLY -> if (night) 8 else 1
    WeatherScene.CLOUDY -> 2
    WeatherScene.RAIN -> 3
    WeatherScene.SNOW -> 4
    WeatherScene.FOG -> 5
    WeatherScene.STORM -> 6
    WeatherScene.DRIZZLE -> 9
    WeatherScene.SHOWER -> if (night) 12 else 10
    WeatherScene.SNOW_SHOWER -> if (night) 13 else 11
    WeatherScene.UNKNOWN -> null
}

internal object ForecastArt {
    private val icons = LruCache<Int, Bitmap>(16)
    private var sheet: Bitmap? = null

    @Synchronized fun get(context: Context, index: Int): Bitmap {
        icons.get(index)?.let { return it }
        val image = sheet ?: BitmapFactory.decodeResource(
            context.resources, R.drawable.forecast_art
        ).also { sheet = it }
        val side = image.width / 4
        return Bitmap.createBitmap(image, index % 4 * side, index / 4 * side, side, side)
            .also { icons.put(index, it) }
    }
}
