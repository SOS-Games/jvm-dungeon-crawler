package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.ArrayList;
import java.util.List;

/**
 * Scatters smashable containers over open floor. Tiles are scanned in row-major order; each
 * eligible tile rolls against the density on the caller's stream. Flagged
 * {@code FLAG_NO_PICKUP} tiles and stair cells are skipped, and the total is capped.
 */
public final class BreakablePlacer {
    private static final int MAX_SPOTS = 40;
    private static final String[] CONTAINERS = {"pot", "barrel", "crate"};

    private BreakablePlacer() {
    }

    public record BreakableSpot(int x, int y, String containerId,
            List<LootPlacer.PickupSpot> contents) {
    }

    public static List<BreakableSpot> place(Dungeon dungeon, LootTable tables, String tableId,
            SeededRandom rng, double density) {
        TileGrid grid = dungeon.grid;
        List<BreakableSpot> spots = new ArrayList<>();
        if (density <= 0) {
            return List.of();
        }
        for (int y = 0; y < grid.height && spots.size() < MAX_SPOTS; y++) {
            for (int x = 0; x < grid.width && spots.size() < MAX_SPOTS; x++) {
                int index = grid.index(x, y);
                Tile tile = grid.get(index);
                if ((tile != Tile.ROOM_FLOOR && tile != Tile.CORRIDOR_FLOOR && tile != Tile.GROUND)
                        || index == dungeon.stairsUp || index == dungeon.stairsDown
                        || grid.hasFlag(x, y, TileGrid.FLAG_NO_PICKUP)) {
                    continue;
                }
                if (rng.nextDouble() >= density) {
                    continue;
                }
                String containerId = CONTAINERS[rng.nextInt(CONTAINERS.length)];
                List<LootPlacer.PickupSpot> contents = new ArrayList<>();
                for (LootTable.Roll roll : tables.roll(tableId, rng, 1 + rng.nextInt(2))) {
                    contents.add(roll.itemId() != null
                            ? new LootPlacer.PickupSpot(roll.itemId(), roll.count(), 0, "", x, y)
                            : new LootPlacer.PickupSpot("", 0, roll.gold(), "", x, y));
                }
                spots.add(new BreakableSpot(x, y, containerId, List.copyOf(contents)));
            }
        }
        return List.copyOf(spots);
    }
}
