#include "world.h"
#include <algorithm>
#include <cstdlib>
#include <queue>

static const float PI = 3.14159265f;

static void block(GameMap& m, float x, float z, float w, float d, float h, const char* tex, float y = 0, float r = 1, float g = 1, float b = 1) {
    m.boxes.push_back({{x - w / 2, y, z - d / 2}, {x + w / 2, y + h, z + d / 2}, tex, r, g, b});
}

GameMap makeMap(int index) {
    GameMap m;
    m.name = MAP_NAMES[index];
    auto border = [&](float hx, float hz, float h, const char* t) {
        block(m, 0, -hz - .5f, hx * 2 + 2, 1, h, t);
        block(m, 0, hz + .5f, hx * 2 + 2, 1, h, t);
        block(m, -hx - .5f, 0, 1, hz * 2, h, t);
        block(m, hx + .5f, 0, 1, hz * 2, h, t);
    };
    if (index == 0) {
        m.halfX = 30; m.halfZ = 30; m.floorTex = "tex/cobble.jpg";
        m.sky[0] = .62f; m.sky[1] = .8f; m.sky[2] = .94f;
        border(30, 30, 6, "tex/stonewall.jpg");
        for (float x : {-11.f, 11.f}) {
            block(m, x, -13, 2, 10, 4, "tex/plaster.jpg");
            block(m, x, 2, 2, 12, 4, "tex/plaster.jpg");
            block(m, x, 15, 2, 6, 4, "tex/plaster.jpg");
            block(m, x, 2, 2.4f, 12.4f, .4f, "tex/planks.jpg", 4);
        }
        block(m, -4, 0, 3, 3, 1.2f, "tex/crate.jpg");
        block(m, 5, 6, 2, 2, 2, "tex/crate.jpg");
        block(m, -6, -9, 6, 1.5f, 3.5f, "tex/plaster.jpg");
        block(m, 6, -9, 6, 1.5f, 3.5f, "tex/plaster.jpg");
        block(m, 0, -9, 6, 1.5f, .6f, "tex/planks.jpg", 2.9f);
        for (float s : {-1.f, 1.f}) {
            float x = s * 21;
            block(m, x - 3, 13, 2, 2, 1.2f, "tex/crate.jpg");
            block(m, x + 2, 17, 2, 2, 2, "tex/crate.jpg");
            block(m, x + 3.8f, 17, 1.4f, 1.4f, 1, "tex/crate.jpg");
            block(m, x, 7, 6, 1, 1.4f, "tex/stonewall.jpg");
            block(m, x + s * 4, -4, 5, 4, 3, "tex/plaster.jpg");
            block(m, x - s * 3, -15, 2, 3, 1.2f, "tex/crate.jpg");
        }
        block(m, 0, 17, 8, 3, 3, "tex/plaster.jpg");
        for (Box& b : m.boxes)
            if (std::string(b.tex) != "tex/crate.jpg") { b.r *= 1.12f; b.g *= .95f; b.b *= .7f; }
        m.spawn[0] = {0, 0, -26}; m.spawn[1] = {0, 0, 25};
    } else if (index == 1) {
        m.halfX = 18; m.halfZ = 18; m.floorTex = "tex/concrete.jpg";
        m.sky[0] = .45f; m.sky[1] = .66f; m.sky[2] = .86f;
        border(18, 18, 5, "tex/blocks.jpg");
        block(m, 0, 0, 4, 4, 3, "tex/container.jpg", 0, 1.1f, .85f, .3f);
        for (float sx : {-1.f, 1.f}) for (float sz : {-1.f, 1.f}) {
            bool red = sx * sz > 0;
            block(m, sx * 9, sz * 6, 5, 2.4f, 2.6f, "tex/container.jpg", 0, red ? 1.1f : .45f, red ? .45f : .65f, red ? .4f : 1.1f);
            block(m, sx * 4, sz * 9, 2, 2, 1.2f, "tex/crate.jpg");
            block(m, sx * 14, sz * 11, 2, 2, 2, "tex/crate.jpg");
        }
        block(m, -13, 0, 2, 5, 1.4f, "tex/blocks.jpg");
        block(m, 13, 0, 2, 5, 1.4f, "tex/blocks.jpg");
        m.spawn[0] = {0, 0, -15}; m.spawn[1] = {0, 0, 15};
    } else {
        m.halfX = 28; m.halfZ = 24; m.floorTex = "tex/concrete.jpg";
        m.sky[0] = .17f; m.sky[1] = .19f; m.sky[2] = .22f;
        border(28, 24, 8, "tex/sheet.jpg");
        block(m, 0, 0, 3, 18, 2.4f, "tex/plate.jpg", .9f, 1.3f, 1.35f, 1.4f);
        block(m, 0, 1, 20, 3, .5f, "tex/plate.jpg", 2.2f, 1.3f, 1.35f, 1.4f);
        block(m, 0, -8, 8, 1.6f, .4f, "tex/plate.jpg", 2.4f, 1.3f, 1.35f, 1.4f);
        block(m, 0, -8.5f, .5f, 2, 2.6f, "tex/sheet.jpg", 3.3f, 1.4f, .6f, .35f);
        for (float z : {-5.f, 5.f}) block(m, 0, z, .6f, .6f, .9f, "tex/plate.jpg");
        for (float s : {-1.f, 1.f}) {
            float x = s * 23;
            block(m, x + s * 3, 0, 4, 20, .3f, "tex/plate.jpg", 2.5f);
            for (float z : {-8.f, 8.f}) for (int i = 0; i < 7; i++) block(m, x - s * 4.2f + s * i * .7f, z, .7f, 2.4f, .4f * (i + 1), "tex/plate.jpg");
            block(m, s * 14, 12, 3, 3, 2.4f, "tex/crate.jpg");
            block(m, s * 14, -12, 3, 3, 2.4f, "tex/crate.jpg");
            block(m, s * 8, 16, 2, 2, 1.2f, "tex/crate.jpg");
            block(m, s * 8, -16, 2, 2, 1.2f, "tex/crate.jpg");
            block(m, s * 14, 0, 2, 6, 1.3f, "tex/container.jpg");
        }
        m.spawn[0] = {0, 0, -21}; m.spawn[1] = {0, 0, 21};
    }
    return m;
}

