package io.github.jvmdc.monster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Facing;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.jvmdc.run.BiomeProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

class MonsterBiomeTest {
    @TempDir
    Path tempDir;

    @Test
    void noSpawnFlagBlocksSpots() throws Exception {
        Dungeon dungeon = dungeon(10, 10, List.of(spawn(5, 5, "group")));
        MonsterTable table = MonsterTable.load();
        dungeon.grid.addFlags(5, 5, TileGrid.FLAG_NO_SPAWN);
        List<MonsterSpawner.MonsterSpot> spots = MonsterSpawner.plan(dungeon, table, 0);
        for (MonsterSpawner.MonsterSpot spot : spots) {
            assertTrue(!(spot.tileX == 5 && spot.tileY == 5), "spawned on flagged cell");
        }

        Dungeon fullyFlagged = dungeon(10, 10, List.of(spawn(5, 5, "group")));
        for (int y = 3; y <= 7; y++) {
            for (int x = 3; x <= 7; x++) {
                fullyFlagged.grid.addFlags(x, y, TileGrid.FLAG_NO_SPAWN);
            }
        }
        assertTrue(MonsterSpawner.plan(fullyFlagged, table, 0).isEmpty());
    }

    @Test
    void biomeSwarmAddsBodies() throws Exception {
        Dungeon dungeon = dungeon(12, 12, List.of(spawn(6, 6, "group")));
        MonsterTable table = MonsterTable.load();
        int plain = MonsterSpawner.plan(dungeon, table, 0).size();
        BiomeProfile swarm = profile(1.0, 0);
        int boosted = MonsterSpawner.plan(dungeon, table, 0, swarm).size();
        assertEquals(plain + 2, boosted);
    }

    @Test
    void biomeBudgetCapsSpots() throws Exception {
        List<Placement> placements = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            placements.add(spawn(2 + i * 3, 5, "group"));
        }
        Dungeon dungeon = dungeon(32, 10, placements);
        MonsterTable table = MonsterTable.load();
        assertTrue(MonsterSpawner.plan(dungeon, table, 0).size() > 3);
        BiomeProfile capped = profile(0.0, 3);
        assertEquals(3, MonsterSpawner.plan(dungeon, table, 0, capped).size());
    }

    private BiomeProfile profile(double swarmChance, int maxBudget) throws Exception {
        Path file = tempDir.resolve("biome.json");
        Files.writeString(file, """
                {
                  "id": "testbiome",
                  "monsters": { "minBudget": 0, "maxBudget": %d, "swarmChance": %f, "ambushChance": 0 }
                }
                """.formatted(maxBudget, swarmChance));
        return BiomeProfile.load(file);
    }

    private static Dungeon dungeon(int width, int height, List<Placement> placements) {
        TileGrid grid = new TileGrid(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                grid.set(x, y, Tile.ROOM_FLOOR);
            }
        }
        Dungeon dungeon = new Dungeon(4L, LayoutConfig.standard(), grid,
                List.of(), List.of(), null, -1, -1);
        dungeon.placements.addAll(placements);
        return dungeon;
    }

    private static Placement spawn(int x, int y, String tag) {
        return new Placement(PlacementType.MONSTER_SPAWN, x, y, Facing.NONE, -1, -1, 0, null,
                tag == null ? List.of() : List.of(tag));
    }
}
