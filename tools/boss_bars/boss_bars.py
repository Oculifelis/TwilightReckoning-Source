"""Boss bar art for the eight reworked Twilight Forest bosses.

Per boss this writes <boss>_frame.png (the frame, FRAMES copies stacked top to bottom) and <boss>_fill.png (the
182 x 5 fill, FRAMES copies stacked), plus assets/twilightreckoning/boss_bars/<boss>.json, which the client reads.

Grain comes from Twilight Forest's own blocks (read from the jar in libs/) and from vanilla blocks (read from the
game jar under build/moddev/artifacts), so the stone, wood, metal and ice match what the player sees in the arena.

    python tools/boss_bars/boss_bars.py                 # writes into the mod's assets
    python tools/boss_bars/boss_bars.py --out DIR       # writes somewhere else
"""
import argparse
import glob
import io
import json
import math
import os
import zipfile

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "twilightreckoning")
OUT_DEFAULT = os.path.join(ASSETS, "textures", "gui", "boss_bar")
NS = "twilightreckoning"

FRAMES = 16
FRAME_MS = 110
FILL_W, FILL_H = 182, 5


# ---------------------------------------------------------------- kin textures

def _jar(pattern):
    hits = sorted(glob.glob(os.path.join(ROOT, pattern)))
    if not hits:
        raise SystemExit("missing " + pattern)
    return zipfile.ZipFile(hits[-1])


_JARS = {}
_KIN = {}


def kin_image(name):
    """'tf:towerwood' or 'mc:packed_ice' -> RGB float array of the block texture (first 16 x 16 frame)."""
    ns, path = name.split(":")
    if ns not in _JARS:
        _JARS[ns] = _jar("libs/twilightforest-*.jar" if ns == "tf" else "build/moddev/artifacts/minecraft-patched-*-merged.jar")
    full = "assets/%s/textures/block/%s.png" % ("twilightforest" if ns == "tf" else "minecraft", path)
    im = Image.open(io.BytesIO(_JARS[ns].read(full))).convert("RGB")
    return np.asarray(im, dtype=np.float64)[:16, :16]


def kin(name):
    """Grain field from a block texture: zero mean, unit spread, 16 x 16."""
    if name not in _KIN:
        im = kin_image(name)
        lum = im @ np.array([0.299, 0.587, 0.114])
        z = (lum - lum.mean()) / (lum.std() + 1e-6)
        _KIN[name] = np.clip(z, -2.2, 2.2)
    return _KIN[name]


def grain(name, h, w, ox=0, oy=0):
    k = kin(name)
    ys = (np.arange(h)[:, None] + oy) % 16
    xs = (np.arange(w)[None, :] + ox) % 16
    return k[ys, xs]


# ---------------------------------------------------------------- drawing helpers

def hexc(s):
    s = s.lstrip("#")
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)] + [255], dtype=np.int32)


def ramp(*cols):
    return np.stack([hexc(c) for c in cols])


def shift(m, dy, dx):
    """m moved by (dy, dx); what moves in from outside is False."""
    out = np.zeros_like(m)
    h, w = m.shape
    ys = slice(max(dy, 0), h + min(dy, 0))
    yd = slice(max(-dy, 0), h + min(-dy, 0))
    xs = slice(max(dx, 0), w + min(dx, 0))
    xd = slice(max(-dx, 0), w + min(-dx, 0))
    out[ys, xs] = m[yd, xd]
    return out


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = np.zeros((h, w, 4), dtype=np.int32)
        self.yy, self.xx = np.mgrid[0:h, 0:w]

    def rect(self, x0, y0, x1, y1):
        """Mask of the box x0 <= x < x1, y0 <= y < y1."""
        return (self.xx >= x0) & (self.xx < x1) & (self.yy >= y0) & (self.yy < y1)

    def paint(self, mask, rmp, t):
        n = len(rmp)
        t = np.broadcast_to(t, mask.shape)
        idx = np.clip(np.rint(t * (n - 1)).astype(int), 0, n - 1)
        self.px[mask] = rmp[idx[mask]]

    def solid(self, mask, col):
        self.px[mask] = col

    def put(self, x, y, col):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y, x] = col

    def shade(self, mask, rmp, base=0.5, g=None, amp=0.1, edge=0.2, extra=None):
        """Paint mask as a lit solid: light from the top left, a bevel on every edge, grain inside."""
        t = np.full(mask.shape, float(base))
        if g is not None:
            t = t + amp * g
        top = mask & ~shift(mask, 1, 0)
        bot = mask & ~shift(mask, -1, 0)
        lef = mask & ~shift(mask, 0, 1)
        rig = mask & ~shift(mask, 0, -1)
        t = t + edge * top + 0.6 * edge * lef - edge * bot - 0.6 * edge * rig
        if extra is not None:
            t = t + extra
        self.paint(mask, rmp, t)

    def outline(self, mask, dark, lit=None, diag=False):
        """Two-tone outline round mask: lit tone on the top and left, dark tone on the bottom and right."""
        lit = dark if lit is None else lit
        m = mask
        below, right = shift(m, -1, 0), shift(m, 0, -1)
        above, left = shift(m, 1, 0), shift(m, 0, 1)
        ring = (below | right | above | left) & ~m
        if diag:
            ring |= (shift(m, 1, 1) | shift(m, -1, -1) | shift(m, 1, -1) | shift(m, -1, 1)) & ~m
        litm = ring & (below | right) & ~(above | left)
        self.px[ring] = dark
        self.px[litm] = lit

    def image(self):
        return Image.fromarray(np.clip(self.px, 0, 255).astype(np.uint8), "RGBA")


def mirror(mask):
    return mask | mask[:, ::-1]


def stroke(cv, pts, width_fn):
    """Rasterise a polyline; returns mask, s (0 at start .. 1 at end) and side (-1 .. 1 across)."""
    mask = np.zeros((cv.h, cv.w), bool)
    s_f = np.zeros((cv.h, cv.w))
    side = np.zeros((cv.h, cv.w))
    pts = np.asarray(pts, float)
    seg = np.linalg.norm(np.diff(pts, axis=0), axis=1)
    total = seg.sum() + 1e-9
    acc = 0.0
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        d = b - a
        steps = max(2, int(seg[i] * 4))
        nrm = np.array([-d[1], d[0]]) / (np.linalg.norm(d) + 1e-9)
        for j in range(steps + 1):
            u = j / steps
            p = a + d * u
            s = (acc + seg[i] * u) / total
            w = width_fn(s)
            for o in np.linspace(-w / 2 + 0.25, w / 2 - 0.25, max(1, int(w * 2))):
                q = p + nrm * o
                x, y = int(math.floor(q[0])), int(math.floor(q[1]))
                if 0 <= x < cv.w and 0 <= y < cv.h:
                    if not mask[y, x] or s > s_f[y, x]:
                        s_f[y, x] = s
                        side[y, x] = o / max(w / 2, 0.5)
                    mask[y, x] = True
        acc += seg[i]
    return mask, s_f, side


def disc(cv, cx, cy, r):
    return (cv.xx - cx) ** 2 + (cv.yy - cy) ** 2 <= r * r


def track(cv, fx, fy, trough, lip):
    """The socket the fill sits in: a dark lip ring and the empty trough, shaded darker under its top edge."""
    ring = cv.rect(fx - 1, fy - 1, fx + FILL_W + 1, fy + FILL_H + 1)
    cv.solid(ring, lip)
    inner = cv.rect(fx, fy, fx + FILL_W, fy + FILL_H)
    t = 0.35 + 0.12 * (cv.yy - fy) / FILL_H
    t = t + 0.05 * ((cv.xx * 7 + cv.yy * 3) % 5 == 0)
    cv.paint(inner, trough, t)


