package com.blockshoot.ui

import android.content.Context
import com.blockshoot.core.Knife
import com.blockshoot.core.Maps
import com.blockshoot.core.Mode
import com.blockshoot.core.Team
import com.blockshoot.core.Weapon

/** Everything the player can change, persisted between launches. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("blockshoot", Context.MODE_PRIVATE)

    fun float(key: String, default: Float) = store.getFloat(key, default)
    fun set(key: String, value: Float) = store.edit().putFloat(key, value).apply()
    fun int(key: String, default: Int) = store.getInt(key, default)
    fun set(key: String, value: Int) = store.edit().putInt(key, value).apply()
    fun bool(key: String, default: Boolean) = store.getBoolean(key, default)
    fun set(key: String, value: Boolean) = store.edit().putBoolean(key, value).apply()
    fun remove(key: String) = store.edit().remove(key).apply()

    val sensitivity get() = float("sensitivity", 1f)
    val adsSensitivity get() = float("adsSensitivity", 0.6f)
    val gyro get() = bool("gyro", false)
    val gyroSensitivity get() = float("gyroSensitivity", 1f)
    val autoFire get() = bool("autoFire", false)
    val aimAssist get() = bool("aimAssist", true)
    val crosshairColor get() = int("crosshairColor", 0)
    val crosshairSize get() = float("crosshairSize", 1f)
    val quality get() = int("quality", 2)
    val showFps get() = bool("showFps", false)
    val volume get() = float("volume", 0.7f)

    val knife get() = Knife.values()[int("finish", 0)]
    val agent get() = int("agent", 0)
    val mode get() = Mode.values()[int("mode", 0)]
    val map get() = Maps.names[int("map", 0)]
    val difficulty get() = int("difficulty", 1)
    val teamSize get() = int("teamSize", 2)
    val side get() = Team.values()[int("side", 0)]
    val primary get() = Weapon.values()[int("gun1", Weapon.AK47.ordinal)]
    val secondary get() = Weapon.values()[int("gun2", Weapon.M1911.ordinal)]
}
