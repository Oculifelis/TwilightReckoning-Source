"""Aurora Palace direction blockouts: three revamps of Twilight Forest's aurora palace (a cluster of square aurora
brick towers with pillar corners, glass window columns and pointed roofs, standing on the glacier), bigger and shaped
for the reworked Snow Queen: a clear square hall about 37 across (blizzard reach 16, mirror ring 8, prison ring 9 to
5) with headroom for her hover, and no posts on the floor where the mirrors rise.

    python tools/struct_c_aurora.py [A|B|C] [--scale 0.5]
"""
import math

import numpy as np

import struct_c_common as sc
from struct_c_common import R, World, hsh, one

C = 110
G = 30

ROLES = {
    "wall": ("twilightforest:aurora_block", sc.AURORA),
    "pillar": ("twilightforest:aurora_pillar", "aurora_pillar"),
    "trim": ("minecraft:quartz_bricks", "quartz_bricks"),
    "glass": ("twilightforest:auroralized_glass", "aurora_glass"),
    "roof": ("twilightforest:aurora_slab", "packed_ice"),
    "roof_fill": ("minecraft:packed_ice", "packed_ice"),
    "roof_glass": ("twilightforest:auroralized_glass", "aurora_glass"),
    "floor": ("minecraft:packed_ice", (("packed_ice", 0.7), ("snow_block", 0.3))),
    "floor_inlay": ("minecraft:blue_ice", "blue_ice"),
    "base": ("minecraft:packed_ice", (("packed_ice", 0.6), ("ice", 0.2), ("blue_ice", 0.2))),
    "light": ("minecraft:sea_lantern", "light_shaft"),
    "finial": ("minecraft:blue_ice", "blue_ice"),
    "spawner": ("twilightforest:snow_queen_boss_spawner", "spawner"),
    "spike_root": ("minecraft:packed_ice", "packed_ice"),
    "spike_mid": ("minecraft:ice", "ice"),
    "spike_tip": ("minecraft:blue_ice", "blue_ice"),
}


def glacier_world(seed, size=220):
    w = World(size, 150, size, seed=seed)
    sc.surface(w, G, 2.5, (("snow_block", 0.6), ("packed_ice", 0.25), ("ice", 0.15)),
               sub=(("packed_ice", 0.7), ("ice", 0.3)))
    # ice spikes dotted over the glacier
    for i in range(26):
        x, z = int(w.rng.integers(8, size - 8)), int(w.rng.integers(8, size - 8))
        if math.hypot(x - C, z - C) < 50:
            continue
        sc.spike_up(w, x, z, w.H[x, z] + 1, int(5 + 10 * w.rng.random()), thick=True)
    return w


def plinth(w, x0, x1, z0, z1, ytop):
    for y in range(G - 6, ytop + 1):
        w.layer(y, w.rect(x0, x1, z0, z1), R("base"))
    w.layer(ytop, w.rect(x0, x1, z0, z1), R("floor"))


def tower(w, cx, cz, half, y0, y1, roof=True, windows=True, roof_h=None, hollow=False):
    """square aurora tower: pillar corners standing proud, glass columns, trim bands, pointed roof"""
    sc.box_walls(w, cx - half, cx + half, cz - half, cz + half, y0, y1, R("wall"))
    if not hollow:
        for y in range(y0, y1 + 1):
            w.layer(y, w.rect(cx - half + 1, cx + half - 1, cz - half + 1, cz + half - 1), R("wall"))
    for sx in (-1, 1):
        for sz in (-1, 1):
            for y in range(y0, y1 + 2):
                for dx in (0, 1):
                    for dz in (0, 1):
                        w.put(cx + sx * (half + dx), y, cz + sz * (half + dz), R("pillar"))
    for y in range(y0 + 6, y1, 9):
        sc.box_walls(w, cx - half - 1, cx + half + 1, cz - half - 1, cz + half + 1, y, y, R("trim"))
    if windows:
        step = 4
        for k in range(-half + 3, half - 2, step):
            for y0w in range(y0 + 2, y1 - 3, 9):
                for y in range(y0w, y0w + 4):
                    for (x, z) in ((cx + k, cz - half), (cx + k, cz + half), (cx - half, cz + k), (cx + half, cz + k)):
                        w.put(x, y, z, R("glass"))
    sc.box_walls(w, cx - half - 1, cx + half + 1, cz - half - 1, cz + half + 1, y1 + 1, y1 + 1, R("trim"))
    if roof:
        top = sc.pyramid(w, cx - half - 1, cx + half + 1, cz - half - 1, cz + half + 1, y1 + 2, R("roof_fill"),
                         stair=R("roof"))
        for i in range(roof_h or 4):
            w.put(cx, top + i, cz, R("finial"))
        return top
    return y1 + 1


