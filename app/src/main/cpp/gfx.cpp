#include "gfx.h"
#include <algorithm>
#include <cstdint>
#include <cstring>
#define STB_IMAGE_IMPLEMENTATION
#define STBI_ONLY_JPEG
#include "third_party/stb_image.h"
#define STB_TRUETYPE_IMPLEMENTATION
#include "third_party/stb_truetype.h"

Mat4 Mat4::operator*(const Mat4& b) const {
    Mat4 r;
    for (int c = 0; c < 4; c++)
        for (int row = 0; row < 4; row++)
            r.m[c * 4 + row] = m[row] * b.m[c * 4] + m[4 + row] * b.m[c * 4 + 1] + m[8 + row] * b.m[c * 4 + 2] + m[12 + row] * b.m[c * 4 + 3];
    return r;
}
Mat4 Mat4::translate(float x, float y, float z) { Mat4 r; r.m[12] = x; r.m[13] = y; r.m[14] = z; return r; }
Mat4 Mat4::scale(float x, float y, float z) { Mat4 r; r.m[0] = x; r.m[5] = y; r.m[10] = z; return r; }
Mat4 Mat4::rotX(float a) { Mat4 r; r.m[5] = std::cos(a); r.m[6] = std::sin(a); r.m[9] = -std::sin(a); r.m[10] = std::cos(a); return r; }
Mat4 Mat4::rotY(float a) { Mat4 r; r.m[0] = std::cos(a); r.m[2] = -std::sin(a); r.m[8] = std::sin(a); r.m[10] = std::cos(a); return r; }
Mat4 Mat4::rotZ(float a) { Mat4 r; r.m[0] = std::cos(a); r.m[1] = std::sin(a); r.m[4] = -std::sin(a); r.m[5] = std::cos(a); return r; }
Mat4 Mat4::perspective(float fovY, float aspect, float zn, float zf) {
    Mat4 r;
    float f = 1 / std::tan(fovY / 2);
    r.m[0] = f / aspect; r.m[5] = f; r.m[10] = (zf + zn) / (zn - zf); r.m[11] = -1; r.m[14] = 2 * zf * zn / (zn - zf); r.m[15] = 0;
    return r;
}
Mat4 Mat4::lookAt(Vec3 eye, Vec3 target) {
    Vec3 f = (target - eye).normalized();
    Vec3 s = Vec3(-f.z, 0, f.x).normalized();
    Vec3 u(s.y * f.z - s.z * f.y, s.z * f.x - s.x * f.z, s.x * f.y - s.y * f.x);
    Mat4 r;
    r.m[0] = s.x; r.m[4] = s.y; r.m[8] = s.z;
    r.m[1] = u.x; r.m[5] = u.y; r.m[9] = u.z;
    r.m[2] = -f.x; r.m[6] = -f.y; r.m[10] = -f.z;
    return r * translate(-eye.x, -eye.y, -eye.z);
}

void Mesh::upload(const std::vector<Vertex>& v, const std::vector<unsigned short>& i) {
    glGenBuffers(1, &vbo);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, v.size() * sizeof(Vertex), v.data(), GL_STATIC_DRAW);
    glGenBuffers(1, &ibo);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo);
    glBufferData(GL_ELEMENT_ARRAY_BUFFER, i.size() * 2, i.data(), GL_STATIC_DRAW);
    count = (int)i.size();
}
void Mesh::free() {
    if (vbo) glDeleteBuffers(1, &vbo);
    if (ibo) glDeleteBuffers(1, &ibo);
    vbo = ibo = 0;
}

static GLuint program(const char* vs, const char* fs, std::initializer_list<const char*> attrs) {
    GLuint p = glCreateProgram();
    const char* src[2] = {vs, fs};
    for (int i = 0; i < 2; i++) {
        GLuint s = glCreateShader(i ? GL_FRAGMENT_SHADER : GL_VERTEX_SHADER);
        glShaderSource(s, 1, &src[i], nullptr);
        glCompileShader(s);
        glAttachShader(p, s);
    }
    int loc = 0;
    for (const char* a : attrs) glBindAttribLocation(p, loc++, a);
    glLinkProgram(p);
    return p;
}

static GLuint makeTexture(int w, int h, const unsigned char* rgba, bool repeat) {
    GLuint t;
    glGenTextures(1, &t);
    glBindTexture(GL_TEXTURE_2D, t);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
    bool pot = !(w & (w - 1)) && !(h & (h - 1));
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, pot ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
    GLint wrap = repeat && pot ? GL_REPEAT : GL_CLAMP_TO_EDGE;
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap);
    if (pot) glGenerateMipmap(GL_TEXTURE_2D);
    return t;
}

