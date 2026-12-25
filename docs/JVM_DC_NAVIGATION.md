# JVM Dungeon Crawler — navigation and monster behaviour spec

Status: implemented (all six phases) with headless tests green. In-game
confirmation in fly mode is still pending at time of writing.

Implementation deviations from the sketches below, settled while building:

- Monster world position lives on `PropTransform` (the renderer already reads
  it per frame), not on `MonsterBody`; collision uses `BlockChunks.layeredKindAt`
  because no shared voxel-solid helper existed to extract.
- Universal seeded WANDER became a `roams` per-kind trait with deterministic
  neighbour patrol near the spawn tile (stronger determinism: no rolls at all).
- Monsters carry no keys: locked/hidden doors block them. Plain closed doors
  on a monster's path are pushed open (`DoorLogic.interact`) when reached.
- Player damage sink is the real `PlayerState.hurt` (open decision 4 settled
  that way); the fly-mode status line shows the bite.
- Pathfinding is 8-connected (switched after the first build): diagonals cost
  3 vs orthogonal 2 with an octile heuristic, and a diagonal step requires both
  orthogonal neighbours passable (no corner cutting). Connectivity zones use
  the same rule so zone membership still means "reachable".
- Crowding is handled in layers: formation slots offset pack destinations and
  chase anchors for all kinds, clump detection spreads bunched locomoting
  groups radially, separation is voxel-safe, and a depenetration pass plus
  penetration-aware mover steps keep bodies out of (and able to escape)
  solid columns.

## 0. Ground rules and sources

- Java only, in `jvm-dungeon-crawler/core`. No engine-procgen changes are required;
  shared helpers (`FloodFill`, `RoomGraph`) are consumed read-only.
- Determinism: all randomness flows through seeded streams (`SeedStreams` /
  `SeededRandom`). No clock, no unseeded `Random`, no hash-order iteration in
  tie-breaking that could vary between runs (iterate grids/rooms in index order).
