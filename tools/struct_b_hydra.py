"""Hydra Lair direction blockouts: three revamps of Twilight Forest's hollow-hill lair in the Fire Swamp, sized for
the reworked Hydra fight (heads with a 12-block fire cone and mortar circles, a 13-block tail sweep, a jumpable lava
ring, stumps to burn within 24 blocks). Rendered offline with the voxel renderer.

    python tools/struct_b_hydra.py [A|B|C ...] [--scale 0.5]

Writes build/struct_dir/hydra_lair/hydra_<opt>.png (overview, arena interior, entrance).
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import blockout_kit as bk  # noqa: E402
from blockout_kit import World, hsh  # noqa: E402

NAME = "hydra_lair"
C = 100
G = 22  # floor of the lair and the swamp waterline

# Block roles. Everything the lair is built from is named by role; ROLES holds the default block for each, and a
# later datapack palette can point any role at another mod's block. Ground, water and trees outside are scenery.
ROLES = {
    "hill_stone": "stone", "hill_stone_alt": "andesite", "hill_stone_dark": "tuff", "hill_rubble": "cobblestone",
    "hill_moss": "mossy_cobblestone", "hill_skin": "grass_block", "hill_skin_moss": "moss_block",
    "hill_skin_litter": "podzol", "hill_skin_dirt": "coarse_dirt",
    "ore_coal": "coal_ore", "ore_iron": "iron_ore", "ore_gold": "gold_ore", "ore_redstone": "redstone_ore",
    "ore_diamond": "diamond_ore", "ore_lapis": "lapis_ore",
    "floor": "stone", "floor_gravel": "gravel", "floor_dirt": "coarse_dirt", "scorch": "blackstone",
    "kerb": "mossy_cobblestone", "bones": "bone_block", "hazard": "lava", "hazard_bed": "magma_block",
    "light": "campfire", "roots": "hanging_roots",
}
STONE = (("hill_stone", 0.55), ("hill_stone_alt", 0.15), ("hill_rubble", 0.12), ("hill_moss", 0.1), ("hill_stone_dark", 0.08))
SKIN = (("hill_skin", 0.62), ("hill_skin_moss", 0.16), ("hill_skin_litter", 0.08), ("hill_skin_dirt", 0.06), ("hill_moss", 0.08))
ORES = ("ore_coal", "ore_iron", "ore_gold", "ore_redstone", "ore_diamond", "ore_lapis")
FLOORMIX = (("floor", 0.35), ("floor_gravel", 0.2), ("floor_dirt", 0.2), ("hill_stone_alt", 0.15), ("hill_rubble", 0.1))


def swamp(w, R, mouth_dirs):
    """Fire Swamp ground: low, wet, mud, water pools, fire jets, swamp trees; flattened to the lair floor near it"""
    def hmod(H):
        d = np.hypot(w.XX - C, w.ZZ - C)
        k = np.clip((d - R) / 25.0, 0, 1)
        return G + (H - G) * k
    w.terrain(base=G - 0.3, amp=2.2, hmod=hmod)
    patch = bk.ndimage.gaussian_filter(w.rng.normal(size=(w.X, w.Z)), 3)
    for x, z in zip(*np.nonzero(patch > 0.35)):
        w.put(x, w.H[x, z], z, "mud")
    for y in range(G - 3, G + 1):
        w.layer(y, (w.H < y) & (np.hypot(w.XX - C, w.ZZ - C) > R + 2), "water", only_air=True)
    # fire jets and small lava seeps
    for _ in range(14):
        x, z = (int(v) for v in w.rng.integers(10, w.X - 10, 2))
        if math.hypot(x - C, z - C) < R + 8 or w.get(x, w.H[x, z] + 1, z) != "air":
            continue
        w.put(x, w.H[x, z], z, "magma_block")
        for k in range(1, 3):
            w.put(x, w.H[x, z] + k, z, "campfire")
    avoid = np.hypot(w.XX - C, w.ZZ - C) < R + 6
    for a in mouth_dirs:
        lx, lz = math.cos(a), math.sin(a)
        px, pz = w.XX - C, w.ZZ - C
        along = px * lx + pz * lz
        side = np.abs(-px * lz + pz * lx)
        avoid |= (along > 0) & (side < 9)
    w.forest(40, avoid=avoid)


def hill(w, R, Hh, Rc, Hc, crown_hole=0.0, bowl=0, ragged=1.5):
    """hollow hill: dome of earth over stone, a half-ellipsoid cavern inside. crown_hole: radius of a collapsed
    opening in the top. bowl: floor sinks in terraces toward the middle by this many blocks"""
    d = np.hypot(w.XX - C, w.ZZ - C)
    nz = bk.ndimage.gaussian_filter(w.rng.normal(size=(w.X, w.Z)), 4)
    nz /= np.abs(nz).max()
    top = G + Hh * np.clip(1 - (d / R) ** 2, 0, 1) ** 0.75 + ragged * 2.5 * nz
    rng = np.random.default_rng(w.seed + 1)
    for _ in range(8):  # shoulders and lumps, so it reads as a hill and not a bowl
        a, rr = rng.uniform(0, 2 * math.pi), rng.uniform(0.35, 0.8) * R
        bx, bz = C + math.cos(a) * rr, C + math.sin(a) * rr
        top = top + rng.uniform(3, 8) * np.exp(-((w.XX - bx) ** 2 + (w.ZZ - bz) ** 2) / (2 * rng.uniform(6, 11) ** 2))
    inside = (d < R) | ((top > G + 1.5) & (d < R + 10))
    floor = np.full(d.shape, G)
    if bowl:
        floor = G - np.clip(np.floor((Rc - 6 - d) / 5.0) + 1, 0, bowl).astype(int)
    ymax = int(top[inside].max()) + 1
    for y in range(G - 10, ymax + 1):
        col = inside & (top >= y)
        surf = col & (top < y + 1.2)
        w.layer(y, col & ~surf, STONE)
        w.layer(y, surf, SKIN)
    # rock outcrops and a few small trees on the hill
    for _ in range(int(R * 0.9)):
        a, rr = rng.uniform(0, 2 * math.pi), math.sqrt(rng.uniform(0.05, 0.9)) * R
        x, z = int(C + math.cos(a) * rr), int(C + math.sin(a) * rr)
        y = int(top[x, z])
        if rng.random() < 0.6:
            w._blob(x, y, z, rng.uniform(1.2, 2.6), rng.uniform(1.0, 2.2), rng.uniform(1.2, 2.6),
                    "mossy_cobblestone" if rng.random() < 0.4 else "stone", 0.15)
        elif rng.random() < 0.5:
            for k in range(1, int(rng.integers(5, 8))):
                w.put(x, y + k, z, "log_oak")
            w._blob(x, y + 7, z, 3.0, 2.4, 3.0, "leaves_oak")
    # cavern
    cn = bk.ndimage.gaussian_filter(w.rng.normal(size=(w.X, w.Z)), 3)
    cn /= np.abs(cn).max()
    for y in range(G - bowl, G + Hc + 1):
        t = (y - G) / Hc
        rc = Rc * math.sqrt(max(0.0, 1 - max(t, 0) ** 2)) + 1.6 * cn
        w.clear(y, (d < rc) & (y > floor))
    for y in range(G - bowl - 1, G + 1):
        m = (d < Rc + 1) & (floor == y)
        w.layer(y, m, FLOORMIX)
        w.layer(y - 1, m, "hill_stone")
    if crown_hole:
        hole = d < crown_hole + 2.5 * cn
        for y in range(G + Hc - 6, ymax + 2):
            w.clear(y, hole)
        # fallen crown: rubble heaps on the floor below the rim, moss and a few roots
        for _ in range(26):
            a = w.rng.uniform(0, 2 * math.pi)
            rr = w.rng.uniform(crown_hole * 0.6, Rc - 4)
            x, z = C + math.cos(a) * rr, C + math.sin(a) * rr
            if abs(x - C) < 6 and z > C:
                continue
            w._blob(x, G + 1, z, w.rng.uniform(1.5, 3), w.rng.uniform(1, 2.2), w.rng.uniform(1.5, 3),
                    "hill_moss" if w.rng.random() < 0.5 else "hill_stone", holes=0.1)
    return top, floor


def ceiling_at(w, x, z, y0, y1):
    for y in range(y1, y0, -1):
        if w.get(x, y, z) == "air" and w.get(x, y + 1, z) != "air":
            return y
    return None


def stalactites(w, Rc, Hc, n=46, ore=0.12, seed=0):
    """TF hollow-hill stalactites: stone cones hanging from the roof, studded with ore"""
    rng = np.random.default_rng(seed + 5)
    for _ in range(n):
        a = rng.uniform(0, 2 * math.pi)
        rr = math.sqrt(rng.uniform(0.02, 1)) * (Rc - 3)
        x, z = int(round(C + math.cos(a) * rr)), int(round(C + math.sin(a) * rr))
        top = ceiling_at(w, x, z, G + 4, G + Hc + 3)
        if top is None:
            continue
        L = int(rng.integers(3, 11))
        rad = 0.6 + L * 0.22
        for k in range(L):
            r = rad * (1 - k / L)
            for dx in range(-2, 3):
                for dz in range(-2, 3):
                    if dx * dx + dz * dz <= r * r + 0.3:
                        m = ORES[int(rng.integers(0, len(ORES)))] if rng.random() < ore else \
                            ("hill_stone" if rng.random() < 0.7 else "hill_stone_alt")
                        w.put(x + dx, top - k, z + dz, m, only_air=True)
    # stalagmites around the rim
    for _ in range(n // 2):
        a = rng.uniform(0, 2 * math.pi)
        rr = rng.uniform(Rc - 6, Rc - 1.5)
        x, z = int(round(C + math.cos(a) * rr)), int(round(C + math.sin(a) * rr))
        if abs(x - C) < 7 and z > C:
            continue
        L = int(rng.integers(2, 7))
        base = G + 1
        while w.get(x, base, z) != "air" and base < G + 8:
            base += 1
        for k in range(L):
            r = (0.5 + L * 0.2) * (1 - k / L)
            for dx in range(-2, 3):
                for dz in range(-2, 3):
                    if dx * dx + dz * dz <= r * r + 0.3:
                        w.put(x + dx, base + k, z + dz, "hill_stone" if rng.random() < 0.8 else "hill_rubble", only_air=True)


def tunnel(w, ang, r0, r1, half=3.5, h=8, mat=(("hill_moss", 0.5), ("hill_rubble", 0.5)), floor_y=G):
    """arched cave mouth from radius r0 out to r1 along angle ang"""
    ca, sa = math.cos(ang), math.sin(ang)
    for s in np.arange(r0, r1, 0.5):
        cx, cz = C + ca * s, C + sa * s
        for o in np.arange(-half - 1.5, half + 1.6, 0.5):
            x, z = cx - sa * o, cz + ca * o
            for y in range(floor_y + 1, floor_y + h + 3):
                e = (o / half) ** 2 + ((y - floor_y - 1) / h) ** 2
                if e <= 1:
                    w.put(x, y, z, "air")
                elif e <= 1.5 and w.get(x, y, z) != "air":
                    w.put(x, y, z, mat if isinstance(mat, str) else
                          (mat[0][0] if hsh(x, y, z, 2) < mat[0][1] else mat[1][0]))
            if abs(o) <= half:
                w.put(x, floor_y, z, "floor_dirt" if hsh(x, 0, z, 4) < 0.4 else "floor_gravel")


def lava_pools(w, Rc, n=7, skip_ang=math.pi / 2, floor=None, seed=0):
    rng = np.random.default_rng(seed + 9)
    for i in range(n):
        a = 2 * math.pi * (i + rng.uniform(0.2, 0.8)) / n
        if abs((a - skip_ang + math.pi) % (2 * math.pi) - math.pi) < 0.45:
            continue
        rr = Rc - rng.uniform(3, 6)
        x, z = C + math.cos(a) * rr, C + math.sin(a) * rr
        m = w.disc(x, z, rng.uniform(1.8, 3.2))
        y = G if floor is None else int(floor[int(x), int(z)])
        w.layer(y, m, "hazard")
        w.layer(y - 1, m, "hazard_bed")


def dais(w, r=5, y=None):
    """the body's standing ground: scorched rock with old bones pushed to its edge"""
    y = G if y is None else y
    d = w.disc(C, C, r)
    w.layer(y, d, (("floor_dirt", 0.3), ("floor_gravel", 0.25), ("hazard_bed", 0.15), ("scorch", 0.3)))
    rng = np.random.default_rng(3)
    for _ in range(10):
        a = rng.uniform(0, 2 * math.pi)
        rr = r + rng.uniform(1, 4)
        x, z = C + math.cos(a) * rr, C + math.sin(a) * rr
        w._blob(x, y + 1, z, rng.uniform(0.8, 1.8), rng.uniform(0.6, 1.2), rng.uniform(0.8, 1.8), "bones", 0.05)


