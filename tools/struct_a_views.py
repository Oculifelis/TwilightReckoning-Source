"""Pictures of the group-a lived-in structures (naga courtyard, hedge maze, labyrinth hall): an overview, eye-level
views at the loot spots and a top-down plan with every loot chest ringed gold and every spawner ringed red.

    python tools/struct_a_views.py OUT_DIR naga|hedge|labyrinth [--small] [--dump DIR]

The naga courtyard is built from the Python generator (the same one the NBT is exported from). The hedge maze and
the labyrinth hall are placed by Java pieces, so they are drawn from the block dumps the structgen self-test writes
(run-server/structdump/<name>.txt, rows "x y z id[props]" relative to the piece box).
"""
import os
import re
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import struct_a_common as sc  # noqa: E402
import voxel_detail as vd  # noqa: E402

bk = sc.bk
vr = sc.vr
vr.SPECIAL.update({
    "tf_etched_nagastone": ("tf_etched_nagastone_up", "tf_etched_nagastone_up", None),
    "tf_mossy_etched_nagastone": ("tf_etched_nagastone_up_mossy", "tf_etched_nagastone_up_mossy", None),
    "tf_cracked_etched_nagastone": ("tf_etched_nagastone_up_weathered", "tf_etched_nagastone_up_weathered", None),
    "tf_nagastone_pillar": ("tf_nagastone_pillar_end", "tf_nagastone_pillar_side", None),
    "tf_mossy_nagastone_pillar": ("tf_nagastone_pillar_end_mossy", "tf_nagastone_pillar_side_mossy", None),
    "tf_cracked_nagastone_pillar": ("tf_nagastone_pillar_end_weathered", "tf_nagastone_pillar_side_weathered", None),
    "tf_nagastone_head": ("tf_nagastone_bare", "tf_nagastone_face_front", None),
    "tf_nagastone": ("tf_nagastone_bare", "tf_nagastone_bare", None),
    "tf_spiral_bricks": ("tf_stone_spiral_large", "tf_stone_spiral_large", None),
    "tf_canopy_bookshelf": ("tf_canopy_planks", "tf_canopy_bookshelf", None),
    "tf_hedge": ("oak_leaves", "oak_leaves", (0.30, 0.50, 0.20)),
    "tf_twilight_oak_leaves": ("oak_leaves", "oak_leaves", (0.36, 0.56, 0.22)),
    "composter": ("composter_top", "composter_side", None),
    "hay_block": ("hay_block_top", "hay_block_side", None),
    "dirt_path": ("dirt_path_top", "dirt_path_side", None),
    "cobweb": ("cobweb", "cobweb", (1.6, 1.6, 1.6)),
    "polished_andesite": ("polished_andesite", "polished_andesite", None),
    "plant_green": ("oak_leaves", "oak_leaves", (0.38, 0.62, 0.24)),
    "plant_moss": ("moss_block", "moss_block", None),
    "plant_clover": ("tf_cloverpatch", "tf_cloverpatch", (0.45, 0.75, 0.32)),
    "plant_mayapple_leaf": ("tf_mayapple", "tf_mayapple", (0.42, 0.68, 0.28)),
    "plant_gloom_cap": ("tf_mushgloom", "tf_mushgloom", None),
    "grass_block": ("grass_block_top", "grass_side", None),
    "chest": ("tf_twilight_oak_planks", "tf_twilight_oak_planks", (1.05, 1.0, 0.95)),
})
vr.EMIT.update({"lantern": ((1.0, 0.75, 0.4), 1.1), "plant_gloom_cap": ((0.75, 0.55, 1.0), 0.5)})

_parts0 = vd.parts


