package com.blockshoot.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.blockshoot.core.Kind
import com.blockshoot.core.Phase
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Draws the in-match HUD and turns multi-touch into [Input]. */
@SuppressLint("ViewConstructor")
class HudView(
    context: Context,
    private val prefs: Prefs,
    private val input: Input,
    private val game: GameRenderer,
    private val onBuy: () -> Unit,
    private val onPause: () -> Unit,
    private val onEnd: () -> Unit
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val owners = HashMap<Int, Control?>()
    private val lastX = HashMap<Int, Float>()
    private val lastY = HashMap<Int, Float>()
    private var stickX = 0f
    private var stickY = 0f
    private var ended = false

    override fun onDraw(canvas: Canvas) {
        postInvalidateOnAnimation()
        val s = game.snapshot ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val u = h / 100f

        if (s.hurt > 0f) fill(canvas, 0xC0201A, s.hurt * 0.6f)
        if (s.aiming && s.kind == Kind.SNIPER) scope(canvas, w, h)
        else if (s.alive) crosshair(canvas, w / 2, h / 2, u, s)
        if (s.hitMarker) {
            paint.color = 0xFFFFFFFF.toInt()
            paint.strokeWidth = u * 0.5f
            for (dx in intArrayOf(-1, 1)) for (dy in intArrayOf(-1, 1))
                canvas.drawLine(w / 2 + dx * u * 2, h / 2 + dy * u * 2, w / 2 + dx * u * 4, h / 2 + dy * u * 4, paint)
        }

        radar(canvas, s, u)
        text(canvas, s.ours.toString(), w / 2 - u * 14, u * 7, u * 6, 0xFF3FA7FF.toInt(), Paint.Align.CENTER)
        text(canvas, s.theirs.toString(), w / 2 + u * 14, u * 7, u * 6, 0xFFFF6B5E.toInt(), Paint.Align.CENTER)
        val seconds = s.timer.toInt().coerceAtLeast(0)
        val red = s.phase == Phase.PLANTED
        text(canvas, "%d:%02d".format(seconds / 60, seconds % 60), w / 2, u * 7, u * 6,
            if (red) 0xFFFF4030.toInt() else -1, Paint.Align.CENTER)
        if (s.message.isNotEmpty()) text(canvas, s.message, w / 2, u * 18, u * 5.5f, -1, Paint.Align.CENTER)

        var fy = u * 20
        for (line in s.feed.takeLast(4)) {
            text(canvas, line.text, w - u * 3, fy, u * 3.4f, if (line.mine) 0xFFFFD34D.toInt() else -1, Paint.Align.RIGHT)
            fy += u * 4.6f
        }

        bar(canvas, u * 4, h - u * 6, u * 24, s.health / 100f, if (s.health < 30) 0xFFFF5040.toInt() else -1, "${s.health}", u)
        bar(canvas, u * 31, h - u * 6, u * 24, s.armor / 100f, 0xFF7FB8FF.toInt(), "${s.armor}", u)
        val ammo = if (s.kind == Kind.KNIFE) "" else if (s.reloading) "перезарядка" else "${s.ammo} / ${s.reserve}"
        val slot = Control.SLOT_KNIFE.center(prefs, width, height)
        text(canvas, ammo, w / 2, slot[1] - u * 9, u * 5, -1, Paint.Align.CENTER)
        text(canvas, s.weapon, w / 2, slot[1] - u * 15, u * 3f, -1, Paint.Align.CENTER)
        if (prefs.showFps) text(canvas, "${s.fps} FPS", w - u * 14, u * 8, u * 3, -1, Paint.Align.RIGHT)
        if (s.carrying) text(canvas, "Бомба у вас", u * 33, u * 13, u * 3.2f, 0xFFFFB040.toInt(), Paint.Align.LEFT)
        if (s.progress > 0f) {
            paint.style = Paint.Style.FILL
            paint.color = 0x88000000.toInt()
            canvas.drawRect(w * 0.35f, h * 0.66f, w * 0.65f, h * 0.69f, paint)
            paint.color = 0xFFF2A33A.toInt()
            canvas.drawRect(w * 0.35f, h * 0.66f, w * (0.35f + 0.3f * s.progress.coerceAtMost(1f)), h * 0.69f, paint)
        }

        for (c in Control.values()) {
            if (!shown(c, s)) continue
            val at = c.center(prefs, width, height)
            val r = c.radius(prefs, height)
            val pressed = owners.containsValue(c) || (c == Control.AIM && input.aim) || (c == Control.CROUCH && input.crouch) ||
                (c == Control.SLOT_PRIMARY && s.primary != null && s.kind == s.primary.kind) ||
                (c == Control.SLOT_PISTOL && s.kind == Kind.PISTOL) || (c == Control.SLOT_KNIFE && s.kind == Kind.KNIFE)
            val icon = when (c) {
                Control.SLOT_PRIMARY -> s.primary?.name
                Control.SLOT_PISTOL -> s.secondary?.name
                Control.SLOT_KNIFE -> prefs.knife.name
                Control.GRENADE -> s.grenade?.name
                else -> null
            }
            c.draw(canvas, paint, at[0], at[1], r, c.alpha(prefs), pressed, icon?.let { Icons.get(context, it) })
            if (c == Control.STICK) {
                paint.style = Paint.Style.FILL
                paint.color = -1
                paint.alpha = 150
                canvas.drawCircle(at[0] + stickX * r, at[1] - stickY * r, r * 0.38f, paint)
            }
        }

        if (s.flash > 0f) fill(canvas, 0xFFFFFF, s.flash.coerceAtMost(1f))
        if (!s.alive && s.phase != Phase.MATCH_END) text(canvas, "Вы убиты", w / 2, h * 0.32f, u * 6, -1, Paint.Align.CENTER)
        if (s.phase == Phase.MATCH_END) scoreboard(canvas, s, u)
    }

    private fun shown(c: Control, s: Snapshot) = when (c) {
        Control.PAUSE -> true
        Control.USE -> s.alive && (s.canPlant || s.canDefuse)
        Control.BUY -> s.canChoose
        Control.SLOT_PRIMARY -> s.alive && s.primary != null
        Control.SLOT_PISTOL -> s.alive && s.secondary != null
        Control.GRENADE -> s.alive && s.grenade != null
        else -> s.alive
    }

    private fun fill(canvas: Canvas, rgb: Int, alpha: Float) {
        paint.style = Paint.Style.FILL
        paint.color = rgb
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textSize = size
        paint.typeface = bold
        paint.textAlign = align
        paint.setShadowLayer(size * 0.12f, 0f, size * 0.06f, 0xCC000000.toInt())
        canvas.drawText(value, x, y, paint)
        paint.clearShadowLayer()
    }

    private fun crosshair(canvas: Canvas, x: Float, y: Float, u: Float, s: Snapshot) {
        paint.style = Paint.Style.STROKE
        paint.color = CROSSHAIR_COLORS[prefs.crosshairColor]
        paint.strokeWidth = u * 0.4f
        val size = u * 2.4f * prefs.crosshairSize
        val gap = u * 1.2f + s.kick * u * 30f
        canvas.drawLine(x - gap - size, y, x - gap, y, paint)
        canvas.drawLine(x + gap, y, x + gap + size, y, paint)
        canvas.drawLine(x, y - gap - size, x, y - gap, paint)
        canvas.drawLine(x, y + gap, x, y + gap + size, paint)
    }

    private fun bar(canvas: Canvas, x: Float, y: Float, w: Float, value: Float, color: Int, label: String, u: Float) {
        paint.style = Paint.Style.FILL
        paint.color = 0x88000000.toInt()
        canvas.drawRect(x, y, x + w, y + u * 4, paint)
        paint.color = color
        canvas.drawRect(x, y + u * 3.3f, x + w * value.coerceIn(0f, 1f), y + u * 4, paint)
        text(canvas, label, x + u, y + u * 3f, u * 3.2f, color, Paint.Align.LEFT)
    }

    private fun scope(canvas: Canvas, w: Float, h: Float) {
        // A thick ring blacks out everything outside the lens.
        val r = h * 0.47f
        val thick = sqrt(w * w + h * h)
        paint.style = Paint.Style.STROKE
        paint.color = 0xFF000000.toInt()
        paint.strokeWidth = thick
        canvas.drawCircle(w / 2, h / 2, r + thick / 2, paint)
        paint.strokeWidth = h * 0.004f
        canvas.drawLine(w / 2 - r, h / 2, w / 2 + r, h / 2, paint)
        canvas.drawLine(w / 2, h / 2 - r, w / 2, h / 2 + r, paint)
    }

    private fun radar(canvas: Canvas, s: Snapshot, u: Float) {
        val r = u * 14
        val cx = r + u * 2
        val cy = r + u * 2
        paint.style = Paint.Style.FILL
        paint.color = 0x77000000
        canvas.drawCircle(cx, cy, r, paint)
        paint.color = -1
        canvas.drawCircle(cx, cy, u, paint)
        for (b in s.radar) {
            // Rotate so that the view direction points up.
            val dx = b.x - s.x
            val dz = b.z - s.z
            val forward = dx * sin(s.yaw) + dz * cos(s.yaw)
            val right = -dx * cos(s.yaw) + dz * sin(s.yaw)
            var px = right * r / 30f
            var py = -forward * r / 30f
            val d = sqrt(px * px + py * py)
            if (d > r - u) { px *= (r - u) / d; py *= (r - u) / d }
            paint.color = if (b.bomb) 0xFFFFB040.toInt() else if (b.friend) 0xFF3FA7FF.toInt() else 0xFFFF4B3E.toInt()
            canvas.drawCircle(cx + px, cy + py, u * 1.1f, paint)
        }
    }

    private fun scoreboard(canvas: Canvas, s: Snapshot, u: Float) {
        fill(canvas, 0x101418, 0.9f)
        val w = width.toFloat()
        text(canvas, "${s.message}  ${s.ours}:${s.theirs}", w / 2, u * 12, u * 7, -1, Paint.Align.CENTER)
        var y = u * 23
        text(canvas, "Убийства", w * 0.6f, y, u * 3.2f, 0xFF9AA4AE.toInt(), Paint.Align.RIGHT)
        text(canvas, "Смерти", w * 0.72f, y, u * 3.2f, 0xFF9AA4AE.toInt(), Paint.Align.RIGHT)
        for (row in s.table) {
            y += u * 5.6f
            val parts = row.split('\t')
            val color = if (parts[0].startsWith("+")) 0xFF3FA7FF.toInt() else 0xFFFF6B5E.toInt()
            text(canvas, parts[0].substring(1), w * 0.3f, y, u * 4, color, Paint.Align.LEFT)
            text(canvas, parts[1], w * 0.6f, y, u * 4, -1, Paint.Align.RIGHT)
            text(canvas, parts[2], w * 0.72f, y, u * 4, -1, Paint.Align.RIGHT)
        }
        text(canvas, "Коснитесь, чтобы выйти в меню", w / 2, height - u * 4, u * 3.6f, -1, Paint.Align.CENTER)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val s = game.snapshot ?: return true
        val index = event.actionIndex
        val id = event.getPointerId(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (s.phase == Phase.MATCH_END) {
                    if (!ended) { ended = true; onEnd() }
                    return true
                }
                val x = event.getX(index)
                val y = event.getY(index)
                val control = Control.values().firstOrNull {
                    val at = it.center(prefs, width, height)
                    shown(it, s) && it.contains(x, y, at[0], at[1], it.radius(prefs, height))
                }
                owners[id] = control
                lastX[id] = x
                lastY[id] = y
                press(control, x, y)
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) {
                val p = event.getPointerId(i)
                if (!owners.containsKey(p)) continue
                val x = event.getX(i)
                val y = event.getY(i)
                val control = owners[p]
                if (control == Control.STICK) stick(x, y)
                // Empty space and fire buttons both turn the camera.
                else if (control == null || control == Control.FIRE || control == Control.FIRE_LEFT) {
                    val sens = prefs.sensitivity * (if (s.aiming) prefs.adsSensitivity / (if (s.kind == Kind.SNIPER) 2f else 1f) else 1f)
                    val k = 3.2f * sens / height
                    input.look(-(x - (lastX[p] ?: x)) * k, -(y - (lastY[p] ?: y)) * k)
                }
                lastX[p] = x
                lastY[p] = y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> release(id)
            MotionEvent.ACTION_CANCEL -> for (p in owners.keys.toList()) release(p)
        }
        return true
    }

    private fun press(c: Control?, x: Float, y: Float) {
        when (c) {
            Control.STICK -> stick(x, y)
            Control.FIRE, Control.FIRE_LEFT -> input.fire = true
            Control.AIM -> input.aim = !input.aim
            Control.JUMP -> input.jump = true
            Control.CROUCH -> input.crouch = !input.crouch
            Control.RELOAD -> game.act { it.player.startReload() }
            Control.SLOT_PRIMARY -> { input.aim = false; game.act { m -> m.player.primary?.let { m.player.select(it) } } }
            Control.SLOT_PISTOL -> { input.aim = false; game.act { m -> m.player.secondary?.let { m.player.select(it) } } }
            Control.SLOT_KNIFE -> { input.aim = false; game.act { it.player.select(it.player.knife) } }
            Control.GRENADE -> game.act { it.throwGrenade(it.player) }
            Control.USE -> input.use = true
            Control.BUY -> onBuy()
            Control.PAUSE -> onPause()
            null -> {}
        }
    }

    private fun stick(x: Float, y: Float) {
        val at = Control.STICK.center(prefs, width, height)
        val r = Control.STICK.radius(prefs, height)
        var dx = (x - at[0]) / r
        var dy = (at[1] - y) / r
        val len = sqrt(dx * dx + dy * dy)
        if (len > 1f) { dx /= len; dy /= len }
        stickX = dx
        stickY = dy
        input.moveX = dx
        input.moveY = dy
    }

    private fun release(id: Int) {
        val control = owners.remove(id)
        when (control) {
            Control.STICK -> { stickX = 0f; stickY = 0f; input.moveX = 0f; input.moveY = 0f }
            Control.FIRE, Control.FIRE_LEFT -> input.fire = owners.containsValue(Control.FIRE) || owners.containsValue(Control.FIRE_LEFT)
            Control.JUMP -> input.jump = false
            Control.USE -> input.use = false
            else -> {}
        }
    }

    /** Forgets held fingers, used when a dialog covers the match. */
    fun releaseAll() {
        for (p in owners.keys.toList()) release(p)
        input.fire = false
        input.use = false
    }

    companion object {
        val CROSSHAIR_COLORS = intArrayOf(0xFF4CFF6A.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFE14D.toInt(), 0xFF4DE1FF.toInt(), 0xFFFF4D5E.toInt())
    }
}
