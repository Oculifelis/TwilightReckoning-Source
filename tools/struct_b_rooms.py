"""Shared bits for the group-b interiors (Dark Tower, Hydra Lair, Knight Stronghold, Thorn Arena): loot chests and
other block-entity items kept in w._items, walk points in w._points, and an offline walk check that mirrors the
game self-test (steps up at most 0.6, drops at most 3.5, never jumps).

    python tools/struct_b_rooms.py [darktower|hydra|stronghold|thorn ...]     walk report for the shipped builds
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from blockout_kit import hsh  # noqa: E402

FACE = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}
N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))

# Twilight Forest loot tables (26.1.2), the ones Twilight Forest itself uses for these places
DT_CACHE, DT_KEY = "twilightforest:chests/darktower_cache", "twilightforest:chests/darktower_key"
SH_CACHE, SH_ROOM = "twilightforest:chests/stronghold_cache", "twilightforest:chests/stronghold_room"
HILL1, HILL2, HILL3 = ("twilightforest:chests/hill_1", "twilightforest:chests/hill_2", "twilightforest:chests/hill_3")
BONES, GRAVE = "twilightforest:chests/just_bones", "twilightforest:chests/graveyard"
TRUNK, CAMP_TENT = "twilightforest:chests/fallen_trunk_loot", "twilightforest:chests/camp_tent"


def init(w):
    if not hasattr(w, "_items"):
        w._items = {}
        w._points = []


def item(w, x, y, z, token, it):
    """a block-entity block: drawn as token, exported from it (kind, ...)"""
    init(w)
    w.put(x, y, z, token)
    w._items[(x, y, z)] = it


def chest(w, x, y, z, table, facing, wood):
    """a Twilight Forest chest with a loot table"""
    item(w, x, y, z, "chest", ("chest", table, facing, wood))


def spawner(w, x, y, z, mob):
    item(w, x, y, z, "spawner", ("spawner", mob))


def block(w, x, y, z, bid, props=None):
    """a block whose state the exporter can't work out itself (facing, wall-hung...): drawn and walked as bid"""
    item(w, x, y, z, bid, ("block", bid, dict(props or {})))


def point(w, name, x, y, z):
    """a place the walk must reach: feet at y"""
    init(w)
    w._points.append((name, x, y, z))


def facing_away(dx, dz):
    """the facing of a block whose front looks along (dx, dz)"""
    return FACE[(dx, dz)]


# ------------------------------------------------------------------ the walk (offline twin of the game self-test)
def collision_top(name):
    """height of a block's collision box top (None: walk through it)"""
    if name is None:
        return None
    if "jar" in name or "candelabra" in name:      # firefly and mason jars stand in the way like a block
        return 1.0
    if name in ("air", "cobweb", "@air", "spawner") or ("fire" in name and "campfire" not in name) or "vine" in name \
            or name.startswith(("N:", "P:")) or "banner" in name or "torch" in name or "roots" in name \
            or name in ("short_grass", "tall_grass", "fern", "dead_bush", "@hazard", "hazard", "lava", "water",
                        "@water", "@lava", "sweet_berry_bush", "@thorn_bud") or "flower" in name \
            or ("mushroom" in name and "block" not in name):
        return None
    if name.startswith("L:"):
        return 0.5 if name.endswith(":bottom") else 1.0
    if "candle" in name:
        return 0.4
    if "carpet" in name:
        return 0.0625
    if "skull" in name:
        return 0.5
    if name.endswith("_bed") or "campfire" in name:
        return 0.5625 if name.endswith("_bed") else 0.4375
    if name == "chest" or name.endswith("_chest"):
        return 0.875
    if name.startswith(("W:", "B:")) or "fence" in name or "bars" in name:
        return 1.5
    return 1.0


def walk(names, start, rise=0.6, drop=3.5, bounds=None):
    """breadth-first walk over standing spots. names(x, y, z) -> block name or None. Returns {(x, z): [feet...]}"""
    cache = {}

    def top(x, y, z):
        k = (x, y, z)
        if k not in cache:
            cache[k] = collision_top(names(x, y, z))
        return cache[k]

    def feet(x, y, z):
        c = top(x, y, z)
        if c is not None and c <= 0.5:
            f = y + c
        elif c is None and top(x, y - 1, z) == 1.0:
            f = y
        else:
            return None
        for yy in range(y + 1, int(f + 1.8) + 1):
            if top(x, yy, z) is not None:
                return None
        return f
    sx, sy, sz = start
    f0 = None
    for y in range(sy + 2, sy - 4, -1):
        f0 = feet(sx, y, sz)
        if f0 is not None:
            break
    if f0 is None:
        raise SystemExit(f"no standing spot at the start {start}")
    seen = {(sx, sz, f0)}
    todo = [(sx, sz, f0)]
    while todo:
        x, z, f = todo.pop()
        for ddx, ddz in N4:
            nx, nz = x + ddx, z + ddz
            if bounds and not (bounds[0] <= nx < bounds[1] and bounds[2] <= nz < bounds[3]):
                continue
            fy = int(f)
            for y in range(fy + 1, fy - 5, -1):
                g = feet(nx, y, nz)
                up = rise
                if g is not None and g == y:   # on top of a bottom stair that climbs the way we walk: one block up
                    b = names(nx, y - 1, nz) or ""
                    if b.startswith("S:") and b.endswith(":bottom") and b.split(":")[-2] == FACE[(ddx, ddz)]:
                        up = 1.0
                if g is not None and f - drop <= g <= f + up:
                    if (nx, nz, g) not in seen:
                        seen.add((nx, nz, g))
                        todo.append((nx, nz, g))
                    break
                c = top(nx, y, nz)
                if c is not None and c > 0.5:
                    break
    out = {}
    for x, z, f in seen:
        out.setdefault((x, z), []).append(f)
    return out