def bridge(w, p0, p1, y, half=1, rail=True):
    (x0, z0), (x1, z1) = p0, p1
    n = int(math.hypot(x1 - x0, z1 - z0)) * 2 + 1
    for t in np.linspace(0, 1, n):
        x, z = x0 + (x1 - x0) * t, z0 + (z1 - z0) * t
        for dx in range(-half - 1, half + 2):
            for dz in range(-half - 1, half + 2):
                edge = max(abs(dx), abs(dz)) == half + 1
                if abs(x1 - x0) > abs(z1 - z0):
                    if abs(dx) > 0:
                        continue
                    edge = abs(dz) == half + 1
                else:
                    if abs(dz) > 0:
                        continue
                    edge = abs(dx) == half + 1
                w.put(x + dx, y, z + dz, R("trim") if edge else one("floor", int(x + dx), y, int(z + dz)))
                if rail and edge:
                    w.put(x + dx, y + 1, z + dz, R("pillar"))
                if not edge:
                    for yy in range(y + 1, y + 4):
                        w.put(x + dx, yy, z + dz, "air")
        # arched underside
        w.put(x, y - 1, z, R("trim"))


def hall_floor(w, cx, cz, half, y):
    w.layer(y, w.rect(cx - half, cx + half, cz - half, cz + half), R("floor"))
    r = np.hypot(w.XX - cx, w.ZZ - cz)
    a = np.arctan2(w.ZZ - cz, w.XX - cx)
    star = w.rect(cx - half, cx + half, cz - half, cz + half) & (
        (np.abs(r - 8) < 0.6) | (np.abs(r - 5) < 0.5) | ((r < 14) & (np.abs(np.sin(4 * a)) * r < 0.7)))
    w.layer(y, star, R("floor_inlay"))
    w.put(cx, y + 1, cz, R("spawner"))


def door(w, x0, x1, z, y0, h):
    for x in range(x0, x1 + 1):
        for y in range(y0, y0 + h):
            for dz in (-1, 0, 1):
                w.put(x, y, z + dz, "air")


