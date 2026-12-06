"""The Dread (Twilight Reckoning, Final Castle boss): castle colossus, the picked D1 blockout in painted boxes.

A stepped stack of dark castle brick on block legs, the single eye in a carved frame, floating arms (shoulder block,
forearm, iron shackle, brick fist) with a chain hanging from each shackle, and a broken ring of rune stones in the four
castle colours floating above. Units are Minecraft pixels, +y down, front -z, ground y 24 (paintbox spec contract).
"""
import math
import sys

sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/paintbox")
import engine as pb  # noqa: E402
from engine import ramp, mottle, crevice, h, put, br  # noqa: E402
from modelspec import Model  # noqa: E402

NAME = "dread"
TW, TH = 256, 256
SHOT = dict(px=6, size=(820, 960), player_dx=44, ground_pad=24)

# castle brick at dusk: cool violet shadows, warm grey-pink lights (TF castle brick is pale pink-grey)
STONE = ramp("#0c0b12", "#15141d", "#201d2a", "#2d2a38", "#3d3948", "#4f4a5a", "#666070", "#837a86", "#a5999c")
IRON = ramp("#141519", "#1f2026", "#2b2d34", "#3a3c44", "#4c4f57", "#62656c", "#7c7e83", "#9a9a9a", "#bbb8b1")
EYE = ramp("#5a3896", "#9a6ee0", "#d9c8ff", "#fbf6ff")
VOID = pb.hx("#0a0910")
# the four castle rune colours (violet, pink, blue, yellow): dark slot rim, lit glyph
RUNES = [ramp(a, b) for a, b in (("#6b34b0", "#c98cff"), ("#a8306e", "#ff8ad2"),
                                 ("#2a5ea8", "#8cc4ff"), ("#a87a1e", "#ffe08a"))]

N_STONES, GAPS, RING_R = 10, (1, 2), 13


# ------------------------------------------------------------------ model
def build():
    m = Model(NAME, TW, TH)
    m.part("hips", None, (0, 4, 0))
    m.cube("hips", (-11, -6, -7), (22, 6, 14), "stone", glow="rune", motif="brick")
    for s, n in ((1, "l"), (-1, "r")):
        m.part("leg_" + n, "hips", (7.5 * s, 0, 0))
        m.cube("leg_" + n, (-5, 0, -6.5), (10, 2, 13), "stone", motif="mortar")
        m.cube("leg_" + n, (-4.5, 2, -6), (9, 18, 12), "stone", glow="rune", motif="brick")
    m.part("torso", "hips", (0, -6, 0))
    m.cube("torso", (-13, -10, -8), (26, 10, 16), "stone", glow="rune", motif="brick")
    m.cube("torso", (-14, -10, -8.5), (28, 2, 17), "stone", motif="ledge")
    m.cube("torso", (-16, -22, -9), (32, 12, 18), "stone", glow="rune", motif="brick")
    m.cube("torso", (-17, -22, -9.5), (34, 2, 19), "stone", motif="ledge")
    m.cube("torso", (-18, -32, -10), (36, 10, 20), "stone", glow="rune", motif="brick")
    m.cube("torso", (-10, -36, -7), (20, 4, 14), "stone", motif="capstone")
    m.cube("torso", (-8, -24, -11), (16, 12, 2), "stone", motif="frame", glow="rune")
    m.cube("torso", (-5, -21, -11.5), (10, 6, 1), "eye", glow="eye")
    # the crown: a broken ring of rune stones floating over the head
    m.part("crown", "torso", (0, -55, -2))
    for i in range(N_STONES):
        if i in GAPS:
            continue
        a = math.pi / 2 + 2 * math.pi * i / N_STONES
        x, y = RING_R * math.cos(a), -RING_R * math.sin(a)
        hh = 6 if i % 2 else 5
        m.cube("crown", (round(x) - 2, round(y) - hh / 2, -2), (4, hh, 4), "stone", glow="rune", motif="rune%d" % (i % 4))
    # floating arms: shoulder block, forearm, then the shackled fist with its chain
    for s, n in ((1, "l"), (-1, "r")):
        m.part("arm_" + n, "torso", (24 * s, -27, 0))
        m.cube("arm_" + n, (-5, -5, -6), (10, 10, 12), "stone", glow="rune", motif="brick")
        m.part("fore_" + n, "arm_" + n, (1 * s, 8, 0))
        m.cube("fore_" + n, (-5, 0, -6), (10, 15, 12), "stone", glow="rune", motif="brick")
        m.part("fist_" + n, "fore_" + n, (0, 17, 0))
        m.cube("fist_" + n, (-6, 0, -7), (12, 4, 14), "iron", motif="shackle")
        m.cube("fist_" + n, (-6, 5, -7), (12, 11, 14), "stone", motif="fist")
        m.part("chain_" + n, "fist_" + n, (3 * s, 3.5, -4), (-0.18, 0, -0.32 * s))
        m.cube("chain_" + n, (-2, 0, 0), (4, 24, 0), "fringe", motif="chain_face")
        m.cube("chain_" + n, (0, 0, -2), (0, 24, 4), "fringe", motif="chain_side")
    return m.pack()


