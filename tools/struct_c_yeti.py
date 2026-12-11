"""Yeti Lair direction blockouts: three revamps of Twilight Forest's yeti cave (a snow-covered hollow hill in the
snowy forest, its hollow hung with ice stalactites, the Alpha Yeti in the middle), bigger and shaped for the reworked
fight: a flat floor for marked slams and bombs, a wall to crash the rampage charge into, a long clear run for the
avalanche band (22 x 14) and a high ceiling the phase 2 icicles fall from.

    python tools/struct_c_yeti.py [A|B|C] [--scale 0.5]
"""
import math

import numpy as np

import struct_c_common as sc
from struct_c_common import R, World, hsh, one

C = 100
G = 30

# role: (default block placed in game, render stand-in)
ROLES = {
    "shell": ("minecraft:stone", (("stone", 0.6), ("andesite", 0.2), ("packed_ice", 0.1), ("cobblestone", 0.1))),
    "skin": ("minecraft:snow_block", (("snow_block", 0.82), ("packed_ice", 0.08), ("stone", 0.1))),
    "lining": ("minecraft:packed_ice", (("packed_ice", 0.55), ("ice", 0.25), ("blue_ice", 0.2))),
    "lining_glacier": ("minecraft:blue_ice", (("blue_ice", 0.5), ("packed_ice", 0.5))),
    "glacier": ("minecraft:packed_ice", (("packed_ice", 0.45), ("blue_ice", 0.3), ("ice", 0.15), ("snow_block", 0.1))),
    "floor": ("minecraft:snow_block", (("snow_block", 0.6), ("packed_ice", 0.25), ("stone", 0.15))),
    "spike_root": ("minecraft:packed_ice", "packed_ice"),
    "spike_mid": ("minecraft:ice", "ice"),
    "spike_tip": ("minecraft:blue_ice", "blue_ice"),
    "accent": ("minecraft:blue_ice", "blue_ice"),
    "drift": ("minecraft:snow_block", "snow_block"),
    "hazard_drift": ("minecraft:powder_snow", "powder_snow"),
    "path": ("minecraft:packed_ice", (("snow_block", 0.7), ("packed_ice", 0.3))),
    "spawner": ("twilightforest:alpha_yeti_boss_spawner", "spawner"),
    # den furnishings
    "fur": ("twilightforest:arctic_fur_block", "tf_arctic_fur_block"),
    "jar": ("twilightforest:firefly_jar", "tf_firefly_jar"),
    "bones": ("minecraft:bone_block", "bone_block"),
    "skull_candle": ("twilightforest:skeleton_skull_candle", "skeleton_skull"),
    "planks": ("twilightforest:twilight_oak_planks", "tf_twilight_oak_planks"),
}


def snow_world(seed):
    w = World(200, 110, 200, seed=seed)
    sc.surface(w, G, 3.0, (("snow_block", 0.88), ("powder_snow", 0.06), ("packed_ice", 0.06)),
               sub=(("dirt", 0.5), ("stone", 0.5)))
    return w


def hill(w, cx, cz, rx, rz, ry, y0):
    """solid mound: half ellipsoid of stone with a snow skin; returns the hill top heightmap"""
    X, Y, Z = sc.grids(w)
    m = ((X - cx) / rx) ** 2 + ((Y - y0) / ry) ** 2 + ((Z - cz) / rz) ** 2 <= 1.0
    m &= Y >= G - 8
    sc.fill3(w, m, R("shell"))
    inner = ((X - cx) / (rx - 1.6)) ** 2 + ((Y - y0) / (ry - 1.6)) ** 2 + ((Z - cz) / (rz - 1.6)) ** 2 <= 1.0
    sc.fill3(w, m & ~inner & (Y > G - 2), R("skin"))
    d = ((w.XX - cx) / rx) ** 2 + ((w.ZZ - cz) / rz) ** 2
    top = np.where(d < 1, y0 + ry * np.sqrt(np.clip(1 - d, 0, 1)), -1).astype(int)
    w.H = np.maximum(w.H, top)
    return m


