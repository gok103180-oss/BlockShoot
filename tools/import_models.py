"""Builds the game's weapon, hand and soldier meshes from the CC0 models of JedBorseth/shooter.

usage: python3 import_models.py <dir with godot/assets contents> <app assets dir> [preview dir]

The source directory also needs the per-weapon .json marker files (muzzle and grip points).
"""
import glob, io, json, os, struct, sys
import numpy as np
from PIL import Image, ImageDraw

SRC, OUT = sys.argv[1], sys.argv[2]
PREVIEW = sys.argv[3] if len(sys.argv) > 3 else None

# ------------------------------------------------------------------ glTF
CT = {5120: np.int8, 5121: np.uint8, 5122: np.int16, 5123: np.uint16, 5125: np.uint32, 5126: np.float32}
NC = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}


class GLB:
    def __init__(self, path):
        d = open(os.path.join(SRC, path), 'rb').read()
        n = struct.unpack('<I', d[12:16])[0]
        self.j = json.loads(d[20:20 + n])
        o = 20 + n
        self.bin = d[o + 8:o + 8 + struct.unpack('<I', d[o:o + 4])[0]]
        self.nodes = self.j['nodes']
        self.parent = {c: i for i, x in enumerate(self.nodes) for c in x.get('children', [])}

    def acc(self, i):
        a = self.j['accessors'][i]
        v = self.j['bufferViews'][a['bufferView']]
        t, c = CT[a['componentType']], NC[a['type']]
        size = t().itemsize * c
        off = v.get('byteOffset', 0) + a.get('byteOffset', 0)
        stride = v.get('byteStride') or size
        raw = np.frombuffer(self.bin, np.uint8, (a['count'] - 1) * stride + size, off)
        out = raw[np.arange(a['count'])[:, None] * stride + np.arange(size)].copy().view(t).reshape(a['count'], c)
        if a.get('normalized'):
            out = out.astype(np.float32) / np.iinfo(t).max
        return out

    def globals(self, over=None):
        over = over or {}
        cache = {}

        def get(i):
            if i not in cache:
                m = local(self.nodes[i], over.get(self.nodes[i].get('name'), {}))
                cache[i] = get(self.parent[i]) @ m if i in self.parent else m
            return cache[i]
        return [get(i) for i in range(len(self.nodes))]

    def sample(self, anim, t):
        """Local transforms of every animated node at time t (seconds, looping)."""
        a = next(x for x in self.j['animations'] if x['name'] == anim)
        length = max(self.acc(s['input'])[-1, 0] for s in a['samplers'])
        t = t % length
        pose = {}
        for c in a['channels']:
            s = a['samplers'][c['sampler']]
            times, vals = self.acc(s['input'])[:, 0], self.acc(s['output'])
            k = int(np.searchsorted(times, t, 'right')) - 1
            k = max(0, min(k, len(times) - 1))
            n = min(k + 1, len(times) - 1)
            f = 0 if n == k else (t - times[k]) / (times[n] - times[k])
            v0, v1 = vals[k].astype(float), vals[n].astype(float)
            if c['target']['path'] == 'rotation' and v0 @ v1 < 0:
                v1 = -v1
            v = v0 + (v1 - v0) * f
            if c['target']['path'] == 'rotation':
                v /= np.linalg.norm(v)
            pose.setdefault(self.nodes[c['target']['node']]['name'], {})[c['target']['path']] = v
        return pose, length


def quat(q):
    x, y, z, w = q
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def local(node, over):
    if 'matrix' in node and not over:
        return np.array(node['matrix']).reshape(4, 4).T
    m = np.eye(4)
    m[:3, :3] = quat(over.get('rotation', node.get('rotation', [0, 0, 0, 1]))) * np.array(
        over.get('scale', node.get('scale', [1, 1, 1])))
    m[:3, 3] = over.get('translation', node.get('translation', [0, 0, 0]))
    return m


def unit(v):
    v = np.array(v, float)
    return v / (np.linalg.norm(v) or 1)


def xform(m, p):
    return p @ m[:3, :3].T + m[:3, 3]


LIGHT = unit((0.35, 1.0, -0.45))


def shade(normals):
    n = normals / (np.linalg.norm(normals, axis=1, keepdims=True) + 1e-9)
    return np.clip(0.72 + 0.2 * n[:, 1] + 0.38 * np.maximum(0, n @ LIGHT) ** 2, 0.4, 1.3)


# ------------------------------------------------------------------ output
textures = {}


