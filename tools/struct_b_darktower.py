"""Dark Tower direction blockouts: three revamps of Twilight Forest's Dark Tower (a tall square towerwood keep with
encased-wood corners and bands, three-quarter floors climbing the inside, side wings on timber bridges topped with
four-post, antenna, ring and cactus roofs, redstone lamps and ghast traps), grown to house the Ur-Ghast fight:
a 41-block chamber floor (arena radius 20), room overhead for its high orbit, and a core it drops into in phase two.

    python tools/struct_b_darktower.py [A|B|C ...] [--scale 0.5]

Writes build/struct_dir/dark_tower/darktower_<opt>.png (cutaway overview, boss chamber, ground entrance).
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
from blockout_kit import World, hsh  # noqa: E402

NAME = "dark_tower"
C = 100
HALF = 22        # main tower half width: walls 2 thick leave a 41-block floor
BAND = 9         # storey height

# Block roles (default block per role; a datapack palette can map any role to another mod's block later).
ROLES = {
    "wall": "spruce_planks", "wall_alt": "stripped_spruce_log", "wall_cracked": "dark_oak_planks",
    "wall_mossy": "moss_block", "trim": "stripped_dark_oak_log", "beam": "dark_oak_log",
    "floor": "dark_oak_planks", "floor_alt": "spruce_planks", "floor_inlay": "stripped_spruce_log",
    "roof": "dark_oak_planks", "fence": "dark_oak_fence", "window": "dark_window", "window_lit": "lit_window",
    "device": "redstone_lamp_on", "trap": "redstone_block", "light": "lantern",
    "base": "cobblestone", "base_mossy": "mossy_cobblestone",
}
WALL = (("wall", 0.7), ("wall_alt", 0.1), ("wall_cracked", 0.13), ("wall_mossy", 0.07))
FLOOR = (("floor", 0.75), ("floor_alt", 0.25))


def sq(w, cx, cz, h):
    return w.rect(cx - h, cx + h, cz - h, cz + h)


def foot(w, mask, y):
    """stone footing from below the ground up to the tower's first floor"""
    xs, zs = np.nonzero(mask)
    for x, z in zip(xs, zs):
        for yy in range(int(w.H[x, z]) - 2, y):
            w.put(x, yy, z, "base" if hsh(x, yy, z) < 0.6 else "base_mossy")


def slits(w, cx, cz, h, y0, y1, step_y=BAND, step_x=6, hgt=3, wd=0, th=2, lit=0.15):
    for yb in range(y0 + 3, y1 - hgt, step_y):
        for t in range(-h + 5, h - 4, step_x):
            mat = "window_lit" if hsh(cx + t, yb, cz, 5) < lit else "window"
            for y in range(yb, yb + hgt):
                for d in range(th):
                    for dw in range(-wd, wd + 1):
                        w.put(cx + t + dw, y, cz - h + d, mat)
                        w.put(cx + t + dw, y, cz + h - d, mat)
                        w.put(cx - h + d, y, cz + t + dw, mat)
                        w.put(cx + h - d, y, cz + t + dw, mat)


def sq_tower(w, cx, cz, h, y0, y1, th=2, floors_to=None, quarter_seed=0, footing=True):
    """square towerwood tower: encased corners, a corbelled band each storey, three-quarter floors inside"""
    outer, inner = sq(w, cx, cz, h), sq(w, cx, cz, h - th)
    corners = np.zeros_like(outer)
    for sx in (-1, 1):
        for sz in (-1, 1):
            corners |= w.rect(cx + sx * h, cx + sx * (h - 2), cz + sz * h, cz + sz * (h - 2))
    if footing:
        foot(w, outer, y0)
    ring_out = sq(w, cx, cz, h + 1) & ~outer
    for y in range(y0, y1 + 1):
        w.layer(y, outer & ~inner, WALL)
        w.clear(y, inner)
        w.layer(y, corners, "trim")
        if (y - y0) % BAND == 0 and y > y0:
            w.layer(y, outer & ~inner, "trim")
            w.stairs_layer(y, ring_out, cx, cz, "trim", "top", outward=True)
    w.layer(y0, inner, FLOOR)
    top = y1 if floors_to is None else floors_to
    for k, y in enumerate(range(y0 + BAND, top, BAND)):
        q = (k + quarter_seed) % 4
        sx, sz = (1, 1, -1, -1)[q], (1, -1, -1, 1)[q]
        quad = (np.sign(w.XX - cx) == sx) & (np.sign(w.ZZ - cz) == sz)
        w.layer(y, inner & ~quad, FLOOR)
        # a stair run up through the open quarter
        for s in range(BAND):
            px = cx + sx * (2 + s)
            w.layer(y - BAND + 1 + s, w.rect(px, px, cz + sz * 2, cz + sz * 4), f"S:floor_alt:{'east' if sx > 0 else 'west'}:bottom")
    slits(w, cx, cz, h, y0, top)


