"""Twilight Reckoning branding, round 1 (early direction): three 40x40 icon options and three 256x80 banner options,
pixel art with _toolkit/logokit/bannerkit.py the release-kit way (_toolkit/releasekit/STYLE.md).

Boss sprites are cut from the flat front views in tools/bossmodels/*_out/front.png (orthographic, front-on),
shrunk with a box filter and snapped to a small palette, so every banner pixel is a whole grid pixel. Boss bars are the
real in-game bar art at 1x (frame + fill at the json's fill_x/fill_y). Run from the repo root:
    python tools/branding_r1.py <out_dir>
"""
import math
import os
import random
import sys

from PIL import Image

sys.path.insert(0, "../_toolkit/logokit")
from bannerkit import *  # noqa: E402,F403

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "twilightreckoning")
MODELS = os.path.join(ROOT, "tools", "bossmodels")
BG = (28, 24, 38)
FIG = (61, 56, 78)

# twilight sky, darkest first: night indigo to the dusk mauve band, then the green glow at the treeline
SKY = [(14, 10, 24), (22, 15, 36), (32, 21, 50), (45, 28, 66), (62, 38, 84), (84, 50, 102), (108, 64, 116)]
DUSK = [(108, 64, 116), (92, 84, 110), (66, 102, 98), (78, 132, 104), (122, 170, 120)]
TREE = [(10, 9, 16), (16, 16, 24), (22, 26, 30), (30, 40, 38)]
INK = (16, 10, 22)
STAR = [(236, 226, 255), (178, 160, 220), (118, 100, 160)]
TITLE = [(250, 240, 255), (226, 212, 246), (198, 176, 232), (166, 138, 214), (132, 102, 186), (98, 72, 150)]
TITLE_G = [(240, 252, 228), (206, 236, 196), (164, 214, 160), (118, 184, 130), (80, 146, 108), (54, 108, 86)]
SHADOW = (8, 5, 14)

EYES = {  # boss eye colours, bright first, from the glow textures
    "dread": [(236, 214, 255), (186, 140, 255), (130, 84, 214)],
    "keeper": [(255, 236, 160), (255, 190, 64), (206, 116, 30)],
    "thorn": [(210, 255, 246), (110, 226, 214), (50, 160, 160)],
    "bog_brute": [(240, 255, 170), (196, 232, 82), (130, 170, 40)],
}


def boss_sprite(name, height, colours=24, crop=None, min_bits=4):
    """The boss's front view as a crisp sprite `height` px tall: background and scale figure dropped, box-shrunk,
    alpha cut at half, colours snapped to a small palette taken from the shrunk sprite itself."""
    im = Image.open(os.path.join(MODELS, name + "_out", "front.png")).convert("RGBA")
    px = im.load()
    W_, H_ = im.size
    near = lambda c, k, t: sum(abs(c[i] - k[i]) for i in range(3)) < t
    # background flooded in from the edges, the scale figure from its own flat colour; dark holes inside stay
    seeds = [(x, y) for x in range(W_) for y in (0, H_ - 1)] + [(x, y) for y in range(H_) for x in (0, W_ - 1)]
    seeds += [(x, y) for y in range(0, H_, 4) for x in range(0, W_, 4) if px[x, y][:3] == FIG]
    gone = set()
    st = [p for p in seeds if near(px[p], BG, 14) or near(px[p], FIG, 14)]
    gone.update(st)
    while st:
        x, y = st.pop()
        for n in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= n[0] < W_ and 0 <= n[1] < H_ and n not in gone and (near(px[n], BG, 14) or near(px[n], FIG, 14)):
                gone.add(n)
                st.append(n)
    for p in gone:
        px[p] = (0, 0, 0, 0)
    im = im.crop(crop or im.getbbox())
    w = max(1, round(im.width * height / im.height))
    # premultiplied box shrink so the dark background never bleeds into edge pixels
    rgb = Image.new("RGBA", im.size, (0, 0, 0, 0))
    rgb.alpha_composite(im)
    small = rgb.resize((w, height), Image.BOX)
    a = small.getchannel("A")
    q = small.convert("RGB").quantize(colors=colours, method=Image.Quantize.MEDIANCUT).convert("RGB")
    on = {(x, y) for y in range(height) for x in range(w) if a.getpixel((x, y)) > 110}
    keep = set()
    seen = set()
    for p in on:  # drop specks: connected bits smaller than min_bits pixels
        if p in seen:
            continue
        comp, st = [], [p]
        seen.add(p)
        while st:
            cx, cy = st.pop()
            comp.append((cx, cy))
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (1, -1), (-1, 1)):
                n = (cx + dx, cy + dy)
                if n in on and n not in seen:
                    seen.add(n)
                    st.append(n)
        ys = [q_[1] for q_ in comp]
        if len(comp) >= min_bits and max(ys) - min(ys) >= 2:
            keep.update(comp)
    out = Image.new("RGBA", (w, height), (0, 0, 0, 0))
    src = small.convert("RGB")
    for x, y in keep:
        o = src.getpixel((x, y))
        # glowing eyes and gems keep their own bright colour; the palette snap would dull them
        glow = max(o) - min(o) > 70 and max(o) > 140
        out.putpixel((x, y), (o if glow else q.getpixel((x, y))) + (255,))
    return out.crop(out.getbbox())


