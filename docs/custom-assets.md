# Custom assets

Custom voxel assets live at the repo root, one folder per asset, with a
single JSON definition named after the folder:

```
custom_assets/<category>/<asset>/<asset>.json
custom_assets/<category>/<asset>/*.vox
```

Categories are `item/`, `npc/`, `placement/`, and `trap/`. There are no
shared manifest files: each JSON carries its own parts, palette, and
gameplay data. Part files always resolve against their own asset folder.

## Scan rule

`CustomAssetRegistry.load(roots)` scans `custom_assets/*/*/` and keeps only
folders containing `<folder>.json`. Each file parses into an `AssetDef`
keyed by its JSON `id`, or `<category>.<folder>` when `id` is missing.
Malformed JSON is logged and skipped; loading never throws.
`getInstance()` caches the registry for the located roots, while `load(roots)`
always builds a fresh one from the given roots.

Custom ids replace converted base asset ids with the same key: the manifest
library loads converted manifests first, then puts each registry asset's raw
JSON under its id, so the custom entry wins.

## AssetDef fields

- `id` — registry key, for example `trap.lever`.
- `category` — folder name, for example `trap`.
- `jsonPath`, `folder` — the definition file and its asset folder.
- `units` — voxel note from the JSON, for example
  `voxels; 11 voxels = 1 tile; z up`.
- `scale` — JSON `scale`, defaulting to `1/11` (eleven voxels per tile).
- `licence` — built from `license`, `credit`, and `source`, joined in that
  order. The three parts are also kept separately.
- `gameplayData` — the `placeable` object, kept as a JsonValue, or null when
  absent (the spellbook and the mimic have no `placeable`).
- `attachPoints` — from `placeable.attach`, as voxel vectors. The altar has
  `offering: [5, 3, 7]`; the sink has `drink: [5, 4, 10]`.
- `paletteSet` — from `palette_set`, for example `"stone"` on placement props.
- `tonePalettes` — palette entries whose value is one RGB array `[r, g, b]`
  or an array of RGB arrays. Everything else is excluded, including
  `cover_indices`, `cover_palettes`, `shared_colors`, `rules`, and `colors`.
  Altar tones are typical: `stone` is an array of RGB triples, `void` is one
  triple `[17, 17, 17]`.
- `body` — `family`, `species`, and `body_type` for npc assets. The mimic
  has `quadruped_low` / `Mimic` / `Male`.
- `skeletonAttr` — the named `skeleton_attr` fields flattened in file order,
  ignoring keys starting with `_`. See pose rows below.
- `pivots`, `states`, `rawJson` — kept as JsonValues.
- `parts` — one `PartDef` per entry in `parts`.

### PaletteDef

- `coverIndices` — `palette.cover_indices`, for example the spellbook's
  `[1, 2, 3]`.
- `sharedColors` — `palette.shared_colors`, keyed by 1-based slot. The
  spellbook carries slot `4: [215, 201, 166]`.
- `namedPalettes` — `palette.cover_palettes` by lowercased cover name
  (umber, oak, crimson, amethyst, azure, teal, slate, sand, gilded, bone),
  each a slot-to-RGB map. Crimson slot 1 is `[114, 68, 57]`. The mimic's
  `palette.colors` is also included as named palette `"default"`.

## PartDef fields

One per `parts` entry:

- `name` — part name; npc slot parts fall back to their `slot`.
- `file` — voxel file name, or null for empty slots (the mimic's
  `head_lower`, `jaw`, `tail_front`, and `tail_rear` have `file: null`).
- `resolvedPath` — the part folder joined with `file`; null when `file` is.
- `size` — voxel size `[x, y, z]` as ints.
- `offset` — voxel offset inside the part file.
- `at` — position relative to the first part, in voxels.
- `pivot` — rotation pivot, or null when unset.
- `scale` — part `scale`, defaulting to the asset scale. The lever handle
  carries `0.0909...`, which is `1/11`.
- `emissive` — glowing-part flag. The altar flames set it true.
- `anim` — animation name, or null. The altar flames use `"flicker"`.
- `modelId` — from `model_id`, for example `trap.lever_base`.
- `slot`, `kind`, `mirror` — npc slot parts (the mimic legs are lateral
  slots with `mirror: false`).

### Attach points on parts

A part `attach` object maps names to `{pos, dir}` voxel vectors. The arrow
trap's part has `projectile_spawn` at `pos [5.5, 2, 6]`, `dir [0, 1, 0]`;
the beam trap has `beam_origin`. These are separate from the asset-level
`attachPoints` above, which come from `placeable.attach`.

### Joints

