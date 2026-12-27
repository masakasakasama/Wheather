package com.example.weather.ui.sky

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14.EGL_ALPHA_SIZE
import android.opengl.EGL14.EGL_BLUE_SIZE
import android.opengl.EGL14.EGL_CONTEXT_CLIENT_VERSION
import android.opengl.EGL14.EGL_DEFAULT_DISPLAY
import android.opengl.EGL14.EGL_GREEN_SIZE
import android.opengl.EGL14.EGL_HEIGHT
import android.opengl.EGL14.EGL_NONE
import android.opengl.EGL14.EGL_NO_CONTEXT
import android.opengl.EGL14.EGL_NO_DISPLAY
import android.opengl.EGL14.EGL_NO_SURFACE
import android.opengl.EGL14.EGL_OPENGL_ES2_BIT
import android.opengl.EGL14.EGL_RED_SIZE
import android.opengl.EGL14.EGL_RENDERABLE_TYPE
import android.opengl.EGL14.EGL_SURFACE_TYPE
import android.opengl.EGL14.EGL_WIDTH
import android.opengl.EGL14.EGL_WINDOW_BIT
import android.opengl.EGL14.eglChooseConfig
import android.opengl.EGL14.eglCreateContext
import android.opengl.EGL14.eglCreateWindowSurface
import android.opengl.EGL14.eglDestroyContext
import android.opengl.EGL14.eglDestroySurface
import android.opengl.EGL14.eglGetDisplay
import android.opengl.EGL14.eglInitialize
import android.opengl.EGL14.eglMakeCurrent
import android.opengl.EGL14.eglQuerySurface
import android.opengl.EGL14.eglReleaseThread
import android.opengl.EGL14.eglSwapBuffers
import android.opengl.EGL14.eglTerminate
import android.opengl.EGLConfig
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import com.example.weather.data.model.WeatherScene
import com.example.weather.ui.place.Landmark
import kotlin.math.roundToInt

internal fun bufferSize(width: Int, height: Int): Pair<Int, Int> {
    val scale = minOf(1f, 540f / minOf(width, height))
    return (width * scale).roundToInt() to (height * scale).roundToInt()
}

internal class WeatherTexture(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    @Volatile var landmark = Landmark.NONE
    @Volatile var scene = WeatherScene.UNKNOWN
    private val thread = HandlerThread("Weather EGL").apply { start() }
    private val worker = Handler(thread.looper)
    private var active: FrameLoop? = null

    init {
        surfaceTextureListener = this
        isOpaque = false
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        restart(surface, width, height)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        restart(surface, width, height)
    }

    private fun restart(surface: SurfaceTexture, width: Int, height: Int) {
        stop()
        alpha = 1f
        if (width <= 0 || height <= 0) return
        active = FrameLoop(surface, width, height).also { worker.post(it) }
    }

    private fun stop() {
        active?.let { loop ->
            loop.stopped = true
            worker.removeCallbacks(loop)
            worker.post { loop.window.close() }
        }
        active = null
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stop()
        // Keep the queue alive until the last swap and EGL teardown have finished.
        worker.post { surface.release() }
        return false
    }

    fun dispose() {
        stop()
        surfaceTextureListener = null
        thread.quitSafely()
    }

    private inner class FrameLoop(
        val texture: SurfaceTexture,
        val width: Int,
        val height: Int,
    ) : Runnable {
        @Volatile var stopped = false
        val window = EglWindow()
        private var renderer: WeatherRenderer? = null
        private val start = SystemClock.elapsedRealtime()

        override fun run() {
            if (stopped) return
            val next = SystemClock.uptimeMillis() + 34
            try {
                val gl = renderer ?: run {
                    val (w, h) = bufferSize(width, height)
                    texture.setDefaultBufferSize(w, h)
                    window.open(texture)
                    val shader = context.assets.open("weather.frag").bufferedReader().use { it.readText() }
                    WeatherRenderer(shader, window.size(EGL_WIDTH), window.size(EGL_HEIGHT)).also { renderer = it }
                }
                gl.setLandmark(landmark, context.resources)
                gl.draw(scene, (SystemClock.elapsedRealtime() - start) / 1000f)
                window.swap()
                if (!stopped) worker.postAtTime(this, next)
            } catch (e: Exception) {
                Log.w("WeatherTexture", "Using static weather background", e)
                window.close()
                post { if (active === this) alpha = 0f }
            }
        }
    }
}

private class EglWindow {
    private var display = EGL_NO_DISPLAY
    private var context = EGL_NO_CONTEXT
    private var surface = EGL_NO_SURFACE

    fun open(texture: SurfaceTexture) {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
        check(eglInitialize(display, null, 0, null, 0))
        val attributes = intArrayOf(
            EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0)
        val config = checkNotNull(configs[0])
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE), 0)
        check(context != EGL_NO_CONTEXT)
        surface = eglCreateWindowSurface(display, config, texture, intArrayOf(EGL_NONE), 0)
        check(surface != EGL_NO_SURFACE)
        check(eglMakeCurrent(display, surface, surface, context))
    }

    fun size(axis: Int): Int {
        val value = IntArray(1)
        check(eglQuerySurface(display, surface, axis, value, 0) && value[0] > 0)
        return value[0]
    }

    fun swap() = check(eglSwapBuffers(display, surface))

    fun close() {
        if (display == EGL_NO_DISPLAY) return
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface)
        // The context is private, so destroying it releases all programs and shaders.
        if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context)
        eglTerminate(display)
        eglReleaseThread()
        display = EGL_NO_DISPLAY
    }
}
