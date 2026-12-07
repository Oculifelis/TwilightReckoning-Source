"""Lich Tower revamp directions: the original's tall square stone-brick tower with bold stone pillar corners, small
square side rooms hanging off its faces on corbelled stone "beards", steep birch plank roofs on every room, canopy
wood bridges, the boss hall at the top under the biggest birch roof, and a granite and iron fence round a yard of
graves. Rebuilt bigger, with a boss hall shaped for the reworked Lich (four fixed teleport points with rune marks in
phase 2, room for the phase 3 soul storm, a phylactery dais for Expert).

    python tools/struct_a_lich.py [A B C] [--scale 1.0]

O is a rough stand-in for the original at its old size, shown beside each option.
"""

import sys

import numpy as np

import struct_a_common as sc
from struct_a_common import World, box

C, G = 110, 20

# role: (default block in game, vanilla stand-in drawn here, stairs/slab base)
P = sc.Palette({
    "wall": ("minecraft:stone_bricks", (("stone_bricks", 0.8), ("cracked_stone_bricks", 0.1), ("mossy_stone_bricks", 0.1)), "stone_brick"),
    "wall_cracked": ("minecraft:cracked_stone_bricks", (("cracked_stone_bricks", 0.5), ("mossy_stone_bricks", 0.3), ("cobblestone", 0.2)), "stone_brick"),
    "pillar": ("twilightforest:bold_stone_pillar", "smooth_stone", "smooth_stone"),
    "trim": ("minecraft:polished_andesite", "polished_andesite", "polished_andesite"),
    "roof": ("minecraft:birch_planks", "birch_planks", "birch"),
    "roof_trim": ("minecraft:stripped_birch_wood", "log_birch", "birch"),
    "floor": ("minecraft:birch_planks", "birch_planks", "birch"),
    "boss_floor": ("minecraft:polished_andesite", (("polished_andesite", 0.6), ("stone_bricks", 0.4)), "polished_andesite"),
    "glass": ("minecraft:glass_pane", "dark_window", "stone_brick"),
    "bridge": ("twilightforest:canopy_planks", "spruce_planks", "spruce"),
    "bridge_post": ("twilightforest:canopy_log", "log_spruce", "spruce"),
    "fence": ("minecraft:polished_granite", "polished_granite", "polished_granite"),
    "fence_bar": ("twilightforest:wrought_iron_fence", "iron_bars", "stone_brick"),
    "grave": ("minecraft:mossy_cobblestone", (("mossy_cobblestone", 0.6), ("cobblestone", 0.4)), "cobblestone"),
    "rune": ("minecraft:crying_obsidian", "crying_obsidian", "stone_brick"),
    "accent": ("minecraft:chiseled_stone_bricks", "chiseled_stone_bricks", "stone_brick"),
    "light": ("minecraft:lantern", "lantern", "stone_brick"),
    "yard": ("minecraft:grass_block", (("grass_block", 0.8), ("coarse_dirt", 0.12), ("moss_block", 0.08)), "stone_brick"),
    "spawner": ("twilightforest:lich_boss_spawner", "spawner", "stone_brick"),
})


def new_world(r_flat, seed):
    w = World(220, 150, 220, seed=seed)
    sc.flat_ground(w, G, amp=2.4, r_flat=r_flat)
    return w


def sqm(w, cx, cz, h):
    return w.rect(cx - h, cx + h, cz - h, cz + h)


def square_tower(w, cx, cz, h, y0, y1, bands=8, windows=True, pillar=True):
    """hollow square tower: stone brick walls, bold pillar corners, trim bands, window slits"""
    shell = sqm(w, cx, cz, h) & ~sqm(w, cx, cz, h - 1)
    for y in range(y0, y1 + 1):
        w.layer(y, shell, P("wall"))
        w.clear(y, sqm(w, cx, cz, h - 1))
    for y in range(y0, y1 + 1, bands):
        if y > y0:
            w.layer(y, sqm(w, cx, cz, h) & ~sqm(w, cx, cz, h - 1), P("trim"))
            w.layer(y - 1, sqm(w, cx, cz, h - 1), P("floor"))
    if pillar:
        for sx in (-h, h):
            for sz in (-h, h):
                box(w, cx + sx, cx + sx, y0, y1, cz + sz, cz + sz, P("pillar"))
    if windows and h >= 3:
        step = 4 if h >= 6 else max(h, 2)
        for y in range(y0 + 3, y1 - 2, bands):
            for off in range(-h + 2, h - 1, step):
                if abs(off) >= h - 1:
                    continue
                for (x, z) in ((cx + off, cz - h), (cx + off, cz + h), (cx - h, cz + off), (cx + h, cz + off)):
                    w.put(x, y, z, P("glass"))
                    w.put(x, y + 1, z, P("glass"))


