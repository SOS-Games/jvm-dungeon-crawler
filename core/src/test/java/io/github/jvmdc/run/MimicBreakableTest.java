package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Facing;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.jvmdc.monster.MonsterTable;
import io.github.jvmdc.prop.BreakLogic;
import io.github.jvmdc.prop.Breakable;
import io.github.jvmdc.prop.Mimic;
import io.github.jvmdc.prop.MimicLogic;
import org.junit.jupiter.api.Test;

import java.util.List;

class MimicBreakableTest {
    @Test
    void fullChanceTurnsEveryChestIntoAMimic() throws Exception {
        Dungeon dungeon = chestDungeon();
        LootPlacer.Result result = LootPlacer.place(dungeon, LootTable.load(), "crypt",
                new SeededRandom(2L), 0);
        assertEquals(2, result.chests().size());

        MimicPlacer.Conversion conversion = MimicPlacer.convert(result, MonsterTable.load(), 0,
                new SeededRandom(2L), 1.0);
        assertTrue(conversion.result().chests().isEmpty());
        assertEquals(2, conversion.mimics().size());
        MonsterTable table = MonsterTable.load();
        for (MimicPlacer.MimicSpot spot : conversion.mimics()) {
            assertTrue(table.kind(spot.kindId()) != null, spot.kindId());
            assertFalse(spot.contents().isEmpty());
        }
    }

    @Test
    void zeroChanceKeepsChests() throws Exception {
        Dungeon dungeon = chestDungeon();
        LootPlacer.Result result = LootPlacer.place(dungeon, LootTable.load(), "crypt",
                new SeededRandom(2L), 0);
        MimicPlacer.Conversion conversion = MimicPlacer.convert(result, MonsterTable.load(), 0,
                new SeededRandom(2L), 0.0);
        assertTrue(conversion.mimics().isEmpty());
        assertEquals(2, conversion.result().chests().size());
    }

    @Test
    void revealAndBreakAreOneWay() {
        Mimic mimic = new Mimic();
        assertTrue(MimicLogic.reveal(mimic));
        assertFalse(MimicLogic.reveal(mimic));
        assertTrue(mimic.revealed);

        Breakable breakable = new Breakable();
        assertTrue(BreakLogic.breakOpen(breakable));
        assertFalse(BreakLogic.breakOpen(breakable));
        assertTrue(breakable.broken);
    }

    @Test
    void breakablesScatterWithContentsAndRespectFlags() throws Exception {
        Dungeon dungeon = chestDungeon();
        dungeon.grid.addFlags(4, 3, TileGrid.FLAG_NO_PICKUP);
        List<BreakablePlacer.BreakableSpot> spots = BreakablePlacer.place(dungeon,
                LootTable.load(), "crypt", new SeededRandom(6L), 1.0);
        assertEquals(10, spots.size(), "every eligible corridor tile except stairs and the flagged one");
        assertTrue(spots.size() <= 40);
        for (BreakablePlacer.BreakableSpot spot : spots) {
            assertFalse(spot.x() == 4 && spot.y() == 3, "flagged tile got a container");
            assertFalse(spot.x() == 1 && spot.y() == 3, "stairs tile got a container");
            assertFalse(spot.contents().isEmpty());
        }

        List<BreakablePlacer.BreakableSpot> again = BreakablePlacer.place(chestDungeon(),
                LootTable.load(), "crypt", new SeededRandom(6L), 1.0);
        assertTrue(again.stream().anyMatch(spot -> spot.x() == 4 && spot.y() == 3));
        assertTrue(BreakablePlacer.place(chestDungeon(), LootTable.load(), "crypt",
                new SeededRandom(6L), 0.0).isEmpty());
    }

    private static Dungeon chestDungeon() {
        TileGrid grid = new TileGrid(14, 7);
        for (int y = 0; y < 7; y++) {
            for (int x = 0; x < 14; x++) {
                grid.set(x, y, Tile.ROCK);
            }
        }
        for (int x = 1; x <= 12; x++) {
            grid.set(x, 3, Tile.CORRIDOR_FLOOR);
        }
        grid.set(1, 3, Tile.STAIRS_UP);
        Dungeon dungeon = new Dungeon(2L, LayoutConfig.standard(), grid,
                List.of(), List.of(), null, grid.index(1, 3), -1);
        dungeon.placements.add(new Placement(PlacementType.CHEST, 5, 3, Facing.NONE, -1, -1, -1, null, List.of()));
        dungeon.placements.add(new Placement(PlacementType.CHEST, 9, 3, Facing.NONE, -1, -1, -1, null, List.of()));
        return dungeon;
    }
}
