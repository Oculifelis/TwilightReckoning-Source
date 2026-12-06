"""Blockout options for the four new Twilight Reckoning bosses (Dread, Keeper, Thorn, bog brute).

Flat-coloured cuboids in Minecraft pixels (16 per block), y up, front toward -z, centred on x = 0. Box sizes are whole
pixels, so a textured model built from a pick paints at vanilla density (one texel per model pixel). Ethereal parts
are thin crossed planes; the textured model draws them as camera-facing flame planes.

Old models are rendered with the same renderer where their blockout code exists (the Greatwood Monolith, from
ArcanaVaria/tools/bossmodels/warden_directions.py); the Tenebrae Creaking is shown from its own look sheet.

    python newboss_blockouts.py OUT_DIR       # <boss>_<opt>_front.png, _side.png, <boss>_lineup.png, old pictures
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/boxmodel")
sys.path.insert(0, HERE)
from blockout_views import Model, box, cbox, pair  # noqa: E402
import blockout_turn as bt  # noqa: E402
from blockout_turn import rbox, rod, render_cell, sheet, sheet_scale  # noqa: E402
from PIL import Image  # noqa: E402

FRONT = (0, 6)
SIDE = (-90, 6)
SHADOW = "#8c8f88"
T = 0.5   # plane thickness

# Twilight Forest Final Castle: dark castle brick, deadrock, the four rune brick colours
STONE, STONE_D, STONE_L, MORTAR = "#3c3a46", "#2a2933", "#56545f", "#1b1a21"
DEAD = "#4a4a44"
IRON, IRON_D = "#6d7079", "#43454c"
RUNES = ("#b46cff", "#ff6cc8", "#5aa8ff", "#ffd65a")   # violet, pink, blue, yellow
EYE, EYE_C, VOIDC = "#d9c8ff", "#ffffff", "#120f18"

# Keeper: Creaking bark and resin (Tenebrae palette), hedge leaves, moss
BARK, BARK_D, BARK_L = "#3e3631", "#2e2824", "#605650"
END = "#cfc4b1"
RESIN, GLOW = "#a6541a", "#ff8a1f"
LEAF, LEAF_D, LEAF_L = "#3f6b2a", "#2c4d1e", "#5a8a3a"
MOSS, MOSS_D = "#9ba08a", "#6f7563"

# Thorn: bark mask, bramble, thorn tips, spirit planes, heart
MASK, MASK_D = "#8a6a48", "#5c4430"
BRAM, BRAM_D = "#3c5a2c", "#2b3f20"
THORNC = "#d8c8a0"
SPIRIT, SPIRIT_C = "#b8f0d0", "#effff6"
HEART, HEART_C = "#e0365a", "#ffc0cc"

# Bog brute: rotting grey-green flesh, patches, stitches, iron
FLESH, FLESH_D, FLESH_L = "#7f8c72", "#5f6b55", "#9aa58a"
PATCH, PATCH_D = "#9a8676", "#6e5e52"
ROT = "#4d5a3a"
STITCH = "#2a2420"
BONE = "#d8cfb4"
APRON = "#5a4a3a"
WEED = "#4f6a32"


def plx(x0, y0, z, w, h, c):
    """Thin plane facing front (spans x, y) at depth z."""
    return box(x0, y0, z - T / 2, w, h, T, c)


def shadow(m, w, d, z=0.0):
    m.add(cbox(0, z - d / 2, w, 0.2, d, SHADOW))


def wisp(m, x, y, z, w, h, c=SPIRIT, core=SPIRIT_C, n=3, down=False):
    """Spirit flame mark: n crossed planes about a vertical axis with a pale core. down=True hangs from y."""
    y0 = y - h if down else y
    for k in range(n):
        m.add(rbox(x - w / 2, y0, z - T / 2, w, h, T, c, (x, y0, z), (0, math.pi * k / n + 0.3, 0)))
    if core:
        for k in range(2):
            m.add(rbox(x - w / 4, y0 + (h * 0.4 if down else 0), z - T / 2, w / 2, h * 0.6, T, core, (x, y0, z),
                       (0, math.pi * k / 2 + 0.7, 0)))


def chain(m, a, b, c=IRON, link=2):
    """Chain as alternating links (small boxes turned 90 degrees) from a to b."""
    dx, dy, dz = b[0] - a[0], b[1] - a[1], b[2] - a[2]
    L = math.sqrt(dx * dx + dy * dy + dz * dz)
    n = max(2, int(L / (link * 1.4)))
    for i in range(n + 1):
        t = i / n
        p = (a[0] + dx * t, a[1] + dy * t, a[2] + dz * t)
        if i % 2:
            m.add(box(p[0] - 0.5, p[1] - 1, p[2] - 1, 1, 2, 2, c))
        else:
            m.add(box(p[0] - 1, p[1] - 1, p[2] - 0.5, 2, 2, 1, IRON_D if c == IRON else c))


def rune_ring(m, cx, cy, z, r, n, size, gaps=(), tilt=0.0, plane="xy"):
    """Broken ring of floating rune stones, four castle colours in turn. gaps: indexes left out (the breaks)."""
    for i in range(n):
        if i in gaps:
            continue
        a = math.pi / 2 + 2 * math.pi * i / n
        if plane == "xy":
            x, y, zz = cx + r * math.cos(a), cy + r * math.sin(a), z
        else:
            x, y, zz = cx + r * math.cos(a), cy + math.sin(a) * tilt, z + r * math.sin(a)
        h = size * (1.6 if i % 2 else 1.25)
        m.add(box(x - size / 2, y - h / 2, zz - size / 2, size, h, size, STONE_L))
        m.add(box(x - 0.5, y - h / 4, zz - size / 2 - 0.4, 1, h / 2, 0.5, RUNES[i % 4]))


def eye(m, cy, z, w=10, h=8):
    """The single eye in a carved stone frame on a front face at depth z."""
    m.add(cbox(cy - 2, z - 1, w + 6, h + 4, 1, STONE_L), cbox(cy, z - 1.6, w + 2, h, 1, VOIDC),
          cbox(cy + 1, z - 2.2, w, h - 2, 1, EYE), cbox(cy + 2, z - 2.8, 2, h - 4, 1, VOIDC))


def player():
    m = Model("player", muted=True)
    m.add(pair(0, 0, -2, 4, 12, 4, "#3c4a8c"))
    m.add(pair(4, 12, -2, 4, 12, 4, "#c09070"))
    m.add(cbox(12, -2, 8, 12, 4, "#3aa0a8"), cbox(24, -4, 8, 8, 8, "#b08060"))
    return m


# --------------------------------------------------------------------------------------------------- Dread
def dread_d1():
    """Castle colossus: the Monolith's stack rebuilt in castle brick. Block legs, stepped brick body with mortar bands,
    the single eye, floating fists in iron shackles with chains to the floor (to the anchors), broken rune ring
    crown floating above."""
    m = Model("D1 castle colossus")
    shadow(m, 40, 20)
    m.add(pair(3, 0, -6, 9, 18, 12, STONE_D))                         # block legs
    m.add(pair(2.5, 18, -6.5, 10, 2, 13, MORTAR))
    m.add(cbox(20, -7, 22, 6, 14, STONE))                             # pelvis
    m.add(cbox(26, -8, 26, 10, 16, STONE_D), cbox(36, -9, 32, 12, 18, STONE), cbox(48, -10, 36, 10, 20, STONE_D))
    for y, w, z in ((35, 27, -8.6), (47, 33, -9.6)):                  # mortar bands
        m.add(cbox(y, z, w, 1.5, 18 - (z + 8) * 2, MORTAR))
    m.add(cbox(58, -7, 20, 4, 14, STONE_L))                           # cap block
    eye(m, 40, -10, 10, 8)
    for s in (1, -1):                                                 # floating arms: shoulder block, forearm, fist
        m.add(box(s * 24 - 5, 48, -6, 10, 10, 12, STONE))
        m.add(box(s * 25 - 5, 30, -6, 10, 15, 12, STONE_D))
        m.add(box(s * 25 - 6, 24, -7, 12, 4, 14, IRON))               # shackle
        m.add(box(s * 25 - 6, 12, -7, 12, 11, 14, STONE))             # fist
        chain(m, (s * 25, 25, -7.5), (s * 34, 0.5, -16))             # chain to the floor, toward the anchor
    rune_ring(m, 0, 78, -2, 13, 10, 4, gaps=(1, 2))
    return m


def dread_d2():
    """Chained gatehouse: a hunched brick mass, wider than tall, the eye looking out of a gate arch behind portcullis
    bars. Long attached arms on the knuckles, shackles and chains at the wrists, the rune ring a tilted broken halo
    behind the head."""
    m = Model("D2 chained gatehouse")
    shadow(m, 52, 24)
    m.add(pair(4, 0, -4, 9, 14, 11, STONE_D))                         # short legs
    m.add(cbox(14, -8, 30, 12, 18, STONE))                            # hips
    m.add(cbox(26, -11, 40, 20, 22, STONE_D))                         # body block, leaning forward
    m.add(cbox(46, -9, 36, 6, 18, STONE), cbox(52, -6, 26, 4, 12, STONE_L))   # battlement shoulders and top
    for x in (-15, -9, 3, 9, 15):                                     # merlons
        m.add(box(x - 1.5, 56, -6, 3, 3, 3, STONE_L))
    m.add(cbox(28, -12, 14, 16, 1, MORTAR))                           # gate arch, dark
    m.add(cbox(40, -12, 10, 3, 1, MORTAR))
    m.add(cbox(31, -12.6, 8, 7, 0.6, EYE), cbox(33, -13.2, 2, 4, 0.6, VOIDC))  # eye inside the gate
    for x in (-5, -2, 1, 4):                                          # portcullis bars across the eye
        m.add(box(x, 28, -14.4, 1, 15, 1, IRON))
    m.add(cbox(36, -14.4, 12, 1, 1, IRON))
    for s in (1, -1):                                                 # long arms to the knuckles
        m.add(box(s * 24 - 6, 40, -8, 12, 12, 14, STONE))
        m.add(box(s * 27 - 5, 18, -10, 10, 22, 12, STONE_D))
        m.add(box(s * 27 - 6, 13, -11, 12, 4, 14, IRON))
        m.add(box(s * 27 - 6, 0, -12, 12, 13, 14, STONE))
        chain(m, (s * 27, 14, -11.5), (s * 40, 0.5, -20))
    rune_ring(m, 0, 60, 8, 16, 10, 4, gaps=(2, 7), tilt=4, plane="xz")
    return m


def dread_d3():
    """Hovering keep: no legs. A tall tower body over a broken pillar stump and floating rubble, the eye high in the
    tower, floating shackled fists with chains hanging slack to the floor, the rune ring standing behind like a
    broken rose window."""
    m = Model("D3 hovering keep")
    shadow(m, 36, 20)
    for x, y, z, s in ((-6, 1, -4, 5), (5, 3, 2, 4), (-1, 6, -2, 3), (8, 0, -5, 3)):   # rubble under it
        m.add(box(x, y, z, s, s, s, STONE_D))
    m.add(cbox(10, -5, 12, 8, 10, STONE_D), cbox(18, -6, 16, 8, 12, STONE))   # broken pillar stump
    m.add(cbox(26, -8, 22, 24, 16, STONE_D))                          # tower body
    m.add(cbox(50, -9, 26, 6, 18, STONE), cbox(56, -7, 20, 10, 14, STONE_D))
    m.add(cbox(66, -8, 24, 3, 16, STONE_L))
    for x in (-10, -4, 2, 8):
        m.add(box(x - 1.5 + 0.5, 69, -7, 3, 3, 3, STONE_L))           # crenels
    for y in (32, 44):
        m.add(cbox(y, -8.6, 23, 1.5, 17, MORTAR))
    eye(m, 54, -9, 8, 8)
    for s in (1, -1):
        m.add(box(s * 22 - 5, 46, -5, 10, 9, 10, STONE))              # floating shoulder stones
        m.add(box(s * 24 - 5, 28, -6, 10, 12, 12, STONE_D))
        m.add(box(s * 24 - 6, 23, -7, 12, 4, 14, IRON))
        m.add(box(s * 24 - 6, 13, -7, 12, 10, 14, STONE))
        chain(m, (s * 24, 23.5, -7.5), (s * 28, 0.5, -10))
        chain(m, (s * 24, 23.5, 6.5), (s * 36, 0.5, 14))
    rune_ring(m, 0, 60, 12, 17, 12, 4, gaps=(4, 5, 9))
    return m


def monolith_old():
    sys.path.insert(0, "H:/AI_MC_Modding/ArcanaVaria/tools/bossmodels")
    import warden_directions as wd
    m = wd.monolith()
    m.name = "old Greatwood Monolith"
    return m


# --------------------------------------------------------------------------------------------------- Keeper
def creaking_frame(m, antler=True, arm_len=0):
    """The Creaking's frame at its own size (43 px, hitbox 0.9 x 2.7): thin bark legs and arms, 6-wide head column."""
    shadow(m, 18, 10)
    m.add(pair(0.5, 0, -3, 3, 1, 5, MOSS_D))                         # root feet
    m.add(pair(0.5, 1, -1.5, 3, 15, 3, BARK))                         # legs
    m.add(cbox(16, -2.5, 10, 4, 5, BARK_D))                           # hips
    m.add(cbox(20, -3, 12, 9, 6, BARK))                               # chest
    m.add(box(-1, 23, -3.3, 2, 2, 0.4, RESIN))                        # resin knot
    m.add(pair(6, 14 - arm_len, -1.5, 3, 15 + arm_len, 3, BARK_D))    # arms
    m.add(pair(6, 12 - arm_len, -2, 3, 2, 4, BARK))                   # root fingers
    m.add(cbox(29, -3, 6, 10, 6, BARK))                               # head column
    m.add(cbox(39, -3, 6, 2, 6, END))                                 # end-grain cap
    m.add(pair(1, 33, -3.4, 2, 1, 0.5, GLOW))                         # eyes
    if antler:
        for s in (1, -1):
            m.add(rod((s * 2, 38, 0), (s * 7, 44, 0), 1.5, BARK_D), rod((s * 6, 42, 0), (s * 10, 45, 0), 1, BARK_D))