def hollow(w, cx, cy, cz, rx, ry, rz, floor, lining="lining"):
    """carve the cave: ice-lined ellipsoid, flat packed snow floor at `floor`"""
    X, Y, Z = sc.grids(w)
    e = ((X - cx) / rx) ** 2 + ((Y - cy) / ry) ** 2 + ((Z - cz) / rz) ** 2
    lin = (e <= ((rx + 1.6) / rx) ** 2) & (e > 1.0) & (Y >= floor)
    cur = w.W > 0
    sc.fill3(w, lin & cur, R(lining))
    sc.clear3(w, (e <= 1.0) & (Y > floor))
    fl = (e <= 1.0) & (Y <= floor) & (Y > floor - 3)
    sc.fill3(w, fl, R("floor"))


def ceiling_y(cx, cy, cz, rx, ry, rz, x, z):
    d = ((x - cx) / rx) ** 2 + ((z - cz) / rz) ** 2
    if d >= 1:
        return None
    return int(cy + ry * math.sqrt(1 - d))


def icicles(w, cx, cy, cz, rx, ry, rz, floor, spacing=3.5, keep_out=None, seed=0, minlen=3, maxlen=9):
    """hex lattice of hanging ice like TF's speleothem lattice, longer toward the walls"""
    row = 0
    z = cz - rz
    while z < cz + rz:
        off = (spacing * 0.866) if row % 2 else 0
        x = cx - rx + off
        while x < cx + rx:
            yc = ceiling_y(cx, cy, cz, rx, ry, rz, x, z)
            if yc is not None and (keep_out is None or not keep_out(x, z)):
                d = math.hypot((x - cx) / rx, (z - cz) / rz)
                L = minlen + (maxlen - minlen) * (0.4 + 0.6 * d) * (0.5 + hsh(x, seed, z))
                L = min(L, yc - floor - 5)
                if L > 1:
                    sc.icicle(w, int(x), int(z), yc + 1, int(L), thick=hsh(z, seed, x) < 0.5)
            x += spacing * 1.732
        z += spacing
        row += 1


def stalagmites(w, cx, cz, rx, rz, floor, rmin=0.78, n=40, seed=0, skip=None):
    """ice spikes standing round the edge of the floor (the wall the charge crashes into)"""
    for i in range(n):
        a = 2 * math.pi * (i + hsh(i, seed, 1) * 0.6) / n
        k = rmin + (0.98 - rmin) * hsh(i, seed, 2)
        x, z = cx + math.cos(a) * rx * k, cz + math.sin(a) * rz * k
        if skip is not None and skip(x, z):
            continue
        sc.spike_up(w, int(x), int(z), floor + 1, int(3 + 6 * hsh(i, seed, 3)), thick=hsh(i, seed, 4) < 0.6)


def tunnel(w, p0, p1, floor, half, height, fringe=True):
    """straight tunnel with a rounded roof from p0 to p1 (x,z), floor at `floor`"""
    (x0, z0), (x1, z1) = p0, p1
    n = int(math.hypot(x1 - x0, z1 - z0)) * 2 + 1
    dx, dz = (x1 - x0), (z1 - z0)
    L = math.hypot(dx, dz)
    px, pz = -dz / L, dx / L
    for t in np.linspace(0, 1, n):
        cx, cz = x0 + dx * t, z0 + dz * t
        for s in np.arange(-half - 1.5, half + 1.6, 0.5):
            hh = height * math.sqrt(max(0, 1 - (s / (half + 0.5)) ** 2))
            x, z = cx + px * s, cz + pz * s
            if abs(s) <= half:
                for y in range(floor + 1, floor + 1 + int(hh) + 1):
                    w.put(x, y, z, "air")
                w.put(x, floor, z, one("floor", int(x), 1, int(z)))
    if fringe:
        for s in np.arange(-half, half + 0.1, 1.0):
            hh = height * math.sqrt(max(0, 1 - (s / (half + 0.5)) ** 2))
            x, z = x1 + px * s, z1 + pz * s
            L2 = 1 + int(3 * hsh(int(x), 5, int(z)))
            if w.get(int(round(x)), floor + int(hh) + 2, int(round(z))) in (None, "air"):
                continue   # no rock over the mouth here to hang from
            sc.icicle(w, int(round(x)), int(round(z)), floor + int(hh) + 1, L2, thick=False)


