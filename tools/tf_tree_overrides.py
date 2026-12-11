"""Keep Twilight Forest's trees out of the Lich Tower.

Twilight Forest lets its forest trees grow inside the Lich Tower (their no_structure filter lists
twilightforest:lich_tower under structures_allowed). The revamped tower hangs rooms off its sides, and a canopy tree in
the yard can fill one of them with leaves, so a chest there can't be reached. This writes copies of those placed
features with the tower taken off the allowed list, so no tree grows inside the tower's tiles.

    python tools/tf_tree_overrides.py [path to the Twilight Forest jar]   (default: the one in libs/)
"""
import glob
import json
import os
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources")
TOWER = "twilightforest:lich_tower"


def allowed_without_tower(v):
    if isinstance(v, str):
        return [] if v == TOWER else v
    return [s for s in v if s != TOWER]


def main():
    jar = sys.argv[1] if len(sys.argv) > 1 else glob.glob(os.path.join(ROOT, "libs/twilightforest-*.jar"))[0]
    written = 0
    with zipfile.ZipFile(jar) as z:
        for name in sorted(z.namelist()):
            if not (name.startswith("data/twilightforest/worldgen/placed_feature/") and name.endswith(".json")):
                continue
            feat = json.loads(z.read(name))
            hit = False
            for p in feat.get("placement", []):
                if p.get("type") == "twilightforest:no_structure":
                    a = p.get("structures_allowed", [])
                    if a == TOWER or (isinstance(a, list) and TOWER in a):
                        p["structures_allowed"] = allowed_without_tower(a)
                        hit = True
            if hit:
                path = os.path.join(OUT, name)
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "w", encoding="utf-8", newline="\n") as f:
                    json.dump(feat, f, indent=2)
                    f.write("\n")
                written += 1
                print("wrote", name)
    print(written, "placed features")


if __name__ == "__main__":
    main()
