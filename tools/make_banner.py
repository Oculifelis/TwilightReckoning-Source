"""Twilight Reckoning's CurseForge icon, page banner and boss gallery banner: pixel art on the release-kit grid (icon 40x40,
banner 256x80) with _toolkit/logokit/bannerkit.py, the release-kit way (_toolkit/releasekit/STYLE.md).

    icon     the Keeper's antlered stone head with amber eyes over a twilight sky and hedge (round 1, icon B)
    banner   the title on a dark treeline at moonrise, green dusk glow, fireflies (round 1, banner A)
    bosses   Thorn, the Keeper, the Dread and the Bog Brute front-on at one scale in a forest clearing under the title
             (round 3; round 1 banner C mixed two scales and was rated Bad)

Boss pictures are flat front-on: each boss model (tools/bossmodels/<name>.py) is rendered straight from the front with no
tilt and point-sampled at texel centres, so every sprite pixel is one real texel of the in-game texture. The Keeper's face
on the icon is hand-placed on top. The gallery shrinks all four by the same 3/5 (shrink), so one texel is the same
size on every boss. Run from the repo root:
    python tools/make_banner.py   -> branding/banner_*.png, branding/icon_*.png, branding/bosses_*.png
"""
import math
import os
import random
import sys
from collections import Counter

from PIL import Image

sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/logokit")
sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/paintbox")
sys.path.insert(0, "H:/AI_MC_Modding/_toolkit/boxmodel")
from bannerkit import *  # noqa: E402,F403

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MODELS = os.path.join(ROOT, "tools", "bossmodels")
OUT = os.path.join(ROOT, "branding")

# twilight sky, darkest first: night indigo to the dusk mauve band, then the green glow at the treeline
SKY = [(14, 10, 24), (22, 15, 36), (32, 21, 50), (45, 28, 66), (62, 38, 84), (84, 50, 102), (108, 64, 116)]
DUSK = [(108, 64, 116), (92, 84, 110), (66, 102, 98), (78, 132, 104), (122, 170, 120)]
TREE = [(10, 9, 16), (16, 16, 24), (22, 26, 30), (30, 40, 38)]
BACK_TREE = [(30, 26, 44), (40, 36, 58), (60, 70, 82), (84, 100, 100)]
INK = (16, 10, 22)
STAR = [(236, 226, 255), (178, 160, 220), (118, 100, 160)]
TITLE = [(250, 240, 255), (226, 212, 246), (198, 176, 232), (166, 138, 214), (132, 102, 186), (98, 72, 150)]
SHADOW = (8, 5, 14)
FLY = [(240, 255, 170), (196, 232, 82), (130, 170, 40)]          # the Bog Brute's lime, used for the fireflies

# the Keeper's own ramps (tools/bossmodels/keeper.py): bark greys, pale garden moss, amber resin eyes
BARK = [(26, 23, 21), (37, 34, 31), (45, 39, 36), (58, 51, 46), (70, 63, 59), (83, 75, 67), (102, 93, 82), (122, 114, 100)]
MOSS = [(38, 42, 33), (55, 60, 49), (75, 81, 67), (95, 102, 85), (111, 117, 99), (133, 139, 118), (155, 160, 138),
        (176, 180, 157), (200, 203, 180)]
EYE = [(122, 58, 16), (217, 88, 15), (255, 138, 31), (255, 179, 71), (255, 227, 163)]
VOID = (11, 8, 9)


# ------------------------------------------------------------------------------------------------- boss sprites
_SPRITES = {}


