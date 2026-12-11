"""The revamped boss structures as they ship, built from the direction blockouts picked in round
twilight-structures-r1, with the game blocks each role defaults to.

Each STRUCTS entry returns {variant: spec}; tools/export_struct.py turns the specs into template tiles, a palette
file and BlueprintLayouts.java. A spec holds
    build    () -> (world, extras_fn): the blockout in @role tokens, ground snapshot taken
    roles    role -> default block id (Twilight Forest blocks where the original used them)
    shapes   "role:stairs" / "role:slab" / "role:wall" -> block id when the default has no matching shape
    mix      role -> weighted block list shipped in the palette file (weathering mixes)
    centre   (x, z) of the structure centre in blockout coordinates
"""
import json
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402
import export_struct as ex  # noqa: E402
import struct_b_rooms as rooms  # noqa: E402

VOID = ex.VOID


# ------------------------------------------------------------------ family adapters
def _snap(w):
    w._T = w.W.copy()
    w._H = None if w.H is None else np.array(w.H)


def wrap_ground(module, fname):
    """after module.fname returns, its world (argument or result) is the blockout's ground"""
    f = getattr(module, fname)

    def wrapped(*a, **k):
        r = f(*a, **k)
        for o in (r, *(a[:1])):
            if isinstance(o, bk.World):
                _snap(o)
                break
        return r
    setattr(module, fname, wrapped)


_t0 = bk.World.terrain


def _terrain(self, *a, **k):
    r = _t0(self, *a, **k)
    _snap(self)
    return r


bk.World.terrain = _terrain


def family_a(modname):
    import struct_a_common as sa
    sa.Palette.__call__ = lambda self, role: "@" + role
    sa.Palette.stair = lambda self, role, facing, half="bottom": f"S:@{role}:{facing}:{half}"
    sa.Palette.slab = lambda self, role, kind="bottom": f"L:@{role}:{kind}"
    sa.Palette.base = lambda self, role: "@" + role
    m = __import__(modname)
    roles = {k: v[0] for k, v in m.P.roles.items()}
    return m, roles


def family_b(modname, ground_fns=()):
    m = __import__(modname)
    for fn in ground_fns:
        wrap_ground(m, fn)
    return m, {k: (v if ":" in v else "minecraft:" + v) for k, v in m.ROLES.items()}


def family_c(modname, ground_fns=()):
    import struct_c_common as sc
    wrap_ground(sc, "surface")
    m = __import__(modname)
    for fn in ground_fns:
        wrap_ground(m, fn)
    sc.use_roles(m.ROLES)
    for k in list(sc.PAL):
        sc.PAL[k] = "@" + k
    return m, {k: v[0] for k, v in m.ROLES.items()}


def drop_loose(w, pred):
    """clear blocks named by pred that are left with no face contact, through other blocks, to the ground
    (canopies whose trunk was carved away, stray leaves at a blob's rim)"""
    from scipy import ndimage
    fluid = [i for i, n in enumerate(w.mats) if n in ("water", "lava", "@water", "@lava")]
    solid = (w.W != 0) & ~np.isin(w.W, fluid)
    lab, _ = ndimage.label(solid)
    grounded = set(np.unique(lab[:, :2, :])) - {0}
    loose = solid & ~np.isin(lab, list(grounded))
    ids = [i for i, n in enumerate(w.mats) if pred(n)]
    for lb in np.unique(lab[loose]):
        part = lab == lb
        if np.isin(w.W[part], ids).all():
            w.W[part] = 0


# ------------------------------------------------------------------ extras: spawners, chests, shields
def floor_at(V, g, x, z, y_top, y_min=0):
    """highest standing cell at or below y_top: solid below, two free cells above"""
    for y in range(y_top, y_min, -1):
        if V[x, y, z] in (0, VOID) and V[x, y + 1, z] in (0, VOID) and not ex.thin(g.get(x, y - 1, z)) \
                and V[x, y - 1, z] != VOID:
            return y
    return None


def chest(table, x, y, z, facing="north", wood=None):
    """a loot chest; wood names a Twilight Forest chest (dark, canopy, twilight_oak, mangrove...)"""
    seed = int(bk.hsh(x, y, z, 13) * 2 ** 40)
    bid, beid = ((f"twilightforest:{wood}_chest", "twilightforest:chest") if wood
                 else ("minecraft:chest", "minecraft:chest"))
    nbt = ex.Compound({"id": ex.String(beid), "LootTable": ex.String(table),
                       "LootTableSeed": ex.nbtlib.Long(seed)})
    return bid, {"facing": facing, "type": "single", "waterlogged": "false"}, nbt


