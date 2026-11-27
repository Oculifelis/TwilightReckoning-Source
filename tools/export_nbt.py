"""Export the Lich Tower (tower_a2.build_A2) as structure templates for the game.

    python tools/export_nbt.py

Writes src/main/resources/data/twilightreckoning/structure/lich_tower/
    body/t_<i>_<j>_<k>.nbt   the shared tower, in tiles of up to 32x48x32
    yard/t_<i>_<j>_<k>.nbt   graveyard, rubble skirt and perimeter wall around the plinth
    gate/g1.nbt g2.nbt g3.nbt  the three gatehouses (cells where the gate builds differ)
    crown.nbt                the arena and roof, with the Lich boss spawner on the arena floor
and src/main/java/dev/twilightreckoning/world/LichTowerLayout.java with each piece's offset.

Terrain is left out: the design terrain (and its forest) is rebuilt on its own and every voxel equal to it is
dropped. Inside a column the structure touches, air between its lowest and highest block is kept so the tower
clears the real ground; everything else is structure_void.
"""
import math
import os
import sys

import nbtlib
import numpy as np
from nbtlib import Compound, Int, List, String

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402

bk.World.forest = lambda self, *a, **k: None   # trees are terrain, not tower
import tower_blockouts as tb  # noqa: E402
import tower_a2 as t  # noqa: E402

C, G, yA = t.C, t.G, t.yA
OUT = os.path.join(ROOT, "src/main/resources/data/twilightreckoning/structure/lich_tower")
JAVA = os.path.join(ROOT, "src/main/java/dev/twilightreckoning/world/LichTowerLayout.java")
DATA_VERSION = 4790
TX, TY, TZ = 32, 48, 32
VOID = 0xFFFF
SPAWNER = "twilightforest:lich_boss_spawner"
OPP = {"north": "south", "south": "north", "east": "west", "west": "east"}


# ------------------------------------------------------------------ worlds
def terrain_world():
    """the design ground exactly as build_A lays it down (terrain and rock outcrops, no trees)"""
    w = bk.World(240, 170, 240, seed=11)

    def hmod(H):
        d = np.hypot(w.XX - C, w.ZZ - C)
        H = H + 8.0 * np.exp(-(d / 30.0) ** 2)
        lane = (np.abs(w.XX - C) < 4) & (w.ZZ > C + 18)
        return np.where(lane, np.minimum(H, H - 0.5), H)

    w.terrain(base=19, amp=3.5, hmod=hmod)
    d = np.hypot(w.XX - C, w.ZZ - C)
    rock = (d < 26) & (bk.hsh(w.XX, 0, w.ZZ, 5) < 0.5) & \
        (bk.ndimage.gaussian_filter(w.rng.normal(size=(240, 240)), 2) > 0.1)
    for x, z in zip(*np.nonzero(rock)):
        w.put(x, w.H[x, z] + 1, z, "mossy_cobblestone" if bk.hsh(x, 1, z) < 0.5 else "stone")
    return w


class Names:
    """one id space for materials across several worlds"""

    def __init__(self):
        self.names, self.idx = ["air"], {"air": 0}

    def remap(self, w):
        lut = np.array([self.add(n) for n in w.mats], np.uint16)
        return lut[w.W]

    def add(self, n):
        if n not in self.idx:
            self.idx[n] = len(self.names)
            self.names.append(n)
        return self.idx[n]


def strip(U, T, hold=None):
    """structure cells of U against terrain T: VOID where U is just ground, air kept inside each column's span.
    Cells in `hold` are kept as they are, ground and air alike, so the tower brings its own footing."""
    S = U != T
    solid = S & (U != 0)
    ys = np.arange(U.shape[1])[None, :, None]
    big = U.shape[1] + 1
    lo = np.where(solid, ys, big).min(axis=1)
    hi = np.where(solid, ys, -1).max(axis=1)
    span = (ys >= lo[:, None, :]) & (ys <= hi[:, None, :])
    keep = S | (span & (U == 0) & (T == 0))
    if hold is not None:
        keep |= hold
    return np.where(keep, U, VOID).astype(np.uint16)


# ------------------------------------------------------------------ block states
STAIR = {"stone_brick", "deepslate_brick", "polished_blackstone_brick", "cobblestone", "mossy_stone_brick",
         "deepslate_tile", "mossy_cobblestone", "dark_oak"}
