"""Finer-grid version of voxel_render for close interior shots.

voxel_render walks a half-block grid, so a candle or a skull comes out as a half-block cube. This walks a grid of
`res` cells per block (8 = two texture pixels a cell) over a cropped box of the world, and builds small blocks from
boxes measured in texture pixels (candles in clusters with a flame, lanterns, skulls, beds, chests, lecterns,
brewing stands, cauldrons, pots, bars and chains). Everything else falls back to the half-block shape.

    G = DetailGrid(world, res=8, box=(x0, x1, y0, y1, z0, z1))
    img = render(G, cam, W, H, ...)            same camera and light keywords as voxel_render.render_view
"""
import math

import numpy as np
from PIL import Image
from scipy import ndimage

import voxel_render as vr

# candle positions inside the block for 1 to 4 candles, (x, z, height) in pixels, as in the vanilla models
CANDLES = {1: ((7, 7, 6),), 2: ((5, 7, 6), (9, 6, 5)), 3: ((7, 8, 6), (5, 6, 5), (9, 5, 3)),
           4: ((6, 9, 6), (9, 8, 5), (5, 5, 5), (9, 5, 3))}
CANDLE_RGB = {"white": (0.92, 0.90, 0.82), "black": (0.20, 0.18, 0.22), "purple": (0.55, 0.30, 0.70),
              "yellow": (0.95, 0.80, 0.35), "green": (0.35, 0.55, 0.25), "lime": (0.55, 0.80, 0.30),
              "gray": (0.45, 0.45, 0.48), "red": (0.70, 0.22, 0.20), "brown": (0.50, 0.33, 0.20)}
BED_RGB = {"red": "red_wool", "purple": "purple_wool", "brown": "brown_wool", "gray": "gray_wool"}

FLAT = {}   # extra plain-coloured materials: name -> rgb


def _flat(name, rgb):
    FLAT[name] = np.ones((16, 16, 3), np.float32) * np.array(rgb, np.float32)
    return name


def part_tex(name):
    """-> (top, side, emit) for a part material (a world material name or one of ours)"""
    if name in FLAT:
        t = FLAT[name]
        e = np.zeros(3, np.float32)
        if name.startswith("flame") or name == "embers":
            e = np.array((1.0, 0.72, 0.38), np.float32) * 1.4
        return t, t, e
    return vr.textures(name)


def _b(x0, y0, z0, x1, y1, z1, m):
    return (x0, y0, z0, x1, y1, z1, m)


