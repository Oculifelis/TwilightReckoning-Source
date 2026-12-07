"""Thorn arena direction blockouts: the Thorn has no Twilight Forest original, so its ground keeps the Thornlands' own
look (a high bare plateau of coarse dirt and stone overrun by brown and green thorn tangles), shaped for the spirit
duel: a flat clear floor of radius 16 where thorn walls rise in a cross and split it into four rooms, 14-block slash
lanes, and nothing in the air over the middle so the Thorn can float and glide back home.

    python tools/struct_b_thorn.py [A|B|C ...] [--scale 0.5]

Writes build/struct_dir/thorn_arena/thorn_<opt>.png (overview, arena floor, approach).
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
from blockout_kit import World, hsh  # noqa: E402

NAME = "thorn_arena"
C = 90
R = 16           # flat fighting floor radius

# Block roles (default block per role; a datapack palette can map any role to another mod's block later).
ROLES = {
    "ground": "coarse_dirt", "ground_alt": "podzol", "ground_stone": "stone", "ground_moss": "moss_block",
    "floor": "coarse_dirt", "floor_stone": "cobblestone", "flag": "stone_bricks", "flag_mossy": "mossy_stone_bricks",
    "flag_cracked": "cracked_stone_bricks", "lane": "polished_andesite", "lane_dark": "deepslate_tiles",
    "monolith": "stone", "monolith_alt": "tuff", "monolith_moss": "mossy_cobblestone",
    "brown_thorn": "mangrove_log", "green_thorn": "bamboo_block", "thorn_bud": "moss_block",
    "light": "soul_lantern", "spirit": "soul_fire",
}
GROUND = (("ground", 0.45), ("ground_alt", 0.2), ("ground_stone", 0.25), ("ground_moss", 0.1))
FLOOR = (("floor", 0.5), ("ground_alt", 0.2), ("floor_stone", 0.2), ("ground_moss", 0.1))
FLAG = (("flag", 0.55), ("flag_mossy", 0.25), ("flag_cracked", 0.2))
STONE = (("monolith", 0.55), ("monolith_alt", 0.25), ("monolith_moss", 0.2))


def plateau(w, lift=0):
    """Thornlands highland: a broad high plateau with stone cliff edges, bare ground and a few spruces"""
    from scipy import ndimage
    n = ndimage.gaussian_filter(w.rng.normal(size=(w.X, w.Z)), 9)
    n /= np.abs(n).max()

    def hmod(H):
        d = np.hypot(w.XX - C, w.ZZ - C) + 12 * n
        return H + lift - 26 * np.clip((d - 60) / 7, 0, 1)
    w.terrain(base=46, amp=3.5, hmod=hmod)
    top = w.H >= w.H.max() - 6
    for y in range(int(w.H.min()), int(w.H.max()) + 1):
        w.layer(y, (w.H == y) & top & (hsh(w.XX, y, w.ZZ, 3) < 0.55), GROUND)
    A = int(np.median(w.H[C - 4:C + 5, C - 4:C + 5]))
    return A


def flatten(w, r, y, mat=FLOOR):
    m = w.disc(C, C, r)
    for yy in range(y - 6, y):
        w.layer(yy, m, (("ground_stone", 0.6), ("ground", 0.4)))
    w.layer(y, m, mat)
    for yy in range(y + 1, y + 16):
        w.clear(yy, m)
    w.H[m] = y
    # soften the rim into the plateau
    rim = w.disc(C, C, r + 4) & ~m
    for yy in range(y - 4, y + 1):
        w.layer(yy, rim & (w.H < y), GROUND)
    for yy in range(y + 1, y + 6):
        w.clear(yy, rim & (w.H <= y + 1) & (hsh(w.XX, yy, w.ZZ, 9) < 0.7))


def vine(w, rng, p, d, n, mat, th=0, up=0.0, keep_out=R + 2, floor_y=0, branch=0.07, depth=0):
    """one thorn stem: a wandering line that branches; keeps out of the fighting floor"""
    p = np.array(p, float)
    d = np.array(d, float)
    d /= np.linalg.norm(d) + 1e-9
    for i in range(n):
        d += rng.normal(0, 0.28, 3)
        d[1] += up
        rx, rz = p[0] - C, p[2] - C
        rr = math.hypot(rx, rz)
        if rr < keep_out + 1.5 and p[1] < floor_y + 22:
            d[0] += rx / (rr + 1e-6) * 0.9
            d[2] += rz / (rr + 1e-6) * 0.9
        x, z = int(p[0]), int(p[2])
        if 0 <= x < w.X and 0 <= z < w.Z and p[1] < w.H[x, z] + 1:
            d[1] = abs(d[1]) + 0.4
        if p[1] > floor_y + 20:
            d[1] -= 0.25
        d /= np.linalg.norm(d) + 1e-9
        q = p + d
        w.line(p, q, mat, th)
        p = q
        if depth < 2 and rng.random() < branch:
            other = "green_thorn" if mat == "brown_thorn" and rng.random() < 0.5 else mat
            vine(w, rng, p, d + rng.normal(0, 0.8, 3), int(n * 0.45), other, 0, up * 0.5, keep_out, floor_y, branch,
                 depth + 1)
    if rng.random() < 0.3:
        w.put(p[0], p[1], p[2], "thorn_bud")


def tangle(w, rng, cx, cz, y, n_stems=5, length=26, th=1, keep_out=R + 2):
    for _ in range(n_stems):
        a = rng.uniform(0, 2 * math.pi)
        d = (math.cos(a), rng.uniform(0.1, 0.7), math.sin(a))
        mat = "brown_thorn" if rng.random() < 0.65 else "green_thorn"
        vine(w, rng, (cx, y, cz), d, int(length * rng.uniform(0.6, 1.3)), mat, th if rng.random() < 0.5 else 0,
             0.02, keep_out, y)


def thorn_field(w, rng, r0, r1, count, A, gap=None, **kw):
    """tangles scattered in an annulus round the arena; `gap` = (angle, half-width) left open for the approach"""
    placed = 0
    tries = 0
    while placed < count and tries < count * 40:
        tries += 1
        a = rng.uniform(0, 2 * math.pi)
        if gap is not None and abs((a - gap[0] + math.pi) % (2 * math.pi) - math.pi) < gap[1]:
            continue
        rr = rng.uniform(r0, r1)
        x, z = int(C + math.cos(a) * rr), int(C + math.sin(a) * rr)
        if not (4 <= x < w.X - 4 and 4 <= z < w.Z - 4):
            continue
        tangle(w, rng, x, z, int(w.H[x, z]), **kw)
        placed += 1


def bezier_arch(w, p0, p1, height, mat, th=1, wobble=1.2, rng=None):
    p0, p1 = np.array(p0, float), np.array(p1, float)
    mid = (p0 + p1) / 2
    ctrl = mid + np.array([0, height * 2, 0])
    n = int(np.linalg.norm(p1 - p0) * 1.6) + 4
    prev = p0
    for t in np.linspace(0, 1, n)[1:]:
        q = (1 - t) ** 2 * p0 + 2 * (1 - t) * t * ctrl + t * t * p1
        if rng is not None:
            q = q + np.array([math.sin(t * 9 + p0[0]) * wobble, 0, math.cos(t * 7 + p0[2]) * wobble])
        w.line(prev, q, mat, th)
        prev = q


def cross_lanes(w, A, mat="lane", reach=R):
    """where the thorn walls rise in the fight: a cross of worn lanes through the middle"""
    w.layer(A, w.rect(C - reach, C + reach, C, C) | w.rect(C, C, C - reach, C + reach), mat)
    w.layer(A, w.disc(C, C, 2), "flag")


def spruces(w, rng, n, inner):
    for _ in range(n):
        x, z = int(rng.integers(8, w.X - 8)), int(rng.integers(8, w.Z - 8))
        if math.hypot(x - C, z - C) < inner:
            continue
        w.tree_spruce(x, z)


def clear_path(w, A, half=7):
    """keep the approach from the south open: no thorn or tree in a lane out to the plateau edge"""
    ids = [i for i, m in enumerate(w.mats) if m in ("brown_thorn", "green_thorn", "thorn_bud")
           or m.startswith(("log_", "leaves_"))]
    sub = w.W[C - half:C + half + 1, :, C + R + 2:]
    sub[np.isin(sub, ids)] = 0


def cams(A, arena=None, entrance=None):
    return {
        "overview": {"eye": (C + 58, A + 82, C + 70), "target": (C, A - 4, C + 2), "fov": 56, "fog": 520, "amb": 0.5},
        "arena": arena or {"eye": (C + 8, A + 9, C + 10), "target": (C - 9, A + 1, C - 9), "fov": 78, "amb": 0.55},
        "entrance": entrance or {"eye": (C + 5, A + 8, C + 46), "target": (C, A + 3, C + 14), "fov": 66},
    }


# ------------------------------------------------------------------ A: thorn-ringed stone circle
def build_A():
    """A ring of old standing stones on the plateau top, the flat floor inside crossed by two worn lanes; a thick
    hedge of thorn tangles closes round it, open only on the approach, with spirit lanterns on the stones."""
    w = World(180, 100, 180, seed=71)
    rng = np.random.default_rng(71)
    A = plateau(w)
    flatten(w, R + 2, A)
    cross_lanes(w, A)
    w.layer(A, w.ring(C, C, R + 1, 1), FLAG)
    for k in range(12):
        a = k * math.pi / 6 + math.pi / 12
        x, z = C + math.cos(a) * (R + 2.5), C + math.sin(a) * (R + 2.5)
        h = 5 + int(3 * hsh(k, 0, 0, 4))
        m = w.disc(x, z, 0.9)
        w.solid_column(m, A + 1, A + h, STONE)
        if k % 3 == 0:
            w.put(x, A + h + 1, z, "light")
    for k in range(0, 12, 2):
        a0, a1 = k * math.pi / 6 + math.pi / 12, (k + 1) * math.pi / 6 + math.pi / 12
        p0 = (C + math.cos(a0) * (R + 2.5), A + 7, C + math.sin(a0) * (R + 2.5))
        p1 = (C + math.cos(a1) * (R + 2.5), A + 7, C + math.sin(a1) * (R + 2.5))
        if k != 4:
            w.line(p0, p1, "monolith", 0)
    w.put(C, A + 1, C, "spirit")
    thorn_field(w, rng, R + 5, R + 15, 34, A, gap=(math.pi / 2, 0.22), length=24)
    thorn_field(w, rng, R + 18, 70, 24, A, length=18, th=0)
    spruces(w, rng, 10, 50)
    clear_path(w, A)
    return w, cams(A)


# ------------------------------------------------------------------ B: thorn canopy
def build_B():
    """A clearing roofed by giant thorn stems that spring from the rim and arch high over the floor, crossing well
    above the fight; the light falls through the ribs, and a tunnel of smaller arches leads in."""
    w = World(180, 110, 180, seed=72)
    rng = np.random.default_rng(72)
    A = plateau(w)
    flatten(w, R + 2, A, mat=(("ground_alt", 0.4), ("ground_moss", 0.3), ("floor", 0.3)))
    cross_lanes(w, A, mat="floor_stone")
    for k in range(5):
        a = k * math.pi / 5 + 0.2
        p0 = (C + math.cos(a) * (R + 3), A, C + math.sin(a) * (R + 3))
        p1 = (C - math.cos(a) * (R + 3), A, C - math.sin(a) * (R + 3))
        bezier_arch(w, p0, p1, 24 + 2 * (k % 2), "brown_thorn" if k % 2 else "green_thorn", th=1, rng=rng)
        bezier_arch(w, (p0[0] + 1.5, A, p0[2]), (p1[0] - 1.5, A, p1[2]), 22, "green_thorn", th=0, wobble=2.0, rng=rng)
        for p in (p0, p1):
            tangle(w, rng, p[0], p[2], A, n_stems=2, length=8, th=0)
    # approach tunnel from the south
    for j in range(5):
        z = C + R + 6 + j * 5
        bezier_arch(w, (C - 4, int(w.H[C - 4, int(z)]), z), (C + 4, int(w.H[C + 4, int(z)]), z), 5, "brown_thorn", th=0,
                    wobble=0.6, rng=rng)
    for k in range(6):
        a = k * math.pi / 3
        w.put(C + math.cos(a) * (R - 1), A + 1, C + math.sin(a) * (R - 1), "spirit")
    thorn_field(w, rng, R + 7, R + 16, 14, A, gap=(math.pi / 2, 0.3), length=18)
    thorn_field(w, rng, R + 18, 70, 22, A, length=16, th=0)
    spruces(w, rng, 8, 50)
    clear_path(w, A)
    arena = {"eye": (C + 7, A + 6, C + 9), "target": (C - 8, A + 8, C - 9), "fov": 82, "amb": 0.55}
    return w, cams(A, arena=arena)


# ------------------------------------------------------------------ C: stone cross on the plateau top
def build_C():
    """A raised round platform of old flagstone on the highest ground, a stone cross laid into it whose arms run out
    as four stairs down; thorn tangles fill the four quarters between the arms right up to the platform's edge."""
    w = World(180, 100, 180, seed=73)
    rng = np.random.default_rng(73)
    A = plateau(w, lift=0) + 3
    flatten(w, R + 1, A, mat=FLAG)
    plat = w.disc(C, C, R + 1)
    for y in range(A - 8, A):
        w.layer(y, plat, STONE)
    w.layer(A, w.ring(C, C, R + 1, 1), "monolith_moss")
    w.layer(A + 1, w.ring(C, C, R + 1, 1) & (hsh(w.XX, 0, w.ZZ, 2) < 0.35), STONE)
    w.layer(A, w.rect(C - 1, C + 1, C - R, C + R) | w.rect(C - R, C + R, C - 1, C + 1), "lane_dark")
    w.layer(A, w.ring(C, C, 9, 1), "lane")
    w.layer(A, w.disc(C, C, 3), "flag")
    # four stair arms down to the plateau
    for k in range(8):
        y = A - 1 - k
        r = R + 2 + k
        w.layer(y, w.rect(C - 2, C + 2, C + r, C + r), "S:flag:north:bottom")
        w.layer(y, w.rect(C - 2, C + 2, C - r, C - r), "S:flag:south:bottom")
        w.layer(y, w.rect(C + r, C + r, C - 2, C + 2), "S:flag:west:bottom")
        w.layer(y, w.rect(C - r, C - r, C - 2, C + 2), "S:flag:east:bottom")
        for yy in range(y + 1, y + 6):
            w.clear(yy, w.rect(C - 2, C + 2, C + r, C + r) | w.rect(C - 2, C + 2, C - r, C - r)
                    | w.rect(C + r, C + r, C - 2, C + 2) | w.rect(C - r, C - r, C - 2, C + 2))
    for (dx, dz) in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for s in (-3, 3):
            x = C + dx * (R + 1) + (s if dz else 0)
            z = C + dz * (R + 1) + (s if dx else 0)
            w.solid_column(w.rect(x, x, z, z), A + 1, A + 3, STONE)
            w.put(x, A + 4, z, "light")
    w.put(C, A + 1, C, "spirit")
    for q in range(4):
        a = q * math.pi / 2 + math.pi / 4
        for _ in range(9):
            rr = rng.uniform(R + 3, R + 16)
            aa = a + rng.uniform(-0.45, 0.45)
            x, z = int(C + math.cos(aa) * rr), int(C + math.sin(aa) * rr)
            tangle(w, rng, x, z, int(w.H[x, z]), n_stems=4, length=20, keep_out=R + 1)
    thorn_field(w, rng, R + 20, 70, 22, A, length=16, th=0)
    spruces(w, rng, 8, 52)
    clear_path(w, A)
    entrance = {"eye": (C + 6, A + 1, C + 44), "target": (C, A + 2, C + 12), "fov": 66}
    return w, cams(A, entrance=entrance)


