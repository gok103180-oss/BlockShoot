package com.blockshoot.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

/** Drag buttons to move them; the toolbar in MainActivity changes size and opacity. */
@SuppressLint("ViewConstructor")
class LayoutEditor(context: Context, private val prefs: Prefs) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var selected = Control.FIRE
        private set

    fun resize(factor: Float) {
        prefs.set("s_${selected.name}", (prefs.float("s_${selected.name}", selected.size) * factor).coerceIn(0.06f, 0.5f))
        invalidate()
    }

    fun fade(delta: Float) {
        prefs.set("a_${selected.name}", (selected.alpha(prefs) + delta).coerceIn(0.1f, 1f))
        invalidate()
    }

    fun resetAll() {
        Control.values().forEach { it.reset(prefs) }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF2B3138.toInt())
        for (c in Control.values()) {
            val at = c.center(prefs, width, height)
            val r = c.radius(prefs, height)
            val sample = when (c) { Control.SLOT_PRIMARY -> "AK47"; Control.SLOT_PISTOL -> "M1911"; Control.SLOT_KNIFE -> prefs.knife.name; Control.GRENADE -> "FRAG"; else -> null }
            c.draw(canvas, paint, at[0], at[1], r, c.alpha(prefs), c == selected, sample?.let { Icons.get(context, it) })
            if (c == selected) {
                paint.style = Paint.Style.STROKE
                paint.color = 0xFFF2A33A.toInt()
                paint.strokeWidth = height * 0.008f
                canvas.drawCircle(at[0], at[1], r * 1.12f, paint)
                paint.style = Paint.Style.FILL
                paint.textSize = height * 0.04f
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(c.title, at[0].coerceIn(height * 0.2f, width - height * 0.2f),
                    (at[1] - r * 1.3f).coerceAtLeast(height * 0.2f), paint)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val hit = Control.values().minByOrNull {
                val at = it.center(prefs, width, height)
                (x - at[0]) * (x - at[0]) + (y - at[1]) * (y - at[1]) - it.radius(prefs, height) * it.radius(prefs, height)
            } ?: return true
            val at = hit.center(prefs, width, height)
            val r = hit.radius(prefs, height)
            if ((x - at[0]) * (x - at[0]) + (y - at[1]) * (y - at[1]) <= r * r * 1.5f) selected = hit
        } else if (event.actionMasked == MotionEvent.ACTION_MOVE) {
            prefs.set("x_${selected.name}", (x / width).coerceIn(0.03f, 0.97f))
            prefs.set("y_${selected.name}", (y / height).coerceIn(0.05f, 0.95f))
        }
        invalidate()
        return true
    }
}
