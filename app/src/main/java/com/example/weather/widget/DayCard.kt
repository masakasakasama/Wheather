package com.example.weather.widget

import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import java.time.LocalDate
import kotlin.math.*

internal fun dayCard(place: String, date: LocalDate, halves: List<HalfDay>, updated: String,
                     width: Float, height: Float): Bitmap {
    val w = width.coerceAtLeast(1f)
    val h = height.coerceAtLeast(1f)
    val density = min(3f, 460f / max(w, h))
    val bitmap = Bitmap.createBitmap(ceil(w * density).toInt(), ceil(h * density).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(density, density)
    val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val ivory = Color.rgb(246, 250, 255)
    val mist = Color.rgb(184, 209, 230)
    val ice = Color.rgb(133, 215, 255)
    val s = min(w / 154f, h / 154f)
    val cx = w / 2
    p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xff294361.toInt(), 0xff122840.toInt(),
        0xff081829.toInt()), null, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(0f, 0f, w, h, 22*s, 22*s, p)
    p.shader = null
    p.strokeCap = Paint.Cap.ROUND
    fun line(x: Float, y: Float, u: Float, v: Float, c: Int, weight: Float = 1.6f) {
        p.color = c
        p.strokeWidth = weight*s
        canvas.drawLine(x, y, u, v, p)
    }
    fun label(value: String, x: Float, y: Float, size: Float, c: Int, limit: Float, bold: Boolean = false) {
        p.color = c
        p.typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        p.textAlign = Paint.Align.CENTER
        p.textSize = size*s
        if (p.measureText(value) > limit) p.textSize *= max(.72f, limit / p.measureText(value))
        val text = TextUtils.ellipsize(value, p, limit, TextUtils.TruncateAt.END).toString()
        canvas.drawText(text, x, y - (p.ascent() + p.descent()) / 2, p)
    }
    label(place, .34f*w, .097f*h, 14f, ivory, .54f*w, true)
    label("${date.monthValue}/${date.dayOfMonth}", .8f*w, .097f*h, 12f, mist, .29f*w)
    line(.09f*w, .184f*h, .91f*w, .184f*h, 0x35ffffff, .8f)
    line(cx, .275f*h, cx, .825f*h, 0x35ffffff, .8f)
    halves.forEachIndexed { i, part ->
        val x = w * if (i == 0) .26f else .74f
        val kind = part.condition
        val accent = skyStyle(kind).accent
        p.shader = RadialGradient(x, .46f*h, 40*s, (accent and 0xffffff) or 0x31000000,
            accent and 0xffffff, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, .46f*h, 40*s, p)
        p.shader = null
        label(part.title, x, .266f*h, 12f, accent, .4f*w, true)
        if (kind == "予報なし") label("–", x, .46f*h, 18f, mist, .4f*w)
        label(part.range, x, .674f*h, 19f, ivory, .43f*w, true)
        val chance = part.rain.removeSuffix("%").toIntOrNull() ?: 0
        label("降水 ${part.rain}", x, .806f*h, 11.5f, if (chance >= 30) ice else mist, .43f*w)
    }
    label("更新 $updated", cx, .919f*h, 10f, mist, .8f*w)
    return bitmap
}
