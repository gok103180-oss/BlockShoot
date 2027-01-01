package com.blockshoot.core

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

enum class Mode(val title: String) { BOMB("Бомба"), TEAM("Командный бой"), SNIPER("Снайперы") }
enum class Phase { BUY, LIVE, PLANTED, ROUND_END, MATCH_END }
enum class Sfx { SHOT, HEAVY_SHOT, RELOAD, HIT, KILL, BEEP, BOOM, FLASH, KNIFE }

class MatchConfig(
    val mode: Mode = Mode.BOMB,
    val map: String = "Sandstone",
    val teamSize: Int = 5,
    val difficulty: Int = 1,
    val side: Team = Team.ATTACK,
    val primary: Weapon = Weapon.AK47,
    val secondary: Weapon = Weapon.M1911,
    val seed: Long = System.nanoTime()
)

class Flying(val type: Grenade, var pos: Vec3, var vel: Vec3, var fuse: Float, val owner: Actor)
class Smoke(val pos: Vec3, var time: Float)
class Tracer(val from: Vec3, val to: Vec3, var time: Float)
class Blast(val pos: Vec3, var time: Float)
class Feed(val killer: String, val victim: String, val weapon: String, val head: Boolean, var time: Float)

class Match(val config: MatchConfig) {
    val map = Maps.create(config.map)
    val nav = Nav(map)
    val random = Random(config.seed)
    val actors = ArrayList<Actor>()
    val grenades = ArrayList<Flying>()
    val smokes = ArrayList<Smoke>()
    val tracers = ArrayList<Tracer>()
    val blasts = ArrayList<Blast>()
    val feed = ArrayList<Feed>()
    val sounds = ArrayList<Sfx>()
    val player: Actor
    private val brains = HashMap<Actor, Bot>()

    var phase = Phase.LIVE
    var timer = 0f
    var round = 1
    private val score = intArrayOf(0, 0)
    var message = ""
    var hitMarker = 0f
    var hurt = 0f

    var carrier: Actor? = null
    var bombPos: Vec3? = null
    var bombPlanted = false
    var plantProgress = 0f
    var defuseProgress = 0f
    var targetSite = 0
    private var beep = 0f
    private var swapped = false

    val isBomb get() = config.mode == Mode.BOMB

    init {
        val names = listOf("Волк", "Шторм", "Кедр", "Рысь", "Гром", "Ворон", "Барс", "Сокол", "Ясень", "Тайга")
        player = Actor("Вы", config.side, true)
        actors.add(player)
        var n = 0
        for (team in Team.values()) {
            val have = if (team == config.side) 1 else 0
            for (i in have until config.teamSize) actors.add(Actor(names[n++ % names.size], team, false))
        }
        for (a in actors) if (!a.isPlayer) brains[a] = Bot(this, a, config.difficulty.coerceIn(0, 3))
        if (isBomb) startRound() else {
            for (a in actors) spawn(a)
            timer = if (config.mode == Mode.TEAM) 600f else 480f
        }
    }

    fun score(team: Team) = score[team.ordinal]
    val scoreLimit get() = when (config.mode) { Mode.BOMB -> 8; Mode.TEAM -> 50; Mode.SNIPER -> 20 }