def spruces(w, n, avoid, seed=0):
    placed = []
    tries = 0
    while len(placed) < n and tries < n * 40:
        tries += 1
        x, z = int(w.rng.integers(6, w.X - 6)), int(w.rng.integers(6, w.Z - 6))
        if avoid[x, z] or any((x - a) ** 2 + (z - b) ** 2 < 40 for a, b in placed):
            continue
        placed.append((x, z))
        w.tree_spruce(x, z)
        top = w.H[x, z] + 18
        # snow on the boughs
        for y in range(w.H[x, z] + 4, min(top, w.Y - 1)):
            sl = w.W[x - 5:x + 6, y, z - 5:z + 6]
            above = w.W[x - 5:x + 6, y + 1, z - 5:z + 6]
            lid = w.mi.get("leaves_spruce")
            if lid is None:
                break
            m = (sl == lid) & (above == 0) & (hsh(np.arange(11)[:, None] + x, y, np.arange(11)[None, :] + z) < 0.5)
            sl[m] = w.m("snow_block")


def spawner(w, x, y, z):
    w.put(x, y, z, R("spawner"))


# ------------------------------------------------------------------ lived-in dens (option C)
DENS = {"camp": math.pi / 6, "larder": math.pi / 6 + 2 * math.pi / 3, "hoard": math.pi / 6 + 4 * math.pi / 3}


def _face(dx, dz):
    if abs(dx) >= abs(dz):
        return "east" if dx > 0 else "west"
    return "south" if dz > 0 else "north"


def den_axis_skip(cx, cz, r0=18, r1=38, half=4.5):
    def skip(x, z):
        for a in DENS.values():
            u = (math.cos(a), math.sin(a))
            t = (x - cx) * u[0] + (z - cz) * u[1]
            d = abs(-(x - cx) * u[1] + (z - cz) * u[0])
            if r0 <= t <= r1 and d < half:
                return True
        return False
    return skip


