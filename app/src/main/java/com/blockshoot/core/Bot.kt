package com.blockshoot.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

/** Difficulty 0..3 changes reaction time, aim error and turn speed. */
class Bot(private val match: Match, private val me: Actor, difficulty: Int) {
    private val reaction = floatArrayOf(0.75f, 0.45f, 0.28f, 0.17f)[difficulty]
    private val error = floatArrayOf(0.11f, 0.065f, 0.035f, 0.018f)[difficulty]
    private val turn = floatArrayOf(3f, 4.5f, 6.5f, 9f)[difficulty]
    private val headAim = floatArrayOf(0f, 0.1f, 0.3f, 0.55f)[difficulty]

    private var enemy: Actor? = null
    private var seen = 0f
    private var lookTimer = 0f
    private var path: List<Vec3> = emptyList()
    private var step = 0
    private var goal: Vec3? = null
    private var repath = 0f
    private var strafe = 1f
    private var strafeTimer = 0f
    private var aimX = 0f
    private var aimY = 0f
    private var interest: Vec3? = null
    private var stuck = 0f
    private var last = Vec3()
    private var wantHead = false

    fun reset() {
        enemy = null
        path = emptyList()
        goal = null
        interest = null
        seen = 0f
    }

    fun buy(a: Actor) {
        if (a.money >= 1000 + 2700) match.buyArmor(a)
        if (a.primary == null) {
            val wish = if (match.random.nextInt(6) == 0) listOf(Weapon.AWP)
            else if (a.team == Team.ATTACK) listOf(Weapon.AK, Weapon.P90, Weapon.MP5, Weapon.UZI)
            else listOf(Weapon.M4, Weapon.AUG, Weapon.MP5, Weapon.UZI)
            for (w in wish) if (match.buy(a, w)) break
        }
        if (a.money >= 1500) match.buyArmor(a)
        if (a.money >= 700) match.buyKit(a)
        if (a.money >= 1000) match.buy(a, Grenade.values()[match.random.nextInt(3)])
    }

    fun hear(source: Actor) {
        if (source.team != me.team && enemy == null && source.pos.flatDistance(me.pos) < 25f) interest = source.pos
    }

    fun hurtBy(source: Actor) {
        if (source.team != me.team && enemy == null) interest = source.pos
    }

    fun think(dt: Float) {
        val c = me.cmd
        c.forward = 0f
        c.strafe = 0f
        c.fire = false
        c.use = false
        c.jump = false
        c.aim = false
        c.crouch = false

        lookTimer -= dt
        if (lookTimer <= 0f) {
            lookTimer = 0.12f
            look()
        }
        val target = enemy
        if (target != null && target.alive) fight(target, dt) else travel(dt)
    }

    private fun look() {
        if (me.flash > 0.6f) { enemy = null; return }
        var best: Actor? = null
        var bestD = 60f
        for (o in match.actors) {
            if (!o.alive || o.team == me.team) continue
            val d = o.pos.flatDistance(me.pos)
            if (d >= bestD) continue
            val angle = abs(wrap(match.yawTo(me.pos, o.pos) - me.yaw))
            if (angle > 1.25f && d > 4f && o !== enemy) continue
            if (!match.visible(me.eye, o.eye) && !match.visible(me.eye, o.pos + Vec3(0f, 0.9f, 0f))) continue
            best = o
            bestD = d
        }
        if (best !== enemy) {
            if (best == null) interest = enemy?.takeIf { it.alive }?.pos
            enemy = best
            seen = 0f
            wantHead = match.random.nextFloat() < headAim
            aimX = (match.random.nextFloat() - 0.5f) * error * 3f
            aimY = (match.random.nextFloat() - 0.5f) * error * 2f
        }
    }