# ------------------------------------------------------------------ roofs (the original's four kinds)
def roof_fourpost(w, cx, cz, h, y):
    w.layer(y + 1, sq(w, cx, cz, h), "roof")
    for sx in (-1, 1):
        for sz in (-1, 1):
            w.solid_column(w.rect(cx + sx * h, cx + sx * h, cz + sz * h, cz + sz * h), y + 2, y + 6, "beam")
    w.layer(y + 2, sq(w, cx, cz, h) & ~sq(w, cx, cz, h - 1), "fence", only_air=True)
    for k in range(h + 2):
        hh = h + 1 - k
        if hh < 0:
            break
        w.stairs_layer(y + 7 + k, sq(w, cx, cz, hh) & ~sq(w, cx, cz, hh - 1), cx, cz, "roof", "bottom")
        w.layer(y + 7 + k, sq(w, cx, cz, hh - 1), "roof")
    w.put(cx, y + 9 + h, cz, "device")


def roof_antenna(w, cx, cz, h, y):
    w.layer(y + 1, sq(w, cx, cz, h), "roof")
    ring = sq(w, cx, cz, h) & ~sq(w, cx, cz, h - 1)
    w.layer(y + 2, ring & ((w.XX + w.ZZ) % 2 == 0), "wall")
    for yy in range(y + 2, y + 20):
        w.put(cx, yy, cz, "fence" if yy % 6 else "beam")
    for yy in (y + 8, y + 14):
        for d in (-1, 1):
            w.put(cx + d, yy, cz, "fence")
            w.put(cx, yy, cz + d, "fence")
    w.put(cx, y + 20, cz, "device")


def roof_rings(w, cx, cz, h, y, hole=0):
    for k in range(0, h, 2):
        hh = h + 1 - k
        if hh < 1 or hh <= hole:
            break
        for d in (0, 1):
            w.layer(y + 1 + k + d, sq(w, cx, cz, hh) & ~sq(w, cx, cz, hh - 2), "roof" if d else "trim")
    if not hole:
        w.solid_column(w.rect(cx, cx, cz, cz), y + 1, y + h + 4, "beam")
        w.put(cx, y + h + 5, cz, "device")


def roof_cactus(w, cx, cz, h, y):
    w.layer(y + 1, sq(w, cx, cz, h), "roof")
    w.solid_column(w.rect(cx - 1, cx + 1, cz - 1, cz + 1), y + 2, y + 16, "wall")
    for (dx, dz, ya) in ((1, 0, 6), (-1, 0, 9), (0, 1, 11), (0, -1, 5)):
        for s in range(2, 5):
            w.put(cx + dx * s, y + ya, cz + dz * s, "wall")
        for yy in range(ya, ya + 5):
            w.put(cx + dx * 4, yy, cz + dz * 4, "wall")
        w.put(cx + dx * 4, ya + 5, cz + dz * 4, "device")
    w.put(cx, y + 17, cz, "device")


ROOF = {"fourpost": roof_fourpost, "antenna": roof_antenna, "rings": roof_rings, "cactus": roof_cactus}


