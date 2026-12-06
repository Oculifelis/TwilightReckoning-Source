"""The Keeper (Twilight Reckoning, Hedge Maze boss): the hedge-grown Creaking, the picked K1 blockout in painted boxes.

The bones and boxes are Tenebrae's Creaking frame (Tenebrae/tools/models/creaking_b.py build(): thin legs with root
feet, short broad chest over a narrow trunk, 6-wide head column with its crown, long arms with root fingers, branch
chains fanning from the head), read straight from that file so the frame stays the same. On top of it: hedge leaf
clumps bursting through the bark at the shoulders, hips, knees and back, leaf clumps on the branch tips, and a moss
veil hanging from the brow in strips with the amber eyes showing between them. Only the eyes go on the glow sheet, so
with the body hidden (Expert dark phase) the eyes are all that shows.

Units are Minecraft pixels, +y down, front -z, ground y 24 (paintbox spec contract).
"""
import math
import sys

sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/paintbox")
sys.path.insert(0, "H:/AI_MC_Modding/Tenebrae/tools/models")
sys.path.insert(0, "H:/AI_MC_Modding/Tenebrae/tools")
import engine as pb  # noqa: E402
from engine import ramp, mottle, crevice, h, put, br  # noqa: E402
from modelspec import Model  # noqa: E402
import creaking_b  # noqa: E402

NAME = "keeper"
TW, TH = 128, 128
SHOT = dict(px=12, size=(760, 760), player_dx=26, ground_pad=24)

# pale-oak bark (the Creaking's own tones), split heartwood at the top end
BARK = ramp("#141110", "#1b1714", "#2e2824", "#3e3631", "#4f463f", "#605650", "#71665b", "#8a7f70", "#a69b88")
# Hedge Maze hedge (TF hedge: near-black gaps, mid greens, a yellow-green lit leaf)
LEAF = ramp("#0f1c0b", "#1a3113", "#244519", "#305b23", "#3b6a2c", "#4a8539", "#569243", "#6da25e", "#93bd6a")
# pale garden moss, grey-green
MOSS = ramp("#262a21", "#373c31", "#4b5143", "#5f6655", "#6f7563", "#858b76", "#9ba08a", "#b0b49d", "#c8cbb4")
# amber resin eyes: dull rim to hot core
EYE = ramp("#7a3a10", "#d9580f", "#ff8a1f", "#ffb347", "#ffe3a3")
VOID = pb.hx("#0d0b0a")

SIDES = (("L", 1), ("R", -1))
DROP = ("eyes_lit", "veins_lit")          # creaking_b's lit plates: the Keeper's eyes are painted on the skull instead


def mat_of(name):
    if name.startswith(("moss", "armmoss")):
        return "moss"
    return "bark"


# ------------------------------------------------------------------ model
def build():
    src = creaking_b.build()
    m = Model(NAME, TW, TH)
    keep = set()
    for p in src.parts:
        if p.name == "root" or p.name in DROP:
            continue
        parent = None if p.parent == "root" else p.parent
        piv = p.pivot
        if parent is None:
            piv = (piv[0], piv[1] + 24, piv[2])
        m.part(p.name, parent, piv, p.rot)
        keep.add(p.name)
        for c in p.cubes:
            mo = c.name.rstrip("LR0123456789_") or c.name
            m.cube(p.name, (c.x, c.y, c.z), (c.w, c.h, c.d), mat_of(c.name), motif=mo,
                   glow="eye" if c.name == "skull" else None)
    # hedge leaves bursting through the bark
    for s, sx in SIDES:
        m.cube("arm" + s, (-2 + 0.5 * sx, -3.5, -2), (4, 4, 4), "leaf", motif="leaf")            # shoulder
        m.cube("torso", (2.5 if sx > 0 else -5.5, -2.5, -2), (3, 3, 3), "leaf", motif="leaf")   # hip
        m.cube("shin" + s, (0.5 if sx > 0 else -3.5, -1.5, -2.5), (3, 3, 3), "leaf", motif="leaf")   # knee
        m.cube("branch%s4" % s, (-1.5, 0.5, -1.5), (3, 3, 3), "leaf", motif="leaf")             # branch tip
        m.cube("twig%sA1" % s, (-1, 1, -1), (2, 2, 2), "leaf", motif="leaf")
        m.cube("bough%s2" % s, (-1, 1.5, -1), (2, 2, 2), "leaf", motif="leaf")
    m.cube("torso", (-2, -12, 3), (4, 4, 2), "leaf", motif="leaf")                              # back
    # moss veil from the brow: a long strip down the middle and one at each side of the face, short ones under the eyes
    for x, y, L in ((-0.5, -7, 12), (-3.5, -7, 10), (2.5, -7, 9), (-2.5, -3, 7), (1.5, -3, 6)):
        m.cube("head", (x, y, -4.05), (1, L, 0), "fringe", motif="veil")
    return m.pack()


