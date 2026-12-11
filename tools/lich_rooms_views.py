"""Pictures of the Lich Tower lived-in rooms: a cut-away section per tower, eye-level views inside rooms and a
floor plan per storey theme, drawn on the fine-grid renderer so candles, skulls and lanterns keep their shape.

    python tools/lich_rooms_views.py OUT_DIR [section] [inside] [plan] [--small] [--rooms kind,kind]
"""
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import struct_a_common as sc  # noqa: E402
import struct_a_lich as L  # noqa: E402
import voxel_detail as vd  # noqa: E402

vr = sc.vr
vr.SPECIAL.update({
    "vine": ("vine", "vine", (0.42, 0.62, 0.26)),
    "soul_soil": ("soul_soil", "soul_soil", None),
    "iron_chain": ("iron_block", "iron_block", (0.30, 0.32, 0.36)),
    "soul_lantern": ("soul_lantern", "soul_lantern", None),
    "hay_block": ("hay_block_top", "hay_block_side", None),
    "gravel": ("gravel", "gravel", None),
    "grindstone": ("grindstone_side", "grindstone_side", None),
    "cobweb": ("cobweb", "cobweb", (1.6, 1.6, 1.6)),
})
vr.EMIT.update({"soul_lantern": ((0.45, 0.95, 1.0), 1.1), "lantern": ((1.0, 0.75, 0.4), 1.1)})
C, G = L.C, L.G
BUILD = {"A": L.build_A, "B": L.build_B, "C": L.build_C}


def build(v):
    w, _ = BUILD[v]()
    for (x, y, z), it in w._items.items():   # beds and the rest keep their item names for the renderer
        if it[0] == "spawner":
            w.put(x, y, z, "spawner")
    vd.connect_bars(w)
    return w


def section(w, v, out, small):
    M = 13 if v == "A" else 12
    top = G + 90
    G_ = vd.DetailGrid(w, res=4, box=(C - 40, C + 40, G - 2, top, C - 40, C + 40))
    keep = G_.v
    G_.v = keep.copy()
    # a true section: the south half cut away through the middle of the stair core, seen square on from the south
    r = G_.res
    G_.v[:, (G + 2 - (G - 2)) * r:, (C + 1 - (C - 40)) * r:] = 0
    G_.coarse = _coarse(G_)
    cam = {"eye": (C + 0.5 + 18, G + 58, C + 150), "target": (C + 0.5, G + 46, C), "fov": 36}
    W, H = (380, 600) if small else (900, 1400)
    im = vd.render(G_, cam, W, H, amb=0.6, interior_floor=0.45, fog=900, exposure=1.2, ss=1 if small else 2)
    p = os.path.join(out, f"section_{v}.png")
    im.save(p)
    print("saved", p, flush=True)


def _coarse(G_):
    B = G_.B
    import math
    cd = [math.ceil(d / B) for d in G_.v.shape]
    pad = np.zeros((cd[0] * B, cd[1] * B, cd[2] * B), bool)
    pad[:G_.v.shape[0], :G_.v.shape[1], :G_.v.shape[2]] = G_.v > 0
    return pad.reshape(cd[0], B, cd[1], B, cd[2], B).any(axis=(1, 3, 5))


def plan(w, v, rl, out, small, done):
    f, top, theme = rl["f"], rl["top"], rl["theme"]
    if theme in done:
        return
    done.add(theme)
    G_ = vd.DetailGrid(w, res=4, box=(C - 24, C + 24, f - 1, top - 1, C - 24, C + 24))
    cam = {"eye": (C + 3, f + 58, C + 16), "target": (C, f, C + 0.5), "fov": 34}
    W, H = (480, 480) if small else (1100, 1100)
    im = vd.render(G_, cam, W, H, amb=0.75, interior_floor=0.55, fog=900, exposure=1.15, sun=(-0.3, 0.9, 0.25),
                   ss=1 if small else 2)
    _marks(im, w, cam, f, top)
    p = os.path.join(out, f"plan_{theme}_{v}.png")
    im.save(p)
    print("saved", p, flush=True)


