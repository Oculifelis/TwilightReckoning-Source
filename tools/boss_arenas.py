"""Build the structure templates for the Thorn and Bog Brute arenas.

    python tools/boss_arenas.py

Writes src/main/resources/data/twilightreckoning/structure/
    thorn_arena.nbt       bramble-ringed ruin in the Thornlands: a round paved floor (radius 11) for the spirit duel,
                          a ring of thorns two to four high with broken stone pillars and four openings
    sunken_bog_ruin.nbt   sunken ruin in the Fire Swamp: a mud and flagstone floor (23x23) inside a broken stone wall
                          two to six high, four fire jets on the diagonals for the fly-swarm burn, a few puddles

Both are 29 wide, 12 tall: two foundation layers, the floor on layer 2 and nine layers of open air above it, so the
fights get the same open room as their self-test arenas. Columns outside the footprint are left as structure void.
The output is the same on every run.
"""
import math
import os

import nbtlib
from nbtlib import Compound, Int, List, String

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, "src/main/resources/data/twilightreckoning/structure")
DATA_VERSION = 4790
W, H = 29, 12
C = W // 2
FLOOR = 2
THORNS = ("twilightforest:brown_thorns", "twilightforest:green_thorns")


def hsh(x, y, z, salt=0):
    """stable value in [0, 1) for a cell"""
    n = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ (salt * 2654435761)
    n = (n ^ (n >> 13)) * 1274126177
    n ^= n >> 16
    return (n & 0xFFFFFF) / float(0x1000000)


def pick(h, table):
    """table: [(weight, block), ...]; h in [0, 1)"""
    total = sum(w for w, _ in table)
    acc = 0.0
    for w, b in table:
        acc += w / total
        if h < acc:
            return b
    return table[-1][1]


class Grid:
    def __init__(self):
        self.cells = {}

    def put(self, x, y, z, name, **props):
        self.cells[(x, y, z)] = (name, props)

    def get(self, x, y, z):
        return self.cells.get((x, y, z), (None, {}))[0]

    def join_thorns(self):
        """thorn stacks connect to the thorns next to them, as the block itself would"""
        steps = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1), "south": (0, 0, 1),
                 "west": (-1, 0, 0), "east": (1, 0, 0)}
        for (x, y, z), (name, props) in list(self.cells.items()):
            if name in THORNS:
                p = {"axis": "y"}
                for side, (dx, dy, dz) in steps.items():
                    p[side] = "true" if self.get(x + dx, y + dy, z + dz) in THORNS else "false"
                self.cells[(x, y, z)] = (name, p)

    def save(self, path):
        palette, pidx, blocks = [], {}, []
        for (x, y, z) in sorted(self.cells, key=lambda k: (k[1], k[2], k[0])):
            name, props = self.cells[(x, y, z)]
            key = (name, tuple(sorted(props.items())))
            if key not in pidx:
                pidx[key] = len(palette)
                entry = {"Name": String(name)}
                if props:
                    entry["Properties"] = Compound({a: String(b) for a, b in sorted(props.items())})
                palette.append(Compound(entry))
            blocks.append(Compound({"pos": List[Int]([Int(x), Int(y), Int(z)]), "state": Int(pidx[key])}))
        root = Compound({
            "DataVersion": Int(DATA_VERSION),
            "size": List[Int]([Int(W), Int(H), Int(W)]),
            "palette": List[Compound](palette),
            "blocks": List[Compound](blocks),
            "entities": List[Compound]([]),
        })
        os.makedirs(os.path.dirname(path), exist_ok=True)
        nbtlib.File(root).save(path, gzipped=True)
        return len(blocks), len(palette)


PAVING = [(50, "minecraft:stone_bricks"), (25, "minecraft:mossy_stone_bricks"), (15, "minecraft:cracked_stone_bricks"),
          (10, "minecraft:moss_block")]
RUIN = [(45, "minecraft:mossy_stone_bricks"), (30, "minecraft:stone_bricks"), (25, "minecraft:cracked_stone_bricks")]