def leaf(m, x, y, z, s=3, c=LEAF):
    m.add(box(x - s / 2, y - s / 2, z - s / 2, s, s, s, c))


def keeper_k1():
    """Hedge-grown Creaking: the frame kept, hedge leaves bursting through the bark at the shoulders, hips and
    knees, the antlers carrying leaf clumps, a moss veil hanging from the brow over the face to the chest."""
    m = Model("K1 hedge-grown Creaking")
    creaking_frame(m)
    for x, y, z, s, c in ((7.5, 29, 0, 4, LEAF), (-7.5, 28, -1, 4, LEAF_D), (5, 17, -2, 3, LEAF_L), (-4.5, 18, 1, 3, LEAF),
                          (2, 9, -2, 3, LEAF_D), (-2, 6, -1, 2, LEAF), (0, 26, 3, 4, LEAF_D), (4, 22, -3, 2, LEAF_L)):
        leaf(m, x, y, z, s, c)
    for s in (1, -1):
        leaf(m, s * 7, 44, 0, 3, LEAF), leaf(m, s * 10, 46, 0, 3, LEAF_L), leaf(m, s * 4, 41, 1, 2, LEAF_D)
    m.add(cbox(35, -3.8, 7, 1, 1, MOSS_D))                            # brow ledge the veil hangs from
    for i, x in enumerate((-3.5, -2, -0.5, 1, 2.5)):                  # moss veil strips, eyes glowing above them
        L = (8, 11, 9, 12, 7)[i]
        m.add(plx(x, 32.5 - L, -3.8, 1.5, L, MOSS if i % 2 else MOSS_D))
    return m