def roof(w, cx, cz, h, y, kind="pyramid", overhang=1):
    """birch roof over a square of half-size h. pyramid: one in per level; pointed: one in per two levels;
    curved: flares out at the eaves then rises steep"""
    r = h + overhang
    lv = 0
    while r >= 0:
        m = sqm(w, cx, cz, r)
        inner = sqm(w, cx, cz, r - 1) if r >= 1 else np.zeros_like(m)
        w.layer(y + lv, inner, P("roof"))
        w.stairs_layer(y + lv, m & ~inner, cx, cz, P.base("roof"))
        if kind == "pyramid":
            r -= 1
        elif kind == "pointed":
            r -= 1 if lv % 2 else 0
        elif kind == "curved":
            r -= 2 if lv < 2 else (1 if lv < 2 + h // 2 else (1 if lv % 2 else 0))
        lv += 1
    for k in range(3):   # finial
        w.put(cx, y + lv + k, cz, P("roof_trim"))
    # eave beam under the roof edge
    w.layer(y - 1, sqm(w, cx, cz, h) & ~sqm(w, cx, cz, h - 1), P("roof_trim"))
    return y + lv


def beard(w, cx, cz, h, y):
    """corbelled stone underside: steps in by one per level below a hanging room"""
    for k in range(h + 1):
        r = h - k
        m = sqm(w, cx, cz, r)
        inner = sqm(w, cx, cz, r - 1) if r >= 1 else np.zeros_like(m)
        w.layer(y - k, inner, P("wall"))
        w.stairs_layer(y - k, m & ~inner, cx, cz, P.base("wall"), half="top", outward=False)
    w.put(cx, y - h - 1, cz, P("pillar"))


def side_room(w, cx, cz, h, y0, height, kind="pyramid", hang=True):
    square_tower(w, cx, cz, h, y0, y0 + height, bands=height + 1)
    w.layer(y0, sqm(w, cx, cz, h - 1), P("floor"))
    w.layer(y0 + height, sqm(w, cx, cz, h), P("trim"))
    if hang:
        beard(w, cx, cz, h, y0 - 1)
    w.put(cx, y0 + 2, cz, P("light"))
    for y in range(y0 + 3, y0 + height):   # the lantern hangs on a chain from the ceiling
        w.put(cx, y, cz, "chain_link")
    return roof(w, cx, cz, h, y0 + height + 1, kind)


def bridge(w, a, b, y):
    """canopy-wood walkway, 3 wide, posts and rails"""
    (x0, z0), (x1, z1) = a, b
    hor = abs(x1 - x0) >= abs(z1 - z0)
    if hor:
        box(w, x0, x1, y, y, z0 - 1, z0 + 1, P("bridge"))
        for x in range(min(x0, x1), max(x0, x1) + 1, 3):
            for s in (-2, 2):
                box(w, x, x, y, y + 1, z0 + s, z0 + s, P("bridge_post"))
        box(w, x0, x1, y + 2, y + 2, z0 - 2, z0 - 2, P.slab("bridge"))
        box(w, x0, x1, y + 2, y + 2, z0 + 2, z0 + 2, P.slab("bridge"))
        box(w, x0, x1, y - 1, y - 1, z0, z0, P("bridge_post"))
    else:
        box(w, x0 - 1, x0 + 1, y, y, z0, z1, P("bridge"))
        for z in range(min(z0, z1), max(z0, z1) + 1, 3):
            for s in (-2, 2):
                box(w, x0 + s, x0 + s, y, y + 1, z, z, P("bridge_post"))
        box(w, x0 - 2, x0 - 2, y + 2, y + 2, z0, z1, P.slab("bridge"))
        box(w, x0 + 2, x0 + 2, y + 2, y + 2, z0, z1, P.slab("bridge"))
        box(w, x0, x0, y - 1, y - 1, z0, z1, P("bridge_post"))


def attach(w, M, face, along, h, y0, height, kind, gap=1):
    """side room hanging off a face of the main tower (half-size M). face: n/s/e/w, along: offset along that face"""
    d = M + h + gap
    cx, cz = {"n": (C + along, C - d), "s": (C + along, C + d), "e": (C + d, C + along), "w": (C - d, C + along)}[face]
    top = side_room(w, cx, cz, h, y0, height, kind)
    # a door through to the main tower
    dx, dz = {"n": (0, 1), "s": (0, -1), "e": (-1, 0), "w": (1, 0)}[face]
    for k in range(gap + 2):
        sc.hollow(w, cx + dx * (h + k), cx + dx * (h + k), y0 + 1, y0 + 2, cz + dz * (h + k), cz + dz * (h + k))
    if gap:
        box(w, cx + dx * (h + 1), cx + dx * (h + gap), y0, y0, cz + dz * (h + 1), cz + dz * (h + gap), P("floor"))
    return cx, cz, top


def fence_yard(w, R, gate_w=3, graves=12, seed=1):
    ring = sqm(w, C, C, R) & ~sqm(w, C, C, R - 1)
    gate = w.rect(C - gate_w, C + gate_w, C + R - 1, C + R)
    for y in range(G + 1, G + 3):
        w.layer(y, ring & ~gate, P("fence_bar"))
    w.layer(G + 1, ring & ~gate, P("fence"))
    ax, az = np.abs(w.XX - C), np.abs(w.ZZ - C)
    posts = ring & (((ax % 4 == 0) & (az == R)) | ((az % 4 == 0) & (ax == R)) | ((ax == R) & (az == R)))
    for y in range(G + 1, G + 4):
        w.layer(y, posts & ~gate, P("fence"))
    w.layer(G + 4, posts & ~gate, P.slab("fence"))
    for s in (-1, 1):
        box(w, C + s * (gate_w + 1), C + s * (gate_w + 1), G + 1, G + 5, C + R, C + R, P("fence"))
        w.put(C + s * (gate_w + 1), G + 6, C + R, P("light"))
    w.layer(G, sqm(w, C, C, R - 1), P("yard"))
    # path from gate to door
    w.layer(G, w.rect(C - 2, C + 2, C, C + R), P("trim"))
    rng = np.random.default_rng(seed)
    placed = 0
    while placed < graves:
        x, z = int(rng.integers(C - R + 3, C + R - 3)), int(rng.integers(C - R + 3, C + R - 3))
        if max(abs(x - C), abs(z - C)) < R * 0.55 or abs(x - C) < 5 and z > C:
            continue
        w.put(x, G + 1, z, sc.one(P("grave"), x, 1, z))
        w.put(x, G + 2, z, P.slab("grave"))
        w.put(x, G + 1, z + 1, P.slab("grave"))
        w.put(x, G + 1, z + 2, P.slab("grave"))
        placed += 1


def foyer(w, M, height, door_h=6):
    """the ground storey: a wider plinth with a tall arched door to the south"""
    B = M + 2
    for y in range(G + 1, G + 3):
        w.layer(y, sqm(w, C, C, B), P("wall"))
    w.layer(G + 3, sqm(w, C, C, B) & ~sqm(w, C, C, M), P.slab("trim"))
    for k in range(3):   # steps up to the door
        box(w, C - 3, C + 3, G + 1 + k, G + 1 + k, C + B + 2 - k, C + B + 2 - k, P.stair("trim", "north"))
    sc.hollow(w, C - 2, C + 2, G + 3, G + 2 + door_h, C + M - 1, C + B)
    for s in (-1, 1):
        box(w, C + s * 3, C + s * 3, G + 3, G + 3 + door_h, C + M, C + M, P("pillar"))
    box(w, C - 3, C + 3, G + 3 + door_h, G + 3 + door_h, C + M, C + M, P("accent"))
    w.put(C - 4, G + 5, C + M + 1, P("light"))
    w.put(C + 4, G + 5, C + M + 1, P("light"))


def boss_hall(w, H, yf, height, M, kind="pyramid", alcoves="daises", corbel=True):
    """the top hall, half-size H over a shaft of half-size M. Four teleport points (rune marked) and a centre
    phylactery dais"""
    if corbel and H > M:
        for k in range(1, H - M + 1):   # corbel out from the shaft to the hall
            r = M + k
            w.stairs_layer(yf - (H - M) + k - 1, sqm(w, C, C, r) & ~sqm(w, C, C, r - 1), C, C, P.base("trim"), half="top", outward=True)
            if k > 1:   # solid backing behind each step so every ring rests on the one below
                w.layer(yf - (H - M) + k - 1, sqm(w, C, C, r - 1) & ~sqm(w, C, C, M), P("wall"))
    square_tower(w, C, C, H, yf, yf + height, bands=height + 1)
    w.layer(yf, sqm(w, C, C, H - 1), P("boss_floor"))
    # big arched windows on each face
    for (dx, dz) in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for off in (-H // 2, 0, H // 2):
            x, z = C + dx * H + dz * off, C + dz * H + dx * off
            for y in range(yf + 3, yf + height - 2):
                w.put(x, y, z, P("glass"))
    w.layer(yf + height, sqm(w, C, C, H), P("trim"))
    # teleport points: daises in the four corners, rune centre, lantern posts
    t = H - 4
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = C + sx * t, C + sz * t
            if alcoves == "daises":
                box(w, x - 1, x + 1, yf + 1, yf + 1, z - 1, z + 1, P.slab("trim"))
                w.put(x, yf + 1, z, P("rune"))
            elif alcoves == "bays":   # bays pushed out of the corners
                for y in range(yf + 1, yf + 6):
                    w.clear(y, sqm(w, x + sx * 2, z + sz * 2, 1))
                box(w, x + sx * 2 - 1, x + sx * 2 + 1, yf, yf, z + sz * 2 - 1, z + sz * 2 + 1, P("boss_floor"))
                w.put(x + sx * 2, yf + 1, z + sz * 2, P("rune"))
            box(w, x + sx * 2, x + sx * 2, yf + 1, yf + 3, z, z, P("pillar"))
            w.put(x + sx * 2, yf + 4, z, P("light"))
    box(w, C - 2, C + 2, yf + 1, yf + 1, C - 2, C + 2, P("accent"))
    box(w, C - 1, C + 1, yf + 2, yf + 2, C - 1, C + 1, P.slab("trim"))
    w.put(C, yf + 2, C, P("spawner"))
    return roof(w, C, C, H, yf + height + 1, kind, overhang=1)


def cams(M, H, yf, height, top, R):
    return {
        "overview": {"eye": (C + (top - G) * 0.5 + R * 0.6, G + (top - G) * 0.62, C + (top - G) * 0.8 + R),
                     "target": (C, G + (top - G) * 0.46, C), "fov": 60, "fog": 520},
        "arena": {"eye": (C + H * 0.5, yf + height + 22, C + H + 20), "target": (C, yf + 1, C - 2), "fov": 58,
                  "fog": 400, "amb": 0.44, "interior_floor": 0.3,
                  "cut": [(C - H - 3, C + H + 4, yf + height - 1, C - H - 3, C + H + 4),
                          (C - H - 3, C + H + 4, yf + 4, C + H - 1, C + H + 4)]},
        "entrance": {"eye": (C + 8, G + 4, C + R + 18), "target": (C, G + 14, C + M), "fov": 70},
    }


# ------------------------------------------------------------------ O: the original, rough, old size
def build_O():
    M, H = 8, 10
    w = new_world(26, 3)
    R = 22
    fence_yard(w, R, graves=8)
    top_body = G + 44
    square_tower(w, C, C, M, G + 1, top_body)
    foyer(w, M, 10)
    side = [("e", -3, 2, G + 14, 5, "pyramid"), ("w", 3, 3, G + 22, 6, "pointed"), ("n", -3, 2, G + 30, 5, "pyramid"),
            ("s", 4, 3, G + 24, 6, "pointed"), ("e", 4, 2, G + 32, 5, "pointed"), ("s", -4, 2, G + 36, 5, "pyramid")]
    for face, along, h, y0, hh, kind in side:
        attach(w, M, face, along, h, y0, hh, kind)
    yf = top_body + 1
    top = boss_hall(w, H, yf, 8, M, kind="pyramid")
    w.forest(70, avoid=sqm(w, C, C, R + 8) | w.rect(C - 10, C + 10, C, C + R + 40))
    return w, cams(M, H, yf, 8, top, R)


# ------------------------------------------------------------------ A: Grand Spire
def build_A():
    M, H = 13, 15
    w = new_world(40, 5)
    R = 36
    fence_yard(w, R, graves=22, seed=4)
    top_body = G + 72
    square_tower(w, C, C, M, G + 1, top_body)
    foyer(w, M, 12, door_h=8)
    rooms = [("e", -5, 4, G + 16, 8, "pointed"), ("w", 5, 4, G + 22, 8, "pointed"), ("n", -5, 3, G + 30, 7, "pyramid"),
             ("s", 7, 4, G + 28, 8, "pointed"), ("e", 6, 5, G + 40, 9, "curved"), ("w", -6, 3, G + 48, 7, "pointed"),
             ("n", 6, 4, G + 54, 8, "pointed"), ("s", -7, 3, G + 50, 7, "pyramid"), ("e", -6, 3, G + 58, 6, "pointed"),
             ("s", 2, 2, G + 64, 5, "pointed")]
    tops = []
    for face, along, h, y0, hh, kind in rooms:
        tops.append(attach(w, M, face, along, h, y0, hh, kind))
    # an outrigger room on canopy bridges, like the original's
    ox, oz = C + M + 20, C - 12
    side_room(w, ox, oz, 4, G + 28, 8, "pointed")
    for y in range(G + 1, G + 22):
        w.put(ox, y, oz, P("bridge_post"))
    bridge(w, (C + M + 1, oz), (ox - 5, oz), G + 28)
    yf = top_body + 1
    top = boss_hall(w, H, yf, 11, M, kind="pointed", alcoves="daises")
    w.forest(70, avoid=sqm(w, C, C, R + 8) | w.rect(C - 10, C + 10, C, C + R + 40))
    return w, cams(M, H, yf, 11, top, R)


# ------------------------------------------------------------------ B: Turreted tower
def build_B():
    M, H = 12, 15
    w = new_world(40, 7)
    R = 34
    fence_yard(w, R, graves=18, seed=6)
    top_body = G + 62
    square_tower(w, C, C, M, G + 1, top_body)
    foyer(w, M, 12, door_h=8)
    # four corner turrets standing from the ground to the hall, each ending in a bay of the boss hall
    for sx in (-1, 1):
        for sz in (-1, 1):
            tx, tz = C + sx * (M + 1), C + sz * (M + 1)
            square_tower(w, tx, tz, 3, G + 1, top_body + 12, bands=10)
            roof(w, tx, tz, 3, top_body + 13, "pointed")
    rooms = [("e", 0, 4, G + 20, 8, "pyramid"), ("w", 0, 3, G + 28, 7, "pointed"), ("n", 0, 4, G + 36, 8, "pointed"),
             ("s", 3, 4, G + 30, 8, "pyramid"), ("e", 2, 3, G + 44, 7, "pointed")]
    for face, along, h, y0, hh, kind in rooms:
        attach(w, M, face, along, h, y0, hh, kind)
    yf = top_body + 1
    top = boss_hall(w, H, yf, 11, M, kind="pyramid", alcoves="daises")
    # turrets poke up through the hall corners: re-draw their tops over the hall walls
    for sx in (-1, 1):
        for sz in (-1, 1):
            tx, tz = C + sx * (H - 1), C + sz * (H - 1)
            square_tower(w, tx, tz, 3, yf + 1, yf + 15, bands=16)
            roof(w, tx, tz, 3, yf + 16, "pointed")
    w.forest(70, avoid=sqm(w, C, C, R + 8) | w.rect(C - 10, C + 10, C, C + R + 40))
    return w, cams(M, H, yf, 11, top, R)


# ------------------------------------------------------------------ C: Hall of hanging rooms
def build_C():
    M, H = 12, 15
    w = new_world(44, 9)
    R = 40
    fence_yard(w, R, graves=26, seed=8)
    top_body = G + 58
    square_tower(w, C, C, M, G + 1, top_body)
    foyer(w, M, 12, door_h=8)
    # a ring of hanging rooms on all faces at two heights, joined by canopy bridges round the tower
    rings = []
    for y0, h, kind in ((G + 24, 3, "pointed"), (G + 42, 4, "curved")):
        for face in "nesw":
            for along in (-7, 7):
                if face == "s" and y0 < G + 30 and along < 0:
                    continue
                cx, cz, _ = attach(w, M, face, along, h, y0, 7, kind, gap=4)
                rings.append((face, cx, cz, y0))
                # short bridge from the tower face to the room
                if face in "ns":
                    zz = C + (M + 1 if face == "s" else -(M + 1))
                    zr = cz + (-h - 1 if face == "s" else h + 1)
                    bridge(w, (cx, zz), (cx, zr), y0)
                else:
                    xx = C + (M + 1 if face == "e" else -(M + 1))
                    xr = cx + (-h - 1 if face == "e" else h + 1)
                    bridge(w, (xx, cz), (xr, cz), y0)
    yf = top_body + 1
    top = boss_hall(w, H, yf, 12, M, kind="curved", alcoves="bays")
    w.forest(70, avoid=sqm(w, C, C, R + 8) | w.rect(C - 10, C + 10, C, C + R + 40))
    return w, cams(M, H, yf, 12, top, R)


BUILDS = {"O": build_O, "A": build_A, "B": build_B, "C": build_C}

if __name__ == "__main__":
    sc.run("lich_tower", BUILDS, sys.argv[1:])