def save_texture(name, image, size, gamma=1.0, tint=None):
    im = image.convert('RGB').resize((size, size), Image.LANCZOS)
    a = (np.asarray(im, np.float32) / 255) ** gamma
    if tint is not None:
        a = a * np.array(tint, np.float32)
    im = Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8))
    os.makedirs(OUT + '/skins', exist_ok=True)
    im.save(f'{OUT}/skins/{name}.jpg', quality=88)
    textures[name] = np.asarray(im)


def load(path):
    return Image.open(os.path.join(SRC, path))


def pack_part(texture, verts, idx):
    """verts: n x 6 (x, y, z, u, v, shade)."""
    assert len(verts) < 65536
    name = texture.encode()
    return (struct.pack('<B', len(name)) + name + struct.pack('<II', len(verts), len(idx))
            + verts.astype('<f4').tobytes() + idx.astype('<u2').tobytes())


def write_mesh(path, parts):
    with open(f'{OUT}/{path}', 'wb') as f:
        f.write(struct.pack('<I', len(parts)))
        for texture, verts, idx in parts:
            f.write(pack_part(texture, verts, idx))


def merge(chunks):
    """[(texture, verts, idx)] -> one part per texture, split to stay within 16-bit indices."""
    out = []
    for texture, verts, idx in chunks:
        for i, (t, v, x) in enumerate(out):
            if t == texture and len(v) + len(verts) < 65536:
                out[i] = (t, np.vstack([v, verts]), np.concatenate([x, idx + len(v)]))
                break
        else:
            out.append((texture, verts, idx))
    return out


# ------------------------------------------------------------------ weapons
# game name: (source folder, view scale)
GUNS = {
    'M1911': 'pistol', 'TEC9': 'bp9', 'MAC10': 'cq10', 'MP5': 'pdw9', 'M870': 'm870', 'SG12': 'sg12',
    'AK47': 'ak47', 'KR12': 'kr12', 'M4': 'm4', 'M14': 'br3', 'RPK': 'lsw6', 'M40': 'm40', 'DMR': 'dm7',
}
GRENADES = {'FRAG': 'frag', 'SMOKE': 'smoke', 'FLASH': 'flash'}
KNIVES = {'STEEL': (1.0, None), 'BLACK': (1.0, (0.35, 0.35, 0.38)),
          'GOLD': (0.55, (1.15, 0.86, 0.35)), 'CRIMSON': (0.7, (1.1, 0.2, 0.22))}
TURN = np.diag([-1.0, 1.0, -1.0])      # sources point along -Z, the game along +Z

save_texture('brass', Image.new('RGB', (4, 4), (176, 136, 62)), 4)
save_texture('lens', Image.new('RGB', (4, 4), (40, 74, 110)), 4)
save_texture('dark', Image.new('RGB', (4, 4), (52, 54, 58)), 4)
save_texture('glow', Image.new('RGB', (4, 4), (120, 255, 140)), 4)


def material_texture(folder, material):
    d = f'weapons/{folder}'
    own = {'Weapon': f'{folder}_albedo', 'Cover': f'{folder}_cover_albedo', 'Scope': f'{folder}_scope_albedo',
           'Drum': f'{folder}_drum_albedo'}.get(material)
    if own is None:
        return {'Cartridge': 'brass', 'Lens': 'lens', 'Glow': 'glow'}.get(material, 'dark')
    path = f'{d}/{own}.png'
    if not os.path.exists(os.path.join(SRC, path)):
        # The KR-12 and LSW-6 are built on the AK.
        own = own.replace(folder, 'ak47')
        path = f'weapons/ak47/{own}.png'
    key = own.replace('_albedo', '')
    if key not in textures:
        save_texture(key, load(path), 1024 if material == 'Weapon' else 512, gamma=0.78)
    return key


def node_chunks(g, pick, texture_of, matrix):
    G = g.globals()
    chunks = []
    for i, node in enumerate(g.nodes):
        if 'mesh' not in node or not pick(i, node):
            continue
        for p in g.j['meshes'][node['mesh']]['primitives']:
            at = p['attributes']
            m = matrix @ G[i]
            pos = xform(m, g.acc(at['POSITION']).astype(float))
            nor = g.acc(at['NORMAL']).astype(float) @ m[:3, :3].T
            uv = g.acc(at['TEXCOORD_0']).astype(float) if 'TEXCOORD_0' in at else np.zeros((len(pos), 2))
            mat = g.j['materials'][p['material']]['name']
            verts = np.column_stack([pos, uv, shade(nor)])
            chunks.append((texture_of(mat), verts, g.acc(p['indices'])[:, 0].astype(int)))
    return merge(chunks)


