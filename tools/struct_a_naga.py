"""Naga Courtyard revamp directions: the original's walled square of serpent-pillared stone walls, a hedge maze of
thick hedges on nagastone kerbs, etched paths and raised terraces, rebuilt bigger around a lawn arena for the
reworked Naga (long charge lanes that end on a wall, soft ground for the burrow, room for the 9-block ring rush).

    python tools/struct_a_naga.py [A B C] [--scale 1.0]

O is a rough stand-in for the original at its old size (about 48 across), shown beside each option.
Materials are vanilla stand-ins: nagastone = green terracotta, etched/spiral stone = chiseled stone bricks.
"""
import math
import sys

import numpy as np
from scipy import ndimage

import struct_a_common as sc
from struct_a_common import World, box, hsh

C, G = 100, 20

# role: (default block in game, vanilla stand-in drawn here, stairs/slab base)
P = sc.Palette({
    "wall": ("minecraft:stone_bricks", (("stone_bricks", 0.74), ("mossy_stone_bricks", 0.13), ("cracked_stone_bricks", 0.13)), "stone_brick"),
    "wall_mossy": ("minecraft:mossy_stone_bricks", "mossy_stone_bricks", "mossy_stone_brick"),
    "wall_decayed": ("minecraft:cobblestone", (("cobblestone", 0.5), ("mossy_cobblestone", 0.4), ("andesite", 0.1)), "cobblestone"),
    "trim": ("twilightforest:spiral_bricks", "chiseled_stone_bricks", "stone_brick"),
    "pillar": ("twilightforest:nagastone_pillar", (("nagastone", 0.75), ("mossy_stone_bricks", 0.25)), "stone_brick"),
    "kerb": ("twilightforest:nagastone", "nagastone", "stone_brick"),
    "eye": ("minecraft:glowstone", "lit_window", "stone_brick"),
    "path": ("twilightforest:etched_nagastone", (("chiseled_stone_bricks", 0.5), ("stone_bricks", 0.3), ("mossy_stone_bricks", 0.2)), "stone_brick"),
    "coping": ("minecraft:smooth_stone_slab", "smooth_stone", "smooth_stone"),
    "border": ("minecraft:sandstone_slab", "sandstone", "sandstone"),
    "hedge": ("twilightforest:twilight_oak_leaves", (("hedge", 0.9), ("hedge_dark", 0.1)), "oak"),
    "hedge_trunk": ("twilightforest:twilight_oak_log", "log_oak", "oak"),
    "floor": ("minecraft:grass_block", (("grass_block", 0.86), ("moss_block", 0.08), ("coarse_dirt", 0.06)), "stone_brick"),
    "fill": ("minecraft:dirt", "dirt", "stone_brick"),
    "moss": ("minecraft:moss_carpet", "mossy_cobblestone", "mossy_cobblestone"),
    "water": ("minecraft:water", "water", "stone_brick"),
    "hazard": ("minecraft:lava", "lava", "stone_brick"),
    "light": ("minecraft:lantern", "lantern", "stone_brick"),
})


def sq_gate(w, half, pad):
    """forest keep-out: the walled square plus an open approach south of the gate"""
    m = sq(w, half + pad)
    m[C - 14:C + 15, C + half:C + half + 34] = True
    return m


def new_world(half, seed):
    w = World(200, 80, 200, seed=seed)
    sc.flat_ground(w, G, amp=2.2, r_flat=half + 4)
    return w


def sq(w, h):
    return w.rect(C - h, C + h, C - h, C + h)


