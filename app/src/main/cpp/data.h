#pragma once
#include <cstdlib>
#include <fstream>
#include <set>
#include <sstream>
#include <string>
#include <vector>
#include "gfx.h"

enum Kind { KNIFE, PISTOL, SMG, SHOTGUN, RIFLE, SNIPER, MG };

struct Weapon {
    const char *id, *title, *model;
    Kind kind;
    int damage;
    float delay;
    int magazine, reserve;
    float reload, spread, recoil;
    bool autoFire;
    float speed, zoom;
    int pellets;
    int sound;
};

inline const Weapon WEAPONS[] = {
    {"knife", "Нож", "STEEL", KNIFE, 45, .55f, 0, 0, 0, 0, 0, true, 5.4f, 1, 1, SND_KNIFE},
    {"m1911", "M1911", "M1911", PISTOL, 38, .17f, 8, 48, 1.9f, .012f, .016f, false, 5, 1.2f, 1, SND_SHOT_PISTOL},
    {"tec9", "Tec-9", "TEC9", PISTOL, 27, .13f, 24, 96, 2.3f, .022f, .012f, false, 5, 1.2f, 1, SND_SHOT_PISTOL},
    {"heavy", "Тяжёлый .50", "M1911", PISTOL, 64, .36f, 7, 35, 2.2f, .01f, .05f, false, 4.8f, 1.2f, 1, SND_SHOT_SHOTGUN},
    {"mac10", "MAC-10", "MAC10", SMG, 23, .07f, 30, 120, 2.3f, .032f, .01f, true, 5, 1.2f, 1, SND_SHOT_PISTOL},
    {"mp5", "MP5", "MP5", SMG, 27, .085f, 30, 120, 2.4f, .022f, .01f, true, 4.9f, 1.3f, 1, SND_SHOT_PISTOL},
    {"m870", "M870", "M870", SHOTGUN, 20, .9f, 8, 32, 3, .07f, .05f, false, 4.6f, 1.1f, 8, SND_SHOT_SHOTGUN},
    {"sg12", "Сайга-12", "SG12", SHOTGUN, 17, .35f, 8, 32, 3.2f, .075f, .035f, true, 4.5f, 1.1f, 8, SND_SHOT_SHOTGUN},
    {"ak47", "AK-47", "AK47", RIFLE, 36, .1f, 30, 90, 2.5f, .014f, .017f, true, 4.5f, 1.4f, 1, SND_SHOT_RIFLE},
    {"kr12", "АК тактический", "KR12", RIFLE, 34, .095f, 30, 90, 2.6f, .012f, .015f, true, 4.5f, 1.6f, 1, SND_SHOT_RIFLE},
    {"m4", "M4A1", "M4", RIFLE, 32, .09f, 30, 90, 2.9f, .012f, .013f, true, 4.6f, 1.4f, 1, SND_SHOT_RIFLE},
    {"m14", "M14", "M14", RIFLE, 45, .16f, 20, 80, 2.8f, .011f, .026f, false, 4.3f, 1.6f, 1, SND_SHOT_RIFLE},
    {"rpk", "РПК", "RPK", MG, 34, .095f, 75, 150, 4.6f, .026f, .015f, true, 4, 1.3f, 1, SND_SHOT_RIFLE},
    {"m40", "M40", "M40", SNIPER, 115, 1.45f, 5, 30, 3.4f, .09f, .06f, false, 4, 4.5f, 1, SND_SHOT_SNIPER},
    {"dmr", "M14 с прицелом", "DMR", SNIPER, 70, .45f, 10, 40, 2.9f, .05f, .035f, false, 4.4f, 3, 1, SND_SHOT_SNIPER},
};
inline const int WEAPON_COUNT = sizeof(WEAPONS) / sizeof(WEAPONS[0]);
inline int weaponIndex(const std::string& id) {
    for (int i = 0; i < WEAPON_COUNT; i++) if (id == WEAPONS[i].id) return i;
    return 0;
}

enum Rarity { COMMON, UNCOMMON, RARE, EPIC, LEGEND };
inline const unsigned RARITY_COLOR[] = {0x8C9BAAFF, 0x4E86E8FF, 0x8B55E0FF, 0xD2413CFF, 0xE6B230FF};
inline const char* RARITY_NAME[] = {"Обычный", "Необычный", "Редкий", "Эпический", "Легендарный"};
inline const int RARITY_PRICE[] = {40, 90, 220, 600, 1800};