# ------------------------------------------------------------------ painter
def st(lv, fi=None, raw=False):
    return pb.shade(lv, STONE, fi, raw)


def ir(lv, fi=None, raw=False):
    return pb.shade(lv, IRON, fi, raw)


COURSE, BRICK = 4, 8


def brick_level(c, P, fi, coord_a, coord_b, seed):
    """Running-bond castle brick in face coordinates (a down the wall, b along it). Each brick has its own tone,
    a lit top lip and left edge, a dark lower edge and right edge, scattered chips and cracks; mortar is a dark line."""
    row = int(math.floor(coord_a / COURSE))
    off = (row % 2) * (BRICK / 2) + (h(row, seed) % 3)
    bq = coord_b + off
    col = int(math.floor(bq / BRICK))
    ia, ib = coord_a - row * COURSE, bq - col * BRICK
    hs = h(row, col, seed)
    if ia < 1.0 or ib < 1.0:
        # mortar: dark, a little lighter where it is lit from above
        return 0.5 + (0.5 if ia < 1.0 and ib >= 1.0 else 0.0), None
    tone = ((hs % 7) - 3) * 0.4
    lv = 3.5 + tone + 0.5 * mottle(P, seed + 11)
    # stone grain: pits and lighter flecks, denser toward the worn lower edge of each brick
    g = h(int(math.floor(coord_a)), int(math.floor(coord_b)), seed + 7) % 11
    lv += -0.9 if g == 0 or (g == 1 and ia >= 2.0) else (0.6 if g in (2, 3) else 0.0)
    if ia < 2.0:
        lv += 0.7
    elif ia >= COURSE - 1.0:
        lv -= 0.6
    if ib < 2.0:
        lv += 0.35
    elif ib >= BRICK - 1.0:
        lv -= 0.5
    # chipped corners on some bricks, a hairline crack across a few others
    if (hs >> 3) % 6 == 0 and ia >= COURSE - 1.0 and ib >= BRICK - 2.0:
        lv -= 1.8
    if (hs >> 5) % 7 == 0 and abs((ib - 1) - (ia - 1) * 1.5 - (hs % 3)) < 0.6:
        lv -= 1.8
    return lv, (row, col, ia, ib, hs)


def brick(t):
    c, P, fi = t.c, t.P, t.fi
    ox, oy, oz = c.origin
    sw, sh_, sd = c.size
    seed = int(ox * 3 + oy * 7 + oz * 11) & 1023
    if fi in (0, 1):
        # top and bottom: bricks laid in x, courses running front to back
        lv, mortar = brick_level(c, P, fi, P[2] - oz, P[0] - ox, seed + 500)
        if fi == 0:
            fz = (P[2] - oz) / max(sd, 1)
            lv += 0.5 - 1.2 * fz
            if P[2] < oz + 1.0 or P[0] < ox + 1.0:
                lv += 0.6
        else:
            lv -= 1.2
        return st(lv, fi)
    a, b, side, cx, cz = pb.form(c, P, fi)
    # walk along the face from its left edge so the bond runs around the corner without a seam
    lv, info = brick_level(c, P, fi, a, b + 64, seed)
    if info is not None:
        row, col, ia, ib, hs = info
        # now and then a castle rune brick: a short glyph in one of the four colours, glowing faintly
        if (hs >> 7) % 23 == 0 and fi in (2, 3, 4, 5):
            gx, gy = int(ib) - 2, int(ia) - 1
            k = (hs >> 2) % 4
            if (gx, gy) in ((0, 0), (1, 1), (2, 2), (3, 0), (3, 1), (3, 2)):
                return (*RUNES[k][0 if gy == 2 else 1], 1)
    lv -= 0.7 * a / max(sh_, 1)                     # each course a touch darker toward the bottom of the block
    lv -= 0.6 * side * side                          # turns away at the corners
    if t.edge_top:
        lv += 0.7                                    # lit top arris
    if t.edge_bot:
        lv -= 0.6
    if fi == 3 and t.edge_side and t.x == 0:
        lv += 0.4
    return st(lv, fi)


