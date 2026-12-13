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
    val density = min(3f, 540f / max(w, h))
    val bitmap = Bitmap.createBitmap(ceil(w * density).toInt(), ceil(h * density).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(density, density)
    val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val ivory = Color.rgb(246, 250, 255)
    val mist = Color.rgb(184, 209, 230)
    val ice = Color.rgb(133, 215, 255)
    val gold = Color.rgb(255, 205, 128)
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
    label(place, .34f*w, .109f*h, 14f, ivory, .54f*w, true)
    label("${date.monthValue}/${date.dayOfMonth}", .8f*w, .109f*h, 12f, mist, .29f*w)
    line(.09f*w, .205f*h, .91f*w, .205f*h, 0x35ffffff, .8f)
    line(cx, .275f*h, cx, .825f*h, 0x35ffffff, .8f)
    halves.forEachIndexed { i, part ->
        val x = w * if (i == 0) .26f else .74f
        val kind = part.condition
        label(part.title, x, .295f*h, 12f, if (i == 0) gold else ice, .4f*w, true)
        canvas.save()
        canvas.translate(x, .46f*h)
        canvas.scale(s, s)
        p.strokeWidth = 1.8f
        if (kind == "晴れ" || kind == "薄曇り") {
            canvas.save()
            if (kind == "薄曇り") { canvas.translate(7f, -4f); canvas.scale(.7f, .7f) }
            p.color = gold
            canvas.drawCircle(0f, 0f, 8.5f, p)
            repeat(8) {
                canvas.drawLine(0f, -12f, 0f, -15f, p)
                canvas.rotate(45f)
            }
            canvas.restore()
        }
        if (kind == "予報なし") {
            label("–", 0f, 0f, 18f/s.coerceAtLeast(.01f), mist, 30f)
        } else if (kind != "晴れ") {
            val wet = kind in listOf("雨", "雪", "雷雨", "霧")
            canvas.translate(0f, if (wet) -4f else 2f)
            val cloud = Path().apply {
                moveTo(-9f, 8f)
                cubicTo(-19f, 8f, -19f, -6f, -9f, -6f)
                cubicTo(-5f, -16f, 9f, -14f, 10f, -4f)
                cubicTo(19f, -3f, 18f, 8f, 10f, 8f)
                close()
            }
            p.color = Color.rgb(59, 86, 114)
            canvas.drawPath(cloud, p)
            p.style = Paint.Style.STROKE
            p.color = ivory
            canvas.drawPath(cloud, p)
            p.style = Paint.Style.FILL
            if (wet) {
                p.color = ice
                when (kind) {
                    "雪" -> for (a in -1..1) canvas.drawCircle(a*7f, 14f, 1.8f, p)
                    "雷雨" -> { p.color = gold; canvas.drawPath(Path().apply {
                        moveTo(0f, 10f); lineTo(-4f, 16f); lineTo(0f, 16f)
                        lineTo(-2f, 21f); lineTo(5f, 13f); lineTo(1f, 13f); close()
                    }, p) }
                    "霧" -> canvas.drawLine(-11f, 13f, 11f, 13f, p)
                    else -> for (a in -1..1) canvas.drawLine(a*7f+1, 12f, a*7f-1, 17f, p)
                }
            }
        }
        canvas.restore()
        label(part.range, x, .65f*h, 19f, ivory, .43f*w, true)
        label("降水 ${part.rain}", x, .79f*h, 11.5f, ice, .43f*w)
    }
    label("更新 $updated", cx, .919f*h, 10f, mist, .8f*w)
    return bitmap
}