def lineage(g, i):
    names = [g.nodes[i].get('name', '')]
    while i in g.parent:
        i = g.parent[i]
        names.append(g.nodes[i].get('name', ''))
    return names


def first_person(g):
    def pick(i, node):
        return not any(n.startswith('World') or n.endswith('Spare') for n in lineage(g, i))
    return pick


def third_person(g):
    has = any(n.get('name', '').startswith('World') for n in g.nodes)

    def pick(i, node):
        names = lineage(g, i)
        if has:
            return any(n in ('World', 'WorldBody', 'WorldMagazine') for n in names) and not (
                'World' in names and any(x.get('name') == 'WorldBody' for x in g.nodes) and False)
        return True
    return pick


def gun_models():
    info, views = [], {}
    os.makedirs(OUT + '/guns', exist_ok=True)
    for name, folder in GUNS.items():
        g = GLB(f'weapons/{folder}/{folder}.glb')
        marks = {k: np.array(v) for k, v in
                 json.load(open(os.path.join(SRC, f'weapons/{folder}/{folder}.json')))['markers'].items()}
        grip = marks['GripRight']
        m = np.eye(4)
        m[:3, :3] = TURN
        m[:3, 3] = -TURN @ grip
        tex = lambda mat, folder=folder: material_texture(folder, mat)
        view = node_chunks(g, first_person(g), tex, m)
        # "World" is the whole gun at low detail; WorldBody + WorldMagazine is the same gun again.
        names = [n.get('name') for n in g.nodes]
        whole = 'World' if 'World' in names else None
        world = node_chunks(g, lambda i, n: (whole in lineage(g, i)) if whole else True, tex, m)
        write_mesh(f'guns/{name}.bin', view)
        write_mesh(f'guns/{name}_w.bin', world)
        muzzle = TURN @ (marks['Muzzle'] - grip)
        left = TURN @ (marks['GripLeft'] - grip)
        back = min(v[:, 2].min() for _, v, _ in view)
        info.append(f'{name} {muzzle[1]:.4f} {muzzle[2]:.4f} {back:.4f}')
        views[name] = (view, left, name in ('M1911', 'TEC9'))
    for name, folder in GRENADES.items():
        g = GLB(f'equipment/{folder}/{folder}.glb')
        save_texture(folder, load(f'equipment/{folder}/{folder}_albedo.png'), 512, gamma=0.8)
        m = np.eye(4)
        m[:3, :3] = TURN
        view = node_chunks(g, lambda i, n: True, lambda mat, folder=folder: folder, m)
        write_mesh(f'guns/{name}.bin', view)
        write_mesh(f'guns/{name}_w.bin', view)
        info.append(f'{name} 0 0.08 -0.08')
        views[name] = (view, None, False)
    g = GLB('weapons/knife/knife.glb')
    m = np.eye(4)
    m[:3, :3] = TURN
    for name, (gamma, tint) in KNIVES.items():
        save_texture('knife_' + name, load('weapons/knife/knife_albedo.png'), 512, gamma=gamma * 0.8, tint=tint)
        view = node_chunks(g, lambda i, n: True, lambda mat, name=name: 'knife_' + name, m)
        write_mesh(f'guns/{name}.bin', view)
        write_mesh(f'guns/{name}_w.bin', view)
        info.append(f'{name} 0 0.24 -0.07')
        views[name] = (view, None, False)
    open(OUT + '/guns/info.txt', 'w').write(''.join(
        f'{line} ' + ' '.join(f'{c:.3f}' for c in view_offset(line.split()[0])) + '\n' for line in info))
    return views


