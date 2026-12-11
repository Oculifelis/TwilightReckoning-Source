"""Lich Tower revamp directions: the original's tall square stone-brick tower with bold stone pillar corners, small
square side rooms hanging off its faces on corbelled stone "beards", steep birch plank roofs on every room, canopy
wood bridges, the boss hall at the top under the biggest birch roof, and a granite and iron fence round a yard of
graves. Rebuilt bigger, with a boss hall shaped for the reworked Lich (four fixed teleport points with rune marks in
phase 2, room for the phase 3 soul storm, a phylactery dais for Expert).

    python tools/struct_a_lich.py [A B C] [--scale 1.0]

O is a rough stand-in for the original at its old size, shown beside each option.
"""

import math
import os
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
    # interior
    "stair": ("minecraft:smooth_stone", "smooth_stone", "smooth_stone"),
    "shelf": ("twilightforest:canopy_bookshelf", "tf_canopy_bookshelf", "tf_canopy"),
    "table": ("twilightforest:dark_planks", "tf_dark_planks", "tf_dark"),
    # lived-in rooms: Twilight Forest blocks (drawn here with the mod's own textures, tf_ names)
    "plank_dark": ("twilightforest:dark_planks", "tf_dark_planks", "tf_dark"),
    "plank_canopy": ("twilightforest:canopy_planks", "tf_canopy_planks", "tf_canopy"),
    "plank_oak": ("twilightforest:twilight_oak_planks", "tf_twilight_oak_planks", "tf_twilight_oak"),
    "plank_mangrove": ("twilightforest:mangrove_planks", "tf_mangrove_planks", "tf_mangrove"),
    "beam": ("twilightforest:dark_log", "log_tf_dark", "tf_dark"),
    "crate": ("twilightforest:encased_towerwood", "tf_encased_towerwood", "tf_dark"),
    "towerwood": ("twilightforest:towerwood", "tf_towerwood", "tf_dark"),
    "inwall": ("twilightforest:underbrick", "tf_underbrick", "tf_castle_brick"),
    "inwall_mossy": ("twilightforest:mossy_underbrick", "tf_mossy_underbrick", "tf_castle_brick"),
    "inwall_cracked": ("twilightforest:cracked_underbrick", "tf_cracked_underbrick", "tf_castle_brick"),
    "castle": ("twilightforest:castle_brick", "tf_castle_brick", "tf_castle_brick"),
    "tomb": ("twilightforest:thick_castle_brick", "tf_thick_castle_brick", "tf_castle_brick"),
    "lintel": ("twilightforest:bold_castle_brick_tile", "tf_bold_castle_brick_tile", "tf_castle_brick"),
    "floor_under": ("twilightforest:underbrick_floor", "tf_underbrick_floor", "tf_castle_brick"),
    "maze": ("twilightforest:mazestone_brick", "tf_mazestone_brick", "tf_castle_brick"),
    "maze_cut": ("twilightforest:cut_mazestone", "tf_cut_mazestone", "tf_castle_brick"),
    "maze_cracked": ("twilightforest:cracked_mazestone", "tf_cracked_mazestone", "tf_castle_brick"),
    "maze_mossy": ("twilightforest:mossy_mazestone", "tf_mossy_mazestone", "tf_castle_brick"),
    "maze_mosaic": ("twilightforest:mazestone_mosaic", "tf_mazestone_mosaic", "tf_castle_brick"),
    "maze_border": ("twilightforest:mazestone_border", "tf_mazestone_border", "tf_castle_brick"),
    "rune_violet": ("twilightforest:violet_castle_rune_brick", "tf_violet_castle_rune_brick", "tf_castle_brick"),
    "firefly_jar": ("twilightforest:firefly_jar", "tf_firefly_jar", "tf_dark"),
    "mason_jar": ("twilightforest:mason_jar", "tf_mason_jar", "tf_dark"),
})
# the wood each room's loot chest is made of (Twilight Forest chests, which take vanilla loot table tags)
CHEST_WOOD = {"library": "canopy", "study": "canopy", "bedchamber": "twilight_oak", "servants": "twilight_oak",
              "dining": "twilight_oak", "alchemy": "mangrove", "ritual": "dark", "crypt": "dark", "ossuary": "dark"}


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
    if hasattr(w, "_rooms"):
        w._rooms.append({"cx": cx, "cz": cz, "h": h, "y0": y0, "hh": height, "to": (dx, dz),
                         "tdoor": (cx + dx * (h + gap + 1), cz + dz * (h + gap + 1))})
    return cx, cz, top


def snap(y0):
    """a side room's floor moved to the nearest storey floor (G + 8k, ties go down) so its door opens level"""
    k, r = divmod(y0 - G, 8)
    return G + 8 * (k + (1 if r > 4 else 0))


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


# ------------------------------------------------------------------ interior
MOBS = ("minecraft:skeleton", "minecraft:zombie", "minecraft:spider", "minecraft:cave_spider")
FACE_OF = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}


# which interior the builders put in the main tower. "core" is the shipped one; the others are the options drawn
# for the interior review (python tools/struct_a_lich.py --walk --interior atrium, or LICH_INTERIOR=atrium)
INTERIOR = os.environ.get("LICH_INTERIOR", "rooms")
# set by the exporter: (x, z of the tile grid's low corner, tile width, tile depth), so beds keep inside one tile
BED_TILES = None


def interior(w, M, yf, avoid=None, seed=0):
    """the main tower's interior (half-size M) up to the boss floor at yf, as picked by INTERIOR"""
    return INTERIORS[INTERIOR](w, M, yf, avoid, seed)


def _setup(w, M, yf, avoid):
    """empties the shaft; -> dx, dz, cheb, inside mask, storey floor heights"""
    w._items, w._points = {}, []
    if avoid is None:
        avoid = np.zeros_like(w.XX, bool)
    dx, dz = w.XX - C, w.ZZ - C
    cheb = np.maximum(np.abs(dx), np.abs(dz))
    inside = (cheb <= M - 1) & ~avoid
    floors = list(range(G + 8, yf - 1, 8))
    if yf + 1 - (floors[-1] + 1) < 6:   # too short a last lap: the top storey runs up to the boss floor
        floors.pop()
    for y in range(G + 3, yf):
        w.clear(y, inside)
    return dx, dz, cheb, inside, floors


def _finish(w, M, yf, lanterns=True):
    w._points.append(("boss_room", C + 6, yf + 1, C))
    w._boss = (C, yf + 2, C)
    # the mob in each spawner, worked out here so the pictures and the export agree
    for i, (pos, it) in enumerate(sorted((p, it) for p, it in w._items.items() if it[0] == "spawner")):
        if not it[1]:
            w._items[pos] = ("spawner", MOBS[i % len(MOBS)])
    w._points.insert(0, ("door", C, G + 3, C + M))
    # a bed half whose other half was cleared away goes too (the game would not keep half a bed)
    step = {v: k for k, v in FACE_OF.items()}
    for (x, y, z), it in list(w._items.items()):
        if it[0] != "bed":
            continue
        a, b = step[it[2]]
        if it[3] == "head":
            a, b = -a, -b
        other = w._items.get((x + a, y, z + b))
        if not w.get(x, y, z).endswith("_bed") or not other or other[0] != "bed" or other[3] == it[3]:
            w.put(x, y, z, "air")
            del w._items[(x, y, z)]
    if lanterns and "candle" in w.mi:   # the options light with lanterns, not candles
        w.W[w.W == w.mi["candle"]] = w.m("lantern")


def _core_stairs(w, yf, floors, inside, cheb, dx, dz):
    """storey floors, the newel and the two-wide half-step helix round it, railings round the well.
    -> the helix steps as (lane radius, lap, index, x, y, z)"""
    for f in floors:
        w.layer(f, inside & (cheb >= 5), P("floor"))
    # newel
    for y in range(G + 3, yf):
        w.layer(y, cheb <= 2, P("wall"))
        w.layer(y, (np.abs(dx) == 2) & (np.abs(dz) == 2), P("pillar"))
    # helix
    levels = [G + 3] + [f + 1 for f in floors] + [yf + 1]
    slot, steps = [], []
    for r in (3, 4):
        ring = ring_cells(r)
        n = len(ring)
        for k in range(len(levels) - 1):
            a, b = levels[k], levels[k + 1]
            for i, (ox, oz) in enumerate(ring):
                q = round((a + (b - a) * i / n) * 2) / 2
                x, z = C + ox, C + oz
                if q == int(q):
                    w.put(x, int(q) - 1, z, P("stair"))
                    steps.append((r, k, i, x, int(q) - 1, z))
                else:
                    w.put(x, int(q), z, P.slab("stair"))
                    steps.append((r, k, i, x, int(q), z))
                # the slot runs back one step further: a player stepping up half a block from feet q is still half
                # under the step behind, so that step needs head room for q + 0.5 too (playtest 2026-12-11)
                if k == len(levels) - 2 and q > yf - 2.3 and q < yf + 0.5:
                    slot.append((x, z))
    for x, z in slot:
        w.put(x, yf, z, "air")
    # railings round the well, open on the south where the laps start and end
    gap = (np.abs(dx) <= 2) & (dz == 5)
    for f in floors:
        w.layer(f + 1, inside & (cheb == 5) & ~gap, P("fence_bar"))
    return steps


def interior_core(w, M, yf, avoid=None, seed=0, ctx=None):
    """Storeys, a stair core and furnished rooms inside the main tower (half-size M) up to the boss floor at yf.

    The core is a square helix two blocks wide round a solid newel, one lap per storey, climbing in half-block
    steps (full blocks and bottom slabs, like the original tower's slab stairs). Every lap starts and ends on the
    south side, where the storey's railing has a gap; the last lap comes up through a slot in the boss floor.
    Containers, spawners and lecterns are listed in w._items for the exporter (loot tables, mobs, facings);
    w._points names the places the walk check must reach."""
    dx, dz, cheb, inside, floors = _setup(w, M, yf, avoid)
    rooms = getattr(w, "_rooms", [])
    steps = _core_stairs(w, yf, floors, inside, cheb, dx, dz)
    # storeys
    themes = ("library", "store", "alchemy", "spawner")
    tops = floors + [yf]
    stand = [G + 2] + floors
    keeps = []
    for k, f in enumerate(stand):
        doors = [r["tdoor"] for r in rooms if r["y0"] == f]
        if k == 0:
            doors.append((C, C + M - 1))
        theme = "foyer" if k == 0 else themes[(k - 1) % 4]
        keeps.append(furnish_storey(w, M, f, tops[k], theme, doors, inside, cheb, seed=seed * 31 + k))
        w._points.append(("entrance" if k == 0 else f"storey_{k}", C, f + 1, C - 6 if k else C + M - 2))
    for i, r in enumerate(rooms):
        furnish_room(w, r, ("library", "potion", "store", "spawner")[(i + seed) % 4], i)
        w._points.append((f"room_{i}", r["cx"], r["y0"] + 1, r["cz"]))
    if ctx is not None:
        ctx.update(dx=dx, dz=dz, cheb=cheb, inside=inside, floors=floors, stand=stand, tops=tops, keeps=keeps,
                   steps=steps)
    _finish(w, M, yf, lanterns=ctx is not None)


def ring_cells(r):
    """the cells at Chebyshev radius r, in order from due south round through east (seen from above)"""
    out = [(0, r)]
    x, z = 0, r
    for _ in range(8 * r - 1):
        if z == r and x < r:
            x += 1
        elif x == r and z > -r:
            z -= 1
        elif z == -r and x > -r:
            x -= 1
        elif x == -r and z < r:
            z += 1
        else:
            x += 1
        out.append((x, z))
    return out


def _item(w, x, y, z, token, item):
    w.put(x, y, z, token)
    w._items[(x, y, z)] = item


def _wall_side(ox, oz, R):
    """the inward normal of a wall-row cell at Chebyshev radius R and the offset along that wall"""
    if abs(ox) == R:
        return (-int(np.sign(ox)), 0), oz
    return (0, -int(np.sign(oz))), ox


