"""Hedge Maze revamp directions for the Keeper: the original's square maze of hedge walls on grass with jack
o'lanterns tucked into the hedges and chests and spawners in dead ends, rebuilt bigger around a central clearing
with the Keeper's altar.

    python tools/struct_a_hedge.py [A B C] [--scale 1.0]

Fight rules kept in every option: hedge walls one block thick (the Keeper opens them), corridors three wide (it
shuts them), hedges no taller than six, long straight runs for the lunge, plenty of corners to break line of sight,
lights the Expert Keeper can snuff out, and open ground at the centre for its altar.
O is a rough stand-in for the original at its old size (about 50 across), shown beside each option.
"""
import math
import sys

import numpy as np
from scipy import ndimage

import struct_a_common as sc
from struct_a_common import World, box, hsh

C, G = 100, 20
PITCH, TH = 4, 1   # 3-wide corridors between 1-thick hedges

# role: (default block in game, vanilla stand-in drawn here, stairs/slab base)
P = sc.Palette({
    "hedge": ("twilightforest:hedge", (("hedge", 0.92), ("hedge_dark", 0.08)), "oak"),
    "hedge_old": ("twilightforest:hedge", (("hedge_dark", 0.6), ("hedge", 0.4)), "oak"),
    "floor": ("minecraft:grass_block", (("grass_block", 0.88), ("moss_block", 0.06), ("coarse_dirt", 0.06)), "stone_brick"),
    "floor_worn": ("minecraft:coarse_dirt", (("coarse_dirt", 0.5), ("grass_block", 0.3), ("moss_block", 0.2)), "stone_brick"),
    "path": ("minecraft:mossy_cobblestone", (("mossy_cobblestone", 0.5), ("cobblestone", 0.3), ("grass_block", 0.2)), "cobblestone"),
    "wall": ("minecraft:mossy_stone_bricks", (("mossy_stone_bricks", 0.5), ("stone_bricks", 0.35), ("cracked_stone_bricks", 0.15)), "stone_brick"),
    "trim": ("minecraft:chiseled_stone_bricks", "chiseled_stone_bricks", "stone_brick"),
    "pillar": ("minecraft:stone_bricks", "stone_bricks", "stone_brick"),
    "roof": ("minecraft:dark_oak_planks", "dark_oak_planks", "dark_oak"),
    "post": ("minecraft:dark_oak_fence", "log_dark_oak", "dark_oak"),
    "altar": ("minecraft:polished_andesite", "polished_andesite", "polished_andesite"),
    "altar_top": ("minecraft:chiseled_stone_bricks", "chiseled_stone_bricks", "smooth_stone"),
    "light": ("minecraft:jack_o_lantern", "jack_o_lantern", "stone_brick"),
    "light_hung": ("minecraft:lantern", "lantern", "stone_brick"),
    "chest": ("minecraft:chest", "chest", "oak"),
    "spawner": ("minecraft:spawner", "spawner", "stone_brick"),
    "tree_log": ("minecraft:dark_oak_log", "log_dark_oak", "dark_oak"),
    "tree_leaves": ("minecraft:dark_oak_leaves", "hedge_dark", "dark_oak"),
})


def new_world(half, seed, amp=2.2):
    w = World(200, 80, 200, seed=seed)
    sc.flat_ground(w, G, amp=amp, r_flat=half + 3)
    return w


def sq(w, h):
    return w.rect(C - h, C + h, C - h, C + h)


def keep_out(w, half, pad):
    m = sq(w, half + pad)
    m[C - 12:C + 13, C + half:C + half + 30] = True   # open approach to the south gate
    return m