def names_of(w):
    W, mats = w.W, w.mats

    def names(x, y, z):
        if 0 <= x < W.shape[0] and 0 <= y < W.shape[1] and 0 <= z < W.shape[2]:
            v = W[x, y, z]
            if v == 0:
                return None
            n = mats[v]
            return n[1:] if n.startswith("@") else n
        return None
    return names


def walk_report(w, bounds=None):
    init(w)
    pts = w._points
    reach = walk(names_of(w), pts[0][1:], bounds=bounds)
    miss = [n for n, x, y, z in pts if not any(abs(f - y) <= 0.6 for f in reach.get((x, z), []))]
    loot = [(k, it) for k, it in w._items.items() if it[0] == "chest"]
    stuck = [k for k, it in loot if not any(abs(f - k[1]) <= 1.0 for d in N4
                                            for f in reach.get((k[0] + d[0], k[2] + d[1]), []))]
    tables = {}
    for _, it in loot:
        tables[it[1].split("/")[-1]] = tables.get(it[1].split("/")[-1], 0) + 1
    return {"points": len(pts), "missed": miss, "chests": len(loot), "tables": tables, "chest_unreachable": stuck,
            "spawners": sum(1 for it in w._items.values() if it[0] == "spawner"), "spots": sum(map(len, reach.values()))}, reach


def h(x, y, z, s=0):
    return hsh(x, y, z, s)


# ------------------------------------------------------------------ export: block entities and the self-test plan
PLANS = {}     # "name/var" -> (min chests, max chests, [(point name, dx, dy, dz)])
PLAN_JAVA = os.path.join(os.path.dirname(HERE), "src/main/java/dev/twilightreckoning/world/GroupBInteriorPlan.java")


def item_states(items):
    """{(x, y, z): (block id, props, nbt)} for the chests, spawners and placed blocks of w._items"""
    import struct_final as sf
    out = {}
    for (x, y, z), it in items.items():
        if it[0] == "chest":
            out[(x, y, z)] = sf.chest(it[1], x, y, z, it[2], it[3])
        elif it[0] == "spawner":
            out[(x, y, z)] = ("minecraft:spawner", {}, sf.ex.Compound({
                "id": sf.ex.String("minecraft:mob_spawner"),
                "SpawnData": sf.ex.Compound({"entity": sf.ex.Compound({"id": sf.ex.String(it[1])})})}))
        elif it[0] == "block":
            out[(x, y, z)] = (it[1], dict(it[2]), None)
    return out


def extras_with_items(key, base, chest_range, bury=False):
    """the structure's own extras (boss spawner, shields...) plus w._items; records the walk plan for key"""
    def fn(w, V, g):
        import export_struct as ex
        out = base(w, V, g) if base else {}
        out.update(item_states(getattr(w, "_items", {})))
        _, fp = ex.strip(w, w._T, bury=bury)
        ay = int(np.median(w._H[fp]))
        cx, cz = w._centre
        PLANS[key] = (chest_range[0], chest_range[1], [(n, x - cx, y - ay, z - cz) for n, x, y, z in w._points])
        write_plan()
        return out
    return fn


def write_plan():
    import re
    have = {}
    if os.path.exists(PLAN_JAVA):
        for m in re.finditer(r'Map\.entry\("([^"]+)", new Plan\((\d+), (\d+), List\.of\((.*)\)\)\)', open(PLAN_JAVA).read()):
            pts = [(a, int(b), int(c), int(d)) for a, b, c, d in
                   re.findall(r'new Point\("([^"]+)", (-?\d+), (-?\d+), (-?\d+)\)', m.group(4))]
            have[m.group(1)] = (int(m.group(2)), int(m.group(3)), pts)
    have.update(PLANS)
    ents = []
    for key in sorted(have):
        lo, hi, pts = have[key]
        body = ", ".join(f'new Point("{n}", {x}, {y}, {z})' for n, x, y, z in pts)
        ents.append(f'        Map.entry("{key}", new Plan({lo}, {hi}, List.of({body})))')
    lines = ["package dev.twilightreckoning.world;", "", "import java.util.List;", "import java.util.Map;", "",
             "/** Written by tools/struct_b_rooms.py. For the Dark Tower, Hydra Lair, Knight Stronghold and Thorn Arena: how many",
             " *  loot chests each variant holds, and the places a walk from the first point must reach, as offsets from the",
             " *  structure centre (BlueprintPiece.centre()). */",
             "public final class GroupBInteriorPlan {", "    private GroupBInteriorPlan() {}", "",
             "    public record Point(String name, int dx, int dy, int dz) {}", "",
             "    public record Plan(int minChests, int maxChests, List<Point> points) {}", "",
             "    public static final Map<String, Plan> PLANS = Map.ofEntries(", ",\n".join(ents) + ");", "}", ""]
    with open(PLAN_JAVA, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(lines))


