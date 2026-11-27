"""Lich Tower structure direction blockouts (three options), built as voxel worlds and rendered offline.

    python tools/tower_blockouts.py OUT_DIR [A|B|C ...] [--views far,mid,arena,plan] [--scale 0.5]

Each build_X() returns (world, info) where info holds cameras, the arena floor height and route labels used by the
plan/section sketch.
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402
from blockout_kit import FLOOR, FOUND, ROOF, TRIM, World, hsh, wall_mix  # noqa: E402

C = 120


# ------------------------------------------------------------------ shared pieces
def round_wall(w, cx, cz, y0, y1, r, th, g0, ribs=0, rib_off=0.0, rib_mat=TRIM, inner=None):
    ring = w.ring(cx, cz, r, th)
    for y in range(y0, y1 + 1):
        w.layer(y, ring, wall_mix(y, g0))
        if inner is not None:
            w.clear(y, w.disc(cx, cz, r - th))
    if ribs:
        for i in range(ribs):
            a = rib_off + 2 * math.pi * i / ribs
            x, z = cx + math.cos(a) * (r + 1), cz + math.sin(a) * (r + 1)
            for y in range(y0, y1):
                w.put(x, y, z, "deepslate_bricks" if hsh(x, y, z) > 0.2 else "polished_deepslate")
            xs, zs = int(round(x)), int(round(z))
            f = bk.toward(xs - cx, zs - cz)
            w.put(xs, y1, zs, f"S:deepslate_brick:{f}:bottom")


def setoff(w, cx, cz, y, r_out, r_in):
    """sloped set-off where a wall steps in: stairs leaning on the narrower wall"""
    m = w.disc(cx, cz, r_out) & ~w.disc(cx, cz, r_in)
    w.stairs_layer(y, m, cx, cz, "stone_brick", "bottom")


def corbel_flare(w, cx, cz, y0, r0, r1, mat=TRIM, step=1.0):
    """inverted stepped cone: radius grows from r0 to r1 going up, upside-down stairs on each overhang"""
    r, y = r0, y0
    prev = w.disc(cx, cz, r0)
    while r < r1:
        r = min(r + step, r1)
        m = w.disc(cx, cz, r)
        shell = m & ~w.disc(cx, cz, r - 2.5)
        w.layer(y, shell & prev, mat)
        w.stairs_layer(y, shell & ~prev, cx, cz, "deepslate_brick", "top")
        prev = m
        y += 1
    return y


def turret(w, cx, cz, ybase, ytop, r, g0, roof_h=None, corbel_from=None, roof_r=None, windows=2, finial=True):
    """small round turret; corbelled out from a wall when corbel_from is given"""
    if corbel_from is not None:
        rr = 0.6
        for y in range(corbel_from, ybase):
            m = w.disc(cx, cz, rr)
            w.layer(y, m & ~w.disc(cx, cz, rr - 1.5), TRIM)
            rr = min(rr + 0.7, r)
    round_wall(w, cx, cz, ybase, ytop, r, 1, g0)
    w.layer(ybase, w.disc(cx, cz, r - 1), FLOOR)
    w.band(cx, cz, ytop, w.ring(cx, cz, r + 1, 1))
    for i in range(windows):
        a = 2 * math.pi * i / windows + 0.4
        w.window(cx, cz, a, r, 1, ybase + 2, 3, glass="lit_window" if i == 0 else "dark_window")
    rh = roof_h or int(r * 2.6)
    w.cone(cx, cz, ytop + 1, roof_r or r + 1.5, rh, octagonal=False, tip=3 if finial else 0)


def rune_circle(w, cx, y, cz, r=2):
    m = w.ring(cx, cz, r, 1)
    w.layer(y, m, "rune")
    w.put(cx, y, cz, "chiseled_polished_blackstone")
    for dx, dz in ((r + 1, 0), (-r - 1, 0), (0, r + 1), (0, -r - 1)):
        w.put(cx + dx, y, cz + dz, "rune")


# ------------------------------------------------------------------ A: necromancer's spire
def build_A(gate=True):
    w = World(240, 170, 240, seed=11)
    G = 27

    def hmod(H):
        d = np.hypot(w.XX - C, w.ZZ - C)
        H = H + 8.0 * np.exp(-(d / 30.0) ** 2)
        # sunken approach lane from the south
        lane = (np.abs(w.XX - C) < 4) & (w.ZZ > C + 18)
        return np.where(lane, np.minimum(H, H - 0.5), H)

    w.terrain(base=19, amp=3.5, hmod=hmod)
    # rocky knoll outcrops
    d = np.hypot(w.XX - C, w.ZZ - C)
    rock = (d < 26) & (hsh(w.XX, 0, w.ZZ, 5) < 0.5) & (bk.ndimage.gaussian_filter(w.rng.normal(size=(240, 240)), 2) > 0.1)
    for x, z in zip(*np.nonzero(rock)):
        w.put(x, w.H[x, z] + 1, z, "mossy_cobblestone" if hsh(x, 1, z) < 0.5 else "stone")

    # plinth: battered octagon with a terrace on top
    for y in range(G - 12, G + 3):
        r = 16 if y < G - 1 else 15
        m = w.octa(C, C, r)
        w.layer(y, m, FOUND if y < G - 2 else wall_mix(y, G))
    w.foundation(w.octa(C, C, 16), G - 12)
    w.stairs_layer(G - 1, w.octa(C, C, 16) & ~w.octa(C, C, 15), C, C, "cobblestone", "bottom")
    w.layer(G + 2, w.octa(C, C, 14), FLOOR)
    edge = w.octa(C, C, 15) & ~w.octa(C, C, 14)
    w.band(C, C, G + 2, edge)
    w.crenels(C, C, G + 3, edge)
    # buttress spurs on the plinth corners
    for i in range(8):
        a = math.pi / 8 + i * math.pi / 4
        for k in range(5):
            x, z = C + math.cos(a) * (16 + k * 0.8), C + math.sin(a) * (16 + k * 0.8)
            top = G + 1 - k * 2
            for y in range(w.H[int(x), int(z)] - 1, top + 1):
                w.put(x, y, z, "stone_bricks" if hsh(x, y, z) > 0.3 else "mossy_stone_bricks")
            w.put(x, top + 1, z, f"S:stone_brick:{bk.toward(round(x) - C, round(z) - C)}:bottom")

    # shaft stages
    stages = [(G + 3, G + 40, 9), (G + 41, G + 70, 8), (G + 71, G + 94, 7)]
    for i, (y0, y1, r) in enumerate(stages):
        round_wall(w, C, C, y0, y1, r, 2, G, ribs=8, rib_off=math.pi / 8)
        w.clear(y0, w.disc(C, C, r - 2))
        w.layer(y0, w.disc(C, C, r - 2), FLOOR)
        w.band(C, C, y1, w.ring(C, C, r + 1, 1))
        if i:
            setoff(w, C, C, y0, stages[i - 1][2], r)
        for k in range(8):
            a = k * math.pi / 4
            for yy in range(y0 + 5, y1 - 4, 9):
                w.window(C, C, a + (0.0 if (yy // 9) % 2 else 0.0), r, 2, yy, 4,
                         glass="lit_window" if hsh(k, yy, 1) < 0.25 else "dark_window")
    # tower foot
    round_wall(w, C, C, G + 3, G + 6, 10, 1, G)
    w.stairs_layer(G + 7, w.ring(C, C, 10, 1), C, C, "stone_brick", "bottom")
    # interior spiral for the last stretch to the crown
    w.spiral(C, C, G + 86, G + 104, 1, 4)

    # crown: flare on brackets, arena floor, parapet
    yA = G + 104
    top = corbel_flare(w, C, C, G + 95, 7, 17)
    for y in range(top, yA):
        w.layer(y, w.disc(C, C, 17) & ~w.disc(C, C, 14.5), TRIM)
    for i in range(8):   # big brackets under the flare
        a = math.pi / 8 + i * math.pi / 4
        for k in range(14):
            y = G + 84 + k
            reach = 7 + max(0, k - 3) * 0.9
            for rr in np.arange(7, reach + 0.01, 0.5):
                for side in (-0.06, 0, 0.06):
                    w.put(C + math.cos(a + side) * rr, y, C + math.sin(a + side) * rr, "deepslate_bricks")
    w.layer(yA, w.disc(C, C, 16), FLOOR)
    rr = np.hypot(w.XX - C, w.ZZ - C)
    w.layer(yA, w.disc(C, C, 16) & (np.abs(rr - 13) < 0.6), "polished_deepslate")
    w.layer(yA, w.disc(C, C, 16) & (np.abs(rr - 6) < 0.6), "polished_deepslate")
    rune_circle(w, C, yA, C, 2)
    par = w.ring(C, C, 17, 1)
    w.layer(yA, par, TRIM)
    w.band(C, C, yA - 1, w.ring(C, C, 18, 1))
    w.crenels(C, C, yA + 1, par, mat=wall_mix(yA, G))
    # inner candle ledge
    w.layer(yA + 1, w.ring(C, C, 16, 1), "L:polished_deepslate:bottom")
    w.candles(w.ring(C, C, 17, 1), yA + 2, 0.5)

    # four rune pylons (teleport points) on bartizans at N/E/S/W
    tp = []
    for i in range(4):
        a = i * math.pi / 2
        px, pz = int(round(C + math.cos(a) * 18)), int(round(C + math.sin(a) * 18))
        for y in range(G + 96, yA + 1):
            rr_ = min(0.6 + (y - G - 96) * 0.5, 3.0)
            w.layer(y, w.disc(px, pz, rr_), TRIM if y < yA else FLOOR)
        w.layer(yA + 1, w.ring(px, pz, 3, 1), wall_mix(yA, G))
        w.candles(w.ring(px, pz, 3, 1), yA + 2, 0.7)
        for y in range(yA + 1, yA + 22):
            h = y - yA
            half = 1 if h < 13 else 0
            m = w.rect(px - half, px + half, pz - half, pz + half)
            mat = "chiseled_deepslate" if h in (1, 12) else "polished_blackstone_bricks" if h < 13 else "deepslate_tiles"
            if h in (6, 7):
                mat = "rune"
            w.layer(y, m, mat)
        w.put(px, yA + 22, pz, "gold_block")
        w.put(px, yA + 23, pz, "soul_lantern")
        for dx, dz in ((2, 0), (-2, 0), (0, 2), (0, -2)):
            w.put(px + dx, yA + 2, pz + dz, "S:polished_blackstone_brick:" +
                  {(2, 0): "west", (-2, 0): "east", (0, 2): "north", (0, -2): "south"}[(dx, dz)] + ":bottom")
        tx, tz = int(round(C + math.cos(a) * 10.5)), int(round(C + math.sin(a) * 10.5))
        rune_circle(w, tx, yA, tz, 1)
        tp.append((tx, tz))

    # stairhead turret at NW where the climb comes out
    sa = 5 * math.pi / 4
    sx, sz = int(round(C + math.cos(sa) * 17)), int(round(C + math.sin(sa) * 17))
    turret(w, sx, sz, yA, yA + 13, 3, G, roof_h=14, corbel_from=G + 92, roof_r=4.5)
    for y in range(yA + 1, yA + 4):
        w.put(sx + 2, y, sz + 2, "air")
        w.put(sx + 1, y, sz + 2, "air")

    # external climb: helix ledge on corbels, rail on the outside
    y0, y1, turns = G + 3, G + 86, 3.0
    a0 = math.pi / 2
    total = turns * 2 * math.pi
    def rt(y):
        for (s0, s1, r) in stages:
            if y <= s1:
                return r
        return 7
    mini = []
    for s in np.arange(0, total, 0.004):
        y = y0 + (y1 - y0) * s / total
        a = a0 + s
        r = rt(y) + (1 if y < G + 7 else 0)
        yi = int(math.floor(y))
        ca, sa_ = math.cos(a), math.sin(a)
        for d in (1, 2, 3):
            x, z = C + ca * (r + d), C + sa_ * (r + d)
            for yy in range(yi + 1, yi + 4):
                w.put(x, yy, z, "air")
            if d < 3:
                w.put(x, yi, z, "stone_bricks" if hsh(int(x), yi, int(z)) > 0.2 else "mossy_stone_bricks")
                if y - yi >= 0.5:
                    w.put(x, yi + 1, z, "L:stone_brick:bottom")
        x3, z3 = C + ca * (r + 3), C + sa_ * (r + 3)
        w.put(x3, yi, z3, "deepslate_bricks")
        w.put(x3, yi + 1, z3, "L:deepslate_brick:bottom" if int(s * 40) % 9 else "deepslate_bricks")
        if int(s * 40) % 27 == 0:
            w.put(x3, yi + 2, z3, "soul_lantern")
        xs, zs = int(round(C + ca * (r + 2))), int(round(C + sa_ * (r + 2)))
        f = bk.toward(xs - C, zs - C)
        if w.get(xs, yi - 1, zs) == "air":
            w.put(xs, yi - 1, zs, f"S:deepslate_brick:{f}:top")
        x3i, z3i = int(round(x3)), int(round(z3))
        if w.get(x3i, yi - 1, z3i) == "air":
            w.put(x3i, yi - 1, z3i, f"S:deepslate_brick:{bk.toward(x3i - C, z3i - C)}:top")
    # bartizan rooms on the climb (one per turn)
    for k in (1, 2):
        s = k * 2 * math.pi - 0.6
        y = int(y0 + (y1 - y0) * s / total)
        a = a0 + s
        r = rt(y) + 4
        bx, bz = int(round(C + math.cos(a) * r)), int(round(C + math.sin(a) * r))
        turret(w, bx, bz, y, y + 7, 3, G, roof_h=9, corbel_from=y - 7, roof_r=4.0)
        for yy in range(y + 1, y + 4):
            for dd in np.arange(-3.5, 3.6, 0.5):
                tx_ = bx + math.cos(a + math.pi / 2) * dd
                tz_ = bz + math.sin(a + math.pi / 2) * dd
                if w.get(round(tx_), yy, round(tz_)) not in ("air",) and np.hypot(round(tx_) - bx, round(tz_) - bz) < 3.6:
                    w.put(tx_, yy, tz_, "air")
        mini.append((bx, y, bz))
    # door into the shaft at the top of the helix
    ae = a0 + total
    for d in (5, 6, 7, 8):
        for yy in range(y1 + 1, y1 + 4):
            w.put(C + math.cos(ae) * d, yy, C + math.sin(ae) * d, "air")

    # gatehouse to the south and approach stair
    gz = C + 24
    for gx in ((C - 8, C + 8) if gate else ()):
        hb = int(w.H[gx, gz])
        round_wall(w, gx, gz, hb - 2, G + 16, 4, 1, G, ribs=4, rib_off=math.pi / 4)
        w.band(gx, gz, G + 16, w.ring(gx, gz, 5, 1))
        w.crenels(gx, gz, G + 17, w.ring(gx, gz, 5, 1))
        w.cone(gx, gz, G + 18, 4.5, 11)
        w.window(gx, gz, math.pi / 2, 4, 1, G + 8, 3, glass="lit_window")
    for y in (range(int(w.H[C, gz]) - 2, G + 12) if gate else ()):
        m = w.rect(C - 5, C + 5, gz - 1, gz + 1)
        w.layer(y, m, wall_mix(y, G))
    for y in (range(int(w.H[C, gz]) + 1, G + 8) if gate else ()):   # gate arch
        half = 2 if y < G + 6 else 1
        w.clear(y, w.rect(C - half, C + half, gz - 1, gz + 1))
    if gate:
        w.crenels(C, gz, G + 12, w.rect(C - 5, C + 5, gz - 1, gz + 1))
        w.put(C, G + 8, gz + 2, "soul_lantern")
    for z in range(gz - 1, C + 15):
        k = (gz - z)
        y = int(w.H[C, gz]) + max(0, int(k * 0.6))
        y = min(y, G + 2)
        for x in range(C - 2, C + 3):
            for yy in range(w.H[x, z] - 1, y):
                w.put(x, yy, z, "cobblestone" if hsh(x, yy, z) > 0.4 else "stone_bricks")
            w.put(x, y, z, "stone_bricks")
            for yy in range(y + 1, y + 4):
                w.put(x, yy, z, "air")
        for x in (C - 3, C + 3):
            w.put(x, y + 1, z, "L:stone_brick:bottom")
    for z in range(gz + 2, 240):
        for x in range(C - 2, C + 3):
            w.put(x, w.H[x, z], z, "dirt_path" if hsh(x, 0, z) > 0.25 else "coarse_dirt")

    avoid = (np.hypot(w.XX - C, w.ZZ - C) < 30) | ((np.abs(w.XX - C) < 8) & (w.ZZ > C))
    w.forest(80, avoid=avoid)

    info = {
        "yA": yA, "G": G, "tp": tp, "cx": C, "cz": C,
        "cams": {
            "far": {"eye": (C + 42, 52, 236), "target": (C, G + 60, C), "fov": 60, "fog": 260},
            "mid": {"eye": (C + 96, G + 64, C + 100), "target": (C, G + 66, C), "fov": 58},
            "arena": {"eye": (C + 20, yA + 24, C + 27), "target": (C - 2, yA + 2, C - 2), "fov": 70},
        },
        "section_axis": "z",
        "labels": [
            ((C, w.H[C, gz] + 2, gz), "1 gate"),
            ((C + 12, G + 6, C), "2 helix climb"),
            ((mini[0][0], mini[0][1] + 3, mini[0][2]), "3 bartizan room"),
            ((mini[1][0], mini[1][1] + 3, mini[1][2]), "4 bartizan room"),
            ((C, G + 90, C), "5 inner stair"),
            ((C, yA + 3, C), "6 crown arena"),
        ],
        "arena_r": 16, "top": yA + 30,
        "title": "A  Necromancer's Spire",
        "arena_span": "33 blocks across, open sky",
        "plan_marks": [((sx + 1, sz + 1), "climb comes up here", (255, 200, 120)),
                       ((C, C), "phylactery rises", (140, 255, 200))],
    }
    return w, info


VIEWS = ("far", "mid", "arena")


def below_normal():
    try:
        import ctypes
        k = ctypes.windll.kernel32
        k.SetPriorityClass(k.GetCurrentProcess(), 0x4000)
    except Exception:
        pass


def main():
    below_normal()
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    args = sys.argv[2:]
    scale = 1.0
    if "--scale" in args:
        scale = float(args[args.index("--scale") + 1])
        args = [a for i, a in enumerate(args) if a != "--scale" and (i == 0 or args[i - 1] != "--scale")]
    views = list(VIEWS) + ["plan"]
    if "--views" in args:
        views = args[args.index("--views") + 1].split(",")
        args = [a for i, a in enumerate(args) if a != "--views" and (i == 0 or args[i - 1] != "--views")]
    opts = [a for a in args if a in ("A", "B", "C")] or ["A", "B", "C"]
    import voxel_render as vr
    import plan_sketch
    for o in opts:
        if o == "A":
            w, info = build_A()
        else:
            import tower_bc
            w, info = getattr(tower_bc, "build_" + o)()
        G = vr.Grid(w)
        for v in views:
            if v == "plan":
                plan_sketch.draw(w, info, o).save(os.path.join(out, f"lich_{o}_plan.png"))
            else:
                cam = dict(info["cams"][v])
                kw = {}
                for key in ("fog", "amb", "interior_floor", "exposure", "sun"):
                    if key in cam:
                        kw[key] = cam.pop(key)
                GG = G
                if "cut" in cam:
                    x0, x1, y0, z0, z1 = cam.pop("cut")
                    keep = w.W.copy()
                    w.W[x0:x1, y0:, z0:z1] = 0
                    GG = vr.Grid(w)
                    w.W = keep
                img = vr.render_view(GG, cam, W=int(1600 * scale), H=int(900 * scale), **kw)
                img.save(os.path.join(out, f"lich_{o}_{v}.png"), optimize=True)
            print(o, v, flush=True)


if __name__ == "__main__":
    main()
