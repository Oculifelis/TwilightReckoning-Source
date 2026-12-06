"""Thorn (Twilight Reckoning, Thornlands boss): the heart-bound wraith, the picked T1 blockout in painted boxes.

A floating bramble body: a cage of bramble ribs round a glowing heart, a spine up to bramble shoulders, a bark mask for
a face with a crown of thorns, long bramble arms ending in bark blades with pale thorn edges. Below the ribs the body
is a hanging spirit flame, drawn as see-through crossed planes (alpha in the sheet, the renderer draws it translucent)
with a pale core on the glow sheet. Small spirit flames burn on the shoulders. The heart, the mask's eye slits and the
flame cores glow.

Units are Minecraft pixels, +y down, front -z, ground y 24 (paintbox spec contract). The body part's pivot sits at the
heart, 24 px above the ground.
"""
import math
import sys

sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/paintbox")
import engine as pb  # noqa: E402
from engine import ramp, mottle, h, put, br  # noqa: E402
from modelspec import Model  # noqa: E402

NAME = "thorn"
TW, TH = 128, 64
SHOT = dict(px=12, size=(760, 860), player_dx=26, ground_pad=24)

# Thornlands bramble: near-black green gaps to a dusty yellow-green lit stem
BRAM = ramp("#0e150c", "#16200f", "#1f2d15", "#283a1b", "#324721", "#3f5628", "#4e6731", "#637b3f", "#7f9455")
# bark mask and blades: warm brown, lit edge going to pale wood
MASKR = ramp("#1c130b", "#2a1c11", "#3b2818", "#4d3621", "#5f442b", "#725535", "#866845", "#9f8058", "#bc9e72")
# thorn tips: old ivory
THORN = ramp("#3a3224", "#544935", "#6f6248", "#8c7d5e", "#a99a76", "#c2b48e", "#d8cba6", "#e8dfc0", "#f6f0dc")
# the heart: deep crimson to a hot pink core
HEART = ramp("#3d0717", "#5e0c22", "#86142f", "#ad1f3d", "#d1304f", "#e85068", "#f57a8c", "#ffa9b6", "#ffd9df")
# spirit flame: deep teal at the ragged edge to a white-green core
SPIRIT = ramp("#12382f", "#1b5243", "#24705a", "#2f8f71", "#45b08b", "#6cd0a8", "#9be6c4", "#c8f5de", "#f0fff7")

SIDES = (("L", 1), ("R", -1))


# ------------------------------------------------------------------ model
def star(m, name, parent, pivot, rot, w, hgt, n, y0=0, motif="tail"):
    """A flame of n crossed planes about the part's vertical axis, w wide, hgt long, starting y0 below the pivot."""
    m.part(name, parent, pivot, rot)
    for k in range(n):
        pn = "%s_p%d" % (name, k)
        m.part(pn, name, (0, 0, 0), (0, math.pi * k / n, 0))
        m.cube(pn, (-w / 2, y0, 0), (w, hgt, 0), "fringe", glow="spirit", motif="%s:%d" % (motif, k))


