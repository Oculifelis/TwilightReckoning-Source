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
    # lived-in corners: Twilight Forest blocks (drawn here with the mod's own textures, tf_ names)
    "plank_oak": ("twilightforest:twilight_oak_planks", "tf_twilight_oak_planks", "tf_twilight_oak"),
    "plank_canopy": ("twilightforest:canopy_planks", "tf_canopy_planks", "tf_canopy"),
    "oak_log": ("twilightforest:twilight_oak_log", "log_tf_twilight_oak", "tf_twilight_oak"),
    "oak_fence": ("twilightforest:twilight_oak_fence", "tf_twilight_oak_fence", "tf_twilight_oak"),
    "step": ("minecraft:mossy_stone_bricks", "mossy_stone_bricks", "mossy_stone_brick"),
    "etched": ("twilightforest:etched_nagastone", "tf_etched_nagastone", "stone_brick"),
    "etched_mossy": ("twilightforest:mossy_etched_nagastone", "tf_mossy_etched_nagastone", "stone_brick"),
    "etched_cracked": ("twilightforest:cracked_etched_nagastone", "tf_cracked_etched_nagastone", "stone_brick"),
    "npillar": ("twilightforest:nagastone_pillar", "tf_nagastone_pillar", "stone_brick"),
    "npillar_mossy": ("twilightforest:mossy_nagastone_pillar", "tf_mossy_nagastone_pillar", "stone_brick"),
    "npillar_cracked": ("twilightforest:cracked_nagastone_pillar", "tf_cracked_nagastone_pillar", "stone_brick"),
    "nhead": ("twilightforest:nagastone_head", "tf_nagastone_head", "stone_brick"),
    "spiral": ("twilightforest:spiral_bricks", "tf_spiral_bricks", "stone_brick"),
    "firefly_jar": ("twilightforest:firefly_jar", "tf_firefly_jar", "tf_dark"),
    "mason_jar": ("twilightforest:mason_jar", "tf_mason_jar", "tf_dark"),
    "moss_patch": ("twilightforest:moss_patch", "plant_moss", "stone_brick"),
    "clover": ("twilightforest:clover_patch", "plant_clover", "stone_brick"),
    "mayapple": ("twilightforest:mayapple", "plant_mayapple", "stone_brick"),
    "fiddlehead": ("twilightforest:fiddlehead", "plant_fiddlehead", "stone_brick"),
    "mushgloom": ("twilightforest:mushgloom", "plant_mushgloom", "stone_brick"),
    "pot_mayapple": ("twilightforest:potted_mayapple", "pot_mayapple", "stone_brick"),
    "pot_fiddlehead": ("twilightforest:potted_fiddlehead", "pot_fiddlehead", "stone_brick"),
    "pot_mushgloom": ("twilightforest:potted_mushgloom", "pot_mushgloom", "stone_brick"),
    "pot_sapling": ("twilightforest:potted_twilight_oak_sapling", "pot_sapling", "stone_brick"),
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
    w._maze = (ox, n, pitch, th)
    keep =[(i, j) for i in range(n) for j in range(n)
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


# ------------------------------------------------------------------ lived-in corners of the shipped courtyard
FACE = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}
DIRS4 = ((0, 1), (0, -1), (1, 0), (-1, 0))
# each terrace's keepers left one chest, filled from the Twilight Forest table that fits the spot
TERRACE_LOOT = {"fire": ("twilightforest:chests/basement", "twilight_oak"),
                "reservoir": ("twilightforest:chests/fancy_well", "canopy"),
                "channel": ("twilightforest:chests/tree_cache", "twilight_oak"),
                "statue": ("twilightforest:chests/graveyard", "dark")}
MAZE_LOOT = ("twilightforest:chests/hedge_maze", "twilight_oak")
SOFT = ("water", "hazard", "moss_patch", "clover", "mayapple", "fiddlehead", "mushgloom")


def _role(r):
    return P(r) if r in P.roles else r


def _put(w, x, y, z, r, props=None):
    w.put(x, y, z, _role(r))
    if props:
        w._props[(x, y, z)] = (P.roles[r][0] if r in P.roles else "minecraft:" + r, props)


def _chest(w, x, y, z, table, facing, wood):
    w.put(x, y, z, "chest")
    w._items[(x, y, z)] = ("chest", table, facing, wood)


def walk_names(w):
    """block names for the walk check, with water, lava and plants open like in the game"""
    W, mats = w.W, w.mats
    soft = {P(r) for r in SOFT}
    moss = P.slab("moss")

    def names(x, y, z):
        if 0 <= x < W.shape[0] and 0 <= y < W.shape[1] and 0 <= z < W.shape[2]:
            v = W[x, y, z]
            if v == 0:
                return None
            n = mats[v]
            if n in soft:
                return None
            return "moss_carpet" if n == moss or n == "lily_pad" else n
        return None
    return names


