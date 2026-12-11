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
    # interiors (Twilight Forest furnishings)
    "planks": ("twilightforest:canopy_planks", "tf_canopy_planks"),
    "books": ("twilightforest:canopy_bookshelf", "tf_canopy_bookshelf"),
    "fur": ("twilightforest:arctic_fur_block", "tf_arctic_fur_block"),
    "carpet": ("twilightforest:coronation_carpet", "red_carpet"),
    "jar": ("twilightforest:firefly_jar", "tf_firefly_jar"),
    "brazier": ("twilightforest:brazier", "campfire"),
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


# ------------------------------------------------------------------ lived-in interiors (option A)
def rack(w, x, y, z, facing):
    """a spruce drying rack hung on a wall: weapons and furs drying in the guard rooms"""
    sc.deco(w, x, y, z, "dark_oak_fence", "twilightforest:spruce_drying_rack", {"facing": facing})


def table(w, cells, y, top=()):
    for (x, z) in cells:
        w.put(x, y, z, sc.slab("planks", "top"))
    for (x, z, t) in top:
        w.put(x, y + 1, z, t)


def bench(w, cells, y, facing):
    for (x, z) in cells:
        w.put(x, y, z, sc.stair("planks", facing))


def spiral_cells(cx, cz, r, start):
    """the ring of cells r from (cx, cz), anticlockwise seen from above (east first along the south side) from start"""
    ring = []
    x, z = cx, cz + r
    for dx, dz, n in ((1, 0, r), (0, -1, 2 * r), (-1, 0, 2 * r), (0, 1, 2 * r), (1, 0, r)):
        for _ in range(n):
            ring.append((x, z))
            x, z = x + dx, z + dz
    i = ring.index(start)
    return ring[i:] + ring[:i]