def rails(cv, fx, fy, rt, rmp, kin_name, base=0.5, amp=0.12, x0=None, x1=None, seg=0, seg_off=0, edge=0.22):
    """Top and bottom rails of rt rows round the track, cut into seg-wide blocks when seg > 0."""
    x0 = fx - 3 if x0 is None else x0
    x1 = fx + FILL_W + 3 if x1 is None else x1
    top = cv.rect(x0, fy - 1 - rt, x1, fy - 1)
    bot = cv.rect(x0, fy + FILL_H + 1, x1, fy + FILL_H + 1 + rt)
    g = grain(kin_name, cv.h, cv.w)
    for m in (top, bot):
        cv.shade(m, rmp, base, g, amp, edge)
    if seg:
        joints = ((cv.xx - x0 - seg_off) % seg == 0) & (top | bot) & (cv.xx > x0 + 1) & (cv.xx < x1 - 2)
        cv.paint(joints, rmp, np.full(joints.shape, base - 0.32))
        lit = shift(joints, 0, 1) & (top | bot) & ~joints
        cv.paint(lit, rmp, np.full(joints.shape, base + 0.18))
    return top, bot


def write_strip(frames, path):
    w, h = frames[0].size
    out = Image.new("RGBA", (w, h * len(frames)))
    for i, f in enumerate(frames):
        out.paste(f, (0, i * h))
    out.save(path)


def rng_for(seed):
    return np.random.default_rng(seed)


# ---------------------------------------------------------------- palettes (dark to light; shadows cool, lights warm)

BONE = ramp("#3b3240", "#5b5260", "#82797c", "#aaa194", "#cdc4ab", "#e5dec4", "#f6f1dc")
GOLD = ramp("#3d2014", "#6c3a16", "#9e601a", "#cd8f1f", "#ebbb36", "#fadf76", "#fff5c2")
PURP = ramp("#13081f", "#250f3c", "#3c1662", "#59218c", "#7b30b6", "#9d4fd6", "#c483ee", "#ecc4fc")
NSTONE = ramp("#232b27", "#36423a", "#4f5c4c", "#687662", "#83917a", "#a0ab91", "#bec6ab")
NAGA = ramp("#0f2208", "#1c3a0c", "#2d5812", "#42761a", "#5c9618", "#7ab22a", "#a2d04c", "#d2e98c")
BELLY = ramp("#5a5a1c", "#8a8a2a", "#b4b23e", "#d6d460", "#eeec98")
MOSS = ramp("#1e3214", "#2f4c1a", "#486c24", "#64902e")
MAZE = ramp("#232b2a", "#35403c", "#4a574e", "#607060", "#788875", "#93a18c", "#b0bba6")
MRED = ramp("#2a0509", "#4c0a0f", "#741213", "#9e1a15", "#c42a1b", "#e14b2b", "#f47a4c", "#ffb07a")
SPOT = ramp("#a89890", "#d4c8be", "#f4eee6", "#fffaf2")
STEM = ramp("#6e625a", "#9c9086", "#c4b8aa", "#e0d6c6")
IRON = ramp("#22242c", "#393c48", "#565b68", "#7a808e", "#a0a6b2", "#c6cad2", "#eceef2")
WOOD = ramp("#2a180e", "#472a16", "#673f20", "#8a582c", "#ad783e")
HIDE = ramp("#060b15", "#0b1626", "#112138", "#182e47", "#1f3e58", "#2a566a", "#3b7480", "#5a9890")
SPINE = ramp("#25343a", "#495e60", "#7a908a", "#acbba8", "#d8dfc4", "#f3f1dc")
VENOM = ramp("#0b220f", "#163f18", "#226620", "#389628", "#68c438", "#b0e866", "#e4ffae")
FIRE = ramp("#2a0906", "#581308", "#8c250a", "#c2400e", "#e66814", "#f79826", "#fcc64a", "#fff08c")
KMETAL = ramp("#1a201c", "#2a342c", "#3f4c40", "#586856", "#75866c", "#96a888", "#bacca8", "#dee9ca")
SPECT = ramp("#09200f", "#113818", "#1d5a20", "#337e28", "#55a832", "#86c13a", "#b6e26c", "#eaffc4")
PVIOL = ramp("#120920", "#211238", "#321a52", "#47266f", "#603390", "#7f4db0")
TWOOD = ramp("#1c0e0c", "#311810", "#482414", "#62321a", "#7c4422", "#985a2c", "#b2723c")
CARM = ramp("#280204", "#4e0608", "#800a0c", "#b4100e", "#e4221a", "#ff5a44", "#ffa08a", "#ffe2d6")
TEAR = ramp("#3a4658", "#687c92", "#a2b4c6", "#d2dee9", "#f4f8fc")
ICE = ramp("#1b2b58", "#284486", "#3a60b2", "#5784d6", "#7ca4ee", "#a4c2fa", "#c8dbff", "#eef4ff")
FUR = ramp("#373f53", "#596176", "#80889b", "#a9afbe", "#cfd3dc", "#eaecf1", "#fbfbfd")
FROST = ramp("#0f2f49", "#194c6c", "#26708c", "#3894a8", "#5cbac2", "#8ad6da", "#b4f0f0", "#e8fffd")
CRYST = ramp("#151f48", "#213278", "#3352a4", "#4d7aca", "#73a2e4", "#a0c6f3", "#cee3fc", "#f4faff")


def mix(a, b, k):
    return np.rint(a * (1 - k) + b * k).astype(np.int32)


# ---------------------------------------------------------------- Twilight Lich
# Bone and gold scepter-work over the Lich Tower's stone. A purple gem sits in a gold cradle at each end, and the
# three golden shields the Lich hides behind circle the centre gem, front and back.

