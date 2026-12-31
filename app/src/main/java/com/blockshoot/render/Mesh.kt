package com.blockshoot.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Triangle list with position and colour, stored in a vertex buffer. */
class Mesh(data: FloatArray) {
    private val count = data.size / 6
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

    /** Layout for skinned parts: position, texture coordinate, shade. */
    fun drawSkinned() {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 24, 12)
        GLES20.glVertexAttribPointer(2, 1, GLES20.GL_FLOAT, false, 24, 20)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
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
