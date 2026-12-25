package io.github.jvmdc.nav;

import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/** Connected-region labelling of a tile grid under a passability rule. */
public final class Connectivity {
    private static final int[] DX = {0, 1, 0, -1, 1, 1, -1, -1};
    private static final int[] DY = {-1, 0, 1, 0, -1, 1, 1, -1};

    private Connectivity() {
    }

    /**
     * Zone id per tile index for 4-connected passable regions; impassable tiles
     * are -1. Two tiles share a zone exactly when a path exists between them.
     */
    public static int[] zones(TileGrid grid, TilePathfinder.Passability rules) {
        int[] zone = new int[grid.width * grid.height];
        Arrays.fill(zone, -1);
        int nextId = 0;
        Deque<Integer> stack = new ArrayDeque<>();
        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                int start = grid.index(x, y);
                if (zone[start] >= 0 || !rules.passable(x, y)) {
                    continue;
                }
                stack.push(start);
                zone[start] = nextId;
                while (!stack.isEmpty()) {
                    int current = stack.pop();
                    int cx = grid.x(current);
                    int cy = grid.y(current);
                    for (int dir = 0; dir < 8; dir++) {
                        int nx = cx + DX[dir];
                        int ny = cy + DY[dir];
                        if (!grid.inBounds(nx, ny)) {
                            continue;
                        }
                        int idx = grid.index(nx, ny);
                        if (zone[idx] >= 0 || !rules.passable(nx, ny)) {
                            continue;
                        }
                        // same no-corner-cutting rule as the pathfinder, so zones match reachable sets
                        if (DX[dir] != 0 && DY[dir] != 0
                                && (!rules.passable(cx + DX[dir], cy) || !rules.passable(cx, cy + DY[dir]))) {
                            continue;
                        }
                        zone[idx] = nextId;
                        stack.push(idx);
                    }
                }
                nextId++;
            }
        }
        return zone;
    }

    public static boolean sameZone(int[] zones, TileGrid grid, int x1, int y1, int x2, int y2) {
        if (!grid.inBounds(x1, y1) || !grid.inBounds(x2, y2)) {
            return false;
        }
        int a = zones[grid.index(x1, y1)];
        return a >= 0 && a == zones[grid.index(x2, y2)];
    }
}