def lich(f):
    W, H, FX, FY = 230, 40, 24, 20
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    cx = (W - 1) / 2
    ph = 2 * math.pi * f / FRAMES

    def orbit(front):
        for k in range(3):
            a = ph + k * 2 * math.pi / 3
            if (math.sin(a) >= 0) != front:
                continue
            ox = round(cx + 17 * math.cos(a))
            oy = round(FY - 11 + 3 * math.sin(a))
            u = yy - oy
            m = (u >= -2) & (u <= 3) & (np.abs(xx - ox) <= np.where(u < 1, 2.5, 2.5 - (u - 0.5)))
            cv.shade(m, GOLD, 0.62 if front else 0.34, None, 0, 0.22, extra=-0.06 * (xx - ox))
            cv.outline(m, GOLD[0] if front else hexc("#2a1640"), GOLD[2] if front else PURP[2])
            if front:
                cv.put(ox, oy, PURP[5])

    # shields behind the crest
    orbit(False)

    # bone rails with vertebra joints, run into the scepters, gold bands on the outer edges
    L, R = 8, W - 8
    top, bot = rails(cv, FX, FY, 4, BONE, "mc:bone_block_side", base=0.62, amp=0.10, seg=8, seg_off=3, x0=L, x1=R)
    rim = cv.rect(L, FY - 6, R, FY - 5) | cv.rect(L, FY + FILL_H + 5, R, FY + FILL_H + 6)
    g = grain("mc:gold_block", H, W)
    cv.paint(rim, GOLD, 0.55 + 0.08 * g + 0.12 * (yy < FY))
    cv.solid(cv.rect(L, FY + FILL_H + 6, R, FY + FILL_H + 7), GOLD[1])
    cv.solid(cv.rect(L, FY - 7, R, FY - 6), GOLD[1])
    track(cv, FX, FY, PURP[:4], hexc("#0b0612"))

    # centre crest: a gold diamond mount with swept wings, holding the purple gem
    pulse = 0.5 + 0.5 * math.sin(ph * 2)
    gy = FY - 9
    mount = (np.abs(xx - cx) + np.abs(yy - gy) * 0.85 <= 6.2) & (yy <= FY - 6)
    wing = (yy >= FY - 9) & (yy <= FY - 6) & (np.abs(xx - cx) <= 15) &            (yy - (FY - 6) >= -3 + (np.abs(xx - cx) - 4) * 0.28) & (np.abs(xx - cx) >= 4)
    cv.shade(mount | wing, GOLD, 0.55, g, 0.08, 0.25, extra=-0.015 * (xx - cx))
    groove = wing & (yy == FY - 7) & (np.abs(xx - cx) % 3 == 0)
    cv.solid(groove, GOLD[2])
    cv.outline(mount | wing, hexc("#1c1018"), GOLD[3])
    gem = (np.abs(xx - cx) + np.abs(yy - gy) * 0.85 <= 3.8)
    cv.paint(gem, PURP, 0.6 + 0.14 * pulse - 0.09 * (yy - gy) - 0.06 * (xx - cx))
    cv.outline(gem, PURP[1])
    cv.put(int(cx) - 1, gy - 2, PURP[7])
    # pendant under the bottom rail
    pend = (np.abs(xx - cx) <= 2.6 - 0.45 * (yy - (FY + FILL_H + 7))) & (yy >= FY + FILL_H + 7) & (yy <= FY + FILL_H + 12)
    cv.shade(pend, GOLD, 0.55, None, 0, 0.25, extra=-0.04 * (xx - cx))
    cv.outline(pend, GOLD[0], GOLD[3])
    dot = (np.abs(xx - cx) <= 0.6) & (yy == FY + FILL_H + 9)
    cv.paint(dot, PURP, np.full(dot.shape, 0.55 + 0.25 * pulse))

    # scepter heads at both ends: bone shaft collar, gold forked cradle, purple gem
    for side in (0, 1):
        ex = 9.5 if side == 0 else W - 10.5
        shaft = (np.abs(xx - ex) <= 3.5) & (yy >= FY - 4) & (yy <= FY + FILL_H + 3)
        cv.shade(shaft, BONE, 0.55, grain("mc:bone_block_side", H, W, 3), 0.1, 0.25)
        cv.outline(shaft, BONE[0], BONE[3])
        band = shaft & ((yy == FY - 1) | (yy == FY + 4))
        cv.paint(band, GOLD, np.full(band.shape, 0.6))
        prong = ((np.abs(np.abs(xx - ex) - 4.5) <= 1.0) & (yy >= FY - 14) & (yy <= FY - 4)) | \
                ((np.abs(xx - ex) <= 5.5) & (yy >= FY - 5) & (yy <= FY - 4))
        prong &= ~((yy <= FY - 13) & (np.abs(xx - ex) < 4.5))
        cv.shade(prong, GOLD, 0.55, grain("mc:gold_block", H, W), 0.08, 0.25, extra=-0.03 * (xx - ex))
        gm = (np.abs(xx - ex) / 2.6 + np.abs(yy - (FY - 10)) / 4.6) <= 1
        cv.paint(gm, PURP, 0.6 + 0.14 * math.sin(ph + side * math.pi) - 0.08 * (yy - (FY - 10)) - 0.06 * (xx - ex))
        cv.outline(prong | gm | shaft, hexc("#1c1018"), GOLD[2])
        cv.put(int(ex) - 1, FY - 13, PURP[7])
        # bone foot under the shaft
        foot = (np.abs(xx - ex) <= 2.5 - 0.5 * (yy - (FY + FILL_H + 4))) & (yy >= FY + FILL_H + 4) & (yy <= FY + FILL_H + 7)
        cv.shade(foot, BONE, 0.5, None, 0, 0.2)
        cv.outline(foot, BONE[0], BONE[3])

    # shields in front
    orbit(True)
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#d9b8f0")


def lich_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    w1 = np.sin((xx + f * 2) * 2 * math.pi / 32 + yy * 0.8)
    w2 = np.sin((xx - f * 4) * 2 * math.pi / 64 - yy * 1.1)
    t = 0.56 - 0.07 * yy + 0.1 * w1 + 0.07 * w2 + 0.04 * grain("mc:amethyst_block", FILL_H, FILL_W, f)
    t = np.where(yy == 0, t + 0.12, t)
    spark = ((xx * 13 + yy * 7 + f * 11) % 47 == 0) & (yy > 0)
    cv.paint(np.ones((FILL_H, FILL_W), bool), PURP, t)
    cv.solid(spark, GOLD[5])
    return cv.image()


# ---------------------------------------------------------------- Naga
# A scaled body with no head coils behind a bar of the Naga Courtyard's carved stone; it slides along through the
# loop. Mossy stone posts close the ends.