class Maze:
    """cell maze on a square grid; n cells per side, 1-thick hedges, 3-wide corridors"""

    def __init__(self, w, n, seed, loops=0.12, clear_r=0.0, avenues=(), gates=("n", "s", "e", "w")):
        self.w, self.n = w, n
        self.span = n * PITCH + TH
        self.ox = C - self.span // 2
        mid = n // 2
        keep = []
        if clear_r:
            keep = [(i, j) for i in range(n) for j in range(n)
                    if math.hypot(self.cx(i) - C, self.cx(j) - C) < clear_r - 1]
        e, s = sc.maze(n, n, seed, loops=loops, keep_open=keep)
        for a in avenues:   # straight lunge runs: a whole row / column of cells left open
            kind, k = a
            if kind == "row":
                e[:n - 1, k] = False
            else:
                s[k, :n - 1] = False
        self.east, self.south = e, s
        g = [(side, mid) for side in gates]
        m2 = sc.maze_walls(n, n, PITCH, TH, e, s, outer=True, gates=g)
        self.mask = sc.place2d(w, self.ox, self.ox, m2)
        if clear_r:
            self.mask &= ~w.disc(C, C, clear_r)
        self.keep = set(keep)

    def cx(self, i):
        """world centre of cell i along either axis"""
        return self.ox + i * PITCH + TH + (PITCH - TH) // 2

    def walls_of(self, i, j):
        n = self.n
        wl = [i == 0 or self.east[i - 1, j], i == n - 1 or self.east[i, j],
              j == 0 or self.south[i, j - 1], j == n - 1 or self.south[i, j]]
        return wl

    def dead_ends(self):
        out = []
        for i in range(self.n):
            for j in range(self.n):
                if (i, j) in self.keep:
                    continue
                if sum(self.walls_of(i, j)) == 3:
                    out.append((i, j))
        return out

    def junctions(self):
        return [(i, j) for i in range(self.n) for j in range(self.n)
                if (i, j) not in self.keep and sum(self.walls_of(i, j)) <= 1]

    def build(self, hh, mat=None, ragged=0.0):
        w, m = self.w, self.mask
        mat = mat or P("hedge")
        for y in range(G + 1, G + hh + 1):
            w.layer(y, m, mat)
        if ragged:   # uneven old tops, never above the cap of six
            r = m & (hsh(w.XX, 3, w.ZZ) < ragged)
            w.layer(G + hh + 1, r, mat)

    def jack_lanterns(self, hh, share=0.035, seed=1):
        """jack o'lanterns tucked into the hedge faces, like the original"""
        w, m = self.w, self.mask
        face = m & ~ndimage.binary_erosion(m, border_value=1) & (hsh(w.XX, 77 + seed, w.ZZ) < share)
        w.layer(G + 2, face, P("light"))

    def loot(self, chest_share=0.55, spawner_share=0.25, seed=3):
        rng = np.random.default_rng(seed)
        for (i, j) in self.dead_ends():
            r = rng.random()
            x, z = self.cx(i), self.cx(j)
            if r < chest_share:
                self.w.put(x, G + 1, z, P("chest"))
            elif r < chest_share + spawner_share:
                self.w.put(x, G + 1, z, P("spawner"))

    def post_lights(self, hh, mat=None, every=1):
        """a light on the hedge post at the north-west corner of each junction"""
        mat = mat or P("light_hung")
        for k, (i, j) in enumerate(self.junctions()):
            if k % every:
                continue
            x, z = self.ox + i * PITCH, self.ox + j * PITCH
            self.w.put(x, G + hh + 1, z, mat)


def altar(w, cx, cz, y, ring_r=0, ring_mat=None):
    box(w, cx - 2, cx + 2, y, y, cz - 2, cz + 2, P.slab("altar", "bottom"))
    box(w, cx - 1, cx + 1, y, y, cz - 1, cz + 1, P("altar"))
    box(w, cx - 1, cx + 1, y + 1, y + 1, cz - 1, cz + 1, P.slab("altar_top", "bottom"))
    w.put(cx, y + 1, cz, P("altar_top"))
    if ring_r:
        for k in range(8):
            a = k * math.pi / 4 + math.pi / 8
            x, z = int(round(cx + math.cos(a) * ring_r)), int(round(cz + math.sin(a) * ring_r))
            w.put(x, y, z, P("post"))
            w.put(x, y + 1, z, P("post"))
            w.put(x, y + 2, z, ring_mat or P("light"))


def lawn(w, half):
    w.layer(G, sq(w, half), P("floor"))


def cams(half, clear_r, hh, entr_dz=0):
    return {
        "overview": {"eye": (C + half * 0.95 + 16, G + half * 0.85 + 18, C + half * 1.15 + 28),
                     "target": (C - 2, G - 2, C - 4), "fov": 56, "fog": 420},
        "arena": ({"eye": (C + clear_r * 0.45, G + hh + 6, C + clear_r * 1.05), "target": (C - 2, G + 1, C - 3), "fov": 74}
                  if clear_r else
                  {"eye": (C + 9, G + hh + 6, C + 12), "target": (C - 4, G, C - 6), "fov": 70}),
        "entrance": {"eye": (C + 6, G + 4, C + half + 16 + entr_dz), "target": (C, G + 2, C + half - 6), "fov": 64},
    }


# ------------------------------------------------------------------ O: the original, rough, old size
def build_O():
    n = 13
    half = (n * PITCH + TH) // 2
    w = new_world(half, 5)
    lawn(w, half)
    mz = Maze(w, n, seed=2, loops=0.05)
    mz.build(3)
    mz.jack_lanterns(3)
    mz.loot()
    w.forest(55, avoid=keep_out(w, half, 6))
    return w, cams(half, 0, 3)


