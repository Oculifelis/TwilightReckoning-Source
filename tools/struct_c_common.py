"""Shared pieces for the boss structure direction blockouts (struct_c_yeti, struct_c_aurora, struct_c_castle,
struct_c_bog): extra render materials, 3D fill helpers, terrain with a chosen surface, and the three-view sheet.

Each struct_c_<name>.py defines build_A/B/C() -> (World, info) with info["cams"] holding "overview", "arena" and
"entrance" cameras, then calls run(name, builders).

    python tools/struct_c_<name>.py [A|B|C ...] [--scale 0.5]

Writes build/struct_dir/<name>/<name>_<opt>_<view>.png and <name>_<opt>_sheet.png (no text in any image).
"""
import math
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402
import voxel_render as vr  # noqa: E402
from blockout_kit import World, hsh  # noqa: E402

# ------------------------------------------------------------------ extra render-only materials
# stand-ins for Twilight Forest blocks, drawn with vanilla textures (tinted where TF's block is a colour shift)
_AUR = {"aurora_0": (0.78, 1.10, 1.30), "aurora_1": (0.80, 1.25, 1.05), "aurora_2": (1.08, 0.88, 1.32),
        "aurora_3": (1.25, 0.92, 1.10), "aurora_4": (0.95, 1.05, 1.35)}
for k, t in _AUR.items():
    vr.SPECIAL[k] = ("stone_bricks", "stone_bricks", t)
vr.SPECIAL.update({
    "aurora_pillar": ("quartz_pillar_top", "quartz_pillar", (0.92, 1.02, 1.12)),
    "aurora_glass": ("light_blue_stained_glass", "light_blue_stained_glass", (0.9, 1.05, 1.1)),
    "castle_brick": ("stone_bricks", "stone_bricks", (1.18, 1.14, 1.10)),
    "castle_brick_worn": ("cracked_stone_bricks", "cracked_stone_bricks", (1.15, 1.10, 1.05)),
    "castle_pillar": ("quartz_pillar_top", "quartz_pillar", (0.95, 0.93, 0.90)),
    "castle_roof": ("deepslate_tiles", "deepslate_tiles", (0.85, 0.80, 1.0)),
    "deadrock": ("tuff", "tuff", (0.92, 0.95, 1.0)),
    "rune_pink": ("chiseled_stone_bricks", "chiseled_stone_bricks", (1.45, 0.75, 1.15)),
    "rune_blue": ("chiseled_stone_bricks", "chiseled_stone_bricks", (0.70, 1.00, 1.50)),
    "rune_yellow": ("chiseled_stone_bricks", "chiseled_stone_bricks", (1.45, 1.30, 0.60)),
    "rune_violet": ("chiseled_stone_bricks", "chiseled_stone_bricks", (1.10, 0.70, 1.50)),
    "ff_violet": ("purple_stained_glass", "purple_stained_glass", (1.1, 0.9, 1.3)),
    "ff_pink": ("pink_stained_glass", "pink_stained_glass", None),
    "iron_fence": ("iron_block", "iron_block", (0.30, 0.30, 0.34)),
    "light_shaft": ("white_stained_glass", "white_stained_glass", (1.2, 1.15, 0.95)),
    "snow_block": ("snow", "snow", None),
    "water": ("water_still", "water_still", (0.30, 0.42, 0.34)),
    "fire_jet": ("magma", "magma", None),
    "spawner": ("spawner", "spawner", None),
    "lantern": ("lantern", "lantern", None),
    "smoker_vent": ("smooth_basalt", "smooth_basalt", None),
})
vr.EMIT.update({
    "rune_pink": ((1.0, 0.45, 0.8), 0.55), "rune_blue": ((0.45, 0.7, 1.0), 0.55),
    "rune_yellow": ((1.0, 0.85, 0.35), 0.55), "rune_violet": ((0.75, 0.45, 1.0), 0.55),
    "ff_violet": ((0.7, 0.4, 1.0), 0.20), "ff_pink": ((1.0, 0.5, 0.85), 0.20),
    "light_shaft": ((1.0, 0.95, 0.75), 0.65), "aurora_glass": ((0.5, 0.95, 1.0), 0.18),
    "fire_jet": ((1.0, 0.55, 0.2), 0.95), "lantern": ((1.0, 0.75, 0.4), 0.9),
    "spawner": ((0.6, 0.8, 1.0), 0.3), "blue_ice": ((0.45, 0.75, 1.0), 0.05),
})
_shape0 = vr.shape


def _shape(mat):
    b, kind = vr.base_of(mat)
    if kind == "full" and b == "iron_fence":
        s = np.zeros((2, 2, 2), bool)
        s[0, :, 0] = True
        return s
    return _shape0(mat)


