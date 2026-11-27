"""Labelled section + arena plan sketch for a blockout world (orthographic, from the voxel grid itself)."""
import numpy as np
from PIL import Image, ImageDraw, ImageFont

import voxel_render as vr

BG = (24, 27, 34)
INK = (235, 232, 220)
ACC = (120, 230, 255)
WARM = (255, 200, 120)


def font(sz):
    for f in ("C:/Windows/Fonts/segoeuib.ttf", "C:/Windows/Fonts/arialbd.ttf"):
        try:
            return ImageFont.truetype(f, sz)
        except OSError:
            continue
    return ImageFont.load_default()


def palette(w):
    pal = np.zeros((len(w.mats), 3), np.float32)
    for i, n in enumerate(w.mats):
        if i == 0:
            continue
        top, side, e = vr.textures(n)
        c = side.reshape(-1, 3).mean(0)
        if e.any():
            c = np.clip(c * 0.4 + e * 0.9, 0, 1)
        pal[i] = c
    return pal


class _Turned:
    """the world seen from the east: new x runs south->north, new z is the old x (looking west)"""
    def __init__(self, w):
        self.W = w.W.transpose(2, 1, 0)[::-1]
        self.Y, self.Zn = w.Y, w.Z


def section(w, info, pal, px=4):
    """vertical cut through the centre, looking north (x across, y up); cut cells bright, the rest by depth"""
    look = "north"
    if info.get("sec_axis") == "x":
        Zn = w.Z
        tw = _Turned(w)
        r0, r1 = info["sec_range"]
        info = dict(info, cx=Zn - 1 - info["cz"], cz=info["cx"], sec_x=(Zn - 1 - r1, Zn - 1 - r0),
                    labels=[((Zn - 1 - p[2], p[1], p[0]), t) for p, t in info["labels"]])
        w = tw
        look = "west, south on the left"
    cx, cz = info["cx"], info["cz"]
    x0, x1 = info.get("sec_x", (cx - 62, cx + 62))
    y0, y1 = info.get("sec_y", (info["G"] - 16, min(w.Y - 1, info["top"] + 4)))
    Wd, Hd = x1 - x0, y1 - y0
    img = np.zeros((Hd, Wd, 3), np.float32)
    img[:] = np.array(BG) / 255
    cut = info.get("cut_z", cz)
    sub = w.W[x0:x1, y0:y1, :cut + 1]           # look from +z toward -z: nearest is z=cut
    solid = sub > 0
    rev = solid[:, :, ::-1]
    has = rev.any(axis=2)
    first = np.argmax(rev, axis=2)
    ids = np.take_along_axis(sub[:, :, ::-1], first[..., None], axis=2)[..., 0]
    col = pal[ids]
    shade = np.clip(1.0 - first / 70.0, 0.25, 1.0)[..., None] * 0.55
    cutcell = has & (first == 0)
    col = np.where(cutcell[..., None], np.clip(col * 1.15 + 0.08, 0, 1), col * shade)
    col = np.where(has[..., None], col, img.transpose(1, 0, 2))
    im = (col.transpose(1, 0, 2)[::-1] * 255).astype(np.uint8)
    base = Image.fromarray(im).resize((Wd * px, Hd * px), Image.NEAREST)
    LW = 250
    pic = Image.new("RGB", (base.width + LW, base.height), BG)
    pic.paste(base, (0, 0))
    d = ImageDraw.Draw(pic)
    f = font(17)

    def P(x, y):
        return ((x - x0 + 0.5) * px, (y1 - y - 0.5) * px)
    pts = sorted(((P(p[0], p[1]), text) for p, text in info["labels"]), key=lambda t: t[0][1])
    ys, last = [], -1e9
    for (X, Y), text in pts:
        ty = max(Y, last + 28, 40)
        ys.append(ty)
        last = ty
    over = ys[-1] - (pic.height - 16) if ys else 0
    if over > 0:
        ys = [y - over for y in ys]
    tx = base.width + 14
    for ((X, Y), text), ty in zip(pts, ys):
        d.line([(X, Y), (base.width + 4, ty), (tx - 2, ty)], fill=WARM, width=2)
        d.ellipse([X - 5, Y - 5, X + 5, Y + 5], fill=WARM, outline=(0, 0, 0))
        d.text((tx, ty - 11), text, fill=INK, font=f)
    d.text((10, 8), f"SECTION (cut through the centre, looking {look})", fill=INK, font=font(18))
    return pic


def plan(w, info, pal, px=12):
    cx, cz, yA = info["cx"], info["cz"], info["yA"]
    R = info["arena_r"] + info.get("plan_pad", 9)
    x0, x1, z0, z1 = info.get("plan_box", (cx - R, cx + R + 1, cz - R, cz + R + 1))
    ytop = yA + info.get("plan_top", 6)
    sub = w.W[x0:x1, yA - 12:ytop, z0:z1][:, ::-1, :]
    solid = sub > 0
    has = solid.any(axis=1)
    first = np.argmax(solid, axis=1)
    ids = np.take_along_axis(sub, first[:, None, :], axis=1)[:, 0, :]
    col = pal[ids]
    h = (ytop - first)
    shade = np.clip(0.55 + (h - yA) / 14.0, 0.3, 1.25)[..., None]
    col = np.where(has[..., None], np.clip(col * shade, 0, 1), np.array(BG) / 255)
    im = (col.transpose(1, 0, 2) * 255).astype(np.uint8)    # rows = z (north at top), cols = x
    pic = Image.fromarray(im).resize(((x1 - x0) * px, (z1 - z0) * px), Image.NEAREST)
    d = ImageDraw.Draw(pic)
    f = font(18)

    def P(x, z):
        return ((x - x0 + 0.5) * px, (z - z0 + 0.5) * px)
    for i, (tx, tz) in enumerate(info["tp"]):
        X, Y = P(tx, tz)
        d.ellipse([X - 15, Y - 15, X + 15, Y + 15], outline=ACC, width=3)
        d.text((X - 9, Y - 11), f"T{i + 1}", fill=ACC, font=f)
    for (p, text, colr) in info.get("plan_marks", []):
        X, Y = P(p[0], p[1])
        d.ellipse([X - 7, Y - 7, X + 7, Y + 7], fill=colr, outline=(0, 0, 0))
        tw = d.textlength(text, font=f)
        d.rectangle([X + 9, Y - 12, X + 13 + tw, Y + 12], fill=(0, 0, 0))
        d.text((X + 11, Y - 11), text, fill=INK, font=f)
    span = info.get("arena_span", "")
    d.text((10, 8), f"ARENA PLAN (north up) {span}", fill=INK, font=font(18))
    return pic


def draw(w, info, opt):
    pal = palette(w)
    s = section(w, info, pal)
    p = plan(w, info, pal)
    # fit side by side under ~1600 px
    H = max(s.height, p.height)
    if s.width + p.width > 1600:
        k = 1600 / (s.width + p.width)
        s = s.resize((int(s.width * k), int(s.height * k)), Image.LANCZOS)
        p = p.resize((int(p.width * k), int(p.height * k)), Image.LANCZOS)
        H = max(s.height, p.height)
    out = Image.new("RGB", (s.width + p.width + 20, H + 50), BG)
    out.paste(s, (0, 50))
    out.paste(p, (s.width + 20, 50))
    d = ImageDraw.Draw(out)
    d.text((10, 10), info.get("title", f"Option {opt}"), fill=INK, font=font(26))
    return out
