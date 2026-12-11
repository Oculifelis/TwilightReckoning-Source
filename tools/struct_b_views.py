"""Pictures of the Dark Tower, Hydra Lair, Knight Stronghold and Thorn Arena interiors: a cut-away or overview, eye-level
views from the walk's planned places, and plans with loot chests ringed gold and spawners red.

    python tools/struct_b_views.py OUT_DIR name [name...] [--small]
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402

bk.World.forest = lambda self, *a, **k: None
import export_struct as ex  # noqa: E402
import struct_a_common as sc  # noqa: E402
import struct_final as sf  # noqa: E402
import voxel_detail as vd  # noqa: E402

vr = sc.vr
vr.EMIT.update({"soul_lantern": ((0.45, 0.95, 1.0), 1.1), "lantern": ((1.0, 0.75, 0.4), 1.1),
                "tf_skeleton_skull_candle": ((1.0, 0.7, 0.35), 0.6)})

# what each structure's pictures show: cut-away kind, plan cut heights (feet y), inside views (point names)
SHOTS = {
    "darktower": {"cut": "section", "plans": [(23, 30), (59, 66)],
                  "inside": [("guard hall", (96, 24.7, 104), (85, 23.5, 115)), ("library", (104, 51.7, 104), (116, 50.5, 115)),
                             ("lamp workshop", (96, 60.7, 96), (85, 59.5, 85)), ("barracks", (104, 33.7, 96), (116, 32.5, 85)),
                             "wing 0"]},
    "hydra": {"cut": "overview", "plans": [(16, 34)], "inside": ["nook 1", "nook 2", "nook 3"]},
    "stronghold": {"cut": "section", "plans": [(31, 37)],
                   "inside": ["training room", "library", "barracks", "atrium", "nook 1"]},
    "thorn": {"cut": "overview", "plans": [(45, 60)], "inside": ["grave", ("camp", (88, 49.4, 141), (97, 47.3, 134)), "fallen trunk"]},
}


def remap(n, roles):
    """a blockout name after to_roles -> the renderer's names (vanilla texture names, tf_ for Twilight Forest)"""
    if n in (None, "air"):
        return n
    for pre in ("S:", "L:", "W:", "B:", "N:", "P:"):
        if n.startswith(pre):
            parts = n.split(":")
            return ":".join([parts[0], _base(parts[1], roles)] + parts[2:])
    return _base(n, roles)


def _base(b, roles):
    for _ in range(4):
        if b.startswith("@"):
            b = roles.get(b[1:], b[1:])
        else:
            break
    if b.startswith("minecraft:"):
        return b[10:]
    if b.startswith("twilightforest:"):
        t = b[15:]
        if t.endswith("_chest"):
            return "chest"
        if t.endswith("_skull_candle"):
            return "wither_skeleton_skull" if t.startswith("wither") else "skeleton_skull"
        alias = {"moss_patch": "moss_carpet", "thorn_leaves": "azalea_leaves", "root_strand": "hanging_roots",
                 "torchberry_plant": "glow_lichen"}
        if t in alias:
            return alias[t]
        for suf in ("_slab", "_stairs", "_fence_gate", "_fence", "_drying_rack", "_banister", "_bookshelf"):
            if t.endswith(suf) and "brick" not in t and "underbrick" not in t:
                return "tf_" + t[:-len(suf)] + ("_bookshelf" if suf == "_bookshelf" else "_planks")
        return "tf_" + t
    return b


def built(name):
    spec = next(iter(sf.STRUCTS[name]().values()))
    w, efn = spec["build"]()
    V, _ = ex.strip(w, w._T, bury=spec.get("bury", False))
    extras = efn(w, V, ex.Grid(V, w.mats)) if efn else {}
    spawners = [p for p, e in extras.items() if "spawner" in e[0]]
    chests = [p for p, it in w._items.items() if it[0] == "chest"]
    for p in spawners:
        w.put(*p, "spawner")
    w.mats = [remap(n, spec["roles"]) for n in w.mats]
    return w, chests, spawners


def _project(cam, pt, W, H):
    f, rr, u = vr.look_at(cam["eye"], cam["target"])
    d = np.array(pt, float) - np.array(cam["eye"], float)
    z = d @ f
    th = np.tan(np.radians(cam.get("fov", 60)) / 2)
    x, y = (d @ rr) / z, (d @ u) / z
    return ((x / (th * W / H)) + 1) / 2 * W, (1 - y / th) / 2 * H


