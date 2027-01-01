#pragma once
#include <functional>
#include <string>
#include <vector>
#include "data.h"

struct Box { Vec3 lo, hi; const char* tex; float r, g, b; };
struct GameMap {
    std::string name;
    float halfX, halfZ;
    const char* floorTex;
    float sky[3];
    std::vector<Box> boxes;
    Vec3 spawn[2];
};
inline const char* MAP_NAMES[] = {"Sandstone", "BlockSize", "Hangar"};
GameMap makeMap(int index);

enum Slot { S_PRIMARY, S_PISTOL, S_KNIFE, S_FRAG, S_FLASH, S_SMOKE, SLOT_COUNT };

struct Gun { int weapon = 0, ammo = 0, reserve = 0; };

struct Command { float forward = 0, strafe = 0; bool fire = false, jump = false, crouch = false, aim = false; };

struct Actor {
    std::string name;
    int team = 0;
    Vec3 pos, vel;
    float yaw = 0, pitch = 0, kick = 0, height = 1.8f;
    int hp = 100, kills = 0, deaths = 0;
    bool alive = true, ground = true, triggerHeld = false;
    Command cmd;
    Gun guns[3];
    int grenades[3] = {1, 1, 1};
    int slot = S_PRIMARY, lastSlot = S_PISTOL;
    float cooldown = 0, reloading = 0, equip = 0, respawn = 0, flash = 0, walk = 0, shotAge = 9, swing = 9;
    // bot state
    int enemy = -1;
    float seen = 0, look = 0, strafeTime = 0, strafeDir = 1, aimX = 0, aimY = 0, repath = 0, stuck = 0;
    std::vector<Vec3> path;
    size_t step = 0;
    Vec3 interest, last;
    bool hasInterest = false;

    Vec3 eye() const { return pos + Vec3(0, height - 0.2f, 0); }
    bool grenadeSlot() const { return slot >= S_FRAG; }
    Gun& gun() { return guns[slot < 3 ? slot : S_KNIFE]; }
    const Weapon& weapon() const { return WEAPONS[guns[slot < 3 ? slot : S_KNIFE].weapon]; }
};

struct Grenade { int type, owner; Vec3 pos, vel; float timer; };
struct Cloud { Vec3 pos; float age; };
struct Fx { Vec3 a, b; float age; int kind; }; // 0 tracer, 1 impact, 2 explosion
struct Feed { std::string killer, victim, weapon; int team; bool head; float age; };

struct World {
    GameMap map;
    std::vector<Actor> actors; // 0 is the player
    std::vector<Grenade> grenades;
    std::vector<Cloud> clouds;
    std::vector<Fx> fx;
    std::vector<Feed> feed;
    int mode = 0;       // 0 team deathmatch, 1 elimination rounds
    int difficulty = 1;
    int score[2] = {0, 0};
    int round = 1;
    float time = 300, freeze = 3, pause = 0;
    bool over = false;
    int winner = -1;
    // Player feedback, read and cleared by the interface.
    float hitMarker = 0, hurt = 0, hurtAngle = 0;
    bool headMarker = false;
    int playerKills = 0, playerHeads = 0, playerDeaths = 0;
    std::function<void(int, float)> sound;

    void start(int mapIndex, int gameMode, int teamSize, int level, const Save& save);
    void update(float dt);
    void select(Actor& a, int slot);
    void reload(Actor& a);
    bool visible(Vec3 a, Vec3 b) const;

private:
    std::vector<float> floorGrid;
    int gw = 0, gh = 0;
    bool free(float x, float y, float z, float height, float radius = 0.35f) const;
    void move(Actor& a, float dt);
    void spawn(Actor& a);
    void newRound();
    void combat(Actor& a, float dt);
    void shoot(Actor& a);
    void damage(int victim, int attacker, int amount, bool head, const char* weapon);
    void updateGrenades(float dt);
    void bot(int index, float dt);
    void buildNav();
    std::vector<Vec3> findPath(Vec3 from, Vec3 to) const;
    float raycast(Vec3 o, Vec3 d, float max) const;
    float rnd() const;
    void play(int id, Vec3 at);
};