# ------------------------------------------------------------------ furniture
SHELF, JAR, CANDELABRA = "twilightforest:canopy_bookshelf", "twilightforest:firefly_jar", "twilightforest:candelabra"
CRATE, CRATE_ALT = "twilightforest:encased_towerwood", "twilightforest:dark_planks"
RACK, UNCRAFT, SMOKER = "twilightforest:dark_drying_rack", "twilightforest:uncrafting_table", "twilightforest:encased_smoker"
MASON = "twilightforest:mason_jar"


def air(w, x, y, z):
    return w.get(x, y, z) in (None, "air")


def solid_below(w, x, y, z):
    n = w.get(x, y - 1, z)
    return n not in (None, "air") and collision_top(n[1:] if n.startswith("@") else n) == 1.0 \
        and not n.startswith(("S:", "W:"))


def place(w, x, y, z, name, need_floor=False):
    if air(w, x, y, z) and (not need_floor or solid_below(w, x, y, z)):
        w.put(x, y, z, name)
        return True
    return False


def place_block(w, x, y, z, bid, props, need_floor=True):
    if air(w, x, y, z) and (not need_floor or solid_below(w, x, y, z)):
        block(w, x, y, z, bid, props)
        return True
    return False


def hang_light(w, x, y_ceiling, z, drop=2, light=JAR):
    """a light on a chain under a ceiling cell"""
    if w.get(x, y_ceiling, z) in (None, "air"):
        return
    for d in range(1, drop + 1):
        if not air(w, x, y_ceiling - d, z):
            return
    for d in range(1, drop):
        w.put(x, y_ceiling - d, z, "chain_link")
    w.put(x, y_ceiling - drop, z, light)


def table(w, x0, x1, z0, z1, y, top="L:@floor:top", leg="@fence", things=(), seed=0):
    """a table on fence legs (slab top), chairs (stairs) along its long sides, small things on top"""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            corner = x in (x0, x1) and z in (z0, z1)
            place(w, x, y, z, leg if corner else top, need_floor=True)
            if not corner:
                pass
    # chairs: backs away from the table
    long_x = (x1 - x0) >= (z1 - z0)
    if long_x:
        for x in range(x0, x1 + 1, 2):
            place(w, x, y, z0 - 1, "S:@floor:north:bottom", True)
            place(w, x, y, z1 + 1, "S:@floor:south:bottom", True)
    else:
        for z in range(z0, z1 + 1, 2):
            place(w, x0 - 1, y, z, "S:@floor:west:bottom", True)
            place(w, x1 + 1, y, z, "S:@floor:east:bottom", True)
    cells = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]
    for i, t in enumerate(things):
        x, z = cells[int(h(x0, y, z0 + i, seed + i) * len(cells))]
        if air(w, x, y + 1, z):
            if isinstance(t, tuple):
                block(w, x, y + 1, z, t[0], t[1])
            else:
                w.put(x, y + 1, z, t)


def wall_run(w, cells, y, kind, inward, seed=0):
    """furniture along a wall. cells: [(x, z)] against the wall; inward: facing that looks into the room"""
    for i, (x, z) in enumerate(cells):
        r = h(x, y, z, seed)
        if kind == "shelves":
            for dy in range(3):
                place(w, x, y + dy, z, SHELF if (dy < 2 or r < 0.8) else JAR, need_floor=(dy == 0))
        elif kind == "crates":
            hgt = 1 + int(r * 3)
            for dy in range(hgt):
                place(w, x, y + dy, z, CRATE if h(x, y + dy, z, seed + 3) < 0.6 else CRATE_ALT, need_floor=(dy == 0))
            if r > 0.85:
                place(w, x, y + hgt, z, "cobweb")
        elif kind == "racks":
            if i % 2 == 0:
                place_block(w, x, y, z, RACK, {"facing": inward})
            elif r < 0.5:
                place(w, x, y, z, CRATE, True)
        elif kind == "bunks":   # a slab bed with a blanket, head at the wall, every third cell
            if i % 3 == 0:
                dx, dz = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}[inward]
                for k in range(2):
                    if place(w, x + dx * k, y, z + dz * k, "L:@floor:bottom", True):
                        pass
                place(w, x, y + 1, z, "@fence")
            elif i % 3 == 1:
                place(w, x, y, z, CRATE if r < 0.5 else "air", True)
        elif kind == "arms":   # the knights' kit: smithing tables, grindstones, crates of spare plate
            if i % 3 == 0:
                place(w, x, y, z, "minecraft:smithing_table", True)
            elif i % 3 == 1:
                place_block(w, x, y, z, "minecraft:grindstone", {"face": "floor", "facing": inward})
            elif r < 0.6:
                place(w, x, y, z, CRATE, True)
                if r < 0.25:
                    place(w, x, y + 1, z, "twilightforest:knightmetal_block")
        elif kind == "lamps":
            if i % 2 == 0:
                place(w, x, y, z, "@trim", True)
                place(w, x, y + 1, z, "@device")
            else:
                place_block(w, x, y, z, SMOKER, {"active": "false"}) if r < 0.4 else place(w, x, y, z, CRATE, True)


