"""Lich Tower option A, detail pass. Builds the approved spire with tower_blockouts.build_A (silhouette, proportions,
gatehouse, outer climb and crown untouched), then layers detail on top: buttresses between the climb's landings,
window frames and bars, corbel tables, clinging side turrets, a terrain skirt and graveyard yard, gatehouse portcullis,
furnished rooms inside the shaft, and the crown dressed as a throne room.

    python tools/tower_a2.py OUT_DIR [--views far,mid,wall,gate,cutaway,arena,plan] [--scale 0.5]
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402
from blockout_kit import FOUND, TRIM, hsh, wall_mix, toward, OPP  # noqa: E402
from tower_blockouts import C, build_A, below_normal, turret, rune_circle  # noqa: E402

G = 27
yA = G + 104
STAGES = [(G + 3, G + 40, 9), (G + 41, G + 70, 8), (G + 71, G + 94, 7)]
HY0, HY1 = G + 3, G + 86
A0 = math.pi / 2
TOTAL = 3.0 * 2 * math.pi
TAU = 2 * math.pi


def rt(y):
    for (s0, s1, r) in STAGES:
        if y <= s1:
            return r
    return 7


def helix_ys(a):
    s0 = (a - A0) % TAU
    return [HY0 + (HY1 - HY0) * (s0 + TAU * k) / TOTAL for k in range(4) if s0 + TAU * k <= TOTAL]


def helix_angle_at(y):
    return A0 + (y - HY0) * TOTAL / (HY1 - HY0)


def cell(a, rad, t=0.0):
    return (C + math.cos(a) * rad - math.sin(a) * t, C + math.sin(a) * rad + math.cos(a) * t)


def fac(x, z, cx=C, cz=C):
    return str(toward(int(round(x)) - cx, int(round(z)) - cz))


def pick(mix, x, y, z):
    if isinstance(mix, str):
        return mix
    names = [n for n, _ in mix]
    cw = np.cumsum([wt for _, wt in mix])
    k = int(np.searchsorted(cw / cw[-1], float(hsh(round(x), y, round(z), 3))))
    return names[min(k, len(names) - 1)]


def angd(A, a):
    return np.abs((A - a + math.pi) % TAU - math.pi)


class Detail:
    """writes that never touch the protected climb, turrets and arena volumes"""

    def __init__(self, w):
        self.w = w
        self.P = np.zeros(w.W.shape, bool)

    def prot(self, x, y, z):
        x, y, z = int(round(x)), int(round(y)), int(round(z))
        if self.w.inb(x, y, z):
            self.P[x, y, z] = True

    def put(self, x, y, z, mat, only_air=False):
        xi, yi, zi = int(round(x)), int(round(y)), int(round(z))
        if not self.w.inb(xi, yi, zi) or self.P[xi, yi, zi]:
            return
        self.w.put(xi, yi, zi, mat if isinstance(mat, str) else pick(mat, xi, yi, zi), only_air)

    def layer(self, y, mask, mat, only_air=False):
        if 0 <= y < self.w.Y:
            self.w.layer(y, mask & ~self.P[:, y, :], mat, only_air)

    def air(self, y):
        return self.w.W[:, y, :] == 0


# ------------------------------------------------------------------ protection
def protect(d):
    w = d.w
    for s in np.arange(0, TOTAL, 0.004):
        y = HY0 + (HY1 - HY0) * s / TOTAL
        a = A0 + s
        r = rt(y) + (1 if y < G + 7 else 0)
        yi = int(math.floor(y))
        for dd in (1, 2, 3):
            x, z = cell(a, r + dd)
            for yy in range(yi - 1, yi + 4):
                d.prot(x, yy, z)
    # bartizan rooms on the climb
    for k in (1, 2):
        s = k * TAU - 0.6
        y = int(HY0 + (HY1 - HY0) * s / TOTAL)
        a = A0 + s
        bx, bz = cell(a, rt(y) + 4)
        m = w.disc(bx, bz, 4.6)
        d.P[:, y - 8:y + 22, :] |= m[:, None, :]
    # stairhead turret and the crown volume
    sx, sz = cell(5 * math.pi / 4, 17)
    d.P[:, G + 90:, :] |= w.disc(sx, sz, 5.5)[:, None, :]
    d.P[:, yA:, :] |= w.disc(C, C, 22)[:, None, :]
    # gate passage and approach stair
    gz = C + 24
    d.P[:, :G + 9, :] |= w.rect(C - 3, C + 3, C + 14, gz + 1)[:, None, :]


# ------------------------------------------------------------------ big scale
def buttresses(d):
    """stepped pilaster buttresses on the eight ribs, filling the wall between passes of the climb"""
    w = d.w
    for k in range(8):
        a = math.pi / 8 + k * math.pi / 4
        ys = sorted(helix_ys(a))
        spans = [(G + 8, ys[0] - 2)] + [(ys[i] + 4, ys[i + 1] - 2) for i in range(len(ys) - 1)] + [(ys[-1] + 4, G + 83)]
        for b, t in spans:
            b, t = int(math.ceil(b)), int(math.floor(t))
            if t - b < 3:
                continue
            hanging = b > G + 8
            split = b + int((t - b) * 0.55)
            for y in range(b, t + 1):
                r = rt(y)
                for tt in (-1, 0, 1):
                    x, z = cell(a, r + 1, tt)
                    q = "deepslate_bricks" if (tt == 0 and (y // 2) % 3 == 0) else wall_mix(y, G)
                    d.put(x, y, z, q)
                x, z = cell(a, r + 2)
                if y <= split and not (hanging and y == b):
                    d.put(x, y, z, wall_mix(y, G))
                elif y == split + 1:
                    d.put(x, y, z, f"S:stone_brick:{fac(x, z)}:bottom")
            if hanging:
                r = rt(b)
                for tt in (-1, 0, 1):
                    x, z = cell(a, r + 1, tt)
                    d.put(x, b - 1, z, f"S:deepslate_brick:{fac(x, z)}:top", only_air=True)
                x, z = cell(a, r + 2)
                d.put(x, b, z, f"S:deepslate_brick:{fac(x, z)}:top")
            else:   # foot of the buttress: plinth block on the terrace
                for tt in (-1, 0, 1):
                    x, z = cell(a, 11, tt)
                    d.put(x, G + 3, z, "polished_andesite")
                x, z = cell(a, 12)
                d.put(x, G + 3, z, f"S:stone_brick:{fac(x, z)}:bottom")


def skirt_and_yard(d):
    """battered rubble skirt into the knoll, boulders, a small graveyard and a perimeter wall"""
    w = d.w
    for k in range(17, 23):
        ring = w.octa(C, C, k) & ~w.octa(C, C, k - 1)
        top = G - 2 - 2 * (k - 17)
        for x, z in zip(*np.nonzero(ring)):
            h = int(w.H[x, z])
            if h >= top:
                continue
            for y in range(h - 1, top):
                d.put(x, y, z, FOUND, only_air=True)
            d.put(x, top, z, f"S:cobblestone:{fac(x, z)}:bottom", only_air=True)
    rng = np.random.default_rng(23)
    for _ in range(26):
        a = rng.uniform(0, TAU)
        r = rng.uniform(18, 27)
        x, z = cell(a, r)
        if abs(x - C) < 7 and z > C:
            continue
        w._blob(x, w.H[int(x), int(z)] + 0.5, z, rng.uniform(1.0, 2.2), rng.uniform(0.7, 1.4), rng.uniform(1.0, 2.2),
                ["mossy_cobblestone", "stone", "cobblestone", "andesite"][rng.integers(4)], holes=0.3)
    # graves
    placed = []
    for _ in range(400):
        if len(placed) >= 18:
            break
        a = rng.uniform(0, TAU)
        r = rng.uniform(21, 29)
        x, z = int(round(C + math.cos(a) * r)), int(round(C + math.sin(a) * r))
        if (abs(x - C) < 7 and z > C) or (z > C + 16 and abs(x - C) < 15):
            continue
        if any((x - p) ** 2 + (z - q) ** 2 < 10 for p, q in placed):
            continue
        placed.append((x, z))
        out = fac(x, z)
        dx, dz = {"west": (1, 0), "east": (-1, 0), "north": (0, 1), "south": (0, -1)}[out]
        g = int(w.H[x, z])
        stone = "W:mossy_cobblestone" if hsh(x, 1, z) < 0.5 else "W:stone_brick"
        d.put(x, g + 1, z, stone)
        if hsh(x, 2, z) < 0.35:
            d.put(x, g + 2, z, "candle")
        for i in (1, 2):
            d.put(x + dx * i, int(w.H[x + dx * i, z + dz * i]), z + dz * i, "podzol" if i == 1 else "coarse_dirt")
    # perimeter wall with pillars
    ring = w.ring(C, C, 31, 1) & ~((np.abs(w.XX - C) < 4) & (w.ZZ > C))
    A = w.angle(C, C)
    for x, z in zip(*np.nonzero(ring)):
        g = int(w.H[x, z])
        seg = int((A[x, z] + math.pi) * 31 / 6)
        pillar = abs((A[x, z] + math.pi) * 31 / 6 - seg - 0.5) < 0.12
        if pillar:
            for y in range(g + 1, g + 3):
                d.put(x, y, z, wall_mix(y, G - 8))
            d.put(x, g + 3, z, "L:stone_brick:bottom")
            if seg % 2 == 0:
                d.put(x, g + 4, z, "soul_lantern")
        else:
            d.put(x, g + 1, z, "W:mossy_cobblestone" if hsh(x, 5, z) < 0.35 else "W:cobblestone", only_air=True)
    for x in (C - 4, C + 4):   # gate pillars of the yard
        z = C + 31
        g = int(w.H[x, z])
        for y in range(g + 1, g + 5):
            d.put(x, y, z, "stone_bricks" if y < g + 4 else "chiseled_stone_bricks")
        d.put(x, g + 5, z, "soul_lantern")


def clinging_turrets(w):
    """small side turrets with steep pointed roofs at the shaft foot, where the climb passes high overhead"""
    for a, fin in ((math.pi / 4, True), (0.0, False)):
        bx, bz = cell(a, 11.6)
        bx, bz = int(round(bx)), int(round(bz))
        turret(w, bx, bz, G + 3, G + 12, 2, G, roof_h=8, roof_r=3.4, windows=2, finial=fin)
        w.band(bx, bz, G + 7, w.ring(bx, bz, 3, 1))


# ------------------------------------------------------------------ mid scale
def windows_and_bands(d):
    w = d.w
    for i, (y0, y1, r) in enumerate(STAGES):
        rows = list(range(y0 + 5, y1 - 4, 9))
        for k in range(8):
            a = k * math.pi / 4
            for yy in rows:
                dark = not hsh(k, yy, 1) < 0.25
                ox, oz = cell(a, r)
                normal = "west" if abs(math.cos(a)) > abs(math.sin(a)) else "north"
                for y in range(yy, yy + 4):
                    if dark:
                        d.put(ox, y, oz, f"B:iron_bars:{normal}", only_air=True)
                    for t in (-1, 1):
                        x, z = cell(a, r + 1, t)
                        d.put(x, y, z, "W:stone_brick", only_air=True)
                for t in (-1, 0, 1):
                    x, z = cell(a, r + 1, t)
                    d.put(x, yy + 4, z, f"S:stone_brick:{fac(x, z)}:top", only_air=True)
                    d.put(x, yy - 1, z, f"S:stone_brick:{fac(x, z)}:top", only_air=True)
                x, z = cell(a, r)
                d.put(x, yy + 4, z, "chiseled_stone_bricks")
        # projecting string course between window rows, and a corbel table under the stage-top band
        ym = rows[len(rows) // 2] + 6
        if ym < y1 - 2:
            ring = w.ring(C, C, r + 1, 1)
            d.layer(ym, ring, TRIM, only_air=True)
            m = ring & d.air(ym - 1) & ~d.P[:, ym - 1, :]
            w.stairs_layer(ym - 1, m, C, C, "deepslate_brick", "top")
        A = w.angle(C, C)
        seg = np.floor((A + math.pi) * (r + 1) / 1.0).astype(int)
        m = w.ring(C, C, r + 1, 1) & (seg % 2 == 0) & d.air(y1 - 2) & ~d.P[:, y1 - 2, :]
        w.stairs_layer(y1 - 2, m, C, C, "stone_brick", "top")
        # chiselled course flush in the wall at each stage foot
        ring = w.ring(C, C, r, 1)
        for y in (y0 + 2,):
            sel = ring & np.isin(w.W[:, y, :], [w.m("stone_bricks"), w.m("mossy_stone_bricks"), w.m("cracked_stone_bricks")])
            d.layer(y, sel & (hsh(w.XX, y, w.ZZ) < 0.5), "chiseled_stone_bricks")
            d.layer(y, sel & (hsh(w.XX, y, w.ZZ) >= 0.5), "polished_andesite")


def climb_parapet(w):
    """crenellate the outer rail of the climb: full merlons alternate with slab crenels"""
    full, slab = w.m("deepslate_bricks"), w.m("L:deepslate_brick:bottom")
    for s in np.arange(0, TOTAL, 0.004):
        y = HY0 + (HY1 - HY0) * s / TOTAL
        a = A0 + s
        r = rt(y) + (1 if y < G + 7 else 0)
        yi = int(math.floor(y))
        x, z = cell(a, r + 3)
        xi, zi = int(round(x)), int(round(z))
        if w.W[xi, yi + 1, zi] in (full, slab):
            arc = s * (r + 3)
            w.W[xi, yi + 1, zi] = full if int(arc / 1.6) % 2 == 0 else slab


def gatehouse(w):
    gz = C + 24
    hb = int(w.H[C, gz])
    # portcullis, half raised
    for y in range(hb + 4, G + 8):
        for x in range(C - 2, C + 3):
            if w.get(x, y, gz + 1) == "air":
                w.put(x, y, gz + 1, "B:iron_bars:south")
    # voussoir arch surround standing proud of the wall
    for y in range(hb, G + 6):
        for x in (C - 3, C + 3):
            w.put(x, y, gz + 2, "polished_blackstone_bricks" if (y - hb) % 3 else "chiseled_polished_blackstone")
    for x in (C - 3, C - 2, C + 2, C + 3):
        w.put(x, G + 6, gz + 2, "polished_blackstone_bricks")
    for x in (C - 2, C - 1, C + 1, C + 2):
        w.put(x, G + 7, gz + 2, "polished_blackstone_bricks")
    w.put(C, G + 8, gz + 2, "chiseled_polished_blackstone")
    w.put(C - 1, G + 8, gz + 2, "S:polished_blackstone_brick:east:bottom")
    w.put(C + 1, G + 8, gz + 2, "S:polished_blackstone_brick:west:bottom")
    for y in range(hb, G + 7):     # second order of the arch, one block further out
        for x in (C - 4, C + 4):
            w.put(x, y, gz + 3, "polished_blackstone_bricks" if (y - hb) % 2 else "polished_blackstone")
    for x in range(C - 4, C + 5):
        if abs(x - C) >= 2:
            w.put(x, G + 7, gz + 3, "S:polished_blackstone_brick:south:bottom")
    for z in (gz - 6, gz - 3, gz):     # wall lanterns down the passage
        for x in (C - 2, C + 2):
            if w.get(x, hb + 2, z) == "air":
                w.put(x, hb + 2, z, "soul_lantern")
    w.put(C, G + 7, gz + 3, "iron_chain")
    w.put(C, G + 6, gz + 3, "soul_lantern")
    # machicolation gallery over the gate
    for x in range(C - 5, C + 6):
        w.put(x, G + 9, gz + 2, "S:deepslate_brick:north:top")
        w.put(x, G + 10, gz + 2, "deepslate_bricks" if x % 2 else "polished_deepslate")
        w.put(x, G + 11, gz + 2, "W:stone_brick" if (x - C) % 2 == 0 else "air")
    # banners and lanterns on the gate towers, slits, battered skirts
    for gx in (C - 8, C + 8):
        for y in range(G + 12, G + 15):
            w.put(gx, y, gz + 5, "N:red_wool:north")
        w.put(gx, G + 15, gz + 5, "S:deepslate_brick:north:top")
        for ang in (0.0, math.pi, math.pi * 0.25, math.pi * 0.75):
            w.window(gx, gz, ang, 4, 1, G + 2, 3, glass="dark_window")
        for y in range(int(w.H[gx, gz]) - 1, int(w.H[gx, gz]) + 2):
            w.layer(y, w.ring(gx, gz, 5, 1) & (w.W[:, y, :] == 0), FOUND)
        w.stairs_layer(int(w.H[gx, gz]) + 2, w.ring(gx, gz, 5, 1) & (w.W[:, int(w.H[gx, gz]) + 2, :] == 0), gx, gz,
                       "cobblestone", "bottom")
        w.band(gx, gz, G + 6, w.ring(gx, gz, 5, 1) & (w.W[:, G + 6, :] == 0))
    for x in (C - 4, C + 4):
        w.put(x, G + 5, gz + 2, "W:polished_blackstone")
        w.put(x, G + 6, gz + 2, "soul_lantern")
    # inner gate leaves, swung open against the passage walls
    for y in range(hb + 1, hb + 4):
        w.put(C - 2, y, gz - 1, "P:dark_oak_trapdoor:west")
        w.put(C + 2, y, gz - 1, "P:dark_oak_trapdoor:east")


# ------------------------------------------------------------------ small scale and the crown
def crown_dressing(w):
    # chains with soul lanterns under the flare, between the brackets
    for i in range(8):
        if i == 5:
            continue
        a = i * math.pi / 4
        x, z = cell(a, 14)
        for y in range(G + 97, G + 102):
            w.put(x, y, z, "iron_chain")
        w.put(x, G + 96, z, "soul_lantern")
    # banners hung from the parapet band on three diagonals
    for a in (math.pi / 4, 3 * math.pi / 4, 7 * math.pi / 4):
        for t in (-1, 1):
            x, z = cell(a, 18, t)
            side = fac(x, z)
            for y in range(yA - 4, yA - 1):
                w.put(x, y, z, f"N:{'black_wool' if t < 0 else 'gray_wool'}:{side}")


def arena(w):
    rr = np.hypot(w.XX - C, w.ZZ - C)
    A = w.angle(C, C)
    # phylactery dais on the centre rune
    w.put(C, yA + 1, C, "chiseled_polished_blackstone")
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        w.put(C + dx, yA + 1, C + dz, f"S:polished_blackstone_brick:{fac(C + dx, C + dz)}:bottom")
    w.put(C, yA + 2, C, "gold_block")
    w.put(C, yA + 3, C, "phylactery")
    for dx, dz in ((2, 2), (-2, 2), (2, -2), (-2, -2)):
        w.put(C + dx, yA + 1, C + dz, "W:polished_blackstone")
        w.put(C + dx, yA + 2, C + dz, "candle")
    # throne against the north pylon on a two-step dais, red runner to the phylactery
    for x in range(C - 4, C + 5):
        for z in (C - 15, C - 14, C - 13):
            w.put(x, yA + 1, z, "polished_blackstone_bricks")
        w.put(x, yA + 1, C - 12, "S:polished_blackstone_brick:north:bottom")
    for x in range(C - 3, C + 4):
        w.put(x, yA + 2, C - 15, "polished_blackstone_bricks")
        w.put(x, yA + 2, C - 14, "S:polished_blackstone_brick:north:bottom")
    for x in (C - 4, C + 4):
        for y in range(yA + 2, yA + 7):
            w.put(x, y, C - 15, "polished_blackstone_bricks" if y < yA + 6 else "chiseled_polished_blackstone")
        w.put(x, yA + 7, C - 15, "soul_lantern")
    w.put(C, yA + 3, C - 15, "S:polished_blackstone_brick:north:bottom")
    for x in (C - 1, C + 1):
        w.put(x, yA + 3, C - 15, "L:polished_blackstone:bottom")
    for y in range(yA + 3, yA + 9):
        for x in (C - 1, C, C + 1):
            if y >= yA + 4 and (x == C or y < yA + 8):
                w.put(x, y, C - 16, "chiseled_polished_blackstone" if y in (yA + 4, yA + 7) else "polished_blackstone_bricks")
    w.put(C, yA + 9, C - 16, "gold_block")
    w.put(C - 1, yA + 8, C - 16, "S:polished_blackstone_brick:east:bottom")
    w.put(C + 1, yA + 8, C - 16, "S:polished_blackstone_brick:west:bottom")
    for x in (C - 3, C - 2, C + 2, C + 3):
        for y in range(yA + 3, yA + 7):
            w.put(x, y, C - 16, "N:red_wool:south")
    for x in (C - 3, C + 3):
        w.put(x, yA + 2, C - 13, "candle")
    # soul lanterns hung on chains from the inner face of each pylon, light falling onto the floor
    for i in range(4):
        a = i * math.pi / 2
        x, z = cell(a, 16)
        w.put(x, yA + 12, z, f"S:deepslate_brick:{OPP[fac(x, z)]}:top")
        for y in range(yA + 9, yA + 12):
            w.put(x, y, z, "iron_chain")
        w.put(x, yA + 8, z, "soul_lantern")
    keep = {w.m("rune"), w.m("chiseled_polished_blackstone")}
    for z in range(C - 11, C - 2):
        for x in range(C - 2, C + 3):
            if w.W[x, yA, z] not in keep:
                w.put(x, yA, z, "red_wool" if abs(x - C) < 2 else "polished_blackstone_bricks")
    # candle posts ringing the floor for the soul storm
    for i in range(20):
        a = i * TAU / 20 + 0.05
        if angd(a, 3 * math.pi / 2) < 0.35 or angd(a, 5 * math.pi / 4) < 0.4:
            continue
        x, z = cell(a, 14.6)
        w.put(x, yA + 1, z, "W:polished_blackstone")
        w.put(x, yA + 2, z, "candle")
        for t in (-1, 1):
            x2, z2 = cell(a, 15.4, t)
            if w.get(x2, yA + 1, z2) == "air":
                w.put(x2, yA + 1, z2, "candle")
    # skulls and bone at the foot of each rune pylon
    for i in range(4):
        a = i * math.pi / 2
        x, z = cell(a, 15.2)
        w.put(x, yA + 1, z, "bone_block")


# ------------------------------------------------------------------ interior rooms
ROOMS = [  # floor y, kind
    (G + 3, "crypt"), (G + 12, "library"), (G + 22, "gallery"), (G + 31, "library"),
    (G + 41, "alchemy"), (G + 51, "study"), (G + 61, "cells"), (G + 71, "ritual"),
]


def rooms(w):
    A = w.angle(C, C)
    win = np.zeros(A.shape, bool)
    for k in range(8):
        win |= angd(A, k * math.pi / 4) < 0.24
    floors = [f for f, _ in ROOMS] + [G + 85]
    for idx, (f, kind) in enumerate(ROOMS):
        r = rt(f + 1)
        ri = r - 2
        inside = w.disc(C, C, ri)
        top = floors[idx + 1] - 1
        da = helix_angle_at(f)
        # floor, beams under the floor above
        if kind == "crypt":
            w.layer(f, inside, (("deepslate_tiles", 0.7), ("cracked_deepslate_tiles", 0.3)))
        elif kind == "ritual":
            w.layer(f, inside, (("polished_deepslate", 0.6), ("deepslate_tiles", 0.4)))
        else:
            w.layer(f, inside, "dark_oak_planks")
        nxt = floors[idx + 1]
        w.layer(nxt, w.disc(C, C, rt(nxt + 1) - 2), "dark_oak_planks")
        w.layer(nxt - 1, w.disc(C, C, rt(nxt + 1) - 2) & ((np.abs(w.XX - C) < 1) | (np.abs(w.ZZ - C) < 1)), "log_dark_oak")
        # doorway from the climb
        for rad in np.arange(ri - 0.5, r + 1.6, 0.5):
            x, z = cell(da, rad)
            for y in range(f + 1, f + 4):
                w.put(x, y, z, "air")
        door = angd(A, da) < 0.4
        wall = w.ring(C, C, ri, 1) & ~win & ~door
        if kind in ("library", "gallery", "study"):
            hgt = 4 if kind == "library" else 2
            for y in range(f + 1, min(f + 1 + hgt, top)):
                w.layer(y, wall & ((hsh(w.XX, y, w.ZZ) < 0.8) | (y == f + 1)), "bookshelf", only_air=True)
        if kind == "library":
            w.put(C, f + 1, C, "lectern")
            for dx in (-2, 2):
                w.put(C + dx, f + 1, C, "L:dark_oak:top")
                w.put(C + dx, f + 2, C, "candle")
        if kind == "gallery":
            pics = ["painting/skull_and_roses", "painting/wither", "painting/burning_skull", "painting/void",
                    "painting/wanderer", "painting/graham", "painting/bust", "painting/skeleton"]
            for i in range(8):
                a = math.pi / 8 + i * math.pi / 4
                if angd(a, da) < 0.5:
                    continue
                x, z = cell(a, ri)
                for y in (f + 3, f + 4):
                    w.put(x, y, z, f"P:{pics[i]}:{OPP[fac(x, z)]}")
        if kind in ("gallery", "study"):
            for z in range(C - ri + 1, C + ri):
                if w.get(C, f, z) == "dark_oak_planks":
                    w.put(C, f, z, "red_wool")
        if kind == "study":
            for dx in (-1, 0, 1):
                w.put(C + dx, f + 1, C - 2, "L:dark_oak:top")
            w.put(C, f + 1, C - 1, "S:dark_oak:south:bottom")
            w.put(C, f + 2, C - 2, "candle")
            w.put(C + 1, f + 2, C - 2, "lectern")
            for a in (math.pi / 8, 9 * math.pi / 8):
                x, z = cell(a, ri)
                for y in range(f + 3, f + 6):
                    w.put(x, y, z, f"N:red_wool:{OPP[fac(x, z)]}")
        if kind == "alchemy":
            for i in range(6):
                a = i * TAU / 6 + 0.3
                if angd(a, da) < 0.5:
                    continue
                x, z = cell(a, ri - 1)
                w.put(x, f + 1, z, ["cauldron", "brewing_stand", "barrel"][i % 3])
            w.put(C, f + 1, C, "soul_campfire")
            w.put(C, f + 2, C, "cauldron")
            for y in range(f + 1, f + 4):
                w.layer(y, wall & (hsh(w.XX, y, w.ZZ, 2) < 0.5), "chiseled_bookshelf", only_air=True)
                w.layer(y, wall & (hsh(w.XX, y, w.ZZ, 2) >= 0.5) & (y == f + 1), "barrel", only_air=True)
        if kind == "cells":
            for t in (-2, 2):
                for z in range(C - ri + 1, C + ri):
                    for y in range(f + 1, f + 4):
                        if w.get(C + t, y, z) == "air" and abs(z - C) > 0:
                            w.put(C + t, y, z, "B:iron_bars:west")
            for x, z in ((C - 4, C - 3), (C + 4, C + 2), (C - 3, C + 4)):
                w.put(x, top, z, "cobweb")
                w.put(x, top - 1, z, "iron_chain")
        if kind in ("crypt", "ritual"):
            for dx, dz in ((3, 3), (-3, 3), (3, -3), (-3, -3)):
                for y in range(f + 1, f + 6 if kind == "ritual" else top + 1):
                    w.put(C + dx, y, C + dz, "bone_block")
                w.put(C + dx, f + 1, C + dz + (1 if dz < 0 else -1), "candle")
        if kind == "crypt":
            for a in (0.2, 1.9, 3.5, 4.4):
                if angd(a, da) < 0.6:
                    continue
                x0, z0 = cell(a, ri - 1.5)
                x1, z1 = cell(a, ri - 2.5)
                for x, z in ((x0, z0), (x1, z1)):
                    w.put(x, f + 1, z, "polished_blackstone")
                    w.put(x, f + 2, z, "L:polished_blackstone:bottom")
            w.put(C, top, C, "iron_chain")
            w.put(C, top - 1, C, "soul_lantern")
            for x, z in ((C - 5, C - 2), (C + 4, C + 4), (C + 2, C - 5)):
                w.put(x, top, z, "cobweb")
        if kind == "ritual":
            rune_circle(w, C, f, C, 2)
            w.candles(w.disc(C, C, ri) & ~w.disc(C, C, 3.5), f + 1, 0.25)
        else:
            # chandelier
            w.put(C, top, C, "iron_chain")
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                w.put(C + dx, top - 1, C + dz, "L:dark_oak:top")
                w.put(C + dx, top, C + dz, "candle")
        # light: candles on window sills inside
        w.candles(w.ring(C, C, ri, 1) & win, f + 1, 0.4, seed=idx)


# ------------------------------------------------------------------ build
def build_A2():
    w, info = build_A()
    d = Detail(w)
    protect(d)
    skirt_and_yard(d)
    buttresses(d)
    windows_and_bands(d)
    clinging_turrets(w)
    climb_parapet(w)
    gatehouse(w)
    rooms(w)
    crown_dressing(w)
    arena(w)
    gz = C + 24
    info["cams"] = {
        "far": {"eye": (C + 42, 52, 236), "target": (C, G + 60, C), "fov": 60, "fog": 260},
        "mid": {"eye": (C + 96, G + 64, C + 100), "target": (C, G + 66, C), "fov": 58},
        "wall": {"eye": (C + 46, G + 42, C + 22), "target": (C + 4, G + 40, C + 2), "fov": 42},
        "gate": {"eye": (C + 9, G + 15, C + 50), "target": (C, G + 8, C + 24), "fov": 56},
        "cutaway": {"eye": (C - 44, G + 32, C + 14), "target": (C, G + 30, C), "fov": 64, "amb": 0.55,
                    "cut": (C - 40, C, G + 4, yA - 8, C - 30, C + 31)},
        "arena": {"eye": (C + 20, yA + 24, C + 27), "target": (C - 2, yA + 2, C - 2), "fov": 70},
    }
    labels = [lab for lab in info["labels"] if not lab[1].startswith("5")]
    names = {"crypt": "crypt", "library": "library", "gallery": "gallery", "alchemy": "alchemy", "study": "study",
             "cells": "cells", "ritual": "ritual room"}
    for f, kind in ROOMS:
        labels.append(((C, f + 3, C), names[kind]))
    labels.append(((C, G + 92, C), "inner stair"))
    info["labels"] = labels
    info["title"] = "A  Necromancer's Spire, detail pass"
    return w, info


VIEWS = ("far", "mid", "wall", "gate", "cutaway", "arena", "plan")


def main():
    below_normal()
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    args = sys.argv[2:]
    scale = float(args[args.index("--scale") + 1]) if "--scale" in args else 1.0
    views = args[args.index("--views") + 1].split(",") if "--views" in args else list(VIEWS)
    import voxel_render as vr
    import plan_sketch
    w, info = build_A2()
    G_ = vr.Grid(w)
    for v in views:
        if v == "plan":
            plan_sketch.draw(w, info, "A").save(os.path.join(out, "lich_A2_plan.png"))
        else:
            cam = dict(info["cams"][v])
            kw = {k: cam.pop(k) for k in ("fog", "amb", "interior_floor", "exposure", "sun") if k in cam}
            GG = G_
            if "cut" in cam:
                x0, x1, y0, y1, z0, z1 = cam.pop("cut")
                keep = w.W.copy()
                w.W[x0:x1, y0:y1, z0:z1] = 0
                GG = vr.Grid(w)
                w.W = keep
            img = vr.render_view(GG, cam, W=int(1600 * scale), H=int(900 * scale), **kw)
            img.save(os.path.join(out, f"lich_A2_{v}.png"), optimize=True)
        print(v, flush=True)


if __name__ == "__main__":
    main()
