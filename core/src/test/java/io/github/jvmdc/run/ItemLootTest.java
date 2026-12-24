package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Facing;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class ItemLootTest {
    @Test
    void authoredCatalogAndTablesLoad() throws Exception {
        ItemCatalog catalog = ItemCatalog.load();
        ItemCatalog.ItemDef potion = catalog.get("healing_potion");
        assertNotNull(potion);
        assertEquals(ItemKind.POTION, potion.kind);
        assertEquals(10, potion.heal);
        assertEquals(ItemKind.KEY, catalog.get("brass_key").kind);

        LootTable tables = LootTable.load();
        List<LootTable.Roll> first = tables.roll("crypt", new SeededRandom(3L), 20);
        List<LootTable.Roll> second = tables.roll("crypt", new SeededRandom(3L), 20);
        assertEquals(first, second);
        for (LootTable.Roll roll : first) {
            if (roll.itemId() != null) {
                assertTrue(catalog.knows(roll.itemId()), roll.itemId());
                assertTrue(roll.count() >= 1);
                assertEquals(0, roll.gold());
            } else {
                assertTrue(roll.gold() >= 5 && roll.gold() <= 30, "gold " + roll.gold());
            }
        }
    }

    @Test
    void inventoryCollectsItemsGoldAndKeys() {
        Inventory inventory = new Inventory();
        inventory.collect(new LootPlacer.PickupSpot("healing_potion", 2, 0, "", 0, 0));
        inventory.collect(new LootPlacer.PickupSpot("", 0, 15, "", 0, 0));
        inventory.collect(new LootPlacer.PickupSpot("key", 1, 0, "lock_1", 0, 0));
        assertEquals(2, inventory.count("healing_potion"));
        assertEquals(15, inventory.gold());
        assertTrue(inventory.hasKey("lock_1"));
        assertFalse(inventory.hasKey("lock_2"));
    }

    @Test
    void placerDropsKeysItemsGoldAndChestLoot() throws Exception {
        Dungeon dungeon = dungeon(true);
        LootPlacer.Result result = LootPlacer.place(dungeon, LootTable.load(), "crypt",
                new SeededRandom(4L), 0);

        List<LootPlacer.PickupSpot> keys = result.pickups().stream()
                .filter(spot -> "key".equals(spot.itemId())).toList();
        assertEquals(1, keys.size());
        assertEquals("lock_1", keys.get(0).lockId());
        assertTrue(keys.get(0).x() < 6, "key reachable before the lock");

        LootPlacer.PickupSpot item = result.pickups().stream()
                .filter(spot -> spot.x() == 4 && spot.y() == 3 && !"key".equals(spot.itemId()))
                .findFirst().orElseThrow();
        assertTrue(item.gold() > 0 || ItemCatalog.load().knows(item.itemId()));

        LootPlacer.PickupSpot gold = result.pickups().stream()
                .filter(spot -> spot.x() == 5 && spot.y() == 3).findFirst().orElseThrow();
        assertTrue(gold.gold() >= 5 && gold.gold() <= 30);
        assertEquals("", gold.itemId());

        assertEquals(1, result.chests().size());
        assertEquals(2, result.chests().get(0).contents().size());
    }

    @Test
    void placerRespectsNoPickupFlagAndBudget() throws Exception {
        Dungeon flagged = dungeon(false);
        flagged.grid.addFlags(4, 3, TileGrid.FLAG_NO_PICKUP);
        LootPlacer.Result flaggedResult = LootPlacer.place(flagged, LootTable.load(), "crypt",
                new SeededRandom(4L), 0);
        assertTrue(flaggedResult.pickups().stream().noneMatch(spot -> spot.x() == 4 && spot.y() == 3));

        Dungeon plain = dungeon(false);
        LootPlacer.Result budgeted = LootPlacer.place(plain, LootTable.load(), "crypt",
                new SeededRandom(4L), 1);
        assertEquals(1, budgeted.pickups().size());
    }

    @Test
    void placerIsDeterministic() throws Exception {
        Dungeon first = dungeon(true);
        Dungeon second = dungeon(true);
        LootTable tables = LootTable.load();
        assertEquals(
                LootPlacer.place(first, tables, "crypt", new SeededRandom(8L), 0),
                LootPlacer.place(second, tables, "crypt", new SeededRandom(8L), 0));
    }

    private static Dungeon dungeon(boolean withLock) {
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
        if (withLock) {
            grid.set(6, 2, Tile.WALL);
            grid.set(6, 4, Tile.WALL);
            grid.set(6, 3, Tile.LOCKED_DOOR);
        }
        Dungeon dungeon = new Dungeon(2L, LayoutConfig.standard(), grid,
                List.of(), List.of(), null, grid.index(1, 3), -1);
        List<Placement> placements = new ArrayList<>(List.of(
                spawn(PlacementType.ITEM_SPAWN, 4, 3),
                spawn(PlacementType.GOLD, 5, 3),
                spawn(PlacementType.CHEST, 9, 3)));
        dungeon.placements.addAll(placements);
        return dungeon;
    }

    private static Placement spawn(PlacementType type, int x, int y) {
        return new Placement(type, x, y, Facing.NONE, -1, -1, -1, null, List.of());
    }
}
