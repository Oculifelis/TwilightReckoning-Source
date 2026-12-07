"""Shared helpers for the structure direction blockouts (struct_a_*.py): extra render materials, a square maze
generator, small builders and the sheet writer.

Each struct_a_<name>.py defines BUILDS = {"O": build_O, "A": ..., "B": ..., "C": ...}; build_X() returns
(world, cams) with cams holding "overview", "arena" and "entrance" cameras. "O" is a rough stand-in for the
original structure at its old size, drawn once and shown beside every option for comparison.

Sheets: build/struct_dir/<name>/<name>_<X>.png, a 2x2 grid with no text:
    top left overview, top right arena, bottom left entrance, bottom right the original at the overview camera.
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

# render-only extras (kept here so the shared renderer stays untouched)
vr.SPECIAL.update({
    "mycelium": ("mycelium_top", "mycelium_side", None),
    "jack_o_lantern": ("pumpkin_top", "jack_o_lantern", None),
    "pumpkin": ("pumpkin_top", "pumpkin_side", None),
    "smooth_stone": ("smooth_stone", "smooth_stone_slab_side", None),
    "hedge": ("oak_leaves", "oak_leaves", (0.30, 0.50, 0.20)),
    "hedge_dark": ("dark_oak_leaves", "dark_oak_leaves", (0.26, 0.44, 0.18)),
    "nagastone": ("green_terracotta", "green_terracotta", (1.05, 1.15, 1.0)),
    "water": ("water_still", "water_still", (0.25, 0.42, 0.62)),
    "lava": ("lava_still", "lava_still", None),
    "lantern": ("lantern", "lantern", None),
    "red_mushroom_block": ("red_mushroom_block", "red_mushroom_block", None),
    "brown_mushroom_block": ("brown_mushroom_block", "brown_mushroom_block", None),
    "mushroom_stem": ("mushroom_stem", "mushroom_stem", None),
    "shroomlight": ("shroomlight", "shroomlight", None),
    "iron_bars": ("iron_bars", "iron_bars", None),
    "birch_planks": ("birch_planks", "birch_planks", None),
    "torch": ("torch", "torch", None),
    "chest": ("oak_planks", "oak_planks", (0.9, 0.7, 0.45)),
    "spawner": ("spawner", "spawner", None),
    "glow_lichen_wall": ("glow_lichen", "glow_lichen", None),
})
vr.EMIT.update({
    "jack_o_lantern": ((1.0, 0.7, 0.3), 0.9), "lantern": ((1.0, 0.75, 0.4), 0.95),
    "torch": ((1.0, 0.75, 0.4), 0.85), "shroomlight": ((1.0, 0.65, 0.35), 0.7), "lava": ((1.0, 0.5, 0.2), 0.9),
    "spawner": ((0.9, 0.4, 0.9), 0.4),
})
_shape0 = vr.shape


def _shape(mat):
    b, kind = vr.base_of(mat)
    s = np.zeros((2, 2, 2), bool)
    if kind == "full" and b in ("torch", "lantern"):
        s[0, 0, 0] = True
        return s
    if kind == "full" and b == "iron_bars":
        s[0, :, 0] = True
        s[1, :, 1] = True
        return s
    if kind == "full" and b == "water":
        s[:, 0, :] = True
        return s
    return _shape0(mat)


vr.shape = _shape

World = bk.World
hsh = bk.hsh
WALL, TRIM, FOUND, ROOF, FLOOR = bk.WALL, bk.TRIM, bk.FOUND, bk.ROOF, bk.FLOOR
STONE = (("stone_bricks", 0.72), ("mossy_stone_bricks", 0.14), ("cracked_stone_bricks", 0.14))
MOSSY = (("mossy_stone_bricks", 0.5), ("stone_bricks", 0.3), ("cracked_stone_bricks", 0.1), ("mossy_cobblestone", 0.1))
COBBLE = (("cobblestone", 0.5), ("mossy_cobblestone", 0.4), ("andesite", 0.1))
HEDGE = (("hedge", 0.9), ("hedge_dark", 0.1))
LAWN = (("grass_block", 0.86), ("moss_block", 0.08), ("coarse_dirt", 0.06))


def flat_ground(w, base, amp=2.0, flat=None, r_flat=0, cx=None, cz=None):
    """forest terrain flattened to `base` inside a square of half-size r_flat (blended outside)"""
    cx = w.X // 2 if cx is None else cx
    cz = w.Z // 2 if cz is None else cz

    def hmod(H):
        d = np.maximum(np.abs(w.XX - cx), np.abs(w.ZZ - cz)).astype(float)
        t = np.clip((d - r_flat) / 14.0, 0, 1)
        return base * (1 - t) + H * t
    w.terrain(base=base, amp=amp, hmod=hmod)


def box(w, x0, x1, y0, y1, z0, z1, mat):
    m = w.rect(x0, x1, z0, z1)
    for y in range(y0, y1 + 1):
        w.layer(y, m, mat)


def hollow(w, x0, x1, y0, y1, z0, z1):
    m = w.rect(x0, x1, z0, z1)
    for y in range(y0, y1 + 1):
        w.clear(y, m)


def ground_fill(w, mask, ytop, mat=FOUND):
    w.foundation(mask, ytop, mat)


def maze(nx, nz, seed, loops=0.0, keep_open=()):
    """recursive backtracker on an nx x nz cell grid. Returns (east, south) bool arrays: True = wall between cell
    (i,j) and (i+1,j) / (i,j+1). loops: share of extra walls knocked out. keep_open: cells merged into one room."""
    rng = np.random.default_rng(seed)
    east = np.ones((nx, nz), bool)
    south = np.ones((nx, nz), bool)
    seen = np.zeros((nx, nz), bool)
    room = set(keep_open)
    for (i, j) in room:
        seen[i, j] = True
        if (i + 1, j) in room:
            east[i, j] = False
        if (i, j + 1) in room:
            south[i, j] = False
    start = (0, 0) if not room else next(iter(room))
    stack = [start] if not room else list(room)
    if not room:
        seen[start] = True
    while stack:
        i, j = stack[-1]
        nb = [(i + di, j + dj) for di, dj in ((1, 0), (-1, 0), (0, 1), (0, -1))
              if 0 <= i + di < nx and 0 <= j + dj < nz and not seen[i + di, j + dj]]
        if not nb:
            stack.pop()
            continue
        a, b = nb[rng.integers(len(nb))]
        if a != i:
            east[min(a, i), j] = False
        else:
            south[i, min(b, j)] = False
        seen[a, b] = True
        stack.append((a, b))
    if loops:
        r = rng.random((nx, nz))
        east &= ~(r < loops)
        r = rng.random((nx, nz))
        south &= ~(r < loops)
    return east, south


def maze_walls(nx, nz, cell, th, east, south, outer=True, gates=()):
    """-> 2D bool (Wx, Wz) wall mask of size nx*cell+th; gates: list of (side, index) left open in the outer wall"""
    WX, WZ = nx * cell + th, nz * cell + th
    m = np.zeros((WX, WZ), bool)
    for i in range(nx + 1):
        for j in range(nz + 1):
            m[i * cell:i * cell + th, j * cell:j * cell + th] = True  # posts
    for i in range(nx):
        for j in range(nz):
            x0, z0 = i * cell, j * cell
            if i < nx - 1 and east[i, j] or (i == nx - 1 and outer):
                m[x0 + cell:x0 + cell + th, z0:z0 + cell + th] = True
            if j < nz - 1 and south[i, j] or (j == nz - 1 and outer):
                m[x0:x0 + cell + th, z0 + cell:z0 + cell + th] = True
            if i == 0 and outer:
                m[0:th, z0:z0 + cell + th] = True
            if j == 0 and outer:
                m[x0:x0 + cell + th, 0:th] = True
    for side, k in gates:
        a = k * cell + th
        if side == "n":
            m[a:a + cell - th, 0:th] = False
        elif side == "s":
            m[a:a + cell - th, WZ - th:WZ] = False
        elif side == "w":
            m[0:th, a:a + cell - th] = False
        else:
            m[WX - th:WX, a:a + cell - th] = False
    return m


def place2d(w, ox, oz, m2):
    """2D mask in local coords -> world-size mask"""
    out = np.zeros((w.X, w.Z), bool)
    sx, sz = m2.shape
    x1, z1 = min(ox + sx, w.X), min(oz + sz, w.Z)
    out[ox:x1, oz:z1] = m2[:x1 - ox, :z1 - oz]
    return out


def statue_serpent(w, P, cx, y0, cz, r=3.0, turns=2.2, h=10, head_dir=(0, 1)):
    """a coiled serpent column in nagastone: a helix of blocks rising, head on top"""
    n = 220
    for k in range(n):
        t = k / n
        a = t * turns * 2 * math.pi
        rr = r * (1 - 0.45 * t)
        x, z = cx + math.cos(a) * rr, cz + math.sin(a) * rr
        y = y0 + t * h
        th = 1 if t < 0.85 else 0
        for dx in range(-th, th + 1):
            for dz in range(-th, th + 1):
                w.put(x + dx, y, z + dz, P("kerb") if hsh(int(x), int(y), int(z)) > 0.25 else P("wall_mossy"))
    hx, hz = cx + head_dir[0] * 1, cz + head_dir[1] * 1
    box(w, int(hx) - 1, int(hx) + 1, int(y0 + h), int(y0 + h) + 1, int(hz) - 1, int(hz) + 2, P("kerb"))
    w.put(hx - 1, y0 + h + 1, hz + 2, P("eye"))
    w.put(hx + 1, y0 + h + 1, hz + 2, P("eye"))


def one(mat, x, y, z):
    """a single block name out of a weighted mix (put() takes one name)"""
    if isinstance(mat, str):
        return mat
    r = hsh(int(x), int(y), int(z)) * sum(wt for _, wt in mat)
    for name, wt in mat:
        r -= wt
        if r <= 0:
            return name
    return mat[-1][0]


def below_normal():
    try:
        import ctypes
        k = ctypes.windll.kernel32
        k.SetPriorityClass(k.GetCurrentProcess(), 0x4000)
    except Exception:
        pass


def render(w, cam, Wpx=960, Hpx=540):
    cam = dict(cam)
    kw = {k: cam.pop(k) for k in ("fog", "amb", "interior_floor", "exposure", "sun") if k in cam}
    keep = w.W.copy()
    if "cut" in cam:   # one box or a list of boxes (x0, x1, y0, z0, z1): everything from y0 up is stripped
        cuts = cam.pop("cut")
        for x0, x1, y0, z0, z1 in ([cuts] if isinstance(cuts[0], (int, np.integer)) else cuts):
            w.W[max(x0, 0):x1, y0:, max(z0, 0):z1] = 0
    # keep the camera out of trees and walls: clear a small ball around the eye
    ex, ey, ez = (int(round(v)) for v in cam["eye"])
    for dx in range(-3, 4):
        for dy in range(-3, 4):
            for dz in range(-3, 4):
                if dx * dx + dy * dy + dz * dz <= 9:
                    X, Y, Z = ex + dx, ey + dy, ez + dz
                    if 0 <= X < w.W.shape[0] and 0 <= Y < w.W.shape[1] and 0 <= Z < w.W.shape[2]:
                        w.W[X, Y, Z] = 0
    G = vr.Grid(w)
    w.W = keep
    return vr.render_view(G, cam, W=Wpx, H=Hpx, **kw)


def run(name, builds, argv):
    below_normal()
    out = os.path.join(ROOT, "build", "struct_dir", name)
    os.makedirs(out, exist_ok=True)
    opts = [a for a in argv if a in builds] or list(builds)
    scale = 1.0
    if "--scale" in argv:
        scale = float(argv[argv.index("--scale") + 1])
    Wp, Hp = int(960 * scale), int(540 * scale)
    wO, _ = builds["O"]()
    for o in opts:
        if o == "O":
            continue
        w, cams = builds[o]()
        tiles = {}
        for v in ("overview", "arena", "entrance"):
            tiles[v] = render(w, cams[v], Wp, Hp)
            tiles[v].save(os.path.join(out, f"_{name}_{o}_{v}.png"))
            print(name, o, v, flush=True)
        # the original drawn from this option's overview camera
        orig = render(wO, cams["overview"], Wp, Hp)
        sheet = Image.new("RGB", (Wp * 2 + 6, Hp * 2 + 6), (20, 20, 24))
        sheet.paste(tiles["overview"], (0, 0))
        sheet.paste(tiles["arena"], (Wp + 6, 0))
        sheet.paste(tiles["entrance"], (0, Hp + 6))
        sheet.paste(orig, (Wp + 6, Hp + 6))
        sheet.save(os.path.join(out, f"{name}_{o}.png"), optimize=True)
        print(name, o, "sheet", flush=True)


class Palette:
    """Block roles. Each role holds the default block the game would place (vanilla or Twilight Forest id), the
    vanilla stand-in drawn here (a name or a weighted mix) and the base used for its stairs and slabs. A datapack
    palette can later map any role to another mod's block (gated on that mod being loaded, default otherwise);
    the blockouts only ever ask for roles."""

    def __init__(self, roles):
        self.roles = roles

    def __call__(self, role):
        return self.roles[role][1]

    def stair(self, role, facing, half="bottom"):
        return f"S:{self.roles[role][2]}:{facing}:{half}"

    def slab(self, role, kind="bottom"):
        return f"L:{self.roles[role][2]}:{kind}"

    def base(self, role):
        return self.roles[role][2]

    def table(self):
        """markdown lines: role, game default, render stand-in"""
        out = ["| role | default block | drawn as |", "|---|---|---|"]
        for k, (game, draw, _) in self.roles.items():
            d = draw if isinstance(draw, str) else ", ".join(n for n, _ in draw)
            out.append(f"| {k} | {game} | {d} |")
        return out
