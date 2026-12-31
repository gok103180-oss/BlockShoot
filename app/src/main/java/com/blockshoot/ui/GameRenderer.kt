package com.blockshoot.ui

import android.content.res.AssetManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.blockshoot.core.*
import com.blockshoot.render.*
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sin
import kotlin.math.sqrt

/** Runs the match on the GL thread; with no match it shows the agent for the menu. */
enum class MenuView { CENTER, RIGHT, WEAPON }

class GameRenderer(
    private val assets: AssetManager,
    private val prefs: Prefs,
    private val input: Input,
    private val sound: Sound
) : GLSurfaceView.Renderer {
    @Volatile var menuView = MenuView.CENTER
    @Volatile var match: Match? = null
        private set
    @Volatile var snapshot: Snapshot? = null
    @Volatile var paused = false
    @Volatile var menuTurn = 0.4f
    @Volatile var menuWeapon: Weapon? = null
    private val actions = ConcurrentLinkedQueue<(Match) -> Unit>()

    private lateinit var scene: Scene
    private lateinit var models: Models
    private var mapMesh: Mesh? = null
    private var meshFor: GameMap? = null
    private var menuMesh: Mesh? = null
    private var aspect = 2f
    private var last = 0L
    private var fps = 0
    private var frames = 0
    private var fpsTime = 0f
    private val matrix = FloatArray(16)

    fun start(m: Match) { actions.clear(); input.clear(); snapshot = null; paused = false; match = m }
    fun stop() { match = null; snapshot = null; input.clear() }
    fun act(action: (Match) -> Unit) { actions.add(action) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        scene = Scene(assets)
        models = Models(scene)
        meshFor = null
        mapMesh = null
        menuMesh = scene.mapMesh(Maps.create("Hangar"))
        last = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspect = width.toFloat() / height
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        fpsTime += (now - last) / 1e9f
        last = now
        frames++
        if (fpsTime >= 1f) { fps = frames; frames = 0; fpsTime = 0f }

        val m = match
        if (m == null) { drawMenu(); return }
        if (!paused) step(m, dt)
        drawMatch(m)
        snapshot = capture(m)
    }

    private fun step(m: Match, dt: Float) {
        while (true) (actions.poll() ?: break)(m)
        val p = m.player
        val (lx, ly) = input.takeLook()
        if (p.alive) {
            p.yaw += lx
            p.pitch = (p.pitch + ly).coerceIn(-1.45f, 1.45f)
            val c = p.cmd
            c.forward = input.moveY
            c.strafe = input.moveX
            c.jump = input.jump
            c.crouch = input.crouch
            c.aim = input.aim
            c.use = input.use
            c.fire = input.fire || (prefs.autoFire && onTarget(m))
            if (prefs.aimAssist && (c.fire || c.aim)) assist(m, dt)
        }
        m.update(dt)
        for (s in m.sounds.distinct()) sound.play(s)
        m.sounds.clear()
    }

    private fun onTarget(m: Match): Boolean {
        val p = m.player
        if (p.current.weapon.kind == Kind.KNIFE) return false
        if (p.current.weapon.kind == Kind.SNIPER && !p.aiming) return false
        val dir = direction(p.yaw, p.pitch + p.kick)
        return m.trace(p, p.eye, dir, Physics.raycast(m.map, p.eye, dir, 80f)) != null
    }

    /** Gently pulls the view toward an enemy that is already close to the crosshair. */
    private fun assist(m: Match, dt: Float) {
        val p = m.player
        val look = direction(p.yaw, p.pitch)
        var best: Vec3? = null
        var bestDot = 0.99f
        for (o in m.actors) {
            if (!o.alive || o.team == p.team) continue
            val point = o.pos + Vec3(0f, o.height * 0.7f, 0f)
            val dot = (point - p.eye).normalized().dot(look)
            if (dot > bestDot && m.visible(p.eye, point)) { best = point - p.eye; bestDot = dot }
        }
        val t = best ?: return
        var dy = atan2(t.x, t.z) - p.yaw
        dy = atan2(sin(dy), kotlin.math.cos(dy))
        val dp = atan2(t.y, sqrt(t.x * t.x + t.z * t.z)) - p.pitch
        p.yaw += dy * (dt * 3f)
        p.pitch += dp * (dt * 2f)
    }

    private fun drawMenu() {
        Matrix.perspectiveM(scene.projection, 0, 45f, aspect, 0.1f, 80f)
        Matrix.setLookAtM(scene.view, 0, 4f, 1.6f, -13.5f, 4f, 1.1f, -18f, 0f, 1f, 0f)
        scene.begin(0x2B3138, 14f, 40f)
        menuMesh?.let { scene.world(it) }
        // Camera looks toward -Z, so screen right is world +X.
        val weapon = menuWeapon ?: prefs.primary
        if (menuView == MenuView.WEAPON) {
            models.showcase(4f, 1.45f, -16f, 1.57f + menuTurn - 0.4f, weapon)
            return
        }
        val x = if (menuView == MenuView.RIGHT) 5.4f else 4f
        val z = -17.4f
        scene.part(null, x, 0.03f, z, 1.5f, 0.06f, 1.5f, 0x20252B)
        models.soldier(x, 0.06f, z, menuTurn, 0f, prefs.agent, null, weapon, 0f, false, false)
    }

    private fun drawMatch(m: Match) {
        if (meshFor !== m.map) { meshFor = m.map; mapMesh = scene.mapMesh(m.map) }
        val p = m.player
        val viewer = if (p.alive) p else m.actors.firstOrNull { it.alive && it.team == p.team } ?: p
        val eye = viewer.eye
        val look = direction(viewer.yaw, viewer.pitch + viewer.kick)
        val zoom = if (viewer.aiming) viewer.current.weapon.zoom else 1f
        val far = floatArrayOf(45f, 70f, 140f)[prefs.quality]
        val fov = Math.toDegrees(2.0 * kotlin.math.atan(0.7 / zoom)).toFloat()
        Matrix.perspectiveM(scene.projection, 0, fov, aspect, 0.08f, far)
        Matrix.setLookAtM(scene.view, 0, eye.x, eye.y, eye.z, eye.x + look.x, eye.y + look.y, eye.z + look.z, 0f, 1f, 0f)
        scene.begin(m.map.sky, far * 0.5f, far)
        scene.world(mapMesh!!)

        val own = prefs.agent
        for (a in m.actors) {
            if (a === viewer) continue
            val friend = a.team == p.team
            val skin = if (friend) own else (own + 1) % Skins.agents.size
            val band = if (friend) 0x3FA7FF else 0xFF4B3E
            models.soldier(a.pos.x, a.pos.y, a.pos.z, a.yaw, a.pitch, skin, band, a.current.weapon,
                a.walk, a.crouching, a.shotTime > 0f, !a.alive)
        }
        m.bombPos?.let { b ->
            scene.part(null, b.x, b.y + 0.12f, b.z, 0.45f, 0.24f, 0.3f, 0x3B4033)
            scene.part(null, b.x, b.y + 0.26f, b.z, 0.08f, 0.05f, 0.08f, if ((m.timer * 2).toInt() % 2 == 0) 0xFF3020 else 0x501008)
        }
        for (g in m.grenades) models.grenade(g.pos.x, g.pos.y, g.pos.z, g.type)
        for (t in m.tracers) {
            for (i in 1..6) {
                val q = t.from + (t.to - t.from) * (i / 7f)
                scene.part(null, q.x, q.y, q.z, 0.035f, 0.035f, 0.035f, 0xFFE08A)
            }
            scene.part(null, t.to.x, t.to.y, t.to.z, 0.1f, 0.1f, 0.1f, 0xFFF2C0)
        }

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        for (b in m.blasts) {
            val s = (1f - b.time) * 4f + 1f
            scene.part(null, b.pos.x, b.pos.y, b.pos.z, s, s, s, 0xFF9B30, (b.time * 2.5f).coerceAtMost(0.8f))
        }
        for (s in m.smokes) {
            val alpha = (s.time / 2f).coerceAtMost(0.97f)
            for (i in 0 until 9) {
                val ox = (i % 3 - 1) * 1.5f
                val oz = (i / 3 - 1) * 1.5f
                scene.part(null, s.pos.x + ox, s.pos.y - 0.1f + (i % 2) * 0.5f, s.pos.z + oz, 2.2f, 2.4f, 2.2f,
                    if (i % 2 == 0) 0xB9BEC4 else 0xA7ADB4, alpha)
            }
        }
        GLES20.glDisable(GLES20.GL_BLEND)

        val scoped = viewer.aiming && viewer.current.weapon.kind == Kind.SNIPER
        if (viewer === p && p.alive && !scoped) drawViewModel(p, own)
    }

    private fun drawViewModel(p: Actor, skin: Int) {
        Matrix.perspectiveM(scene.projection, 0, 60f, aspect, 0.02f, 10f)
        scene.beginViewModel()
        // Camera space looks along -Z; turning 180 degrees lets the model keep pointing along +Z.
        Matrix.setIdentityM(matrix, 0)
        Matrix.rotateM(matrix, 0, 180f, 0f, 1f, 0f)
        val bob = if (abs(p.cmd.forward) + abs(p.cmd.strafe) > 0.1f) sin(p.walk) * 0.012f else 0f
        val drop = if (p.reloading > 0f) -0.16f else 0f
        val x = if (p.aiming) 0f else -0.2f
        val y = (if (p.aiming) -0.17f else -0.22f) + bob + drop
        val z = 0.5f - p.kick * 0.5f
        models.viewModel(matrix, x, y, z, skin, p.current.weapon, p.shotTime > 0f)
    }

    private fun capture(m: Match): Snapshot {
        val p = m.player
        val radar = m.actors.filter { it !== p && it.alive && (it.team == p.team || it.shotTime > 0f) }
            .map { Blip(it.pos.x, it.pos.z, it.team == p.team, false) }.toMutableList()
        val bomb = m.bombPos
        if (bomb != null && (p.team == Team.ATTACK || m.bombPlanted)) radar.add(Blip(bomb.x, bomb.z, true, true))
        val table = m.actors.sortedByDescending { it.kills }.map {
            "${if (it.team == p.team) "+" else "-"}${it.name}\t${it.kills}\t${it.deaths}"
        }
        val g = p.current
        return Snapshot(
            p.health, p.armor, p.money, m.isBomb, g.weapon.title, g.weapon.kind, g.ammo, g.reserve, p.reloading > 0f,
            p.grenades.firstOrNull(), p.aiming, p.alive, m.phase, m.timer,
            m.score(p.team), m.score(p.team.other), m.message,
            m.canPlant(p), m.canDefuse(p), maxOf(m.plantProgress, m.defuseProgress), m.carrier === p,
            m.hitMarker > 0f, m.hurt, p.flash, p.kick, radar, p.yaw, p.pos.x, p.pos.z,
            m.feed.map { FeedLine("${it.killer}  ${it.weapon}${if (it.head) " в голову" else ""}  ${it.victim}", it.killer == p.name) },
            table, fps
        )
    }
}
