package io.github.jvmdc.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import org.junit.jupiter.api.Test;

import java.util.List;

class TilePathfinderTest {
    @Test
    void straightCorridorExactPath() {
        TileGrid grid = filled(7, 3, Tile.WALL);
        for (int x = 0; x < 7; x++) {
            grid.set(x, 1, Tile.ROOM_FLOOR);
        }
        List<int[]> path = TilePathfinder.find(grid, TilePathfinder.grounded(grid), 0, 1, 6, 1, 500);
        assertEquals(6, path.size());
        for (int i = 0; i < 6; i++) {
            assertEquals(i + 1, path.get(i)[0]);
            assertEquals(1, path.get(i)[1]);
        }
    }

    @Test
    void detoursAroundWall() {
        TileGrid grid = filled(5, 5, Tile.ROOM_FLOOR);
        for (int y = 0; y < 4; y++) {
            grid.set(2, y, Tile.WALL);
        }
        List<int[]> path = TilePathfinder.find(grid, TilePathfinder.grounded(grid), 0, 0, 4, 0, 500);
        // 8-connected optimum: around the wall foot via the gap row, diagonals where corners allow
        assertEquals(10, path.size());
        assertEquals(4, path.get(path.size() - 1)[0]);
        assertEquals(0, path.get(path.size() - 1)[1]);
        for (int[] step : path) {
            assertFalse(step[0] == 2 && step[1] < 4);
        }
    }

    @Test
    void lockedDoorBlocksUnlessAccessGranted() {
        TileGrid grid = filled(5, 1, Tile.ROOM_FLOOR);
        grid.set(2, 0, Tile.LOCKED_DOOR);
        assertTrue(TilePathfinder.find(grid, TilePathfinder.grounded(grid), 0, 0, 4, 0, 500).isEmpty());
        TilePathfinder.Passability withKey = TilePathfinder.grounded(grid,
                (x, y) -> x == 2 && y == 0, false, false);
        List<int[]> path = TilePathfinder.find(grid, withKey, 0, 0, 4, 0, 500);
        assertEquals(4, path.size());
    }

    @Test
    void unreachableAndBudgetExhaustedReturnEmpty() {
        TileGrid grid = filled(5, 5, Tile.ROOM_FLOOR);
        for (int y = 0; y < 4; y++) {
            grid.set(2, y, Tile.WALL);
        }
        assertTrue(TilePathfinder.find(grid, TilePathfinder.grounded(grid), 0, 0, 4, 0, 3).isEmpty());
        grid.set(2, 4, Tile.WALL);
        assertTrue(TilePathfinder.find(grid, TilePathfinder.grounded(grid), 0, 0, 4, 0, 500).isEmpty());
        assertTrue(TilePathfinder.find(grid, TilePathfinder.grounded(grid), 0, 0, 0, 0, 500).isEmpty());
    }

    @Test
    void waterCostPrefersDryDetour() {
        TileGrid grid = filled(5, 3, Tile.ROOM_FLOOR);
        grid.set(1, 1, Tile.WATER);
        grid.set(2, 1, Tile.WATER);
        grid.set(3, 1, Tile.WATER);
        TilePathfinder.Passability rules = TilePathfinder.grounded(grid, null, false, true);
        List<int[]> path = TilePathfinder.find(grid, rules, 0, 1, 4, 1, 500);
        // diagonal in/out of the dry row: (0,1)->(1,0)->(2,0)->(3,0)->(4,1), cost 10 beats the 6-step detour
        assertEquals(4, path.size());
        for (int[] step : path) {
            assertEquals(Tile.ROOM_FLOOR, grid.get(step[0], step[1]));
        }
    }

    @Test
    void flyerCrossesWaterAndLavaButNotWalls() {
        TileGrid grid = filled(3, 3, Tile.ROOM_FLOOR);
        grid.set(1, 0, Tile.WATER);
        grid.set(1, 1, Tile.LAVA);
        grid.set(1, 2, Tile.WALL);
        TilePathfinder.Passability flyer = TilePathfinder.flyer(grid);
        assertTrue(flyer.passable(1, 0));
        assertTrue(flyer.passable(1, 1));
        assertFalse(flyer.passable(1, 2));
        assertFalse(TilePathfinder.grounded(grid).passable(1, 1));
        assertFalse(TilePathfinder.grounded(grid, null, true, true).passable(1, 2));
    }

    @Test
    void deterministicReplay() {
        TileGrid grid = filled(9, 9, Tile.ROOM_FLOOR);
        grid.set(4, 3, Tile.WALL);
        grid.set(4, 4, Tile.WALL);
        grid.set(4, 5, Tile.WALL);
        TilePathfinder.Passability rules = TilePathfinder.grounded(grid);
        List<int[]> first = TilePathfinder.find(grid, rules, 0, 4, 8, 4, 500);
        List<int[]> second = TilePathfinder.find(grid, rules, 0, 4, 8, 4, 500);
        assertEquals(first.size(), second.size());
        for (int i = 0; i < first.size(); i++) {
            assertEquals(first.get(i)[0], second.get(i)[0]);
            assertEquals(first.get(i)[1], second.get(i)[1]);
        }
    }

    @Test
    void sightBlockedByWallAndShutDoor() {
        TileGrid grid = filled(5, 1, Tile.ROOM_FLOOR);
        assertTrue(GridSight.lineOfSight(grid, null, 0.5, 0.5, 4.5, 0.5));
        grid.set(2, 0, Tile.WALL);
        assertFalse(GridSight.lineOfSight(grid, null, 0.5, 0.5, 4.5, 0.5));
        grid.set(2, 0, Tile.LOCKED_DOOR);
        assertFalse(GridSight.lineOfSight(grid, null, 0.5, 0.5, 4.5, 0.5));
        assertTrue(GridSight.lineOfSight(grid, (x, y) -> true, 0.5, 0.5, 4.5, 0.5));
    }

    @Test
    void obstaclePillarBlocksGroundedAndFlyer() {
        TileGrid grid = filled(5, 3, Tile.ROOM_FLOOR);
        grid.setLayer(io.github.sosgames.engine.procgen.dungeon.common.TileLayer.OBSTACLE, 2, 1, Tile.WALL.code);
        TilePathfinder.Passability grounded = TilePathfinder.grounded(grid);
        assertFalse(grounded.passable(2, 1));
        assertFalse(TilePathfinder.flyer(grid).passable(2, 1));
        List<int[]> path = TilePathfinder.find(grid, grounded, 0, 1, 4, 1, 500);
        // diagonal arc over the top row: (0,1)->(1,0)->(2,0)->(3,0)->(4,1)
        assertEquals(4, path.size());
        for (int[] step : path) {
            assertFalse(step[0] == 2 && step[1] == 1);
        }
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