struct Skin { const char *weapon, *name; Rarity rarity; Finish finish; };

inline const Skin SKINS[] = {
    // Dust case
    {"m1911", "Песок", COMMON, {1, {.72f, .6f, .4f}}},
    {"mac10", "Ржавчина", COMMON, {1, {.62f, .33f, .18f}}},
    {"tec9", "Хаки", COMMON, {1, {.4f, .45f, .26f}}},
    {"mp5", "Пустыня", UNCOMMON, {2, {.78f, .66f, .45f}, {.45f, .33f, .2f}}},
    {"m870", "Лес", UNCOMMON, {2, {.35f, .46f, .24f}, {.17f, .2f, .12f}}},
    {"m4", "Тигр", RARE, {3, {.95f, .55f, .1f}, {.08f, .07f, .06f}}},
    {"ak47", "Барханы", RARE, {4, {.9f, .75f, .45f}, {.55f, .25f, .12f}}},
    {"m40", "Алый закат", EPIC, {4, {.95f, .18f, .12f}, {.12f, .05f, .12f}}},
    {"knife", "Золото", LEGEND, {4, {1.f, .85f, .3f}, {.8f, .55f, .12f}}},
    // Night case
    {"sg12", "Сталь", COMMON, {1, {.5f, .56f, .62f}}},
    {"m14", "Ночь", COMMON, {1, {.16f, .2f, .34f}}},
    {"rpk", "Графит", COMMON, {1, {.27f, .27f, .3f}}},
    {"kr12", "Арктика", UNCOMMON, {2, {.92f, .94f, .97f}, {.4f, .5f, .62f}}},
    {"heavy", "Хром", UNCOMMON, {4, {.95f, .97f, 1.f}, {.45f, .5f, .58f}}},
    {"dmr", "Неон", RARE, {3, {.1f, .95f, .75f}, {.08f, .06f, .18f}}},
    {"m1911", "Ультрафиолет", RARE, {4, {.75f, .2f, .95f}, {.12f, .1f, .35f}}},
    {"ak47", "Кровавая луна", EPIC, {2, {.85f, .08f, .08f}, {.09f, .06f, .07f}}},
    {"knife", "Сапфир", LEGEND, {4, {.25f, .65f, 1.f}, {.25f, .1f, .75f}}},
};
inline const int SKIN_COUNT = sizeof(SKINS) / sizeof(SKINS[0]);

struct Case { const char* title; int price, first, count; };
inline const Case CASES[] = {{"Пыльный кейс", 250, 0, 9}, {"Ночной кейс", 400, 9, 9}};
inline const int RARITY_WEIGHT[] = {540, 270, 130, 48, 12};

// Returns the index of the dropped skin: rarity first, then a skin of that rarity.
inline int rollCase(const Case& c) {
    int total = 0;
    for (int w : RARITY_WEIGHT) total += w;
    int r = std::rand() % total, rarity = 0;
    while (r >= RARITY_WEIGHT[rarity]) r -= RARITY_WEIGHT[rarity++];
    std::vector<int> pool;
    for (int i = c.first; i < c.first + c.count; i++) if (SKINS[i].rarity == rarity) pool.push_back(i);
    return pool.empty() ? c.first : pool[std::rand() % pool.size()];
}

struct Rank { const char* title; int xp; };
inline const Rank RANKS[] = {
    {"Новобранец", 0}, {"Рядовой", 200}, {"Ефрейтор", 500}, {"Младший сержант", 900}, {"Сержант", 1400},
    {"Старший сержант", 2000}, {"Старшина", 2800}, {"Прапорщик", 3800}, {"Лейтенант", 5000}, {"Старший лейтенант", 6500},
    {"Капитан", 8300}, {"Майор", 10500}, {"Подполковник", 13000}, {"Полковник", 16000}, {"Генерал-майор", 19500},
    {"Генерал", 24000}, {"Маршал", 30000}, {"Легенда", 40000}};
inline const int RANK_COUNT = sizeof(RANKS) / sizeof(RANKS[0]);
inline int rankFor(int xp) { int r = 0; while (r + 1 < RANK_COUNT && xp >= RANKS[r + 1].xp) r++; return r; }

