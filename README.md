# Twilight Reckoning

Twilight Reckoning reworks the Twilight Forest bosses and adds four new ones. Every boss has health phases and attacks that show a warning before they land.

## Reworked bosses

- Lich
- Naga
- Minoshroom
- Hydra
- Knight Phantom
- Ur-Ghast
- Alpha Yeti
- Snow Queen

The Lich fights from a rebuilt Lich Tower.

## New bosses

Each new boss has its own small structure where Twilight Forest has none.

- Dread in the Final Castle
- Keeper in the Hedge Maze
- Thorn in the Thornlands
- Bog Brute in the Fire Swamp

## Boss bars

Every boss has a handmade boss bar.

## Boss bags

Every boss drops a bag with Twilight Forest materials and vanilla supplies, and sometimes a rare piece of gear.

When these mods are installed, the bags also hold rewards from them.

- Tinkers' Construct
- Hephaestus Forge
- Metallurgy
- Thaumaturge
- Occultism
- Forbidden Arcanus

## Datapacks

Datapacks can change the following.

- Boss numbers in `boss_tuning`, one file per boss
- Boss bag loot tables
- Which blocks, structures and items the new bosses use, through tags
- Placement and biomes of the Thorn and Bog Brute structures
- The blocks of every rebuilt boss structure, through structure palettes

## Structure palettes

The rebuilt Twilight Forest boss structures are built from block roles such as wall, floor, pillar and roof. Each
structure has a palette file at `data/twilightreckoning/twilightreckoning_palette/<structure>.json`. A pack that ships
the same file replaces roles one at a time.

```json
{
  "roles": {
    "wall": {
      "default": "minecraft:mossy_stone_bricks",
      "blocks": [
        {"block": "minecraft:mossy_stone_bricks", "weight": 5},
        {"block": "minecraft:cracked_stone_bricks", "weight": 2},
        {"block": "othermod:old_bricks", "weight": 3, "requires_mod": "othermod"}
      ]
    }
  }
}
```

- `default` is the block the structure is built with.
- `blocks` is a weighted list of blocks placed instead. Stairs, slabs and walls follow along when the picked block has them.
- An entry with `requires_mod` is skipped when that mod is missing. An empty list keeps the default.
- Palettes ship for the Naga Courtyard, Hedge Maze, Labyrinth boss hall, Lich Tower, Hydra Lair, Knight Stronghold,
  Dark Tower, Yeti Lair, Aurora Palace, Thorn arena and Bog Brute ruin.

## Requirements

- Minecraft 26.1.2
- NeoForge
- Twilight Forest 4.9 or newer
- Fundamentum 2.4.2 or newer

## Credits

Made by Oculifelis. Twilight Forest belongs to the Twilight Forest team, and this mod includes none of its code or art.

## License

LGPL-3.0-or-later. The license texts are in LICENSE and COPYING.