def extras(spawner=None, chests=(), shields=False, pedestal=None):
    """spawner: (block, x, z, y_top); chests: [(table, x, z, y_top)]; pedestal: (x, y, z) trophy pedestal"""
    def fn(w, V, g):
        out = {}
        if spawner:
            bid, x, z, yt = spawner
            y = floor_at(V, g, x, z, yt)
            if y is None:
                raise SystemExit(f"no floor for the spawner at {x},{z} under {yt}")
            out[(x, y, z)] = (bid, {}, None)
            print(f"   spawner {bid} at {x},{y},{z}")
        for table, x, z, yt in chests:
            y = floor_at(V, g, x, z, yt)
            if y is not None:
                out[(x, y, z)] = chest(table, x, y, z)
            else:
                print(f"   no floor for a chest at {x},{z}")
        if pedestal:
            x, y, z = pedestal
            out[(x, y, z)] = ("twilightforest:trophy_pedestal", {"active": "false"}, None)
        if shields:
            sid = w.mats.index("@shield") if "@shield" in w.mats else -1
            for x, y, z in np.argwhere(V == sid):
                out[(x, y, z)] = ("twilightforest:stronghold_shield", {"facing": shield_facing(V, g, x, y, z)}, None)
            pid = w.mats.index("shield_plug") if "shield_plug" in w.mats else -1
            for x, y, z in np.argwhere(V == pid):
                # hard from the shaft side (east), breakable from the halls once a player is inside
                out[(x, y, z)] = ("twilightforest:stronghold_shield", {"facing": "east"}, None)
        return out
    return fn


DIRS = {"east": (1, 0, 0), "west": (-1, 0, 0), "south": (0, 0, 1), "north": (0, 0, -1), "up": (0, 1, 0), "down": (0, -1, 0)}


def shield_facing(V, g, x, y, z):
    """faces away from the masonry it covers: the hit face from outside is the hard one"""
    for name, (dx, dy, dz) in DIRS.items():
        n = g.get(x + dx, y + dy, z + dz)
        if n is not None and n.startswith("@") and n != "@shield" and n != "@air":
            return ex.OPP[name] if name not in ("up", "down") else name
    return "down"


