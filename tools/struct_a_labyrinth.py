"""Labyrinth revamp directions for the Minoshroom: the original's grassy mound with a small mazestone entrance, two
underground maze levels of mazestone corridors lit by torches, and a mycelium boss room with giant mushrooms, rebuilt
bigger with a boss room shaped for the reworked fight (a charge that stuns on solid walls, a ground slam lane of 14,
a jumpable sweep of 4.5 and, in Expert, a whirlwind).

    python tools/struct_a_labyrinth.py [A B C] [--scale 1.0]

O is a rough stand-in for the original at its old size, shown beside each option. Overview and boss room views are
cutaways: the rock and upper level are stripped from one corner so the levels below show.
"""
import math
import sys

import numpy as np

import struct_a_common as sc
from struct_a_common import World, box, hsh

C, G = 90, 50
PITCH, TH = 4, 1   # 3-wide corridors, 1-thick walls, like the original

# role: (default block in game, vanilla stand-in drawn here, stairs/slab base)
P = sc.Palette({
    "wall": ("twilightforest:mazestone_brick", (("stone_bricks", 0.8), ("cracked_stone_bricks", 0.1), ("mossy_stone_bricks", 0.1)), "stone_brick"),
    "wall_cracked": ("twilightforest:cracked_mazestone", (("cracked_stone_bricks", 0.6), ("cobblestone", 0.2), ("mossy_stone_bricks", 0.2)), "stone_brick"),
    "wall_mossy": ("twilightforest:mossy_mazestone", "mossy_stone_bricks", "mossy_stone_brick"),
    "trim": ("twilightforest:mazestone_border", "chiseled_stone_bricks", "stone_brick"),
    "pillar": ("twilightforest:cut_mazestone", "polished_andesite", "polished_andesite"),
    "ceiling": ("twilightforest:mazestone", "smooth_stone", "smooth_stone"),
    "floor": ("twilightforest:mazestone_mosaic", (("polished_andesite", 0.7), ("smooth_stone", 0.3)), "polished_andesite"),
    "boss_floor": ("minecraft:mycelium", (("mycelium", 0.85), ("coarse_dirt", 0.15)), "stone_brick"),
    "mush_red": ("minecraft:red_mushroom_block", "red_mushroom_block", "stone_brick"),
    "mush_brown": ("minecraft:brown_mushroom_block", "brown_mushroom_block", "stone_brick"),
    "mush_stem": ("minecraft:mushroom_stem", "mushroom_stem", "stone_brick"),
    "light": ("minecraft:torch", "torch", "stone_brick"),
    "light_glow": ("minecraft:shroomlight", "shroomlight", "stone_brick"),
    "bars": ("minecraft:iron_bars", "iron_bars", "stone_brick"),
    "chest": ("minecraft:chest", "chest", "oak"),
    "spawner": ("twilightforest:minoshroom_boss_spawner", "spawner", "stone_brick"),
    "mound": ("minecraft:grass_block", (("grass_block", 0.85), ("moss_block", 0.1), ("coarse_dirt", 0.05)), "stone_brick"),
    "rock": ("minecraft:stone", (("stone", 0.75), ("andesite", 0.15), ("tuff", 0.1)), "stone"),
    "soil": ("minecraft:dirt", "dirt", "stone_brick"),
})


def sq_foot(w, n):
    """no trees over the cut-away south part of the maze footprint"""
    h = (n * PITCH + TH) // 2 + 8
    return w.rect(C - h, C + h, C - 12, C + h)


def new_world(seed):
    w = World(180, 76, 180, seed=seed)
    sc.flat_ground(w, G, amp=2.4, r_flat=20)
    lo = int(w.H.min()) - 4
    for y in range(0, lo):
        w.layer(y, np.ones((w.X, w.Z), bool), P("rock"))
    return w