def dens(w, cx, cz, F, rd):
    """three alcoves become lived-in nooks: a lost expedition's frozen camp, the yetis' larder and their hoard"""
    sc.interior_start(w)
    f = F + 1

    def frame(a):
        u = (math.cos(a), math.sin(a))
        v = (-u[1], u[0])
        dx, dz = cx + u[0] * rd, cz + u[1] * rd

        def at(r, t):
            return int(round(dx + u[0] * r + v[0] * t)), int(round(dz + u[1] * r + v[1] * t))
        return at, u, v

    def free(x, y, z):
        return w.get(x, y, z) == "air" and w.get(x, y - 1, z) not in (None, "air")

    def place(x, y, z, token):
        if free(x, y, z):
            w.put(x, y, z, token)
            return True
        return False

    def chest_at(at, u, r, t, table, wood):
        x, z = at(r, t)
        while not free(x, f, z) and r > -2:
            r -= 0.5
            x, z = at(r, t)
        sc.loot(w, x, f, z, table, _face(-u[0], -u[1]), wood)

    def rack_at(at, r, t, toward):
        x, z = at(r, t)
        if free(x, f, z):
            tx, tz = toward
            sc.deco(w, x, f, z, "dark_oak_fence", "twilightforest:spruce_drying_rack", {"facing": _face(tx - x, tz - z)})

    # the frozen camp: bedrolls of fur round a campfire, the explorers' kit chests, racks of drying furs
    at, u, v = frame(DENS["camp"])
    mid = at(0, 0)
    x, z = at(0.5, 0)
    sc.deco(w, x, f, z, "campfire", "minecraft:campfire",
            {"facing": _face(-u[0], -u[1]), "lit": "true", "signal_fire": "false", "waterlogged": "false"})
    for (r, t) in ((2, -2), (2.5, -2.5), (2, 2), (2.5, 2.5)):
        place(*at(r, t)[:1], f, at(r, t)[1], "white_carpet")
    chest_at(at, u, 3.5, -1, "camp_tent", "twilight_oak")
    chest_at(at, u, 3.5, 1, "camp_pot", "twilight_oak")
    chest_at(at, u, 1.5, -3.5, "camp_armor_rack", "twilight_oak")
    for t in (2, 3):
        rack_at(at, 2.5 - t, 3.5, mid)
    x, z = at(1.5, 3.5)
    if place(x, f, z, R("planks")):
        w.put(x, f + 1, z, R("jar"))

    # the larder: meat racks, a cauldron of stew, a gnawed bone heap
    at, u, v = frame(DENS["larder"])
    mid = at(0, 0)
    chest_at(at, u, 3.5, 0, "camp_drying_rack", "dark")
    chest_at(at, u, 2, 3, "just_bones", "dark")
    for t in (-2, -1, 1, 2):
        rack_at(at, 3.5, t, mid)
    place(*at(1.5, -3)[:1], f, at(1.5, -3)[1], "cauldron")
    for (r, t, h) in ((0, -3.5, 2), (-1, -3.5, 1), (0.5, 3.5, 1)):
        x, z = at(r, t)
        for y in range(f, f + h):
            place(x, y, z, R("bones"))
    x, z = at(-0.5, 3.5)
    place(x, f, z, R("jar"))

    # the hoard: bones heaped round the yetis' takings, skull candles burning on them
    at, u, v = frame(DENS["hoard"])
    chest_at(at, u, 3.5, -1, "hill_2", "dark")
    chest_at(at, u, 2.5, 2.5, "just_bones", "dark")
    for (r, t, h) in ((3.5, 1, 2), (3, 0, 1), (2, -3, 2), (1, -3.5, 1), (0, 3.5, 1), (3.5, -2.5, 1)):
        x, z = at(r, t)
        for y in range(f, f + h):
            place(x, y, z, R("bones"))
    for (r, t) in ((3.5, 1), (2, -3), (0, 3.5)):
        x, z = at(r, t)
        y = f
        while w.get(x, y, z) not in ("air", None):
            y += 1
        if w.get(x, y, z) == "air":
            w.put(x, y, z, R("skull_candle"))


# ------------------------------------------------------------------ A: Great Hollow Hill
def build_A():
    w = snow_world(21)
    F = G + 1
    hill(w, C, C, 44, 44, 36, G - 4)
    RR, RY = 27, 22
    hollow(w, C, F, C, RR, RY, RR, F)
    icicles(w, C, F, C, RR, RY, RR, F, seed=1)
    stalagmites(w, C, C, RR, RR, F, n=44)
    for i in range(10):   # blue ice veins glinting in the walls
        a = 2 * math.pi * i / 10 + 0.3
        for k in range(12):
            y = F + 2 + k
            rr = RR * math.sqrt(max(0, 1 - ((y - F) / RY) ** 2)) + 0.6
            w.put(C + math.cos(a + k * 0.02) * rr, y, C + math.sin(a + k * 0.02) * rr, R("accent"))
    spawner(w, C, F + 1, C)
    # one great mouth to the south, icicle fringe, trampled path
    tunnel(w, (C, C + RR - 4), (C, C + 47), F, 4, 8)
    for z in range(C + 47, 200):
        for x in range(C - 2, C + 3):
            w.put(x, w.H[x, z], z, one("path", x, 3, z))
    avoid = (np.hypot(w.XX - C, w.ZZ - C) < 40) | ((np.abs(w.XX - C) < 7) & (w.ZZ > C))
    avoid = avoid | ((np.abs(w.XX - C) < 22) & (w.ZZ > C + 20))
    spruces(w, 70, avoid)
    info = {"cams": {
        "overview": {"eye": (C + 95, G + 55, C + 110), "target": (C, G + 14, C), "fov": 55, "fog": 400},
        "arena": {"eye": (C + 4, F + 30, C + 74), "target": (C, F + 4, C - 4), "fov": 62,
                  "cut": (0, 200, F + 1, C + 6, 200), "interior_floor": 0.55},
        "entrance": {"eye": (C + 10, G + 13, C + 74), "target": (C, F + 4, C + 44), "fov": 60},
    }}
    return w, info


