#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <ctime>
#include "world.h"

namespace {

const float PI = 3.14159265f;
const unsigned WHITE = 0xF2F2F2FF, DIM = 0x9AA1A9FF, PANEL = 0x14181DE0, BTN = 0x2A3038F0, ACCENT = 0xE3A12FFF, BLACK = 0x111315FF,
               TEAM_BLUE = 0x6FB1F5FF, TEAM_ORANGE = 0xF0A04BFF;

enum Screen { MENU, SETUP, INVENTORY, SCR_CASES, OPENING, SCR_RANKS, SETTINGS, EDITOR, GAME, PAUSE, RESULT };
enum Role { R_NONE, R_UI, R_LOOK, R_JOY, R_FIRE, R_FIRE_LEFT, R_JUMP, R_CROUCH, R_WHEEL };

struct Pointer { bool down = false; Role role = R_NONE; float x = 0, y = 0, sx = 0, sy = 0, px = 0, py = 0; };
struct Surface { Mesh mesh; std::string tex; float r, g, b; };

Platform* plat;
Gfx gfx;
Save save;
World world;
Screen screen = MENU, settingsFrom = MENU;
Pointer ptr[10];
bool clicked = false;
float clickX = 0, clickY = 0, clock_ = 0;
std::vector<Surface> mapMesh, menuMesh;

// game controls
float joyX = 0, joyY = 0, joyCx = 0, joyCy = 0, lookX = 0, lookY = 0, wheelTime = 0;
bool aimOn = false, crouchOn = false, wheelOpen = false, tapFire = false;
int wheelPtr = -1, wheelPick = -1;
// menus
int selected = 8, invTab = 0, editSel = -1, openCase = 0, openResult = -1, lastTick = -1, sellArm = -1;
float openTime = 0;
std::vector<int> strip;
int earnedCoins = 0, earnedXp = 0, oldRank = 0;

void snd(int id, float v = 1) { plat->sound(id, v * save.volume); }
void persist() { save.store(plat->dataDir()); }
bool in(float px, float py, float x, float y, float w, float h) { return px >= x && px <= x + w && py >= y && py <= y + h; }
std::string num(int v) { return std::to_string(v); }

// ---------------------------------------------------------------- widgets
bool hit(float x, float y, float w, float h) {
    if (!clicked || !in(clickX, clickY, x, y, w, h)) return false;
    clicked = false;
    snd(SND_CLICK, .5f);
    return true;
}

bool button(const std::string& label, float x, float y, float w, float h, bool primary = false, bool active = false, float size = 28) {
    bool held = false;
    for (auto& p : ptr) if (p.down && in(p.x, p.y, x, y, w, h)) held = true;
    unsigned bg = primary ? ACCENT : active ? 0x4A525DFF : BTN;
    gfx.rect(x, y, w, h, held ? (primary ? 0xC4861EFF : 0x444C57FF) : bg);
    gfx.text(label, x + w / 2, y + h / 2, size, primary ? BLACK : WHITE, 1);
    return hit(x, y, w, h);
}

void slider(const std::string& label, float x, float y, float w, float& v, float lo, float hi, int decimals = 1) {
    gfx.text(label, x, y, 24, WHITE);
    char buf[16];
    std::snprintf(buf, sizeof buf, "%.*f", decimals, v);
    gfx.text(buf, x + w, y, 24, DIM, 2);
    gfx.rect(x, y + 28, w, 6, 0x3A414BFF);
    float t = (v - lo) / (hi - lo);
    gfx.rect(x, y + 28, w * t, 6, ACCENT);
    gfx.circle(x + w * t, y + 31, 15, WHITE);
    for (auto& p : ptr)
        if (p.down && p.role == R_UI && in(p.sx, p.sy, x - 20, y + 8, w + 40, 46))
            v = lo + (hi - lo) * std::max(0.f, std::min(1.f, (p.x - x) / w));
}

void toggle(const std::string& label, float x, float y, float w, bool& v) {
    gfx.text(label, x, y + 20, 24, WHITE);
    gfx.rect(x + w - 84, y + 2, 84, 36, v ? ACCENT : 0x3A414BFF);
    gfx.circle(x + w - (v ? 18 : 66), y + 20, 15, WHITE);
    if (hit(x, y, w, 40)) { v = !v; persist(); }
}

void emblem(float x, float y, float s, int rank) {
    unsigned c = rank < 5 ? 0xB9C2CCFF : rank < 8 ? 0xD0D8E0FF : rank < 12 ? 0xE3A12FFF : rank < 16 ? 0xF0C455FF : 0xE8554BFF;
    gfx.circle(x, y, s, 0x232A32FF);
    gfx.ring(x, y, s, s * .1f, c);
    if (rank < 8) {
        int n = rank < 5 ? rank + 1 : rank - 4;
        if (rank == 0) { gfx.circle(x, y, s * .16f, c); return; }
        n = std::min(n, 3);
        for (int i = 0; i < n; i++) {
            float yy = y - (n - 1) * s * .17f + i * s * .34f;
            gfx.line(x - s * .45f, yy + s * .15f, x, yy - s * .15f, s * .13f, c);
            gfx.line(x, yy - s * .15f, x + s * .45f, yy + s * .15f, s * .13f, c);
        }
        return;
    }
    int stars = rank >= 16 ? 1 : (rank - 8) % 4 + 1;
    float r = rank >= 16 ? s * .6f : s * .22f;
    for (int i = 0; i < stars; i++) {
        float cx = x, cy = y;
        if (stars > 1) { cx = x + std::cos(i * 2 * PI / stars - PI / 2) * s * .42f; cy = y + std::sin(i * 2 * PI / stars - PI / 2) * s * .42f; }
        for (int k = 0; k < 5; k++) {
            float a = k * 2 * PI / 5 - PI / 2;
            float p[8] = {cx, cy, cx + std::cos(a - .63f) * r * .45f, cy + std::sin(a - .63f) * r * .45f,
                          cx + std::cos(a) * r, cy + std::sin(a) * r, cx + std::cos(a + .63f) * r * .45f, cy + std::sin(a + .63f) * r * .45f};
            gfx.quad(p, c);
        }
    }
}

std::string modelFor(int weapon) { return WEAPONS[weapon].model; }

// ---------------------------------------------------------------- 3D
void addQuad(std::vector<Vertex>& v, std::vector<unsigned short>& idx, const Vec3* p, const float* uv, float shade) {
    unsigned short b = v.size();
    for (int i = 0; i < 4; i++) v.push_back({p[i].x, p[i].y, p[i].z, uv[i * 2], uv[i * 2 + 1], shade});
    for (int k : {0, 1, 2, 0, 2, 3}) idx.push_back(b + k);
}

void buildMap(const GameMap& m, std::vector<Surface>& out) {
    for (auto& s : out) s.mesh.free();
    out.clear();
    const float T = 0.5f; // one texture every two metres
    auto emit = [&](const std::string& tex, float r, float g, float b, const std::vector<Vertex>& v, const std::vector<unsigned short>& i) {
        Surface s;
        s.tex = tex; s.r = r; s.g = g; s.b = b;
        s.mesh.upload(v, i);
        out.push_back(s);
    };
    {
        std::vector<Vertex> v;
        std::vector<unsigned short> idx;
        float x = m.halfX, z = m.halfZ;
        Vec3 p[4] = {{-x, 0, -z}, {x, 0, -z}, {x, 0, z}, {-x, 0, z}};
        float uv[8] = {0, 0, x * 2 * T, 0, x * 2 * T, z * 2 * T, 0, z * 2 * T};
        addQuad(v, idx, p, uv, 0.92f);
        emit(m.floorTex, 1, 1, 1, v, idx);
    }
    for (const Box& b : m.boxes) {
        std::vector<Vertex> v;
        std::vector<unsigned short> idx;
        Vec3 l = b.lo, h = b.hi;
        float k = std::string(b.tex).find("crate") != std::string::npos ? 1 / std::max(0.5f, std::min(h.x - l.x, h.y - l.y)) : T;
        auto face = [&](Vec3 a, Vec3 c, Vec3 d, Vec3 e, float du, float dv, float shade) {
            Vec3 p[4] = {a, c, d, e};
            float uv[8] = {0, dv * k, du * k, dv * k, du * k, 0, 0, 0};
            addQuad(v, idx, p, uv, shade);
        };
        float w = h.x - l.x, t = h.y - l.y, d = h.z - l.z;
        face({l.x, l.y, l.z}, {h.x, l.y, l.z}, {h.x, h.y, l.z}, {l.x, h.y, l.z}, w, t, .72f);
        face({h.x, l.y, h.z}, {l.x, l.y, h.z}, {l.x, h.y, h.z}, {h.x, h.y, h.z}, w, t, .96f);
        face({l.x, l.y, h.z}, {l.x, l.y, l.z}, {l.x, h.y, l.z}, {l.x, h.y, h.z}, d, t, .84f);
        face({h.x, l.y, l.z}, {h.x, l.y, h.z}, {h.x, h.y, h.z}, {h.x, h.y, l.z}, d, t, .62f);
        face({l.x, h.y, l.z}, {h.x, h.y, l.z}, {h.x, h.y, h.z}, {l.x, h.y, h.z}, w, d, 1.08f);
        emit(b.tex, b.r, b.g, b.b, v, idx);
    }
}

void drawMap(const std::vector<Surface>& s) { for (auto& f : s) gfx.draw(f.mesh, Mat4(), f.tex, f.r, f.g, f.b); }

void drawParts(const std::vector<Part>& parts, const Mat4& m, float light, const Finish* finish, const char* texture = nullptr) {
    for (const Part& p : parts) {
        bool body = p.texture.find("brass") == std::string::npos && p.texture.find("lens") == std::string::npos;
        gfx.draw(p.mesh, m, texture ? texture : p.texture, light, light, light, 1, body ? finish : nullptr);
    }
}

void drawSoldier(Vec3 pos, float yaw, int skin, bool covered, int weapon, float walk, bool moving, bool crouch, bool dead, bool hero, bool firing) {
    const Body& body = gfx.body(hero ? "agent/hero.bin" : "agent/soldier.bin");
    if (body.grips.empty()) return;
    Mat4 root = Mat4::translate(pos.x, pos.y, pos.z) * Mat4::rotY(yaw);
    if (dead) root = root * Mat4::translate(0, .15f, 0) * Mat4::rotX(-PI / 2);
    bool pistol = WEAPONS[weapon].kind == PISTOL || WEAPONS[weapon].kind == KNIFE;
    int step = ((int)(walk / (2 * PI) * 8) % 8 + 8) % 8;
    int frame = hero ? 0 : (crouch ? 9 : 0) + (moving && !dead ? 1 + step : 0) + (pistol ? 18 : 0);
    if (frame >= (int)body.grips.size()) frame = 0;
    gfx.draw(body.frames[covered ? 1 : 0][frame], root, "skins/soldier" + num(skin) + ".jpg");
    if (dead) return;
    const Gun3D& g = gfx.gun(modelFor(weapon));
    Vec3 grip = body.grips[frame];
    Mat4 at = root * Mat4::translate(grip.x, grip.y, grip.z);
    drawParts(hero ? g.view : g.world, at, 1, save.finish(weapon));
    if (firing) gfx.box(at, {0, g.muzzleY, g.muzzleZ + .08f}, {.08f, .08f, .16f}, 1, .85f, .35f);
}

void drawMenuScene() {
    if (menuMesh.empty()) buildMap(makeMap(2), menuMesh);
    gfx.begin3D(.17f, .19f, .22f);
    float aspect = gfx.uiW / gfx.uiH;
    Mat4 proj = Mat4::perspective(45 * PI / 180, aspect, .1f, 90);
    gfx.camera(proj * Mat4::lookAt({4, 1.6f, -13.5f}, {4, 1.1f, -18}), 14, 42);
    drawMap(menuMesh);
    drawSoldier({5.2f, 0, -16.6f}, -.35f + std::sin(clock_ * .5f) * .04f, save.agent, false, save.primary, 0, false, false, false, true, false);
}

void drawWorld() {
    Actor& me = world.actors[0];
    const Weapon& w = me.weapon();
    gfx.begin3D(world.map.sky[0], world.map.sky[1], world.map.sky[2]);
    float aspect = gfx.uiW / gfx.uiH;
    bool scoped = me.alive && aimOn && !me.grenadeSlot();
    float fov = 66 * PI / 180;
    if (scoped) fov = 2 * std::atan(std::tan(fov / 2) / w.zoom);
    Vec3 eye = me.alive ? me.eye() : me.pos + Vec3(0, 2.6f, 0);
    float pitch = me.alive ? me.pitch + me.kick : -.9f;
    Vec3 dir(std::sin(me.yaw) * std::cos(pitch), std::sin(pitch), std::cos(me.yaw) * std::cos(pitch));
    gfx.camera(Mat4::perspective(fov, aspect, .08f, 140) * Mat4::lookAt(eye, eye + dir), 45, 110);
    drawMap(mapMesh);
    for (size_t i = me.alive ? 1 : 0; i < world.actors.size(); i++) {
        const Actor& a = world.actors[i];
        bool moving = std::hypot(a.vel.x, a.vel.z) > .6f;
        int skin = a.team == 0 ? save.agent : (save.agent == 1 ? 0 : 1);
        drawSoldier(a.pos, a.yaw, skin, a.team == 1, a.guns[a.slot < 3 ? a.slot : 2].weapon, a.walk, moving, a.height < 1.5f, !a.alive, false, a.shotAge < .05f && a.weapon().kind != KNIFE);
        if (a.alive && a.team == 0 && i > 0) gfx.box(Mat4(), a.pos + Vec3(0, a.height + .35f, 0), {.12f, .12f, .12f}, .35f, .7f, 1);
    }
    for (const Grenade& g : world.grenades) {
        const char* n = g.type == 0 ? "FRAG" : g.type == 1 ? "FLASH" : "SMOKE";
        drawParts(gfx.gun(n).world, Mat4::translate(g.pos.x, g.pos.y, g.pos.z) * Mat4::rotX(g.timer * 9), 1, nullptr);
    }
    for (const Fx& f : world.fx) {
        if (f.kind == 0) {
            Vec3 d = f.b - f.a;
            float len = d.length();
            if (len < .5f) continue;
            d = d.normalized();
            Mat4 m = Mat4::translate(f.a.x, f.a.y, f.a.z) * Mat4::rotY(std::atan2(d.x, d.z)) * Mat4::rotX(-std::asin(d.y));
            gfx.box(m, {0, 0, len * .5f}, {.012f, .012f, len}, 1, .88f, .55f, .55f);
        } else if (f.kind == 1) gfx.box(Mat4(), f.a, {.07f, .07f, .07f}, .08f, .07f, .06f);
        else {
            float s = .6f + f.age * 12, a = std::max(0.f, 1 - f.age / .35f);
            gfx.box(Mat4::translate(f.a.x, f.a.y, f.a.z) * Mat4::rotY(.7f), {}, {s, s, s}, 1, .6f, .15f, a);
        }
    }
    glDepthMask(GL_FALSE);
    for (const Cloud& c : world.clouds) {
        float grow = std::min(1.f, c.age / 1.2f), fade = std::min(1.f, (12 - c.age) / 2);
        for (int i = 0; i < 22; i++) {
            float a = i * 2.4f, h = (i % 5) * .45f - .8f, r = 1.7f * std::sqrt((i + 1) / 22.f);
            float s = (1.4f + (i % 3) * .3f) * grow;
            Mat4 m = Mat4::translate(c.pos.x + std::cos(a) * r, c.pos.y + h + std::sin(clock_ + i) * .05f, c.pos.z + std::sin(a) * r) * Mat4::rotY(a) * Mat4::rotZ(a * .7f);
            gfx.box(m, {}, {s, s, s}, .7f, .72f, .74f, .55f * fade);
        }
    }
    glDepthMask(GL_TRUE);

    if (!me.alive || (scoped && w.kind == SNIPER)) return;
    // First-person weapon, drawn over the world with its own depth.
    glClear(GL_DEPTH_BUFFER_BIT);
    gfx.camera(Mat4::perspective(55 * PI / 180, aspect, .02f, 10), 100, 200);
    static const char* NADES[] = {"FRAG", "FLASH", "SMOKE"};
    std::string model = me.grenadeSlot() ? std::string(NADES[me.slot - S_FRAG]) : modelFor(me.guns[me.slot].weapon);
    const Gun3D& g = gfx.gun(model);
    float moving = std::min(1.f, std::hypot(me.vel.x, me.vel.z) / 5);
    float bx = std::sin(me.walk) * .008f * moving, by = -std::fabs(std::cos(me.walk)) * .008f * moving;
    float equip = std::max(0.f, me.equip) / .45f;
    float recoil = me.cooldown > 0 && w.kind != KNIFE ? std::max(0.f, 1 - me.shotAge * 14) : 0;
    float reload = me.reloading > 0 ? std::sin((1 - me.reloading / w.reload) * PI) : 0;
    float swing = me.swing < .35f ? std::sin(me.swing / .35f * PI) : 0;
    Vec3 o = g.offset;
    if (aimOn) { o.x *= .25f; o.y += .03f; }
    Mat4 m = Mat4::rotY(PI) * Mat4::translate(o.x + bx + swing * .18f, o.y + by - equip * .3f - reload * .08f, o.z - recoil * .04f + swing * .12f) *
             Mat4::rotY(-swing * 1.1f) * Mat4::rotX(-recoil * .07f + reload * .6f + equip * .5f) * Mat4::rotZ(reload * .5f);
    const Finish* finish = me.grenadeSlot() ? nullptr : save.finish(me.guns[me.slot].weapon);
    drawParts(g.view, m, 1.1f, finish);
    std::string arms = "skins/arms" + num(save.agent) + ".jpg";
    drawParts(g.hands, m, 1.1f, nullptr, arms.c_str());
    if (!me.grenadeSlot() && w.kind != KNIFE && me.shotAge < .045f) {
        gfx.box(m, {0, g.muzzleY, g.muzzleZ + .05f}, {.06f, .06f, .08f}, 1, .82f, .3f, .9f);
        gfx.box(m * Mat4::rotZ(.8f), {0, g.muzzleY, g.muzzleZ + .1f}, {.025f, .025f, .12f}, 1, .96f, .8f, .9f);
    }
}

// ---------------------------------------------------------------- menus
void topBar(Screen current) {
    float W = gfx.uiW;
    gfx.rect(0, 0, W, 84, 0x0E1114F0);
    const char* names[] = {"Играть", "Инвентарь", "Кейсы", "Звания", "Настройки"};
    const Screen to[] = {SETUP, INVENTORY, SCR_CASES, SCR_RANKS, SETTINGS};
    float x = 0;
    if (current != MENU) { if (button("Назад", 12, 16, 120, 52, false, false, 24)) { screen = MENU; persist(); } x = 150; }
    else x = 24;
    for (int i = 0; i < 5; i++) {
        float w = gfx.textWidth(names[i], 30) + 44;
        bool active = current == to[i];
        if (active) gfx.rect(x, 78, w, 6, ACCENT);
        gfx.text(names[i], x + w / 2, 42, 30, active ? ACCENT : WHITE, 1);
        if (hit(x, 0, w, 84)) { screen = to[i]; if (to[i] == SETTINGS) settingsFrom = MENU; sellArm = -1; persist(); }
        x += w;
    }
    int r = rankFor(save.xp);
    emblem(W - 44, 42, 30, r);
    gfx.text(RANKS[r].title, W - 86, 27, 22, WHITE, 2);
    gfx.text(num(save.coins) + " монет", W - 86, 57, 22, ACCENT, 2);
}

void startMatch() {
    world.start(save.map, save.mode, save.team, save.difficulty, save);
    world.sound = [](int id, float v) { snd(id, v); };
    buildMap(world.map, mapMesh);
    aimOn = crouchOn = wheelOpen = false;
    joyX = joyY = lookX = lookY = 0;
    wheelPtr = -1;
    screen = GAME;
}

void menuScreen() {
    topBar(MENU);
    float H = gfx.uiH;
    gfx.text("BlockShoot", 40, 160, 72, WHITE);
    gfx.rect(40, H - 150, 380, 120, PANEL);
    gfx.text("Матчей " + num(save.matches) + ", побед " + num(save.wins), 60, H - 118, 24, DIM);
    gfx.text("Убийств " + num(save.kills) + ", смертей " + num(save.deaths), 60, H - 80, 24, DIM);
    if (button("Играть", 40, 220, 380, 88, true, false, 40)) screen = SETUP;
    if (button("Тренировка 1 на 1", 40, 322, 380, 64)) { int t = save.team, m = save.mode; save.team = 1; save.mode = 0; startMatch(); save.team = t; save.mode = m; }
}

void choice(const char* label, float y, const char* const* options, int count, int& value) {
    float W = gfx.uiW, left = W / 2 - 450;
    gfx.text(label, left, y + 32, 28, DIM);
    float w = 690.f / count;
    for (int i = 0; i < count; i++)
        if (button(options[i], left + 210 + i * w, y, w - 8, 64, false, false, 26)) { value = i; persist(); }
    gfx.rect(left + 210 + value * w, y + 58, w - 8, 6, ACCENT);
}

void setupScreen() {
    topBar(SETUP);
    float W = gfx.uiW;
    gfx.rect(W / 2 - 480, 110, 960, 580, PANEL);
    static const char* modes[] = {"Командный бой", "Раунды"};
    static const char* sizes[] = {"1 на 1", "2 на 2", "3 на 3", "4 на 4", "5 на 5"};
    static const char* levels[] = {"Лёгкие", "Средние", "Сложные", "Эксперты"};
    choice("Карта", 140, MAP_NAMES, 3, save.map);
    choice("Режим", 226, modes, 2, save.mode);
    int size = save.team - 1;
    choice("Команды", 312, sizes, 5, size);
    save.team = size + 1;
    choice("Боты", 398, levels, 4, save.difficulty);
    gfx.text(save.mode == 0 ? "До 40 убийств или 5 минут, с возрождением" : "До 5 побед в раундах, без возрождения", W / 2, 506, 24, DIM, 1);
    if (button("Начать матч", W / 2 - 220, 560, 440, 92, true, false, 40)) startMatch();
}

void weaponCard(int i, float x, float y, float w, float h) {
    bool sel = selected == i;
    gfx.rect(x, y, w, h, sel ? 0x3B444FF8 : PANEL);
    const Finish* f = save.finish(i);
    unsigned c = save.equipped[i] >= 0 ? RARITY_COLOR[SKINS[save.equipped[i]].rarity] : 0x3A414BFF;
    gfx.rect(x, y + h - 5, w, 5, c);
    gfx.icon(modelFor(i), x + 8, y + 6, w - 16, h - 44, f);
    gfx.text(WEAPONS[i].title, x + 10, y + h - 22, 20, WHITE);
    if (save.primary == i || save.pistol == i) gfx.circle(x + w - 16, y + 16, 7, ACCENT);
    if (hit(x, y, w, h)) { selected = i; sellArm = -1; }
}

void inventoryScreen() {
    topBar(INVENTORY);
    float W = gfx.uiW, H = gfx.uiH;
    if (button("Оружие", 16, 96, 180, 50, false, invTab == 0, 24)) invTab = 0;
    if (button("Агент", 204, 96, 180, 50, false, invTab == 1, 24)) invTab = 1;
    if (invTab == 1) {
        static const char* agents[] = {"Песочный", "Чёрный", "Лесной", "Городской"};
        gfx.rect(16, 160, 360, 330, PANEL);
        for (int i = 0; i < 4; i++) if (button(agents[i], 36, 180 + i * 76, 320, 62, save.agent == i)) { save.agent = i; persist(); }
        return;
    }
    float panel = 400, gw = W - panel - 48;
    int cols = 5;
    float cw = (gw - (cols - 1) * 8) / cols, ch = (H - 160 - 24) / 3;
    for (int i = 0; i < WEAPON_COUNT; i++) weaponCard(i, 16 + (i % cols) * (cw + 8), 160 + (i / cols) * (ch + 8), cw, ch);

    const Weapon& w = WEAPONS[selected];
    float x = W - panel - 16, y = 96;
    gfx.rect(x, y, panel, H - y - 16, PANEL);
    gfx.text(w.title, x + 20, y + 32, 34, WHITE);
    gfx.icon(w.model, x + 10, y + 60, panel - 20, 150, save.finish(selected), std::sin(clock_ * .8f) * .5f);
    float sy = y + 228;
    auto bar = [&](const char* name, float t) {
        gfx.text(name, x + 20, sy, 20, DIM);
        gfx.rect(x + 160, sy - 4, panel - 180, 8, 0x3A414BFF);
        gfx.rect(x + 160, sy - 4, (panel - 180) * std::min(1.f, t), 8, WHITE);
        sy += 28;
    };
    bar("Урон", w.damage * w.pellets / 160.f);
    bar("Темп", w.delay > 0 ? .08f / w.delay : 0);
    bar("Точность", 1 - w.spread * 11);
    if (w.kind != KNIFE) {
        bool isPistol = w.kind == PISTOL;
        bool on = (isPistol ? save.pistol : save.primary) == selected;
        if (button(on ? "Взято в бой" : "Взять в бой", x + 20, sy, panel - 40, 54, !on, false, 24)) { (isPistol ? save.pistol : save.primary) = selected; persist(); }
        sy += 66;
    }
    // Skins owned for this weapon.
    float rowH = 46;
    if (button("Без раскраски", x + 20, sy, panel - 40, rowH, false, save.equipped[selected] < 0, 22)) { save.equipped[selected] = -1; persist(); }
    sy += rowH + 6;
    bool any = false;
    for (int s = 0; s < SKIN_COUNT && sy + rowH < H - 20; s++) {
        int count = save.owned.count(s);
        if (!count || weaponIndex(SKINS[s].weapon) != selected) continue;
        any = true;
        std::string name = std::string(SKINS[s].name) + (count > 1 ? " ×" + num(count) : "");
        if (count > 1) name = std::string(SKINS[s].name) + ", " + num(count) + " шт.";
        if (button(name, x + 20, sy, panel - 190, rowH, false, save.equipped[selected] == s, 22)) { save.equipped[selected] = s; persist(); }
        gfx.rect(x + 20, sy, 6, rowH, RARITY_COLOR[SKINS[s].rarity]);
        int price = RARITY_PRICE[SKINS[s].rarity];
        if (button(sellArm == s ? "Точно?" : "Продать " + num(price), x + panel - 162, sy, 142, rowH, false, sellArm == s, 20)) {
            if (sellArm != s) sellArm = s;
            else {
                save.owned.erase(save.owned.find(s));
                save.coins += price;
                if (!save.owned.count(s) && save.equipped[selected] == s) save.equipped[selected] = -1;
                sellArm = -1;
                persist();
            }
        }
        sy += rowH + 6;
    }
    if (!any) gfx.text("Раскраски выпадают из кейсов", x + panel / 2, sy + 26, 20, DIM, 1);
}

void openStart(int c) {
    save.coins -= CASES[c].price;
    openCase = c;
    strip.clear();
    for (int i = 0; i < 40; i++) strip.push_back(rollCase(CASES[c]));
    openResult = strip[34];
    save.owned.insert(openResult);
    persist();
    openTime = 0;
    lastTick = -1;
    screen = OPENING;
}

void skinCard(int s, float x, float y, float w, float h, bool name = true) {
    const Skin& k = SKINS[s];
    gfx.rect(x, y, w, h, PANEL);
    gfx.rect(x, y + h - 6, w, 6, RARITY_COLOR[k.rarity]);
    int wi = weaponIndex(k.weapon);
    gfx.icon(WEAPONS[wi].model, x + 6, y + 4, w - 12, h - (name ? 56 : 16), &k.finish);
    if (name) {
        gfx.text(WEAPONS[wi].title, x + w / 2, y + h - 44, 17, DIM, 1);
        gfx.text(k.name, x + w / 2, y + h - 22, 19, WHITE, 1);
    }
}

void casesScreen() {
    topBar(SCR_CASES);
    float W = gfx.uiW, H = gfx.uiH;
    float half = (W - 48) / 2;
    for (int c = 0; c < 2; c++) {
        const Case& cs = CASES[c];
        float x = 16 + c * (half + 16);
        gfx.rect(x, 100, half, H - 116, 0x101418C0);
        gfx.text(cs.title, x + half / 2, 132, 34, WHITE, 1);
        float cw = (half - 40) / 3;
        for (int i = 0; i < cs.count; i++) skinCard(cs.first + i, x + 12 + (i % 3) * (cw + 8), 166 + (i / 3) * 134, cw, 126);
        bool can = save.coins >= cs.price;
        if (button("Открыть за " + num(cs.price), x + half / 2 - 180, H - 124, 360, 68, can, false, 30) && can) openStart(c);
    }
    gfx.text("Монеты начисляются за матчи", W / 2, H - 34, 20, DIM, 1);
}

void openingScreen(float dt) {
    float W = gfx.uiW, H = gfx.uiH;
    gfx.rect(0, 0, W, H, 0x0B0D10E8);
    openTime += dt;
    float t = std::min(1.f, openTime / 5.5f), ease = 1 - std::pow(1 - t, 4.f);
    const float cw = 230, step = 238;
    float offset = ease * (34 * step);
    int tick = (int)((offset + step / 2) / step);
    if (tick != lastTick) { lastTick = tick; if (t < 1) snd(SND_TICK, .7f); }
    gfx.text(CASES[openCase].title, W / 2, 110, 40, WHITE, 1);
    for (size_t i = 0; i < strip.size(); i++) {
        float x = W / 2 - cw / 2 + i * step - offset;
        if (x > -cw && x < W) skinCard(strip[i], x, H / 2 - 110, cw, 200);
    }
    gfx.rect(W / 2 - 2, H / 2 - 128, 4, 236, ACCENT);
    if (t < 1) return;
    static int announced = -1;
    if (announced != (int)save.owned.size()) { announced = save.owned.size(); snd(SND_REWARD); }
    const Skin& k = SKINS[openResult];
    int wi = weaponIndex(k.weapon), price = RARITY_PRICE[k.rarity];
    gfx.text(std::string(RARITY_NAME[k.rarity]) + ": " + WEAPONS[wi].title + ", " + k.name, W / 2, H / 2 + 140, 34, RARITY_COLOR[k.rarity], 1);
    float y = H / 2 + 190;
    if (button("Надеть", W / 2 - 340, y, 220, 66, true)) { save.equipped[wi] = openResult; persist(); selected = wi; screen = SCR_CASES; }
    if (button("Оставить", W / 2 - 110, y, 220, 66)) screen = SCR_CASES;
    if (button("Продать за " + num(price), W / 2 + 120, y, 220, 66, false, false, 24)) {
        auto it = save.owned.find(openResult);
        if (it != save.owned.end()) { save.owned.erase(it); save.coins += price; persist(); }
        screen = SCR_CASES;
    }
}

void ranksScreen() {
    topBar(SCR_RANKS);
    float W = gfx.uiW, H = gfx.uiH;
    int r = rankFor(save.xp);
    gfx.rect(16, 100, W - 32, 110, PANEL);
    emblem(80, 155, 44, r);
    gfx.text(RANKS[r].title, 146, 134, 34, WHITE);
    if (r + 1 < RANK_COUNT) {
        float t = float(save.xp - RANKS[r].xp) / (RANKS[r + 1].xp - RANKS[r].xp);
        gfx.rect(146, 172, W - 200, 10, 0x3A414BFF);
        gfx.rect(146, 172, (W - 200) * t, 10, ACCENT);
        gfx.text(num(save.xp) + " из " + num(RANKS[r + 1].xp) + " опыта", W - 54, 134, 24, DIM, 2);
    }
    float cw = (W - 48) / 3, ch = (H - 226 - 16) / 6;
    for (int i = 0; i < RANK_COUNT; i++) {
        float x = 16 + (i / 6) * (cw + 8), y = 224 + (i % 6) * ch;
        gfx.rect(x, y, cw, ch - 6, i == r ? 0x4A4130F0 : PANEL);
        emblem(x + 40, y + ch / 2 - 3, ch * .34f, i);
        gfx.text(RANKS[i].title, x + 82, y + ch / 2 - 3, 24, i <= r ? WHITE : DIM);
        gfx.text(num(RANKS[i].xp), x + cw - 14, y + ch / 2 - 3, 20, DIM, 2);
    }
}

void settingsScreen() {
    float W = gfx.uiW, H = gfx.uiH;
    if (settingsFrom == MENU) topBar(SETTINGS);
    else {
        gfx.rect(0, 0, W, H, 0x0B0D10E0);
        if (button("Назад", 16, 16, 140, 56)) { screen = PAUSE; persist(); }
    }
    float cw = std::min(520.f, W / 2 - 60), l = W / 2 - cw - 20, r = W / 2 + 20;
    gfx.rect(l - 20, 100, cw * 2 + 80, H - 120, PANEL);
    slider("Чувствительность", l, 140, cw, save.sens, .3f, 5);
    slider("Чувствительность с прицелом", l, 230, cw, save.adsSens, .2f, 3);
    slider("Ускорение прицела", l, 320, cw, save.accel, 0, 1, 2);
    slider("Громкость", l, 410, cw, save.volume, 0, 1, 2);
    toggle("Фиксированный джойстик", r, 130, cw, save.fixedJoy);
    toggle("Автоогонь", r, 200, cw, save.autoFire);
    toggle("Присед одним нажатием", r, 270, cw, save.crouchToggle);
    toggle("Помощь в прицеливании", r, 340, cw, save.aimAssist);
    if (button("Расположение кнопок", l, 520, cw, 76, true)) { screen = EDITOR; editSel = -1; }
}

// ---------------------------------------------------------------- HUD
void hudCentre(int i, float& x, float& y) { x = save.hud[i].x * gfx.uiW; y = save.hud[i].y * gfx.uiH; }

void hudButton(int id, float alphaScale, bool pressed) {
    const HudItem& h = save.hud[id];
    float x, y;
    hudCentre(id, x, y);
    float r = h.size / 2;
    auto a = [&](unsigned rgb, float k) { return (rgb << 8) | (unsigned)(255 * std::min(1.f, h.alpha * alphaScale * k)); };
    unsigned fg = a(0xFFFFFF, 1);
    if (id == H_JOY) {
        float cx = x, cy = y;
        gfx.circle(cx, cy, r, a(0x000000, .25f));
        gfx.ring(cx, cy, r, 4, a(0xFFFFFF, .6f));
        gfx.circle(cx + joyX * r * .6f, cy - joyY * r * .6f, r * .36f, a(0xFFFFFF, .75f));
        return;
    }
    gfx.circle(x, y, r, pressed ? a(0xE3A12F, .8f) : a(0x000000, .4f));
    gfx.ring(x, y, r, 3, a(0xFFFFFF, .55f));
    float s = r * .5f, t = std::max(3.f, r * .09f);
    switch (id) {
        case H_FIRE: case H_FIRE_LEFT: // bullet
            gfx.rect(x - s * .3f, y - s * .25f, s * .6f, s * .95f, fg);
            gfx.sector(x, y - s * .25f, 0, s * .3f, PI, 2 * PI, fg);
            gfx.rect(x - s * .36f, y + s * .78f, s * .72f, s * .18f, fg);
            break;
        case H_AIM:
            gfx.ring(x, y, s * .8f, t, fg);
            gfx.line(x - s * 1.15f, y, x - s * .35f, y, t, fg); gfx.line(x + s * .35f, y, x + s * 1.15f, y, t, fg);
            gfx.line(x, y - s * 1.15f, x, y - s * .35f, t, fg); gfx.line(x, y + s * .35f, x, y + s * 1.15f, t, fg);
            break;
        case H_JUMP:
            gfx.line(x - s * .7f, y, x, y - s * .7f, t * 1.4f, fg); gfx.line(x, y - s * .7f, x + s * .7f, y, t * 1.4f, fg);
            gfx.line(x - s * .7f, y + s * .6f, x, y - s * .1f, t * 1.4f, fg); gfx.line(x, y - s * .1f, x + s * .7f, y + s * .6f, t * 1.4f, fg);
            break;
        case H_CROUCH:
            gfx.line(x - s * .7f, y - s * .6f, x, y + s * .1f, t * 1.4f, fg); gfx.line(x, y + s * .1f, x + s * .7f, y - s * .6f, t * 1.4f, fg);
            gfx.rect(x - s * .8f, y + s * .5f, s * 1.6f, t * 1.4f, fg);
            break;
        case H_RELOAD: {
            gfx.sector(x, y, s * .7f - t, s * .7f, -.3f, 4.9f, fg);
            float ax = x + std::cos(4.9f) * (s * .7f - t / 2), ay = y + std::sin(4.9f) * (s * .7f - t / 2);
            float p[8] = {ax - s * .05f, ay - s * .4f, ax + s * .45f, ay + s * .05f, ax - s * .1f, ay + s * .3f, ax - s * .1f, ay + s * .3f};
            gfx.quad(p, fg);
            break;
        }
        case H_PAUSE:
            gfx.rect(x - s * .5f, y - s * .6f, s * .3f, s * 1.2f, fg);
            gfx.rect(x + s * .2f, y - s * .6f, s * .3f, s * 1.2f, fg);
            break;
        case H_WEAPON: // four-way wheel sign
            for (int k = 0; k < 4; k++) gfx.sector(x, y, s * .45f, s * 1.05f, k * PI / 2 - .6f, k * PI / 2 + .6f, fg);
            break;
    }
}

const char* NADE_NAMES[] = {"Осколочная", "Флешка", "Дым"};

void wheelCentre(float& x, float& y) {
    x = save.hud[H_WEAPON].x * gfx.uiW;
    y = save.hud[H_WEAPON].y * gfx.uiH;
    x = std::max(300.f, std::min(gfx.uiW - 300, x));
    y = std::max(300.f, std::min(gfx.uiH - 300, y));
}

bool slotUsable(int s) { return s < S_FRAG || world.actors[0].grenades[s - S_FRAG] > 0; }

void drawWheel() {
    Actor& me = world.actors[0];
    float cx, cy;
    wheelCentre(cx, cy);
    gfx.rect(0, 0, gfx.uiW, gfx.uiH, 0x00000060);
    static const char* NADE_MODEL[] = {"FRAG", "FLASH", "SMOKE"};
    for (int i = 0; i < SLOT_COUNT; i++) {
        float a = -PI / 2 + i * PI / 3;
        unsigned col = i == wheelPick ? 0xE3A12FE0 : i == me.slot ? 0x4A525DE8 : 0x14181DE8;
        gfx.sector(cx, cy, 92, 286, a - PI / 6 + .015f, a + PI / 6 - .015f, col);
        float x = cx + std::cos(a) * 196, y = cy + std::sin(a) * 196;
        bool ok = slotUsable(i);
        std::string model = i >= S_FRAG ? std::string(NADE_MODEL[i - S_FRAG]) : modelFor(me.guns[i].weapon);
        if (ok) gfx.icon(model, x - 66, y - 46, 132, 66, i < 3 ? save.finish(me.guns[i].weapon) : nullptr);
        std::string name = i >= S_FRAG ? NADE_NAMES[i - S_FRAG] : WEAPONS[me.guns[i].weapon].title;
        gfx.text(name, x, y + 34, 20, ok ? WHITE : DIM, 1);
        if (i < S_KNIFE) gfx.text(num(me.guns[i].ammo) + " / " + num(me.guns[i].reserve), x, y + 58, 17, i == wheelPick ? BLACK : DIM, 1);
    }
    gfx.circle(cx, cy, 86, 0x0E1114F0);
    gfx.text(wheelPick >= 0 ? "Отпустите" : "Ведите", cx, cy, 22, WHITE, 1);
}

void drawRadar() {
    const float R = 190;
    float sc = R / (2 * std::max(world.map.halfX, world.map.halfZ)), cx = 16 + R / 2, cy = 16 + R / 2;
    gfx.rect(16, 16, R, R, 0x00000080);
    for (const Box& b : world.map.boxes) {
        float x0 = std::max(16.f, cx - b.hi.x * sc), x1 = std::min(16 + R, cx - b.lo.x * sc);
        float y0 = std::max(16.f, cy - b.hi.z * sc), y1 = std::min(16 + R, cy - b.lo.z * sc);
        if (x1 > x0 && y1 > y0) gfx.rect(x0, y0, x1 - x0, y1 - y0, 0xB8BEC670);
    }
    const Actor& me = world.actors[0];
    for (size_t i = 0; i < world.actors.size(); i++) {
        const Actor& a = world.actors[i];
        if (!a.alive) continue;
        if (a.team != me.team && !(a.shotAge < 1.5f)) continue;
        float x = cx - a.pos.x * sc, y = cy - a.pos.z * sc;
        gfx.circle(x, y, 5, i == 0 ? WHITE : a.team == me.team ? TEAM_BLUE : 0xE8554BFF);
        if (i == 0) gfx.line(x, y, x - std::sin(a.yaw) * 16, y - std::cos(a.yaw) * 16, 3, WHITE);
    }
}

void drawHud() {
    Actor& me = world.actors[0];
    float W = gfx.uiW, H = gfx.uiH, cx = W / 2, cy = H / 2;
    const Weapon& w = me.weapon();
    bool scope = me.alive && aimOn && w.kind == SNIPER && !me.grenadeSlot();
    if (scope) {
        gfx.sector(cx, cy, H * .46f, W, 0, 2 * PI, 0x000000FF);
        gfx.line(cx - H * .46f, cy, cx + H * .46f, cy, 2, 0x000000FF);
        gfx.line(cx, 0, cx, H, 2, 0x000000FF);
    }
    if (me.alive && !scope) {
        float speed = std::hypot(me.vel.x, me.vel.z);
        float gap = 6 + w.spread * 260 * (aimOn ? .5f : 1) + speed * 2 + me.kick * 260;
        unsigned c = 0x5CFF8AFF;
        gfx.rect(cx - gap - 12, cy - 1.5f, 12, 3, c); gfx.rect(cx + gap, cy - 1.5f, 12, 3, c);
        gfx.rect(cx - 1.5f, cy - gap - 12, 3, 12, c); gfx.rect(cx - 1.5f, cy + gap, 3, 12, c);
    }
    if (world.hitMarker > 0) {
        unsigned c = world.headMarker ? 0xFF5040FF : WHITE;
        for (int k = 0; k < 4; k++) {
            float dx = k & 1 ? 1 : -1, dy = k & 2 ? 1 : -1;
            gfx.line(cx + dx * 10, cy + dy * 10, cx + dx * 22, cy + dy * 22, 3, c);
        }
    }
    if (world.hurt > 0) {
        float a = -PI / 2 - world.hurtAngle;
        gfx.sector(cx, cy, 130, 152, a - .4f, a + .4f, 0xE0303000 | (unsigned)(220 * std::min(1.f, world.hurt / .5f)));
    }
    drawRadar();
    // Score and time.
    gfx.rect(cx - 150, 10, 300, 54, 0x00000088);
    gfx.text(num(world.score[0]), cx - 110, 37, 34, TEAM_BLUE, 1);
    gfx.text(num(world.score[1]), cx + 110, 37, 34, TEAM_ORANGE, 1);
    int sec = std::max(0, (int)std::ceil(world.time));
    char t[16];
    std::snprintf(t, sizeof t, "%d:%02d", sec / 60, sec % 60);
    gfx.text(t, cx, 37, 30, WHITE, 1);
    int alive[2] = {0, 0};
    for (auto& a : world.actors) if (a.alive) alive[a.team]++;
    if (world.mode == 1) gfx.text("Живых " + num(alive[0]) + " и " + num(alive[1]), cx, 82, 20, WHITE, 1);
    float fy = 120;
    for (const Feed& f : world.feed) {
        std::string s = f.killer + "  " + f.weapon + (f.head ? ", в голову" : "") + "  " + f.victim;
        float tw = gfx.textWidth(s, 20) + 24;
        gfx.rect(W - tw - 16, fy - 16, tw, 32, 0x00000088);
        gfx.text(s, W - 28, fy, 20, f.team == 0 ? TEAM_BLUE : TEAM_ORANGE, 2);
        fy += 38;
    }
    // Health and ammunition.
    gfx.rect(cx - 250, H - 62, 480, 48, 0x00000070);
    gfx.text(num(me.hp), cx - 230, H - 38, 36, me.hp > 35 ? WHITE : 0xFF6055FF);
    gfx.rect(cx - 150, H - 42, 130, 8, 0x3A414BFF);
    gfx.rect(cx - 150, H - 42, 1.3f * me.hp, 8, me.hp > 35 ? WHITE : 0xFF6055FF);
    std::string name = me.grenadeSlot() ? NADE_NAMES[me.slot - S_FRAG] : w.title;
    gfx.text(name, cx + 10, H - 38, 22, DIM);
    if (me.slot < S_KNIFE) gfx.text(me.reloading > 0 ? "Перезарядка" : num(me.guns[me.slot].ammo) + " / " + num(me.guns[me.slot].reserve), cx + 215, H - 38, me.reloading > 0 ? 24 : 32, WHITE, 2);

    for (int i = 0; i < HUD_COUNT; i++) {
        if (!save.hud[i].on && i != H_PAUSE) continue;
        bool pressed = (i == H_AIM && aimOn) || (i == H_CROUCH && crouchOn);
        for (auto& p : ptr)
            if (p.down && ((i == H_FIRE && p.role == R_FIRE) || (i == H_FIRE_LEFT && p.role == R_FIRE_LEFT) || (i == H_JUMP && p.role == R_JUMP))) pressed = true;
        if (i == H_JOY && !save.fixedJoy) {
            bool active = false;
            for (auto& p : ptr) if (p.down && p.role == R_JOY) active = true;
            if (active) {
                gfx.ring(joyCx, joyCy, save.hud[i].size / 2, 4, 0xFFFFFF80);
                gfx.circle(joyCx + joyX * save.hud[i].size * .3f, joyCy - joyY * save.hud[i].size * .3f, save.hud[i].size * .18f, 0xFFFFFFA0);
            }
            continue;
        }
        hudButton(i, 1, pressed);
    }
    if (world.freeze > 0) gfx.text("Старт через " + num((int)std::ceil(world.freeze)), cx, 180, 40, WHITE, 1);
    if (world.pause > 0) gfx.text("Раунд окончен", cx, 180, 40, WHITE, 1);
    if (!me.alive) gfx.text(world.mode == 0 ? "Возрождение через " + num((int)std::ceil(std::max(0.f, me.respawn))) : std::string("Вы выбыли до конца раунда"), cx, cy + 90, 30, WHITE, 1);
    if (wheelOpen) drawWheel();
    if (me.flash > 0) gfx.rect(0, 0, W, H, 0xFFFFFF00 | (unsigned)(255 * std::min(1.f, me.flash / 1.2f)));
}

// Feeds touches into the player's command and turns the camera.
void control(float dt) {
    Actor& me = world.actors[0];
    float dx = lookX, dy = lookY;
    lookX = lookY = 0;
    const Weapon& w = me.weapon();
    float speed = std::hypot(dx, dy) / std::max(dt, .001f);
    float k = .0021f * (aimOn ? save.adsSens / w.zoom : save.sens) * (1 + save.accel * std::min(2.f, speed / 900));
    if (me.alive) {
        me.yaw -= dx * k;
        me.pitch = std::max(-1.45f, std::min(1.45f, me.pitch - dy * k));
    }
    if (wheelPtr >= 0) {
        wheelTime += dt;
        Pointer& p = ptr[wheelPtr];
        float mx = p.x - p.sx, my = p.y - p.sy;
        if (std::hypot(mx, my) > 30 || wheelTime > .18f) wheelOpen = true;
        wheelPick = -1;
        if (std::hypot(mx, my) > 45) {
            float a = std::atan2(my, mx) + PI / 2;
            int s = ((int)std::floor(a / (PI / 3) + .5f) % 6 + 6) % 6;
            if (slotUsable(s)) wheelPick = s;
        }
    }
    if (me.slot == S_KNIFE || me.grenadeSlot() || me.reloading > 0) aimOn = false;
    Command& c = me.cmd;
    c.forward = joyY; c.strafe = joyX;
    c.jump = c.fire = false;
    for (auto& p : ptr) {
        if (!p.down) continue;
        if (p.role == R_FIRE || p.role == R_FIRE_LEFT) c.fire = true;
        if (p.role == R_JUMP) c.jump = true;
        if (p.role == R_CROUCH && !save.crouchToggle) crouchOn = true;
    }
    if (tapFire) { c.fire = true; tapFire = false; }
    c.crouch = crouchOn;
    c.aim = aimOn;
    if (!me.alive) return;
    Vec3 dir(std::sin(me.yaw) * std::cos(me.pitch), std::sin(me.pitch), std::cos(me.yaw) * std::cos(me.pitch));
    const Actor* target = nullptr;
    float bestDot = .985f;
    for (auto& o : world.actors) {
        if (!o.alive || o.team == me.team) continue;
        Vec3 d = o.pos + Vec3(0, o.height * .68f, 0) - me.eye();
        float dot = d.normalized().dot(dir);
        if (dot > bestDot && world.visible(me.eye(), o.pos + Vec3(0, o.height * .68f, 0))) { target = &o; bestDot = dot; }
    }
    if (!target) return;
    Vec3 d = target->pos + Vec3(0, target->height * .68f, 0) - me.eye();
    if (save.aimAssist && (c.fire || aimOn) && !me.grenadeSlot()) {
        me.yaw += std::remainder(std::atan2(d.x, d.z) - me.yaw, 2 * PI) * std::min(1.f, dt * 2.5f);
        me.pitch += (std::atan2(d.y, std::hypot(d.x, d.z)) - me.pitch) * std::min(1.f, dt * 1.8f);
    }
    float aside = std::fabs(std::remainder(std::atan2(d.x, d.z) - me.yaw, 2 * PI)) * std::hypot(d.x, d.z);
    if (save.autoFire && aside < .35f && me.slot < S_KNIFE && (w.kind != SNIPER || aimOn) && (w.autoFire || !me.triggerHeld)) c.fire = true;
}

void finishMatch() {
    oldRank = rankFor(save.xp);
    bool won = world.winner == 0;
    earnedCoins = world.playerKills * 20 + world.playerHeads * 10 + (won ? 200 : 60);
    earnedXp = world.playerKills * 25 + world.playerHeads * 10 + (won ? 150 : 50);
    save.coins += earnedCoins;
    save.xp += earnedXp;
    save.kills += world.playerKills;
    save.deaths += world.playerDeaths;
    save.matches++;
    if (won) save.wins++;
    persist();
    screen = RESULT;
    snd(SND_REWARD);
}

void resultScreen() {
    float W = gfx.uiW, H = gfx.uiH;
    gfx.rect(0, 0, W, H, 0x0B0D10D8);
    gfx.text(world.winner < 0 ? "Ничья" : world.winner == 0 ? "Победа" : "Поражение", W / 2, 90, 64, world.winner == 0 ? ACCENT : WHITE, 1);
    gfx.text(num(world.score[0]) + " : " + num(world.score[1]), W / 2, 160, 40, WHITE, 1);
    float y = 220;
    for (int team = 0; team < 2; team++)
        for (auto& a : world.actors) {
            if (a.team != team) continue;
            gfx.text(a.name, W / 2 - 220, y, 22, team == 0 ? TEAM_BLUE : TEAM_ORANGE);
            gfx.text(num(a.kills) + " / " + num(a.deaths), W / 2 + 220, y, 22, WHITE, 2);
            y += 28;
        }
    gfx.text("+" + num(earnedCoins) + " монет, +" + num(earnedXp) + " опыта", W / 2, H - 150, 30, ACCENT, 1);
    int r = rankFor(save.xp);
    if (r > oldRank) gfx.text(std::string("Новое звание: ") + RANKS[r].title, W / 2, H - 112, 28, WHITE, 1);
    if (button("В меню", W / 2 - 280, H - 88, 260, 68)) screen = MENU;
    if (button("Ещё матч", W / 2 + 20, H - 88, 260, 68, true)) startMatch();
}

void pauseScreen() {
    float W = gfx.uiW, H = gfx.uiH;
    gfx.rect(0, 0, W, H, 0x0B0D10B8);
    gfx.text("Пауза", W / 2, 170, 48, WHITE, 1);
    if (button("Продолжить", W / 2 - 200, 250, 400, 76, true)) screen = GAME;
    if (button("Управление", W / 2 - 200, 344, 400, 68)) { settingsFrom = PAUSE; screen = SETTINGS; }
    if (button("Выйти из матча", W / 2 - 200, 430, 400, 68)) screen = MENU;
}

void editorScreen() {
    float W = gfx.uiW, H = gfx.uiH;
    gfx.rect(0, 0, W, H, 0x20262EFF);
    for (float x = 0; x < W; x += 80) gfx.rect(x, 0, 1, H, 0xFFFFFF14);
    for (float y = 0; y < H; y += 80) gfx.rect(0, y, W, 1, 0xFFFFFF14);
    joyX = joyY = 0;
    for (int i = 0; i < HUD_COUNT; i++) {
        hudButton(i, save.hud[i].on ? 1 : .25f, i == editSel);
        float x, y;
        hudCentre(i, x, y);
        if (i == editSel) gfx.ring(x, y, save.hud[i].size / 2 + 10, 5, ACCENT);
    }
    float px = W / 2 - 300;
    gfx.rect(px, 8, 600, editSel >= 0 ? 196 : 84, 0x0E1114F8);
    if (button("Сбросить", px + 12, 20, 180, 56, false, false, 24)) { defaultHud(save.hud); editSel = -1; persist(); }
    if (button("Готово", px + 408, 20, 180, 56, true, false, 24)) { screen = SETTINGS; persist(); return; }
    if (editSel < 0) { gfx.text("Перетащите кнопку", W / 2, 114, 24, DIM, 1); return; }
    HudItem& h = save.hud[editSel];
    gfx.text(HUD_NAMES[editSel], W / 2, 34, 24, WHITE, 1);
    if (editSel != H_PAUSE && editSel != H_JOY && editSel != H_FIRE)
        if (button(h.on ? "Скрыть" : "Показать", W / 2 - 90, 52, 180, 40, false, false, 20)) h.on = !h.on;
    slider("Размер", px + 24, 112, 250, h.size, 50, 300, 0);
    slider("Прозрачность", px + 326, 112, 250, h.alpha, .15f, 1, 2);
}

// ---------------------------------------------------------------- touches
void gameDown(int id) {
    Pointer& p = ptr[id];
    const int order[] = {H_PAUSE, H_FIRE, H_FIRE_LEFT, H_AIM, H_JUMP, H_CROUCH, H_RELOAD, H_WEAPON};
    for (int b : order) {
        if (!save.hud[b].on && b != H_PAUSE) continue;
        float x, y;
        hudCentre(b, x, y);
        if (std::hypot(p.x - x, p.y - y) > save.hud[b].size / 2 + 6) continue;
        switch (b) {
            case H_PAUSE: p.role = R_UI; screen = PAUSE; break;
            case H_FIRE: p.role = R_FIRE; break;
            case H_FIRE_LEFT: p.role = R_FIRE_LEFT; break;
            case H_AIM: p.role = R_LOOK; if (world.actors[0].slot < S_KNIFE) aimOn = !aimOn; break;
            case H_JUMP: p.role = R_JUMP; break;
            case H_CROUCH: p.role = R_CROUCH; if (save.crouchToggle) crouchOn = !crouchOn; break;
            case H_RELOAD: p.role = R_LOOK; world.reload(world.actors[0]); break;
            case H_WEAPON: p.role = R_WHEEL; wheelPtr = id; wheelTime = 0; wheelPick = -1; wheelOpen = false; break;
        }
        return;
    }
    float jx, jy;
    hudCentre(H_JOY, jx, jy);
    bool joyFree = true;
    for (auto& q : ptr) if (q.down && q.role == R_JOY) joyFree = false;
    bool onJoy = save.fixedJoy ? std::hypot(p.x - jx, p.y - jy) < save.hud[H_JOY].size * .7f : p.x < gfx.uiW * .42f && p.y > gfx.uiH * .25f;
    if (joyFree && onJoy) {
        p.role = R_JOY;
        joyCx = save.fixedJoy ? jx : p.x;
        joyCy = save.fixedJoy ? jy : p.y;
        return;
    }
    p.role = R_LOOK;
}

void gameMove(int id) {
    Pointer& p = ptr[id];
    if (p.role == R_JOY) {
        float r = save.hud[H_JOY].size * .38f;
        float x = (p.x - joyCx) / r, y = -(p.y - joyCy) / r, len = std::hypot(x, y);
        if (len > 1) { x /= len; y /= len; }
        joyX = x; joyY = y;
    } else if (p.role == R_LOOK || p.role == R_FIRE || p.role == R_FIRE_LEFT) {
        lookX += p.x - p.px;
        lookY += p.y - p.py;
    }
}

void gameUp(int id) {
    Pointer& p = ptr[id];
    if (p.role == R_JOY) joyX = joyY = 0;
    if (p.role == R_CROUCH && !save.crouchToggle) crouchOn = false;
    if (p.role == R_FIRE || p.role == R_FIRE_LEFT) tapFire = false;
    if (p.role == R_WHEEL && wheelPtr == id) {
        Actor& me = world.actors[0];
        if (wheelPick >= 0) world.select(me, wheelPick);
        else if (!wheelOpen) world.select(me, slotUsable(me.lastSlot) ? me.lastSlot : S_KNIFE);
        wheelPtr = -1;
        wheelOpen = false;
        wheelPick = -1;
    }
}

} // namespace