def keeper_k2():
    """Topiary Keeper: clipped hedge blocks worn like armour over chest, shoulders and shins on the bark frame; the
    antlers trimmed into a square hedge crown; the moss veil a long hood down the back and over the eyes."""
    m = Model("K2 topiary Keeper")
    creaking_frame(m, antler=False)
    m.add(cbox(19, -4, 14, 10, 8, LEAF))                               # hedge chest block
    m.add(cbox(18, -4.2, 10, 1, 8.4, LEAF_D))
    m.add(pair(5, 25, -3, 5, 5, 6, LEAF_L))                            # hedge shoulder blocks
    m.add(pair(0, 4, -2.5, 4, 6, 4, LEAF_D))                           # hedge shin guards
    m.add(cbox(40, -4, 10, 6, 8, LEAF), cbox(46, -3, 6, 3, 6, LEAF_L))  # square hedge crown
    m.add(cbox(37, -4, 8, 2, 1, MOSS))                                 # hood lip over the eyes
    for i, x in enumerate((-2.5, -1, 0.5)):
        m.add(plx(x, 32 - i, -3.8, 1.5, 4 + i, MOSS_D))
    m.add(box(-4, 10, 3, 8, 28, 1, MOSS_D), box(-3, 6, 3.5, 6, 6, 0.5, MOSS))   # long moss hood down the back
    return m