def court_wall(w, half, H, thick=3, every=11, decayed=0.0, gate=7, seed=0):
    """square courtyard wall with serpent pillars; decayed > 0 breaks the top and swaps to cobblestone"""
    ring = sq(w, half) & ~sq(w, half - thick)
    top = np.full((w.X, w.Z), H, int)
    if decayed:
        n = ndimage.gaussian_filter(np.random.default_rng(seed).normal(size=(w.X, w.Z)), 3)
        n = n / np.abs(n).max()
        top = (H - np.clip((n + 0.3) * decayed * H, 0, H - 1)).astype(int)
    mat = P("wall_decayed") if decayed else P("wall")
    for y in range(G - 3, G + H + 1):
        m = ring & (top >= y - G)
        w.layer(y, m, mat)
        if y == G + H - 2 and not decayed:
            w.layer(y, m, P("trim"))
    cap = ring & (top == H)
    w.layer(G + H + 1, cap, P.slab("coping") if not decayed else P.slab("wall_decayed"))
    # outward drip course of upside-down stairs
    outer = sq(w, half + 1) & ~sq(w, half)
    # only where the wall behind still reaches that height
    held = ndimage.binary_dilation(ring & (top >= H), structure=ndimage.generate_binary_structure(2, 1))
    w.stairs_layer(G + H, outer & held & (hsh(w.XX, 0, w.ZZ) > (decayed * 1.5)), C, C, P.base("wall"), "top",
                   outward=True)
    # serpent pillars, sticking out both faces
    k = -half
    while k <= half:
        for (px, pz) in ((C + k, C - half + 1), (C + k, C + half - 1), (C - half + 1, C + k), (C + half - 1, C + k)):
            if abs(px - C) < gate // 2 + 3 and pz > C:
                continue
            m = w.rect(px - 1, px + 1, pz - 1, pz + 1) if abs(pz - C) == half - 1 or abs(px - C) == half - 1 else None
            ph = H + 3 if not decayed else int(H - decayed * 5 * hsh(px, 1, pz) * 2)
            mm = w.rect(px - 1, px + 1, pz - 2, pz + 2) if abs(pz - C) == half - 1 else w.rect(px - 2, px + 2, pz - 1, pz + 1)
            for y in range(G - 1, G + ph + 1):
                w.layer(y, mm, P("pillar") if 2 < y - G < ph - 1 else P("trim"))
            w.layer(G + ph + 1, mm, P.slab("coping"))
            if not decayed:
                w.put(px, G + ph + 2, pz, P("kerb"))
        k += every
    # corner bastions (the inner/outer corner pieces)
    for sx in (-1, 1):
        for sz in (-1, 1):
            bx, bz = C + sx * (half - 2), C + sz * (half - 2)
            mm = w.rect(bx - 4, bx + 4, bz - 4, bz + 4)
            bh = H + 4 if not decayed else int(H * (1 - decayed * 0.6 * hsh(bx, 2, bz)))
            for y in range(G - 3, G + bh + 1):
                w.layer(y, mm, mat if (y - G) % 7 else P("trim"))
            w.layer(G + bh + 1, mm & ~w.rect(bx - 3, bx + 3, bz - 3, bz + 3), mat)
            w.layer(G + bh + 2, mm & ~w.rect(bx - 3, bx + 3, bz - 3, bz + 3) & ((w.XX + w.ZZ) % 2 == 0), mat)
            w.layer(G + bh + 1, w.rect(bx - 3, bx + 3, bz - 3, bz + 3), P.slab("coping"))
    # south gate
    gx0, gx1 = C - gate // 2, C + gate // 2
    for y in range(G + 1, G + H - 2):
        w.clear(y, w.rect(gx0, gx1, C + half - thick - 1, C + half + 1))
    for dx in (-gate // 2 - 2, gate // 2 + 2):   # tall gate serpents
        sc.statue_serpent(w, P, C + dx, G + 1, C + half + 2, r=1.6, turns=2.6, h=H + 5, head_dir=(0, 1))
    w.layer(G + H - 2, w.rect(gx0, gx1, C + half - thick, C + half) & (np.abs(w.XX - C) > gate // 2 - 2), P.stair("wall", "south", "top"))


def hedge_maze(w, half, inner_half, pitch, th, hh, seed, holes=(), big=False):
    """maze of thick hedges over the band between the outer wall and the inner arena square"""
    n = (2 * half - 6) // pitch
    span = n * pitch + th
    ox = C - span // 2
    keep = [(i, j) for i in range(n) for j in range(n)
            if abs(ox + i * pitch + pitch / 2 - C) < inner_half + 1 and abs(ox + j * pitch + pitch / 2 - C) < inner_half + 1]
    east, south = sc.maze(n, n, seed, loops=0.18, keep_open=keep)
    m2 = sc.maze_walls(n, n, pitch, th, east, south, outer=False)
    m = sc.place2d(w, ox, ox, m2) & ~sq(w, inner_half + 2) & sq(w, half - 4)
    for hx0, hx1, hz0, hz1 in holes:
        m &= ~w.rect(hx0, hx1, hz0, hz1)
    m &= ~(w.rect(C - 3, C + 3, C + inner_half, C + half))   # main walk from the gate
    edge = m & ~ndimage.binary_erosion(m)
    w.layer(G + 1, edge, P("kerb") if not big else P("wall_mossy"))
    for y in range(G + 1, G + hh + 1):
        w.layer(y, m & ~(edge & (y == G + 1)), P("hedge"))
    if big:   # overgrown: uneven, spilling tops
        top = m & (hsh(w.XX, 5, w.ZZ) < 0.55)
        w.layer(G + hh + 1, top, P("hedge"))
    trunk = m & ndimage.binary_erosion(m, iterations=1) & (hsh(w.XX, 9, w.ZZ) < 0.05)
    for y in range(G + 1, G + hh):
        w.layer(y, trunk, P("hedge_trunk"))
    # etched path stripes down the middle of each corridor
    pa = (~m) & sq(w, half - 4) & ~sq(w, inner_half + 2)
    lx = ((w.XX - ox) % pitch) == th + (pitch - th) // 2
    lz = ((w.ZZ - ox) % pitch) == th + (pitch - th) // 2
    stripe = pa & (lx | lz)
    w.layer(G, stripe, P("path"))
    w.layer(G, w.rect(C - 2, C + 2, C + inner_half, C + half), P("path"))


def terrace(w, cx, cz, size, kind, rise=3):
    h = size // 2
    m = w.rect(cx - h, cx + h, cz - h, cz + h)
    for y in range(G + 1, G + rise):
        w.layer(y, m, P("fill"))
    w.layer(G + rise, m, P("floor"))
    ring = m & ~w.rect(cx - h + 1, cx + h - 1, cz - h + 1, cz + h - 1)
    for y in range(G + 1, G + rise + 1):
        w.layer(y, ring, P("wall") if y < G + rise else P("trim"))
    w.layer(G + rise + 1, ring, P.slab("wall"))
    w.layer(G + rise, ring & ~w.rect(cx - h + 2, cx + h - 2, cz - h + 2, cz + h - 2), P.slab("border", "top"))
    if kind == "fire":
        box(w, cx - 2, cx + 2, G + rise, G + rise, cz - 2, cz + 2, P("trim"))
        box(w, cx - 1, cx + 1, G + rise, G + rise, cz - 1, cz + 1, P("hazard"))
    elif kind == "reservoir":
        box(w, cx - h + 3, cx + h - 3, G + rise, G + rise, cz - h + 3, cz + h - 3, P("water"))
    elif kind == "statue":
        sc.statue_serpent(w, P, cx, G + rise + 1, cz, r=2.2, turns=2.0, h=8)
    elif kind == "channel":
        box(w, cx - h + 2, cx + h - 2, G + rise, G + rise, cz - 1, cz + 1, P("water"))


def sunken_arena(w, ah, depth, wall_h, entries=4, mat=P("wall"), broken=0.0):
    m = sq(w, ah)
    for y in range(G - depth + 1, G + 1):
        w.clear(y, m)
    w.layer(G - depth, m, P("floor"))
    ring = sq(w, ah + 2) & ~sq(w, ah)
    top = np.full((w.X, w.Z), G + wall_h, int)
    if broken:
        n = ndimage.gaussian_filter(np.random.default_rng(3).normal(size=(w.X, w.Z)), 2.5)
        top = (top - np.clip(n / np.abs(n).max() * broken * 8 + broken * 2, 0, wall_h + depth - 1)).astype(int)
    for y in range(G - depth - 2, G + wall_h + 1):
        w.layer(y, ring & (top >= y), mat if (y - G) != 0 else P("trim"))
    w.layer(G + wall_h + 1, ring & (top == G + wall_h), P.slab("coping"))
    sides = [("s", 0, 1), ("n", 0, -1), ("e", 1, 0), ("w", -1, 0)][:entries]
    for _, dx, dz in sides:   # stair entries
        for k in range(depth + 3):
            y = G - k
            dd = ah + 2 - k
            if dx == 0:
                cell = w.rect(C - 2, C + 2, C + dz * dd, C + dz * dd)
                face = "south" if dz > 0 else "north"
            else:
                cell = w.rect(C + dx * dd, C + dx * dd, C - 2, C + 2)
                face = "east" if dx > 0 else "west"
            for yy in range(y, G + wall_h + 2):
                w.clear(yy, cell)
            if y > G - depth:
                w.layer(y, cell, P.stair("wall", face))
                for yy in range(G - depth, y):
                    w.layer(yy, cell, P("wall"))


def cams(half, ah, arena_y):
    return {
        "overview": {"eye": (C + half * 0.9 + 14, G + half * 0.75 + 16, C + half * 1.15 + 26), "target": (C - 3, G - 4, C - 6),
                     "fov": 58, "fog": 420},
        "arena": {"eye": (C + ah - 3, arena_y + 13, C + ah - 1), "target": (C - ah * 0.6, arena_y, C - ah * 0.55),
                  "fov": 76},
        "entrance": {"eye": (C + 10, G + 8, C + half + 22), "target": (C, G + 5, C + half - 4), "fov": 62},
    }


# ------------------------------------------------------------------ O: the original, rough, old size
def build_O():
    w = new_world(24, 5)
    half = 24
    court_wall(w, half, 8, thick=2, every=11, gate=5)
    hedge_maze(w, half, 9, 7, 3, 5, seed=2)
    terrace(w, C, C, 17, "statue")
    w.forest(40, avoid=sq_gate(w, half, 8))
    return w, cams(half, 8, G + 3)


# ------------------------------------------------------------------ A: Grand Courtyard
def build_A():
    half, ah = 54, 22
    w = new_world(half, 11)
    court_wall(w, half, 12, thick=3, every=13, gate=9)
    holes = []
    corners = []
    for sx, sz, kind in ((-1, -1, "fire"), (1, -1, "reservoir"), (-1, 1, "channel"), (1, 1, "statue")):
        cx, cz = C + sx * (half - 14), C + sz * (half - 14)
        holes.append((cx - 9, cx + 9, cz - 9, cz + 9))
        corners.append((cx, cz, kind))
    hedge_maze(w, half, ah + 3, 8, 3, 6, seed=4, holes=holes)
    for cx, cz, kind in corners:
        terrace(w, cx, cz, 17, kind)
    sunken_arena(w, ah, 2, 3)
    for sx in (-1, 1):   # coiled serpents on the arena corners, outside the lanes
        for sz in (-1, 1):
            sc.statue_serpent(w, P, C + sx * (ah + 5), G + 1, C + sz * (ah + 5), r=2.6, turns=2.4, h=13,
                              head_dir=(-sx, 0))
    w.forest(45, avoid=sq_gate(w, half, 8))
    return w, cams(half, ah, G - 2)


# ------------------------------------------------------------------ B: Terraced Serpent Garden
def build_B():
    half, ah = 50, 25
    w = new_world(half, 12)
    court_wall(w, half, 10, thick=3, every=11, gate=7)
    hedge_maze(w, half, ah + 5, 8, 3, 6, seed=6, big=True)
    # raised terrace arena: three stepped tiers like the old terraces, slab borders, a moat ring
    for tier, (r, y) in enumerate(((ah + 4, G + 1), (ah + 2, G + 2), (ah, G + 3))):
        m = sq(w, r)
        for yy in range(G + 1, y + 1):
            w.layer(yy, m, P("fill"))
        w.layer(y, m, P("floor"))
        ring = m & ~sq(w, r - 1)
        w.layer(y, ring, P("trim") if tier == 2 else P("wall"))
        w.layer(y + 1, ring & ~sq(w, r - 1), P.slab("wall") if tier < 2 else "air")
    moat = sq(w, ah + 7) & ~sq(w, ah + 5)
    w.layer(G, moat, P("water"))
    w.layer(G - 1, moat, P("wall"))
    # parapet with eight serpent posts the charge can slam into
    par = sq(w, ah + 1) & ~sq(w, ah)
    for y in range(G + 4, G + 6):
        w.layer(y, par & ~(w.rect(C - 3, C + 3, 0, 199) | w.rect(0, 199, C - 3, C + 3)), P("pillar"))
    w.layer(G + 6, par & ~(w.rect(C - 3, C + 3, 0, 199) | w.rect(0, 199, C - 3, C + 3)), P.slab("coping"))
    for a in range(8):
        ang = a * math.pi / 4 + math.pi / 8
        px, pz = C + math.cos(ang) * (ah - 1) * 1.08, C + math.sin(ang) * (ah - 1) * 1.08
        px, pz = int(np.clip(px, C - ah + 2, C + ah - 2)), int(np.clip(pz, C - ah + 2, C + ah - 2))
        box(w, px - 1, px + 1, G + 4, G + 10, pz - 1, pz + 1, P("pillar"))
        box(w, px - 1, px + 1, G + 11, G + 11, pz - 1, pz + 1, P("trim"))
        w.put(px, G + 12, pz, P("light"))
    # cross paths of etched stone (the charge lanes)
    lanes = (w.rect(C - 1, C + 1, C - ah + 1, C + ah - 1) | w.rect(C - ah + 1, C + ah - 1, C - 1, C + 1))
    w.layer(G + 3, lanes, P("path"))
    # bridges over the moat
    for dx, dz in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        for k in range(ah + 4, ah + 9):
            x, z = C + dx * k, C + dz * k
            cell = w.rect(x - 2, x + 2, z, z) if dx == 0 else w.rect(x, x, z - 2, z + 2)
            w.layer(G + 1, cell, P.slab("wall"))
            for yy in range(G + 2, G + 8):
                w.clear(yy, cell)
    w.forest(45, avoid=sq_gate(w, half, 8))
    return w, cams(half, ah, G + 3)


# ------------------------------------------------------------------ C: Overgrown Decayed Courtyard
def build_C():
    half, ah = 50, 23
    w = new_world(half, 13)
    court_wall(w, half, 11, thick=3, every=11, decayed=0.55, gate=9, seed=4)
    hedge_maze(w, half, ah + 3, 8, 3, 7, seed=9, big=True)
    sunken_arena(w, ah, 1, 3, mat=P("wall_decayed"), broken=0.6)
    # ring of nagastone columns, a few standing whole, most snapped, two fallen across the lawn
    for i in range(16):
        ang = 2 * math.pi * i / 16
        px, pz = int(C + math.cos(ang) * (ah - 4)), int(C + math.sin(ang) * (ah - 4))
        hgt = [12, 4, 7, 2, 12, 5, 3, 9][i % 8]
        box(w, px - 1, px, G, G + hgt, pz - 1, pz, P("pillar"))
        if hgt == 12:
            box(w, px - 2, px + 1, G + 13, G + 13, pz - 2, pz + 1, P("trim"))
    for (x0, z0, x1, z1) in ((C - 12, C - 6, C - 3, C - 13), (C + 8, C + 10, C + 15, C + 4)):
        w.line((x0, G, z0), (x1, G, z1), P("kerb"), th=1)
    # water duct across the lawn's north side (the old channel terrace)
    box(w, C - ah + 1, C + ah - 1, G - 1, G - 1, C - ah + 3, C - ah + 4, P("water"))
    # cracked coiled serpent at the back of the arena
    sc.statue_serpent(w, P, C, G, C - ah - 6, r=4.0, turns=2.2, h=16, head_dir=(0, 1))
    # moss and vines over everything
    for y in range(G - 2, G + 16):
        sl = w.W[:, y, :]
        top = (sl > 0) & (w.W[:, y + 1, :] == 0) & sq(w, half + 2) & (hsh(w.XX, y, w.ZZ, 4) < 0.35)
        w.layer(y + 1, top & (hsh(w.XX, y, w.ZZ, 8) < 0.5), P.slab("moss"))
    w.forest(60, avoid=sq_gate(w, half, 4))
    for _ in range(4):   # trees grown inside the ruin
        x, z = int(w.rng.integers(C - half + 6, C + half - 6)), int(w.rng.integers(C - half + 6, C - ah - 4))
        w.tree_dark(x, z)
    return w, cams(half, ah, G - 1)


BUILDS = {"O": build_O, "A": build_A, "B": build_B, "C": build_C}

if __name__ == "__main__":
    sc.run("naga_courtyard", BUILDS, sys.argv[1:])