def ledge(t):
    """The cornice band between courses: a lit top, a sharp lit nose, a deep shadow under it."""
    if t.fi == 0:
        return st(3.6 + 0.6 * mottle(t.P, 77) - 0.8 * (t.P[2] - t.c.origin[2]) / t.c.size[2], 0)
    if t.fi == 1:
        return st(0.6, 1)
    lv = 3.7 if t.y == 0 else 1.6
    lv += 0.5 * mottle(t.P, 79) + (0.25 if (h(int(t.P[0] // 6), int(t.P[2] // 6), 31) % 3 == 0) else 0)
    cr = crevice(t.P, 83)
    lv += -1.2 if cr < 0 else 0
    return st(lv, t.fi)


def mortar(t):
    lv = 1.3 + 0.5 * mottle(t.P, 91) + (0.6 if t.fi == 0 else 0)
    return st(lv, t.fi)


def capstone(t):
    """The cap block: one big dressed slab, bevelled top rim, a few chisel strokes."""
    if t.fi == 0:
        return pb.top_cap(t.c, t.P, 0, STONE, seed=57)
    if t.fi == 1:
        return st(1.0, 1)
    lv = 3.4 + 0.7 * mottle(t.P, 59) - 0.5 * t.y / max(t.hh, 1)
    if t.edge_top:
        lv += 0.9
    if (t.x + 2 * t.y) % 9 == 0 and t.y > 0:
        lv -= 0.8
    return st(lv, t.fi)


def frame(t):
    """The carved eye frame: dressed lighter stone, a void socket around the eye, a rune notch in each corner."""
    if t.fi != 3:
        return capstone(t) if t.fi != 1 else st(0.8, 1)
    x, y, w, hh = t.x, t.y, t.w, t.hh
    # eye cube covers x 3..12, y 3..8 of the face; the socket is one texel round it
    if 2 <= x <= 13 and 2 <= y <= 9:
        if y == 2:
            return VOID if 3 <= x <= 12 else st(0.6)
        return VOID
    corner = (x in (1, w - 2)) and (y in (1, hh - 2))
    if corner:
        k = 0 if x == 1 and y == 1 else (1 if y == 1 else (2 if x == 1 else 3))
        return (*RUNES[k][1], 1)
    lv = 3.4 + 0.5 * mottle(t.P, 61) + 0.25 * ((h(x // 3, y // 2, 63) % 3) - 1)
    if y == 0 or x == 0:
        lv += 0.7
    if y == hh - 1 or x == w - 1:
        lv -= 1.0
    if (x == 2 or x == w - 3) and 1 <= y <= hh - 2:
        lv -= 0.5                                    # chisel groove round the socket
    return st(lv, 3)


def eye(t):
    """The eye: pale violet iris, a slit pupil, a bright glint at top left; darker lower lid."""
    if t.fi != 3:
        return (*EYE[0], 1)
    x, y, w, hh = t.x, t.y, t.w, t.hh
    # almond: the corners stay socket-dark, so the eye reads as a lit slit in the stone, not a lamp panel
    if x in (0, w - 1) and y in (0, 1, hh - 1):
        return VOID
    if x in (4, 5) and 1 <= y <= hh - 2:
        return VOID if 2 <= y <= hh - 3 else (*EYE[0], 1)
    if (x, y) in ((2, 1), (3, 1)):
        return (*EYE[3], 1)
    if y == hh - 1 or x in (0, w - 1):
        return (*EYE[0], 1)
    if y == 0 or x in (1, w - 2) or y == hh - 2:
        return (*EYE[1], 1)
    return (*EYE[2], 1)


def rune_stone(t):
    """Floating rune stone: rough stone, a carved glyph in its colour on the front and back."""
    k = int(t.c.motif[-1])
    if t.fi in (3, 5):
        x, y, w, hh = t.x, t.y, t.w, t.hh
        glyph = {0: ((1, 1), (1, 2), (1, 3), (2, 2), (2, 4), (1, 4)),
                 1: ((1, 1), (2, 1), (1, 2), (2, 3), (1, 4), (2, 4)),
                 2: ((2, 1), (1, 2), (2, 2), (2, 3), (1, 4), (2, 4)),
                 3: ((1, 1), (2, 2), (1, 2), (1, 3), (2, 4), (1, 4))}[k]
        if (x, y) in glyph and y < hh - 1:
            return (*RUNES[k][1 if (x + y) % 3 else 0], 1)
    lv = 3.6 + 0.8 * mottle(t.P, 13 + k) + (0.7 if t.edge_top else 0) - (0.7 if t.edge_bot else 0)
    cr = crevice(t.P, 17 + k)
    lv += -1.3 if cr < 0 else 0
    return st(lv, t.fi)


def shackle(t):
    """Iron shackle: banded, a lit upper rim, rivets on the band, rust-dark lower rim."""
    if t.fi == 0:
        return ir(1.2 + 0.6 * mottle(t.P, 21) - (1.0 if t.P[2] > t.c.origin[2] + 2 and t.P[0] > t.c.origin[0] + 2
                                                 and t.P[0] < t.c.origin[0] + t.c.size[0] - 2
                                                 and t.P[2] < t.c.origin[2] + t.c.size[2] - 2 else 0), 0)
    if t.fi == 1:
        return ir(1.2, 1)
    a, b, side, cx, cz = pb.form(t.c, t.P, t.fi)
    lv = 3.3 + 0.5 * mottle(t.P, 23) - 0.9 * side * side
    if 0.15 < side < 0.4:
        lv += 0.8                                     # sheen on the rounded band
    if t.y == 0:
        lv += 1.0
    elif t.y == t.hh - 1:
        lv -= 1.1
    if t.y == 2 and int(b + 64) % 4 == 0:
        return ir(5.6, t.fi)                          # rivet head
    if t.y == 2 and int(b + 64) % 4 == 1:
        return ir(1.0, t.fi)                          # its shadow
    return ir(lv, t.fi)


def fist(t):
    """Brick fist: big knuckles on the front, finger joints as mortar lines, a thumb block on the inner side."""
    c, fi, x, y, w, hh = t.c, t.fi, t.x, t.y, t.w, t.hh
    if fi == 3:
        if y <= 3:
            k = x // 3
            if x % 3 == 0:
                return st(0.9, 3)
            lv = 3.5 + (0.8 if y == 0 else (-0.6 if y == 3 else 0.2)) + 0.4 * ((h(k, 3) % 3) - 1)
            return st(lv + 0.5 * mottle(t.P, 41), 3)
        if y == 4:
            return st(0.7, 3)
        if x % 3 == 0 and 5 <= y < hh - 3:
            return st(2.0, 3)
        lv = 3.0 + 0.6 * mottle(t.P, 43) - 0.9 * (y - 4) / max(hh - 4, 1) + (0.4 if x % 3 == 1 else 0)
        return st(lv, 3)
    if fi == 1:
        return st(0.6 + 0.6 * ((t.x // 3) % 2), 1)
    return brick(t)


def texel(t):
    mo = t.c.motif or ""
    if t.c.mat == "eye":
        return eye(t)
    if mo.startswith("rune"):
        return rune_stone(t)
    return {"brick": brick, "ledge": ledge, "mortar": mortar, "capstone": capstone, "frame": frame,
            "shackle": shackle, "fist": fist}[mo](t)


# ------------------------------------------------------------------ planes
def chain_plane(img, W, H, face):
    """Hanging chain: links alternate between a ring seen face-on and one seen edge-on, lit on the left."""
    y = 0
    k = 0
    while y < H:
        ring = (k % 2 == 0) == face
        if ring:
            for yy in range(4):
                for xx in range(4):
                    edge = yy in (0, 3) or xx in (0, 3)
                    corner = yy in (0, 3) and xx in (0, 3)
                    if edge and not corner:
                        lv = 5 if (xx == 0 or yy == 0) else (2 if (xx == 3 or yy == 3) else 4)
                        if y + yy > H * 0.7:
                            lv -= 1
                        put(img, xx, y + yy, IRON[min(max(lv, 1) + 1, 8)])
        else:
            for yy in range(-1, 5):
                if 0 <= y + yy < H:
                    lv = 6 if yy <= 0 else (3 if yy >= 3 else 4)
                    if y + yy > H * 0.7:
                        lv -= 1
                    put(img, 1, y + yy, IRON[lv])
                    put(img, 2, y + yy, IRON[max(lv - 2, 1)])
        y += 3
        k += 1


def plane(base, glow, p, c):
    img = pb.plane_canvas(c)
    chain_plane(img, img.shape[1], img.shape[0], c.motif == "chain_face")
    pb.place_plane(base, glow, c, img)


def paint(m):
    return pb.paint(m, texel, plane=plane, ao_skip=("fringe", "eye"))


# ------------------------------------------------------------------ telegraph poses (match DreadModel in the mod)
def slam_pose(m):
    ps = br.Pose(m)
    for n, s in (("l", 1), ("r", -1)):
        ps.rot_("arm_" + n, -2.7, 0, 0.25 * s)
        ps.rot_("fore_" + n, -0.4, 0, 0)
    ps.rot_("torso", -0.18, 0, 0)
    return ps


def sweep_pose(m):
    ps = br.Pose(m)
    ps.rot_("arm_r", 0, 0, 1.45)
    ps.rot_("fore_r", 0, 0, 0.15)
    ps.rot_("torso", -0.05, 0.6, 0)
    return ps


def pulse_pose(m):
    ps = br.Pose(m)
    for n, s in (("l", 1), ("r", -1)):
        ps.rot_("arm_" + n, -0.3, 0, -1.2 * s)
    ps.rot_("torso", -0.22, 0, 0)
    return ps

POSES = {"slam": slam_pose, "sweep": sweep_pose, "pulse": pulse_pose}