def keeper_k3():
    """Veiled stalker: the frame stooped forward with longer branch-claw arms; a full moss shroud from crown to knees in
    hanging strips, only the eyes showing; few leaves, sprouting from the shroud's top and the antler tips."""
    m = Model("K3 veiled stalker")
    creaking_frame(m, arm_len=5)
    for s in (1, -1):
        for dx in (-1, 0, 1):
            m.add(rod((s * 7.5, 9.5, -1), (s * 7.5 + dx * 1.5, 5, -2.5), 1, BARK_D))
    xs = [-5.625 + i * 1.25 for i in range(9)]
    lens = (26, 30, 24, 28, 22, 28, 25, 31, 27)
    for i, x in enumerate(xs):                                         # shroud strips, front (leaving an eye slot)
        if 2 <= i <= 6:
            m.add(plx(x, 40 - 6, -4, 1.25, 6, MOSS), plx(x, 31 - (lens[i] - 9), -4, 1.25, lens[i] - 9, MOSS_D))
        else:
            m.add(plx(x, 40 - lens[i], -4, 1.25, lens[i], MOSS_D if i % 2 else MOSS))
    m.add(box(-5, 12, 3.5, 10, 29, 0.5, MOSS_D), box(-5.5, 14, -4, 0.5, 27, 8, MOSS), box(5, 14, -4, 0.5, 27, 8, MOSS))
    for x, z in ((-3, 0), (2, 1), (0, -2)):
        leaf(m, x, 42, z, 2, LEAF)
    for s in (1, -1):
        leaf(m, s * 10, 45.5, 0, 2, LEAF_L)
    return m


