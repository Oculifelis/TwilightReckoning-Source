"""Offline CPU renderer for structure blockouts (no window, no game).

Adapted from EndOverhaul/tools/citadel_render.py: rays walk a half-block grid so stairs, slabs, candles and chains
keep their real shape at half-block precision. Faces carry real 16x16 vanilla textures read from the client jar
(top and side textures kept apart), a sun with hard shadows, sky occlusion, ambient occlusion, a coloured glow
field from light-emitting blocks, bloom and distance fog.

Library use:
    G = Grid(world)                 world: blockout_kit.World (numpy material grid + material names)
    img = render_view(G, cam)       cam: {"eye": (x,y,z), "target": (x,y,z), "fov": deg}
"""
import math
import os
import zipfile

import numpy as np
from PIL import Image
from scipy import ndimage

JAR = os.path.expanduser("~/AppData/Roaming/PrismLauncher/libraries/com/mojang/minecraft/26.1.2/"
                         "minecraft-26.1.2-client.jar")
_jar = None
_cache = {}

GRASS = (0.42, 0.62, 0.30)
LEAF = {"oak": (0.36, 0.56, 0.22), "dark_oak": (0.30, 0.50, 0.20), "spruce": (0.32, 0.47, 0.33),
        "birch": (0.50, 0.62, 0.34)}

# material base name -> (emitted colour, strength)
EMIT = {"candle": ((1.0, 0.72, 0.38), 0.85), "soul_lantern": ((0.45, 0.95, 1.0), 0.95),
        "soul_fire": ((0.45, 0.95, 1.0), 1.0), "rune": ((0.45, 0.95, 1.0), 0.45),
        "lit_window": ((1.0, 0.75, 0.4), 0.30), "soul_window": ((0.45, 0.9, 1.0), 0.28),
        "rose_glass": ((0.9, 0.6, 1.0), 0.30), "phylactery": ((0.5, 1.0, 0.85), 1.0),
        "soul_campfire": ((0.45, 0.95, 1.0), 0.9), "tf_firefly_jar": ((0.75, 1.0, 0.45), 1.0),
        "tf_violet_castle_rune_brick": ((0.8, 0.45, 1.0), 0.35)}

# material name -> (top texture, side texture, tint or None)
SPECIAL = {
    "grass_block": ("grass_block_top", "grass_side", None),
    "podzol": ("podzol_top", "podzol_side", None),
    "moss_block": ("moss_block", "moss_block", None),
    "deepslate": ("deepslate_top", "deepslate", None),
    "bone_block": ("bone_block_top", "bone_block_side", None),
    "candle": ("white_candle_lit", "white_candle_lit", None),
    "rune": ("chiseled_polished_blackstone", "chiseled_polished_blackstone", (0.75, 1.1, 1.15)),
    "lit_window": ("yellow_stained_glass", "yellow_stained_glass", (0.9, 0.7, 0.45)),
    "soul_window": ("cyan_stained_glass", "cyan_stained_glass", (0.6, 0.8, 0.85)),
    "dark_window": ("black_stained_glass", "black_stained_glass", None),
    "rose_glass": ("purple_stained_glass", "purple_stained_glass", None),
    "phylactery": ("sea_lantern", "sea_lantern", (0.7, 1.0, 0.85)),
    "chain_link": ("iron_block", "iron_block", (0.38, 0.40, 0.44)),
    "soul_fire": ("soul_fire_0", "soul_fire_0", None),
    "soul_campfire": ("soul_campfire_log_lit", "soul_campfire_log_lit", None),
    "bookshelf": ("oak_planks", "bookshelf", None),
    "chiseled_bookshelf": ("chiseled_bookshelf_top", "chiseled_bookshelf_occupied", None),
    "lectern": ("lectern_top", "lectern_sides", None),
    "barrel": ("barrel_top", "barrel_side", None),
    "cauldron": ("cauldron_top", "cauldron_side", None),
    "brewing_stand": ("brewing_stand_base", "brewing_stand", None),
    "dark_oak_fence": ("dark_oak_planks", "dark_oak_planks", None),
    "chest": ("tf_dark_planks", "tf_dark_planks", (1.15, 1.05, 0.95)),
    "tf_canopy_bookshelf": ("tf_canopy_planks", "tf_canopy_bookshelf", None),
    "tf_firefly_jar": ("tf_jar_top", "tf_jar_side", (1.1, 1.25, 0.8)),
    "tf_mason_jar": ("tf_jar_top", "tf_jar_side", None),
    "tf_violet_castle_rune_brick": ("tf_castle_brick", "tf_castle_brick", (1.0, 0.85, 1.25)),
    "cobweb": ("cobweb", "cobweb", (1.4, 1.4, 1.4)),
}