def furnish_storey(w, M, f, top, theme, doors, inside, cheb, seed=0):
    y = f + 1
    R = M - 1
    isle = M - 3
    keep = np.zeros_like(inside)
    for (x, z) in doors:
        ox, oz = x - C, z - C
        (nx, nz), _ = _wall_side(ox, oz, max(abs(ox), abs(oz)))
        # a lane three wide from the door straight in to the walkway round the railing
        if nx:
            keep |= (np.abs(w.ZZ - z) <= 1) & (np.abs(w.XX - C) >= 6)
        else:
            keep |= (np.abs(w.XX - x) <= 1) & (np.abs(w.ZZ - C) >= 6)
        keep &= ~((cheb < 6))
    if theme == "foyer":   # the front door lane is five wide
        keep |= (np.abs(w.XX - C) <= 3) & (w.ZZ - C >= 6)
    ok = inside & ~keep
    cells = [(int(x), int(z)) for x, z in np.argwhere(ok & (cheb == R))]
    cells.sort(key=lambda c: (np.arctan2(c[0] - C, c[1] - C)))
    chests = {"library": ["twilightforest:chests/tower_library"], "store": ["twilightforest:chests/tower_room",
              "twilightforest:chests/tower_jars"], "alchemy": ["twilightforest:chests/tower_potion"],
              "spawner": ["twilightforest:chests/tower_room"], "foyer": ["twilightforest:chests/tower_foyer"]}[theme]
    n = len(cells)
    chest_at = {cells[((i * n) // len(chests) + n // 7) % n]: t for i, t in enumerate(chests)} if n else {}
    for i, (x, z) in enumerate(cells):
        (nx, nz), along = _wall_side(x - C, z - C, R)
        facing = FACE_OF[(nx, nz)]
        h = sc.bk.hsh(x, f, z, seed)
        corner = abs(x - C) == R and abs(z - C) == R
        if (x, z) in chest_at:
            _item(w, x, y, z, "chest", ("chest", chest_at[(x, z)], facing))
            continue
        if theme == "library":
            if along == 0:
                _item(w, x, y, z, "lectern", ("lectern", facing))
            else:
                w.put(x, y, z, P("shelf"))
                w.put(x, y + 1, z, P("shelf"))
                if h < 0.2:
                    w.put(x, y + 2, z, "candle")
        elif theme == "store":
            if h < 0.45 or corner:
                loot = "twilightforest:chests/tower_room" if h < 0.06 else None
                _item(w, x, y, z, "barrel", ("barrel", loot, "up"))
                if h < 0.15:
                    _item(w, x, y + 1, z, "barrel", ("barrel", None, "up"))
        elif theme == "alchemy":
            if along % 4 == 0:
                w.put(x, y, z, "cauldron")
            elif along % 4 == 2 and not corner:
                w.put(x, y, z, P.slab("table", "top"))
                w.put(x, y + 1, z, "brewing_stand")
            else:
                w.put(x, y, z, P("shelf"))
                if h < 0.4:
                    w.put(x, y + 1, z, "candle")
        elif theme == "spawner":
            if corner or h < 0.12:
                _item(w, x, y, z, "barrel", ("barrel", None, "up"))
        elif theme == "foyer":
            if corner or h < 0.15:
                _item(w, x, y, z, "barrel", ("barrel", None, "up"))
                if h < 0.06:
                    w.put(x, y + 1, z, "candle")
        if corner and theme in ("spawner", "store", "library"):
            for yy in (top - 2, top - 1):
                w.put(x, yy, z, "cobweb")
    # islands: short tables (or stands) one row in from the aisle along the walls
    spawned = False
    for face in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for seg in ((-6, -5, -4), (4, 5, 6)):
            for j, a in enumerate(seg):
                if face[0]:
                    x, z = C + face[0] * isle, C + a
                else:
                    x, z = C + a, C + face[1] * isle
                if not ok[x, z]:
                    continue
                facing = FACE_OF[(-face[0], -face[1])]
                if theme == "spawner":
                    if not spawned and face == (0, -1) and j == 1:
                        _item(w, x, y, z, "spawner", ("spawner", None))
                        spawned = True
                    elif sc.bk.hsh(x, f, z, seed + 1) < 0.3:
                        w.put(x, y + 1, z, "cobweb")
                    continue
                if theme == "foyer":
                    continue
                if theme == "library" and j == 1 and face[0] and seg[0] < 0:
                    _item(w, x, y, z, "lectern", ("lectern", facing))
                    continue
                w.put(x, y, z, P.slab("table", "top"))
                if theme == "alchemy" and j == 1:
                    w.put(x, y + 1, z, "brewing_stand")
                elif j != 1 and sc.bk.hsh(x, f, z, seed + 2) < 0.5:
                    w.put(x, y + 1, z, "candle")
    # light: lanterns hanging from the ceiling (the spawner storeys stay dark)
    if theme != "spawner":
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = C + sx * 8, C + sz * 8
                if inside[x, z]:
                    w.put(x, top - 1, z, P("light"))
    else:
        for sx in (-1, 1):
            x, z = C + sx * isle, C
            if ok[x, z] and w.get(x, y, z) in (None, "air"):
                w.put(x, y, z, "candle")
    return keep


def furnish_room(w, r, theme, idx):
    cx, cz, h, y0, hh = r["cx"], r["cz"], r["h"], r["y0"], r["hh"]
    tx, tz = r["to"]
    y = y0 + 1
    R = h - 1
    door = (cx + tx * R, cz + tz * R)
    back = (cx - tx * R, cz - tz * R)
    for yy in range(y0 + 1, y0 + hh):   # the lantern hangs higher, out of the way
        w.put(cx, yy, cz, "air")
    if theme != "spawner":
        w.put(cx, y0 + 3, cz, P("light"))
        for yy in range(y0 + 4, y0 + hh):
            w.put(cx, yy, cz, "chain_link")
    facing_back = FACE_OF[(tx, tz)]
    loot = {"library": "twilightforest:chests/tower_library", "potion": "twilightforest:chests/tower_potion",
            "store": "twilightforest:chests/tower_room", "spawner": "twilightforest:chests/tower_room"}[theme]
    ring = [(cx + ox, cz + oz) for ox, oz in ring_cells(R)] if R > 0 else []
    if theme == "spawner":
        _item(w, back[0], y, back[1], "spawner", ("spawner", None))
        side = (back[0] + tz, back[1] + tx)
        _item(w, side[0], y, side[1], "chest", ("chest", loot, facing_back))
    else:
        _item(w, back[0], y, back[1], "chest", ("chest", loot, facing_back))
    for (x, z) in ring:
        if max(abs(x - door[0]), abs(z - door[1])) <= 1 or (x, z) in w._items or (x, z, y) in w._items \
                or (x, y, z) in w._items:
            continue
        ox, oz = x - cx, z - cz
        (nx, nz), along = _wall_side(ox, oz, R)
        facing = FACE_OF[(nx, nz)]
        hv = sc.bk.hsh(x, y0, z, idx + 3)
        corner = abs(ox) == R and abs(oz) == R
        if theme == "library":
            if not corner and hv < 0.12 and R > 1:
                _item(w, x, y, z, "lectern", ("lectern", facing))
            else:
                w.put(x, y, z, P("shelf"))
                w.put(x, y + 1, z, P("shelf"))
                if hv > 0.8:
                    w.put(x, y + 2, z, "candle")
        elif theme == "potion":
            if corner:
                w.put(x, y, z, "cauldron")
            else:
                w.put(x, y, z, P.slab("table", "top"))
                w.put(x, y + 1, z, "brewing_stand" if hv < 0.35 else "candle" if hv < 0.6 else "air")
        elif theme == "store":
            if hv > 0.6 and not corner:
                continue
            _item(w, x, y, z, "barrel", ("barrel", "twilightforest:chests/tower_room" if hv < 0.1 else None, "up"))
            if hv < 0.3:
                _item(w, x, y + 1, z, "barrel", ("barrel", None, "up"))
        elif theme == "spawner":
            if corner:
                for yy in (y0 + hh - 2, y0 + hh - 1):
                    w.put(x, yy, z, "cobweb")
            elif hv < 0.25:
                w.put(x, y, z, "candle")


# ------------------------------------------------------------------ interior options (review twilight-lichtower-r2)
FACES = ((-1, 0), (0, -1), (1, 0), (0, 1))   # outward normals: west, north, east, south
N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))
THEME_LOOT = {"library": ["twilightforest:chests/tower_library"],
              "store": ["twilightforest:chests/tower_room", "twilightforest:chests/tower_jars"],
              "alchemy": ["twilightforest:chests/tower_potion"], "spawner": ["twilightforest:chests/tower_room"],
              "foyer": ["twilightforest:chests/tower_foyer"], "crypt": ["twilightforest:chests/tower_room"]}
BANNER = {"library": "purple_wool", "store": "red_wool", "alchemy": "purple_wool", "spawner": "black_wool",
          "foyer": "red_wool", "crypt": "black_wool"}


def _face_cell(face, lane, a):
    fx, fz = face
    return (C + fx * lane, C + a) if fx else (C + a, C + fz * lane)


def _on_face(x, z, face, lane):
    fx, fz = face
    return (x - C) * fx == lane if fx else (z - C) * fz == lane


def _along(x, z, face):
    return z - C if face[0] else x - C


def _air(w, x, y, z):
    return w.get(x, y, z) in (None, "air")


def _banner(w, x, y, z, wool, side):
    """a wall banner two blocks tall hanging on the wall at the cell's `side`"""
    if _air(w, x, y, z) and _air(w, x, y + 1, z):
        w.put(x, y, z, f"N:{wool}:{side}")
        w.put(x, y + 1, z, f"N:{wool}:{side}")


def _hang(w, x, z, top, light, chain=1):
    """a light hanging on a chain from the ceiling block at `top`"""
    for y in range(top - chain, top):
        if _air(w, x, y, z):
            w.put(x, y, z, "iron_chain")
    if _air(w, x, top - chain - 1, z):
        w.put(x, top - chain - 1, z, light)


def _wall_row(w, cells, y, theme, seed, banner_every=6):
    """furniture along a row of cells one in from the tower wall"""
    loot = THEME_LOOT[theme]
    n = len(cells)
    chest_at = {cells[((i * n) // len(loot) + n // 7) % n]: t for i, t in enumerate(loot)} if n else {}
    for x, z in cells:
        ox, oz = x - C, z - C
        R = max(abs(ox), abs(oz))
        (nx, nz), along = _wall_side(ox, oz, R)
        facing, side = FACE_OF[(nx, nz)], FACE_OF[(-nx, -nz)]
        h = sc.bk.hsh(x, y, z, seed)
        corner = abs(ox) == R and abs(oz) == R
        if not corner and along % banner_every == 3:
            _banner(w, x, y + 2, z, BANNER[theme], side)
        if (x, z) in chest_at:
            _item(w, x, y, z, "chest", ("chest", chest_at[(x, z)], facing))
            continue
        if theme == "library":
            if along % 7 == 0 and not corner:
                _item(w, x, y, z, "lectern", ("lectern", facing))
            else:
                w.put(x, y, z, P("shelf"))
                w.put(x, y + 1, z, P("shelf"))
        elif theme == "alchemy":
            if along % 4 == 0:
                w.put(x, y, z, "cauldron")
            elif along % 4 == 2 and not corner:
                w.put(x, y, z, P.slab("table", "top"))
                w.put(x, y + 1, z, "brewing_stand")
            else:
                w.put(x, y, z, P("shelf"))
                if h < 0.3:
                    w.put(x, y + 1, z, "lantern")
        elif theme == "store":
            if h < 0.5 or corner:
                _item(w, x, y, z, "barrel", ("barrel", "twilightforest:chests/tower_room" if h < 0.06 else None, "up"))
                if h < 0.2:
                    _item(w, x, y + 1, z, "barrel", ("barrel", None, "up"))
        elif theme in ("foyer", "spawner"):
            if corner or h < 0.15:
                _item(w, x, y, z, "barrel", ("barrel", None, "up"))
        elif theme == "crypt":
            if along % 3 == 0:
                w.put(x, y, z, P.slab("wall", "top"))
                w.put(x, y + 1, z, "skeleton_skull")
            elif h < 0.5:
                w.put(x, y, z, "bone_block")


def interior_atrium(w, M, yf, avoid=None, seed=0):
    """Option 1, hollow atrium. One open shaft from the ground to the underside of the boss floor, a balcony ring
    on every storey, and the stair climbing the outer walls a storey at a time: a masonry run along one wall that
    comes up through a gap in the balcony above, each storey on a different wall. Spawner bridges cross the shaft,
    soul lanterns hang down the middle, the side rooms open off the balconies."""
    try:
        return _atrium(w, M, yf, avoid, seed)
    except _NoWall as e:   # a door on every wall (tower C's room rings): keep the core stair
        print(f"atrium: {e}; core stair used", file=sys.stderr)
        return interior_core(w, M, yf, avoid, seed)


class _NoWall(Exception):
    pass


def _atrium(w, M, yf, avoid, seed):
    dx, dz, cheb, inside, floors = _setup(w, M, yf, avoid)
    rooms = getattr(w, "_rooms", [])
    R = M - 1
    edge = R - 4   # the balcony lip
    stand = [G + 2] + floors
    tops = floors + [yf]
    levels = [G + 3] + [f + 1 for f in floors] + [yf + 1]
    # the ground under the shaft: a patterned floor round a rune
    w.layer(G + 2, inside, P("floor"))
    w.layer(G + 2, inside & (cheb < edge), P("boss_floor"))
    w.layer(G + 2, inside & ((cheb == 4) | ((cheb <= 4) & ((dx == 0) | (dz == 0)))), P("accent"))
    w.layer(G + 2, inside & (cheb <= 1), P("rune"))
    for f in floors:
        w.layer(f, inside & (cheb >= edge), P("floor"))
        w.layer(f, inside & (cheb == edge), P("trim"))
        w.stairs_layer(f - 1, inside & (cheb == edge), C, C, P.base("trim"), half="top", outward=True)
        w.layer(f + 1, inside & (cheb == edge), P("fence_bar"))
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = C + sx * edge, C + sz * edge
            if inside[x, z]:
                box(w, x, x, G + 3, yf - 1, z, z, P("pillar"))
    doors = {k: [r["tdoor"] for r in rooms if r["y0"] == f] for k, f in enumerate(stand)}
    doors[0].append((C, C + M - 1))
    # one stair run per storey along the two wall lanes, clear of the doors above and below
    runs, prev = {}, None
    for k in range(len(levels) - 1):
        a, b = levels[k], levels[k + 1]
        n = 2 * (b - a)
        pick = None
        for j in range(12):   # strict first, then the same wall twice running, then hard up against a door
            face = FACES[(k + j + seed) % 4]
            strict = j < 4
            if (face == prev and strict) or (k == 0 and face == (0, 1)):
                continue
            near = [_along(x, z, face) for kk in (k, k + 1) for (x, z) in doors.get(kk, []) if _on_face(x, z, face, R)]
            pad = 2 if strict else (1 if j < 8 else 0)
            for s in range(-R + 1, R + 1 - n):
                if any(s - pad <= d <= s + n - 1 + pad for d in near):
                    continue
                if all(inside[_face_cell(face, lane, s + i)] for lane in (R - 1, R) for i in range(n)):
                    pick = (face, s)
                    break
            if pick:
                break
        if pick is None:
            raise _NoWall(f"no free wall for the stair from storey {k}")
        face, s = pick
        prev = face
        runs[k] = (face, s, n)
        for i in range(n):
            q = a + (b - a) * (i + 1) / n
            for lane in (R - 1, R):
                x, z = _face_cell(face, lane, s + i)
                if q >= b - 2.5:   # headroom: the run comes up through a gap in the floor above
                    w.put(x, b - 1, z, "air")
                yt = int(q) - 1 if q == int(q) else int(q)
                for y in range(a, yt):
                    w.put(x, y, z, sc.one(P("wall"), x, y, z))
                w.put(x, yt, z, P("trim") if q == int(q) else P.slab("trim"))
            if b - 2.5 <= q <= b - 1:   # a rail along the gap
                x, z = _face_cell(face, R - 2, s + i)
                w.put(x, b, z, P("fence_bar"))
    # spawner bridges across the shaft
    for k, ew in ((3, True), (6, False)):
        if k >= len(stand):
            continue
        f = stand[k]
        for a_ in range(-edge, edge + 1):
            for p in (-1, 0, 1):
                x, z = (C + a_, C + p) if ew else (C + p, C + a_)
                w.put(x, f, z, P("bridge"))
                w.put(x, f + 1, z, "air")
            if abs(a_) < edge:
                for p in (-2, 2):
                    x, z = (C + a_, C + p) if ew else (C + p, C + a_)
                    w.put(x, f + 1, z, "dark_oak_fence")
        _item(w, C, f + 1, C, "spawner", ("spawner", None))
        w._points.append((f"bridge_{k}", C + 3 if ew else C, f + 1, C if ew else C + 3))
    # soul lanterns on long chains down the middle of the shaft
    rng = np.random.default_rng(seed + 11)
    for ox, oz in ((4, 4), (-4, 4), (4, -4), (-4, -4), (3, 6), (-6, 3), (-3, -6), (6, -3)):
        x, z = C + ox, C + oz
        ln = int(rng.integers(10, 46))
        y = yf - 1
        while y > yf - ln and _air(w, x, y, z):
            w.put(x, y, z, "iron_chain")
            y -= 1
        if _air(w, x, y, z):
            w.put(x, y, z, "soul_lantern")
    # balconies
    themes = ("library", "alchemy", "store", "crypt")
    for k, f in enumerate(stand):
        block = set()
        for kk in (k - 1, k):
            if kk in runs:
                face, s, n = runs[kk]
                for i in range(-1, n + 1):
                    for lane in (R - 1, R):
                        block.add(_face_cell(face, lane, s + i))
        cells = []
        for x, z in np.argwhere(inside & (cheb == R)):
            x, z = int(x), int(z)
            if (x, z) in block or any(max(abs(x - a_), abs(z - b_)) <= 1 for a_, b_ in doors[k]):
                continue
            if k == 0 and abs(x - C) <= 3 and z > C:
                continue
            cells.append((x, z))
        cells.sort(key=lambda c: np.arctan2(c[0] - C, c[1] - C))
        _wall_row(w, cells, f + 1, "foyer" if k == 0 else themes[(k - 1) % 4], seed * 31 + k)
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = C + sx * (R - 2), C + sz * (R - 2)
                if inside[x, z] and _air(w, x, tops[k] - 1, z):
                    w.put(x, tops[k] - 1, z, "lantern" if (k + sx) % 2 else "soul_lantern")
        w._points.append(("entrance" if k == 0 else f"storey_{k}", C, f + 1, C - (R - 3) if k else C + M - 2))
    for i, r in enumerate(rooms):
        furnish_room(w, r, ("library", "potion", "store", "spawner")[(i + seed) % 4], i)
        w._points.append((f"room_{i}", r["cx"], r["y0"] + 1, r["cz"]))
    _finish(w, M, yf)


# ------------------------------------------------------------------ lived-in rooms (picked in twilight-lichtower-r2)
TL, TR_, TP, TJ, TF_ = ("twilightforest:chests/tower_library", "twilightforest:chests/tower_room",
                        "twilightforest:chests/tower_potion", "twilightforest:chests/tower_jars",
                        "twilightforest:chests/tower_foyer")
# storey themes above the foyer, bottom to top, per tower (keyed by the build's seed)
STOREYS = {5: ("cells", "crypt", "store", "alchemy", "quarters", "library", "study", "ritual"),
           7: ("crypt", "cells", "quarters", "alchemy", "library", "study", "ritual"),
           9: ("cells", "crypt", "quarters", "library", "study", "ritual")}
# the rooms a storey of each theme is split into, in turn round the tower
STOREY_ROOMS = {
    "foyer": ("guardroom", "store", "guardroom"),
    "cells": ("cellblock", "guardroom", "cellblock", "store"),
    "crypt": ("crypt", "ossuary", "crypt", "ossuary"),
    "store": ("store", "dining", "store", "servants"),
    "alchemy": ("alchemy", "store", "alchemy", "study"),
    "quarters": ("bedchamber", "dining", "servants", "bedchamber"),
    "library": ("library", "study", "library", "store"),
    "study": ("study", "bedchamber", "library", "study"),
    "ritual": ("ritual", "ossuary", "alchemy", "ritual"),
}
SCREENED_KINDS = ("bedchamber", "study", "alchemy", "servants", "store", "ossuary")   # walled off from the well
STONE_KINDS = ("cellblock", "crypt", "ossuary", "ritual", "guardroom", "foyer")
SOUL_KINDS = ("crypt", "ossuary", "ritual")
TE, TGU, TGL = ("twilightforest:chests/tower_enchanting", "twilightforest:chests/tower_grave_upper",
                 "twilightforest:chests/tower_grave_lower")
# the Twilight Forest loot table for each kind of room (the Lich Tower's own tables)
ROOM_CHEST = {"study": TL, "library": TL, "bedchamber": TR_, "alchemy": TP, "store": TJ, "crypt": TGU,
              "ossuary": TGL, "cellblock": TGL, "guardroom": TR_, "ritual": TE, "foyer": TF_, "dining": TF_,
              "servants": TR_}
ROOM_MOB = {"cellblock": "minecraft:zombie", "crypt": "minecraft:skeleton", "ossuary": "minecraft:cave_spider",
            "ritual": "minecraft:spider"}
RUG_BORDER = {"bedchamber": "black_carpet", "study": "black_carpet", "library": "black_carpet",
              "dining": "brown_carpet", "foyer": "black_carpet"}
# floors: Twilight Forest planks in the timber rooms, underbrick and mazestone in the stone ones
ROOM_FLOOR = {"study": "plank_canopy", "bedchamber": "plank_oak", "library": "plank_canopy",
              "dining": "plank_oak", "servants": "plank_oak", "store": "plank_dark",
              "alchemy": "maze", "guardroom": "floor_under", "cellblock": "rubble",
              "foyer": "floor_under", "ritual": "maze", "ossuary": "rubble", "crypt": "maze"}


def _floor_block(fl, x, y, z):
    hv = sc.bk.hsh(x, y, z, 11)
    if fl == "rubble":
        return _rubble(x, y, z)
    if fl == "floor_under":
        return P("floor_under") if hv > 0.14 else P("inwall_cracked")
    if fl == "maze":
        return P("maze") if hv > 0.14 else _maze(x, y, z)
    return P(fl)
ROOM_CARPET = {"study": "brown_carpet", "bedchamber": "red_carpet", "library": "purple_carpet",
               "dining": "red_carpet", "foyer": "red_carpet", "ritual": "black_carpet"}
SPAWNERS_MAX = 5
CHESTS_STOREY = 4   # loot chests in a storey's rooms (the side rooms off it have their own)


def _candle(color, n):
    """a lit candle cluster (n of 1 to 4)"""
    return f"candle_{color}_{n}"


def _inwall(x, y, z, salt=0):
    """an inner wall block: underbrick, some of it mossy or cracked"""
    hv = sc.bk.hsh(x, y, z, 6 + salt)
    return P("inwall") if hv < 0.62 else P("inwall_mossy") if hv < 0.82 else P("inwall_cracked")


def _maze(x, y, z, salt=0):
    """a mazestone flag: cut, with some cracked and mossy"""
    hv = sc.bk.hsh(x, y, z, 9 + salt)
    return P("maze_cut") if hv < 0.6 else P("maze_cracked") if hv < 0.8 else P("maze_mossy")


def _rubble(x, y, z, salt=0):
    """a floor cell of a rough stone room: underbrick floor, mossy and cracked underbrick, gravel"""
    hv = sc.bk.hsh(x, y, z, 12 + salt)
    return P("floor_under") if hv < 0.45 else P("inwall_mossy") if hv < 0.7 else P("inwall_cracked") \
        if hv < 0.88 else "gravel"


def _crate(r, c, dy=0, top=None):
    """a crate of goods (encased towerwood), something on top now and then"""
    r.put(c, dy, P("crate"))
    if top:
        r.put(c, dy + 1, top)


def _cheb(c):
    return max(abs(c[0] - C), abs(c[1] - C))


def _face_of(c):
    """the tower face a cell lies along (None on a diagonal) and its offset along it"""
    ox, oz = c[0] - C, c[1] - C
    if abs(ox) > abs(oz):
        return (int(np.sign(ox)), 0), oz
    if abs(oz) > abs(ox):
        return (0, int(np.sign(oz))), ox
    return None, 0


class _Room:
    """one room of a storey: its floor cells and the bits the furnishers share"""

    def __init__(self, w, cells, kind, f, top, keep, hall, inside, R, seed, walled):
        self.w, self.S, self.kind = w, cells, kind
        self.f, self.y, self.top = f, f + 1, top
        self.keep, self.hall, self.inside, self.R = keep, hall, inside, R
        self.seed, self.walled = seed, walled
        self.used = set()
        self.has_chest = False
        self.cx = sum(c[0] for c in cells) / len(cells)
        self.cz = sum(c[1] for c in cells) / len(cells)

    def h(self, c, k=0):
        return sc.bk.hsh(c[0], self.f + k, c[1], self.seed)

    def walls(self, c):
        """directions to the walls beside a cell (not to the gallery of an open room)"""
        return [(a, b) for a, b in N4 if (c[0] + a, c[1] + b) not in self.S and (c[0] + a, c[1] + b) not in self.hall]

    def tower(self, c):
        """the direction to the outer wall (tower or turret) beside the cell, or None"""
        for a, b in N4:
            n = (c[0] + a, c[1] + b)
            if _cheb(n) > self.R or not self.inside[n]:
                return (a, b)
        return None

    def facing(self, c, d=None):
        d = d or (self.walls(c) or [(0, 1)])[0]
        return FACE_OF[(-d[0], -d[1])]

    def free(self, c):
        return c in self.S and c not in self.keep and c not in self.used

    def put(self, c, dy, name):
        self.w.put(c[0], self.y + dy, c[1], name)
        if dy == 0:
            self.used.add(c)

    def item(self, c, dy, token, it):
        _item(self.w, c[0], self.y + dy, c[1], token, it)
        if dy == 0:
            self.used.add(c)

    def perim(self):
        out = [c for c in self.S if self.walls(c)]
        out.sort(key=lambda c: math.atan2(c[0] - C, c[1] - C))
        return out

    def centre(self, pool=None):
        pool = [c for c in (pool or self.S)]
        return min(pool, key=lambda c: ((c[0] - self.cx) ** 2 + (c[1] - self.cz) ** 2, c)) if pool else None

    def chest(self, c, table=None):
        table = table or ROOM_CHEST.get(self.kind)
        if table and self.w._chests.get(self.f, 0) < CHESTS_STOREY and not self.has_chest:
            self.w._chests[self.f] = self.w._chests.get(self.f, 0) + 1
            self.has_chest = True
            self.item(c, 0, "chest", ("chest", table, self.facing(c), CHEST_WOOD.get(self.kind, "dark")))
            return True
        return False

    def spawner(self, c):
        w = self.w
        if w._spawn_left <= 0 or w._spawn_storey:
            return False
        self.item(c, 0, "spawner", ("spawner", ROOM_MOB.get(self.kind, MOBS[0])))
        w._spawn_left -= 1
        w._spawn_storey = True
        return True

    def bed(self, foot, head, colour):
        if BED_TILES and any((foot[i] - BED_TILES[i]) // BED_TILES[2 + i] != (head[i] - BED_TILES[i]) // BED_TILES[2 + i]
                             for i in (0, 1)):
            return False   # both halves in one export tile, or the game drops the bed
        facing = FACE_OF[(head[0] - foot[0], head[1] - foot[1])]
        for e, part in ((foot, "foot"), (head, "head")):
            self.item(e, 0, f"{colour}_bed", ("bed", f"minecraft:{colour}_bed", facing, part))
        return True

    def wall_cells(self, side_ok=True):
        """free cells against the outer wall, in order round the tower"""
        return [c for c in self.perim() if self.free(c) and self.tower(c)]

    def corner_cells(self):
        return [c for c in self.perim() if self.free(c) and len(self.walls(c)) >= 2]


def _lane_dir(c):
    """unit step from a cell outward, toward the tower wall (None on a diagonal)"""
    face, _ = _face_of(c)
    return face


def _furnish(r):
    {"library": _f_library, "study": _f_study, "bedchamber": _f_bedchamber, "servants": _f_servants,
     "dining": _f_dining, "alchemy": _f_alchemy, "store": _f_store, "crypt": _f_crypt, "ossuary": _f_ossuary,
     "cellblock": _f_cellblock, "guardroom": _f_guardroom, "ritual": _f_ritual, "foyer": _f_foyer}[r.kind](r)


def _middle(cells):
    return cells[len(cells) // 2] if cells else None


def _f_library(r):
    w, R = r.w, r.R
    outer = r.wall_cells()
    # stacks: rows of shelves standing out from the outer wall, bays between them
    for c in sorted(r.S):
        face, a = _face_of(c)
        if face is None or not r.free(c) or a % 3:
            continue
        L = _cheb(c)
        if L < 9 or L > R - 1:
            continue
        r.put(c, 0, P("shelf"))
        r.put(c, 1, P("shelf"))
        if L == 9 and a % 6 == 0:
            end = (c[0] - face[0], c[1] - face[1])
            if r.free(end):
                r.item(end, 0, "lectern", ("lectern", FACE_OF[(-face[0], -face[1])]))
        if L == 9 and r.h(c) < 0.5:
            r.put(c, 2, _candle(("white", "yellow")[int(r.h(c, 1) * 2)], 1 + int(r.h(c, 2) * 3)))
    bays = [c for c in outer if _face_of(c)[0] is not None and _face_of(c)[1] % 3 and r.free(c)]
    if bays:
        r.chest(_middle(bays))
    for i, c in enumerate(r.wall_cells()):
        if i % 7 == 3:
            r.item(c, 0, "lectern", ("lectern", r.facing(c, r.tower(c))))
            continue
        for dy in (0, 1, 2):
            r.put(c, dy, P("shelf"))
        if r.h(c) < 0.25:
            r.put(c, 3, _candle("white", 1 + int(r.h(c, 1) * 3)))
    # the other walls: shelves two high
    for c in r.perim():
        if r.free(c) and not r.tower(c):
            r.put(c, 0, P("shelf"))
            r.put(c, 1, P("shelf"))


def _desk(r, c, lit="white"):
    """a desk two long beside c (along the wall), a chair on the gallery side, candles and a skull on it"""
    face, _ = _face_of(c)
    if face is None:
        return False
    tx, tz = (0, 1) if face[0] else (1, 0)          # along the face
    d = (c[0] + tx, c[1] + tz)
    ch = (c[0] - face[0], c[1] - face[1])            # the chair, toward the gallery
    if not (r.free(d) and r.free(ch)):
        return False
    r.put(c, 0, P.slab("table", "top"))
    r.put(d, 0, P.slab("table", "top"))
    r.put(c, 1, _candle(lit, 3))
    r.put(d, 1, "skeleton_skull" if r.h(c) < 0.5 else _candle(lit, 1))
    r.put(ch, 0, P.stair("table", FACE_OF[(-face[0], -face[1])]))
    return True


def _hearth(r, soul=False):
    """a fireplace against the outer wall: a lit campfire between two stone cheeks, a mantel with candles and a
    chimney breast up to the ceiling"""
    for c in sorted(r.wall_cells(), key=lambda c: (abs(_face_of(c)[1]) if _face_of(c)[0] else 99, c)):
        face = r.tower(c)
        if face is None or _lane_dir(c) != face:
            continue
        tx, tz = (0, 1) if face[0] else (1, 0)
        cheeks = [(c[0] + tx, c[1] + tz), (c[0] - tx, c[1] - tz)]
        front = (c[0] - face[0], c[1] - face[1])
        if not all(r.free(q) for q in cheeks) or not r.free(front) or any(r.tower(q) != face for q in cheeks):
            continue
        r.put(c, 0, "soul_campfire" if soul else "campfire")
        for q in cheeks:
            r.put(q, 0, P("castle"))
            r.put(q, 1, P("castle"))
        r.w.put(c[0], r.y + 1, c[1], "air")
        for q in cheeks + [c]:
            r.w.put(q[0], r.y + 2, q[1], P.slab("plank_dark", "top") if q != c else P("lintel"))
            for yy in range(r.y + 3, r.top):
                r.w.put(q[0], yy, q[1], _inwall(q[0], yy, q[1]))
        for q in cheeks:
            r.w.put(q[0], r.y + 3, q[1], _candle("white", 2 + int(r.h(q) * 2)))
        r.used.add(front)   # nothing in front of the fire
        return True
    return False


def _table_set(r, c, n=2, lit="white", top=None):
    """a table n long across the room at c, chairs either side, a candle and whatever else on it"""
    face = _lane_dir(c)
    if face is None:
        return False
    tx, tz = (0, 1) if face[0] else (1, 0)
    row = [(c[0] + tx * i, c[1] + tz * i) for i in range(n)]
    chairs = [(q[0] + face[0] * s, q[1] + face[1] * s, s) for q in row for s in (1, -1)]
    if not all(r.free(q) for q in row) or not all(r.free(q[:2]) for q in chairs):
        return False
    for i, q in enumerate(row):
        r.put(q, 0, P.slab("table", "top"))
        r.put(q, 1, _candle(lit, 2 + i % 2) if i % 2 == 0 else (top or "air"))
    for x, z, s in chairs:
        if sc.bk.hsh(x, r.f, z, r.seed + 4) < 0.8:
            r.put((x, z), 0, P.stair("table", FACE_OF[(face[0] * s, face[1] * s)]))
        else:
            r.used.add((x, z))
    return True


def _spots(r, lo, hi, gap=4, salt=0):
    """free cells between lanes lo and hi, spread at least gap apart"""
    out = []
    for c in sorted((c for c in r.S if lo <= _cheb(c) <= hi and r.free(c) and _face_of(c)[0] is not None),
                    key=lambda c: r.h(c, 20 + salt)):
        if all(abs(c[0] - q[0]) + abs(c[1] - q[1]) >= gap for q in out):
            out.append(c)
    return out


def _f_study(r):
    _hearth(r)
    outer = r.wall_cells()
    # the desk out in the room, facing the outer wall
    mid = [c for c in r.S if _cheb(c) == r.R - 1 and r.free(c)]
    for c in sorted(mid, key=lambda c: (c[0] - r.cx) ** 2 + (c[1] - r.cz) ** 2):
        if _desk(r, c):
            break
    outer = r.wall_cells()
    if outer:
        c = outer[len(outer) // 3]
        r.chest(c)
    for i, c in enumerate(r.wall_cells()):
        if i % 5 == 2:
            r.item(c, 0, "lectern", ("lectern", r.facing(c, r.tower(c))))
        elif i % 5 == 4:
            _banner(r.w, c[0], r.y + 2, c[1], "purple_wool", FACE_OF[r.tower(c)])
        else:
            r.put(c, 0, P("shelf"))
            r.put(c, 1, P("shelf"))
            if r.h(c) < 0.3:
                r.put(c, 2, _candle("white", 1 + int(r.h(c, 1) * 2)))
            elif r.h(c) < 0.45:
                r.put(c, 2, P("firefly_jar"))
    for c in r.corner_cells():   # side tables in the corners with a jar of fireflies or candles
        r.put(c, 0, P.slab("plank_dark", "top"))
        r.put(c, 1, P("firefly_jar") if r.h(c, 5) < 0.5 else _candle("yellow", 2))


def _f_bedchamber(r):
    done = False
    outer = r.wall_cells()
    for c in sorted(outer, key=lambda c: (c[0] - r.cx) ** 2 + (c[1] - r.cz) ** 2):
        face = _lane_dir(c)
        if face is None or r.tower(c) != face:
            continue
        foot = (c[0] - face[0], c[1] - face[1])
        tx, tz = (0, 1) if face[0] else (1, 0)
        stands = [(c[0] + tx, c[1] + tz), (c[0] - tx, c[1] - tz)]
        if not r.free(foot) or not all(r.free(s) for s in stands):
            continue
        if not r.bed(foot, c, "purple" if r.kind == "bedchamber" else "red"):
            continue
        for s in stands:   # night stands with a candle
            r.put(s, 0, P.slab("table", "top"))
            r.put(s, 1, _candle("white", 1 + int(r.h(s) * 3)))
        _banner(r.w, c[0], r.y + 2, c[1], "black_wool", FACE_OF[face])
        end = (foot[0] - face[0], foot[1] - face[1])
        if r.free(end) and _cheb(end) > 8 - (not r.walled):
            r.chest(end)
        done = True
        break
    if not done:
        c = _middle(r.wall_cells())
        if c:
            r.chest(c)
    _hearth(r)
    for c in _spots(r, 8, r.R - 2, 5)[:1]:
        _table_set(r, c, 1, "white", "flower_pot")
    for c in r.corner_cells()[:2]:   # a wardrobe: a towerwood press two high
        r.put(c, 0, P("crate"))
        r.put(c, 1, P("crate"))
    for i, c in enumerate(r.wall_cells()):
        if i % 4 == 1:
            r.put(c, 0, P("shelf"))
            r.put(c, 1, P("shelf"))


def _f_servants(r):
    outer = r.wall_cells()
    n = 0
    for i, c in enumerate(outer):
        face = _lane_dir(c)
        if face is None or r.tower(c) != face or n >= 3 or i % 3:
            continue
        foot = (c[0] - face[0], c[1] - face[1])
        if r.free(foot) and r.bed(foot, c, ("red", "brown", "gray")[n % 3]):
            n += 1
    outer = r.wall_cells()
    if outer:
        r.chest(_middle(outer))
    for i, c in enumerate(r.wall_cells()):
        if r.h(c) < 0.25:
            _crate(r, c, 0, _candle("white", 1) if r.h(c, 1) < 0.3 else None)
    for c in r.perim():
        if r.free(c) and r.h(c, 2) < 0.4:
            r.put(c, 0, P.slab("table", "top"))
            r.put(c, 1, "lantern" if r.h(c, 3) < 0.5 else _candle("white", 2))
    for c in r.corner_cells():
        r.w.put(c[0], r.top - 1, c[1], "cobweb")


def _f_dining(r):
    _hearth(r)
    # a long table along the middle lane, chairs down both sides
    mid = (7 + r.R) // 2
    lane = [c for c in r.S if _cheb(c) == mid and _face_of(c)[0] is not None and r.free(c)]
    if lane:
        face = max(set(_face_of(c)[0] for c in lane), key=lambda f: sum(_face_of(c)[0] == f for c in lane))
        row = sorted((c for c in lane if _face_of(c)[0] == face), key=lambda c: _face_of(c)[1])
        row = row[1:-1][:7]
        for i, c in enumerate(row):
            r.put(c, 0, P.slab("table", "top"))
            r.put(c, 1, _candle("white", 3) if i % 3 == 1 else ("skeleton_skull" if i == 3 else "air"))
            for s in (1, -1):
                ch = (c[0] + face[0] * s, c[1] + face[1] * s)
                if r.free(ch) and i % 2 == 0:
                    r.put(ch, 0, P.stair("table", FACE_OF[(face[0] * s, face[1] * s)]))
    outer = r.wall_cells()
    if outer:
        r.chest(outer[len(outer) // 3])
    for c in r.wall_cells():
        if r.h(c) < 0.3:
            _crate(r, c, 0, P("mason_jar") if r.h(c, 2) < 0.4 else None)
    for i, c in enumerate(r.perim()):
        if r.tower(c) and i % 5 == 2:
            _banner(r.w, c[0], r.y + 2, c[1], "red_wool", FACE_OF[r.tower(c)])


def _f_alchemy(r):
    for c in r.corner_cells():
        r.put(c, 0, "cauldron")
    outer = r.wall_cells()
    if outer:
        r.chest(outer[len(outer) // 2])
    for i, c in enumerate(r.wall_cells()):
        if i % 3 == 0:
            r.put(c, 0, P.slab("table", "top"))
            r.put(c, 1, "brewing_stand")
        elif i % 3 == 1:
            r.put(c, 0, P("shelf"))
            r.put(c, 1, P("mason_jar") if r.h(c, 3) < 0.5 else _candle(("green", "lime", "white")[i % 3],
                                                                         1 + int(r.h(c) * 3)))
        else:
            r.put(c, 0, P.slab("plank_mangrove", "top"))
            r.put(c, 1, P("mason_jar") if r.h(c, 4) < 0.6 else "decorated_pot")
    # a work table in the room
    c = r.centre([c for c in r.S if r.free(c) and _cheb(c) >= 9])
    if c:
        _desk(r, c, "lime")
    for c in r.perim():
        if r.free(c) and r.h(c, 2) < 0.4:
            r.put(c, 0, "decorated_pot")


def _f_store(r):
    outer = r.wall_cells()
    if outer:
        r.chest(outer[len(outer) // 2])
    for c in r.perim():
        if not r.free(c):
            continue
        hv = r.h(c)
        if hv < 0.2 or (len(r.walls(c)) >= 2 and hv < 0.6):
            _crate(r, c, 0)
            if hv < 0.15:
                _crate(r, c, 1, P("mason_jar") if hv < 0.05 else None)
        elif hv < 0.45:
            r.put(c, 0, "decorated_pot")
        elif hv < 0.55:
            r.put(c, 0, P.slab("plank_dark"))
            r.put(c, 1, P("mason_jar") if r.h(c, 4) < 0.5 else _candle("white", 1))
        if len(r.walls(c)) >= 2:
            r.w.put(c[0], r.top - 1, c[1], "cobweb")
    # stacks of goods out in the room, a walk round each
    for c in _spots(r, 8, r.R - 2, 5)[:3]:
        face = _lane_dir(c)
        tx, tz = (0, 1) if face[0] else (1, 0)
        pile = [c, (c[0] + tx, c[1] + tz), (c[0] + face[0], c[1] + face[1]),
                (c[0] + tx + face[0], c[1] + tz + face[1])]
        for i, q in enumerate(pile):
            if not r.free(q) or _cheb(q) > r.R - 1:
                continue
            hv = r.h(q, 5)
            if hv < 0.45:
                _crate(r, q, 0, ("hay_block" if hv < 0.2 else P.slab("plank_dark")) if i == 0 else None)
            elif hv < 0.7:
                r.put(q, 0, "hay_block")
            else:
                r.put(q, 0, "decorated_pot")


def _sarcophagus(r, head, foot, lit=True):
    r.put(head, 0, P("tomb"))
    r.put(foot, 0, P("tomb"))
    r.put(head, 1, "skeleton_skull")
    if lit:
        r.put(foot, 1, _candle(("black", "gray", "white")[int(r.h(foot) * 3)], 1 + int(r.h(foot, 1) * 3)))


def _f_crypt(r):
    for c in r.S:   # flagstones
        r.w.put(c[0], r.f, c[1], _maze(c[0], r.f, c[1]))
    n = 0
    for c in r.wall_cells():
        face = _lane_dir(c)
        if face is None or r.tower(c) != face or _face_of(c)[1] % 4 != 1:
            continue
        foot = (c[0] - face[0], c[1] - face[1])
        if r.free(foot):
            _sarcophagus(r, c, foot)
            n += 1
    outer = r.wall_cells()
    if outer:
        r.chest(outer[len(outer) // 2])
    for c in sorted(r.S):   # a row of tombs down the middle, head to the wall
        face, a = _face_of(c)
        if face is None or _cheb(c) != r.R - 3 or a % 3 or not r.free(c):
            continue
        head = (c[0] + face[0], c[1] + face[1])
        if r.free(head):
            _sarcophagus(r, head, c, r.h(c) < 0.6)
    c = r.centre([c for c in r.S if r.free(c) and _cheb(c) >= 8])
    if c:
        if not r.spawner(c):   # a sarcophagus in the middle instead
            face = _lane_dir(c)
            if face:
                foot = (c[0] - face[0], c[1] - face[1])
                if r.free(foot):
                    _sarcophagus(r, c, foot)
    for c in r.perim():
        if r.free(c):
            hv = r.h(c)
            if hv < 0.2:
                r.put(c, 0, "skeleton_skull")
            elif hv < 0.35:
                r.put(c, 0, "bone_block")
        if len(r.walls(c)) >= 2:
            r.w.put(c[0], r.top - 1, c[1], "cobweb")
            r.w.put(c[0], r.top - 2, c[1], "cobweb")


def _f_ossuary(r):
    for c in r.S:
        r.w.put(c[0], r.f, c[1], _rubble(c[0], r.f, c[1]))
    for i, c in enumerate(r.perim()):
        if not r.free(c):
            continue
        if i % 2:
            r.put(c, 0, "bone_block")
            r.put(c, 1, "bone_block" if r.h(c) < 0.6 else "skeleton_skull")
        else:
            r.put(c, 0, P.slab("plank_dark", "top"))
            r.put(c, 1, "skeleton_skull")
            if r.h(c) < 0.5:
                r.put(c, 2, _candle("black", 1 + int(r.h(c, 1) * 2)))
    c = r.centre([c for c in r.S if r.free(c)])
    if c:
        if not r.spawner(c):
            r.put(c, 0, "bone_block")
            r.put(c, 1, "skeleton_skull")
    for c in r.S:
        if r.free(c) and r.h(c, 3) < 0.25:
            r.w.put(c[0], r.top - 1, c[1], "cobweb")


def _f_cellblock(r):
    """bars across the room two rows in from the outer wall, each cell with an open door in its bars, underbrick
    partitions between the cells, a jar of fireflies in most cells"""
    R = r.R
    lc = R - 2
    for c in sorted(r.S):
        L = _cheb(c)
        face, a = _face_of(c)
        if L == lc and c not in r.keep:
            if face is not None and a % 4 == 2:   # the cell door, standing open
                continue
            for dy in range(0, 2):
                r.put(c, dy, "iron_bars")
        elif L > lc and face is not None and a % 4 == 0 and c not in r.keep:
            for dy in range(0, r.top - r.y):
                r.put(c, dy, _inwall(c[0], r.y + dy, c[1]))
        elif L > lc and face is None and c not in r.keep:   # the corner cells: walled up
            for dy in range(0, r.top - r.y):
                r.put(c, dy, _inwall(c[0], r.y + dy, c[1]))
    cells = sorted(c for c in r.S if _cheb(c) > lc and c not in r.used and c not in r.keep)
    spawned = False
    back = [c for c in cells if _cheb(c) == R]
    if back:
        r.chest(back[len(back) // 3])
    for c in cells:   # what is left in the cells
        if c in r.used:
            continue
        hv = r.h(c)
        if not spawned and _cheb(c) == R and hv < 0.35:
            spawned = r.spawner(c)
            if spawned:
                continue
        if _cheb(c) == R and r.h(c, 7) < 0.4:
            r.put(c, 0, P("firefly_jar"))
        elif hv < 0.25:
            r.put(c, 0, "skeleton_skull")
        elif hv < 0.4:
            r.put(c, 0, "hay_block")
        elif hv < 0.55:
            r.put(c, 0, P.slab("plank_dark"))
        if r.h(c, 1) < 0.4:
            for yy in range(r.top - 3, r.top):
                r.w.put(c[0], yy, c[1], "iron_chain")
        elif r.h(c, 1) < 0.65:
            r.w.put(c[0], r.top - 1, c[1], "cobweb")
    if not spawned and cells:
        c = cells[len(cells) // 2]
        if c not in r.used:
            r.used.discard(c)
            r.w.put(c[0], r.y, c[1], "air")
            r.spawner(c)
    for c in r.S:
        if _cheb(c) <= lc:
            continue
        r.w.put(c[0], r.f, c[1], _rubble(c[0], r.f, c[1], 1))


def _f_guardroom(r):
    c = r.centre([c for c in r.S if r.free(c) and _cheb(c) >= 9])
    if c:
        face = _lane_dir(c)
        if face:
            tx, tz = (0, 1) if face[0] else (1, 0)
            for s in (-1, 0, 1):
                t = (c[0] + tx * s, c[1] + tz * s)
                if r.free(t):
                    r.put(t, 0, P.slab("table", "top"))
                    r.put(t, 1, ("skeleton_skull", _candle("white", 2), "lantern")[s + 1])
            for s in (-1, 1):
                ch = (c[0] + face[0] * s, c[1] + face[1] * s)
                if r.free(ch):
                    r.put(ch, 0, P.stair("table", FACE_OF[(face[0] * s, face[1] * s)]))
    _hearth(r, soul=True)
    outer = r.wall_cells()
    if outer:
        r.chest(outer[len(outer) // 3])
    for i, c in enumerate(r.wall_cells()):
        if i % 4 == 0:
            _crate(r, c, 0, "lantern" if r.h(c, 6) < 0.3 else None)
        elif i % 4 == 2:
            _banner(r.w, c[0], r.y + 2, c[1], "black_wool", FACE_OF[r.tower(c)])
            r.put(c, 0, "chipped_anvil" if r.h(c) < 0.3 else "grindstone")
    for c in r.corner_cells():
        r.w.put(c[0], r.top - 1, c[1], "cobweb")


def _f_ritual(r):
    pool = [c for c in r.S if r.free(c) and _cheb(c) >= 9]
    cc = r.centre(pool)
    if cc:
        for c in r.S:
            d = math.hypot(c[0] - cc[0], c[1] - cc[1])
            if 1.6 <= d <= 2.6 and c in r.S:
                r.w.put(c[0], r.f, c[1], P("rune_violet"))
            elif d < 1.6 and c in r.S and c != cc:
                if c not in r.keep:
                    r.w.put(c[0], r.y, c[1], "purple_carpet")
        r.put(cc, 0, P("rune_violet"))
        r.put(cc, 1, _candle("purple", 4))
        for a, b in ((2, 2), (-2, 2), (2, -2), (-2, -2)):
            c = (cc[0] + a, cc[1] + b)
            if r.free(c):
                r.put(c, 0, _candle(("purple", "black")[a > 0], 3))
    for c in r.corner_cells():   # braziers of soul fire
        r.w.put(c[0], r.f, c[1], "soul_soil")
        r.put(c, 0, "soul_fire")
    outer = r.wall_cells()
    if outer:
        r.chest(outer[len(outer) // 4])
        sp = outer[(3 * len(outer)) // 4]
        if r.free(sp):
            r.spawner(sp)
    for i, c in enumerate(r.wall_cells()):
        if i % 3 == 1:
            _banner(r.w, c[0], r.y + 2, c[1], ("purple_wool", "black_wool")[i % 2], FACE_OF[r.tower(c)])
        elif i % 3 == 2 and r.h(c) < 0.6:
            r.put(c, 0, _candle(("purple", "black")[i % 2], 1 + int(r.h(c, 1) * 4)))


def _f_foyer(r):
    for c in r.S:
        if abs(c[0] - C) <= 1 and c[1] > C:
            r.w.put(c[0], r.y, c[1], "red_carpet")
    outer = r.wall_cells()
    chest_done = False
    for i, c in enumerate(outer):
        if abs(c[0] - C) <= 3 and c[1] > C:
            continue
        if not chest_done and abs(c[0] - C) >= 6 and c[1] > C:
            r.chest(c)
            chest_done = True
        elif len(r.walls(c)) >= 2 or r.h(c) < 0.2:
            _crate(r, c, 0, P("firefly_jar") if r.h(c, 3) < 0.3 else None)
        elif i % 3 == 0:
            r.put(c, 0, P.stair("castle", FACE_OF[r.tower(c)]))   # stone benches along the wall
    for x in (C - 4, C + 4):
        c = (x, C + r.R)
        if c in r.S:
            r.put(c, 0, P("castle"))
            r.put(c, 1, "lantern")
            _banner(r.w, x, r.y + 2, C + r.R, "red_wool", "south")


def _repair(w, S, y, seeds, needs_on=(), needs_by=()):
    """clear furniture so every cell in needs_on is reached, and every cell in needs_by has a reached neighbour"""
    def free_at(c):
        n0, n1 = w.get(c[0], y, c[1]), w.get(c[0], y + 1, c[1])
        return (n0 in (None, "air", "cobweb") or "carpet" in n0) and (n1 in (None, "air", "cobweb") or n1.startswith("N:"))

    reach, todo = set(s for s in seeds if free_at(s)), [s for s in seeds if free_at(s)]
    while todo:
        c = todo.pop()
        for a, b in N4:
            n = (c[0] + a, c[1] + b)
            if n in S and n not in reach and free_at(n):
                reach.add(n)
                todo.append(n)
    if not reach:
        return reach

    def clear_to(start, goal_ok):
        prev_, todo, k = {start: None}, [start], 0
        end = None
        while k < len(todo):
            c = todo[k]
            k += 1
            if goal_ok(c):
                end = c
                break
            for a, b in N4:
                n = (c[0] + a, c[1] + b)
                if n in S and n not in prev_:
                    prev_[n] = c
                    todo.append(n)
        c = end
        while c is not None:
            if c != start or start in needs_on:
                if not free_at(c):
                    for y2 in (y, y + 1, y + 2):
                        if y2 > y and w.get(c[0], y2, c[1]).startswith("N:"):
                            continue
                        w.put(c[0], y2, c[1], "air")
                        w._items.pop((c[0], y2, c[1]), None)
                if c not in reach:
                    reach.add(c)
                    # anything free next to a newly opened cell is reached too
                    todo2 = [c]
                    while todo2:
                        q = todo2.pop()
                        for a, b in N4:
                            n = (q[0] + a, q[1] + b)
                            if n in S and n not in reach and free_at(n):
                                reach.add(n)
                                todo2.append(n)
            c = prev_[c]
    for c in needs_on:
        if c in S and c not in reach:
            clear_to(c, lambda q: q in reach)
    for c in needs_by:
        if not any((c[0] + a, c[1] + b) in reach for a, b in N4):
            clear_to(c, lambda q: q in reach)
    return reach


def _cross_walls(k, R, avoid_cells, seed, front):
    """the walls splitting a storey's ring into rooms, railing to tower wall, each with a door:
    -> [(wall cells, door cell, the two cells either side of the door)]"""
    rng = np.random.default_rng(seed)
    if front:   # the foyer storey: the south half is the foyer, the rest two rooms
        specs = [((-1, 0), 4), ((1, 0), 4), ((0, -1), int(rng.integers(-3, 4)))]
    else:
        n = 3 + int(rng.random() < 0.6)
        first = int(rng.integers(4))
        if n == 4:
            fs = [FACES[(first + i) % 4] for i in range(4)]
        else:
            fs = [FACES[(first + i) % 4] for i in (0, 1, 3)] if rng.random() < 0.5 else \
                 [FACES[(first + i) % 4] for i in (0, 2, 3)]
        specs = [(f, int(rng.integers(-4, 5))) for f in fs]
    out = []
    for face, a in specs:
        jog = int(rng.choice((-1, 0, 0, 1)))
        jl = int(rng.integers(8, R))
        for _ in range(12):
            cells = _cross_cells(face, a, jl, jog, R)
            if not any(max(abs(c[0] - t[0]), abs(c[1] - t[1])) <= 1 for c in cells for t in avoid_cells):
                break
            a = a + 2 if a < 2 else a - 6
        # the door: a lane clear of the jog, both sides open
        lanes = [L for L in range(7, R) if abs(L - jl) > 1 or not jog]
        Ld = lanes[int(rng.integers(len(lanes)))]
        ad = a + (jog if (jog and Ld >= jl) else 0)
        door = _face_cell(face, Ld, ad)
        sides = (_face_cell(face, Ld, ad - 1), _face_cell(face, Ld, ad + 1))
        out.append((cells, door, sides))
    return out


def _cross_cells(face, a, jl, jog, R):
    cells = []
    for L in range(6, R + 1):
        cells.append(_face_cell(face, L, a + (jog if L >= jl else 0)))
    if jog:
        cells.append(_face_cell(face, jl, a))
    return cells


def interior_rooms(w, M, yf, avoid=None, seed=0):
    """Lived-in rooms (picked in round twilight-lichtower-r2). The core helix stays. Round it, each storey is
    split by stone walls into three or four large rooms that run from the stair-well railing to the tower wall,
    each a different size and shape, linked to each other by doors. Each storey has one theme (prison cells,
    crypt, stores, alchemy, quarters, library, the Lich's study, the ritual room). Some rooms open onto the
    stair well; the private ones (bedchambers, the study, stores) are screened off from it and reached through
    the rooms beside them. They are dressed to be lived in: beds, desks, lecterns and candles, prison bars and
    chains, sarcophagi and skulls, a rune circle. Two or three loot chests a storey and a mob spawner on the
    prison, crypt and ritual storeys. The side rooms open off the rooms against the tower wall."""
    from scipy import ndimage
    dx, dz, cheb, inside, floors = _setup(w, M, yf, avoid)
    rooms = getattr(w, "_rooms", [])
    _core_stairs(w, yf, floors, inside, cheb, dx, dz)
    stand = [G + 2] + floors
    tops = floors + [yf]
    R = M - 1
    themes = STOREYS.get(seed, STOREYS[5])
    w._spawn_left = SPAWNERS_MAX
    w._roomlog = []
    w._chests = {}
    landing = [(C + a, C + 6) for a in range(-2, 3)]
    for k, f in enumerate(stand):
        y0, top = f + 1, tops[k]
        w._spawn_storey = False
        if k == 0:
            theme = "foyer"
        else:
            n = len(stand) - 1
            theme = themes[round((k - 1) * (len(themes) - 1) / max(n - 1, 1))]
        tdoors = [r["tdoor"] for r in rooms if r["y0"] == f]
        front = k == 0
        avoid_cells = tdoors + landing + ([(C + a, C + R) for a in range(-2, 3)] if front else [])
        cross, cdoors = set(), []
        for cells, door, sides in _cross_walls(k, R, avoid_cells, seed * 131 + k * 17, front):
            cross |= {c for c in cells if inside[c]}
            cdoors.append((door, sides))
        cdoors = [(d, s) for d, s in cdoors if d in cross and all(inside[q] and q not in cross for q in s)]
        band = inside & (cheb >= 6) & (cheb <= R)
        for c in cross:
            band[c] = False
        lab, nlab = ndimage.label(band)
        comps = []
        for i in range(1, nlab + 1):
            cells = {(int(x), int(z)) for x, z in np.argwhere(lab == i)}
            ang = math.atan2(sum(c[0] for c in cells) / len(cells) - C, sum(c[1] for c in cells) / len(cells) - C)
            comps.append((ang, cells))
        comps.sort(key=lambda t: t[0])
        kinds_list = STOREY_ROOMS[theme]
        # the cross walls go up, with their doors
        for c in cross:
            for y in range(y0, top):
                w.put(c[0], y, c[1], _inwall(c[0], y, c[1]))
        for d, _ in cdoors:
            w.put(d[0], y0, d[1], "air")
            w.put(d[0], y0 + 1, d[1], "air")
            w.put(d[0], y0 + 2, d[1], P("lintel"))
        objs = []
        j = 0
        for idx, (ang, comp) in enumerate(comps):
            has_t = [t for t in tdoors if t in comp]
            land = [c for c in landing if c in comp]
            if front and (C, C + R) in comp:
                kind = "foyer"
            else:
                kind = kinds_list[j % len(kinds_list)]
                j += 1
                if kind == "cellblock" and has_t:
                    kind = "guardroom"
                if len(comp) < 30 and kind in ("library", "dining", "cellblock", "ritual"):
                    kind = "store"
            screened = kind in SCREENED_KINDS
            S = set(comp)
            keep = set()
            if screened:   # a wall along the railing, with an arch where the stair lands
                arch = {c for c in land if abs(c[0] - C) <= 1}
                stone = kind in STONE_KINDS
                for c in sorted(comp):
                    if _cheb(c) != 6:
                        continue
                    if c in arch:
                        w.put(c[0], y0 + 2, c[1], P("lintel") if stone else P("beam"))
                        continue
                    S.discard(c)
                    face, a = _face_of(c)
                    post = face is None or a % 3 == 0
                    for y in range(y0, top):
                        if stone:
                            nm = _inwall(c[0], y, c[1], 1)
                        elif post or y == top - 1 or y == y0 + 2:
                            nm = P("beam")
                        else:
                            nm = P("plank_oak")
                        w.put(c[0], y, c[1], nm)
                keep |= arch
            else:
                keep |= {c for c in S if _cheb(c) == 6}
            dside = [q for d, s in cdoors for q in s if q in S]
            for q in dside:   # a step clear either side of every door
                keep.add(q)
                for a, b in N4:
                    n_ = (q[0] + a, q[1] + b)
                    if n_ in S and n_ not in cross and _cheb(n_) == _cheb(q):
                        keep.add(n_)
            for t in has_t:
                face, _ = _face_of(t)
                keep.add(t)
                if face:
                    keep.add((t[0] - face[0], t[1] - face[1]))
            if kind == "foyer":
                keep |= {c for c in S if abs(c[0] - C) <= 2 and c[1] > C}
            seeds = [c for c in land if c in S] or dside[:1] or sorted(c for c in S if _cheb(c) == 6)[:1]
            needs = [q for q in dside if q not in seeds] + list(has_t)
            r = _Room(w, S, kind, f, top, keep, set(), inside, R, seed * 97 + k * 13 + idx, screened)
            objs.append((r, seeds, needs))
        for r, seeds, needs in objs:
            fl = ROOM_FLOOR.get(r.kind)
            for c in r.S if fl else ():
                w.put(c[0], f, c[1], _floor_block(fl, c[0], f, c[1]))
        for r, seeds, needs in objs:
            if r.S:
                _furnish(r)
        for r, seeds, needs in objs:
            if not r.S:
                continue
            loot = [(x, z) for (x, yy, z), it in w._items.items()
                    if yy == y0 and (x, z) in r.S and it[0] in ("chest", "barrel") and it[1]]
            reach = _repair(w, r.S, y0, seeds, needs_on=needs, needs_by=loot)
            _dress(r, reach)
            pt = r.centre([c for c in reach if _air(w, c[0], y0, c[1]) or "carpet" in w.get(c[0], y0, c[1])]) \
                if reach else None
            if pt:
                w._points.append((f"r{k}_{r.kind}", pt[0], f + 1, pt[1]))
            w._roomlog.append({"storey": k, "theme": theme, "kind": r.kind, "cells": sorted(r.S), "f": f, "top": top,
                               "seeds": seeds, "walled": r.walled})
        w._points.append(("entrance" if k == 0 else f"storey_{k}", C, f + 1, C + 6 if k else C + M - 2))
    for i, r in enumerate(rooms):
        _furnish_side(w, r, ("reading", "sleeping", "store", "shrine")[(i + seed) % 4], i)
        w._points.append((f"room_{i}", r["cx"], r["y0"] + 1, r["cz"]))
    _finish(w, M, yf, lanterns=False)


def _dress(r, reach):
    """carpets, beams, lights, broken wall tops and rubble once the furniture is in"""
    w, y, f, top = r.w, r.y, r.f, r.top
    timber = r.kind not in STONE_KINDS
    if timber:   # ceiling beams across the room
        for c in r.S:
            face, a = _face_of(c)
            if face is not None and a % 4 == 2 and _air(w, c[0], top - 1, c[1]):
                w.put(c[0], top - 1, c[1], P("beam"))
    carpet = ROOM_CARPET.get(r.kind)
    if carpet and r.kind != "ritual":   # a rug with a border, clear of the walls
        dist, ring, d = {}, [c for c in r.S if r.walls(c)], 1
        while ring:
            for c in ring:
                dist[c] = d
            d += 1
            ring = list({(c[0] + a, c[1] + b) for c in ring for a, b in N4} & r.S - set(dist))
        border = RUG_BORDER.get(r.kind, "black_carpet")
        for c, d in dist.items():
            if d >= 2 and _air(w, c[0], y, c[1]) and w.get(c[0], f, c[1]) not in ("air", "soul_soil"):
                w.put(c[0], y, c[1], border if d == 2 else carpet)
    # lights
    soul = r.kind in SOUL_KINDS
    n = 1 + len(r.S) // 28
    pool = sorted((c for c in r.S if not r.walls(c)), key=lambda c: r.h(c, 7))
    for c in pool[:n]:
        _hang(w, c[0], c[1], top, "soul_lantern" if soul else "lantern", chain=1 + int(r.h(c, 8) * 2))
    if not timber:   # broken wall tops and rubble along the walls
        for c in r.perim():
            for a, b in r.walls(c):
                n_ = (c[0] + a, c[1] + b)
                if _cheb(n_) > r.R or not r.inside[n_]:
                    continue
                hv = sc.bk.hsh(n_[0], top, n_[1], r.seed)
                if hv < 0.25 and w.get(n_[0], top - 1, n_[1]) not in ("air",):
                    w.put(n_[0], top - 1, n_[1], P.stair("castle", FACE_OF[(a, b)], "top"))
                elif hv < 0.35:
                    w.put(n_[0], top - 1, n_[1], "air")
            if c in r.keep or not _air(w, c[0], y, c[1]) or c not in reach:
                continue
            if r.h(c, 9) < 0.18:
                w.put(c[0], y, c[1], ("L:cobblestone:bottom", "L:mossy_cobblestone:bottom")[int(r.h(c, 10) * 2)])
            elif r.h(c, 9) < 0.28:
                w.put(c[0], top - 1, c[1], "cobweb")


def _furnish_side(w, r, theme, idx):
    """a side room off the tower: a reading nook, a sleeping cell, a store or a shrine, each with a loot chest
    against the back wall"""
    cx, cz, h, y0, hh = r["cx"], r["cz"], r["h"], r["y0"], r["hh"]
    tx, tz = r["to"]
    y = y0 + 1
    R = h - 1
    door = (cx + tx * R, cz + tz * R)
    back = (cx - tx * R, cz - tz * R)
    for yy in range(y0 + 1, y0 + hh):   # the lantern hangs higher, out of the way
        w.put(cx, yy, cz, "air")
    w.put(cx, y0 + 3, cz, "soul_lantern" if theme == "shrine" else P("light"))
    for yy in range(y0 + 4, y0 + hh):
        w.put(cx, yy, cz, "chain_link")
    facing_back = FACE_OF[(tx, tz)]
    loot = {"reading": TL, "sleeping": TR_, "store": TJ, "shrine": TE}[theme]
    wood = {"reading": "canopy", "sleeping": "twilight_oak", "store": "dark", "shrine": "dark"}[theme]
    _item(w, back[0], y, back[1], "chest", ("chest", loot, facing_back, wood))
    ring = [(cx + ox, cz + oz) for ox, oz in ring_cells(R)] if R > 0 else []
    bed_done = False
    for (x, z) in ring:
        if max(abs(x - door[0]), abs(z - door[1])) <= 1 or (x, y, z) in w._items:
            continue
        ox, oz = x - cx, z - cz
        (nx, nz), along = _wall_side(ox, oz, R)
        facing = FACE_OF[(nx, nz)]
        hv = sc.bk.hsh(x, y0, z, idx + 3)
        corner = abs(ox) == R and abs(oz) == R
        if theme == "reading":
            if not corner and hv < 0.15 and R > 1:
                _item(w, x, y, z, "lectern", ("lectern", facing))
            else:
                w.put(x, y, z, P("shelf"))
                w.put(x, y + 1, z, P("shelf"))
                if hv > 0.75:
                    w.put(x, y + 2, z, _candle("white", 1 + int(hv * 10) % 3))
        elif theme == "sleeping":
            if not bed_done and not corner and R >= 2:
                # head against the wall, foot one in
                hx, hz = x, z
                fx_, fz_ = x + nx, z + nz
                if (fx_, y, fz_) not in w._items and max(abs(fx_ - door[0]), abs(fz_ - door[1])) > 1 and \
                        not (BED_TILES and any((p - BED_TILES[i]) // BED_TILES[2 + i] != (q - BED_TILES[i]) // BED_TILES[2 + i]
                                               for i, (p, q) in enumerate(((hx, fx_), (hz, fz_))))):
                    fc = FACE_OF[(-nx, -nz)]
                    _item(w, fx_, y, fz_, "red_bed", ("bed", "minecraft:red_bed", fc, "foot"))
                    _item(w, hx, y, hz, "red_bed", ("bed", "minecraft:red_bed", fc, "head"))
                    bed_done = True
                    continue
            if corner:
                w.put(x, y, z, P("crate"))
                w.put(x, y + 1, z, P("firefly_jar") if hv < 0.5 else _candle("white", 1))
        elif theme == "store":
            if hv > 0.6 and not corner:
                continue
            w.put(x, y, z, P("crate"))
            if hv < 0.3:
                w.put(x, y + 1, z, P("crate"))
            elif hv < 0.45:
                w.put(x, y + 1, z, P("mason_jar"))
        elif theme == "shrine":
            if corner:
                w.put(x, y, z, P("tomb"))
                w.put(x, y + 1, z, "skeleton_skull")
            elif hv < 0.4:
                w.put(x, y, z, _candle(("purple", "black")[int(hv * 10) % 2], 1 + int(hv * 10) % 4))
        if corner and theme in ("store", "shrine"):
            for yy in (y0 + hh - 2, y0 + hh - 1):
                w.put(x, yy, z, "cobweb")


def interior_ruin(w, M, yf, avoid=None, seed=0):
    """Option 3, haunted ruin. The core layout, gone to ruin: floors broken through in holes (never across the
    walkway, a door lane or the way to a chest), steps missing from the outer lane of the stair (the inner lane
    stays whole, so the climb needs no jumps), broken railings, rotten and mossy floors, vines down the walls,
    cobwebs, soul fire, rubble under the holes."""
    ctx = {}
    interior_core(w, M, yf, avoid, seed, ctx=ctx)
    dx, dz, cheb, inside = ctx["dx"], ctx["dz"], ctx["cheb"], ctx["inside"]
    stand, tops = ctx["stand"], ctx["tops"]
    hs = sc.bk.hsh
    rng = np.random.default_rng(seed + 23)
    rooms = getattr(w, "_rooms", [])
    floor_ids = {w.mi.get("birch_planks")}

    def passable(n):
        return n in (None, "air", "cobweb") or "carpet" in n or "vine" in n or n.startswith("N:") or "fire" in n

    def walkable(x, z, f):
        return collision_top(w.get(x, f, z)) == 1.0 and passable(w.get(x, f + 1, z)) and passable(w.get(x, f + 2, z))

    def flood(f):
        todo = [(int(x), int(z)) for x, z in np.argwhere(inside & (cheb == 6)) if walkable(int(x), int(z), f)]
        seen = set(todo)
        while todo:
            x, z = todo.pop()
            for a, b in N4:
                n = (x + a, z + b)
                if n not in seen and inside[n] and cheb[n] >= 5 and walkable(n[0], n[1], f):
                    seen.add(n)
                    todo.append(n)
        return seen

    holes = {}
    for k in range(1, len(stand)):
        f = stand[k]
        need = []
        for (x, y, z), it in w._items.items():
            if y in (f + 1, f + 2) and inside[x, z]:
                nb = [(x + a, z + b) for a, b in N4 if inside[x + a, z + b] and walkable(x + a, z + b, f)]
                if nb:
                    need.append(nb)
        need += [[t] for t in (r["tdoor"] for r in rooms if r["y0"] == f)]
        cand = [(int(x), int(z)) for x, z in np.argwhere(inside & (cheb >= 7))
                if w.W[x, f, z] in floor_ids and _air(w, x, f + 1, z) and _air(w, x, f - 1, z)]
        cset = set(cand)
        holes[k] = []
        for _ in range(9):
            if not cand:
                break
            bx, bz = cand[int(rng.integers(len(cand)))]
            r = 1.8 + rng.random() * 2.2
            blob = [c for c in cset if (c[0] - bx) ** 2 + (c[1] - bz) ** 2 < (r * (0.75 + 0.5 * hs(c[0], f, c[1], seed))) ** 2]
            old = [(c, w.get(c[0], f, c[1])) for c in blob]
            for c in blob:
                w.put(c[0], f, c[1], "air")
            reach = flood(f)
            if all(any(n in reach for n in nb) for nb in need):
                holes[k] += blob
                cset -= set(blob)
            else:
                for c, n in old:
                    w.put(c[0], f, c[1], n)
        # rubble on the storey below
        fb = stand[k - 1]
        for x, z in holes[k]:
            if _air(w, x, fb + 1, z) and w.get(x, fb, z) != "air" and hs(x, fb, z, seed + 5) < 0.55:
                w.put(x, fb + 1, z, ("L:cobblestone:bottom", "L:mossy_cobblestone:bottom", "gravel")[int(hs(x, fb, z, 9) * 2.4)])
    # missing steps: only the outer lane of the helix loses steps
    for r, lap, i, x, y, z in ctx["steps"]:
        if r == 4 and 3 <= i <= 27 and hs(x, y, z, seed + 7) < 0.3:
            w.put(x, y, z, "air")
    # cracked newel, broken railings, rotten floors, moss, cobwebs, vines, soul fire
    for y in range(G + 3, yf):
        w.layer(y, (cheb <= 2) & ~((np.abs(dx) == 2) & (np.abs(dz) == 2)), P("wall_cracked"))
    rot = (("birch_planks", 0.58), ("oak_planks", 0.14), ("moss_block", 0.12), ("coarse_dirt", 0.08), ("gravel", 0.08))
    for k, f in enumerate(stand):
        y = f + 1
        top = tops[k]
        if k:
            fl = inside & np.isin(w.W[:, f, :], list(floor_ids))
            w.layer(f, fl, rot)
            for x, z in np.argwhere(inside & (cheb == 5)):
                if "bars" in w.get(x, y, z) and hs(x, y, z, seed + 3) < 0.35:
                    w.put(x, y, z, "air")
        for x, z in np.argwhere(inside & (cheb >= 6)):
            x, z = int(x), int(z)
            hv = hs(x, f, z, seed + 1)
            if hv < 0.16 and _air(w, x, top - 1, z):
                w.put(x, top - 1, z, "cobweb")
                if hv < 0.06 and _air(w, x, top - 2, z):
                    w.put(x, top - 2, z, "cobweb")
            if hv > 0.9 and _air(w, x, y, z) and collision_top(w.get(x, f, z)) == 1.0:
                w.put(x, y, z, "moss_carpet")
            if 0.86 < hv <= 0.875 and cheb[x, z] >= 8 and _air(w, x, y, z) and collision_top(w.get(x, f, z)) == 1.0 \
                    and not any(it for (ix, iy, iz), it in w._items.items() if abs(ix - x) + abs(iz - z) <= 1 and iy in (y, y + 1)):
                w.put(x, f, z, "soul_soil")
                w.put(x, y, z, "soul_fire")
        for x, z in np.argwhere(inside & (cheb == M - 1)):
            x, z = int(x), int(z)
            hv = hs(x, f, z, seed + 2)
            if hv < 0.4:
                (nx, nz), _ = _wall_side(x - C, z - C, M - 1)
                side = FACE_OF[(-nx, -nz)]
                yy = top - 1
                for _ in range(2 + int(hs(x, f, z, seed + 4) * 6)):
                    back = w.get(x - nx, yy, z - nz) or "air"   # a vine needs solid wall behind it, not a door or window
                    if not _air(w, x, yy, z) or yy <= f or collision_top(back) != 1.0 or "glass" in back \
                            or "window" in back:
                        break
                    w.put(x, yy, z, f"P:vine:{side}")
                    yy -= 1
            if abs(x - C) == M - 1 and abs(z - C) == M - 1:
                for yy in (y, y + 1):
                    if _air(w, x, yy, z):
                        w.put(x, yy, z, "cobweb")
    # half the lanterns gutter to soul light
    sub = w.W[C - M:C + M + 1, G + 3:yf, C - M:C + M + 1]
    lid = w.mi.get("lantern")
    if lid is not None:
        hit = np.argwhere(sub == lid)
        sl = w.m("soul_lantern")
        for x, y, z in hit[rng.random(len(hit)) < 0.55]:
            sub[x, y, z] = sl


def interior_tf(w, M, yf, avoid=None, seed=0):
    """Option 4, Twilight Forest's own Lich Tower inside, as close as the new outside allows. No storeys: an open
    shaft with two interleaved stair spirals three wide hugging the walls (canopy and twilight oak, half a block up
    per step, half a lap apart), banisters on their inner edge, four freestanding bold pillars, spawner bridges
    across the shaft where the spirals pass each other, shelves, banners and chests on brick ledges along the
    spirals, and narrow plank ledges along the wall from each side room's door to the nearest spiral."""
    dx, dz, cheb, inside, floors = _setup(w, M, yf, avoid)
    rooms = getattr(w, "_rooms", [])
    R = M - 1
    lap = 36
    base = G + 3
    w.layer(G + 2, inside, P("floor"))
    surf = {}
    slot = []
    for p0, full, slab in ((0.0, P("bridge"), P.slab("bridge")), (0.5, "oak_planks", "L:oak:bottom")):
        for c in (R - 3, R - 2, R - 1):
            ring = ring_cells(c)
            n = len(ring)
            for i, (ox, oz) in enumerate(ring):
                x, z = C + ox, C + oz
                if not inside[x, z]:
                    continue
                t0 = (i / n - p0) % 1.0
                for L in range(4):
                    h = base + lap * (t0 + L)
                    if h > yf + 1 + 1e-6:
                        break
                    q = round(h * 2) / 2
                    if q == int(q):
                        w.put(x, int(q) - 1, z, full)
                    else:
                        w.put(x, int(q), z, slab)
                    surf.setdefault((x, z), []).append(q)
                    if yf - 1.8 < q < yf + 0.5:
                        slot.append((x, z))
    for x, z in slot:
        w.put(x, yf, z, "air")
    # banisters on the inner edge
    for ox, oz in ring_cells(R - 4):
        x, z = C + ox, C + oz
        o = (x + (abs(ox) == R - 4) * int(np.sign(ox)), z + (abs(oz) == R - 4) * int(np.sign(oz)))
        for q in surf.get(o, []):
            if q >= base + 1 and _air(w, x, int(q), z):
                w.put(x, int(q), z, "dark_oak_fence")
    # four freestanding bold pillars
    for sx in (-1, 1):
        for sz in (-1, 1):
            box(w, C + sx * 6, C + sx * 6, G + 3, yf - 1, C + sz * 6, C + sz * 6, P("pillar"))
    # spawner bridges where the spirals pass each other across the shaft
    for h, ew in ((G + 21, False), (G + 30, True), (G + 48, True), (G + 57, False)):
        if h > yf - 6:
            continue
        for a_ in range(-(R - 4), R - 3):
            for p in (-1, 0, 1):
                x, z = (C + a_, C + p) if ew else (C + p, C + a_)
                w.put(x, h - 1, z, P("bridge"))
                for y in (h, h + 1):
                    w.put(x, y, z, "air")
            if abs(a_) < R - 4:
                for p in (-2, 2):
                    x, z = (C + a_, C + p) if ew else (C + p, C + a_)
                    w.put(x, h, z, "dark_oak_fence")
        for p in (-2, 2):   # the arch over the spawner
            x, z = (C, C + p) if ew else (C + p, C)
            box(w, x, x, h, h + 3, z, z, "dark_oak_fence")
        for p in range(-2, 3):
            x, z = (C, C + p) if ew else (C + p, C)
            w.put(x, h + 4, z, P.slab("bridge"))
        _item(w, C, h, C, "spawner", ("spawner", None))
        for y in (h + 1, h + 2, h + 3):
            w.put(C, y, C, "iron_chain")
        for y in range(h - 5, h - 1):
            w.put(C + (2 if ew else 0), y, C + (0 if ew else 2), "iron_chain")
        w.put(C + (2 if ew else 0), h - 6, C + (0 if ew else 2), "soul_lantern")
        w._points.append((f"bridge_{h - G}", C + 4 if ew else C, h, C if ew else C + 4))
    # ledges along the wall from each side room's door to the nearest spiral
    ring12 = ring_cells(R)
    idx = {(C + ox, C + oz): i for i, (ox, oz) in enumerate(ring12)}
    used = set()
    tcells = []

    def inward(x, z):
        ox, oz = x - C, z - C
        if abs(ox) == R and abs(oz) == R:
            return None
        return (x - int(np.sign(ox)), z) if abs(ox) == R else (x, z - int(np.sign(oz)))
    for r in rooms:
        t, y0 = r["tdoor"], r["y0"]
        tcells.append(t)
        if t not in idx:
            continue
        it = idx[t]
        best = None
        for j in range(0, len(ring12) // 2):
            for sg in ((1, -1) if j else (1,)):
                i = (it + sg * j) % len(ring12)
                x, z = C + ring12[i][0], C + ring12[i][1]
                if not inside[x, z]:
                    continue
                nb = inward(x, z)
                if nb and any(abs(s - (y0 + 1)) <= 0.5 for s in surf.get(nb, [])):
                    best = (sg, j)
                    break
            if best:
                break
        if best is None:
            continue
        sg, j = best
        for jj in range(j + 1):
            x, z = C + ring12[(it + sg * jj) % len(ring12)][0], C + ring12[(it + sg * jj) % len(ring12)][1]
            w.put(x, y0, z, P.slab("bridge", "top"))
            if _air(w, x, y0 - 1, z):
                w.put(x, y0 - 1, z, P.slab("trim", "top"))
            for y in (y0 + 1, y0 + 2):
                w.put(x, y, z, "air")
            used.add((x, z))
    # shelves, banners, chests and barrels on brick ledges along the spirals
    loots = ("twilightforest:chests/tower_library", "twilightforest:chests/tower_room",
             "twilightforest:chests/tower_potion", "twilightforest:chests/tower_jars")
    nchest = 0
    for (x, z), qs in sorted(surf.items()):
        ox, oz = x - C, z - C
        if max(abs(ox), abs(oz)) != R - 1 or (abs(ox) == R - 1 and abs(oz) == R - 1):
            continue
        o = (x + int(np.sign(ox)), z) if abs(ox) == R - 1 else (x, z + int(np.sign(oz)))
        if not inside[o] or o in used or any(max(abs(o[0] - a), abs(o[1] - b)) <= 1 for a, b in tcells):
            continue
        face = (int(np.sign(ox)), 0) if abs(ox) == R - 1 else (0, int(np.sign(oz)))
        side, facing = FACE_OF[face], FACE_OF[(-face[0], -face[1])]
        along = _along(o[0], o[1], face)
        for q in qs:
            y = int(math.ceil(q))
            if y < G + 4 or y > yf - 4:
                continue
            grp = sc.bk.hsh((along + 40) // 4, y // 6, face[0] * 3 + face[1], seed)
            hv = sc.bk.hsh(o[0], y, o[1], seed + 1)
            if hv < 0.07:
                w.put(o[0], y - 1, o[1], P("accent"))
                _item(w, o[0], y, o[1], "chest", ("chest", loots[nchest % 4], facing))
                nchest += 1
            elif grp < 0.4:
                w.put(o[0], y - 1, o[1], sc.one(P("wall"), o[0], y - 1, o[1]))
                w.put(o[0], y, o[1], P("shelf"))
                w.put(o[0], y + 1, o[1], P("shelf"))
                if hv > 0.85:
                    w.put(o[0], y + 2, o[1], "lantern")
            elif grp < 0.55:
                w.put(o[0], y - 1, o[1], sc.one(P("wall"), o[0], y - 1, o[1]))
                _item(w, o[0], y, o[1], "barrel", ("barrel", None, "up"))
            elif grp < 0.8 and along % 3 == 0:
                _banner(w, o[0], y + 1, o[1], ("purple_wool", "black_wool")[int(hv * 2)], side)
    # corner landings: a chiseled block and a lantern at each turn of the spirals
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = C + sx * R, C + sz * R
            for q in surf.get((C + sx * (R - 1), C + sz * (R - 1)), []):
                y = int(math.ceil(q))
                if inside[x, z] and (x, z) not in used and _air(w, x, y, z):
                    w.put(x, y - 1, z, P("accent"))
                    w.put(x, y, z, "lantern")
    # the foyer: red carpet from the door to the middle, lamp posts, the foyer chest
    for x, z in np.argwhere(inside & (np.abs(dx) <= 1) & (dz >= 0)):
        if _air(w, x, G + 3, z):
            w.put(x, G + 3, z, "red_carpet")
    for x, z in np.argwhere(inside & (cheb <= 2)):
        if _air(w, x, G + 3, z):
            w.put(x, G + 3, z, "red_carpet")
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = C + sx * 3, C + sz * 3
            w.put(x, G + 3, z, P("trim"))
            w.put(x, G + 4, z, "W:polished_andesite")
            w.put(x, G + 5, z, "lantern")
    _item(w, C - 7, G + 3, C + R, "chest", ("chest", "twilightforest:chests/tower_foyer", "north"))
    for x in (C - 8, C + 7, C + 8):
        _item(w, x, G + 3, C + R, "barrel", ("barrel", None, "up"))
    # walk points up both spirals
    for nm, p0 in (("a", 0.0), ("b", 0.5)):
        ring = ring_cells(R - 2)
        for t in (0.5, 1.0, 1.5):
            ox, oz = ring[int(round(((p0 + t) % 1.0) * len(ring))) % len(ring)]
            x, z = C + ox, C + oz
            qs = surf.get((x, z), [])
            if qs:
                q = min(qs, key=lambda s: abs(s - (base + lap * t)))
                w._points.append((f"spiral_{nm}_{t}", x, q, z))
    w._points.append(("entrance", C, G + 3, C + M - 2))
    for i, r in enumerate(rooms):
        furnish_room(w, r, ("library", "potion", "store", "spawner")[(i + seed) % 4], i)
        w._points.append((f"room_{i}", r["cx"], r["y0"] + 1, r["cz"]))
    _finish(w, M, yf)


INTERIORS = {"core": interior_core, "atrium": interior_atrium, "rooms": interior_rooms, "ruin": interior_ruin,
             "tf": interior_tf}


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
    w._rooms = []
    for face, along, h, y0, hh, kind in rooms:
        attach(w, M, face, along, h, snap(y0), hh, kind)
    # an outrigger room on canopy bridges, like the original's, with a door from the tower out onto the bridge
    ox, oz, oy = C + M + 20, C - 12, G + 32
    side_room(w, ox, oz, 4, oy, 8, "pointed")
    for y in range(G + 1, oy - 6):
        w.put(ox, y, oz, P("bridge_post"))
    bridge(w, (C + M + 1, oz), (ox - 5, oz), oy)
    sc.hollow(w, C + M, C + M, oy + 1, oy + 2, oz, oz)
    sc.hollow(w, ox - 4, ox - 4, oy + 1, oy + 2, oz, oz)
    w._rooms.append({"cx": ox, "cz": oz, "h": 4, "y0": oy, "hh": 8, "to": (-1, 0), "tdoor": (C + M - 1, oz)})
    yf = top_body + 1
    top = boss_hall(w, H, yf, 11, M, kind="pointed", alcoves="daises")
    interior(w, M, yf, seed=5)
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
    w._rooms = []
    for face, along, h, y0, hh, kind in rooms:
        attach(w, M, face, along, h, snap(y0), hh, kind)
    yf = top_body + 1
    top = boss_hall(w, H, yf, 11, M, kind="pyramid", alcoves="daises")
    # turrets poke up through the hall corners: re-draw their tops over the hall walls
    for sx in (-1, 1):
        for sz in (-1, 1):
            tx, tz = C + sx * (H - 1), C + sz * (H - 1)
            square_tower(w, tx, tz, 3, yf + 1, yf + 15, bands=16)
            roof(w, tx, tz, 3, yf + 16, "pointed")
    turrets = np.zeros_like(w.XX, bool)
    for sx in (-1, 1):
        for sz in (-1, 1):
            turrets |= sqm(w, C + sx * (M + 1), C + sz * (M + 1), 3)
    interior(w, M, yf, avoid=turrets, seed=7)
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
    w._rooms = []
    for y0, h, kind in ((G + 24, 3, "pointed"), (snap(G + 42), 4, "curved")):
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
    interior(w, M, yf, seed=9)
    w.forest(70, avoid=sqm(w, C, C, R + 8) | w.rect(C - 10, C + 10, C, C + R + 40))
    return w, cams(M, H, yf, 12, top, R)


BUILDS = {"O": build_O, "A": build_A, "B": build_B, "C": build_C}


# ------------------------------------------------------------------ walk check (offline twin of the game self-test)
def collision_top(name):
    """height of a block's collision box top (None: walk through it). Works on drawn and exported names."""
    if name is None or name in ("air", "cobweb", "@air") or "fire" in name or "vine" in name \
            or name.startswith("N:") or "wall_banner" in name:
        return None
    if name.startswith("L:"):
        return 0.5 if name.endswith(":bottom") else 1.0
    if "candle" in name:
        return 0.4
    if "carpet" in name:
        return 0.0625
    if "skull" in name or name.endswith("_bed"):
        return 0.5 if "skull" in name else 0.5625
    if name.startswith("W:") or "fence" in name or "bars" in name:
        return 1.5
    return 1.0


def walk(names, start, rise=0.6, drop=3.5):
    """breadth-first walk over standing spots. names(x, y, z) -> block name or None. Returns {(x, z): [feet...]}"""
    def top(x, y, z):
        return collision_top(names(x, y, z))

    def feet(x, y, z):
        c = top(x, y, z)
        if c is not None and c <= 0.5:
            f = y + c
        elif c is None and top(x, y - 1, z) == 1.0:
            f = y
        else:
            return None
        for yy in range(y + 1 if c is not None else y + 1, int(f + 1.8) + 1):
            if top(x, yy, z) is not None:
                return None
        return f
    sx, sy, sz = start
    f0 = feet(sx, sy, sz)
    if f0 is None:
        raise SystemExit(f"no standing spot at the start {start}")
    seen = {(sx, sz, f0)}
    todo = [(sx, sz, f0)]
    while todo:
        x, z, f = todo.pop()
        for ddx, ddz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, nz = x + ddx, z + ddz
            fy = int(f)
            for y in range(fy + 1, fy - 5, -1):
                g = feet(nx, y, nz)
                if g is not None and f - drop <= g <= f + rise:
                    if (nx, nz, g) not in seen:
                        seen.add((nx, nz, g))
                        todo.append((nx, nz, g))
                    break
                c = top(nx, y, nz)
                if c is not None and c > 0.5:
                    break
    out = {}
    for x, z, f in seen:
        out.setdefault((x, z), []).append(f)
    return out


def walk_report(w):
    mats = w.mats
    W = w.W

    def names(x, y, z):
        if 0 <= x < W.shape[0] and 0 <= y < W.shape[1] and 0 <= z < W.shape[2]:
            v = W[x, y, z]
            return None if v == 0 else mats[v]
        return None
    pts = w._points
    reach = walk(names, pts[0][1:])
    miss = []
    for name, x, y, z in pts:
        if not any(abs(f - y) <= 0.6 for f in reach.get((x, z), [])):
            miss.append(name)
    kinds = {}
    reachable = 0
    for (x, y, z), it in w._items.items():
        kinds[it[0]] = kinds.get(it[0], 0) + 1
        if it[0] in ("chest", "barrel") and any(abs(f - y) <= 1.0 for d in ((1, 0), (-1, 0), (0, 1), (0, -1))
                                                for f in reach.get((x + d[0], z + d[1]), [])):
            reachable += 1
    loot = sum(1 for it in w._items.values() if it[0] in ("chest", "barrel") and it[1])
    stuck = [k for k, it in w._items.items() if it[0] in ("chest", "barrel") and it[1] and not any(
        abs(f - k[1]) <= 1.0 for d in ((1, 0), (-1, 0), (0, 1), (0, -1)) for f in reach.get((k[0] + d[0], k[2] + d[1]), []))]
    return {"points": len(pts), "missed": miss, "items": kinds, "loot_containers": loot,
            "containers_reachable": reachable, "loot_unreachable": stuck}


if __name__ == "__main__":
    if "--interior" in sys.argv:
        i = sys.argv.index("--interior")
        INTERIOR = sys.argv[i + 1]
        del sys.argv[i:i + 2]
        if INTERIOR not in INTERIORS:
            raise SystemExit(f"--interior: one of {', '.join(INTERIORS)}")
    if "--walk" in sys.argv:
        for v in [a for a in sys.argv[1:] if a in ("A", "B", "C")] or ["A", "B", "C"]:
            w, _ = BUILDS[v]()
            print(v, INTERIOR, walk_report(w), flush=True)
    else:
        sc.run("lich_tower", BUILDS, sys.argv[1:])