# --------------------------------------------------------------------------------------------------- Thorn
def bramble_heart(m, cy, z, r=5, core=4):
    """A glowing heart wrapped in bramble: the core, crossed bramble rods round it, thorn tips."""
    m.add(box(-core / 2, cy - core / 2, z - core / 2, core, core, core, HEART))
    m.add(box(-1, cy - 1, z - core / 2 - 0.5, 2, 2, 0.5, HEART_C))
    for a in range(6):
        t = a * math.pi / 3
        p1 = (r * math.cos(t), cy + r * math.sin(t) * 0.9, z - 1)
        p2 = (r * math.cos(t + 2.2), cy + r * math.sin(t + 2.2) * 0.9, z + 1.5)
        m.add(rod(p1, p2, 1.5, BRAM if a % 2 else BRAM_D))
        m.add(box(p1[0] - 0.5, p1[1] - 0.5, p1[2] - 1.5, 1, 1, 1.5, THORNC))


def bark_mask(m, cy, z, w=7, h=9):
    m.add(cbox(cy, z - 1, w, h, 2, MASK))
    m.add(pair(1, cy + h - 4, z - 1.6, 2, 1, 0.6, VOIDC))             # eye slits
    m.add(cbox(cy + 1, z - 1.6, 1, 3, 0.6, MASK_D))                   # split down the chin
    for s in (1, -1):                                                 # thorn crown on the mask
        m.add(rod((s * 2, cy + h, z), (s * 5, cy + h + 5, z + 1), 1, BRAM_D), box(s * 5 - 0.5, cy + h + 5, z + 0.5, 1, 1, 1, THORNC))
    m.add(rod((0, cy + h, z), (0, cy + h + 6, z + 2), 1, BRAM_D))


def blade_arm(m, s, sh, el, tip, w=2):
    m.add(rod(sh, el, w, BRAM_D))
    m.add(rod(el, tip, w + 1, MASK, h=0.75 * w))                     # bark blade
    m.add(rod(el, tip, 0.5, THORNC, h=w))                            # edge
    for k in (0.3, 0.6):
        p = tuple(el[i] + (tip[i] - el[i]) * k for i in range(3))
        m.add(box(p[0] + s * 0.5, p[1], p[2] - 0.5, 1.5, 1, 1, THORNC))


def thorn_t1():
    """Heart-bound wraith: floats; a bramble ribcage round a glowing heart, bark mask head, long bark blade arms, the
    body below the ribs fading into spirit flame."""
    m = Model("T1 heart-bound wraith")
    shadow(m, 14, 10)
    wisp(m, 0, 4, 0, 5, 12)                                           # spirit tail under the ribs
    wisp(m, 0, 13, 0, 9, 8, n=4)
    for s in (1, -1):                                                 # bramble ribcage
        for y in (20, 24, 28):
            m.add(rod((s * 1, y, 3), (s * 6, y + 1, 0), 1.25, BRAM_D), rod((s * 6, y + 1, 0), (s * 2, y + 2, -4), 1.25, BRAM))
    m.add(cbox(16, 2, 2, 20, 2, BRAM_D))                              # spine
    bramble_heart(m, 26, -0.5, r=4, core=4)
    m.add(cbox(32, -1, 10, 3, 5, BRAM_D))                             # shoulders
    bark_mask(m, 36, -2)
    for s in (1, -1):
        blade_arm(m, s, (s * 5, 33, 0), (s * 9, 24, -2), (s * 10, 6, -9))
        wisp(m, s * 6, 34, 0, 3, 5, n=2, core=False)
    return m