# ------------------------------------------------------------------ A: Sky Hall Spire
def build_A():
    w = glacier_world(31)
    plinth(w, C - 30, C + 30, C - 30, C + 34, G + 4)
    B = G + 4
    tower(w, C, C, 12, B, B + 40, roof=False)
    # corbelled crown hall
    for k, y in enumerate(range(B + 36, B + 41)):
        h = 13 + int((k + 1) * 1.4)
        w.layer(y, w.rect(C - h, C + h, C - h, C + h) & ~w.rect(C - h + 2, C + h - 2, C - h + 2, C + h - 2),
                R("trim"))
    HY = B + 41
    tower(w, C, C, 19, HY, HY + 17, roof=False, hollow=True)
    hall_floor(w, C, C, 18, HY)
    for y in range(HY + 1, HY + 18):
        w.clear(y, w.rect(C - 18, C + 18, C - 18, C + 18))
    top = sc.pyramid(w, C - 20, C + 20, C - 20, C + 20, HY + 19, R("roof_glass"), stair=R("roof"))
    for i in range(10):
        w.put(C, top + i, C, R("finial") if i < 8 else R("light"))
    # roof glass bands lit from inside
    for y in range(HY + 19, top):
        k = y - HY - 19
        m = w.rect(C - 19 + k, C + 19 - k, C - 19 + k, C + 19 - k) & ~w.rect(C - 18 + k, C + 18 - k, C - 18 + k, C + 18 - k)
        if k % 4 == 2:
            w.layer(y, m, R("roof_glass"))
    # corner turrets of the hall
    for sx in (-1, 1):
        for sz in (-1, 1):
            tower(w, C + sx * 21, C + sz * 21, 3, HY - 6, HY + 26, roof_h=3)
    # wings
    tower(w, C + 27, C - 2, 7, B, B + 24, roof_h=3)
    tower(w, C - 26, C + 3, 6, B, B + 31, roof_h=3)
    tower(w, C - 4, C - 33, 5, B - 4, B + 56, roof_h=5)
    bridge(w, (C - 4, C - 27), (C - 4, C - 22), HY, half=2)
    tower(w, C + 9, C + 24, 4, B, B + 18, roof_h=2)
    tower(w, C - 9, C + 24, 4, B, B + 18, roof_h=2)
    door(w, C - 2, C + 2, C + 12, B + 1, 6)
    for z in range(C + 26, C + 60):   # stepped ice stair up the plinth
        y = min(B, G + max(0, (C + 40 - z) // 2))
        for x in range(C - 3, C + 4):
            for yy in range(w.H[x, z], y + 1):
                w.put(x, yy, z, R("base"))
            w.put(x, y, z, R("floor"))
            for yy in range(y + 1, y + 5):
                w.put(x, yy, z, "air")
    info = {"cams": {
        "overview": {"eye": (C + 95, G + 70, C + 120), "target": (C, G + 40, C), "fov": 58, "fog": 420},
        "arena": {"eye": (C + 6, HY + 34, C + 60), "target": (C, HY + 2, C - 4), "fov": 62,
                  "cut": (0, 220, HY + 1, C + 4, 220), "interior_floor": 0.55},
        "entrance": {"eye": (C + 12, G + 9, C + 72), "target": (C, B + 8, C + 14), "fov": 62},
    }}
    return w, info


# ------------------------------------------------------------------ B: Lantern Keep and Spires
def build_B():
    w = glacier_world(32)
    plinth(w, C - 34, C + 34, C - 34, C + 38, G + 4)
    B = G + 4
    HY = B + 14
    # wide keep: lower floors, then the hall under a stepped glass lantern roof
    tower(w, C, C, 20, B, HY - 1, roof=False, windows=True)
    tower(w, C, C, 20, HY, HY + 18, roof=False, hollow=True)
    hall_floor(w, C, C, 19, HY)
    for y in range(HY + 1, HY + 19):
        w.clear(y, w.rect(C - 19, C + 19, C - 19, C + 19))
    # mirror bays: deep glass niches, three per side
    for k in (-10, 0, 10):
        for y in range(HY + 2, HY + 14):
            for (x, z, dx, dz) in ((C + k, C - 20, 0, -1), (C + k, C + 20, 0, 1), (C - 20, C + k, -1, 0),
                                   (C + 20, C + k, 1, 0)):
                for s in (-2, -1, 0, 1, 2):
                    px, pz = (x + s, z) if dx == 0 else (x, z + s)
                    w.put(px, y, pz, R("glass") if abs(s) < 2 else R("pillar"))
    yy = HY + 19
    for k in range(0, 18, 3):   # stepped lantern roof: glass tiers on trim ledges
        h = 21 - k
        w.layer(yy, w.rect(C - h, C + h, C - h, C + h) & ~w.rect(C - h + 2, C + h - 2, C - h + 2, C + h - 2),
                R("trim"))
        for y in range(yy + 1, yy + 3):
            w.layer(y, w.rect(C - h + 1, C + h - 1, C - h + 1, C + h - 1) & ~w.rect(C - h + 2, C + h - 2, C - h + 2,
                                                                                   C + h - 2), R("roof_glass"))
        yy += 3
    w.layer(yy, w.rect(C - 3, C + 3, C - 3, C + 3), R("trim"))
    for i in range(6):
        w.put(C, yy + 1 + i, C, R("finial"))
    # five tall spires round it, bridged into the hall gallery
    spires = [(C - 30, C - 28, 5, 70), (C + 30, C - 28, 5, 62), (C - 34, C + 14, 4, 50), (C + 34, C + 14, 4, 54),
              (C, C - 38, 6, 80)]
    for (x, z, h, H) in spires:
        tower(w, x, z, h, B, B + H, roof_h=4)
        tx = C + max(-21, min(21, x - C))
        tz = C + max(-21, min(21, z - C))
        bridge(w, (x, z), (tx, z) if abs(x - C) > abs(z - C) else (x, tz), HY + 12, half=1)
    tower(w, C - 10, C + 26, 4, B, B + 22, roof_h=2)
    tower(w, C + 10, C + 26, 4, B, B + 22, roof_h=2)
    door(w, C - 3, C + 3, C + 20, B + 1, 8)
    for z in range(C + 26, C + 64):
        y = min(B, G + max(0, (C + 44 - z) // 2))
        for x in range(C - 4, C + 5):
            for yv in range(w.H[x, z], y + 1):
                w.put(x, yv, z, R("base"))
            w.put(x, y, z, R("floor"))
            for yv in range(y + 1, y + 5):
                w.put(x, yv, z, "air")
    info = {"cams": {
        "overview": {"eye": (C - 100, G + 62, C + 118), "target": (C, G + 30, C), "fov": 58, "fog": 420},
        "arena": {"eye": (C + 8, HY + 32, C + 62), "target": (C, HY + 2, C - 4), "fov": 62,
                  "cut": (0, 220, HY + 1, C + 4, 220), "interior_floor": 0.55},
        "entrance": {"eye": (C + 14, G + 9, C + 76), "target": (C, B + 8, C + 20), "fov": 62},
    }}
    return w, info


# ------------------------------------------------------------------ C: Frozen Courtyard
def build_C():
    w = glacier_world(33)
    plinth(w, C - 34, C + 34, C - 34, C + 38, G + 4)
    B = G + 4
    HY = B
    # curtain walls round a 39-wide court, open to the sky and the aurora
    sc.box_walls(w, C - 22, C + 22, C - 22, C + 22, B + 1, B + 14, R("wall"), th=2)
    sc.box_walls(w, C - 23, C + 23, C - 23, C + 23, B + 15, B + 15, R("trim"))
    for x in range(C - 23, C + 24, 2):
        for z in (C - 23, C + 23):
            w.put(x, B + 16, z, R("pillar"))
            w.put(z, B + 16, x, R("pillar"))
    for k in range(-18, 19, 4):   # tall glass arcades in the curtain walls
        for y in range(B + 3, B + 12):
            for (x, z) in ((C + k, C - 21), (C + k, C + 21), (C - 21, C + k), (C + 21, C + k)):
                for d in (-1, 0, 1):
                    if abs(x - C) == 21:
                        w.put(x + d, y, z, R("glass"))
                    else:
                        w.put(x, y, z + d, R("glass"))
    hall_floor(w, C, C, 20, HY)
    for y in range(HY + 1, HY + 30):
        w.clear(y, w.rect(C - 20, C + 20, C - 20, C + 20))
    # eight towers round the ring, the Queen's tower tallest at the back
    ring = [(-24, -24, 6, 44), (24, -24, 6, 44), (-24, 24, 5, 30), (24, 24, 5, 30), (0, -30, 8, 66),
            (-30, 0, 5, 36), (30, 0, 5, 38)]
    for (dx, dz, h, H) in ring:
        tower(w, C + dx, C + dz, h, B, B + H, roof_h=4)
    # throne balcony on the Queen's tower
    for y in (B + 18,):
        w.layer(y, w.rect(C - 6, C + 6, C - 24, C - 20), R("trim"))
        for x in range(C - 6, C + 7, 2):
            w.put(x, y + 1, C - 20, R("pillar"))
    # gatehouse: twin towers and a gate bridge
    tower(w, C - 8, C + 30, 5, B, B + 26, roof_h=3)
    tower(w, C + 8, C + 30, 5, B, B + 26, roof_h=3)
    for y in range(B + 1, B + 16):
        w.layer(y, w.rect(C - 3, C + 3, C + 26, C + 34), R("wall"))
    for y in range(B + 1, B + 9):
        w.clear(y, w.rect(C - 2, C + 2, C + 21, C + 34))
    for x in range(C - 3, C + 4):
        w.put(x, B + 9, C + 34, R("glass"))
    for z in range(C + 34, C + 68):
        y = min(B, G + max(0, (C + 48 - z) // 2))
        for x in range(C - 3, C + 4):
            for yv in range(w.H[x, z], y + 1):
                w.put(x, yv, z, R("base"))
            w.put(x, y, z, R("floor"))
            for yv in range(y + 1, y + 5):
                w.put(x, yv, z, "air")
    info = {"cams": {
        "overview": {"eye": (C + 92, G + 100, C + 104), "target": (C, G + 8, C), "fov": 58, "fog": 440},
        "arena": {"eye": (C + 5, HY + 64, C + 36), "target": (C, HY, C - 3), "fov": 62},
        "entrance": {"eye": (C + 12, G + 8, C + 80), "target": (C, B + 8, C + 28), "fov": 62},
    }}
    return w, info


if __name__ == "__main__":
    sc.run("aurora", {"A": build_A, "B": build_B, "C": build_C}, ROLES, "Aurora Palace", {
        "A": ("Sky Hall Spire", "The palace's tall main tower, twice the old height, swells out on stepped brackets "
              "into a square throne hall 37 across under a glass pyramid roof, with a slim turret at each corner. "
              "Wing towers and a bridged north spire keep the old cluster shape around it."),
        "B": ("Lantern Keep and Spires", "A wide square keep holds the hall low on the glacier under a stepped glass "
              "lantern roof, with tall glass mirror bays in every wall. Five pointed spires stand round it, each joined "
              "to the hall's upper gallery by a bridge."),
        "C": ("Frozen Courtyard", "The palace towers stand in a ring round an open ice courtyard, joined by tall glass "
              "arcaded walls, so the fight runs under the open sky and the aurora. The Queen's tower rises highest at "
              "the back with a throne balcony over the court."),
    }, notes="Replaces Twilight Forest's aurora_palace with a data override at the same key, same route as the Lich "
             "Tower (own type extending ControlledSpawningStructure, NBT tiles). The hall tile holds the Snow Queen "
             "boss spawner on the floor centre; the hall floor stays clear so her mirrors and the prison ring have "
             "room.")
