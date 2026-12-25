package io.github.jvmdc.monster;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import io.github.jvmdc.nav.Connectivity;
import io.github.jvmdc.nav.GridSight;
import io.github.jvmdc.nav.TilePathfinder;
import io.github.jvmdc.prop.Door;
import io.github.jvmdc.prop.DoorLogic;
import io.github.jvmdc.prop.DoorState;
import io.github.jvmdc.prop.PropCollider;
import io.github.jvmdc.prop.PropTransform;
import io.github.jvmdc.run.PlayerState;
import io.github.jvmdc.world.BlockChunks;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Monster behaviour tick: perception, chase/attack/return states, budgeted
 * repathing, and separation. Runs headless against the tile grid; the caller
 * supplies the focus (player) position and a door-access rule.
 */
public final class MonsterBrain {
    public static final int MAX_PATHS_PER_TICK = 40;
    public static final float TICK_RADIUS_VOXELS = 20 * BlockChunks.VOXELS_PER_TILE;
    public static final float SIGHT_TILES = 12f;
    public static final float FORGET_SECONDS = 6f;
    public static final float REPATH_SECONDS = 1f;
    public static final float ATTACK_COOLDOWN_SECONDS = 1.2f;
    public static final float ATTACK_RANGE_VOXELS = 40f;
    public static final int MAX_EXPANSIONS = 2000;

    private static final ComponentMapper<MonsterBody> BODY = ComponentMapper.getFor(MonsterBody.class);
    private static final ComponentMapper<PropTransform> TRANSFORM = ComponentMapper.getFor(PropTransform.class);
    private static final ComponentMapper<MonsterAi> AI = ComponentMapper.getFor(MonsterAi.class);
    private static final ComponentMapper<MonsterHealth> HEALTH = ComponentMapper.getFor(MonsterHealth.class);
    private static final ComponentMapper<PropCollider> COLLIDER = ComponentMapper.getFor(PropCollider.class);

    private MonsterBrain() {
    }

    /** Formation offsets by increasing Chebyshev ring, slot 0 at the centre. */
    static final List<int[]> RING_OFFSETS = buildRingOffsets();

    private static List<int[]> buildRingOffsets() {
        List<int[]> offsets = new ArrayList<>();
        offsets.add(new int[] {0, 0});
        for (int r = 1; r <= 3; r++) {
            for (int dx = -r; dx <= r; dx++) {
                offsets.add(new int[] {dx, -r});
            }
            for (int dx = r; dx >= -r; dx--) {
                offsets.add(new int[] {dx, r});
            }
            for (int dy = -r + 1; dy <= r - 1; dy++) {
                offsets.add(new int[] {r, dy});
                offsets.add(new int[] {-r, dy});
            }
        }
        return offsets;
    }

    static int[] ringOffset(int slot) {
        return RING_OFFSETS.get(Math.floorMod(slot, RING_OFFSETS.size()));
    }

    /**
     * Flock adjustment: the anchor shifted by the monster's ring offset when
     * that tile is passable, else the anchor itself. Chase anchors flock for
     * every kind (a mixed pack still piles on one tile otherwise); patrol and
     * home anchors flock only for pack kinds.
     */
    static int[] adjustedTarget(Ctx ctx, MonsterTable.Kind kind, int slot, int anchorX, int anchorY,
            boolean flock) {
        if (!flock) {
            return new int[] {anchorX, anchorY};
        }
        int[] offset = ringOffset(slot);
        int tx = anchorX + offset[0];
        int ty = anchorY + offset[1];
        if (ctx.grid.inBounds(tx, ty) && rulesFor(ctx, kind).passable(tx, ty)) {
            return new int[] {tx, ty};
        }
        return new int[] {anchorX, anchorY};
    }

    /** Everything a tick needs: the floor, the table, the player, and door access. */
    public static final class Ctx {
        public final TileGrid grid;
        public final MonsterTable table;
        public final PlayerState player;
        public final float playerX;
        public final float playerY;
        public final float playerZ;
        /** Pathing access: plain closed doors may be planned through. */
        public final TilePathfinder.DoorAccess doors;
        /** Body/sight access: only open doors let a body or a gaze through. Null falls back to {@link #doors}. */
        public final TilePathfinder.DoorAccess bodyDoors;