def palace_interiors(w, B, HY):
    """the palace lived in: a guard hall, frozen library, the Queen's chamber and a vault stacked in the main tower
    on slab stairs, a cold store and an aurora shrine in the wings, guard posts in the gate towers, and a slab spiral
    up the north tower to the bridge into the throne hall"""
    sc.interior_start(w)
    jar, cdl = R("jar"), "candle_white_3"
    # ---- main tower: four storeys over the front door
    sc.hollow(w, C - 11, C + 11, C - 11, C + 11, B + 1, B + 35)
    for f, mat in ((B + 9, R("planks")), (B + 18, R("planks")), (B + 27, R("floor"))):
        w.layer(f, w.rect(C - 11, C + 11, C - 11, C + 11), mat)
    for f in (B, B + 9, B + 18):   # sea lanterns set in each ceiling
        for sx in (-5, 5):
            for sz in (-5, 5):
                w.put(C + sx, f + 9, C + sz, R("light"))
    sc.ramp(w, [[(C - 11, C + 9 - j), (C - 10, C + 9 - j)] for j in range(17)], B, "wall", "planks")
    sc.ramp(w, [[(C - 7 + j, C - 11), (C - 7 + j, C - 10)] for j in range(17)], B + 9, "wall", "planks")
    sc.ramp(w, [[(C + 10, C - 7 + j), (C + 11, C - 7 + j)] for j in range(17)], B + 18, "wall", "planks")

    # storey 0: guard hall. Pillars, a long mess table with benches, weapon racks, braziers, the guards' chests.
    f = B + 1
    for sx in (-6, 6):
        for sz in (-6, 6):
            for y in range(f, f + 8):
                w.put(C + sx, y, C + sz, R("pillar"))
    table(w, [(C + k, C) for k in range(-3, 4)], f, [(C - 2, C, cdl), (C, C, jar), (C + 2, C, cdl)])
    bench(w, [(C + k, C - 1) for k in range(-3, 4)], f, "north")
    bench(w, [(C + k, C + 1) for k in range(-3, 4)], f, "south")
    for z in range(C - 5, C + 6, 2):
        rack(w, C + 11, f + 1, z, "west")
    sc.loot(w, C + 11, f, C - 8, "aurora_room", "west", "canopy")
    sc.loot(w, C + 11, f, C + 8, "aurora_room", "west", "canopy")
    w.put(C + 8, f, C + 8, R("brazier"))
    w.put(C - 8, f, C + 8, R("brazier"))
    for z in range(C + 2, C + 11):
        for x in (C - 1, C, C + 1):
            w.put(x, f, z, R("carpet"))

    # storey 1: frozen library. Shelves round the walls, a lectern, reading desks lit by firefly jars.
    f = B + 10
    for x in range(C - 9, C + 10):
        for y in range(f, f + 3):
            w.put(x, y, C + 11, R("books"))
    for z in range(C - 8, C + 9):
        for y in range(f, f + 3):
            w.put(C + 11, y, z, R("books"))
    for z in (C - 6, C - 2, C + 2, C + 6):   # free-standing stacks
        for x in range(C - 6, C - 2):
            for y in range(f, f + 2):
                w.put(x, y, z, R("books"))
    sc.deco(w, C + 3, f, C, "lectern", "minecraft:lectern", {"facing": "south", "has_book": "false", "powered": "false"})
    table(w, [(C + 6, C + k) for k in range(-2, 3)], f, [(C + 6, C - 2, jar), (C + 6, C + 2, cdl)])
    bench(w, [(C + 7, C + k) for k in range(-2, 3)], f, "east")
    sc.loot(w, C + 10, f, C + 10, "aurora_room", "north", "canopy")
    sc.loot(w, C - 10, f, C + 10, "aurora_cache", "east", "canopy")
    for z in range(C - 2, C + 3):
        w.put(C, f, z, R("carpet"))

    # storey 2: the Queen's chamber. A fur bed under a pillared canopy, a carpet aisle, a mirror wall, her chests.
    f = B + 19
    for x in range(C - 3, C + 4):
        for z in range(C - 9, C - 5):
            w.put(x, f, z, R("fur"))
    for sx in (-4, 4):
        for sz in (-10, -5):
            for y in range(f, f + 5):
                w.put(C + sx, y, C + sz, R("pillar"))
    for x in range(C - 4, C + 5):
        for z in range(C - 10, C - 4):
            w.put(x, f + 5, z, R("glass"))
    for z in range(C - 4, C + 10):
        for x in (C - 1, C, C + 1):
            w.put(x, f, z, R("carpet"))
    for z in range(C - 2, C + 3):
        for y in range(f + 1, f + 4):
            w.put(C - 11, y, z, R("glass"))
    for (x, z) in ((C - 6, C + 6), (C + 6, C + 6), (C - 6, C - 2), (C + 6, C - 2)):
        w.put(x, f, z, R("pillar"))
        w.put(x, f + 1, z, jar)
    for x in range(C - 11, C - 6):
        for z in range(C + 9, C + 12):
            w.put(x, f, z, R("fur"))
    sc.loot(w, C - 10, f, C + 4, "aurora_room", "east", "canopy")
    sc.loot(w, C - 10, f, C - 4, "aurora_room", "east", "canopy")

    # storey 3: the vault. A blue ice ring, pillars, the palace treasure on a low dais.
    f = B + 28
    ring = (np.abs(np.hypot(w.XX - C, w.ZZ - C) - 6) < 0.6) & w.rect(C - 11, C + 11, C - 11, C + 11)
    w.layer(f - 1, ring, R("floor_inlay"))
    for a in (0, 1, 2, 3, 4, 5, 7):
        x, z = C + int(round(8 * math.cos(a * math.pi / 4))), C + int(round(8 * math.sin(a * math.pi / 4)))
        for y in range(f, f + 8):
            w.put(x, y, z, R("pillar"))
    for x in range(C - 3, C + 4):
        w.put(x, f, C - 7, sc.slab("trim"))
    sc.loot(w, C - 2, f, C - 8, "aurora_cache", "south", "canopy")
    sc.loot(w, C + 2, f, C - 8, "aurora_cache", "south", "canopy")
    w.put(C, f, C - 8, R("finial"))
    w.put(C, f + 1, C - 8, jar)
    for (x, z) in ((C - 4, C - 8), (C + 4, C - 8)):
        w.put(x, f, z, cdl)

    # ---- the throne hall: a chest in each north corner
    sc.loot(w, C - 17, HY + 1, C - 17, "aurora_cache", "south", "canopy")
    sc.loot(w, C + 17, HY + 1, C - 17, "aurora_room", "south", "canopy")

    # ---- east wing: cold store. Packed ice blocks stacked as crates, drying racks of furs, a cauldron.
    sc.hollow(w, C + 21, C + 33, C - 8, C + 4, B + 1, B + 8)
    sc.hollow(w, C + 20, C + 20, C - 4, C - 2, B + 1, B + 3)
    f = B + 1
    for (x, z, h) in ((C + 32, C - 7, 2), (C + 33, C - 7, 3), (C + 33, C - 6, 1), (C + 32, C + 3, 2), (C + 33, C + 3, 1),
                      (C + 22, C + 3, 2), (C + 22, C - 7, 1)):
        for y in range(f, f + h):
            w.put(x, y, z, R("roof_fill"))
    for x in range(C + 24, C + 31, 2):
        rack(w, x, f + 1, C - 8, "south")
        rack(w, x, f + 1, C + 4, "north")
    w.put(C + 27, f, C - 2, "cauldron")
    table(w, [(C + 30, C + k) for k in range(-3, 0)], f, [(C + 30, C - 3, jar)])
    sc.loot(w, C + 33, f, C - 2, "aurora_room", "west", "canopy")
    w.put(C + 23, f + 6, C - 2, R("light"))
    w.put(C + 31, f + 6, C - 2, R("light"))

    # ---- west wing: aurora shrine. A carpet to a blue ice altar between pillars, candles, firefly jars.
    sc.hollow(w, C - 31, C - 21, C - 2, C + 8, B + 1, B + 8)
    sc.hollow(w, C - 20, C - 20, C + 2, C + 4, B + 1, B + 3)
    for x in range(C - 29, C - 21):
        w.put(x, f, C + 3, R("carpet"))
    for y in range(f, f + 2):
        w.put(C - 30, y, C + 3, R("finial"))
    w.put(C - 30, f + 2, C + 3, jar)
    for z in (C, C + 6):
        for y in range(f, f + 8):
            w.put(C - 29, y, z, R("pillar"))
        w.put(C - 27, f, z, cdl)
        w.put(C - 24, f, z, cdl)
    sc.loot(w, C - 31, f, C + 1, "aurora_cache", "east", "canopy")
    w.put(C - 26, f + 6, C + 3, R("light"))

    # ---- gate towers: guard posts with a brazier, a weapon rack and a stool
    for sx in (-1, 1):
        gx = C + sx * 9
        sc.hollow(w, gx - 3, gx + 3, C + 21, C + 27, B + 1, B + 7)
        sc.hollow(w, gx - sx * 4, gx - sx * 4, C + 23, C + 25, B + 1, B + 3)
        w.put(gx + sx * 2, f, C + 26, R("brazier"))
        rack(w, gx + sx * 3, f + 1, C + 24, "west" if sx > 0 else "east")
        w.put(gx, f, C + 22, sc.slab("planks", "top"))
        w.put(gx, f + 1, C + 22, jar)
        w.put(gx - sx, f, C + 22, sc.stair("planks", "south"))

    # ---- north tower: a slab spiral round a solid core, from the plinth door up to the bridge into the hall
    tx, tz = C - 4, C - 33
    ring = spiral_cells(tx, tz, 4, (tx, tz + 4))
    for (x, z) in ring:
        for y in range(B + 1, HY + 5):
            w.put(x, y, z, "air")
    sc.hollow(w, tx - 1, tx + 1, tz + 5, tz + 6, B + 1, B + 3)          # plinth door, south face (through the trim band)
    steps = [[ring[(14 + j) % 32]] for j in range(82)]
    sc.ramp(w, steps, B, "wall", "wall", fill=False)
    for (x, z) in (ring[0], ring[1], ring[2]):                          # landing at hall level
        w.put(x, HY, z, one("floor", x, HY, z))
    for x in range(tx - 1, tx + 2):                                     # door onto the bridge
        w.put(x, HY, tz + 5, one("floor", x, HY, tz + 5))
        for y in range(HY + 1, HY + 4):
            w.put(x, y, tz + 5, "air")
    for z in (C - 21, C - 20, C - 19):                                  # close the gap to the hall wall
        for x in range(C - 6, C - 1):
            w.put(x, HY, z, one("floor", x, HY, z))
        for x in (C - 7, C - 1):
            if z < C - 19:
                w.put(x, HY, z, R("trim"))
                w.put(x, HY + 1, z, R("pillar"))
    for x in range(C - 5, C - 2):
        for y in range(HY + 1, HY + 5):
            w.put(x, y, C - 19, "air")
    for y in range(B + 6, HY, 8):                                       # lights set in the core
        for (x, z) in ((tx, tz + 3), (tx + 3, tz), (tx, tz - 3), (tx - 3, tz)):
            w.put(x, y, z, R("light"))

    w._boss = (C, HY + 1, C)
    for n, x, y, z in (("plinth_front", C, B + 1, C + 16), ("guard_hall", C, B + 1, C + 6),
                       ("library", C + 4, B + 10, C + 4), ("queen_chamber", C + 4, B + 19, C + 4),
                       ("vault", C, B + 28, C + 4), ("east_wing", C + 27, B + 1, C + 1),
                       ("west_wing", C - 25, B + 1, C + 3), ("gate_west", C - 9, B + 1, C + 24),
                       ("gate_east", C + 9, B + 1, C + 24), ("north_tower_top", tx, HY + 1, tz + 4),
                       ("throne_hall", C + 6, HY + 1, C + 6)):
        sc.point(w, n, x, y, z)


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
    palace_interiors(w, B, HY)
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