`joint.type` is `rotate`, `translate`, or `spin`. `axis` and `hinge` are
voxel vectors; a `null` element in `hinge` becomes 0, so the floor hatch
door hinge `[null, 2, 2]` reads as `[0, 2, 2]`. `degPerSec` comes from
`deg_per_sec` (the power crystal gem spins at 45). Joint `states` keys are
lowercased. A number becomes a one-element vector — lever `up` is `[40]`,
`down` is `[140]`; hatch `closed` is `[0]`, `open` is `[-100]`. An array
stays a full vector — button `pressed` is `[0, -2, 0]`, pressure plate
`pressed` is `[0, 0, -1]`, spike trap `extended` is `[0, 0, 11]` and
`retracted` is `[0, 0, 0]`.

### hidden_in

A part may list `hidden_in` states, lowercased at load. `isHiddenIn(state)`
is an exact case-insensitive match only — no substring matching, and nothing
is inferred from top-level state lists. The mimic's four leg parts
(`front_left`, `front_right`, `back_left`, `back_right`) carry
`"hidden_in": ["closed_disguised"]`, so a disguised mimic shows no legs
while `open_snarl` shows all four. `visibleParts(state)` returns the
file-backed parts not hidden in the state; a null or blank state returns
every file-backed part.

Prop rigs copy `hiddenIn` per part, and spawning skips rig parts hidden in
the prop's current state.

## Model index and resolution

The registry indexes model names to voxel files:

- each part's `model_id`, plus the same id with a `custom.voxel.` prefix;
- `<asset id>.<part name>` for every file-backed part;
- the asset's own `source_model_id` (when present) and its `id`, both to its
  first file-backed part.

`AssetResolver` looks a specifier up in order: the custom folder (direct
path, dotted path as slashes, dotted path plus `.vox`, and `X/Y.vox` for
`custom.voxel.X.Y`), then the registry index, then the converted base
assets, then the optional source root. Candidates ending in `.json` are
always dropped, so resolution never returns a JSON file. `ModelPaths`
delegates to the resolver. The converter skips `.ron` files inside
`custom_assets/` for the same reason: custom data is JSON at runtime.

## Catalog behaviour

From the registry, the prop catalog builds:

- models: one `ModelDef` per part with a `model_id`, addressed as
  `custom.voxel.<model_id>` and as `<asset id>.<part name>`, carrying size,
  offset, and pivot;
- rigs: only for `trap` and `placement` assets with two or more parts,
  keyed by asset id and by leaf (folder) name. The spellbook's parts are
  alternative designs and the mimic is an npc figure, so neither gets a
  prop rig;
- placeables: one per asset with `placeable`, keyed by asset id and leaf
  name, with `model` set to the asset id.

## Palette swaps

`AssetDef.paletteSwap(name)` merges `sharedColors` with the named palette,
the named palette winning per slot; an unknown name gives an empty map.
`VoxMesher.applyPaletteSwap` writes 1-based slots into a palette packed as
RGBA8888. `effectivePalette` returns a clone with the swap applied, and
`build(scene, swap)` meshes with the effective palettes without mutating
the scene or model palettes. Wiring uses the swap only when a prop or
catalog entry belongs to a registry asset with cover palettes: the prop
model component carries a cover-name `palette` set from placement data,
defaulting to the first cover name.

## Pose rows and npc assemblies

Custom npc assets register pose rows in `AnimalAttrs` under
`family/species` and `family/species/body_type` (lowercased). Rows are
built from `skeleton_attr` named fields in an explicit per-family order.
For `quadruped_low` the order is `head_upper[2]`, `head_lower[2]`,
`side_head_lower[3]`, `side_head_upper[3]`, `jaw[2]`, `chest[2]`,
`tail_rear[2]`, `tail_rear_length`, `tail_front[2]`, `feet_f[3]`,
`feet_b[3]`, `lean[2]`, `scaler`, `tempo` — 29 floats. Keys starting with
`_` are ignored, including flat-array test fixtures; a missing field logs
a warning and skips the row. Lookup tries the exact key, then the species
without a `/sex` suffix; a miss logs a warning and returns an empty row.

The mimic slots `head_upper` and `head_lower` alias to the central head
bones of `quadruped_low`. `NpcFigure.buildAssembly` turns an npc asset
into an assembly — one part per existing voxel file, bone from `slot`,
offsets, mirror, and `hiddenIn` copied — and `animals()` appends these
after the converted assemblies. `FigureLibrary.load(species, body, state)`
sets the rig state so hidden parts are not drawn; the two-argument load
passes null.

## game_data

Shared non-asset tables live in `game_data/` at the repo root:
`monsters.json` (monster kinds and floor weights, read by `MonsterTable`)
and `block_palette.json` (block colours, read when a floor is built).
Both files are byte-for-byte restorations of the last versions that were
in the tree; edit them only as data tables, never as generated output.