def build():
    m = Model(NAME, TW, TH)
    m.part("body", None, (0, 0, 0), (0, 0, 0))
    m.cube("body", (-1, -11, 2), (2, 19, 2), "bram", motif="spine")
    m.cube("body", (-2, 7, -1), (4, 3, 4), "bram", motif="knot")                         # where the ribs end
    m.cube("body", (-5, -12, -2), (10, 3, 5), "bram", motif="shoulder")
    for y in (-6, -2, 2):                                                                  # bramble ribcage
        for s, sx in SIDES:
            m.cube("body", (1 if sx > 0 else -5, y, 2), (4, 1, 1), "bram", motif="rib")
            m.cube("body", (5 if sx > 0 else -6, y, -3), (1, 1, 5), "bram", motif="rib")
            m.cube("body", (2 if sx > 0 else -5, y, -4), (3, 1, 1), "bram", motif="rib")
        m.cube("body", (6, y, -1), (1, 1, 1), "thorn", motif="thorn")
        m.cube("body", (-7, y, -1), (1, 1, 1), "thorn", motif="thorn")
    # the heart, wrapped in two bramble bands
    m.part("heart", "body", (0, -2, 0), (0, 0, 0))
    m.cube("heart", (-2, -2, -2), (4, 4, 4), "heart", glow="heart", motif="heart")
    m.part("wrap", "heart", (0, 0, 0), (0, 0, math.pi / 4))
    for z in (-2.5, 2):
        m.cube("wrap", (-3, -0.5, z), (6, 1, 1), "bram", motif="band")
        m.cube("wrap", (-0.5, -3, z), (1, 6, 1), "bram", motif="band")
    # head: bramble skull behind a bark mask, crown of thorns
    m.part("head", "body", (0, -12, 0), (0, 0, 0))
    m.cube("head", (-2.5, -7, -1), (5, 7, 5), "bram", motif="skull")
    m.cube("head", (-3.5, -9, -3), (7, 9, 2), "mask", glow="eye", motif="mask")
    for name, piv, rot, L in (("crownC", (0, -9, -1), (-0.3, 0, 0), 6),
                              ("crownL", (2, -8.5, -1.5), (-0.1, 0, -0.5), 5),
                              ("crownR", (-2, -8.5, -1.5), (-0.1, 0, 0.5), 5)):
        m.part(name, "head", piv, rot)
        m.cube(name, (-0.5, -L, -0.5), (1, L, 1), "bram", motif="crown")
        m.cube(name, (-0.5, -L - 1, -0.5), (1, 1, 1), "thorn", motif="thorn")
    # arms: bramble upper arm, a bark blade for a forearm
    for s, sx in SIDES:
        arm, fore = "arm" + s, "fore" + s
        m.part(arm, "body", (5.5 * sx, -10.5, 0.5), (0, 0, -0.3 * sx))
        m.cube(arm, (-1, -1, -1), (2, 10, 2), "bram", motif="limb")
        m.cube(arm, (1 if sx > 0 else -2, 3, -0.5), (1, 1, 1), "thorn", motif="thorn")
        m.part(fore, arm, (0, 9, 0), (-0.55, 0, 0.3 * sx))
        m.cube(fore, (-1, 0, -1), (2, 3, 2), "bram", motif="wrist")
        m.cube(fore, (-1.5, 3, -1), (3, 14, 2), "mask", motif="blade")
        m.cube(fore, (-1, 17, -1), (2, 3, 2), "mask", motif="blade")
        m.cube(fore, (-0.5, 20, -0.5), (1, 2, 1), "thorn", motif="thorn")
        for y in (6, 11):
            m.cube(fore, (1.5 if sx > 0 else -2.5, y, -0.5), (1, 1, 1), "thorn", motif="thorn")
        star(m, "wisp" + s, "body", (4.5 * sx, -12, 0.5), (0, 0, 0), 3, 6, 2, y0=-6, motif="wisp")
    # the spirit tail hanging under the ribs, in two bones so it can sway
    star(m, "tail", "body", (0, 9, 0.5), (0, 0, 0), 12, 9, 3)
    star(m, "tail2", "tail", (0, 9, 0), (0.08, 0, 0), 9, 7, 3, motif="tip")
    return m.pack()


# ------------------------------------------------------------------ painter
def bramble(t):
    """Bramble stems: twisted strands (a diagonal dark groove), small pale thorn points, lit top and left."""
    c, P, fi = t.c, t.P, t.fi
    seed = int(c.origin[0] * 7 + c.origin[1] * 3 + c.origin[2] * 11) & 1023
    if fi == 0:
        return pb.shade(3.7 + 0.5 * mottle(P, seed), BRAM, 0)
    if fi == 1:
        return pb.shade(1.4, BRAM, 1)
    lv = 3.0 + 0.6 * mottle(P, seed)
    g = (t.x + t.y + h(seed, 3)) % 4
    if g == 0:
        lv -= 1.3                                          # groove between strands
    elif g == 1:
        lv += 0.7                                          # lit strand ridge beside it
    if t.edge_top:
        lv += 0.6
    if h(t.x, t.y, seed + int(fi)) % 17 == 0 and fi in (2, 3):
        return pb.shade(4.6, THORN, fi)                    # a small thorn point
    return pb.shade(lv, BRAM, fi)