- Behaviour is ported semantically from two references already in this workspace:
  - the reference source tree checked out alongside this repo in the SOS-Games
    workspace (`src/paths.cpp`, `src/actmonster.cpp`, `src/monster_shared.cpp`,
    per-species `monster_*.cpp`) — mined for pathing types, gate/zone handling,
    and behaviour structure; not transliterated (it is entangled with that
    game's entity/net/shop systems);
  - `jvm-mw` (`AiSteering`, `PathgridGraph`, `ActorsPathsDebug`) — steering
    helpers and debug-view patterns. Its navmesh stack (`NavmeshBaker/Query/Db`)
    is for open-world heightfields and is explicitly out of scope here.
- Existing design notes this spec supersedes where they conflict:
  `docs/NPC_AI.md`, `docs/MOVEMENT.md`, `docs/NAV_COLLISION_PORT.md`.

## 1. What exists today

| Piece | State |
| --- | --- |
| `monster/MonsterSpawner` | Plans bodies from placements (budget, swarm/ambush, `FLAG_NO_SPAWN` respected). Spawned monsters are static. |
| `monster/MonsterTable.Kind` | `hp`/`damage`/`speed` placeholder ints (speed 2–6 across 22 kinds in `game_data/monsters.json`). Units undefined. |
| `monster/MonsterAi` | Stub component: `state = "idle"` only. |
| `monster/MonsterFit` | `scaleToTile` caps body draw scale to one tile; `footY` grounds the model. |
| `monster/MonsterBody` | `id`, `species`, `body`, `scale`, `sourceX/Y` (spawn tile). No world position yet. |
| Movement/collision | `BlockChunks.solidAt` (voxel occupancy) + fly-mode axis-slide in `JvmDcApp` (`collideAxis`). Not shared with monsters. |
| Doors | `prop/DoorLogic`: `canPass(state)`, `interact(door, heldKeys)`, `reveal`, `breakDoor`, `applySignal`, `syncCollider`. Locked doors carry a lock id. |
| Engine helpers | `FloodFill` (grid zones), `RoomGraph.derive` (room adjacency + BFS hops). |
| Tiles | `Tile.isOpen()` (ROOM_FLOOR, CORRIDOR_FLOOR, GROUND, DOOR, stairs, WATER, TRAP_PLATE), `isDoor()` (incl. LOCKED/SECRET — note: not "open" that way). |

## 2. Architecture in one paragraph

A new `nav` package owns grid pathfinding (`TilePathfinder`) and line-of-sight
(`GridSight`). Monster movement becomes a per-monster simulation in the fly-mode
update (next to `Traps.tickTraps`): `MonsterAi` grows from stub to state machine
(IDLE/WANDER/CHASE/ATTACK/BACK/FOLLOW), `MonsterBody` gains a world position +
facing, and a small mover applies axis-separated collision using
`BlockChunks.solidAt`. Doors participate through passability predicates that
consult `DoorLogic` state, so locked doors block pathing until unlocked. A debug
view (fly-mode path lines, 2D-map path overlay) closes each phase.

## Phase 1 — Tile A* pathfinding (`nav/TilePathfinder`)

Goal: shortest tile path on a `TileGrid` under a per-monster passability rule,
with a hard expansion budget. No movement yet.

API sketch:

```java
public final class TilePathfinder {
    public interface Passability {
        boolean passable(int x, int y);
        int cost(int x, int y); // >= 1, applied on entry
    }

    public static Passability grounded(TileGrid grid, Set<String> heldKeys,
            Set<Door> doorsByTile /*or door lookup*/, boolean lavaPassable);

    public static List<int[]> find(TileGrid grid, Passability rules,
            int sx, int sy, int tx, int ty, int maxExpansions);
}
```

Rules:

- 4-connected A* (Manhattan heuristic), deterministic neighbour order
  (N, E, S, W), strict `<` tie handling so earliest-inserted wins.
- Returns tile centres as `(x, y)` list from start (exclusive) to target
  (inclusive); empty list when unreachable, when the target is impassable, or
  when the expansion budget is exhausted (mirror of the reference pathlimit).
- Grounded passability: `Tile.isOpen()` tiles pass; `LOCKED_DOOR` passes only if
  the matching `Door` component is unlocked/open (`DoorLogic.canPass`);
  `SECRET_DOOR` passes only when revealed/open; WATER costs more (or blocks,
  per monster trait); LAVA/PIT block unless `lavaPassable`; TRAP_PLATE passes
  (traps are a hazard, not an obstacle). Door lookup: monsters receive the
  floor's door list (or a tile→Door map built once per floor in `PropSpawner`).
- Flyer passability (phase 1 includes the predicate, movement in phase 2):
  ignore floor-kind restrictions except ROCK/WALL/ceiling-obstructed columns —
  approximated tile-wise as: passable unless tile is WALL/ROCK with a solid
  column (`BlockChunks.layeredKindAt` mid == WALL). (Reference equivalent:
  separate flying path map.)

Acceptance (headless tests, new `TilePathfinderTest`):
- Straight corridor: path length and endpoints exact.
- Detour around walls; door tile on the only route blocks when locked, passes
  when open (both via predicate over a hand-built `Door`).
- Unreachable target → empty; impassable target → empty.
- Budget: tiny `maxExpansions` on a maze → empty (not a partial path).
- Determinism: two calls, identical lists.
- Cost: water detour preferred when a dry route of equal steps exists.

## Phase 2 — Movement execution (`monster/MonsterMover` + body position)

Goal: monsters physically walk their phase-1 paths in fly mode.

- `MonsterBody` gains `x, y, z` (voxel world position, world x right,
  z = −mapY so it matches `flyPos` conventions), `yawDeg`, and `radius`
  (from `MonsterFit.scaleToTile` result × half tile).
- Mover: steer toward the current waypoint centre; move with axis-separated
  collision against `BlockChunks.solidAt` (extract the fly-mode slide pattern
  into a shared static helper used by both, or duplicate the ~20 lines in the
  mover — prefer extraction into `world` package if fly code allows without
  churn).
- Turning: smooth yaw toward heading, adapted from jvm-mw `AiSteering.smoothTurn`
  (angular velocity from speed; ~40 lines, no navmesh dependency).
- Speed: `Kind.speed` placeholder gains units in this phase — define as
  tiles/second × 4 (so 2–6 → 8–24 vox/s… tune: full tile is 33 vox; pick
  vox/sec = speed × 11 and document in `monsters.json` comment-free code).
  Flyers hover at `FLOOR + STORY/2` instead of `footY`.
- Separation: pairwise push-apart for bodies within `r1 + r2` (O(n²) is fine at
  our counts, ≤ ~40/floor), applied as positional correction after movement.
- Waypoint advance when within `radius` of the waypoint centre; path exhaustion
  → IDLE (phase 3 owns state transitions; phase 2 just executes a supplied path).

Acceptance:
- Headless mover test on a synthetic grid: monster reaches a waypoint through a
  doorway without penetrating `solidAt` columns (sampled each substep).
- Turning test: yaw converges to heading within epsilon, no oscillation sign-flip.
- Separation test: two bodies commanded to the same tile end non-overlapping.

## Phase 3 — Monster state machine (`monster/MonsterAi` replacement)

Goal: spawned monsters idle, wander, notice the player, chase, and attack —
driven by a tick in the fly update beside `Traps.tickTraps`.

`MonsterAi` component fields (replacing the stub): `state` (enum),
`path` (current tile list + index), `repathTimer`, `targetTileX/Y`,
`wanderSeedStream` (per-monster `SeededRandom` from the floor seed + spawn
index, so wander choices are replay-deterministic), `attackCooldown`.

States and transitions:

- `IDLE`: stand. Every `idleScanTicks` (e.g. 90 ticks ≈ 1.5 s at 60 Hz),
  roll perception: player within `perceptionRadius` tiles **and**
  `GridSight.lineOfSight` clear → `CHASE`. Else seeded roll → `WANDER`.
- `WANDER`: path to a seeded random tile within `wanderRadius` (must be
  passable + reachable per phase 1; try up to N candidates). On arrive or
  path failure → `IDLE`.
- `CHASE`: path to the player's tile. Repath when the player's tile changes
  **and** at most every `repathTicks` (e.g. 30). Within `attackRange` tiles
  (from `Kind`, default 1.5) → `ATTACK`. Lose sight for `loseTicks` → `WANDER`
  toward last seen tile, then `IDLE`.
- `ATTACK`: cooldown from `Kind` (default 30 ticks); on expiry within range,
  apply `Kind.damage` to player health (player HP does not exist yet — phase 3
  lands the damage call behind a `PlayerState` stub hook or records hits on the
  component for the HUD; decide at implementation time, default: log via
  `flyNote`). Melee monsters step back (`BACK`) during cooldown if the player
  is closer than 1 tile.
- `BACK`: short path away from the player (reference `GENERATE_PATH_MONSTER_MOVE_BACKWARDS`
  analog), then `CHASE`.
- `FOLLOW`: reserved for allies/shopkeepers; not activated in phase 3.

Perception (`nav/GridSight`): tile-grid raycast (DDA over `TileGrid`) blocked
by WALL/ROCK/closed-door columns (`layeredKindAt` mid != null), range-capped.
Flyers use the same sight (3D ignored).

Tick integration: `MonsterAiSystem.tick(engine, dungeon, doors, dt)` called
from the fly update block only (2D viewer stays static, as today). Mobs freeze
in cutaway top-down? No — simulation continues; cutaway is a camera mode.

Acceptance (headless):
- State transition unit tests with a fake player tile + scripted sight results.
- Wander determinism: same seed + spawn index → same wander targets.
- Chase repath throttling: repath count bounded over a simulated chase.
- Locked door: monster with no key does not path through; keyed monster's
  path includes the door tile (phase 4 interplay, asserted here).

## Phase 4 — Doors, keys, and connectivity zones

Goal: pathing respects the floor's door state machine and stays cheap.

- Passability consults live `Door` components (built by `PropSpawner` at floor
  spawn): `LOCKED_DOOR` with matching lock id held → passable **and** when the
  monster's path first steps onto that tile, `DoorLogic.interact` unlocks it
  (consuming nothing for monsters; players keep key counts). `SECRET_DOOR`
  blocks until revealed/open (signal or `reveal`).
- Cheap pre-check before A*: `RoomGraph` hops between monster room and player
  room (engine graph). If unreachable at room level (disconnected rooms —
  possible after door state changes? graph is static per floor; doors are
  handled by the tile predicate, so room-level check is only a fast reject when
  rooms are in different graph components measured with doors closed:
  `FloodFill` zones over tiles treating locked/secret doors as walls).
  Implement the zone flood once per floor (and on door-state change events),
  mirroring the reference `fillPathMap` zones; A* runs only within a zone.
- Phase 4 acceptance: sealed-room monster never paths to player outside;
  after unlocking (key pickup simulation), zone merges and chase path exists.

## Phase 5 — Species behaviour (incremental, per kind)

Goal: behaviour differences per `Kind`, mined from `monster_shared.cpp` and the
matching per-species reference file. Order by roster frequency in
`monsters.json` floor weights (rat/bat/frog early floors first).

Per-kind knobs added to `monsters.json` (all optional, defaults = phase-3
behaviour): `perceptionRadius`, `attackRange`, `attackCooldownTicks`,
`flyer` (bool), `waterOk`/`lavaOk` (bool), `groupChase` (bool — pack species
share the player's last-seen tile on sighting). No new Java fields beyond
reading these into `Kind`.

Boss floors (boss mode on): boss-kind monsters use persistent tracking
(chase repaths even without sight, reference boss-tracking types) and never
wander-IDLE.

Acceptance: per-kind config tests (defaults when fields absent); one
representative flyer kind paths over walls but not through ceiling-body
columns; pack species convergence test.

## Phase 6 — Debug views and polish

- Fly mode: toggle (key `T`) draws current paths for monsters within view
  radius as line strips (modeled on jvm-mw `ActorsPathsDebug`), coloured by
  state. Off by default.
- 2D dungeon view: optional path overlay for the nearest monster to the
  clicked tile? Deferred — only if fly debug proves insufficient. (2D view is
  a generation inspector; monster paths there are a nice-to-have.)
- Performance guard: cap simultaneous active chasers repathing per tick
  (round-robin queue) so a 40-monster floor can't spike frame time; budget
  expansions per repath from phase 1.

Acceptance: debug toggle renders without error in fly mode (compile + manual
check); repath queue bounds work per tick in unit test.

## Explicitly out of scope

- Navmesh baking/query (jvm-mw open-world stack) — grid A* suffices at 64×64.
- 3D pathing around vertical obstacles beyond flyer/grounded predicates.
- Multi-floor persistence of monster state (monsters respawn per floor today).
- Netcode/summons (reference-only concepts with no counterpart here).
- Player combat resolution beyond the phase-3 damage hook decision.

## Open decisions before phase 1

1. Perception model: tile raycast only (recommended), or room-graph hops as a
   cheap pre-filter? (Phase 4 zones mostly cover this.)
2. Flyers in initial scope: predicate in phase 1 is cheap; movement (phase 2)
   can include hover height with minor extra work. Recommended: include.
3. Occupancy: soft separation (recommended) vs strict one-monster-per-tile.
4. Player damage sink in phase 3: stub hook vs real `PlayerState` HP now.