# ------------------------------------------------------------------ the structures
def naga():
    m, roles = family_a("struct_a_naga")
    C, G, P, sc = m.C, m.G, m.P, m.sc
    roles.update({"wall": "minecraft:stone_bricks", "wall_mossy": "minecraft:mossy_stone_bricks",
                  "wall_decayed": "minecraft:cracked_stone_bricks", "coping": "minecraft:stone_brick_slab",
                  "border": "twilightforest:mossy_etched_nagastone", "eye": "twilightforest:nagastone_head",
                  "light": "minecraft:lantern"})

    def build():
        # option C's ruin laid over option A's inner and outer courts
        half, ah = 54, 22
        w = m.new_world(half, 11)
        m.court_wall(w, half, 12, thick=3, every=13, decayed=0.55, gate=9, seed=4)
        holes, corners = [], []
        for sx, sz, kind in ((-1, -1, "fire"), (1, -1, "reservoir"), (-1, 1, "channel"), (1, 1, "statue")):
            cx, cz = C + sx * (half - 14), C + sz * (half - 14)
            holes.append((cx - 9, cx + 9, cz - 9, cz + 9))
            corners.append((cx, cz, kind))
        m.hedge_maze(w, half, ah + 3, 8, 3, 6, seed=4, holes=holes)
        for cx, cz, kind in corners:
            m.terrace(w, cx, cz, 17, kind)
        m.sunken_arena(w, ah, 2, 3, mat=P("wall_decayed"), broken=0.6)
        for i in range(16):
            ang = 2 * math.pi * i / 16
            px, pz = int(C + math.cos(ang) * (ah - 4)), int(C + math.sin(ang) * (ah - 4))
            hgt = [12, 4, 7, 2, 12, 5, 3, 9][i % 8]
            m.box(w, px - 1, px, G, G + hgt, pz - 1, pz, P("pillar"))
            if hgt == 12:
                m.box(w, px - 2, px + 1, G + 13, G + 13, pz - 2, pz + 1, P("trim"))
        for (x0, z0, x1, z1) in ((C - 12, C - 6, C - 3, C - 13), (C + 8, C + 10, C + 15, C + 4)):
            w.line((x0, G, z0), (x1, G, z1), P("kerb"), th=1)
        for sx in (-1, 1):
            for sz in (-1, 1):
                sc.statue_serpent(w, P, C + sx * (ah + 5), G + 1, C + sz * (ah + 5), r=2.6, turns=2.4, h=13,
                                  head_dir=(-sx, 0))
        for y in range(G - 2, G + 16):
            sl = w.W[:, y, :]
            top = (sl > 0) & (w.W[:, y + 1, :] == 0) & m.sq(w, half + 2) & (bk.hsh(w.XX, y, w.ZZ, 4) < 0.35)
            w.layer(y + 1, top & (bk.hsh(w.XX, y, w.ZZ, 8) < 0.5), P.slab("moss"))
        for _ in range(4):
            x, z = int(w.rng.integers(C - half + 6, C + half - 6)), int(w.rng.integers(C - half + 6, C - ah - 4))
            w.tree_dark(x, z)
        m.dress(w, half, corners)
        drop_loose(w, lambda n: n.startswith(("leaves_", "log_")))
        boss, inside = extras(spawner=("twilightforest:naga_boss_spawner", C, C, G + 6)), lich_items(w._items)

        def both(w_, V, g):
            out = boss(w_, V, g)
            out.update(inside(w_, V, g))
            out.update({k: (bid, props, None) for k, (bid, props) in w._props.items()})
            return out
        return w, both

    return {"a": {"build": build, "roles": roles, "centre": (C, C),
                  "shapes": {"moss:slab": "minecraft:moss_carpet", "border:slab": "minecraft:mossy_stone_brick_slab",
                             "coping:slab": "minecraft:stone_brick_slab"},
                  "mix": {"wall": [{"block": "minecraft:stone_bricks", "weight": 6},
                                   {"block": "minecraft:mossy_stone_bricks", "weight": 2},
                                   {"block": "minecraft:cracked_stone_bricks", "weight": 2}]}}}


LICH_POINTS = {}


def _loot(bid, table, x, y, z):
    tag = {"id": ex.String(bid)}
    if table:
        tag["LootTable"] = ex.String(table)
        tag["LootTableSeed"] = ex.nbtlib.Long(int(bk.hsh(x, y, z, 13) * 2 ** 40))
    return ex.Compound(tag)


def lich_items(items):
    """the interior's chests, barrels, lecterns and mob spawners, from the blockout's own list"""
    def fn(w, V, g):
        out = {}
        for (x, y, z), it in items.items():
            kind = it[0]
            if kind == "chest":
                out[(x, y, z)] = chest(it[1], x, y, z, it[2], it[3] if len(it) > 3 else "dark")
            elif kind == "barrel":
                out[(x, y, z)] = ("minecraft:barrel", {"facing": it[2], "open": "false"},
                                  _loot("minecraft:barrel", it[1], x, y, z))
            elif kind == "bed":
                out[(x, y, z)] = (it[1], {"facing": it[2], "part": it[3], "occupied": "false"}, None)
            elif kind == "lectern":
                out[(x, y, z)] = ("minecraft:lectern", {"facing": it[1], "has_book": "false", "powered": "false"}, None)
            elif kind == "spawner":
                out[(x, y, z)] = ("minecraft:spawner", {}, ex.Compound({
                    "id": ex.String("minecraft:mob_spawner"),
                    "SpawnData": ex.Compound({"entity": ex.Compound({"id": ex.String(it[1])})})}))
        return out
    return fn


def write_lich_plan(root):
    """LichWalkPlan.java: the places the self-test walk must reach, as offsets from the boss spawner"""
    lines = ["package dev.twilightreckoning.world;", "", "import java.util.List;", "import java.util.Map;", "",
             "/** Written by tools/struct_final.py from the Lich Tower blockout. Offsets from the boss spawner;",
             " *  the first point is where the walk starts, just outside the front door. */",
             "public final class LichWalkPlan {", "    private LichWalkPlan() {}", "",
             "    public record Point(String name, int dx, int dy, int dz) {}", "",
             "    public static final Map<String, List<Point>> POINTS = Map.of("]
    ents = []
    for var in sorted(LICH_POINTS):
        pts, (bx, by, bz) = LICH_POINTS[var]
        body = ",\n".join(f'            new Point("{n}", {x - bx}, {y - by}, {z - bz})' for n, x, y, z in pts)
        ents.append(f'        "lich/{var}", List.of(\n{body})')
    lines.append(",\n".join(ents) + ");")
    lines.append("}")
    path = os.path.join(root, "src/main/java/dev/twilightreckoning/world/LichWalkPlan.java")
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(lines) + "\n")
    print("   wrote", path)


