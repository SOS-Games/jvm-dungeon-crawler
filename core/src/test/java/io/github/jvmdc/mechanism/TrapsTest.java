package io.github.jvmdc.mechanism;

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
import io.github.sosgames.engine.procgen.dungeon.common.TrapKind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

class TrapsTest {
    @Test
    void spikeTrapFiresOnPlateThenCoolsDown() {
        Dungeon dungeon = corridorDungeon(List.of(
                trap(3, 3, TrapKind.SPIKE_FLOOR, Facing.NONE)));
        Traps traps = Traps.wire(dungeon, new SeededRandom(1L), 10, 0.0, 0.0, 0);
        assertEquals(1, traps.trapCount());
        int plate = dungeon.grid.index(3, 3);

        List<Traps.TrapEffect> fired = traps.tick(Set.of(plate));
        assertEquals(1, fired.size());
        assertEquals(Traps.EffectKind.SPIKE, fired.get(0).kind());
        assertTrue(traps.tick(Set.of(plate)).isEmpty(), "cooling down");

        for (int i = 0; i < 8; i++) {
            traps.tick(Set.of(plate));
        }
        assertEquals(1, traps.tick(Set.of(plate)).size(), "fires again after cooldown");
    }

    @Test
    void arrowTrapWiresToNearestPlate() {
        Dungeon dungeon = corridorDungeon(List.of(
                trap(12, 3, TrapKind.ARROW_WALL, Facing.W)));
        dungeon.grid.set(6, 3, Tile.TRAP_PLATE);
        Traps traps = Traps.wire(dungeon, new SeededRandom(1L), 10, 0.0, 0.0, 0);
        List<Traps.TrapEffect> fired = traps.tick(Set.of(dungeon.grid.index(6, 3)));
        assertEquals(1, fired.size());
        assertEquals(Traps.EffectKind.ARROW, fired.get(0).kind());
        assertEquals(Facing.W, fired.get(0).facing());
        assertTrue(traps.tick(Set.of()).isEmpty());
    }

    @Test
    void boulderCarvesCeilingAndRolls() {
        Dungeon dungeon = corridorDungeon(List.of());
        Traps traps = Traps.wire(dungeon, new SeededRandom(1L), 10, 0.0, 1.0, 1);
        assertEquals(1, traps.trapCount());

        int boulderTile = -1;
        for (int x = 1; x <= 12; x++) {
            if (dungeon.grid.hasFlag(x, 3, TileGrid.FLAG_OPEN_CEILING)) {
                boulderTile = x;
                break;
            }
        }
        assertTrue(boulderTile > 0, "ceiling carved");
        assertEquals(TileGrid.EMPTY_LAYER,
                dungeon.grid.getLayer(io.github.sosgames.engine.procgen.dungeon.common.TileLayer.CEILING,
                        boulderTile, 3));

        List<Traps.TrapEffect> fired = traps.tick(Set.of(dungeon.grid.index(boulderTile, 3)));
        assertTrue(fired.stream().anyMatch(effect -> effect.kind() == Traps.EffectKind.BOULDER));
        assertFalse(traps.boulders().isEmpty());
        int startX = traps.boulders().get(0).x;
        traps.tick(Set.of());
        assertTrue(traps.boulders().isEmpty() || traps.boulders().get(0).x > startX,
                "boulder rolls east");

        for (int i = 0; i < 20 && !traps.boulders().isEmpty(); i++) {
            traps.tick(Set.of());
        }
        assertTrue(traps.boulders().isEmpty(), "boulder despawned at the wall");
    }

    @Test
    void hazardFlagBlocksCorridorWiring() {
        Dungeon dungeon = corridorDungeon(List.of());
        dungeon.grid.addFlags(8, 3, TileGrid.FLAG_NO_HAZARD);
        Traps.wire(dungeon, new SeededRandom(1L), 10, 1.0, 0.0, 0);
        assertEquals(Tile.CORRIDOR_FLOOR, dungeon.grid.get(8, 3));
        assertEquals(Tile.TRAP_PLATE, dungeon.grid.get(2, 3));
    }

    @Test
    void wiringIsDeterministic() {
        Dungeon first = corridorDungeon(List.of(trap(3, 3, TrapKind.SPIKE_FLOOR, Facing.NONE)));
        Dungeon second = corridorDungeon(List.of(trap(3, 3, TrapKind.SPIKE_FLOOR, Facing.NONE)));
        Traps.wire(first, new SeededRandom(5L), 10, 0.5, 0.2, 2);
        Traps.wire(second, new SeededRandom(5L), 10, 0.5, 0.2, 2);
        for (int i = 0; i < first.grid.width * first.grid.height; i++) {
            assertEquals(first.grid.get(i), second.grid.get(i), "cell " + i);
            assertEquals(first.grid.getFlags(i), second.grid.getFlags(i), "flags " + i);
        }
    }

    private static Placement trap(int x, int y, TrapKind kind, Facing facing) {
        return new Placement(PlacementType.TRAP, x, y, facing, -1, -1, -1, kind, List.of());
    }

    private static Dungeon corridorDungeon(List<Placement> placements) {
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
        List<Placement> all = new ArrayList<>(placements);
        dungeon.placements.addAll(all);
        return dungeon;
    }
}