float World::rnd() const { return std::rand() / (float)RAND_MAX; }

void World::play(int id, Vec3 at) {
    if (!sound || actors.empty()) return;
    float v = 1 - at.flat(actors[0].pos) / 55;
    if (v > 0.05f) sound(id, v);
}

bool World::free(float x, float y, float z, float height, float r) const {
    for (const Box& b : map.boxes)
        if (x + r > b.lo.x && x - r < b.hi.x && z + r > b.lo.z && z - r < b.hi.z && y + height > b.lo.y && y < b.hi.y - 0.001f) return false;
    return true;
}

// Distance along a ray to the first wall or the floor, capped at max.
static float rayBox(Vec3 o, Vec3 d, Vec3 lo, Vec3 hi) {
    float near = 0, far = 1e9f;
    const float po[3] = {o.x, o.y, o.z}, pd[3] = {d.x, d.y, d.z}, pl[3] = {lo.x, lo.y, lo.z}, ph[3] = {hi.x, hi.y, hi.z};
    for (int i = 0; i < 3; i++) {
        if (std::fabs(pd[i]) < 1e-6f) { if (po[i] < pl[i] || po[i] > ph[i]) return -1; continue; }
        float a = (pl[i] - po[i]) / pd[i], b = (ph[i] - po[i]) / pd[i];
        if (a > b) std::swap(a, b);
        near = std::max(near, a);
        far = std::min(far, b);
        if (near > far) return -1;
    }
    return near;
}

float World::raycast(Vec3 o, Vec3 d, float max) const {
    float best = max;
    if (d.y < -1e-5f) best = std::min(best, -o.y / d.y);
    for (const Box& b : map.boxes) {
        float t = rayBox(o, d, b.lo, b.hi);
        if (t >= 0 && t < best) best = t;
    }
    return best;
}

bool World::visible(Vec3 a, Vec3 b) const {
    Vec3 d = b - a;
    float len = d.length();
    d = d.normalized();
    if (raycast(a, d, len) < len - 0.05f) return false;
    for (const Cloud& c : clouds) {
        if (c.age < 1) continue;
        float t = std::max(0.f, std::min(len, (c.pos - a).dot(d)));
        if ((a + d * t - c.pos).length() < 2.6f) return false;
    }
    return true;
}

