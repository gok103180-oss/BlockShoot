package com.blockshoot.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Triangle list with position and colour, stored in a vertex buffer. */
class Mesh(data: FloatArray) {
    private val count = data.size / 6
    // For the 8-float world layout this is (size / 8), see drawWorld.
    private val id: Int

    init {
        val buffer = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buffer.put(data).position(0)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        id = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, buffer, GLES20.GL_STATIC_DRAW)
    }

    fun draw(aPos: Int, aColor: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glVertexAttribPointer(aColor, 3, GLES20.GL_FLOAT, false, 24, 12)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
    }

    /** Layout for the textured world: position, tint, texture coordinate. */
    fun drawWorld() {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 32, 0)
        GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 32, 12)
        GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 32, 24)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count / 4 * 3)
    }

}

/** Indexed textured triangles: position, texture coordinate, baked shade. */
class TexMesh(private val id: Int, private val indices: Int, private val count: Int) {
    fun draw() {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 24, 12)
        GLES20.glVertexAttribPointer(2, 1, GLES20.GL_FLOAT, false, 24, 20)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, indices)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    companion object {
        fun buffer(): Int {
            val ids = IntArray(1)
            GLES20.glGenBuffers(1, ids, 0)
            return ids[0]
        }

        fun vertexBuffer(vertices: FloatArray): Int {
            val data = ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            data.put(vertices).position(0)
            val id = buffer()
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vertices.size * 4, data, GLES20.GL_STATIC_DRAW)
            return id
        }

        /** Uploads 16-bit indices; several frames of one model share them. */
        fun indexBuffer(data: ByteBuffer): Int {
            val id = buffer()
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, id)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, data.remaining(), data, GLES20.GL_STATIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
            return id
        }
    }
}

class MeshBuilder {
    private var data = FloatArray(4096)
    private var size = 0

    private fun vertex(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float) {
        if (size + 6 > data.size) data = data.copyOf(data.size * 2)
        data[size++] = x; data[size++] = y; data[size++] = z
        data[size++] = r; data[size++] = g; data[size++] = b
    }

    /** Parallelogram from corner o along edges u and v. */
    fun quad(o: FloatArray, u: FloatArray, v: FloatArray, color: Int, shade: Float) {
        val r = (color shr 16 and 255) / 255f * shade
        val g = (color shr 8 and 255) / 255f * shade
        val b = (color and 255) / 255f * shade
        fun at(a: Float, c: Float) = vertex(o[0] + u[0] * a + v[0] * c, o[1] + u[1] * a + v[1] * c, o[2] + u[2] * a + v[2] * c, r, g, b)
        at(0f, 0f); at(1f, 0f); at(1f, 1f)
        at(0f, 0f); at(1f, 1f); at(0f, 1f)
    }

    fun build() = Mesh(data.copyOf(size))
}