# ------------------------------------------------------------------ B: Forecave and Long Den
def build_B():
    w = snow_world(22)
    F = G + 1
    hill(w, C, C - 2, 50, 40, 34, G - 4)
    hill(w, C, C + 36, 22, 18, 20, G - 4)
    # long den: long axis east-west for the charge and the avalanche
    RX, RZ, RY = 33, 23, 20
    hollow(w, C, F, C - 4, RX, RY, RZ, F)
    # forecave where the yeti pack waits
    hollow(w, C, F, C + 32, 13, 11, 10, F)
    tunnel(w, (C, C + 14), (C, C + 26), F, 4, 7, fringe=True)
    tunnel(w, (C, C + 38), (C, C + 56), F, 3, 6)
    # avalanche shelf: a snow ramp along the west end
    for x in range(C - RX, C - RX + 12):
        h = int((C - RX + 12 - x) * 0.7)
        for z in range(C - 4 - RZ, C - 4 + RZ):
            if ((x - C) / RX) ** 2 + ((z - C + 4) / RZ) ** 2 < 0.97:
                for y in range(F + 1, F + 1 + h):
                    w.put(x, y, z, R("drift") if y < F + h - 1 else R("hazard_drift"))
    # crack skylight along the long axis
    for x in range(C - 20, C + 21):
        wd = 1.5 + 1.2 * math.sin(x * 0.35) + (1.0 if abs(x - C) < 6 else 0)
        for z in np.arange(C - 4 - wd, C - 4 + wd + 0.1, 0.5):
            for y in range(F + 8, F + 40):
                w.put(x, y, z, "air")
    icicles(w, C, F, C - 4, RX, RY, RZ, F, seed=2, keep_out=lambda x, z: abs(z - C + 4) < 4)
    icicles(w, C, F, C + 32, 13, 11, 10, F, seed=3, minlen=2, maxlen=5)
    stalagmites(w, C, C - 4, RX, RZ, F, n=50, seed=2)
    spawner(w, C + 6, F + 1, C - 4)
    avoid = (((w.XX - C) / 54) ** 2 + ((w.ZZ - C) / 44) ** 2 < 1) | ((np.abs(w.XX - C) < 6) & (w.ZZ > C + 30))
    avoid = avoid | ((np.abs(w.XX - C) < 22) & (w.ZZ > C + 20))
    spruces(w, 65, avoid, seed=2)
    info = {"cams": {
        "overview": {"eye": (C + 100, G + 62, C + 100), "target": (C, G + 12, C), "fov": 55, "fog": 400},
        "arena": {"eye": (C + 30, F + 34, C + 58), "target": (C - 2, F + 2, C - 8), "fov": 62,
                  "cut": (0, 200, F + 1, C + 2, 200), "interior_floor": 0.55},
        "entrance": {"eye": (C + 9, G + 13, C + 82), "target": (C, F + 4, C + 52), "fov": 60},
    }}
    return w, info