# ------------------------------------------------------------------ skinned characters
class Rig:
    def __init__(self, path, mesh_node):
        self.g = g = GLB(path)
        self.index = {n.get('name'): i for i, n in enumerate(g.nodes)}
        node = g.nodes[self.index[mesh_node]]
        skin = g.j['skins'][node['skin']]
        self.joints = skin['joints']
        self.ibm = g.acc(skin['inverseBindMatrices']).reshape(-1, 4, 4).transpose(0, 2, 1).astype(float)
        p = g.j['meshes'][node['mesh']]['primitives']
        assert len(p) == 1
        at = p[0]['attributes']
        self.pos = g.acc(at['POSITION']).astype(float)
        self.nor = g.acc(at['NORMAL']).astype(float)
        self.uv = g.acc(at['TEXCOORD_0']).astype(float)
        self.j = g.acc(at['JOINTS_0']).astype(int)
        w = g.acc(at['WEIGHTS_0']).astype(float)
        self.w = w / w.sum(1, keepdims=True)
        self.idx = g.acc(p[0]['indices'])[:, 0].astype(int)
        uv2 = g.acc(at['TEXCOORD_1'])
        self.role = np.clip((uv2[:, 0] * 16).astype(int), 0, 15)
        self.group = np.clip((uv2[:, 1] * 16).astype(int), 0, 15)
        names = [g.nodes[i].get('name', '') for i in self.joints]
        arm = np.array([any(k in n for k in ('upper_arm', 'forearm', 'hand', 'DEF-f_', 'thumb')) for n in names])
        self.arm_weight = (self.w * arm[self.j]).sum(1)

    def without(self, groups):
        """Triangles left after hiding part groups (face coverings and the skin under them)."""
        tri = self.idx.reshape(-1, 3)
        return tri[~np.isin(self.group[tri[:, 0]], groups)].reshape(-1)

    def pose(self, anim=None):
        return Pose(self, anim or {})

    def skin(self, pose):
        mats = np.array([pose.world(j) @ self.ibm[k] for k, j in enumerate(self.joints)])
        m = (mats[self.j] * self.w[:, :, None, None]).sum(1)
        pos = np.einsum('nij,nj->ni', m[:, :3, :3], self.pos) + m[:, :3, 3]
        nor = np.einsum('nij,nj->ni', m[:, :3, :3], self.nor)
        return pos, nor


class Pose:
    def __init__(self, rig, over):
        self.rig, self.over, self.fixed, self.cache = rig, over, {}, {}

    def world(self, i):
        if i in self.fixed:
            return self.fixed[i]
        if i not in self.cache:
            g = self.rig.g
            m = local(g.nodes[i], self.over.get(g.nodes[i].get('name'), {}))
            self.cache[i] = self.world(g.parent[i]) @ m if i in g.parent else m
        return self.cache[i]

    def at(self, name):
        return self.world(self.rig.index[name])[:3, 3].copy()

    def place(self, name, position, rotation):
        """Moves a bone and rotates it (world space) relative to where it is now."""
        i = self.rig.index[name]
        m = self.world(i).copy()
        m[:3, :3] = rotation @ m[:3, :3]
        m[:3, 3] = position
        self.fixed[i] = m
        self.cache = {}


def frame(a, b):
    a = unit(a)
    b = unit(np.array(b, float) - a * (a @ np.array(b, float)))
    return np.column_stack([a, b, np.cross(a, b)])


def arc(a, b):
    a, b = unit(a), unit(b)
    v, c = np.cross(a, b), a @ b
    k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + k + k @ k / (1 + c + 1e-9)


def pose_arm(pose, side, elbow_of, wrist, forward, palm, curl, index_curl=None, thumb=(0.7, 0.35, 0.6)):
    """Places one arm. elbow_of(shoulder, wrist, upper, lower) returns shoulder and elbow."""
    rest = pose.rig.pose()
    s, e, w = (rest.at(f'DEF-{b}.{side}') for b in ('upper_arm', 'forearm', 'hand'))
    upper, lower = np.linalg.norm(e - s), np.linalg.norm(w - e)
    wrist = np.array(wrist, float)
    forward = unit(forward)
    palm = unit(np.array(palm, float) - forward * (forward @ np.array(palm, float)))
    shoulder, elbow = elbow_of(pose.at(f'DEF-upper_arm.{side}'), wrist, upper, lower)

    rest_fwd = unit(rest.at(f'DEF-f_middle.01.{side}') - w)
    rest_palm = np.array([0.0, -1.0, 0.0])

    def delta(name, fwd_now, fwd_rest, palm_now):
        target = frame(fwd_now, palm_now) @ frame(fwd_rest, rest_palm).T
        i = pose.rig.index[name]
        current = pose.world(i)[:3, :3]
        base = rest.world(i)[:3, :3]
        return target @ base @ np.linalg.inv(current)

    twist = unit(palm + np.array([0.0, -0.4, 0.0]))
    n = f'DEF-upper_arm.{side}'
    pose.place(n, shoulder, delta(n, elbow - shoulder, e - s, twist))
    n = f'DEF-forearm.{side}'
    pose.place(n, elbow, delta(n, wrist - elbow, w - e, palm))
    n = f'DEF-hand.{side}'
    pose.place(n, wrist, delta(n, forward, rest_fwd, palm))

    across = np.cross(forward, palm) * (1 if side == 'R' else -1)    # towards the thumb
    for finger in ('index', 'middle', 'ring', 'pinky'):
        angles = index_curl if finger == 'index' and index_curl else curl
        total = 0.0
        for k, angle in enumerate(angles, 1):
            name = f'DEF-f_{finger}.0{k}.{side}'
            total += np.radians(angle)
            want = forward * np.cos(total) + palm * np.sin(total)
            point(pose, rest, name, f'DEF-f_{finger}.0{min(k + 1, 3)}.{side}', k == 3,
                  f'DEF-f_{finger}.02.{side}', want)
    a, b, c = thumb
    for k, want in enumerate((forward * a + palm * b + across * c,
                              forward * 0.9 + palm * 0.45 + across * 0.15,
                              forward * 0.8 + palm * 0.6), 1):
        point(pose, rest, f'DEF-thumb.0{k}.{side}', f'DEF-thumb.0{min(k + 1, 3)}.{side}', k == 3,
              f'DEF-thumb.02.{side}', want)