BUILDERS = {"A": build_A, "B": build_B, "C": build_C}


def extend_palette(vr):
    """render-only looks for blocks the shared renderer has no entry for"""
    sp = {"lava": ("lava_still", "lava_still", None), "water": ("water_still", "water_still", (0.32, 0.45, 0.42)),
          "magma_block": ("magma", "magma", None), "campfire": ("campfire_log_lit", "fire_0", None),
          "soul_campfire": ("soul_campfire_log_lit", "soul_fire_0", None),
          "hanging_roots": ("hanging_roots", "hanging_roots", None), "mangrove_roots": ("mangrove_roots_top", "mangrove_roots_side", None),
          "redstone_lamp_on": ("redstone_lamp_on", "redstone_lamp_on", None), "lantern": ("lantern", "lantern", None),
          "iron_bars": ("iron_bars", "iron_bars", None), "ladder": ("ladder", "ladder", None),
          "sweet_berry_bush": ("sweet_berry_bush_stage3", "sweet_berry_bush_stage3", None)}
    em = {"lava": ((1.0, 0.45, 0.12), 0.85), "magma_block": ((1.0, 0.4, 0.1), 0.3), "campfire": ((1.0, 0.6, 0.25), 0.9),
          "redstone_lamp_on": ((1.0, 0.55, 0.35), 0.7), "lantern": ((1.0, 0.75, 0.4), 0.9),
          "shroomlight": ((1.0, 0.65, 0.35), 0.8), "glowstone": ((1.0, 0.8, 0.5), 0.8),
          "redstone_block": ((1.0, 0.2, 0.15), 0.25), "verdant_froglight": ((0.6, 1.0, 0.6), 0.8),
          "pearlescent_froglight": ((0.95, 0.75, 1.0), 0.8), "crying_obsidian": ((0.7, 0.3, 1.0), 0.4)}
    for k, v in sp.items():
        vr.SPECIAL.setdefault(k, v)
    for k, v in em.items():
        vr.EMIT.setdefault(k, v)


