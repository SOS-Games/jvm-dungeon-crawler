package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a dungeon's item/gold/chest placements into pickups, and places locked-door keys
 * where they can be reached. Keys are placed first from the caller's stream; placement rolls
 * follow in placement order. {@code FLAG_NO_PICKUP} cells are skipped, and the pickup budget
 * caps how many floor pickups appear.
 */
public final class LootPlacer {
    private LootPlacer() {
    }

    /** One pickup on the floor. {@code itemId} is empty for pure gold. */
    public record PickupSpot(String itemId, int count, int gold, String lockId, int x, int y) {
    }

    /** Rolled contents of one chest. Contents share the chest tile. */
    public record ChestLoot(int x, int y, List<PickupSpot> contents) {
    }

    public record Result(List<PickupSpot> pickups, List<ChestLoot> chests) {
    }

    public static Result place(Dungeon dungeon, LootTable tables, String tableId,
            SeededRandom rng, int budget) {
        List<PickupSpot> pickups = new ArrayList<>();
        List<ChestLoot> chests = new ArrayList<>();
        for (KeyPlacer.KeySpot key : KeyPlacer.placeKeys(dungeon, rng)) {
            pickups.add(new PickupSpot("key", 1, 0, key.lockId(), key.tileX(), key.tileY()));
        }
        for (Placement placement : dungeon.placements) {
            if (dungeon.grid.hasFlag(placement.x, placement.y, TileGrid.FLAG_NO_PICKUP)) {
                continue;
            }
            switch (placement.type) {
                case ITEM_SPAWN -> {
                    if (budget > 0 && pickups.size() >= budget) {
                        continue;
                    }
                    LootTable.Roll roll = tables.roll(tableId, rng, 1).get(0);
                    pickups.add(spotFrom(roll, placement.x, placement.y));
                }
                case GOLD -> {
                    if (budget > 0 && pickups.size() >= budget) {
                        continue;
                    }
                    int gold = tables.rollGoldAmount(tableId, rng);
                    pickups.add(new PickupSpot("", 0, gold, "", placement.x, placement.y));
                }
                case CHEST -> {
                    List<PickupSpot> contents = new ArrayList<>();
                    for (LootTable.Roll roll : tables.roll(tableId, rng, 2)) {
                        contents.add(spotFrom(roll, placement.x, placement.y));
                    }
                    chests.add(new ChestLoot(placement.x, placement.y, List.copyOf(contents)));
                }
                default -> {
                }
            }
        }
        return new Result(List.copyOf(pickups), List.copyOf(chests));
    }

    private static PickupSpot spotFrom(LootTable.Roll roll, int x, int y) {
        return roll.itemId() != null
                ? new PickupSpot(roll.itemId(), roll.count(), 0, "", x, y)
                : new PickupSpot("", 0, roll.gold(), "", x, y);
    }
}
