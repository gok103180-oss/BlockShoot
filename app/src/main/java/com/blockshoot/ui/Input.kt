package com.blockshoot.ui

/** Shared between the touch thread and the game thread. */
class Input {
    @Volatile var moveX = 0f
    @Volatile var moveY = 0f
    @Volatile var fire = false
    @Volatile var aim = false
    @Volatile var jump = false
    @Volatile var crouch = false
    @Volatile var use = false
    private var lookX = 0f
    private var lookY = 0f

    @Synchronized fun look(dx: Float, dy: Float) { lookX += dx; lookY += dy }

    /** Returns the accumulated look delta in radians and clears it. */
    @Synchronized fun takeLook(): Pair<Float, Float> {
        val r = lookX to lookY
        lookX = 0f
        lookY = 0f
        return r
    }

    fun clear() {
        moveX = 0f; moveY = 0f
        fire = false; aim = false; jump = false; use = false; crouch = false
        takeLook()
    }
}
