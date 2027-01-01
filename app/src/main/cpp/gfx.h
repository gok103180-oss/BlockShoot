#pragma once
#include <GLES2/gl2.h>
#include <cmath>
#include <map>
#include <string>
#include <vector>
#include "platform.h"

struct Vec3 {
    float x = 0, y = 0, z = 0;
    Vec3() = default;
    Vec3(float a, float b, float c) : x(a), y(b), z(c) {}
    Vec3 operator+(const Vec3& o) const { return {x + o.x, y + o.y, z + o.z}; }
    Vec3 operator-(const Vec3& o) const { return {x - o.x, y - o.y, z - o.z}; }
    Vec3 operator*(float k) const { return {x * k, y * k, z * k}; }
    float dot(const Vec3& o) const { return x * o.x + y * o.y + z * o.z; }
    float length() const { return std::sqrt(dot(*this)); }
    Vec3 normalized() const { float l = length(); return l < 1e-5f ? Vec3() : *this * (1 / l); }
    float flat(const Vec3& o) const { return std::hypot(x - o.x, z - o.z); }
};

// Column-major 4x4, as OpenGL expects.
struct Mat4 {
    float m[16] = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    Mat4 operator*(const Mat4& b) const;
    static Mat4 translate(float x, float y, float z);
    static Mat4 scale(float x, float y, float z);
    static Mat4 rotX(float a);
    static Mat4 rotY(float a);
    static Mat4 rotZ(float a);
    static Mat4 perspective(float fovY, float aspect, float zn, float zf);
    static Mat4 lookAt(Vec3 eye, Vec3 target);
};

struct Vertex { float x, y, z, u, v, shade; };

struct Mesh {
    GLuint vbo = 0, ibo = 0;
    int count = 0;
    void upload(const std::vector<Vertex>& v, const std::vector<unsigned short>& i);
    void free();
};

struct Part { std::string texture; Mesh mesh; };

struct Gun3D { std::vector<Part> view, world, hands; float muzzleY = 0, muzzleZ = 0, back = 0, front = 0, bottom = 0, top = 0; Vec3 offset; };

struct Body { std::vector<Mesh> frames[2]; std::vector<Vec3> grips; };

// Weapon finish: pattern 0 none, 1 solid, 2 camo, 3 stripes, 4 fade.
struct Finish { int pattern = 0; float a[3] = {1, 1, 1}; float b[3] = {1, 1, 1}; };

struct Gfx {
    Platform* platform = nullptr;
    int width = 1, height = 1;
    float uiW = 1280, uiH = 720;

    void init(Platform* p);
    // 3D
    void begin3D(float r, float g, float b);
    void camera(const Mat4& projView, float fogStart, float fogEnd);
    void draw(const Mesh& mesh, const Mat4& model, const std::string& texture, float r = 1, float g = 1, float b = 1,
              float alpha = 1, const Finish* finish = nullptr);
    void box(const Mat4& parent, Vec3 center, Vec3 size, float r, float g, float b, float alpha = 1);
    const Gun3D& gun(const std::string& name);
    const Body& body(const std::string& path);
    // 2D, in a virtual space 720 units tall
    void begin2D();
    void flush2D();
    void rect(float x, float y, float w, float h, unsigned color);            // 0xRRGGBBAA
    void quad(const float* xy4, unsigned color);
    void line(float x0, float y0, float x1, float y1, float thick, unsigned color);
    void circle(float x, float y, float r, unsigned color);
    void ring(float x, float y, float r, float thick, unsigned color);
    void sector(float x, float y, float r0, float r1, float a0, float a1, unsigned color);
    float textWidth(const std::string& s, float size);
    // align: 0 left, 1 centre, 2 right. y is the middle of the line.
    void text(const std::string& s, float x, float y, float size, unsigned color, int align = 0);
    // Weapon drawn side-on inside a 2D rectangle (inventory cards, wheel).
    void icon(const std::string& gunName, float x, float y, float w, float h, const Finish* finish, float spin = 0);

private:
    struct V2 { float x, y, u, v; unsigned char c[4]; };
    struct Glyph { float u0, v0, u1, v1, xoff, yoff, w, h, adv; };
    GLuint prog3 = 0, prog2 = 0, white = 0, font = 0;
    GLint uMvp = -1, uTint = -1, uFog = -1, uFogRange = -1, uPattern = -1, uColA = -1, uColB = -1, uMvp2 = -1;
    Mat4 viewProj;
    float fogColor[3] = {0, 0, 0}, fogRange[2] = {40, 120};
    std::vector<V2> batch;
    std::map<int, Glyph> glyphs;
    std::map<std::string, GLuint> textures;
    std::map<std::string, Gun3D> guns;
    std::map<std::string, Body> bodies;
    Mesh cube;
    GLuint texture(const std::string& name);
    void loadFont();
    std::vector<Part> loadParts(const std::string& path, Gun3D* bounds);
    void tri(float ax, float ay, float bx, float by, float cx, float cy, unsigned color);
};