def _marks(im, cam, chests, spawners):
    from PIL import ImageDraw
    dr = ImageDraw.Draw(im)
    W, H = im.size
    rad = max(7, W // 80)
    for pts, col in ((chests, (255, 205, 60)), (spawners, (235, 60, 50))):
        for x, y, z in pts:
            px, py = _project(cam, (x + 0.5, y + 1.0, z + 0.5), W, H)
            for k in (0, 1, 2, 3):
                dr.ellipse((px - rad - k, py - rad - k, px + rad + k, py + rad + k),
                           outline=col if k < 3 else (0, 0, 0))
    s = max(1, W // 550)
    dr.rectangle((8, 8, 8 + 190 * s, 8 + 44 * s), fill=(20, 20, 24))
    dr.ellipse((14, 14, 14 + 12 * s, 14 + 12 * s), outline=(255, 205, 60), width=2)
    dr.text((20 + 14 * s, 14), f"loot chest  x{len(chests)}", fill=(240, 240, 240), font_size=12 * s)
    dr.ellipse((14, 14 + 20 * s, 14 + 12 * s, 14 + 32 * s), outline=(235, 60, 50), width=2)
    dr.text((20 + 14 * s, 14 + 20 * s), f"spawner  x{len(spawners)}", fill=(240, 240, 240), font_size=12 * s)


def _extent(w, chests, spawners, pad=12):
    pts = [(x, z) for _, x, _, z in w._points] + [(x, z) for x, _, z in chests + spawners]
    xs, zs = [p[0] for p in pts], [p[1] for p in pts]
    return min(xs) - pad, max(xs) + pad, min(zs) - pad, max(zs) + pad


def cutaway(w, name, kind, chests, spawners, out, small):
    cx, cz = w._centre
    x0, x1, z0, z1 = _extent(w, chests, spawners, 16)
    ys = [y for _, _, y, _ in w._points] + [y for _, y, _ in chests + spawners]
    y0, y1 = min(ys) - 4, max(ys) + 14
    G_ = vd.DetailGrid(w, res=4, box=(x0, x1, y0, y1, z0, z1))
    r = G_.res
    if kind == "section":     # the south half cut away through the middle, seen square on from the south
        G_.v[:, :, (cz + 1 - z0) * r:] = 0
    else:                     # hydra cave and arena: lift the roof off above the highest planned place
        G_.v[:, (max(ys) + 9 - y0) * r:, :] = 0
    G_.coarse = _coarse(G_)
    span = max(x1 - x0, y1 - y0, z1 - z0)
    tall = y1 - y0 > x1 - x0
    if kind == "section":
        cam = {"eye": (cx + 0.5 + 10, (y0 + y1) / 2 + 8, cz + span * (1.25 if tall else 0.75)), "target": (cx + 0.5, (y0 + y1) / 2, cz),
               "fov": 38}
        tall = y1 - y0 > x1 - x0
        W, H = ((420, 560) if tall else (640, 420)) if small else (1000, 1300) if tall else (1300, 900)
    else:
        mx, mz = (x0 + x1) / 2, (z0 + z1) / 2
        cam = {"eye": (mx + 8, max(ys) + span * 0.5, mz + span * 0.62), "target": (mx, min(ys), mz - span * 0.05),
               "fov": 50}
        W, H = (560, 380) if small else (1400, 950)
    im = vd.render(G_, cam, W, H, amb=0.6, interior_floor=0.45, fog=1200, exposure=1.2, ss=1 if small else 2)
    p = os.path.join(out, f"{name}_{kind}.png")
    im.save(p)
    print("saved", p, flush=True)


def _coarse(G_):
    B = G_.B
    cd = [math.ceil(d / B) for d in G_.v.shape]
    pad = np.zeros((cd[0] * B, cd[1] * B, cd[2] * B), bool)
    pad[:G_.v.shape[0], :G_.v.shape[1], :G_.v.shape[2]] = G_.v > 0
    return pad.reshape(cd[0], B, cd[1], B, cd[2], B).any(axis=(1, 3, 5))


def plan(w, name, f, top, chests, spawners, out, small):
    cx, cz = w._centre
    on = [p for p in chests if f - 1 <= p[1] < top]
    sp = [p for p in spawners if f - 1 <= p[1] < top]
    pts = [(x, z) for _, x, y, z in w._points if f - 1 <= y < top] + [(x, z) for x, _, z in on + sp]
    ex0, ex1, ez0, ez1 = _extent(w, chests, spawners, 12)
    x0, x1 = min(min(p[0] for p in pts) - 10, ex0), max(max(p[0] for p in pts) + 11, ex1)
    z0, z1 = min(min(p[1] for p in pts) - 10, ez0), max(max(p[1] for p in pts) + 11, ez1)
    G_ = vd.DetailGrid(w, res=4, box=(x0, x1, f - 2, top, z0, z1))
    mx, mz = (x0 + x1) / 2, (z0 + z1) / 2
    span = max(x1 - x0, z1 - z0)
    cam = {"eye": (mx + 2, f + span * 1.35, mz + span * 0.3), "target": (mx, f, mz + 0.5), "fov": 40}
    W, H = (520, 520) if small else (1200, 1200)
    im = vd.render(G_, cam, W, H, amb=0.75, interior_floor=0.55, fog=1500, exposure=1.15, sun=(-0.3, 0.9, 0.25),
                   ss=1 if small else 2)
    _marks(im, cam, on, sp)
    p = os.path.join(out, f"{name}_plan_y{f}.png")
    im.save(p)
    print("saved", p, flush=True)


def _clear(w, x, y, z):
    n = w.get(x, y, z)
    return n in (None, "air") or any(k in n for k in ("carpet", "candle", "lantern", "chain", "cobweb", "torch"))


def inside(w, name, pname, chests, out, small):
    if isinstance(pname, tuple):     # a set camera: (label, eye, target)
        label, eye, tgt = pname
        cam = {"eye": eye, "target": tgt, "fov": 70}
        fy = int(tgt[1])
        G_ = vd.DetailGrid(w, res=16, box=(int(min(eye[0], tgt[0])) - 26, int(max(eye[0], tgt[0])) + 27, fy - 2,
                                          fy + 30, int(min(eye[2], tgt[2])) - 26, int(max(eye[2], tgt[2])) + 27))
        W, H = (480, 300) if small else (1280, 800)
        im = vd.render(G_, cam, W, H, amb=0.45, interior_floor=0.32, fog=300, exposure=1.35, ss=1 if small else 2)
        p = os.path.join(out, f"{name}_inside_{label.replace(' ', '_')}.png")
        im.save(p)
        print("saved", p, flush=True)
        return
    pt = next(p for p in w._points if p[0] == pname)
    _, px, fy, pz = pt
    near = [c for c in chests if abs(c[1] - fy) <= 2 and (c[0] - px) ** 2 + (c[2] - pz) ** 2 < 900]
    near.sort(key=lambda c: (c[0] - px) ** 2 + (c[2] - pz) ** 2)
    if near:
        tx, ty, tz = near[0]
    else:   # no chest close by: look down the longest open line across the room
        best = (0, px + 1, pz)
        for a in range(16):
            dx, dz = math.cos(a * math.pi / 8), math.sin(a * math.pi / 8)
            k = 1
            while k < 30 and all(_clear(w, int(math.floor(px + 0.5 + dx * k)), fy + j,
                                        int(math.floor(pz + 0.5 + dz * k))) for j in (1, 2)):
                k += 1
            if k > best[0]:
                best = (k, int(math.floor(px + 0.5 + dx * k * 0.8)), int(math.floor(pz + 0.5 + dz * k * 0.8)))
        _, tx, tz = best
        ty = fy
    d = np.array([tx - px, tz - pz], float)
    n = max(np.linalg.norm(d), 1e-6)
    d /= n
    # back away from what we look at while the cells behind stay open, to see more of the room
    ex_, ez = px + 0.5, pz + 0.5
    for _ in range(6):
        bx, bz = int(math.floor(ex_ - d[0])), int(math.floor(ez - d[1]))
        if not all(_clear(w, bx, fy + k, bz) for k in (0, 1, 2)):
            break
        ex_, ez = ex_ - d[0], ez - d[1]
    cam = {"eye": (ex_, fy + 1.7, ez), "target": (tx + 0.5, ty + 0.6, tz + 0.5), "fov": 70}
    G_ = vd.DetailGrid(w, res=16, box=(int(min(ex_, tx)) - 26, int(max(ex_, tx)) + 27, fy - 2, fy + 30,
                                      int(min(ez, tz)) - 26, int(max(ez, tz)) + 27))
    W, H = (480, 300) if small else (1280, 800)
    im = vd.render(G_, cam, W, H, amb=0.45, interior_floor=0.32, fog=300, exposure=1.35, ss=1 if small else 2)
    p = os.path.join(out, f"{name}_inside_{pname.replace(' ', '_')}.png")
    im.save(p)
    print("saved", p, flush=True)


def main():
    args = sys.argv[1:]
    out = args.pop(0)
    small = "--small" in args
    names = [a for a in args if a in SHOTS]
    os.makedirs(out, exist_ok=True)
    sc.below_normal()
    for name in names:
        w, chests, spawners = built(name)
        s = SHOTS[name]
        cutaway(w, name, s["cut"], chests, spawners, out, small)
        for f, top in s["plans"]:
            plan(w, name, f, top, chests, spawners, out, small)
        for pn in s["inside"]:
            inside(w, name, pn, chests, out, small)


if __name__ == "__main__":
    main()