def burn_sconces(w, Rc, n=6, skip=math.pi / 2):
    """fire bowls on the rim: the player has fire to burn the stumps shut"""
    for i in range(n):
        a = 2 * math.pi * (i + 0.5) / n
        if abs((a - skip + math.pi) % (2 * math.pi) - math.pi) < 0.4:
            continue
        x, z = C + math.cos(a) * (Rc - 2.5), C + math.sin(a) * (Rc - 2.5)
        y = G + 1
        while w.get(x, y, z) != "air" and y < G + 8:
            y += 1
        w.put(x, y, z, "kerb")
        w.put(x, y + 1, z, "light")


def cams(R, Hh, Rc, mouth=math.pi / 2, cut=True):
    ca, sa = math.cos(mouth), math.sin(mouth)
    side = mouth + 0.75
    ov = {"eye": (C + math.cos(side) * (R + 62), G + Hh + 30, C + math.sin(side) * (R + 62)),
          "target": (C, G + Hh * 0.45, C), "fov": 55, "fog": 300}
    ar = {"eye": (C + math.cos(side) * (Rc + 20), G + 34, C + math.sin(side) * (Rc + 20)),
          "target": (C, G + 3, C), "fov": 62, "amb": 0.42}
    if cut:
        ar["cut"] = [(C, C, side, 7, G + 2)]
    en = {"eye": (C + ca * (R + 26) + math.cos(mouth + 1.57) * 9, G + 7, C + sa * (R + 26) + math.sin(mouth + 1.57) * 9),
          "target": (C + ca * (R - 4), G + 6, C + sa * (R - 4)), "fov": 62}
    return {"overview": ov, "arena": ar, "entrance": en}


