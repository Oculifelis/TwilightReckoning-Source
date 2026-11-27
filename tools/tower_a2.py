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


# ------------------------------------------------------------------ gatehouse options (round 3)
MOSS = (("mossy_stone_bricks", 0.42), ("cracked_stone_bricks", 0.3), ("stone_bricks", 0.16), ("mossy_cobblestone", 0.12))
GZ = C + 24


def gate_floor(w):
    return int(w.H[C, GZ])


def step_y(w, z):
    """walking block height of the approach line at z: plinth top down to the gate floor"""
    return max(gate_floor(w), G + 2 - (z - (C + 15)))


def approach(w, mix=None, z_end=None, walls=True):
    """stair from the plinth down to the gate floor, on the passage line to the climb"""
    hb = gate_floor(w)
    z_end = z_end or GZ + 3
    for x in range(C - 2, C + 3):          # open the plinth parapet where the line arrives
        for z in (C + 14, C + 15, C + 16):
            for y in range(G + 3, G + 8):
                w.put(x, y, z, "air")
    for z in range(C + 16, z_end + 1):
        y = step_y(w, z)
        stair = hb < y < G + 2
        for x in range(C - 2, C + 3):
            for yy in range(int(w.H[x, z]) - 1, y):
                w.put(x, yy, z, pick(mix, x, yy, z) if mix else ("cobblestone" if hsh(x, yy, z) > 0.6 else "stone_bricks"))
            if stair:
                w.put(x, y, z, "S:stone_brick:north:bottom")
            else:
                w.put(x, y, z, "stone_bricks" if hsh(x, 9, z) > 0.3 else "mossy_stone_bricks")
            for yy in range(y + 1, y + 5):
                w.put(x, yy, z, "air")
        if walls:
            for x in (C - 3, C + 3):
                for yy in range(int(w.H[x, z]) - 1, y + 1):
                    w.put(x, yy, z, pick(mix, x, yy, z) if mix else pick(wall_mix(yy, G), x, yy, z))
                w.put(x, y + 1, z, "W:mossy_stone_brick" if mix else "W:stone_brick")


def pointed_open(half, h):
    """(dx, dy) cells of a pointed arch opening, dy from 0 at the sill"""
    cells = set()
    spring = h - 2 - half
    for dy in range(h):
        hw = half if dy <= spring else max(half - (dy - spring), 0)
        if dy == h - 1:
            hw = 0
        for dx in range(-hw, hw + 1):
            cells.add((dx, dy))
    return cells


def arch_ring(O):
    ring = set()
    for (dx, dy) in O:
        for ex in (-1, 0, 1):
            for ey in (-1, 0, 1):
                c = (dx + ex, dy + ey)
                if c not in O and c[1] >= 0:
                    ring.add(c)
    return ring


