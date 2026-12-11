"""Bog Brute ruin direction blockouts: three takes on our own sunken ruin in the Fire Swamp (no Twilight Forest original;
it keeps the Fire Swamp's look of dark bog water, mud, mangroves and fire jets, with mossy stone and mud brick ruins),
bigger than the current 29-wide template and shaped for the Bog Brute: flat footing of radius 12 or more for the slam
crack (10 long) and the Expert sweep (radius 7), four fire jets about 8 out, and bog water near the floor for the
drowned helpers to climb out of.

    python tools/struct_c_bog.py [A|B|C] [--scale 0.5]
"""
import math

import numpy as np

import struct_c_common as sc
from struct_c_common import R, World, hsh, one

C = 90
G = 30

ROLES = {
    "wall": ("minecraft:mossy_stone_bricks", sc.SWAMPRUIN),
    "wall_cracked": ("minecraft:cracked_stone_bricks", "cracked_stone_bricks"),
    "brick": ("minecraft:mud_bricks", (("mud_bricks", 0.75), ("packed_mud", 0.25))),
    "pillar": ("minecraft:chiseled_stone_bricks", (("chiseled_stone_bricks", 0.3), ("mossy_stone_bricks", 0.7))),
    "trim": ("minecraft:mossy_cobblestone", "mossy_cobblestone"),
    "floor": ("minecraft:mossy_stone_bricks", (("mossy_stone_bricks", 0.4), ("stone_bricks", 0.2),
                                               ("cracked_stone_bricks", 0.15), ("mud_bricks", 0.15),
                                               ("moss_block", 0.1))),
    "floor_centre": ("minecraft:chiseled_stone_bricks", "chiseled_stone_bricks"),
    "mud": ("minecraft:mud", sc.MUD),
    "water": ("minecraft:water", "water"),
    "jet": ("twilightforest:fire_jet", "fire_jet"),
    "vent": ("twilightforest:smoker", "smoker_vent"),
    "root": ("minecraft:mangrove_roots", "mangrove_roots"),
    "log": ("minecraft:mangrove_log", "log_mangrove"),
    "leaves": ("minecraft:mangrove_leaves", "leaves_mangrove"),
    "spawner": ("minecraft:air", "air"),
    # tower nook furnishings
    "jar": ("twilightforest:mason_jar", "tf_mason_jar"),
    "skull_candle": ("twilightforest:skeleton_skull_candle", "skeleton_skull"),
    "zombie_candle": ("twilightforest:zombie_skull_candle", "skeleton_skull"),
    "bones": ("minecraft:bone_block", "bone_block"),
    "planks": ("minecraft:mangrove_planks", "mangrove_planks"),
}


def bog_world(seed, size=180, clear=34):
    w = World(size, 90, size, seed=seed)
    sc.surface(w, G - 0.6, 2.4, sc.MUD, sub=(("mud", 0.6), ("packed_mud", 0.4)))
    X, Y, Z = sc.grids(w)
    water = (Y > w.H[:, None, :]) & (Y <= G)
    sc.fill3(w, water, R("water"))
    for i in range(70):   # mangroves outside the ruin
        x, z = int(w.rng.integers(6, size - 6)), int(w.rng.integers(6, size - 6))
        if math.hypot(x - C, z - C) < clear + 4:
            continue
        mangrove(w, x, z, int(9 + 6 * w.rng.random()))
    for i in range(14):   # stray fire jets and smoker vents in the open bog
        x, z = int(w.rng.integers(10, size - 10)), int(w.rng.integers(10, size - 10))
        if math.hypot(x - C, z - C) < clear + 2:
            continue
        w.put(x, max(w.H[x, z], G), z, R("jet") if i % 2 else R("vent"))
    return w


def mangrove(w, x, z, h):
    y0 = max(w.H[x, z], G - 2)
    for dx, dz in ((-2, 0), (2, 0), (0, -2), (0, 2), (-1, -1), (1, 1)):   # prop roots
        for k in range(4):
            w.put(x + dx * (1 - k / 4), y0 + k, z + dz * (1 - k / 4), R("root"))
    for y in range(y0 + 2, y0 + h):
        w.put(x, y, z, R("log"))
    w._blob(x, y0 + h, z, 4.5, 2.6, 4.5, R("leaves"), holes=0.25)
    for k in range(3):
        a = w.rng.random() * 6.28
        w.line((x, y0 + h - 3, z), (x + 3 * math.cos(a), y0 + h - 1, z + 3 * math.sin(a)), R("log"))