def point(pose, rest, name, child, last, previous, want):
    """Turns one finger bone towards a direction."""
    if last:
        rest_dir = rest.at(name) - rest.at(previous)
    else:
        rest_dir = rest.at(child) - rest.at(name)
    i = pose.rig.index[name]
    current = pose.world(i)[:3, :3] @ np.linalg.inv(rest.world(i)[:3, :3]) @ rest_dir
    pose.place(name, pose.at(name), arc(current, want))


# ------------------------------------------------------------------ first-person hands
GUN_OFFSET = np.array([-0.17, -0.19, 0.50])       # grip position in view-model space
PISTOL_OFFSET = np.array([-0.13, -0.16, 0.44])


def view_offset(name):
    if name in KNIVES or name in GRENADES:
        return KNIFE_OFFSET
    return PISTOL_OFFSET if name in ('M1911', 'TEC9') else GUN_OFFSET


KNIFE_OFFSET = np.array([-0.15, -0.15, 0.42])


def free_elbow(root):
    def solve(_, wrist, upper, lower):
        elbow = wrist - unit(wrist - root) * lower
        return elbow - unit(elbow - root) * upper, elbow
    return solve


def hands(views):
    rig = Rig('characters/arms/arms.glb', 'ArmsFP')
    for i, colours in enumerate(AGENTS):
        paint(f'arms{i}', 'characters/arms/arms_albedo.png', rig, 1024, colours)
    out = {}
    for name, (view, left, pistol) in views.items():
        knife = name in KNIVES
        grenade = name in GRENADES
        offset = view_offset(name)
        pose = rig.pose()
        right_root = free_elbow(np.array([-0.30, -0.46, 0.08]) - offset)
        left_root = free_elbow(np.array([0.26, -0.48, 0.16]) - offset)
        if knife:
            pose_arm(pose, 'R', right_root, (-0.075, -0.018, -0.015), (1, 0.1, 0.15), (0, 1, 0),
                     (75, 80, 60))
        elif grenade:
            pose_arm(pose, 'R', right_root, (-0.08, -0.05, -0.02), (1, 0.1, 0.15), (0, 1, 0), (45, 55, 40))
        else:
            pose_arm(pose, 'R', right_root, (-0.04, -0.005, -0.075), (0.2, -0.05, 1), (1, 0, -0.2),
                     (70, 80, 55), index_curl=(25, 50, 35))
        if left is not None:
            if pistol:
                pose_arm(pose, 'L', left_root, (0.048, -0.03, -0.062), (-0.35, 0.1, 1), (-1, 0, -0.35),
                         (70, 75, 55), thumb=(0.9, 0.15, 0.35))
            else:
                pose_arm(pose, 'L', left_root, left + np.array([0.06, -0.045, -0.055]), (-0.65, 0.1, 0.75),
                         (0.15, 1, 0.1), (50, 70, 60), thumb=(0.7, 0.1, 0.6))
        pos, nor = rig.skin(pose)
        tri = rig.idx.reshape(-1, 3)
        keep = (rig.arm_weight[tri] > 0.98).all(1)      # shoulders stay with the torso and would stretch
        if left is None:                                 # one-handed: the left arm is +X in the bind pose
            keep &= (rig.pos[tri][:, :, 0] < 0).all(1)
        used, idx = np.unique(tri[keep], return_inverse=True)
        idx = idx.reshape(-1)
        verts = np.column_stack([pos, rig.uv, shade(nor)])[used]
        out[name] = ('arms0', verts, idx)
        write_mesh(f'guns/{name}_hands.bin', [out[name]])
    return out