def thorn_arena():
    g = Grid()
    for x in range(W):
        for z in range(W):
            dx, dz = x - C, z - C
            r = math.hypot(dx, dz)
            if r > 14.2:
                continue
            g.put(x, 0, z, "minecraft:dirt")
            g.put(x, 1, z, "minecraft:dirt")
            if dx == 0 and dz == 0:
                floor = "minecraft:chiseled_stone_bricks"
            elif 6.5 <= r <= 7.4:
                floor = "minecraft:mossy_cobblestone"   # old circle laid into the paving
            elif r <= 11.5:
                floor = pick(hsh(x, FLOOR, z, 1), PAVING)
            else:
                floor = "minecraft:podzol" if hsh(x, FLOOR, z, 2) < 0.35 else "minecraft:grass_block"
            g.put(x, FLOOR, z, floor)
            for y in range(FLOOR + 1, H):
                g.put(x, y, z, "minecraft:air")
            if not 12.0 <= r <= 13.8:
                continue
            if abs(dx) <= 1 or abs(dz) <= 1:
                continue   # four openings
            a = math.degrees(math.atan2(dz, dx)) % 360
            pillar = min(abs(a - (22.5 + 45 * k)) for k in range(8)) * r * math.pi / 180 < 0.8 and r >= 12.5
            if pillar:
                k = round(((a - 22.5) % 360) / 45) % 8
                top = FLOOR + (3, 5, 2, 4, 5, 3, 4, 2)[k]
                for y in range(FLOOR + 1, top + 1):
                    g.put(x, y, z, pick(hsh(x, y, z, 3), RUIN))
                continue
            if hsh(x, 0, z, 4) < 0.12:
                continue   # ragged ring
            top = FLOOR + 2 + int(hsh(x, 0, z, 5) * 3)
            kind = THORNS[0] if hsh(x, 0, z, 6) < 0.7 else THORNS[1]
            for y in range(FLOOR + 1, top + 1):
                g.put(x, y, z, kind)
    g.join_thorns()
    return g


def sunken_bog_ruin():
    g = Grid()
    jets = {(C + sx * 6, C + sz * 6) for sx in (-1, 1) for sz in (-1, 1)}
    puddles = set()
    for px, pz, cells in ((-7, 2, 3), (5, -8, 2), (-2, 8, 3), (8, 3, 2), (-9, -5, 2)):
        for i in range(cells):
            puddles.add((C + px + (i % 2), C + pz + (i // 2)))
    for x in range(W):
        for z in range(W):
            dx, dz = x - C, z - C
            d = max(abs(dx), abs(dz))
            g.put(x, 0, z, "minecraft:packed_mud")
            g.put(x, 1, z, "minecraft:mud")
            if d >= 14:
                g.put(x, FLOOR, z, "minecraft:mud")
                continue   # outer band keeps the swamp's own ground and water above it
            if (x, z) in jets:
                floor = "twilightforest:fire_jet"
            elif (x, z) in puddles:
                floor = "minecraft:water"
            elif d <= 2:
                floor = "minecraft:chiseled_stone_bricks" if d == 0 else "minecraft:mossy_stone_bricks"
            elif d <= 11:
                h = hsh(x, FLOOR, z, 11)
                floor = "minecraft:mud" if h < 0.5 else pick(hsh(x, FLOOR, z, 12), [
                    (40, "minecraft:mossy_stone_bricks"), (25, "minecraft:mud_bricks"), (20, "minecraft:cracked_stone_bricks"),
                    (15, "minecraft:mossy_cobblestone")])
            else:
                floor = pick(hsh(x, FLOOR, z, 13), RUIN)
            g.put(x, FLOOR, z, floor)
            for y in range(FLOOR + 1, H):
                g.put(x, y, z, "minecraft:air")
            if (x, z) in puddles and hsh(x, 0, z, 14) < 0.4:
                g.put(x, FLOOR + 1, z, "minecraft:lily_pad")
            if d < 12:
                continue
            along = dz if abs(dx) >= abs(dz) else dx
            if abs(along) <= 1 and d == 12 or abs(along) <= 1 and d == 13:
                top = FLOOR + 1   # doorway: a one-block sill keeps the swamp water out
            elif abs(dx) >= 12 and abs(dz) >= 12:
                top = FLOOR + 5 + int(hsh(x, 0, z, 15) * 2)   # corners stand tallest
            else:
                seg = (along + 20) // 3
                top = FLOOR + 2 + int(hsh(seg, d, dx > dz, 16) * 3)
            for y in range(FLOOR + 1, top + 1):
                g.put(x, y, z, pick(hsh(x, y, z, 17), RUIN + [(15, "minecraft:mud_bricks")]))
    return g


def main():
    for name, build in (("thorn_arena", thorn_arena), ("sunken_bog_ruin", sunken_bog_ruin)):
        n, p = build().save(os.path.join(OUT, name + ".nbt"))
        print(f"{name}.nbt  {n} blocks, {p} states")


if __name__ == "__main__":
    main()