void appInit(Platform* p) {
    plat = p;
    static bool first = true;
    if (first) { save.load(p->dataDir()); std::srand(std::time(nullptr)); first = false; }
    gfx.init(p);
    mapMesh.clear();
    menuMesh.clear();
    if (screen == GAME || screen == PAUSE || screen == RESULT || (screen == SETTINGS && settingsFrom == PAUSE)) buildMap(world.map, mapMesh);
}

void appResize(int w, int h) {
    gfx.width = w; gfx.height = h;
    gfx.uiH = 720;
    gfx.uiW = 720.f * w / std::max(1, h);
}

void appPointer(int id, int action, float x, float y) {
    if (id < 0 || id >= 10) return;
    Pointer& p = ptr[id];
    float s = gfx.uiH / gfx.height;
    x *= s; y *= s;
    if (action == 0) {
        p = Pointer();
        p.down = true;
        p.x = p.sx = p.px = x; p.y = p.sy = p.py = y;
        p.role = R_UI;
        if (screen == GAME) gameDown(id);
        if (screen == EDITOR) {
            float W = gfx.uiW;
            if (!in(x, y, W / 2 - 300, 8, 600, editSel >= 0 ? 196 : 84))
                for (int i = HUD_COUNT - 1; i >= 0; i--) {
                    float cx, cy;
                    hudCentre(i, cx, cy);
                    if (std::hypot(x - cx, y - cy) <= save.hud[i].size / 2) { editSel = i; p.role = R_LOOK; break; }
                }
        }
        return;
    }
    if (!p.down) return;
    p.px = p.x; p.py = p.y;
    p.x = x; p.y = y;
    if (screen == GAME) gameMove(id);
    if (screen == EDITOR && p.role == R_LOOK && editSel >= 0) {
        HudItem& h = save.hud[editSel];
        h.x = std::max(.02f, std::min(.98f, h.x + (p.x - p.px) / gfx.uiW));
        h.y = std::max(.04f, std::min(.96f, h.y + (p.y - p.py) / gfx.uiH));
    }
    if (action >= 2) {
        if (p.role == R_UI && action == 2 && std::hypot(p.x - p.sx, p.y - p.sy) < 24) { clicked = true; clickX = p.x; clickY = p.y; }
        gameUp(id);
        p.down = false;
    }
}