        public Ctx(TileGrid grid, MonsterTable table, PlayerState player,
                float playerX, float playerY, float playerZ, TilePathfinder.DoorAccess doors) {
            this(grid, table, player, playerX, playerY, playerZ, doors, null);
        }

        public Ctx(TileGrid grid, MonsterTable table, PlayerState player,
                float playerX, float playerY, float playerZ,
                TilePathfinder.DoorAccess doors, TilePathfinder.DoorAccess bodyDoors) {
            this.grid = grid;
            this.table = table;
            this.player = player;
            this.playerX = playerX;
            this.playerY = playerY;
            this.playerZ = playerZ;
            this.doors = doors;
            this.bodyDoors = bodyDoors;
        }

        public TilePathfinder.DoorAccess effectiveBodyDoors() {
            return bodyDoors != null ? bodyDoors : doors;
        }
    }

    /** Ticks every monster once. Returns the damage dealt to the player this tick. */
    public static int tick(Engine engine, Ctx ctx, float dt) {
        if (engine == null || ctx == null || ctx.grid == null || dt <= 0f) {
            return 0;
        }
        int playerTileX = Math.floorDiv((int) Math.floor(ctx.playerX), BlockChunks.VOXELS_PER_TILE);
        int playerTileY = Math.floorDiv((int) Math.floor(-ctx.playerZ), BlockChunks.VOXELS_PER_TILE);
        ImmutableArray<Entity> entities = engine.getEntitiesFor(
                Family.all(MonsterBody.class, PropTransform.class, MonsterAi.class, MonsterHealth.class).get());
        int budget = MAX_PATHS_PER_TICK;
        int damageDealt = 0;
        Map<String, int[]> zonesByRules = new HashMap<>();
        List<PropTransform> activeBodies = new ArrayList<>();
        List<Float> radii = new ArrayList<>();
        List<Entity> all = new ArrayList<>();
        for (Entity entity : entities) {
            all.add(entity);
        }
        assignClumpSpreads(engine, ctx, all);
        for (Entity entity : all) {
            MonsterBody body = BODY.get(entity);
            PropTransform t = TRANSFORM.get(entity);
            MonsterAi ai = AI.get(entity);
            MonsterHealth health = HEALTH.get(entity);
            if (!ai.homeSet) {
                ai.homeTileX = t.tileX;
                ai.homeTileY = t.tileY;
                ai.homeSet = true;
            }
            if (health.hp <= 0) {
                ai.state = MonsterAi.State.DEAD;
                ai.active = false;
                continue;
            }
            float distVox = (float) Math.hypot(ctx.playerX - t.x, ctx.playerZ - t.z);
            ai.active = ai.boss || distVox <= TICK_RADIUS_VOXELS;
            if (!ai.active) {
                continue;
            }
            activeBodies.add(t);
            PropCollider collider = COLLIDER.has(entity) ? COLLIDER.get(entity) : null;
            radii.add(collider != null ? collider.halfX : BlockChunks.VOXELS_PER_TILE * 0.25f);
            MonsterTable.Kind kind = ctx.table != null ? ctx.table.kind(body.id) : null;
            float speed = kind != null ? MonsterMover.voxPerSecond(kind.speed) : 44f;
            float radius = radii.get(radii.size() - 1);

            double mx = t.x / BlockChunks.VOXELS_PER_TILE;
            double my = -t.z / BlockChunks.VOXELS_PER_TILE;
            double px = ctx.playerX / BlockChunks.VOXELS_PER_TILE;
            double py = -ctx.playerZ / BlockChunks.VOXELS_PER_TILE;
            double distTiles = Math.hypot(px - mx, py - my);
            double sightTiles = kind != null ? kind.perceptionRadius : SIGHT_TILES;
            boolean sees = distTiles <= sightTiles
                    && GridSight.lineOfSight(ctx.grid, ctx.effectiveBodyDoors(), mx, my, px, py);
            boolean wasAlerted = ai.alerted;
            if (sees) {
                ai.alerted = true;
                ai.unseenSeconds = 0f;
                ai.lastSeenTileX = playerTileX;
                ai.lastSeenTileY = playerTileY;
                if (!wasAlerted && kind != null && kind.groupChase) {
                    shareSighting(all, body.id, playerTileX, playerTileY);
                }
            } else if (ai.alerted) {
                ai.unseenSeconds += dt;
                if (ai.unseenSeconds > FORGET_SECONDS) {
                    ai.alerted = false;
                    ai.state = MonsterAi.State.RETURN;
                    ai.clearPath();
                }
            }

            if (ai.spreadCooldownSeconds > 0f) {
                ai.spreadCooldownSeconds -= dt;
            }
            boolean locomoting = ai.state == MonsterAi.State.CHASE || ai.state == MonsterAi.State.PATROL
                    || ai.state == MonsterAi.State.RETURN || ai.state == MonsterAi.State.BACK;
            if (locomoting) {
                if (Math.hypot(t.x - ai.stuckX, t.z - ai.stuckZ) > 3f) {
                    ai.stuckX = t.x;
                    ai.stuckZ = t.z;
                    ai.stuckSeconds = 0f;
                } else {
                    ai.stuckSeconds += dt;
                    if (ai.stuckSeconds > 1.5f && ai.sidestepSeconds <= 0f) {
                        triggerSidestep(ctx, ai, t, radius);
                        ai.stuckSeconds = 0f;
                        ai.stuckX = t.x;
                        ai.stuckZ = t.z;
                    }
                }
            }

            switch (ai.state) {
                case DEAD -> {
                    // handled above
                }
                case IDLE, PATROL -> {
                    ai.idleSeconds += dt;
                    if (ai.alerted) {
                        ai.state = MonsterAi.State.CHASE;
                        ai.clearPath();
                    } else if (kind != null && kind.roams) {
                        if (ai.path == null && ai.idleSeconds > 3f) {
                            int[] dirs = {0, 1, 0, -1, 1, 0, -1, 0};
                            TilePathfinder.Passability rules = rulesFor(ctx, kind);
                            for (int attempt = 0; attempt < 4 && ai.path == null; attempt++) {
                                int dir = Math.floorMod(ai.patrolStep + attempt + ai.formationSlot, 4) * 2;
                                // packs mill around home; loners patrol to distant, slot-spread coordinates
                                int dist = kind != null && kind.groupChase ? 1
                                        : 2 + Math.floorMod(ai.formationSlot + ai.patrolStep + attempt, 3);
                                int tx = ai.homeTileX + dirs[dir] * dist;
                                int ty = ai.homeTileY + dirs[dir + 1] * dist;
                                ai.patrolStep++;
                                if (kind != null && kind.groupChase) {
                                    int[] adjusted = adjustedTarget(ctx, kind, ai.formationSlot, tx, ty, kind != null && kind.groupChase);
                                    tx = adjusted[0];
                                    ty = adjusted[1];
                                }
                                if (rules.passable(tx, ty) && budget > 0) {
                                    budget--;
                                    List<int[]> found = TilePathfinder.find(ctx.grid, rules,
                                            t.tileX, t.tileY, tx, ty, MAX_EXPANSIONS);
                                    if (!found.isEmpty()) {
                                        ai.path = found;
                                        ai.pathIndex = 0;
                                    }
                                }
                            }
                            ai.idleSeconds = 0f;
                        }
                        if (ai.path != null && !ai.path.isEmpty()) {
                            ai.state = MonsterAi.State.PATROL;
                            if (!sidestepping(ctx, ai, t, dt, speed, radius)
                                    && !spreading(ctx, ai, t, dt, speed, radius)
                                    && !followPath(engine, ctx, ai, t, speed, dt, radius)) {
                                ai.clearPath();
                                ai.state = MonsterAi.State.IDLE;
                                ai.idleSeconds = 0f;
                            }
                        }
                    }
                }
                case CHASE, ATTACK -> {
                    if (!ai.alerted) {
                        ai.state = MonsterAi.State.RETURN;
                        ai.clearPath();
                    } else if (distVox <= (kind != null ? kind.attackRangeVoxels : ATTACK_RANGE_VOXELS)) {
                        ai.state = MonsterAi.State.ATTACK;
                        t.yaw = MonsterMover.turnToward(t.yaw, ctx.playerX - t.x, ctx.playerZ - t.z, dt, speed);
                        ai.attackCooldownSeconds -= dt;
                        if (ai.attackCooldownSeconds <= 0f && ctx.player != null) {
                            damageDealt += ctx.player.hurt(kind != null ? kind.damage : 1);
                            ai.attackCooldownSeconds = kind != null
                                    ? kind.attackCooldownSeconds : ATTACK_COOLDOWN_SECONDS;
                        }
                        if (distVox < 24f && ai.attackCooldownSeconds > 0.3f
                                && (kind == null || !kind.flyer)) {
                            ai.state = MonsterAi.State.BACK;
                        }
                    } else {
                        ai.state = MonsterAi.State.CHASE;
                        ai.repathSeconds -= dt;
                        if (ai.path == null || ai.repathSeconds <= 0f) {
                            int anchorX = sees ? playerTileX : ai.lastSeenTileX;
                            int anchorY = sees ? playerTileY : ai.lastSeenTileY;
                            int[] adjusted = adjustedTarget(ctx, kind, ai.formationSlot, anchorX, anchorY, true);
                            int tx = adjusted[0];
                            int ty = adjusted[1];
                            int[] zones = zonesFor(ctx, kind, zonesByRules);
                            boolean embedded = ctx.grid.inBounds(t.tileX, t.tileY)
                                    && zones[ctx.grid.index(t.tileX, t.tileY)] < 0;
                            if (!embedded && !Connectivity.sameZone(zones, ctx.grid, t.tileX, t.tileY, tx, ty)) {
                                ai.path = List.of();
                                ai.pathIndex = 0;
                                ai.repathSeconds = REPATH_SECONDS;
                            } else if (budget > 0) {
                                budget--;
                                ai.repathSeconds = REPATH_SECONDS;
                                ai.path = TilePathfinder.find(ctx.grid, rulesFor(ctx, kind),
                                        t.tileX, t.tileY, tx, ty, MAX_EXPANSIONS);
                                ai.pathIndex = 0;
                            }
                        }
                        if (!sidestepping(ctx, ai, t, dt, speed, radius)
                                && !spreading(ctx, ai, t, dt, speed, radius)
                                && !followPath(engine, ctx, ai, t, speed, dt, radius)) {
                            if (sees) {
                                MonsterMover.moveToward(ctx.grid, t, ctx.playerX, ctx.playerZ, speed, dt, radius,
                                        ctx.effectiveBodyDoors());
                            }
                        }
                    }
                }
                case BACK -> {
                    if (!ai.alerted) {
                        ai.state = MonsterAi.State.RETURN;
                        ai.clearPath();
                    } else if (distVox >= 50f) {
                        ai.state = MonsterAi.State.CHASE;
                        ai.clearPath();
                    } else if (sidestepping(ctx, ai, t, dt, speed, radius)) {
                        // sidestep/back-up manoeuvre in progress
                    } else if (distVox > 0.001f) {
                        float awayX = t.x + (t.x - ctx.playerX) / distVox * 66f;
                        float awayZ = t.z + (t.z - ctx.playerZ) / distVox * 66f;
                        MonsterMover.moveToward(ctx.grid, t, awayX, awayZ, speed * 0.7f, dt, radius,
                                ctx.effectiveBodyDoors());
                        // stepping back still faces the player
                        t.yaw = MonsterMover.turnToward(t.yaw, ctx.playerX - t.x, ctx.playerZ - t.z, dt, speed);
                    }
                }
                case RETURN -> {
                    if (ai.alerted) {
                        ai.state = MonsterAi.State.CHASE;
                        ai.clearPath();
                    } else if (ai.path == null) {
                        int[] zones = zonesFor(ctx, kind, zonesByRules);
                        int[] homeTarget = adjustedTarget(ctx, kind, ai.formationSlot,
                                ai.homeTileX, ai.homeTileY, kind != null && kind.groupChase);
                        boolean embedded = ctx.grid.inBounds(t.tileX, t.tileY)
                                && zones[ctx.grid.index(t.tileX, t.tileY)] < 0;
                        if (!embedded && !Connectivity.sameZone(zones, ctx.grid, t.tileX, t.tileY,
                                homeTarget[0], homeTarget[1])) {
                            ai.state = MonsterAi.State.IDLE;
                            ai.idleSeconds = 0f;
                        } else if (budget > 0) {
                            budget--;
                            int[] home = adjustedTarget(ctx, kind, ai.formationSlot,
                                    ai.homeTileX, ai.homeTileY, kind != null && kind.groupChase);
                            ai.path = TilePathfinder.find(ctx.grid, rulesFor(ctx, kind),
                                    t.tileX, t.tileY, home[0], home[1], MAX_EXPANSIONS);
                            ai.pathIndex = 0;
                        }
                    } else if (!sidestepping(ctx, ai, t, dt, speed, radius)
                            && !spreading(ctx, ai, t, dt, speed, radius)
                            && !followPath(engine, ctx, ai, t, speed, dt, radius)) {
                        ai.state = MonsterAi.State.IDLE;
                        ai.clearPath();
                        ai.idleSeconds = 0f;
                    }
                }
            }
        }
        if (activeBodies.size() > 1) {
            float[] arr = new float[radii.size()];
            for (int i = 0; i < arr.length; i++) {
                arr[i] = radii.get(i);
            }
            MonsterMover.separate(ctx.grid, activeBodies, arr, ctx.effectiveBodyDoors());
            for (int i = 0; i < activeBodies.size(); i++) {
                MonsterMover.depenetrate(ctx.grid, activeBodies.get(i), radii.get(i),
                        ctx.effectiveBodyDoors());
            }
        }
        return damageDealt;
    }

