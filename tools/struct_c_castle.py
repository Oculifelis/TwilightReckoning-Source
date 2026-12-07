"""Final Castle direction blockouts: three revamps of Twilight Forest's Final Castle (a pale castle brick keep on a
deadrock plateau, square towers with cone, peaked and battlement roofs, open bridges between them, rune brick bands
in four colours, wrought iron and coloured force fields, the violet force field gazebo on top), bigger and shaped for
the reworked Dread: a round floor of radius 16 laid three deep over a grid of 3x3 drop squares, room for the four
rune anchors at radius 9 and three light pillars at distance 7, and a clear sky over the floor for the dark phase.

    python tools/struct_c_castle.py [A|B|C] [--scale 0.5]
"""
import math

import numpy as np

import struct_c_common as sc
from struct_c_common import R, World, hsh, one

C = 110
G = 34

ROLES = {
    "wall": ("twilightforest:castle_brick", sc.CASTLE),
    "wall_cracked": ("twilightforest:cracked_castle_brick", "castle_brick_worn"),
    "pillar": ("twilightforest:castle_pillar", "castle_pillar"),
    "trim": ("twilightforest:thick_castle_brick", "polished_andesite"),
    "roof": ("twilightforest:castle_roof_tile", "castle_roof"),
    "floor": ("twilightforest:castle_brick", (("castle_brick", 0.8), ("polished_andesite", 0.2))),
    "floor_grid": ("twilightforest:thick_castle_brick", "polished_andesite"),
    "base": ("twilightforest:deadrock", sc.DEADROCK),
    "rune_pink": ("twilightforest:pink_castle_rune_brick", "rune_pink"),
    "rune_blue": ("twilightforest:blue_castle_rune_brick", "rune_blue"),
    "rune_yellow": ("twilightforest:yellow_castle_rune_brick", "rune_yellow"),
    "rune_violet": ("twilightforest:violet_castle_rune_brick", "rune_violet"),
    "forcefield": ("twilightforest:violet_force_field", "ff_violet"),
    "forcefield_gate": ("twilightforest:pink_force_field", "ff_pink"),
    "fence": ("twilightforest:wrought_iron_fence", "iron_fence"),
    "light": ("minecraft:sea_lantern", "light_shaft"),
    "spawner": ("twilightforest:final_boss_boss_spawner", "spawner"),
}
RUNES = ("rune_pink", "rune_blue", "rune_yellow", "rune_violet")


def plateau_world(seed, size=220):
    w = World(size, 170, size, seed=seed)

    def hm(H):
        r = np.hypot(*np.meshgrid(np.arange(size) - C, np.arange(size) - C, indexing="ij"))
        return np.where(r < 62, G + (H - G) * 0.3, G - 14 + (H - G) + 14 * np.clip((80 - r) / 18, 0, 1))
    sc.surface(w, G, 3.0, sc.DEADROCK, sub=sc.DEADROCK, hmod=hm)
    return w


def ground(w, x0, x1, z0, z1, ytop):
    m = w.rect(x0, x1, z0, z1)
    xs, zs = np.nonzero(m)
    for x, z in zip(xs, zs):
        for y in range(min(w.H[x, z], ytop) - 2, ytop + 1):
            w.put(x, y, z, one("base", x, y, z) if y < ytop - 1 else one("wall", x, y, z))


def rune_band(w, x0, x1, z0, z1, y, k=0):
    m = w.rect(x0, x1, z0, z1) & ~w.rect(x0 + 1, x1 - 1, z0 + 1, z1 - 1)
    w.layer(y, m, R(RUNES[k % 4]))