static Vec3 direction(float yaw, float pitch) { return {std::sin(yaw) * std::cos(pitch), std::sin(pitch), std::cos(yaw) * std::cos(pitch)}; }
static float wrap(float a) { return std::remainder(a, 2 * PI); }

void World::start(int mapIndex, int gameMode, int teamSize, int level, const Save& save) {
    map = makeMap(mapIndex);
    mode = gameMode; difficulty = level;
    actors.clear(); grenades.clear(); clouds.clear(); fx.clear(); feed.clear();
    score[0] = score[1] = 0; round = 1; over = false; winner = -1; pause = 0;
    playerKills = playerHeads = playerDeaths = 0; hitMarker = hurt = 0;
    buildNav();
    const char* names[] = {"Гром", "Лис", "Кедр", "Волк", "Барс", "Шторм", "Ястреб", "Мороз", "Ворон"};
    const int primaries[] = {8, 10, 5, 4, 9, 6, 11, 8, 13};
    int bots = 0;
    for (int team = 0; team < 2; team++) for (int i = 0; i < teamSize; i++) {
        Actor a;
        a.team = team;
        bool player = team == 0 && i == 0;
        a.name = player ? "Вы" : names[bots % 9];
        int prim = player ? save.primary : primaries[std::rand() % 9];
        int pist = player ? save.pistol : 1 + std::rand() % 2;
        a.guns[S_PRIMARY].weapon = prim;
        a.guns[S_PISTOL].weapon = pist;
        a.guns[S_KNIFE].weapon = 0;
        if (!player) bots++;
        actors.push_back(a);
    }
    for (Actor& a : actors) spawn(a);
    time = mode == 0 ? 300 : 115;
    freeze = 3;
}

void World::spawn(Actor& a) {
    int index = &a - actors.data(), n = actors.size() / 2, k = index % n;
    Vec3 base = map.spawn[a.team];
    a.pos = {base.x + (k - (n - 1) / 2.f) * 2.2f, 0, base.z};
    for (int i = 0; i < 40 && !free(a.pos.x, 0, a.pos.z, 1.8f); i++) a.pos.x = base.x + (rnd() - .5f) * 16;
    a.vel = {};
    a.yaw = a.team == 0 ? 0 : PI;
    a.pitch = a.kick = 0;
    a.hp = 100; a.alive = true; a.height = 1.8f;
    a.cooldown = a.reloading = a.flash = 0;
    a.enemy = -1; a.path.clear(); a.hasInterest = false;
    for (Gun& g : a.guns) { g.ammo = WEAPONS[g.weapon].magazine; g.reserve = WEAPONS[g.weapon].reserve; }
    for (int& g : a.grenades) g = 1;
    a.slot = S_PRIMARY; a.lastSlot = S_PISTOL; a.equip = 0.4f;
}

void World::newRound() {
    round++;
    grenades.clear(); clouds.clear(); fx.clear();
    for (Actor& a : actors) spawn(a);
    time = 115; freeze = 3;
}

void World::select(Actor& a, int slot) {
    if (slot == a.slot || !a.alive) return;
    if (slot >= S_FRAG && a.grenades[slot - S_FRAG] <= 0) return;
    a.lastSlot = a.slot;
    a.slot = slot;
    a.reloading = 0;
    a.equip = 0.45f;
}

void World::reload(Actor& a) {
    if (a.slot >= S_KNIFE || a.reloading > 0) return;
    Gun& g = a.gun();
    if (g.ammo >= a.weapon().magazine || g.reserve <= 0) return;
    a.reloading = a.weapon().reload;
    if (&a == &actors[0]) play(SND_RELOAD, a.pos);
}