TF_JAR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "libs",
                      "twilightforest-26.1.2-4.9.3817-universal.jar")
_tfjar = None


def _jar_img(name):
    """a texture from the game jar; a tf_ name reads the Twilight Forest jar instead"""
    global _jar, _tfjar
    if name.startswith("tf_"):
        if _tfjar is None:
            _tfjar = zipfile.ZipFile(TF_JAR)
        try:
            im = Image.open(_tfjar.open(f"assets/twilightforest/textures/block/{name[3:]}.png"))
            im.load()
            return im
        except KeyError:
            return None
    if _jar is None:
        _jar = zipfile.ZipFile(JAR)
    try:
        sub = name if "/" in name else "block/" + name
        im = Image.open(_jar.open(f"assets/minecraft/textures/{sub}.png"))
        im.load()
        return im
    except KeyError:
        return None


def _rgb(im):
    im = im.convert("RGBA")
    im = im.crop((0, 0, im.width, im.width)).resize((16, 16), Image.BOX)
    a = np.asarray(im, np.float32) / 255
    mean = (a[..., :3] * a[..., 3:4]).sum(axis=(0, 1)) / max(a[..., 3].sum(), 1)
    return a[..., :3] * a[..., 3:4] + (1 - a[..., 3:4]) * mean * 0.55


def tex(name):
    """texture name (or a few composite names) -> 16x16x3 float"""
    if name in _cache:
        return _cache[name]
    if name == "grass_side":
        base = _rgb(_jar_img("grass_block_side"))
        ov = _jar_img("grass_block_side_overlay").convert("RGBA").resize((16, 16), Image.BOX)
        o = np.asarray(ov, np.float32) / 255
        tint = o[..., :3] * np.array(GRASS)
        rgb = base * (1 - o[..., 3:4]) + tint * o[..., 3:4]
    else:
        im = None
        for cand in (name, name + "s", name + "_planks", name + "_side", name + "_block"):
            im = _jar_img(cand)
            if im is not None:
                break
        if im is None:
            print("no texture for", name)
            rgb = np.ones((16, 16, 3), np.float32) * 0.5
        else:
            rgb = _rgb(im)
    if name == "grass_block_top":
        rgb = rgb * np.array(GRASS) / max(rgb.mean(), 1e-3) * 0.55
    _cache[name] = rgb.astype(np.float32)
    return _cache[name]


def base_of(mat):
    """material string -> (base texture name, shape key)"""
    if mat.startswith("S:"):
        return mat.split(":")[1], "stairs"
    if mat.startswith("L:"):
        return mat.split(":")[1], "slab"
    if mat.startswith("W:"):
        return mat.split(":")[1], "wall"
    if mat[:2] in ("B:", "N:", "P:"):
        return mat.split(":")[1], "plane"
    return mat, "full"


def textures(mat):
    """-> (top rgb, side rgb, emit rgb*strength)"""
    b, _ = base_of(mat)
    em = EMIT.get(b)
    e = np.array(em[0], np.float32) * em[1] if em else np.zeros(3, np.float32)
    if b.startswith("leaves_"):
        kind = b[7:]
        t = tex(kind + "_leaves") * np.array(LEAF.get(kind, LEAF["oak"])) / 0.55
        return t, t, e
    if b.startswith("log_"):
        kind = b[4:]
        return tex(kind + "_log_top"), tex(kind + "_log"), e
    if b in SPECIAL:
        top, side, tint = SPECIAL[b]
        tt, ts = tex(top), tex(side)
        if tint is not None:
            tt, ts = tt * np.array(tint), ts * np.array(tint)
        return tt, ts, e
    t = tex(b)
    return t, t, e


