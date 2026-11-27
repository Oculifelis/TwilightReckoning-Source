"""Lich model directions: three cuboid blockouts in Minecraft pixels (16 per block), y up, front toward -z.

Flat colours only: a dark robe mass, warm bone as the second light, soul blue as the one accent, pale blue crossed
planes where a spirit flame would go (the textured model draws those as camera-facing flame planes). Renders go
through the shared boxmodel kit (z-buffered faces, edge lines).

    python boss_blockouts.py OUT_DIR          # lich_L{1,2,3}_front.png, lich_L{n}_34.png, lich_lineup.png
"""
import math
import os
import sys

sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/boxmodel")
from blockout_views import Model, box, cbox  # noqa: E402
import blockout_turn as bt  # noqa: E402
from blockout_turn import rbox, rod, render_cell, sheet  # noqa: E402
from PIL import Image  # noqa: E402

ROBE = "#2e3040"
ROBE_D = "#1f2029"
TRIM = "#4c5062"
IRON = "#5e5b6a"
WOOD = "#3d3630"
BONE = "#dbd2b8"
BONE_D = "#aaa18a"
VOID = "#0e0e15"
SOUL = "#36c4ff"
FLAME = "#a6ecff"
CORE = "#effbff"
CANDLE = "#cfc6a6"
SHADOW = "#8c8f88"
T = 0.25            # plane thickness

WING = 0.5     # collar wing fan (rz, radians)
FRONT = (0, 6)
THREE = (-35, 18)


def add(m, *bs):
    m.add(*bs)


def pl_x(x0, y0, z, w, h, c):
    """Plane facing front/back (spans x, y)."""
    return box(x0, y0, z - T / 2, w, h, T, c)


def pl_z(x, y0, z0, d, h, c):
    """Plane facing the sides (spans z, y)."""
    return box(x - T / 2, y0, z0, T, h, d, c)


def flame(m, x, y, z, w, h, n=3, core=True):
    """Spirit flame mark: n crossed planes about a vertical axis, a white core inside."""
    for k in range(n):
        add(m, rbox(x - w / 2, y, z - T / 2, w, h, T, FLAME, (x, y, z), (0, math.pi * k / n, 0)))
    if core:
        for k in range(2):
            add(m, rbox(x - w / 4, y, z - T / 2 - 0.05, w / 2, h * 0.55, T, CORE, (x, y, z),
                        (0, math.pi * k / 2 + 0.4, 0)))


def flame_down(m, x, y, z, tiers, n=3):
    """Spirit tail hanging down from y: tiers = [(w, h), ...] from the root down, each centred."""
    yy = y
    for i, (w, h) in enumerate(tiers):
        yy -= h
        for k in range(n):
            add(m, rbox(x - w / 2, yy, z - T / 2, w, h + 0.4, T, FLAME, (x, yy, z), (0, math.pi * k / n + 0.2, 0)))
        if i < len(tiers) - 1:
            for k in range(2):
                add(m, rbox(x - w / 4, yy, z - T / 2, w / 2, h + 0.4, T, CORE, (x, yy, z),
                            (0, math.pi * k / 2 + 0.6, 0)))


def rags_x(m, x0, x1, y, z, c, lens, step=2.0):
    """Ragged strips hanging from y along x at depth z (front or back hem)."""
    x, i = x0, 0
    while x < x1 - 0.1:
        w = min(step, x1 - x) - 0.3
        add(m, pl_x(x, y - lens[i % len(lens)], z, w, lens[i % len(lens)], c))
        x += step
        i += 1


def rags_z(m, x, z0, z1, y, c, lens, step=2.0):
    z, i = z0, 0
    while z < z1 - 0.1:
        d = min(step, z1 - z) - 0.3
        add(m, pl_z(x, y - lens[i % len(lens)], z, d, lens[i % len(lens)], c))
        z += step
        i += 1


def shadow(m, w, d, z=0.0):
    add(m, cbox(0, z - d / 2, w, 0.2, d, SHADOW))