# ------------------------------------------------------------------ Dark Tower
QS = ((1, 1), (1, -1), (-1, -1), (-1, 1))      # quarter signs, in the order struct_b_darktower opens them
DT_RUGS = ["red", "gray", "brown", "green", "orange", "brown", "blue", "purple", "black"]
DT_THEMES = [   # (name, wall kinds, middle piece)
    ("guard hall", ("racks", "crates"), "table"),
    ("barracks", ("bunks", "bunks"), "table"),
    ("store", ("crates", "crates"), "crates"),
    ("library", ("shelves", "shelves"), "desk"),
    ("lamp workshop", ("lamps", "crates"), "bench"),
    ("drying room", ("racks", "racks"), "crates"),
    ("quarters", ("bunks", "shelves"), "table"),
    ("study", ("shelves", "lamps"), "desk"),
    ("antechamber", ("racks", "crates"), "table"),
]


def darktower(w, G):
    """storey rooms in the main keep, the climb fixed so every storey and the boss room are reached on foot, a
    lookout room in each wing; one Dark Tower cache chest a storey and one a wing"""
    import struct_b_darktower as m
    C, HALF = m.C, m.HALF
    init(w)
    w._centre = (C, C)
    cf = G + 81
    point(w, "door", C, G + 1, C + HALF + 1)
    # landings at the top of each storey stair, joining it to the floor
    for k in range(8):
        sx, sz = QS[k % 4]
        y = G + 9 * (k + 1)
        for zz in (C + sz * 1,):
            if air(w, C + sx * 10, y, zz):
                w.put(C + sx * 10, y, zz, "@floor")
    # the last flight, from the top storey up into the boss room, through a railed opening in its floor
    for s in range(9):
        x = C - (2 + s)
        for z in (C - 2, C - 3, C - 4):
            w.put(x, G + 73 + s, z, "S:@floor_alt:west:bottom")
            for yy in range(G + 74 + s, min(G + 76 + s, cf + 1)):
                if yy <= cf and not (s == 8):
                    w.put(x, yy, z, "air")
    for x in (C - 7, C - 8, C - 9):
        for z in (C - 1, C - 5):
            w.put(x, cf + 1, z, "@fence")
    for z in range(C - 5, C):
        w.put(C - 7, cf + 1, z, "@fence")
    point(w, "boss room", C - 12, cf + 1, C)

    doors = [(0, None, C + 20, 0, 4), (C + 20, None, None, -4, 3), (None, C + 20, None, -12, 3), (None, C - 20, None, -6, 3)]

    def reserved(x, z, k, up):
        dx, dz = x - C, z - C
        if abs(dx) <= 2 or abs(dz) <= 2:
            return True
        sx, sz = up
        if np.sign(dx) == sx and np.sign(dz) == sz and abs(dx) <= 12 and abs(dz) <= 6:
            return True
        if dz >= 15 and abs(dx) <= 4 or dx >= 15 and abs(dz + 4) <= 3 or dz >= 15 and abs(dx + 12) <= 3                 or dz <= -15 and abs(dx + 6) <= 3:
            return True
        return False

    for k in range(9):
        y = G + 9 * k
        name, kinds, mid = DT_THEMES[k]
        opened = QS[(k - 1) % 4] if k else None
        up = QS[k % 4] if k < 8 else (-1, -1)
        quads = [q for q in QS if q != opened]
        keep = set()
        # the storey's chest: against the outer wall of its first lived-in quarter
        sx, sz = quads[k % len(quads)]
        # storeys 1 to 3 sit at the height of the dark forest canopy, whose leaves grow in through the walls: their
        # chest stands well inside the room instead
        cx_, cz_ = C + sx * (14 if 1 <= k <= 3 else 20), C + sz * (9 + k % 5)
        if 1 <= k <= 3:
            for t in (-1, 1):
                w.put(cx_, y + 1, cz_ + t, "@floor_inlay")      # a pair of crates flanking it
        chest(w, cx_, y + 1, cz_, DT_CACHE, "west" if sx > 0 else "east", "dark")
        keep |= {(cx_ - sx, cz_), (cx_ - 2 * sx, cz_)}
        for qi, (sx, sz) in enumerate(quads):
            for wi, (cells, inward) in enumerate((
                    ([(C + sx * 20, C + sz * t) for t in range(4, 19)], "west" if sx > 0 else "east"),
                    ([(C + sx * t, C + sz * 20) for t in range(4, 19)], "north" if sz > 0 else "south"))):
                cells = [(x, z) for x, z in cells if not reserved(x, z, k, up) and (x, z) not in keep]
                wall_run(w, cells, y + 1, kinds[(wi + qi) % 2], inward, seed=k * 7 + qi)
            mx, mz = C + sx * 12, C + sz * 12
            if mid in ("table", "desk"):
                things = [JAR, (CANDELABRA, {"facing": "north", "on_wall": "false"})] if mid == "desk" else [JAR, MASON]
                table(w, min(mx, mx + sx * 2), max(mx, mx + sx * 2), min(mz, mz + sz), max(mz, mz + sz), y + 1,
                      things=things, seed=k + qi)
                if mid == "desk":
                    for t in range(-1, 4):
                        place(w, mx + sx * t, y + 1, mz + sz * 3, SHELF, True)
                        place(w, mx + sx * t, y + 2, mz + sz * 3, SHELF)
            elif mid == "crates":
                for ddx in range(3):
                    for ddz in range(2):
                        for dy in range(1 + int(h(mx + ddx, y, mz + ddz, k) * 3)):
                            place(w, mx + sx * ddx, y + 1 + dy, mz + sz * ddz, CRATE if dy % 2 == 0 else CRATE_ALT,
                                  need_floor=(dy == 0))
            elif mid == "bench":   # a lamp-maker's bench: smokers, lamps waiting to be fitted, jars of fireflies
                for t in range(4):
                    place(w, mx + sx * t, y + 1, mz, "@trim", True)
                    place(w, mx + sx * t, y + 2, mz, ["@device", MASON, JAR, "@device"][t])
                place_block(w, mx, y + 1, mz + sz * 2, SMOKER, {"active": "false"})
                place_block(w, mx + sx * 3, y + 1, mz + sz * 2, SMOKER, {"active": "false"})
            # a rug under the quarter's middle piece and a heap of the storey's things in its inner corner
            rug = "minecraft:" + DT_RUGS[k] + "_carpet"
            for t in range(-1, 5):
                for u in range(-1, 4):
                    x, z = mx + sx * t, mz + sz * u
                    if not reserved(x, z, k, up):
                        place(w, x, y + 1, z, rug, need_floor=True)
            kx, kz = C + sx * 17, C + sz * 17
            if not any(reserved(kx + sx * a, kz + sz * b, k, up) for a in (0, 1) for b in (0, 1)):
                heap = {"crates": (CRATE, CRATE_ALT, CRATE), "shelves": (SHELF, CRATE, SHELF),
                        "racks": (CRATE_ALT, CRATE, "@trim"), "bunks": (CRATE, CRATE_ALT, CRATE),
                        "lamps": ("@trim", CRATE, "@trim")}[kinds[qi % 2]]
                place(w, kx + sx, y + 1, kz + sz, heap[0], True)
                place(w, kx, y + 1, kz + sz, heap[1], True)
                place(w, kx + sx, y + 1, kz, heap[2], True)
                place(w, kx + sx, y + 2, kz + sz, JAR if k % 2 else MASON)
            hang_light(w, C + sx * 8, y + 9, C + sz * 8)
        hang_light(w, C, y + 9, C, drop=3)
        point(w, f"storey {k} {name}", C, y + 1, C)
    darktower_wings(w, G)


