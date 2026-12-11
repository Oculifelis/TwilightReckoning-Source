"""Export the revamped boss structures as structure template tiles plus a palette per structure.

    python tools/export_struct.py [name ...]        (no names: every structure in struct_final.STRUCTS)

For each structure and variant, writes
    src/main/resources/data/twilightreckoning/structure/<name>/<variant>/t_<i>_<j>_<k>.nbt
and once per run
    src/main/java/dev/twilightreckoning/world/BlueprintLayouts.java   tile offsets from the structure centre
    src/main/resources/data/twilightreckoning/twilightreckoning_palette/<name>.json   role -> default block

Blockouts are built in block roles. Every role is exported as its default block, and the palette file names that
default, so the game can map it back to the role and swap in the blocks a datapack lists for it.

Terrain is left out: the blockout's own ground is snapshot when its ground function returns and every cell equal to
it is dropped, except a thin band of design ground under the footprint and the air above it, which clears the real
ground and its trees inside the structure.
"""
import json
import math
import os
import sys

import nbtlib
import numpy as np
from nbtlib import Compound, Int, List, String
from scipy import ndimage

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402

DATA_VERSION = 4790
TX, TY, TZ = 32, 48, 32
VOID = 0xFFFF
OUT = os.path.join(ROOT, "src/main/resources/data/twilightreckoning/structure")
PAL_OUT = os.path.join(ROOT, "src/main/resources/data/twilightreckoning/twilightreckoning_palette")
JAVA = os.path.join(ROOT, "src/main/java/dev/twilightreckoning/world/BlueprintLayouts.java")
KNOWN = set(open(os.path.join(HERE, "data", "known_ids.txt")).read().split())
OPP = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}
SIDES = (("east", (1, 0)), ("west", (-1, 0)), ("south", (0, 1)), ("north", (0, -1)))

# render stand-in names used by the blockout kits -> game blocks
REN = {
    "hedge": "twilightforest:hedge", "hedge_dark": "twilightforest:hedge", "nagastone": "twilightforest:nagastone",
    "aurora_0": "twilightforest:aurora_block", "aurora_1": "twilightforest:aurora_block",
    "aurora_2": "twilightforest:aurora_block", "aurora_3": "twilightforest:aurora_block",
    "aurora_4": "twilightforest:aurora_block", "castle_brick": "twilightforest:castle_brick",
    "castle_brick_worn": "twilightforest:worn_castle_brick", "deadrock": "twilightforest:deadrock",
    "lit_window": "minecraft:yellow_stained_glass", "dark_window": "minecraft:black_stained_glass",
    "redstone_lamp_on": "minecraft:redstone_lamp", "chain_link": "minecraft:iron_chain",
    "rune": "minecraft:chiseled_polished_blackstone", "phylactery": "minecraft:sea_lantern",
    "candle": "minecraft:white_candle", "spawner": "minecraft:air", "glow_lichen_wall": "minecraft:glow_lichen",
}
DEFAULT_PROPS = {
    "minecraft:white_candle": {"candles": "1", "lit": "true", "waterlogged": "false"},
    "minecraft:redstone_lamp": {"lit": "true"},
    "minecraft:campfire": {"lit": "true", "facing": "north", "signal_fire": "false", "waterlogged": "false"},
    "minecraft:soul_campfire": {"lit": "true", "facing": "north", "signal_fire": "false", "waterlogged": "false"},
    "minecraft:iron_chain": {"axis": "y", "waterlogged": "false"},
    "minecraft:water": {"level": "0"}, "minecraft:lava": {"level": "0"},
    "minecraft:moss_carpet": {}, "minecraft:snow": {"layers": "1"},
}
THIN_IDS = ("air", "candle", "lantern", "chain", "torch", "cobweb", "fence", "bars", "glass", "carpet", "leaves",
            "campfire", "water", "lava", "fire", "roots", "slab", "stairs", "wall", "spawner", "snow")


