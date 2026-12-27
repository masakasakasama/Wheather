package com.example.weather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

internal fun dayCard(place: String, dateLabel: String, halves: List<HalfDay>, updated: String,
                     width: Float, height: Float): Bitmap {
    val w = width.coerceAtLeast(1f)
    val h = height.coerceAtLeast(1f)
    val density = min(3f, 460f / max(w, h))
    val bitmap = Bitmap.createBitmap(ceil(w * density).toInt(), ceil(h * density).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(density, density)
    val painter = DayCardPainter(canvas, w, h)
    painter.background()
    painter.header(place, dateLabel)
    halves.forEachIndexed { i, part -> painter.halfDay(part, x = w * if (i == 0) .26f else .74f) }
    painter.footer(updated)
    return bitmap
}

/**
 * Draws one card of [w] × [h]. A single paint is shared on purpose: a gradient takes the alpha of the colour drawn
 * last, so the order of the calls is part of the look.
 */
private class DayCardPainter(private val canvas: Canvas, private val w: Float, private val h: Float) {
    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val ivory = Color.rgb(246, 250, 255)
    private val mist = Color.rgb(184, 209, 230)
    private val ice = Color.rgb(133, 215, 255)
    private val s = min(w / 154f, h / 154f)

    fun background() {
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xff294361.toInt(), 0xff122840.toInt(),
            0xff081829.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, 22*s, 22*s, p)
        p.shader = null
        p.strokeCap = Paint.Cap.ROUND
    }

    /** Place and date, then the rules under them and between the two halves. */
    fun header(place: String, dateLabel: String) {
        val cx = w / 2
        label(place, .31f*w, .097f*h, 14f, ivory, .50f*w, true)
        label(dateLabel, .77f*w, .097f*h, 12f, ivory, .34f*w, true)
        line(.09f*w, .184f*h, .91f*w, .184f*h, 0x35ffffff, .8f)
        line(cx, .275f*h, cx, .825f*h, 0x35ffffff, .8f)
    }

    fun halfDay(part: HalfDay, x: Float) {
        val kind = part.condition
        val accent = skyStyle(kind).accent
        p.shader = RadialGradient(x, .46f*h, 40*s, (accent and 0xffffff) or 0x31000000,
            accent and 0xffffff, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, .46f*h, 40*s, p)
        p.shader = null
        label(part.title, x, .266f*h, 12f, accent, .4f*w, true)
        if (kind == "予報なし") label(kind, x, .46f*h, 11f, mist, .4f*w)
        label(part.range, x, .674f*h, 19f, ivory, .43f*w, true)
        val chance = part.rain.removeSuffix("%").toIntOrNull() ?: 0
        label("降水 ${part.rain}", x, .806f*h, 11.5f, if (chance >= 30) ice else mist, .43f*w)
    }

    fun footer(updated: String) {
        label("更新 $updated", w / 2, .919f*h, 10f, mist, .8f*w)
    }

    private fun line(x: Float, y: Float, u: Float, v: Float, c: Int, weight: Float) {
        p.color = c
        p.strokeWidth = weight*s
        canvas.drawLine(x, y, u, v, p)
    }

    private fun label(value: String, x: Float, y: Float, size: Float, c: Int, limit: Float, bold: Boolean = false) {
        p.color = c
        p.typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        p.textAlign = Paint.Align.CENTER
        p.textSize = size*s
        if (p.measureText(value) > limit) p.textSize *= max(.72f, limit / p.measureText(value))
        val text = TextUtils.ellipsize(value, p, limit, TextUtils.TruncateAt.END).toString()
        canvas.drawText(text, x, y - (p.ascent() + p.descent()) / 2, p)
    }
}
