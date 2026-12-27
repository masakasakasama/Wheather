package com.example.weather.ui.sky

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.weather.R
import com.example.weather.data.model.WeatherScene
import com.example.weather.data.model.hasRain
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// One clock per forecast screen. Only the canvas draw pass observes this state.
internal val SkyClock = compositionLocalOf<State<Float>> { mutableStateOf(0f) }

@Composable
internal fun rememberSkyClock(): State<Float> {
    val owner = LocalLifecycleOwner.current
    return produceState(0f, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (ValueAnimator.areAnimatorsEnabled()) {
                while (true) {
                    value = (SystemClock.uptimeMillis() % 12000L) / 1000f
                    delay(67L)
                }
            }
        }
    }
}

@Composable
internal fun AnimatedSkySymbol(scene: WeatherScene, night: Boolean, modifier: Modifier) {
    val volume = ImageBitmap.imageResource(R.drawable.cumulus_volume)
    val time = SkyClock.current
    val phase = remember { Random.nextFloat() * 3f }
    val moon = LocalContext.current.let { context ->
        remember(context) { ForecastArt.get(context, 7).asImageBitmap() }
    }
    Canvas(modifier) {
        val t = time.value + phase
        val angle = t * (PI.toFloat() / 3f)
        val unit = size.minDimension / 100f
        val clear = scene == WeatherScene.CLEAR
        scale(unit, pivot = Offset.Zero) {
            if (clear || scene == WeatherScene.PARTLY || scene == WeatherScene.SHOWER || scene == WeatherScene.SNOW_SHOWER) {
                val c = if (clear) Offset(50f,50f) else Offset(67f,31f)
                val radius = if (clear) 27f else 20f
                if (night) drawMoon(moon, c, radius, angle) else drawSun(c, radius, t, angle)
            }
            if (clear) return@scale
            drawCloud(volume, scene, night, t, angle)
            if (scene == WeatherScene.FOG) drawFog(angle)
            if (scene == WeatherScene.STORM) {
                drawLightning(angle)
            } else if (scene.isSnow) {
                drawSnow(t, angle)
            } else if (scene.hasRain) {
                drawRain(t, drizzle = scene == WeatherScene.DRIZZLE)
            }
        }
    }
}

private fun DrawScope.drawHalo(c: Offset, radius: Float, halo: Color) {
    drawCircle(Brush.radialGradient(listOf(halo, Color.Transparent), c, radius*1.78f), radius*1.78f, c)
}

private fun DrawScope.drawMoon(moon: ImageBitmap, c: Offset, radius: Float, angle: Float) {
    drawHalo(c, radius, Color(0x668BCFFF))
    val r = (radius*1.5f).toInt()
    drawImage(moon, dstOffset = IntOffset(c.x.toInt()-r,c.y.toInt()-r), dstSize = IntSize(r*2,r*2))
    drawCircle(Color.White, 2f+sin(angle), c+Offset(-radius, -radius*.56f))
}

private fun DrawScope.drawSun(c: Offset, radius: Float, t: Float, angle: Float) {
    drawHalo(c, radius, Color(0xDDFF9A24))
    rotate(t * 5f, c) {
        repeat(12) { i ->
            rotate(30f*i, c) {
                val len = (1.48f+.095f*cos(angle*2+i))*radius
                drawLine(Color(0xC5FFD56F), c-Offset(0f,radius*1.14f), c-Offset(0f,len), 3.4f, StrokeCap.Round)
            }
        }
    }
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White,Color(0xFFFFF4BE),Color(0xFFFFCC41),Color(0xFFFF7B12)),
            c-Offset(radius*.23f,radius*.29f),
            radius*1.33f,
        ),
        radius,
        c,
    )
}

private fun DrawScope.drawCloud(
    volume: ImageBitmap,
    scene: WeatherScene,
    night: Boolean,
    t: Float,
    angle: Float,
) {
    val frame = ((t%3f)*8f).toInt().coerceIn(0,23)
    val left = (2f + 2f*sin(angle)).roundToInt()
    val top = when {
        scene.isSnow || scene.hasRain || scene == WeatherScene.FOG -> 0
        scene == WeatherScene.PARTLY -> 23
        else -> 15
    }
    val shade = when {
        scene == WeatherScene.STORM -> Color(0xFF8C97BB)
        scene.hasRain -> Color(0xFFB2C9E6)
        night -> Color(0xFFBCD2F0)
        else -> Color.White
    }
    drawImage(volume, srcOffset = IntOffset(frame%6*144, frame/6*100), srcSize = IntSize(144,100),
        dstOffset = IntOffset(left,top), dstSize = IntSize(96,67),
        colorFilter = ColorFilter.tint(shade, BlendMode.Modulate))
}

private fun DrawScope.drawFog(angle: Float) {
    repeat(3) { i ->
        val x = 18f+sin(angle+i*2)*8f
        drawLine(Color(0xE1D8EDFF),Offset(x,63f+i*10),Offset(x+64,63f+i*10),5f,StrokeCap.Round)
    }
}

private fun DrawScope.drawLightning(angle: Float) {
    val light = max(0f,cos(2*angle)).pow(12f)
    val c = Offset(52f,65f)
    val glow = Brush.radialGradient(listOf(Color(0xFF9580FF),Color.Transparent),c,36f)
    drawCircle(glow,36f,c,alpha=.45f+light*.55f)
    drawPath(Path().apply {
        moveTo(52f,43f)
        lineTo(36f,73f)
        lineTo(49f,71f)
        lineTo(41f,96f)
        lineTo(69f,60f)
        lineTo(55f,62f)
        lineTo(65f,43f)
        close()
    },Color(0xFFFFE491),alpha=.8f+.2f*light)
}

/** A central six-armed crystal stays readable even when the animation is paused. */
private fun DrawScope.drawSnow(t: Float, angle: Float) {
    repeat(3) { i ->
        val large = i == 1
        val radius = if (large) 16f else 10.5f
        val center = Offset(22f + i * 28f + sin(angle + 2*i)*2.2f,
            (if (large) 78f else 68f) + 4f*sin(2*angle + i))
        drawCircle(Color(0x443C99DE),radius+2f,center)
        rotate(12f * sin(angle+i), center) {
            repeat(6) { arm ->
                rotate(60f*arm, center) {
                    drawLine(Color(0xFFE1F9FF),center,center-Offset(0f,radius),3.8f,StrokeCap.Round)
                    if (large) {
                        val joint = center-Offset(0f,radius*.54f)
                        for (side in listOf(-1,1)) {
                            drawLine(Color.White,joint,joint+Offset(side*4.5f,-3.5f),2.7f,StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
    repeat(4) { i ->
        val fall = (t*.5f+i*.29f)%1f
        drawCircle(Color.White,2.3f,Offset(13f+i*24+3f*sin(angle+i),55f+41f*fall),
            alpha=sin(fall*PI.toFloat()).coerceIn(0f,1f))
    }
}

private fun DrawScope.drawRain(t: Float, drizzle: Boolean) {
    repeat(if (drizzle) 4 else 6) { i ->
        val f = (t*(if(drizzle) 1f else 1.5f)+i*.39f)%1f
        val x = 22f+i*(if(drizzle) 18f else 12f)
        val y = 59f+32f*f
        val alpha = min(1f,min(f,1-f)*6f)
        val end = Offset(x-8*f,y)
        val start = end+Offset(2f,if(drizzle) -3f else -12f)
        drawLine(Color(0xFF61C6FF),start,end,5f,StrokeCap.Round,alpha=alpha)
        drawCircle(Color(0xFFE3FAFF),1.8f,end,alpha=alpha)
    }
}