def _parts(mat):
    """extra small shapes: Twilight Forest plants, potted plants and fence posts"""
    b, kind = vr.base_of(mat)
    if kind == "full":
        g = vd._flat("plant_stem", (0.30, 0.50, 0.20))
        pot = vd._flat("pot", (0.62, 0.36, 0.26))
        if b == "plant_moss":
            return [vd._b(0, 0, 0, 16, 1, 16, "plant_moss")]
        if b == "plant_clover":
            return [vd._b(0, 0, 0, 16, 1, 16, "plant_clover"), vd._b(3, 1, 4, 6, 2, 7, "plant_green"),
                    vd._b(10, 1, 9, 13, 2, 12, "plant_green")]
        if b in ("plant_mayapple", "pot_mayapple"):
            y = 6 if b.startswith("pot") else 0
            out = [vd._b(7, y, 7, 9, y + 7, 9, g), vd._b(3, y + 7, 3, 13, y + 9, 13, "plant_mayapple_leaf")]
            return out + ([vd._b(5, 0, 5, 11, 6, 11, pot)] if y else [])
        if b in ("plant_fiddlehead", "pot_fiddlehead"):
            y = 6 if b.startswith("pot") else 0
            out = [vd._b(3, y, 7, 5, y + 10, 9, "plant_green"), vd._b(11, y, 7, 13, y + 9, 9, "plant_green"),
                   vd._b(7, y, 3, 9, y + 11, 5, "plant_green"), vd._b(7, y, 11, 9, y + 8, 13, "plant_green"),
                   vd._b(2, y + 9, 6, 6, y + 11, 10, "plant_green"), vd._b(6, y + 10, 2, 10, y + 12, 6, "plant_green")]
            return out + ([vd._b(5, 0, 5, 11, 6, 11, pot)] if y else [])
        if b in ("plant_mushgloom", "pot_mushgloom"):
            y = 6 if b.startswith("pot") else 0
            out = [vd._b(5, y, 5, 7, y + 5, 7, g), vd._b(3, y + 5, 3, 9, y + 7, 9, "plant_gloom_cap"),
                   vd._b(10, y, 9, 12, y + 7, 11, g), vd._b(8, y + 7, 7, 14, y + 9, 13, "plant_gloom_cap")]
            return out + ([vd._b(5, 0, 5, 11, 6, 11, pot)] if y else [])
        if b == "pot_sapling":
            return [vd._b(5, 0, 5, 11, 6, 11, pot), vd._b(7, 6, 7, 9, 10, 9, "log_oak"),
                    vd._b(4, 10, 4, 12, 15, 12, "plant_green")]
        if b in ("tf_twilight_oak_fence", "oak_fence_post"):
            return [vd._b(6, 0, 6, 10, 16, 10, "tf_twilight_oak_planks")]
        if b == "skeleton_skull_wall":
            return _parts0("skeleton_skull")
    return _parts0(mat)


vd.parts = _parts


# ------------------------------------------------------------------ naga: the Python generator, real names
def naga_world():
    import struct_final as sf
    import struct_a_naga as m

    def plain(modname):   # the export swaps names for palette roles; the pictures want the drawn stand-ins
        mod = __import__(modname)
        return mod, {k: v[0] for k, v in mod.P.roles.items()}
    sf.family_a = plain
    w, _ = sf.naga()["a"]["build"]()
    items = []
    for (x, y, z), it in w._items.items():
        if it[0] == "chest":
            items.append(("chest", x, y, z))
            w.put(x, y, z, "chest")
    boss = (m.C, m.G + 6, m.C)
    w.put(*boss, "spawner")
    items.append(("spawner",) + boss)
    vd.connect_bars(w)
    return w, items, (m.C - 58, m.C + 59, m.G - 3, m.G + 22, m.C - 58, m.C + 60)