def shape(mat):
    """-> 2x2x2 bool occupancy [x, y, z]"""
    s = np.zeros((2, 2, 2), bool)
    b, kind = base_of(mat)
    if kind == "stairs":
        _, _, f, half = mat.split(":")
        lo, hi = (0, 1) if half == "bottom" else (1, 0)
        s[:, lo, :] = True
        if f == "north":
            s[:, hi, 0] = True
        elif f == "south":
            s[:, hi, 1] = True
        elif f == "west":
            s[0, hi, :] = True
        else:
            s[1, hi, :] = True
        return s
    if kind == "slab":
        t = mat.split(":")[2]
        if t == "double":
            s[:] = True
        else:
            s[:, 0 if t == "bottom" else 1, :] = True
        return s
    if kind == "wall":
        s[:] = True
        s[:, 1, 1] = False
        return s
    if kind == "plane":
        side = mat.split(":")[2]
        if side == "north":
            s[:, :, 0] = True
        elif side == "south":
            s[:, :, 1] = True
        elif side == "west":
            s[0, :, :] = True
        else:
            s[1, :, :] = True
        return s
    if b in ("candle", "cobweb", "tf_firefly_jar", "tf_mason_jar"):
        s[0, 0, 0] = True
        return s
    if b in ("soul_lantern", "lantern"):
        s[0, 0, 0] = True
        return s
    if b in ("iron_chain", "dark_oak_fence", "soul_fire"):
        s[0, :, 0] = True
        return s
    s[:] = True
    return s


