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

private class Material(val texture: String, val r: Float, val g: Float, val b: Float, val metres: Float, val fit: Boolean = false)

/** Map colour to surface. */
private val MATERIALS = mapOf(
    0xC9A467 to Material("stonewall", 1.3f, 1.13f, 0.86f, 3f),
    0xB98F55 to Material("plaster", 1.08f, 0.87f, 0.6f, 3f),
    0x9C7442 to Material("planks", 1.6f, 1.3f, 1f, 2f),
    0x8A5A2B to Material("crate", 1f, 1f, 1f, 1f, true),
    0xD8B878 to Material("cobble", 1.2f, 1.04f, 0.8f, 3f),
    0x6D7786 to Material("blocks", 0.86f, 0.92f, 1.02f, 3f),
    0xB5473C to Material("container", 1.1f, 0.45f, 0.38f, 2.5f),
    0x3C6FB5 to Material("container", 0.4f, 0.62f, 1.1f, 2.5f),
    0x4F8F5A to Material("container", 0.45f, 0.85f, 0.5f, 2.5f),
    0xC9A23A to Material("container", 1.15f, 0.9f, 0.35f, 2.5f),
    0x8C949E to Material("concrete", 1.05f, 1.08f, 1.12f, 4f),
    0x59636B to Material("container", 0.66f, 0.72f, 0.78f, 3f),
    0x7E8A93 to Material("plate", 0.85f, 0.92f, 1f, 1.5f),
    0xD5DADF to Material("sheet", 1.15f, 1.18f, 1.22f, 3f),
    0xC8572F to Material("sheet", 1.15f, 0.52f, 0.3f, 3f),
    0x7A6240 to Material("crate", 0.95f, 0.95f, 0.9f, 1f, true),
    0x45494E to Material("concrete", 0.72f, 0.74f, 0.78f, 4f)
)

/** A mesh and the texture it wears. */
class Part(val texture: String, val mesh: TexMesh)

/** Poses of the soldier. frames[pose][variant]; grips holds where the gun hand is in each pose. */
class Body(val frames: List<List<TexMesh>>, val grips: List<FloatArray>)

class MapModel(val surfaces: List<Pair<Int, Mesh>>, val marks: Mesh)

