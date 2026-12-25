# game_data content pack v1

Starter JSON content for `jvm-dungeon-crawler` (built against `dd27f75` on `custom-assets-refactor`, with `engine-procgen` from `jvm-engine` `main` at `b00e7b6`). It adds room variety the generator can actually exercise (open ceilings, hazards, locked and secret doors, subrooms) plus monster bands for every depth 0-9.

## What is in the pack

| Path | Status |
| --- | --- |
| `game_data/templates/*.json` | The 17 existing templates, byte-identical, plus **18 new templates** (35 total) |
| `game_data/monsters.json` | **Replaces** the existing file: the 7 existing monsters and depth rows 0-2 are unchanged, 15 monsters and depth rows 4-9 are added |

Not included, and not changed: `items.json`, `loot_tables.json`, `progression.json`, `biomes/*.json`, `palettes/*.json`, `block_palette.json`.

## New templates (18)

All new templates are flat in `game_data/templates/`. `TemplateLibrary.loadDirectory` lists only the files directly in the directory (it does not recurse), and both biome files point `templates` at `game_data/templates`, so subfolders would be ignored. Both biomes therefore share all 35 templates.

**Open ceiling / shaft (3)** - these set `ceiling: "EMPTY"` and the `OPEN_CEILING` flag. The renderer removes the lid only for `FLAG_OPEN_CEILING`; an EMPTY ceiling alone keeps the default lid.
- `skylight_hall` (normal, 11x7)
- `shaft_junction` (junction, 7x7, four connectors)
- `sunken_atrium` (normal, 11x9, water under an open ceiling)

**Hazard rooms (4)**
- `water_channel_hall` (water channel crossed by a walkable bridge, obstacle pillars)
- `deep_water_basin` (deep-water basin with a walkable rim, 3 connectors)
- `lava_bridge_chamber` (lava field with a bridge column)
- `pit_chasm_crossing` (pit chasm with a bridge column)
Hazard tiles carry `NO_SPAWN`; bridges carry `NO_HAZARD`. Blocking hazards (deep water, lava, pit) never cut the path between connectors.

**Locked and secret doors (2)** - the locked/secret door is an internal partition, not a connector, so stitching is unaffected.
- `locked_vault_hall` (vault alcove behind a `LOCKED_DOOR`)
- `secret_passage_hall` (side passage behind a `SECRET_DOOR`)

**Varied normal and junction rooms (4)**
- `great_hall` (13x9, four 5x3 nook slots)
- `offset_tee_hall` (junction, 11x7, offset south connector)
- `pillared_gallery_long` (13x9, obstacle pillars, two 3x3 slots)
- `divided_barracks` (11x9, obstacle divider wall, four 3x3 slots)

**Fixed boss floors (2)** - ids match `progression.json` (`"template": "boss_crypt_01"` / `"boss_deep_01"`), roles `["boss"]`.
- `boss_crypt_01` (15x11, open-ceiling centrepiece, obstacle pillars, `NO_SPAWN`+`NO_HAZARD` entrance tiles, four 3x3 slots)
- `boss_deep_01` (15x11, lava rims, obstacle pillars, safe entrance tiles, four 3x3 slots)

**Extra nooks (3)** - all 3x3 so they fit the 3x3 and 5x3 slots.
- `nook_lightwell` (open ceiling)
- `nook_basin` (deep water, `NO_SPAWN`)
- `nook_pillar_alcove` (obstacle pillars, centre cell `PROTECTED`)

