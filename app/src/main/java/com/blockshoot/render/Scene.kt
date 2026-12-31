package com.blockshoot.render

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import com.blockshoot.core.GameMap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil

/** Shader, cube primitive and map mesh shared by the menu and the match. */
class Scene(private val assets: AssetManager) {
    private val program: Int
    private val aPos: Int
    private val aColor: Int
    private val uMvp: Int
    private val uTint: Int
    private val uFog: Int
    private val uFogRange: Int
    private val cube: Mesh

    private val viewProjection = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    val projection = FloatArray(16)
    val view = FloatArray(16)

    init {
        val vertex = compile(GLES20.GL_VERTEX_SHADER, """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            attribute vec3 aColor;
            varying vec3 vColor;
            varying float vDistance;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
                vColor = aColor;
                vDistance = gl_Position.w;
            }""")
        val fragment = compile(GLES20.GL_FRAGMENT_SHADER, """
            precision mediump float;
            uniform vec4 uTint;
            uniform vec3 uFog;
            uniform vec2 uFogRange;
            varying vec3 vColor;
            varying float vDistance;
            void main() {
                float fog = clamp((vDistance - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
                gl_FragColor = vec4(mix(vColor * uTint.rgb, uFog, fog), uTint.a);
            }""")
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glBindAttribLocation(program, 0, "aPos")
        GLES20.glBindAttribLocation(program, 1, "aColor")
        GLES20.glLinkProgram(program)
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        aColor = GLES20.glGetAttribLocation(program, "aColor")
        uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        uTint = GLES20.glGetUniformLocation(program, "uTint")
        uFog = GLES20.glGetUniformLocation(program, "uFog")
        uFogRange = GLES20.glGetUniformLocation(program, "uFogRange")

        val b = MeshBuilder()
        box(b, -0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0xFFFFFF, 0f)
        cube = b.build()
    }

    private val skinProgram = link("""
        uniform mat4 uMvp;
        attribute vec3 aPos;
        attribute vec2 aUv;
        attribute float aShade;
        varying vec2 vUv;
        varying float vShade;
        varying float vDistance;
        void main() {
            gl_Position = uMvp * vec4(aPos, 1.0);
            vUv = aUv;
            vShade = aShade;
            vDistance = gl_Position.w;
        }""", """
        precision mediump float;
        uniform sampler2D uTexture;
        uniform vec3 uFog;
        uniform vec2 uFogRange;
        varying vec2 vUv;
        varying float vShade;
        varying float vDistance;
        void main() {
            float fog = clamp((vDistance - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
            gl_FragColor = vec4(mix(texture2D(uTexture, vUv).rgb * vShade, uFog, fog), 1.0);
        }""")
    private val fogColor = FloatArray(3)
    private val fogRange = FloatArray(2)

