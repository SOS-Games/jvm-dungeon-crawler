package io.github.jvmdc.mechanism;

import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Facing;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.Room;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.sosgames.engine.procgen.dungeon.common.TileLayer;
import io.github.sosgames.engine.procgen.dungeon.common.TrapKind;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Live traps wired into a {@link SignalNetwork}. The wiring pass connects pressure plates to
 * authored trap placements, procedurally wires some corridor plates to nearby wall traps, and
 * carves boulder ceilings (open-ceiling layer plus flag) over a few corridor tiles. Each tick
 * the caller reports occupied plate cells; traps fire effects on their signal and then cool
 * down. Flagged {@code FLAG_NO_HAZARD} cells and the start room are never wired.
 */
public final class Traps {
    public enum RuntimeKind { SPIKE, ARROW, PIT_LID, MAGIC, BEAR, BOULDER }

    public enum EffectKind { ARROW, SPIKE, BEAR, MAGIC, PIT, BOULDER }

    /** One firing. Coordinates are the trap tile; facing is where it acts. */
    public record TrapEffect(EffectKind kind, int tileX, int tileY, Facing facing) {
    }

    /** A rolling boulder, one tile step per tick until it meets a solid tile. */
    public static final class Boulder {
        public int x;
        public int y;
        public final Facing direction;

        private Boulder(int x, int y, Facing direction) {
            this.x = x;
            this.y = y;
            this.direction = direction;
        }
    }

    private static final class Trap {
        final RuntimeKind kind;
        final int tileX;
        final int tileY;
        final int plateCellIndex;
        final Facing facing;
        final String nodeId;
        final String plateId;
        int cooldown;

        Trap(RuntimeKind kind, int tileX, int tileY, int plateCellIndex, Facing facing,
                String nodeId, String plateId) {
            this.kind = kind;
            this.tileX = tileX;
            this.tileY = tileY;
            this.plateCellIndex = plateCellIndex;
            this.facing = facing;
            this.nodeId = nodeId;
            this.plateId = plateId;
        }
    }

    private final TileGrid grid;
    private final SignalNetwork network;
    private final List<Trap> traps;
    private final List<Boulder> boulders = new ArrayList<>();

    private Traps(TileGrid grid, SignalNetwork network, List<Trap> traps) {
        this.grid = grid;
        this.network = network;
        this.traps = traps;
    }

    public SignalNetwork network() {
        return network;
    }

    public List<Boulder> boulders() {
        return List.copyOf(boulders);
    }

    public int trapCount() {
        return traps.size();
    }

