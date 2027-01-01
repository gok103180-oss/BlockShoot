#pragma once
#include <string>
#include <vector>

// Everything the game needs from the host. Android and the desktop screenshot tool implement it.
struct Platform {
    virtual bool readAsset(const std::string& path, std::vector<unsigned char>& out) = 0;
    virtual std::string dataDir() = 0;
    virtual void sound(int id, float volume) { (void)id; (void)volume; }
    virtual void quit() {}
    virtual ~Platform() = default;
};

enum SoundId { SND_SHOT_PISTOL, SND_SHOT_RIFLE, SND_SHOT_SHOTGUN, SND_SHOT_SNIPER, SND_KNIFE, SND_RELOAD,
               SND_HIT, SND_HEADSHOT, SND_EXPLOSION, SND_CLICK, SND_TICK, SND_REWARD, SND_STEP, SND_COUNT };

void appInit(Platform* p);          // call with a current GL context
void appResize(int w, int h);
void appFrame(float dt);
void appPointer(int id, int action, float x, float y); // action: 0 down, 1 move, 2 up, 3 cancel
bool appBack();                     // false when the app should close
void appPause();