    /**
     * Door access for monsters: plain and open doors can be entered; locked and
     * hidden doors stay shut (monsters carry no keys in this build).
     */
    public static TilePathfinder.DoorAccess doorAccess(Engine engine) {
        Map<Long, DoorState> states = doorStates(engine);
        return (x, y) -> {
            DoorState state = states.get(((long) x << 32) | (y & 0xffffffffL));
            return state == null || state == DoorState.OPEN || state == DoorState.BROKEN
                    || state == DoorState.CLOSED;
        };
    }

    /** Body/sight access: a closed door blocks bodies and gazes until opened. */
    public static TilePathfinder.DoorAccess bodyDoorAccess(Engine engine) {
        Map<Long, DoorState> states = doorStates(engine);
        return (x, y) -> {
            DoorState state = states.get(((long) x << 32) | (y & 0xffffffffL));
            return state == null || state == DoorState.OPEN || state == DoorState.BROKEN;
        };
    }

    private static Map<Long, DoorState> doorStates(Engine engine) {
        Map<Long, DoorState> states = new HashMap<>();
        if (engine != null) {
            ComponentMapper<Door> doors = ComponentMapper.getFor(Door.class);
            ImmutableArray<Entity> entities = engine.getEntitiesFor(Family.all(Door.class).get());
            for (Entity entity : entities) {
                Door door = doors.get(entity);
                long key = ((long) door.tileX << 32) | (door.tileY & 0xffffffffL);
                states.put(key, door.state);
            }
        }
        return states;
    }