def boss_texels(name):
    """The boss straight from the front (no tilt) at one pixel per model unit: rendered at 8 px a unit, then sampled
    at each unit's centre, so each pixel is one texel exactly as the game paints it."""
    if name in _SPRITES:
        return _SPRITES[name]
    from paintbox import load_spec
    import boxrender as br
    s = load_spec(os.path.join(MODELS, name + ".py"))
    m = s.build()
    base, glow = s.paint(m)
    k, n = 8, 128
    cv = br.Canvas(n * k, n * k)
    br.render(cv, m, base, glow, br.Pose(m), br.view_matrix(0, 0), k, (n * k // 2, n * k - 8 * k - 24 * k))
    big = cv.image()
    small = Image.new("RGBA", (n, n))
    for y in range(n):
        for x in range(n):
            c = big.getpixel((x * k + k // 2, y * k + k // 2))
            small.putpixel((x, y), c if c[3] > 128 else (0, 0, 0, 0))
    _SPRITES[name] = small.crop(small.getbbox())
    return _SPRITES[name]


def glowing(c):
    return max(c[:3]) - min(c[:3]) > 90 and max(c[:3]) > 170


def halve(sp):
    """Half size, each 2x2 block to its commonest colour; a glowing texel (eye, rune) always wins its block."""
    w, h = (sp.width + 1) // 2, (sp.height + 1) // 2
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    for y in range(h):
        for x in range(w):
            cs = [sp.getpixel((x * 2 + i, y * 2 + j)) for j in (0, 1) for i in (0, 1)
                  if x * 2 + i < sp.width and y * 2 + j < sp.height]
            on = [c for c in cs if c[3] > 128]
            if len(on) < 2:
                continue
            lit = [c for c in on if glowing(c)]
            out.putpixel((x, y), max(lit, key=lambda c: sum(c[:3])) if lit else Counter(on).most_common(1)[0][0])
    return out


def _accents(sp):
    """Small bright spots (eyes, runes, crystals): 4-connected groups of glowing or very light texels, 6 or fewer."""
    bright = {(x, y) for y in range(sp.height) for x in range(sp.width)
              if sp.getpixel((x, y))[3] > 128 and (glowing(sp.getpixel((x, y))) or lum(sp.getpixel((x, y))) > 175)}
    groups = []
    while bright:
        todo, grp = [bright.pop()], []
        while todo:
            p = todo.pop()
            grp.append(p)
            for q in ((p[0] + 1, p[1]), (p[0] - 1, p[1]), (p[0], p[1] + 1), (p[0], p[1] - 1)):
                if q in bright:
                    bright.discard(q)
                    todo.append(q)
        if len(grp) <= 6:
            groups.append(grp)
    return groups


def shrink(sp, num, den):
    """Resize by num/den without mixing colours: each pixel takes the commonest texel of its footprint (kept when at
    least 40% of it is solid), the column map mirrored so a symmetric boss stays symmetric. Then every small bright
    spot (an eye, a rune, a crystal) is put back at its own scaled place, at least one pixel, so two eyes never merge
    into one and none is lost."""
    w, h = sp.width * num // den, sp.height * num // den

    def span(i, n, src):
        a = i * src // n
        return range(a, min(src, max(a + 1, (i + 1) * src // n)))
    groups = _accents(sp)
    spots = {p for grp in groups for p in grp}
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    for y in range(h):
        for x in range(w):
            xs = span(x, w, sp.width) if x < w / 2 else [sp.width - 1 - i for i in span(w - 1 - x, w, sp.width)]
            ps = [(i, j) for j in span(y, h, sp.height) for i in xs]
            solid = [p for p in ps if sp.getpixel(p)[3] > 128]
            on = [sp.getpixel(p) for p in solid if p not in spots]
            if on and len(solid) >= 0.4 * len(ps):
                out.putpixel((x, y), Counter(on).most_common(1)[0][0])
    for grp in groups:
        x0, x1 = min(p[0] for p in grp), max(p[0] for p in grp) + 1
        y0, y1 = min(p[1] for p in grp), max(p[1] for p in grp) + 1
        cols = {p: sp.getpixel(p) for p in grp}
        ox0, oy0 = int(x0 * num / den), int(y0 * num / den)
        ow, oh = max(1, round((x1 - x0) * num / den)), max(1, round((y1 - y0) * num / den))
        for oy in range(oy0, min(h, oy0 + oh)):
            for ox in range(ox0, min(w, ox0 + ow)):
                # the group's texels under this pixel (else the nearest one); a coloured glow beats a pale rim
                fx, fy = span(ox, w, sp.width), span(oy, h, sp.height)
                under = [q for q in grp if q[0] in fx and q[1] in fy]
                if not under:
                    cx, cy = (ox + 0.5) * den / num, (oy + 0.5) * den / num
                    under = [min(grp, key=lambda q: abs(q[0] + 0.5 - cx) + abs(q[1] + 0.5 - cy))]
                p = max(under, key=lambda q: (glowing(cols[q]), max(cols[q][:3]) - min(cols[q][:3]), lum(cols[q])))
                out.putpixel((ox, oy), cols[p])
    return out


def scale_sym(sp, num, den):
    """Nearest-neighbour resize by num/den that keeps a symmetric sprite symmetric: the right half mirrors the
    left half's column map. No colours are mixed."""
    w, h = sp.width * num // den, sp.height * num // den
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    for y in range(h):
        sy = min(sp.height - 1, y * den // num)
        for x in range(w):
            sx = x * den // num if x < w / 2 else sp.width - 1 - (w - 1 - x) * den // num
            out.putpixel((x, y), sp.getpixel((sx, sy)))
    return out


# ------------------------------------------------------------------------------------------------- scene parts
def twilight_sky(cv, y0=0, y1=None, horizon=None, glow=None):
    """Night indigo at the top to mauve, then a green dusk glow toward the horizon row, ordered dither only."""
    y1 = cv.h if y1 is None else y1
    horizon = y1 if horizon is None else horizon
    for y in range(y0, y1):
        for x in range(cv.w):
            t = (y - y0) / max(1, horizon - y0)
            if glow:
                gx, gy, gr = glow
                t += 0.35 * max(0.0, 1 - math.hypot(x - gx, (y - gy) * 1.8) / gr)
            if t < 0.78:
                cv.put(x, y, ramp(SKY, t / 0.78, x, y))
            else:
                cv.put(x, y, ramp(DUSK, min(1.0, (t - 0.78) / 0.3), x, y))


def _hash(x, y, seed):
    v = (x * 374761393 + y * 668265263 + seed * 2246822519) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) / 0xFFFFFFFF


def treeline(cv, base, seed, cols=TREE, tall=(8, 20), rim=None, glow_x=None, lift=None):
    """A canopy edge along the bottom: rounded crowns of twilight oaks. The crown tops are rim-lit by the dusk glow
    (rim colour, strongest near glow_x), and the canopy is built of small leaf clumps, lit ones thinning out with
    depth, so no area is one flat tone. lift(x) adds height to the crown at x (taller woods framing a clearing)."""
    rnd = random.Random(seed)
    top = [cv.h] * cv.w
    x = -6
    while x < cv.w + 6:
        r = rnd.randint(4, 9)
        hgt = rnd.randint(*tall) + (int(lift(x)) if lift else 0)
        cy = base - hgt + r
        for dx in range(-r, r + 1):
            xx = x + dx
            if 0 <= xx < cv.w:
                yy = int(cy - math.sqrt(max(0, r * r - dx * dx)) + rnd.choice((0, 0, 1)))
                top[xx] = min(top[xx], yy)
        x += rnd.randint(r, r + 5)
    for xx in range(cv.w):
        near = 0.0 if glow_x is None else max(0.0, 1 - abs(xx - glow_x) / 110)
        for y in range(top[xx], cv.h):
            d = y - top[xx]
            # leaf clumps: 2x2-ish cells, staggered every other row pair, lit ones rarer deeper in
            cell = _hash((xx + (y // 2) % 2) // 2, y // 2, seed)
            lit = max(0.06, 0.5 - d * 0.045)
            c = cols[1] if cell < lit else cols[0]
            if d == 0:
                c = cols[2] if xx % 7 != 3 else cols[3]
                if rim and dither(xx, y, near * 1.3):
                    c = rim
            elif d == 1 and rim and dither(xx, y, near * 0.6):
                c = cols[2]
            cv.put(xx, y, c)
    return top


def fireflies(cv, n, seed, region, avoid=None):
    """Lime fireflies: a bright core, a dimmer cross on about half, a faint one-pixel glow spill on the leaves."""
    rnd = random.Random(seed)
    x0, y0, x1, y1 = region
    placed = 0
    while placed < n:
        x, y = rnd.randint(x0, x1), rnd.randint(y0, y1)
        if avoid and avoid(x, y):
            continue
        placed += 1
        big = rnd.random() < 0.45
        if big:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                p = cv.get(x + dx, y + dy)
                if p:
                    cv.put(x + dx, y + dy, tuple((a + b * 2) // 3 for a, b in zip(p[:3], FLY[2])))
        cv.put(x, y, FLY[0] if big else FLY[1])


def moon(cv, cx, cy, r):
    """Pale lilac moon, lit top left, two soft craters, a dithered halo ring."""
    for y in range(cy - r - 3, cy + r + 4):
        for x in range(cx - r - 3, cx + r + 4):
            d = math.hypot(x - cx, y - cy)
            if d <= r:
                l_ = ((x - cx) * -0.6 + (y - cy) * -0.7) / r
                c = (238, 230, 248) if l_ > 0.35 else (214, 204, 236) if l_ > -0.15 else (184, 170, 220) if l_ > -0.6 \
                    else (150, 134, 196)
                if math.hypot(x - cx - r * 0.3, y - cy + r * 0.1) < r * 0.28 or \
                        math.hypot(x - cx + r * 0.25, y - cy - r * 0.4) < r * 0.18:
                    c = tuple(max(0, v - 22) for v in c)
                cv.put(x, y, c)
            elif d <= r + 2.5 and dither(x, y, 0.5 if d < r + 1.3 else 0.2):
                p = cv.get(x, y)
                if p:
                    cv.put(x, y, tuple(min(255, v + 22) for v in p[:3]))


def border(im, outer, lit, dark, inner):
    w, h = im.size
    for y in range(h):
        for x in range(w):
            e = min(x, y, w - 1 - x, h - 1 - y)
            if e == 0:
                im.putpixel((x, y), outer + (255,))
            elif e == 1:
                im.putpixel((x, y), (lit if x + y < w - 1 else dark) + (255,))
            elif e == 2:
                im.putpixel((x, y), inner + (255,))
    return round_corners(im, 2)


# ------------------------------------------------------------------------------------------------- the Keeper's face
# Hand-placed over the icon's head, 8 px wide on the frame centre: a moss strip at each side, two amber eyes in dark
# sockets under the brow, the long centre strip between them. Key light top left, the right half a step darker.
#   B0-B7 bark  M0-M8 moss  E0-E4 eye  V void  K ink  . keep
FACE_X, FACE_Y = 15, 11
FACE = [
    ".  .  K  K  K  K  K  K  .  .",
    ".  K  M7 M8 M7 M6 M6 M5 K  .",
    ".  K  B6 B7 B6 B5 B5 B4 K  .",
    "K  B5 B6 B6 B5 B5 B4 B4 B3 K",
    "K  B2 B1 B1 B1 B1 B1 B1 B0 K",
    "K  B5 B6 B5 B5 B4 B4 B4 B3 K",
    "K  B5 B1 B4 B5 B4 B3 B1 B3 K",
    "K  B4 B5 B4 B2 B2 B3 B3 B2 K",
    "K  B3 B4 B3 B1 B1 B3 B2 B1 K",
    "K  M6 V  V  M7 M5 V  V  M3 K",
    "K  M7 E2 E3 M8 M6 E3 E2 M4 K",
    "K  M6 E3 E4 M7 M5 E4 E3 M3 K",
    "K  M5 E1 E2 M6 M4 E2 E1 M2 K",
    "K  M5 V  V  M6 M4 V  V  M2 K",
    "K  M4 B3 B2 M5 M4 B2 B1 M1 K",
    ".  M3 K  K  M5 M3 K  K  M1 .",
    ".  M2 .  .  M4 M3 .  .  M0 .",
    ".  .  .  .  M3 M2 .  .  .  .",
    ".  .  .  .  M2 M1 .  .  .  .",
]


def face_colour(code):
    if code == "K":
        return INK
    if code == "V":
        return VOID
    return {"B": BARK, "M": MOSS, "E": EYE}[code[0]][int(code[1])]


def paint_face(cv, ox, oy):
    for j, row in enumerate(FACE):
        for i, code in enumerate(row.split()):
            if code != ".":
                cv.put(ox + i, oy + j, face_colour(code))


# ------------------------------------------------------------------------------------------------- the three pictures
def icon():
    """The Keeper's antlered stone head on a twilight sky over the hedge, amber eyes lit."""
    cv = Canvas(40, 40)
    twilight_sky(cv, 0, 40, horizon=33, glow=(20, 16, 30))
    stars(cv, 24, 6, STAR, SKY[:4], ymax=16)
    sp = scale_sym(boss_texels("keeper"), 3, 2)
    head = sp.crop((0, 0, sp.width, 36))
    treeline(cv, 40, 7, tall=(5, 10))
    ox, oy = 20 - head.width // 2, 40 - head.height - 1
    stamp(cv, head, ox, oy, outline=INK, shadow=SHADOW)
    for y in range(head.height):
        for x in range(head.width):
            c = head.getpixel((x, y))
            if c[3] <= 128 or glowing(c):
                continue
            # the antlers catch the last sky light (one step up against the dark sky), and with the key light top
            # left the right half of the figure sits one step darker
            k = (1.28 if oy + y < 15 else 1.0) * (0.9 if ox + x >= 20 else 1.0)
            cv.put(ox + x, oy + y, tuple(min(255, int(v * k)) for v in c[:3]))
    paint_face(cv, FACE_X, FACE_Y)
    return border(cv.im, INK, (150, 200, 120), (40, 74, 52), (24, 40, 32))


def title(cv, max_w, max_h, y):
    m, w, h = ttf_mask("cinzel", "Twilight Reckoning", max_w=max_w, max_h=max_h)
    return mask_title(cv, m, (cv.w - w) // 2, y, TITLE, INK, shadow=SHADOW), h


def banner():
    """The title on a twilight sky over a dark treeline at moonrise, fireflies over the canopy."""
    cv = Canvas(256, 80)
    twilight_sky(cv, 0, 80, horizon=70, glow=(128, 64, 120))
    stars(cv, 170, 9, STAR, SKY[:5], ymax=46)
    moon(cv, 128, 12, 8)
    treeline(cv, 80, 21, cols=BACK_TREE, tall=(22, 32), rim=(104, 128, 112), glow_x=128)
    treeline(cv, 80, 4, tall=(12, 22), rim=(44, 70, 56), glow_x=128)
    m, w, h = ttf_mask("cinzel", "Twilight Reckoning", max_w=226, max_h=26)
    covered = {(x + (256 - w) // 2, y + 52 - h) for x, y in m}
    fireflies(cv, 34, 5, (10, 56, 245, 78), avoid=lambda x, y: any((x + dx, y + dy) in covered
                                                                       for dx in (-2, 0, 2) for dy in (-2, 0, 2)))
    mask_title(cv, m, (256 - w) // 2, 52 - h, TITLE, INK, shadow=SHADOW)
    return cv.im


BOSS_SCALE = (3, 5)                # every boss at the same 3/5 of its in-game texel size
GROUND = 78
LIT_GROUND = [(22, 26, 30), (30, 40, 38), (44, 70, 56), (66, 102, 82)]


def bosses():
    """The four new bosses at one scale in a forest clearing: the Dread in the middle, the Keeper and Thorn on its
    left, the Bog Brute on its right, all on one ground line under the title. Tall woods frame the clearing, the
    dusk glow opens behind them and spills on the ground at their feet, fireflies drift in the woods."""
    cv = Canvas(256, 80)
    twilight_sky(cv, 0, 80, horizon=70, glow=(128, 66, 120))
    stars(cv, 150, 13, STAR, SKY[:5], ymax=40)
    edge = lambda k: lambda x: k * min(1.0, max(0.0, (abs(x - 128) - 62) / 58)) ** 1.3  # noqa: E731
    treeline(cv, 80, 33, cols=BACK_TREE, tall=(9, 15), rim=(104, 128, 112), glow_x=128, lift=edge(26))
    treeline(cv, 80, 8, tall=(4, 8), rim=(44, 70, 56), glow_x=128, lift=edge(24))
    sp = {n: shrink(boss_texels(n), *BOSS_SCALE) for n in ("thorn", "keeper", "dread", "bog_brute")}
    gap = 6
    dx = 128 - sp["dread"].width // 2
    kx = dx - gap - sp["keeper"].width
    xs = {"dread": dx, "keeper": kx, "thorn": kx - gap - sp["thorn"].width,
          "bog_brute": dx + sp["dread"].width + gap}
    left, right = xs["thorn"] - 3, xs["bog_brute"] + sp["bog_brute"].width + 3
    for x in range(256):  # the clearing floor, lit by the glow under the bosses, dark in the woods
        near = max(0.0, 1 - abs(x - 128) / 96)
        for y in range(GROUND - 1, 80):
            t = near * (1.0 if y < GROUND + 1 else 0.7 if y < GROUND + 3 else 0.4)
            cv.put(x, y, ramp(LIT_GROUND, t, x, y) if t > 0.05 else TREE[0])
    m, w, h = ttf_mask("cinzel", "Twilight Reckoning", max_w=226, max_h=17)
    tx, ty = (256 - w) // 2, 2
    covered = {(x + tx, y + ty) for x, y in m}
    fireflies(cv, 26, 5, (4, 40, 251, 78), avoid=lambda x, y: left <= x <= right or any(
        (x + ax, y + ay) in covered for ax in (-2, 0, 2) for ay in (-2, 0, 2)))
    for n in ("thorn", "keeper", "dread", "bog_brute"):
        stamp(cv, sp[n], xs[n], GROUND - sp[n].height, outline=INK, shadow=SHADOW)
    mask_title(cv, m, tx, ty, TITLE, INK, shadow=SHADOW)
    return cv.im


def save_bosses(im, out):
    im.save(os.path.join(out, "bosses_1x.png"))
    for k in (5, 10):
        up(im, k).save(os.path.join(out, "bosses_%dx%d.png" % (im.width * k, im.height * k)))


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    save_all(banner(), icon(), out)
    save_bosses(bosses(), out)
    print("written to", out)