def ctower(w, cx, cz, half, y0, y1, roof="cone", rune=0, slits=True):
    """square castle tower with pillar corners, a rune band under the top and the chosen roof"""
    sc.box_walls(w, cx - half, cx + half, cz - half, cz + half, y0, y1, R("wall"))
    for sx in (-1, 1):
        for sz in (-1, 1):
            sc.column(w, cx + sx * half, cz + sz * half, y0, y1, R("pillar"))
    for y in range(y0 + 8, y1 - 2, 10):
        sc.box_walls(w, cx - half, cx + half, cz - half, cz + half, y, y, R("trim"))
    rune_band(w, cx - half, cx + half, cz - half, cz + half, y1 - 1, rune)
    if slits:
        for y in range(y0 + 3, y1 - 4, 10):
            for k in (-half // 2, half // 2):
                for yy in range(y, y + 3):
                    for (x, z) in ((cx + k, cz - half), (cx + k, cz + half), (cx - half, cz + k), (cx + half, cz + k)):
                        w.put(x, yy, z, R("fence"))
    w.layer(y1, w.rect(cx - half + 1, cx + half - 1, cz - half + 1, cz + half - 1), one("floor"))
    if roof == "cone":
        return w.cone(cx, cz, y1 + 1, half + 1.6, int(half * 2.4), base="deepslate_tile", full=R("roof"),
                      finial=R("pillar"), tip=3)
    if roof == "peak":
        return sc.pyramid(w, cx - half - 1, cx + half + 1, cz - half - 1, cz + half + 1, y1 + 1, R("roof"),
                          stair="deepslate_tile", tip=(R("pillar"), 3))
    # battlements
    m = w.rect(cx - half - 1, cx + half + 1, cz - half - 1, cz + half + 1) & ~w.rect(cx - half, cx + half, cz - half,
                                                                                 cz + half)
    w.layer(y1, m, R("trim"))
    mer = m & ((w.XX + w.ZZ) % 3 == 0)
    w.layer(y1 + 1, m, R("wall"))
    w.layer(y1 + 2, mer, R("wall"))
    return y1 + 3


def walkway(w, p0, p1, y, half=2, rails=True):
    """open castle bridge: brick deck, thick edges, iron rails"""
    (x0, z0), (x1, z1) = p0, p1
    along_x = abs(x1 - x0) >= abs(z1 - z0)
    n = int(max(abs(x1 - x0), abs(z1 - z0))) + 1
    for i in range(n):
        t = i / max(n - 1, 1)
        x, z = round(x0 + (x1 - x0) * t), round(z0 + (z1 - z0) * t)
        for s in range(-half - 1, half + 2):
            px, pz = (x, z + s) if along_x else (x + s, z)
            edge = abs(s) == half + 1
            w.put(px, y, pz, R("trim") if edge else one("floor", px, y, pz))
            w.put(px, y - 1, pz, R("wall"))
            if edge and rails:
                w.put(px, y + 1, pz, R("fence"))
            elif not edge:
                for yy in range(y + 1, y + 5):
                    w.put(px, yy, pz, "air")
        if i % 12 == 6:   # supports down to the plateau
            for yy in range(w.H[int(x), int(z)], y - 1):
                w.put(x, yy, z, R("pillar"))


def arena_floor(w, cx, cz, y, r=16.5):
    """three deep floor; drop squares shown as a 3x3 grid; rune marks at the four anchor points; light marks at 7"""
    disc = w.disc(cx, cz, r)
    for yy in (y - 2, y - 1):
        w.layer(yy, disc, R("wall"))
    w.layer(y, disc, R("floor"))
    grid = disc & (((w.XX - cx + 1) % 3 == 0) | ((w.ZZ - cz + 1) % 3 == 0))
    w.layer(y, grid, R("floor_grid"))
    w.layer(y, disc & ~w.disc(cx, cz, r - 1), R("trim"))
    for k, a in enumerate((0, 90, 180, 270)):
        ax, az = cx + 9 * math.cos(math.radians(a)), cz + 9 * math.sin(math.radians(a))
        w.layer(y, w.disc(ax, az, 1.6), R(RUNES[k]))
    for k in range(3):
        a = math.radians(30 + 120 * k)
        w.layer(y, w.ring(cx + 7 * math.cos(a), cz + 7 * math.sin(a), 2.2, 1), R("light"))
    w.put(cx, y, cz, R("pillar"))
    w.put(cx, y + 1, cz, R("spawner"))
    for yy in range(y + 1, y + 22):
        w.clear(yy, w.disc(cx, cz, r - 0.6))
    return disc


def keep(w, half, y0, y1, rune=0):
    ground(w, C - half - 2, C + half + 2, C - half - 2, C + half + 2, y0)
    sc.box_walls(w, C - half, C + half, C - half, C + half, y0, y1, R("wall"), th=2)
    for y in range(y0 + 1, y1, 7):
        w.layer(y, w.rect(C - half + 2, C + half - 2, C - half + 2, C + half - 2), one("floor"))
    # buttress pillars and tall slit windows
    for k in range(-half + 6, half - 5, 8):
        for (x, z) in ((C + k, C - half - 1), (C + k, C + half + 1), (C - half - 1, C + k), (C + half + 1, C + k)):
            sc.column(w, x, z, y0, y1 - 2, R("pillar"))
        for y in range(y0 + 4, y1 - 4, 7):
            for yy in range(y, y + 4):
                for (x, z) in ((C + k + 4, C - half), (C + k + 4, C + half), (C - half, C + k + 4),
                               (C + half, C + k + 4)):
                    if abs(x - C) <= half - 3 or abs(z - C) <= half - 3:
                        w.put(x, yy, z, R("fence"))
    for y in range(y0 + 6, y1, 9):
        rune_band(w, C - half, C + half, C - half, C + half, y, rune + y)
    sc.box_walls(w, C - half - 1, C + half + 1, C - half - 1, C + half + 1, y1, y1, R("trim"))


def gate(w, z, y0, half=3, h=8, mat="forcefield_gate"):
    for x in range(C - half - 1, C + half + 2):
        for y in range(y0, y0 + h + 2):
            if abs(x - C) == half + 1 or y == y0 + h + 1:
                w.put(x, y, z, R("pillar"))
            else:
                for dz in (-1, 0, 1):
                    w.put(x, y, z + dz, "air")
                w.put(x, y, z, R(mat))


def approach(w, z0, z1, y_top, half=4):
    """broad stair from the plateau edge up to the gate"""
    for z in range(z0, z1, -1 if z1 < z0 else 1):
        y = min(y_top, w.H[C, z0] + abs(z - z0) // 2)
        for x in range(C - half, C + half + 1):
            for yy in range(min(w.H[x, z], y) - 1, y + 1):
                w.put(x, yy, z, R("trim") if abs(x - C) == half else one("floor", x, yy, z))
            for yy in range(y + 1, y + 5):
                w.put(x, yy, z, "air")
        for x in (C - half - 1, C + half + 1):
            if z % 4 == 0:
                sc.column(w, x, z, w.H[x, z], y + 2, R("pillar"))


def tower_ring(w, y0, layout):
    for (dx, dz, half, h, roof, rune) in layout:
        ground(w, C + dx - half, C + dx + half, C + dz - half, C + dz + half, y0)
        ctower(w, C + dx, C + dz, half, y0, y0 + h, roof, rune)


# ------------------------------------------------------------------ A: Gazebo on the Keep
def build_A():
    w = plateau_world(41)
    y0 = G + 1
    keep(w, 24, y0, y0 + 30)
    top = y0 + 31
    tower_ring(w, y0, [(-30, -30, 6, 58, "cone", 0), (30, -30, 6, 50, "peak", 1), (-30, 30, 6, 44, "cren", 2),
                       (30, 30, 6, 52, "cone", 3), (0, -40, 7, 64, "peak", 1), (-44, 4, 5, 36, "cone", 2)])
    walkway(w, (C, C - 32), (C, C - 25), y0 + 22, 1)
    walkway(w, (C - 38, C + 4), (C - 25, C + 4), y0 + 18, 1)
    walkway(w, (C - 23, C - 30), (C + 23, C - 30), y0 + 40, 1)
    # roof terrace and the force field gazebo
    w.layer(top, w.rect(C - 23, C + 23, C - 23, C + 23), one("floor"))
    arena_floor(w, C, C, top + 1, 17.5)
    for y in range(top + 2, top + 4):   # low parapet with fence round the terrace
        w.layer(y, w.rect(C - 24, C + 24, C - 24, C + 24) & ~w.rect(C - 23, C + 23, C - 23, C + 23), R("wall"))
    w.layer(top + 4, w.rect(C - 24, C + 24, C - 24, C + 24) & ~w.rect(C - 23, C + 23, C - 23, C + 23), R("fence"))
    X, Y, Z = sc.grids(w)
    rr = np.sqrt((X - C) ** 2 + ((Y - top - 1) * 1.1) ** 2 + (Z - C) ** 2)
    a = np.arctan2(Z - C, X - C)
    shell = (np.abs(rr - 18.5) < 0.6) & (Y > top + 1)
    ribs = shell & ((np.abs(np.sin(6 * a)) < 0.12) | ((Y - top) % 5 == 0))
    sc.fill3(w, ribs & (Y > top + 6), R("forcefield"))
    sc.fill3(w, ribs & (Y <= top + 6) & (np.abs(np.sin(6 * a)) < 0.12), R("pillar"))
    sc.fill3(w, shell & (Y > top + 16), R("forcefield"))
    approach(w, C + 70, C + 26, y0, 4)
    gate(w, C + 24, y0 + 1)
    info = {"cams": {
        "overview": {"eye": (C + 110, G + 82, C + 120), "target": (C, G + 28, C), "fov": 56, "fog": 460},
        "arena": {"eye": (C + 4, top + 26, C + 36), "target": (C, top + 2, C - 3), "fov": 66,
                  "cut": (0, 220, top + 5, C + 6, 220)},
        "entrance": {"eye": (C + 14, G + 10, C + 92), "target": (C, y0 + 10, C + 24), "fov": 60},
    }}
    return w, info


# ------------------------------------------------------------------ B: Keep Rune Hall
def build_B():
    w = plateau_world(42)
    y0 = G + 1
    keep(w, 26, y0, y0 + 44)
    tower_ring(w, y0, [(-33, -33, 6, 60, "cone", 0), (33, -33, 6, 60, "cone", 1), (-33, 33, 6, 54, "cone", 2),
                       (33, 33, 6, 54, "cone", 3), (0, -44, 6, 50, "peak", 0), (44, 0, 5, 40, "cren", 1),
                       (-44, 0, 5, 40, "cren", 2)])
    walkway(w, (C - 26, C - 33), (C + 26, C - 33), y0 + 48, 1)
    walkway(w, (C + 27, C + 0), (C + 39, C + 0), y0 + 30, 1)
    walkway(w, (C - 39, C + 0), (C - 27, C + 0), y0 + 30, 1)
    walkway(w, (C, C - 38), (C, C - 27), y0 + 36, 1)
    HY = y0 + 22
    # the rune hall fills the upper keep: clear volume, four rune gates, three oculi in the vault
    for y in range(HY + 1, y0 + 44):
        w.clear(y, w.rect(C - 24, C + 24, C - 24, C + 24))
    w.layer(HY, w.rect(C - 24, C + 24, C - 24, C + 24), one("floor"))
    arena_floor(w, C, C, HY, 18.5)
    for k, (dx, dz) in enumerate(((0, -1), (1, 0), (0, 1), (-1, 0))):
        for s in range(-4, 5):
            for y in range(HY + 1, HY + 13):
                x, z = (C + s, C + dz * 25) if dx == 0 else (C + dx * 25, C + s)
                top_arch = HY + 10 + int(2 * math.cos(s / 4.5 * math.pi / 2))
                if abs(s) == 4 or y > top_arch:
                    w.put(x, y, z, R(RUNES[k]) if abs(s) == 4 else R("trim"))
                else:
                    w.put(x, y, z, R("forcefield"))
    for c in range(4):   # corner piers
        sx, sz = (-1, 1)[c % 2], (-1, 1)[c // 2]
        for y in range(HY + 1, y0 + 44):
            w.layer(y, w.rect(C + sx * 22 - 2, C + sx * 22 + 2, C + sz * 22 - 2, C + sz * 22 + 2), R("pillar"))
    # stepped vault and oculi
    vy = y0 + 44
    for k in range(10):
        h = 26 - k * 2
        w.layer(vy + k, w.rect(C - h, C + h, C - h, C + h), one("wall", 0, vy + k, 0))
    for k in range(3):
        a = math.radians(30 + 120 * k)
        ox, oz = C + 7 * math.cos(a), C + 7 * math.sin(a)
        for y in range(vy - 1, vy + 11):
            w.clear(y, w.disc(ox, oz, 2.4))
        w.layer(vy + 10, w.ring(ox, oz, 2.6, 1), R("light"))
    sc.pyramid(w, C - 8, C + 8, C - 8, C + 8, vy + 10, R("roof"), stair="deepslate_tile", tip=(R("pillar"), 4))
    for k in range(3):   # oculi stay open through the cap
        a = math.radians(30 + 120 * k)
        for y in range(vy + 10, vy + 20):
            w.clear(y, w.disc(C + 7 * math.cos(a), C + 7 * math.sin(a), 2.4))
    approach(w, C + 74, C + 28, y0, 4)
    gate(w, C + 26, y0 + 1, half=4, h=10)
    info = {"cams": {
        "overview": {"eye": (C - 110, G + 84, C + 118), "target": (C, G + 30, C), "fov": 56, "fog": 460},
        "arena": {"eye": (C + 4, HY + 30, C + 40), "target": (C, HY + 2, C - 4), "fov": 66,
                  "cut": (0, 220, HY + 1, C + 8, 220), "interior_floor": 0.5},
        "entrance": {"eye": (C + 14, G + 10, C + 96), "target": (C, y0 + 12, C + 26), "fov": 60},
    }}
    return w, info


# ------------------------------------------------------------------ C: Bell Tower Court
def build_C():
    w = plateau_world(43)
    y0 = G + 1
    keep(w, 20, y0, y0 + 30)
    tower_ring(w, y0, [(-26, -26, 5, 48, "cone", 0), (26, -26, 5, 44, "peak", 1), (-26, 26, 5, 40, "cren", 2),
                       (0, -32, 6, 56, "cone", 3)])
    # great drum tower east of the keep with the court on top
    DX, DZ = C + 52, C + 4
    top = y0 + 36
    for y in range(min(w.H[DX, DZ], y0) - 3, top):
        ring = w.ring(DX, DZ, 21, 3) if y > y0 + 1 else w.disc(DX, DZ, 21)
        w.layer(y, ring, R("wall"))
        if (y - y0) % 9 == 0:
            w.layer(y, w.ring(DX, DZ, 21.6, 1), R("trim"))
        if (y - y0) % 9 == 5:
            w.layer(y, w.ring(DX, DZ, 21, 1) & (np.abs(np.sin(8 * w.angle(DX, DZ))) < 0.15), R(RUNES[(y // 9) % 4]))
    for k in range(16):   # buttress pillars round the drum
        a = 2 * math.pi * k / 16
        sc.column(w, DX + 21.8 * math.cos(a), DZ + 21.8 * math.sin(a), y0, top - 1, R("pillar"))
    w.layer(top - 1, w.disc(DX, DZ, 21), R("wall"))
    arena_floor(w, DX, DZ, top, 18.5)
    w.layer(top, w.ring(DX, DZ, 21, 3), R("trim"))
    w.layer(top + 1, w.ring(DX, DZ, 21, 1), R("wall"))
    w.layer(top + 2, w.ring(DX, DZ, 21, 1), R("fence"))
    # four rune turrets on the rim
    for k in range(4):
        a = math.radians(45 + 90 * k)
        tx, tz = round(DX + 21 * math.cos(a)), round(DZ + 21 * math.sin(a))
        ctower(w, tx, tz, 3, top - 8, top + 12, "cone", k, slits=False)
        for y in range(top + 2, top + 11):
            w.layer(y, w.rect(tx - 3, tx + 3, tz - 3, tz + 3) & ~w.rect(tx - 2, tx + 2, tz - 2, tz + 2) &
                    ((w.XX + w.ZZ + y) % 2 == 0), R(RUNES[k]))
    # wrought iron dome lattice high over the court, open between the ribs
    X, Y, Z = sc.grids(w)
    rr = np.sqrt((X - DX) ** 2 + ((Y - top) * 1.4) ** 2 + (Z - DZ) ** 2)
    a = np.arctan2(Z - DZ, X - DX)
    shell = (np.abs(rr - 21) < 0.55) & (Y > top + 10)
    sc.fill3(w, shell & ((np.abs(np.sin(4 * a)) < 0.06) | ((Y - top) % 4 == 0)), R("fence"))
    for y in range(top + 13, top + 18):
        w.put(DX, y, DZ, R("pillar"))
    w.put(DX, top + 18, DZ, R("light"))
    # bridge from the keep roof to the court
    walkway(w, (C + 20, DZ), (DX - 20, DZ), top, 2)
    for y in range(top + 1, top + 6):
        for z in range(DZ - 2, DZ + 3):
            w.put(DX - 21, y, z, "air")
            w.put(DX - 20, y, z, "air")
            w.put(DX - 19, y, z, "air")
    for z in range(DZ - 3, DZ + 4):
        for y in range(top + 1, top + 7):
            if abs(z - DZ) == 3 or y == top + 6:
                w.put(DX - 21, y, z, R("pillar"))
            else:
                w.put(DX - 21, y, z, R("forcefield_gate"))
    sc.box_walls(w, C - 21, C + 21, C - 21, C + 21, y0 + 31, y0 + 31, R("trim"))
    for y in range(y0 + 31, top + 1):
        w.layer(y, w.rect(C + 14, C + 20, DZ - 3, DZ + 3), R("wall"))
    approach(w, C + 64, C + 22, y0, 4)
    gate(w, C + 20, y0 + 1)
    info = {"cams": {
        "overview": {"eye": (C + 150, G + 84, C + 100), "target": (C + 26, G + 30, C), "fov": 56, "fog": 460},
        "arena": {"eye": (DX - 34, top + 28, DZ + 26), "target": (DX, top + 2, DZ - 2), "fov": 64},
        "entrance": {"eye": (C + 14, G + 10, C + 88), "target": (C, y0 + 10, C + 20), "fov": 60},
    }}
    return w, info


if __name__ == "__main__":
    sc.run("castle", {"A": build_A, "B": build_B, "C": build_C}, ROLES, "Final Castle", {
        "A": ("Gazebo on the Keep", "The keep grows to a broad square block with rune bands and iron slit windows, "
              "ringed by tall towers with cone, peaked and battlement roofs and joined by open bridges. The fight "
              "runs on the keep roof inside a wide violet force field gazebo, open to the sky between its ribs."),
        "B": ("Keep Rune Hall", "The upper keep is one tall stone hall with a stepped vault, four arched force field "
              "gates framed in the four rune colours, and three round openings in the vault that drop light pillars "
              "onto the floor. Towers and bridges stand round the keep as in the old castle."),
        "C": ("Bell Tower Court", "A great round bell tower beside the keep carries an open court on top, reached by "
              "a bridge from the keep roof through a pink force field gate. Four small rune turrets stand on the rim "
              "under a high wrought iron dome lattice."),
    }, notes="Final Castle is still Twilight Forest's own work-in-progress structure; the fight room tile replaces "
             "its top piece and holds the final boss spawner at the floor centre (DreadSpawner already swaps the "
             "stand-in). Every option keeps a round floor of radius 16 or more laid three blocks deep, so the drop "
             "squares fall into solid stone and refill; the anchor points at radius 9 and light marks at distance 7 "
             "are floor inlays only, the fight raises the real anchors and pillars.")