void World::move(Actor& a, float dt) {
    const Command& c = a.cmd;
    float want = c.crouch ? 1.25f : 1.8f;
    if (want < a.height || free(a.pos.x, a.pos.y, a.pos.z, want)) a.height = want;
    float speed = a.weapon().speed * (a.height < 1.5f ? 0.5f : 1) * (c.aim ? 0.6f : 1);
    float f = c.forward, s = c.strafe, len = std::hypot(f, s);
    if (len > 1) { f /= len; s /= len; }
    float wx = std::sin(a.yaw) * f - std::cos(a.yaw) * s, wz = std::cos(a.yaw) * f + std::sin(a.yaw) * s;
    float k = std::min(1.f, dt * (a.ground ? 14.f : 2.5f));
    a.vel.x += (wx * speed - a.vel.x) * k;
    a.vel.z += (wz * speed - a.vel.z) * k;
    a.vel.y -= 16 * dt;
    if (c.jump && a.ground) { a.vel.y = 5.6f; a.ground = false; }
    for (int axis = 0; axis < 2; axis++) {
        float nx = a.pos.x + (axis == 0 ? a.vel.x * dt : 0), nz = a.pos.z + (axis == 1 ? a.vel.z * dt : 0);
        if (free(nx, a.pos.y, nz, a.height)) { a.pos.x = nx; a.pos.z = nz; continue; }
        bool stepped = false;
        if (a.ground) for (float up = 0.1f; up <= 0.46f; up += 0.05f)
            if (free(nx, a.pos.y + up, nz, a.height)) { a.pos = {nx, a.pos.y + up, nz}; stepped = true; break; }
        if (!stepped) (axis == 0 ? a.vel.x : a.vel.z) = 0;
    }
    float ny = a.pos.y + a.vel.y * dt;
    a.ground = false;
    if (ny <= 0) { a.pos.y = 0; a.vel.y = 0; a.ground = true; }
    else if (free(a.pos.x, ny, a.pos.z, a.height)) a.pos.y = ny;
    else {
        if (a.vel.y < 0) {
            float top = 0;
            for (const Box& b : map.boxes)
                if (a.pos.x + .35f > b.lo.x && a.pos.x - .35f < b.hi.x && a.pos.z + .35f > b.lo.z && a.pos.z - .35f < b.hi.z && b.hi.y <= a.pos.y + 0.01f)
                    top = std::max(top, b.hi.y);
            a.pos.y = top;
            a.ground = true;
        }
        a.vel.y = 0;
    }
    float moved = std::hypot(a.vel.x, a.vel.z);
    if (a.ground && moved > 1) {
        float before = a.walk;
        a.walk += moved * dt * 2.2f;
        if ((int)(before / PI) != (int)(a.walk / PI) && a.height > 1.5f) play(SND_STEP, a.pos);
    }
}

void World::damage(int v, int from, int amount, bool head, const char* weapon) {
    Actor& t = actors[v];
    if (!t.alive) return;
    t.hp -= amount;
    if (from == 0 && v != 0) { hitMarker = 0.18f; headMarker = head; play(head ? SND_HEADSHOT : SND_HIT, actors[0].pos); }
    if (v == 0) {
        hurt = 0.8f;
        Vec3 d = actors[from].pos - t.pos;
        hurtAngle = wrap(std::atan2(d.x, d.z) - t.yaw);
    } else if (actors[v].enemy < 0 && actors[from].team != t.team) {
        t.interest = actors[from].pos;
        t.hasInterest = true;
    }
    if (t.hp > 0) return;
    t.hp = 0; t.alive = false; t.deaths++; t.respawn = 3;
    if (from != v) actors[from].kills++;
    feed.push_back({actors[from].name, t.name, weapon, actors[from].team, head, 0});
    if (from == 0 && v != 0) { playerKills++; if (head) playerHeads++; }
    if (v == 0) playerDeaths++;
    if (mode == 0 && from != v) score[actors[from].team]++;
}