bool appBack() {
    switch (screen) {
        case MENU: return false;
        case GAME: screen = PAUSE; break;
        case PAUSE: screen = GAME; break;
        case SETTINGS: screen = settingsFrom == PAUSE ? PAUSE : MENU; break;
        case EDITOR: screen = SETTINGS; break;
        case OPENING: screen = SCR_CASES; break;
        default: screen = MENU;
    }
    persist();
    return true;
}

void appPause() {
    if (screen == GAME) screen = PAUSE;
    for (int i = 0; i < 10; i++) if (ptr[i].down) { if (world.actors.size()) gameUp(i); ptr[i].down = false; }
    persist();
}

void appFrame(float dt) {
    dt = std::min(dt, .05f);
    clock_ += dt;
    bool match = screen == GAME || screen == PAUSE || screen == RESULT || (screen == SETTINGS && settingsFrom == PAUSE);
    if (screen == GAME) {
        control(dt);
        world.update(dt);
        if (world.over) finishMatch();
    }
    if (match) drawWorld();
    else drawMenuScene();
    gfx.begin2D();
    // A screen change made by one widget takes effect on the next frame.
    switch (screen) {
        case MENU: menuScreen(); break;
        case SETUP: setupScreen(); break;
        case INVENTORY: inventoryScreen(); break;
        case SCR_CASES: casesScreen(); break;
        case OPENING: openingScreen(dt); break;
        case SCR_RANKS: ranksScreen(); break;
        case SETTINGS: settingsScreen(); break;
        case EDITOR: editorScreen(); break;
        case GAME: drawHud(); break;
        case PAUSE: pauseScreen(); break;
        case RESULT: resultScreen(); break;
    }
    gfx.flush2D();
    clicked = false;
}
