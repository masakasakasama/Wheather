package com.example.weather.ui.sky

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.opengl.GLES20.GL_BLEND
import android.opengl.GLES20.GL_CLAMP_TO_EDGE
import android.opengl.GLES20.GL_COMPILE_STATUS
import android.opengl.GLES20.GL_FLOAT
import android.opengl.GLES20.GL_FRAGMENT_SHADER
import android.opengl.GLES20.GL_LINEAR
import android.opengl.GLES20.GL_LINK_STATUS
import android.opengl.GLES20.GL_NO_ERROR
import android.opengl.GLES20.GL_ONE
import android.opengl.GLES20.GL_ONE_MINUS_SRC_ALPHA
import android.opengl.GLES20.GL_RGBA
import android.opengl.GLES20.GL_SRC_ALPHA
import android.opengl.GLES20.GL_TEXTURE0
import android.opengl.GLES20.GL_TEXTURE_2D
import android.opengl.GLES20.GL_TEXTURE_MAG_FILTER
import android.opengl.GLES20.GL_TEXTURE_MIN_FILTER
import android.opengl.GLES20.GL_TEXTURE_WRAP_S
import android.opengl.GLES20.GL_TEXTURE_WRAP_T
import android.opengl.GLES20.GL_TRIANGLES
import android.opengl.GLES20.GL_UNSIGNED_BYTE
import android.opengl.GLES20.GL_VERTEX_SHADER
import android.opengl.GLES20.GL_ZERO
import android.opengl.GLES20.glActiveTexture
import android.opengl.GLES20.glAttachShader
import android.opengl.GLES20.glBindAttribLocation
import android.opengl.GLES20.glBindTexture
import android.opengl.GLES20.glBlendFuncSeparate
import android.opengl.GLES20.glCompileShader
import android.opengl.GLES20.glCreateProgram
import android.opengl.GLES20.glCreateShader
import android.opengl.GLES20.glDeleteShader
import android.opengl.GLES20.glDisable
import android.opengl.GLES20.glDisableVertexAttribArray
import android.opengl.GLES20.glDrawArrays
import android.opengl.GLES20.glEnable
import android.opengl.GLES20.glEnableVertexAttribArray
import android.opengl.GLES20.glGenTextures
import android.opengl.GLES20.glGetError
import android.opengl.GLES20.glGetProgramInfoLog
import android.opengl.GLES20.glGetProgramiv
import android.opengl.GLES20.glGetShaderInfoLog
import android.opengl.GLES20.glGetShaderiv
import android.opengl.GLES20.glGetUniformLocation
import android.opengl.GLES20.glLinkProgram
import android.opengl.GLES20.glShaderSource
import android.opengl.GLES20.glTexImage2D
import android.opengl.GLES20.glTexParameteri
import android.opengl.GLES20.glUniform1f
import android.opengl.GLES20.glUniform2f
import android.opengl.GLES20.glUseProgram
import android.opengl.GLES20.glVertexAttribPointer
import android.opengl.GLES20.glViewport
import android.opengl.GLUtils
import com.example.weather.R
import com.example.weather.data.model.WeatherScene
import com.example.weather.data.model.hasRain
import com.example.weather.ui.place.Landmark
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.random.Random

private const val SCREEN_VERTEX = """
attribute vec2 aPosition;
void main() {
    gl_Position = vec4(aPosition, 0., 1.);
}
"""

internal class WeatherRenderer(fragment: String, width: Int, height: Int) {
    private val sky = program(SCREEN_VERTEX, fragment)
    private val place = glGetUniformLocation(sky, "uPlace")
    private var currentPlace = Landmark.NONE
    private var uploadedAtlas = 0
    private val time = glGetUniformLocation(sky, "uTime")
    private val mode = glGetUniformLocation(sky, "uMode")
    private val triangle = floats(6).apply {
        put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f))
        position(0)
    }
    private val aspect = width.toFloat() / height
    private var rain: RainMesh? = null

    init {
        glViewport(0, 0, width, height)
        val id = IntArray(1)
        glGenTextures(1, id, 0)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, id[0])
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(4))
        glUseProgram(sky)
        glUniform2f(glGetUniformLocation(sky, "uResolution"), width.toFloat(), height.toFloat())
        glEnableVertexAttribArray(0)
    }

    // The EGL thread owns the atlas. The current-location path never decodes it.
    fun setLandmark(next: Landmark, resources: Resources) {
        if (next == currentPlace) return
        val atlas = when (next) {
            Landmark.NONE -> 0
            Landmark.SYDNEY, Landmark.MUNICH -> R.drawable.sydney_munich
            else -> R.drawable.landmark_pair
        }
        if (atlas != 0 && atlas != uploadedAtlas) {
            val image = BitmapFactory.decodeResource(resources, atlas) ?: return
            try {
                GLUtils.texImage2D(GL_TEXTURE_2D, 0, image, 0)
                uploadedAtlas = atlas
            } finally { image.recycle() }
        }
        glUseProgram(sky)
        glUniform1f(place, next.layer)
        currentPlace = next
    }

    fun draw(scene: WeatherScene, seconds: Float) {
        glUseProgram(sky)
        glUniform1f(time, seconds)
        glUniform1f(mode, scene.ordinal.toFloat())
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, triangle)
        glDrawArrays(GL_TRIANGLES, 0, 3)
        if (scene.hasRain) {
            val mesh = rain ?: RainMesh(aspect).also { rain = it }
            mesh.draw(scene, seconds)
        }
        check(glGetError() == GL_NO_ERROR)
    }
}

