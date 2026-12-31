package com.blockshoot.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/**
 * On-screen buttons. x and y are fractions of the screen, size is a fraction of its height.
 * The default layout follows the usual mobile tactical shooter arrangement.
 */
enum class Control(val title: String, val x: Float, val y: Float, val size: Float) {
    STICK("Движение", 0.15f, 0.72f, 0.34f),
    FIRE("Огонь", 0.86f, 0.66f, 0.19f),
    FIRE_LEFT("Огонь слева", 0.08f, 0.33f, 0.13f),
    AIM("Прицел", 0.93f, 0.42f, 0.13f),
    JUMP("Прыжок", 0.95f, 0.84f, 0.13f),
    CROUCH("Присед", 0.83f, 0.89f, 0.12f),
    RELOAD("Перезарядка", 0.72f, 0.86f, 0.12f),
    SWAP("Оружие", 0.57f, 0.9f, 0.12f),
    GRENADE("Граната", 0.43f, 0.9f, 0.12f),
    USE("Действие", 0.68f, 0.55f, 0.14f),
    BUY("Магазин", 0.3f, 0.09f, 0.11f),
    PAUSE("Пауза", 0.96f, 0.08f, 0.09f);

    fun center(prefs: Prefs, w: Int, h: Int) =
        floatArrayOf(prefs.float("x_$name", x) * w, prefs.float("y_$name", y) * h)

    fun radius(prefs: Prefs, h: Int) = prefs.float("s_$name", size) * h / 2f
    fun alpha(prefs: Prefs) = prefs.float("a_$name", 0.55f)

    fun reset(prefs: Prefs) = listOf("x_", "y_", "s_", "a_").forEach { prefs.remove(it + name) }

    /** Draws the button with a simple line icon. */
    fun draw(canvas: Canvas, paint: Paint, cx: Float, cy: Float, r: Float, alpha: Float, pressed: Boolean) {
        paint.style = Paint.Style.FILL
        paint.color = 0x000000
        paint.alpha = ((if (pressed) alpha + 0.25f else alpha * 0.6f).coerceAtMost(1f) * 255).toInt()
        canvas.drawCircle(cx, cy, r, paint)
        paint.color = 0xFFFFFF
        paint.alpha = (alpha.coerceAtLeast(0.15f) * 255).toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.09f
        canvas.drawCircle(cx, cy, r, paint)
        val u = r * 0.5f
        fun line(x0: Float, y0: Float, x1: Float, y1: Float) = canvas.drawLine(cx + x0 * u, cy + y0 * u, cx + x1 * u, cy + y1 * u, paint)
        when (this) {
            STICK -> {}
            FIRE, FIRE_LEFT -> {
                // Bullet.
                val path = Path()
                path.moveTo(cx - u * 0.35f, cy + u * 0.8f)
                path.lineTo(cx - u * 0.35f, cy - u * 0.2f)
                path.quadTo(cx - u * 0.3f, cy - u * 0.8f, cx, cy - u)
                path.quadTo(cx + u * 0.3f, cy - u * 0.8f, cx + u * 0.35f, cy - u * 0.2f)
                path.lineTo(cx + u * 0.35f, cy + u * 0.8f)
                path.close()
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }
            AIM -> {
                canvas.drawCircle(cx, cy, u * 0.6f, paint)
                line(-1f, 0f, -0.3f, 0f); line(0.3f, 0f, 1f, 0f); line(0f, -1f, 0f, -0.3f); line(0f, 0.3f, 0f, 1f)
            }
            JUMP -> { line(-0.7f, 0f, 0f, -0.7f); line(0f, -0.7f, 0.7f, 0f); line(0f, -0.7f, 0f, 0.8f) }
            CROUCH -> { line(-0.7f, 0f, 0f, 0.7f); line(0f, 0.7f, 0.7f, 0f); line(0f, 0.7f, 0f, -0.8f) }
            RELOAD -> {
                canvas.drawArc(RectF(cx - u * 0.75f, cy - u * 0.75f, cx + u * 0.75f, cy + u * 0.75f), -30f, 300f, false, paint)
                val a = Math.toRadians(-30.0)
                val x = cos(a).toFloat() * 0.75f
                val y = sin(a).toFloat() * 0.75f
                line(x, y, x + 0.3f, y - 0.25f); line(x, y, x - 0.3f, y - 0.2f)
            }
            SWAP -> { line(-0.8f, -0.35f, 0.8f, -0.35f); line(0.8f, -0.35f, 0.4f, -0.7f); line(0.8f, 0.35f, -0.8f, 0.35f); line(-0.8f, 0.35f, -0.4f, 0.7f) }
            GRENADE -> { canvas.drawCircle(cx, cy + u * 0.2f, u * 0.55f, paint); line(0f, -0.4f, 0f, -0.8f); line(0f, -0.8f, 0.6f, -0.6f) }
            USE -> {
                paint.style = Paint.Style.FILL
                canvas.drawRect(cx - u * 0.55f, cy - u * 0.55f, cx + u * 0.55f, cy + u * 0.55f, paint)
            }
            BUY -> {
                canvas.drawRect(cx - u * 0.7f, cy - u * 0.3f, cx + u * 0.7f, cy + u * 0.75f, paint)
                canvas.drawArc(RectF(cx - u * 0.35f, cy - u * 0.8f, cx + u * 0.35f, cy + u * 0.2f), 180f, 180f, false, paint)
            }
            PAUSE -> { line(-0.35f, -0.7f, -0.35f, 0.7f); line(0.35f, -0.7f, 0.35f, 0.7f) }
        }
    }
}