void World::shoot(Actor& a) {
    const Weapon& w = a.weapon();
    Gun& g = a.gun();
    int me = &a - actors.data();
    a.cooldown = w.delay;
    a.shotAge = 0;
    if (w.kind != KNIFE) g.ammo--;
    play(w.sound, a.pos);
    float moving = std::hypot(a.vel.x, a.vel.z) / 5 + (a.ground ? 0 : 1.5f);
    float spread = w.spread * (1 + moving * 1.5f) * (a.cmd.aim ? (w.kind == SNIPER ? 0.04f : 0.55f) : 1) * (a.height < 1.5f ? 0.7f : 1);
    Vec3 eye = a.eye();
    for (int p = 0; p < w.pellets; p++) {
        Vec3 dir = direction(a.yaw + (rnd() - .5f) * spread * 2, a.pitch + a.kick + (rnd() - .5f) * spread * 2);
        float reach = w.kind == KNIFE ? 2.1f : 120;
        float wall = raycast(eye, dir, reach), best = wall;
        int hit = -1;
        bool head = false;
        for (size_t i = 0; i < actors.size(); i++) {
            const Actor& o = actors[i];
            if (!o.alive || o.team == a.team) continue;
            float r = w.kind == KNIFE ? 0.6f : 0.34f;
            float th = rayBox(eye, dir, o.pos + Vec3(-.18f, o.height - .34f, -.18f), o.pos + Vec3(.18f, o.height + .02f, .18f));
            float tb = rayBox(eye, dir, o.pos + Vec3(-r, 0, -r), o.pos + Vec3(r, o.height - .34f, r));
            if (th >= 0 && th < best) { best = th; hit = i; head = true; }
            if (tb >= 0 && tb < best) { best = tb; hit = i; head = false; }
        }
        if (w.kind != KNIFE) {
            Vec3 right(-std::cos(a.yaw), 0, std::sin(a.yaw));
            fx.push_back({eye + dir * 0.8f + right * 0.18f + Vec3(0, -.14f, 0), eye + dir * best, 0, 0});
            if (hit < 0 && wall < reach) fx.push_back({eye + dir * (wall - .03f), {}, 0, 1});
        }
        if (hit >= 0) {
            float falloff = w.kind == SHOTGUN ? std::max(0.25f, 1 - best / 30) : 1;
            int amount = w.damage * falloff * (head && w.kind != KNIFE ? 4 : 1);
            damage(hit, me, amount, head && w.kind != KNIFE, w.title);
        }
    }
    a.kick += w.recoil;
    if (w.kind == KNIFE) a.swing = 0;
    for (size_t i = 1; i < actors.size(); i++) {
        Actor& o = actors[i];
        if (o.team != a.team && o.enemy < 0 && w.kind != KNIFE && o.pos.flat(a.pos) < 24) { o.interest = a.pos; o.hasInterest = true; }
    }
}

void World::combat(Actor& a, float dt) {
    a.cooldown -= dt;
    a.equip -= dt;
    a.shotAge += dt;
    a.swing += dt;
    a.flash = std::max(0.f, a.flash - dt);
    a.kick *= std::max(0.f, 1 - dt * 7);
    if (a.reloading > 0) {
        a.reloading -= dt;
        if (a.reloading <= 0) {
            Gun& g = a.gun();
            int take = std::min(a.weapon().magazine - g.ammo, g.reserve);
            g.ammo += take; g.reserve -= take;
        }
    }
    bool press = a.cmd.fire && !a.triggerHeld;
    if (a.equip <= 0) {
        if (a.grenadeSlot()) {
            // Throw when the trigger is released.
            if (!a.cmd.fire && a.triggerHeld) {
                int type = a.slot - S_FRAG;
                a.grenades[type]--;
                grenades.push_back({type, int(&a - actors.data()), a.eye(), direction(a.yaw, a.pitch + .12f) * 14 + a.vel, type == 2 ? 2.5f : 1.8f});
                select(a, a.guns[S_PRIMARY].ammo + a.guns[S_PRIMARY].reserve > 0 ? S_PRIMARY : S_KNIFE);
            }
        } else if (a.cmd.fire && a.cooldown <= 0 && a.reloading <= 0) {
            const Weapon& w = a.weapon();
            if (w.kind != KNIFE && a.gun().ammo <= 0) reload(a);
            else if (w.autoFire || press) shoot(a);
        }
    }
    a.triggerHeld = a.cmd.fire;
}