def skull_face(m, cx, cy, z, eyes=SOUL, s=1.0):
    """Two dark sockets with a soul pupil and a nose slit on a front face at depth z (cx, cy = face centre)."""
    for sx in (-1, 1):
        add(m, box(cx + sx * 1.6 * s - s, cy, z - 0.3, 2 * s, 2 * s, 0.3, VOID))
        add(m, box(cx + sx * 1.6 * s - 0.5 * s, cy + 0.5 * s, z - 0.5, s, s, 0.3, eyes))
    add(m, box(cx - 0.5 * s, cy - 1.4 * s, z - 0.3, s, s, 0.3, VOID))


# --------------------------------------------------------------------------------------------------- L1
def lich_l1():
    """Crowned king: stepped bell robe hovering on its rags, a tall flared collar, a spiked iron crown burning soul
    fire, the phylactery caged and floating over his raised hand, tethered to the gem in his chest."""
    m = Model("L1 crowned king")
    shadow(m, 20, 16)
    # robe: three steps, hovering 3 px with rags to the ground
    add(m, cbox(3, -7.5, 21, 5, 15, ROBE))
    add(m, cbox(8, -6.5, 17, 6, 13, ROBE))
    add(m, cbox(14, -5.5, 13, 7, 11, ROBE))
    add(m, cbox(21, -4.5, 11, 8, 9, ROBE))
    for y0, h, z in ((3, 5, -7.5), (8, 6, -6.5), (14, 7, -5.5), (21, 8, -4.5)):
        add(m, cbox(y0, z - 0.3, 3, h, 0.3, TRIM))
    add(m, cbox(3, -7.9, 21, 1, 0.4, TRIM))
    rags_x(m, -10.5, 10.5, 3, -7.7, ROBE_D, (2.6, 1.8, 3.0, 2.2, 1.5, 2.8, 2.0, 3.0, 1.7, 2.4, 2.9))
    rags_x(m, -10.5, 10.5, 3, 7.7, ROBE_D, (2.2, 3.0, 1.6, 2.8, 2.4, 1.8, 3.0, 2.0, 2.5, 1.7, 2.6))
    for sx in (-1, 1):
        rags_z(m, sx * 10.7, -7.5, 7.5, 3, ROBE_D, (2.4, 1.6, 3.0, 2.0, 2.7, 1.8, 2.9, 2.2))
    # chest gem, the tether's anchor
    add(m, cbox(24, -5.2, 2.4, 2.4, 0.6, SOUL))
    add(m, cbox(23.5, -5.0, 3.4, 3.4, 0.4, IRON))
    # mantle and bone shoulder plates
    add(m, cbox(28, -5.5, 20, 4, 11, ROBE_D))
    for sx in (-1, 1):
        add(m, box(sx * 8 - 2.5, 30.5, -3.5, 5, 2.5, 7, BONE))
    # tall collar: back plate, flared side wings, spikes on the rim
    add(m, cbox(30, 3, 12, 13, 1.5, ROBE_D))
    add(m, cbox(31, 2.8, 9, 10, 0.4, VOID))
    for sx in (-1, 1):
        # collar wings fan up and out from the shoulders, pointed at the tips
        ang = sx * WING
        for x0, y0, w, h, c, dz in ((0, 0, 6, 14, ROBE_D, 0), (1, 1.5, 3.4, 10.5, VOID, -0.35),
                                    (2, 14, 2.6, 3.2, ROBE_D, 0)):
            xa = x0 if sx > 0 else -x0 - w
            add(m, rbox(sx * 4.5 + xa, 30 + y0, 1.2 + dz, w, h, 1.5 if c != VOID else 0.3, c,
                        (sx * 4.5, 30, 2), (0, 0, ang)))
    # skull, jaw, face
    add(m, cbox(31, -4, 7, 7, 7, BONE))
    add(m, cbox(29.5, -3.6, 5, 2, 5, BONE_D))
    skull_face(m, 0, 34, -4)
    for x in (-1.6, -0.4, 0.8):
        add(m, box(x, 30, -3.95, 0.7, 1.0, 0.3, VOID))
    # crown: band, spikes, front gem, soul fire inside
    add(m, cbox(37.5, -4.5, 8.4, 2, 8.4, IRON))
    for x, z, h in ((-3.7, -3.7, 4.5), (0, -3.7, 7), (3.7, -3.7, 4.5), (-3.7, 3.7, 5.5), (3.7, 3.7, 5.5),
                    (0, 3.7, 4), (-3.7, 0, 5), (3.7, 0, 5)):
        add(m, box(x - 0.6, 39.5, z - 0.6, 1.2, h, 1.2, IRON))
    add(m, cbox(38, -4.9, 1.6, 1.6, 0.4, SOUL))
    flame(m, 0, 39.5, 0.5, 3.4, 6)
    # arms: bell sleeves; the right one raised with the open hand under the phylactery
    add(m, rod((-9, 30, -1), (-11.5, 17, -2), 5, ROBE, 6))
    add(m, rod((-11.5, 17.5, -2), (-11.8, 15.5, -2.2), 3, BONE))
    rags_x(m, -14, -9, 16.5, -2, ROBE_D, (2.0, 3.0, 2.4), step=1.7)
    add(m, rod((9, 30, -1), (12, 23, -5), 5, ROBE, 6))
    add(m, rod((12, 23, -5), (13, 23.5, -10), 3, ROBE, 4))
    add(m, rod((13, 23.5, -10), (13, 23.5, -12.5), 2.6, BONE))
    for dx in (-1, 0, 1):
        add(m, rod((13 + dx, 23.8, -12.3), (13 + dx * 1.4, 25.3, -13.2), 0.7, BONE))
    # phylactery: iron caps, bone posts, soul core, floating over the hand
    px, py, pz = 13, 28, -12.5
    add(m, box(px - 2.2, py, pz - 2.2, 4.4, 1, 4.4, IRON))
    add(m, box(px - 2.2, py + 5, pz - 2.2, 4.4, 1, 4.4, IRON))
    add(m, box(px - 0.6, py + 6, pz - 0.6, 1.2, 1.5, 1.2, IRON))
    for dx in (-1.8, 1.2):
        for dz in (-1.8, 1.2):
            add(m, box(px + dx, py + 1, pz + dz, 0.6, 4, 0.6, BONE))
    add(m, box(px - 1, py + 1.5, pz - 1, 2, 3, 2, SOUL))
    add(m, rod((0, 25.2, -5.4), (px, py + 3, pz + 1), 0.45, FLAME))
    return m