# ------------------------------------------------------------------ A: the hill, grown
def build_A():
    """The original's single round hill, half again as big; one cave mouth, a domed hall with ore stalactites, lava
    seeps along the wall and a bone-strewn dais for the body."""
    w = World(220, 100, 220, seed=31)
    R, Hh, Rc, Hc = 46, 38, 30, 26
    swamp(w, R, [math.pi / 2])
    hill(w, R, Hh, Rc, Hc)
    stalactites(w, Rc, Hc, n=60)
    tunnel(w, math.pi / 2, Rc - 3, R + 6)
    lava_pools(w, Rc, n=8)
    burn_sconces(w, Rc)
    dais(w)
    # two small vent shafts in the dome: thin beams of swamp light onto the floor
    for a in (0.6, 3.6):
        x, z = C + math.cos(a) * 12, C + math.sin(a) * 12
        for y in range(G + 10, G + Hh + 4):
            w.clear(y, w.disc(x, z, 1.2))
    return w, cams(R, Hh, Rc)


# ------------------------------------------------------------------ B: terraced bowl
def build_B():
    """The same hill, but the mouth opens onto a high ledge and the floor steps down in three terraces to a sunken
    pit where the body stands; the heads rise to the ledge and the player fights down the steps."""
    w = World(220, 100, 220, seed=32)
    R, Hh, Rc, Hc = 48, 40, 32, 28
    swamp(w, R, [math.pi / 2])
    _, floor = hill(w, R, Hh, Rc, Hc, bowl=6)
    stalactites(w, Rc, Hc, n=56, seed=1)
    tunnel(w, math.pi / 2, Rc - 4, R + 6, half=4.5, h=10)
    # the mouth is a tall cleft split up the hill's face, and a lava rill runs out of it into the swamp
    for s_ in np.arange(Rc - 6, R + 8, 0.5):
        z = C + s_
        for y in range(G + 1, G + 30):
            hw = 1.6 + 1.2 * hsh(0, y, 0, 3) - (y - G) * 0.03
            for x in np.arange(C - hw, C + hw + 0.01, 0.5):
                w.put(x, y, z, "air")
    for s_ in range(int(R - 2), int(R + 26)):
        x = C + 3 + round(2.5 * math.sin(s_ * 0.25))
        y = int(w.H[x, C + s_]) if s_ > R + 4 else G
        w.put(x, y, C + s_, "hazard")
        w.put(x + 1, y, C + s_, "hazard")
        w.put(x, y - 1, C + s_, "hazard_bed")
    # terrace lips: cobble kerbs on each step edge
    d = np.hypot(w.XX - C, w.ZZ - C)
    for y in range(G - 6, G):
        lip = (floor == y) & (np.roll(floor, 1, 0) > y) | (floor == y) & (np.roll(floor, -1, 0) > y) | \
              (floor == y) & (np.roll(floor, 1, 1) > y) | (floor == y) & (np.roll(floor, -1, 1) > y)
        w.layer(y, lip & (d < Rc), (("kerb", 0.6), ("hill_rubble", 0.4)))
    # ramps down the steps from the mouth
    for s in range(0, 22):
        z = C + Rc - 4 - s
        y = int(floor[C, z])
        for x in range(C - 2, C + 3):
            w.put(x, y, z, "S:kerb:south:bottom" if floor[C, z - 1] < y else "floor_gravel")
    # lava channel around the pit, the jumpable ring's natural twin
    pit = int(floor[C, C])
    w.layer(pit, w.ring(C, C, 10, 1), "hazard")
    w.layer(pit - 1, w.ring(C, C, 10, 1), "hazard_bed")
    lava_pools(w, Rc, n=6, floor=floor, seed=2)
    burn_sconces(w, Rc)
    dais(w, r=6, y=pit)
    return w, cams(R, Hh, Rc)