def bridge(w, a0, a1, b, y, axis="x", wd=2):
    """timber bridge with fence rails and braces under each end"""
    lo, hi = min(a0, a1), max(a0, a1)
    if axis == "x":
        deck, rails = w.rect(lo, hi, b - wd, b + wd), w.rect(lo, hi, b - wd, b - wd) | w.rect(lo, hi, b + wd, b + wd)
    else:
        deck, rails = w.rect(b - wd, b + wd, lo, hi), w.rect(b - wd, b - wd, lo, hi) | w.rect(b + wd, b + wd, lo, hi)
    w.layer(y, deck, FLOOR)
    w.layer(y - 1, deck & (((w.XX if axis == "x" else w.ZZ) % 4) == 0), "beam")
    w.layer(y + 1, rails, "fence")
    for e in (lo, hi):
        for s in range(1, 5):
            for side in (-wd, wd):
                p = (e + (s if e == lo else -s), y - s, b + side) if axis == "x" else (b + side, y - s, e + (s if e == lo else -s))
                w.put(p[0], p[1], p[2], "fence")
                if s > 1:   # stepped, so each post of the brace sits against the one above it
                    q = (p[0] - (1 if e == lo else -1), p[1], p[2]) if axis == "x" else (p[0], p[1], p[2] - (1 if e == lo else -1))
                    w.put(q[0], q[1], q[2], "fence")
    # doorways where the bridge meets the walls
    for yy in range(y + 1, y + 5):
        if axis == "x":
            w.clear(yy, w.rect(lo - 2, lo + 1, b - 1, b + 1) | w.rect(hi - 1, hi + 2, b - 1, b + 1))
        else:
            w.clear(yy, w.rect(b - 1, b + 1, lo - 2, lo + 1) | w.rect(b - 1, b + 1, hi - 1, hi + 2))


def trap_pad(w, x, z, y):
    """ghast trap: a raised timber pad with the trap block and four lamps on posts"""
    w.layer(y, w.rect(x - 2, x + 2, z - 2, z + 2), "trim")
    w.put(x, y + 1, z, "trap")
    for dx, dz in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
        w.put(x + dx, y + 1, z + dz, "fence")
        w.put(x + dx, y + 2, z + dz, "device")


def common(w, top_off, floors_off):
    """ground, main tower shell with its storeys, three winged towers on bridges, the ground door; returns G"""
    w.terrain(base=20, amp=2.5)
    G = int(w.H[C - HALF:C + HALF + 1, C - HALF:C + HALF + 1].max()) + 1
    sq_tower(w, C, C, HALF, G, G + top_off, floors_to=G + floors_off)
    wings = [((C + HALF + 16, C - 4), 7, G + 52, "fourpost", G + 36, "x"),
             ((C - 12, C + HALF + 15), 6, G + 40, "antenna", G + 27, "zs"),
             ((C - 6, C - HALF - 17), 8, G + 64, "cactus", G + 45, "z")]
    for (wx, wz), h, top, roof, by, axis in wings:
        wy0 = int(w.H[wx - h:wx + h + 1, wz - h:wz + h + 1].max()) + 1
        sq_tower(w, wx, wz, h, wy0, top, quarter_seed=wx)
        ROOF[roof](w, wx, wz, h, top)
        if axis == "x":
            a0, a1 = (C + HALF, wx - h) if wx > C else (wx + h, C - HALF)
            bridge(w, a0, a1, wz, by, "x")
        elif axis == "zs":
            bridge(w, C + HALF, wz - h, wx, by, "z")
        else:
            bridge(w, wz + h, C - HALF, wx, by, "z")
    # ground door on the south face with a stone stoop
    for y in range(G + 1, G + 6):
        w.clear(y, w.rect(C - 1, C + 1, C + HALF - 2, C + HALF))
    w.layer(G + 6, w.rect(C - 2, C + 2, C + HALF - 1, C + HALF + 1), "trim")
    for k in range(3):
        w.layer(G - k, w.rect(C - 3 - k, C + 3 + k, C + HALF + 1, C + HALF + 2 + k), "base")
    for x in (C - 3, C + 3):
        w.put(x, G + 1, C + HALF + 1, "fence")
        w.put(x, G + 2, C + HALF + 1, "light")
    avoid = (np.maximum(np.abs(w.XX - C), np.abs(w.ZZ - C)) < HALF + 30) | ((np.abs(w.XX - C) < 14) & (w.ZZ > C))
    w.forest(64, avoid=avoid, margin=6)
    return G


def chamber_floor(w, y):
    inner = sq(w, C, C, HALF - 2)
    w.layer(y, inner, FLOOR)
    w.layer(y, sq(w, C, C, HALF - 2) & ~sq(w, C, C, HALF - 3), "floor_inlay")
    w.layer(y, w.ring(C, C, 8, 1), "floor_inlay")
    w.layer(y, w.rect(C - 18, C + 18, C, C) | w.rect(C, C, C - 18, C + 18), "floor_inlay")


def cams(G, top, arena):
    q = (C + 1, C + HALF + 2, G + 1, top + 40, C + 1, C + HALF + 2)
    return {
        "overview": {"eye": (C + 150, G + 100, C + 175), "target": (C - 2, G + 52, C), "fov": 48, "fog": 700,
                     "cut": [q], "amb": 0.5},
        "arena": arena,
        "entrance": {"eye": (C + 20, G + 7, C + HALF + 32), "target": (C - 1, G + 11, C + HALF), "fov": 66},
    }