def bar(name):
    """The boss bar exactly as the game draws it at 1x: frame (first animation frame) with the full fill in place."""
    import json
    j = json.load(open(os.path.join(ASSETS, "boss_bars", name + ".json")))
    fr = Image.open(os.path.join(ASSETS, "textures", "gui", "boss_bar", name + "_frame.png")).convert("RGBA")
    fr = fr.crop((0, 0, j["width"], j["height"]))
    fi = Image.open(os.path.join(ASSETS, "textures", "gui", "boss_bar", name + "_fill.png")).convert("RGBA")
    fi = fi.crop((0, 0, 182, 5))
    fr.alpha_composite(fi, (j["fill_x"], j["fill_y"] + 1))  # the frame is drawn at y+1, the fill at y+1+fill_y
    return fr


def outline(cv, im, ox, oy, ink, shadow=None):
    stamp(cv, im, ox, oy, outline=ink, shadow=shadow)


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


def treeline(cv, base, seed, cols=TREE, x0=0, x1=None, tall=(8, 20), skip=None):
    """A dark canopy edge along the bottom: rounded crowns of twilight oaks, rim-lit by the dusk glow on top."""
    rnd = random.Random(seed)
    x1 = cv.w if x1 is None else x1
    top = [cv.h] * cv.w
    x = x0 - 6
    while x < x1 + 6:
        r = rnd.randint(4, 9)
        hgt = rnd.randint(*tall)
        if skip and skip[0] <= x <= skip[1]:
            hgt = max(3, hgt // 3)
        for dx in range(-r, r + 1):
            xx = x + dx
            if 0 <= xx < cv.w:
                yy = int(base - hgt + r - math.sqrt(max(0, r * r - dx * dx)) + rnd.choice((0, 0, 1)))
                top[xx] = min(top[xx], yy)
        x += rnd.randint(r, r + 5)
    for xx in range(cv.w):
        for y in range(top[xx], cv.h):
            d = y - top[xx]
            c = cols[2] if d == 0 else cols[1] if d < 3 and dither(xx, y, 0.6) else cols[0] if y > base else cols[1] if dither(xx, y, 0.25) else cols[0]
            if d == 0 and (xx % 7 == 3):
                c = cols[3]
            cv.put(xx, y, c)
    return top


def fireflies(cv, n, seed, region):
    rnd = random.Random(seed)
    x0, y0, x1, y1 = region
    for _ in range(n):
        x, y = rnd.randint(x0, x1), rnd.randint(y0, y1)
        cv.put(x, y, (240, 255, 170))
        if rnd.random() < 0.5:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                p = cv.get(x + dx, y + dy)
                if p:
                    cv.put(x + dx, y + dy, tuple((a + b) // 2 for a, b in zip(p[:3], (150, 190, 90))))


def moon(cv, cx, cy, r):
    """Pale lilac moon, lit top left, two soft craters, a dithered halo ring."""
    for y in range(cy - r - 3, cy + r + 4):
        for x in range(cx - r - 3, cx + r + 4):
            d = math.hypot(x - cx, y - cy)
            if d <= r:
                l = ((x - cx) * -0.6 + (y - cy) * -0.7) / r
                c = (238, 230, 248) if l > 0.35 else (214, 204, 236) if l > -0.15 else (184, 170, 220) if l > -0.6 else (150, 134, 196)
                if math.hypot(x - cx - r * 0.3, y - cy + r * 0.1) < r * 0.28 or math.hypot(x - cx + r * 0.25, y - cy - r * 0.4) < r * 0.18:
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


def title_mask(face, text, max_w, max_h, tracking=0, var=None):
    if var:
        return ttf_mask_var(face, text, variation=var, max_w=max_w, max_h=max_h, tracking=tracking)
    return ttf_mask(face, text, max_w=max_w, max_h=max_h, tracking=tracking)


# ------------------------------------------------------------------------------------------------------------- icons
def icon_dread_eye():
    """A: the Dread's eye, its real texels at 2x: the studded stone eye frame and the violet eye from its own texture,
    set in a wall of its own bricks, violet light spilling onto them."""
    tex = Image.open(os.path.join(ASSETS, "textures", "entity", "dread.png")).convert("RGBA")
    cv = Canvas(40, 40)
    wall = tex.crop((21, 0, 55, 17))
    for oy, ox in ((3, 3), (20, -6), (20, 28)):
        cv.im.alpha_composite(wall, (ox, oy)) if ox >= 0 else cv.im.alpha_composite(wall.crop((-ox, 0, 34, 17)), (0, oy))
    cv.im.alpha_composite(wall.crop((0, 0, 34, 3)), (3, 37))
    plate = tex.crop((147, 132, 165, 144))
    eye = tex.crop((69, 149, 79, 156))
    plate.alpha_composite(eye, (4, 3))
    plate = up(plate, 2)
    px = cv.im.load()
    # violet spill round the plate, the right half one step darker (key light top left)
    for y in range(40):
        for x in range(40):
            r, g, b_, a_ = px[x, y]
            d = math.hypot((x - 19.5) / 1.5, y - 19.5)
            t = max(0.0, 1 - d / 17)
            if dither(x, y, t * 1.4):
                r, g, b_ = min(255, r + 26), min(255, g + 8), min(255, b_ + 44)
            if x > 20 + (y % 2):
                r, g, b_ = int(r * 0.82), int(g * 0.8), int(b_ * 0.86)
            px[x, y] = (r, g, b_, 255)
    stamp(cv, plate, 2, 8, outline=INK, shadow=SHADOW)
    return border(cv.im, INK, (150, 110, 214), (66, 44, 104), (40, 28, 60))


def icon_keeper():
    """B: the Keeper's antlered stone head on a twilight sky over the hedge, amber eyes lit."""
    cv = Canvas(40, 40)
    twilight_sky(cv, 0, 40, horizon=36, glow=(20, 18, 18))
    stars(cv, 24, 6, STAR, SKY[:4], ymax=16)
    sp = boss_sprite("keeper", 70, min_bits=24)
    head = sp.crop((0, 0, sp.width, 35))
    head = head.crop(head.getbbox())
    treeline(cv, 40, 7, tall=(5, 10))
    stamp(cv, head, 20 - head.width // 2, 40 - head.height - 1, outline=INK, shadow=SHADOW)
    return border(cv.im, INK, (150, 200, 120), (40, 74, 52), (24, 40, 32))


def icon_forest_eyes():
    """C: a twilight forest at moonrise with four pairs of boss eyes glowing in the dark between the trees."""
    cv = Canvas(40, 40)
    twilight_sky(cv, 0, 40, horizon=30, glow=(26, 12, 16))
    stars(cv, 30, 3, STAR, [cv.get(x, y) for x in range(40) for y in range(14)], ymax=14)
    moon(cv, 27, 11, 6)
    # three layers of trees, back ones lighter
    treeline(cv, 30, 11, cols=[(30, 26, 44), (40, 36, 58), (60, 70, 82), (80, 96, 96)], tall=(6, 14))
    treeline(cv, 40, 5, tall=(10, 16))
    rnd = random.Random(2)
    for tx in (4, 13, 23, 35):  # trunks in front, rim-lit on the left
        w = rnd.randint(2, 3)
        for y in range(18, 40):
            for x in range(tx, tx + w):
                cv.put(x, y, TREE[2] if x == tx and dither(x, y, 0.5) else TREE[0])
    for (x, y, k) in ((7, 25, "dread"), (17, 31, "keeper"), (27, 27, "thorn"), (30, 35, "bog_brute")):
        c = EYES[k]
        for dx in (0, 4):
            cv.put(x + dx, y, c[0]); cv.put(x + dx + 1, y, c[1])
            cv.put(x + dx, y + 1, c[1]); cv.put(x + dx + 1, y + 1, c[2])
            cv.put(x + dx, y - 1, tuple((p + q) // 2 for p, q in zip(TREE[1], c[2])))
    return border(cv.im, INK, (166, 138, 214), (54, 108, 86), (32, 22, 48))


# ----------------------------------------------------------------------------------------------------------- banners
def banner_sky():
    """A: the title on a twilight sky over a dark treeline at moonrise, fireflies over the canopy."""
    cv = Canvas(256, 80)
    twilight_sky(cv, 0, 80, horizon=70, glow=(128, 64, 120))
    stars(cv, 170, 9, STAR, SKY[:5], ymax=46)
    moon(cv, 128, 12, 8)
    treeline(cv, 80, 21, cols=[(30, 26, 44), (40, 36, 58), (60, 70, 82), (84, 100, 100)], tall=(22, 32))
    treeline(cv, 80, 4, tall=(12, 22))
    fireflies(cv, 30, 5, (10, 60, 245, 78))
    m, w, h = title_mask("cinzel", "Twilight Reckoning", 226, 26)
    mask_title(cv, m, (256 - w) // 2, 52 - h, TITLE, INK, shadow=SHADOW)
    return cv.im


def banner_bar():
    """B: the title resting on the Dread's real boss bar, on a dark castle-stone glow."""
    cv = Canvas(256, 80)
    twilight_sky(cv, 0, 80, horizon=120, glow=(128, 52, 120))
    stars(cv, 90, 2, STAR, SKY[:4], ymax=40)
    b = bar("dread")
    bx, by = (256 - b.width) // 2, 80 - b.height - 2
    stamp(cv, b, bx, by, shadow=SHADOW)
    m, w, h = title_mask("pirata", "Twilight Reckoning", 220, 28)
    mask_title(cv, m, (256 - w) // 2, by - h + 6, TITLE, INK, shadow=SHADOW)
    return cv.im


def banner_lineup():
    """C: the four new bosses front-on along a twilight treeline, the title above them."""
    cv = Canvas(256, 80)
    twilight_sky(cv, 0, 80, horizon=72, glow=(128, 70, 140))
    stars(cv, 140, 13, STAR, SKY[:5], ymax=34)
    treeline(cv, 80, 33, cols=[(30, 26, 44), (40, 36, 58), (60, 70, 82), (84, 100, 100)], tall=(8, 16))
    m, w, h = title_mask("cinzel", "Twilight Reckoning", 226, 22)
    sprites = [("dread", 46), ("keeper", 42), ("thorn", 42), ("bog_brute", 32)]
    slots = [30, 80, 178, 224]
    order = ["dread", "keeper", "thorn", "bog_brute"]
    for (n, hgt), cx in zip(sprites, slots):
        sp = boss_sprite(n, hgt, min_bits=4 if n == "dread" else 24)
        stamp(cv, sp, cx - sp.width // 2, 78 - sp.height, outline=INK, shadow=SHADOW)
    # ground strip
    for x in range(256):
        for y in range(77, 80):
            cv.put(x, y, TREE[0] if y > 77 else TREE[2] if dither(x, y, 0.5) else TREE[1])
    mask_title(cv, m, (256 - w) // 2, 8, TITLE, INK, shadow=SHADOW)
    return cv.im


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "branding", "r1")
    os.makedirs(out, exist_ok=True)
    for key, fn in (("icon_a", icon_dread_eye), ("icon_b", icon_keeper), ("icon_c", icon_forest_eyes)):
        im = fn()
        im.save(os.path.join(out, key + "_1x.png"))
        up(im, 10).save(os.path.join(out, key + ".png"))
    for key, fn in (("banner_a", banner_sky), ("banner_b", banner_bar), ("banner_c", banner_lineup)):
        im = fn()
        im.save(os.path.join(out, key + "_1x.png"))
        up(im, 5).save(os.path.join(out, key + ".png"))
    print("written to", out)
