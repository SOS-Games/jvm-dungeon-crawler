package io.github.jvmdc.nav;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import org.junit.jupiter.api.Test;

class ConnectivityTest {
    @Test
    void wallColumnSplitsZones() {
        TileGrid grid = filled(5, 3, Tile.ROOM_FLOOR);
        for (int y = 0; y < 3; y++) {
            grid.set(2, y, Tile.WALL);
        }
        int[] zones = Connectivity.zones(grid, TilePathfinder.grounded(grid));
        assertFalse(Connectivity.sameZone(zones, grid, 0, 1, 4, 1));
        assertTrue(Connectivity.sameZone(zones, grid, 0, 1, 1, 1));
        assertTrue(Connectivity.sameZone(zones, grid, 3, 0, 4, 2));
        assertEqualsZone(zones, grid, 2, 1, -1);
    }

    @Test
    void lockedDoorSplitsUntilAccessGranted() {
        TileGrid grid = filled(5, 1, Tile.ROOM_FLOOR);
        grid.set(2, 0, Tile.LOCKED_DOOR);
        int[] shut = Connectivity.zones(grid, TilePathfinder.grounded(grid));
        assertFalse(Connectivity.sameZone(shut, grid, 0, 0, 4, 0));
        int[] open = Connectivity.zones(grid, TilePathfinder.grounded(grid, (x, y) -> true, false, false));
        assertTrue(Connectivity.sameZone(open, grid, 0, 0, 4, 0));
    }

    @Test
    void lavaPassableJoinsZones() {
        TileGrid grid = filled(3, 1, Tile.ROOM_FLOOR);
        grid.set(1, 0, Tile.LAVA);
        int[] dry = Connectivity.zones(grid, TilePathfinder.grounded(grid));
        assertFalse(Connectivity.sameZone(dry, grid, 0, 0, 2, 0));
        int[] lava = Connectivity.zones(grid, TilePathfinder.grounded(grid, null, true, false));
        assertTrue(Connectivity.sameZone(lava, grid, 0, 0, 2, 0));
    }

    private static void assertEqualsZone(int[] zones, TileGrid grid, int x, int y, int expected) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, zones[grid.index(x, y)]);
    }

    private static TileGrid filled(int w, int h, Tile tile) {
        TileGrid grid = new TileGrid(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                grid.set(x, y, tile);
            }
        }
        return grid;
    }
}