# --------------------------------------------------------------------------------------------------- L2
def lich_l2():
    """Hunched scholar: narrow robe dragging a long torn train, a bent spine with bone knobs through the cloth, a
    deep hood pushed forward, a scythe-crook staff with a soul lantern, an open book of blue pages, the phylactery
    jar chained to the belt."""
    m = Model("L2 hunched scholar")
    shadow(m, 18, 16, z=2)
    # lower robe and train
    add(m, cbox(4.5, -5, 11, 9.5, 10, ROBE))
    add(m, cbox(4.5, -5.3, 2, 9, 0.3, TRIM))
    for sx in (-1, 1):
        add(m, box(sx * 2.5 - 0.8, 0.8, -1.5, 1.6, 4.5, 1.6, BONE))
        add(m, box(sx * 2.5 - 1.3, 0, -4.2, 2.6, 1.0, 4.2, BONE))
        for dx in (-0.8, 0.4):
            add(m, box(sx * 2.5 + dx, 0, -5.4, 0.6, 0.7, 1.4, BONE_D))
    add(m, rod((0, 12, 4.5), (0, 0.6, 22), 11, ROBE_D, 0.6))
    add(m, rod((0, 13.5, 3.8), (0, 4.5, 16), 9, ROBE, 0.6))
    for i, (x, ln) in enumerate(((-5, 3.5), (-3, 2.0), (-1, 4.0), (1, 2.5), (3, 3.8), (5, 2.2))):
        add(m, rod((x, 0.5, 21.5), (x + (0.5 if i % 2 else -0.5), 0.3, 21.5 + ln), 1.6, ROBE_D, 0.5))
    for sx in (-1, 1):
        rags_z(m, sx * 5.6, -5, 5, 4.6, ROBE_D, (3.0, 1.8, 3.6, 2.4, 2.0))
    rags_x(m, -5.5, 5.5, 4.6, -5.2, ROBE_D, (1.6, 2.4, 1.2, 2.2, 1.4, 2.0))
    # belt, chain, phylactery jar
    add(m, cbox(13, -5.4, 11.6, 2, 10.8, TRIM))
    add(m, rod((5.8, 13, -1), (6.6, 9.5, -1.5), 0.5, IRON))
    add(m, box(5.3, 8.5, -2.8, 3, 1, 3, IRON))
    add(m, box(5.5, 4.5, -2.6, 2.6, 4, 2.6, BONE_D))
    add(m, box(5.9, 5.0, -2.75, 1.8, 3, 0.3, SOUL))
    add(m, box(5.3, 3.8, -2.8, 3, 0.8, 3, IRON))
    # hunched torso and the spine knobs on the bent back
    add(m, rod((0, 14, 1.5), (0, 29, -3), 11, ROBE, 8))
    add(m, rod((0, 28, -1), (0, 26, -9), 11, ROBE, 7))
    for y, z, h in ((19, 5.0, 2.0), (23.5, 4.0, 2.6), (28, 2.4, 3.4), (31.5, 0.2, 3.0), (32.5, -3.4, 2.2)):
        add(m, box(-1.1, y - 1, z - 1, 2.2, h, 2.2, BONE))
        add(m, rod((0, y + h - 1.2, z), (0, y + h + 0.6, z + 1.4), 1.0, BONE_D))
    # shoulders and torn scarf
    add(m, rod((-7, 27, -3.5), (7, 27, -3.5), 4.5, ROBE_D, 6))
    for sx, ln in ((-1, 7), (1, 9)):
        add(m, rod((sx * 3.5, 23, -9.7), (sx * 4.2, 23 - ln, -10.5), 2.2, ROBE_D, T))
    # hood pushed forward, skull deep inside, peak trailing back
    hy = -3
    add(m, cbox(24.5 + hy, -15.5, 9, 9, 9, ROBE_D))
    add(m, cbox(25.2 + hy, -15.6, 6.6, 7, 0.3, VOID))
    add(m, cbox(25.6 + hy, -15.4, 5, 5, 3.8, BONE))
    add(m, cbox(24.6 + hy, -14.6, 3.6, 1.4, 3, BONE_D))
    skull_face(m, 0, 28 + hy, -15.4, s=0.8)
    # staff arm: sleeve, bone forearm and hand on the shaft
    add(m, rod((7, 27, -4), (9, 17.5, -9.5), 3.2, ROBE))
    add(m, rod((9, 17.5, -9.5), (10, 22, -14), 1.8, BONE))
    add(m, box(9, 21, -15.2, 2.2, 2.4, 2.2, BONE))
    rags_z(m, 9.5, -11, -8, 17.5, ROBE_D, (2.2, 3.0), step=1.5)
    # scythe-crook staff, blade edge-on to the front, lantern hanging from the hook
    sx, sz = 10, -14.2
    add(m, box(sx - 0.75, 0, sz - 0.75, 1.5, 46, 1.5, WOOD))
    for a, b in (((sx, 46, sz), (sx, 49, sz + 2.5)), ((sx, 49, sz + 2.5), (sx, 49.3, sz + 6.5)),
                 ((sx, 49.3, sz + 6.5), (sx, 46.5, sz + 9))):
        add(m, rod(a, b, 1.5, WOOD))
    # blade hangs from the hook end and sweeps back: thin in x, so the front sees only its edge
    for a, b, h in (((sx, 46.5, sz + 9), (sx, 41, sz + 15), 4.5), ((sx, 41, sz + 15), (sx, 34.5, sz + 17.5), 3.4),
                    ((sx, 34.5, sz + 17.5), (sx, 30, sz + 17), 2.0)):
        add(m, rod(a, b, 0.6, "#8e94a2", h))
    # book arm and the open book with soul pages
    add(m, rod((-7, 27, -4), (-7.5, 18, -9.5), 3.2, ROBE))
    add(m, rod((-7.5, 18, -9.5), (-3.5, 19, -14.5), 1.8, BONE))
    bx, by, bz = -3.5, 19.5, -15.5
    for d in (-1, 1):
        add(m, rod((bx, by, bz), (bx + d * 5.2, by + 1.6, bz), 7, WOOD, 0.6))
        add(m, rod((bx, by + 0.5, bz), (bx + d * 4.8, by + 2.0, bz), 6.2, FLAME, 0.4))
    return m


