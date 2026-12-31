package com.blockshoot.core

enum class Kind { KNIFE, PISTOL, SMG, SHOTGUN, RIFLE, SNIPER, MG }

enum class Weapon(
    val title: String,
    val kind: Kind,
    val price: Int,
    val damage: Int,
    val delay: Float,
    val magazine: Int,
    val reserve: Int,
    val reload: Float,
    val spread: Float,
    val recoil: Float,
    val auto: Boolean,
    val speed: Float,
    val zoom: Float,
    val pellets: Int = 1
) {
    KNIFE("Нож", Kind.KNIFE, 0, 45, 0.55f, 0, 0, 0f, 0f, 0f, true, 5.4f, 1f),
    GLOCK("Glock", Kind.PISTOL, 200, 26, 0.16f, 20, 100, 2.0f, 0.018f, 0.012f, false, 5.0f, 1.2f),
    USP("USP", Kind.PISTOL, 300, 32, 0.18f, 12, 60, 2.1f, 0.012f, 0.014f, false, 5.0f, 1.2f),
    DEAGLE("Deagle", Kind.PISTOL, 700, 55, 0.32f, 7, 35, 2.2f, 0.014f, 0.045f, false, 4.7f, 1.2f),
    UZI("UZI", Kind.SMG, 1100, 22, 0.075f, 32, 96, 2.2f, 0.032f, 0.010f, true, 5.0f, 1.2f),
    MP5("MP5", Kind.SMG, 1500, 27, 0.085f, 30, 120, 2.4f, 0.022f, 0.010f, true, 4.9f, 1.3f),
    P90("P90", Kind.SMG, 2350, 24, 0.07f, 50, 100, 3.0f, 0.026f, 0.009f, true, 4.8f, 1.3f),
    NOVA("Nova", Kind.SHOTGUN, 1050, 20, 0.9f, 8, 32, 3.0f, 0.07f, 0.05f, false, 4.6f, 1.1f, 8),
    XM("XM1014", Kind.SHOTGUN, 2000, 17, 0.35f, 7, 32, 3.2f, 0.075f, 0.035f, true, 4.5f, 1.1f, 8),
    AK("AK-47", Kind.RIFLE, 2700, 36, 0.1f, 30, 90, 2.5f, 0.014f, 0.017f, true, 4.5f, 1.4f),
    M4("M4A4", Kind.RIFLE, 3100, 32, 0.09f, 30, 90, 2.9f, 0.012f, 0.013f, true, 4.6f, 1.4f),
    AUG("AUG", Kind.RIFLE, 3300, 30, 0.095f, 30, 90, 3.0f, 0.010f, 0.012f, true, 4.4f, 2.0f),
    SCOUT("Scout", Kind.SNIPER, 1700, 75, 1.2f, 10, 40, 2.6f, 0.05f, 0.04f, false, 5.0f, 3.5f),
    AWP("AWP", Kind.SNIPER, 4750, 115, 1.45f, 5, 30, 3.4f, 0.09f, 0.06f, false, 4.0f, 4.5f),
    M249("M249", Kind.MG, 5200, 32, 0.08f, 100, 200, 5.2f, 0.03f, 0.014f, true, 3.9f, 1.3f);

    val isPrimary get() = kind != Kind.KNIFE && kind != Kind.PISTOL
}

enum class Grenade(val title: String, val price: Int) { FRAG("Осколочная", 300), SMOKE("Дым", 300), FLASH("Флешка", 200) }

class Gun(val weapon: Weapon) {
    var ammo = weapon.magazine
    var reserve = weapon.reserve
}
