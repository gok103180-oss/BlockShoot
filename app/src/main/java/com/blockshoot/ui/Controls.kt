package com.blockshoot.ui

import android.graphics.Bitmap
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
    STICK("Движение", 0.14f, 0.71f, 0.34f),
    FIRE("Огонь", 0.855f, 0.64f, 0.19f),
    FIRE_LEFT("Огонь слева", 0.065f, 0.40f, 0.13f),
    AIM("Прицел", 0.945f, 0.45f, 0.13f),
    JUMP("Прыжок", 0.945f, 0.76f, 0.135f),
    CROUCH("Присед", 0.90f, 0.91f, 0.12f),
    RELOAD("Перезарядка", 0.775f, 0.86f, 0.12f),
    SLOT_PRIMARY("Основное оружие", 0.37f, 0.905f, 0.14f),
    SLOT_PISTOL("Пистолет", 0.475f, 0.905f, 0.14f),
    SLOT_KNIFE("Нож", 0.58f, 0.905f, 0.14f),
    GRENADE("Граната", 0.675f, 0.905f, 0.14f),
    USE("Действие", 0.69f, 0.55f, 0.14f),
    BUY("Выбор оружия", 0.30f, 0.085f, 0.11f),
    PAUSE("Пауза", 0.965f, 0.08f, 0.09f);

    val isSlot get() = this == SLOT_PRIMARY || this == SLOT_PISTOL || this == SLOT_KNIFE || this == GRENADE

    fun contains(x: Float, y: Float, cx: Float, cy: Float, r: Float): Boolean {
        if (isSlot) return kotlin.math.abs(x - cx) <= r * 1.3f && kotlin.math.abs(y - cy) <= r
        val k = if (this == STICK) 1.3f else 1.1f
        return (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r * k * k
    }

    fun center(prefs: Prefs, w: Int, h: Int) =
        floatArrayOf(prefs.float("x_$name", x) * w, prefs.float("y_$name", y) * h)

    fun radius(prefs: Prefs, h: Int) = prefs.float("s_$name", size) * h / 2f
    fun alpha(prefs: Prefs) = prefs.float("a_$name", 0.55f)

    fun reset(prefs: Prefs) = listOf("x_", "y_", "s_", "a_").forEach { prefs.remove(it + name) }

    /** Draws the button with a simple line icon. */
    fun draw(canvas: Canvas, paint: Paint, cx: Float, cy: Float, r: Float, alpha: Float, pressed: Boolean, icon: Bitmap? = null) {
        if (isSlot) {
            val rect = RectF(cx - r * 1.3f, cy - r * 0.85f, cx + r * 1.3f, cy + r * 0.85f)
            paint.style = Paint.Style.FILL
            paint.color = 0x000000
            paint.alpha = (alpha * 200).toInt()
            canvas.drawRoundRect(rect, r * 0.18f, r * 0.18f, paint)
            if (pressed) {
                paint.color = 0xFFF2A33A.toInt()
                canvas.drawRect(rect.left + r * 0.2f, rect.bottom - r * 0.12f, rect.right - r * 0.2f, rect.bottom, paint)
            }
            paint.alpha = 255
            paint.color = -1
            if (icon != null) canvas.drawBitmap(icon, null, RectF(cx - r * 1.2f, cy - r * 0.6f, cx + r * 1.2f, cy + r * 0.6f), paint)
            return
        }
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
            SLOT_PRIMARY, SLOT_PISTOL, SLOT_KNIFE, GRENADE -> {}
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