# ------------------------------------------------------------------ C: broken crown
def build_C():
    """The same hill whose crown has fallen in: a wide hole of sky over the hall, rubble and roots on the floor, so
    mortar shells arc in daylight; the cave mouth stays the only way in."""
    w = World(220, 100, 220, seed=33)
    R, Hh, Rc, Hc = 46, 36, 30, 26
    swamp(w, R, [math.pi / 2])
    hill(w, R, Hh, Rc, Hc, crown_hole=13)
    stalactites(w, Rc, Hc, n=40, seed=2)
    tunnel(w, math.pi / 2, Rc - 3, R + 6)
    lava_pools(w, Rc, n=7, seed=3)
    burn_sconces(w, Rc)
    dais(w)
    # roots and vines hanging from the broken rim, a dead swamp tree grown in the light
    d = np.hypot(w.XX - C, w.ZZ - C)
    rim = (d > 12) & (d < 17)
    for x, z in zip(*np.nonzero(rim & (hsh(w.XX, 0, w.ZZ, 8) < 0.12))):
        top = ceiling_at(w, x, z, G + 6, G + Hh + 4)
        if top:
            for k in range(int(3 + hsh(x, 1, z) * 8)):
                w.put(x, top - k, z, "roots", only_air=True)
    for y in range(G + 1, G + 9):
        w.put(C + 9, y, C - 7, "log_dark_oak")
    w._blob(C + 9, G + 10, C - 7, 3.5, 2.2, 3.5, "leaves_oak", 0.3)
    cm = cams(R, Hh, Rc, cut=False)
    cm["overview"].update(eye=(C + 70, G + Hh + 58, C + 82), target=(C, G + Hh * 0.5, C))
    cm["arena"] = {"eye": (C + 5, G + Hh + 16, C + 14), "target": (C - 1, G, C - 4), "fov": 72, "amb": 0.42}
    return w, cm