def lich():
    m, roles = family_a("struct_a_lich")
    out = {}
    for var in ("A", "B", "C"):
        def build(var=var):
            m.BED_TILES = None
            w, _ = m.BUILDS[var]()
            beds = {p: (it[1], {"facing": it[2], "part": it[3]}, None) for p, it in w._items.items() if it[0] == "bed"}
            if beds:   # a bed must not straddle two template tiles: build again with the tile grid known
                lo = ex.tile_origin(w, out[var.lower()])
                if ex.split_beds(beds, lo):
                    m.BED_TILES = (int(lo[0]), int(lo[2]), ex.TX, ex.TZ)
                    w, _ = m.BUILDS[var]()
                    m.BED_TILES = None
            LICH_POINTS[var.lower()] = (w._points, w._boss)
            return w, lich_items(w._items)
        out[var.lower()] = {"build": build, "roles": roles, "centre": (m.C, m.C),
                            "shapes": {"glass:stairs": "minecraft:stone_brick_stairs"}}
    return out


def hydra():
    m, roles = family_b("struct_b_hydra", ("swamp",))
    C, G = m.C, m.G
    t0 = m.tunnel

    def wide_tunnel(w, ang, r0, r1, half=3.5, h=8, **k):
        return t0(w, ang, r0, r1, half=half * 2.4, h=int(h * 1.7), **k)

    def build():
        m.tunnel = wide_tunnel
        try:
            w, _ = m.build_B()
        finally:
            m.tunnel = t0
        # a much bigger mouth: the cleft opens into a broad gate that narrows into the hill
        R, Rc = 48, 32
        for s in np.arange(Rc - 8, R + 10, 0.5):
            z = C + s
            open_w = 6 + (s - (Rc - 8)) * 0.35
            for y in range(G + 1, G + 22):
                hw = open_w - (y - G) * 0.12
                for x in np.arange(C - hw, C + hw + 0.01, 0.5):
                    if w.get(int(x), y, int(z)) not in ("hazard", "hazard_bed"):
                        w.put(x, y, z, "air")
        # the Hydra is 16 wide and 12 tall: clear its whole body around the spawner so it never spawns in rock
        fy = next(y for y in range(G + 12, 0, -1) if w.get(C, y, C) not in (None, "air"))
        for x in range(C - 9, C + 10):
            for z in range(C - 9, C + 10):
                for y in range(fy + 1, fy + 14):
                    if w.get(x, y, z) not in (None, "air", "hazard", "hazard_bed"):
                        w.put(x, y, z, "air")
        # the wider mouth cuts the trunk out from under a tree on the hill: drop the canopy left in the air
        drop_loose(w, lambda n: n.startswith(("leaves_", "log_")) or "leaves" in n)
        to_roles_later = m.ROLES
        ex.to_roles(w, to_roles_later)
        rooms.hydra(w, C, G)
        return w, rooms.extras_with_items("hydra/b", extras(spawner=("twilightforest:hydra_boss_spawner", C, C, G + 12)),
                                          (3, 6))

    return {"b": {"build": build, "roles": roles, "centre": (C, C)}}