    private fun spawn(a: Actor) {
        val base = if (a.team == Team.ATTACK) map.attackSpawn else map.defendSpawn
        val slot = actors.filter { it.team == a.team }.indexOf(a)
        a.pos = Vec3(base.x + (slot - (config.teamSize - 1) / 2f) * 1.6f, 0f, base.z)
        a.yaw = if (a.team == Team.ATTACK) 0f else PI.toFloat()
        a.pitch = 0f
        a.velY = 0f
        a.health = 100
        a.flash = 0f
        a.reloading = 0f
        a.cooldown = 0f
        a.crouching = false
        a.aiming = false
        if (!isBomb) {
            a.primary = null
            a.secondary = null
            a.armor = 100
            a.helmet = true
            a.grenades.clear()
            if (config.mode == Mode.SNIPER) {
                a.give(Weapon.M1911)
                a.give(if (a.isPlayer && config.primary.kind == Kind.SNIPER) config.primary else Weapon.M40)
            } else {
                a.grenades.add(Grenade.FRAG)
                if (a.isPlayer) {
                    a.give(config.secondary)
                    a.give(config.primary)
                } else {
                    a.give(Weapon.TEC9)
                    a.give(listOf(Weapon.AK47, Weapon.M4, Weapon.MP5, Weapon.KR12, Weapon.SG12, Weapon.MAC10)[random.nextInt(6)])
                }
            }
        } else {
            for (g in listOfNotNull(a.primary, a.secondary)) {
                g.ammo = g.weapon.magazine
                g.reserve = g.weapon.reserve
            }
            a.armor = 100
            a.helmet = true
            a.kit = a.team == Team.DEFEND
            a.grenades.clear()
            if (a.isPlayer) {
                a.grenades.addAll(listOf(Grenade.FRAG, Grenade.FLASH, Grenade.SMOKE))
                if (a.secondary == null) a.give(config.secondary)
                if (a.primary == null) a.give(config.primary)
            } else {
                if (a.secondary == null) a.give(if (a.team == Team.ATTACK) Weapon.TEC9 else Weapon.M1911)
                if (a.primary == null) a.give(botWeapon(a.team))
                a.grenades.add(Grenade.values()[random.nextInt(3)])
            }
            a.select(a.primary ?: a.secondary!!)
        }
        brains[a]?.reset()
    }

    private fun startRound() {
        phase = Phase.BUY
        timer = 7f
        message = "Раунд $round"
        grenades.clear()
        smokes.clear()
        bombPlanted = false
        bombPos = null
        plantProgress = 0f
        defuseProgress = 0f
        targetSite = random.nextInt(map.sites.size)
        for (a in actors) spawn(a)
        val attackers = actors.filter { it.team == Team.ATTACK }
        carrier = if (player.team == Team.ATTACK) player else attackers[random.nextInt(attackers.size)]
    }

    private fun botWeapon(team: Team): Weapon {
        if (random.nextInt(6) == 0) return Weapon.M40
        val list = if (team == Team.ATTACK) listOf(Weapon.AK47, Weapon.AK47, Weapon.KR12, Weapon.MAC10, Weapon.SG12)
        else listOf(Weapon.M4, Weapon.M4, Weapon.M14, Weapon.MP5, Weapon.M870)
        return list[random.nextInt(list.size)]
    }

    /** Weapons are free: any time in team fight and snipers, during preparation in bomb mode. */
    val canChoose get() = player.alive && (if (isBomb) phase == Phase.BUY else phase != Phase.MATCH_END)

    fun choose(w: Weapon) {
        if (!canChoose) return
        if (config.mode == Mode.SNIPER && w.kind != Kind.SNIPER && w.kind != Kind.PISTOL) return
        player.give(w)
    }

    fun update(dt: Float) {
        for (f in feed) f.time -= dt
        feed.removeAll { it.time <= 0f }
        for (t in tracers) t.time -= dt
        tracers.removeAll { it.time <= 0f }
        for (b in blasts) b.time -= dt
        blasts.removeAll { it.time <= 0f }
        hitMarker = max(0f, hitMarker - dt)
        hurt = max(0f, hurt - dt)
        if (phase == Phase.MATCH_END) return

        timer -= dt
        if (phase == Phase.BUY) {
            if (timer <= 0f) { phase = Phase.LIVE; timer = 105f; message = "" }
            return
        }

        for (a in actors) {
            if (!a.alive) {
                if (!isBomb) {
                    a.respawn -= dt
                    if (a.respawn <= 0f) spawn(a)
                }
                continue
            }
            brains[a]?.think(dt)
            a.cooldown = max(0f, a.cooldown - dt)
            a.flash = max(0f, a.flash - dt)
            a.shotTime = max(0f, a.shotTime - dt)
            a.kick *= max(0f, 1f - dt * 9f)
            a.drawTime = max(0f, a.drawTime - dt)
            a.swing = max(0f, a.swing - dt)
            a.aiming = a.cmd.aim && a.reloading <= 0f && a.current.weapon.kind != Kind.KNIFE
            Physics.move(map, a, dt)
            weapons(a, dt)
        }
        updateGrenades(dt)
        for (s in smokes) s.time -= dt
        smokes.removeAll { it.time <= 0f }

        if (isBomb) updateBomb(dt) else if (timer <= 0f) {
            finishMatch(if (score[0] > score[1]) Team.ATTACK else Team.DEFEND)
        }
    }