def resolve_roles(w, roles):
    """swap role names for their default blocks (stairs, slabs and walls keep their shape prefix)"""
    out = []
    for m in w.mats:
        parts = m.split(":")
        if len(parts) > 1 and parts[0] in ("S", "L", "W"):
            parts[1] = roles.get(parts[1], parts[1])
            out.append(":".join(parts))
        else:
            out.append(roles.get(m, m))
    w.mats = out


def apply_cut(w, cut):
    """cut: list of boxes (x0, x1, y0, y1, z0, z1) or half-spaces (cx, cz, angle, off, y0): removes everything
    from y0 up on the camera side of a vertical plane `off` blocks from (cx, cz) toward `angle`"""
    W = w.W
    for c in cut:
        if len(c) == 6:
            x0, x1, y0, y1, z0, z1 = (int(v) for v in c)
            W[max(x0, 0):x1, max(y0, 0):y1, max(z0, 0):z1] = 0
        else:
            cx, cz, ang, off, y0 = c
            m = (w.XX - cx) * math.cos(ang) + (w.ZZ - cz) * math.sin(ang) > off
            xs, zs = np.nonzero(m)
            W[xs, int(y0):, zs] = 0


def render(name, prefix, builders, roles, argv):
    """one sheet per option: overview on top, arena and entrance below. No text on the images."""
    import voxel_render as vr
    from PIL import Image
    extend_palette(vr)
    try:
        import ctypes
        k = ctypes.windll.kernel32
        k.SetPriorityClass(k.GetCurrentProcess(), 0x4000)
    except Exception:
        pass
    out = os.path.join(ROOT, "build", "struct_dir", name)
    os.makedirs(out, exist_ok=True)
    scale = float(argv[argv.index("--scale") + 1]) if "--scale" in argv else 1.0
    opts = [a for a in argv if a in builders] or sorted(builders)
    for o in opts:
        w, cams_ = builders[o]()
        resolve_roles(w, roles)
        base = vr.Grid(w)
        shots = []
        for v in ("overview", "arena", "entrance"):
            cam = dict(cams_[v])
            kw = {k: cam.pop(k) for k in ("fog", "amb", "interior_floor", "exposure", "sun") if k in cam}
            grid = base
            if "cut" in cam:
                keep = w.W.copy()
                apply_cut(w, cam.pop("cut"))
                grid = vr.Grid(w)
                w.W = keep
            W_, H_ = (int(1600 * scale), int(900 * scale)) if v == "overview" else (int(800 * scale), int(450 * scale))
            shots.append(vr.render_view(grid, cam, W=W_, H=H_, **kw))
            print(name, o, v, flush=True)
        pad = max(2, int(8 * scale))
        sw = shots[0].width
        sheet = Image.new("RGB", (sw + 2 * pad, shots[0].height + shots[1].height + 3 * pad), (18, 18, 22))
        sheet.paste(shots[0], (pad, pad))
        sheet.paste(shots[1], (pad, shots[0].height + 2 * pad))
        sheet.paste(shots[2], (pad + sw - shots[2].width, shots[0].height + 2 * pad))
        sheet.save(os.path.join(out, f"{prefix}_{o}.png"), optimize=True)



if __name__ == "__main__":
    render(NAME, "thorn", BUILDERS, ROLES, sys.argv[1:])