def stronghold():
    m, roles = family_b("struct_b_stronghold", ("ground",))
    C, F = m.C, m.F
    roles.update({"wall": "twilightforest:underbrick", "wall_mossy": "twilightforest:mossy_underbrick",
                  "wall_cracked": "twilightforest:cracked_underbrick", "wall_deep": "minecraft:deepslate_bricks",
                  "pillar": "twilightforest:bold_stone_pillar", "pillar_cap": "minecraft:chiseled_stone_bricks",
                  "trim": "minecraft:polished_deepslate", "floor": "twilightforest:underbrick_floor",
                  "floor_alt": "minecraft:stone_bricks", "floor_inlay": "minecraft:smooth_stone",
                  "metal": "twilightforest:knightmetal_block", "shield": "twilightforest:stronghold_shield",
                  "step": "minecraft:stone_bricks", "fence": "twilightforest:dark_fence"})
    halls = {"A": C - 26, "B": C - 28, "C": C - 27}
    hall_boxes = {"A": (C - 42, C - 10, C - 16, C + 16, F, C - 26), "B": (C - 46, C - 10, C - 19, C + 19, F - 5, C - 28),
                  "C": (C - 42, C - 12, C - 15, C + 15, F, C - 27)}
    out = {}
    for var in ("A", "B", "C"):
        def build(var=var):
            w, _ = m.BUILDERS[var]()
            sx = m.SX
            # the way in: a shield plug across the shaft corridor, opened by the trophy pedestal beside it
            px = sx - 9
            for y in range(F + 1, F + 6):
                for z in range(C - 2, C + 3):
                    w.put(px - 2, y, z, "shield_plug")
            rooms.stronghold_shell(w, m, hall_boxes[var])
            ex.to_roles(w, m.ROLES)
            hx = halls[var]
            rooms.stronghold(w, m, var.lower(), hall_boxes[var])
            return w, rooms.extras_with_items(f"stronghold/{var.lower()}", extras(
                spawner=("twilightforest:knight_phantom_boss_spawner", hx, C, F + 12),
                shields=True, pedestal=(px, F + 1, C - 2)), (6, 9))
        out[var.lower()] = {"build": build, "roles": roles, "centre": (C, C), "bury": False,
                            "shapes": {"shield:stairs": "minecraft:stone_brick_stairs"},
                            "mix": {"wall": [{"block": "twilightforest:underbrick", "weight": 7},
                                             {"block": "twilightforest:mossy_underbrick", "weight": 2},
                                             {"block": "twilightforest:cracked_underbrick", "weight": 1}]}}
    return out


def darktower():
    m, roles = family_b("struct_b_darktower")
    C, HALF = m.C, m.HALF
    roles.update({"wall": "twilightforest:towerwood", "wall_alt": "twilightforest:encased_towerwood",
                  "wall_cracked": "twilightforest:cracked_towerwood", "wall_mossy": "twilightforest:mossy_towerwood",
                  "trim": "twilightforest:encased_towerwood", "beam": "twilightforest:dark_log",
                  "floor": "twilightforest:dark_planks", "floor_alt": "minecraft:spruce_planks",
                  "floor_inlay": "twilightforest:encased_towerwood", "roof": "twilightforest:dark_planks",
                  "fence": "twilightforest:dark_fence", "trap": "twilightforest:ghast_trap",
                  "device": "minecraft:redstone_lamp", "window": "minecraft:black_stained_glass",
                  "window_lit": "minecraft:yellow_stained_glass"})

    def build():
        w, _ = m.build_A()
        ex.to_roles(w, m.ROLES)
        G = int(w.H[C - HALF:C + HALF + 1, C - HALF:C + HALF + 1].max()) + 1
        cf = G + 81
        rooms.darktower(w, G)
        return w, rooms.extras_with_items("darktower/a", extras(
            spawner=("twilightforest:ur_ghast_boss_spawner", C + 4, C + 4, cf + 4)), (10, 14))

    return {"a": {"build": build, "roles": roles, "centre": (C, C),
                  "shapes": {"wall:stairs": "twilightforest:dark_stairs", "wall:slab": "twilightforest:dark_slab",
                             "trim:stairs": "twilightforest:dark_stairs", "trim:slab": "twilightforest:dark_slab",
                             "*:stairs": "twilightforest:dark_stairs", "*:slab": "twilightforest:dark_slab"}}}


def thorn():
    m, roles = family_b("struct_b_thorn", ("plateau",))
    roles.update({"brown_thorn": "twilightforest:brown_thorns", "green_thorn": "twilightforest:green_thorns",
                  "thorn_bud": "twilightforest:thorn_leaves"})

    def build():
        w, _ = m.build_A()
        ex.to_roles(w, m.ROLES)
        rooms.thorn(w, m.C, m.R)
        return w, rooms.extras_with_items("thorn/a", None, (3, 4))

    return {"a": {"build": build, "roles": roles, "centre": (m.C, m.C)}}


PLAN_C_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "interior_plan_c")