# ------------------------------------------------------------------ A: the keep grown
def build_A():
    """The original keep made larger: a roofed boss chamber at the top with tall windows, a gallery ring round its
    walls, ghast traps in the four corners and an open oculus in the roof for the high orbit; turrets at the corners."""
    w = World(200, 160, 200, seed=61)
    G = common(w, 107, 81)
    cf, top = G + 81, G + 107
    chamber_floor(w, cf)
    for y in range(cf + 1, top):
        w.clear(y, sq(w, C, C, HALF - 2))
    slits(w, C, C, HALF, cf + 2, cf + 18, step_y=30, step_x=10, hgt=12, wd=1, lit=0.0)
    # gallery ring
    gal = sq(w, C, C, HALF - 2) & ~sq(w, C, C, HALF - 4)
    w.layer(cf + 14, gal, FLOOR)
    w.layer(cf + 15, sq(w, C, C, HALF - 4) & ~sq(w, C, C, HALF - 5), "fence")
    for sx in (-1, 1):
        for sz in (-1, 1):
            trap_pad(w, C + sx * 15, C + sz * 15, cf)
            w.solid_column(w.rect(C + sx * 19, C + sx * 19, C + sz * 19, C + sz * 19), cf + 1, top - 1, "beam")
    # roof with oculus
    w.layer(top, sq(w, C, C, HALF), "roof")
    w.clear(top, w.disc(C, C, 7))
    w.layer(top + 1, w.ring(C, C, 8, 1), "trim")
    w.layer(top + 1, sq(w, C, C, HALF) & ~sq(w, C, C, HALF - 1) & ((w.XX + w.ZZ) % 3 != 0), "wall")
    for sx in (-1, 1):
        for sz in (-1, 1):
            tx, tz = C + sx * (HALF - 3), C + sz * (HALF - 3)
            sq_tower(w, tx, tz, 3, top + 1, top + 9, footing=False)
            roof_fourpost(w, tx, tz, 3, top + 9)
    for y in range(cf + 3, top - 1, 6):
        for x in (C - HALF + 3, C + HALF - 3):
            w.put(x, y, C, "light")
            if w.get(x, y - 1, C) in (None, "air"):   # nothing to stand on: hang it on a chain
                yy = y + 1
                while w.get(x, yy, C) in (None, "air") and yy < y + 12:
                    w.put(x, yy, C, "chain_link")
                    yy += 1
    arena = {"eye": (C + 17, cf + 22, C + 18), "target": (C - 5, cf, C - 6), "fov": 76, "amb": 0.6,
             "sun": (0.2, 0.95, 0.25), "cut": [(C - HALF - 2, C + HALF + 3, top - 1, 160, C - HALF - 2, C + HALF + 3)]}
    return w, cams(G, top + 20, arena)