PLAIN_RENAME = {"candle": ("minecraft:white_candle", {"candles": "1", "lit": "true", "waterlogged": "false"}),
                "rune": ("minecraft:chiseled_polished_blackstone", {}),
                "lit_window": ("minecraft:yellow_stained_glass", {}),
                "dark_window": ("minecraft:black_stained_glass", {}),
                "phylactery": ("minecraft:sea_lantern", {}),
                "chain_link": ("minecraft:iron_block", {}),
                "soul_campfire": ("minecraft:soul_campfire", {"lit": "true", "facing": "north", "signal_fire": "false",
                                                              "waterlogged": "false"}),
                "bone_block": ("minecraft:bone_block", {"axis": "y"}),
                "barrel": ("minecraft:barrel", {"facing": "up", "open": "false"}),
                "brewing_stand": ("minecraft:brewing_stand", {"has_bottle_0": "false", "has_bottle_1": "false",
                                                              "has_bottle_2": "false"}),
                "iron_chain": ("minecraft:iron_chain", {"axis": "y", "waterlogged": "false"})}
THIN = ("air", "candle", "soul_lantern", "iron_chain", "cobweb", "lectern", "brewing_stand", "cauldron",
        "soul_campfire", "phylactery", "dark_window", "lit_window")


def solid(n):
    return n is not None and n not in THIN and not n.startswith(("S:", "L:", "N:", "P:", "leaves_"))


def joins(n):
    return n is not None and (n.startswith(("W:", "B:")) or solid(n))


class Grid:
    def __init__(self, U, names):
        self.U, self.names = U, names

    def get(self, x, y, z):
        if 0 <= x < self.U.shape[0] and 0 <= y < self.U.shape[1] and 0 <= z < self.U.shape[2]:
            return self.names[self.U[x, y, z]]
        return None


def state(g, x, y, z):
    """(block id, properties) or None for a cell that places nothing (entity markers handled apart)"""
    n = g.get(x, y, z)
    if n == "air":
        return "minecraft:air", {}
    if n in PLAIN_RENAME:
        return PLAIN_RENAME[n]
    if n.startswith("S:"):
        _, base, facing, half = n.split(":")
        return f"minecraft:{base}_stairs", {"facing": facing, "half": half, "shape": "straight",
                                            "waterlogged": "false"}
    if n.startswith("L:"):
        _, base, typ = n.split(":")
        if typ == "bottom" and g.get(x, y + 1, z) == "soul_lantern":
            typ = "double"   # a lantern can't stand on a half slab
        return f"minecraft:{base}_slab", {"type": typ, "waterlogged": "false"}
    if n.startswith("W:"):
        sides = {k: ("low" if joins(g.get(x + a, y, z + b)) else "none")
                 for k, (a, b) in (("east", (1, 0)), ("west", (-1, 0)), ("south", (0, 1)), ("north", (0, -1)))}
        straight = (sides["east"] == sides["west"] == "low" and sides["north"] == sides["south"] == "none") or \
                   (sides["north"] == sides["south"] == "low" and sides["east"] == sides["west"] == "none")
        above = g.get(x, y + 1, z)
        up = "false" if straight and (above in (None, "air")) else "true"
        return f"minecraft:{n[2:]}_wall", {**sides, "up": up, "waterlogged": "false"}
    if n.startswith("B:"):
        normal = n.split(":")[2]
        span = ("north", "south") if normal in ("west", "east") else ("east", "west")
        p = {}
        for k, (a, b) in (("east", (1, 0)), ("west", (-1, 0)), ("south", (0, 1)), ("north", (0, -1))):
            p[k] = "true" if (k in span or joins(g.get(x + a, y, z + b))) else "false"
        p["waterlogged"] = "false"
        return "minecraft:iron_bars", p
    if n.startswith("N:"):
        _, wool, side = n.split(":")
        color = wool[:-5]
        top = y
        while g.get(x, top + 1, z) == n:
            top += 1
        dx, dz = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}[side]
        if (top - y) % 2 or not solid(g.get(x + dx, y, z + dz)):
            return "minecraft:air", {}   # every other cell of a tall banner, or nothing to hang on
        return f"minecraft:{color}_wall_banner", {"facing": OPP[side]}
    if n.startswith("P:"):
        kind, side = n[2:].rsplit(":", 1)
        if kind.startswith("painting/"):
            return "PAINTING", {"variant": "minecraft:" + kind.split("/")[1], "facing": OPP[side]}
        return f"minecraft:{kind}", {"facing": OPP[side], "half": "bottom", "open": "true", "powered": "false",
                                    "waterlogged": "false"}
    if n.startswith("leaves_"):
        return f"minecraft:{n[7:]}_leaves", {"distance": "1", "persistent": "true", "waterlogged": "false"}
    if n.startswith("log_"):
        axis = "y"
        if g.get(x + 1, y, z) == n or g.get(x - 1, y, z) == n:
            axis = "x"
        elif g.get(x, y, z + 1) == n or g.get(x, y, z - 1) == n:
            axis = "z"
        if g.get(x, y + 1, z) == n or g.get(x, y - 1, z) == n:
            axis = "y"
        return f"minecraft:{n[4:]}_log", {"axis": axis}
    if n == "soul_lantern":
        above, below = g.get(x, y + 1, z), g.get(x, y - 1, z)
        hanging = above == "iron_chain" or (below in (None, "air") and above not in (None, "air"))
        return "minecraft:soul_lantern", {"hanging": "true" if hanging else "false", "waterlogged": "false"}
    if n in ("lectern", "chiseled_bookshelf"):
        facing = str(bk.toward(x - C, z - C))
        if n == "lectern":
            return "minecraft:lectern", {"facing": facing, "has_book": "false", "powered": "false"}
        return "minecraft:chiseled_bookshelf", {"facing": facing, **{f"slot_{i}_occupied": "false" for i in range(6)}}
    return "minecraft:" + n, {}