void Gfx::init(Platform* p) {
    platform = p;
    textures.clear(); guns.clear(); bodies.clear(); glyphs.clear();
    prog3 = program(
        "attribute vec3 aPos; attribute vec2 aUv; attribute float aShade; uniform mat4 uMvp;"
        "varying vec2 vUv; varying float vShade; varying vec3 vObj; varying float vDepth;"
        "void main(){ gl_Position=uMvp*vec4(aPos,1.0); vUv=aUv; vShade=aShade; vObj=aPos; vDepth=gl_Position.w; }",
        "precision mediump float; uniform sampler2D uTex; uniform vec4 uTint; uniform vec3 uFog; uniform vec2 uFogRange;"
        "uniform int uPattern; uniform vec3 uColA; uniform vec3 uColB;"
        "varying vec2 vUv; varying float vShade; varying vec3 vObj; varying float vDepth;"
        "void main(){ vec3 c=texture2D(uTex,vUv).rgb;"
        " if(uPattern>0){ float l=dot(c,vec3(0.3,0.6,0.1)); vec3 f=uColA;"
        "  if(uPattern==2){ float n=sin(vObj.z*31.0+sin(vObj.y*47.0)*2.0)+sin(vObj.y*29.0+vObj.z*17.0+vObj.x*40.0); f=n>0.2?uColA:uColB; }"
        "  else if(uPattern==3){ f=fract((vObj.z+vObj.y*1.5)*11.0)>0.5?uColA:uColB; }"
        "  else if(uPattern==4){ f=mix(uColA,uColB,clamp(vObj.z*2.2+0.35,0.0,1.0)); }"
        "  c=f*(0.35+l*1.3); }"
        " c*=uTint.rgb*vShade; float k=clamp((vDepth-uFogRange.x)/(uFogRange.y-uFogRange.x),0.0,1.0);"
        " gl_FragColor=vec4(mix(c,uFog,k),uTint.a); }",
        {"aPos", "aUv", "aShade"});
    prog2 = program(
        "attribute vec2 aPos; attribute vec2 aUv; attribute vec4 aCol; uniform mat4 uMvp; varying vec2 vUv; varying vec4 vCol;"
        "void main(){ gl_Position=uMvp*vec4(aPos,0.0,1.0); vUv=aUv; vCol=aCol; }",
        "precision mediump float; uniform sampler2D uTex; varying vec2 vUv; varying vec4 vCol;"
        "void main(){ gl_FragColor=vec4(vCol.rgb,vCol.a*texture2D(uTex,vUv).a); }",
        {"aPos", "aUv", "aCol"});
    uMvp = glGetUniformLocation(prog3, "uMvp");
    uTint = glGetUniformLocation(prog3, "uTint");
    uFog = glGetUniformLocation(prog3, "uFog");
    uFogRange = glGetUniformLocation(prog3, "uFogRange");
    uPattern = glGetUniformLocation(prog3, "uPattern");
    uColA = glGetUniformLocation(prog3, "uColA");
    uColB = glGetUniformLocation(prog3, "uColB");
    uMvp2 = glGetUniformLocation(prog2, "uMvp");
    unsigned char w[4] = {255, 255, 255, 255};
    white = makeTexture(1, 1, w, true);

    std::vector<Vertex> v;
    std::vector<unsigned short> idx;
    const float n[6][3] = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    const float light[6] = {0.82f, 0.7f, 1.0f, 0.55f, 0.9f, 0.76f};
    for (int f = 0; f < 6; f++) {
        int a = f / 2, b = (a + 1) % 3, c = (a + 2) % 3;
        unsigned short base = v.size();
        for (int k = 0; k < 4; k++) {
            float p3[3];
            p3[a] = n[f][a] * 0.5f;
            p3[b] = (k == 1 || k == 2) ? 0.5f : -0.5f;
            p3[c] = k >= 2 ? 0.5f : -0.5f;
            v.push_back({p3[0], p3[1], p3[2], 0, 0, light[f]});
        }
        for (int k : {0, 1, 2, 0, 2, 3}) idx.push_back(base + k);
    }
    cube.upload(v, idx);
    loadFont();
}

