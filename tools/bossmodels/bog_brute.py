"""The Bog Brute (Twilight Reckoning, Fire Swamp boss): the patchwork glutton, the picked B1 blockout in painted boxes.

A huge round belly stepped out of three boxes, stitched across and down with patches of other hides sewn in; a chest
and a small head sunk between big shoulders; short thick legs; long arms with a heavy fist on the left and a meat hook
in the right hand. Bog weed hangs from the shoulders. Only the small sickly eyes glow.

Units are Minecraft pixels, +y down, front -z, ground y 24 (paintbox spec contract). The body pivot is at the hips,
12 px above the ground.
"""
import sys

sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/paintbox")
import engine as pb  # noqa: E402
from engine import ramp, mottle, h, put, br  # noqa: E402
from modelspec import Model  # noqa: E402

NAME = "bog_brute"
TW, TH = 256, 256
SHOT = dict(px=8, size=(820, 820), player_dx=40, ground_pad=24)

# rotting swamp flesh, grey-green, lit toward a pale sage
FLESH = ramp("#141b1a", "#1f2924", "#2d3a2f", "#3e4d3a", "#526245", "#677752", "#7e8c61", "#9aa576", "#bcc495")
# a patch of other hide: dull pink-brown
PATCH = ramp("#251b17", "#362821", "#4a372e", "#5e473c", "#73594b", "#87695a", "#9a7c6c", "#b29484", "#ccae9e")
# a rotted patch, dark bog green-brown
ROT = ramp("#12160d", "#1b2113", "#252d19", "#303a20", "#3b4727", "#485530", "#56633a", "#677548", "#7e8b5d")
# iron of the hook, with rust
IRON = ramp("#141518", "#1f2126", "#2c2f35", "#3b3f46", "#4a4f57", "#5c6169", "#70757e", "#878c95", "#a3a8b0")
RUST = ramp("#3a1d0e", "#552a14", "#6f381c", "#8a4a26", "#a35e33")
# bog weed
WEED = ramp("#0f170b", "#172310", "#203016", "#2a3e1c", "#344c22", "#405b2a", "#4e6b33", "#5f7d3f", "#77944f")
PALE = ramp("#1b1f26", "#2a303a", "#3b4350", "#4e5866", "#626d7c", "#788392", "#8e99a7", "#a7b1bd", "#c4ccd5")  # drowned hide patch
EYE = ramp("#4a5714", "#78901f", "#a8bf35", "#d0e05f", "#f0f7a6")
STITCH, STITCH_L = pb.hx("#17120e"), pb.hx("#3a2e25")

SIDES = (("L", 1), ("R", -1))


# ------------------------------------------------------------------ model
def build():
    m = Model(NAME, TW, TH)
    for s, sx in SIDES:
        m.part("leg" + s, None, (6.5 * sx, 12, 0), (0, 0, 0))
        m.cube("leg" + s, (-4.5, 0, -5.5), (9, 12, 11), "flesh", motif="leg")
    m.part("body", None, (0, 12, 0), (0, 0, 0))
    m.cube("body", (-17, -36, -9), (34, 8, 20), "flesh", motif="chest")
    # the belly, its own part so it can swell before the burst
    m.part("belly", "body", (0, -14, -1), (0, 0, 0))
    m.cube("belly", (-17, 10, -13), (34, 6, 26), "flesh", motif="belly_low")
    m.cube("belly", (-20, -8, -15), (40, 18, 30), "flesh", motif="belly")
    m.cube("belly", (-18, -14, -13), (36, 6, 26), "flesh", motif="belly_top")
    # small head sunk between the shoulders
    m.part("head", "body", (0, -36, -3), (0, 0, 0))
    m.cube("head", (-5, -7, -6), (10, 9, 10), "flesh", glow="eye", motif="head")
    for s, sx in SIDES:
        arm, fore, hand = "arm" + s, "fore" + s, "hand" + s
        m.part(arm, "body", (23 * sx, -32, 0), (0, 0, 0))
        m.cube(arm, (-7, -5, -7), (14, 11, 14), "flesh", motif="shoulder")
        m.cube(arm, (-5 + 2 * sx, 6, -6), (10, 13, 12), "flesh", motif="upper" + s)
        m.part(fore, arm, (2 * sx, 19, 0), (0, 0, 0))
        m.cube(fore, (-5, 0, -6), (10, 13, 12), "flesh", motif="fore")
        m.part(hand, fore, (0, 13, -1), (0, 0, 0))
        # bog weed hanging off each shoulder
        for k, x in enumerate((-4, 3)):
            m.cube(arm, (x, -5, -7.05), (2, 8 + 3 * k, 0), "fringe", motif="weed%d" % k)
    m.cube("handL", (-6, 0, -6), (12, 9, 13), "flesh", motif="fist")
    m.cube("handR", (-4, 0, -5), (8, 7, 10), "flesh", motif="fist")
    m.cube("handR", (-1.5, 3, -15), (3, 3, 10), "iron", motif="shaft")      # meat hook, out front and curving up
    m.cube("handR", (-1.5, -6, -18), (3, 12, 3), "iron", motif="hook")
    m.cube("handR", (-1, -8, -16), (2, 2, 2), "iron", motif="point")
    m.cube("handR", (-1, -9, -14), (2, 2, 2), "iron", motif="point")
    return m.pack()