# ------------------------------------------------------------------ soldier
AGENTS = [(1.0, 1.0, 1.0), (1.25, 1.05, 0.75), (0.55, 0.57, 0.62), (0.8, 0.95, 1.3)]


def ik(pole):
    def solve(shoulder, wrist, upper, lower):
        d = wrist - shoulder
        length = min(np.linalg.norm(d), (upper + lower) * 0.999)
        d = unit(d)
        a = (upper ** 2 - lower ** 2 + length ** 2) / (2 * length)
        h = np.sqrt(max(0.0, upper ** 2 - a ** 2))
        side = np.array(pole, float) - d * (d @ np.array(pole, float))
        return shoulder, shoulder + d * a + unit(side) * h
    return solve


def soldier_pose(rig, anims, anim, t, pistol):
    pose = rig.pose(anims.sample(anim, t)[0])
    chest = pose.at('DEF-spine.003')
    if pistol:
        grip = chest + np.array([-0.05, 0.08, 0.42])
    else:
        grip = chest + np.array([-0.12, 0.02, 0.20])
    pose_arm(pose, 'R', ik((-0.7, -1, -0.2)), grip + np.array([-0.035, -0.005, -0.075]), (0.2, -0.05, 1),
             (1, 0, -0.2), (70, 80, 55), index_curl=(25, 50, 35))
    if pistol:
        pose_arm(pose, 'L', ik((0.7, -1, -0.2)), grip + np.array([0.048, -0.03, -0.062]), (-0.35, 0.1, 1),
                 (-1, 0, -0.35), (70, 75, 55))
    else:
        pose_arm(pose, 'L', ik((0.8, -1, 0)), grip + np.array([0.055, 0.02, 0.19]), (-0.65, 0.1, 0.75),
                 (0.15, 1, 0.1), (50, 70, 60))
    return pose, grip


# Palette roles of the source atlas: cloth and gear hold only shading and take a team colour.
ROLES = ['skin', 'uniform', 'gloves', 'pants', 'boots', 'mask', 'helmet', 'visor', 'vest', 'webbing',
         'accent', 'eyes', 'metal', 'scarf']


def kit(uniform, pants, gloves, boots, helmet, vest, webbing, accent):
    return dict(uniform=uniform, pants=pants, gloves=gloves, boots=boots, helmet=helmet, vest=vest,
                webbing=webbing, accent=accent, mask=vest, scarf=pants)


# sand, black, forest, urban
AGENTS = [
    kit((.58, .51, .39), (.51, .46, .35), (.24, .21, .17), (.46, .38, .28), (.52, .46, .34), (.47, .41, .30),
        (.43, .40, .29), (.9, .25, .15)),
    kit((.25, .27, .28), (.22, .23, .24), (.17, .17, .17), (.17, .16, .15), (.23, .24, .23), (.18, .18, .19),
        (.19, .20, .20), (.16, .56, 1.0)),
    kit((.33, .38, .24), (.28, .32, .21), (.18, .19, .14), (.22, .19, .14), (.30, .34, .22), (.24, .27, .17),
        (.27, .29, .19), (.85, .75, .2)),
    kit((.38, .44, .52), (.30, .34, .40), (.16, .17, .19), (.15, .15, .16), (.42, .46, .50), (.20, .23, .28),
        (.26, .29, .33), (1.0, .5, .1)),
]


def role_map(rig, size):
    roles = np.zeros((size, size), np.uint8)
    for tri in rig.idx.reshape(-1, 3):
        pts = rig.uv[tri] * size
        centre = pts.mean(0)
        pts = centre + (pts - centre) * 1.0 + np.sign(pts - centre) * 1.5      # bleed over the seams
        ImageDraw.Draw(roles_image).polygon([tuple(p) for p in pts], fill=int(rig.role[tri[0]]) + 1)
    return np.asarray(roles_image)


def linear(a):
    return np.where(a <= 0.04045, a / 12.92, ((a + 0.055) / 1.055) ** 2.4)