SHAPE_FALLBACK = {("moss_block", "slab"): "minecraft:moss_carpet"}


class Ctx:
    """one structure variant being exported: role table, names and the grid"""

    def __init__(self, roles, shapes):
        self.roles = roles            # role -> default block id
        self.shapes = shapes          # "role:stairs" -> id (overrides)
        self.missing = set()

    def base_id(self, base):
        if base.startswith("@"):
            return self.roles[base[1:]]
        if base in REN:
            return REN[base]
        return base if ":" in base else "minecraft:" + base

    def shape_id(self, base, shape):
        """stairs / slab / wall block for a role or a plain stair base"""
        if base.startswith("@"):
            role = base[1:]
            if f"{role}:{shape}" in self.shapes:
                return self.shapes[f"{role}:{shape}"]
            full = self.roles[role]
            ns, p = full.split(":")
            cands = [p + "_" + shape, p[:-1] + "_" + shape if p.endswith("s") else None,
                     p.replace("_planks", "") + "_" + shape, p.replace("bricks", "brick") + "_" + shape]
            for c in cands:
                if c and f"{ns}:{c}" in KNOWN:
                    return f"{ns}:{c}"
            fb = self.shapes.get(f"*:{shape}", f"minecraft:stone_brick_{shape}")
            self.missing.add(f"{role}:{shape} -> {fb}")
            return fb
        full = self.base_id(base)
        ns, p = full.split(":")
        for c in (p + "_" + shape, p[:-1] + "_" + shape if p.endswith("s") else None, p.replace("_planks", "") + "_" + shape):
            if c and f"{ns}:{c}" in KNOWN:
                return f"{ns}:{c}"
        fb = SHAPE_FALLBACK.get((p, shape), f"minecraft:stone_brick_{shape}")
        self.missing.add(f"{base}:{shape} -> {fb}")
        return fb


class Grid:
    def __init__(self, U, names):
        self.U, self.names = U, names

    def get(self, x, y, z):
        if 0 <= x < self.U.shape[0] and 0 <= y < self.U.shape[1] and 0 <= z < self.U.shape[2]:
            v = self.U[x, y, z]
            return None if v == VOID else self.names[v]
        return None


def thin(n):
    return n is None or n == "air" or any(t in n for t in THIN_IDS) or n.startswith(("S:", "L:", "W:", "B:", "N:", "P:"))