void Gfx::loadFont() {
    std::vector<unsigned char> ttf;
    platform->readAsset("font/ui.ttf", ttf);
    const int W = 1024, H = 1024;
    std::vector<unsigned char> atlas(W * H, 0);
    for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) atlas[y * W + x] = 255;
    stbtt_fontinfo info;
    stbtt_InitFont(&info, ttf.data(), 0);
    float sc = stbtt_ScaleForPixelHeight(&info, 56);
    int px = 8, py = 0, row = 0;
    std::vector<int> codes;
    for (int c = 32; c < 127; c++) codes.push_back(c);
    for (int c = 0x400; c < 0x460; c++) codes.push_back(c);
    codes.push_back(0x2014);
    for (int c : codes) {
        int gw = 0, gh = 0, xo = 0, yo = 0, adv, lsb;
        unsigned char* bmp = stbtt_GetCodepointBitmap(&info, 0, sc, c, &gw, &gh, &xo, &yo);
        stbtt_GetCodepointHMetrics(&info, c, &adv, &lsb);
        if (px + gw + 2 > W) { px = 0; py += row + 2; row = 0; }
        if (bmp) for (int y = 0; y < gh; y++) std::memcpy(&atlas[(py + y) * W + px], bmp + y * gw, gw);
        glyphs[c] = {px / float(W), py / float(H), (px + gw) / float(W), (py + gh) / float(H), (float)xo, (float)yo, (float)gw, (float)gh, adv * sc};
        px += gw + 2;
        row = std::max(row, gh);
        if (bmp) stbtt_FreeBitmap(bmp, nullptr);
    }
    std::vector<unsigned char> rgba(W * H * 4, 255);
    for (int i = 0; i < W * H; i++) rgba[i * 4 + 3] = atlas[i];
    font = makeTexture(W, H, rgba.data(), false);
}

GLuint Gfx::texture(const std::string& name) {
    if (name.empty()) return white;
    auto it = textures.find(name);
    if (it != textures.end()) return it->second;
    GLuint t = white;
    std::vector<unsigned char> data;
    if (platform->readAsset(name, data)) {
        int w, h, n;
        unsigned char* img = stbi_load_from_memory(data.data(), data.size(), &w, &h, &n, 4);
        if (img) { t = makeTexture(w, h, img, true); stbi_image_free(img); }
    }
    return textures[name] = t;
}

void Gfx::begin3D(float r, float g, float b) {
    glViewport(0, 0, width, height);
    fogColor[0] = r; fogColor[1] = g; fogColor[2] = b;
    glClearColor(r, g, b, 1);
    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
}

void Gfx::camera(const Mat4& pv, float fogStart, float fogEnd) {
    viewProj = pv;
    fogRange[0] = fogStart; fogRange[1] = fogEnd;
    glEnable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
}

void Gfx::draw(const Mesh& mesh, const Mat4& model, const std::string& tex, float r, float g, float b, float alpha, const Finish* finish) {
    if (!mesh.count) return;
    GLuint t = texture(tex);
    glUseProgram(prog3);
    Mat4 mvp = viewProj * model;
    glUniformMatrix4fv(uMvp, 1, GL_FALSE, mvp.m);
    glUniform4f(uTint, r, g, b, alpha);
    glUniform3fv(uFog, 1, fogColor);
    glUniform2fv(uFogRange, 1, fogRange);
    glUniform1i(uPattern, finish ? finish->pattern : 0);
    if (finish) { glUniform3fv(uColA, 1, finish->a); glUniform3fv(uColB, 1, finish->b); }
    glBindTexture(GL_TEXTURE_2D, t);
    glBindBuffer(GL_ARRAY_BUFFER, mesh.vbo);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, mesh.ibo);
    for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
    glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)12);
    glVertexAttribPointer(2, 1, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)20);
    glDrawElements(GL_TRIANGLES, mesh.count, GL_UNSIGNED_SHORT, 0);
}

void Gfx::box(const Mat4& parent, Vec3 c, Vec3 s, float r, float g, float b, float alpha) {
    draw(cube, parent * Mat4::translate(c.x, c.y, c.z) * Mat4::scale(s.x, s.y, s.z), "", r, g, b, alpha);
}

template <class T> static T take(const unsigned char*& p) { T v; std::memcpy(&v, p, sizeof(T)); p += sizeof(T); return v; }

std::vector<Part> Gfx::loadParts(const std::string& path, Gun3D* bounds) {
    std::vector<unsigned char> d;
    std::vector<Part> out;
    if (!platform->readAsset(path, d)) return out;
    const unsigned char* p = d.data();
    uint32_t parts = take<uint32_t>(p);
    for (uint32_t k = 0; k < parts; k++) {
        int len = take<uint8_t>(p);
        Part part;
        part.texture = "skins/" + std::string((const char*)p, len) + ".jpg";
        p += len;
        uint32_t nv = take<uint32_t>(p), ni = take<uint32_t>(p);
        std::vector<Vertex> v(nv);
        std::memcpy(v.data(), p, nv * sizeof(Vertex));
        p += nv * sizeof(Vertex);
        std::vector<unsigned short> idx(ni);
        std::memcpy(idx.data(), p, ni * 2);
        p += ni * 2;
        if (bounds) for (auto& q : v) {
            bounds->back = std::min(bounds->back, q.z); bounds->front = std::max(bounds->front, q.z);
            bounds->bottom = std::min(bounds->bottom, q.y); bounds->top = std::max(bounds->top, q.y);
        }
        part.mesh.upload(v, idx);
        out.push_back(part);
    }
    return out;
}