# ------------------------------------------------------------------ Java pieces: from the self-test block dump
def _render_name(bid, props):
    ns, n = bid.split(":", 1)
    tf = ns == "twilightforest"
    p = dict(kv.split("=", 1) for kv in props.split(",")) if props else {}
    pre = "tf_" if tf else ""
    if n.endswith("_chest") or n in ("chest", "trapped_chest"):
        return "chest"
    if n in ("spawner",) or n.endswith("_spawner"):
        return "spawner"
    if n.endswith("_stairs"):
        base = n[:-7]
        return f"S:{pre}{base}:{p.get('facing', 'north')}:{p.get('half', 'bottom')}"
    if n.endswith("_slab"):
        return f"L:{pre}{n[:-5]}:{p.get('type', 'bottom')}"
    if n.endswith("_leaves") or n == "hedge":
        return pre + n
    if n.endswith("_log") or n.endswith("_wood"):
        return "log_" + pre + n.rsplit("_", 1)[0]
    if n == "candle" or n.endswith("_candle"):
        col = "white" if n == "candle" else n[:-7]
        return f"candle_{col}_{p.get('candles', '1')}"
    if n in ("skeleton_skull", "skeleton_wall_skull"):
        return "skeleton_skull"
    if n.endswith("_fence"):
        return "tf_twilight_oak_fence" if tf else "dark_oak_fence"
    if n in ("water_cauldron", "cauldron"):
        return "cauldron"
    if n in ("moss_patch", "clover_patch", "mayapple", "fiddlehead", "mushgloom"):
        return "plant_" + {"moss_patch": "moss", "clover_patch": "clover"}.get(n, n)
    if n.startswith("potted_"):
        k = n[7:]
        return "pot_" + ("sapling" if "sapling" in k else k)
    if n in ("grass", "short_grass", "tall_grass", "fern"):
        return "plant_fiddlehead"
    if n == "moss_carpet":
        return "moss_carpet"
    return pre + n


def dump_world(path):
    rows, box = [], None
    items = []
    for ln in open(path, encoding="utf-8"):
        ln = ln.strip()
        if not ln:
            continue
        if ln.startswith("# box"):
            box = [int(v) for v in re.findall(r"-?\d+", ln)]
            continue
        if ln.startswith("#"):
            continue
        x, y, z, rest = ln.split(" ", 3)
        mo = re.match(r"([^\[]+)(?:\[(.*)\])?", rest)
        rows.append((int(x), int(y), int(z), mo.group(1), mo.group(2) or ""))
    xs = [r[0] for r in rows]
    ys = [r[1] for r in rows]
    zs = [r[2] for r in rows]
    pad = 2
    w = bk.World(max(xs) + 2 * pad + 1, max(ys) + 2 * pad + 6, max(zs) + 2 * pad + 1, seed=1)
    for x, y, z, bid, props in rows:
        if bid.endswith(("air", "void_air", "cave_air")):
            continue
        nm = _render_name(bid, props)
        w.put(x + pad, y + pad, z + pad, nm)
        if nm in ("chest", "spawner"):
            items.append((nm, x + pad, y + pad, z + pad))
    vd.connect_bars(w)
    return w, items, (0, w.W.shape[0], 0, w.W.shape[1], 0, w.W.shape[2])


# ------------------------------------------------------------------ views
def _project(cam, pt, W, H):
    f, rr, u = vr.look_at(cam["eye"], cam["target"])
    d = np.array(pt, float) - np.array(cam["eye"], float)
    z = d @ f
    th = np.tan(np.radians(cam.get("fov", 60)) / 2)
    x, y = (d @ rr) / z, (d @ u) / z
    return ((x / (th * W / H)) + 1) / 2 * W, (1 - y / th) / 2 * H