/** Shaders, cube primitive and map meshes shared by the menu and the match. */
class Scene(private val assets: AssetManager) {
    private val textureCache = HashMap<String, Int>()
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
        uniform float uLight;
        uniform vec3 uFog;
        uniform vec2 uFogRange;
        varying vec2 vUv;
        varying float vShade;
        varying float vDistance;
        void main() {
            float fog = clamp((vDistance - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
            gl_FragColor = vec4(mix(texture2D(uTexture, vUv).rgb * (vShade * uLight), uFog, fog), 1.0);
        }""")
    private val worldProgram = link("""
        uniform mat4 uMvp;
        attribute vec3 aPos;
        attribute vec3 aTint;
        attribute vec2 aUv;
        varying vec2 vUv;
        varying vec3 vTint;
        varying float vDistance;
        void main() {
            gl_Position = uMvp * vec4(aPos, 1.0);
            vTint = aTint;
            vUv = aUv;
            vDistance = gl_Position.w;
        }""", """
        precision mediump float;
        uniform sampler2D uTexture;
        uniform vec3 uFog;
        uniform vec2 uFogRange;
        varying vec2 vUv;
        varying vec3 vTint;
        varying float vDistance;
        void main() {
            float fog = clamp((vDistance - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
            gl_FragColor = vec4(mix(texture2D(uTexture, vUv).rgb * vTint, uFog, fog), 1.0);
        }""", "aTint", "aUv")
    private val fogColor = FloatArray(3)
    private val fogRange = FloatArray(2)

    private fun link(vertex: String, fragment: String, second: String = "aUv", third: String = "aShade"): Int {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vertex))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
        GLES20.glBindAttribLocation(p, 0, "aPos")
        GLES20.glBindAttribLocation(p, 1, second)
        GLES20.glBindAttribLocation(p, 2, third)
        GLES20.glLinkProgram(p)
        return p
    }

    private fun read(path: String): ByteBuffer =
        ByteBuffer.wrap(assets.open(path).use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)

    private fun ByteBuffer.floatArray(n: Int) = FloatArray(n) { float }

    private fun ByteBuffer.indices(n: Int): ByteBuffer {
        val out = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder())
        repeat(n) { out.putShort(short) }
        out.position(0)
        return out
    }

    /** A model written by tools/import_models.py; bounds receives the lowest and highest Z. */
    fun loadParts(path: String, bounds: FloatArray? = null): List<Part> {
        val data = read(path)
        return List(data.int) {
            val name = ByteArray(data.get().toInt())
            data.get(name)
            val vertexCount = data.int
            val indexCount = data.int
            val vertices = data.floatArray(vertexCount * 6)
            if (bounds != null) for (i in 2 until vertices.size step 6) {
                bounds[0] = minOf(bounds[0], vertices[i])
                bounds[1] = maxOf(bounds[1], vertices[i])
            }
            val ids = TexMesh.indexBuffer(data.indices(indexCount))
            Part(String(name), TexMesh(TexMesh.vertexBuffer(vertices), ids, indexCount))
        }
    }

    fun loadBody(path: String): Body {
        val data = read(path)
        val vertexCount = data.int
        val frameCount = data.int
        val variantCount = data.int
        val uv = data.floatArray(vertexCount * 2)
        val variants = List(variantCount) {
            val n = data.int
            TexMesh.indexBuffer(data.indices(n)) to n
        }
        val grips = ArrayList<FloatArray>()
        val frames = List(frameCount) {
            grips.add(data.floatArray(3))
            val source = data.floatArray(vertexCount * 4)
            val out = FloatArray(vertexCount * 6)
            for (v in 0 until vertexCount) {
                out[v * 6] = source[v * 4]
                out[v * 6 + 1] = source[v * 4 + 1]
                out[v * 6 + 2] = source[v * 4 + 2]
                out[v * 6 + 3] = uv[v * 2]
                out[v * 6 + 4] = uv[v * 2 + 1]
                out[v * 6 + 5] = source[v * 4 + 3]
            }
            // The index lists differ between variants, the vertices do not.
            val vertices = TexMesh.vertexBuffer(out)
            variants.map { (ids, count) -> TexMesh(vertices, ids, count) }
        }
        return Body(frames, grips)
    }

    fun loadTexture(path: String, repeat: Boolean = false): Int {
        val bitmap = assets.open(path).use { BitmapFactory.decodeStream(it) }
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bitmap.recycle()
        return ids[0]
    }

    fun textured(matrix: FloatArray, mesh: TexMesh, texture: String, shade: Float = 1f) {
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, matrix, 0)
        GLES20.glUseProgram(skinProgram)
        GLES20.glEnableVertexAttribArray(2)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(skinProgram, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(skinProgram, "uFog"), 1, fogColor, 0)
        GLES20.glUniform2fv(GLES20.glGetUniformLocation(skinProgram, "uFogRange"), 1, fogRange, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(skinProgram, "uLight"), shade)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture("skins/$texture.jpg"))
        mesh.draw()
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

    fun mapModel(map: GameMap): MapModel {
        val surfaces = HashMap<String, ArrayList<Float>>()

        /** One face; corners go around, uv in texture repeats, shade per corner. */
        fun face(m: Material, p: Array<FloatArray>, uv: Array<FloatArray>, shade: FloatArray) {
            val out = surfaces.getOrPut(m.texture) { ArrayList() }
            for (i in intArrayOf(0, 1, 2, 0, 2, 3)) {
                out.add(p[i][0]); out.add(p[i][1]); out.add(p[i][2])
                out.add(m.r * shade[i]); out.add(m.g * shade[i]); out.add(m.b * shade[i])
                out.add(uv[i][0]); out.add(uv[i][1])
            }
        }

        fun uvs(m: Material, u0: Float, u1: Float, v0: Float, v1: Float) =
            if (m.fit) arrayOf(floatArrayOf(0f, 1f), floatArrayOf(1f, 1f), floatArrayOf(1f, 0f), floatArrayOf(0f, 0f))
            else arrayOf(floatArrayOf(u0 / m.metres, -v0 / m.metres), floatArrayOf(u1 / m.metres, -v0 / m.metres),
                floatArrayOf(u1 / m.metres, -v1 / m.metres), floatArrayOf(u0 / m.metres, -v1 / m.metres))

        fun flat(m: Material, x0: Float, z0: Float, x1: Float, z1: Float, y: Float, shade: Float) {
            face(m, arrayOf(floatArrayOf(x0, y, z0), floatArrayOf(x1, y, z0), floatArrayOf(x1, y, z1), floatArrayOf(x0, y, z1)),
                uvs(m, x0, x1, z0, z1), floatArrayOf(shade, shade, shade, shade))
        }

        /** Vertical face with a darker base, which fakes contact shadow. */
        fun wall(m: Material, ax: Float, az: Float, bx: Float, bz: Float, y0: Float, y1: Float, shade: Float) {
            val u0 = if (ax == bx) az else ax
            val u1 = if (ax == bx) bz else bx
            val base = shade * if (y0 < 0.01f) 0.68f else 0.85f
            face(m, arrayOf(floatArrayOf(ax, y0, az), floatArrayOf(bx, y0, bz), floatArrayOf(bx, y1, bz), floatArrayOf(ax, y1, az)),
                uvs(m, u0, u1, y0, y1), floatArrayOf(base, base, shade, shade))
        }

        val ground = MATERIALS.getValue(map.floor)
        var x = -map.halfX
        while (x < map.halfX) {
            var z = -map.halfZ
            while (z < map.halfZ) {
                flat(ground, x, z, minOf(x + 4f, map.halfX), minOf(z + 4f, map.halfZ), 0f, 1f)
                z += 4f
            }
            x += 4f
        }
        for (o in map.boxes) {
            val m = MATERIALS[o.color] ?: ground
            flat(m, o.x0, o.z0, o.x1, o.z1, o.y1, 1.05f)
            if (o.y0 > 0.01f) flat(m, o.x0, o.z0, o.x1, o.z1, o.y0, 0.5f)
            wall(m, o.x0, o.z0, o.x1, o.z0, o.y0, o.y1, 0.86f)
            wall(m, o.x0, o.z1, o.x1, o.z1, o.y0, o.y1, 0.72f)
            wall(m, o.x0, o.z0, o.x0, o.z1, o.y0, o.y1, 0.64f)
            wall(m, o.x1, o.z0, o.x1, o.z1, o.y0, o.y1, 0.95f)
        }

        val marks = MeshBuilder()
        for (s in map.sites) {
            val r = s.radius * 0.7f
            for (side in floatArrayOf(-r, r - 0.3f)) {
                marks.quad(floatArrayOf(s.x - r, 0.02f, s.z + side), floatArrayOf(r * 2, 0f, 0f), floatArrayOf(0f, 0f, 0.3f), 0xC8572F, 1f)
                marks.quad(floatArrayOf(s.x + side, 0.02f, s.z - r), floatArrayOf(0.3f, 0f, 0f), floatArrayOf(0f, 0f, r * 2), 0xC8572F, 1f)
            }
        }
        return MapModel(surfaces.map { (name, data) -> texture("tex/$name.jpg") to Mesh(data.toFloatArray()) }, marks.build())
    }

    fun draw(map: MapModel) {
        GLES20.glUseProgram(worldProgram)
        GLES20.glEnableVertexAttribArray(2)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(worldProgram, "uMvp"), 1, false, viewProjection, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(worldProgram, "uFog"), 1, fogColor, 0)
        GLES20.glUniform2fv(GLES20.glGetUniformLocation(worldProgram, "uFogRange"), 1, fogRange, 0)
        for ((texture, mesh) in map.surfaces) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
            mesh.drawWorld()
        }
        GLES20.glDisableVertexAttribArray(2)
        GLES20.glUseProgram(program)
        world(map.marks)
    }

    fun texture(path: String) = textureCache.getOrPut(path) { loadTexture(path, true) }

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