    public static Traps wire(Dungeon dungeon, SeededRandom rng, int reachTiles,
            double corridorWiringChance, double boulderChance, int maxBoulders) {
        TileGrid grid = dungeon.grid;
        SignalNetwork network = new SignalNetwork();
        List<Trap> traps = new ArrayList<>();
        Room startRoom = roomAt(dungeon, dungeon.stairsUp);
        Map<Integer, String> plateByCell = new HashMap<>();

        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                int index = grid.index(x, y);
                if (grid.get(index) == Tile.TRAP_PLATE && eligible(grid, startRoom, x, y)) {
                    plateByCell.put(index, plateNode(network, x, y));
                }
            }
        }

        for (Placement placement : dungeon.placements) {
            if (placement.type != PlacementType.TRAP
                    || !eligible(grid, startRoom, placement.x, placement.y)) {
                continue;
            }
            TrapKind kind = placement.trap == null ? TrapKind.SPIKE_FLOOR : placement.trap;
            int index = grid.index(placement.x, placement.y);
            String plateId;
            int plateCell;
            RuntimeKind runtime;
            switch (kind) {
                case ARROW_WALL, MAGIC_WALL -> {
                    runtime = kind == TrapKind.ARROW_WALL ? RuntimeKind.ARROW : RuntimeKind.MAGIC;
                    int[] plateCellFound = nearestPlateCell(grid, plateByCell,
                            placement.x, placement.y, reachTiles);
                    if (plateCellFound == null) {
                        plateCellFound = nearestCorridor(grid, startRoom,
                                placement.x, placement.y, reachTiles);
                        if (plateCellFound == null) {
                            continue;
                        }
                        grid.set(plateCellFound[0], plateCellFound[1], Tile.TRAP_PLATE);
                        plateByCell.put(grid.index(plateCellFound[0], plateCellFound[1]),
                                plateNode(network, plateCellFound[0], plateCellFound[1]));
                    }
                    plateCell = grid.index(plateCellFound[0], plateCellFound[1]);
                    plateId = plateByCell.get(plateCell);
                }
                case SPIKE_FLOOR, PIT_LID, BEAR_TRAP -> {
                    runtime = switch (kind) {
                        case SPIKE_FLOOR -> RuntimeKind.SPIKE;
                        case PIT_LID -> RuntimeKind.PIT_LID;
                        default -> RuntimeKind.BEAR;
                    };
                    plateId = plateByCell.get(index);
                    if (plateId == null) {
                        grid.set(placement.x, placement.y, Tile.TRAP_PLATE);
                        plateId = plateNode(network, placement.x, placement.y);
                        plateByCell.put(index, plateId);
                    }
                    plateCell = index;
                }
                default -> throw new IllegalStateException("unhandled trap " + kind);
            }
            String nodeId = "trap_" + placement.x + "_" + placement.y;
            network.addNode(nodeId, SignalNetwork.Kind.GATE);
            network.wire(plateId, nodeId);
            traps.add(new Trap(runtime, placement.x, placement.y, plateCell,
                    placement.facing, nodeId, plateId));
        }

        int bouldersPlaced = 0;
        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                if (grid.get(x, y) != Tile.CORRIDOR_FLOOR
                        || !eligible(grid, startRoom, x, y)
                        || grid.index(x, y) == dungeon.stairsUp) {
                    continue;
                }
                if (rng.nextDouble() < corridorWiringChance) {
                    grid.set(x, y, Tile.TRAP_PLATE);
                    String plateId = plateNode(network, x, y);
                    plateByCell.put(grid.index(x, y), plateId);
                    String nearestTrap = nearestTrapNode(grid, traps, x, y, reachTiles);
                    if (nearestTrap != null) {
                        network.wire(plateId, nearestTrap);
                    }
                }
            }
        }
        for (int y = 0; y < grid.height && bouldersPlaced < maxBoulders; y++) {
            for (int x = 0; x < grid.width && bouldersPlaced < maxBoulders; x++) {
                if (grid.get(x, y) != Tile.CORRIDOR_FLOOR
                        || !eligible(grid, startRoom, x, y)
                        || grid.index(x, y) == dungeon.stairsUp
                        || grid.hasFlag(x, y, TileGrid.FLAG_OPEN_CEILING)) {
                    continue;
                }
                if (rng.nextDouble() >= boulderChance) {
                    continue;
                }
                grid.setLayer(TileLayer.CEILING, x, y, TileGrid.EMPTY_LAYER);
                grid.addFlags(x, y, TileGrid.FLAG_OPEN_CEILING);
                int index = grid.index(x, y);
                String plateId = plateByCell.get(index);
                if (plateId == null) {
                    grid.set(x, y, Tile.TRAP_PLATE);
                    plateId = plateNode(network, x, y);
                    plateByCell.put(index, plateId);
                }
                String nodeId = "boulder_" + x + "_" + y;
                network.addNode(nodeId, SignalNetwork.Kind.GATE);
                network.wire(plateId, nodeId);
                traps.add(new Trap(RuntimeKind.BOULDER, x, y, index,
                        corridorFacing(grid, x, y), nodeId, plateId));
                bouldersPlaced++;
            }
        }
        return new Traps(grid, network, traps);
    }

    /** Occupied plate cells are grid indices. Returns the effects fired this tick. */
    public List<TrapEffect> tick(Set<Integer> occupiedCells) {
        for (Trap trap : traps) {
            network.setOccupied(trap.plateId, occupiedCells.contains(trap.plateCellIndex));
        }
        network.tick();
        List<TrapEffect> effects = new ArrayList<>();
        for (Trap trap : traps) {
            if (trap.cooldown > 0) {
                trap.cooldown--;
            }
            if (trap.cooldown == 0 && network.output(trap.nodeId)) {
                trap.cooldown = cooldownOf(trap.kind);
                effects.add(new TrapEffect(effectOf(trap.kind), trap.tileX, trap.tileY, trap.facing));
                if (trap.kind == RuntimeKind.BOULDER) {
                    boulders.add(new Boulder(trap.tileX, trap.tileY, trap.facing));
                }
            }
        }
        moveBoulders();
        return effects;
    }

    private void moveBoulders() {
        boulders.removeIf(boulder -> {
            int nx = boulder.x + boulder.direction.dx;
            int ny = boulder.y + boulder.direction.dy;
            if (!grid.inBounds(nx, ny) || !grid.get(nx, ny).isOpen()) {
                return true;
            }
            boulder.x = nx;
            boulder.y = ny;
            return false;
        });
    }

    private static int cooldownOf(RuntimeKind kind) {
        return switch (kind) {
            case SPIKE -> 10;
            case PIT_LID -> 15;
            case ARROW -> 20;
            case MAGIC -> 25;
            case BEAR -> 40;
            case BOULDER -> 60;
        };
    }

    private static EffectKind effectOf(RuntimeKind kind) {
        return switch (kind) {
            case SPIKE -> EffectKind.SPIKE;
            case ARROW -> EffectKind.ARROW;
            case PIT_LID -> EffectKind.PIT;
            case MAGIC -> EffectKind.MAGIC;
            case BEAR -> EffectKind.BEAR;
            case BOULDER -> EffectKind.BOULDER;
        };
    }

    private static String plateNode(SignalNetwork network, int x, int y) {
        String id = "plate_" + x + "_" + y;
        network.addNode(id, SignalNetwork.Kind.PRESSURE_PLATE);
        return id;
    }

    private static boolean eligible(TileGrid grid, Room startRoom, int x, int y) {
        if (grid.hasFlag(x, y, TileGrid.FLAG_NO_HAZARD)) {
            return false;
        }
        return startRoom == null || !startRoom.contains(x, y);
    }

    private static Room roomAt(Dungeon dungeon, int cell) {
        if (cell < 0 || cell >= dungeon.grid.width * dungeon.grid.height) {
            return null;
        }
        int x = dungeon.grid.x(cell);
        int y = dungeon.grid.y(cell);
        for (Room room : dungeon.rooms) {
            if (room.contains(x, y)) {
                return room;
            }
        }
        return null;
    }

    private static int[] nearestPlateCell(TileGrid grid, Map<Integer, String> plateByCell,
            int x, int y, int reach) {
        int[] best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int ty = 0; ty < grid.height; ty++) {
            for (int tx = 0; tx < grid.width; tx++) {
                if (!plateByCell.containsKey(grid.index(tx, ty))) {
                    continue;
                }
                int dist = Math.abs(tx - x) + Math.abs(ty - y);
                if (dist <= reach && dist < bestDist) {
                    bestDist = dist;
                    best = new int[] {tx, ty};
                }
            }
        }
        return best;
    }

    private static int[] nearestCorridor(TileGrid grid, Room startRoom, int x, int y, int reach) {
        int[] best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int ty = 0; ty < grid.height; ty++) {
            for (int tx = 0; tx < grid.width; tx++) {
                if (grid.get(tx, ty) != Tile.CORRIDOR_FLOOR
                        || !eligible(grid, startRoom, tx, ty)) {
                    continue;
                }
                int dist = Math.abs(tx - x) + Math.abs(ty - y);
                if (dist <= reach && dist < bestDist) {
                    bestDist = dist;
                    best = new int[] {tx, ty};
                }
            }
        }
        return best;
    }

    private static String nearestTrapNode(TileGrid grid, List<Trap> traps, int x, int y, int reach) {
        String best = null;
        int bestDist = Integer.MAX_VALUE;
        for (Trap trap : traps) {
            int dist = Math.abs(trap.tileX - x) + Math.abs(trap.tileY - y);
            if (dist <= reach && dist < bestDist) {
                bestDist = dist;
                best = trap.nodeId;
            }
        }
        return best;
    }

    private static Facing corridorFacing(TileGrid grid, int x, int y) {
        if (open(grid, x + 1, y)) {
            return Facing.E;
        }
        if (open(grid, x, y + 1)) {
            return Facing.S;
        }
        if (open(grid, x - 1, y)) {
            return Facing.W;
        }
        return Facing.N;
    }

    private static boolean open(TileGrid grid, int x, int y) {
        return grid.inBounds(x, y) && grid.get(x, y).isOpen();
    }
}