def loot_for(g, x, y, z):
    near = set()
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            for dy in (-1, 0, 1):
                near.add(g.get(x + dx, y + dy, z + dz))
    if "brewing_stand" in near or "cauldron" in near:
        return "twilightforest:chests/tower_potion"
    if "chiseled_bookshelf" in near or "bookshelf" in near or "lectern" in near:
        return "twilightforest:chests/tower_library"
    return "twilightforest:chests/tower_room"


# ------------------------------------------------------------------ templates
def write_template(path, V, g, origin, loot_cap):
    """V: VOID-masked id block; g: the full grid for neighbours; origin: design coords of V[0,0,0]"""
    nz = np.argwhere(V != VOID)
    if not len(nz):
        return None
    lo, hi = nz.min(axis=0), nz.max(axis=0) + 1
    V = V[lo[0]:hi[0], lo[1]:hi[1], lo[2]:hi[2]]
    ox, oy, oz = origin[0] + lo[0], origin[1] + lo[1], origin[2] + lo[2]
    palette, pidx, blocks, entities = [], {}, [], []
    floors = {}
    for i, j, k in np.argwhere(V != VOID):
        x, y, z = ox + i, oy + j, oz + k
        if g.names[V[i, j, k]] == SPAWNER:
            name, props = SPAWNER, {}
        else:
            name, props = state(g, x, y, z)
        nbt = None
        if name == "PAINTING":
            name, props = "minecraft:structure_block", {"mode": "data"}
            nbt = Compound({"id": String("minecraft:structure_block"), "mode": String("DATA"),
                            "metadata": String(f"painting {props_variant(g, x, y, z)}")})
        elif name == "minecraft:barrel":
            key = (int(y) // 6, 0)
            if floors.get(key, 0) < loot_cap and bk.hsh(x, y, z, 11) < 0.5:
                floors[key] = floors.get(key, 0) + 1
                nbt = Compound({"id": String("minecraft:barrel"), "LootTable": String(loot_for(g, x, y, z)),
                                "LootTableSeed": nbtlib.Long(int(bk.hsh(x, y, z, 13) * 2 ** 40))})
        elif name == SPAWNER:
            props = {}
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
    root = Compound({
        "DataVersion": Int(DATA_VERSION),
        "size": List[Int]([Int(s) for s in V.shape]),
        "palette": List[Compound](palette),
        "blocks": List[Compound](blocks),
        "entities": List[Compound](entities),
    })
    os.makedirs(os.path.dirname(path), exist_ok=True)
    nbtlib.File(root).save(path, gzipped=True)
    return (ox, oy, oz), V.shape, len(blocks)


def props_variant(g, x, y, z):
    n = g.get(x, y, z)
    kind, side = n[2:].rsplit(":", 1)
    return f"minecraft:{kind.split('/')[1]} {OPP[side]}"


def tiles(V, g, sub, loot_cap, out):
    nz = np.argwhere(V != VOID)
    lo = nz.min(axis=0)
    hi = nz.max(axis=0) + 1
    res = []
    for i, x0 in enumerate(range(lo[0], hi[0], TX)):
        for j, y0 in enumerate(range(lo[1], hi[1], TY)):
            for k, z0 in enumerate(range(lo[2], hi[2], TZ)):
                blk = V[x0:x0 + TX, y0:y0 + TY, z0:z0 + TZ]
                name = f"{sub}/t_{i}_{j}_{k}"
                r = write_template(os.path.join(out, name + ".nbt"), blk, g, (x0, y0, z0), loot_cap)
                if r:
                    res.append((name, r))
    return res


def main():
    names = Names()
    T = names.remap(terrain_world())
    builds = {}
    for gate in ("g1", "g2", "g3"):
        w, _ = t.build_A2(gate)
        builds[gate] = names.remap(w)
        H = w.H
    # footing: inside the yard and under the road, keep the design ground from a few blocks under the surface
    # and the open air above it, so the real ground can neither leave holes under the tower nor poke up into it
    d = np.hypot(np.arange(240)[:, None] - C, np.arange(240)[None, :] - C)
    xs2 = np.arange(240)[:, None]
    zs2 = np.arange(240)[None, :]
    lane = (np.abs(xs2 - C) <= 4) & (zs2 > C) & (zs2 <= t.LEAD_END + 1)
    ys = np.arange(T.shape[1])[None, :, None]
    ring = (d > 20) & (d < 30)
    ya = int(round(float(H[ring].mean())))
    top = np.where(d < 34, G + 11, H + 5)[:, None, :]
    hold = ((d < 34) | lane)[:, None, :] & (ys >= ya - 6) & (ys <= top)
    S = {k: strip(U, T, hold) for k, U in builds.items()}
    D = (S["g1"] != S["g2"]) | (S["g1"] != S["g3"])
    body_all = np.where(D, VOID, S["g1"]).astype(np.uint16)

    # crown: the arena floor and everything above it
    crown = body_all.copy()
    crown[:, :yA - 1, :] = VOID
    body_all[:, yA - 1:, :] = VOID
    # yard: outside the plinth, below the crown, and the road out past the yard gate
    outside = (d > 17.5)[:, None, :] & (ys < G + 12)
    body_all[:, :, :][np.broadcast_to(((d > 36) & ~lane)[:, None, :], body_all.shape)] = VOID
    yard = np.where(outside, body_all, VOID).astype(np.uint16)
    body = np.where(outside, VOID, body_all).astype(np.uint16)

    # the Lich boss spawner: nearest open floor cell in front of the phylactery dais
    U1 = builds["g1"]
    air = names.idx["air"]
    best = None
    for dz in range(3, 12):
        x, y, z = C, yA + 1, C + dz
        if all(U1[x, y + k, z] == air for k in range(4)) and U1[x, y - 1, z] != air:
            best = (x, y, z)
            break
    assert best, "no open arena floor cell for the spawner"
    crown[best] = names.add(SPAWNER)

    # anchor ya (above): mean design ground on the yard ring, matched to the found surface height in game

    for root, _, files in os.walk(OUT):
        for f in files:
            if f.endswith(".nbt"):
                os.remove(os.path.join(root, f))
    pieces = []
    g1 = Grid(U1, names.names)
    for name, r in tiles(body, g1, "body", 2, OUT):
        pieces.append(("BODY", name, r))
    for name, r in tiles(yard, g1, "yard", 0, OUT):
        pieces.append(("YARD", name, r))
    r = write_template(os.path.join(OUT, "crown.nbt"), crown, g1, (0, 0, 0), 2)
    pieces.append(("CROWN", "crown", r))
    gates = []
    for gk in ("g1", "g2", "g3"):
        V = np.where(D, S[gk], VOID).astype(np.uint16)
        r = write_template(os.path.join(OUT, f"gate/{gk}.nbt"), V, Grid(builds[gk], names.names), (0, 0, 0), 1)
        gates.append((gk, r))

    lines = []
    for kind, name, (o, size, n) in pieces:
        lines.append(f'        new Tile("{name}", {o[0] - C}, {o[1] - ya}, {o[2] - C}, Kind.{kind}),')
    glines = []
    for gk, (o, size, n) in gates:
        glines.append(f'        case "{gk}" -> new Tile("gate/{gk}", {o[0] - C}, {o[1] - ya}, {o[2] - C}, Kind.GATE);')
    java = f"""package dev.twilightreckoning.world;

import java.util.List;

/** Piece offsets of the Lich Tower templates from the structure centre and ground. Written by tools/export_nbt.py. */
public final class LichTowerLayout {{
    public enum Kind {{ BODY, YARD, GATE, CROWN }}

    public record Tile(String name, int dx, int dy, int dz, Kind kind) {{
        public int spawnIndex() {{
            return kind == Kind.YARD || kind == Kind.GATE ? 0 : 1;
        }}
    }}

    public static final List<Tile> SHARED = List.of(
{chr(10).join(lines)[:-1]}
    );

    public static Tile gate(String id) {{
        return switch (id) {{
{chr(10).join(glines)}
            default -> throw new IllegalArgumentException("unknown gate " + id);
        }};
    }}

    private LichTowerLayout() {{
    }}
}}
"""
    os.makedirs(os.path.dirname(JAVA), exist_ok=True)
    with open(JAVA, "w", newline="\n") as f:
        f.write(java)
    total = sum(p[2][2] for p in pieces) + sum(g[1][2] for g in gates)
    print(f"{len(pieces)} shared pieces + 3 gates, {total} blocks, anchor y {ya}, spawner at {best}")
    for kind, name, (o, size, n) in pieces:
        print(f"  {name:20s} {kind:5s} at {o} size {size} blocks {n}")
    for gk, (o, size, n) in gates:
        print(f"  gate/{gk:15s} GATE  at {o} size {size} blocks {n}")


if __name__ == "__main__":
    main()