vr.shape = _shape

_put0 = World.put


def _put(self, x, y, z, name, only_air=False):
    """single-cell put that also takes a weighted mix (picked per cell)"""
    if not isinstance(name, str):
        xi, yi, zi = int(round(x)), int(round(y)), int(round(z))
        if not self.inb(xi, yi, zi):
            return
        name = self.mats[self.ids_for(name, np.array([xi]), yi, np.array([zi]))[0]]
    return _put0(self, x, y, z, name, only_air)


World.put = _put

AURORA = (("aurora_0", 0.24), ("aurora_1", 0.22), ("aurora_2", 0.2), ("aurora_3", 0.14), ("aurora_4", 0.2))
CASTLE = (("castle_brick", 0.78), ("castle_brick_worn", 0.17), ("castle_brick", 0.05))
DEADROCK = (("deadrock", 0.6), ("cobbled_deepslate", 0.2), ("tuff", 0.2))
SNOWROCK = (("snow_block", 0.55), ("packed_ice", 0.15), ("stone", 0.2), ("andesite", 0.1))
ICE = (("packed_ice", 0.55), ("ice", 0.25), ("blue_ice", 0.2))
MUD = (("mud", 0.55), ("packed_mud", 0.2), ("moss_block", 0.25))
SWAMPRUIN = (("mossy_stone_bricks", 0.45), ("stone_bricks", 0.25), ("cracked_stone_bricks", 0.2), ("mud_bricks", 0.1))


# ------------------------------------------------------------------ block roles (palette)
# Every structure is built in roles, never block ids. A script declares ROLES = {role: (default_id, stand_in)}:
# default_id is the block placed when no datapack palette maps the role (vanilla or Twilight Forest), stand_in is
# what this offline renderer draws for it (a material name or a weighted mix). A later palette JSON can map each
# role to other mods' blocks, gated on mod_loaded, falling back to default_id.
PAL = {}
DEFAULTS = {}


def use_roles(roles):
    PAL.clear()
    DEFAULTS.clear()
    for k, (default_id, stand_in) in roles.items():
        PAL[k] = stand_in
        DEFAULTS[k] = default_id


def R(role):
    return PAL[role]


def one(role, x=0, y=0, z=0):
    """a single material name for the role (picks from a mix by position)"""
    m = PAL[role]
    if isinstance(m, str):
        return m
    names = [n for n, _ in m]
    wts = np.cumsum([wt for _, wt in m])
    return names[min(int(np.searchsorted(wts / wts[-1], hsh(x, y, z, 5))), len(names) - 1)]


def roles_md(roles):
    lines = ["| role | default block |", "|---|---|"]
    for k, (d, _) in roles.items():
        lines.append(f"| {k} | `{d}` |")
    return "\n".join(lines)


# ------------------------------------------------------------------ 3D helpers
def grids(w):
    return np.ogrid[0:w.X, 0:w.Y, 0:w.Z]


def fill3(w, mask, mat):
    xs, ys, zs = np.nonzero(mask)
    if len(xs):
        w.W[xs, ys, zs] = w.ids_for(mat, xs, ys, zs)


def clear3(w, mask):
    w.W[mask] = 0


def ellipsoid(w, cx, cy, cz, rx, ry, rz):
    X, Y, Z = grids(w)
    return ((X - cx) / rx) ** 2 + ((Y - cy) / ry) ** 2 + ((Z - cz) / rz) ** 2 <= 1.0


def surface(w, base, amp, top, sub=(("dirt", 0.8), ("coarse_dirt", 0.2)), hmod=None, seed_mul=1.0):
    """heightmap terrain with the given top mix (no grass logic)"""
    from scipy import ndimage
    n = ndimage.gaussian_filter(w.rng.normal(size=(w.X, w.Z)), 14)
    n /= np.abs(n).max()
    s = ndimage.gaussian_filter(w.rng.normal(size=(w.X, w.Z)), 3)
    s /= np.abs(s).max()
    H = base + amp * n + 0.9 * s * seed_mul
    if hmod is not None:
        H = hmod(H)
    H = np.round(H).astype(int)
    w.H = H
    X, Y, Z = grids(w)
    Hb = H[:, None, :]
    fill3(w, Y < Hb - 3, (("stone", 0.7), ("andesite", 0.15), ("tuff", 0.15)))
    fill3(w, (Y >= Hb - 3) & (Y < Hb), sub)
    fill3(w, Y == Hb, top)
    return H


