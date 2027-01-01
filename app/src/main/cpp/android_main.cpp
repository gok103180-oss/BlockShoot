#include <EGL/egl.h>
#include <aaudio/AAudio.h>
#include <android/asset_manager.h>
#include <android/input.h>
#include <android/window.h>
#include <android_native_app_glue.h>
#include <atomic>
#include <cmath>
#include <cstdlib>
#include <ctime>
#include "platform.h"

// ------------------------------------------------------------- synthesised sounds
namespace {
struct Voice { std::atomic<int> id{-1}; float volume = 0; int pos = 0; };
Voice voices[12];
AAudioStream* stream = nullptr;
std::atomic<bool> audioBroken{false};
const int RATE = 44100;

float sample(int id, float t, float noise) {
    auto tone = [t](float f) { return std::sin(6.28318f * f * t); };
    switch (id) {
        case SND_SHOT_PISTOL: return t > .18f ? 0 : (noise * .7f + tone(180) * .4f) * std::exp(-t * 32);
        case SND_SHOT_RIFLE: return t > .22f ? 0 : (noise * .8f + tone(110) * .5f) * std::exp(-t * 24);
        case SND_SHOT_SHOTGUN: return t > .35f ? 0 : (noise + tone(70) * .6f) * std::exp(-t * 15);
        case SND_SHOT_SNIPER: return t > .6f ? 0 : (noise + tone(55) * .8f) * std::exp(-t * 8);
        case SND_KNIFE: return t > .15f ? 0 : noise * .3f * std::sin(t / .15f * 3.14159f);
        case SND_RELOAD: return t > .3f ? 0 : noise * .35f * (std::exp(-t * 60) + (t > .18f ? std::exp(-(t - .18f) * 60) : 0));
        case SND_HIT: return t > .06f ? 0 : tone(900) * .35f * std::exp(-t * 60);
        case SND_HEADSHOT: return t > .25f ? 0 : tone(1900) * .45f * std::exp(-t * 16);
        case SND_EXPLOSION: return t > .9f ? 0 : (noise * .8f + tone(45)) * std::exp(-t * 5);
        case SND_CLICK: return t > .04f ? 0 : tone(600) * .3f * std::exp(-t * 90);
        case SND_TICK: return t > .03f ? 0 : tone(1300) * .3f * std::exp(-t * 120);
        case SND_REWARD: return t > .6f ? 0 : tone(t < .15f ? 523 : t < .3f ? 659 : 784) * .3f * std::exp(-t * 3);
        case SND_STEP: return t > .08f ? 0 : noise * .16f * std::exp(-t * 55);
    }
    return 0;
}

aaudio_data_callback_result_t mix(AAudioStream*, void*, void* data, int32_t frames) {
    float* out = (float*)data;
    static unsigned seed = 1;
    static float low = 0;
    for (int i = 0; i < frames; i++) {
        seed = seed * 1103515245u + 12345u;
        low += (((seed >> 16) & 1023) / 511.5f - 1 - low) * .45f;
        float sum = 0;
        for (Voice& v : voices) {
            int id = v.id.load(std::memory_order_acquire);
            if (id < 0) continue;
            sum += sample(id, v.pos / float(RATE), low) * v.volume;
            if (++v.pos > RATE) v.id.store(-1, std::memory_order_release);
        }
        out[i] = sum > 1 ? 1 : sum < -1 ? -1 : sum;
    }
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void closeAudio() {
    if (!stream) return;
    AAudioStream_requestStop(stream);
    AAudioStream_close(stream);
    stream = nullptr;
}

void openAudio() {
    closeAudio();
    audioBroken = false;
    AAudioStreamBuilder* b;
    if (AAudio_createStreamBuilder(&b) != AAUDIO_OK) return;
    AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_FLOAT);
    AAudioStreamBuilder_setChannelCount(b, 1);
    AAudioStreamBuilder_setSampleRate(b, RATE);
    AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setDataCallback(b, mix, nullptr);
    AAudioStreamBuilder_setErrorCallback(b, [](AAudioStream*, void*, aaudio_result_t) { audioBroken = true; }, nullptr);
    if (AAudioStreamBuilder_openStream(b, &stream) == AAUDIO_OK) AAudioStream_requestStart(stream);
    AAudioStreamBuilder_delete(b);
}

// ------------------------------------------------------------- platform
struct Android : Platform {
    android_app* app;
    bool readAsset(const std::string& path, std::vector<unsigned char>& out) override {
        AAsset* a = AAssetManager_open(app->activity->assetManager, path.c_str(), AASSET_MODE_BUFFER);
        if (!a) return false;
        out.resize(AAsset_getLength(a));
        bool ok = AAsset_read(a, out.data(), out.size()) == (int)out.size();
        AAsset_close(a);
        return ok;
    }
    std::string dataDir() override { return app->activity->internalDataPath; }
    void sound(int id, float volume) override {
        for (Voice& v : voices)
            if (v.id.load(std::memory_order_acquire) < 0) {
                v.volume = volume;
                v.pos = 0;
                v.id.store(id, std::memory_order_release);
                return;
            }
    }
} platform;

EGLDisplay display = EGL_NO_DISPLAY;
EGLContext context = EGL_NO_CONTEXT;
EGLSurface surface = EGL_NO_SURFACE;
EGLConfig config;
bool focused = false, resumed = false;

void dropSurface() {
    if (surface == EGL_NO_SURFACE) return;
    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(display, surface);
    surface = EGL_NO_SURFACE;
}

void makeSurface(android_app* app) {
    if (display == EGL_NO_DISPLAY) {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        eglInitialize(display, nullptr, nullptr);
        EGLint attr[] = {EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
                         EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 24, EGL_NONE};
        EGLint n = 0;
        eglChooseConfig(display, attr, &config, 1, &n);
        if (!n) { attr[11] = 16; eglChooseConfig(display, attr, &config, 1, &n); }
    }
    surface = eglCreateWindowSurface(display, config, app->window, nullptr);
    bool fresh = context == EGL_NO_CONTEXT;
    if (fresh) {
        EGLint ca[] = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE};
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, ca);
    }
    eglMakeCurrent(display, surface, surface, context);
    if (fresh) appInit(&platform);
}