const Gun3D& Gfx::gun(const std::string& name) {
    auto it = guns.find(name);
    if (it != guns.end()) return it->second;
    Gun3D g;
    g.view = loadParts("guns/" + name + ".bin", &g);
    g.world = loadParts("guns/" + name + "_w.bin", nullptr);
    g.hands = loadParts("guns/" + name + "_hands.bin", nullptr);
    std::vector<unsigned char> d;
    if (platform->readAsset("guns/info.txt", d)) {
        std::string all((char*)d.data(), d.size());
        size_t at = all.find("\n" + name + " ");
        at = all.rfind(name + " ", 0) == 0 ? 0 : (at == std::string::npos ? at : at + 1);
        if (at != std::string::npos)
            sscanf(all.c_str() + at + name.size(), "%f %f %*f %f %f %f", &g.muzzleY, &g.muzzleZ, &g.offset.x, &g.offset.y, &g.offset.z);
    }
    return guns[name] = g;
}

const Body& Gfx::body(const std::string& path) {
    auto it = bodies.find(path);
    if (it != bodies.end()) return it->second;
    Body b;
    std::vector<unsigned char> d;
    if (platform->readAsset(path, d)) {
        const unsigned char* p = d.data();
        uint32_t nv = take<uint32_t>(p), nf = take<uint32_t>(p), nvar = take<uint32_t>(p);
        std::vector<float> uv(nv * 2);
        std::memcpy(uv.data(), p, nv * 8);
        p += nv * 8;
        std::vector<std::vector<unsigned short>> idx(nvar);
        for (auto& i : idx) { uint32_t n = take<uint32_t>(p); i.resize(n); std::memcpy(i.data(), p, n * 2); p += n * 2; }
        for (uint32_t f = 0; f < nf; f++) {
            Vec3 grip;
            grip.x = take<float>(p); grip.y = take<float>(p); grip.z = take<float>(p);
            b.grips.push_back(grip);
            std::vector<Vertex> v(nv);
            for (uint32_t k = 0; k < nv; k++) {
                float x = take<float>(p), y = take<float>(p), z = take<float>(p), s = take<float>(p);
                v[k] = {x, y, z, uv[k * 2], uv[k * 2 + 1], s};
            }
            for (uint32_t k = 0; k < nvar && k < 2; k++) { Mesh m; m.upload(v, idx[k]); b.frames[k].push_back(m); }
        }
    }
    return bodies[path] = b;
}

void Gfx::begin2D() {
    glViewport(0, 0, width, height);
    glDisable(GL_DEPTH_TEST);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    batch.clear();
}

void Gfx::flush2D() {
    if (batch.empty()) return;
    glUseProgram(prog2);
    Mat4 m;
    m.m[0] = 2 / uiW; m.m[5] = -2 / uiH; m.m[12] = -1; m.m[13] = 1;
    glUniformMatrix4fv(uMvp2, 1, GL_FALSE, m.m);
    glBindTexture(GL_TEXTURE_2D, font);
    glBindBuffer(GL_ARRAY_BUFFER, 0);
    for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, sizeof(V2), &batch[0].x);
    glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, sizeof(V2), &batch[0].u);
    glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, GL_TRUE, sizeof(V2), &batch[0].c);
    glDrawArrays(GL_TRIANGLES, 0, batch.size());
    batch.clear();
}

static const float WU = 2.0f / 1024; // inside the white block of the atlas