Only `Tile` enum names are used. Every connector cell is a `DOOR` tile (a connector on a wall can overwrite a neighbour's door and split the floor; this was found and fixed during validation).

## monsters.json

22 monsters total (7 existing + 15 new). `voxelsPerTile: 11` and `stairsClearance: 6` are unchanged.

New ids and species (species strings are the ones the figure loader builds from the body manifests):

| id | species | body |
| --- | --- | --- |
| rat | rat/male | quadruped_small |
| hyena | hyena/male | quadruped_small |
| bat | bat/male | bird_medium |
| crab | crab/male | crustacean |
| mosscrawler | mosscrawler/male | arthropod |
| monitor | monitor/male | quadruped_low |
| vampirebat | vampirebat/male | bird_medium |
| bonerattler | bonerattler/male | quadruped_medium |
| darkhound | darkhound/male | quadruped_medium |
| salamander | salamander/male | quadruped_low |
| frostfang | frostfang/male | quadruped_medium |
| huskbrute | huskbrute | biped_large |
| stonegolem | stonegolem/male | golem |
| lavadrake | lavadrake/male | quadruped_low |
| ogre | ogre/male | biped_large |

Depth rows: 0, 1, 2 (unchanged), 4, 5, 6, 7, 8, 9. There is deliberately **no depth 3 row**: depth 3 keeps using the depth 2 row, because the existing test `RunProgressionTest.monsterSpawningScalesWithRunDepth` expects depth 3 to roll only wolf/bear/troll. Every depth 0-9 still has eligible monsters.

`hp_placeholder`, `damage_placeholder`, `speed_placeholder`, levels and group sizes are **placeholders for later balancing**.

Caveats:
- The figure loader (`NpcFigure.bodies`) loads large bipeds and the animal families only. `biped_small` and humanoid (`character`) species from the catalog (goblins, husks, cultists, ...) are not loadable, so none were added.
- Catalog species names do not always match loader species strings (for example catalog `crawler_moss` is loader `mosscrawler`, `vampire_bat` is `vampirebat`, `husk_brute` is `huskbrute`). The pack uses the loader strings, and each new species/body pair was checked against the body manifests.
- The new bodies `bird_medium`, `crustacean`, `quadruped_low` and `golem` are loaded by the same animal path as the existing bodies, but were not visually checked in-game.

## How to drop it in

From the `jvm-dungeon-crawler` repo root, with this pack unzipped:

```
cp -r <pack>/game_data/templates/. game_data/templates/
cp <pack>/game_data/monsters.json game_data/monsters.json
```

No code edits are needed.

## Validation results

Engine classes were compiled directly with Java 21 from `jvm-engine` `main` (`b00e7b6`) and exercised by a harness using the real `TemplateLibrary`, `MiniJson`, `TemplateTransform` and `TemplateStitchGenerator`, with the same stitch settings as `FloorGenerator.stitchConfig` (start `start`, fill `normal`+`junction`, exit `exit`, 64x64 attached map).

- Templates loaded by `TemplateLibrary.loadDirectory`: 35 of 35, no errors; each file also parsed on its own. The 17 originals are byte-identical to the repo.
- `TemplateTransform`: all 18 new templates survive four quarter-turns and double mirrors exactly.
- Stitch runs: 6 floor configs from `progression.json` (min/max rooms 8/12, 9/14, 10/16, 10/15, 11/17, 12/18; subroom depth 2 or 3) x seeds 1-20 = **120 runs, 120 passed**, 0 exceptions.
  - Checks passed: valid `stairsUp`/`stairsDown`, `stairsDown` reachable on foot from `stairsUp`, every room with open floor reachable (directly or through a locked/secret door), no `DOOR` onto `ROCK`.
  - Seen across the pack runs: open-ceiling cells in 19-20 of 20 seeds per config (383-707 cells per 20 seeds), obstacle cells in 16-18 of 20 seeds, hazard cells in 16-20 of 20 seeds, locked doors in 7-8 of 20 seeds, secret doors in 7-11 of 20 seeds, rooms with resolved subrooms 14-19 per 20 seeds. The baseline with only the 17 originals had 0 open-ceiling cells, 0 locked doors, 0 secret doors and 0 resolved subrooms.
  - Pre-existing: seed 19 gives 6 rooms, below `minRooms`, and baseline seed 5 gives 5 rooms. This is not a failure; the generator does not enforce `minRooms` unless the bridge fallback is on.
- Boss templates were stamped alone (with the nook templates) and resolved their subrooms; `boss_crypt_01` shows open ceiling, `boss_deep_01` shows lava.
- `monsters.json`: valid JSON, existing entries unchanged, every species/body pair matches the body manifests, every depth 0-9 has eligible monsters.
- Game test suite on a copy of the repo with the pack dropped in: `:core:test` **121 tests, 0 failures**, 3 skipped, 29 suites.

## Code follow-ups that would help (not required to use the pack)

- `FloorGenerator.stitchConfig` fills only `normal` and `junction`, so `treasure`, `shop`, `secret_exit` and `boss` templates are never stitched into normal floors.
- Fixed boss floors (`layout` = fixed, `templateId` `boss_crypt_01`/`boss_deep_01`) still fall back to accretion; `FloorGenerator` could stamp the fixed template by id.
- Template floors carry no engine placements, so placement-driven monsters, loot and traps do not appear there yet.
- Several optional nook slots are 3x1 (or 3x2 in `lava_bridge_chamber`) and can never fit a nook, including the existing ones in `hall_straight`, `pillar_hall`, `pool_room` and `treasure_room`. They are harmless.
