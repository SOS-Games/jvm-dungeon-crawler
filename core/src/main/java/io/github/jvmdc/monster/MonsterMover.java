package io.github.jvmdc.monster;

import io.github.jvmdc.prop.PropTransform;
import io.github.jvmdc.world.BlockChunks;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.List;

/**
 * Ground-plane movement for monster bodies: steer toward a target point with
 * axis-separated collision against the voxel world, smooth turning, and gentle
 * separation between bodies. Positions are voxel world coordinates matching
 * {@link PropTransform} (x east, z = -mapY).
 */
public final class MonsterMover {
    private MonsterMover() {
    }

    /** Placeholder speed units to voxels per second: one unit is one block per second. */
    public static float voxPerSecond(int speed) {
        return Math.max(1, speed) * BlockChunks.VOXELS_PER_BLOCK;
    }

    /**
     * Steps the transform toward the target, turning to face the travel direction.
     * Returns true when the target is reached (within one voxel).
     */
    public static boolean moveToward(TileGrid grid, PropTransform t,
            float targetX, float targetZ, float speed, float dt, float radius) {
        return moveToward(grid, t, targetX, targetZ, speed, dt, radius, null);
    }

    /** As {@link #moveToward(TileGrid, PropTransform, float, float, float, float, float)} with door state. */
    public static boolean moveToward(TileGrid grid, PropTransform t,
            float targetX, float targetZ, float speed, float dt, float radius,
            io.github.jvmdc.nav.TilePathfinder.DoorAccess doors) {
        float dx = targetX - t.x;
        float dz = targetZ - t.z;
        float dist = (float) Math.hypot(dx, dz);
        if (dist < 1f) {
            return true;
        }
        float step = Math.min(dist, speed * dt);
        float mx = dx / dist * step;
        float mz = dz / dist * step;
        t.yaw = turnToward(t.yaw, mx, mz, dt, speed);
        // accept any step that does not increase penetration: normally that is
        // "into free space only", but a body somehow inside a column (separation
        // shove, bad spawn) can then walk back out instead of freezing.
        int here = solidSamples(grid, t.x, t.z, radius, doors);
        if (solidSamples(grid, t.x + mx, t.z, radius, doors) <= here) {
            t.x += mx;
        }
        if (solidSamples(grid, t.x, t.z + mz, radius, doors)
                <= solidSamples(grid, t.x, t.z, radius, doors)) {
            t.z += mz;
        }
        syncTile(t);
        return Math.hypot(targetX - t.x, targetZ - t.z) < 1f;
    }

    /**
     * Rotates yaw (degrees) toward the (dx, dz) heading at a speed-scaled rate.
     * Models face -Z at yaw 0 (verified in-game: the opposite signs walk
     * backwards), so the heading yaw is {@code atan2(-dx, -dz)}.
     */
    public static float turnToward(float yawDeg, float dx, float dz, float dt, float speed) {
        if (dx == 0f && dz == 0f) {
            return yawDeg;
        }
        float desired = (float) Math.toDegrees(Math.atan2(-dx, -dz));
        float diff = desired - yawDeg;
        while (diff > 180f) {
            diff -= 360f;
        }
        while (diff < -180f) {
            diff += 360f;
        }
        float maxTurn = Math.max(60f, speed * 4f) * dt;
        return yawDeg + Math.max(-maxTurn, Math.min(maxTurn, diff));
    }

    /** Pushes overlapping bodies apart along their connecting line (positional, ground plane). */
    public static void separate(List<PropTransform> bodies, float[] radii) {
        separate(null, bodies, radii, null);
    }

    /** Voxel-safe separation: pushes that would enter solid geometry are trimmed per axis. */
    public static void separate(TileGrid grid, List<PropTransform> bodies, float[] radii,
            io.github.jvmdc.nav.TilePathfinder.DoorAccess doors) {
        for (int i = 0; i < bodies.size(); i++) {
            for (int j = i + 1; j < bodies.size(); j++) {
                PropTransform a = bodies.get(i);
                PropTransform b = bodies.get(j);
                float dx = b.x - a.x;
                float dz = b.z - a.z;
                float minDist = radii[i] + radii[j];
                float distSq = dx * dx + dz * dz;
                if (distSq >= minDist * minDist) {
                    continue;
                }
                float dist = (float) Math.sqrt(Math.max(distSq, 0.000001f));
                float push = (minDist - dist) * 0.5f;
                float ux = distSq > 0.000001f ? dx / dist : 1f;
                float uz = distSq > 0.000001f ? dz / dist : 0f;
                applyPush(grid, a, -ux * push, -uz * push, radii[i], doors);
                applyPush(grid, b, ux * push, uz * push, radii[j], doors);
            }
        }
    }