enum HudId { H_JOY, H_FIRE, H_FIRE_LEFT, H_AIM, H_JUMP, H_CROUCH, H_RELOAD, H_WEAPON, H_PAUSE, HUD_COUNT };
inline const char* HUD_NAMES[] = {"Джойстик", "Огонь", "Левый огонь", "Прицел", "Прыжок", "Присесть", "Перезарядка", "Оружие", "Пауза"};

// x and y are fractions of the screen; size is in virtual units (screen height is 720).
struct HudItem { float x, y, size, alpha; bool on; };
inline void defaultHud(HudItem* h) {
    const HudItem d[HUD_COUNT] = {
        {.13f, .73f, 210, .8f, true}, {.87f, .68f, 130, .85f, true}, {.08f, .38f, 100, .6f, true},
        {.93f, .46f, 90, .75f, true}, {.94f, .84f, 96, .75f, true}, {.83f, .89f, 88, .75f, true},
        {.755f, .73f, 86, .75f, true}, {.69f, .87f, 116, .9f, true}, {.965f, .075f, 64, .7f, true}};
    for (int i = 0; i < HUD_COUNT; i++) h[i] = d[i];
}

struct Save {
    int coins = 1500, xp = 0, kills = 0, deaths = 0, wins = 0, matches = 0;
    int primary = 8, pistol = 1, agent = 0, difficulty = 1, map = 0, mode = 0, team = 5;
    float sens = 2.0f, adsSens = 1.0f, accel = 0.15f, volume = 0.8f;
    bool autoFire = false, fixedJoy = true, crouchToggle = true, aimAssist = true;
    std::multiset<int> owned;
    int equipped[WEAPON_COUNT];
    HudItem hud[HUD_COUNT];

    Save() { for (int& e : equipped) e = -1; defaultHud(hud); }

    const Finish* finish(int weapon) const { return equipped[weapon] < 0 ? nullptr : &SKINS[equipped[weapon]].finish; }

    void store(const std::string& dir) const {
        std::ofstream f(dir + "/save.tmp");
        f << "v 1\nstats " << coins << ' ' << xp << ' ' << kills << ' ' << deaths << ' ' << wins << ' ' << matches << '\n';
        f << "pick " << primary << ' ' << pistol << ' ' << agent << ' ' << difficulty << ' ' << map << ' ' << mode << ' ' << team << '\n';
        f << "ctl " << sens << ' ' << adsSens << ' ' << accel << ' ' << volume << ' ' << autoFire << ' ' << fixedJoy << ' ' << crouchToggle << ' ' << aimAssist << '\n';
        for (int s : owned) f << "own " << s << '\n';
        for (int i = 0; i < WEAPON_COUNT; i++) f << "eq " << i << ' ' << equipped[i] << '\n';
        for (int i = 0; i < HUD_COUNT; i++) f << "hud " << i << ' ' << hud[i].x << ' ' << hud[i].y << ' ' << hud[i].size << ' ' << hud[i].alpha << ' ' << hud[i].on << '\n';
        f.close();
        if (f) std::rename((dir + "/save.tmp").c_str(), (dir + "/save.txt").c_str());
    }

    void load(const std::string& dir) {
        std::ifstream f(dir + "/save.txt");
        std::string line;
        while (std::getline(f, line)) {
            std::istringstream s(line);
            std::string key;
            s >> key;
            if (key == "stats") s >> coins >> xp >> kills >> deaths >> wins >> matches;
            else if (key == "pick") s >> primary >> pistol >> agent >> difficulty >> map >> mode >> team;
            else if (key == "ctl") s >> sens >> adsSens >> accel >> volume >> autoFire >> fixedJoy >> crouchToggle >> aimAssist;
            else if (key == "own") { int i = -1; s >> i; if (i >= 0 && i < SKIN_COUNT) owned.insert(i); }
            else if (key == "eq") { int i = -1, v = -1; s >> i >> v; if (i >= 0 && i < WEAPON_COUNT && v >= -1 && v < SKIN_COUNT) equipped[i] = v; }
            else if (key == "hud") { int i = -1; s >> i; if (i >= 0 && i < HUD_COUNT) s >> hud[i].x >> hud[i].y >> hud[i].size >> hud[i].alpha >> hud[i].on; }
        }
        if (primary < 0 || primary >= WEAPON_COUNT) primary = 8;
        if (pistol < 0 || pistol >= WEAPON_COUNT) pistol = 1;
    }
};
