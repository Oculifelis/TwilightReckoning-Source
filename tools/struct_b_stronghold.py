"""Knight Stronghold direction blockouts: three revamps of Twilight Forest's buried stronghold under the Dark Forest
(ruined surface entrance, stair shaft, atrium, halls, then the Knight Phantoms' hall at the bottom), sized for the
reworked squad fight: knights orbit about 9 blocks out, charge lanes and a phalanx that sweeps the whole floor in
touching lanes 24 blocks long, quakes of 4 blocks. The hall floor stays clear and flat; pillars stand only at the walls.

    python tools/struct_b_stronghold.py [A|B|C ...] [--scale 0.5]

Writes build/struct_dir/knight_stronghold/stronghold_<opt>.png (section overview, boss hall, surface entrance).
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402
from blockout_kit import World, hsh  # noqa: E402

NAME = "knight_stronghold"
C = 100
F = 30  # boss hall floor

# Block roles (default block per role; a datapack palette can map any role to another mod's block later).
ROLES = {
    "wall": "stone_bricks", "wall_mossy": "mossy_stone_bricks", "wall_cracked": "cracked_stone_bricks",
    "wall_deep": "tuff_bricks", "pillar": "polished_andesite", "pillar_cap": "chiseled_stone_bricks",
    "trim": "polished_deepslate", "floor": "polished_andesite", "floor_alt": "stone_bricks", "floor_inlay": "smooth_stone",
    "step": "stone_bricks", "metal": "iron_block", "bars": "iron_bars",
    "light": "lantern", "banner": "red_wool", "banner_alt": "blue_wool", "tomb": "smooth_stone",
    "rubble": "cobblestone", "rubble_mossy": "mossy_cobblestone", "shield": "polished_blackstone_bricks",
    "sand": "sand", "wood": "spruce_planks", "post": "stripped_spruce_log",
}
WALL = (("wall", 0.66), ("wall_mossy", 0.18), ("wall_cracked", 0.16))
RUIN = (("wall_mossy", 0.42), ("wall", 0.3), ("wall_cracked", 0.18), ("rubble_mossy", 0.1))
FLOOR = (("floor", 0.55), ("floor_alt", 0.3), ("floor_inlay", 0.15))


def ground(w):
    """Dark Forest above, solid rock below (the kit's terrain only lays a thin skin)"""
    w.terrain(base=62, amp=2.5)
    lo = int(w.H.min()) - 4
    for y in range(1, lo):
        w.layer(y, np.ones((w.X, w.Z), bool), (("stone", 0.6), ("andesite", 0.15), ("tuff", 0.15), ("deepslate", 0.1))
                if y > 18 else (("deepslate", 0.8), ("tuff", 0.2)))
    for y in range(lo, int(w.H.max()) + 1):
        w.layer(y, (w.H - 4 > y), (("stone", 0.7), ("andesite", 0.15), ("tuff", 0.15)))


def box_room(w, x0, x1, z0, z1, y0, h, mat=WALL, th=2, floor=FLOOR, shield=True):
    """hollow masonry room: walls th thick, floor at y0, flat roof at y0+h; an outer skin of shield blocks"""
    for y in range(y0 - 1, y0 + h + th):
        if shield:
            w.layer(y, w.rect(x0 - th - 1, x1 + th + 1, z0 - th - 1, z1 + th + 1) & ~w.rect(x0 - th, x1 + th, z0 - th, z1 + th), "shield")
        w.layer(y, w.rect(x0 - th, x1 + th, z0 - th, z1 + th), mat)
    for y in range(y0 + 1, y0 + h):
        w.clear(y, w.rect(x0, x1, z0, z1))
    w.layer(y0, w.rect(x0, x1, z0, z1), floor)


def vault(w, x0, x1, z0, z1, y_spring, rise, axis="x"):
    """barrel vault over a room: clears a pointed arch section above the spring line along `axis`"""
    a0, a1 = (z0, z1) if axis == "x" else (x0, x1)
    mid, half = (a0 + a1) / 2, (a1 - a0) / 2
    for a in range(a0, a1 + 1):
        hgt = bk.pointed(a - mid, half, rise)
        if hgt is None:
            continue
        for y in range(y_spring, y_spring + int(hgt) + 1):
            if axis == "x":
                w.clear(y, w.rect(x0, x1, a, a))
            else:
                w.clear(y, w.rect(a, a, z0, z1))
        yt = y_spring + int(hgt) + 1
        m = w.rect(x0, x1, a, a) if axis == "x" else w.rect(a, a, z0, z1)
        w.layer(yt, m, WALL)


def pillar(w, x, z, y0, y1, r=1, cap=True):
    m = w.rect(x - r, x + r, z - r, z + r)
    w.solid_column(m, y0 + 1, y1, "pillar")
    w.layer(y0 + 1, w.rect(x - r - 1, x + r + 1, z - r - 1, z + r + 1), "trim")
    if cap:
        w.layer(y1, w.rect(x - r - 1, x + r + 1, z - r - 1, z + r + 1), "pillar_cap")
        w.stairs_layer(y1 - 1, w.rect(x - r - 1, x + r + 1, z - r - 1, z + r + 1) & ~m, x, z, "trim", "top", outward=True)


def door(w, x, z, y0, along="x", wdt=1, h=4, th=3):
    for y in range(y0 + 1, y0 + 1 + h):
        if along == "x":
            w.clear(y, w.rect(x - th, x + th, z - wdt, z + wdt))
        else:
            w.clear(y, w.rect(x - wdt, x + wdt, z - th, z + th))
    if along == "x":
        w.layer(y0 + 1 + h, w.rect(x - th, x + th, z - wdt - 1, z + wdt + 1), "trim")
    else:
        w.layer(y0 + 1 + h, w.rect(x - wdt - 1, x + wdt + 1, z - th, z + th), "trim")


def corridor(w, x0, x1, z, y0, wdt=2, h=5):
    box_room(w, min(x0, x1), max(x0, x1), z - wdt, z + wdt, y0, h)
    for x in range(min(x0, x1) + 3, max(x0, x1) - 1, 6):
        w.put(x, y0 + h - 1, z, "light")


def spiral_shaft(w, cx, cz, y0, y1, r=4):
    """round stair shaft from the stronghold up to the surface ruin"""
    for y in range(y0, y1 + 1):
        w.layer(y, w.disc(cx, cz, r + 2) & ~w.disc(cx, cz, r), WALL)
        w.clear(y, w.disc(cx, cz, r))
    n = (y1 - y0) * 2
    for i in range(n):
        a = i * 0.36 / 2
        y = y0 + i // 2
        for rr in np.arange(1.5, r + 0.01, 0.5):
            w.put(cx + math.cos(a) * rr, y, cz + math.sin(a) * rr, "L:step:bottom" if i % 2 == 0 else "L:step:double")
    w.solid_column(w.disc(cx, cz, 1), y0, y1, "pillar")
    for y in range(y0 + 4, y1, 7):
        w.put(cx + r, y, cz, "light")


def surface_ruin(w, cx, cz, g, size=7, tall=(9, 5, 12, 3), arch=True):
    """the stronghold's only way in: a ruined square gate tower over the shaft, walls broken to uneven heights"""
    for x in range(cx - size - 2, cx + size + 3):
        for z in range(cz - size - 2, cz + size + 3):
            for y in range(int(w.H[x, z]) + 1, g + 1):
                w.put(x, y, z, "rubble_mossy" if hsh(x, y, z) < 0.5 else "rubble")
    w.layer(g, w.rect(cx - size, cx + size, cz - size, cz + size), RUIN)
    sides = [(-1, 0), (1, 0), (0, -1), (0, 1)]
    for k, (sx, sz) in enumerate(sides):
        for t in range(-size, size + 1):
            x = cx + sx * size if sx else cx + t
            z = cz + sz * size if sz else cz + t
            top = g + int(tall[k] * (0.55 + 0.45 * math.cos(t / size * 1.4)) + 2 * hsh(x, 0, z, 3))
            for y in range(g + 1, top + 1):
                w.put(x, y, z, RUIN[0][0] if hsh(x, y, z, 1) < 0.45 else RUIN[1][0] if hsh(x, y, z, 2) < 0.6 else "wall_cracked")
    # corner buttresses
    for sx in (-1, 1):
        for sz in (-1, 1):
            m = w.rect(cx + sx * size - 1, cx + sx * size + 1, cz + sz * size - 1, cz + sz * size + 1)
            w.solid_column(m, g + 1, g + max(tall) - 2 - int(3 * hsh(sx, 0, sz)), WALL)
    if arch:
        for y in range(g + 1, g + 6):
            w.clear(y, w.rect(cx - 1, cx + 1, cz + size - 1, cz + size + 1))
        w.layer(g + 6, w.rect(cx - 2, cx + 2, cz + size, cz + size), "trim")
        for x in (cx - 2, cx + 2):   # jambs carry the lintel where the broken wall is lower
            for y in range(g + 1, g + 6):
                if w.get(x, y, cz + size) in (None, "air"):
                    w.put(x, y, cz + size, RUIN[0][0] if hsh(x, y, cz + size, 1) < 0.45 else RUIN[1][0])
    # fallen blocks around
    rng = np.random.default_rng(cx + cz)
    for _ in range(30):
        x, z = cx + rng.integers(-size - 7, size + 8), cz + rng.integers(-size - 7, size + 8)
        if abs(x - cx) <= size and abs(z - cz) <= size:
            continue
        w.put(x, w.H[x, z] + 1, z, "rubble_mossy" if rng.random() < 0.5 else "wall_cracked")
    w.clear(g, w.disc(cx, cz, 4))


def dark_forest(w, avoid):
    w.forest(70, avoid=avoid, margin=6)


def training_room(w, x0, x1, z0, z1, y0):
    """sand pits and practice posts, as in the original's training rooms"""
    box_room(w, x0, x1, z0, z1, y0, 7)
    w.layer(y0, w.rect(x0 + 2, x1 - 2, z0 + 2, z1 - 2), "sand")
    for x in range(x0 + 3, x1 - 1, 4):
        for z in (z0 + 3, z1 - 3):
            w.put(x, y0 + 1, z, "post")
            w.put(x, y0 + 2, z, "post")
            w.put(x, y0 + 3, z, "metal")


def atrium(w, cx, cz, y0, r=9):
    """two-storey atrium with a balcony ring and a central light well"""
    box_room(w, cx - r, cx + r, cz - r, cz + r, y0, 14)
    ring = w.rect(cx - r, cx + r, cz - r, cz + r) & ~w.rect(cx - r + 3, cx + r - 3, cz - r + 3, cz + r - 3)
    w.layer(y0 + 7, ring, FLOOR)
    w.layer(y0 + 8, w.rect(cx - r + 3, cx + r - 3, cz - r + 3, cz + r - 3) & ~w.rect(cx - r + 4, cx + r - 4, cz - r + 4, cz + r - 4), "bars")
    for sx in (-1, 1):
        for sz in (-1, 1):
            pillar(w, cx + sx * (r - 3), cz + sz * (r - 3), y0, y0 + 13, r=0)
    w.put(cx, y0 + 1, cz, "metal")
    w.put(cx, y0 + 2, cz, "light")


def banners(w, x0, x1, z, y, step=6, mat="banner"):
    for x in range(x0, x1 + 1, step):
        for k in range(4):
            w.put(x, y - k, z, mat)


SX = C + 50   # shaft and surface ruin
AX = C + 24   # atrium


def common(w, ruin_kw, hall_x1):
    """surface ruin, shaft, atrium and halls shared by every option; returns the ground height at the ruin"""
    ground(w)
    g = int(w.H[SX, C]) + 1
    spiral_shaft(w, SX, C, F, g)
    surface_ruin(w, SX, C, g, **ruin_kw)
    corridor(w, SX - 4, AX + 9, C, F)
    atrium(w, AX, C, F)
    training_room(w, AX - 2, AX + 6, C - 24, C - 13, F)   # off to the side, seen through the cut
    door(w, AX + 2, C - 11, F, along="z", th=3)
    corridor(w, AX - 10, hall_x1 + 1, C, F)
    door(w, AX + 9, C, F)
    door(w, AX - 9, C, F)
    door(w, hall_x1 + 1, C, F, wdt=2, h=6)
    avoid = (np.abs(w.XX - SX) < 16) & (w.ZZ - C > -16) & (w.ZZ - C < 34)
    dark_forest(w, avoid)
    return g


def cams(hx0, hx1, hz0, hz1, hf, wall_h, g):
    hcx = (hx0 + hx1) // 2
    return {
        "overview": {"eye": (C - 6, 96, C + 112), "target": (C - 4, F + 14, C), "fov": 56, "fog": 400,
                     "cut": [(C, C, math.pi / 2, 0.5, 0)], "amb": 0.45},
        "arena": {"eye": (hcx + 16, hf + wall_h + 20, hz1 + 12), "target": (hcx - 3, hf, C - 2), "fov": 70, "amb": 0.55,
                  "sun": (-0.3, 0.9, 0.3),
                  "cut": [(hx0 - 6, hx1 + 40, hf + wall_h, 104, hz0 - 6, hz1 + 40)]},
        "entrance": {"eye": (SX + 12, g + 7, C + 30), "target": (SX, g + 5, C), "fov": 64},
    }


# ------------------------------------------------------------------ A: great hall, grown
def build_A():
    """The original's chain of rooms made larger: ruined gate tower, round stair shaft, two-storey atrium, then a
    33-block square hall under a pointed vault, pilasters and banners on the walls and a clear flagged floor."""
    w = World(200, 104, 200, seed=41)
    hx0, hx1, hz0, hz1, wh = C - 42, C - 10, C - 16, C + 16, 9
    g = common(w, {"size": 7}, hx1)
    box_room(w, hx0, hx1, hz0, hz1, F, wh + 12)
    vault(w, hx0, hx1, hz0, hz1, F + wh, 11, axis="x")
    for x in range(hx0 + 2, hx1 - 1, 6):
        for z in (hz0 + 1, hz1 - 1):
            pillar(w, x, z, F, F + wh, r=0)
            w.put(x, F + wh + 1, z, "pillar_cap")
    for z in (hz0, hz1):
        banners(w, hx0 + 5, hx1 - 3, z, F + wh - 1)
    # orbit ring inlay and lane stripes in the floor
    w.layer(F, w.ring((hx0 + hx1) // 2, C, 9, 1), "floor_inlay")
    w.layer(F, w.rect(hx0 + 1, hx1 - 1, C, C), "trim")
    # dais at the far end, outside the fighting floor
    w.solid_column(w.rect(hx0, hx0 + 2, C - 4, C + 4), F + 1, F + 2, "trim")
    w.put(hx0 + 1, F + 3, C, "metal")
    for z in (C - 5, C + 5):
        w.put(hx0 + 1, F + 3, z, "light")
    # chandeliers on chains
    for x in (hx0 + 9, hx1 - 9):
        for y in range(F + wh + 2, F + wh + 9):
            w.put(x, y, C, "chain_link")
        w.put(x, F + wh + 1, C, "light")
    return w, cams(hx0, hx1, hz0, hz1, F, wh, g)


# ------------------------------------------------------------------ B: tourney yard
def build_B():
    """Same entry and atrium, but the knights' hall is a sunken tourney yard: stepped stands down both long sides,
    charge lanes laid into the sand-and-flag floor, and portcullis galleries at each end."""
    w = World(200, 104, 200, seed=42)
    hx0, hx1, hz0, hz1, wh = C - 46, C - 10, C - 19, C + 19, 14
    g = common(w, {"size": 6, "tall": (12, 12, 4, 6)}, hx1)
    hf = F - 5
    box_room(w, hx0, hx1, hz0, hz1, hf, wh + 6)
    # stands: five steps down each long side
    for k in range(5):
        for z0, z1, f in ((hz0, hz0 + 5 - k, "south"), (hz1 - 5 + k, hz1, "north")):
            w.layer(hf + 5 - k, w.rect(hx0 + 4, hx1 - 4, z0, z1), WALL)
            w.stairs_layer(hf + 6 - k, w.rect(hx0 + 4, hx1 - 4, z1 if f == "south" else z0, z1 if f == "south" else z0),
                           (hx0 + hx1) // 2, C, "step", "bottom")
    w.layer(hf, w.rect(hx0 + 4, hx1 - 4, hz0 + 6, hz1 - 6), (("sand", 0.35), ("floor", 0.4), ("floor_alt", 0.25)))
    for z in range(hz0 + 8, hz1 - 6, 4):
        w.layer(hf, w.rect(hx0 + 4, hx1 - 4, z, z), "floor_inlay")
    # end galleries behind bars
    for x0 in (hx0, hx1 - 3):
        w.layer(hf + 6, w.rect(x0, x0 + 3, hz0, hz1), "floor")
        w.layer(hf + 7, w.rect(x0 + (3 if x0 == hx0 else 0), x0 + (3 if x0 == hx0 else 0), hz0 + 6, hz1 - 6), "bars")
    # stairs from the corridor down into the yard
    for k in range(6):
        w.layer(F - k, w.rect(hx1 - 3 - k, hx1 - 3 - k, C - 2, C + 2), "S:step:west:bottom")
    for x in range(hx0 + 6, hx1 - 4, 6):
        for z in (hz0, hz1):
            pillar(w, x, z + (1 if z == hz0 else -1), hf + 5, hf + wh + 5, r=0)
            w.put(x, hf + wh + 3, z + (2 if z == hz0 else -2), "light")
        banners(w, x + 3, x + 3, hz0 + 1, hf + wh + 3, mat="banner_alt")
        banners(w, x + 3, x + 3, hz1 - 1, hf + wh + 3, mat="banner")
    # weapon racks
    for x in range(hx0 + 8, hx1 - 6, 5):
        w.put(x, hf + 6, hz0 + 1, "post")
        w.put(x, hf + 7, hz0 + 1, "metal")
    return w, cams(hx0, hx1, hz0, hz1, hf, wh + 2, g)


# ------------------------------------------------------------------ C: barrow chapel
def build_C():
    """Same descent, ending in a cross-shaped barrow chapel: a 31-block square floor under a dome, four short arms
    holding the knights' tombs they rise from, and a broken keep on the surface instead of a gate tower."""
    w = World(200, 104, 200, seed=43)
    hcx, r, wh = C - 27, 15, 8
    hx0, hx1, hz0, hz1 = hcx - r, hcx + r, C - r, C + r
    g = common(w, {"size": 10, "tall": (14, 7, 16, 10)}, hx1)
    box_room(w, hx0, hx1, hz0, hz1, F, wh + 14)
    # dome
    for y in range(F + wh, F + wh + 13):
        t = (y - F - wh) / 13
        rr = r * math.sqrt(max(0.0, 1 - t * t))
        w.clear(y, w.disc(hcx, C, rr))
        w.layer(y, w.disc(hcx, C, rr + 1.5) & ~w.disc(hcx, C, rr) & w.rect(hx0, hx1, hz0, hz1), WALL)
    w.put(hcx, F + wh + 12, C, "light")
    # four arms with tombs
    arms = [(hx0 - 7, hx0 - 1, C - 4, C + 4), (hcx - 4, hcx + 4, hz0 - 7, hz0 - 1), (hcx - 4, hcx + 4, hz1 + 1, hz1 + 7)]
    for (x0, x1, z0, z1) in arms:
        box_room(w, x0, x1, z0, z1, F + 1, 8)
        ax, az = (x0 + x1) // 2, (z0 + z1) // 2
        door(w, ax if x0 > hx0 else hx0, az if x0 > hx0 else C, F + 1, along="z" if x0 > hx0 else "x", wdt=3, h=6, th=4)
        for dx in (-2, 2):
            for dz in (-2, 2):
                if abs(x1 - x0) > abs(z1 - z0):
                    continue
                w.solid_column(w.rect(ax + dx, ax + dx, az + dz - 1, az + dz), F + 2, F + 2, "tomb")
                w.put(ax + dx, F + 3, az + dz, "metal")
        w.solid_column(w.rect(ax - 1, ax + 1, az - 1, az + 1), F + 2, F + 2, "tomb")
        w.put(ax, F + 3, az, "light")
    # floor: compass rose and the orbit ring
    w.layer(F, w.ring(hcx, C, 9, 1), "floor_inlay")
    w.layer(F, w.ring(hcx, C, 3, 1), "trim")
    w.layer(F, w.rect(hcx - 13, hcx + 13, C, C) | w.rect(hcx, hcx, C - 13, C + 13), "trim")
    for a in range(8):
        ang = a * math.pi / 4 + math.pi / 8
        x, z = hcx + math.cos(ang) * (r - 1.5), C + math.sin(ang) * (r - 1.5)
        pillar(w, int(round(x)), int(round(z)), F, F + wh, r=0)
    # graves around the surface keep
    rng = np.random.default_rng(5)
    for _ in range(14):
        x, z = SX + rng.integers(-20, 20), C + rng.integers(-20, 20)
        if abs(x - SX) < 13 and abs(z - C) < 13:
            continue
        y = int(w.H[x, z]) + 1
        w.put(x, y, z, "wall_mossy")
        w.put(x, y + 1, z, "wall_cracked" if rng.random() < 0.5 else "wall_mossy")
    return w, cams(hx0, hx1, hz0, hz1, F, wh, g)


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
    render(NAME, "stronghold", BUILDERS, ROLES, sys.argv[1:])
