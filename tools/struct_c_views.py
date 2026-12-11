"""Pictures of the Yeti Cave, Aurora Palace and Sunken Bog Ruin interiors: a cut-away or overview, inside views of the
nooks and rooms, and plans with every loot chest ringed gold and the boss spawner red.

    python tools/struct_c_views.py OUT_DIR [yeti] [aurora] [bog] [--small] [--only tag,tag]
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import struct_c_common as sc  # noqa: E402
import voxel_detail as vd  # noqa: E402

vr = sc.vr


def _project(cam, pt, W, H):
    f, rr, u = vr.look_at(cam["eye"], cam["target"])
    d = np.array(pt, float) - np.array(cam["eye"], float)
    z = d @ f
    th = np.tan(np.radians(cam.get("fov", 60)) / 2)
    x, y = (d @ rr) / z, (d @ u) / z
    return ((x / (th * W / H)) + 1) / 2 * W, (1 - y / th) / 2 * H


def _marks(im, w, cam, y0, y1):
    from PIL import ImageDraw
    dr = ImageDraw.Draw(im)
    W, H = im.size
    rad = max(6, W // 95)
    n = {"chest": 0, "spawner": 0}
    pts = [((x, y, z), "chest") for (x, y, z), it in w._items.items() if it[0] == "chest"]
    if getattr(w, "_spawner", None):
        pts.append((w._spawner, "spawner"))
    for (x, y, z), kind in pts:
        if not y0 <= y <= y1:
            continue
        n[kind] += 1
        px, py = _project(cam, (x + 0.5, y + 1.0, z + 0.5), W, H)
        col = (255, 205, 60) if kind == "chest" else (235, 60, 50)
        for k in (0, 1, 2, 3):
            dr.ellipse((px - rad - k, py - rad - k, px + rad + k, py + rad + k), outline=col if k < 3 else (0, 0, 0))
    s = max(1, W // 550)
    dr.rectangle((8, 8, 8 + 200 * s, 8 + 44 * s), fill=(20, 20, 24))
    dr.ellipse((14, 14, 14 + 12 * s, 14 + 12 * s), outline=(255, 205, 60), width=2)
    dr.text((20 + 14 * s, 14), f"loot chest  x{n['chest']}", fill=(240, 240, 240), font_size=12 * s)
    dr.ellipse((14, 14 + 20 * s, 14 + 12 * s, 14 + 32 * s), outline=(235, 60, 50), width=2)
    dr.text((20 + 14 * s, 14 + 20 * s), f"boss spawner  x{n['spawner']}", fill=(240, 240, 240), font_size=12 * s)


def shot(w, out, tag, box, cam, size, cut=None, res=8, light=(0.45, 0.3, 1.3), fog=500, marks=None, small=False):
    keep = None
    if cut is not None:
        keep = w.W.copy()
        X, Y, Z = sc.grids(w)
        w.W[np.broadcast_to(cut(X, Y, Z), w.W.shape)] = 0
    try:
        G_ = vd.DetailGrid(w, res=res, box=box)
    finally:
        if keep is not None:
            w.W[...] = keep
    W, H = size if not small else (size[0] * 2 // 5, size[1] * 2 // 5)
    amb, fl, ex_ = light
    im = vd.render(G_, cam, W, H, amb=amb, interior_floor=fl, fog=fog, exposure=ex_, sun=(-0.35, 0.85, 0.3),
                   ss=1 if small else 2)
    if marks:
        _marks(im, w, cam, *marks)
    p = os.path.join(out, f"{tag}.png")
    im.save(p)
    print("saved", p, flush=True)


def plan_cam(cx, cz, y, span):
    return {"eye": (cx + 0.5, y + span * 2.3, cz + 4.5), "target": (cx + 0.5, y, cz + 0.5), "fov": 48}


# ------------------------------------------------------------------ the three structures
def views_yeti(w):
    import struct_c_yeti as m
    C, F, RR = m.C, m.G + 1, 28
    w._spawner = (C, F + 1, C)
    out = [("yeti_cutaway", (C - 52, C + 52, F - 4, F + 40, C - 52, C + 52),
            {"eye": (C - 50, F + 80, C + 66), "target": (C, F, C), "fov": 50}, (1400, 1000),
            lambda X, Y, Z: (Y > F + 4) & (np.hypot(X - C, Z - C) < 44), 4, (0.6, 0.45, 1.25), None),
           ("yeti_plan", (C - 46, C + 46, F - 2, F + 8, C - 46, C + 46), plan_cam(C, C, F, 42), (1200, 1200),
            lambda X, Y, Z: Y > F + 5, 4, (0.8, 0.6, 1.15), (F - 1, F + 6))]
    for n, a in m.DENS.items():
        u = (math.cos(a), math.sin(a))
        e = (C + u[0] * (RR - 9), C + u[1] * (RR - 9))
        t = (C + u[0] * (RR + 4), C + u[1] * (RR + 4))
        out.append((f"yeti_inside_{n}", (int(min(e[0], t[0])) - 12, int(max(e[0], t[0])) + 12, F - 1, F + 16,
                                         int(min(e[1], t[1])) - 12, int(max(e[1], t[1])) + 12),
                    {"eye": (e[0], F + 3.4, e[1]), "target": (t[0], F + 1.2, t[1]), "fov": 64}, (1280, 800),
                    None, 16, (0.55, 0.42, 1.4), None))
    return out


def views_aurora(w):
    import struct_c_aurora as m
    C, B = m.C, m.G + 4
    HY = B + 41
    w._spawner = (C, HY + 1, C)
    box = (C - 42, C + 42, B - 2, HY + 12, C - 42, C + 42)
    out = [("aurora_cutaway", (C - 42, C + 42, B - 4, HY + 30, C - 42, C + 42),
            {"eye": (C + 22, B + 36, C + 175), "target": (C, B + 24, C), "fov": 34}, (1200, 1400),
            lambda X, Y, Z: (Z > C) & (Y > B), 4, (0.62, 0.48, 1.2), None)]
    for tag, f, span in (("ground", B, 40), ("library", B + 9, 13), ("queen", B + 18, 13), ("vault", B + 27, 13),
                         ("throne_hall", HY, 26)):
        out.append((f"aurora_plan_{tag}", (C - span - 2, C + span + 2, f - 1, f + 6, C - span - 2, C + span + 2),
                    plan_cam(C, C, f, span), (1100, 1100), (lambda f: lambda X, Y, Z: Y > f + 5)(f), 4,
                    (0.8, 0.6, 1.15), (f, f + 6)))
    for tag, f, e, t in (("library", B + 9, (C + 8, C + 9), (C - 7, C - 5)),
                         ("queen_chamber", B + 18, (C, C + 9), (C, C - 8)),
                         ("vault", B + 27, (C + 6, C + 7), (C - 1, C - 7)),
                         ("east_cold_store", B, (C + 22, C - 2), (C + 33, C - 3)),
                         ("guard_hall", B, (C - 7, C + 8), (C + 8, C - 6))):
        out.append((f"aurora_inside_{tag}", box, {"eye": (e[0] + 0.5, f + 2.7, e[1] + 0.5),
                                                  "target": (t[0] + 0.5, f + 1.3, t[1] + 0.5), "fov": 70},
                    (1280, 800), (lambda f: lambda X, Y, Z: Y > f + 8)(f), 16, (0.55, 0.42, 1.35), None))
    return out


def views_bog(w):
    import struct_c_bog as m
    C, FY = m.C, m.G + 1
    w._spawner = None
    out = [("bog_overview", (C - 40, C + 40, FY - 6, FY + 20, C - 40, C + 40),
            {"eye": (C + 46, FY + 40, C + 58), "target": (C, FY + 1, C), "fov": 52}, (1400, 1000),
            None, 4, (0.55, 0.42, 1.2), None),
           ("bog_plan", (C - 27, C + 27, FY - 2, FY + 8, C - 27, C + 27), plan_cam(C, C, FY, 31), (1200, 1200),
            lambda X, Y, Z: Y > FY + 5, 4, (0.8, 0.6, 1.15), (FY, FY + 6))]
    for n, (sx, sz) in (("well", (-1, 1)), ("crypt", (1, -1)), ("hermit", (1, 1)), ("bone_heap", (-1, -1))):
        tx, tz = C + sx * 20, C + sz * 20
        cut = (lambda tx, tz, sx, sz: lambda X, Y, Z: (Y > FY) & (np.abs(X - tx) <= 4) & (np.abs(Z - tz) <= 4)
               & (((X - tx) * sx >= 3) | ((Z - tz) * sz >= 3)))(tx, tz, sx, sz)
        out.append((f"bog_inside_{n}", (tx - 14, tx + 14, FY - 3, FY + 14, tz - 14, tz + 14),
                    {"eye": (tx + sx * 7.5 + 0.5, FY + 6.5, tz + sz * 7.5 + 0.5),
                     "target": (tx - sx * 0.5 + 0.5, FY + 1, tz - sz * 0.5 + 0.5), "fov": 60},
                    (1280, 800), cut, 16, (0.6, 0.45, 1.3), None))
    return out


STRUCTS = {"yeti": ("struct_c_yeti", "build_C", views_yeti), "aurora": ("struct_c_aurora", "build_A", views_aurora),
           "bog": ("struct_c_bog", "build_A", views_bog)}


def main():
    args = sys.argv[1:]
    out = args.pop(0)
    small = "--small" in args
    only = args[args.index("--only") + 1].split(",") if "--only" in args else None
    os.makedirs(out, exist_ok=True)
    sc.below_normal()
    for name in [a for a in args if a in STRUCTS] or list(STRUCTS):
        modname, fn, views = STRUCTS[name]
        m = __import__(modname)
        sc.use_roles(m.ROLES)
        w, _ = getattr(m, fn)()
        for tag, box, cam, size, cut, res, light, marks in views(w):
            if only and not any(o in tag for o in only):
                continue
            shot(w, out, tag, box, cam, size, cut=cut, res=res, light=light, marks=marks, small=small)


if __name__ == "__main__":
    main()
