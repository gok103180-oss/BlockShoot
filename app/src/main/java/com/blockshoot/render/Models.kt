package com.blockshoot.render

import android.content.res.AssetManager
import android.opengl.Matrix
import com.blockshoot.core.Grenade
import com.blockshoot.core.Kind
import com.blockshoot.core.Knife
import com.blockshoot.core.Weapon
import kotlin.math.PI

object Skins {
    /** Uniform colours; index matches assets/skins/soldierN.jpg and armsN.jpg. */
    val agents = listOf("Песочный", "Чёрный", "Лесной", "Городской")
}

/** Soldiers, weapons and first-person hands built by tools/import_models.py from CC0 models. */
class Models(private val scene: Scene, assets: AssetManager) {
    private class Model(
        val view: List<Part>, val world: List<Part>, val hands: List<Part>,
        val muzzleY: Float, val muzzleZ: Float, val back: Float, val front: Float, val offset: FloatArray
    )

    private val root = FloatArray(16)
    private val item = FloatArray(16)
    private val guns = HashMap<String, Model>()
    private val soldiers = scene.loadBody("agent/soldier.bin")
    private val hero = scene.loadBody("agent/hero.bin")

    init {
        // name muzzleY muzzleZ back offsetX offsetY offsetZ
        for (line in assets.open("guns/info.txt").bufferedReader().use { it.readLines() }) {
            val v = line.trim().split(" ")
            if (v.size < 7) continue
            val name = v[0]
            val bounds = floatArrayOf(0f, 0f)
            val view = scene.loadParts("guns/$name.bin", bounds)
            guns[name] = Model(
                view, scene.loadParts("guns/${name}_w.bin"), scene.loadParts("guns/${name}_hands.bin"),
                v[1].toFloat(), v[2].toFloat(), bounds[0], bounds[1],
                floatArrayOf(v[4].toFloat(), v[5].toFloat(), v[6].toFloat())
            )
        }
    }

    private fun model(w: Weapon, knife: Knife) = guns.getValue(if (w == Weapon.KNIFE) knife.name else w.name)

    /** Where the grip sits in camera space when the weapon is at rest. */
    fun viewOffset(w: Weapon, knife: Knife) = model(w, knife).offset

    private fun draw(parts: List<Part>, at: FloatArray, shade: Float = 1f, texture: String? = null) {
        for (p in parts) scene.textured(at, p.mesh, texture ?: p.texture, shade)
    }

    private fun flash(at: FloatArray, m: Model) {
        scene.part(at, 0f, m.muzzleY, m.muzzleZ + 0.04f, 0.07f, 0.07f, 0.06f, 0xFFD34D)
        scene.part(at, 0f, m.muzzleY, m.muzzleZ + 0.1f, 0.03f, 0.03f, 0.09f, 0xFFF4C8)
    }

    /** Weapon turned sideways and scaled to a steady size, for the inventory. */
    fun showcase(x: Float, y: Float, z: Float, turn: Float, w: Weapon, knife: Knife) {
        val m = model(w, knife)
        val scale = (1.5f / (m.front - m.back)).coerceAtMost(4.5f)
        Matrix.setIdentityM(item, 0)
        Matrix.translateM(item, 0, x, y, z)
        Matrix.rotateM(item, 0, Math.toDegrees(turn.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(item, 0, scale, scale, scale)
        Matrix.translateM(item, 0, 0f, 0f, -(m.front + m.back) / 2)
        draw(m.view, item, 1.15f)
    }

    fun grenade(x: Float, y: Float, z: Float, type: Grenade) {
        Matrix.setIdentityM(item, 0)
        Matrix.translateM(item, 0, x, y, z)
        draw(guns.getValue(type.name).world, item)
    }

    /** First-person weapon with hands, in camera space (the parent is turned 180 degrees). Angles in degrees. */
    fun viewModel(parent: FloatArray, x: Float, y: Float, z: Float, yaw: Float, pitch: Float, roll: Float,
                  w: Weapon, knife: Knife, agent: Int, firing: Boolean) {
        val m = model(w, knife)
        System.arraycopy(parent, 0, item, 0, 16)
        Matrix.translateM(item, 0, x, y, z)
        Matrix.rotateM(item, 0, yaw, 0f, 1f, 0f)
        Matrix.rotateM(item, 0, pitch, 1f, 0f, 0f)
        Matrix.rotateM(item, 0, roll, 0f, 0f, 1f)
        draw(m.view, item, 1.1f)
        draw(m.hands, item, 1.1f, "arms$agent")
        if (firing && w.kind != Kind.KNIFE) flash(item, m)
    }

    /**
     * Soldier standing at x,y,z and facing yaw (radians). Frames are idle, eight running, crouched and
     * eight crouched walking, first with a long gun and then with the hands close together.
     */
    fun soldier(x: Float, y: Float, z: Float, yaw: Float, skin: Int, covered: Boolean, weapon: Weapon, knife: Knife,
                walk: Float, moving: Boolean, crouch: Boolean, firing: Boolean, dead: Boolean = false,
                close: Boolean = false) {
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, x, y, z)
        Matrix.rotateM(root, 0, Math.toDegrees(yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        if (dead) {
            Matrix.translateM(root, 0, 0f, 0.15f, 0f)
            Matrix.rotateM(root, 0, -90f, 1f, 0f, 0f)
        }
        val pistol = weapon.kind == Kind.PISTOL || weapon.kind == Kind.KNIFE
        val step = (((walk / (2 * PI.toFloat()) * 8).toInt() % 8) + 8) % 8
        val pose = (if (crouch) 9 else 0) + (if (moving && !dead) 1 + step else 0) + (if (pistol) 18 else 0)
        // The menu has its own detailed model with only the two standing long-gun poses.
        val body = if (close) hero else soldiers
        val frame = if (close) 0 else pose
        scene.textured(root, body.frames[frame][if (covered) 1 else 0], "soldier$skin")
        if (dead) return
        val grip = body.grips[frame]
        val m = model(weapon, knife)
        System.arraycopy(root, 0, item, 0, 16)
        Matrix.translateM(item, 0, grip[0], grip[1], grip[2])
        draw(if (close) m.view else m.world, item)
        if (firing && weapon.kind != Kind.KNIFE) flash(item, m)
    }
}