# --------------------------------------------------------------------------------------------------- L3
def lich_l3():
    """Halo wraith: no legs, the cloak torn into rags over a hanging soul-flame tail, chest opened to show the
    phylactery behind bone ribs, a faceless hood, long claw arms, and a hovering ring of skulls and candles."""
    m = Model("L3 halo wraith")
    shadow(m, 18, 14)
    flame_down(m, 0, 15, 0, [(11, 5), (8, 4.5), (5, 3.5), (2.2, 2.5)])
    # cloak: narrow waist widening to the shoulders, rags over the tail
    add(m, cbox(14, -4.5, 12, 8, 9, ROBE))
    add(m, cbox(22, -5, 16, 8, 10, ROBE))
    rags_x(m, -6, 6, 14, -4.7, ROBE_D, (4.5, 2.5, 3.0, 2.2, 3.5, 5.0))
    rags_x(m, -6, 6, 14, 4.7, ROBE_D, (4.0, 7.5, 3.0, 8.5, 5.0, 6.5))
    for sx in (-1, 1):
        rags_z(m, sx * 6.2, -4.5, 4.5, 14, ROBE_D, (5.0, 8.0, 3.5, 6.5, 4.0))
    # open chest: dark cavity, soul core, three bone ribs and a sternum across it
    add(m, cbox(21.5, -5.15, 7, 7.5, 0.3, VOID))
    add(m, cbox(23.5, -5.4, 3, 3.6, 0.6, SOUL))
    for y in (22.5, 24.8, 27.1):
        add(m, cbox(y, -5.8, 7.4, 0.9, 0.5, BONE))
    add(m, cbox(22, -6.0, 1.2, 7, 0.5, BONE_D))
    # mantle, bone shoulder spikes
    add(m, cbox(29, -5.5, 20, 3.5, 11, ROBE_D))
    for sx in (-1, 1):
        add(m, box(sx * 8 - 2.5, 30.5, -4.5, 5, 2, 8, BONE_D))
    # hood: faceless dark opening, two soul eyes, a glimpse of teeth
    add(m, cbox(31, -5, 11, 11, 10, ROBE_D))
    add(m, cbox(32, -5.15, 7, 7.5, 0.3, VOID))
    for sx in (-1, 1):
        add(m, box(sx * 1.7 - 0.8, 36.2, -5.5, 1.6, 1.0, 0.3, SOUL))
    for x in (-1.8, -0.6, 0.6):
        add(m, box(x, 33, -5.4, 0.8, 1.1, 0.3, BONE))
    add(m, cbox(42, -3.5, 8, 1.5, 8, ROBE_D))
    # arms reaching out: torn sleeves, bone forearms, three long claws each
    for sx in (-1, 1):
        add(m, rod((sx * 9.5, 31, -1), (sx * 15.5, 25, -5.5), 4, ROBE_D))
        rags_z(m, sx * 14.5, -7, -3.5, 25, ROBE_D, (3.5, 5.0, 2.5), step=1.3)
        add(m, rod((sx * 15.5, 25, -5.5), (sx * 17, 23, -12.5), 1.6, BONE))
        for k, (dx, dz) in enumerate(((-1.3, -0.3), (0, -1.0), (1.3, -0.3))):
            add(m, rod((sx * 17 + dx * 0.4, 23, -12.5), (sx * 17 + dx, 18.5, -15.5 + dz), 0.6, BONE))
    # halo: iron ring behind the head carrying skulls and candles
    hx, hy, hz, r = 0, 38, 6, 14
    n = 10
    pts = [(hx + r * math.cos(2 * math.pi * i / n + math.pi / 2), hy + r * math.sin(2 * math.pi * i / n + math.pi / 2), hz)
           for i in range(n)]
    for i in range(n):
        add(m, rod(pts[i], pts[(i + 1) % n], 0.7, IRON))
    for i, (x, y, z) in enumerate(pts):
        if i % 2 == 0:
            add(m, box(x - 1.6, y - 1.6, z - 1.6, 3.2, 3.2, 3.2, BONE))
            add(m, box(x - 1.1, y - 2.4, z - 1.3, 2.2, 0.9, 2.2, BONE_D))
            for ex in (-0.85, 0.85):
                add(m, box(x + ex - 0.4, y - 0.2, z - 1.9, 0.8, 0.8, 0.3, SOUL))
        else:
            add(m, box(x - 0.8, y - 1.5, z - 0.8, 1.6, 3.4, 1.6, CANDLE))
            flame(m, x, y + 1.9, z, 1.6, 2.6, n=2, core=False)
    return m