# ------------------------------------------------------------------ A: Classic, bigger
def build_A():
    n = 21
    half = (n * PITCH + TH) // 2
    w = new_world(half, 7)
    lawn(w, half)
    mid = n // 2
    mz = Maze(w, n, seed=11, loops=0.14, clear_r=11,
              avenues=(("row", 2), ("row", n - 3), ("col", 2), ("col", n - 3)))
    mz.build(4)
    mz.jack_lanterns(4, share=0.03)
    mz.post_lights(4, P("light"), every=2)
    mz.loot()
    # clearing: worn ring path round the altar
    w.layer(G, w.ring(C, C, 7, 2), P("floor_worn"))
    altar(w, C, C, G + 1, ring_r=8)
    # gate posts: hedge piers topped with jack o'lanterns at each of the four gates
    for dx, dz in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        for s in (-1, 1):
            gx = C + dx * (half) + (s * 2 if dz else 0)
            gz = C + dz * (half) + (s * 2 if dx else 0)
            box(w, gx, gx, G + 1, G + 5, gz, gz, P("hedge"))
            w.put(gx, G + 6, gz, P("light"))
    w.forest(55, avoid=keep_out(w, half, 6))
    return w, cams(half, 11, 4)


# ------------------------------------------------------------------ B: Walled garden maze
def build_B():
    n = 19
    half = (n * PITCH + TH) // 2
    wh = half + 4
    w = new_world(wh, 9)
    lawn(w, wh)
    mz = Maze(w, n, seed=21, loops=0.12, clear_r=12,
              avenues=(("row", n // 2), ("col", n // 2)))
    mz.build(5)
    mz.jack_lanterns(5, share=0.025)
    mz.loot()
    # cross avenues paved through the maze
    av = (~mz.mask) & sq(w, half) & (w.rect(C - 1, C + 1, C - half, C + half) | w.rect(C - half, C + half, C - 1, C + 1))
    w.layer(G, av & ~w.disc(C, C, 12), P("path"))
    # low garden wall with coping and gate arches
    ring = sq(w, wh) & ~sq(w, wh - 1)
    for y in range(G + 1, G + 3):
        w.layer(y, ring, P("wall"))
    w.layer(G + 3, ring, P.slab("wall"))
    for dx, dz in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        gx, gz = C + dx * wh, C + dz * wh
        gap = w.rect(gx - 2, gx + 2, gz - 2, gz + 2)
        for y in range(G + 1, G + 4):
            w.clear(y, gap & ring)
        for s in (-1, 1):
            px = gx + (s * 3 if dz else 0)
            pz = gz + (s * 3 if dx else 0)
            box(w, px, px, G + 1, G + 6, pz, pz, P("pillar"))
            w.put(px, G + 7, pz, P("light"))
        a0 = (gx - 3, gz) if dz else (gx, gz - 3)
        a1 = (gx + 3, gz) if dz else (gx, gz + 3)
        w.line((a0[0], G + 6, a0[1]), (a1[0], G + 6, a1[1]), P("trim"))
        w.put(gx, G + 5, gz, P("light_hung"))
    # corner gazebos: stone posts, dark wood pyramid roof, a lantern hanging inside
    for sx in (-1, 1):
        for sz in (-1, 1):
            gx, gz = C + sx * (wh - 3), C + sz * (wh - 3)
            box(w, gx - 3, gx + 3, G, G, gz - 3, gz + 3, P("altar"))
            for px in (-3, 3):
                for pz in (-3, 3):
                    box(w, gx + px, gx + px, G + 1, G + 4, gz + pz, gz + pz, P("pillar"))
            for k in range(4):
                box(w, gx - 4 + k, gx + 4 - k, G + 5 + k, G + 5 + k, gz - 4 + k, gz + 4 - k, P("roof"))
            w.put(gx, G + 9, gz, P("trim"))
            w.put(gx, G + 4, gz, P("light_hung"))
            for y in range(G + 1, G + 6):   # the maze gives way around them
                w.clear(y, w.rect(gx - 4, gx + 4, gz - 4, gz + 4) & ~w.rect(gx - 3, gx + 3, gz - 3, gz + 3) & mz.mask)
                w.clear(y, w.rect(gx - 2, gx + 2, gz - 2, gz + 2))
    # sunken central garden: two steps down, stone rim, altar in the middle, lantern posts
    for y in range(G - 1, G + 1):
        w.clear(y, w.disc(C, C, 10))
    w.layer(G - 2, w.disc(C, C, 10), P("floor"))
    w.layer(G - 2, w.ring(C, C, 4, 1), P("path"))
    for y in (G - 1, G):
        w.layer(y, w.ring(C, C, 11 + (y - G + 1), 1), P("wall"))
    w.layer(G, w.ring(C, C, 10, 1), P.slab("wall", "top"))
    for dx, dz in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        for k in range(2):
            x, z = C + dx * (10 - k), C + dz * (10 - k)
            fac = {(0, 1): "north", (0, -1): "south", (1, 0): "west", (-1, 0): "east"}[(dx, dz)]
            box(w, x - (1 if dz else 0), x + (1 if dz else 0), G - 1 - k, G - 1 - k,
                z - (1 if dx else 0), z + (1 if dx else 0), P.stair("wall", fac))
            sc.hollow(w, x - (1 if dz else 0), x + (1 if dz else 0), G - k, G, z - (1 if dx else 0), z + (1 if dx else 0))
    altar(w, C, C, G - 1, ring_r=7, ring_mat=P("light_hung"))
    w.forest(50, avoid=keep_out(w, wh, 6))
    return w, cams(wh, 12, 5, entr_dz=2)


# ------------------------------------------------------------------ C: Dark grove maze
def build_C():
    n = 19
    half = (n * PITCH + TH) // 2
    w = new_world(half, 13)
    lawn(w, half)
    w.layer(G, sq(w, half) & (hsh(w.XX, 41, w.ZZ) < 0.25), P("floor_worn"))
    mz = Maze(w, n, seed=31, loops=0.16, clear_r=12, avenues=(("row", 3), ("col", n - 4)))
    mz.build(6, mat=P("hedge_old"))
    mz.jack_lanterns(6, share=0.02)
    mz.loot(seed=5)
    # dark oaks growing out of the hedge lines, canopies over the corridors
    rng = np.random.default_rng(4)
    idx = np.argwhere(mz.mask & ~ndimage.binary_dilation(w.disc(C, C, 13), iterations=2))
    pick = idx[rng.choice(len(idx), 18, replace=False)]
    for x, z in pick:
        h = int(rng.integers(11, 16))
        for y in range(G + 1, G + h):
            w.put(x, y, z, P("tree_log"))
        cy = G + h
        for dx in range(-4, 5):
            for dz in range(-4, 5):
                for dy in range(-1, 3):
                    if dx * dx + dz * dz + (dy * 2) ** 2 < 18 and hsh(x + dx, cy + dy, z + dz) > 0.18:
                        w.put(x + dx, cy + dy, z + dz, P("tree_leaves"), only_air=True)
        # a lantern hung from the lowest bough
        w.put(x + 1, cy - 2, z, P("light_hung"))
    # the great tree: thick trunk behind the altar, a crown over the whole clearing
    tx, tz = C, C - 7
    for y in range(G + 1, G + 22):
        r = 2.2 if y < G + 4 else 1.6
        w.layer(y, w.disc(tx, tz, r), P("tree_log"))
    for k in range(6):   # roots
        a = k * math.pi / 3 + 0.3
        for t in range(2, 7):
            w.put(tx + math.cos(a) * t, G + (1 if t < 5 else 0), tz + math.sin(a) * t, P("tree_log"))
    for k in range(5):   # boughs
        a = k * 2 * math.pi / 5 + 0.5
        w.line((tx, G + 16, tz), (tx + math.cos(a) * 11, G + 19, tz + math.sin(a) * 11), P("tree_log"))
    for y in range(G + 17, G + 26):
        r = 15 - abs(y - (G + 20)) * 1.6
        crown = w.disc(C, C - 3, r) & (hsh(w.XX, y, w.ZZ) > 0.12)
        w.layer(y, crown, P("tree_leaves"), only_air=True)
    altar(w, C, C + 1, G + 1)
    for k in range(6):   # lanterns hanging under the crown round the clearing
        a = k * math.pi / 3
        w.put(C + math.cos(a) * 9, G + 14, C - 3 + math.sin(a) * 9, P("light_hung"))
    w.forest(70, avoid=keep_out(w, half, 3))
    c = cams(half, 12, 6)
    c["arena"] = {"eye": (C + 9, G + 5, C + 11), "target": (C - 1, G + 6, C - 6), "fov": 78}
    return w, c


BUILDS = {"O": build_O, "A": build_A, "B": build_B, "C": build_C}

if __name__ == "__main__":
    sc.run("hedge_maze", BUILDS, sys.argv[1:])