def column(w, x, z, y0, y1, mat):
    for y in range(int(y0), int(y1) + 1):
        w.put(x, y, z, mat if isinstance(mat, str) else w.mats[w.ids_for(mat, np.array([int(x)]), y,
                                                                         np.array([int(z)]))[0]])


def icicle(w, x, z, ytop, length, thick=True):
    """hanging ice spike: wide root, tapering tip"""
    for k in range(int(length)):
        y = ytop - k
        frac = k / max(length, 1)
        mat = one("spike_root") if frac < 0.35 else one("spike_mid") if frac < 0.75 else one("spike_tip")
        w.put(x, y, z, mat)
        if thick and frac < 0.4:
            for dx, dz in ((1, 0), (0, 1), (1, 1)):
                w.put(x + dx, y, z + dz, mat)


def spike_up(w, x, z, ybase, length, thick=True):
    for k in range(int(length)):
        frac = k / max(length, 1)
        m = one("spike_root") if frac < 0.4 else one("spike_mid") if frac < 0.8 else one("spike_tip")
        w.put(x, ybase + k, z, m)
        if thick and frac < 0.4:
            for dx, dz in ((1, 0), (0, 1), (1, 1)):
                w.put(x + dx, ybase + k, z + dz, m)


def pyramid(w, x0, x1, z0, z1, y0, mat, stair="deepslate_tile", tip=None, max_h=200):
    """square pyramid roof, stairs on the edges"""
    k = 0
    while x0 + k <= x1 - k and z0 + k <= z1 - k and k < max_h:
        m = w.rect(x0 + k, x1 - k, z0 + k, z1 - k)
        inner = w.rect(x0 + k + 1, x1 - k - 1, z0 + k + 1, z1 - k - 1)
        cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
        w.layer(y0 + k, inner, mat)
        if stair:
            w.stairs_layer(y0 + k, m & ~inner, cx, cz, stair, "bottom")
        else:
            w.layer(y0 + k, m & ~inner, mat)
        k += 1
    if tip:
        for i in range(tip[1]):
            w.put((x0 + x1) / 2, y0 + k + i, (z0 + z1) / 2, tip[0])
    return y0 + k


def box_walls(w, x0, x1, z0, z1, y0, y1, mat, th=1):
    for y in range(y0, y1 + 1):
        m = w.rect(x0, x1, z0, z1) & ~w.rect(x0 + th, x1 - th, z0 + th, z1 - th)
        w.layer(y, m, mat)


# ------------------------------------------------------------------ rendering
def below_normal():
    try:
        import ctypes
        k = ctypes.windll.kernel32
        k.SetPriorityClass(k.GetCurrentProcess(), 0x4000)
    except Exception:
        pass


def render(w, G, cam, Wpx, Hpx):
    cam = dict(cam)
    kw = {}
    for key in ("fog", "amb", "interior_floor", "exposure", "sun", "fogc"):
        if key in cam:
            kw[key] = cam.pop(key)
    GG = G
    if "cut" in cam:
        x0, x1, y0, z0, z1 = cam.pop("cut")
        keep = w.W.copy()
        w.W[x0:x1, y0:, z0:z1] = 0
        GG = vr.Grid(w)
        w.W = keep
    return vr.render_view(GG, cam, W=Wpx, H=Hpx, **kw)