class Grid:
    def __init__(self, world):
        W = world.W
        self.o = np.array([0, 0, 0], np.int64)
        self.dims = np.array(W.shape)
        self.v = np.zeros(tuple(self.dims * 2), np.uint8)
        present = np.unique(W)
        present = present[present > 0]
        if len(present) > 254:
            raise SystemExit("too many materials")
        tops, sides, emits = [np.zeros((16, 16, 3), np.float32)], [np.zeros((16, 16, 3), np.float32)], [np.zeros(3)]
        L = np.zeros(tuple(self.dims // 2 + 2) + (3,), np.float32)
        for t, m in enumerate(present, start=1):
            name = world.mats[m]
            tt, ts, e = textures(name)
            tops.append(tt)
            sides.append(ts)
            emits.append(e)
            mask = W == m
            s = shape(name)
            for i in range(2):
                for j in range(2):
                    for k in range(2):
                        if s[i, j, k]:
                            sub = self.v[i::2, j::2, k::2]
                            sub[mask] = t
            if e.any():
                pts = np.argwhere(mask) // 2
                np.add.at(L, (pts[:, 0], pts[:, 1], pts[:, 2]), e)
        self.Ttop, self.Tside = np.stack(tops), np.stack(sides)
        self.E = np.array(emits, np.float32)
        for c in range(3):
            L[..., c] = ndimage.gaussian_filter(L[..., c], 2.0) * 7.0
        self.L = L
        B = 8
        cd = [math.ceil(d / B) for d in self.v.shape]
        pad = np.zeros((cd[0] * B, cd[1] * B, cd[2] * B), bool)
        pad[:self.v.shape[0], :self.v.shape[1], :self.v.shape[2]] = self.v > 0
        self.coarse = pad.reshape(cd[0], B, cd[1], B, cd[2], B).any(axis=(1, 3, 5))
        self.B = B


def look_at(eye, target, up=(0, 1, 0)):
    f = np.array(target, float) - np.array(eye, float)
    f /= np.linalg.norm(f)
    r = np.cross(f, up)
    r /= np.linalg.norm(r)
    u = np.cross(r, f)
    return f, r, u


def cast(G, orig, dirs, maxd=900.0):
    """DDA through the half-block grid with coarse skipping. orig: (3,) eye in blocks or (n,3) per-ray origins in
    half-block units (pass halfunits=True semantics by giving an (n,3) array). Returns t (half-block units), texture
    id, face axis, face sign."""
    n = dirs.shape[0]
    if np.ndim(orig) == 1:
        o = np.broadcast_to((np.array(orig, float) - G.o) * 2, (n, 3)).copy()
    else:
        o = orig.astype(np.float64)
    d = dirs.astype(np.float64).copy()
    d[np.abs(d) < 1e-9] = 1e-9
    shp = np.array(G.v.shape)
    ta = (0 - o) / d
    tb_ = (shp - o) / d
    t0 = np.max(np.minimum(ta, tb_), axis=1)
    t1 = np.min(np.maximum(ta, tb_), axis=1)
    t0 = np.maximum(t0, 0) + 1e-4
    alive = t1 > t0
    res_t = np.full(n, np.inf)
    res_id = np.zeros(n, np.int32)
    res_ax = np.zeros(n, np.int8)
    res_sg = np.zeros(n, np.int8)
    idx = np.nonzero(alive)[0]
    t = t0[idx]
    lim = np.minimum(t1[idx], maxd * 2)
    B = G.B
    first = np.full(len(idx), 1, np.int8)
    step = np.sign(d)
    while len(idx):
        dd = d[idx]
        oo = o[idx]
        p = oo + dd * t[:, None]
        cell = np.clip(np.floor(p).astype(np.int64), 0, shp - 1)
        cc = cell // B
        occ = G.coarse[cc[:, 0], cc[:, 1], cc[:, 2]]
        hit = np.zeros(len(idx), bool)
        tid = np.zeros(len(idx), np.int32)
        if occ.any():
            ci = cell[occ]
            tid[occ] = G.v[ci[:, 0], ci[:, 1], ci[:, 2]]
            hit = tid > 0
        size = np.where(occ, 1, B)[:, None]
        base = np.where(occ[:, None], cell, cc * B)
        nxt = base + np.where(step[idx] > 0, size, 0)
        tb = (nxt - oo) / dd
        tb = np.where(tb <= t[:, None] + 1e-9, np.inf, tb)
        ax = np.argmin(tb, axis=1)
        tn = tb[np.arange(len(idx)), ax] + 1e-6
        if hit.any():
            hi = idx[hit]
            res_t[hi] = t[hit]
            res_id[hi] = tid[hit]
            res_ax[hi] = first[hit]
            res_sg[hi] = -step[hi, first[hit]].astype(np.int8)
        keep = (~hit) & (tn < lim)
        first = ax.astype(np.int8)[keep]
        idx, t, lim = idx[keep], tn[keep], lim[keep]
    return res_t, res_id, res_ax, res_sg


SKY_TOP = np.array([0.20, 0.27, 0.42])
SKY_HOR = np.array([0.62, 0.62, 0.66])


def render_view(G, cam, W=1600, H=900, sun=(-0.5, 0.75, 0.42), fog=320.0, fogc=(0.50, 0.55, 0.60), exposure=1.0,
                amb=0.34, interior_floor=0.0):
    eye, target, fov = cam["eye"], cam["target"], cam.get("fov", 60)
    f, r, u = look_at(eye, target)
    aspect = W / H
    th = math.tan(math.radians(fov) / 2)
    ys, xs = np.mgrid[0:H, 0:W]
    px = (2 * (xs + 0.5) / W - 1) * th * aspect
    py = (1 - 2 * (ys + 0.5) / H) * th
    dirs = f[None, None] + px[..., None] * r[None, None] + py[..., None] * u[None, None]
    dirs /= np.linalg.norm(dirs, axis=2, keepdims=True)
    dirs = dirs.reshape(-1, 3)
    t, tid, ax, sg = cast(G, eye, dirs, cam.get("maxd", 900))
    hit = np.isfinite(t)
    o = (np.array(eye, float) - G.o) * 2
    P = o + dirs * np.where(hit, t, 0)[:, None]
    pb = P / 2
    fr = pb - np.floor(pb)
    u_ = np.where(ax == 0, fr[:, 2], fr[:, 0])
    v_ = np.where(ax == 1, fr[:, 2], 1 - fr[:, 1])
    ui = np.clip((u_ * 16).astype(int), 0, 15)
    vi = np.clip((v_ * 16).astype(int), 0, 15)
    col = np.where((ax == 1)[:, None], G.Ttop[tid, vi, ui], G.Tside[tid, vi, ui])
    nrm = np.zeros((len(t), 3))
    nrm[np.arange(len(t)), ax] = sg
    Ls = np.array(sun, float)
    Ls /= np.linalg.norm(Ls)
    diff = np.clip(nrm @ Ls, 0, 1)
    # hard sun shadows and sky visibility (secondary rays from the hit points)
    hi = np.nonzero(hit)[0]
    shadow = np.ones(len(t))
    skyv = np.ones(len(t))
    if len(hi):
        start = P[hi] + nrm[hi] * 0.05
        lit = diff[hi] > 0
        sidx = hi[lit]
        if len(sidx):
            st, _, _, _ = cast(G, start[lit], np.broadcast_to(Ls, (len(sidx), 3)), 400)
            shadow[sidx] = np.where(np.isfinite(st), 0.0, 1.0)
        acc = np.zeros(len(hi))
        for sd in ((0.0, 1.0, 0.0), (0.55, 0.8, 0.2), (-0.5, 0.8, -0.3)):
            dv = np.array(sd) / np.linalg.norm(sd)
            ktt, _, _, _ = cast(G, start, np.broadcast_to(dv, (len(hi), 3)), 160)
            acc += np.where(np.isfinite(ktt), 0.0, 1.0)
        skyv[hi] = acc / 3
    face_amb = np.select([ax == 1, ax == 0, ax == 2], [np.where(sg > 0, 1.0, 0.55), 0.80, 0.70], 0.7)
    cell = np.floor(P - nrm * 0.01).astype(np.int64) + nrm.astype(np.int64)
    shp = np.array(G.v.shape)
    occl = np.zeros(len(t))
    k = 0
    for a in (-1, 1):
        for b in (-1, 1):
            off = np.zeros((len(t), 3), np.int64)
            o1 = np.where(ax == 0, 1, 0)
            o2 = np.where(ax == 2, 1, 2)
            off[np.arange(len(t)), o1] = a
            off[np.arange(len(t)), o2] = b
            for s in (1, 2):
                q = np.clip(cell + off * s, 0, shp - 1)
                occl += (G.v[q[:, 0], q[:, 1], q[:, 2]] > 0) / s
                k += 1 / s
    ao = 1 - 0.5 * occl / k
    lp = np.clip(((P / 2) / 2).astype(int), 0, np.array(G.L.shape[:3]) - 1)
    glow = G.L[lp[:, 0], lp[:, 1], lp[:, 2]]
    emit = G.E[tid]
    ambient = amb * face_amb * (interior_floor + (1 - interior_floor) * (0.12 + 0.88 * skyv))
    sunc = np.array([1.0, 0.93, 0.80])
    skyc = np.array([0.80, 0.90, 1.08])
    light = (ambient[:, None] * skyc + (0.70 * diff * shadow)[:, None] * sunc) * ao[:, None] + glow * 0.9
    c = col * light + col * emit * 1.6 + emit * 0.25
    dist = np.where(hit, t / 2, 1e9)
    fo = np.exp(-dist / fog)[:, None]
    yv = np.clip(dirs[:, 1:2], 0, 1) ** 0.6
    sky = SKY_HOR[None] * (1 - yv) + SKY_TOP[None] * yv
    fogcol = np.array(fogc)[None] * 0.6 + sky * 0.4
    img = np.where(hit[:, None], c * fo + fogcol * (1 - fo), sky)
    img = img.reshape(H, W, 3)
    em = np.where(hit[:, None], (col * 0.5 + 0.5) * emit * fo, 0).reshape(H, W, 3)
    bl = np.stack([ndimage.gaussian_filter(em[..., i], 5) for i in range(3)], -1)
    img = img + bl * 1.2
    img = 1 - np.exp(-img * 1.7 * exposure)
    img = np.clip(img ** (1 / 1.12), 0, 1)
    return Image.fromarray((img * 255).astype(np.uint8))