def thorn(t):
    lv = 4.2 + (0.8 if t.fi in (0, 2) else 0) - (1.2 if t.fi == 1 else 0)
    return pb.shade(lv, THORN, t.fi)


def mask_face(t):
    """The bark mask front: brow ridge, two glowing slits, a split down to the chin, vertical grain."""
    x, y = t.x, t.y
    if y == 4 and x in (1, 2, 4, 5):
        return (*SPIRIT[6 if x in (2, 4) else 5], 1)       # slit: brighter toward the nose
    if y == 3 and x in (1, 2, 4, 5):
        return pb.shade(0.9, MASKR, 3)                     # dark socket over the slit
    if y == 5 and x in (1, 2, 4, 5):
        return pb.shade(0.6, MASKR, 3)                     # shadow under each slit
    if y == 2 and 0 <= x <= 6:
        return pb.shade(4.6, MASKR, 3)                     # brow ridge
    if x == 3 and y >= 5 and (y % 3) != 1:
        return pb.shade(0.8, MASKR, 3)                     # split down the chin
    return bark(t)


def bark(t):
    """Bark: vertical grain in broken dark runs with a lit ridge beside them, a darker lower end."""
    c, P, fi = t.c, t.P, t.fi
    seed = int(c.origin[0] * 5 + c.origin[1] * 3 + c.origin[2] * 13) & 1023
    if fi == 0:
        return pb.shade(3.9 + 0.5 * mottle(P, seed), MASKR, 0)
    if fi == 1:
        return pb.shade(1.3, MASKR, 1)
    lv = 3.0 + 0.5 * mottle(P, seed + 1)
    col = t.x
    run = h(col, t.y // 4, seed, fi) % 4
    if run == 0 and t.y % 4 != 3:
        lv -= 1.4
    elif h(col + 1, t.y // 4, seed, fi) % 4 == 0 and t.y % 4 != 3:
        lv += 0.9
    if t.edge_top:
        lv += 0.7
    if t.hh >= 6 and t.y > t.hh * 0.75:
        lv -= 0.5
    return pb.shade(lv, MASKR, fi)


def blade(t):
    """Bark blade: bark on the flats and the inner side, a pale honed thorn edge down the outer side."""
    c, P = t.c, t.P
    outer_x = c.origin[0] + c.size[0] if t.p.name.endswith("L") else c.origin[0]
    on_edge = abs(P[0] - outer_x) < 0.75
    if t.fi >= 2 and on_edge:
        return pb.shade(4.3 - 0.07 * t.y + (0.6 if t.edge_side else 0), THORN, t.fi)
    return bark(t)


def heart(t):
    """The heart: a hot core in the middle of each face, darker veins toward the rim."""
    cx, cy = (t.w - 1) / 2, (t.hh - 1) / 2
    r = max(abs(t.x - cx), abs(t.y - cy)) / max(cx, 0.5)
    lv = 4.6 - 2.8 * r + (0.6 if t.fi in (0, 2, 3) else 0)
    if h(t.x, t.y, t.fi) % 5 == 0:
        lv -= 1.0
    return (*pb.shade(lv, HEART, None, raw=True), 1)


def texel(t):
    c = t.c
    if c.mat == "thorn":
        return thorn(t)
    if c.mat == "heart":
        return heart(t)
    if c.mat == "mask":
        if c.motif == "mask" and t.fi == 3:
            return mask_face(t)
        if c.motif == "blade":
            return blade(t)
        return bark(t)
    return bramble(t)


# ------------------------------------------------------------------ spirit planes
def flame(W, H, seed, kind):
    """One spirit flame ribbon as (rgb image, alpha, glow mask). tail: wide at the top, narrowing as it hangs; tip: the
    narrow end, closing to a point; wisp: a small flame burning upward."""
    import numpy as np
    rgb = np.zeros((H, W, 3), np.uint8)
    al = np.zeros((H, W), np.uint8)
    gm = np.zeros((H, W), bool)
    for y in range(H):
        f = y / max(H - 1, 1)
        if kind == "tail":
            hw = W / 2 * (1.0 - 0.3 * f)
        elif kind == "tip":
            hw = W / 2 * (1.0 - 0.85 * f)
        else:
            hw = W / 2 * (0.25 + 0.75 * f)                 # wisp: point at the top
        off = 0.6 * math.sin(y * 0.9 + seed)
        for x in range(W):
            d = abs(x + 0.5 - W / 2 - off) / max(hw, 0.5)
            if d > 1.0:
                continue
            strand = (x + y // 2 + seed) % 3 == 0
            if d > 0.75 and h(x, y, seed) % 3 == 0:
                continue                                   # ragged edge
            if d < 0.16:
                lv, a, g = 7 - (1 if strand else 0), 220, not strand
            elif d < 0.45:
                lv, a, g = 5 - (1 if strand else 0), 175, False
            elif d < 0.75:
                lv, a, g = 4 - (1 if strand else 0), 130, False
            else:
                lv, a, g = 2, 95, False
            if kind == "wisp":
                lv -= 1
            if kind != "wisp":
                lv -= int(2.5 * f) if kind == "tip" else int(1.2 * f)
                a = int(a * (1.0 - 0.45 * f)) if kind == "tip" else a
            rgb[y, x] = SPIRIT[max(0, min(8, lv))]
            al[y, x] = a
            gm[y, x] = g
    return rgb, al, gm


def plane(base, glow, p, c):
    import numpy as np
    kind, k = (c.motif or "tail:0").split(":")
    w, hgt, d = c.size
    W_ = w if d == 0 else d
    rgb, al, gm = flame(W_, hgt, int(k) * 5 + (3 if kind == "tip" else 0), kind)
    img = pb.plane_canvas(c)
    for y in range(hgt):
        for x in range(W_):
            if al[y, x]:
                put(img, x, y, tuple(int(v) for v in rgb[y, x]), 1 if gm[y, x] else 0)
    pb.place_plane(base, glow, c, img)
    # see-through: the sheet keeps the flame's own alpha (the renderer draws the model translucent)
    base[c.v:c.v + hgt, c.u:c.u + W_, 3] = al
    base[c.v:c.v + hgt, c.u + W_:c.u + 2 * W_, 3] = al[:, ::-1]


def paint(m):
    return pb.paint(m, texel, plane=plane, ao_skip=("fringe", "thorn"))


# ------------------------------------------------------------------ telegraph poses (match ThornModel in the mod)
def slash_pose(m):
    ps = br.Pose(m)
    ps.rot_("body", 0.15, 0.5, 0)
    ps.rot_("armR", -0.4, 0, 1.3)
    ps.rot_("foreR", -0.9, 0, 0)
    ps.rot_("armL", 0.5, 0, -0.5)
    return ps


def bramble_pose(m):
    ps = br.Pose(m)
    ps.rot_("body", -0.2, 0, 0)
    for s, sx in SIDES:
        ps.rot_("arm" + s, -2.6, 0, -0.35 * sx)
        ps.rot_("fore" + s, -0.3, 0, 0)
    return ps


def wall_pose(m):
    ps = br.Pose(m)
    ps.rot_("head", -0.3, 0, 0)
    for s, sx in SIDES:
        ps.rot_("arm" + s, -0.2, 0, -1.35 * sx)
        ps.rot_("fore" + s, -0.4, 0, -0.3 * sx)
    return ps


POSES = {"slash": slash_pose, "bramble": bramble_pose, "walls": wall_pose}