def srgb(a):
    return np.where(a <= 0.0031308, a * 12.92, 1.055 * np.maximum(a, 0) ** (1 / 2.4) - 0.055)


def paint(name, albedo, rig, size, colours):
    global roles_image
    roles_image = Image.new('L', (size, size), 0)
    roles = role_map(rig, size)
    base = linear(np.asarray(load(albedo).convert('RGB').resize((size, size), Image.LANCZOS), np.float32) / 255)
    out = base.copy()
    for i, role in enumerate(ROLES):
        if role in colours:
            mask = roles == i + 1
            out[mask] = base[mask] * linear(np.array(colours[role], np.float32)) * 2.0
    # The source is lit by a physically based renderer; this one is not, so lift the midtones.
    save_texture(name, Image.fromarray((np.clip(srgb(out), 0, 1) ** 0.88 * 255).astype(np.uint8)), size)


# frame order: idle, 8 running, crouched, 8 crouched walking; then the same with a pistol
CYCLES = [('Idle_Loop', 1), ('Jog_Fwd_Loop', 8), ('Crouch_Idle_Loop', 1), ('Crouch_Fwd_Loop', 8)]


def soldier():
    anims = GLB('characters/animations/ual1.glb')
    os.makedirs(OUT + '/agent', exist_ok=True)
    result = {}
    for file, node, cycles in (('soldier.bin', 'BodyFar', CYCLES), ('hero.bin', 'Body', CYCLES[:1])):
        rig = Rig('characters/soldier/soldier.glb', node)
        if file == 'hero.bin':
            for i, colours in enumerate(AGENTS):
                paint(f'soldier{i}', 'characters/soldier/soldier_albedo.png', rig, 1024, colours)
        frames, grips = [], []
        for pistol in ((False, True) if file == 'soldier.bin' else (False,)):
            for anim, count in cycles:
                length = anims.sample(anim, 0)[1]
                for k in range(count):
                    pose, grip = soldier_pose(rig, anims, anim, length * k / count, pistol)
                    pos, nor = rig.skin(pose)
                    frames.append(np.column_stack([pos, shade(nor)]))
                    grips.append(grip)
        # Part variants: bare face, balaclava.
        variants = [rig.without([1, 2]), rig.without([2, 3, 4])]
        with open(f'{OUT}/agent/{file}', 'wb') as f:
            f.write(struct.pack('<III', len(rig.pos), len(frames), len(variants)))
            f.write(rig.uv.astype('<f4').tobytes())
            for idx in variants:
                f.write(struct.pack('<I', len(idx)))
                f.write(idx.astype('<u2').tobytes())
            for fr, grip in zip(frames, grips):
                f.write(grip.astype('<f4').tobytes())
                f.write(fr.astype('<f4').tobytes())
        result[file] = (rig, frames, grips, variants)
    return result


# ------------------------------------------------------------------ software preview and thumbnails
def raster(parts, width, height, project, background=(0, 0, 0, 0)):
    """parts: [(texture name, verts, idx)], project(xyz) -> (screen x, screen y, depth)."""
    img = np.zeros((height, width, 4), np.uint8)
    img[:] = background
    zbuf = np.full((height, width), 1e9)
    for texture, verts, idx in parts:
        tex = textures[texture]
        th, tw = tex.shape[:2]
        scr = project(verts[:, :3])
        for tri in idx.reshape(-1, 3):
            p = scr[tri]
            if (p[:, 2] <= 0.01).any():
                continue
            x0, y0 = np.floor(p[:, :2].min(0)).astype(int)
            x1, y1 = np.ceil(p[:, :2].max(0)).astype(int)
            x0, y0, x1, y1 = max(x0, 0), max(y0, 0), min(x1, width - 1), min(y1, height - 1)
            if x0 > x1 or y0 > y1:
                continue
            (ax, ay), (bx, by), (cx, cy) = p[:, :2]
            det = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
            if abs(det) < 1e-9:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
            l0 = ((by - cy) * (gx - cx) + (cx - bx) * (gy - cy)) / det
            l1 = ((cy - ay) * (gx - cx) + (ax - cx) * (gy - cy)) / det
            l2 = 1 - l0 - l1
            mask = (l0 >= -1e-6) & (l1 >= -1e-6) & (l2 >= -1e-6)
            if not mask.any():
                continue
            lam = np.stack([l0[mask], l1[mask], l2[mask]], 1)
            z = lam @ p[:, 2]
            ys = (gy[mask]).astype(int)
            xs = (gx[mask]).astype(int)
            near = z < zbuf[ys, xs]
            lam, ys, xs, z = lam[near], ys[near], xs[near], z[near]
            uv = lam @ verts[tri][:, 3:5]
            tx = (np.floor(uv[:, 0] * tw).astype(int)) % tw
            ty = (np.floor(uv[:, 1] * th).astype(int)) % th
            col = tex[ty, tx] * (lam @ verts[tri][:, 5])[:, None]
            img[ys, xs, :3] = np.clip(col, 0, 255)
            img[ys, xs, 3] = 255
            zbuf[ys, xs] = z
    return Image.fromarray(img, 'RGBA')