    private fun link(vertex: String, fragment: String): Int {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vertex))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
        GLES20.glBindAttribLocation(p, 0, "aPos")
        GLES20.glBindAttribLocation(p, 1, "aUv")
        GLES20.glBindAttribLocation(p, 2, "aShade")
        GLES20.glLinkProgram(p)
        return p
    }

    private fun floats(path: String): FloatArray {
        val bytes = assets.open(path).use { it.readBytes() }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(buffer.remaining()).also { buffer.get(it) }
    }

    /** Vertex-coloured model; the second value is how far it reaches along +Z. */
    fun loadModel(path: String): Pair<Mesh, Float> {
        val data = floats(path)
        var front = 0f
        for (i in 2 until data.size step 6) front = maxOf(front, data[i])
        return Mesh(data) to front
    }

    fun loadSkinned(path: String) = Mesh(floats(path))

    fun loadTexture(path: String): Int {
        val bitmap = assets.open(path).use { BitmapFactory.decodeStream(it) }
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bitmap.recycle()
        return ids[0]
    }

    fun model(matrix: FloatArray, mesh: Mesh) {
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, matrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES20.glUniform4f(uTint, 1f, 1f, 1f, 1f)
        mesh.draw(aPos, aColor)
    }

    fun skinned(matrix: FloatArray, mesh: Mesh, texture: Int) {
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, matrix, 0)
        GLES20.glUseProgram(skinProgram)
        GLES20.glEnableVertexAttribArray(2)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(skinProgram, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(skinProgram, "uFog"), 1, fogColor, 0)
        GLES20.glUniform2fv(GLES20.glGetUniformLocation(skinProgram, "uFogRange"), 1, fogRange, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        mesh.drawSkinned()
        GLES20.glDisableVertexAttribArray(2)
        GLES20.glUseProgram(program)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { GLES20.glGetShaderInfoLog(shader) }
        return shader
    }

    /** Adds a box; with tile > 0 faces are split into blocks with slightly different shades. */
    private fun box(b: MeshBuilder, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, color: Int, tile: Float) {
        fun face(o: FloatArray, u: FloatArray, v: FloatArray, shade: Float) {
            val nu = if (tile > 0) ceil((kotlin.math.abs(u[0] + u[1] + u[2])) / tile).toInt().coerceAtLeast(1) else 1
            val nv = if (tile > 0) ceil((kotlin.math.abs(v[0] + v[1] + v[2])) / tile).toInt().coerceAtLeast(1) else 1
            for (i in 0 until nu) for (j in 0 until nv) {
                val origin = FloatArray(3) { o[it] + u[it] * i / nu + v[it] * j / nv }
                val du = FloatArray(3) { u[it] / nu }
                val dv = FloatArray(3) { v[it] / nv }
                val noise = if (tile > 0) 1f - ((i * 7 + j * 13 + (i * j) % 5) % 6) * 0.018f else 1f
                b.quad(origin, du, dv, color, shade * noise)
            }
        }
        val w = x1 - x0
        val h = y1 - y0
        val d = z1 - z0
        face(floatArrayOf(x0, y1, z0), floatArrayOf(w, 0f, 0f), floatArrayOf(0f, 0f, d), 1f)
        face(floatArrayOf(x0, y0, z0), floatArrayOf(w, 0f, 0f), floatArrayOf(0f, 0f, d), 0.5f)
        face(floatArrayOf(x0, y0, z0), floatArrayOf(w, 0f, 0f), floatArrayOf(0f, h, 0f), 0.82f)
        face(floatArrayOf(x0, y0, z1), floatArrayOf(w, 0f, 0f), floatArrayOf(0f, h, 0f), 0.72f)
        face(floatArrayOf(x0, y0, z0), floatArrayOf(0f, 0f, d), floatArrayOf(0f, h, 0f), 0.64f)
        face(floatArrayOf(x1, y0, z0), floatArrayOf(0f, 0f, d), floatArrayOf(0f, h, 0f), 0.9f)
    }

    fun mapMesh(map: GameMap): Mesh {
        val b = MeshBuilder()
        val hx = map.halfX
        val hz = map.halfZ
        var x = -hx
        while (x < hx) {
            var z = -hz
            while (z < hz) {
                val shade = if (((x + hx).toInt() / 2 + (z + hz).toInt() / 2) % 2 == 0) 1f else 0.93f
                b.quad(floatArrayOf(x, 0f, z), floatArrayOf(2f, 0f, 0f), floatArrayOf(0f, 0f, 2f), map.floor, shade)
                z += 2f
            }
            x += 2f
        }
        for (s in map.sites) {
            val r = s.radius * 0.7f
            for (side in floatArrayOf(-r, r - 0.3f)) {
                b.quad(floatArrayOf(s.x - r, 0.02f, s.z + side), floatArrayOf(r * 2, 0f, 0f), floatArrayOf(0f, 0f, 0.3f), 0xC8572F, 1f)
                b.quad(floatArrayOf(s.x + side, 0.02f, s.z - r), floatArrayOf(0.3f, 0f, 0f), floatArrayOf(0f, 0f, r * 2), 0xC8572F, 1f)
            }
        }
        for (o in map.boxes) box(b, o.x0, o.y0, o.z0, o.x1, o.y1, o.z1, o.color, 1f)
        return b.build()
    }

    fun begin(sky: Int, fogStart: Float, fogEnd: Float) {
        val r = (sky shr 16 and 255) / 255f
        val g = (sky shr 8 and 255) / 255f
        val bl = (sky and 255) / 255f
        GLES20.glClearColor(r, g, bl, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(program)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glEnableVertexAttribArray(aColor)
        fogColor[0] = r; fogColor[1] = g; fogColor[2] = bl
        fogRange[0] = fogStart; fogRange[1] = fogEnd
        GLES20.glUniform3f(uFog, r, g, bl)
        GLES20.glUniform2f(uFogRange, fogStart, fogEnd)
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0)
    }

    fun world(mesh: Mesh) {
        GLES20.glUniformMatrix4fv(uMvp, 1, false, viewProjection, 0)
        GLES20.glUniform4f(uTint, 1f, 1f, 1f, 1f)
        mesh.draw(aPos, aColor)
    }

    /** Draws a box of size w,h,d centred at x,y,z inside the parent transform. */
    fun part(parent: FloatArray?, x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, color: Int,
             alpha: Float = 1f, pitch: Float = 0f) {
        if (parent == null) Matrix.setIdentityM(model, 0) else System.arraycopy(parent, 0, model, 0, 16)
        Matrix.translateM(model, 0, x, y, z)
        if (pitch != 0f) Matrix.rotateM(model, 0, pitch, 1f, 0f, 0f)
        Matrix.scaleM(model, 0, w, h, d)
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, model, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES20.glUniform4f(uTint, (color shr 16 and 255) / 255f, (color shr 8 and 255) / 255f, (color and 255) / 255f, alpha)
        cube.draw(aPos, aColor)
    }

    /** Switches to camera space for the first-person weapon. */
    fun beginViewModel() {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        System.arraycopy(projection, 0, viewProjection, 0, 16)
        fogRange[0] = 1000f; fogRange[1] = 2000f
        GLES20.glUniform2f(uFogRange, 1000f, 2000f)
    }
}
