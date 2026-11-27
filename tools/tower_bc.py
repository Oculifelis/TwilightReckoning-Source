"""Options B (sunken bone cathedral) and C (floating broken tower) for tower_blockouts.py."""
import math

import numpy as np

import blockout_kit as bk
from blockout_kit import FLOOR, FOUND, ROOF, TRIM, World, hsh, wall_mix
from tower_blockouts import C, rune_circle, turret, corbel_flare

DEEP = (("deepslate_bricks", 0.7), ("polished_deepslate", 0.15), ("cracked_deepslate_bricks", 0.15))


def box_wall(w, x0, x1, z0, z1, y0, y1, mat):
    m = w.rect(x0, x1, z0, z1)
    for y in range(y0, y1 + 1):
        w.layer(y, m, mat(y) if callable(mat) else mat)


def lancet(w, axis, fixed, a, y0, h, depth, glass, half=1):
    """pointed opening through a straight wall. axis 'x': wall runs along z at x=fixed..fixed+depth-1."""
    for d in range(-half, half + 1):
        top = y0 + h + (1 if d == 0 else 0)
        for y in range(y0, top):
            for k in range(depth):
                if axis == "x":
                    w.put(fixed + k, y, a + d, "air")
                else:
                    w.put(a + d, y, fixed + k, "air")
        if glass:
            for y in range(y0, top):
                if axis == "x":
                    w.put(fixed + depth // 2, y, a + d, glass)
                else:
                    w.put(a + d, y, fixed + depth // 2, glass)


def pinnacle(w, x, z, y, h=6):
    for k in range(h - 2):
        w.put(x, y + k, z, "deepslate_bricks" if k else "chiseled_stone_bricks")
    w.put(x, y + h - 2, z, "polished_deepslate_wall" if False else "deepslate_tiles")
    w.put(x, y + h - 1, z, "oxidized_cut_copper")


# ------------------------------------------------------------------ B: sunken bone cathedral
def build_B():
    w = World(240, 150, 240, seed=23)
    G = 18
    NI = 10            # nave inner half width (21 wide)
    PX = 11            # arcade pier line (3 wide: 10..12)
    OW = 19            # outer aisle wall (19..20)
    ZS = C + 44        # south front line
    TOP = G + 30       # wall head
    ZA = C - 12        # apse centre (crossing is z C-12..C+12)

    def hmod(H):
        dx = np.maximum(np.abs(w.XX - C) - 34, 0)
        dz = np.maximum(np.abs(w.ZZ - (C + 10)) - 46, 0)
        d = np.hypot(dx, dz)
        return H + 4.0 * (1 - np.exp(-(d / 30.0) ** 2))

    w.terrain(base=24, amp=3.0, hmod=hmod)
    # sunken court cut into the ground, flagstones and moss
    court = w.rect(C - 40, C + 40, C - 34, ZS + 18)
    inner = w.rect(C - 39, C + 39, C - 33, ZS + 17)
    for x, z in zip(*np.nonzero(court)):
        for y in range(G, w.H[x, z] + 1):
            w.W[x, y, z] = 0
        r = hsh(x, 0, z)
        w.put(x, G - 1, z, "mossy_cobblestone" if r < 0.22 else "moss_block" if r < 0.36 else
              "stone_bricks" if r < 0.7 else "cracked_stone_bricks" if r < 0.8 else "cobblestone")
        if w.H[x, z] < G - 1:
            for y in range(w.H[x, z], G - 1):
                w.put(x, y, z, "dirt")
        w.H[x, z] = G - 1
    rim = court & ~inner
    for x, z in zip(*np.nonzero(rim)):
        top = int(max(w.H[max(x - 3, 0):x + 4, max(z - 3, 0):z + 4].max(), G + 3))
        for y in range(G - 1, top + 1):
            w.put(x, y, z, "mossy_stone_bricks" if hsh(x, y, z) < 0.35 else "stone_bricks")
        w.put(x, top + 1, z, "L:stone_brick:bottom")
        if (x + z) % 7 == 0:
            w.put(x, top + 2, z, "soul_lantern")
    # approach stair down into the court from the south
    for k in range(10):
        z = ZS + 18 + k
        y = G - 1 + k
        for x in range(C - 3, C + 4):
            for yy in range(G - 2, y):
                w.put(x, yy, z, "stone_bricks")
            w.put(x, y, z, "S:stone_brick:south:bottom")
            for yy in range(y + 1, y + 7):
                w.put(x, yy, z, "air")
        for x in (C - 4, C + 4):
            for yy in range(G - 1, y + 2):
                w.put(x, yy, z, "mossy_stone_bricks")

    def wl(y):
        return wall_mix(y, G)

    # crypt and solid base under the whole church
    base = w.rect(C - OW - 1, C + OW + 1, ZA - 14, ZS + 2) | w.rect(C - 34, C + 34, C - 11, C + 11)
    for y in range(G - 12, G):
        w.layer(y, base, FOUND)
    # --- floors
    nave = w.rect(C - NI - 2, C + NI + 2, C - 12, ZS) | w.rect(C - 32, C + 32, C - 10, C + 10) | \
        (w.disc(C, ZA, 12) & (w.ZZ <= ZA))
    aisles = w.rect(C - OW, C + OW, C + 12, ZS)
    fl = nave | aisles
    chk = (w.XX + w.ZZ) % 2 == 0
    w.layer(G, fl & chk, "polished_deepslate")
    w.layer(G, fl & ~chk, "polished_andesite")
    # crossing floor: ring of bone inlay, the arena
    w.layer(G, w.ring(C, C, 11, 1), "bone_block")
    w.layer(G, w.ring(C, C, 6, 1), "chiseled_deepslate")

    # --- nave and choir: aisle outer walls with bays
    bays = list(range(C + 16, ZS - 2, 8))           # 16, 24, 32, 40
    nave_z = (C + 12, ZS)
    for sgn in (-1, 1):
        xw = C + sgn * OW
        box_wall(w, xw, xw + sgn, nave_z[0], ZS, G - 1, G + 15, wl)
        w.band(C, C + 28, G + 15, w.rect(xw + 2 * sgn, xw + 2 * sgn, nave_z[0], ZS + 1))
        for bz in bays:
            lancet(w, "x", min(xw, xw + sgn), bz, G + 4, 7, 2, "dark_window" if sgn > 0 else "lit_window")
            # wall buttress between bays
            for y in range(G - 1, G + 13):
                for d in (1, 2):
                    w.put(xw + sgn * (1 + d), y if d == 1 else y, bz + 4, wl(y) and "stone_bricks")
            w.put(xw + sgn * 3, G + 13, bz + 4, f"S:stone_brick:{'west' if sgn > 0 else 'east'}:bottom")
        # arcade piers
        xp = C + sgn * PX
        for pz in [C + 12] + [b + 4 for b in bays]:
            box_wall(w, xp - 1, xp + 1, pz - 1, pz + 1, G, TOP, lambda y: TRIM if y < G + 15 else wl(y))
            w.layer(G + 1, w.rect(xp - 2, xp + 2, pz - 2, pz + 2) & ~w.rect(xp - 1, xp + 1, pz - 1, pz + 1),
                    "L:polished_deepslate:bottom")
            w.candles(w.rect(xp - 2, xp + 2, pz - 2, pz + 2), G + 2, 0.7)
        # clerestory wall between piers, with arcade arches cut below
        box_wall(w, xp - (0 if sgn > 0 else 1), xp + (1 if sgn > 0 else 0), nave_z[0], ZS, G + 1, TOP, wl)
        for bz in bays:
            for dz in range(-3, 4):
                h = bk.pointed(dz, 3, 4)
                for y in range(G + 1, G + 9 + int(round(h))):
                    for xx in range(xp - 1, xp + 2):
                        w.put(xx, y, bz + dz, "air")
            for dz in (-2, 0, 2):                    # triforium
                for y in range(G + 15, G + 18):
                    for xx in range(xp - 1, xp + 2):
                        w.put(xx, y, bz + dz, "air")
            # clerestory windows: west side open to the low sun, east side dark glass
            lancet(w, "x", xp - 1, bz, G + 21, 7, 3, None if sgn < 0 else "dark_window")
        w.band(C, C + 28, TOP, w.rect(xp + sgn * 2, xp + sgn * 2, nave_z[0], ZS + 1))
        # lean-to aisle roof
        for x in range(xp + sgn * 2, xw + sgn * 3, sgn):
            k = abs(x - xp) - 2
            y = G + 22 - k
            face = "west" if sgn > 0 else "east"
            m = w.rect(x, x, nave_z[0], ZS + 1)
            w.layer(y, m, f"S:deepslate_tile:{face}:bottom")
            w.layer(y - 1, m, "deepslate_tiles")
    # nave vault ribs and gable roof
    for pz in [C + 12] + [b + 4 for b in bays]:
        for x in range(C - NI, C + NI + 1):
            h = bk.pointed(x - C, NI, 10)
            y = TOP - 9 + int(round(h))
            w.put(x, y, pz, "deepslate_bricks")
            w.put(x, y + 1, pz, "deepslate_bricks")
    w.layer(TOP + 1, w.rect(C - PX - 2, C + PX + 2, C + 12, ZS), "stone_bricks")
    bk.gable(w, C - PX - 3, C + PX + 3, C + 12, ZS + 1, TOP + 2, axis="z")

    # --- transepts
    for sgn in (-1, 1):
        xe = C + sgn * 32
        lo, hi = sorted((C + sgn * (PX + 1), xe))
        box_wall(w, lo, hi, C - 12, C - 11, G - 1, TOP, wl)
        box_wall(w, lo, hi, C + 11, C + 12, G - 1, TOP, wl)
        box_wall(w, xe, xe + sgn, C - 12, C + 12, G - 1, TOP, wl)
        for zb in (C - 12, C + 12):
            for xb in range(lo + 3, hi, 7):
                for y in range(G - 1, TOP - 4):
                    w.put(xb, y, zb + (-1 if zb < C else 1), "stone_bricks" if y < TOP - 8 else "deepslate_bricks")
                pinnacle(w, xb, zb + (-1 if zb < C else 1), TOP - 4, 7)
            for xb in range(lo + 6, hi - 1, 7):
                lancet(w, "z", min(zb, zb + (1 if zb > C else -1)), xb, G + 6, 12, 2,
                       "dark_window", half=1) if False else None
        w.band(C, C, TOP, w.rect(lo, hi, C - 13, C - 13) | w.rect(lo, hi, C + 13, C + 13) |
               w.rect(xe + 2 * sgn, xe + 2 * sgn, C - 13, C + 13))
        w.layer(TOP + 1, w.rect(lo, hi + (1 if sgn > 0 else 0), C - 13, C + 13), "stone_bricks")
        bk.gable(w, lo - (1 if sgn > 0 else 0), hi + 1, C - 14, C + 14, TOP + 2, axis="x")
        # gable end wall
        for k in range(0, 16):
            for z in range(C - 13 + k, C + 14 - k):
                for xx in (xe, xe + sgn):
                    w.put(xx, TOP + 1 + k, z, "stone_bricks" if hsh(xx, k, z) > 0.18 else "mossy_stone_bricks")
        # rose window: west one open tracery (the arena's side light), east one stained glass
        yc = G + 20
        for z in range(C - 12, C + 13):
            for y in range(G + 8, TOP + 8):
                d = math.hypot(z - C, y - yc)
                if d <= 9.4:
                    ang = math.atan2(y - yc, z - C)
                    spoke = abs(((ang / (2 * math.pi) * 12) % 1) - 0.5) > 0.40
                    tr = d < 2.0 or abs(d - 6.0) < 0.55 or d > 8.6 or (spoke and d > 2)
                    for xx in (xe, xe + sgn):
                        w.put(xx, y, z, "deepslate_bricks" if tr else ("air" if sgn < 0 else "rose_glass"))
        # corner buttresses with pinnacles
        for zc in (C - 13, C + 13):
            for y in range(G - 1, TOP + 2):
                w.put(xe + sgn, y, zc, "stone_bricks")
                w.put(xe + 2 * sgn, y, zc, "stone_bricks" if y < TOP - 6 else "air")
            pinnacle(w, xe + sgn, zc, TOP + 2, 8)

    # --- crossing lantern: open octagon, light falls straight into the arena
    LY = TOP + 1
    for y in range(LY - 1, LY + 20):
        w.layer(y, w.octa(C, C, 13) & ~w.octa(C, C, 11), wl(y) if y < LY + 18 else TRIM)
        w.clear(y, w.octa(C, C, 11))
    for i in range(8):
        a = i * math.pi / 4
        ca, sa = math.cos(a), math.sin(a)
        for y in range(LY + 4, LY + 15 + 1):
            for dd in (-1.5, -1, -0.5, 0, 0.5, 1, 1.5):
                for rr in np.arange(10.5, 14.6, 0.5):
                    if y == LY + 15 and abs(dd) > 0.6:
                        continue
                    w.put(C + ca * rr - sa * dd, y, C + sa * rr + ca * dd, "air")
        b = a + math.pi / 8
        bx, bz = C + math.cos(b) * 14.2, C + math.sin(b) * 14.2
        for y in range(LY - 1, LY + 22):
            w.put(bx, y, bz, "deepslate_bricks")
        pinnacle(w, int(round(bx)), int(round(bz)), LY + 22, 7)
    w.band(C, C, LY + 18, w.octa(C, C, 14) & ~w.octa(C, C, 13))
    w.crenels(C, C, LY + 19, w.octa(C, C, 14) & ~w.octa(C, C, 13), mat=DEEP)
    spire_top = w.cone(C, C, LY + 20, 11.5, 40, octagonal=True, tip=5)
    # the spire is a hollow shell: open the inside so sky light reaches the arena only through the lantern windows
    for y in range(LY + 20, LY + 52):
        r = 11.5 * (1 - (y - LY - 20) / 40) - 1.3
        if r > 0.5:
            w.clear(y, w.octa(C, C, r))

    # --- apse: half-round, tall lancets, radiating buttresses, half cone roof
    ring = w.ring(C, ZA, 13, 2) & (w.ZZ < ZA)
    for y in range(G - 1, TOP + 1):
        w.layer(y, ring, wl(y))
    w.band(C, ZA, TOP, w.ring(C, ZA, 14, 1) & (w.ZZ < ZA))
    for i in range(1, 6):
        a = math.pi + i * math.pi / 6
        w.window(C, ZA, a, 13, 2, G + 6, 14, glass="dark_window" if i != 3 else "soul_window")
        b = a + math.pi / 12
        for k in range(9):
            rr = 14 + k * 0.7
            top = TOP - 4 - int(k * 2.2)
            for y in range(G - 1, top):
                w.put(C + math.cos(b) * rr, y, ZA + math.sin(b) * rr, "stone_bricks" if hsh(k, y, i) > 0.25 else "mossy_stone_bricks")
        pinnacle(w, int(round(C + math.cos(b) * 14)), int(round(ZA + math.sin(b) * 14)), TOP - 4, 8)
    b = math.pi + math.pi / 12
    for k in range(0, 15):
        r = 14 - k
        m = w.disc(C, ZA, r) & (w.ZZ <= ZA)
        nm = w.disc(C, ZA, r - 1) & (w.ZZ <= ZA)
        w.layer(TOP + 1 + k, m & nm, ROOF)
        w.stairs_layer(TOP + 1 + k, m & ~nm, C, ZA, "deepslate_tile")
        w.clear(TOP + 1 + k, w.disc(C, ZA, r - 2.2) & (w.ZZ <= ZA))
    # altar dais and phylactery
    for k in range(3):
        w.layer(G + 1 + k, w.disc(C, ZA - 4, 5.5 - k * 1.6) & (w.ZZ <= ZA + 1 - k), "polished_deepslate" if k < 2 else "chiseled_deepslate")
    w.put(C, G + 4, ZA - 4, "gold_block")
    w.put(C, G + 5, ZA - 4, "phylactery")
    for yy in range(G + 1, G + 4):
        w.candles(w.disc(C, ZA - 4, 7.5) & ~w.disc(C, ZA - 4, 1.5), yy, 0.45, seed=yy)
    for dx in (-3, 3):
        for y in range(G + 1, G + 7):
            w.put(C + dx, y, ZA - 6, "bone_block")
        w.put(C + dx, G + 7, ZA - 6, "skeleton_skull" if False else "soul_lantern")

    # --- south front: twin towers, portal, rose, gable
    for sgn in (-1, 1):
        tx = C + sgn * 17
        z0, z1 = ZS - 4, ZS + 6
        m = w.rect(tx - 5, tx + 5, z0, z1)
        hollow = w.rect(tx - 3, tx + 3, z0 + 2, z1 - 2)
        for y in range(G - 1, G + 54):
            w.layer(y, m & ~hollow, wl(y))
        for yb in (G + 15, TOP, G + 46):
            w.band(tx, ZS + 1, yb, w.rect(tx - 6, tx + 6, z0 - 1, z1 + 1) & ~m)
        for (cx2, cz2) in ((tx - 6, z0 - 1), (tx + 6, z0 - 1), (tx - 6, z1 + 1), (tx + 6, z1 + 1)):
            for y in range(G - 1, G + 48 - (6 if cz2 < ZS else 0)):
                w.put(cx2, y, cz2, "stone_bricks" if y < G + 30 else "deepslate_bricks")
            pinnacle(w, cx2, cz2, G + 48 - (6 if cz2 < ZS else 0), 7)
        for y in range(G + 34, G + 44):               # belfry
            for d in (-1, 0, 1):
                for zz in (z1, z1 - 1):
                    w.put(tx + d, y, zz, "air")
                for xx in (tx + sgn * 5, tx + sgn * 4):
                    w.put(xx, y, ZS + 1 + d, "air")
        lancet(w, "z", z1 - 1, tx, G + 18, 9, 2, "lit_window" if sgn < 0 else "dark_window", half=0)
        w.crenels(tx, ZS + 1, G + 54, w.rect(tx - 5, tx + 5, z0, z1) & ~w.rect(tx - 4, tx + 4, z0 + 1, z1 - 1), mat=DEEP)
        w.cone(tx, ZS + 1, G + 55, 4.6, 24, octagonal=True, tip=4)
    fm = w.rect(C - 12, C + 12, ZS, ZS + 2)
    for y in range(G - 1, TOP + 1):
        w.layer(y, fm, wl(y))
    for k in range(0, 15):
        w.layer(TOP + 1 + k, w.rect(C - 13 + k, C + 13 - k, ZS + 1, ZS + 2), wl(TOP + k))
    for dx in range(-5, 6):                          # portal with stepped orders
        h = bk.pointed(dx, 5, 6)
        if h is None:
            continue
        for y in range(G + 1, G + 9 + int(round(h))):
            for z in range(ZS - 1, ZS + 3):
                if abs(dx) <= 3 + (z - ZS) * 0.7:
                    w.put(C + dx, y, z, "air")
    for dx in range(-6, 7):
        h = bk.pointed(dx, 6, 7)
        if h is not None:
            w.put(C + dx, G + 9 + int(round(h)), ZS + 3, "S:deepslate_brick:north:bottom")
    for y in range(G + 17, G + 30):
        for dx in range(-6, 7):
            dd = math.hypot(dx, y - (G + 23))
            if dd <= 5.6:
                ringc = abs(dd - 3) < 0.6 or dd > 4.8 or dd < 0.8
                w.put(C + dx, y, ZS + 2, "deepslate_bricks" if ringc else "soul_window")
    w.put(C, G + 15, ZS + 3, "soul_lantern")

    # --- flying buttresses on each nave bay and the transept corners
    for sgn in (-1, 1):
        for pz in [b + 4 for b in bays[:-1]]:
            px = C + sgn * 27
            m = w.rect(px - 1, px + 1, pz - 1, pz + 1)
            w.foundation(m, G - 1)
            for y in range(G - 1, G + 27):
                mm = m if y < G + 16 else (w.rect(px - (0 if sgn > 0 else 1), px + (1 if sgn > 0 else 0), pz - 1, pz + 1))
                w.layer(y, mm, wl(y))
            w.put(px - sgn, G + 16, pz, f"S:stone_brick:{'east' if sgn > 0 else 'west'}:bottom")
            pinnacle(w, px + sgn * 0, pz, G + 27, 8)
            for t in np.linspace(0, 1, 50):
                x = px - sgn * (1 + t * (27 - PX - 4))
                y = G + 24 + 5 * math.sin(t * math.pi * 0.5)
                w.put(x, y, pz, "stone_bricks")
                w.put(x, y - 1, pz, "deepslate_bricks")
                w.put(x, y + 1, pz, f"S:stone_brick:{'west' if sgn > 0 else 'east'}:bottom", only_air=True)

    # --- crypt: ossuary galleries under the nave (route: portal, nave, down, along the bones, up into the crossing)
    CY0, CY1 = G - 9, G - 2
    crypt = w.rect(C - 8, C + 8, C + 14, ZS - 6)
    for y in range(CY0, CY1 + 1):
        w.clear(y, crypt)
    w.layer(CY0 - 1, crypt, (("mossy_cobblestone", 0.5), ("cobblestone", 0.3), ("gravel", 0.2)))
    for z in range(C + 15, ZS - 6, 3):
        for x in (C - 8, C + 8):
            for y in range(CY0, CY1):
                w.put(x, y, z, "bone_block" if (y + z) % 4 else "deepslate_bricks")
        for x in (C - 4, C + 4):
            for y in range(CY0, CY1 + 1):
                w.put(x, y, z, "deepslate_bricks" if y < CY1 else "polished_deepslate")
        w.put(C - 7, CY0 + 2, z, "candle")
        w.put(C + 7, CY0 + 2, z, "candle")
    for y in range(CY0, CY1):
        for z in range(C + 15, ZS - 6):
            if hsh(0, y, z) < 0.5:
                w.put(C - 8, y, z, "bone_block")
                w.put(C + 8, y, z, "bone_block")
    # down-stair at the west end of the nave, up-stair into the crossing
    for k in range(9):
        for x in range(C - 2, C + 3):
            w.put(x, G - k, ZS - 8 - k, "S:stone_brick:south:bottom")
            for y in range(G - k + 1, G + 1):
                w.put(x, y, ZS - 8 - k, "air")
            w.put(x, G - k + 1 + 4, ZS - 8 - k, "air")
    for k in range(9):
        for x in range(C - 2, C + 3):
            z = C + 22 - k
            w.put(x, CY0 + k, z, "S:stone_brick:north:bottom")
            for y in range(CY0 + k + 1, G + 1):
                w.put(x, y, z, "air")
    for x in range(C - 3, C + 4):
        for z in range(C + 13, C + 23):
            if abs(x - C) == 3:
                w.put(x, G, z, "polished_deepslate")
                w.put(x, G + 1, z, "L:polished_deepslate:bottom")

    # --- candles: arena edges, stands, chandeliers on chains
    for z in range(C - 11, C + 12, 3):
        for x in (C - 10, C + 10):
            w.put(x, G + 1, z, "polished_deepslate")
            w.put(x, G + 2, z, "candle")
    for x in list(range(C - 30, C - 12, 3)) + list(range(C + 13, C + 31, 3)):
        for z in (C - 9, C + 9):
            w.put(x, G + 1, z, "polished_deepslate")
            w.put(x, G + 2, z, "candle")
    for (cx2, cz2) in ((C, C + 20), (C, C + 36), (C - 22, C), (C + 22, C)):
        for y in range(G + 14, TOP + 1):
            w.put(cx2, y, cz2, "iron_chain")
        w.layer(G + 13, w.ring(cx2, cz2, 3, 1), "L:dark_oak:bottom")
        w.candles(w.ring(cx2, cz2, 3, 1), G + 14, 0.9)
    w.candles(w.rect(C - 9, C + 9, C - 9, C + 9) & ~w.disc(C, C, 7) & (hsh(w.XX, 5, w.ZZ) < 0.06), G + 1, 1.0)
    tp = []
    for (dx, dz) in ((-7, -7), (7, -7), (7, 7), (-7, 7)):
        rune_circle(w, C + dx, G, C + dz, 1)
        tp.append((C + dx, C + dz))

    avoid = court | w.rect(C - 6, C + 6, ZS, 239) | (np.hypot(w.XX - (C - 46), w.ZZ - 238) < 50)
    w.forest(80, avoid=avoid)

    info = {
        "yA": G + 1, "G": G, "tp": tp, "cx": C, "cz": C, "top": spire_top + 2,
        "cams": {
            "far": {"eye": (C - 46, 44, 238), "target": (C, G + 34, C + 4), "fov": 60, "fog": 280},
            "mid": {"eye": (C - 92, G + 46, C + 78), "target": (C, G + 26, C + 4), "fov": 54},
            "arena": {"eye": (C + 58, G + 52, C + 40), "target": (C - 2, G + 6, C + 6), "fov": 58,
                      "cut": (C + 1, C + 44, G - 10, ZA - 16, ZS + 4), "amb": 0.40},
        },
        "sec_axis": "x", "sec_range": (ZA - 20, ZS + 28),
        "labels": [
            ((C, G + 4, ZS + 2), "1 portal"),
            ((C, G + 4, C + 32), "2 nave"),
            ((C, G - 5, C + 30), "3 ossuary crypt"),
            ((C, G - 2, C + 18), "4 stair up"),
            ((C, G + 5, C), "5 crossing arena"),
            ((C, G + 6, ZA - 4), "6 phylactery altar"),
            ((C, LY + 10, C), "7 open lantern (light)"),
        ],
        "arena_r": 12, "plan_box": (C - 34, C + 35, ZA - 16, C + 20), "plan_top": 12,
        "title": "B  Sunken Bone Cathedral",
        "arena_span": "crossing 25 x 25, 37 to the altar",
        "plan_marks": [((C, C + 18), "crypt stair comes up", (255, 200, 120)),
                       ((C, ZA - 4), "phylactery altar", (140, 255, 200)),
                       ((C - 29, C - 5), "open rose window", (220, 160, 255))],
    }
    return w, info


# ------------------------------------------------------------------ C: floating broken tower
def build_C():
    w = World(240, 170, 240, seed=37)
    G = 22
    yA = G + 80                # arena floor on the floating top
    RT = 11                    # ruined tower radius

    def hmod(H):
        d = np.hypot(w.XX - C, w.ZZ - C)
        return H + 3.0 * np.exp(-(d / 26.0) ** 2)

    w.terrain(base=20, amp=3.5, hmod=hmod)
    rng = np.random.default_rng(5)

    def wl(y):
        return wall_mix(y, G)

    # --- ruined base tower: octagonal stump with a jagged broken top
    w.foundation(w.octa(C, C, RT + 2), G - 1)
    w.layer(G - 1, w.octa(C, C, RT + 2), FOUND)
    w.stairs_layer(G, w.octa(C, C, RT + 2) & ~w.octa(C, C, RT + 1), C, C, "cobblestone")
    ang = w.angle(C, C)
    shell = w.octa(C, C, RT) & ~w.octa(C, C, RT - 2)
    brk = G + 30 + 7 * np.sin(ang * 3 + 0.7) + 5 * np.sin(ang * 7) + 4 * hsh(w.XX, 1, w.ZZ)
    for y in range(G, G + 48):
        w.layer(y, shell & (brk > y), wl(y))
        w.clear(y, w.octa(C, C, RT - 2))
    for yb in (G + 12, G + 24):
        w.band(C, C, yb, (w.octa(C, C, RT + 1) & ~w.octa(C, C, RT)) & (brk > yb + 1))
    for i in range(8):
        a = i * math.pi / 4 + math.pi / 8
        for y0 in (G + 4, G + 15, G + 27):
            if G + 30 + 7 * math.sin(a * 3 + 0.7) > y0 + 5:
                w.window(C, C, a, RT, 2, y0, 4, glass="dark_window")
    # corner buttresses, some broken lower
    for i in range(8):
        a = i * math.pi / 4
        top = G + 10 + int(14 * hsh(i, 0, 3))
        for k in range(4):
            rr = RT + 1 + k * 0.8
            for y in range(G - 1, top - k * 3):
                w.put(C + math.cos(a) * rr, y, C + math.sin(a) * rr, "stone_bricks" if hsh(i, y, k) > 0.3 else "mossy_stone_bricks")
    # door and broken inner spiral up to the climb start on the ruin top
    for y in range(G, G + 6):
        for dx in (-1, 0, 1):
            for z in range(C + RT - 2, C + RT + 2):
                if y < G + 5 or dx == 0:
                    w.put(C + dx, y, z, "air")
    w.spiral(C, C, G, G + 32, 2, RT - 2.5, step=0.36)
    for y in range(G + 8, G + 32):
        if hsh(0, y, 9) < 0.18:
            w.clear(y, w.ring(C, C, RT - 3, 4) & (hsh(w.XX, y, w.ZZ) < 0.6))
    w.layer(G + 32, w.octa(C, C, RT - 2) & (w.angle(C, C) > -0.4) & (w.angle(C, C) < 1.9), FLOOR)
    # rubble around the stump, a fallen tower segment
    for _ in range(26):
        a = rng.uniform(0, 2 * math.pi)
        rr = rng.uniform(RT + 3, RT + 16)
        x, z = C + math.cos(a) * rr, C + math.sin(a) * rr
        g = w.H[int(x), int(z)]
        w._blob(x, g + 0.5, z, rng.uniform(1.2, 2.8), rng.uniform(0.8, 1.8), rng.uniform(1.2, 2.8),
                ["mossy_cobblestone", "cobblestone", "cracked_stone_bricks", "mossy_stone_bricks"][rng.integers(4)], holes=0.3)
    # fallen segment lying toward the south-east
    fa = math.pi * 0.28
    for t in range(0, 22):
        cx2 = C + math.cos(fa) * (RT + 5 + t)
        cz2 = C + math.sin(fa) * (RT + 5 + t)
        g = w.H[int(cx2), int(cz2)] + 4
        for k in range(0, 360, 12):
            if 200 < k < 300 and t > 4:
                continue
            ka = math.radians(k)
            off = 4.2 * math.cos(ka)
            w.put(cx2 - math.sin(fa) * off, g + 4.2 * math.sin(ka), cz2 + math.cos(fa) * off,
                  "stone_bricks" if hsh(t, k, 1) > 0.35 else "mossy_stone_bricks" if hsh(t, k, 2) > 0.4 else "cracked_stone_bricks")
            if t % 7 == 3:
                w.put(cx2 - math.sin(fa) * off * 1.15, g + 4.8 * math.sin(ka), cz2 + math.cos(fa) * off * 1.15, "deepslate_bricks")

    # --- floating top: jagged inverted cone of rock and foundation
    UD = 24
    xs = w.XX - C
    zs = w.ZZ - C
    rough = bk.ndimage.gaussian_filter(rng.normal(size=(240, 240)), 1.5)
    rough /= np.abs(rough).max()
    dist = np.hypot(xs, zs)
    for k in range(UD):
        y = yA - 1 - k
        r = 17.5 * (1 - (k / UD) ** 0.8) + 2.5 * rough[w.XX, w.ZZ] * (0.4 + k / UD)
        m = dist <= r
        if k == UD - 1:
            m &= dist < 2
        mat = FOUND if k < 4 else (("stone", 0.45), ("andesite", 0.15), ("tuff", 0.15), ("deepslate", 0.15),
                                   ("mossy_cobblestone", 0.1))
        w.layer(y, m, mat)
    # dripping stalactite spikes under the rock
    for _ in range(18):
        a = rng.uniform(0, 2 * math.pi)
        rr = rng.uniform(2, 12)
        x, z = C + math.cos(a) * rr, C + math.sin(a) * rr
        top = yA - 4
        while w.get(int(x), top, int(z)) != "air" and top > yA - 40:
            top -= 1
        L = int(rng.integers(3, 9))
        for k in range(L):
            w.put(x, top - k, z, "dripstone_block" if False else ("deepslate" if k < L - 2 else "cobbled_deepslate"))
    # drum wall around the arena, broken parapet
    w.layer(yA, w.disc(C, C, 16), "polished_andesite")
    for y in range(yA - 6, yA + 1):
        w.layer(y, w.ring(C, C, 17, 2), wl(y + 40))
    w.band(C, C, yA - 6, w.ring(C, C, 18, 1))
    for i in range(16):
        a = i * math.pi / 8
        for y in range(yA - 14, yA + 1):
            rr = 17.6 + max(0, (yA - 6 - y)) * -0.25
            w.put(C + math.cos(a) * rr, y, C + math.sin(a) * rr, "deepslate_bricks")
    par = w.ring(C, C, 17, 1)
    w.layer(yA + 1, par, wl(G))
    w.crenels(C, C, yA + 2, par & (hsh(w.XX, 0, w.ZZ, 9) > 0.08) & ~((w.angle(C, C) > 0.5) & (w.angle(C, C) < 1.0)),
              mat=wl(G))
    # arena floor pattern
    w.layer(yA, w.ring(C, C, 15, 1), "deepslate_bricks")
    w.layer(yA, w.ring(C, C, 10, 1), "polished_deepslate")
    w.layer(yA, w.disc(C, C, 3.2), "chiseled_deepslate")
    for i in range(8):
        a = i * math.pi / 4
        for rr in np.arange(4, 15, 0.5):
            w.put(C + math.cos(a) * rr, yA, C + math.sin(a) * rr, "deepslate_bricks")
    w.layer(yA, w.disc(C, C, 16) & (hsh(w.XX, 2, w.ZZ) < 0.07), "cracked_stone_bricks")
    w.layer(yA, w.disc(C, C, 16) & (hsh(w.XX, 3, w.ZZ) < 0.06), "mossy_stone_bricks")
    # broken arcade around the floor: 8 piers, pointed arches, some fallen
    PR = 15.5
    heights = [16, 9, 14, 6, 17, 12, 5, 15]
    pier = []
    for i in range(8):
        a = i * math.pi / 4 + math.pi / 8
        x, z = C + math.cos(a) * PR, C + math.sin(a) * PR
        pier.append((x, z, heights[i]))
        for y in range(yA + 1, yA + 1 + heights[i]):
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    if abs(dx) + abs(dz) < 2 or y < yA + 3:
                        w.put(x + dx, y, z + dz, "deepslate_bricks" if hsh(x, y, dz) > 0.2 else "cracked_deepslate_bricks")
        if heights[i] > 10:
            w.put(x, yA + 1 + heights[i], z, "soul_lantern")
    for i in range(8):
        x0, z0, h0 = pier[i]
        x1, z1, h1 = pier[(i + 1) % 8]
        if min(h0, h1) < 12:
            continue
        for t in np.linspace(0, 1, 40):
            x = x0 + (x1 - x0) * t
            z = z0 + (z1 - z0) * t
            y = yA + 10 + 5 * math.sin(t * math.pi) ** 0.6
            w.put(x, y, z, "stone_bricks")
            w.put(x, y + 1, z, "stone_bricks")
    # half arches springing from the broken piers
    for i in (1, 5):
        x0, z0, h0 = pier[i]
        x1, z1, h1 = pier[(i + 1) % 8]
        for t in np.linspace(0, 0.35, 15):
            x = x0 + (x1 - x0) * t
            z = z0 + (z1 - z0) * t
            w.put(x, yA + h0 - 1 + 4 * t, z, "stone_bricks")
    # teleport runes with candle pedestals, central phylactery plinth
    tp = []
    for i in range(4):
        a = i * math.pi / 2
        x, z = int(round(C + math.cos(a) * 9)), int(round(C + math.sin(a) * 9))
        rune_circle(w, x, yA, z, 1)
        tp.append((x, z))
    for i in range(8):
        a = i * math.pi / 4 + math.pi / 8
        x, z = C + math.cos(a) * 13, C + math.sin(a) * 13
        w.put(x, yA + 1, z, "polished_deepslate")
        w.put(x, yA + 2, z, "L:polished_deepslate:bottom")
        w.put(x, yA + 3, z, "candle")
    w.candles(w.ring(C, C, 16, 1), yA + 1, 0.0)
    w.candles(w.disc(C, C, 14.5) & ~w.disc(C, C, 4) & (hsh(w.XX, 8, w.ZZ) < 0.05), yA + 1, 1.0)
    w.candles(w.ring(C, C, 16, 2), yA + 3, 0.35, seed=4)
    for y in range(yA + 1, yA + 3):
        w.layer(y, w.disc(C, C, 1.2), "polished_deepslate")
    w.put(C, yA + 3, C, "gold_block")
    w.put(C, yA + 4, C, "phylactery")

    # --- soul chains: four diagonal chains from ground anchors to the rim
    anchors = []
    for i in range(4):
        a = math.pi / 4 + i * math.pi / 2
        ax, az = C + math.cos(a) * 46, C + math.sin(a) * 46
        g = int(w.H[int(ax), int(az)])
        anchors.append((ax, az, g))
        base = w.rect(int(ax) - 2, int(ax) + 2, int(az) - 2, int(az) + 2)
        w.foundation(base, g)
        for y in range(g, g + 3):
            w.layer(y, base if y == g else w.rect(int(ax) - 1, int(ax) + 1, int(az) - 1, int(az) + 1), DEEP)
        for y in range(g + 3, g + 11):
            w.put(ax, y, az, "deepslate_bricks" if y < g + 9 else "chiseled_polished_blackstone")
        w.put(ax, g + 11, az, "soul_lantern")
        for dx, dz in ((2, 2), (-2, 2), (2, -2), (-2, -2)):
            w.put(ax + dx, g + 1, az + dz, "soul_campfire")
        p0 = np.array([ax, g + 9, az])
        p1 = np.array([C + math.cos(a) * 16, yA - 8, C + math.sin(a) * 16])
        n = int(np.linalg.norm(p1 - p0) / 1.5)
        perp = np.array([-math.sin(a), 0, math.cos(a)])
        for j in range(n):
            t = j / n
            p = p0 + (p1 - p0) * t
            p[1] -= 6 * math.sin(t * math.pi)          # slight sag
            if j % 2 == 0:
                for s in (-1, 0, 1):
                    w.put(*(p + perp * s * 0.6), "chain_link")
                w.put(p[0], p[1] + 1, p[2], "chain_link")
                w.put(p[0], p[1] - 1, p[2], "chain_link")
            else:
                w.put(*p, "chain_link")
        # iron collar on the rim where the chain bites
        cx2, cz2 = int(round(p1[0])), int(round(p1[2]))
        for y in range(yA - 10, yA - 5):
            w.put(cx2, y, cz2, "chain_link")
        w.layer(yA - 7, w.disc(cx2, cz2, 1.5), "polished_blackstone_bricks")

    # --- climb: broken stair fragments circling up from the ruin top to a door in the drum
    y_start, y_end = G + 33, yA - 5
    turns = 1.15
    a0 = -0.2
    RR = 21.0
    nfrag = 9
    total = int((y_end - y_start))
    steps_per = total / nfrag
    for f in range(nfrag):
        s0 = int(f * steps_per)
        s1 = int((f + 1) * steps_per) - (2 if f < nfrag - 1 else 0)
        for s in range(s0, s1):
            t = s / total
            a = a0 + turns * 2 * math.pi * t
            y = y_start + s
            r = RR - 4 * t
            ca, sa = math.cos(a), math.sin(a)
            for rr in np.arange(r - 1.5, r + 1.6, 0.5):
                x, z = C + ca * rr, C + sa * rr
                fc = bk.toward(-sa, ca)
                face = {"north": "north", "south": "south", "east": "east", "west": "west"}[str(fc)]
                w.put(x, y, z, f"S:stone_brick:{face}:bottom")
                w.put(x, y - 1, z, "stone_bricks" if hsh(x, y, z) > 0.3 else "mossy_stone_bricks")
            # rough rock under each fragment
            if s == (s0 + s1) // 2:
                w._blob(C + ca * r, y - 3, C + sa * r, 2.5, 2.6, 2.5, "cobblestone", holes=0.35)
                w._blob(C + ca * r, y - 5.5, C + sa * r, 1.4, 2.0, 1.4, "andesite", holes=0.2)
        # a soul lantern on every other fragment
        if f % 2 == 0:
            t = (s0 + 2) / total
            a = a0 + turns * 2 * math.pi * t
            r = RR - 4 * t + 1.5
            w.put(C + math.cos(a) * r, y_start + s0 + 2, C + math.sin(a) * r, "soul_lantern")
    # the first fragment rests on the ruin wall top; landing and door into the drum at the end
    a_end = a0 + turns * 2 * math.pi
    ex, ez = C + math.cos(a_end) * 17, C + math.sin(a_end) * 17
    for y in range(y_end, y_end + 5):
        for d in (-1, 0, 1):
            for rr in (15.5, 16.5, 17.5, 18.5):
                w.put(C + math.cos(a_end) * rr - math.sin(a_end) * d, y, C + math.sin(a_end) * rr + math.cos(a_end) * d, "air")
    w._blob(C + math.cos(a_end) * 19.5, y_end - 2, C + math.sin(a_end) * 19.5, 3, 1.6, 3, "stone_bricks", holes=0.1)
    for y in range(yA - 5, yA):
        w.put(C + math.cos(a_end) * 14.5, y, C + math.sin(a_end) * 14.5, "S:stone_brick:north:bottom")
    # floating debris
    for _ in range(22):
        a = rng.uniform(0, 2 * math.pi)
        rr = rng.uniform(20, 34)
        y = rng.uniform(G + 30, yA + 10)
        w._blob(C + math.cos(a) * rr, y, C + math.sin(a) * rr, rng.uniform(0.8, 2.0), rng.uniform(0.8, 1.6),
                rng.uniform(0.8, 2.0), ["stone_bricks", "mossy_cobblestone", "cobblestone", "deepslate_bricks"][rng.integers(4)],
                holes=0.25)
    avoid = np.hypot(w.XX - C, w.ZZ - C) < RT + 18
    for ax, az, g in anchors:
        avoid |= np.hypot(w.XX - ax, w.ZZ - az) < 6
    avoid |= np.hypot(w.XX - (C + 36), w.ZZ - 238) < 50
    w.forest(85, avoid=avoid)

    info = {
        "yA": yA, "G": G, "tp": tp, "cx": C, "cz": C, "top": yA + 22,
        "cams": {
            "far": {"eye": (C + 36, 44, 238), "target": (C, G + 52, C), "fov": 62, "fog": 280},
            "mid": {"eye": (C + 84, G + 52, C + 76), "target": (C, G + 50, C), "fov": 60},
            "arena": {"eye": (C + 22, yA + 22, C + 28), "target": (C - 2, yA + 1, C - 2), "fov": 70},
        },
        "labels": [
            ((C, G + 3, C + RT), "1 ruin door"),
            ((C, G + 18, C), "2 broken inner stair"),
            ((C + 9, G + 34, C), "3 ruin top"),
            ((C - 19, G + 52, C), "4 floating stair pieces"),
            ((C, yA - 12, C), "5 hanging rock"),
            ((C, yA + 3, C), "6 arena"),
        ],
        "arena_r": 16, "plan_top": 8,
        "title": "C  Chained Broken Tower",
        "arena_span": "33 blocks across, open sky",
        "plan_marks": [((int(round(ex)), int(round(ez))), "climb door", (255, 200, 120)),
                       ((C + 2, C + 2), "phylactery", (140, 255, 200))],
    }
    return w, info
