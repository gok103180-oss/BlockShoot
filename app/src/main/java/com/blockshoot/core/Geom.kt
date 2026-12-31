package com.blockshoot.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = Vec3(x * k, y * k, z * k)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    val length get() = sqrt(dot(this))
    fun normalized(): Vec3 { val l = length; return if (l < 1e-5f) Vec3() else times(1f / l) }
    fun flatDistance(o: Vec3): Float { val dx = x - o.x; val dz = z - o.z; return sqrt(dx * dx + dz * dz) }
}

/** Direction for a yaw/pitch pair in radians. Yaw 0 looks along +Z. */
fun direction(yaw: Float, pitch: Float) = Vec3(sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch))

class Box(val x0: Float, val y0: Float, val z0: Float, val x1: Float, val y1: Float, val z1: Float, val color: Int) {
    fun overlaps(ax0: Float, ay0: Float, az0: Float, ax1: Float, ay1: Float, az1: Float) =
        ax1 > x0 && ax0 < x1 && ay1 > y0 && ay0 < y1 && az1 > z0 && az0 < z1

    /** Distance along the ray to the box, or -1 when it misses. */
    fun ray(o: Vec3, d: Vec3): Float = rayBox(o, d, x0, y0, z0, x1, y1, z1)
}

fun rayBox(o: Vec3, d: Vec3, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float): Float {
    var near = 0f
    var far = Float.MAX_VALUE
    fun axis(origin: Float, dir: Float, lo: Float, hi: Float): Boolean {
        if (abs(dir) < 1e-6f) return origin >= lo && origin <= hi
        var a = (lo - origin) / dir
        var b = (hi - origin) / dir
        if (a > b) { val t = a; a = b; b = t }
        if (a > near) near = a
        if (b < far) far = b
        return near <= far
    }
    return if (axis(o.x, d.x, x0, x1) && axis(o.y, d.y, y0, y1) && axis(o.z, d.z, z0, z1)) near else -1f
}