    private fun weapons(a: Actor, dt: Float) {
        val g = a.current
        if (a.reloading > 0f) {
            a.reloading -= dt
            if (a.reloading <= 0f) {
                val n = min(g.weapon.magazine - g.ammo, g.reserve)
                g.ammo += n
                g.reserve -= n
            }
        }
        if (!a.cmd.fire) { a.triggerHeld = false; return }
        if (a.cooldown > 0f || a.reloading > 0f) return
        if (!g.weapon.auto && a.triggerHeld) return
        a.triggerHeld = true
        if (g.weapon.kind != Kind.KNIFE && g.ammo <= 0) {
            a.startReload()
            if (a.isPlayer) sounds.add(Sfx.RELOAD)
            return
        }
        shoot(a)
    }

    private fun shoot(a: Actor) {
        val w = a.current.weapon
        a.cooldown = w.delay
        a.shotTime = 0.06f
        if (w.kind == Kind.KNIFE) {
            sound(a, Sfx.KNIFE)
            a.swing = w.delay
            val dir = direction(a.yaw, a.pitch)
            val hit = trace(a, a.eye, dir, 2f)
            if (hit != null) damage(hit.first, a, w.damage, w, false)
            return
        }
        a.current.ammo--
        sound(a, if (w.kind == Kind.SNIPER || w.kind == Kind.SHOTGUN) Sfx.HEAVY_SHOT else Sfx.SHOT)
        for (b in brains.values) b.hear(a)

        var spread = w.spread
        if (a.aiming) spread *= if (w.kind == Kind.SNIPER) 0.02f else 0.55f
        if (a.crouching) spread *= 0.7f
        if (!a.onGround) spread = spread * 3f + 0.03f
        if (abs(a.cmd.forward) + abs(a.cmd.strafe) > 0.3f) spread = spread * 1.6f + 0.006f

        val eye = a.eye
        for (p in 0 until w.pellets) {
            val dir = direction(
                a.yaw + (random.nextFloat() - 0.5f) * 2f * spread,
                a.pitch + a.kick + (random.nextFloat() - 0.5f) * 2f * spread
            )
            val wall = Physics.raycast(map, eye, dir, 120f)
            val hit = trace(a, eye, dir, wall)
            val end = hit?.second ?: wall
            if (p < 3) tracers.add(Tracer(eye + dir * 1.2f - Vec3(0f, 0.15f, 0f), eye + dir * end, 0.05f))
            if (hit != null) {
                val victim = hit.first
                val y = eye.y + dir.y * hit.second - victim.pos.y
                val head = y > victim.height - 0.45f
                var dmg = w.damage.toFloat()
                if (head) dmg *= if (victim.helmet && w.kind != Kind.SNIPER && w != Weapon.AK47 && w != Weapon.M14) 2.2f else 3.5f
                else if (y < 0.75f) dmg *= 0.75f
                if (w.kind == Kind.SHOTGUN) dmg *= (1f - hit.second / 35f).coerceIn(0.15f, 1f)
                damage(victim, a, dmg.toInt(), w, head)
            }
        }
        a.kick = min(0.16f, a.kick + w.recoil * if (a.crouching) 0.7f else 1f)
        if (a.current.ammo == 0) a.startReload()
    }

    /** Nearest enemy hit by the ray within [max] metres, with its distance. */
    fun trace(shooter: Actor, origin: Vec3, dir: Vec3, max: Float): Pair<Actor, Float>? {
        var best: Actor? = null
        var bestT = max
        for (o in actors) {
            if (o === shooter || !o.alive || o.team == shooter.team) continue
            val t = rayBox(origin, dir, o.pos.x - 0.36f, o.pos.y, o.pos.z - 0.36f, o.pos.x + 0.36f, o.pos.y + o.height, o.pos.z + 0.36f)
            if (t >= 0f && t < bestT) { best = o; bestT = t }
        }
        return best?.let { it to bestT }
    }