def pad(w, mask, ytop, depth=3):
    """solid footing for the ruin down into the mud, floor on top"""
    xs, zs = np.nonzero(mask)
    for x, z in zip(xs, zs):
        for y in range(min(w.H[x, z], ytop) - depth, ytop):
            w.put(x, y, z, one("brick", x, y, z) if y < ytop - 1 else one("wall", x, y, z))
        w.put(x, ytop, z, one("floor", x, ytop, z))
        for y in range(ytop + 1, ytop + 14):
            if w.get(x, y, z) in ("water",) or y > G:
                w.put(x, y, z, "air")


def jets(w, y, r=8.5, angles=(45, 135, 225, 315)):
    for a in angles:
        x, z = C + r * math.cos(math.radians(a)), C + r * math.sin(math.radians(a))
        w.put(x, y, z, R("jet"))
        w.put(x, y - 1, z, one("brick"))


def broken_wall(w, mask, y0, base_h, var, salt):
    xs, zs = np.nonzero(mask)
    for x, z in zip(xs, zs):
        seg = (x // 3 + z // 3 * 7)
        top = y0 + base_h + int(hsh(seg, 0, 0, salt) * var)
        if hsh(x, 0, z, salt + 1) < 0.08:
            top = y0 + 1
        for y in range(y0, top + 1):
            w.put(x, y, z, R("wall_cracked") if hsh(x, y, z, salt + 2) < 0.15 else one("wall", x, y, z))


def puddles(w, y, n, rmin, rmax, salt):
    for i in range(n):
        a = hsh(i, 0, 0, salt) * 6.283
        r = rmin + (rmax - rmin) * hsh(i, 1, 0, salt)
        x, z = C + r * math.cos(a), C + r * math.sin(a)
        m = w.disc(x, z, 1.2 + 1.3 * hsh(i, 2, 0, salt))
        w.layer(y, m, R("water"))
        w.layer(y - 1, m, R("mud"))


def moss_drape(w, mask, y, salt):
    xs, zs = np.nonzero(mask)
    for x, z in zip(xs, zs):
        if hsh(x, y, z, salt) < 0.25 and w.get(x, y + 1, z) in (None, "air", "water")                 and w.get(x, y, z) not in (None, "air", "water"):   # only on something to lie on
            w.put(x, y + 1, z, "moss_carpet")


def tower_nooks(w, FY):
    """the four broken corner towers, each a nook someone used: the cloister well, a crypt, a hermit's corner,
    and the bone heap the bog keeps giving back"""
    sc.interior_start(w)
    f = FY + 1

    def face(dx, dz):
        if abs(dx) >= abs(dz):
            return "east" if dx > 0 else "west"
        return "south" if dz > 0 else "north"

    def rack(x, z, toward):
        sc.deco(w, x, f, z, "dark_oak_fence", "twilightforest:mangrove_drying_rack", {"facing": toward})

    nooks = {(-1, 1): "well", (1, -1): "crypt", (1, 1): "hermit", (-1, -1): "bones"}
    for (sx, sz), kind in nooks.items():
        tx, tz = C + sx * 20, C + sz * 20
        inner = w.rect(tx - 2, tx + 2, tz - 2, tz + 2)
        pad(w, inner, FY)
        for y in range(f, FY + 9):
            w.clear(y, inner)
        # doorways through the tower's two inner faces, back onto the cloister walk
        for door in (w.rect(tx - sx * 3, tx - sx * 3, tz - 1, tz + 1), w.rect(tx - 1, tx + 1, tz - sz * 3, tz - sz * 3)):
            pad(w, door, FY)
            for y in range(f, f + 4):
                w.clear(y, door)
        # corners, far side, side cells (local frame: a = away along x, b = away along z)
        def at(a, b):
            return tx + sx * a, tz + sz * b
        back = face(-sx, 0)   # chests face back into the cloister
        if kind == "well":
            for a in (-1, 0, 1):
                for b in (-1, 0, 1):
                    x, z = at(a, b)
                    if a == 0 and b == 0:
                        w.put(x, FY, z, R("water"))
                        w.put(x, FY - 1, z, R("water"))
                    else:
                        w.put(x, f, z, one("trim", x, f, z))
            for a in (-1, 1):   # posts and a crossbar with the rope still hanging
                x, z = at(a, 0)
                w.put(x, f + 1, z, "W:mossy_cobblestone")
                w.put(x, f + 2, z, "W:mossy_cobblestone")
            for a in (-1, 0, 1):
                x, z = at(a, 0)
                w.put(x, f + 3, z, "L:mangrove_planks:bottom")
            x, z = at(0, 0)
            sc.deco(w, x, f + 2, z, "iron_chain", "twilightforest:rope", {"y": "true"})
            x, z = at(2, 2)
            sc.loot(w, x, f, z, "well", back, "mangrove")
            x, z = at(2, -2)
            w.put(x, f, z, R("jar"))
        elif kind == "crypt":
            for b in (-2, 0, 2):   # three grave slabs along the far wall, a skull candle at each head
                x, z = at(2, b)
                w.put(x, f, z, "L:mossy_stone_bricks:bottom")
                x, z = at(1, b)
                w.put(x, f, z, R("skull_candle") if b else R("zombie_candle"))
            x, z = at(2, 1)
            sc.loot(w, x, f, z, "graveyard", back, "mangrove")
            x, z = at(-1, 2)
            w.put(x, f, z, R("bones"))
        elif kind == "hermit":
            x, z = at(2, 2)
            sc.loot(w, x, f, z, "hut_junk", back, "mangrove")
            x, z = at(2, -2)
            sc.loot(w, x, f, z, "hut_junk", back, "mangrove")
            x, z = at(2, 0)
            w.put(x, f, z, "cauldron")
            x, z = at(0, 2)   # a plank shelf of jars, clear of the chest's front
            w.put(x, f, z, R("planks"))
            w.put(x, f + 1, z, R("jar"))
            x, z = at(-1, 2)
            w.put(x, f, z, "L:mangrove_planks:top")
            w.put(x, f + 1, z, R("jar"))
            x, z = at(2, -1)
            rack(x, z, back)
            x, z = at(1, -2)
            w.put(x, f, z, "brown_carpet")
        else:
            x, z = at(2, 2)
            sc.loot(w, x, f, z, "just_bones", back, "mangrove")
            for (a, b, h) in ((2, 1, 2), (2, 0, 1), (0, 2, 1), (2, -2, 1), (-1, 2, 1)):   # front cell (1, 2) stays clear
                x, z = at(a, b)
                for y in range(f, f + h):
                    w.put(x, y, z, R("bones"))
            x, z = at(2, 0)
            w.put(x, f + 1, z, R("skull_candle"))
    return nooks


# ------------------------------------------------------------------ A: Sunken Cloister
def build_A():
    w = bog_world(51)
    FY = G + 1
    pad(w, w.rect(C - 20, C + 20, C - 20, C + 20), FY)
    w.layer(FY, w.rect(C - 2, C + 2, C - 2, C + 2), R("floor_centre"))
    # inner floor: mud and flagstone, puddles where the bog seeps through
    inner = w.rect(C - 15, C + 15, C - 15, C + 15)
    xs, zs = np.nonzero(inner)
    for x, z in zip(xs, zs):
        if max(abs(x - C), abs(z - C)) > 3 and hsh(x, FY, z, 61) < 0.35:
            w.put(x, FY, z, one("mud", x, FY, z))
    puddles(w, FY, 6, 10, 14, 62)
    jets(w, FY)
    # cloister: outer wall, pillar arcade inside it, roof slabs fallen in places
    broken_wall(w, w.rect(C - 20, C + 20, C - 20, C + 20) & ~w.rect(C - 19, C + 19, C - 19, C + 19), FY + 1, 4, 4, 63)
    for k in range(-16, 17, 4):
        for (x, z) in ((C + k, C - 16), (C + k, C + 16), (C - 16, C + k), (C + 16, C + k)):
            top = FY + 4 + int(hsh(x, 0, z, 64) * 3)
            if hsh(x, 1, z, 64) < 0.2:
                top = FY + 1 + int(hsh(x, 2, z, 64) * 2)
            sc.column(w, x, z, FY + 1, top, R("pillar"))
            if top >= FY + 5:
                for d in (0, -1, -2, 1, 2):   # out from the pillar, a run stops at its first gap
                    px, pz = (x + d, z) if abs(z - C) == 16 else (x, z + d)
                    qx, qz = (x + d - (d > 0) + (d < 0), z) if abs(z - C) == 16 else (x, z + d - (d > 0) + (d < 0))
                    if hsh(px, 5, pz, 65) < 0.7 and (d == 0 or w.get(qx, FY + 6, qz) not in (None, "air")):
                        w.put(px, FY + 6, pz, one("brick", px, FY + 6, pz))
    for y in range(FY + 6, FY + 7):   # walk roof over the cloister walk where it still stands
        band = w.rect(C - 19, C + 19, C - 19, C + 19) & ~w.rect(C - 16, C + 16, C - 16, C + 16)
        m = band & (hsh(w.XX // 4, 0, w.ZZ // 4, 66) < 0.55)
        w.layer(y, m, R("brick"))
    # corner towers, broken off
    for sx in (-1, 1):
        for sz in (-1, 1):
            tx, tz = C + sx * 20, C + sz * 20
            broken_wall(w, w.rect(tx - 3, tx + 3, tz - 3, tz + 3) & ~w.rect(tx - 2, tx + 2, tz - 2, tz + 2), FY - 2,
                        8, 6, 67 + sx + 2 * sz)
    for (x0, x1, z0, z1) in ((C - 2, C + 2, C + 19, C + 21), (C - 2, C + 2, C - 21, C - 19)):   # gates
        for y in range(FY + 1, FY + 8):
            w.clear(y, w.rect(x0, x1, z0, z1))
        for y in range(FY + 8, FY + 14):   # a lintel stays only where it reaches a side of the gate
            for z in range(z0, z1 + 1):
                run = []
                for x in range(x0 - 1, x1 + 2):
                    if w.get(x, y, z) not in (None, "air"):
                        run.append(x)
                        continue
                    if run and run[0] >= x0:
                        for rx in run:
                            w.put(rx, y, z, "air")
                    run = []
    for z in range(C + 21, C + 40):   # stepping-stone path in from the south
        if z % 3:
            for x in range(C - 1, C + 2):
                for y in range(min(int(w.H[x, z]), G), G + 1):   # stones stand on the bog bottom
                    w.put(x, y, z, one("wall", x, y, z))
    moss_drape(w, w.rect(C - 20, C + 20, C - 20, C + 20), FY + 6, 68)
    tower_nooks(w, FY)
    w._boss = (C, FY + 1, C)
    sc.point(w, "south_gate", C, FY + 1, C + 17)
    sc.point(w, "court", C + 5, FY + 1, C + 5)
    for n, (sx, sz) in (("well", (-1, 1)), ("crypt", (1, -1)), ("hermit", (1, 1)), ("bone_heap", (-1, -1))):
        sc.point(w, n, C + sx * 18, FY + 1, C + sz * 18)
    info = {"cams": {
        "overview": {"eye": (C + 70, G + 46, C + 82), "target": (C, G + 2, C), "fov": 56, "fog": 260},
        "arena": {"eye": (C + 3, G + 22, C + 30), "target": (C, FY, C - 4), "fov": 66},
        "entrance": {"eye": (C + 5, G + 5, C + 50), "target": (C, FY + 3, C + 18), "fov": 62},
    }}
    return w, info


# ------------------------------------------------------------------ B: Drowned Rotunda
def build_B():
    w = bog_world(52)
    FY = G - 1   # sunk below the bog: water stands in the moat round it
    disc = w.disc(C, C, 17.5)
    pad(w, disc, FY)
    # stepped rim: two terraces up to the swamp level
    for k, r in enumerate((19, 20.5)):
        m = w.disc(C, C, r) & ~w.disc(C, C, r - 1.5)
        pad(w, m, FY + 1 + k)
    # moat of bog water just outside, where the drowned climb out
    moat = w.disc(C, C, 25) & ~w.disc(C, C, 21)
    xs, zs = np.nonzero(moat)
    for x, z in zip(xs, zs):
        for y in range(G - 3, G + 1):
            w.put(x, y, z, R("water"))
        w.put(x, G - 4, z, one("mud", x, G - 4, z))
        for y in range(G + 1, G + 8):
            if w.get(x, y, z) not in (None, "air"):
                w.put(x, y, z, "air")
    r = np.hypot(w.XX - C, w.ZZ - C)
    a = np.arctan2(w.ZZ - C, w.XX - C)
    w.layer(FY, disc & ((np.abs(r - 12) < 0.6) | (r < 2.5)), R("floor_centre"))
    w.layer(FY, disc & (np.abs(np.sin(4 * a)) * r < 0.6) & (r > 3) & (r < 12), R("brick"))
    puddles(w, FY, 5, 4, 14, 72)
    jets(w, FY, 8.5, (0, 90, 180, 270))
    # ring of sixteen broken columns on the upper terrace, lintel arcs where pairs still stand
    tops = []
    for k in range(16):
        ang = 2 * math.pi * k / 16
        x, z = C + 19.5 * math.cos(ang), C + 19.5 * math.sin(ang)
        h = 3 + int(hsh(k, 0, 0, 73) * 9)
        for y in range(FY + 3, FY + 3 + h):
            for dx, dz in ((0, 0), (1, 0), (0, 1), (1, 1)):
                w.put(x + dx, y, z + dz, one("pillar", int(x), y, int(z)))
        tops.append((x, z, FY + 3 + h))
    for k in range(16):
        x0, z0, t0 = tops[k]
        x1, z1, t1 = tops[(k + 1) % 16]
        if t0 >= FY + 10 and t1 >= FY + 10:
            w.line((x0, min(t0, t1), z0), (x1, min(t0, t1), z1), one("brick"), th=1)
    # fallen dome pieces: a broken shell arc over the north side
    X, Y, Z = sc.grids(w)
    rr = np.sqrt((X - C) ** 2 + ((Y - FY - 10) * 1.3) ** 2 + (Z - C) ** 2)
    shell = (np.abs(rr - 20) < 0.7) & (Y > FY + 12) & (Z < C - 6) & (hsh(X // 2, Y // 2, Z // 2, 74) < 0.7)
    sc.fill3(w, shell, R("brick"))
    for (x, z, s) in ((C + 9, C + 5, 75), (C - 7, C - 11, 76)):   # toppled column drums on the floor
        for i in range(5):
            w.put(x + i, FY + 1, z + (i // 2), one("pillar", x + i, FY + 1, z))
    for z in range(C + 21, C + 44):   # causeway over the moat
        for x in range(C - 2, C + 3):
            w.put(x, G + (1 if z < C + 26 else 0), z, R("trim") if abs(x - C) == 2 else one("floor", x, G, z))
    info = {"cams": {
        "overview": {"eye": (C - 66, G + 44, C + 80), "target": (C, G - 2, C), "fov": 56, "fog": 260},
        "arena": {"eye": (C + 4, G + 20, C + 30), "target": (C, FY, C - 4), "fov": 66},
        "entrance": {"eye": (C + 5, G + 5, C + 54), "target": (C, FY + 4, C + 18), "fov": 62},
    }}
    return w, info


# ------------------------------------------------------------------ C: Causeway Island
def build_C():
    w = bog_world(53, clear=40)
    # open bog water round the island so the drowned rise from every side
    pool = w.disc(C, C, 30)
    xs, zs = np.nonzero(pool)
    for x, z in zip(xs, zs):
        for y in range(G - 3, G + 1):
            w.put(x, y, z, R("water"))
        w.put(x, G - 4, z, one("mud", x, G - 4, z))
        for y in range(G + 1, G + 12):
            w.put(x, y, z, "air")
    FY = G + 1
    isl = w.disc(C, C, 16.5)
    pad(w, isl, FY, depth=5)
    w.layer(FY, isl & ~w.disc(C, C, 15.5), R("trim"))
    w.layer(FY, w.disc(C, C, 2.5), R("floor_centre"))
    xs, zs = np.nonzero(isl & ~w.disc(C, C, 4))
    for x, z in zip(xs, zs):
        if hsh(x, FY, z, 81) < 0.22:
            w.put(x, FY, z, one("mud", x, FY, z))
    puddles(w, FY, 4, 11, 14, 82)
    jets(w, FY, 8.5)
    for k in range(8):   # smoker vents between the jets, near the edge
        a = math.radians(22.5 + 45 * k)
        w.put(C + 13 * math.cos(a), FY, C + 13 * math.sin(a), R("vent"))
    # standing stones round the rim, some fallen
    for k in range(12):
        a = 2 * math.pi * (k + 0.5) / 12
        x, z = C + 15 * math.cos(a), C + 15 * math.sin(a)
        if abs(math.cos(a)) > 0.97 or abs(math.sin(a)) > 0.97:
            continue
        h = 2 + int(hsh(k, 0, 0, 83) * 6)
        for y in range(FY + 1, FY + 1 + h):
            w.put(x, y, z, one("pillar", int(x), y, int(z)))
            w.put(x + 1, y, z, one("wall", int(x) + 1, y, int(z)))
    # four causeways out to broken gate towers in the bog
    for (dx, dz) in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        for t in range(16, 40):
            for s in range(-2, 3):
                x, z = (C + s, C + dz * t) if dx == 0 else (C + dx * t, C + s)
                if hsh(t, s, dx + 2 * dz, 84) < 0.1 and abs(s) < 2:
                    continue
                w.put(x, G, z, R("trim") if abs(s) == 2 else one("floor", x, G, z))
                for y in range(G - 3, G):
                    w.put(x, y, z, one("brick", x, y, z))
        gx, gz = C + dx * 38, C + dz * 38
        for s in (-3, 3):
            px, pz = (gx + s, gz) if dx == 0 else (gx, gz + s)
            broken_wall(w, w.rect(px - 1, px + 1, pz - 1, pz + 1), G - 2, 6, 5, 85 + s)
    info = {"cams": {
        "overview": {"eye": (C + 66, G + 46, C + 80), "target": (C, G, C), "fov": 56, "fog": 260},
        "arena": {"eye": (C + 3, G + 21, C + 30), "target": (C, FY, C - 4), "fov": 66},
        "entrance": {"eye": (C + 5, G + 5, C + 56), "target": (C, FY + 2, C + 16), "fov": 62},
    }}
    return w, info


if __name__ == "__main__":
    sc.run("bog", {"A": build_A, "B": build_B, "C": build_C}, ROLES, "Bog Brute ruin (Fire Swamp)", {
        "A": ("Sunken Cloister", "The current square ruin grown to 41 across: a broken outer wall with stumps of "
              "corner towers, a pillar arcade with a half fallen walk roof, and an open mud and flagstone court "
              "with four fire jets on the diagonals and bog water seeping up through the floor."),
        "B": ("Drowned Rotunda", "A round temple floor sunk just below the bog, stepped up at the rim, ringed by "
              "sixteen broken columns and a fallen dome arc. A moat of bog water circles it for the drowned to climb "
              "out of, crossed by one causeway."),
        "C": ("Causeway Island", "A round flagstone island in open bog water with fire jets and smoker vents, "
              "ringed by standing stones. Four broken causeways run out to ruined gate towers, and the drowned can "
              "rise from the water on every side."),
    }, notes="Our own jigsaw sunken_bog_ruin (size 1, start height -4, beard_box); a bigger template replaces the "
             "29-wide one. StructureBossSpawns puts the Bog Brute on open ground nearest the centre on first walk-in, "
             "so there is no spawner block (spawner role stays air). The fight finds the twilightforest:fire_jet "
             "blocks within 20 of the centre; the swamp's own ground, water and mangroves outside the ruin are not "
             "part of the template.")