def state(ctx, g, x, y, z):
    """(block id, properties) for the cell"""
    n = g.get(x, y, z)
    if n == "air":
        return "minecraft:air", {}
    if n.startswith("S:"):
        _, base, facing, half = n.split(":")
        bid = ctx.shape_id(base, "stairs")
        if "nagastone_stairs" in bid:
            return bid, {"facing": facing, "half": half}
        return bid, {"facing": facing, "half": half, "shape": "straight", "waterlogged": "false"}
    if n.startswith("L:"):
        _, base, typ = n.split(":")
        bid = ctx.shape_id(base, "slab")
        return bid, ({"type": typ, "waterlogged": "false"} if bid.endswith("_slab") else {})
    if n.startswith("W:"):
        sides = {k: ("low" if not thin(g.get(x + a, y, z + b)) or (g.get(x + a, y, z + b) or "").startswith("W:")
                     else "none") for k, (a, b) in SIDES}
        straight = (sides["east"] == sides["west"] == "low" and sides["north"] == sides["south"] == "none") or \
                   (sides["north"] == sides["south"] == "low" and sides["east"] == sides["west"] == "none")
        up = "false" if straight and g.get(x, y + 1, z) in (None, "air") else "true"
        return ctx.shape_id(n[2:], "wall"), {**sides, "up": up, "waterlogged": "false"}
    if n.startswith("B:"):
        normal = n.split(":")[2]
        span = ("north", "south") if normal in ("west", "east") else ("east", "west")
        p = {k: "true" if (k in span or not thin(g.get(x + a, y, z + b))) else "false" for k, (a, b) in SIDES}
        p["waterlogged"] = "false"
        return "minecraft:iron_bars", p
    if n.startswith("N:"):
        _, wool, side = n.split(":")
        top = y
        while g.get(x, top + 1, z) == n:
            top += 1
        dx, dz = dict(SIDES)[side]
        if (top - y) % 2 or thin(g.get(x + dx, y, z + dz)):
            return "minecraft:air", {}
        return f"minecraft:{wool[:-5]}_wall_banner", {"facing": OPP[side]}
    if n.startswith("P:"):
        kind, side = n[2:].rsplit(":", 1)
        if kind.startswith("painting/"):
            return "minecraft:air", {}
        if kind == "vine":   # side: the wall it hangs on; up when a solid block is overhead
            p = {k: "true" if k == side else "false" for k, _ in SIDES}
            p["up"] = "false" if thin(g.get(x, y + 1, z)) else "true"
            return "minecraft:vine", p
        return f"minecraft:{kind}", {"facing": OPP[side], "half": "bottom", "open": "true", "powered": "false",
                                    "waterlogged": "false"}
    if n.startswith("leaves_"):
        return f"minecraft:{n[7:]}_leaves", {"distance": "1", "persistent": "true", "waterlogged": "false"}
    if n.startswith("log_"):
        return f"minecraft:{n[4:]}_log", {"axis": axis_of(g, x, y, z, n)}
    if n.startswith("candle_"):   # candle_<colour>_<count>: a lit cluster
        _, col, cnt = n.split("_")
        return f"minecraft:{col}_candle", {"candles": cnt, "lit": "true", "waterlogged": "false"}
    bid = ctx.base_id(n)
    if bid.endswith("_leaves"):
        return bid, {"distance": "1", "persistent": "true", "waterlogged": "false"}
    if bid.endswith(("_log", "_thorns", "_pillar", "_wood", "_stem")) or bid in ("minecraft:bone_block", "minecraft:hay_block"):
        props = {"axis": axis_of(g, x, y, z, n)}
        if bid.endswith("_thorns"):
            props = {"axis": props["axis"]}
        return bid, props
    if bid in ("minecraft:lantern", "minecraft:soul_lantern"):
        above, below = g.get(x, y + 1, z), g.get(x, y - 1, z)
        hanging = (below in (None, "air")) and above not in (None, "air")
        return bid, {"hanging": "true" if hanging else "false", "waterlogged": "false"}
    if bid.endswith("_slab"):
        return bid, {"type": "bottom", "waterlogged": "false"}
    if bid.endswith("glass_pane"):   # joins walls, other panes and bars beside it
        p = {k: "true" if not thin(g.get(x + a, y, z + b)) or any(
            t in (g.get(x + a, y, z + b) or "") for t in ("glass", "window", "bars", "B:")) else "false"
            for k, (a, b) in SIDES}
        p["waterlogged"] = "false"
        return bid, p
    if bid == "twilightforest:wrought_iron_fence":
        # its sides (north_fence.., none/middle/bottom/top/full) and post hang on the fences above and below; the
        # game works them out itself when the tile is placed (templates are placed with neighbour shape updates)
        return bid, {"waterlogged": "false"}
    if bid.endswith("_fence"):
        p = {k: "true" if not thin(g.get(x + a, y, z + b)) or "fence" in (g.get(x + a, y, z + b) or "") else "false"
             for k, (a, b) in SIDES}
        if bid.startswith("minecraft:"):
            p["waterlogged"] = "false"
        return bid, p
    return bid, dict(DEFAULT_PROPS.get(bid, {}))


def axis_of(g, x, y, z, n):
    if g.get(x, y + 1, z) == n or g.get(x, y - 1, z) == n:
        return "y"
    if g.get(x + 1, y, z) == n or g.get(x - 1, y, z) == n:
        return "x"
    if g.get(x, y, z + 1) == n or g.get(x, y, z - 1) == n:
        return "z"
    return "y"


