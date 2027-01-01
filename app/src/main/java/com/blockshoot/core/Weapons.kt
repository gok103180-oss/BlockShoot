package com.blockshoot.core

enum class Kind { KNIFE, PISTOL, SMG, SHOTGUN, RIFLE, SNIPER, MG }

enum class Weapon(
    val title: String,
    val kind: Kind,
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
    KNIFE("Нож", Kind.KNIFE, 45, 0.55f, 0, 0, 0f, 0f, 0f, true, 5.4f, 1f),
    M1911("M1911", Kind.PISTOL, 38, 0.17f, 8, 48, 1.9f, 0.012f, 0.016f, false, 5.0f, 1.2f),
    TEC9("Tec-9", Kind.PISTOL, 27, 0.13f, 24, 96, 2.3f, 0.022f, 0.012f, false, 5.0f, 1.2f),
    MAC10("MAC-10", Kind.SMG, 23, 0.07f, 30, 120, 2.3f, 0.032f, 0.010f, true, 5.0f, 1.2f),
    MP5("MP5", Kind.SMG, 27, 0.085f, 30, 120, 2.4f, 0.022f, 0.010f, true, 4.9f, 1.3f),
    M870("M870", Kind.SHOTGUN, 20, 0.9f, 8, 32, 3.0f, 0.07f, 0.05f, false, 4.6f, 1.1f, 8),
    SG12("Сайга-12", Kind.SHOTGUN, 17, 0.35f, 8, 32, 3.2f, 0.075f, 0.035f, true, 4.5f, 1.1f, 8),
    AK47("AK-47", Kind.RIFLE, 36, 0.1f, 30, 90, 2.5f, 0.014f, 0.017f, true, 4.5f, 1.4f),
    KR12("AK тактический", Kind.RIFLE, 34, 0.095f, 30, 90, 2.6f, 0.012f, 0.015f, true, 4.5f, 1.6f),
    M4("M4A1", Kind.RIFLE, 32, 0.09f, 30, 90, 2.9f, 0.012f, 0.013f, true, 4.6f, 1.4f),
    M14("M14", Kind.RIFLE, 45, 0.16f, 20, 80, 2.8f, 0.011f, 0.026f, false, 4.3f, 1.6f),
    RPK("РПК", Kind.MG, 34, 0.095f, 75, 150, 4.6f, 0.026f, 0.015f, true, 4.0f, 1.3f),
    M40("M40", Kind.SNIPER, 115, 1.45f, 5, 30, 3.4f, 0.09f, 0.06f, false, 4.0f, 4.5f),
    DMR("M14 с прицелом", Kind.SNIPER, 70, 0.45f, 10, 40, 2.9f, 0.05f, 0.035f, false, 4.4f, 3.0f);

    val isPrimary get() = kind != Kind.KNIFE && kind != Kind.PISTOL
}

enum class Grenade(val title: String) { FRAG("Осколочная"), SMOKE("Дым"), FLASH("Флешка") }

/** One combat knife in four finishes. */
enum class Knife(val title: String) { STEEL("Сталь"), BLACK("Чёрный"), GOLD("Золото"), CRIMSON("Кровавый") }

class Gun(val weapon: Weapon) {
    var ammo = weapon.magazine
    var reserve = weapon.reserve
}