void onCommand(android_app* app, int32_t cmd) {
    switch (cmd) {
        case APP_CMD_INIT_WINDOW: if (app->window) makeSurface(app); break;
        case APP_CMD_TERM_WINDOW: dropSurface(); break;
        case APP_CMD_GAINED_FOCUS: focused = true; break;
        case APP_CMD_LOST_FOCUS: focused = false; appPause(); break;
        case APP_CMD_RESUME: resumed = true; openAudio(); break;
        case APP_CMD_PAUSE: resumed = false; appPause(); closeAudio(); break;
    }
}

int32_t onInput(android_app* app, AInputEvent* e) {
    if (context == EGL_NO_CONTEXT) return 0;
    if (AInputEvent_getType(e) == AINPUT_EVENT_TYPE_KEY) {
        if (AKeyEvent_getKeyCode(e) != AKEYCODE_BACK) return 0;
        if (AKeyEvent_getAction(e) == AKEY_EVENT_ACTION_UP && !appBack()) ANativeActivity_finish(app->activity);
        return 1;
    }
    if (AInputEvent_getType(e) != AINPUT_EVENT_TYPE_MOTION) return 0;
    int action = AMotionEvent_getAction(e), kind = action & AMOTION_EVENT_ACTION_MASK;
    size_t index = (action & AMOTION_EVENT_ACTION_POINTER_INDEX_MASK) >> AMOTION_EVENT_ACTION_POINTER_INDEX_SHIFT;
    auto send = [e](size_t i, int type) { appPointer(AMotionEvent_getPointerId(e, i), type, AMotionEvent_getX(e, i), AMotionEvent_getY(e, i)); };
    if (kind == AMOTION_EVENT_ACTION_DOWN || kind == AMOTION_EVENT_ACTION_POINTER_DOWN) send(index, 0);
    else if (kind == AMOTION_EVENT_ACTION_UP || kind == AMOTION_EVENT_ACTION_POINTER_UP) send(index, 2);
    else if (kind == AMOTION_EVENT_ACTION_MOVE || kind == AMOTION_EVENT_ACTION_CANCEL)
        for (size_t i = 0; i < AMotionEvent_getPointerCount(e); i++) send(i, kind == AMOTION_EVENT_ACTION_MOVE ? 1 : 3);
    return 1;
}