# ------------------------------------------------------------------ building
def snapshot_after(module, fname):
    """wrap module.fname so the world's cells are copied as terrain when it returns"""
    f = getattr(module, fname)

    def wrapped(w, *a, **k):
        r = f(w, *a, **k)
        w._T = w.W.copy()
        return r
    setattr(module, fname, wrapped)


def to_roles(w, roles):
    """struct_b style worlds hold bare role names: rename them to @role tokens"""
    out = []
    for m in w.mats:
        parts = m.split(":")
        if len(parts) > 1 and parts[0] in ("S", "L", "W"):
            if parts[1] in roles:
                parts[1] = "@" + parts[1]
            out.append(":".join(parts))
        else:
            out.append("@" + m if m in roles else m)
    w.mats = out


def strip(w, T, ground_band=2, clear_above=6, bury=False):
    """VOID everything that is just the blockout's ground; keep a ground band and clear air in the footprint"""
    U = w.W
    S = U != T
    role_ids = [i for i, n in enumerate(w.mats) if n.startswith("@") or ":@" in n]
    built = S & (np.isin(U, role_ids) | ((U == 0) & (T != 0)))
    struct_cols = built.any(axis=1)
    fp = ndimage.binary_fill_holes(ndimage.binary_dilation(struct_cols, iterations=2))
    ys = np.arange(U.shape[1])[None, :, None]
    solid = S & (U != 0)
    big = U.shape[1] + 1
    lo = np.where(solid, ys, big).min(axis=1)
    hi = np.where(solid, ys, -1).max(axis=1)
    H = w._H
    keep = S.copy()
    span = (ys >= lo[:, None, :]) & (ys <= hi[:, None, :]) & (U == 0) & (T == 0)
    keep |= span
    if not bury:
        Hb = H[:, None, :]
        top = np.maximum(hi, H + clear_above)[:, None, :]
        keep |= fp[:, None, :] & (ys > Hb - ground_band) & (ys <= Hb)          # design ground band
        keep |= fp[:, None, :] & (ys > Hb) & (ys <= top) & (U == 0)           # clear the real ground above it
    keep &= fp[:, None, :]
    return np.where(keep, U, VOID).astype(np.uint16), fp


def drop_scraps(V, names, ay):
    """VOID bits of scenery (trees, snow, ground; no role blocks) that the footprint edge cut off from everything
    standing on the ground, so no stray block is left hanging in the air"""
    fluid = [i for i, n in enumerate(names) if n in ("water", "lava") or n.endswith((":water", ":lava"))]
    solid = (V != VOID) & (V != 0) & ~np.isin(V, fluid)
    lab, _ = ndimage.label(solid)
    grounded = set(np.unique(lab[:, :ay + 1, :])) - {0}
    scenery = [i for i, n in enumerate(names) if "@" not in n]
    dropped = 0
    for lb in set(np.unique(lab[solid])) - grounded:
        part = lab == lb
        if np.isin(V[part], scenery).all():
            V[part] = VOID
            dropped += int(part.sum())
    if dropped:
        print(f"   dropped {dropped} loose scenery blocks")


def write_template(path, ctx, V, g, origin, extras):
    nz = np.argwhere(V != VOID)
    if not len(nz):
        return None
    lo, hi = nz.min(axis=0), nz.max(axis=0) + 1
    V = V[lo[0]:hi[0], lo[1]:hi[1], lo[2]:hi[2]]
    ox, oy, oz = origin[0] + lo[0], origin[1] + lo[1], origin[2] + lo[2]
    palette, pidx, blocks = [], {}, []
    for i, j, k in np.argwhere(V != VOID):
        x, y, z = ox + i, oy + j, oz + k
        nbt = None
        if (x, y, z) in extras:
            name, props, nbt = extras[(x, y, z)]
        else:
            name, props = state(ctx, g, x, y, z)
        key = (name, tuple(sorted(props.items())))
        if key not in pidx:
            pidx[key] = len(palette)
            entry = {"Name": String(name)}
            if props:
                entry["Properties"] = Compound({a: String(b) for a, b in props.items()})
            palette.append(Compound(entry))
        b = {"pos": List[Int]([Int(i), Int(j), Int(k)]), "state": Int(pidx[key])}
        if nbt is not None:
            b["nbt"] = nbt
        blocks.append(Compound(b))
    root = Compound({"DataVersion": Int(DATA_VERSION), "size": List[Int]([Int(s) for s in V.shape]),
                     "palette": List[Compound](palette), "blocks": List[Compound](blocks), "entities": List[Compound]([])})
    os.makedirs(os.path.dirname(path), exist_ok=True)
    nbtlib.File(root).save(path, gzipped=True)
    return (ox, oy, oz), V.shape, len(blocks)