def thorn_t2():
    """Bramble heart with a mask: the heart is the body, a big bramble knot round a glowing core; the bark mask floats
    in front of its top, two blade arms float at its sides on spirit wisps, a halo of spirit flame behind."""
    m = Model("T2 masked bramble heart")
    shadow(m, 18, 14)
    wisp(m, 0, 4, 0, 6, 8)
    m.add(box(-5, 14, -5, 10, 12, 10, BRAM_D))                         # knot mass
    for a in range(10):                                               # bramble wraps
        t = a * math.pi / 5
        p1 = (7 * math.cos(t), 20 + 6 * math.sin(t * 1.3), 7 * math.sin(t))
        p2 = (7 * math.cos(t + 2.5), 20 + 6 * math.sin(t * 1.3 + 2), 7 * math.sin(t + 2.5))
        m.add(rod(p1, p2, 1.5, BRAM if a % 2 else BRAM_D))
        m.add(box(p1[0] - 0.5, p1[1] - 0.5, p1[2] - 0.5, 1, 1, 1, THORNC))
    m.add(box(-3, 17, -6, 6, 6, 1.5, HEART), box(-1.5, 18.5, -6.5, 3, 3, 0.6, HEART_C))   # heart seen through the knot
    bark_mask(m, 28, -4, w=8, h=9)
    for s in (1, -1):
        blade_arm(m, s, (s * 10, 26, -1), (s * 13, 22, -3), (s * 14, 6, -10), w=2)
        wisp(m, s * 10, 22, -1, 3, 6, n=2, core=False)
    for i in range(7):                                                # halo of spirit flame behind
        a = math.pi * (0.1 + 0.8 * i / 6)
        wisp(m, 13 * math.cos(a), 24 + 11 * math.sin(a), 6, 3, 5, n=2, core=False)
    return m


def thorn_t3():
    """Thorn duelist: upright and slender like a fencer, legs fading into spirit flame from the knee, a small bramble
    heart in an open chest, the bark mask with a crown of thorns, blade arms held forward, thorn spikes down the back."""
    m = Model("T3 thorn duelist")
    shadow(m, 14, 10)
    for s in (1, -1):
        m.add(rod((s * 2, 16, 0), (s * 3, 8, -1), 2, BRAM_D))
        wisp(m, s * 3, 8, -1, 3, 7, n=2, down=True)
    m.add(cbox(16, -2, 7, 4, 4, BRAM_D))                              # hips
    m.add(box(-4, 20, -2.5, 8, 11, 5, BRAM))                           # chest frame
    m.add(box(-2.5, 22, -3, 5, 6, 1, VOIDC))                           # open chest
    m.add(box(-1.5, 23, -3.2, 3, 3, 1.5, HEART), box(-0.5, 24, -3.5, 1, 1, 0.5, HEART_C))
    m.add(cbox(31, -1, 4, 2, 3, BRAM_D))                              # neck
    bark_mask(m, 33, -1, w=6, h=8)
    for s in (1, -1):
        blade_arm(m, s, (s * 5, 30, 0), (s * 7, 22, -4), (s * 5, 14, -16))
    for y in (22, 26, 30):                                            # back spikes
        m.add(rod((0, y, 2.5), (0, y + 2, 6), 1, THORNC))
    return m


# --------------------------------------------------------------------------------------------------- bog brute
def stitches(m, x0, x1, y, z, step=2):
    """A horizontal seam: a dark line with stitch dashes across it, on a front face at depth z."""
    m.add(box(x0, y, z - 0.4, x1 - x0, 0.6, 0.4, STITCH))
    x = x0 + 1
    while x < x1 - 0.5:
        m.add(box(x - 0.25, y - 1, z - 0.6, 0.5, 2.6, 0.5, STITCH))
        x += step


def vstitches(m, x, y0, y1, z, step=2):
    m.add(box(x - 0.3, y0, z - 0.4, 0.6, y1 - y0, 0.4, STITCH))
    y = y0 + 1
    while y < y1 - 0.5:
        m.add(box(x - 1.3, y - 0.25, z - 0.6, 2.6, 0.5, 0.5, STITCH))
        y += step