    private static int[] zonesFor(Ctx ctx, MonsterTable.Kind kind, Map<String, int[]> cache) {
        String key = (kind != null && kind.flyer ? "f" : "g")
                + (kind != null && kind.lavaPassable ? "l" : "")
                + (kind != null && kind.waterPassable ? "w" : "");
        return cache.computeIfAbsent(key, ignored -> Connectivity.zones(ctx.grid, rulesFor(ctx, kind)));
    }

    /** Pack kin that have not spotted the player yet inherit this sighting. */
    private static void shareSighting(List<Entity> all, String kindId, int playerTileX, int playerTileY) {
        for (Entity other : all) {
            MonsterBody otherBody = BODY.get(other);
            MonsterAi otherAi = AI.get(other);
            MonsterHealth otherHealth = HEALTH.get(other);
            if (otherBody == null || otherAi == null || !kindId.equals(otherBody.id)
                    || otherAi.alerted || (otherHealth != null && otherHealth.hp <= 0)) {
                continue;
            }
            otherAi.alerted = true;
            otherAi.lastSeenTileX = playerTileX;
            otherAi.lastSeenTileY = playerTileY;
            otherAi.state = MonsterAi.State.CHASE;
            otherAi.clearPath();
        }
    }

    private static TilePathfinder.Passability rulesFor(Ctx ctx, MonsterTable.Kind kind) {
        if (kind != null && kind.flyer) {
            return TilePathfinder.flyer(ctx.grid);
        }
        return TilePathfinder.grounded(ctx.grid, ctx.doors,
                kind != null && kind.lavaPassable, kind != null && kind.waterPassable);
    }

