package io.github.jvmdc.run;

import io.github.jvmdc.prop.DoorLogic;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Places one key per locked door where the player can actually reach it: in the region the
 * stairs connect to without passing any locked door. Keys are picked from that reachable set
 * with the caller's seeded stream, in row-major candidate order, so a floor's keys never sit
 * behind their own locks.
 */
public final class KeyPlacer {
    private KeyPlacer() {
    }

    /** One placed key: the tile it sits on and the lock it opens. */
    public record KeySpot(int tileX, int tileY, String lockId) {
    }

    public static List<KeySpot> placeKeys(Dungeon dungeon, SeededRandom rng) {
        TileGrid grid = dungeon.grid;
        List<int[]> lockedDoors = lockedDoors(grid);
        if (lockedDoors.isEmpty() || dungeon.stairsUp < 0) {
            return List.of();
        }
        boolean[] reached = reachableWithoutLocked(grid, dungeon.stairsUp);
        List<int[]> candidates = new ArrayList<>();
        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                int index = grid.index(x, y);
                if (!reached[index] || index == dungeon.stairsUp || index == dungeon.stairsDown) {
                    continue;
                }
                Tile tile = grid.get(index);
                if (tile.isDoor()) {
                    continue;
                }
                candidates.add(new int[] {x, y});
            }
        }
        if (candidates.isEmpty()) {
            return List.of();
        }
        Set<Integer> used = new HashSet<>();
        List<KeySpot> spots = new ArrayList<>(lockedDoors.size());
        for (int i = 0; i < lockedDoors.size(); i++) {
            int pick = -1;
            for (int attempt = 0; attempt < candidates.size(); attempt++) {
                int candidate = rng.nextInt(candidates.size());
                if (!used.contains(candidate)) {
                    pick = candidate;
                    break;
                }
            }
            if (pick < 0) {
                for (int candidate = 0; candidate < candidates.size(); candidate++) {
                    if (!used.contains(candidate)) {
                        pick = candidate;
                        break;
                    }
                }
            }
            if (pick < 0) {
                pick = rng.nextInt(candidates.size());
            }
            used.add(pick);
            int[] cell = candidates.get(pick);
            spots.add(new KeySpot(cell[0], cell[1], DoorLogic.lockIdFor(i)));
        }
        return List.copyOf(spots);
    }

    /** True when every locked door has at least one placed key in the stairs-reachable region. */
    public static boolean allLocksSolvable(Dungeon dungeon, List<KeySpot> keys) {
        TileGrid grid = dungeon.grid;
        List<int[]> lockedDoors = lockedDoors(grid);
        if (lockedDoors.isEmpty()) {
            return true;
        }
        if (dungeon.stairsUp < 0) {
            return false;
        }
        boolean[] reached = reachableWithoutLocked(grid, dungeon.stairsUp);
        Set<String> reachableLockIds = new HashSet<>();
        for (KeySpot key : keys) {
            if (grid.inBounds(key.tileX(), key.tileY())
                    && reached[grid.index(key.tileX(), key.tileY())]) {
                reachableLockIds.add(key.lockId());
            }
        }
        for (int i = 0; i < lockedDoors.size(); i++) {
            if (!reachableLockIds.contains(DoorLogic.lockIdFor(i))) {
                return false;
            }
        }
        return true;
    }

    /** Locked door tiles in row-major order; the index names the lock via {@link DoorLogic#lockIdFor}. */
    static List<int[]> lockedDoors(TileGrid grid) {
        List<int[]> doors = new ArrayList<>();
        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                if (grid.get(x, y) == Tile.LOCKED_DOOR) {
                    doors.add(new int[] {x, y});
                }
            }
        }
        return doors;
    }

    /** Flood fill over open tiles from a start cell; locked and secret doors stay shut. */
    static boolean[] reachableWithoutLocked(TileGrid grid, int startCell) {
        boolean[] reached = new boolean[grid.width * grid.height];
        if (startCell < 0 || startCell >= reached.length) {
            return reached;
        }
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        reached[startCell] = true;
        queue.add(startCell);
        int[] dx = {0, 0, -1, 1};
        int[] dy = {-1, 1, 0, 0};
        while (!queue.isEmpty()) {
            int cell = queue.poll();
            int x = grid.x(cell);
            int y = grid.y(cell);
            for (int dir = 0; dir < 4; dir++) {
                int nx = x + dx[dir];
                int ny = y + dy[dir];
                if (!grid.inBounds(nx, ny)) {
                    continue;
                }
                int next = grid.index(nx, ny);
                if (!reached[next] && grid.get(next).isOpen()) {
                    reached[next] = true;
                    queue.add(next);
                }
            }
        }
        return reached;
    }
}