def brute_b1():
    """Patchwork glutton (Patch Werk style): a huge round belly stitched across, the small head sunk between the
    shoulders, short thick legs, long arms, a meat hook in one hand and a fist in the other, flesh patches."""
    m = Model("B1 patchwork glutton")
    shadow(m, 50, 30)
    m.add(pair(4, 0, -5, 9, 12, 11, FLESH_D))                         # stubby legs
    m.add(cbox(10, -13, 34, 6, 26, FLESH))                            # belly, stepped round
    m.add(cbox(16, -16, 44, 18, 32, FLESH))
    m.add(cbox(34, -13, 38, 6, 26, FLESH))
    m.add(cbox(40, -10, 36, 8, 20, FLESH_L))                          # chest
    m.add(cbox(44, -12, 10, 9, 10, FLESH_L))                          # small head sunk between the shoulders
    m.add(cbox(46, -12.6, 6, 1.5, 0.6, STITCH), pair(1, 49, -12.6, 2, 1.5, 0.6, "#c9d65a"))   # mouth stitch, eyes
    m.add(box(-14, 22, -16.6, 12, 10, 0.6, PATCH), box(5, 27, -16.6, 9, 8, 0.6, ROT))   # flesh patches
    stitches(m, -20, 20, 25, -16)                                     # belly seam
    vstitches(m, 0, 17, 34, -16)
    vstitches(m, -14, 21, 33, -16.5, step=3)
    for s in (1, -1):
        m.add(box(s * 24 - 7, 38, -8, 14, 11, 14, FLESH))              # shoulders
        m.add(box(s * 29 - 5, 25, -8, 10, 15, 12, FLESH_D if s > 0 else PATCH))   # upper arms
        m.add(box(s * 30 - 5, 12, -9, 10, 14, 12, FLESH))              # forearms
    m.add(box(24, 3, -10, 12, 9, 14, FLESH_L))                         # right fist
    m.add(box(-34, 5, -10, 8, 7, 10, FLESH_L))                         # left hand round the hook
    m.add(box(-31, 1, -13, 2, 8, 2, IRON), rod((-30, 1.5, -12), (-30, 1.5, -19), 2, IRON),
          rod((-30, 1.5, -19), (-30, 6, -21), 2, IRON))               # meat hook, point up
    return m


def brute_b2():
    """Hunched hauler: bent forward with a big back hump, the head low and forward, knuckle-dragging arms, the
    stitched belly hanging, a chain with a meat hook over one shoulder."""
    m = Model("B2 hunched hauler")
    shadow(m, 54, 36)
    m.add(pair(4, 0, -2, 11, 18, 13, FLESH_D))
    m.add(cbox(16, -14, 34, 16, 26, FLESH))                           # hanging belly
    m.add(cbox(30, -10, 40, 14, 28, FLESH_D))                         # torso, bent
    m.add(cbox(42, -4, 36, 10, 22, FLESH))                            # hump
    m.add(cbox(50, 0, 24, 6, 14, PATCH))
    m.add(cbox(32, -22, 12, 10, 12, FLESH_L))                         # head low and forward
    m.add(cbox(34, -22.6, 8, 2, 0.6, STITCH), pair(1.5, 38, -22.6, 2, 1.5, 0.6, "#c9d65a"))
    stitches(m, -16, 16, 22, -14)
    vstitches(m, -4, 16, 30, -14)
    m.add(box(4, 18, -14.6, 10, 9, 0.6, ROT))
    for s in (1, -1):
        m.add(box(s * 24 - 7, 36, -12, 14, 12, 16, FLESH))
        m.add(box(s * 27 - 6, 14, -16, 12, 22, 14, FLESH_D))
        m.add(box(s * 27 - 7, 0, -18, 14, 14, 16, FLESH_L))           # knuckles on the ground
    chain(m, (14, 52, 0), (-14, 44, 14))                              # chain across the hump
    m.add(rod((-14, 44, 14), (-14, 34, 16), 2, IRON), rod((-14, 34, 16), (-14, 37, 20), 2, IRON))
    return m