void World::updateGrenades(float dt) {
    for (Grenade& g : grenades) {
        g.timer -= dt;
        g.vel.y -= 12 * dt;
        float* p[3] = {&g.pos.x, &g.pos.y, &g.pos.z};
        float* v[3] = {&g.vel.x, &g.vel.y, &g.vel.z};
        for (int i = 0; i < 3; i++) {
            float old = *p[i];
            *p[i] += *v[i] * dt;
            if (g.pos.y < 0.06f || !free(g.pos.x, g.pos.y, g.pos.z, 0.12f, 0.08f)) {
                *p[i] = old;
                *v[i] *= -0.45f;
                g.vel = g.vel * 0.8f;
            }
        }
        if (g.timer > 0) continue;
        if (g.type == 0) {
            fx.push_back({g.pos, {}, 0, 2});
            play(SND_EXPLOSION, g.pos);
            for (size_t i = 0; i < actors.size(); i++) {
                Actor& o = actors[i];
                Vec3 chest = o.pos + Vec3(0, 1, 0);
                float d = (chest - g.pos).length();
                bool own = (int)i == g.owner;
                if (o.alive && d < 7 && (own || o.team != actors[g.owner].team) && visible(g.pos + Vec3(0, .2f, 0), chest))
                    damage(i, g.owner, 110 * (1 - d / 7), false, "Осколочная");
            }
        } else if (g.type == 1) {
            play(SND_EXPLOSION, g.pos);
            for (Actor& o : actors) {
                Vec3 d = g.pos + Vec3(0, .2f, 0) - o.eye();
                if (!o.alive || d.length() > 22 || !visible(o.eye(), g.pos + Vec3(0, .2f, 0))) continue;
                float facing = d.normalized().dot(direction(o.yaw, o.pitch));
                o.flash = std::max(o.flash, facing > 0.3f ? 3.0f : 0.7f);
            }
        } else clouds.push_back({g.pos + Vec3(0, 1, 0), 0});
    }
    grenades.erase(std::remove_if(grenades.begin(), grenades.end(), [](const Grenade& g) { return g.timer <= 0; }), grenades.end());
}

void World::buildNav() {
    gw = map.halfX * 2; gh = map.halfZ * 2;
    floorGrid.assign(gw * gh, -1);
    for (int i = 0; i < gw * gh; i++) {
        float x = i % gw - map.halfX + .5f, z = i / gw - map.halfZ + .5f;
        std::vector<float> hs{0};
        for (const Box& b : map.boxes) if (x > b.lo.x - .2f && x < b.hi.x + .2f && z > b.lo.z - .2f && z < b.hi.z + .2f) hs.push_back(b.hi.y);
        std::sort(hs.begin(), hs.end());
        for (float y : hs) if (y <= 1.3f && free(x, y, z, 1.8f)) { floorGrid[i] = y; break; }
    }
}

std::vector<Vec3> World::findPath(Vec3 from, Vec3 to) const {
    auto cell = [&](Vec3 p) {
        int x = std::max(0, std::min(gw - 1, int(p.x + map.halfX))), z = std::max(0, std::min(gh - 1, int(p.z + map.halfZ)));
        int start = z * gw + x;
        if (floorGrid[start] >= 0) return start;
        for (int r = 1; r <= 6; r++) for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
            int a = x + dx, b = z + dz;
            if (a >= 0 && a < gw && b >= 0 && b < gh && floorGrid[b * gw + a] >= 0) return b * gw + a;
        }
        return start;
    };
    int start = cell(from), goal = cell(to);
    std::vector<int> cost(gw * gh, 1 << 30), parent(gw * gh, -1);
    typedef std::pair<int, int> Node;
    std::priority_queue<Node, std::vector<Node>, std::greater<Node>> open;
    cost[start] = 0;
    open.push({0, start});
    while (!open.empty()) {
        int i = open.top().second;
        open.pop();
        if (i == goal) break;
        int x = i % gw, z = i / gw;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            int a = x + dx, b = z + dz;
            if ((!dx && !dz) || a < 0 || a >= gw || b < 0 || b >= gh) continue;
            int n = b * gw + a;
            if (floorGrid[n] < 0 || floorGrid[n] - floorGrid[i] > .45f) continue;
            if (dx && dz && (floorGrid[z * gw + a] < 0 || floorGrid[b * gw + x] < 0)) continue;
            int c = cost[i] + (dx && dz ? 14 : 10);
            if (c < cost[n]) {
                cost[n] = c;
                parent[n] = i;
                open.push({c + (std::abs(goal % gw - a) + std::abs(goal / gw - b)) * 9, n});
            }
        }
    }
    std::vector<Vec3> out;
    for (int i = goal; i != start && parent[i] >= 0; i = parent[i])
        out.push_back({i % gw - map.halfX + .5f, floorGrid[i], i / gw - map.halfZ + .5f});
    std::reverse(out.begin(), out.end());
    return out;
}

