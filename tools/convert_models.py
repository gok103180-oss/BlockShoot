"""Converts Kenney CC0 OBJ models into the small binary buffers the game loads."""
import os, struct, sys
from PIL import Image

src, out = sys.argv[1], sys.argv[2]
os.makedirs(out + '/guns', exist_ok=True)
os.makedirs(out + '/agent', exist_ok=True)

def obj(path):
    V, T, faces, group, mat = [], [], [], None, None
    for line in open(path):
        p = line.split()
        if not p: continue
        if p[0] == 'v': V.append([float(x) for x in p[1:4]])
        elif p[0] == 'vt': T.append([float(x) for x in p[1:3]])
        elif p[0] == 'g': group = p[1]
        elif p[0] == 'usemtl': mat = p[1]
        elif p[0] == 'f':
            c = []
            for t in p[1:]:
                i = t.split('/')
                c.append((V[int(i[0]) - 1], T[int(i[1]) - 1] if len(i) > 1 and i[1] else (0, 0)))
            for k in range(1, len(c) - 1): faces.append((group, mat, [c[0], c[k], c[k + 1]]))
    return faces

def shade(a, b, c):
    u = [b[i] - a[i] for i in range(3)]; v = [c[i] - a[i] for i in range(3)]
    n = [u[1]*v[2] - u[2]*v[1], u[2]*v[0] - u[0]*v[2], u[0]*v[1] - u[1]*v[0]]
    l = sum(x*x for x in n) ** .5 or 1
    x, y, z = [q / l for q in n]
    return min(1.0, max(0.5, 0.78 + 0.22*y + 0.06*z - 0.08*abs(x)))

# name: (source, grip y, grip z, scale)
GUNS = {
    'pistol': ('pistol', -.007, -.014, 7), 'silenced': ('pistolSilencer', -.007, -.014, 7),
    'uzi': ('uzi', -.007, -.007, 7), 'smg': ('uziLong', -.012, -.010, 7), 'mp5': ('uziLongSilencer', -.012, -.010, 7),
    'shotgun': ('shotgun', -.005, -.014, 8), 'shotgun_short': ('shotgunShort', -.005, -.014, 8),
    'rifle': ('machinegun', -.011, -.018, 7), 'rifle_heavy': ('machinegunLauncher', -.011, -.018, 7),
    'sniper': ('sniper', -.011, -.041, 7), 'sniper_camo': ('sniperCamo', -.011, -.041, 6.5),
    'knife': ('knife_sharp', -.017, 0, 6.5), 'frag': ('grenade', 0, 0, 9),
    'smoke': ('grenadeSmoke', 0, 0, 9), 'flash': ('grenadeFlash', 0, 0, 9),
}

def colors(path):
    out, cur = {}, None
    for line in open(path):
        p = line.split()
        if p[:1] == ['newmtl']: cur = p[1]
        if p[:1] == ['Kd']: out[cur] = [float(x) for x in p[1:4]]
    return out

def write_gun(name, source, gy, gz, scale, recolor=None):
    base = f'{src}/weaponpack_assets/Models/{source}'
    kd = colors(base + '.mtl')
    data = bytearray()
    for _, mat, corners in obj(base + '.obj'):
        pts = []
        for p, _uv in corners:
            x, y, z = p
            y, z = y - gy, z - gz
            if name == 'knife': y, z = -(z), y          # blade points forward
            pts.append((x * scale, y * scale, z * scale))
        col = kd[mat]
        if recolor: col = recolor(col)
        s = shade(*pts)
        for p in pts: data += struct.pack('<6f', *p, *[c * s for c in col])
    open(f'{out}/guns/{name}.bin', 'wb').write(data)

for name, spec in GUNS.items(): write_gun(name, *spec)
# AK: same rifle with wooden furniture.
write_gun('ak', *GUNS['rifle'], recolor=lambda c: [.55, .33, .17] if abs(c[0] - .267) < .02 and abs(c[2] - .267) < .02 else c)

S = 0.1125   # model is 16 units tall, the actor 1.8 m
PIVOTS = {'Head1': ('head', 0, 12), 'Body1': ('body', 0, 6), 'ArmLeft1': ('arm_left', 3, 11),
          'ArmRight1': ('arm_right', -3, 11), 'LegLeft1': ('leg_left', 1, 6), 'LegRight1': ('leg_right', -1, 6)}
chars = f'{src}/kenney_blockycharacters_updated'
parts = {}
for group, _, corners in obj(chars + '/Models/Non-rigged/advancedCharacter.obj'):
    name, px, py = PIVOTS[group]
    pts = [((p[0] - px) * S, (p[1] - py) * S, p[2] * S) for p, _ in corners]
    s = shade(*pts)
    for p, (_, uv) in zip(pts, corners):
        parts.setdefault(name, bytearray()).extend(struct.pack('<6f', *p, uv[0], 1 - uv[1], s))
for name, data in parts.items(): open(f'{out}/agent/{name}.bin', 'wb').write(data)

for i, skin in enumerate(['soldier', 'manAlternative', 'adventurer', 'womanAlternative']):
    im = Image.open(f'{chars}/Skins/Advanced/skin_{skin}.png').convert('RGB')
    im.resize((512, 512), Image.LANCZOS).save(f'{out}/agent/skin{i}.png', optimize=True)
open(out + '/CREDITS.txt', 'w').write('Models and skins: Kenney (kenney.nl), Weapon Pack and Blocky Characters, CC0.\n')