def stair_run(w, x, y_top, z, depth, dz=1, width=3):
    """straight stairway cut through the rock, going down `depth` blocks toward +z (dz=1) or -z"""
    fac = "north" if dz > 0 else "south"
    for k in range(depth + 1):
        zz = z + dz * k
        y = y_top - k
        sc.hollow(w, x - width // 2, x + width // 2, y + 1, y + 5, zz, zz)
        box(w, x - width // 2, x + width // 2, y, y, zz, zz, P.stair("wall", fac))
        box(w, x - width // 2, x + width // 2, y - 1, y - 1, zz, zz, P("wall"))


class Level:
    def __init__(self, w, n, yf, h, seed, room=None, loops=0.1, gate=None):
        """n x n cell maze with its floor at yf and corridors h tall. room: (half, doors) boss room at the centre"""
        self.w, self.n, self.yf, self.h = w, n, yf, h
        self.span = n * PITCH + TH
        self.ox = C - self.span // 2
        keep = []
        if room:
            rh = room
            keep = [(i, j) for i in range(n) for j in range(n)
                    if abs(self.cx(i) - C) <= rh + 1 and abs(self.cx(j) - C) <= rh + 1]
        e, s = sc.maze(n, n, seed, loops=loops, keep_open=keep)
        self.east, self.south, self.keep = e, s, set(keep)
        m2 = sc.maze_walls(n, n, PITCH, TH, e, s, outer=True)
        self.walls = sc.place2d(w, self.ox, self.ox, m2)
        self.foot = w.rect(self.ox, self.ox + self.span - 1, self.ox, self.ox + self.span - 1)

    def cx(self, i):
        return self.ox + i * PITCH + TH + (PITCH - TH) // 2

    def build(self, cracked=0.0):
        w, yf, h = self.w, self.yf, self.h
        open_ = self.foot & ~self.walls
        w.layer(yf, self.foot, P("floor"))
        for y in range(yf + 1, yf + h + 1):
            w.layer(y, self.walls, P("wall") if not cracked else (P("wall") if hsh(y, 3, 5) > cracked else P("wall_cracked")))
            w.clear(y, open_)
        w.layer(yf + h, self.walls & (hsh(w.XX, 8, w.ZZ) < 0.5), P("trim"))
        w.layer(yf + h + 1, self.foot, P("ceiling"))
        if cracked:
            w.layer(yf + 1, self.walls & (hsh(w.XX, 2, w.ZZ) < cracked), P("wall_cracked"))

    def torches(self, every=3):
        k = 0
        for i in range(self.n):
            for j in range(self.n):
                if (i, j) in self.keep:
                    continue
                k += 1
                if k % every:
                    continue
                x, z = self.ox + i * PITCH + TH, self.ox + j * PITCH + TH
                self.w.put(x, self.yf + 3, z, P("light"))

    def chests(self, share=0.4, seed=2):
        rng = np.random.default_rng(seed)
        n = self.n
        for i in range(n):
            for j in range(n):
                if (i, j) in self.keep:
                    continue
                wl = [i == 0 or self.east[i - 1, j], i == n - 1 or self.east[i, j],
                      j == 0 or self.south[i, j - 1], j == n - 1 or self.south[i, j]]
                if sum(wl) == 3 and rng.random() < share:
                    self.w.put(self.cx(i), self.yf + 1, self.cx(j), P("chest"))


def boss_room(w, yf, half, height, doors=4, door_w=3):
    """square hall at the map centre: solid walls all round (the charge stuns on them), doors in the middle of
    each side"""
    inner = w.rect(C - half, C + half, C - half, C + half)
    ring = w.rect(C - half - 1, C + half + 1, C - half - 1, C + half + 1) & ~inner
    for y in range(yf + 1, yf + height + 1):
        w.clear(y, inner)
        w.layer(y, ring, P("wall"))
    w.layer(yf + height, ring, P("trim"))
    w.layer(yf + height + 1, inner | ring, P("ceiling"))
    w.layer(yf, inner, P("boss_floor"))
    for k, (dx, dz) in enumerate(((0, 1), (0, -1), (1, 0), (-1, 0))):
        if k >= doors:
            break
        x, z = C + dx * (half + 1), C + dz * (half + 1)
        r = door_w // 2
        sc.hollow(w, x - (r if dz else 0), x + (r if dz else 0), yf + 1, yf + 3, z - (0 if dz else r), z + (0 if dz else r))
        w.put(x - (r + 1 if dz else 0), yf + 4, z - (0 if dz else r + 1), P("light"))
        w.put(x + (r + 1 if dz else 0), yf + 4, z + (0 if dz else r + 1), P("light"))


def giant_mushroom(w, x, y, z, h, red=True, r=None):
    for yy in range(y, y + h):
        w.put(x, yy, z, P("mush_stem"))
    if red:
        r = r or 3
        for dy in range(0, r + 1):
            rr = math.sqrt(max(r * r - dy * dy, 0)) + 0.4
            for dx in range(-r, r + 1):
                for dz in range(-r, r + 1):
                    d = math.hypot(dx, dz)
                    if rr - 1.2 < d <= rr or dy == r and d <= rr:
                        w.put(x + dx, y + h - 1 + dy, z + dz, P("mush_red"))
    else:
        r = r or 4
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if dx * dx + dz * dz <= r * r + 1:
                    w.put(x + dx, y + h, z + dz, P("mush_brown"))
        for dx in range(-r - 1, r + 2):
            for dz in range(-r - 1, r + 2):
                if r * r + 1 < dx * dx + dz * dz <= (r + 1) ** 2 + 1:
                    w.put(x + dx, y + h - 1, z + dz, P("mush_brown"))


def mound(w, mx, mz, r, h):
    """grassy barrow over the entrance"""
    for y in range(G + 1, G + h + 1):
        t = (y - G) / h
        rr = r * math.sqrt(max(1 - t * t, 0))
        m = w.disc(mx, mz, rr)
        w.layer(y, m, P("soil"))
    for y in range(G + 1, G + h + 1):   # grass skin
        top = w.disc(mx, mz, r * math.sqrt(max(1 - ((y - G) / h) ** 2, 0)))
        above = w.disc(mx, mz, r * math.sqrt(max(1 - ((y + 1 - G) / h) ** 2, 0))) if y < G + h else np.zeros_like(top)
        w.layer(y, top & ~above, P("mound"))


def entrance_hut(w, x, z, y, half=3, height=5, roof=True):
    """small mazestone entrance building with its door to the south and the stairs inside going down"""
    o = w.rect(x - half, x + half, z - half, z + half)
    i = w.rect(x - half + 1, x + half - 1, z - half + 1, z + half - 1)
    for yy in range(y, y + height):
        w.layer(yy, o & ~i, P("wall"))
        w.clear(yy, i)
    for sx in (-half, half):
        for sz in (-half, half):
            box(w, x + sx, x + sx, y, y + height, z + sz, z + sz, P("pillar"))
    w.layer(y + height, o, P("trim"))
    if roof:
        w.layer(y + height + 1, w.rect(x - half + 1, x + half - 1, z - half + 1, z + half - 1), P.slab("ceiling"))
    sc.hollow(w, x - 1, x + 1, y, y + 2, z + half, z + half)
    w.put(x - 2, y + 2, z + half + 1, P("light"))
    w.put(x + 2, y + 2, z + half + 1, P("light"))


def cams(L1, L2, rhalf, rh, ex, ez, ey):
    """overview strips the rock over the south-east quarter down to the lower level's wall tops and over the
    south-west strip down to the upper level's, so both mazes and the boss room show from above"""
    a, b = L1.ox - 1, L1.ox + L1.span + 1
    span = L1.span // 2
    lit = {"amb": 0.46, "interior_floor": 0.32}
    return {
        "overview": {"eye": (C + span + 40, G + 60, C + span + 56), "target": (C - 4, L2.yf, C), "fov": 50,
                     "fog": 460, **lit,
                     "cut": [(C - 8, b, L2.yf + L2.h + 1, C - 8, b), (a, C - 8, L1.yf + L1.h + 1, C + 6, b)]},
        "arena": {"eye": (C + rhalf * 0.4, L2.yf + rh + 14, C + rhalf + 16), "target": (C - 1, L2.yf + 1, C - 3),
                  "fov": 56, "fog": 300, **lit,
                  "cut": [(C - rhalf - 2, C + rhalf + 3, L2.yf + rh + 1, C - rhalf - 2, C + rhalf + 3),
                          (C - rhalf - 2, C + rhalf + 3, L2.yf + 3, C + rhalf + 1, 180)]},
        "entrance": {"eye": (ex + 7, G + 5, ez + 22), "target": (ex, G + 4, ez), "fov": 62},
    }


def connect(w, L1, L2, i, j):
    """stairs from an upper-level cell down to the lower level"""
    stair_run(w, L1.cx(i), L1.yf, L1.cx(j), L1.yf - L2.yf, dz=1)


# ------------------------------------------------------------------ O: the original, rough, old size
def build_O():
    w = new_world(3)
    L1 = Level(w, 13, G - 12, 4, seed=1)
    L2 = Level(w, 13, G - 24, 4, seed=2, room=7)
    L1.build()
    L2.build()
    L1.torches()
    L2.torches()
    L1.chests()
    L2.chests()
    boss_room(w, L2.yf, 7, 6)
    giant_mushroom(w, C - 5, L2.yf + 1, C - 5, 4, red=True, r=2)
    giant_mushroom(w, C + 5, L2.yf + 1, C + 5, 4, red=False, r=2)
    w.put(C, L2.yf + 1, C, P("spawner"))
    connect(w, L1, L2, 2, 1)
    ex, ez = C - 14, C - 18
    mound(w, ex, ez, 11, 5)
    entrance_hut(w, ex, ez, G + 4, half=2, height=4)
    stair_run(w, ex, G + 3, ez - 1, G + 3 - L1.yf, dz=1)
    w.forest(60, avoid=w.disc(C, C, 30) | sq_foot(w, 13))
    return w, cams(L1, L2, 7, 6, ex, ez, G + 4)


def maze_levels(w, n, seed, rhalf, rh, l2_drop):
    L1 = Level(w, n, G - 13, 5, seed=seed)
    L2 = Level(w, n, G - 13 - l2_drop, 5, seed=seed + 1, room=rhalf)
    L1.build()
    L2.build()
    L1.torches(3)
    L2.torches(3)
    L1.chests()
    L2.chests(seed=7)
    connect(w, L1, L2, 3, 2)
    return L1, L2


def surface_entrance(w, L1, ex, ez, r, h, ruins=0):
    mound(w, ex, ez, r, h)
    y = G + h - 1
    entrance_hut(w, ex, ez, y, half=4, height=6)
    stair_run(w, ex, y - 1, ez - 2, y - 1 - L1.yf, dz=1)
    rng = np.random.default_rng(ruins + 1)
    for k in range(ruins):   # broken mazestone walls standing in the woods round the mound
        a = rng.uniform(0, 2 * math.pi)
        d = rng.uniform(r + 4, r + 22)
        x, z = int(ex + math.cos(a) * d), int(ez + math.sin(a) * d)
        ln = int(rng.integers(4, 9))
        hor = rng.random() < 0.5
        for t in range(ln):
            hh = int(rng.integers(1, 5))
            xx, zz = (x + t, z) if hor else (x, z + t)
            gy = int(w.H[min(max(xx, 0), w.X - 1), min(max(zz, 0), w.Z - 1)])
            for yy in range(gy + 1, gy + 1 + hh):
                w.put(xx, yy, zz, sc.one(P("wall_cracked") if hsh(xx, yy, zz) < 0.4 else P("wall"), xx, yy, zz))


# ------------------------------------------------------------------ A: the Deeper Labyrinth
def build_A():
    w = new_world(5)
    rh = 9
    L1, L2 = maze_levels(w, 23, 11, 15, rh, 18)
    boss_room(w, L2.yf, 15, rh)
    for sx in (-1, 1):
        for sz in (-1, 1):
            giant_mushroom(w, C + sx * 11, L2.yf + 1, C + sz * 11, 6, red=(sx * sz > 0), r=3)
            # low pillar stubs to hide behind and to stun on
            box(w, C + sx * 6, C + sx * 6 + sx, L2.yf + 1, L2.yf + 3, C + sz * 6, C + sz * 6 + sz, P("pillar"))
    w.layer(L2.yf + rh - 1, w.rect(C - 15, C + 15, C - 15, C + 15) & ~w.rect(C - 14, C + 14, C - 14, C + 14)
            & (hsh(w.XX, 4, w.ZZ) < 0.12), P("light_glow"))
    w.put(C, L2.yf + 1, C, P("spawner"))
    ex, ez = C - 24, C - 26
    surface_entrance(w, L1, ex, ez, 15, 7, ruins=6)
    w.forest(55, avoid=sq_foot(w, 23) | w.disc(ex, ez, 26) | w.rect(ex - 10, ex + 10, ez, ez + 40))
    return w, cams(L1, L2, 15, rh, ex, ez, G + 6)


# ------------------------------------------------------------------ B: Mushroom grotto hall
def build_B():
    w = new_world(7)
    rh = 15
    L1, L2 = maze_levels(w, 23, 21, 16, rh, 22)
    boss_room(w, L2.yf, 16, rh)
    # gallery balcony on three sides at mid height, iron rail, reached by stairs in the corners
    gy = L2.yf + 7
    inner = w.rect(C - 16, C + 16, C - 16, C + 16)
    gal = inner & ~w.rect(C - 12, C + 12, C - 12, C + 16)
    w.layer(gy, gal, P.slab("floor", "top"))
    rail = inner & ~w.rect(C - 11, C + 11, C - 11, C + 16) & ~w.rect(C - 13, C + 13, C - 13, C + 16)
    w.layer(gy + 1, rail, P("bars"))
    for sx in (-1, 1):
        for k in range(6):
            box(w, C + sx * (14), C + sx * 15, L2.yf + 1 + k, L2.yf + 1 + k, C + 14 - k, C + 14 - k, P.stair("floor", "north"))
    # giant mushrooms rising past the gallery, glow lights in the vault
    for (x, z, red, h, r) in ((C - 8, C - 7, True, 10, 4), (C + 9, C - 8, False, 11, 5), (C - 9, C + 9, False, 9, 4),
                              (C + 8, C + 8, True, 8, 3)):
        giant_mushroom(w, x, L2.yf + 1, z, h, red=red, r=r)
    w.layer(L2.yf + rh, inner & (hsh(w.XX, 6, w.ZZ) < 0.04), P("light_glow"))
    for sx in (-1, 1):
        for sz in (-1, 1):
            box(w, C + sx * 16, C + sx * 16, L2.yf + 1, L2.yf + rh, C + sz * 16, C + sz * 16, P("pillar"))
    w.put(C, L2.yf + 1, C, P("spawner"))
    ex, ez = C - 24, C - 26
    surface_entrance(w, L1, ex, ez, 14, 7, ruins=4)
    w.forest(55, avoid=sq_foot(w, 23) | w.disc(ex, ez, 24) | w.rect(ex - 10, ex + 10, ez, ez + 40))
    c = cams(L1, L2, 16, rh, ex, ez, G + 6)
    return w, c


# ------------------------------------------------------------------ C: Collapsed labyrinth
def build_C():
    w = new_world(9)
    rh = 10
    L1, L2 = maze_levels(w, 23, 31, 15, rh, 18)
    L1.build(cracked=0.25)
    L1.torches(4)
    # cross-shaped hall: a 15 square heart with four arms, each arm ending on a solid wall (charge targets)
    yf = L2.yf
    heart = w.rect(C - 7, C + 7, C - 7, C + 7)
    arms = w.rect(C - 4, C + 4, C - 15, C + 15) | w.rect(C - 15, C + 15, C - 4, C + 4)
    hall = heart | arms
    from scipy import ndimage
    for y in range(yf + 1, yf + rh + 1):
        w.layer(y, w.rect(C - 16, C + 16, C - 16, C + 16), P("rock"))
    shell = ndimage.binary_dilation(hall, iterations=1) & ~hall
    for y in range(yf + 1, yf + rh + 1):
        w.clear(y, hall)
        w.layer(y, shell, P("wall_cracked") if y < yf + 3 else P("wall"))
    w.layer(yf + rh + 1, hall | shell, P("ceiling"))
    w.layer(yf, hall, P("boss_floor"))
    for dx, dz in ((0, 1), (0, -1), (1, 0), (-1, 0)):   # door at the side of each arm, end wall left solid
        x, z = C + dx * 12 + dz * 5, C + dz * 12 + dx * 5
        # passage from the arm's side out through the rock to the maze
        x1, z1 = x + dz * 13, z + dx * 13
        sc.hollow(w, min(x, x1) - abs(dx), max(x, x1) + abs(dx), yf + 1, yf + 3, min(z, z1) - abs(dz), max(z, z1) + abs(dz))
        w.layer(yf, w.rect(min(x, x1) - abs(dx), max(x, x1) + abs(dx), min(z, z1) - abs(dz), max(z, z1) + abs(dz)), P("floor"))
    for sx in (-1, 1):
        for sz in (-1, 1):
            giant_mushroom(w, C + sx * 6, yf + 1, C + sz * 6, 6, red=(sx * sz < 0), r=2)
    # rubble cones under a collapsed shaft over the heart; daylight comes down through it
    sc.hollow(w, C - 3, C + 3, yf + rh + 1, G + 4, C + 2, C + 7)
    for y in range(yf + 1, yf + 4):
        r = 4 - (y - yf)
        w.layer(y, w.disc(C, C + 5, r) & (hsh(w.XX, y, w.ZZ) < 0.8), P("wall_cracked"))
    w.put(C, yf + 1, C - 2, P("spawner"))
    # surface: a wide sinkhole of ruins, broken walls round it
    ex, ez = C - 24, C - 26
    surface_entrance(w, L1, ex, ez, 13, 6, ruins=14)
    for y in range(G - 6, G + 2):
        r = 6 + (y - (G - 6)) * 0.8
        w.clear(y, w.disc(C, C + 5, r) & (hsh(w.XX, y + 50, w.ZZ) < 0.92))
    w.layer(G - 7, w.disc(C, C + 5, 6), P("wall_cracked"))
    w.forest(55, avoid=sq_foot(w, 23) | w.disc(ex, ez, 22) | w.disc(C, C + 5, 16) | w.rect(ex - 10, ex + 10, ez, ez + 40))
    return w, cams(L1, L2, 15, rh, ex, ez, G + 6)


BUILDS = {"O": build_O, "A": build_A, "B": build_B, "C": build_C}

if __name__ == "__main__":
    sc.run("labyrinth", BUILDS, sys.argv[1:])