def side_view(view, width, height):
    pts = np.vstack([v[:, :3] for _, v, _ in view])
    lo, hi = pts.min(0), pts.max(0)
    scale = min(width * 0.94 / (hi[2] - lo[2]), height * 0.9 / (hi[1] - lo[1]))

    def project(p):
        return np.column_stack([width / 2 + (p[:, 2] - (lo[2] + hi[2]) / 2) * scale,
                                height / 2 - (p[:, 1] - (lo[1] + hi[1]) / 2) * scale, p[:, 0] + 2])
    return raster(view, width, height, project)


def thumbnails(views):
    os.makedirs(OUT + '/thumbs', exist_ok=True)
    for name, (view, _, _) in views.items():
        side_view(view, 512, 256).resize((256, 128), Image.LANCZOS).save(f'{OUT}/thumbs/{name}.png', optimize=True)


def camera(width, height, fov=60.0):
    focal = height / 2 / np.tan(np.radians(fov / 2))

    def project(p):          # camera at the origin looking +Z; screen right is -X
        z = np.maximum(p[:, 2], 1e-3)
        return np.column_stack([width / 2 - p[:, 0] / z * focal, height / 2 - p[:, 1] / z * focal, p[:, 2]])
    return project


def euler(yaw, pitch, roll):
    def rx(a):
        return np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])

    def ry(a):
        return np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])

    def rz(a):
        return np.array([[np.cos(a), -np.sin(a), 0], [np.sin(a), np.cos(a), 0], [0, 0, 1]])
    return ry(np.radians(yaw)) @ rx(np.radians(pitch)) @ rz(np.radians(roll))


def preview(views, hand, soldiers):
    os.makedirs(PREVIEW, exist_ok=True)
    W, H = 640, 300
    names = ['M1911', 'AK47', 'M4', 'M870', 'M40', 'STEEL']
    sheet = Image.new('RGB', (W * 2, H * 3), (120, 150, 180))
    for n, name in enumerate(names):
        knife = name in KNIVES
        rot = euler(25, -35, -15) if knife else euler(3, 0, 0)
        off = view_offset(name)
        parts = []
        for tex, v, idx in views[name][0] + [hand[name]]:
            v = v.copy()
            v[:, :3] = v[:, :3] @ rot.T + off
            parts.append((tex, v, idx))
        im = raster(parts, W, H, camera(W, H))
        sheet.paste(im, ((n % 2) * W, (n // 2) * H), im)
    sheet.save(PREVIEW + '/view.png')

    rig, frames, grips, variants = soldiers['soldier.bin']
    sheet = Image.new('RGB', (1200, 500), (120, 150, 180))
    for n, (fi, angle) in enumerate([(0, 20), (0, 90), (3, 60), (9, 40), (18, 20), (19 + 3, 90)]):
        v = np.column_stack([frames[fi][:, :3], rig.uv, frames[fi][:, 3]])
        gun = views['M1911' if fi >= 18 else 'AK47'][0]
        parts = [(f'soldier{n % 4}', v, variants[n % 2])]
        for tex, gv, idx in gun:
            gv = gv.copy()
            gv[:, :3] += grips[fi]
            parts.append((tex, gv, idx))
        rot = euler(180 - angle, 0, 0)
        moved = []
        for tex, pv, idx in parts:
            pv = pv.copy()
            pv[:, :3] = pv[:, :3] @ rot.T + np.array([0, -0.95, 3.0])
            moved.append((tex, pv, idx))
        im = raster(moved, 200, 500, camera(200, 500, 40))
        sheet.paste(im, (n * 200, 0), im)
    sheet.save(PREVIEW + '/soldier.png')


views = gun_models()
soldiers = soldier()
hand = hands(views)
thumbnails(views)
if PREVIEW:
    preview(views, hand, soldiers)
