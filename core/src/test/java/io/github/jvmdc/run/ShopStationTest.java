package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Room;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.jvmdc.prop.FixtureKind;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

class ShopStationTest {
    @Test
    void shopBuysAndSellsAtMarkup() throws Exception {
        ItemCatalog catalog = ItemCatalog.load();
        Shop shop = Shop.open(LootTable.load(), "crypt", catalog, new SeededRandom(5L), 1.5, 30);
        assertFalse(shop.stock().isEmpty());
        Shop.StockEntry entry = shop.stock().get(0);
        int expected = Math.max(1, (int) Math.round(catalog.get(entry.itemId).value * 1.5));
        assertEquals(expected, entry.price);

        Inventory inventory = new Inventory();
        assertFalse(shop.buy(inventory, entry.itemId), "no gold yet");
        inventory.addGold(entry.price);
        assertTrue(shop.buy(inventory, entry.itemId));
        assertEquals(0, inventory.gold());
        assertEquals(1, inventory.count(entry.itemId));

        int before = inventory.gold();
        assertTrue(shop.sell(inventory, entry.itemId));
        assertEquals(Math.max(1, catalog.get(entry.itemId).value / 2), inventory.gold() - before);
        assertEquals(0, inventory.count(entry.itemId));
        assertFalse(shop.sell(inventory, entry.itemId));
    }

    @Test
    void schedulerIsDeterministicAndRecurring() {
        StationScheduler first = new StationScheduler(42L);
        StationScheduler second = new StationScheduler(42L);
        for (FixtureKind kind : new FixtureKind[] {FixtureKind.WORKBENCH, FixtureKind.FORGE,
                FixtureKind.ANVIL, FixtureKind.BEDROLL}) {
            int hits = 0;
            for (int floor = 0; floor < 16; floor++) {
                assertEquals(first.availableOn(kind, floor), second.availableOn(kind, floor),
                        kind + " floor " + floor);
                if (first.availableOn(kind, floor)) {
                    hits++;
                }
            }
            assertTrue(hits >= 2, kind + " available " + hits + " times in 16 floors");
        }
        StationScheduler other = new StationScheduler(43L);
        boolean differs = false;
        for (int floor = 0; floor < 16 && !differs; floor++) {
            differs = first.availableOn(FixtureKind.FORGE, floor) != other.availableOn(FixtureKind.FORGE, floor);
        }
        assertTrue(differs, "different seeds schedule differently");
    }

    @Test
    void stationsPlaceOnDistinctFloorTiles() {
        Dungeon dungeon = floorDungeon();
        StationScheduler scheduler = new StationScheduler(9L);
        Set<Integer> availableKinds = new HashSet<>();
        for (int floor = 0; floor < 4; floor++) {
            List<StationScheduler.FixtureSpot> spots = StationScheduler.placeStations(
                    dungeon, scheduler, floor, new SeededRandom(100L + floor));
            Set<Integer> cells = new HashSet<>();
            for (StationScheduler.FixtureSpot spot : spots) {
                assertTrue(scheduler.availableOn(spot.kind(), floor));
                availableKinds.add(spot.kind().ordinal());
                int index = dungeon.grid.index(spot.x(), spot.y());
                assertTrue(dungeon.grid.get(index).isOpen());
                assertTrue(cells.add(index), "two stations share a tile");
                assertNotEquals(dungeon.stairsUp, index);
            }
        }
        assertFalse(availableKinds.isEmpty());
    }

    @Test
    void shopSpotAvoidsStartRoomAndLandsOnFloor() {
        Dungeon dungeon = floorDungeon();
        ShopPlacer.ShopSpot spot = ShopPlacer.place(dungeon, new SeededRandom(3L));
        assertNotEquals(null, spot);
        assertEquals(1, spot.roomId());
        assertEquals(Tile.ROOM_FLOOR, dungeon.grid.get(spot.x(), spot.y()));
    }

    private static Dungeon floorDungeon() {
        TileGrid grid = new TileGrid(16, 10);
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 16; x++) {
                grid.set(x, y, Tile.ROCK);
            }
        }
        Room start = new Room(0, 1, 1, 5, 4);
        Room hall = new Room(1, 8, 1, 6, 5);
        for (Room room : List.of(start, hall)) {
            for (int y = room.y; y < room.y + room.height; y++) {
                for (int x = room.x; x < room.x + room.width; x++) {
                    grid.set(x, y, Tile.ROOM_FLOOR);
                }
            }
        }
        grid.set(2, 2, Tile.STAIRS_UP);
        return new Dungeon(6L, LayoutConfig.standard(), grid,
                List.of(start, hall), List.of(), null, grid.index(2, 2), grid.index(12, 3));
    }
}