void Gfx::tri(float ax, float ay, float bx, float by, float cx, float cy, unsigned col) {
    V2 v{0, 0, WU, WU, {(unsigned char)(col >> 24), (unsigned char)(col >> 16), (unsigned char)(col >> 8), (unsigned char)col}};
    v.x = ax; v.y = ay; batch.push_back(v);
    v.x = bx; v.y = by; batch.push_back(v);
    v.x = cx; v.y = cy; batch.push_back(v);
}
void Gfx::quad(const float* p, unsigned c) { tri(p[0], p[1], p[2], p[3], p[4], p[5], c); tri(p[0], p[1], p[4], p[5], p[6], p[7], c); }
void Gfx::rect(float x, float y, float w, float h, unsigned c) { float p[8] = {x, y, x + w, y, x + w, y + h, x, y + h}; quad(p, c); }
void Gfx::line(float x0, float y0, float x1, float y1, float t, unsigned c) {
    float dx = x1 - x0, dy = y1 - y0, l = std::hypot(dx, dy);
    if (l < 0.01f) return;
    float nx = -dy / l * t / 2, ny = dx / l * t / 2;
    float p[8] = {x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny};
    quad(p, c);
}
void Gfx::sector(float x, float y, float r0, float r1, float a0, float a1, unsigned c) {
    int n = std::max(3, (int)(std::fabs(a1 - a0) * 12));
    for (int i = 0; i < n; i++) {
        float a = a0 + (a1 - a0) * i / n, b = a0 + (a1 - a0) * (i + 1) / n;
        float p[8] = {x + std::cos(a) * r0, y + std::sin(a) * r0, x + std::cos(a) * r1, y + std::sin(a) * r1,
                      x + std::cos(b) * r1, y + std::sin(b) * r1, x + std::cos(b) * r0, y + std::sin(b) * r0};
        quad(p, c);
    }
}
void Gfx::circle(float x, float y, float r, unsigned c) { sector(x, y, 0, r, 0, 6.2832f, c); }
void Gfx::ring(float x, float y, float r, float t, unsigned c) { sector(x, y, r - t, r, 0, 6.2832f, c); }

static int nextCode(const std::string& s, size_t& i) {
    unsigned char c = s[i++];
    if (c < 0x80) return c;
    int n = c >= 0xE0 ? 2 : 1;
    int v = c & (n == 2 ? 0x0F : 0x1F);
    while (n-- && i < s.size()) v = (v << 6) | (s[i++] & 0x3F);
    return v;
}

float Gfx::textWidth(const std::string& s, float size) {
    float w = 0;
    for (size_t i = 0; i < s.size();) w += glyphs[nextCode(s, i)].adv;
    return w * size / 44;
}

void Gfx::text(const std::string& s, float x, float y, float size, unsigned col, int align) {
    float k = size / 44;
    if (align) x -= textWidth(s, size) * (align == 1 ? 0.5f : 1);
    float base = y + size * 0.36f;
    for (size_t i = 0; i < s.size();) {
        const Glyph& g = glyphs[nextCode(s, i)];
        float x0 = x + g.xoff * k, y0 = base + g.yoff * k, x1 = x0 + g.w * k, y1 = y0 + g.h * k;
        V2 v[4] = {{x0, y0, g.u0, g.v0, {0}}, {x1, y0, g.u1, g.v0, {0}}, {x1, y1, g.u1, g.v1, {0}}, {x0, y1, g.u0, g.v1, {0}}};
        for (auto& q : v) { q.c[0] = col >> 24; q.c[1] = col >> 16; q.c[2] = col >> 8; q.c[3] = col; }
        for (int t : {0, 1, 2, 0, 2, 3}) batch.push_back(v[t]);
        x += g.adv * k;
    }
}

void Gfx::icon(const std::string& name, float x, float y, float w, float h, const Finish* finish, float spin) {
    flush2D();
    const Gun3D& g = gun(name);
    float s = height / uiH;
    int vw = w * s, vh = h * s;
    glViewport(x * s, height - (y + h) * s, vw, vh);
    glEnable(GL_DEPTH_TEST);
    glClear(GL_DEPTH_BUFFER_BIT);
    float len = std::max(0.1f, g.front - g.back);
    float aspect = w / h;
    // Fit the side view: half-height in world units, orthographic.
    float half = std::max(len * 0.54f / aspect, (g.top - g.bottom) * 0.56f);
    Mat4 ortho;
    ortho.m[0] = 1 / (half * aspect); ortho.m[5] = 1 / half; ortho.m[10] = -0.2f;
    Mat4 model = Mat4::rotY(1.5708f + spin) * Mat4::translate(0, -(g.top + g.bottom) / 2, -(g.front + g.back) / 2);
    Mat4 saved = viewProj;
    float fr = fogRange[0], fe = fogRange[1];
    viewProj = ortho; fogRange[0] = 1e6f; fogRange[1] = 2e6f;
    for (const Part& p : g.view) {
        bool body = p.texture.find("brass") == std::string::npos && p.texture.find("lens") == std::string::npos;
        draw(p.mesh, model, p.texture, 1.25f, 1.25f, 1.25f, 1, body ? finish : nullptr);
    }
    viewProj = saved; fogRange[0] = fr; fogRange[1] = fe;
    begin2D();
}