def _marks(im, items, cam, key=True):
    from PIL import ImageDraw
    dr = ImageDraw.Draw(im)
    W, H = im.size
    rad = max(7, W // 80)
    n = {"chest": 0, "spawner": 0}
    for kind, x, y, z in items:
        n[kind] += 1
        px, py = _project(cam, (x + 0.5, y + 1.0, z + 0.5), W, H)
        col = (255, 205, 60) if kind == "chest" else (235, 60, 50)
        for k in (0, 1, 2, 3):
            dr.ellipse((px - rad - k, py - rad - k, px + rad + k, py + rad + k), outline=col if k < 3 else (0, 0, 0))
    if key:
        s = max(1, W // 550)
        dr.rectangle((8, 8, 8 + 200 * s, 8 + 44 * s), fill=(20, 20, 24))
        dr.ellipse((14, 14, 14 + 12 * s, 14 + 12 * s), outline=(255, 205, 60), width=2)
        dr.text((20 + 14 * s, 14), f"loot chest  x{n['chest']}", fill=(240, 240, 240), font_size=12 * s)
        dr.ellipse((14, 14 + 20 * s, 14 + 12 * s, 14 + 32 * s), outline=(235, 60, 50), width=2)
        dr.text((20 + 14 * s, 14 + 20 * s), f"mob spawner  x{n['spawner']}", fill=(240, 240, 240), font_size=12 * s)


def _save(im, out, name):
    p = os.path.join(out, name)
    im.save(p)
    print("saved", p, flush=True)


def overview(w, box, out, tag, small, eye_off=(0.55, 0.62, 0.95)):
    x0, x1, y0, y1, z0, z1 = box
    span = max(x1 - x0, z1 - z0)
    G_ = vd.DetailGrid(w, res=2 if span > 60 else 4, box=box)
    cx, cz, gy = (x0 + x1) / 2, (z0 + z1) / 2, y0 + 3
    cam = {"eye": (cx + span * eye_off[0], gy + span * eye_off[1], cz + span * eye_off[2]),
           "target": (cx, gy, cz), "fov": 44}
    W, H = (520, 340) if small else (1400, 900)
    im = vd.render(G_, cam, W, H, amb=0.62, interior_floor=0.4, fog=1400, exposure=1.15, ss=1 if small else 2)
    _save(im, out, f"{tag}_overview.png")


def plan(w, items, box, out, tag, small, roofless=False):
    x0, x1, y0, y1, z0, z1 = box
    if roofless:
        # covered halls: cut the plan just above the loot so the floor shows
        cut = min(it[2] for it in items if it[0] == "chest") + 4
        saved = w.W.copy()
        w.W[:, cut:, :] = w.mats.index("air")
        # a plan needs no lighting; lamps under a cut roof only wash the floor out
        for nm in w.mats:
            if nm in ("wall_torch", "torch", "jack_o_lantern", "lantern") or nm.startswith("candle"):
                w.W[w.W == w.mats.index(nm)] = w.mats.index("air")
    span = max(x1 - x0, z1 - z0)
    G_ = vd.DetailGrid(w, res=2 if span > 60 else 4, box=box)
    cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
    fov = 30
    h = span * 0.56 / np.tan(np.radians(fov / 2))
    cam = {"eye": (cx + 0.01, y0 + h, cz + span * 0.05), "target": (cx, y0, cz), "fov": fov}
    W, H = (520, 520) if small else (1300, 1300)
    im = vd.render(G_, cam, W, H, amb=0.8, interior_floor=0.55, fog=4000, exposure=1.1, sun=(-0.3, 0.9, 0.25),
                   ss=1 if small else 2)
    if roofless:
        w.W = saved
    _marks(im, items, cam)
    _save(im, out, f"{tag}_plan.png")


def _solid(w, x, y, z):
    if not (0 <= x < w.W.shape[0] and 0 <= y < w.W.shape[1] and 0 <= z < w.W.shape[2]):
        return False
    n = w.mats[w.W[x, y, z]]
    if n == "air" or n.startswith(("plant_", "candle", "cobweb", "L:")) or "carpet" in n:
        return False
    return True


def inside(w, items, out, tag, small, picks, eye_h=1.7, near=(4, 9), extra=1):
    """eye-level views of chosen loot spots: stand a few blocks off on open ground and look at the chest"""
    chests = [it for it in items if it[0] == "chest"]
    done = 0
    for idx in picks:
        if idx >= len(chests):
            continue
        _, tx, ty, tz = chests[idx]
        best = None
        # tight corners get a second, closer try
        for lo in (near[0], 2):
            if best is not None:
                break
            for dx in range(-near[1], near[1] + 1):
              for dz in range(-near[1], near[1] + 1):
                d2 = dx * dx + dz * dz
                if not lo ** 2 <= d2 <= near[1] ** 2:
                    continue
                ex, ez = tx + dx, tz + dz
                for ey in range(ty - 3, ty + 4):
                    if _solid(w, ex, ey - 1, ez) and not _solid(w, ex, ey, ez) and not _solid(w, ex, ey + 1, ez) \
                            and not _solid(w, ex, ey + 2, ez):
                        break
                else:
                    continue
                a = np.array((ex + 0.5, ey + eye_h, ez + 0.5))
                b = np.array((tx + 0.5, ty + (0.6 if lo == near[0] else 1.05), tz + 0.5))
                ok = True
                for t in np.linspace(0.05, 0.92, 40):
                    p = a + (b - a) * t
                    if _solid(w, int(np.floor(p[0])), int(np.floor(p[1])), int(np.floor(p[2]))):
                        ok = False
                        break
                if not ok:
                    continue
                # prefer a mid distance with things around the chest in view
                score = -abs(d2 - 26) + 0.4 * (ey - ty)
                if best is None or score > best[0]:
                    best = (score, a, b)
        if best is None:
            print("no view for chest", idx, (tx, ty, tz))
            continue
        _, a, b = best
        d = b - a
        a2 = a - d / np.linalg.norm(d) * 0.3
        cam = {"eye": tuple(a2), "target": tuple(b + np.array((0, 0.3, 0))), "fov": 70}
        r = 14
        G_ = vd.DetailGrid(w, res=16, box=(int(min(a[0], b[0])) - r, int(max(a[0], b[0])) + r,
                                          int(min(a[1], b[1])) - 4, int(max(a[1], b[1])) + 20,
                                          int(min(a[2], b[2])) - r, int(max(a[2], b[2])) + r))
        W, H = (480, 300) if small else (1280, 800)
        im = vd.render(G_, cam, W, H, amb=0.55, interior_floor=0.4, fog=260, exposure=1.2, ss=1 if small else 2)
        done += 1
        _save(im, out, f"{tag}_inside_{done}.png")
        print("cam", cam, "chest", (tx, ty, tz), flush=True)


def main():
    args = sys.argv[1:]
    out = args.pop(0)
    what = args.pop(0)
    small = "--small" in args
    dump = args[args.index("--dump") + 1] if "--dump" in args else os.path.join(ROOT, "run-server", "structdump")
    picks = [int(v) for v in args[args.index("--picks") + 1].split(",")] if "--picks" in args else [0, 2, 4]
    only = [a for a in args if a in ("overview", "plan", "inside")] or ["overview", "plan", "inside"]
    os.makedirs(out, exist_ok=True)
    sc.below_normal()
    if what == "naga":
        w, items, box = naga_world()
        tag = "naga"
    else:
        name = {"hedge": "hedge_maze", "labyrinth": "labyrinth_hall"}[what]
        w, items, box = dump_world(os.path.join(dump, name + ".txt"))
        tag = what
    print(tag, "chests", sum(i[0] == "chest" for i in items), "spawners", sum(i[0] == "spawner" for i in items),
          flush=True)
    if "overview" in only:
        overview(w, box, out, tag, small)
    if "plan" in only:
        plan(w, items, box, out, tag, small, roofless=(what == "labyrinth"))
    if "inside" in only:
        if what == "labyrinth":
            # the middle room is Twilight Forest's own; show the hall ring chests, outermost first
            cx, cz = (box[0] + box[1]) / 2, (box[4] + box[5]) / 2
            items = sorted(items, key=lambda it: -((it[1] - cx) ** 2 + (it[3] - cz) ** 2))
            picks = [0, 1, 2] if "--picks" not in args else picks
        inside(w, items, out, tag, small, picks)


if __name__ == "__main__":
    main()
