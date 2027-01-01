package com.blockshoot.core

enum class Team { ATTACK, DEFEND;
    val other get() = if (this == ATTACK) DEFEND else ATTACK
    val title get() = if (this == ATTACK) "Атака" else "Защита"
}

/** What an actor wants to do this tick; filled by touch input or by a bot. */
class Command {
    var forward = 0f
    var strafe = 0f
    var jump = false
    var crouch = false
    var fire = false
    var aim = false
    var use = false
}

class Actor(val name: String, var team: Team, val isPlayer: Boolean) {
    var pos = Vec3()
    var velY = 0f
    var yaw = 0f
    var pitch = 0f
    var health = 100
    var armor = 0
    var helmet = false
    var kit = false
    var kills = 0
    var deaths = 0
    var onGround = true
    var crouching = false
    var aiming = false
    var respawn = 0f
    var cooldown = 0f
    var reloading = 0f
    var kick = 0f
    var flash = 0f
    var walk = 0f
    var shotTime = 0f
    var triggerHeld = false
    /** Seconds left of the draw and knife swing animations. */
    var drawTime = 0f
    var swing = 0f

    var primary: Gun? = null
    var secondary: Gun? = null
    val knife = Gun(Weapon.KNIFE)
    var current: Gun = knife
    val grenades = ArrayList<Grenade>()
    val cmd = Command()

    val alive get() = health > 0
    val height get() = if (crouching) 1.3f else 1.8f
    val eye get() = Vec3(pos.x, pos.y + height - 0.2f, pos.z)

    fun give(w: Weapon) {
        val gun = Gun(w)
        if (w.isPrimary) primary = gun else secondary = gun
        select(gun)
    }

    fun select(gun: Gun) {
        if (current === gun) return
        current = gun
        drawTime = 0.3f
        reloading = 0f
        cooldown = 0.35f
        aiming = false
    }

    fun nextGun() {
        val all = listOfNotNull(primary, secondary, knife)
        select(all[(all.indexOf(current) + 1) % all.size])
    }

    fun startReload() {
        val g = current
        if (reloading <= 0f && g.weapon.magazine > 0 && g.ammo < g.weapon.magazine && g.reserve > 0) {
            reloading = g.weapon.reload
            aiming = false
        }
    }
}