// Each seed describes a trajectory through the camera frustum. The local
// octahedron is sheared along the wind and projected with clip w = depth.
private const val DROP_VERTEX = """
attribute vec3 aPosition;
attribute vec3 aSeed;
uniform float uAspect;
uniform float uTime;
uniform float uWind;
varying mediump float vLight;
void main() {
    float z = aSeed.z;
    float span = 2.0*z + .28;
    float y = span * (.5 - fract(aSeed.y + uTime * 3.6 / span));
    vec3 p = vec3(aSeed.x*z*uAspect, y, z) + aPosition;
    p.x -= p.y*uWind;
    gl_Position = vec4(p.x/uAspect, p.y, 1.25*p.z - 2.25, p.z);
    vLight = (.35 + .65 * max(0., -aPosition.z/.004)) * (1.7/z);
}
"""

private const val DROP_FRAGMENT = """
precision mediump float;
varying mediump float vLight;
uniform float uOpacity;
void main() {
    gl_FragColor = vec4(.72, .87, 1., vLight*uOpacity);
}
"""

private class RainMesh(aspect: Float) {
    private val shader = program(DROP_VERTEX, DROP_FRAGMENT)
    private val time = glGetUniformLocation(shader, "uTime")
    private val wind = glGetUniformLocation(shader, "uWind")
    private val opacity = glGetUniformLocation(shader, "uOpacity")
    private val count = (180 * aspect).toInt().coerceIn(60, 300)
    private val vertices = floats(count * 24 * 6)

    init {
        glUseProgram(shader)
        glUniform1f(glGetUniformLocation(shader, "uAspect"), aspect)
        val random = Random(317)
        val ring = arrayOf(
            floatArrayOf(.004f, 0f, 0f), floatArrayOf(0f, 0f, -.004f),
            floatArrayOf(-.004f, 0f, 0f), floatArrayOf(0f, 0f, .004f),
        )
        // Back to front for translucent blending.
        repeat(count) { i ->
            val seed = floatArrayOf(random.nextFloat() * 3f - 1.5f, random.nextFloat(), 7f - 5.4f * i / count)
            for (j in ring.indices) {
                val next = (j + 1) % ring.size
                vertices.put(0f).put(.114f).put(0f).put(seed)
                vertices.put(ring[j]).put(seed).put(ring[next]).put(seed)
                vertices.put(0f).put(-.024f).put(0f).put(seed)
                vertices.put(ring[next]).put(seed).put(ring[j]).put(seed)
            }
        }
    }

    fun draw(scene: WeatherScene, seconds: Float) {
        glUseProgram(shader)
        glUniform1f(time, seconds)
        glUniform1f(wind, if (scene == WeatherScene.STORM) .31f else .112f)
        glUniform1f(opacity, if (scene == WeatherScene.DRIZZLE) .09f else .22f)
        glEnable(GL_BLEND)
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE)
        glEnableVertexAttribArray(1)
        vertices.position(0)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 24, vertices)
        vertices.position(3)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, 24, vertices)
        glDrawArrays(GL_TRIANGLES, 0, count * 24)
        glDisableVertexAttribArray(1)
        glDisable(GL_BLEND)
    }
}

private fun floats(size: Int): FloatBuffer =
    ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

private fun program(vertex: String, fragment: String): Int {
    val id = glCreateProgram()
    val status = IntArray(1)
    fun attach(type: Int, source: String) {
        val shader = glCreateShader(type)
        glShaderSource(shader, source)
        glCompileShader(shader)
        glGetShaderiv(shader, GL_COMPILE_STATUS, status, 0)
        check(status[0] != 0) { glGetShaderInfoLog(shader) }
        glAttachShader(id, shader)
        glDeleteShader(shader)
    }
    attach(GL_VERTEX_SHADER, vertex)
    attach(GL_FRAGMENT_SHADER, fragment)
    glBindAttribLocation(id, 0, "aPosition")
    glBindAttribLocation(id, 1, "aSeed")
    glLinkProgram(id)
    glGetProgramiv(id, GL_LINK_STATUS, status, 0)
    check(status[0] != 0) { glGetProgramInfoLog(id) }
    return id
}
