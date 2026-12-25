package io.github.jvmdc.nav;

import io.github.jvmdc.world.BlockChunks;
import io.github.jvmdc.world.BlockPalette;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

/** Tile-grid line of sight: sampled along the segment, blocked by solid columns and shut doors. */
public final class GridSight {
    private GridSight() {
    }

    /**
     * Whether the straight segment between two tile-space points (tile centres at
     * {@code tile + 0.5}) stays clear. Endpoint tiles never block. A null
     * {@code doors} treats every door tile as shut.
     */
    public static boolean lineOfSight(TileGrid grid, TilePathfinder.DoorAccess doors,
            double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double distance = Math.hypot(dx, dy);
        int steps = Math.max(1, (int) Math.ceil(distance * 4));
        int startX = (int) Math.floor(x1);
        int startY = (int) Math.floor(y1);
        int endX = (int) Math.floor(x2);
        int endY = (int) Math.floor(y2);
        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            int tx = (int) Math.floor(x1 + dx * t);
            int ty = (int) Math.floor(y1 + dy * t);
            if ((tx == startX && ty == startY) || (tx == endX && ty == endY)) {
                continue;
            }
            if (blocked(grid, doors, tx, ty)) {
                return false;
            }
        }
        return true;
    }

    private static boolean blocked(TileGrid grid, TilePathfinder.DoorAccess doors, int x, int y) {
        if (!grid.inBounds(x, y)) {
            return true;
        }
        Tile tile = grid.get(x, y);
        if (tile.isDoor()) {
            return tile != Tile.DOOR && (doors == null || !doors.canEnter(x, y));
        }
        BlockPalette.Kind mid = BlockChunks.layeredKindAt(grid, x, y, BlockChunks.FLOOR + 10);
        return mid == BlockPalette.Kind.WALL || mid == BlockPalette.Kind.ROCK;
    }
}
