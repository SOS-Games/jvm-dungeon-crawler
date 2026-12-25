package io.github.jvmdc.monster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.prop.PropTransform;
import io.github.jvmdc.world.BlockChunks;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import org.junit.jupiter.api.Test;

import java.util.List;

class MonsterMoverTest {
    private static final float RADIUS = 8f;

    @Test
    void walksCorridorToTargetWithoutEnteringSolid() {
        TileGrid grid = corridor();
        PropTransform t = at(0, 1);
        float targetX = 4 * 33 + 16.5f;
        float targetZ = -(33 + 16.5f);
        boolean arrived = false;
        for (int step = 0; step < 400 && !arrived; step++) {
            arrived = MonsterMover.moveToward(grid, t, targetX, targetZ, 44f, 0.05f, RADIUS);
            assertFalse(MonsterMover.hitsSolid(grid, t.x, t.z, 2f),
                    "inside solid at " + t.x + "," + t.z);
        }
        assertTrue(arrived);
        assertEquals(4, t.tileX);
        assertEquals(1, t.tileY);
    }

    @Test
    void passesThroughDoorwayButNotWall() {
        TileGrid grid = corridor();
        grid.set(2, 1, Tile.DOOR);
        PropTransform through = at(0, 1);
        float targetX = 4 * 33 + 16.5f;
        float targetZ = -(33 + 16.5f);
        boolean arrived = false;
        for (int step = 0; step < 400 && !arrived; step++) {
            arrived = MonsterMover.moveToward(grid, through, targetX, targetZ, 44f, 0.05f, RADIUS);
        }
        assertTrue(arrived);

        TileGrid walled = corridor();
        walled.set(2, 1, Tile.WALL);
        PropTransform blocked = at(0, 1);
        for (int step = 0; step < 200; step++) {
            MonsterMover.moveToward(walled, blocked, targetX, targetZ, 44f, 0.05f, RADIUS);
        }
        assertTrue(blocked.x + RADIUS < 2 * 33, "penetrated wall at x=" + blocked.x);
    }

    @Test
    void lockedDoorBlocksMoverUntilAccessGranted() {
        TileGrid grid = corridor();
        grid.set(2, 1, Tile.LOCKED_DOOR);
        float targetX = 4 * 33 + 16.5f;
        float targetZ = -(33 + 16.5f);
        PropTransform shut = at(0, 1);
        for (int step = 0; step < 200; step++) {
            MonsterMover.moveToward(grid, shut, targetX, targetZ, 44f, 0.05f, RADIUS, null);
        }
        assertTrue(shut.x + RADIUS < 2 * 33, "crossed locked door at x=" + shut.x);

        PropTransform open = at(0, 1);
        boolean arrived = false;
        for (int step = 0; step < 400 && !arrived; step++) {
            arrived = MonsterMover.moveToward(grid, open, targetX, targetZ, 44f, 0.05f, RADIUS,
                    (x, y) -> true);
        }
        assertTrue(arrived);
    }

    @Test
    void turnTowardConvergesWithoutOvershoot() {
        // models face -Z at yaw 0: heading east (+X) wants yaw -90
        float yaw = 0f;
        for (int step = 0; step < 200; step++) {
            float before = yaw;
            yaw = MonsterMover.turnToward(yaw, 1f, 0f, 0.05f, 44f);
            assertTrue(yaw <= before + 0.001f, "backwards turn at step " + step);
            assertTrue(yaw >= -90.001f, "overshoot at step " + step + ": " + yaw);
        }
        assertEquals(-90f, yaw, 1f);
    }

    @Test
    void turnTowardModelForwardConvergesNorthAndSouth() {
        // heading (0, +1) wants yaw 180; heading (0, -1) wants yaw 0
        float north = 0f;
        for (int step = 0; step < 200; step++) {
            north = MonsterMover.turnToward(north, 0f, 1f, 0.05f, 44f);
        }
        float northWrapped = Math.abs(((north + 180f) % 360f + 360f) % 360f - 180f);
        assertEquals(180f, northWrapped, 1f);
        float south = 180f;
        for (int step = 0; step < 200; step++) {
            south = MonsterMover.turnToward(south, 0f, -1f, 0.05f, 44f);
        }
        float southWrapped = Math.abs(((south + 180f) % 360f + 360f) % 360f - 180f);
        assertEquals(0f, southWrapped, 1f);
    }

    @Test
    void separationPushesBodiesApart() {
        PropTransform a = at(1, 1);
        PropTransform b = at(1, 1);
        MonsterMover.separate(List.of(a, b), new float[] {RADIUS, RADIUS});
        float dist = (float) Math.hypot(b.x - a.x, b.z - a.z);
        assertTrue(dist >= 2 * RADIUS - 0.01f, "dist " + dist);
    }

    @Test
    void escapesFromInsideColumn() {
        TileGrid grid = corridor();
        grid.setLayer(io.github.sosgames.engine.procgen.dungeon.common.TileLayer.OBSTACLE, 2, 1, Tile.WALL.code);
        PropTransform t = at(2, 1);
        assertTrue(MonsterMover.hitsSolid(grid, t.x, t.z, RADIUS), "setup: body should start embedded");
        float targetX = 16.5f;
        float targetZ = -(33 + 16.5f);
        for (int step = 0; step < 300; step++) {
            MonsterMover.moveToward(grid, t, targetX, targetZ, 44f, 0.05f, RADIUS);
        }
        assertFalse(MonsterMover.hitsSolid(grid, t.x, t.z, RADIUS), "still embedded at " + t.x + "," + t.z);
        assertTrue(t.tileX < 2, "never left the pillar tile, tileX=" + t.tileX);
    }

    @Test
    void separationNeverPushesIntoColumn() {
        TileGrid grid = corridor();
        grid.setLayer(io.github.sosgames.engine.procgen.dungeon.common.TileLayer.OBSTACLE, 2, 1, Tile.WALL.code);
        PropTransform a = at(1, 1);
        a.x = 2 * 33 - 10f;
        PropTransform b = at(1, 1);
        b.x = a.x - 6f;
        MonsterMover.separate(grid, List.of(a, b), new float[] {RADIUS, RADIUS}, null);
        assertFalse(MonsterMover.hitsSolid(grid, a.x, a.z, RADIUS), "separation shoved a into the pillar");
        assertFalse(MonsterMover.hitsSolid(grid, b.x, b.z, RADIUS), "separation shoved b into solid");
        assertTrue(a.x <= 2 * 33 - RADIUS + 0.01f, "a penetrated the pillar face: " + a.x);
    }

    @Test
    void depenetrateEjectsBodyFromColumn() {
        TileGrid grid = corridor();
        grid.setLayer(io.github.sosgames.engine.procgen.dungeon.common.TileLayer.OBSTACLE, 2, 1, Tile.WALL.code);
        PropTransform t = at(2, 1);
        MonsterMover.depenetrate(grid, t, RADIUS, null);
        assertFalse(MonsterMover.hitsSolid(grid, t.x, t.z, RADIUS), "still embedded after depenetrate");
    }

    private static PropTransform at(int tileX, int tileY) {
        PropTransform t = new PropTransform();
        t.x = tileX * 33 + 16.5f;
        t.z = -(tileY * 33 + 16.5f);
        t.y = BlockChunks.FLOOR;
        t.tileX = tileX;
        t.tileY = tileY;
        return t;
    }

    private static TileGrid corridor() {
        TileGrid grid = new TileGrid(5, 3);
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 5; x++) {
                grid.set(x, y, y == 1 ? Tile.ROOM_FLOOR : Tile.WALL);
            }
        }
        return grid;
    }
}