    private static void applyPush(TileGrid grid, PropTransform t, float px, float pz, float radius,
            io.github.jvmdc.nav.TilePathfinder.DoorAccess doors) {
        if (grid == null || !hitsSolid(grid, t.x + px, t.z + pz, radius, doors)) {
            t.x += px;
            t.z += pz;
        } else if (!hitsSolid(grid, t.x + px, t.z, radius, doors)) {
            t.x += px;
        } else if (!hitsSolid(grid, t.x, t.z + pz, radius, doors)) {
            t.z += pz;
        }
        syncTile(t);
    }

    /** True when any body-edge sample point sits inside a solid voxel at body height. */
    public static boolean hitsSolid(TileGrid grid, float x, float z, float radius) {
        return hitsSolid(grid, x, z, radius, null);
    }

    public static boolean hitsSolid(TileGrid grid, float x, float z, float radius,
            io.github.jvmdc.nav.TilePathfinder.DoorAccess doors) {
        return solidSamples(grid, x, z, radius, doors) > 0;
    }

    /** How many of the 9 body-edge sample points sit inside solid voxels at body height. */
    public static int solidSamples(TileGrid grid, float x, float z, float radius,
            io.github.jvmdc.nav.TilePathfinder.DoorAccess doors) {
        int height = BlockChunks.FLOOR + 10;
        float[] offs = {-radius, 0f, radius};
        int count = 0;
        for (float ox : offs) {
            for (float oz : offs) {
                int vx = (int) Math.floor(x + ox);
                int vy = (int) Math.floor(-(z + oz));
                if (solidVoxel(grid, vx, vy, height, doors)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean solidVoxel(TileGrid grid, int vx, int vy, int z,
            io.github.jvmdc.nav.TilePathfinder.DoorAccess doors) {
        int tx = Math.floorDiv(vx, BlockChunks.VOXELS_PER_TILE);
        int ty = Math.floorDiv(vy, BlockChunks.VOXELS_PER_TILE);
        if (!grid.inBounds(tx, ty)) {
            return true;
        }
        io.github.sosgames.engine.procgen.dungeon.common.Tile tile = grid.get(tx, ty);
        if (tile.isDoor()) {
            boolean open = tile == io.github.sosgames.engine.procgen.dungeon.common.Tile.DOOR
                    ? doors == null || doors.canEnter(tx, ty)
                    : doors != null && doors.canEnter(tx, ty);
            if (!open) {
                return true;
            }
        }
        io.github.jvmdc.world.BlockPalette.Kind kind = BlockChunks.layeredKindAt(grid, tx, ty, z);
        return kind == io.github.jvmdc.world.BlockPalette.Kind.WALL
                || kind == io.github.jvmdc.world.BlockPalette.Kind.ROCK;
    }

    /** Moves a body out of solid geometry along the shortest tested offset. */
    public static void depenetrate(TileGrid grid, PropTransform t, float radius,
            io.github.jvmdc.nav.TilePathfinder.DoorAccess doors) {
        if (!hitsSolid(grid, t.x, t.z, radius, doors)) {
            return;
        }
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int step = 2; step <= 40; step += 2) {
            for (int[] dir : dirs) {
                float nx = t.x + dir[0] * step;
                float nz = t.z + dir[1] * step;
                if (!hitsSolid(grid, nx, nz, radius, doors)) {
                    t.x = nx;
                    t.z = nz;
                    syncTile(t);
                    return;
                }
            }
        }
        syncTile(t);
    }

    private static void syncTile(PropTransform t) {
        t.tileX = Math.floorDiv((int) Math.floor(t.x), BlockChunks.VOXELS_PER_TILE);
        t.tileY = Math.floorDiv((int) Math.floor(-t.z), BlockChunks.VOXELS_PER_TILE);
    }
}