def c_items(key, centre, base=None):
    """option-C interiors: the blockout's TF loot chests and furnishings, merged over `base` (spawner extras);
    also records the walk plan (offsets from the piece centre at the export's anchor height) for the self-test"""
    cx, cz = centre

    def fn(w, V, g):
        out = base(w, V, g) if base else {}
        for (x, y, z), it in w._items.items():
            if it[0] == "chest":
                out[(x, y, z)] = chest(it[1], x, y, z, it[2], it[3])
            elif it[0] == "block":
                out[(x, y, z)] = (it[1], dict(it[2]), None)
        _, fp = ex.strip(w, w._T)
        ay = int(np.median(w._H[fp]))
        plan = {"points": [[n, x - cx, y - ay, z - cz] for n, x, y, z in w._points],
                "chests": sum(1 for it in w._items.values() if it[0] == "chest")}
        os.makedirs(PLAN_C_DIR, exist_ok=True)
        with open(os.path.join(PLAN_C_DIR, key.replace("/", "_") + ".json"), "w", encoding="utf-8") as fh:
            json.dump(plan, fh, indent=1)
        write_plan_c()
        return out
    return fn


def write_plan_c():
    """InteriorPlanC.java: walk points (offsets from BlueprintPiece.centre()) and loot chest counts"""
    import glob
    NL = "\n"
    ents = []
    for f in sorted(glob.glob(os.path.join(PLAN_C_DIR, "*.json"))):
        key = os.path.basename(f)[:-5].replace("_", "/", 1)
        plan = json.load(open(f, encoding="utf-8"))
        body = ("," + NL).join(f'                new Point("{n}", {x}, {y}, {z})' for n, x, y, z in plan["points"])
        ents.append(f'        "{key}", new Plan({plan["chests"]}, List.of({NL}{body}))')
    lines = ["package dev.twilightreckoning.world;", "", "import java.util.List;", "import java.util.Map;", "",
             "/** Written by tools/struct_final.py from the Yeti Cave, Aurora Palace and Sunken Bog Ruin blockouts.",
             " *  Offsets from the piece centre; the first point is where the walk starts. */",
             "public final class InteriorPlanC {", "    private InteriorPlanC() {}", "",
             "    public record Point(String name, int dx, int dy, int dz) {}", "",
             "    public record Plan(int chests, List<Point> points) {}", "",
             "    public static final Map<String, Plan> PLANS = Map.of(", ("," + NL).join(ents) + ");", "}"]
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    path = os.path.join(root, "src/main/java/dev/twilightreckoning/world/InteriorPlanC.java")
    with open(path, "w", encoding="utf-8", newline=NL) as fh:
        fh.write(NL.join(lines) + NL)
    print("   wrote", path)


def yeti():
    m, roles = family_c("struct_c_yeti", ("snow_world",))

    def build():
        w, _ = m.build_C()
        return w, c_items("yeti/c", (m.C, m.C))
    return {"c": {"build": build, "roles": roles, "centre": (m.C, m.C)}}


def aurora():
    m, roles = family_c("struct_c_aurora", ("glacier_world",))

    def build():
        w, _ = m.build_A()
        C, HY = m.C, m.G + 45
        return w, c_items("aurora/a", (C, C), extras(spawner=("twilightforest:snow_queen_boss_spawner", C, C, HY + 3)))
    return {"a": {"build": build, "roles": roles, "centre": (m.C, m.C),
                  "shapes": {"roof:stairs": "minecraft:quartz_stairs", "*:stairs": "minecraft:quartz_stairs",
                             "wall:slab": "twilightforest:aurora_slab", "trim:slab": "minecraft:quartz_slab"}}}


def bog():
    m, roles = family_c("struct_c_bog", ("bog_world",))

    def build():
        w, _ = m.build_A()
        return w, c_items("bog/a", (m.C, m.C))
    return {"a": {"build": build, "roles": roles, "centre": (m.C, m.C)}}


STRUCTS = {"naga": naga, "lich": lich, "hydra": hydra, "stronghold": stronghold, "darktower": darktower,
           "thorn": thorn, "yeti": yeti, "aurora": aurora, "bog": bog}
VARIANTS = {"naga": ["a"], "lich": ["a", "b", "c"], "hydra": ["b"], "stronghold": ["a", "b", "c"],
            "darktower": ["a"], "thorn": ["a"], "yeti": ["c"], "aurora": ["a"], "bog": ["a"]}


def all_variant_keys():
    return [f"{k}/{v}" for k, vs in VARIANTS.items() for v in vs]