def reach(w):
    import struct_a_lich as lich
    return lich.walk(walk_names(w), (C, G + 1, C + 57))


def _open(w, x, y, z):
    n = w.get(x, y, z)
    return n == "air" or n == P.slab("moss") or n in {P(r) for r in SOFT[2:]}


def _frame(cx, cz, n):
    nx, nz = n
    tx, tz = -nz, nx
    return lambda u, v: (cx + nx * u + tx * v, cz + nz * u + tz * v), (tx, tz)


def _flight(w, at, v0=-2):
    """a way up through the terrace parapet: a slab step in the gap, then half-block steps along the inside"""
    x, z = at(8, v0)
    for y in range(G + 1, G + 7):
        w.put(x, y, z, "air")
    w.put(x, G + 1, z, P.slab("step"))
    cells = {(x, z)}
    for k, f in enumerate((2.0, 2.5, 3.0, 3.5)):
        x, z = at(7, v0 + k)
        cells.add((x, z))
        for y in range(G + 1, G + 7):
            w.put(x, y, z, "air")
        for y in range(G + 1, G + int(f)):
            w.put(x, y, z, P("step"))
        if f % 1:
            w.put(x, G + int(f), z, P.slab("step"))
    for k in range(2):   # a rail where the steps sink deepest
        x, z = at(6, v0 + k)
        w.put(x, G + 4, z, P("oak_fence"))
        cells.add((x, z))
    return cells


def _free(w, x, z, res, y=G + 4):
    """an empty spot on solid ground, off the stair and its landing"""
    if (x, z) in res:
        return False
    below = w.get(x, y - 1, z)
    return w.get(x, y, z) in ("air", P.slab("moss")) and below != "air" and below not in (P("water"), P("hazard")) \
        and w.get(x, y + 1, z) in ("air", P.slab("moss"))


