package com.example.weather.ui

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
    private val icons = android.util.LruCache<Int, android.graphics.Bitmap>(16)
    private var sheet: android.graphics.Bitmap? = null

    @Synchronized fun get(context: android.content.Context, index: Int): android.graphics.Bitmap {
        icons.get(index)?.let { return it }
        val image = sheet ?: android.graphics.BitmapFactory.decodeResource(
            context.resources, com.example.weather.R.drawable.forecast_art
        ).also { sheet = it }
        val side = image.width / 4
        return android.graphics.Bitmap.createBitmap(image, index % 4 * side, index / 4 * side, side, side)
            .also { icons.put(index, it) }
    }
}
