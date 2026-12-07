"""Builds the Final Castle boss terrace template that replaces Twilight Forest's temporary force field gazebo.

Twilight Forest places data/twilightforest/structure/final_castle/temp/gazebo.nbt on the keep roof by its jigsaw block,
so the new template keeps that jigsaw (centre, one above the floor, facing down) and the boss stand-in entity tagged
final_castle_wip, which Twilight Reckoning swaps for the Final Castle boss spawner. Shape follows Final Castle option A:
a round castle brick terrace with rune rings, twelve pillars and a violet force field dome on ribs, open between them.

    python tools/castle_gazebo.py <path to the original gazebo.nbt>
"""
import math
import sys
from pathlib import Path

import nbtlib
from nbtlib import Compound, Double, Int, List, String

W = 31
H = 17
C = 15
R = 14.5
OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/twilightforest/structure/final_castle/temp/gazebo.nbt"
FF = "twilightforest:violet_force_field"


def build():
    cells = {}
    for x in range(W):
        for z in range(W):
            r = math.hypot(x - C, z - C)
            if r > 15.4:
                continue
            if r <= 1.6:
                b = "twilightforest:bold_castle_brick_tile"
            elif 6.5 <= r < 7.5 or r >= 14.5:
                b = "twilightforest:thick_castle_brick"
            elif 10.5 <= r < 11.5:
                a = math.atan2(z - C, x - C)
                b = "twilightforest:violet_castle_rune_brick" if abs(math.sin(6 * a)) < 0.3 else "twilightforest:thick_castle_brick"
            else:
                b = "twilightforest:castle_brick"
            cells[(x, 0, z)] = (b, {})
            for y in range(1, H):
                rr = math.sqrt((x - C) ** 2 + (y * 1.1) ** 2 + (z - C) ** 2)
                if rr < R - 0.6:
                    cells[(x, y, z)] = ("minecraft:air", {})
    pillars = set()
    for k in range(12):
        a = k * math.pi / 6 + math.pi / 12
        px, pz = round(C + 13.6 * math.cos(a)), round(C + 13.6 * math.sin(a))
        pillars.add((px, pz))
        for y in range(1, 7):
            cells[(px, y, pz)] = ("twilightforest:bold_castle_brick_pillar", {"axis": "y"})
        cells[(px, 7, pz)] = ("twilightforest:violet_castle_rune_brick", {})
    def h(y):
        v = R * R - (y * 1.1) ** 2
        return math.sqrt(v) if v > 0 else 0.0

    def put(r, a, y):
        cells[(round(C + r * math.cos(a)), y, round(C + r * math.sin(a)))] = (FF, {})

    top = int(R / 1.1)
    for y in range(8, top + 1):
        outer = 13.6 if y == 8 else h(y - 1)
        inner = h(y)
        for k in range(12):
            a = k * math.pi / 6 + math.pi / 12
            r = inner
            while r <= outer + 0.01:
                put(r, a, y)
                r += 0.4
        if y in (10, 12) or y == top:
            steps = int(2 * math.pi * outer * 3) + 8
            for i in range(steps):
                a = 2 * math.pi * i / steps
                r = 0.0 if y == top else inner
                while r <= (outer if y == top else max(inner, outer - 0.5)) + 0.01:
                    put(r, a, y)
                    r += 0.4
    # force fields join their neighbours
    sides = {"east": (1, 0, 0), "west": (-1, 0, 0), "south": (0, 0, 1), "north": (0, 0, -1), "up": (0, 1, 0), "down": (0, -1, 0)}
    for pos, (b, props) in list(cells.items()):
        if b == FF:
            p = {"waterlogged": "false"}
            for s, (dx, dy, dz) in sides.items():
                n = cells.get((pos[0] + dx, pos[1] + dy, pos[2] + dz))
                p[s] = "true" if n is not None and n[0] in (FF, "twilightforest:violet_castle_rune_brick") else "false"
            cells[pos] = (b, p)
    cells[(C, 1, C)] = ("minecraft:jigsaw", {"orientation": "down_south"})
    return cells


def main():
    orig = nbtlib.load(sys.argv[1])
    jig = next(b for b in orig["blocks"] if str(orig["palette"][int(b["state"])]["Name"]) == "minecraft:jigsaw")
    marker = next(e for e in orig["entities"] if str(e["nbt"]["id"]) == "minecraft:interaction")
    cells = build()
    palette, index, blocks = [], {}, []
    for pos in sorted(cells):
        b, props = cells[pos]
        key = (b, tuple(sorted(props.items())))
        if key not in index:
            index[key] = len(palette)
            st = Compound({"Name": String(b)})
            if props:
                st["Properties"] = Compound({k: String(v) for k, v in props.items()})
            palette.append(st)
        e = Compound({"pos": List[Int]([Int(pos[0]), Int(pos[1]), Int(pos[2])]), "state": Int(index[key])})
        if b == "minecraft:jigsaw":
            e["nbt"] = jig["nbt"]
        blocks.append(e)
    m = marker["nbt"]
    m.pop("UUID", None)
    m["Pos"] = List[Double]([Double(C + 0.5), Double(1.0), Double(C + 0.5)])
    ent = Compound({"nbt": m, "blockPos": List[Int]([Int(C), Int(1), Int(C)]),
                    "pos": List[Double]([Double(C + 0.5), Double(1.0), Double(C + 0.5)])})
    root = Compound({"size": List[Int]([Int(W), Int(H), Int(W)]), "entities": List[Compound]([ent]),
                     "blocks": List[Compound](blocks), "palette": List[Compound](palette), "DataVersion": orig["DataVersion"]})
    OUT.parent.mkdir(parents=True, exist_ok=True)
    nbtlib.File(root).save(OUT, gzipped=True)
    print(OUT, len(blocks), "blocks", len(palette), "states")


if __name__ == "__main__":
    main()