    fun damage(victim: Actor, attacker: Actor, amount: Int, weapon: Weapon?, head: Boolean) {
        if (!victim.alive || phase == Phase.MATCH_END) return
        var dmg = amount
        if (victim.armor > 0 && weapon != Weapon.M40) {
            val absorbed = min(victim.armor, dmg / 4)
            victim.armor -= absorbed
            dmg -= absorbed
        }
        victim.health -= dmg
        if (attacker.isPlayer && victim !== attacker) { hitMarker = 0.18f; sounds.add(Sfx.HIT) }
        if (victim.isPlayer) hurt = 0.5f
        brains[victim]?.hurtBy(attacker)
        if (victim.health > 0) return

        victim.health = 0
        victim.deaths++
        victim.respawn = 3f
        victim.aiming = false
        val own = attacker.team == victim.team
        if (!own) {
            attacker.kills++
            if (!isBomb) score[attacker.team.ordinal]++
        }
        feed.add(Feed(attacker.name, victim.name, weapon?.title ?: "Граната", head, 4f))
        if (attacker.isPlayer) sounds.add(Sfx.KILL)
        if (isBomb) {
            // Equipment is lost on death.
            victim.primary = null
            victim.secondary = null
            victim.armor = 0
            victim.helmet = false
            victim.kit = false
            victim.grenades.clear()
            victim.current = victim.knife
            if (carrier === victim) { carrier = null; bombPos = victim.pos }
        } else if (score[attacker.team.ordinal] >= scoreLimit) finishMatch(attacker.team)
    }

    fun throwGrenade(a: Actor) {
        if (phase == Phase.BUY || !a.alive || a.cooldown > 0f || a.grenades.isEmpty()) return
        val type = a.grenades.removeAt(0)
        a.cooldown = 0.8f
        val dir = direction(a.yaw, a.pitch + 0.15f)
        grenades.add(Flying(type, a.eye + dir * 0.4f, dir * 15f, if (type == Grenade.SMOKE) 2.2f else 1.6f, a))
    }

    private fun solid(p: Vec3) = p.y < 0.1f || map.boxes.any { p.x > it.x0 && p.x < it.x1 && p.y > it.y0 && p.y < it.y1 && p.z > it.z0 && p.z < it.z1 }

    private fun updateGrenades(dt: Float) {
        val done = ArrayList<Flying>()
        for (g in grenades) {
            g.fuse -= dt
            g.vel = g.vel + Vec3(0f, -14f * dt, 0f)
            // Move one axis at a time so the bounce reflects off the right face.
            var p = g.pos
            var v = g.vel
            val nx = Vec3(p.x + v.x * dt, p.y, p.z)
            if (solid(nx)) v = Vec3(-v.x * 0.45f, v.y, v.z) else p = nx
            val ny = Vec3(p.x, p.y + v.y * dt, p.z)
            if (solid(ny)) v = Vec3(v.x * 0.7f, -v.y * 0.4f, v.z * 0.7f) else p = ny
            val nz = Vec3(p.x, p.y, p.z + v.z * dt)
            if (solid(nz)) v = Vec3(v.x, v.y, -v.z * 0.45f) else p = nz
            g.pos = p
            g.vel = v
            if (g.fuse <= 0f) done.add(g)
        }
        grenades.removeAll(done)
        for (g in done) explode(g)
    }

    private fun explode(g: Flying) {
        val at = g.pos + Vec3(0f, 0.3f, 0f)
        when (g.type) {
            Grenade.SMOKE -> smokes.add(Smoke(Vec3(at.x, at.y + 0.8f, at.z), 14f))
            Grenade.FRAG -> {
                blasts.add(Blast(at, 0.35f))
                sounds.add(Sfx.BOOM)
                for (a in actors) {
                    if (!a.alive || (a.team == g.owner.team && a !== g.owner)) continue
                    val to = a.pos + Vec3(0f, 1f, 0f) - at
                    val d = to.length
                    if (d < 7f && Physics.raycast(map, at, to.normalized(), d) >= d - 0.3f)
                        damage(a, g.owner, (105f * (1f - d / 7f)).toInt(), null, false)
                }
            }
            Grenade.FLASH -> {
                sounds.add(Sfx.FLASH)
                for (a in actors) {
                    if (!a.alive) continue
                    val to = at - a.eye
                    val d = to.length
                    if (d > 25f || Physics.raycast(map, a.eye, to.normalized(), d) < d - 0.3f) continue
                    val angle = acos(direction(a.yaw, a.pitch).dot(to.normalized()).coerceIn(-1f, 1f))
                    val power = if (angle < 1.2f) 3.2f else 0.8f
                    a.flash = max(a.flash, power * (1f - d / 35f))
                }
            }
        }
    }

