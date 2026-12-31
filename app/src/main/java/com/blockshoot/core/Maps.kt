package com.blockshoot.core

class Site(val name: String, val x: Float, val z: Float, val radius: Float)

class GameMap(
    val name: String,
    val halfX: Float,
    val halfZ: Float,
    val floor: Int,
    val sky: Int,
    val boxes: List<Box>,
    val attackSpawn: Vec3,
    val defendSpawn: Vec3,
    val sites: List<Site>
)

private class Builder {
    val boxes = ArrayList<Box>()

    /** Box standing on height [y], centred on x/z. */
    fun block(x: Float, z: Float, w: Float, d: Float, h: Float, color: Int, y: Float = 0f) {
        boxes.add(Box(x - w / 2, y, z - d / 2, x + w / 2, y + h, z + d / 2, color))
    }

    fun border(hx: Float, hz: Float, h: Float, color: Int) {
        block(0f, -hz - 0.5f, hx * 2 + 2, 1f, h, color)
        block(0f, hz + 0.5f, hx * 2 + 2, 1f, h, color)
        block(-hx - 0.5f, 0f, 1f, hz * 2, h, color)
        block(hx + 0.5f, 0f, 1f, hz * 2, h, color)
    }

    /** Steps rising along +x (dir 1) or -x (dir -1). */
    fun stairs(x: Float, z: Float, width: Float, steps: Int, dir: Int, color: Int) {
        for (i in 0 until steps) block(x + dir * i * 0.7f, z, 0.7f, width, 0.4f * (i + 1), color)
    }
}

object Maps {
    val names = listOf("Sandstone", "BlockSize", "Hangar")

    fun create(name: String): GameMap = when (name) {
        "BlockSize" -> blockSize()
        "Hangar" -> hangar()
        else -> sandstone()
    }

    private fun sandstone(): GameMap {
        val b = Builder()
        val wall = 0xC9A467
        val house = 0xB98F55
        val roof = 0x9C7442
        val crate = 0x8A5A2B
        b.border(30f, 30f, 6f, wall)
        // Two long walls split the town into three lanes, with doorways.
        for (x in floatArrayOf(-11f, 11f)) {
            b.block(x, -13f, 2f, 10f, 4f, house)
            b.block(x, 2f, 2f, 12f, 4f, house)
            b.block(x, 15f, 2f, 6f, 4f, house)
            b.block(x, 2f, 2.4f, 12.4f, 0.4f, roof, 4f)
        }
        // Mid cover and arch.
        b.block(-4f, 0f, 3f, 3f, 1.2f, crate)
        b.block(5f, 6f, 2f, 2f, 2f, crate)
        b.block(-6f, -9f, 6f, 1.5f, 3.5f, house)
        b.block(6f, -9f, 6f, 1.5f, 3.5f, house)
        b.block(0f, -9f, 6f, 1.5f, 0.6f, roof, 2.9f)
        // Site A (left) and site B (right).
        for (side in floatArrayOf(-1f, 1f)) {
            val x = side * 21f
            b.block(x - 3f, 13f, 2f, 2f, 1.2f, crate)
            b.block(x + 2f, 17f, 2f, 2f, 2f, crate)
            b.block(x + 3.8f, 17f, 1.4f, 1.4f, 1f, crate)
            b.block(x, 7f, 6f, 1f, 1.4f, house)
            b.block(x + side * 4f, -4f, 5f, 4f, 3f, house)
            b.block(x - side * 3f, -15f, 2f, 3f, 1.2f, crate)
        }
        b.block(0f, 17f, 8f, 3f, 3f, house)
        return GameMap("Sandstone", 30f, 30f, 0xD8B878, 0x9FD0F0, b.boxes,
            Vec3(0f, 0f, -26f), Vec3(0f, 0f, 25f),
            listOf(Site("A", -21f, 13f, 6f), Site("B", 21f, 13f, 6f)))
    }

    private fun blockSize(): GameMap {
        val b = Builder()
        val wall = 0x6D7786
        val red = 0xB5473C
        val blue = 0x3C6FB5
        val green = 0x4F8F5A
        val yellow = 0xC9A23A
        b.border(18f, 18f, 5f, wall)
        b.block(0f, 0f, 4f, 4f, 3f, yellow)
        for (sx in floatArrayOf(-1f, 1f)) for (sz in floatArrayOf(-1f, 1f)) {
            b.block(sx * 9f, sz * 6f, 5f, 2.4f, 2.6f, if (sx * sz > 0) red else blue)
            b.block(sx * 4f, sz * 9f, 2f, 2f, 1.2f, green)
            b.block(sx * 14f, sz * 11f, 2f, 2f, 2f, green)
        }
        b.block(-13f, 0f, 2f, 5f, 1.4f, wall)
        b.block(13f, 0f, 2f, 5f, 1.4f, wall)
        return GameMap("BlockSize", 18f, 18f, 0x8C949E, 0x6FA8DC, b.boxes,
            Vec3(0f, 0f, -15f), Vec3(0f, 0f, 15f),
            listOf(Site("A", -9f, 11f, 4f), Site("B", 9f, 11f, 4f)))
    }

    private fun hangar(): GameMap {
        val b = Builder()
        val wall = 0x59636B
        val metal = 0x7E8A93
        val plane = 0xD5DADF
        val accent = 0xC8572F
        val crate = 0x7A6240
        b.border(28f, 24f, 8f, wall)
        // Aircraft in the middle.
        b.block(0f, 0f, 3f, 18f, 2.4f, plane, 0.9f)
        b.block(0f, 1f, 20f, 3f, 0.5f, plane, 2.2f)
        b.block(0f, -8f, 8f, 1.6f, 0.4f, plane, 2.4f)
        b.block(0f, -8.5f, 0.5f, 2f, 2.6f, accent, 3.3f)
        b.block(0f, 9.6f, 2f, 1.4f, 1.6f, accent, 1.2f)
        for (z in floatArrayOf(-5f, 5f)) b.block(0f, z, 0.6f, 0.6f, 0.9f, wall)
        for (side in floatArrayOf(-1f, 1f)) {
            val x = side * 23f
            // Catwalk with stairs.
            b.block(x + side * 3f, 0f, 4f, 20f, 0.3f, metal, 2.5f)
            b.stairs(x - side * 4.2f, -8f, 2.4f, 7, side.toInt(), metal)
            b.stairs(x - side * 4.2f, 8f, 2.4f, 7, side.toInt(), metal)
            b.block(side * 14f, 12f, 3f, 3f, 2.4f, crate)
            b.block(side * 14f, -12f, 3f, 3f, 2.4f, crate)
            b.block(side * 8f, 16f, 2f, 2f, 1.2f, crate)
            b.block(side * 8f, -16f, 2f, 2f, 1.2f, crate)
            b.block(side * 14f, 0f, 2f, 6f, 1.3f, metal)
        }
        return GameMap("Hangar", 28f, 24f, 0x45494E, 0x2B3138, b.boxes,
            Vec3(0f, 0f, -21f), Vec3(0f, 0f, 21f),
            listOf(Site("A", -16f, 17f, 5f), Site("B", 16f, 17f, 5f)))
    }
}
