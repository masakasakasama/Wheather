package com.example.weather.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import com.example.weather.R

internal data class SkyStyle(val accent: Int, val atlas: Int?)

internal fun skyStyle(condition: String): SkyStyle = when (condition) {
    "晴れ" -> SkyStyle(0xffffce72.toInt(), R.drawable.sky0)
    "薄曇り" -> SkyStyle(0xffffe2af.toInt(), R.drawable.sky1)
    "曇り" -> SkyStyle(0xffd0daed.toInt(), R.drawable.sky2)
    "雨" -> SkyStyle(0xff70d6ff.toInt(), R.drawable.sky3)
    "雪" -> SkyStyle(0xffdefaff.toInt(), R.drawable.sky4)
    "霧" -> SkyStyle(0xffbcd2da.toInt(), R.drawable.sky5)
    "雷雨" -> SkyStyle(0xffd1b2ff.toInt(), R.drawable.sky6)
    else -> SkyStyle(0xffb8d1e6.toInt(), null)
}

// Only the icons flip. No worker, network request or widget update per frame.
internal fun animatedDay(context: Context, card: Bitmap, periods: List<HalfDay>, description: String): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_day)
    views.setImageViewBitmap(R.id.day_surface, card)
    views.setContentDescription(R.id.day_surface, description)
    val cache = mutableMapOf<Int, List<Bitmap>>()
    val count = if (ValueAnimator.areAnimatorsEnabled()) 16 else 1
    periods.forEachIndexed { index, part ->
        val host = if (index == 0) R.id.day_am else R.id.day_pm
        views.removeAllViews(host)
        val resource = skyStyle(part.condition).atlas ?: return@forEachIndexed
        val frames = cache.getOrPut(resource) {
            val sheet = BitmapFactory.decodeResource(context.resources, resource)
            val size = sheet.width / 4
            List(count) { i ->
                val frame = Bitmap.createBitmap(sheet, i % 4 * size, i / 4 * size, size, size)
                Bitmap.createScaledBitmap(frame, 96, 96, true)
            }
        }
        frames.forEach { bitmap ->
            val frame = RemoteViews(context.packageName, R.layout.widget_sky_frame)
            frame.setImageViewBitmap(R.id.sky_frame, bitmap)
            views.addView(host, frame)
        }
    }
    return views
}