def naga(f):
    W, H, FX, FY = 234, 38, 26, 16
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    P = 52.0
    sh = P * f / FRAMES
    cyb = FY + 2
    xs = np.arange(FX - 16, W - FX + 16, 0.5)
    cy = cyb + 11 * np.sin(2 * math.pi * (xs - sh) / P)
    mask = np.zeros((H, W), bool)
    side = np.full((H, W), 0.0)
    span = np.full((H, W), 0.0)
    for x, y in zip(xs, cy):
        d = min(x - (FX - 16), (W - FX + 16) - x)
        half = min(2.5, 0.6 + d * 0.16)        # tail tips taper at both ends
        for o in np.arange(-half, half + 0.01, 0.5):
            px, py = int(math.floor(x)), int(math.floor(y + o))
            if 0 <= px < W and 0 <= py < H:
                mask[py, px] = True
                side[py, px] = o / max(half, 0.5)
                span[py, px] = d
    g = grain("tf:nagastone_bare_mossy", H, W)
    scale = ((xx // 2 + yy // 2 + (xx // 4) % 2) % 2 == 0)
    t = 0.52 - 0.28 * side + 0.06 * g - 0.08 * scale
    cv.paint(mask, NAGA, t)
    belly = mask & (side > 0.45)
    cv.paint(belly, BELLY, 0.55 + 0.1 * g)
    ridge = mask & (side < -0.55) & ((xx + int(sh)) % 4 == 0)
    cv.paint(ridge, NAGA, np.full(ridge.shape, 0.92))
    cv.outline(mask, hexc("#0b1606"), NAGA[3])

    # stone rails with etched joints and a lit top lip
    rails(cv, FX, FY, 4, NSTONE, "tf:etched_nagastone_up", base=0.5, amp=0.14, seg=13, seg_off=6, x0=12, x1=W - 12)
    gro = cv.rect(12, FY - 3, W - 12, FY - 2) | cv.rect(12, FY + FILL_H + 2, W - 12, FY + FILL_H + 3)
    chev = gro & ((xx + yy) % 4 < 2)
    cv.paint(chev, NSTONE, np.full(chev.shape, 0.28))
    track(cv, FX, FY, NAGA[:4], hexc("#08120a"))

    # mossy posts at the ends
    for side_ in (0, 1):
        x0 = 4 if side_ == 0 else W - 4 - 16
        post = cv.rect(x0 + 2, FY - 9, x0 + 14, FY + FILL_H + 10)
        cap = cv.rect(x0, FY - 11, x0 + 16, FY - 8) | cv.rect(x0, FY + FILL_H + 9, x0 + 16, FY + FILL_H + 12)
        cv.shade(post, NSTONE, 0.5, grain("tf:nagastone_pillar_side", H, W, x0), 0.18, 0.22)
        cv.shade(cap, NSTONE, 0.6, grain("tf:nagastone_pillar_end", H, W, x0), 0.14, 0.24)
        flute = post & ((xx - x0) % 4 == 0)
        cv.paint(flute, NSTONE, np.full(flute.shape, 0.24))
        cv.outline(post | cap, hexc("#141a16"), NSTONE[4])
        moss = cap & (yy == FY - 11) & ((xx * 5 + 3) % 7 < 4)
        moss |= post & (yy <= FY - 7) & ((xx * 3) % 5 == 0)
        cv.paint(moss, MOSS, 0.5 + 0.3 * ((xx % 3) == 0))
        gem = cv.rect(x0 + 6, FY + 1, x0 + 10, FY + 4)
        cv.paint(gem, NAGA, 0.6 + 0.2 * math.sin(2 * math.pi * f / FRAMES + side_ * math.pi) - 0.1 * (yy - FY))
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#cfe39a")


def naga_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    sx = xx + f // 2
    scale = ((sx // 3 + yy // 2 + (sx // 6) % 2) % 2 == 0)
    t = 0.58 - 0.08 * yy - 0.08 * scale + 0.05 * grain("tf:nagastone_bare_mossy", FILL_H, FILL_W, f // 2)
    sheen = np.exp(-(((xx - (f * 182 / FRAMES)) % 182 - 20) / 10.0) ** 2)
    t = t + 0.18 * sheen * (yy < 3)
    cv.paint(np.ones((FILL_H, FILL_W), bool), NAGA, np.where(yy == 0, t + 0.12, t))
    belly = (yy == FILL_H - 1)
    cv.paint(belly, BELLY, 0.45 + 0.1 * scale)
    return cv.image()


# ---------------------------------------------------------------- Minoshroom
# Labyrinth stone with a carved maze path that a red glow runs through. A red mushroom cap sits on top and sheds
# spores; the Minoshroom's axe blades close the ends.

def minoshroom(f):
    W, H, FX, FY = 238, 40, 28, 20
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    cx = (W - 1) / 2
    top, bot = rails(cv, FX, FY, 4, MAZE, "tf:mazestone_brick", base=0.55, amp=0.12, seg=0, x0=12, x1=W - 12)
    # maze groove: a path that runs along each rail and turns up and down
    path = np.zeros((H, W), bool)
    for r0, sgn in ((FY - 3, 1), (FY + FILL_H + 2, -1)):
        path |= (yy == r0) & ((xx - FX) % 12 < 9)
        path |= (yy == r0 - sgn) & ((xx - FX) % 12 >= 8)
        path |= (yy == r0 - sgn) & ((xx - FX) % 12 == 0)
    path &= (top | bot) & (xx > FX) & (xx < FX + FILL_W)
    cv.paint(path, MAZE, np.full(path.shape, 0.18))
    lit_below = shift(path, 1, 0) & (top | bot) & ~path
    cv.paint(lit_below, MAZE, np.full(path.shape, 0.75))
    run = (xx - FX - f * 12) % 96
    glow = path & ((run < 5) | (((FX + FILL_W - xx) - f * 12) % 96 < 5))
    cv.paint(glow, MRED, 0.7 + 0.04 * (xx % 2))
    track(cv, FX, FY, MRED[:4], hexc("#14080a"))

    # axe blades at the ends, edge facing out, on a wooden haft
    for side in (0, 1):
        ex = 11 if side == 0 else W - 12
        out = -1 if side == 0 else 1
        haft = (np.abs(xx - ex) <= 1) & (yy >= 2) & (yy <= H - 3)
        cv.shade(haft, WOOD, 0.55, grain("tf:twilight_oak_log", H, W), 0.15, 0.2)
        cv.outline(haft, hexc("#1a0e08"), WOOD[3])
        r = (yy - (FY + 2)) / 15.0
        edge = ex + out * (7.5 - 2.5 * r * r)
        blade = (out * (xx - ex) >= 1) & (out * (xx - edge) <= 0) & (np.abs(yy - (FY + 2)) <= 14 - np.abs(out * (xx - ex)) * 0.6)
        g = grain("mc:iron_block", H, W, ex)
        tb = 0.42 + 0.3 * np.clip(out * (xx - ex) / 7.5, 0, 1) - 0.12 * r + 0.05 * g
        cv.paint(blade, IRON, tb)
        bevel_edge = blade & ~shift(blade, 0, -out)
        cv.paint(bevel_edge, IRON, np.full(blade.shape, 0.95) - 0.12 * (r > 0.3))
        cv.outline(blade | haft, hexc("#14151c"), IRON[4])
        collar = (np.abs(xx - ex) <= 2) & ((np.abs(yy - (FY - 2)) <= 0) | (np.abs(yy - (FY + 7)) <= 0))
        cv.paint(collar, IRON, np.full(collar.shape, 0.55))
        # glint runs down the edge
        gy = int(FY + 2 - 12 + (f * 24 / FRAMES) % 28)
        for dy in (0, 1):
            ys = gy + dy
            if 0 <= ys < H:
                xe = int(round(ex + out * (7.5 - 2.5 * ((ys - (FY + 2)) / 15.0) ** 2)))
                if blade[ys, min(max(xe - (1 if out > 0 else -1) * 0, 0), W - 1)]:
                    cv.put(xe, ys, IRON[6])
    # rail ends meet the hafts with an iron cap
    for side in (0, 1):
        x0 = FX - 6 if side == 0 else FX + FILL_W + 2
        cap = cv.rect(x0, FY - 6, x0 + 4, FY + FILL_H + 6)
        cv.shade(cap, IRON, 0.5, grain("mc:iron_block", H, W), 0.1, 0.25)
        cv.outline(cap, hexc("#14151c"), IRON[4])

    # mushroom cap on top, with a little cluster under the bar
    stem = (np.abs(xx - cx) <= 3) & (yy >= FY - 6) & (yy <= FY - 4)
    cv.shade(stem, STEM, 0.55, None, 0, 0.2)
    cv.outline(stem, hexc("#2e2622"), STEM[2])
    cap = ((xx - cx) ** 2 / 132.0 + (yy - (FY - 6)) ** 2 / 49.0 <= 1) & (yy <= FY - 6)
    cv.shade(cap, MRED, 0.6, grain("mc:red_mushroom_block", H, W), 0.12, 0.2, extra=-0.025 * (xx - cx) - 0.03 * (yy - (FY - 10)))
    for sx, sy, r in ((cx - 5, FY - 9, 1.2), (cx + 3, FY - 10, 1.0), (cx + 6, FY - 7, 1.0), (cx - 1, FY - 7, 0.8), (cx - 8, FY - 6, 0.7)):
        sp = disc(cv, sx, sy, r + 0.3) & cap
        cv.paint(sp, SPOT, 0.7 - 0.2 * (xx > sx))
    gills = (yy == FY - 6) & (np.abs(xx - cx) <= 10)
    cv.paint(gills, STEM, 0.3 + 0.2 * (xx % 2))
    cv.outline(cap, hexc("#260408"), MRED[5])
    # spores drift up from the cap
    rng = rng_for(7)
    for k in range(7):
        x0 = cx + rng.uniform(-9, 9)
        t0 = rng.uniform(0, 1)
        s = ((f / FRAMES) + t0) % 1.0
        y = FY - 11 - s * 9
        x = x0 + 1.5 * math.sin(s * 6 + k)
        if s < 0.9 and 0 <= int(y) < H:
            cv.put(int(round(x)), int(y), SPOT[1] if s > 0.5 else SPOT[3])
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#f0b4a0")


def minoshroom_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    g = grain("mc:red_mushroom_block", FILL_H, FILL_W, -f)
    t = 0.6 - 0.08 * yy + 0.06 * g + 0.08 * np.sin((xx + f * 3) * 2 * math.pi / 24)
    cv.paint(np.ones((FILL_H, FILL_W), bool), MRED, np.where(yy == 0, t + 0.12, t))
    flecks = ((xx * 5 + yy * 11 - f * 3) % 37 == 0) & (yy > 0)
    cv.solid(flecks, SPOT[1])
    return cv.image()


# ---------------------------------------------------------------- Hydra
# The Hydra's dark scaled hide with a row of pale spines along the top, burning mortar orbs at both ends and venom
# dripping from the underside.

def hydra(f):
    W, H, FX, FY = 242, 42, 30, 20
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    cx = (W - 1) / 2
    ph = 2 * math.pi * f / FRAMES

    # spines first so the rail covers their roots
    spines = np.zeros((H, W), bool)
    st = np.zeros((H, W))
    for x0 in np.arange(cx - 8 * 12, cx + 0.1, 8):
        d = (cx - x0) / (8 * 12 + 1)
        hgt = 3 + 8 * (1 - d) ** 1.6 + (2 if int(round((cx - x0) / 8)) % 2 == 0 else 0)
        lean = -0.35 * d
        m = np.zeros((H, W), bool)
        for k in range(int(hgt * 2) + 1):
            s = k / (hgt * 2)
            y = FY - 5 - s * hgt
            xc = x0 + lean * s * hgt
            hw = 2.2 * (1 - s) + 0.2
            m |= (np.abs(xx - xc) <= hw) & (np.abs(yy - y) <= 0.5)
        m = mirror(m)
        spines |= m
        st = np.maximum(st, np.where(m, 1 - np.clip((yy - (FY - 5 - hgt)) / hgt, 0, 1), 0))
    tsp = 0.3 + 0.6 * st - 0.05 * (xx > cx) + 0.05 * grain("mc:bone_block_side", H, W)
    cv.paint(spines, SPINE, tsp)
    cv.outline(spines, hexc("#0a141a"), SPINE[2])

    # hide rails: scales in rows
    top, bot = rails(cv, FX, FY, 4, HIDE, "mc:deepslate_tiles", base=0.42, amp=0.1, seg=0, x0=16, x1=W - 16)
    sc = (top | bot) & (((xx + (yy % 2) * 2) % 4) == 0)
    cv.paint(sc, HIDE, np.full(sc.shape, 0.2))
    tip = (top | bot) & (((xx + (yy % 2) * 2) % 4) == 2) & (yy % 2 == 0)
    cv.paint(tip, HIDE, np.full(sc.shape, 0.72))
    track(cv, FX, FY, FIRE[:4], hexc("#0d0604"))

    # venom drips under the bottom rail
    for i, x0 in enumerate(range(FX + 9, FX + FILL_W - 4, 19)):
        s = ((f / FRAMES) + i * 0.37) % 1.0
        yb = FY + FILL_H + 5
        if s < 0.55:
            ln = 1 + int(s / 0.55 * 3)
            drop = (xx == x0) & (yy >= yb) & (yy < yb + ln)
            drop |= (np.abs(xx - x0) <= 1) & (yy == yb + ln - 1) & (ln >= 3)
        else:
            u = (s - 0.55) / 0.45
            y = yb + 3 + u * 7
            drop = ((xx == x0) & (np.abs(yy - y) <= 1)) | ((np.abs(xx - x0) <= 1) & (np.abs(yy - (y + 1)) <= 0.5))
            drop |= (xx == x0) & (yy == yb)
        drop &= yy < H
        cv.paint(drop, VENOM, 0.55 + 0.25 * (yy % 2) + 0.15 * (xx < x0))
        if drop.any():
            ys, xs_ = np.nonzero(drop)
            cv.put(int(xs_.min()), int(ys.max()) - 1, VENOM[6])

    # mortar orbs at both ends: hide claws hold a burning ball
    for side in (0, 1):
        ex = 13.5 if side == 0 else W - 14.5
        ey = FY + 2
        claw = np.zeros((H, W), bool)
        for a in (-0.9, 0.0, 0.9):
            for k in range(14):
                s = k / 13
                ang = a + (math.pi if side == 0 else 0) * 0 + (1 if side == 0 else -1) * 0
                px = ex + (1 if side == 0 else -1) * (8 - 2 * s) * math.cos(a * (1 - 0.4 * s)) * (1 if side else -1) * -1
                py = ey + 9 * math.sin(a) * (1 - 0.3 * s) - 2 * s * (1 if a == 0 else 0)
                claw |= (np.abs(xx - px) <= 0.9) & (np.abs(yy - py) <= 0.9)
        ball = disc(cv, ex, ey, 6.2)
        flick = 0.5 + 0.5 * math.sin(ph * 2 + side)
        d = np.sqrt((xx - ex + 1.5) ** 2 + (yy - ey + 1.5) ** 2) / 7.5
        cv.paint(ball, FIRE, 0.98 - 0.75 * d + 0.08 * flick + 0.06 * grain("mc:magma", H, W, f))
        cv.outline(ball, hexc("#2a0906"), FIRE[4])
        # licks rising off the ball
        for j, lx in enumerate((-3, 0, 3)):
            hh = 4 + 3 * (0.5 + 0.5 * math.sin(ph * 2 + j * 2.1 + side))
            lick = (np.abs(xx - (ex + lx + 0.8 * math.sin(ph + j))) <= 1.2 * (1 - (ey - 5 - yy) / hh)) & (yy <= ey - 5) & (yy >= ey - 5 - hh)
            cv.paint(lick, FIRE, 0.6 + 0.3 * ((ey - 5 - yy) < 2))
        cv.paint(claw & ~ball, HIDE, 0.5 + 0.1 * (yy < ey))
        # rail collar where the hide meets the orb
        x0 = FX - 6 if side == 0 else FX + FILL_W + 3
        col = cv.rect(x0, FY - 6, x0 + 3, FY + FILL_H + 6)
        cv.shade(col, HIDE, 0.5, None, 0, 0.25)
        cv.outline(col, hexc("#03060c"), HIDE[5])
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#f8d8a0")


def hydra_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    w1 = np.sin((xx + f * 3) * 2 * math.pi / 22 + yy * 1.2)
    w2 = np.sin((xx - f * 2) * 2 * math.pi / 13 - yy * 0.7)
    t = 0.66 - 0.1 * yy + 0.1 * w1 + 0.06 * w2 + 0.05 * grain("mc:magma", FILL_H, FILL_W, f * 2)
    cv.paint(np.ones((FILL_H, FILL_W), bool), FIRE, np.where(yy == 0, t + 0.12, t))
    return cv.image()


# ---------------------------------------------------------------- Knight Phantom
# Riveted knightmetal plates over a torn violet cloak. Six green spirit flames, one per phantom knight, burn over
# the centre, and kite shields with a ghost-light gem close the ends.

def knight_phantom(f):
    W, H, FX, FY = 238, 42, 28, 20
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    cx = (W - 1) / 2
    ph = 2 * math.pi * f / FRAMES

    # torn cloak hanging behind the bottom rail, its hem swaying
    y0 = FY + FILL_H + 4
    xi = xx - FX
    hem = 4 + 2.2 * np.sin(xi * 0.21 + ph) + 1.4 * np.sin(xi * 0.53 - ph * 2 + 1.3) + 2.0 * ((xi * 7) % 11 < 2)
    cloth = (yy >= y0) & (yy < y0 + hem) & (xx >= FX + 2) & (xx < FX + FILL_W - 2)
    fold = np.sin(xi * 0.6 + 0.6 * np.sin(ph)) 
    cv.paint(cloth, PVIOL, 0.55 + 0.22 * fold - 0.09 * (yy - y0))
    cv.outline(cloth, hexc("#08040e"), PVIOL[3])
    rip = cloth & (((xi * 13) % 29) == 0) & (yy > y0 + 1)
    cv.solid(rip, PVIOL[0])

    top, bot = rails(cv, FX, FY, 4, KMETAL, "tf:knightmetal_block", base=0.55, amp=0.08, seg=14, seg_off=7, x0=14, x1=W - 14)
    # rivets at each plate joint
    for x in range(FX - 3 + 7 + 3, FX + FILL_W + 3, 14):
        for y in (FY - 4, FY + FILL_H + 3):
            cv.put(x - 1, y, KMETAL[7])
            cv.put(x, y, KMETAL[5])
            cv.put(x, y + 1, KMETAL[2])
            cv.put(x - 1, y + 1, KMETAL[4])
    track(cv, FX, FY, SPECT[:4], hexc("#05100a"))

    # six spirit flames on a knightmetal ledge over the centre
    ledge = cv.rect(int(cx) - 22, FY - 7, int(cx) + 24, FY - 5)
    cv.shade(ledge, KMETAL, 0.55, grain("tf:knightmetal_block", H, W), 0.08, 0.25)
    cv.outline(ledge, hexc("#0e130f"), KMETAL[5])
    for i in range(6):
        fxc = cx - 17.5 + i * 7
        hh = 6 + 1.6 * math.sin(ph * 2 + i * 1.7) + (1 if i in (2, 3) else 0)
        sway = 0.8 * math.sin(ph + i)
        u = (FY - 8 - yy) / hh
        fl = (u >= 0) & (u <= 1) & (np.abs(xx - (fxc + sway * u * u)) <= 2.4 * (1 - u) ** 0.7 * (0.7 + 0.6 * u * (1 - u) * 4 / 4))
        core = fl & (u < 0.55) & (np.abs(xx - (fxc + sway * u * u)) <= 0.9)
        cv.paint(fl, SPECT, 0.5 + 0.35 * (1 - u))
        cv.solid(core, SPECT[7])
        cv.outline(fl, hexc("#0a2010"))
        cup = (np.abs(xx - fxc) <= 2) & (yy == FY - 8)
        cv.paint(cup, KMETAL, np.full(cup.shape, 0.75))

    # kite shields at the ends
    for side in (0, 1):
        ex = 12.5 if side == 0 else W - 13.5
        r = (yy - (FY - 8)) / 22.0
        hw = np.where(r < 0.35, 9.0, 9.0 * (1 - (r - 0.35) / 0.65) ** 0.8)
        sh = (yy >= FY - 8) & (r <= 1) & (np.abs(xx - ex) <= hw)
        trim = sh & ~(shift(sh, 1, 1) & shift(sh, -1, -1) & shift(sh, 1, -1) & shift(sh, -1, 1) & shift(sh, 2, 0))
        cv.shade(sh, KMETAL, 0.5, grain("tf:knightmetal_block", H, W, 5), 0.08, 0.1, extra=-0.03 * (xx - ex) - 0.18 * r)
        cv.paint(trim, GOLD, 0.62 - 0.25 * r - 0.03 * (xx - ex))
        boss_ = (np.abs(xx - ex) + np.abs(yy - (FY + 2)) <= 3)
        cv.paint(boss_, SPECT, 0.55 + 0.25 * (0.5 + 0.5 * math.sin(ph * 2 + side * 1.3)) - 0.08 * (yy - (FY + 2)))
        cv.outline(boss_, GOLD[1], GOLD[4])
        cv.outline(sh, hexc("#120d08"), GOLD[2])
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#d6f0b0")


def knight_phantom_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    w1 = np.sin((xx - f * 2) * 2 * math.pi / 36 + yy * 0.9)
    wisp = np.sin((xx + f * 4) * 2 * math.pi / 18 - yy * 1.4)
    t = 0.56 - 0.08 * yy + 0.08 * w1 + 0.03 * grain("tf:knightmetal_block", FILL_H, FILL_W, f)
    t = t + 0.18 * (wisp > 0.85)
    cv.paint(np.ones((FILL_H, FILL_W), bool), SPECT, np.where(yy == 0, t + 0.12, t))
    return cv.image()


# ---------------------------------------------------------------- Ur-Ghast
# Dark Tower wood with battlements along the top, carminite set into the rails and big carminite clusters at the
# ends. The Ur-Ghast's tears gather under the bar and fall.

def ur_ghast(f):
    W, H, FX, FY = 238, 44, 28, 17
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    ph = 2 * math.pi * f / FRAMES

    # battlements on the top rail
    merl = (yy >= FY - 9) & (yy < FY - 5) & ((xx - FX) % 12 < 6) & (xx >= FX - 3) & (xx < FX + FILL_W + 3)
    cv.shade(merl, TWOOD, 0.45, grain("tf:towerwood", H, W), 0.15, 0.25)
    cv.outline(merl, hexc("#0e0606"), TWOOD[4])
    top, bot = rails(cv, FX, FY, 4, TWOOD, "tf:towerwood", base=0.5, amp=0.16, seg=24, seg_off=12, x0=14, x1=W - 14)
    # carminite studs in the rails
    for i, x in enumerate(range(FX + 11, FX + FILL_W - 4, 24)):
        pulse = 0.5 + 0.5 * math.sin(ph * 2 - i * 0.6)
        for y in (FY - 4, FY + FILL_H + 2):
            st = cv.rect(x, y, x + 3, y + 2)
            cv.paint(st, CARM, 0.55 + 0.25 * pulse - 0.12 * (yy - y) - 0.05 * (xx - x))
            cv.put(x, y, CARM[7] if pulse > 0.6 else CARM[6])
    track(cv, FX, FY, CARM[:4], hexc("#120405"))

    # tears gather under the bottom rail and fall
    for i, x0 in enumerate(range(FX + 6, FX + FILL_W - 2, 15)):
        s = ((f / FRAMES) * 1.0 + (i * 0.43) % 1.0) % 1.0
        yb = FY + FILL_H + 5
        if s < 0.45:
            r = s / 0.45
            m = (xx == x0) & (yy >= yb) & (yy <= yb + int(r * 2))
            if r > 0.6:
                m |= (np.abs(xx - x0) <= 1) & (yy == yb + 2)
        else:
            u = (s - 0.45) / 0.55
            y = int(yb + 2 + u * u * 9)
            m = ((xx == x0) & (yy == y)) | ((np.abs(xx - x0) <= 1) & (yy >= y + 1) & (yy <= y + 2)) | ((xx == x0) & (yy == y + 3))
        m &= yy < H
        cv.paint(m, TEAR, 0.6 + 0.15 * (xx < x0) - 0.15 * (xx > x0))
        if m.any():
            ys, xs_ = np.nonzero(m)
            cv.put(int(xs_.min()), int(ys.max()), TEAR[4])

    # carminite clusters at both ends
    for side in (0, 1):
        ex = 12 if side == 0 else W - 13
        sg = 1 if side == 0 else -1
        cl = np.zeros((H, W), bool)
        tt = np.zeros((H, W))
        for (dx, h, w, lean) in ((0, 14, 3.0, 0.0), (-4 * sg, 9, 2.4, -0.35 * sg), (4 * sg, 10, 2.4, 0.3 * sg), (-1 * sg, 7, 2.0, 0.0)):
            for k in range(h * 2 + 1):
                s = k / (h * 2)
                y = FY + 8 - s * h
                xc = ex + dx + lean * s * h
                hw = w * (1 - s ** 2) + 0.3
                m = (np.abs(xx - xc) <= hw) & (np.abs(yy - y) <= 0.5)
                cl |= m
                tt = np.where(m, np.maximum(tt, s), tt)
        # downward shards
        for (dx, h) in ((0, 7), (3 * sg, 5)):
            for k in range(h * 2 + 1):
                s = k / (h * 2)
                y = FY + 8 + s * h
                m = (np.abs(xx - (ex + dx)) <= 2.0 * (1 - s) + 0.3) & (np.abs(yy - y) <= 0.5)
                cl |= m
                tt = np.where(m, np.maximum(tt, s * 0.6), tt)
        pulse = 0.5 + 0.5 * math.sin(ph * 2 + side * math.pi)
        facet = (xx - ex) > 0
        cv.paint(cl, CARM, 0.38 + 0.38 * tt + 0.12 * pulse - 0.12 * facet + 0.04 * grain("tf:carminite_block", H, W))
        cv.outline(cl, hexc("#1a0204"), CARM[4])
        base = cv.rect(ex - 6, FY + 6, ex + 7, FY + 9)
        cv.shade(base, TWOOD, 0.5, grain("tf:towerwood", H, W), 0.15, 0.25)
        cv.outline(base, hexc("#0e0606"), TWOOD[4])
        cv.put(ex - 1, FY - 4, CARM[7])
        x0 = FX - 6 if side == 0 else FX + FILL_W + 3
        col = cv.rect(x0, FY - 6, x0 + 3, FY + FILL_H + 6)
        cv.shade(col, TWOOD, 0.45, grain("tf:towerwood", H, W), 0.15, 0.25)
        cv.outline(col, hexc("#0e0606"), TWOOD[4])
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#f2c4bc")


def ur_ghast_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    g = grain("tf:carminite_block", FILL_H, FILL_W, 0)
    facet = ((xx // 6 + yy // 3) % 2) * 0.08
    sweep = np.exp(-((((xx - f * 182 / FRAMES) % 182) - 30) / 9.0) ** 2)
    t = 0.56 - 0.08 * yy + 0.06 * g + facet + 0.22 * sweep
    cv.paint(np.ones((FILL_H, FILL_W), bool), CARM, np.where(yy == 0, t + 0.12, t))
    return cv.image()


# ---------------------------------------------------------------- Alpha Yeti
# Packed ice from the Yeti Lair under a mane of white fur, icicles hanging off the bottom with a glint running down
# them, and snow drifting past.

def alpha_yeti(f):
    W, H, FX, FY = 234, 42, 26, 19
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    ph = 2 * math.pi * f / FRAMES

    top, bot = rails(cv, FX, FY, 3, ICE, "mc:packed_ice", base=0.55, amp=0.14, seg=0, x0=FX - 4, x1=FX + FILL_W + 4)
    track(cv, FX, FY, FROST[:4], hexc("#081420"))

    # icicles
    rng = rng_for(3)
    for i, x0 in enumerate(range(FX - 1, FX + FILL_W + 2, 5)):
        ln = int(rng.integers(2, 9))
        if i % 3 == 1:
            ln = max(ln, 6)
        y0 = FY + FILL_H + 4
        ic = (yy >= y0) & (yy < y0 + ln) & (np.abs(xx - (x0 + 0.5)) <= 1.4 * (1 - (yy - y0) / ln) + 0.1)
        cv.paint(ic, ICE, 0.62 - 0.25 * ((yy - y0) / ln) + 0.15 * (xx <= x0))
        gy = y0 + int((f + i * 5) % FRAMES * ln / FRAMES)
        if ic[min(gy, H - 1), x0]:
            cv.put(x0, gy, ICE[7])
    icic = np.zeros((H, W), bool)

    # fur mane along the top: strands curling forward, swaying
    for i, x0 in enumerate(np.arange(FX - 6, FX + FILL_W + 6, 2)):
        hgt = 4 + (i * 37 % 7) * 0.7
        lean = 0.6 + 0.25 * math.sin(ph + i * 0.45)
        for k in range(int(hgt * 2) + 1):
            s = k / (hgt * 2)
            y = FY - 3 - s * hgt
            x = x0 + lean * s * s * 3
            m = (np.abs(xx - x) <= 1.0 - 0.5 * s) & (np.abs(yy - y) <= 0.5)
            cv.paint(m, FUR, np.full(m.shape, 0.35 + 0.55 * s + 0.06 * ((i % 3) - 1)))
    # fur hanging over the top rail's edge
    drape = (yy >= FY - 4) & (yy <= FY - 3 + ((xx * 7) % 5 > 2)) & (xx >= FX - 5) & (xx < FX + FILL_W + 5)
    cv.paint(drape, FUR, 0.45 + 0.1 * ((xx * 3) % 4 == 0))

    # fur clumps at both ends, each holding a chunk of blue ice
    for side in (0, 1):
        ex = 12 if side == 0 else W - 13
        clump = np.zeros((H, W), bool)
        for (dx, dy, r) in ((0, 0, 8.5), (-3, -6, 5.5), (3, -5, 5.5), (-2, 7, 6.0), (3, 6, 5.5)):
            clump |= disc(cv, ex + dx, FY + 2 + dy, r)
        tufty = clump & ~(((xx * 5 + yy * 3) % 11 == 0) & ~shift(clump, 1, 0))
        g = grain("mc:white_wool", H, W)
        strands = ((xx + yy // 2) % 3 == 0)
        d = np.sqrt((xx - ex + 3) ** 2 + (yy - FY + 4) ** 2) / 14
        cv.paint(tufty, FUR, 0.92 - 0.6 * d + 0.06 * g - 0.08 * strands)
        cv.outline(tufty, hexc("#262c3e"), FUR[4])
        chunk = (np.abs(xx - ex) + np.abs(yy - (FY + 2)) * 0.8 <= 4.2)
        cv.paint(chunk, ICE, 0.55 + 0.12 * (0.5 + 0.5 * math.sin(ph * 2 + side)) - 0.08 * (yy - FY - 2) - 0.06 * (xx - ex))
        cv.outline(chunk, ICE[1], ICE[6])
        cv.put(ex - 1, FY - 1, ICE[7])

    # snow drifting down past the bar
    for k in range(10):
        x0 = (k * 53 + 17) % (W - 8) + 4
        s = ((f / FRAMES) + k * 0.29) % 1.0
        y = int(s * (H + 2)) - 1
        x = int(round(x0 + 2 * math.sin(s * 5 + k)))
        if 0 <= y < H and 0 <= x < W and cv.px[y, x, 3] == 0:
            cv.put(x, y, FUR[6] if k % 2 else FUR[5])
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#e8fbff")


def alpha_yeti_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    g = grain("mc:packed_ice", FILL_H, FILL_W, f // 2)
    crack = ((xx * 3 + yy * 5) % 23 == 0) | ((xx - yy * 2) % 31 == 0)
    sweep = np.exp(-((((xx - f * 182 / FRAMES) % 182) - 20) / 12.0) ** 2)
    t = 0.6 - 0.07 * yy + 0.07 * g + 0.16 * sweep - 0.14 * crack
    cv.paint(np.ones((FILL_H, FILL_W), bool), FROST, np.where(yy == 0, t + 0.12, t))
    return cv.image()


# ---------------------------------------------------------------- Snow Queen
# Clear crystal from the Aurora Palace with the aurora's light passing through it, a crown of ice spires over the
# centre, snowflake medallions at the ends and crystal pendants below.

AUR = [hexc(c) for c in ("#3ce0c8", "#6cf08c", "#8ad0ff", "#a678f2", "#e07ad8")]


def aurora_col(u):
    u = u % 1.0 * len(AUR)
    i = int(u)
    return mix(AUR[i % len(AUR)], AUR[(i + 1) % len(AUR)], u - i)


def tint(cv, mask, k_fn):
    """Blend mask pixels toward the aurora colour that moves along x."""
    ys, xs = np.nonzero(mask)
    for y, x in zip(ys, xs):
        u, k = k_fn(x, y)
        if k > 0:
            cv.px[y, x] = mix(cv.px[y, x], aurora_col(u), k)
            cv.px[y, x, 3] = 255


def snow_queen(f):
    W, H, FX, FY = 242, 46, 30, 24
    cv = Canvas(W, H)
    yy, xx = cv.yy, cv.xx
    cx = (W - 1) / 2
    ph = 2 * math.pi * f / FRAMES
    sweep = (f / FRAMES)

    # ice crown spires over the centre
    spires = np.zeros((H, W), bool)
    face = np.zeros((H, W))
    for (dx, h, w) in ((0, 18, 3.2), (6, 12, 2.6), (12, 8, 2.2), (18, 5, 1.8)):
        for sgn in ((1,) if dx == 0 else (1, -1)):
            xc = cx + sgn * dx
            for k in range(h * 2 + 1):
                s = k / (h * 2)
                y = FY - 5 - s * h
                hw = w * (1 - s) + 0.25
                m = (np.abs(xx - xc) <= hw) & (np.abs(yy - y) <= 0.5)
                spires |= m
                face = np.where(m, np.where(xx < xc, 1.0, np.where(xx > xc, -1.0, 0.0)), face)
    cv.paint(spires, CRYST, 0.62 + 0.18 * face + 0.06 * grain("mc:packed_ice", H, W))
    cv.outline(spires, hexc("#0e1430"), CRYST[5])
    tint(cv, spires, lambda x, y: ((x - cx) / 90 + sweep, 0.35 * (0.5 + 0.5 * math.sin(ph + (FY - y) * 0.35))))

    top, bot = rails(cv, FX, FY, 3, CRYST, "mc:packed_ice", base=0.58, amp=0.12, seg=0, x0=FX - 4, x1=FX + FILL_W + 4)
    # facets: a diagonal glint pattern across the crystal
    fac = (top | bot) & ((xx + yy) % 9 == 0)
    cv.paint(fac, CRYST, np.full(fac.shape, 0.9))
    band = top | bot
    tint(cv, band, lambda x, y: (x / 180 - sweep, 0.45 * max(0.0, math.sin(2 * math.pi * (x / 120 - sweep)))))
    track(cv, FX, FY, CRYST[:4], hexc("#070a1c"))

    # crystal pendants under the centre
    for (dx, h) in ((0, 7), (-4, 4), (4, 4), (-30, 3), (30, 3), (-60, 3), (60, 3)):
        xc = cx + dx
        m = (yy >= FY + FILL_H + 4) & (yy < FY + FILL_H + 4 + h) & (np.abs(xx - xc) <= 1.6 * (1 - (yy - FY - FILL_H - 4) / h) + 0.2)
        cv.paint(m, CRYST, 0.6 + 0.2 * (xx < xc) - 0.2 * ((yy - FY - FILL_H - 4) / h))
        cv.outline(m, hexc("#0e1430"), CRYST[5])

    # snowflake medallions at both ends
    for side in (0, 1):
        ex = 14 if side == 0 else W - 15
        ey = FY + 2
        ring = disc(cv, ex, ey, 10.5) & ~disc(cv, ex, ey, 8.6)
        disc_ = disc(cv, ex, ey, 8.6)
        cv.shade(disc_, CRYST, 0.25, grain("mc:blue_ice", H, W), 0.08, 0.1)
        cv.shade(ring, CRYST, 0.62, grain("mc:packed_ice", H, W), 0.1, 0.0,
                 extra=-0.035 * (xx - ex) - 0.035 * (yy - ey))
        cv.outline(ring, hexc("#0e1430"), CRYST[6])
        flake = np.zeros((H, W), bool)
        for a in range(6):
            ang = a * math.pi / 3 + math.pi / 2
            for r in np.arange(0, 7.6, 0.5):
                flake |= (np.abs(xx - (ex + r * math.cos(ang))) <= 0.5) & (np.abs(yy - (ey + r * math.sin(ang))) <= 0.5)
            for r0 in (3.5, 5.5):
                bx, by = ex + r0 * math.cos(ang), ey + r0 * math.sin(ang)
                for da in (-0.9, 0.9):
                    for r in np.arange(0, 2.1, 0.5):
                        flake |= (np.abs(xx - (bx + r * math.cos(ang + da))) <= 0.5) & (np.abs(yy - (by + r * math.sin(ang + da))) <= 0.5)
        flake &= disc_
        cv.paint(flake, CRYST, 0.82 + 0.15 * ((xx - ex) < 0))
        tw = int((f + side * 8) % FRAMES)
        k = tw % 6
        ang = k * math.pi / 3 + math.pi / 2
        tx, ty = int(round(ex + 6 * math.cos(ang))), int(round(ey + 6 * math.sin(ang)))
        cv.put(tx, ty, CRYST[7])
        cv.put(int(ex), int(ey), CRYST[7])
        tint(cv, ring, lambda x, y: ((x + y) / 60 + sweep, 0.3))
    return cv.image(), dict(width=W, height=H, fill_x=FX, fill_y=FY, trail="#e6f0ff")


def snow_queen_fill(f):
    cv = Canvas(FILL_W, FILL_H)
    yy, xx = cv.yy, cv.xx
    for y in range(FILL_H):
        for x in range(FILL_W):
            u = x / 140 - f / FRAMES + 0.05 * y
            c = aurora_col(u)
            v = 1.05 - 0.09 * y + 0.08 * math.sin((x + f * 3) * 2 * math.pi / 20 + y)
            if y == 0:
                v += 0.12
            cv.px[y, x] = np.clip(np.append(c[:3] * v, 255), 0, 255).astype(np.int32)
    return cv.image()


BOSSES = {
    "lich": (lich, lich_fill),
    "naga": (naga, naga_fill),
    "minoshroom": (minoshroom, minoshroom_fill),
    "hydra": (hydra, hydra_fill),
    "knight_phantom": (knight_phantom, knight_phantom_fill),
    "ur_ghast": (ur_ghast, ur_ghast_fill),
    "alpha_yeti": (alpha_yeti, alpha_yeti_fill),
    "snow_queen": (snow_queen, snow_queen_fill),
}
# the bar names each bar answers to: translation keys of the boss bar's title
NAMES = {b: ["entity.twilightforest." + b] for b in BOSSES}
NAMES["knight_phantom"].append("entity.twilightforest.knight_phantom.plural")


def build(out):
    os.makedirs(out, exist_ok=True)
    defs = os.path.join(ASSETS, "boss_bars") if out == OUT_DEFAULT else os.path.join(out, "boss_bars")
    os.makedirs(defs, exist_ok=True)
    meta = {}
    tex = NS + ":textures/gui/boss_bar/"
    for name, (frame_fn, fill_fn) in BOSSES.items():
        frames, info = [], None
        for f in range(FRAMES):
            im, info = frame_fn(f)
            frames.append(im)
        write_strip(frames, os.path.join(out, name + "_frame.png"))
        write_strip([fill_fn(f) for f in range(FRAMES)], os.path.join(out, name + "_fill.png"))
        bar = {"bar_names": NAMES[name], "frame": tex + name + "_frame.png", "width": info["width"],
               "height": info["height"], "fill": tex + name + "_fill.png", "fill_x": info["fill_x"],
               "fill_y": info["fill_y"], "frames": FRAMES, "frame_ms": FRAME_MS, "trail": info["trail"]}
        with open(os.path.join(defs, name + ".json"), "w", newline="\n") as fh:
            json.dump(bar, fh, indent=2)
            fh.write("\n")
        meta[name] = bar
    return meta


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=OUT_DEFAULT)
    a = ap.parse_args()
    for k, v in build(a.out).items():
        print(k, v["width"], "x", v["height"])