def run(name, builders, roles, title, options, notes=""):
    """options: {opt: (option name, two plain sentences)}; writes options.md next to the renders"""
    below_normal()
    use_roles(roles)
    args = sys.argv[1:]
    scale = 1.0
    if "--scale" in args:
        scale = float(args[args.index("--scale") + 1])
    opts = [a for a in args if a in builders] or sorted(builders)
    out = os.path.join(ROOT, "build", "struct_dir", name)
    os.makedirs(out, exist_ok=True)
    md = [f"# {title}: direction options", ""]
    for o in sorted(options):
        nm, txt = options[o]
        md += [f"## {o}: {nm}", txt, f"Sheet: `{name}_{o}_sheet.png` (overview, arena cutaway, entrance)", ""]
    md += ["## Block roles", "Built in roles; a datapack palette can map each role to other mods' blocks, with the "
           "default used when none is mapped.", "", roles_md(roles), ""]
    if notes:
        md += ["## Hookup", notes, ""]
    with open(os.path.join(out, "options.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(md))
    if "--md" in args:
        return
    for o in opts:
        w, info = builders[o]()
        G = vr.Grid(w)
        imgs = {}
        for v, (pw, ph) in (("overview", (1600, 900)), ("arena", (1280, 720)), ("entrance", (1280, 720))):
            img = render(w, G, info["cams"][v], int(pw * scale), int(ph * scale))
            img.save(os.path.join(out, f"{name}_{o}_{v}.png"), optimize=True)
            imgs[v] = img
            print(name, o, v, flush=True)
        W0 = imgs["overview"].width
        half = W0 // 2
        h2 = int(half * 9 / 16)
        sheet = Image.new("RGB", (W0, imgs["overview"].height + h2 + 6), (24, 24, 28))
        sheet.paste(imgs["overview"], (0, 0))
        y = imgs["overview"].height + 6
        sheet.paste(imgs["arena"].resize((half - 3, h2), Image.LANCZOS), (0, y))
        sheet.paste(imgs["entrance"].resize((half - 3, h2), Image.LANCZOS), (half + 3, y))
        sheet.save(os.path.join(out, f"{name}_{o}_sheet.png"), optimize=True)


# ------------------------------------------------------------------ lived-in interiors (loot, decor, walk points)
# The same item list the Lich Tower uses: w._items[(x, y, z)] = ("chest", table, facing, wood) for a Twilight Forest
# loot chest, ("block", id, props) for a decor block that needs block properties; w._points are the places the
# walk check (here and in the game self-test) must reach, the first one being where the walk starts.
def interior_start(w):
    if not hasattr(w, "_items"):
        w._items, w._points = {}, []


def item(w, x, y, z, token, it):
    w.put(x, y, z, token)
    w._items[(int(x), int(y), int(z))] = it


def loot(w, x, y, z, table, facing, wood="twilight_oak"):
    item(w, x, y, z, "chest", ("chest", "twilightforest:chests/" + table, facing, wood))


def deco(w, x, y, z, token, bid, props=None):
    """a block placed with properties in game; token is what the offline renderer draws"""
    item(w, x, y, z, token, ("block", bid, dict(props or {})))


def point(w, name, x, y, z):
    w._points.append((name, int(x), int(y), int(z)))


def _base(role):
    m = PAL[role]
    return m if isinstance(m, str) else m[0][0]


def slab(role, half="bottom"):
    return f"L:{_base(role)}:{half}"


def stair(role, facing, half="bottom"):
    return f"S:{_base(role)}:{facing}:{half}"


def hollow(w, x0, x1, z0, z1, y0, y1):
    for y in range(y0, y1 + 1):
        w.clear(y, w.rect(x0, x1, z0, z1))


def ramp(w, steps, f0, full_role, slab_role, fill=True):
    """a slab-and-block stair a player walks up without jumping: steps[j] are the cells of step j, each half a
    block above the last, from a floor whose top block is at y f0; solid under every step"""
    for j, cells in enumerate(steps):
        s = f0 + 1 + (j + 1) * 0.5
        for x, z in cells:
            top = int(s) if s % 1 else int(s) - 1
            for y in range(f0 + 1, top) if fill else ():
                w.put(x, y, z, one(full_role, x, y, z))
            w.put(x, top, z, slab(slab_role) if s % 1 else one(full_role, x, top, z))
            for y in range(top + 1, top + 3):
                if w.get(x, y, z) not in (None, "air"):
                    w.put(x, y, z, "air")


FLUIDS = ("water", "@water", "lava", "@lava", "powder_snow", "@hazard_drift")


def collision_top(name):
    """height of a block's collision box top in its cell (None: walk through it)"""
    if name in FLUIDS:
        return None
    import struct_a_lich as L
    return L.collision_top(name)


def walk_report(w):
    import struct_a_lich as L
    mats, W = w.mats, w.W

    over = {k: ("chest" if it[0] == "chest" else it[1].split(":")[-1]) for k, it in w._items.items()}

    def names(x, y, z):
        if (x, y, z) in over:
            return over[(x, y, z)]
        if 0 <= x < W.shape[0] and 0 <= y < W.shape[1] and 0 <= z < W.shape[2]:
            v = W[x, y, z]
            n = None if v == 0 else mats[v]
            return None if n in FLUIDS else n
        return None
    pts = w._points
    reach = L.walk(names, pts[0][1:])
    miss = [n for n, x, y, z in pts if not any(abs(f - y) <= 0.6 for f in reach.get((x, z), []))]
    chests = [k for k, it in w._items.items() if it[0] == "chest"]
    stuck = [k for k in chests if not any(abs(f - k[1]) <= 1.0 for d in ((1, 0), (-1, 0), (0, 1), (0, -1))
                                          for f in reach.get((k[0] + d[0], k[2] + d[1]), []))]
    tables = {}
    for k in chests:
        t = w._items[k][1].split("/")[-1]
        tables[t] = tables.get(t, 0) + 1
    return {"points": len(pts), "missed": miss, "chests": len(chests), "tables": tables, "chests_unreachable": stuck}