    private fun fight(target: Actor, dt: Float) {
        seen += dt
        val w = me.current.weapon
        val d = target.pos.flatDistance(me.pos)
        val point = target.pos + Vec3(0f, if (wantHead) target.height - 0.2f else target.height * 0.62f, 0f) - me.eye
        val yaw = atan2(point.x, point.z) + aimX
        val pitch = atan2(point.y, sqrt(point.x * point.x + point.z * point.z)) + aimY
        turnTo(yaw, pitch - me.kick, dt)
        // Aim settles the longer the target stays in view.
        aimX *= 1f - min(1f, dt * 1.2f)
        aimY *= 1f - min(1f, dt * 1.2f)
        if (match.random.nextFloat() < dt * 4f) {
            aimX += (match.random.nextFloat() - 0.5f) * error
            aimY += (match.random.nextFloat() - 0.5f) * error * 0.6f
        }

        if (w.kind == Kind.KNIFE) {
            c().forward = 1f
            if (d < 2f) c().fire = true
            if (me.primary != null) me.select(me.primary!!) else me.secondary?.let { me.select(it) }
            return
        }
        if (me.current.ammo == 0) {
            val other = me.secondary
            if (d < 15f && other != null && other !== me.current && other.ammo > 0) me.select(other) else me.startReload()
        }
        if (w.kind == Kind.SNIPER) c().aim = true
        if (seen > reaction && abs(wrap(yaw - me.yaw)) < 0.12f) {
            // Burst at long range, spray up close.
            c().fire = d < 14f || (seen % 0.7f) < 0.4f
            if (!w.auto && me.triggerHeld) c().fire = false
        }
        if (seen > 1f && d > 9f && d < 22f && me.grenades.firstOrNull() == Grenade.FRAG && match.random.nextFloat() < dt * 0.25f) {
            match.throwGrenade(me)
        }
        strafeTimer -= dt
        if (strafeTimer <= 0f) {
            strafeTimer = 0.4f + match.random.nextFloat() * 0.8f
            strafe = match.random.nextInt(3) - 1f
        }
        c().strafe = strafe
        if (w.kind == Kind.SHOTGUN && d > 8f) c().forward = 1f
    }

    private fun c() = me.cmd

    private fun travel(dt: Float) {
        val gun = me.current
        if (gun.weapon.magazine > 0 && gun.ammo < gun.weapon.magazine / 2) me.startReload()
        if (gun.weapon.kind == Kind.PISTOL || gun.weapon.kind == Kind.KNIFE) {
            me.primary?.let { if (it.ammo + it.reserve > 0) me.select(it) }
        }
        val target = objective() ?: return
        repath -= dt
        val old = goal
        if (old == null || old.flatDistance(target) > 2f || repath <= 0f) {
            goal = target
            path = match.nav.path(me.pos, target)
            step = 0
            repath = 3f
        }
        while (step < path.size && path[step].flatDistance(me.pos) < 0.5f) step++
        if (step >= path.size) {
            if (interest != null && me.pos.flatDistance(interest!!) < 3f) interest = null
            turnTo(me.yaw + dt * 1.5f, 0f, dt)
            return
        }
        val next = path[step]
        val yaw = match.yawTo(me.pos, next)
        turnTo(yaw, 0f, dt)
        val off = wrap(yaw - me.yaw)
        if (abs(off) < 1.2f) c().forward = 1f

        stuck += dt
        if (stuck > 0.8f) {
            if (me.pos.flatDistance(last) < 0.4f && c().forward > 0f) {
                c().jump = true
                repath = 0f
                c().strafe = if (match.random.nextBoolean()) 1f else -1f
            }
            last = me.pos
            stuck = 0f
        }
    }

    private fun objective(): Vec3? {
        if (match.isBomb) {
            val bomb = match.bombPos
            if (me.team == Team.DEFEND) {
                if (match.bombPlanted && bomb != null) {
                    if (match.canDefuse(me)) { c().use = true; c().crouch = true; return null }
                    return bomb
                }
                interest?.let { return it }
                val index = match.actors.filter { it.team == me.team }.indexOf(me)
                return guard(match.map.sites[index % match.map.sites.size], index)
            }
            if (match.canPlant(me)) { c().use = true; return null }
            if (match.bombPlanted && bomb != null) return interest ?: near(bomb, match.actors.indexOf(me), 4f)
            if (bomb != null) return bomb
            interest?.let { if (match.carrier !== me) return it }
            val site = match.map.sites[match.targetSite]
            return if (match.carrier === me) Vec3(site.x, 0f, site.z) else guard(site, match.actors.indexOf(me))
        }
        interest?.let { return it }
        val current = goal
        if (current == null || me.pos.flatDistance(current) < 2f) {
            val enemies = match.actors.filter { it.alive && it.team != me.team }
            return if (enemies.isNotEmpty() && match.random.nextBoolean()) enemies[match.random.nextInt(enemies.size)].pos
            else match.nav.randomPoint(match.random)
        }
        return current
    }

    private fun guard(site: Site, index: Int) = near(Vec3(site.x, 0f, site.z), index, site.radius * 0.6f)

    private fun near(p: Vec3, index: Int, r: Float): Vec3 {
        val angle = index * 2.4f
        return p + Vec3(kotlin.math.sin(angle) * r, 0f, kotlin.math.cos(angle) * r)
    }

    private fun turnTo(yaw: Float, pitch: Float, dt: Float) {
        val max = turn * dt
        me.yaw = wrap(me.yaw + wrap(yaw - me.yaw).coerceIn(-max, max))
        me.pitch += (pitch - me.pitch).coerceIn(-max, max)
    }

    private fun wrap(a: Float): Float {
        val two = (PI * 2).toFloat()
        var v = a % two
        if (v > PI) v -= two
        if (v < -PI) v += two
        return v
    }
}