def tile_origin(w, spec):
    """the low corner of the tile grid export_variant will cut this built world into"""
    V, fp = strip(w, w._T, bury=spec.get("bury", False))
    drop_scraps(V, w.mats, int(np.median(w._H[fp])))
    return np.argwhere(V != VOID).min(axis=0)


BED_STEP = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}


def split_beds(extras, lo):
    """foot positions of beds whose two halves fall in different tiles"""
    def tile(p):
        return ((p[0] - lo[0]) // TX, (p[1] - lo[1]) // TY, (p[2] - lo[2]) // TZ)
    out = []
    for p, (bid, props, _) in extras.items():
        if bid.endswith("_bed") and props.get("part") == "foot":
            a, b = BED_STEP[props["facing"]]
            if tile(p) != tile((p[0] + a, p[1], p[2] + b)):
                out.append(p)
    return out


def keep_beds_whole(V, g, extras, lo, label):
    """Tiles are placed one by one and the game drops a bed half whose other half is not there yet. Builders keep
    beds inside one tile; one that is still cut by a tile edge is left out here rather than shipped broken."""
    for p in split_beds(extras, lo):
        a, b = BED_STEP[extras[p][1]["facing"]]
        for c in (p, (p[0] + a, p[1], p[2] + b)):
            extras.pop(c, None)
            V[c] = 0
        print(f"   {label}: bed at {p} cut by a tile edge, left out")


def export_variant(name, var, spec, layouts, used_ids):
    w, extras_fn = spec["build"]()
    T = getattr(w, "_T", None)
    if T is None:
        raise SystemExit(f"{name}/{var}: no terrain snapshot")
    if w.W.shape != T.shape:
        raise SystemExit("shape changed")
    ctx = Ctx(spec["roles"], spec.get("shapes", {}))
    V, fp = strip(w, T, bury=spec.get("bury", False))
    g = Grid(V, w.mats)
    extras = extras_fn(w, V, g) if extras_fn else {}
    for (x, y, z) in extras:
        if V[x, y, z] == VOID:
            V[x, y, z] = 0
    cx, cz = spec["centre"]
    ay = int(np.median(w._H[fp]))
    drop_scraps(V, w.mats, ay)
    out_dir = os.path.join(OUT, name, var)
    if os.path.isdir(out_dir):
        for f in os.listdir(out_dir):
            os.remove(os.path.join(out_dir, f))
    nz = np.argwhere(V != VOID)
    lo, hi = nz.min(axis=0), nz.max(axis=0) + 1
    keep_beds_whole(V, g, extras, lo, f"{name}/{var}")
    tiles = []
    for i, x0 in enumerate(range(lo[0], hi[0], TX)):
        for j, y0 in enumerate(range(lo[1], hi[1], TY)):
            for k, z0 in enumerate(range(lo[2], hi[2], TZ)):
                blk = V[x0:x0 + TX, y0:y0 + TY, z0:z0 + TZ]
                sub = {p: e for p, e in extras.items()
                       if x0 <= p[0] < x0 + TX and y0 <= p[1] < y0 + TY and z0 <= p[2] < z0 + TZ}
                tn = f"t_{i}_{j}_{k}"
                r = write_template(os.path.join(out_dir, tn + ".nbt"), ctx, blk, g, (x0, y0, z0), sub)
                if r:
                    (ox, oy, oz), size, n = r
                    ground = oy <= ay + 2 and oy + size[1] >= ay - 3
                    tiles.append((f"{name}/{var}/{tn}", ox - cx, oy - ay, oz - cz, ground))
    layouts[f"{name}/{var}"] = tiles
    for n in set(w.mats):
        try:
            if n.startswith(("S:", "L:", "W:", "B:", "N:", "P:", "leaves_", "log_")):
                continue
            used_ids.add(f"minecraft:{n.split('_')[1]}_candle" if n.startswith("candle_") else ctx.base_id(n))
        except KeyError:
            pass
    unknown = sorted(i for i in used_ids if i not in KNOWN and i != "minecraft:air")
    print(f"{name}/{var}: {len(tiles)} tiles, size {hi - lo}, anchor y {ay}, shape fallbacks {sorted(ctx.missing)}")
    if unknown:
        print("   UNKNOWN ids:", unknown)


def write_palette(name, spec):
    roles = {}
    seen = {}
    for role, bid in spec["roles"].items():
        if bid in seen or bid == "minecraft:air":
            continue
        seen[bid] = role
        roles[role] = {"default": bid, "blocks": spec.get("mix", {}).get(role, [])}
    os.makedirs(PAL_OUT, exist_ok=True)
    with open(os.path.join(PAL_OUT, name + ".json"), "w", newline="\n") as f:
        json.dump({"roles": roles}, f, indent=2)
        f.write("\n")


def write_java(layouts):
    lines = ["package dev.twilightreckoning.world;", "", "import java.util.List;", "import java.util.Map;", "",
             "/** Tile offsets of each revamped structure variant from its centre and ground. Written by tools/export_struct.py. */",
             "public final class BlueprintLayouts {",
             "    public record Tile(String name, int dx, int dy, int dz, boolean ground) {}", "",
             "    public static final Map<String, List<Tile>> VARIANTS = Map.ofEntries("]
    ents = []
    for key in sorted(layouts):
        tl = ",\n".join(f'            new Tile("{t[0]}", {t[1]}, {t[2]}, {t[3]}, {str(t[4]).lower()})' for t in layouts[key])
        ents.append(f'        Map.entry("{key}", List.of(\n{tl}))')
    lines.append(",\n".join(ents))
    lines += ["    );", "", "    private BlueprintLayouts() {}", "}", ""]
    with open(JAVA, "w", newline="\n") as f:
        f.write("\n".join(lines))


def main():
    bk.World.forest = lambda self, *a, **k: None
    import struct_final as sf
    names = sys.argv[1:] or list(sf.STRUCTS)
    layouts = {}
    if os.path.exists(JAVA):
        src = open(JAVA).read()
        for key in sf.all_variant_keys():
            if f'"{key}"' in src and key.split("/")[0] not in names:
                layouts[key] = None   # filled below from the old file
    old = parse_java() if layouts else {}
    for k in list(layouts):
        layouts[k] = old.get(k, [])
    for name in names:
        used = set()
        variants = sf.STRUCTS[name]()
        for var, spec in variants.items():
            export_variant(name, var, spec, layouts, used)
        write_palette(name, next(iter(variants.values())))
        if name == "lich":
            sf.write_lich_plan(ROOT)
    write_java(layouts)


def parse_java():
    import re
    src = open(JAVA).read()
    out = {}
    for m in re.finditer(r'Map\.entry\("([^"]+)", List\.of\((.*?)\)\)\)', src, re.S):
        out[m.group(1)] = [(a, int(b), int(c), int(d), e == "true") for a, b, c, d, e in
                           re.findall(r'new Tile\("([^"]+)", (-?\d+), (-?\d+), (-?\d+), (true|false)', m.group(2))]
    return out


if __name__ == "__main__":
    main()