BUILDERS = {"A": build_A, "B": build_B, "C": build_C}


# ------------------------------------------------------------------ rendering
def extend_palette(vr):
    """render-only looks for blocks the shared renderer has no entry for"""
    sp = {"lava": ("lava_still", "lava_still", None), "water": ("water_still", "water_still", (0.32, 0.45, 0.42)),
          "magma_block": ("magma", "magma", None), "campfire": ("campfire_log_lit", "fire_0", None),
          "soul_campfire": ("soul_campfire_log_lit", "soul_fire_0", None),
          "hanging_roots": ("hanging_roots", "hanging_roots", None), "mangrove_roots": ("mangrove_roots_top", "mangrove_roots_side", None),
          "redstone_lamp_on": ("redstone_lamp_on", "redstone_lamp_on", None), "lantern": ("lantern", "lantern", None),
          "iron_bars": ("iron_bars", "iron_bars", None), "ladder": ("ladder", "ladder", None),
          "sweet_berry_bush": ("sweet_berry_bush_stage3", "sweet_berry_bush_stage3", None)}
    em = {"lava": ((1.0, 0.45, 0.12), 0.85), "magma_block": ((1.0, 0.4, 0.1), 0.3), "campfire": ((1.0, 0.6, 0.25), 0.9),
          "redstone_lamp_on": ((1.0, 0.55, 0.35), 0.7), "lantern": ((1.0, 0.75, 0.4), 0.9),
          "shroomlight": ((1.0, 0.65, 0.35), 0.8), "glowstone": ((1.0, 0.8, 0.5), 0.8),
          "redstone_block": ((1.0, 0.2, 0.15), 0.25), "verdant_froglight": ((0.6, 1.0, 0.6), 0.8),
          "pearlescent_froglight": ((0.95, 0.75, 1.0), 0.8), "crying_obsidian": ((0.7, 0.3, 1.0), 0.4)}
    for k, v in sp.items():
        vr.SPECIAL.setdefault(k, v)
    for k, v in em.items():
        vr.EMIT.setdefault(k, v)


