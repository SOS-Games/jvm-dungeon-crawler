package io.github.jvmdc.run;

import io.github.jvmdc.prop.FixtureKind;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.SeedStreams;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Cross-floor station availability. Each station kind (workbench, forge, anvil, bedroll)
 * first appears on a seeded floor and then returns every few floors, so a run plans around
 * returning services instead of finding every station on every floor.
 */
public final class StationScheduler {
    private static final FixtureKind[] STATIONS = {
            FixtureKind.WORKBENCH, FixtureKind.FORGE, FixtureKind.ANVIL, FixtureKind.BEDROLL
    };

    /** kind -> [firstFloor, intervalFloors] */
    private final Map<FixtureKind, int[]> schedule = new EnumMap<>(FixtureKind.class);

    public StationScheduler(long runSeed) {
        SeededRandom rng = SeedStreams.forStream(runSeed, "stations", 0);
        for (FixtureKind kind : STATIONS) {
            schedule.put(kind, new int[] {rng.nextInt(4), 2 + rng.nextInt(3)});
        }
    }

    public boolean availableOn(FixtureKind kind, int floorIndex) {
        int[] entry = schedule.get(kind);
        if (entry == null || floorIndex < entry[0]) {
            return false;
        }
        return (floorIndex - entry[0]) % entry[1] == 0;
    }

    public record FixtureSpot(int x, int y, FixtureKind kind) {
    }

    /** Places every station available on this floor, one per kind, on distinct floor tiles. */
    public static List<FixtureSpot> placeStations(Dungeon dungeon, StationScheduler scheduler,
            int floorIndex, SeededRandom rng) {
        TileGrid grid = dungeon.grid;
        List<int[]> candidates = new ArrayList<>();
        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                int index = grid.index(x, y);
                Tile tile = grid.get(index);
                if ((tile == Tile.ROOM_FLOOR || tile == Tile.CORRIDOR_FLOOR || tile == Tile.GROUND)
                        && index != dungeon.stairsUp && index != dungeon.stairsDown
                        && !grid.hasFlag(x, y, TileGrid.FLAG_NO_PICKUP)) {
                    candidates.add(new int[] {x, y});
                }
            }
        }
        List<FixtureSpot> spots = new ArrayList<>();
        for (FixtureKind kind : STATIONS) {
            if (!scheduler.availableOn(kind, floorIndex) || candidates.isEmpty()) {
                continue;
            }
            int[] cell = candidates.remove(rng.nextInt(candidates.size()));
            spots.add(new FixtureSpot(cell[0], cell[1], kind));
        }
        return List.copyOf(spots);
    }
}