def player():
    m = Model("player", muted=True)
    for sx in (-1, 1):
        add(m, box(sx * 2 - 2, 0, -2, 4, 12, 4, "#3c4a8c"))
        add(m, box(sx * 6 - 2, 12, -2, 4, 12, 4, "#c09070"))
    add(m, cbox(12, -2, 8, 12, 4, "#3aa0a8"))
    add(m, cbox(24, -4, 8, 8, 8, "#b08060"))
    add(m, box(-4, 24, -4, 8, 0.2, 8, SHADOW))
    return m


OPTIONS = (("L1", lich_l1), ("L2", lich_l2), ("L3", lich_l3))
NAMES = {"L1": "L1 crowned king", "L2": "L2 hunched scholar", "L3": "L3 halo wraith"}


def below_normal():
    try:
        import ctypes
        k = ctypes.windll.kernel32
        k.SetPriorityClass(k.GetCurrentProcess(), 0x4000)
    except Exception:
        pass


def framed(img, pad=24):
    out = Image.new("RGB", (img.width + 2 * pad, img.height + 2 * pad), bt.BG)
    out.paste(img, (pad, pad))
    return out


def main():
    below_normal()
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    models = [(k, f()) for k, f in OPTIONS]
    scale = 16
    for k, m in models:
        for tag, view in (("front", FRONT), ("34", THREE)):
            img, _ = render_cell(m, view, scale)
            p = os.path.join(out, "lich_%s_%s.png" % (k, tag))
            framed(img).save(p, optimize=True)
            print(p, img.size, os.path.getsize(p) // 1024, "KB")
    pl = player()
    rows = [[(pl, FRONT)] + [(m, FRONT) for _, m in models], [(pl, THREE)] + [(m, THREE) for _, m in models]]
    labels = [["player, 2 blocks"] + [NAMES[k] + ", front" for k, _ in models],
              ["player"] + [NAMES[k] + ", three-quarter" for k, _ in models]]
    img = sheet(rows, fit=(2200, 1600), labels=labels, gap=10)
    p = os.path.join(out, "lich_lineup.png")
    img.save(p, optimize=True)
    print(p, img.size, os.path.getsize(p) // 1024, "KB")
    for k, m in models:
        print(k, len(m.boxes), "boxes")


if __name__ == "__main__":
    main()
