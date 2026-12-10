"""Pictures of the Lich Tower interior options: a cut-away section and an eye-level view inside, per option.

    python tools/lich_interior_views.py OUT_DIR [atrium rooms ruin tf] [--small] [--only section|inside]

Render-only extras (skulls, beds, vines, carpets drawn as rugs on the floor) live here, the builder stays untouched.
"""
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import struct_a_common as sc  # noqa: E402
import struct_a_lich as L  # noqa: E402

vr = sc.vr
vr.SPECIAL.update({
    "skeleton_skull": ("bone_block_side", "bone_block_side", (0.95, 0.93, 0.85)),
    "red_bed": ("red_wool", "oak_planks", None),
    "vine": ("vine", "vine", (0.42, 0.62, 0.26)),
    "soul_soil": ("soul_soil", "soul_soil", None),
    "coarse_dirt": ("coarse_dirt", "coarse_dirt", None),
    "iron_chain": ("iron_block", "iron_block", (0.38, 0.40, 0.44)),
    "soul_lantern": ("soul_lantern", "soul_lantern", None),
})
RUGS = {"red_carpet": "red_wool", "brown_carpet": "brown_wool", "purple_carpet": "purple_wool",
        "moss_carpet": "moss_block"}
for c, t in RUGS.items():
    vr.SPECIAL["rug_" + c] = (t, t, None)
_shape1 = vr.shape


def _shape(mat):
    b, kind = vr.base_of(mat)
    if kind == "full" and b == "skeleton_skull":
        s = np.zeros((2, 2, 2), bool)
        s[0, 0, 0] = True
        return s
    if kind == "full" and b == "red_bed":
        s = np.zeros((2, 2, 2), bool)
        s[:, 0, :] = True
        return s
    return _shape1(mat)


vr.shape = _shape

C, G = L.C, L.G
OPTS = {"atrium": "opt1_atrium", "rooms": "opt2_rooms", "ruin": "opt3_ruin", "tf": "opt4_tf"}
SECTION = {"eye": (C + 40, G + 45, C + 95), "target": (C, G + 42, C), "fov": 55, "amb": 0.5,
           "interior_floor": 0.35, "fog": 600, "cut": [(0, 220, G + 3, C, 220)]}
INSIDE = {
    "atrium": {"eye": (C + 3, G + 4.6, C + 6), "target": (C - 3, G + 24, C - 8), "fov": 86},
    "rooms": {"eye": (C - 6.9, G + 10.7, C + 9.4), "target": (C - 1, G + 9.4, C + 11.5), "fov": 88},
    "ruin": {"eye": (C + 1, G + 36.2, C + 8), "target": (C + 10, G + 30, C - 3), "fov": 84},
    "tf": {"eye": (C + 4, G + 27, C + 6), "target": (C - 7, G + 21, C - 9), "fov": 84},
}

# one storey seen from above with everything over it lifted off, for the options whose point is the floor plan
PLAN = {"rooms": G + 16, "ruin": G + 32}


def prep_rugs(w):
    """carpets become a coloured top half on the floor block below (a sixteenth-thick layer is lost on the
    half-block grid; the lower half keeps the floor so ceilings don't turn red) -> [(x, y, z, floor id)]"""
    rugs = []
    for c in RUGS:
        i = w.mi.get(c)
        if i is None:
            continue
        for x, y, z in np.argwhere(w.W == i):
            w.W[x, y, z] = 0
            if w.W[x, y - 1, z]:
                rugs.append((x, y - 1, z, int(w.W[x, y - 1, z])))
                w.W[x, y - 1, z] = w.m("rug_" + c)
    return rugs


def render(w, cam, Wpx, Hpx, rugs):
    grid0 = vr.Grid

    def grid(world):
        g = grid0(world)
        present = list(np.unique(world.W)[np.unique(world.W) > 0])
        for x, y, z, m in rugs:
            if m in present and world.W[x, y, z]:
                g.v[2 * x:2 * x + 2, 2 * y, 2 * z:2 * z + 2] = present.index(m) + 1
        return g
    cam = dict(cam)
    kw = {k: cam.pop(k) for k in ("fog", "amb", "interior_floor", "exposure", "sun") if k in cam}
    keep = w.W.copy()
    for x0, x1, y0, z0, z1 in cam.pop("cut", []):   # no clearing round the eye: eye-level shots sit in open air
        w.W[max(x0, 0):x1, y0:, max(z0, 0):z1] = 0
    try:
        g = grid(w)
    finally:
        w.W = keep
    return vr.render_view(g, cam, W=Wpx, H=Hpx, **kw)


def main():
    args = sys.argv[1:]
    out = args.pop(0)
    small = "--small" in args
    only = args[args.index("--only") + 1] if "--only" in args else None
    names = [a for a in args if a in OPTS] or list(OPTS)
    os.makedirs(out, exist_ok=True)
    sc.below_normal()
    for nm in names:
        L.INTERIOR = nm
        w, _ = L.build_A()
        rg = prep_rugs(w)
        if only in (None, "section"):
            im = render(w, SECTION, *((300, 490) if small else (760, 1240)), rg)
            im.save(os.path.join(out, f"{OPTS[nm]}_section.png"))
        if only in (None, "inside"):
            cam = dict(INSIDE[nm], amb=0.5, interior_floor=0.35, fog=400, exposure=1.25)
            im = render(w, cam, *((480, 300) if small else (1280, 800)), rg)
            im.save(os.path.join(out, f"{OPTS[nm]}_inside.png"))
        if only in (None, "plan") and nm in PLAN:
            f = PLAN[nm]
            cam = {"eye": (C + 22, f + 36, C + 34), "target": (C, f, C + 1), "fov": 46, "amb": 0.5,
                   "interior_floor": 0.35, "fog": 600, "cut": [(0, 230, f + 5, 0, 230)]}
            im = render(w, cam, *((480, 360) if small else (1200, 900)), rg)
            im.save(os.path.join(out, f"{OPTS[nm]}_plan.png"))
        print("done", nm, flush=True)


if __name__ == "__main__":
    main()