def darktower_wings(w, G):
    """each wing's bridge-level room: a lookout with a chest at the far wall"""
    import struct_b_darktower as m
    C, HALF = m.C, m.HALF
    wings = [((C + HALF + 16, C - 4), 7, G + 36, (1, 0)), ((C - 12, C + HALF + 15), 6, G + 27, (0, 1)),
             ((C - 6, C - HALF - 17), 8, G + 45, (0, -1))]
    for i, ((wx, wz), hw, by, (ax, az)) in enumerate(wings):
        fl = next(y for y in range(by + 1, by - 4, -1) if not air(w, wx, y, wz) and air(w, wx, y + 1, wz)
                  and air(w, wx, y + 2, wz))
        # a step inside the doorway when the bridge deck stands a block over the wing floor
        if by > fl:
            dx0, dz0 = wx - ax * (hw - 2), wz - az * (hw - 2)
            for t in (-1, 0, 1):
                x, z = (dx0, dz0 + t) if ax else (dx0 + t, dz0)
                if air(w, x, fl + 1, z):
                    w.put(x, fl + 1, z, "L:@floor:bottom")
        fx, fz = wx + ax * (hw - 2), wz + az * (hw - 2)
        chest(w, fx, fl + 1, fz, DT_CACHE, FACE[(-ax, -az)], "dark")
        for t in (-2, 2):
            x, z = (fx, fz + t) if ax else (fx + t, fz)
            place(w, x, fl + 1, z, CRATE, True)
            place(w, x, fl + 2, z, JAR)
        point(w, f"wing {i}", wx, fl + 1, wz)


# ------------------------------------------------------------------ Hydra Lair
def hydra(w, C, G):
    """the Hydra's hoard: old kills and what they carried, heaped in nooks round the cave wall"""
    init(w)
    w._centre = (C, C)
    point(w, "mouth", C, G + 1, C + 50)
    nooks(w, (C, G + 1, C + 50), (C, C), 14, 31,
          [(-2.6, HILL3, "mangrove"), (-0.4, HILL3, "mangrove"), (-1.5, BONES, "dark"), (2.6, BONES, "dark")],
          avoid=((math.pi / 2, 0.55),), dress=bone_pile)


