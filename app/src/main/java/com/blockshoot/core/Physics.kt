package com.blockshoot.core

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Physics {
    const val RADIUS = 0.35f
    private const val STEP = 0.45f

    fun free(map: GameMap, x: Float, y: Float, z: Float, height: Float): Boolean {
        for (b in map.boxes) {
            if (b.overlaps(x - RADIUS, y + 0.01f, z - RADIUS, x + RADIUS, y + height, z + RADIUS)) return false
        }
        return true
    }

    fun move(map: GameMap, a: Actor, dt: Float) {
        val c = a.cmd
        if (c.crouch) a.crouching = true
        else if (a.crouching && free(map, a.pos.x, a.pos.y, a.pos.z, 1.8f)) a.crouching = false

        var speed = a.current.weapon.speed
        if (a.crouching) speed *= 0.5f
        if (a.aiming) speed *= 0.6f
        var f = c.forward
        var s = c.strafe
        val len = sqrt(f * f + s * s)
        if (len > 1f) { f /= len; s /= len }
        val dx = (sin(a.yaw) * f - cos(a.yaw) * s) * speed * dt
        val dz = (cos(a.yaw) * f + sin(a.yaw) * s) * speed * dt

        slide(map, a, dx, 0f)
        slide(map, a, 0f, dz)
        a.walk += sqrt(dx * dx + dz * dz) * 2.4f

        if (c.jump && a.onGround) { a.velY = 6.2f; a.onGround = false }
        a.velY -= 17f * dt
        val ny = a.pos.y + a.velY * dt
        if (ny <= 0f) {
            a.pos = Vec3(a.pos.x, 0f, a.pos.z)
            a.velY = 0f
            a.onGround = true
        } else if (free(map, a.pos.x, ny, a.pos.z, a.height)) {
            a.pos = Vec3(a.pos.x, ny, a.pos.z)
            a.onGround = false
        } else {
            if (a.velY < 0f) {
                // Land exactly on top of the box below.
                var top = 0f
                for (b in map.boxes) {
                    if (b.y1 <= a.pos.y + 0.05f && b.overlaps(a.pos.x - RADIUS, b.y0, a.pos.z - RADIUS,
                            a.pos.x + RADIUS, b.y1, a.pos.z + RADIUS) && b.y1 > top && b.y1 >= ny) top = b.y1
                }
                if (top > 0f) a.pos = Vec3(a.pos.x, top, a.pos.z)
                a.onGround = true
            }
            a.velY = 0f
        }
    }

    private fun slide(map: GameMap, a: Actor, dx: Float, dz: Float) {
        val x = a.pos.x + dx
        val z = a.pos.z + dz
        if (free(map, x, a.pos.y, z, a.height)) {
            a.pos = Vec3(x, a.pos.y, z)
        } else if (a.onGround && free(map, x, a.pos.y + STEP, z, a.height)) {
            a.pos = Vec3(x, a.pos.y + STEP, z)
        }
    }

    /** Distance to the first wall or floor along the ray. */
    fun raycast(map: GameMap, origin: Vec3, dir: Vec3, max: Float): Float {
        var best = max
        for (b in map.boxes) {
            val t = b.ray(origin, dir)
            if (t >= 0f && t < best) best = t
        }
        if (dir.y < -1e-4f) {
            val t = -origin.y / dir.y
            if (t in 0f..best) best = t
        }
        return best
    }
}
