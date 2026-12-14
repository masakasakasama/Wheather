package com.example.weather.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.weather.R
import kotlinx.coroutines.delay
import kotlin.math.*

// One clock per forecast screen. Only the canvas draw pass observes this state.
internal val SkyClock = compositionLocalOf<State<Float>> { mutableStateOf(0f) }

@Composable
internal fun rememberSkyClock(): State<Float> {
    val owner = LocalLifecycleOwner.current
    return produceState(0f, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (ValueAnimator.areAnimatorsEnabled()) {
                while (true) {
                    value = (android.os.SystemClock.uptimeMillis() % 12000L) / 1000f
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
    val phase = remember { kotlin.random.Random.nextFloat() * 3f }
    val moon = androidx.compose.ui.platform.LocalContext.current.let { context ->
        remember(context) { ForecastArt.get(context, 7).asImageBitmap() }
    }
    Canvas(modifier) {
        val t = time.value + phase
        val angle = t * (PI.toFloat() / 3f)
        val unit = size.minDimension / 100f
        val clear = scene == WeatherScene.CLEAR
        val storm = scene == WeatherScene.STORM
        val snow = scene == WeatherScene.SNOW || scene == WeatherScene.SNOW_SHOWER
        val wet = snow || scene.hasRain
        scale(unit, pivot = Offset.Zero) {
            if (clear || scene == WeatherScene.PARTLY || scene == WeatherScene.SHOWER || scene == WeatherScene.SNOW_SHOWER) {
                val c = if (clear) Offset(50f,50f) else Offset(67f,31f)
                val radius = if (clear) 27f else 20f
                val halo = if (night) Color(0x668BCFFF) else Color(0xDDFF9A24)
                drawCircle(Brush.radialGradient(listOf(halo, Color.Transparent), c, radius*1.78f), radius*1.78f, c)
                if (night) {
                    val r = (radius*1.5f).toInt()
                    drawImage(moon, dstOffset = IntOffset(c.x.toInt()-r,c.y.toInt()-r),
                        dstSize = IntSize(r*2,r*2))
                    drawCircle(Color.White, 2f+sin(angle), c+Offset(-radius, -radius*.56f))
                } else {
                    rotate(t * 5f, c) {
                        repeat(12) { i ->
                            rotate(30f*i, c) {
                                val len = (1.48f+.095f*cos(angle*2+i))*radius
                                drawLine(Color(0xC5FFD56F), c-Offset(0f,radius*1.14f),
                                    c-Offset(0f,len), 3.4f, StrokeCap.Round)
                            }
                        }
                    }
                    drawCircle(Brush.radialGradient(listOf(Color.White,Color(0xFFFFF4BE),Color(0xFFFFCC41),
                        Color(0xFFFF7B12)),c-Offset(radius*.23f,radius*.29f),radius*1.33f),radius,c)
                }
            }
            if (clear) return@scale
            val frame = ((t%3f)*8f).toInt().coerceIn(0,23)
            val left = (2f + 2f*sin(angle)).roundToInt()
            val top = when {
                wet || scene == WeatherScene.FOG -> 0
                scene == WeatherScene.PARTLY -> 23
                else -> 15
            }
            val shade = when {
                storm -> Color(0xFF8C97BB)
                scene.hasRain -> Color(0xFFB2C9E6)
                night -> Color(0xFFBCD2F0)
                else -> Color.White
            }
            drawImage(volume, srcOffset = IntOffset(frame%6*144, frame/6*100), srcSize = IntSize(144,100),
                dstOffset = IntOffset(left,top), dstSize = IntSize(96,67),
                colorFilter = ColorFilter.tint(shade, BlendMode.Modulate))
            if (scene == WeatherScene.FOG) {
                repeat(3) { i ->
                    val x = 18f+sin(angle+i*2)*8f
                    drawLine(Color(0xE1D8EDFF),Offset(x,63f+i*10),Offset(x+64,63f+i*10),5f,StrokeCap.Round)
                }
            }
            if (storm) {
                val light = max(0f,cos(2*angle)).pow(12f)
                val c = Offset(52f,65f)
                drawCircle(Brush.radialGradient(listOf(Color(0xFF9580FF),Color.Transparent),c,36f),36f,c,alpha=.45f+light*.55f)
                drawPath(Path().apply {
                    moveTo(52f,43f);lineTo(36f,73f);lineTo(49f,71f);lineTo(41f,96f)
                    lineTo(69f,60f);lineTo(55f,62f);lineTo(65f,43f);close()
                },Color(0xFFFFE491),alpha=.8f+.2f*light)
            } else if (wet) {
                val drizzle = scene == WeatherScene.DRIZZLE
                repeat(if (drizzle) 4 else 6) { i ->
                    val f = (t*(if(snow) .5f else if(drizzle) 1f else 1.5f)+i*.39f)%1f
                    val x = 22f+i*(if(drizzle) 18f else 12f)
                    val y = 59f+32f*f
                    val alpha = min(1f,min(f,1-f)*6f)
                    if (snow) {
                        val c = Offset(x+sin(angle*2+i)*5f,y)
                        drawCircle(Color(0xFFB7E8FF),6f,c,alpha=.35f*alpha)
                        drawCircle(Color.White,3.5f,c,alpha=alpha)
                    } else {
                        val end = Offset(x-8*f,y)
                        drawLine(Color(0xFF61C6FF),end+Offset(2f,if(drizzle) -3f else -12f),end,5f,StrokeCap.Round,alpha=alpha)
                        drawCircle(Color(0xFFE3FAFF),1.8f,end,alpha=alpha)
                    }
                }
            }
        }
    }
}