# ------------------------------------------------------------------ Knight Stronghold
WALL_ROLE = "wall"
def stronghold_shell(w, m, hall):
    """two side rooms off the inner corridor, a library to the north and a barracks to the south (before to_roles).
    Also reopens the hall doorway: common() cuts it, but the hall's own walls and shield skin were laid over it after."""
    C, F = m.C, m.F
    hx1, hf = hall[1], hall[4]
    for y in range(F + 1, F + 7):
        w.clear(y, w.rect(hx1 + 1, hx1 + 3, C - 2, C + 2))
    # and the corridor's far end: its end wall and shield skin were laid across the shaft foot, sealing the way in
    for y in range(F, F + 7):
        for x in range(m.SX - 4, m.SX + 5):
            for z in range(C - 4, C + 5):
                d = math.hypot(x - m.SX, z - C)
                if 1 < d <= 4 and w.get(x, y, z) in ("wall", "wall_mossy", "wall_cracked", "shield"):
                    w.clear(y, w.rect(x, x, z, z))
    shaft_steps(w, m)
    if hf != F:   # the tourney yard: a landing over the stair head, through the end gallery and its bars
        for y in range(hf + 1, F):
            w.layer(y, w.rect(hx1 - 2, hx1, C - 2, C + 2), WALL_ROLE)
        w.layer(F, w.rect(hx1 - 2, hx1, C - 2, C + 2), "floor")
        for y in (F + 1, F + 2):
            w.clear(y, w.rect(hx1 - 3, hx1, C - 2, C + 2))
    for z0, z1, dz in ((C - 15, C - 7, -5), (C + 7, C + 15, 5)):
        m.box_room(w, C - 3, C + 8, z0, z1, F, 6)
        m.door(w, C + 2, C + dz, F, along="z", wdt=1, h=4, th=2)