def dress_terrace(w, cx, cz, kind, n, rng):
    at, t = _frame(cx, cz, n)
    res = _flight(w, at)
    res |= {at(7, v) for v in range(-3, 4)} | {at(6, v) for v in range(-3, 3)}   # landing stays clear
    face = lambda u, v: FACE[(n[0] * u + t[0] * v, n[1] * u + t[1] * v)]   # world facing of a local direction
    Y = G + 4

    def put(u, v, r, y=Y, props=None, force=False):
        x, z = at(u, v)
        if force or y > Y or _free(w, x, z, res, y):
            _put(w, x, y, z, r, props)
            return True
        return False

    def post(u, v, top="light"):   # twilight oak fence post with a lantern or a firefly jar
        if put(u, v, "oak_fence"):
            put(u, v, "oak_fence", Y + 1)
            put(u, v, top, Y + 2)

    def patches(k, roles, near=6):
        for _ in range(k):
            u, v = int(rng.integers(-near, near + 1)), int(rng.integers(-near, near + 1))
            put(u, v, roles[int(rng.integers(len(roles)))])

    table, wood = TERRACE_LOOT[kind]
    if kind == "fire":   # the keepers' watch fire: benches round the pit, a woodpile, lantern posts, their stores
        for v in (-1, 0, 1):
            put(-4, v, P.stair("plank_oak", face(-1, 0)))
        for u in (-1, 0, 1):
            put(u, 4, P.stair("plank_oak", face(0, 1)))
            put(u, -4, P.stair("plank_oak", face(0, -1)))
        for u, v, hh in ((-6, -6, 3), (-6, -5, 2), (-5, -6, 2), (-6, -4, 1), (-4, -6, 1)):
            for k in range(hh):
                put(u, v, "oak_log", Y + k)
        put(-4, -5, "oak_log")
        put(-4, -5, "mason_jar", Y + 1)
        post(-6, 6)
        post(5, -6)
        post(5, 6)
        put(-6, 2, "oak_log")
        put(-6, 2, "firefly_jar", Y + 1)
        x, z = at(-7, 3)
        _chest(w, x, Y, z, table, face(1, 0), wood)
        put(-7, 4, "decorated_pot")
        patches(6, ("moss_patch", "clover"))
    elif kind == "reservoir":   # the cistern: lily pads, pots and a bench on the rim, a lantern at each far corner
        for u in range(-5, 6):
            for v in range(-5, 6):
                x, z = at(u, v)
                if w.get(x, Y - 1, z) == P("water") and rng.random() < 0.12:
                    w.put(x, Y, z, "lily_pad")
        for u in (-2, -1, 0, 1):
            put(u, 7, P.stair("plank_oak", face(0, 1)))
        for u, v, r in ((-7, -7, "decorated_pot"), (-7, -6, "decorated_pot"), (-6, -7, "pot_fiddlehead"),
                        (-7, 6, "pot_sapling"), (6, -7, "cauldron"), (5, -7, "decorated_pot")):
            put(u, v, r)
        post(-6, 6)
        post(6, -6, "firefly_jar")
        post(6, 6)
        x, z = at(-7, 0)
        _chest(w, x, Y, z, table, face(1, 0), wood)
        put(-7, 1, "mason_jar")
        patches(5, ("moss_patch",), 7)
    elif kind == "channel":   # the gardeners' plot: potting bench, beds either side of the water, footbridges
        wx = lambda dx, dz: (cx + dx, cz + dz)
        res_w = res

        def putw(dx, dz, r, y=Y):
            x, z = wx(dx, dz)
            if y > Y or _free(w, x, z, res_w, y):
                _put(w, x, y, z, r)
                return True
            return False
        for dx in (-3, 3):   # plank footbridges over the channel
            for dz in (-1, 0, 1):
                x, z = wx(dx, dz)
                w.put(x, Y, z, P.slab("plank_oak"))
        north = all(wx(dx, -6) not in res for dx in range(-4, 2))
        s = -1 if north else 1
        for dx in range(-4, 1):   # potting bench: a plank counter with pots of twilight plants
            if putw(dx, 6 * s, P.slab("plank_oak", "top")):
                putw(dx, 6 * s, ("pot_mayapple", "pot_fiddlehead", "pot_sapling", "pot_mushgloom", "flower_pot")[dx + 4], Y + 1)
        putw(1, 6 * s, "composter")
        putw(2, 6 * s, "decorated_pot")
        for dx in range(2, 6):
            putw(dx, 4 * s, "mayapple")
            putw(dx, 3 * s, "fiddlehead")
        for dx in range(-5, -1):
            putw(dx, -4 * s, "fiddlehead" if dx % 2 else "mayapple")
            putw(dx, -3 * s, "clover")
        for dx in (-1, 0, 1):
            putw(dx, -6 * s, P.stair("plank_oak", "south" if s < 0 else "north"))
        for dx, dz in ((-6, 6 * s), (6, -6 * s)):
            if putw(dx, dz, "oak_fence"):
                putw(dx, dz, "oak_fence", Y + 1)
                putw(dx, dz, "light", Y + 2)
        x, z = wx(4, 7 * s)
        _chest(w, x, Y, z, table, "north" if s > 0 else "south", wood)
        putw(5, 7 * s, "mason_jar")
    elif kind == "statue":   # the serpent shrine: an etched ring, candle plinths, a kneeling bench, offerings
        for u in range(-5, 6):
            for v in range(-5, 6):
                if max(abs(u), abs(v)) == 5:
                    x, z = at(u, v)
                    if (x, z) not in res:
                        w.put(x, Y - 1, z, P("etched_mossy") if (u * 7 + v * 3) % 4 == 0 else P("etched"))
        for u, v in ((-4, -4), (-4, 4), (4, -4), (4, 4)):
            if put(u, v, "etched"):
                put(u, v, ("candle_white_3", "candle_white_2", "candle_purple_2", "candle_white_4")[(u + v + 8) // 4 % 4], Y + 1)
        for v in (-1, 0, 1):
            put(-6, v, P.stair("plank_oak", face(-1, 0)))
        put(-4, 1, "skeleton_skull")
        put(-4, -2, "decorated_pot")
        put(4, 0, "skeleton_skull")
        put(0, -4, "candle_white_3")
        put(0, 4, "candle_white_2")
        x, z = at(-7, 3)
        _chest(w, x, Y, z, table, face(1, 0), wood)
        put(-7, 4, "candle_white_1")
        patches(4, ("moss_patch",), 7)


def maze_dead_ends(w):
    ox, n, pitch, th = w._maze
    out = []
    for i in range(n):
        for j in range(n):
            x0, z0 = ox + i * pitch + th, ox + j * pitch + th
            cx, cz = x0 + 2, z0 + 2
            if not all(_open(w, x, y, z) for x in range(x0, x0 + 5) for z in range(z0, z0 + 5) for y in (G + 1, G + 3)):
                continue
            if any(w.get(x, G, z) == "air" for x in range(x0, x0 + 5) for z in range(z0, z0 + 5)):
                continue
            opens = [d for d in DIRS4 if all(_open(w, cx + d[0] * 4 + d[1] * k, G + 2, cz + d[1] * 4 + d[0] * k)
                                              for k in (-1, 0, 1))]
            if len(opens) == 1:
                out.append((cx, cz, opens[0]))
    return out


def dress_dead_end(w, cx, cz, op, kind, rng):
    b = (-op[0], -op[1])
    at, t = _frame(cx, cz, b)
    face = lambda u, v: FACE[(b[0] * u + t[0] * v, b[1] * u + t[1] * v)]
    Y = G + 1

    def put(u, v, r, y=Y, props=None):
        x, z = at(u, v)
        _put(w, x, y, z, r, props)
    if kind == "chest":   # a lost cache behind a broken pillar
        x, z = at(2, 0)
        _chest(w, x, Y, z, MAZE_LOOT[0], face(-1, 0), MAZE_LOOT[1])
        put(2, -2, "npillar_mossy")
        put(2, -1, "npillar_mossy")
        put(2, 2, "npillar_cracked")
        put(2, 2, "npillar_cracked", Y + 1)
        put(2, 1, "etched_cracked")
        put(2, 1, "firefly_jar", Y + 1)
        put(0, -2, "moss_patch")
        put(1, 2, "mushgloom")
    elif kind == "fallen":   # a serpent column that fell across the end of the walk
        for v in (-1, 0, 1):
            put(2, v, "npillar_mossy")
        put(2, -2, "npillar_cracked")
        put(2, -2, "npillar_cracked", Y + 1)
        put(2, -2, "npillar_cracked", Y + 2)
        put(1, 2, "etched_cracked")
        put(1, -1, "moss_patch")
        put(0, 0, "moss_patch")
        put(2, 2, "mushgloom")
    elif kind == "urn":   # a funeral urn on a spiral plinth, benches either side
        put(2, 0, "spiral")
        put(2, 0, "decorated_pot", Y + 1)
        for u in (0, 1):
            put(u, -2, P.stair("plank_oak", face(0, -1)))
            put(u, 2, P.stair("plank_oak", face(0, 1)))
        put(2, -2, "pot_mushgloom")
        put(2, 2, "pot_fiddlehead")
        put(0, 0, "clover")
    elif kind == "shrine":   # a serpent head on an etched plinth, candles to each side
        put(2, 0, "etched_mossy")
        put(2, 0, "nhead", Y + 1, {"facing": face(-1, 0)})
        for v in (-2, 2):
            put(2, v, "spiral")
            put(2, v, "candle_white_3" if v < 0 else "candle_white_2", Y + 1)
        put(1, 1, "skeleton_skull")
        put(1, -1, "candle_purple_1")
        put(0, 2, "moss_patch")
    elif kind == "rest":   # a gardener's bench under a firefly lamp, ferns along the hedge
        for v in (-1, 0, 1):
            put(2, v, P.stair("plank_oak", face(1, 0)))
        put(2, 2, "oak_fence")
        put(2, 2, "oak_fence", Y + 1)
        put(2, 2, "firefly_jar", Y + 2)
        for v in (-2, -1):
            put(0, -2 if v == -2 else 2, "fiddlehead")
        put(2, -2, "mayapple")
        put(1, -2, "mayapple")
        put(-1, 0, "clover")


def dress(w, half, corners):
    """lived-in corners: themed terraces with a way up and one chest each, ruined and furnished maze dead ends"""
    w._items, w._props = getattr(w, "_items", {}), getattr(w, "_props", {})
    rng = np.random.default_rng(7)
    r0 = reach(w)
    for cx, cz, kind in corners:
        sx, sz = np.sign(cx - C), np.sign(cz - C)
        for n in ((-sx, 0), (0, -sz), (sx, 0), (0, sz)):
            n = (int(n[0]), int(n[1]))
            gx, gz = cx + n[0] * 9 + (-n[1]) * -2, cz + n[1] * 9 + n[0] * -2
            if (gx, gz) in r0:
                dress_terrace(w, cx, cz, kind, n, rng)
                break
        else:
            raise SystemExit(f"no walk reaches the {kind} terrace")
    ends = maze_dead_ends(w)
    ends = [e for e in ends if (e[0], e[1]) in r0 or any((e[0] + d[0], e[1] + d[1]) in r0 for d in DIRS4)]
    # spread the dressed ends round the court: take them in angle order, every other one
    ends.sort(key=lambda e: math.atan2(e[1] - C, e[0] - C))
    pick = ends[::2] if len(ends) > 12 else ends
    kinds = ("chest", "fallen", "urn", "shrine", "rest", "fallen", "chest", "urn", "shrine", "rest", "fallen", "urn")
    for (cx, cz, op), kind in zip(pick, kinds):
        dress_dead_end(w, cx, cz, op, kind, rng)
    w._dead_ends = list(zip(pick, kinds))
    return w


BUILDS = {"O": build_O, "A": build_A, "B": build_B, "C": build_C}

if __name__ == "__main__":
    sc.run("naga_courtyard", BUILDS, sys.argv[1:])