// Hides the system bars. Activity callbacks run on the UI thread, which is where views may be touched.
void (*glueFocus)(ANativeActivity*, int) = nullptr;
void onFocus(ANativeActivity* activity, int hasFocus) {
    glueFocus(activity, hasFocus);
    if (!hasFocus) return;
    JNIEnv* env = activity->env;
    jclass activityClass = env->GetObjectClass(activity->clazz);
    jobject window = env->CallObjectMethod(activity->clazz, env->GetMethodID(activityClass, "getWindow", "()Landroid/view/Window;"));
    jobject view = env->CallObjectMethod(window, env->GetMethodID(env->GetObjectClass(window), "getDecorView", "()Landroid/view/View;"));
    // immersive sticky, fullscreen, no navigation, stable layout
    env->CallVoidMethod(view, env->GetMethodID(env->GetObjectClass(view), "setSystemUiVisibility", "(I)V"), 0x1000 | 4 | 2 | 0x100 | 0x200 | 0x400);
    env->DeleteLocalRef(view);
    env->DeleteLocalRef(window);
    env->DeleteLocalRef(activityClass);
}
} // namespace

extern "C" void gameOnCreate(ANativeActivity* activity, void* state, size_t size) {
    ANativeActivity_onCreate(activity, state, size);
    glueFocus = activity->callbacks->onWindowFocusChanged;
    activity->callbacks->onWindowFocusChanged = onFocus;
    ANativeActivity_setWindowFlags(activity, AWINDOW_FLAG_KEEP_SCREEN_ON | AWINDOW_FLAG_FULLSCREEN, 0);
}

void android_main(android_app* app) {
    platform.app = app;
    app->onAppCmd = onCommand;
    app->onInputEvent = onInput;
    context = EGL_NO_CONTEXT;
    surface = EGL_NO_SURFACE;
    display = EGL_NO_DISPLAY;
    timespec last{};
    clock_gettime(CLOCK_MONOTONIC, &last);
    while (true) {
        int events;
        android_poll_source* source;
        bool drawing = surface != EGL_NO_SURFACE && focused && resumed;
        while (ALooper_pollOnce(drawing ? 0 : -1, nullptr, &events, (void**)&source) >= 0) {
            if (source) source->process(app, source);
            if (app->destroyRequested) {
                closeAudio();
                dropSurface();
                if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
                if (display != EGL_NO_DISPLAY) eglTerminate(display);
                return;
            }
            drawing = surface != EGL_NO_SURFACE && focused && resumed;
        }
        if (!drawing) continue;
        if (audioBroken) openAudio(); // headphones plugged or unplugged
        timespec now;
        clock_gettime(CLOCK_MONOTONIC, &now);
        float dt = (now.tv_sec - last.tv_sec) + (now.tv_nsec - last.tv_nsec) / 1e9f;
        last = now;
        EGLint w = 0, h = 0;
        eglQuerySurface(display, surface, EGL_WIDTH, &w);
        eglQuerySurface(display, surface, EGL_HEIGHT, &h);
        appResize(w, h);
        appFrame(dt);
        if (!eglSwapBuffers(display, surface) && eglGetError() == EGL_CONTEXT_LOST) {
            dropSurface();
            eglDestroyContext(display, context);
            context = EGL_NO_CONTEXT;
            if (app->window) makeSurface(app);
        }
    }
}