def shaft_steps(w, m, n=16):
    """the shaft's spiral, relaid so every step is half a block above the last (the old rays overlapped into
    one-block risers). n steps a turn; the first starts at the corridor mouth (west), the last meets the ruin floor"""
    C, F, SX = m.C, m.F, m.SX
    g = int(w.H[SX, C]) + 1
    cells = []
    for x in range(SX - 4, SX + 5):
        for z in range(C - 4, C + 5):
            d = math.hypot(x - SX, z - C)
            if 1 < d <= 4:
                for y in range(F, g + 1):
                    if w.get(x, y, z) in ("L:step:bottom", "L:step:double", "light", "rubble", "rubble_mossy"):
                        w.clear(y, w.rect(x, x, z, z))
            if 1.5 <= d <= 4:
                a = (math.atan2(z - C, x - SX) - math.pi) % (2 * math.pi)
                cells.append((x, z, int(a / (2 * math.pi) * n)))
    t_max = 2 * (g + 1 - F) - 1
    for x, z, b in cells:
        for t in range(b, t_max + 1, n):
            y = F + t // 2
            if w.get(x, y, z) in (None, "air"):
                w.put(x, y, z, "L:step:bottom" if t % 2 == 0 else "L:step:double")
    for k, (dx, dz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        for y in range(F + 3 + 2 * k, g - 1, 8):
            w.put(SX + dx, y, C + dz, "light")


def stronghold(w, m, var, hall):
    """the knights' quarters: training room kit, a gallery library over the atrium, side library and barracks,
    and the hall's own two caches. hall: (x0, x1, z0, z1, floor y, centre x)"""
    init(w)
    C, F, AX = m.C, m.F, m.AX
    w._centre = (C, C)
    start = (C + 37, F + 1, C)
    point(w, "past the shield plug", *start)
    candel = ("twilightforest:candelabra", {"facing": "north", "on_wall": "false"})

    # training room (x C+22..C+30, z C-24..C-13): racks along the back wall, benches down the west side
    wall_run(w, [(x, C - 24) for x in range(C + 23, C + 30)], F + 1, "arms", "south", seed=1)
    for z in range(C - 21, C - 15, 2):
        place(w, C + 22, F + 1, z, "S:@step:west:bottom", True)
    chest(w, C + 22, F + 1, C - 23, SH_CACHE, "east", "dark")
    chest(w, C + 30, F + 1, C - 23, SH_ROOM, "west", "dark")
    for x in (C + 24, C + 28):
        hang_light(w, x, F + 7, C - 19, drop=2)
    point(w, "training room", C + 26, F + 1, C - 14)

    # atrium: a stair up the south side to the balcony, which holds a gallery library
    for s in range(7):
        x = AX - 3 + s
        for z in (C + 8, C + 9):
            for y in range(F + 1, F + 1 + s):
                w.put(x, y, z, "@wall")
            w.put(x, F + 1 + s, z, "S:@step:east:bottom")
            w.clear(F + 2 + s, w.rect(x, x, z, z))
            w.clear(F + 3 + s, w.rect(x, x, z, z))
    for x in (AX + 1, AX + 2):
        place(w, x, F + 8, C + 7, "twilightforest:dark_fence", True)
    gal = [(AX + 9, z) for z in range(C - 8, C + 9) if z != C] + [(x, C - 9) for x in range(AX - 8, AX + 9)]         + [(x, C + 9) for x in list(range(AX - 8, AX + 1)) + list(range(AX + 5, AX + 9))]         + [(AX - 9, z) for z in range(C - 8, C + 9) if abs(z - C) > 1]
    chest(w, AX + 9, F + 8, C, SH_ROOM, "west", "canopy")
    wall_run(w, gal, F + 8, "shelves", "west", seed=2)
    for x, z in ((AX + 8, C - 8), (AX - 8, C - 8), (AX - 8, C + 8)):
        hang_light(w, x, F + 14, z, drop=3, light="twilightforest:candelabra")
    point(w, "atrium", AX + 3, F + 1, C + 3)
    point(w, "gallery", AX + 7, F + 8, C)

    # side library (north) and barracks (south), x C-3..C+8
    wall_run(w, [(x, C - 15) for x in range(C - 3, C + 9) if x != C + 2], F + 1, "shelves", "south", seed=3)
    wall_run(w, [(C - 3, z) for z in range(C - 14, C - 8)] + [(C + 8, z) for z in range(C - 14, C - 8)],
             F + 1, "shelves", "east", seed=4)
    chest(w, C + 2, F + 1, C - 15, SH_ROOM, "south", "canopy")
    table(w, C, C + 5, C - 12, C - 11, F + 1, top="L:@step:top", leg="twilightforest:dark_fence",
          things=[candel, JAR, ("minecraft:lectern", {"facing": "south", "has_book": "false", "powered": "false"})],
          seed=5)
    hang_light(w, C - 1, F + 6, C - 9)
    hang_light(w, C + 6, F + 6, C - 9)
    point(w, "library", C + 2, F + 1, C - 8)

    wall_run(w, [(x, C + 15) for x in range(C - 3, C + 9)], F + 1, "bunks", "north", seed=6)
    wall_run(w, [(C - 3, z) for z in range(C + 8, C + 13)], F + 1, "arms", "east", seed=7)
    chest(w, C + 8, F + 1, C + 8, SH_CACHE, "west", "dark")
    table(w, C + 1, C + 5, C + 10, C + 11, F + 1, top="L:@step:top", leg="twilightforest:dark_fence",
          things=[candel, JAR], seed=8)
    hang_light(w, C + 3, F + 6, C + 8)
    point(w, "barracks", C + 2, F + 1, C + 8)

    # the hall: two caches tucked by the far wall, out of the fight
    hx0, hx1, hz0, hz1, hf, hcx = hall
    picks = ([(math.pi, SH_CACHE, "dark"), (-math.pi / 2, SH_ROOM, "dark")] if var == "c"
             else [(math.pi - 0.55, SH_CACHE, "dark"), (-math.pi + 0.55, SH_ROOM, "dark")])
    nooks(w, start, (hcx, C), 10, 40, picks, wall_ok=lambda n: "shield" not in n)


# ------------------------------------------------------------------ Thorn Arena
THORNY = ("@brown_thorn", "@green_thorn", "@thorn_bud", "brown_thorn", "green_thorn", "thorn_bud")


def ground_y(w, x, z, top=None):
    """top solid ground cell under open sky (thorn, wood and leaves don't count as ground)"""
    for y in range(top or w.W.shape[1] - 1, 0, -1):
        n = w.get(x, y, z)
        if n in (None, "air") or n in THORNY or n.startswith(("@log", "log_", "leaves", "@leaves")) or "fire" in n:
            continue
        return y
    return None


def clear_patch(w, x0, x1, z0, z1, gy, fill="@ground"):
    """a level patch at gy: thorns, trees and loose blocks above it cleared, hollows filled"""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(gy + 1, gy + 30):
                if w.get(x, y, z) not in (None, "air"):
                    w.clear(y, w.rect(x, x, z, z))
            for y in range(gy, gy - 6, -1):
                n = w.get(x, y, z)
                if n in (None, "air") or n in THORNY:
                    w.put(x, y, z, fill)
                else:
                    break


def thorn(w, C, R):
    """three places the arena's visitors left behind: a grave under the north gate of the stone ring, an old camp
    by the south-east stones, and a hollow fallen trunk someone made a cache of, all inside the ring"""
    init(w)
    w._centre = (C, C)
    A = ground_y(w, C + 4, C + 4)
    # the walk starts on the arena floor: the open plateau around it is the thornlands' own, and their thorns grow
    # over whatever lane the structure leaves
    point(w, "arena floor", C + 4, A + 1, C + 4)

    # the grave, between the two north stones under their lintel
    clear_patch(w, C - 2, C + 2, C - 21, C - 18, A, fill="@ground_alt")
    for z in (C - 19, C - 18):
        w.put(C, A, z, "@ground_alt")
        place(w, C, A + 1, z, "twilightforest:moss_patch")
    w.put(C, A + 1, C - 20, "@flag_mossy")
    w.put(C, A + 2, C - 20, "@flag_cracked")
    place(w, C, A + 3, C - 20, "twilightforest:skeleton_skull_candle")
    place(w, C + 1, A + 1, C - 20, "twilightforest:zombie_skull_candle")
    place(w, C - 1, A + 1, C - 20, "@monolith_moss")
    chest(w, C - 2, A + 1, C - 19, GRAVE, "east", "dark")
    point(w, "grave", C - 1, A + 1, C - 18)

    # the camp, pitched inside the ring by its south-east stones (the thornlands outside overgrow anything left there)
    ox, cz = C + 4, C + 8
    gy = ground_y(w, ox + 5, cz)
    clear_patch(w, ox + 2, ox + 8, cz - 4, cz + 4, gy)
    block(w, ox + 4, gy + 1, cz, "minecraft:campfire",
          {"lit": "false", "signal_fire": "false", "facing": "north", "waterlogged": "false"})
    for x in (ox + 3, ox + 4, ox + 5):
        block(w, x, gy + 1, cz - 2, "twilightforest:twilight_oak_log", {"axis": "x"})
    for z in (cz - 1, cz, cz + 1):
        block(w, ox + 2, gy + 1, z, "twilightforest:twilight_oak_log", {"axis": "z"})
    for z in (cz - 3, cz + 3):
        for y in (gy + 1, gy + 2):
            w.put(ox + 8, y, z, "twilightforest:twilight_oak_fence")
    for z in range(cz - 3, cz + 4):
        for x in (ox + 7, ox + 8):
            block(w, x, gy + 3, z, "twilightforest:twilight_oak_slab", {"type": "bottom", "waterlogged": "false"})
    chest(w, ox + 8, gy + 1, cz, CAMP_TENT, "west", "twilight_oak")
    block(w, ox + 8, gy + 1, cz - 1, "twilightforest:twilight_oak_drying_rack", {"facing": "west"})
    block(w, ox + 8, gy + 1, cz + 1, "twilightforest:twilight_oak_drying_rack", {"facing": "west"})
    place(w, ox + 8, gy + 1, cz + 2, CRATE_ALT)
    point(w, "camp", ox + 6, gy + 1, cz)

    # the fallen trunk, inside the ring on its west side: a hollow log lying north-south, open to the south
    tx, t0, t1 = C - 13, C - 8, C
    gy = ground_y(w, tx, (t0 + t1) // 2)
    clear_patch(w, tx - 3, tx + 3, t0 - 2, t1 + 3, gy)
    yc = gy + 2
    for z in range(t0, t1 + 1):
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                d = math.hypot(dx, dy)
                if d > 2.5 or (z > t0 and d <= 1.5):
                    continue
                if z == t1 and dy == 2 and dx != 0:
                    continue    # the broken, open end
                block(w, tx + dx, yc + dy, z, "twilightforest:twilight_oak_log", {"axis": "z"})
    for z in range(t0, t1, 2):
        place(w, tx + int(h(tx, yc, z) * 3) - 1, yc + 3, z, "twilightforest:moss_patch")
    place(w, tx, yc + 3, t0 + 3, "minecraft:brown_mushroom")
    chest(w, tx, gy + 1, t0 + 1, TRUNK, "south", "twilight_oak")
    point(w, "fallen trunk", tx, gy + 1, t1 + 1)


# ------------------------------------------------------------------ open caves and arenas: nooks against the wall
def nooks(w, start, centre, r0, r1, picks, avoid=(), wall_ok=None, seed=0, dress=None):
    """loot spots in walkable cells with rock behind them (outward from centre): picks [(angle, table, wood)]
    returns [(x, y, z)] of the chests placed"""
    cx, cz = centre
    names = names_of(w)
    reach = walk(names, start)
    cand = []
    for (x, z), fs in reach.items():
        d = math.hypot(x - cx, z - cz)
        if not r0 <= d <= r1:
            continue
        a = math.atan2(z - cz, x - cx)
        if any(abs((a - b + math.pi) % (2 * math.pi) - math.pi) < wd for b, wd in avoid):
            continue
        ox, oz = (int(np.sign(x - cx)), 0) if abs(x - cx) >= abs(z - cz) else (0, int(np.sign(z - cz)))
        for f in fs:
            y = int(f)
            if f != y or not air(w, x, y, z) or not air(w, x, y + 1, z):
                continue
            back = names(x + ox, y, z + oz)
            if back is None or collision_top(back) != 1.0 or (wall_ok and not wall_ok(back)):
                continue
            front = reach.get((x - ox, z - oz), [])
            if not any(abs(g - f) < 0.01 for g in front):
                continue
            cand.append((a, d, x, y, z, ox, oz))
    placed = []
    for ang, table, wood in picks:
        best = None
        for c in cand:
            da = abs((c[0] - ang + math.pi) % (2 * math.pi) - math.pi)
            if any(abs(c[2] - p[0]) + abs(c[4] - p[2]) < 8 for p in placed):
                continue
            score = da * 10 - c[1] * 0.05
            if best is None or score < best[0]:
                best = (score, c)
        if best is None:
            print("   no nook near angle", ang)
            continue
        _, (a, d, x, y, z, ox, oz) = best
        chest(w, x, y, z, table, FACE[(-ox, -oz)], wood)
        placed.append((x, y, z))
        point(w, f"nook {len(placed)}", x - ox, y, z - oz)
        if dress:
            dress(w, x, y, z, ox, oz, len(placed))
    return placed


def bone_pile(w, x, y, z, ox, oz, i):
    """bones heaped beside a hoard chest, a skull on top, cobwebs in the rock above"""
    px, pz = oz, ox    # along the wall
    for t in (-1, 1):
        if place(w, x + px * t, y, z + pz * t, "@bones", True) and h(x, y, z, i + t) < 0.6:
            place_block(w, x + px * t, y + 1, z + pz * t, "minecraft:skeleton_skull",
                        {"rotation": str(int(h(x, y, z, t) * 16))}, need_floor=False)
    place(w, x + px * 2, y, z + pz * 2, "@bones" if h(x, y, z, i) < 0.5 else "cobweb", True)
    for t in (-1, 0, 1):
        if air(w, x + px * t, y + 2, z + pz * t) and not air(w, x + px * t, y + 3, z + pz * t):
            w.put(x + px * t, y + 2, z + pz * t, "cobweb")


if __name__ == "__main__":
    import struct_final as sf
    for name in sys.argv[1:] or ["darktower", "hydra", "stronghold", "thorn"]:
        for var, spec in sf.STRUCTS[name]().items():
            w, _ = spec["build"]()
            rep, _ = walk_report(w)
            print(name, var, rep, flush=True)