    fun visible(from: Vec3, to: Vec3): Boolean {
        val delta = to - from
        val d = delta.length
        val dir = delta.normalized()
        if (Physics.raycast(map, from, dir, d) < d - 0.1f) return false
        for (s in smokes) {
            val t = (s.pos - from).dot(dir).coerceIn(0f, d)
            if ((from + dir * t - s.pos).length < 3f) return false
        }
        return true
    }

    fun siteAt(p: Vec3): Int = map.sites.indexOfFirst { p.flatDistance(Vec3(it.x, 0f, it.z)) < it.radius }

    fun canPlant(a: Actor) = isBomb && phase == Phase.LIVE && a.alive && carrier === a && a.onGround && siteAt(a.pos) >= 0
    fun canDefuse(a: Actor) = isBomb && phase == Phase.PLANTED && a.alive && a.team == Team.DEFEND &&
        bombPos?.let { it.flatDistance(a.pos) < 1.8f } == true

    private fun updateBomb(dt: Float) {
        if (phase == Phase.ROUND_END) {
            if (timer <= 0f) nextRound()
            return
        }
        val dropped = bombPos
        if (!bombPlanted && carrier == null && dropped != null) {
            val picker = actors.firstOrNull { it.alive && it.team == Team.ATTACK && it.pos.flatDistance(dropped) < 1.2f }
            if (picker != null) { carrier = picker; bombPos = null }
        }
        val planter = carrier
        if (planter != null && planter.cmd.use && canPlant(planter)) {
            plantProgress += dt / 3f
            planter.cmd.forward = 0f
            planter.cmd.strafe = 0f
            if (plantProgress >= 1f) {
                bombPlanted = true
                bombPos = planter.pos
                carrier = null
                phase = Phase.PLANTED
                timer = 40f
                message = "Бомба заложена"
            }
        } else plantProgress = 0f

        if (bombPlanted) {
            beep -= dt
            if (beep <= 0f) { beep = (timer / 40f).coerceIn(0.15f, 1f); sounds.add(Sfx.BEEP) }
            val defuser = actors.firstOrNull { it.cmd.use && canDefuse(it) }
            if (defuser != null) {
                defuseProgress += dt / if (defuser.kit) 5f else 10f
                if (defuseProgress >= 1f) { endRound(Team.DEFEND, "Бомба обезврежена"); return }
            } else defuseProgress = 0f
        }

        val attack = actors.any { it.team == Team.ATTACK && it.alive }
        val defend = actors.any { it.team == Team.DEFEND && it.alive }
        when {
            !defend -> endRound(Team.ATTACK, "Атака победила")
            bombPlanted && timer <= 0f -> {
                val at = bombPos!!
                blasts.add(Blast(at, 0.6f))
                sounds.add(Sfx.BOOM)
                endRound(Team.ATTACK, "Бомба взорвалась")
            }
            !bombPlanted && !attack -> endRound(Team.DEFEND, "Защита победила")
            !bombPlanted && timer <= 0f -> endRound(Team.DEFEND, "Время вышло")
        }
    }

    private fun endRound(winner: Team, text: String) {
        score[winner.ordinal]++
        message = text
        phase = Phase.ROUND_END
        timer = 4f
        if (score[winner.ordinal] >= scoreLimit) finishMatch(winner)
    }

    private fun nextRound() {
        round++
        if (round == 8 && !swapped) {
            swapped = true
            val t = score[0]; score[0] = score[1]; score[1] = t
            for (a in actors) {
                a.team = a.team.other
                a.primary = null
                a.secondary = null
                a.current = a.knife
                a.armor = 0
                a.helmet = false
                a.kit = false
                a.grenades.clear()
            }
        }
        startRound()
    }

    private fun finishMatch(winner: Team) {
        phase = Phase.MATCH_END
        message = if (winner == player.team) "Победа" else "Поражение"
    }

    private fun sound(a: Actor, s: Sfx) {
        if (a.isPlayer || a.pos.flatDistance(player.pos) < 22f) sounds.add(s)
    }

    fun yawTo(from: Vec3, to: Vec3) = atan2(to.x - from.x, to.z - from.z)
}
