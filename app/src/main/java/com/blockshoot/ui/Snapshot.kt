package com.blockshoot.ui

import com.blockshoot.core.Grenade
import com.blockshoot.core.Kind
import com.blockshoot.core.Phase
import com.blockshoot.core.Weapon

class Blip(val x: Float, val z: Float, val friend: Boolean, val bomb: Boolean)
class FeedLine(val text: String, val mine: Boolean)

/** Immutable copy of what the HUD shows, produced by the game thread every frame. */
class Snapshot(
    val health: Int, val armor: Int, val primary: Weapon?, val secondary: Weapon?, val canChoose: Boolean,
    val weapon: String, val kind: Kind, val ammo: Int, val reserve: Int, val reloading: Boolean,
    val grenade: Grenade?, val aiming: Boolean, val alive: Boolean,
    val phase: Phase, val timer: Float, val ours: Int, val theirs: Int, val message: String,
    val canPlant: Boolean, val canDefuse: Boolean, val progress: Float, val carrying: Boolean,
    val hitMarker: Boolean, val hurt: Float, val flash: Float, val kick: Float,
    val radar: List<Blip>, val yaw: Float, val x: Float, val z: Float,
    val feed: List<FeedLine>, val table: List<String>, val fps: Int
)
