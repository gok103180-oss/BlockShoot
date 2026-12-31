package com.blockshoot.render

import android.opengl.Matrix
import com.blockshoot.core.Kind
import com.blockshoot.core.Weapon
import kotlin.math.sin

class Skin(val title: String, val torso: Int, val legs: Int, val vest: Int, val helmet: Int, val face: Int)

object Skins {
    val agents = listOf(
        Skin("Барс", 0x56643F, 0x3D4630, 0x2F3526, 0x444F33, 0xE0B08A),
        Skin("Ворон", 0x2F3440, 0x23262F, 0x15171C, 0x1D2027, 0xD39E78),
        Skin("Пустынник", 0xB59A6A, 0x8C7650, 0x6B5A3C, 0xA38A5E, 0xC68E68),
        Skin("Ясень", 0x7D8B96, 0x505A63, 0x39424A, 0x69757F, 0xEBC09C)
    )
}

class Models(private val scene: Scene) {
    private val root = FloatArray(16)
    private val arm = FloatArray(16)

    /** Block soldier standing at x,y,z and facing yaw (radians). */
    fun soldier(x: Float, y: Float, z: Float, yaw: Float, pitch: Float, skin: Skin, band: Int, weapon: Weapon,
                walk: Float, crouch: Boolean, firing: Boolean) {
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, x, y, z)
        Matrix.rotateM(root, 0, Math.toDegrees(yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        val swing = sin(walk) * 0.2f
        val down = if (crouch) 0.45f else 0f
        val leg = 0.8f - down
        scene.part(root, -0.15f, leg / 2, swing, 0.24f, leg, 0.28f, skin.legs)
        scene.part(root, 0.15f, leg / 2, -swing, 0.24f, leg, 0.28f, skin.legs)
        scene.part(root, 0f, leg + 0.32f, 0f, 0.6f, 0.66f, 0.32f, skin.torso)
        scene.part(root, 0f, leg + 0.34f, 0f, 0.62f, 0.4f, 0.36f, skin.vest)
        scene.part(root, 0f, leg + 0.83f, 0f, 0.38f, 0.34f, 0.36f, skin.face)
        scene.part(root, 0f, leg + 0.99f, -0.01f, 0.44f, 0.16f, 0.42f, skin.helmet)
        scene.part(root, -0.09f, leg + 0.84f, 0.182f, 0.07f, 0.05f, 0.01f, 0x20242A)
        scene.part(root, 0.09f, leg + 0.84f, 0.182f, 0.07f, 0.05f, 0.01f, 0x20242A)
        scene.part(root, -0.305f, leg + 0.52f, 0f, 0.02f, 0.12f, 0.2f, band)
        scene.part(root, 0.305f, leg + 0.52f, 0f, 0.02f, 0.12f, 0.2f, band)

        System.arraycopy(root, 0, arm, 0, 16)
        Matrix.translateM(arm, 0, 0f, leg + 0.52f, 0f)
        Matrix.rotateM(arm, 0, -Math.toDegrees(pitch.toDouble()).toFloat(), 1f, 0f, 0f)
        // The model faces +Z, so its right hand is at -X.
        scene.part(arm, -0.38f, -0.06f, 0.18f, 0.16f, 0.18f, 0.5f, skin.torso)
        scene.part(arm, 0.3f, -0.08f, 0.26f, 0.16f, 0.18f, 0.56f, skin.torso)
        scene.part(arm, -0.34f, -0.06f, 0.46f, 0.13f, 0.13f, 0.13f, skin.face)
        gun(arm, -0.24f, 0.02f, 0.46f, weapon, firing)
    }

    /** Weapon pointing along +Z with the grip at x,y,z. */
    fun gun(parent: FloatArray?, x: Float, y: Float, z: Float, w: Weapon, firing: Boolean) {
        val metal = 0x2B2E33
        val wood = 0x8B5A2B
        val length = when (w.kind) {
            Kind.KNIFE -> 0.3f; Kind.PISTOL -> 0.26f; Kind.SMG -> 0.5f; Kind.SHOTGUN -> 0.75f
            Kind.RIFLE -> 0.78f; Kind.SNIPER -> 1.05f; Kind.MG -> 0.9f
        }
        if (w.kind == Kind.KNIFE) {
            scene.part(parent, x, y, z, 0.05f, 0.07f, 0.14f, metal)
            scene.part(parent, x, y + 0.01f, z + 0.2f, 0.02f, 0.08f, 0.26f, 0xD0D6DC)
            return
        }
        val body = if (w == Weapon.AK) wood else if (w == Weapon.AWP) 0x4A5D3A else metal
        scene.part(parent, x, y, z + length * 0.2f, 0.09f, 0.13f, length * 0.6f, body)
        scene.part(parent, x, y + 0.03f, z + length * 0.65f, 0.05f, 0.05f, length * 0.5f, metal)
        scene.part(parent, x, y - 0.12f, z, 0.07f, 0.16f, 0.09f, metal)
        if (w.kind != Kind.PISTOL) {
            scene.part(parent, x, y - 0.14f, z + length * 0.3f, 0.07f, if (w.kind == Kind.MG) 0.2f else 0.18f,
                if (w.kind == Kind.MG) 0.2f else 0.1f, if (w == Weapon.AK) 0x3A2A1E else metal)
            scene.part(parent, x, y - 0.02f, z - length * 0.22f, 0.07f, 0.11f, length * 0.24f, body)
        }
        if (w.kind == Kind.SNIPER || w == Weapon.AUG) scene.part(parent, x, y + 0.13f, z + length * 0.18f, 0.07f, 0.07f, 0.3f, 0x111317)
        if (firing) scene.part(parent, x, y + 0.03f, z + length * 0.95f, 0.16f, 0.16f, 0.1f, 0xFFD34D)
    }
}
