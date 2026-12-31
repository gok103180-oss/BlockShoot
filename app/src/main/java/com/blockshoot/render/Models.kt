package com.blockshoot.render

import android.opengl.Matrix
import com.blockshoot.core.Grenade
import com.blockshoot.core.Weapon
import kotlin.math.sin

object Skins {
    /** Index matches assets/agent/skinN.png. */
    val agents = listOf("Сержант", "Рекрут", "Ветеран", "Разведчица")
}

/** Kenney CC0 models: a jointed block character and a weapon set. */
class Models(private val scene: Scene) {
    private val root = FloatArray(16)
    private val joint = FloatArray(16)
    private val arms = FloatArray(16)
    private val item = FloatArray(16)

    private val parts = listOf("head", "body", "arm_left", "arm_right", "leg_left", "leg_right")
        .associateWith { scene.loadSkinned("agent/$it.bin") }
    private val textures = IntArray(Skins.agents.size) { scene.loadTexture("agent/skin$it.png") }
    private val guns = listOf("pistol", "silenced", "uzi", "smg", "mp5", "shotgun", "shotgun_short", "rifle", "rifle_heavy",
        "sniper", "sniper_camo", "knife", "ak", "frag", "smoke", "flash")
        .associateWith { scene.loadModel("guns/$it.bin") }

    private fun modelName(w: Weapon) = when (w) {
        Weapon.KNIFE -> "knife"
        Weapon.GLOCK, Weapon.DEAGLE -> "pistol"
        Weapon.USP -> "silenced"
        Weapon.UZI -> "uzi"
        Weapon.MP5 -> "mp5"
        Weapon.P90 -> "smg"
        Weapon.NOVA -> "shotgun_short"
        Weapon.XM -> "shotgun"
        Weapon.AK -> "ak"
        Weapon.M4 -> "rifle"
        Weapon.AUG, Weapon.M249 -> "rifle_heavy"
        Weapon.SCOUT -> "sniper_camo"
        Weapon.AWP -> "sniper"
    }

    private fun sizeOf(w: Weapon) = when (w) { Weapon.DEAGLE -> 1.2f; Weapon.M249 -> 1.25f; else -> 1f }

    /** Weapon pointing along +Z with the grip at x,y,z inside the parent transform. */
    fun gun(parent: FloatArray?, x: Float, y: Float, z: Float, w: Weapon, firing: Boolean, scale: Float = 1f) {
        val (mesh, front) = guns.getValue(modelName(w))
        if (parent == null) Matrix.setIdentityM(item, 0) else System.arraycopy(parent, 0, item, 0, 16)
        Matrix.translateM(item, 0, x, y, z)
        val s = scale * sizeOf(w)
        Matrix.scaleM(item, 0, s, s, s)
        scene.model(item, mesh)
        if (firing && w != Weapon.KNIFE) scene.part(item, 0f, 0.04f, front + 0.05f, 0.13f, 0.13f, 0.08f, 0xFFD34D)
    }

    /** Weapon turned sideways and centred, for the armory screen. */
    fun showcase(x: Float, y: Float, z: Float, turn: Float, w: Weapon) {
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, x, y, z)
        Matrix.rotateM(root, 0, Math.toDegrees(turn.toDouble()).toFloat(), 0f, 1f, 0f)
        val (_, front) = guns.getValue(modelName(w))
        gun(root, 0f, 0f, -front * 0.45f * 2f, w, false, 2f)
    }

    fun grenade(x: Float, y: Float, z: Float, type: Grenade) {
        Matrix.setIdentityM(item, 0)
        Matrix.translateM(item, 0, x, y, z)
        scene.model(item, guns.getValue(type.name.lowercase()).first)
    }

    private fun limb(parent: FloatArray, name: String, x: Float, y: Float, z: Float, pitch: Float, yaw: Float,
                     skin: Int, scaleY: Float = 1f) {
        System.arraycopy(parent, 0, joint, 0, 16)
        Matrix.translateM(joint, 0, x, y, z)
        if (yaw != 0f) Matrix.rotateM(joint, 0, yaw, 0f, 1f, 0f)
        if (pitch != 0f) Matrix.rotateM(joint, 0, pitch, 1f, 0f, 0f)
        if (scaleY != 1f) Matrix.scaleM(joint, 0, 1f, scaleY, 1f)
        scene.skinned(joint, parts.getValue(name), textures[skin])
    }

    /** Character standing at x,y,z and facing yaw (radians). The band colour marks the team. */
    fun soldier(x: Float, y: Float, z: Float, yaw: Float, pitch: Float, skin: Int, band: Int?, weapon: Weapon,
                walk: Float, crouch: Boolean, firing: Boolean, dead: Boolean = false) {
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, x, y, z)
        Matrix.rotateM(root, 0, Math.toDegrees(yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        if (dead) {
            Matrix.translateM(root, 0, 0f, 0.2f, 0f)
            Matrix.rotateM(root, 0, -90f, 1f, 0f, 0f)
        }
        val down = if (crouch) 0.4f else 0f
        val swing = sin(walk) * 35f
        val hip = 0.675f - down
        val legs = hip / 0.675f
        limb(root, "leg_left", 0.1125f, hip, 0f, swing, 0f, skin, legs)
        limb(root, "leg_right", -0.1125f, hip, 0f, -swing, 0f, skin, legs)
        limb(root, "body", 0f, hip, 0f, 0f, 0f, skin)
        limb(root, "head", 0f, 1.35f - down, 0f, 0f, 0f, skin)
        if (band != null) scene.part(root, 0f, 1.63f - down, 0f, 0.47f, 0.07f, 0.47f, band)

        System.arraycopy(root, 0, arms, 0, 16)
        Matrix.translateM(arms, 0, 0f, 1.2375f - down, 0f)
        if (dead) {
            limb(arms, "arm_left", 0.3375f, 0f, 0f, 0f, 0f, skin)
            limb(arms, "arm_right", -0.3375f, 0f, 0f, 0f, 0f, skin)
            return
        }
        Matrix.rotateM(arms, 0, -Math.toDegrees(pitch.toDouble()).toFloat(), 1f, 0f, 0f)
        limb(arms, "arm_right", -0.3375f, 0f, 0f, -90f, 0f, skin)
        limb(arms, "arm_left", 0.3375f, 0f, 0f, -90f, -48f, skin)
        gun(arms, -0.29f, 0.07f, 0.56f, weapon, firing)
    }

    /** Hands and weapon in camera space (the parent is turned 180 degrees). */
    fun viewModel(parent: FloatArray, x: Float, y: Float, z: Float, skin: Int, weapon: Weapon, firing: Boolean) {
        System.arraycopy(parent, 0, arms, 0, 16)
        Matrix.translateM(arms, 0, x - 0.1f, y - 0.14f, z - 0.34f)
        Matrix.scaleM(arms, 0, 0.55f, 0.55f, 0.55f)
        limb(arms, "arm_right", 0f, 0f, 0f, -80f, 12f, skin)
        if (weapon != Weapon.KNIFE) limb(arms, "arm_left", 0.75f, -0.05f, 0.1f, -82f, -42f, skin)
        gun(parent, x, y, z, weapon, firing)
    }
}