    /** Executes a pending sidestep/back-up. Returns true when it consumed this tick's movement. */
    private static boolean sidestepping(Ctx ctx, MonsterAi ai, PropTransform t,
            float dt, float speed, float radius) {
        if (ai.sidestepSeconds <= 0f) {
            return false;
        }
        ai.sidestepSeconds -= dt;
        MonsterMover.moveToward(ctx.grid, t, ai.sidestepX, ai.sidestepZ, speed, dt, radius,
                ctx.effectiveBodyDoors());
        return true;
    }

    /** Picks a free sideways (or, failing that, backward) target and drops the current path. */
    private static void triggerSidestep(Ctx ctx, MonsterAi ai, PropTransform t, float radius) {
        double rad = Math.toRadians(t.yaw);
        float fx = (float) -Math.sin(rad);
        float fz = (float) -Math.cos(rad);
        float side = (ai.patrolStep++ % 2 == 0) ? 1f : -1f;
        float[][] candidates = {
            {t.x + fz * side * 33f, t.z - fx * side * 33f},
            {t.x - fz * side * 33f, t.z + fx * side * 33f},
            {t.x - fx * 33f, t.z - fz * 33f},
        };
        boolean chosen = false;
        for (float[] candidate : candidates) {
            if (!MonsterMover.hitsSolid(ctx.grid, candidate[0], candidate[1], radius * 0.5f,
                    ctx.effectiveBodyDoors())) {
                ai.sidestepX = candidate[0];
                ai.sidestepZ = candidate[1];
                chosen = true;
                break;
            }
        }
        if (!chosen) {
            ai.sidestepX = candidates[2][0];
            ai.sidestepZ = candidates[2][1];
        }
        ai.sidestepSeconds = 0.8f;
        ai.clearPath();
        ai.repathSeconds = 0f;
    }