void World::bot(int index, float dt) {
    static const float reaction[] = {.8f, .5f, .3f, .18f}, error[] = {.11f, .065f, .035f, .018f}, turn[] = {3, 4.5f, 6.5f, 9}, headAim[] = {0, .08f, .22f, .45f};
    Actor& me = actors[index];
    Command& c = me.cmd;
    c = Command();
    me.look -= dt;
    if (me.look <= 0) {
        me.look = .12f + rnd() * .05f;
        int best = -1;
        float bestD = 60;
        if (me.flash < .6f) for (size_t i = 0; i < actors.size(); i++) {
            Actor& o = actors[i];
            if (!o.alive || o.team == me.team) continue;
            Vec3 d = o.pos - me.pos;
            float dist = me.pos.flat(o.pos);
            if (dist >= bestD) continue;
            if (std::fabs(wrap(std::atan2(d.x, d.z) - me.yaw)) > 1.25f && dist > 4 && (int)i != me.enemy) continue;
            if (!visible(me.eye(), o.eye()) && !visible(me.eye(), o.pos + Vec3(0, .9f, 0))) continue;
            best = i; bestD = dist;
        }
        if (best != me.enemy) {
            if (best < 0 && me.enemy >= 0 && actors[me.enemy].alive) { me.interest = actors[me.enemy].pos; me.hasInterest = true; }
            me.enemy = best;
            me.seen = 0;
            me.aimX = (rnd() - .5f) * error[difficulty] * 3;
            me.aimY = (rnd() - .5f) * error[difficulty] * 2;
        }
    }
    auto turnTo = [&](float yaw, float pitch) {
        float step = turn[difficulty] * dt;
        me.yaw = wrap(me.yaw + std::max(-step, std::min(step, wrap(yaw - me.yaw))));
        me.pitch += std::max(-step, std::min(step, pitch - me.pitch));
    };
    if (me.enemy >= 0 && actors[me.enemy].alive) {
        const Actor& t = actors[me.enemy];
        me.seen += dt;
        bool head = ((index * 7 + t.deaths * 3) % 10) / 10.f < headAim[difficulty];
        Vec3 d = t.pos + Vec3(0, head ? t.height - .18f : t.height * .6f, 0) - me.eye();
        float yaw = std::atan2(d.x, d.z) + me.aimX, pitch = std::atan2(d.y, std::hypot(d.x, d.z)) + me.aimY;
        turnTo(yaw, pitch - me.kick);
        me.aimX *= 1 - std::min(1.f, dt * 1.2f);
        me.aimY *= 1 - std::min(1.f, dt * 1.2f);
        if (rnd() < dt * 4) { me.aimX += (rnd() - .5f) * error[difficulty]; me.aimY += (rnd() - .5f) * error[difficulty] * .6f; }
        float dist = me.pos.flat(t.pos);
        if (me.slot == S_KNIFE) {
            c.forward = 1;
            c.fire = dist < 2;
            select(me, S_PRIMARY);
            return;
        }
        if (me.slot < S_KNIFE && me.gun().ammo == 0) {
            if (me.slot == S_PRIMARY && dist < 15 && me.guns[S_PISTOL].ammo > 0) select(me, S_PISTOL);
            else if (me.gun().reserve > 0) reload(me);
            else select(me, me.slot == S_PRIMARY ? S_PISTOL : S_KNIFE);
        }
        c.aim = me.weapon().kind == SNIPER;
        if (me.seen > reaction[difficulty] && std::fabs(wrap(yaw - me.yaw)) < .12f) {
            c.fire = dist < 14 || std::fmod(me.seen, .7f) < .4f;
            if (!me.weapon().autoFire && me.triggerHeld) c.fire = false;
        }
        me.strafeTime -= dt;
        if (me.strafeTime <= 0) { me.strafeTime = .4f + rnd() * .8f; me.strafeDir = int(rnd() * 3) - 1; }
        c.strafe = me.strafeDir * (difficulty > 0 ? 1 : .4f);
        c.forward = dist > 18 ? 1 : 0;
        c.crouch = difficulty > 1 && dist > 10 && std::fmod(me.seen, 2.f) > 1.3f;
        return;
    }
    // Travel towards a noise, the enemy side or a random point.
    me.repath -= dt;
    if (me.gun().ammo < me.weapon().magazine / 2) reload(me);
    if (me.slot != S_PRIMARY && me.guns[S_PRIMARY].ammo + me.guns[S_PRIMARY].reserve > 0) select(me, S_PRIMARY);
    if (me.step >= me.path.size() || me.repath <= 0) {
        Vec3 goal;
        if (me.hasInterest) { goal = me.interest; me.hasInterest = false; }
        else if (rnd() < .5f) goal = map.spawn[1 - me.team];
        else goal = {(rnd() - .5f) * map.halfX * 1.8f, 0, (rnd() - .5f) * map.halfZ * 1.8f};
        me.path = findPath(me.pos, goal);
        me.step = 0;
        me.repath = 6 + rnd() * 4;
    }
    if (me.step < me.path.size()) {
        Vec3 d = me.path[me.step] - me.pos;
        if (std::hypot(d.x, d.z) < .45f) { me.step++; return; }
        turnTo(std::atan2(d.x, d.z), 0);
        if (std::fabs(wrap(std::atan2(d.x, d.z) - me.yaw)) < .8f) c.forward = 1;
        me.stuck += dt;
        if (me.stuck > .6f) {
            if (me.pos.flat(me.last) < .4f) { c.jump = true; me.repath = 0; }
            me.last = me.pos;
            me.stuck = 0;
        }
    }
}