def resolve_roles(w, roles):
    """swap role names for their default blocks (stairs, slabs and walls keep their shape prefix)"""
    out = []
    for m in w.mats:
        parts = m.split(":")
        if len(parts) > 1 and parts[0] in ("S", "L", "W"):
            parts[1] = roles.get(parts[1], parts[1])
            out.append(":".join(parts))
        else:
            out.append(roles.get(m, m))
    w.mats = out


def apply_cut(w, cut):
    """cut: list of boxes (x0, x1, y0, y1, z0, z1) or half-spaces (cx, cz, angle, off, y0): removes everything
    from y0 up on the camera side of a vertical plane `off` blocks from (cx, cz) toward `angle`"""
    W = w.W
    for c in cut:
        if len(c) == 6:
            x0, x1, y0, y1, z0, z1 = (int(v) for v in c)
            W[max(x0, 0):x1, max(y0, 0):y1, max(z0, 0):z1] = 0
        else:
            cx, cz, ang, off, y0 = c
            m = (w.XX - cx) * math.cos(ang) + (w.ZZ - cz) * math.sin(ang) > off
            xs, zs = np.nonzero(m)
            W[xs, int(y0):, zs] = 0


def render(name, prefix, builders, roles, argv):
    """one sheet per option: overview on top, arena and entrance below. No text on the images."""
    import voxel_render as vr
    from PIL import Image
    extend_palette(vr)
    try:
        import ctypes
        k = ctypes.windll.kernel32
        k.SetPriorityClass(k.GetCurrentProcess(), 0x4000)
    except Exception:
        pass
    out = os.path.join(ROOT, "build", "struct_dir", name)
    os.makedirs(out, exist_ok=True)
    scale = float(argv[argv.index("--scale") + 1]) if "--scale" in argv else 1.0
    opts = [a for a in argv if a in builders] or sorted(builders)
    for o in opts:
        w, cams_ = builders[o]()
        resolve_roles(w, roles)
        base = vr.Grid(w)
        shots = []
        for v in ("overview", "arena", "entrance"):
            cam = dict(cams_[v])
            kw = {k: cam.pop(k) for k in ("fog", "amb", "interior_floor", "exposure", "sun") if k in cam}
            grid = base
            if "cut" in cam:
                keep = w.W.copy()
                apply_cut(w, cam.pop("cut"))
                grid = vr.Grid(w)
                w.W = keep
            W_, H_ = (int(1600 * scale), int(900 * scale)) if v == "overview" else (int(800 * scale), int(450 * scale))
            shots.append(vr.render_view(grid, cam, W=W_, H=H_, **kw))
            print(name, o, v, flush=True)
        pad = max(2, int(8 * scale))
        sw = shots[0].width
        sheet = Image.new("RGB", (sw + 2 * pad, shots[0].height + shots[1].height + 3 * pad), (18, 18, 22))
        sheet.paste(shots[0], (pad, pad))
        sheet.paste(shots[1], (pad, shots[0].height + 2 * pad))
        sheet.paste(shots[2], (pad + sw - shots[2].width, shots[0].height + 2 * pad))
        sheet.save(os.path.join(out, f"{prefix}_{o}.png"), optimize=True)


if __name__ == "__main__":
    render(NAME, "hydra", BUILDERS, ROLES, sys.argv[1:])