# ------------------------------------------------------------------ painter
def fl(lv, fi, R=FLESH):
    return pb.shade(lv, R, fi)


def flesh(t, R=FLESH):
    """Rotting flesh: broad mottle, dark veins in short runs, pale blisters, lit top and left."""
    c, P, fi = t.c, t.P, t.fi
    seed = int(c.origin[0] * 7 + c.origin[1] * 3 + c.origin[2] * 11) & 1023
    if fi == 0:
        lv = 3.6 + 0.7 * mottle(P, seed) + (0.6 if t.edge_side or t.y == 0 else 0)
        g = h(t.x, t.y, seed + 9) % 5
        lv += 1.0 if g == 0 else (-1.2 if g == 1 else 0.0)
        return fl(lv, 0, R)
    if fi == 1:
        return fl(1.3 + 0.4 * mottle(P, seed) + (0.8 if h(t.x, t.y, seed) % 3 == 0 else 0), 1, R)
    _, _, side, _, _ = pb.form(c, P, fi)
    lv = 2.7 + 0.9 * mottle(P, seed) - 0.9 * side * side - (0.6 if t.y > t.hh * 0.7 else 0)
    v = h(t.x // 2, t.y // 2, seed, fi) % 7
    if v == 0:
        lv -= 1.6                                          # vein
    elif v == 1 and t.x % 2 == 0:
        lv += 1.2                                          # blister
    g = h(t.x, t.y, seed + 5) % 5
    lv += 1.4 if g == 0 else (-1.3 if g in (1, 2) else 0.0)    # pitted, blotched skin
    if t.edge_top:
        lv += 0.6
    if t.edge_bot:
        lv -= 0.5
    return fl(lv, fi, R)


def seam_h(t, y):
    """A horizontal stitched seam on row y: the dark cut with a stitch every other column crossing it."""
    if t.y == y:
        return STITCH
    if t.y in (y - 1, y + 1) and t.x % 3 == 0:
        return STITCH_L if t.y == y - 1 else STITCH
    return None


def seam_v(t, x):
    if t.x == x:
        return STITCH
    if t.x in (x - 1, x + 1) and t.y % 3 == 0:
        return STITCH_L if t.x == x - 1 else STITCH
    return None


def patch(t, x0, y0, x1, y1, R):
    """A sewn-in patch of other hide: its own ramp, the border a ring of stitches."""
    if not (x0 <= t.x <= x1 and y0 <= t.y <= y1):
        return None
    if t.x in (x0, x1) or t.y in (y0, y1):
        return STITCH if (t.x + t.y) % 2 == 0 else fl(1.0, t.fi, R)
    return flesh(t, R)


def belly(t):
    if t.fi in (0, 1):
        return flesh(t)
    if t.c.motif != "belly":                               # the upper and lower rolls: only the centre seam
        r = seam_v(t, t.w // 2) if t.fi == 3 else None
        if r is not None:
            return r
        if t.y == t.hh - 1 and t.c.motif == "belly_top":
            return fl(1.0, t.fi)                           # fold shadow where the roll hangs over
        return flesh(t)
    if t.y in (3, 14) and t.fi >= 2 and h(t.x // 4, t.y, 3) % 3:
        return fl(1.2, t.fi)                               # fat folds
    if t.y in (2, 13) and t.fi >= 2 and h(t.x // 4, t.y + 1, 3) % 3:
        return fl(4.4, t.fi)
    if t.fi == 3:                                          # front: the big seam, a vertical seam, two patches
        for r in (patch(t, 4, 2, 14, 11, PATCH), patch(t, 25, 6, 33, 15, PALE)):
            if r is not None:
                return r
        r = seam_h(t, 9) or seam_v(t, 20)
        if r is not None:
            return r
    elif t.fi in (2, 4):                                   # sides: the seam carries round
        r = seam_h(t, 9)
        if r is not None:
            return r
        if t.fi == 2:
            r = patch(t, 10, 2, 19, 7, PATCH)
            if r is not None:
                return r
    else:
        r = patch(t, 6, 4, 16, 13, ROT) or seam_v(t, 26)
        if r is not None:
            return r
    return flesh(t)


def head(t):
    """Small head: a sunk brow, two little sickly glowing eyes, the mouth stitched shut."""
    if t.fi != 3:
        return flesh(t)
    x, y = t.x, t.y
    if y == 3 and x in (2, 3, 6, 7):
        return (*EYE[3 if x in (3, 6) else 2], 1)
    if y == 2 and 1 <= x <= 8:
        return fl(4.4, 3)                                  # brow
    if y == 4 and x in (2, 3, 6, 7):
        return fl(1.2, 3)
    if y == 6 and 2 <= x <= 7:
        return STITCH
    if y in (5, 7) and x in (2, 4, 6):
        return STITCH if y == 7 else STITCH_L
    return flesh(t)


def shoulder(t):
    if t.fi == 0 and h(t.x, t.y, 5) % 4 == 0:
        return pb.shade(3.6 + 0.5 * mottle(t.P, 3), ROT, 0)  # weed lying on the shoulder tops
    return flesh(t)


def upper(t, side):
    if side == "R":                                        # the patched arm: a different hide, a stitched ring at the top
        if t.fi >= 2 and t.y == 1:
            return STITCH if t.x % 2 == 0 else STITCH_L
        return flesh(t, PATCH)
    return flesh(t)


def fore(t):
    """Forearm: a stitched ring at the elbow so the arm reads as two pieces."""
    if t.fi >= 2 and t.y == 0:
        return STITCH if t.x % 2 == 0 else STITCH_L
    if t.fi >= 2 and t.y == 1:
        return fl(1.4, t.fi)
    return flesh(t)


def fist(t):
    """Fist: knuckle rows on the front, lit tops."""
    if t.fi == 3 and t.y in (2, 5) and t.x % 3 != 2:
        return fl(4.3, 3)
    if t.fi == 3 and t.y in (3, 6) and t.x % 3 == 2:
        return fl(1.2, 3)
    return flesh(t)


def iron(t):
    lv = 3.2 + 0.5 * mottle(t.P, 41) + (0.9 if t.edge_top or t.edge_side else 0)
    if h(t.x, t.y, t.fi, 7) % 5 == 0:
        return RUST[2 if t.fi in (0, 2, 3) else 1]
    if t.c.motif == "point" and t.fi == 0:
        lv += 1.2
    return pb.shade(lv, IRON, t.fi)


def leg(t):
    if t.fi == 3 and t.y >= t.hh - 2 and t.x % 3 == 1:
        return pb.shade(5.0, PATCH, 3)                     # toenails
    return flesh(t)


def texel(t):
    mo = t.c.motif or ""
    if t.c.mat == "iron":
        return iron(t)
    if mo.startswith("belly"):
        return belly(t)
    if mo == "head":
        return head(t)
    if mo == "shoulder":
        return shoulder(t)
    if mo.startswith("upper"):
        return upper(t, mo[-1])
    if mo == "fist":
        return fist(t)
    if mo == "fore":
        return fore(t)
    if mo == "leg":
        return leg(t)
    return flesh(t)


# ------------------------------------------------------------------ planes
def weed(img, W, H, seed):
    """A strand of bog weed: dark at the root, lit down one side, ragged at the end."""
    end = H - (h(seed, 3) % 2)
    for y in range(end):
        for x in range(W):
            if y > H - 3 and h(x, y, seed) % 2:
                continue
            lv = 5 - int(3 * y / max(H, 1)) + (1 if x == 0 else 0) - (1 if h(x, y, seed + 2) % 4 == 0 else 0)
            put(img, x, y, ROT[max(1, min(8, lv))])


def plane(base, glow, p, c):
    img = pb.plane_canvas(c)
    weed(img, img.shape[1], img.shape[0], int(c.origin[0] * 7 + c.size[1]) & 255)
    pb.place_plane(base, glow, c, img)


def paint(m):
    return pb.paint(m, texel, plane=plane, ao_skip=("fringe",))


# ------------------------------------------------------------------ telegraph poses (match BogBruteModel in the mod)
def slam_pose(m):
    ps = br.Pose(m)
    ps.rot_("armL", -2.8, 0, 0.2)
    ps.rot_("foreL", -0.3, 0, 0)
    ps.rot_("body", -0.15, 0, 0)
    return ps


def burst_pose(m):
    ps = br.Pose(m)
    ps.rot_("body", -0.2, 0, 0)
    for s, sx in SIDES:
        ps.rot_("arm" + s, -0.5, 0, -0.6 * sx)
        ps.rot_("fore" + s, -1.2, 0, 0)
    return ps


def sweep_pose(m):
    ps = br.Pose(m)
    ps.rot_("armR", -0.3, 0, 1.3)
    ps.rot_("body", 0, -0.5, 0)
    return ps


POSES = {"slam": slam_pose, "burst": burst_pose, "sweep": sweep_pose}