void World::update(float dt) {
    for (Fx& f : fx) f.age += dt;
    fx.erase(std::remove_if(fx.begin(), fx.end(), [](const Fx& f) { return f.age > (f.kind == 0 ? .06f : f.kind == 1 ? 4.f : .35f); }), fx.end());
    for (Feed& f : feed) f.age += dt;
    feed.erase(std::remove_if(feed.begin(), feed.end(), [](const Feed& f) { return f.age > 5; }), feed.end());
    for (Cloud& c : clouds) c.age += dt;
    clouds.erase(std::remove_if(clouds.begin(), clouds.end(), [](const Cloud& c) { return c.age > 12; }), clouds.end());
    hitMarker = std::max(0.f, hitMarker - dt);
    hurt = std::max(0.f, hurt - dt);
    if (over) return;
    if (pause > 0) { pause -= dt; if (pause <= 0) newRound(); return; }
    bool frozen = freeze > 0;
    if (frozen) freeze -= dt;
    else time -= dt;
    for (size_t i = 0; i < actors.size(); i++) {
        Actor& a = actors[i];
        if (!a.alive) {
            if (mode == 0) { a.respawn -= dt; if (a.respawn <= 0) spawn(a); }
            continue;
        }
        if (i > 0) bot(i, dt);
        if (frozen) { a.cmd.forward = a.cmd.strafe = 0; a.cmd.jump = a.cmd.fire = false; }
        move(a, dt);
        combat(a, dt);
    }
    updateGrenades(dt);
    if (mode == 0) {
        if (score[0] >= 40 || score[1] >= 40 || time <= 0) { over = true; winner = score[0] == score[1] ? -1 : score[0] > score[1] ? 0 : 1; }
        return;
    }
    int alive[2] = {0, 0};
    for (const Actor& a : actors) if (a.alive) alive[a.team]++;
    int won = -2;
    if (!alive[0] || !alive[1]) won = alive[0] ? 0 : alive[1] ? 1 : -1;
    else if (time <= 0) won = alive[0] == alive[1] ? -1 : alive[0] > alive[1] ? 0 : 1;
    if (won == -2) return;
    if (won >= 0) score[won]++;
    if (score[0] >= 5 || score[1] >= 5) { over = true; winner = score[0] > score[1] ? 0 : 1; }
    else pause = 3;
}