def _project(cam, pt, W, H):
    f, rr, u = vr.look_at(cam["eye"], cam["target"])
    d = np.array(pt, float) - np.array(cam["eye"], float)
    z = d @ f
    th = np.tan(np.radians(cam.get("fov", 60)) / 2)
    x, y = (d @ rr) / z, (d @ u) / z
    return ((x / (th * W / H)) + 1) / 2 * W, (1 - y / th) / 2 * H


def _marks(im, w, cam, f, top):
    """ring every loot chest (gold) and mob spawner (red) on the storey, with a key in the corner"""
    from PIL import ImageDraw
    dr = ImageDraw.Draw(im)
    W, H = im.size
    rad = max(6, W // 90)
    n = {"chest": 0, "spawner": 0}
    for (x, y, z), it in w._items.items():
        if it[0] not in n or not f < y < top or max(abs(x - C), abs(z - C)) > 24:
            continue
        n[it[0]] += 1
        px, py = _project(cam, (x + 0.5, y + 1.0, z + 0.5), W, H)
        col = (255, 205, 60) if it[0] == "chest" else (235, 60, 50)
        for k in (0, 1, 2):
            dr.ellipse((px - rad - k, py - rad - k, px + rad + k, py + rad + k), outline=col if k < 2 else (0, 0, 0))
    s = max(1, W // 550)
    dr.rectangle((8, 8, 8 + 190 * s, 8 + 44 * s), fill=(20, 20, 24))
    dr.ellipse((14, 14, 14 + 12 * s, 14 + 12 * s), outline=(255, 205, 60), width=2)
    dr.text((20 + 14 * s, 14), f"loot chest  x{n['chest']}", fill=(240, 240, 240), font_size=12 * s)
    dr.ellipse((14, 14 + 20 * s, 14 + 12 * s, 14 + 32 * s), outline=(235, 60, 50), width=2)
    dr.text((20 + 14 * s, 14 + 20 * s), f"mob spawner  x{n['spawner']}", fill=(240, 240, 240), font_size=12 * s)


def _clear(w, x, y, z):
    n = w.get(x, y, z)
    return n == "air" or any(k in n for k in ("carpet", "candle", "lantern", "chain", "cobweb", "banner", "torch", "bars"))


def inside(w, v, rl, out, small, tag):
    cells = rl["cells"]
    f, top = rl["f"], rl["top"]
    cs = set(map(tuple, cells))
    cx = sum(c[0] for c in cells) / len(cells)
    cz = sum(c[1] for c in cells) / len(cells)
    stand = [c for c in cs if all(_clear(w, c[0], f + k, c[1]) for k in (1, 2, 3))]

    def los(a, b):
        n = int(max(abs(b[0] - a[0]), abs(b[1] - a[1])) * 2) + 1
        for i in range(1, n + 1):
            t = i / n
            x, z = round(a[0] + (b[0] - a[0]) * t), round(a[1] + (b[1] - a[1]) * t)
            if (x, z) not in cs or not _clear(w, x, f + 3, z):
                return False
        return True
    ss = set(stand)
    roomy = [c for c in stand if all((c[0] + i, c[1] + j) in ss for i in (-1, 0, 1) for j in (-1, 0, 1))]
    stand = roomy or [c for c in stand if sum((c[0] + i, c[1] + j) in ss for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))) >= 3] or stand
    best = None
    # stand where the longest clear view across the room opens, looking along it
    cells_only = rl["kind"] == "cellblock"
    R = max(L._cheb(c) for c in cs)
    for a in stand:
        for b in cs:
            d2 = (a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2
            if cells_only:   # from the corridor, a slanting look through the bars into the cells
                if L._cheb(a) > R - 4 or L._cheb(b) != R or not 25 <= d2 <= 70:
                    continue
                n = L._face_of(b)[0]
                if n is None or ((b[0] - a[0]) * n[0] + (b[1] - a[1]) * n[1]) < 0.9 * d2 ** 0.5:
                    continue
                stuff = sum(w.get(b[0] + i, f + 1, b[1] + j) not in ("air", "iron_bars")
                            for i in (-1, 0, 1) for j in (-1, 0, 1))
                d2 = stuff * 10 - abs(d2 - 45)
            if best and d2 <= best[0]:
                continue
            if los(a, b):
                best = (d2, a, b)
    _, eye_c, far = best
    tx, tz = (far[0], far[1]) if cells_only else (far[0] * 0.8 + cx * 0.2, far[1] * 0.8 + cz * 0.2)
    # rooms with a centre piece: stand back from it across the room and look at it
    want = {"bedchamber": ("bed",), "crypt": ("spawner",), "study": ("campfire", "lectern")}.get(rl["kind"])
    if want:
        def what(c):
            it = w._items.get((c[0], f + 1, c[1]))
            n = w.get(c[0], f + 1, c[1])
            return (it[0] if it else "") + " " + n + " " + w.get(c[0], f + 2, c[1])
        hits = [c for c in cs if any(k in what(c) for k in want)]
        pick = None
        for t in hits:
            for a in stand:
                d2 = (a[0] - t[0]) ** 2 + (a[1] - t[1]) ** 2
                near = rl["kind"] == "bedchamber"   # the bed fills the view instead of sitting small at the back
                sc_ = -abs(d2 - (10 if near else 30))
                if (6 if near else 14) <= d2 <= (24 if near else 60) and (pick is None or sc_ > pick[0]) and los(a, t):
                    pick = (sc_, a, t)
        if pick:
            _, eye_c, t = pick
            tx, tz = t[0], t[1]
    d = np.array([tx - eye_c[0], tz - eye_c[1]], float)
    d /= max(np.linalg.norm(d), 1e-6)
    ex, ez = eye_c[0] + 0.5 - d[0] * 0.4, eye_c[1] + 0.5 - d[1] * 0.4
    # cells and bedroom: eye above the 2-high bars / crates, looking down into the room
    eh, th = {"cellblock": (3.4, 1.0), "bedchamber": (3.2, 1.0)}.get(rl["kind"], (2.5, 1.6))
    cam = {"eye": (ex, f + eh, ez), "target": (tx + 0.5, f + th, tz + 0.5), "fov": 66}
    G_ = vd.DetailGrid(w, res=16, box=(int(min(c[0] for c in cells)) - 8, int(max(c[0] for c in cells)) + 9,
                                      f - 1, top + 2,
                                      int(min(c[1] for c in cells)) - 8, int(max(c[1] for c in cells)) + 9))
    W, H = (480, 300) if small else (1280, 800)
    lit = {"cellblock": (0.55, 0.42, 1.5), "crypt": (0.5, 0.38, 1.5), "ossuary": (0.5, 0.38, 1.5)}
    amb, fl, ex_ = lit.get(rl["kind"], (0.42, 0.3, 1.35))
    im = vd.render(G_, cam, W, H, amb=amb, interior_floor=fl, fog=300, exposure=ex_, ss=1 if small else 2)
    p = os.path.join(out, f"inside_{tag}.png")
    im.save(p)
    print("saved", p, cam, flush=True)


def main():
    args = sys.argv[1:]
    out = args.pop(0)
    small = "--small" in args
    what = [a for a in args if a in ("section", "inside", "plan")] or ["section", "inside", "plan"]
    want = args[args.index("--rooms") + 1].split(",") if "--rooms" in args else \
        ["study", "bedchamber", "cellblock", "crypt", "library", "ritual"]
    variants = [a for a in args if a in BUILD] or ["A", "B", "C"]
    os.makedirs(out, exist_ok=True)
    sc.below_normal()
    done_plan, done_in = set(), set()
    for v in variants:
        w = build(v)
        if "section" in what:
            section(w, v, out, small)
        for rl in w._roomlog:
            if "plan" in what:
                plan(w, v, rl, out, small, done_plan)
            if "inside" in what and rl["kind"] in want and rl["kind"] not in done_in:
                done_in.add(rl["kind"])
                inside(w, v, rl, out, small, f"{rl['kind']}_{v}")


if __name__ == "__main__":
    main()
