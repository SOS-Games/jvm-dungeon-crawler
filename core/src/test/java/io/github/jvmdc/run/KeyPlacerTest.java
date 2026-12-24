package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import org.junit.jupiter.api.Test;

import java.util.List;

class KeyPlacerTest {
    @Test
    void keysLandReachableAndLocksStaySolvable() {
        Dungeon dungeon = dungeon();
        for (long seed = 1; seed <= 10; seed++) {
            List<KeyPlacer.KeySpot> keys = KeyPlacer.placeKeys(dungeon, new SeededRandom(seed));
            assertEquals(2, keys.size(), "seed " + seed);
            assertEquals("lock_1", keys.get(0).lockId());
            assertEquals("lock_2", keys.get(1).lockId());
            for (KeyPlacer.KeySpot key : keys) {
                assertTrue(key.tileX() < 6, "seed " + seed + " key behind lock at x=" + key.tileX());
            }
            assertTrue(KeyPlacer.allLocksSolvable(dungeon, keys), "seed " + seed);
        }
    }

    @Test
    void placedKeysAreDeterministic() {
        Dungeon dungeon = dungeon();
        List<KeyPlacer.KeySpot> first = KeyPlacer.placeKeys(dungeon, new SeededRandom(9L));
        List<KeyPlacer.KeySpot> second = KeyPlacer.placeKeys(dungeon, new SeededRandom(9L));
        assertEquals(first, second);
    }

    @Test
    void noLockedDoorsNoKeys() {
        TileGrid grid = new TileGrid(5, 5);
        grid.set(2, 2, Tile.STAIRS_UP);
        Dungeon dungeon = new Dungeon(0, LayoutConfig.standard(), grid,
                List.of(), List.of(), null, grid.index(2, 2), -1);
        assertTrue(KeyPlacer.placeKeys(dungeon, new SeededRandom(1L)).isEmpty());
        assertTrue(KeyPlacer.allLocksSolvable(dungeon, List.of()));
    }

    private static Dungeon dungeon() {
        TileGrid grid = new TileGrid(12, 5);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 12; x++) {
                grid.set(x, y, Tile.ROCK);
            }
        }
        for (int y = 1; y <= 3; y++) {
            for (int x = 1; x <= 10; x++) {
                grid.set(x, y, Tile.ROOM_FLOOR);
            }
        }
        grid.set(6, 1, Tile.WALL);
        grid.set(6, 3, Tile.WALL);
        grid.set(6, 2, Tile.LOCKED_DOOR);
        grid.set(9, 1, Tile.WALL);
        grid.set(9, 3, Tile.WALL);
        grid.set(9, 2, Tile.LOCKED_DOOR);
        grid.set(1, 2, Tile.STAIRS_UP);
        return new Dungeon(0, LayoutConfig.standard(), grid,
                List.of(), List.of(), null, grid.index(1, 2), grid.index(10, 2));
    }
}