# ------------------------------------------------------------------ painter
def bk(lv, fi=None):
    return pb.shade(lv, BARK, fi)


def bark(t):
    """Creaking bark: one mid tone, vertical fissures in broken runs with a lit ridge beside some, a lit top, a darker
    band low on tall faces, and pale heartwood showing in a few splits."""
    c, P, fi = t.c, t.P, t.fi
    ox, oy, oz = c.origin
    seed = int(ox * 5 + oy * 3 + oz * 13) & 1023
    if fi == 0:
        lv = 3.6 + 0.5 * mottle(P, seed) + (0.6 if t.x == 0 or t.y == 0 else 0)
        if c.motif in ("crown", "crowntop", "upper", "ankle", "spur") and h(t.x, t.y, seed) % 3:
            return pb.shade(4.2 + 0.6 * mottle(P, seed + 3), MOSS, 0)          # moss caps on the crown, shoulders, feet
        return bk(lv, 0)
    if fi == 1:
        return bk(1.2 + 0.4 * mottle(P, seed), 1)
    a, b, side, cx, cz = pb.form(c, P, fi)
    col = int(math.floor(b + 64))
    lv = 2.9 + 0.55 * mottle(P, seed + 1) - 0.6 * side * side
    # fissures: some columns carry a dark run 2-6 texels long, the column left of it a lit ridge
    run = h(col, int(a // 5), seed) % 4
    ra = int(a) % 5
    if run == 0 and 0 < ra < 4:
        lv = 0.9
    elif h(col + 1, int(a // 5), seed) % 4 == 0 and 0 < ra < 4:
        lv += 1.1
    g = h(col, int(a), seed + 9) % 7
    lv += 0.6 if g == 0 else (-0.6 if g == 1 else 0.0)        # bark grain
    if c.size[1] >= 6 and a > c.size[1] * 0.7:
        lv -= 0.6
    if t.edge_top:
        lv += 0.8
    if t.edge_bot:
        lv -= 0.5
    # heartwood split: a short pale streak on a few big faces
    if c.size[1] >= 7 and h(col, seed, 5) % 23 == 0 and 2 <= a <= 5:
        return pb.shade(6.4, BARK, fi)
    return bk(lv, fi)


def twig(t):
    """Branches: darker, thinner bark with a lit top edge and ring scars."""
    if t.fi == 0:
        return bk(3.4 + 0.4 * mottle(t.P, 7), 0)
    lv = 2.7 + 0.4 * mottle(t.P, 9)
    if t.edge_top or t.x == 0:
        lv += 0.7
    if (t.y + h(t.x, 3)) % 4 == 0:
        lv -= 0.8
    return bk(lv, t.fi)


def skull(t):
    """The head column: bark, and on the front the two amber eyes in dark sockets with a crack down the middle."""
    if t.fi != 3:
        return bark(t)
    x, y = t.x, t.y
    # eye sockets: columns 0-1 and 4-5, rows 3-5 (model y -7 .. -4, under the brow)
    if y in (3, 4, 5) and x in (0, 1, 4, 5):
        inner = x in (1, 4)
        if y == 3:
            return (*EYE[3 if inner else 2], 1)
        if y == 4:
            return (*EYE[4 if inner else 3], 1)
        return (*EYE[1 if inner else 0], 1)
    if y == 6 and x in (0, 1, 4, 5):
        return VOID                                        # dark lower lid under each eye
    if x in (2, 3) and y >= 4 and (y + x) % 3 != 0:
        return bk(0.8, 3)                                  # split between the eyes
    return bark(t)


def leaf(t):
    """Hedge leaf clump: small leaves in two greens over near-black gaps, lit on top and toward the upper left."""
    c, P, fi = t.c, t.P, t.fi
    seed = int(c.origin[0] * 7 + c.origin[1] * 5 + c.origin[2] * 3) & 1023
    k = h(int(math.floor(P[0] * 1.0 + 64)), int(math.floor(P[1] + 64)), int(math.floor(P[2] + 64)), seed) % 13
    if k in (0, 1, 2):
        return pb.shade(0.3, LEAF, fi)                     # gap into the clump
    lv = 3.1 + 0.6 * mottle(P, seed) + (1.2 if k in (5, 6) else (-1.0 if k in (7, 8, 9) else 0))
    if fi == 0:
        lv += 0.8
    elif fi == 1:
        lv -= 1.4
    if t.edge_top:
        lv += 0.5
    return pb.shade(lv, LEAF, fi)


def moss(t):
    """Hanging moss tufts: pale streaks, darker toward the ragged end."""
    lv = 3.6 + 0.5 * mottle(t.P, 19) - 1.2 * t.y / max(t.hh, 1)
    if (t.x + h(t.y, 4)) % 3 == 0:
        lv -= 0.8
    if t.fi == 0:
        lv += 0.6
    return pb.shade(lv, MOSS, t.fi)


def knot(t):
    """The chest knot: dull resin set in the bark (not lit; the light stays on the eyes)."""
    if t.fi == 3:
        return EYE[0] if (t.x + t.y) % 2 else pb.hx("#4a230b")
    return bark(t)


def texel(t):
    mo = t.c.motif or ""
    if t.c.mat == "leaf":
        return leaf(t)
    if t.c.mat == "moss":
        return moss(t)
    if mo == "skull":
        return skull(t)
    if mo == "knot":
        return knot(t)
    if mo.startswith(("branch", "twig", "bough", "toe", "finger", "spur")):
        return twig(t)
    return bark(t)


# ------------------------------------------------------------------ planes
def veil(img, W, H, seed):
    """A moss strip: pale at the brow, streaked, darker and ragged toward the end, ending in a torn tip."""
    end = H - (h(seed, 1) % 2)
    for y in range(end):
        for x in range(W):
            lv = 6 - int(4 * y / max(H, 1)) + (1 if h(x, y, seed) % 4 == 0 else 0) - (1 if h(x, y, seed + 1) % 5 == 0 else 0)
            put(img, x, y, MOSS[max(1, min(8, lv))])


def plane(base, glow, p, c):
    img = pb.plane_canvas(c)
    veil(img, img.shape[1], img.shape[0], int(c.origin[0] * 10 + c.size[1]) & 255)
    pb.place_plane(base, glow, c, img)


def paint(m):
    return pb.paint(m, texel, plane=plane, ao_skip=("fringe", "moss"))


# ------------------------------------------------------------------ telegraph poses (match KeeperModel in the mod)
def lunge_pose(m):
    ps = br.Pose(m)
    ps.rot_("torso", 0.45, 0, 0)
    ps.rot_("head", -0.25, 0, 0)
    for s, sx in SIDES:
        ps.rot_("arm" + s, -1.3, 0, -0.25 * sx)
        ps.rot_("fore" + s, -0.5, 0, 0)
    ps.rot_("thighL", -0.5, 0, 0)
    ps.rot_("thighR", 0.4, 0, 0)
    return ps


def scream_pose(m):
    ps = br.Pose(m)
    ps.rot_("torso", -0.25, 0, 0)
    ps.rot_("head", -0.45, 0, 0)
    for s, sx in SIDES:
        ps.rot_("arm" + s, -0.4, 0, -1.1 * sx)
    return ps


POSES = {"lunge": lunge_pose, "scream": scream_pose}