# ------------------------------------------------------------------ C: Glacier-Capped Hill
def build_C():
    w = snow_world(23)
    F = G + 1
    hill(w, C, C, 46, 46, 38, G - 4)
    # glacier cap: the upper hill is clear and blue ice, so the cave glows from above
    X, Y, Z = sc.grids(w)
    cap = (((X - C) / 46) ** 2 + ((Y - G + 4) / 38) ** 2 + ((Z - C) / 46) ** 2 <= 1.0) & (Y > G + 18)
    sc.fill3(w, cap, R("glacier"))
    skin = cap & ~((((X - C) / 44) ** 2 + ((Y - G + 4) / 36) ** 2 + ((Z - C) / 44) ** 2) <= 1.0)
    sc.fill3(w, skin & (sc.hsh(X, Y, Z, 9) < 0.5), R("skin"))
    RR, RY = 28, 24
    hollow(w, C, F, C, RR, RY, RR, F, lining="lining_glacier")
    # den alcoves round the wall
    for i in range(6):
        a = 2 * math.pi * i / 6 + math.pi / 6
        sc.clear3(w, sc.ellipsoid(w, C + math.cos(a) * (RR + 3), F + 3, C + math.sin(a) * (RR + 3), 5, 4, 5)
                  & (Y > F))
    # chandelier: a ring of long icicles over the middle (phase 2 fall zone) and short ones elsewhere
    icicles(w, C, F, C, RR, RY, RR, F, seed=4, minlen=2, maxlen=6)
    for i in range(12):
        a = 2 * math.pi * i / 12
        x, z = int(C + math.cos(a) * 9), int(C + math.sin(a) * 9)
        sc.icicle(w, x, z, ceiling_y(C, F, C, RR, RY, RR, x, z) + 1, 10, thick=True)
    stalagmites(w, C, C, RR, RR, F, n=36, seed=4, rmin=0.82, skip=den_axis_skip(C, C))
    spawner(w, C, F + 1, C)
    # three arched mouths
    for a in (math.pi / 2, math.pi / 2 + 2.2, math.pi / 2 - 2.2):
        p0 = (C + math.cos(a) * (RR - 3), C + math.sin(a) * (RR - 3))
        p1 = (C + math.cos(a) * 49, C + math.sin(a) * 49)
        tunnel(w, p0, p1, F, 3 if a != math.pi / 2 else 4, 7)
    avoid = (np.hypot(w.XX - C, w.ZZ - C) < 42) | ((np.abs(w.XX - C) < 6) & (w.ZZ > C))
    avoid = avoid | ((np.abs(w.XX - C) < 22) & (w.ZZ > C + 20))
    spruces(w, 70, avoid, seed=3)
    dens(w, C, C, F, RR + 3)
    w._boss = (C, F + 1, C)
    sc.point(w, "south_tunnel", C, F + 1, C + 40)
    sc.point(w, "cave_floor", C + 5, F + 1, C)
    for n, a in DENS.items():
        sc.point(w, n, int(round(C + math.cos(a) * (RR + 2))), F + 1, int(round(C + math.sin(a) * (RR + 2))))
    info = {"cams": {
        "overview": {"eye": (C - 90, G + 60, C + 105), "target": (C, G + 16, C), "fov": 55, "fog": 400},
        "arena": {"eye": (C - 4, F + 32, C + 76), "target": (C, F + 4, C - 4), "fov": 62,
                  "cut": (0, 200, F + 1, C + 6, 200), "interior_floor": 0.6},
        "entrance": {"eye": (C + 12, G + 13, C + 76), "target": (C, F + 4, C + 46), "fov": 60},
    }}
    return w, info


if __name__ == "__main__":
    sc.run("yeti", {"A": build_A, "B": build_B, "C": build_C}, ROLES, "Yeti Lair", {
        "A": ("Great Hollow Hill", "The old snowy hollow hill, about twice as big, with one wide tunnel mouth hung with "
              "icicles. Inside is a round 55-block cave with a flat snow floor, icicles over the whole ceiling for the "
              "phase 2 drops, and ice spikes round the wall for the charge to slam into."),
        "B": ("Forecave and Long Den", "A low forecave where the yetis wait leads through an icicle throat into a long "
              "oval den, 66 by 46, built for the charge lanes and the avalanche band. A snow drift ramp at the far end "
              "is where the avalanche starts, and a crack in the roof lets daylight fall along the middle."),
        "C": ("Glacier-Capped Hill", "The hollow hill wears a cap of blue glacier ice, so the round cave glows blue from "
              "above. Six den alcoves ring the wall, three tunnel mouths lead in, and a ring of long icicles hangs over "
              "the middle where the icicle drops come down."),
    }, notes="Replaces Twilight Forest's yeti_cave the same way as the Lich Tower: a data override at the same key "
             "with our own type extending ControlledSpawningStructure, built from NBT tiles, with the cave tile holding "
             "the Alpha Yeti boss spawner on the centre of the floor. Ground, trees and snow outside the hill are "
             "the biome's own and not part of the palette.")