def brute_b3():
    """Bog-soaked giant: tall and upright, the belly held in by iron bands (they burst at half health), swamp weed and
    moss hanging off the shoulders and arms, fungus on one shoulder, a ragged butcher's apron."""
    m = Model("B3 bog-soaked giant")
    shadow(m, 44, 26)
    m.add(pair(3, 0, -6, 10, 22, 12, FLESH_D))
    m.add(cbox(22, -11, 30, 22, 22, FLESH))                           # belly
    for y in (26, 34):
        m.add(cbox(y, -11.6, 31, 2, 23.2, IRON))                      # iron bands
    vstitches(m, 0, 23, 43, -11.2)
    m.add(cbox(44, -8, 36, 12, 18, FLESH_L))                          # chest
    m.add(cbox(56, -6, 12, 10, 12, FLESH))                            # head
    m.add(cbox(57, -6.6, 8, 2, 0.6, STITCH), pair(1, 61, -6.6, 2, 1.5, 0.6, "#c9d65a"))
    vstitches(m, 3, 56, 66, -6.2)
    m.add(box(-10, 8, -12.5, 20, 18, 0.6, APRON))                     # ragged apron over the belly bottom
    for i, x in enumerate((-10, -6, -2, 2, 6)):
        m.add(box(x, 8 - (2, 4, 1, 3, 2)[i], -12.5, 3, (2, 4, 1, 3, 2)[i], 0.6, APRON))
    for s in (1, -1):
        m.add(box(s * 22 - 6, 46, -7, 12, 10, 14, FLESH if s > 0 else PATCH))
        m.add(box(s * 23 - 5, 26, -7, 10, 20, 12, FLESH_D))
        m.add(box(s * 23 - 6, 12, -8, 12, 14, 14, FLESH))
        for k, L in enumerate((10, 16, 8)):                           # hanging weed
            m.add(plx(s * 22 - 4 + k * 3, 56 - L, -7.6, 2, L, WEED))
    for x, y, z, sz in ((-23, 57, -3, 4), (-19, 58, 1, 3), (-26, 56, 2, 3)):   # fungus caps on the left shoulder
        m.add(box(x - sz / 2, y, z - sz / 2, sz, 2, sz, "#c8a070"), box(x - 0.5, y - 1, z - 0.5, 1, 1, 1, BONE))
    return m


# --------------------------------------------------------------------------------------------------- output
BOSSES = {
    "dread": [("D1", dread_d1), ("D2", dread_d2), ("D3", dread_d3)],
    "keeper": [("K1", keeper_k1), ("K2", keeper_k2), ("K3", keeper_k3)],
    "thorn": [("T1", thorn_t1), ("T2", thorn_t2), ("T3", thorn_t3)],
    "brute": [("B1", brute_b1), ("B2", brute_b2), ("B3", brute_b3)],
}
OLD = {"dread": monolith_old}


def below_normal():
    try:
        import ctypes
        k = ctypes.windll.kernel32
        k.SetPriorityClass(k.GetCurrentProcess(), 0x4000)
    except Exception:
        pass


def framed(img, pad=16):
    out = Image.new("RGB", (img.width + 2 * pad, img.height + 2 * pad), bt.BG)
    out.paste(img, (pad, pad))
    return out


def creaking_old(out):
    """Front and side of the Tenebrae Creaking (set X) cut from its look sheet (4 panels of 420 x 450 per row)."""
    src = Image.open("H:/AI_MC_Modding/Tenebrae/docs/looks/creaking_x_sheet.png").convert("RGB")
    paths = []
    for tag, col in (("front", 0), ("side", 2)):
        p = src.crop((col * 420, 30, col * 420 + 420, 450))
        bg = p.getpixel((5, 5))
        px = p.load()
        xs, ys = [], []
        for y in range(p.height):
            for x in range(p.width):
                c = px[x, y]
                if abs(c[0] - bg[0]) + abs(c[1] - bg[1]) + abs(c[2] - bg[2]) > 30:
                    xs.append(x)
                    ys.append(y)
        box_ = (max(0, min(xs) - 12), max(0, min(ys) - 12), min(p.width, max(xs) + 13), min(p.height, max(ys) + 13))
        p = p.crop(box_)
        k = max(2, 700 // p.height)
        p = p.resize((p.width * k, p.height * k), Image.NEAREST)
        f = os.path.join(out, "keeper_old_%s.png" % tag)
        p.save(f, optimize=True)
        paths.append(f)
    return paths


def main():
    below_normal()
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    pl = player()
    for boss, opts in BOSSES.items():
        models = [(k, f()) for k, f in opts]
        if boss in OLD:
            models.insert(0, ("old", OLD[boss]()))
        # one scale for every option of this boss (old included), so they compare directly
        s = min(sheet_scale([[(m, v)]], (700, 700), None, 2) for _, m in models for v in (FRONT, SIDE))
        for k, m in models:
            for tag, view in (("front", FRONT), ("side", SIDE)):
                img, _ = render_cell(m, view, s)
                p = os.path.join(out, "%s_%s_%s.png" % (boss, k, tag))
                framed(img).save(p, optimize=True)
            hy = max(b.y1 for b in m.boxes)
            print(boss, k, m.name, "height %.0f px = %.1f blocks," % (hy, hy / 16), len(m.boxes), "boxes, scale", s)
        row = [(pl, FRONT)] + [(m, FRONT) for _, m in models]
        labels = [["player"] + [m.name for _, m in models]]
        img = sheet([row], fit=(1600, 700), labels=labels, gap=10)
        img.save(os.path.join(out, "%s_lineup.png" % boss), optimize=True)
    for p in creaking_old(out):
        print(p)


if __name__ == "__main__":
    main()
