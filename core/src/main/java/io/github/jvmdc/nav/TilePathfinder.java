package io.github.jvmdc.nav;

import io.github.jvmdc.world.BlockChunks;
import io.github.jvmdc.world.BlockPalette;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * A* over the tile grid with a per-monster passability rule and a hard expansion
 * budget. Neighbour order and tie-breaking are fixed, so a given start, target,
 * and rule set always yields the same path.
 */
public final class TilePathfinder {
    /** Whether a monster may step onto a tile, and what stepping there costs. */
    public interface Passability {
        boolean passable(int x, int y);

        default int cost(int x, int y) {
            return 1;
        }
    }

    /** Whether a door tile may be entered (open door, or a key the monster holds). */
    public interface DoorAccess {
        boolean canEnter(int x, int y);
    }

    // orthogonal first (N, E, S, W), then diagonals (NE, SE, SW, NW): fixed order keeps ties deterministic
    private static final int[] DX = {0, 1, 0, -1, 1, 1, -1, -1};
    private static final int[] DY = {-1, 0, 1, 0, -1, 1, 1, -1};

    private TilePathfinder() {
    }

    /** Grounded walkers: open tiles pass, locked/secret doors need {@code doors}. */
    public static Passability grounded(TileGrid grid, DoorAccess doors,
            boolean lavaPassable, boolean waterPassable) {
        return new Passability() {
            @Override
            public boolean passable(int x, int y) {
                if (!grid.inBounds(x, y)) {
                    return false;
                }
                Tile tile = grid.get(x, y);
                if (tile.isDoor()) {
                    return tile == Tile.DOOR || (doors != null && doors.canEnter(x, y));
                }
                if (tile == Tile.WATER) {
                    return waterPassable;
                }
                if (tile == Tile.LAVA) {
                    return lavaPassable;
                }
                if (!tile.isOpen()) {
                    return false;
                }
                // obstacle-layer columns (pillars) sit on open base tiles
                BlockPalette.Kind mid = BlockChunks.layeredKindAt(grid, x, y, BlockChunks.FLOOR + 10);
                return mid != BlockPalette.Kind.WALL && mid != BlockPalette.Kind.ROCK;
            }

            @Override
            public int cost(int x, int y) {
                return grid.inBounds(x, y) && grid.get(x, y) == Tile.WATER ? 3 : 1;
            }
        };
    }

    public static Passability grounded(TileGrid grid) {
        return grounded(grid, null, false, false);
    }

    /** Flyers: blocked only by solid wall/rock columns, not by floor kind. */
    public static Passability flyer(TileGrid grid) {
        return (x, y) -> {
            if (!grid.inBounds(x, y)) {
                return false;
            }
            BlockPalette.Kind mid = BlockChunks.layeredKindAt(grid, x, y, BlockChunks.FLOOR + 10);
            return mid == null || mid == BlockPalette.Kind.ROOM_FLOOR
                    || mid == BlockPalette.Kind.CORRIDOR || mid == BlockPalette.Kind.GROUND;
        };
    }

    /**
     * Shortest path from start to target as tile coordinates, start exclusive and
     * target inclusive. Empty when already there, when the target is impassable,
     * when unreachable, or when {@code maxExpansions} nodes were popped first.
     */
    public static List<int[]> find(TileGrid grid, Passability rules,
            int sx, int sy, int tx, int ty, int maxExpansions) {
        if (!grid.inBounds(sx, sy) || !grid.inBounds(tx, ty)) {
            return List.of();
        }
        if (sx == tx && sy == ty) {
            return List.of();
        }
        if (!rules.passable(tx, ty)) {
            return List.of();
        }
        int cells = grid.width * grid.height;
        int[] gScore = new int[cells];
        int[] from = new int[cells];
        boolean[] closed = new boolean[cells];
        Arrays.fill(gScore, Integer.MAX_VALUE);
        Arrays.fill(from, -1);
        PriorityQueue<long[]> open = new PriorityQueue<>((a, b) -> {
            int byF = Long.compare(a[0], b[0]);
            return byF != 0 ? byF : Long.compare(a[1], b[1]);
        });
        long sequence = 0;
        int start = grid.index(sx, sy);
        gScore[start] = 0;
        open.add(new long[] {heuristic(sx, sy, tx, ty), sequence++, start});
        int expansions = 0;
        while (!open.isEmpty()) {
            int current = (int) open.poll()[2];
            if (closed[current]) {
                continue;
            }
            closed[current] = true;
            if (++expansions > maxExpansions) {
                return List.of();
            }
            int cx = grid.x(current);
            int cy = grid.y(current);
            if (cx == tx && cy == ty) {
                return reconstruct(grid, from, current);
            }
            for (int dir = 0; dir < 8; dir++) {
                int nx = cx + DX[dir];
                int ny = cy + DY[dir];
                if (!grid.inBounds(nx, ny)) {
                    continue;
                }
                int next = grid.index(nx, ny);
                if (closed[next] || !rules.passable(nx, ny)) {
                    continue;
                }
                boolean diagonal = DX[dir] != 0 && DY[dir] != 0;
                // no corner cutting: a diagonal step needs both orthogonal neighbours passable,
                // otherwise bodies squeeze through wall corners the mover would reject
                if (diagonal && (!rules.passable(cx + DX[dir], cy) || !rules.passable(cx, cy + DY[dir]))) {
                    continue;
                }
                int stepCost = (diagonal ? 3 : 2) * Math.max(1, rules.cost(nx, ny));
                int tentative = gScore[current] + stepCost;
                if (tentative < gScore[next]) {
                    gScore[next] = tentative;
                    from[next] = current;
                    open.add(new long[] {tentative + heuristic(nx, ny, tx, ty), sequence++, next});
                }
            }
        }
        return List.of();
    }

    private static List<int[]> reconstruct(TileGrid grid, int[] from, int target) {
        List<int[]> path = new ArrayList<>();
        for (int at = target; at >= 0; at = from[at]) {
            path.add(new int[] {grid.x(at), grid.y(at)});
            if (from[at] < 0) {
                break;
            }
        }
        java.util.Collections.reverse(path);
        path.remove(0);
        return path;
    }

    /** Octile distance matching orthogonal cost 2 and diagonal cost 3 (admissible and consistent). */
    private static int heuristic(int x1, int y1, int x2, int y2) {
        int dx = Math.abs(x1 - x2);
        int dy = Math.abs(y1 - y2);
        return 2 * Math.max(dx, dy) + Math.min(dx, dy);
    }
}