# ------------------------------------------------------------------ B: open crown over a core well
def build_B():
    """The tower top left open to the sky behind a crenellated parapet with four-post corner frames, for the high
    orbit; a 17-block well in the middle drops into a lamp-lit core hall where the second phase is fought."""
    w = World(200, 160, 200, seed=62)
    G = common(w, 86, 64)
    cf, top = G + 82, G + 86
    hall = cf - 16
    # core hall: full floor, cleared up to the deck
    w.layer(hall, sq(w, C, C, HALF - 2), FLOOR)
    for y in range(hall + 1, cf):
        w.clear(y, sq(w, C, C, HALF - 2))
    w.layer(hall, w.ring(C, C, 8, 1), "floor_inlay")
    for sx in (-1, 1):
        for sz in (-1, 1):
            w.solid_column(w.rect(C + sx * 12, C + sx * 13, C + sz * 12, C + sz * 13), hall + 1, cf - 1, "beam")
            trap_pad(w, C + sx * 15, C + sz * 15, hall)
    slits(w, C, C, HALF, hall + 2, cf - 2, step_y=20, step_x=8, hgt=8, wd=1, lit=0.0)
    # deck with the well
    chamber_floor(w, cf)
    w.clear(cf, w.disc(C, C, 8))
    w.layer(cf, w.ring(C, C, 10, 2), "trim")
    w.layer(cf + 1, w.ring(C, C, 9, 1) & ~(w.rect(C - 1, C + 1, C - 30, C + 30) | w.rect(C - 30, C + 30, C - 1, C + 1)), "fence")
    for y in range(cf + 1, top + 1):
        w.clear(y, sq(w, C, C, HALF - 2))
    w.layer(top + 1, sq(w, C, C, HALF) & ~sq(w, C, C, HALF - 2) & (((w.XX + w.ZZ) // 2) % 2 == 0), "wall")
    for d in range(4):
        a = d * math.pi / 2
        trap_pad(w, int(round(C + math.cos(a) * 15)), int(round(C + math.sin(a) * 15)), cf)
    for sx in (-1, 1):
        for sz in (-1, 1):
            tx, tz = C + sx * (HALF - 3), C + sz * (HALF - 3)
            w.layer(top, sq(w, tx, tz, 3), "roof")
            roof_fourpost(w, tx, tz, 3, top + 8)
            for yy in range(top + 1, top + 9):
                w.layer(yy, sq(w, tx, tz, 3) & ~sq(w, tx, tz, 2) & (((w.XX - tx) == 0) | ((w.ZZ - tz) == 0)), "beam")
    # spiral stair from the hall up to the deck along the west wall
    for s in range(cf - hall):
        w.layer(hall + 1 + s, w.rect(C - HALF + 2, C - HALF + 4, C - 10 + s, C - 10 + s), "S:floor_alt:south:bottom")
    w.clear(cf, w.rect(C - HALF + 2, C - HALF + 4, C - 10 + cf - hall - 4, C - 10 + cf - hall))
    arena = {"eye": (C + 18, cf + 44, C + 30), "target": (C, cf - 8, C), "fov": 62, "amb": 0.55}
    return w, cams(G, top + 20, arena)


# ------------------------------------------------------------------ C: tiered chamber under a ring crown
def build_C():
    """A tall chamber with two three-quarter balcony tiers stepping up the walls, as the original's storeys do, each
    with ghast-trap alcoves; the ring roof steps in round a wide open eye so the Ur-Ghast can rise to the sky."""
    w = World(200, 170, 200, seed=63)
    G = common(w, 112, 76)
    cf, top = G + 78, G + 112
    chamber_floor(w, cf)
    for y in range(cf + 1, top):
        w.clear(y, sq(w, C, C, HALF - 2))
    for k, (dy, wd) in enumerate(((11, 5), (22, 4))):
        tier = sq(w, C, C, HALF - 2) & ~sq(w, C, C, HALF - 2 - wd)
        skip = (np.sign(w.XX - C) == (1, -1)[k]) & (np.sign(w.ZZ - C) == (1, -1)[k])
        w.layer(cf + dy, tier & ~skip, FLOOR)
        edge = sq(w, C, C, HALF - 2 - wd + 1) & ~sq(w, C, C, HALF - 2 - wd)
        w.layer(cf + dy + 1, edge & ~skip, "fence")
        for d in range(4):
            a = d * math.pi / 2 + math.pi / 4 * k
            x, z = int(round(C + math.cos(a) * 18)), int(round(C + math.sin(a) * 18))
            if not skip[x, z]:
                w.put(x, cf + dy + 1, z, "trap")
                w.put(x, cf + dy + 2, z, "device")
    for sx in (-1, 1):
        for sz in (-1, 1):
            trap_pad(w, C + sx * 12, C + sz * 12, cf)
    slits(w, C, C, HALF, cf + 2, top - 2, step_y=11, step_x=8, hgt=6, wd=1, lit=0.0)
    roof_rings(w, C, C, HALF, top - 1, hole=12)
    w.layer(top + 13, sq(w, C, C, 12) & ~sq(w, C, C, 11), "trim")
    for sx in (-1, 1):
        for sz in (-1, 1):
            w.solid_column(w.rect(C + sx * 12, C + sx * 12, C + sz * 12, C + sz * 12), top + 13, top + 22, "beam")
            w.put(C + sx * 12, top + 23, C + sz * 12, "device")
    arena = {"eye": (C + 17, cf + 30, C + 18), "target": (C - 5, cf + 2, C - 6), "fov": 78, "amb": 0.6,
             "sun": (0.2, 0.95, 0.25), "cut": [(C - HALF - 2, C + HALF + 3, cf + 33, 170, C - HALF - 2, C + HALF + 3)]}
    return w, cams(G, top + 24, arena)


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
    render(NAME, "darktower", BUILDERS, ROLES, sys.argv[1:])