def arch(w, cx, y0, z_back, z_face, half, h, proud=True, portcullis_z=None, port_from=3):
    """cut a pointed arch passage and frame its face with voussoirs standing one block proud"""
    O = pointed_open(half, h)
    for (dx, dy) in O:
        for z in range(min(z_back, z_face), max(z_back, z_face) + 1):
            w.put(cx + dx, y0 + dy, z, "air")
    ring = arch_ring(O)
    cy = h - 2 - half
    top = max(c[1] for c in ring)
    for (dx, dy) in ring:
        if dx == 0 and dy == top:
            m = "chiseled_stone_bricks"
        elif dy > cy:     # voussoirs: alternate light and dark around the curve
            a = math.atan2(dy - cy, abs(dx))
            m = "polished_andesite" if int(a / 0.32) % 2 == 0 else "stone_bricks"
        else:             # jambs: long-and-short quoins
            m = "polished_andesite" if (dy // 2) % 2 == 0 else "stone_bricks"
        w.put(cx + dx, y0 + dy, z_face, m)
        if proud:
            w.put(cx + dx, y0 + dy, z_face + 1, m)
    if proud:   # hood moulding over the curve
        for (dx, dy) in ring:
            if dy >= cy and (dx, dy + 1) not in ring and (dx, dy + 1) not in O:
                f = "west" if dx > 0 else "east" if dx < 0 else None
                w.put(cx + dx, y0 + dy + 1, z_face + 1, f"S:stone_brick:{f}:bottom" if f else "L:stone_brick:bottom")
    if portcullis_z is not None:
        for (dx, dy) in O:
            if dy >= port_from:
                w.put(cx + dx, y0 + dy, portcullis_z, "B:iron_bars:south")
    return O


def slit(w, cx, cz, ang, r, y0, h=3):
    w.window(cx, cz, ang, r, 1, y0, h, glass="dark_window", trim="stone_bricks")


def drum(w, gx, gz, hb, ytop, r, cone_h, cone_r=None, slits=(), tip=3, mix=None):
    """slender round tower with a battered foot, a band under a steep cone"""
    for y in range(hb - 3, ytop + 1):
        w.layer(y, w.disc(gx, gz, r), mix or wall_mix(y, G))
    for y in range(hb + 1, ytop):
        w.clear(y, w.disc(gx, gz, r - 1.2))
    for y in range(int(w.H[gx, gz]) - 3, hb + 2):
        w.layer(y, w.ring(gx, gz, r + 1, 1) & (w.W[:, y, :] == 0), FOUND)
    w.stairs_layer(hb + 2, w.ring(gx, gz, r + 1, 1) & (w.W[:, hb + 2, :] == 0), gx, gz, "mossy_stone_brick", "bottom",
                   outward=True)
    w.band(gx, gz, ytop, w.ring(gx, gz, r + 1, 1))
    for a, y in slits:
        slit(w, gx, gz, a, r, y, 3)
    return w.cone(gx, gz, ytop + 1, cone_r or r + 1.4, cone_h, tip=tip)


def pave(w, z0, z1, hb):
    for z in range(z0, z1 + 1):
        for x in range(C - 2, C + 3):
            if step_y(w, z) == hb:
                w.put(x, hb, z, "stone_bricks" if hsh(x, 3, z) > 0.3 else "mossy_stone_bricks")


def gatehouse_g1(w):
    """twin slender drums with steep cones, a curtain with a tall pointed arch, portcullis, slits only"""
    hb = gate_floor(w)
    approach(w)
    for s in (-1, 1):
        gx = C + 7 * s
        out = 0.0 if s > 0 else math.pi
        drum(w, gx, GZ, hb, G + 15, 3, 16, cone_r=4.2,
             slits=((math.pi / 2, hb + 3), (math.pi / 2, G + 4), (math.pi / 2, G + 10), (out, G + 2), (out - s * 0.9, G + 9)))
        w.band(gx, GZ, G + 7, w.ring(gx, GZ, 4, 1) & (w.W[:, G + 7, :] == 0))
    for y in range(hb - 3, G + 9):
        w.layer(y, w.rect(C - 4, C + 4, GZ - 1, GZ + 1), wall_mix(y, G))
    for y in range(hb - 3, G + 9):
        w.layer(y, w.rect(C - 5, C + 5, GZ - 1, GZ + 1) & (w.W[:, y, :] == 0), wall_mix(y, G))
    w.layer(G + 9, w.rect(C - 4, C + 4, GZ - 2, GZ + 2), TRIM)
    for x in range(C - 4, C + 5):
        for z in (GZ - 2, GZ + 2):
            w.put(x, G + 8, z, f"S:deepslate_brick:{'south' if z > GZ else 'north'}:top", only_air=True)
            if (x - C) % 2 == 0:
                w.put(x, G + 10, z, "stone_bricks")
                w.put(x, G + 11, z, "L:stone_brick:bottom")
    arch(w, C, hb + 1, GZ - 1, GZ + 1, 2, 11, portcullis_z=GZ, port_from=5)
    for x in (C - 3, C + 3):
        w.put(x, hb + 1, GZ + 3, "W:stone_brick")
        w.put(x, hb + 2, GZ + 3, "soul_lantern")
    pave(w, GZ - 1, GZ + 4, hb)


def gatehouse_g2(w):
    """one tall narrow gate tower on the approach line, a short covered ramp tying it to the plinth"""
    hb = gate_floor(w)
    gx, gz = C, GZ + 1
    approach(w, z_end=gz + 7)
    drum(w, gx, gz, hb, G + 22, 3.6, 20, cone_r=4.8,
         slits=((0.0, G + 4), (math.pi, G + 4), (0.0, G + 14), (math.pi, G + 14), (math.pi / 2, G + 14),
                (math.pi * 0.25, G + 9), (math.pi * 0.75, G + 9)))
    for y in (G + 7, G + 15):
        w.band(gx, gz, y, w.ring(gx, gz, 4.6, 1) & (w.W[:, y, :] == 0))
    # flat frontispiece with a little gable for the arch
    for y in range(hb - 2, G + 8):
        w.layer(y, w.rect(C - 4, C + 4, gz + 3, gz + 4), wall_mix(y, G))
    for x in range(C - 4, C + 5):
        k = 4 - abs(x - C)
        for y in range(G + 8, G + 8 + k):
            w.put(x, y, gz + 3, pick(wall_mix(y, G), x, y, gz + 3))
            w.put(x, y, gz + 4, pick(wall_mix(y, G), x, y, gz + 4))
        f = "east" if x < C else "west" if x > C else None
        w.put(x, G + 8 + k, gz + 4, f"S:stone_brick:{f}:bottom" if f else "chiseled_stone_bricks")
        w.put(x, G + 8 + k, gz + 3, f"S:stone_brick:{f}:bottom" if f else "chiseled_stone_bricks")
    # passage straight through the tower, stepping up inside to meet the ramp
    for z in range(gz - 5, gz + 5):
        y = step_y(w, z)
        for x in range(C - 2, C + 3):
            for yy in range(y + 1, y + 6):
                w.put(x, yy, z, "air")
    arch(w, C, hb + 1, gz + 2, gz + 4, 2, 11, portcullis_z=gz + 3, port_from=5)
    for x in (C - 3, C + 3):
        w.put(x, hb + 1, gz + 6, "W:stone_brick")
        w.put(x, hb + 2, gz + 6, "soul_lantern")
    # small corbelled turret clinging to the tower, like the ones on the shaft
    a = math.pi * 0.2
    tx, tz = int(round(gx + math.cos(a) * 4.8)), int(round(gz + math.sin(a) * 4.8))
    if False:
        turret(w, tx, tz, G + 13, G + 19, 2, G, roof_h=8, roof_r=3.0, corbel_from=G + 9, windows=1)
    # covered ramp from the tower back to the plinth
    for z in range(C + 16, gz - 3):
        y = step_y(w, z)
        yr = max(step_y(w, zz) for zz in (z, z - 1)) + 5
        for x in (C - 3, C + 3):
            for yy in range(int(w.H[x, z]) - 1, yr):
                w.put(x, yy, z, pick(wall_mix(yy, G), x, yy, z))
            if z % 2 == 1:
                w.put(x, y + 2, z, "dark_window")
                w.put(x, y + 3, z, "dark_window")
        for x in range(C - 4, C + 5):
            dx = abs(x - C)
            yy = yr + (4 - dx) // 2
            f = "east" if x < C else "west"
            if dx == 0:
                w.put(x, yy, z, "deepslate_tiles")
            else:
                w.put(x, yy, z, f"S:deepslate_tile:{f}:bottom")
            for k in range(yr, yy):
                w.put(x, k, z, "deepslate_tiles" if dx <= 2 else "stone_bricks")
        for x in range(C - 2, C + 3):
            for yy in range(y + 1, yr):
                w.put(x, yy, z, "air")
        if z % 3 == 0:
            w.put(C, yr - 1, z, "iron_chain")
            w.put(C, yr - 2, z, "soul_lantern")
    pave(w, gz - 1, gz + 7, hb)


def ivy(w, x, z, ytop, n, seed=0):
    for i in range(n):
        y = ytop - i
        if w.get(x, y, z) != "air":
            break
        w.put(x, y, z, "leaves_dark_oak" if hsh(x, y, z, seed) > 0.25 else "leaves_oak")


def top_at(w, x, z, y0, y1):
    ys = [y for y in range(y0, y1) if w.W[x, y, z]]
    return max(ys) if ys else y0


def gatehouse_g3(w):
    """the gate as a ruin: a broken arch, one standing tower stub, moss, ivy, graves spilling over the path"""
    hb = gate_floor(w)
    approach(w, mix=MOSS)
    for z in range(C + 17, C + 23):    # cracked and missing step edges
        y = step_y(w, z)
        for x in (C - 2, C + 2):
            if hsh(x, 4, z) < 0.4:
                w.put(x, y, z, "mossy_cobblestone")
    # piers: the west one stands to full height, the east one is broken off
    for x in range(C - 4, C + 5):
        if abs(x - C) < 3:
            continue
        for z in range(GZ - 1, GZ + 2):
            lim = hb + 11 if x < C else hb + 4 + int(hsh(x, 1, z) * 3)
            for y in range(hb - 2, lim + 1):
                w.put(x, y, z, pick(MOSS, x, y, z))
    O = pointed_open(2, 9)
    for (dx, dy) in arch_ring(O):     # only the west half of the arch survives
        if dx <= -1 or (dx >= 2 and dy <= 3):
            for z in range(GZ - 1, GZ + 2):
                w.put(C + dx, hb + 1 + dy, z, pick(MOSS, C + dx, dy, z) if dy < 7 else "chiseled_stone_bricks")
    w.put(C - 1, hb + 9, GZ + 1, "S:mossy_stone_brick:east:top")
    for x in range(C - 2, C):     # a stretch of rusted portcullis still hanging
        for y in range(hb + 6, hb + 9):
            if (x - C, y - hb - 1) in O:
                w.put(x, y, GZ, "B:iron_bars:south")
    # standing stub of the west tower with a jagged crown
    sx = C - 8
    for y in range(int(w.H[sx, GZ]) - 3, hb + 2):
        w.layer(y, w.ring(sx, GZ, 4, 1) & (w.W[:, y, :] == 0), FOUND)
    xs, zs = np.nonzero(w.ring(sx, GZ, 3, 1))
    for x, z in zip(xs, zs):
        lim = G + 5 + int(hsh(x, 2, z) * 7) - (4 if x > sx and z < GZ else 0)
        for y in range(hb - 3, lim + 1):
            w.put(x, y, z, pick(MOSS, x, y, z))
    slit(w, sx, GZ, math.pi / 2, 3, hb + 3)
    slit(w, sx, GZ, math.pi, 3, G + 3)
    for x, z in zip(xs, zs):
        t = top_at(w, x, z, hb, G + 14)
        if hsh(x, 6, z) < 0.3:
            w.put(x, t + 1, z, "moss_block" if hsh(x, 7, z) < 0.6 else "L:mossy_stone_brick:bottom")
    # low broken curtain between the stub and the pier
    for z in range(GZ - 1, GZ + 2):
        for y in range(hb - 1, hb + 3 + int(hsh(C - 5, 8, z) * 3)):
            w.put(C - 5, y, z, pick(MOSS, C - 5, y, z))
    # east tower down to its footing ring, rubble around it
    ex = C + 8
    xs2, zs2 = np.nonzero(w.ring(ex, GZ, 3, 1))
    for x, z in zip(xs2, zs2):
        for y in range(int(w.H[x, z]) - 1, hb + 1 + int(hsh(x, 3, z) * 3)):
            w.put(x, y, z, pick(MOSS, x, y, z))
    rng = np.random.default_rng(31)
    mats = ["mossy_cobblestone", "mossy_stone_bricks", "cracked_stone_bricks", "cobblestone"]
    for _ in range(16):
        x = ex + rng.uniform(-6, 6)
        z = GZ + rng.uniform(-4, 7)
        if abs(x - C) < 3.5:
            continue
        w._blob(x, w.H[int(x), int(z)] + 0.6, z, rng.uniform(0.8, 1.6), rng.uniform(0.5, 1.1), rng.uniform(0.8, 1.6),
                mats[rng.integers(4)], holes=0.25)
    for _ in range(9):   # loose blocks on and beside the path
        x = int(C + rng.uniform(-4, 4))
        z = int(GZ + rng.uniform(1, 9))
        g = int(w.H[x, z])
        w.put(x, g + 1, z, ["L:mossy_stone_brick:bottom", "mossy_cobblestone", "L:cobblestone:bottom"][rng.integers(3)],
              only_air=True)
    # ivy down the ruins
    ivy(w, C - 4, GZ + 2, hb + 11, 4)
    ivy(w, C - 3, GZ + 2, hb + 10, 2)
    ivy(w, C + 4, GZ + 2, hb + 5, 2)
    for a in (1.3, 2.7):
        x, z = int(round(sx + math.cos(a) * 4)), int(round(GZ + math.sin(a) * 4))
        xi, zi = int(round(sx + math.cos(a) * 3)), int(round(GZ + math.sin(a) * 3))
        ivy(w, x, z, top_at(w, xi, zi, hb, G + 14), 3 + int(hsh(x, 2, z) * 3), seed=int(a * 10))
    for x, z in ((C - 3, GZ + 2), (C + 3, GZ), (C - 7, GZ + 4)):
        w.put(x, int(w.H[x, z]) + 1, z, "cobweb", only_air=True)
    # graves spilling out in front of the gate, some leaning
    placed = []
    for _ in range(400):
        if len(placed) >= 13:
            break
        x = int(round(C + rng.uniform(-13, 13)))
        z = int(round(GZ + rng.uniform(3, 13)))
        if abs(x - C) < 4 or any((x - p) ** 2 + (z - q) ** 2 < 8 for p, q in placed):
            continue
        placed.append((x, z))
        g = int(w.H[x, z])
        k = hsh(x, 1, z)
        if k < 0.35:
            w.put(x, g + 1, z, "S:mossy_cobblestone:" + ("east" if x > C else "west") + ":bottom")
        elif k < 0.7:
            w.put(x, g + 1, z, "W:mossy_cobblestone")
            if hsh(x, 5, z) < 0.5:
                w.put(x, g + 2, z, "candle")
        else:
            w.put(x, g + 1, z, "W:mossy_stone_brick")
            w.put(x, g + 2, z, "L:mossy_stone_brick:bottom")
        w.put(x, g, z + 1, "podzol")
        w.put(x, g, z + 2, "coarse_dirt")
    # a dead tree by the gate
    tx, tz = C + 11, GZ + 7
    g = int(w.H[tx, tz])
    for y in range(g + 1, g + 8):
        w.put(tx, y, tz, "log_dark_oak")
    for (dx, dy) in ((1, 5), (2, 6), (-1, 6), (-2, 7), (0, 8)):
        w.put(tx + dx, g + dy, tz, "log_dark_oak")
    for x in (C - 2, C + 2):
        z = GZ + 4
        w.put(x, int(w.H[x, z]) + 1, z, "soul_lantern", only_air=True)


# ------------------------------------------------------------------ build
LEAD_END = C + 46
GROUND = {"dirt", "grass_block", "coarse_dirt", "podzol", "rooted_dirt", "moss_block", "stone", "mossy_cobblestone",
          "gravel", "andesite", "tuff"}


def lead_path(w):
    """a paved road from the gate out past the yard, lit by lantern posts, so the way in reads from afar"""
    for z in range(GZ + 5, LEAD_END + 1):
        for x in range(C - 2, C + 3):
            h = int(w.H[x, z])
            if w.get(x, h, z) not in GROUND:
                continue
            edge = abs(x - C) == 2
            w.put(x, h, z, ("coarse_dirt" if hsh(x, 5, z) > 0.5 else "gravel") if edge else
                  ("stone_bricks" if hsh(x, 3, z) > 0.35 else "mossy_stone_bricks"))
        if (z - GZ) % 6 == 0:
            for x in (C - 3, C + 3):
                h = int(w.H[x, z])
                if w.get(x, h + 1, z) != "air":
                    continue
                w.put(x, h + 1, z, "W:stone_brick")
                w.put(x, h + 2, z, "W:stone_brick")
                w.put(x, h + 3, z, "soul_lantern")


def climb_foot_lights(w):
    """lanterns where the gate stair reaches the plinth and the helix climb begins"""
    for x in (C - 3, C + 3):
        if w.get(x, G + 2, C + 16) != "air" and w.get(x, G + 3, C + 16) == "air":
            w.put(x, G + 3, C + 16, "soul_lantern")


def build_A2(gate=None):
    w, info = build_A(gate=gate is None)
    d = Detail(w)
    protect(d)
    skirt_and_yard(d)
    buttresses(d)
    windows_and_bands(d)
    clinging_turrets(w)
    climb_parapet(w)
    if gate is None:
        gatehouse(w)
    else:
        globals()["gatehouse_" + gate](w)
    lead_path(w)
    climb_foot_lights(w)
    rooms(w)
    crown_dressing(w)
    arena(w)
    gz = C + 24
    info["cams"] = {
        "far": ({"eye": (C + 42, 52, 236), "target": (C, G + 60, C), "fov": 60, "fog": 260} if gate is None else
                {"eye": (C + 42, 52, 236), "target": (C, G + 54, C), "fov": 62, "fog": 260}),
        "mid": {"eye": (C + 96, G + 64, C + 100), "target": (C, G + 66, C), "fov": 58},
        "wall": {"eye": (C + 46, G + 42, C + 22), "target": (C + 4, G + 40, C + 2), "fov": 42},
        "gate": ({"eye": (C + 9, G + 15, C + 50), "target": (C, G + 8, C + 24), "fov": 56} if gate is None else
                 {"eye": (C + 34, G + 20, C + 70), "target": (C, G + 15, C + 24), "fov": 56}),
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
    gate = args[args.index("--gate") + 1] if "--gate" in args else None
    tag = "G" + gate[1:] if gate else "A2"
    w, info = build_A2(gate)
    G_ = vr.Grid(w)
    for v in views:
        if v == "plan":
            plan_sketch.draw(w, info, "A").save(os.path.join(out, f"lich_{tag}_plan.png"))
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
            img.save(os.path.join(out, f"lich_{tag}_{v}.png"), optimize=True)
        print(v, flush=True)


if __name__ == "__main__":
    main()