def parts(mat):
    """material -> list of boxes in pixels (x0, y0, z0, x1, y1, z1, part material), or None for the old shape"""
    b, kind = vr.base_of(mat)
    if kind != "full":
        if kind == "plane" and mat.startswith("N:"):   # wall banner: a cloth hanging off the wall
            side = mat.split(":")[2]
            wool = mat.split(":")[1]
            box = {"north": (1, 0, 0, 15, 16, 1), "south": (1, 0, 15, 15, 16, 16),
                   "west": (0, 0, 1, 1, 16, 15), "east": (15, 0, 1, 16, 16, 15)}[side]
            return [box + (wool,)]
        if kind == "plane" and mat.startswith("B:"):
            return None
        return None
    if b.endswith("_carpet"):
        return [_b(0, 0, 0, 16, 1, 16, b[:-7] + "_wool" if b != "moss_carpet" else "moss_block")]
    if b.startswith("candle_"):
        _, col, n = b.split("_")
        body = _flat("candle_" + col, CANDLE_RGB.get(col, CANDLE_RGB["white"]))
        flame = _flat("flame", (1.0, 0.86, 0.45))
        out = []
        for x, z, h in CANDLES[int(n)]:
            out.append(_b(x, 0, z, x + 2, h, z + 2, body))
            out.append(_b(x, h, z, x + 2, h + 2, z + 2, flame))
        return out
    if b in ("lantern", "soul_lantern"):
        fr = _flat("lantern_frame", (0.17, 0.17, 0.19))
        return [_b(5, 0, 5, 11, 1, 11, fr), _b(6, 1, 6, 10, 6, 10, b),
                _b(5, 1, 5, 6, 7, 6, fr), _b(10, 1, 5, 11, 7, 6, fr), _b(5, 1, 10, 6, 7, 11, fr), _b(10, 1, 10, 11, 7, 11, fr),
                _b(5, 6, 5, 11, 7, 11, fr), _b(6, 7, 6, 10, 9, 10, fr), _b(7, 9, 7, 9, 11, 9, fr)]
    if b in ("iron_chain", "chain_link"):
        return [_b(7, 0, 7, 9, 16, 9, "iron_chain")]
    if b in ("skeleton_skull", "wither_skeleton_skull"):
        m = _flat("skull_" + b, (0.88, 0.86, 0.78) if b == "skeleton_skull" else (0.20, 0.20, 0.22))
        eye = _flat("skull_eye", (0.08, 0.07, 0.06))
        return [_b(4, 0, 4, 12, 8, 12, m), _b(5, 3, 11, 7, 5, 12, eye), _b(9, 3, 11, 11, 5, 12, eye),
                _b(5, 3, 4, 7, 5, 5, eye), _b(9, 3, 4, 11, 5, 5, eye)]
    if b.endswith("_bed"):
        col = b[:-4]
        return [_b(0, 3, 0, 16, 9, 16, BED_RGB.get(col, "red_wool")), _b(0, 0, 0, 3, 3, 3, "dark_oak_planks"),
                _b(13, 0, 13, 16, 3, 16, "dark_oak_planks"), _b(13, 0, 0, 16, 3, 3, "dark_oak_planks"),
                _b(0, 0, 13, 3, 3, 16, "dark_oak_planks")]
    if b == "chest":
        return [_b(1, 0, 1, 15, 14, 15, "chest"), _b(7, 7, 0, 9, 11, 1, "iron_block")]
    if b in ("tf_firefly_jar", "tf_mason_jar"):   # a glass jar with a cork, fireflies glowing inside one
        cork = _flat("jar_cork", (0.62, 0.45, 0.28))
        glass = _flat("jar_glass", (0.72, 0.80, 0.82))
        out = [_b(3, 0, 3, 13, 1, 13, glass), _b(3, 1, 3, 4, 12, 13, glass), _b(12, 1, 3, 13, 12, 13, glass),
               _b(4, 1, 3, 12, 12, 4, glass), _b(4, 1, 12, 12, 12, 13, glass), _b(5, 12, 5, 11, 15, 11, cork)]
        if b == "tf_firefly_jar":
            fly = _flat("flame_firefly", (0.85, 1.0, 0.45))
            out += [_b(6, 3, 6, 8, 5, 8, fly), _b(9, 6, 8, 11, 8, 10, fly), _b(6, 8, 9, 8, 10, 11, fly)]
        else:
            out += [_b(4, 1, 4, 12, 7, 12, _flat("jar_goods", (0.55, 0.30, 0.42)))]
        return out
    if b == "lectern":
        return [_b(0, 0, 0, 16, 2, 16, "dark_oak_planks"), _b(4, 2, 4, 12, 13, 12, "lectern"),
                _b(0, 12, 0, 16, 16, 16, "lectern")]
    if b == "brewing_stand":
        return [_b(1, 0, 1, 7, 2, 7, "cobblestone"), _b(9, 0, 4, 15, 2, 10, "cobblestone"),
                _b(1, 0, 9, 7, 2, 15, "cobblestone"), _b(7, 0, 7, 9, 14, 9, _flat("blaze_rod", (0.95, 0.75, 0.25))),
                _b(3, 2, 3, 5, 8, 5, _flat("potion_r", (0.75, 0.2, 0.35))),
                _b(11, 2, 6, 13, 8, 8, _flat("potion_g", (0.3, 0.75, 0.35)))]
    if b == "cauldron":
        w = "cauldron"
        return [_b(0, 3, 0, 16, 16, 2, w), _b(0, 3, 14, 16, 16, 16, w), _b(0, 3, 0, 2, 16, 16, w),
                _b(14, 3, 0, 16, 16, 16, w), _b(2, 3, 2, 14, 4, 14, w), _b(0, 0, 0, 4, 3, 4, w),
                _b(12, 0, 12, 16, 3, 16, w), _b(12, 0, 0, 16, 3, 4, w), _b(0, 0, 12, 4, 3, 16, w),
                _b(2, 4, 2, 14, 12, 14, _flat("brew", (0.25, 0.45, 0.65)))]
    if b == "decorated_pot":
        m = _flat("pot", (0.62, 0.36, 0.26))
        return [_b(1, 0, 1, 15, 13, 15, m), _b(4, 13, 4, 12, 16, 12, m)]
    if b == "flower_pot":
        return [_b(5, 0, 5, 11, 6, 11, _flat("pot", (0.62, 0.36, 0.26)))]
    if b in ("anvil", "chipped_anvil", "damaged_anvil"):
        return [_b(2, 0, 2, 14, 4, 14, "iron_block"), _b(4, 4, 3, 12, 10, 13, "iron_block"),
                _b(3, 10, 0, 13, 16, 16, "iron_block")]
    if b == "grindstone":
        return [_b(2, 4, 2, 14, 16, 14, "grindstone"), _b(0, 0, 6, 2, 13, 10, "dark_oak_planks"),
                _b(14, 0, 6, 16, 13, 10, "dark_oak_planks")]
    if b == "cobweb":
        out = []
        for i in range(0, 16, 2):
            for j in range(0, 16, 2):
                if (i + j) % 4 == 0 and (i // 2 * 7 + j // 2 * 3) % 5 != 0:
                    out.append(_b(i, j, i, i + 1, j + 1, i + 1, "cobweb"))
                    out.append(_b(15 - i, j, i, 16 - i, j + 1, i + 1, "cobweb"))
        return out
    if b in ("campfire", "soul_campfire"):
        log = "oak_log"
        fl = _flat("flame", (1.0, 0.86, 0.45)) if b == "campfire" else "soul_fire"
        return [_b(1, 0, 0, 5, 4, 16, log), _b(11, 0, 0, 15, 4, 16, log), _b(0, 3, 1, 16, 7, 5, log),
                _b(0, 3, 11, 16, 7, 15, log), _b(5, 0, 5, 11, 1, 11, _flat("embers", (0.9, 0.35, 0.1))),
                _b(5, 4, 6, 11, 9, 10, fl), _b(6, 4, 5, 10, 12, 11, fl), _b(7, 9, 7, 9, 15, 9, fl)]
    if b == "soul_fire":
        return [_b(2, 0, 2, 14, 2, 14, "soul_fire"), _b(4, 2, 4, 12, 9, 12, "soul_fire"),
                _b(6, 9, 6, 10, 14, 10, "soul_fire")]
    if b == "spawner":
        out = []
        for i in (0, 4, 8, 12):
            out += [_b(i, 0, 0, i + 2, 16, 2, "spawner"), _b(i, 0, 14, i + 2, 16, 16, "spawner"),
                    _b(0, 0, i, 2, 16, i + 2, "spawner"), _b(14, 0, i, 16, 16, i + 2, "spawner")]
        out += [_b(0, 0, 0, 16, 2, 16, "spawner"), _b(0, 14, 0, 16, 16, 16, "spawner"),
                _b(5, 2, 5, 11, 10, 11, _flat("mob", (0.35, 0.25, 0.45)))]
        return out
    if b == "iron_bars" or b.startswith("bars_"):
        arms = b[5:] if b.startswith("bars_") else ""
        m = _flat("bars", (0.40, 0.41, 0.44))
        out = [_b(7, 0, 7, 8, 16, 8, m)]
        for a, box in (("n", (7, 0, 0, 9, 16, 7)), ("s", (7, 0, 9, 9, 16, 16)), ("w", (0, 0, 7, 7, 16, 9)),
                       ("e", (9, 0, 7, 16, 16, 9))):
            if a in arms:
                x0, y0, z0, x1, y1, z1 = box
                for yy in (0, 15):   # thin rails and four thin uprights per block, like the game texture
                    out.append(_b(x0, yy, z0, x1, yy + 1, z1, m))
                if a in "ns":
                    for zz in range(z0 + 1, z1, 4):
                        out.append(_b(7, 0, zz, 9, 16, zz + 1, m))
                else:
                    for xx in range(x0 + 1, x1, 4):
                        out.append(_b(xx, 0, 7, xx + 1, 16, 9, m))
        return out
    return None


def connect_bars(w):
    """iron bars pick their arms from their neighbours (render copy only)"""
    i = w.mi.get("iron_bars")
    if i is None:
        return
    pts = np.argwhere(w.W == i)
    for x, y, z in pts:
        arms = ""
        for a, (dx, dz) in (("n", (0, -1)), ("s", (0, 1)), ("w", (-1, 0)), ("e", (1, 0))):
            n = w.W[x + dx, y, z + dz]
            if n and (n == i or vr.base_of(w.mats[n])[1] == "full" and vr.shape(w.mats[n]).all()):
                arms += a
        w.W[x, y, z] = w.m("bars_" + (arms or "ns"))


class DetailGrid:
    def __init__(self, world, res=8, box=None):
        W = world.W
        if box is None:
            box = (0, W.shape[0], 0, W.shape[1], 0, W.shape[2])
        x0, x1, y0, y1, z0, z1 = box
        x0, y0, z0 = max(x0, 0), max(y0, 0), max(z0, 0)
        x1, y1, z1 = min(x1, W.shape[0]), min(y1, W.shape[1]), min(z1, W.shape[2])
        sub = W[x0:x1, y0:y1, z0:z1]
        self.res = res
        self.o = np.array([x0, y0, z0], np.float64)
        present = [int(m) for m in np.unique(sub) if m > 0]
        pnames, pid = [], {}

        def part_id(nm):
            if nm not in pid:
                pid[nm] = len(pnames) + 1
                pnames.append(nm)
            return pid[nm]
        PAT = np.zeros((int(W.max()) + 1 if W.size else 1, res, res, res), np.uint16)
        L = np.zeros(((x1 - x0) // 2 + 2, (y1 - y0) // 2 + 2, (z1 - z0) // 2 + 2, 3), np.float32)
        q = 16 // res
        for m in present:
            name = world.mats[m]
            ps = parts(name)
            if ps is None:
                s = vr.shape(name)
                t = part_id(name)
                h = res // 2
                for i in range(2):
                    for j in range(2):
                        for k in range(2):
                            if s[i, j, k]:
                                PAT[m, i * h:(i + 1) * h, j * h:(j + 1) * h, k * h:(k + 1) * h] = t
            else:
                for bx0, by0, bz0, bx1, by1, bz1, pm in ps:
                    t = part_id(pm)
                    PAT[m, bx0 // q:max(-(-bx1 // q), bx0 // q + 1), by0 // q:max(-(-by1 // q), by0 // q + 1),
                        bz0 // q:max(-(-bz1 // q), bz0 // q + 1)] = t
            _, _, e = vr.textures(name) if ps is None else (None, None, max((part_tex(p[6])[2] for p in ps),
                                                                            key=lambda v: float(v.sum())))
            if name.startswith("candle_"):
                e = np.array(vr.EMIT["candle"][0], np.float32) * vr.EMIT["candle"][1] * (0.6 + 0.2 * int(name[-1]))
            if np.any(e):
                pts = np.argwhere(sub == m) // 2
                np.add.at(L, (pts[:, 0], pts[:, 1], pts[:, 2]), e)
        if len(pnames) > 65000:
            raise SystemExit("too many parts")
        fine = PAT[sub]                                    # (X, Y, Z, r, r, r)
        self.v = fine.transpose(0, 3, 1, 4, 2, 5).reshape(sub.shape[0] * res, sub.shape[1] * res, sub.shape[2] * res)
        tops, sides, emits = [np.zeros((16, 16, 3), np.float32)], [np.zeros((16, 16, 3), np.float32)], [np.zeros(3)]
        for nm in pnames:
            tt, ts, e = part_tex(nm)
            tops.append(tt)
            sides.append(ts)
            emits.append(e)
        self.Ttop, self.Tside = np.stack(tops), np.stack(sides)
        self.E = np.array(emits, np.float32)
        for c in range(3):
            L[..., c] = ndimage.gaussian_filter(L[..., c], 1.6) * 7.0
        self.L = L
        B = res
        cd = [math.ceil(d / B) for d in self.v.shape]
        pad = np.zeros((cd[0] * B, cd[1] * B, cd[2] * B), bool)
        pad[:self.v.shape[0], :self.v.shape[1], :self.v.shape[2]] = self.v > 0
        self.coarse = pad.reshape(cd[0], B, cd[1], B, cd[2], B).any(axis=(1, 3, 5))
        self.B = B


def cast(G, orig, dirs, maxd=900.0):
    """DDA through the fine grid with block-sized skipping. orig (3,) in blocks or (n, 3) in cells."""
    n = dirs.shape[0]
    r = G.res
    if np.ndim(orig) == 1:
        o = np.broadcast_to((np.array(orig, float) - G.o) * r, (n, 3)).copy()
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
    lim = np.minimum(t1[idx], maxd * r)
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


def render(G, cam, W=1600, H=900, sun=(-0.5, 0.75, 0.42), fog=320.0, fogc=(0.50, 0.55, 0.60), exposure=1.0,
           amb=0.34, interior_floor=0.0, ss=1):
    """as voxel_render.render_view; ss=2 renders at twice the size and averages down"""
    r = G.res
    W0, H0 = W, H
    W, H = W * ss, H * ss
    eye, target, fov = cam["eye"], cam["target"], cam.get("fov", 60)
    f, rr, u = vr.look_at(eye, target)
    aspect = W / H
    th = math.tan(math.radians(fov) / 2)
    ys, xs = np.mgrid[0:H, 0:W]
    px = (2 * (xs + 0.5) / W - 1) * th * aspect
    py = (1 - 2 * (ys + 0.5) / H) * th
    dirs = f[None, None] + px[..., None] * rr[None, None] + py[..., None] * u[None, None]
    dirs /= np.linalg.norm(dirs, axis=2, keepdims=True)
    dirs = dirs.reshape(-1, 3)
    t, tid, ax, sg = cast(G, eye, dirs, cam.get("maxd", 900))
    hit = np.isfinite(t)
    o = (np.array(eye, float) - G.o) * r
    P = o + dirs * np.where(hit, t, 0)[:, None]
    pb = P / r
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
    sc_ = max(r // 4, 1)
    for a in (-1, 1):
        for b in (-1, 1):
            off = np.zeros((len(t), 3), np.int64)
            o1 = np.where(ax == 0, 1, 0)
            o2 = np.where(ax == 2, 1, 2)
            off[np.arange(len(t)), o1] = a
            off[np.arange(len(t)), o2] = b
            for s in (1, 2):
                q = np.clip(cell + off * s * sc_, 0, shp - 1)
                occl += (G.v[q[:, 0], q[:, 1], q[:, 2]] > 0) / s
                k += 1 / s
    ao = 1 - 0.5 * occl / k
    lp = np.clip(((P / r) / 2).astype(int), 0, np.array(G.L.shape[:3]) - 1)
    glow = G.L[lp[:, 0], lp[:, 1], lp[:, 2]]
    emit = G.E[tid]
    ambient = amb * face_amb * (interior_floor + (1 - interior_floor) * (0.12 + 0.88 * skyv))
    sunc = np.array([1.0, 0.93, 0.80])
    skyc = np.array([0.80, 0.90, 1.08])
    light = (ambient[:, None] * skyc + (0.70 * diff * shadow)[:, None] * sunc) * ao[:, None] + glow * 0.9
    c = col * light + col * emit * 1.6 + emit * 0.25
    dist = np.where(hit, t / r, 1e9)
    fo = np.exp(-dist / fog)[:, None]
    yv = np.clip(dirs[:, 1:2], 0, 1) ** 0.6
    sky = vr.SKY_HOR[None] * (1 - yv) + vr.SKY_TOP[None] * yv
    fogcol = np.array(fogc)[None] * 0.6 + sky * 0.4
    img = np.where(hit[:, None], c * fo + fogcol * (1 - fo), sky)
    img = img.reshape(H, W, 3)
    em = np.where(hit[:, None], (col * 0.5 + 0.5) * emit * fo, 0).reshape(H, W, 3)
    bl = np.stack([ndimage.gaussian_filter(em[..., i], 4 * ss) for i in range(3)], -1)
    img = img + bl * 1.2
    img = 1 - np.exp(-img * 1.7 * exposure)
    img = np.clip(img ** (1 / 1.12), 0, 1)
    im = Image.fromarray((img * 255).astype(np.uint8))
    if ss > 1:
        im = im.resize((W0, H0), Image.LANCZOS)
    return im
