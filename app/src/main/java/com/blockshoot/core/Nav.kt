package com.blockshoot.core

import java.util.PriorityQueue
import kotlin.math.abs

/** One-metre walking grid. Each cell keeps the lowest floor a standing actor fits on. */
class Nav(private val map: GameMap) {
    private val w = (map.halfX * 2).toInt()
    private val h = (map.halfZ * 2).toInt()
    private val floor = FloatArray(w * h) { i -> floorAt(i % w, i / w) }

    private fun cx(i: Int) = i % w - map.halfX + 0.5f
    private fun cz(i: Int) = i / w - map.halfZ + 0.5f

    private fun floorAt(gx: Int, gz: Int): Float {
        val x = gx - map.halfX + 0.5f
        val z = gz - map.halfZ + 0.5f
        val heights = ArrayList<Float>()
        heights.add(0f)
        for (b in map.boxes) if (x > b.x0 - 0.2f && x < b.x1 + 0.2f && z > b.z0 - 0.2f && z < b.z1 + 0.2f) heights.add(b.y1)
        heights.sort()
        for (y in heights) if (y <= 1.3f && Physics.free(map, x, y, z, 1.8f)) return y
        return -1f
    }

    private fun cell(p: Vec3): Int {
        val gx = (p.x + map.halfX).toInt().coerceIn(0, w - 1)
        val gz = (p.z + map.halfZ).toInt().coerceIn(0, h - 1)
        return gz * w + gx
    }

    private fun nearestOpen(start: Int): Int {
        if (floor[start] >= 0f) return start
        for (r in 1..6) for (dz in -r..r) for (dx in -r..r) {
            val x = start % w + dx
            val z = start / w + dz
            if (x in 0 until w && z in 0 until h && floor[z * w + x] >= 0f) return z * w + x
        }
        return start
    }

    fun path(from: Vec3, to: Vec3): List<Vec3> {
        val start = nearestOpen(cell(from))
        val goal = nearestOpen(cell(to))
        val cost = IntArray(w * h) { Int.MAX_VALUE }
        val parent = IntArray(w * h) { -1 }
        val open = PriorityQueue<LongArray> { a, b -> a[0].compareTo(b[0]) }
        cost[start] = 0
        open.add(longArrayOf(0, start.toLong()))
        while (open.isNotEmpty()) {
            val i = open.poll()!![1].toInt()
            if (i == goal) break
            val x = i % w
            val z = i / w
            for (dz in -1..1) for (dx in -1..1) {
                if (dx == 0 && dz == 0) continue
                val nx = x + dx
                val nz = z + dz
                if (nx !in 0 until w || nz !in 0 until h) continue
                val n = nz * w + nx
                if (floor[n] < 0f || floor[n] - floor[i] > 0.45f) continue
                // No corner cutting.
                if (dx != 0 && dz != 0 && (floor[z * w + nx] < 0f || floor[nz * w + x] < 0f)) continue
                val c = cost[i] + if (dx != 0 && dz != 0) 14 else 10
                if (c < cost[n]) {
                    cost[n] = c
                    parent[n] = i
                    val estimate = (abs(goal % w - nx) + abs(goal / w - nz)) * 9
                    open.add(longArrayOf((c + estimate).toLong(), n.toLong()))
                }
            }
        }
        val out = ArrayList<Vec3>()
        var i = goal
        while (i != start && parent[i] >= 0) {
            out.add(Vec3(cx(i), floor[i], cz(i)))
            i = parent[i]
        }
        out.reverse()
        return out
    }

    fun randomPoint(random: java.util.Random): Vec3 {
        while (true) {
            val i = random.nextInt(w * h)
            if (floor[i] >= 0f && floor[i] < 0.1f) return Vec3(cx(i), 0f, cz(i))
        }
    }
}