    /** Executes a pending clump-spread. Returns true when it consumed this tick's movement. */
    private static boolean spreading(Ctx ctx, MonsterAi ai, PropTransform t,
            float dt, float speed, float radius) {
        if (ai.spreadSeconds <= 0f) {
            return false;
        }
        ai.spreadSeconds -= dt;
        if (ai.spreadSeconds <= 0f) {
            ai.spreadCooldownSeconds = 2.5f;
        }
        MonsterMover.moveToward(ctx.grid, t, ai.spreadX, ai.spreadZ, speed, dt, radius,
                ctx.effectiveBodyDoors());
        return true;
    }

    /**
     * Clump detection: connected groups of 3+ locomoting monsters bunched well
     * inside touching distance each get a radial spread target from the group
     * centroid, so crowd funnels (doorways, shared anchors) dissipate instead
     * of deadlocking against separation.
     */
    private static void assignClumpSpreads(Engine engine, Ctx ctx, List<Entity> all) {
        int n = all.size();
        if (n < 3) {
            return;
        }
        PropTransform[] transforms = new PropTransform[n];
        MonsterAi[] ais = new MonsterAi[n];
        float[] radii = new float[n];
        boolean[] locomoting = new boolean[n];
        for (int i = 0; i < n; i++) {
            Entity entity = all.get(i);
            transforms[i] = TRANSFORM.get(entity);
            ais[i] = AI.get(entity);
            MonsterHealth health = HEALTH.get(entity);
            PropCollider collider = COLLIDER.has(entity) ? COLLIDER.get(entity) : null;
            radii[i] = collider != null ? collider.halfX : BlockChunks.VOXELS_PER_TILE * 0.25f;
            locomoting[i] = ais[i] != null && health != null && health.hp > 0
                    && (ais[i].state == MonsterAi.State.CHASE || ais[i].state == MonsterAi.State.PATROL
                    || ais[i].state == MonsterAi.State.RETURN);
        }
        boolean[] seen = new boolean[n];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            if (seen[i] || transforms[i] == null) {
                continue;
            }
            List<Integer> members = new ArrayList<>();
            queue.clear();
            queue.add(i);
            seen[i] = true;
            while (!queue.isEmpty()) {
                int current = queue.poll();
                members.add(current);
                for (int j = 0; j < n; j++) {
                    if (seen[j] || transforms[j] == null) {
                        continue;
                    }
                    float dx = transforms[j].x - transforms[current].x;
                    float dz = transforms[j].z - transforms[current].z;
                    float limit = (radii[current] + radii[j]) * 1.35f;
                    if (dx * dx + dz * dz < limit * limit) {
                        seen[j] = true;
                        queue.add(j);
                    }
                }
            }
            long moving = members.stream().filter(m -> locomoting[m]).count();
            if (moving < 3) {
                continue;
            }
            float centroidX = 0f;
            float centroidZ = 0f;
            for (int member : members) {
                centroidX += transforms[member].x;
                centroidZ += transforms[member].z;
            }
            centroidX /= members.size();
            centroidZ /= members.size();
            for (int member : members) {
                MonsterAi ai = ais[member];
                if (!locomoting[member] || ai.spreadCooldownSeconds > 0f || ai.spreadSeconds > 0f) {
                    continue;
                }
                triggerSpread(ctx, ai, BODY.get(all.get(member)), transforms[member], radii[member],
                        centroidX, centroidZ);
            }
        }
    }

    private static void triggerSpread(Ctx ctx, MonsterAi ai, MonsterBody body, PropTransform t,
            float radius, float centroidX, float centroidZ) {
        MonsterTable.Kind kind = ctx.table != null && body != null ? ctx.table.kind(body.id) : null;
        float dx = t.x - centroidX;
        float dz = t.z - centroidZ;
        float dist = (float) Math.hypot(dx, dz);
        if (dist < 0.01f) {
            double angle = ai.formationSlot * 2.399963;
            dx = (float) Math.cos(angle);
            dz = (float) Math.sin(angle);
            dist = 1f;
        }
        float ux = dx / dist;
        float uz = dz / dist;
        float reach = Math.max(dist * 1.9f, radius * 4.4f);
        TilePathfinder.Passability rules = rulesFor(ctx, kind);
        for (int attempt = 0; attempt < 8; attempt++) {
            double rot = Math.toRadians(attempt * 45.0);
            float cos = (float) Math.cos(rot);
            float sin = (float) Math.sin(rot);
            float tx = centroidX + (ux * cos - uz * sin) * reach;
            float tz = centroidZ + (ux * sin + uz * cos) * reach;
            int tileX = Math.floorDiv((int) Math.floor(tx), BlockChunks.VOXELS_PER_TILE);
            int tileY = Math.floorDiv((int) Math.floor(-tz), BlockChunks.VOXELS_PER_TILE);
            if (ctx.grid.inBounds(tileX, tileY) && rules.passable(tileX, tileY)
                    && !MonsterMover.hitsSolid(ctx.grid, tx, tz, radius * 0.5f, ctx.effectiveBodyDoors())) {
                ai.spreadX = tx;
                ai.spreadZ = tz;
                ai.spreadSeconds = 1.1f;
                ai.clearPath();
                ai.repathSeconds = 0f;
                return;
            }
        }
    }

    /** Moves along the planned path. Returns false when the path is exhausted or absent. */
    private static boolean followPath(Engine engine, Ctx ctx, MonsterAi ai, PropTransform t,
            float speed, float dt, float radius) {
        if (ai.path == null || ai.pathIndex >= ai.path.size()) {
            return false;
        }
        int[] tile = ai.path.get(ai.pathIndex);
        openPlainDoorAt(engine, tile[0], tile[1]);
        float wx = tile[0] * BlockChunks.VOXELS_PER_TILE + BlockChunks.VOXELS_PER_TILE * 0.5f;
        float wz = -(tile[1] * BlockChunks.VOXELS_PER_TILE + BlockChunks.VOXELS_PER_TILE * 0.5f);
        MonsterMover.moveToward(ctx.grid, t, wx, wz, speed, dt, radius, ctx.effectiveBodyDoors());
        float arrive = Math.max(12f, radius * 1.5f);
        if (Math.hypot(wx - t.x, wz - t.z) < arrive) {
            ai.pathIndex++;
        }
        return true;
    }

    /** A monster reaching a plain closed door on its path pushes it open. */
    private static void openPlainDoorAt(Engine engine, int tileX, int tileY) {
        if (engine == null) {
            return;
        }
        ComponentMapper<Door> doorMapper = ComponentMapper.getFor(Door.class);
        ImmutableArray<Entity> doors = engine.getEntitiesFor(Family.all(Door.class).get());
        for (Entity entity : doors) {
            Door door = doorMapper.get(entity);
            if (door.tileX == tileX && door.tileY == tileY && door.state == DoorState.CLOSED
                    && door.signalId.isEmpty() && DoorLogic.interact(door, null)) {
                PropCollider collider = entity.getComponent(PropCollider.class);
                if (collider != null) {
                    DoorLogic.syncCollider(door, collider);
                }
            }
        }
    }
}
