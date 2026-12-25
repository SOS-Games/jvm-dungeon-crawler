package io.github.jvmdc.monster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import io.github.jvmdc.prop.PropCollider;
import io.github.jvmdc.prop.PropTransform;
import io.github.jvmdc.run.PlayerState;
import io.github.jvmdc.world.BlockChunks;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import org.junit.jupiter.api.Test;

class MonsterBrainTest {
    private static final float DT = 0.05f;

    @Test
    void chasesDownCorridorAndBites() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(12);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 1, 1);
        PropTransform t = transformOf(monster);
        PlayerState player = new PlayerState();
        float px = tileCenterX(8);
        float pz = tileCenterZ(1);
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, player, px, BlockChunks.FLOOR, pz, null);
        for (int tick = 0; tick < 900 && player.hp == player.maxHp; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
        }
        assertTrue(t.tileX >= 6, "monster stalled at tile " + t.tileX);
        assertTrue(player.hp < player.maxHp, "monster never reached the player");
        assertEquals(MonsterAi.State.ATTACK, aiOf(monster).state);
    }

    @Test
    void inactiveMonsterDoesNotMove() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(30);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 1, 1);
        PropTransform t = transformOf(monster);
        float startX = t.x;
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(28), BlockChunks.FLOOR, tileCenterZ(1), null);
        for (int tick = 0; tick < 120; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
        }
        assertEquals(startX, t.x, 0.001f);
        assertEquals(MonsterAi.State.IDLE, aiOf(monster).state);
    }

    @Test
    void wallBlocksSightAndAlert() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(12);
        grid.set(5, 1, Tile.WALL);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 1, 1);
        PropTransform t = transformOf(monster);
        float startX = t.x;
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(8), BlockChunks.FLOOR, tileCenterZ(1), null);
        for (int tick = 0; tick < 120; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
        }
        assertEquals(startX, t.x, 0.001f);
        assertEquals(MonsterAi.State.IDLE, aiOf(monster).state);
    }

    @Test
    void deadMonsterNeitherMovesNorBites() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(12);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 1, 1);
        healthOf(monster).hp = 0;
        PropTransform t = transformOf(monster);
        float startX = t.x;
        PlayerState player = new PlayerState();
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, player,
                tileCenterX(2), BlockChunks.FLOOR, tileCenterZ(1), null);
        int dealt = 0;
        for (int tick = 0; tick < 120; tick++) {
            dealt += MonsterBrain.tick(engine, ctx, DT);
        }
        assertEquals(0, dealt);
        assertEquals(startX, t.x, 0.001f);
        assertEquals(MonsterAi.State.DEAD, aiOf(monster).state);
    }

    @Test
    void forgetsPlayerAndReturnsHome() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(30);
        grid.set(15, 0, Tile.WALL);
        grid.set(15, 1, Tile.WALL);
        grid.set(15, 2, Tile.WALL);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 3, 1);
        MonsterAi ai = aiOf(monster);
        PlayerState player = new PlayerState();
        MonsterBrain.Ctx near = new MonsterBrain.Ctx(grid, table, player,
                tileCenterX(6), BlockChunks.FLOOR, tileCenterZ(1), null);
        for (int tick = 0; tick < 60; tick++) {
            MonsterBrain.tick(engine, near, DT);
        }
        assertTrue(ai.state == MonsterAi.State.CHASE || ai.state == MonsterAi.State.ATTACK,
                "not hunting: " + ai.state);
        MonsterBrain.Ctx gone = new MonsterBrain.Ctx(grid, table, player,
                tileCenterX(20), BlockChunks.FLOOR, tileCenterZ(1), null);
        for (int tick = 0; tick < 600 && ai.state != MonsterAi.State.IDLE; tick++) {
            MonsterBrain.tick(engine, gone, DT);
        }
        assertEquals(MonsterAi.State.IDLE, ai.state);
        assertEquals(3, transformOf(monster).tileX);
    }

    @Test
    void lockedDoorBlocksChaseUntilAccessGranted() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(12);
        grid.set(5, 1, Tile.LOCKED_DOOR);

        Engine shutEngine = new Engine();
        Entity shutMonster = spawn(shutEngine, kind, 1, 1);
        PlayerState shutPlayer = new PlayerState();
        MonsterBrain.Ctx shutCtx = new MonsterBrain.Ctx(grid, table, shutPlayer,
                tileCenterX(8), BlockChunks.FLOOR, tileCenterZ(1), null);
        for (int tick = 0; tick < 300; tick++) {
            MonsterBrain.tick(shutEngine, shutCtx, DT);
        }
        assertTrue(transformOf(shutMonster).tileX < 5,
                "crossed locked door to tile " + transformOf(shutMonster).tileX);
        assertEquals(shutPlayer.maxHp, shutPlayer.hp);

        Engine openEngine = new Engine();
        Entity openMonster = spawn(openEngine, kind, 1, 1);
        PlayerState openPlayer = new PlayerState();
        MonsterBrain.Ctx openCtx = new MonsterBrain.Ctx(grid, table, openPlayer,
                tileCenterX(8), BlockChunks.FLOOR, tileCenterZ(1), (x, y) -> true);
        for (int tick = 0; tick < 900 && openPlayer.hp == openPlayer.maxHp; tick++) {
            MonsterBrain.tick(openEngine, openCtx, DT);
        }
        assertTrue(transformOf(openMonster).tileX >= 6,
                "never passed open door, stalled at " + transformOf(openMonster).tileX);
    }

    @Test
    void roamerPatrolsNearHomeAndBossTicksFromFar() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind rat = table.kind("rat");
        TileGrid grid = corridor(30);
        Engine engine = new Engine();
        Entity monster = spawn(engine, rat, 5, 1);
        PropTransform t = transformOf(monster);
        MonsterBrain.Ctx far = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(24), BlockChunks.FLOOR, tileCenterZ(1), null);
        boolean moved = false;
        for (int tick = 0; tick < 600; tick++) {
            MonsterBrain.tick(engine, far, DT);
            if (Math.abs(t.x - tileCenterX(5)) > 20f) {
                moved = true;
            }
        }
        assertTrue(moved, "roamer never left its tile");
        assertTrue(t.tileX >= 3 && t.tileX <= 7, "roamer strayed to " + t.tileX);

        Engine bossEngine = new Engine();
        Entity boss = spawn(bossEngine, table.kind("troll"), 2, 1);
        aiOf(boss).boss = true;
        MonsterBrain.Ctx bossCtx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(28), BlockChunks.FLOOR, tileCenterZ(1), null);
        MonsterBrain.tick(bossEngine, bossCtx, DT);
        assertTrue(aiOf(boss).active, "boss inactive at long range");
    }

    @Test
    void repathBudgetCapsPathsComputedPerTick() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = new TileGrid(80, 9);
        for (int y = 0; y < 9; y++) {
            for (int x = 0; x < 80; x++) {
                boolean border = x == 0 || y == 0 || x == 79 || y == 8;
                grid.set(x, y, border ? Tile.WALL : Tile.ROOM_FLOOR);
            }
        }
        Engine engine = new Engine();
        java.util.List<Entity> monsters = new java.util.ArrayList<>();
        for (int i = 0; i < 60; i++) {
            int tileX = 25 + (i % 20);
            int tileY = 2 + (i / 20);
            Entity monster = spawn(engine, kind, tileX, tileY);
            MonsterAi ai = aiOf(monster);
            ai.alerted = true;
            ai.state = MonsterAi.State.CHASE;
            ai.lastSeenTileX = 70;
            ai.lastSeenTileY = 4;
            monsters.add(monster);
        }
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(35), BlockChunks.FLOOR, tileCenterZ(4), null);
        MonsterBrain.tick(engine, ctx, DT);
        int planned = 0;
        for (Entity monster : monsters) {
            if (aiOf(monster).path != null && !aiOf(monster).path.isEmpty()) {
                planned++;
            }
        }
        assertEquals(MonsterBrain.MAX_PATHS_PER_TICK, planned);
    }

    @Test
    void monsterOpensPlainClosedDoorOnItsPath() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(12);
        grid.set(5, 1, Tile.DOOR);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 1, 1);
        Entity doorEntity = engine.createEntity();
        io.github.jvmdc.prop.Door door = new io.github.jvmdc.prop.Door();
        door.tileX = 5;
        door.tileY = 1;
        door.state = io.github.jvmdc.prop.DoorState.CLOSED;
        PropCollider doorCollider = new PropCollider();
        doorCollider.blocksMovement = true;
        doorEntity.add(door);
        doorEntity.add(doorCollider);
        engine.addEntity(doorEntity);
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(8), BlockChunks.FLOOR, tileCenterZ(1),
                MonsterBrain.doorAccess(engine), MonsterBrain.bodyDoorAccess(engine));
        for (int tick = 0; tick < 600 && transformOf(monster).tileX < 6; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
            // door access snapshots are rebuilt per tick in the app; rebuild here too
            ctx = new MonsterBrain.Ctx(grid, table, ctx.player,
                    tileCenterX(8), BlockChunks.FLOOR, tileCenterZ(1),
                    MonsterBrain.doorAccess(engine), MonsterBrain.bodyDoorAccess(engine));
        }
        assertEquals(io.github.jvmdc.prop.DoorState.OPEN, door.state);
        assertTrue(transformOf(monster).tileX >= 6,
                "never crossed doorway, stalled at " + transformOf(monster).tileX);
    }

    @Test
    void kindKnobsDefaultAndOverrideFromJson() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind wolf = table.kind("wolf");
        assertEquals(12.0, wolf.perceptionRadius, 0.001);
        assertEquals(49.5f, wolf.attackRangeVoxels, 0.001f);
        assertEquals(1.2f, wolf.attackCooldownSeconds, 0.001f);
        assertTrue(wolf.groupChase);
        assertEquals(66f, table.kind("troll").attackRangeVoxels, 0.001f);
        assertTrue(table.kind("bat").flyer);
        assertTrue(table.kind("bat").groupChase);
        assertTrue(table.kind("frog").waterPassable);
        assertTrue(table.kind("salamander").lavaPassable);
    }

    @Test
    void packKinInheritSighting() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind rat = table.kind("rat");
        TileGrid grid = corridor(30);
        grid.set(10, 1, Tile.WALL);
        Engine engine = new Engine();
        spawn(engine, rat, 5, 1);
        Entity hidden = spawn(engine, rat, 12, 1);
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(8), BlockChunks.FLOOR, tileCenterZ(1), null);
        MonsterBrain.tick(engine, ctx, DT);
        MonsterAi kin = aiOf(hidden);
        assertTrue(kin.alerted, "pack kin never inherited the sighting");
        assertEquals(8, kin.lastSeenTileX);
        assertEquals(1, kin.lastSeenTileY);
    }

    @Test
    void meleeMonsterStepsBackDuringCooldown() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.kind("wolf");
        TileGrid grid = corridor(12);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 5, 1);
        PropTransform t = transformOf(monster);
        PlayerState player = new PlayerState();
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, player,
                t.x + 16f, BlockChunks.FLOOR, t.z, null);
        boolean sawBack = false;
        for (int tick = 0; tick < 30; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
            if (aiOf(monster).state == MonsterAi.State.BACK) {
                sawBack = true;
            }
        }
        assertTrue(player.hp < player.maxHp, "adjacent monster never bit");
        assertTrue(sawBack, "monster never stepped back");
    }

    @Test
    void stuckMonsterSidestepsAndBacksUp() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.roll(new SeededRandom(7), 1);
        TileGrid grid = corridor(12);
        grid.set(5, 1, Tile.LOCKED_DOOR);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 1, 1);
        MonsterAi ai = aiOf(monster);
        ai.alerted = true;
        ai.state = MonsterAi.State.CHASE;
        ai.lastSeenTileX = 8;
        ai.lastSeenTileY = 1;
        PropTransform t = transformOf(monster);
        // pathing may plan through the locked door, bodies may not enter it
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(8), BlockChunks.FLOOR, tileCenterZ(1),
                (x, y) -> true, (x, y) -> false);
        float stallX = Float.NaN;
        boolean backedUp = false;
        boolean everCrossed = false;
        for (int tick = 0; tick < 900; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
            if (t.tileX >= 5) {
                everCrossed = true;
            }
            if (Float.isNaN(stallX) && t.tileX == 4) {
                stallX = t.x;
            }
            if (!Float.isNaN(stallX) && t.x < stallX - 8f) {
                backedUp = true;
            }
        }
        assertFalse(everCrossed, "monster crossed the locked door tile");
        assertTrue(backedUp, "stuck monster never backed away from the door");
    }

    @Test
    void ringOffsetsAreUniquePerSlot() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int slot = 0; slot < 25; slot++) {
            int[] offset = MonsterBrain.ringOffset(slot);
            assertTrue(seen.add(offset[0] + "," + offset[1]), "slot " + slot + " repeats " + offset[0] + "," + offset[1]);
        }
    }

    @Test
    void lonerRoamersPatrolToDistantCoordinates() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind batfox = table.kind("batfox");
        TileGrid grid = openRoom(30, 15);
        Engine engine = new Engine();
        Entity a = spawn(engine, batfox, 10, 7);
        aiOf(a).formationSlot = 0;
        Entity b = spawn(engine, batfox, 10, 7);
        aiOf(b).formationSlot = 1;
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(28), BlockChunks.FLOOR, tileCenterZ(7), null);
        PropTransform ta = transformOf(a);
        PropTransform tb = transformOf(b);
        float maxSeparation = 0f;
        for (int tick = 0; tick < 800; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
            maxSeparation = Math.max(maxSeparation,
                    (float) Math.hypot(ta.x - tb.x, ta.z - tb.z));
        }
        assertTrue(maxSeparation > 66f, "loners stayed clumped, max separation " + maxSeparation);
    }

    @Test
    void packChaseFlocksAroundAnchor() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind rat = table.kind("rat");
        TileGrid grid = openRoom(30, 15);
        for (int y = 0; y < 15; y++) {
            grid.set(20, y, Tile.WALL);
        }
        Engine engine = new Engine();
        Entity[] rats = new Entity[3];
        int[][] starts = {{5, 5}, {5, 6}, {6, 5}};
        for (int i = 0; i < 3; i++) {
            rats[i] = spawn(engine, rat, starts[i][0], starts[i][1]);
            MonsterAi ai = aiOf(rats[i]);
            ai.formationSlot = i;
            ai.alerted = true;
            ai.state = MonsterAi.State.CHASE;
            ai.lastSeenTileX = 15;
            ai.lastSeenTileY = 7;
        }
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(22), BlockChunks.FLOOR, tileCenterZ(7), null);
        float[] closest = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        for (int tick = 0; tick < 600; tick++) {
            // keep the hunt alive: unseen memory would otherwise expire at 6s
            for (Entity member : rats) {
                aiOf(member).unseenSeconds = 0f;
            }
            MonsterBrain.tick(engine, ctx, DT);
            for (int i = 0; i < 3; i++) {
                int[] offset = MonsterBrain.ringOffset(i);
                PropTransform t = transformOf(rats[i]);
                float dist = (float) Math.hypot(t.x - tileCenterX(15 + offset[0]),
                        t.z - tileCenterZ(7 + offset[1]));
                closest[i] = Math.min(closest[i], dist);
            }
        }
        for (int i = 0; i < 3; i++) {
            assertTrue(closest[i] < 20f, "rat " + i + " never reached its flock slot, closest " + closest[i]);
            PropTransform t = transformOf(rats[i]);
            for (int j = i + 1; j < 3; j++) {
                PropTransform other = transformOf(rats[j]);
                float apart = (float) Math.hypot(t.x - other.x, t.z - other.z);
                assertTrue(apart > 14f, "rats " + i + " and " + j + " clumped at " + apart + " vox");
            }
        }
    }

    @Test
    void embeddedMonsterPathsOutOfColumn() throws Exception {
        MonsterTable table = MonsterTable.load();
        MonsterTable.Kind kind = table.kind("wolf");
        TileGrid grid = openRoom(30, 15);
        grid.setLayer(io.github.sosgames.engine.procgen.dungeon.common.TileLayer.OBSTACLE, 8, 7, Tile.WALL.code);
        Engine engine = new Engine();
        Entity monster = spawn(engine, kind, 8, 7);
        PropTransform t = transformOf(monster);
        assertTrue(MonsterMover.hitsSolid(grid, t.x, t.z, 8.25f), "setup: spawn inside pillar");
        MonsterAi ai = aiOf(monster);
        ai.alerted = true;
        ai.state = MonsterAi.State.CHASE;
        ai.lastSeenTileX = 20;
        ai.lastSeenTileY = 7;
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(20), BlockChunks.FLOOR, tileCenterZ(7), null);
        int maxTileX = 8;
        for (int tick = 0; tick < 500; tick++) {
            MonsterBrain.tick(engine, ctx, DT);
            maxTileX = Math.max(maxTileX, t.tileX);
        }
        assertTrue(maxTileX >= 12, "embedded monster never escaped east, max tileX=" + maxTileX);
        assertFalse(MonsterMover.hitsSolid(grid, t.x, t.z, 8.25f), "still embedded at end");
    }

    @Test
    void mixedKindChaseFlocksAroundAnchor() throws Exception {
        MonsterTable table = MonsterTable.load();
        TileGrid grid = openRoom(30, 15);
        for (int y = 0; y < 15; y++) {
            grid.set(20, y, Tile.WALL);
        }
        Engine engine = new Engine();
        Entity[] monsters = new Entity[3];
        String[] kinds = {"boar", "cavespider", "frog"};
        int[][] starts = {{5, 5}, {5, 6}, {6, 5}};
        for (int i = 0; i < 3; i++) {
            monsters[i] = spawn(engine, table.kind(kinds[i]), starts[i][0], starts[i][1]);
            MonsterAi ai = aiOf(monsters[i]);
            ai.formationSlot = i;
            ai.alerted = true;
            ai.state = MonsterAi.State.CHASE;
            ai.lastSeenTileX = 15;
            ai.lastSeenTileY = 7;
        }
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(22), BlockChunks.FLOOR, tileCenterZ(7), null);
        float[] closest = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        for (int tick = 0; tick < 600; tick++) {
            for (Entity member : monsters) {
                aiOf(member).unseenSeconds = 0f;
            }
            MonsterBrain.tick(engine, ctx, DT);
            for (int i = 0; i < 3; i++) {
                int[] offset = MonsterBrain.ringOffset(i);
                PropTransform t = transformOf(monsters[i]);
                float dist = (float) Math.hypot(t.x - tileCenterX(15 + offset[0]),
                        t.z - tileCenterZ(7 + offset[1]));
                closest[i] = Math.min(closest[i], dist);
            }
        }
        for (int i = 0; i < 3; i++) {
            assertTrue(closest[i] < 24f, kinds[i] + " never reached its chase slot, closest " + closest[i]);
        }
    }

    @Test
    void clumpSpreadDissolvesCluster() throws Exception {
        MonsterTable table = MonsterTable.load();
        TileGrid grid = openRoom(30, 15);
        Engine engine = new Engine();
        Entity[] monsters = new Entity[4];
        for (int i = 0; i < 4; i++) {
            monsters[i] = spawn(engine, table.kind("boar"), 10, 7);
            PropTransform t = transformOf(monsters[i]);
            t.x += i * 3f;
            t.z += (i % 2) * 3f;
            MonsterAi ai = aiOf(monsters[i]);
            ai.formationSlot = i;
            ai.alerted = true;
            ai.state = MonsterAi.State.CHASE;
            ai.lastSeenTileX = 25;
            ai.lastSeenTileY = 7;
        }
        MonsterBrain.Ctx ctx = new MonsterBrain.Ctx(grid, table, new PlayerState(),
                tileCenterX(28), BlockChunks.FLOOR, tileCenterZ(7), null);
        float maxPairwise = 0f;
        boolean everSpread = false;
        for (int tick = 0; tick < 400; tick++) {
            for (Entity member : monsters) {
                aiOf(member).unseenSeconds = 0f;
            }
            MonsterBrain.tick(engine, ctx, DT);
            for (int i = 0; i < 4; i++) {
                if (aiOf(monsters[i]).spreadSeconds > 0f) {
                    everSpread = true;
                }
                for (int j = i + 1; j < 4; j++) {
                    PropTransform a = transformOf(monsters[i]);
                    PropTransform b = transformOf(monsters[j]);
                    maxPairwise = Math.max(maxPairwise, (float) Math.hypot(a.x - b.x, a.z - b.z));
                }
            }
        }
        assertTrue(everSpread, "clump spread never triggered");
        assertTrue(maxPairwise > 44f, "cluster never spread past " + maxPairwise + " vox");
    }

    private static TileGrid openRoom(int w, int h) {
        TileGrid grid = new TileGrid(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean border = x == 0 || y == 0 || x == w - 1 || y == h - 1;
                grid.set(x, y, border ? Tile.WALL : Tile.ROOM_FLOOR);
            }
        }
        return grid;
    }

    private static Entity spawn(Engine engine, MonsterTable.Kind kind, int tileX, int tileY) {
        Entity entity = engine.createEntity();
        PropTransform t = new PropTransform();
        t.x = tileCenterX(tileX);
        t.z = tileCenterZ(tileY);
        t.y = BlockChunks.FLOOR;
        t.tileX = tileX;
        t.tileY = tileY;
        MonsterBody body = new MonsterBody();
        body.id = kind.id;
        MonsterHealth health = new MonsterHealth();
        health.maxHp = kind.hp;
        health.hp = kind.hp;
        PropCollider collider = new PropCollider();
        collider.halfX = BlockChunks.VOXELS_PER_TILE * 0.25f;
        entity.add(t);
        entity.add(body);
        entity.add(health);
        entity.add(collider);
        entity.add(new MonsterAi());
        engine.addEntity(entity);
        return entity;
    }

    private static PropTransform transformOf(Entity e) {
        return e.getComponent(PropTransform.class);
    }

    private static MonsterAi aiOf(Entity e) {
        return e.getComponent(MonsterAi.class);
    }

    private static MonsterHealth healthOf(Entity e) {
        return e.getComponent(MonsterHealth.class);
    }

    private static float tileCenterX(int tile) {
        return tile * BlockChunks.VOXELS_PER_TILE + BlockChunks.VOXELS_PER_TILE * 0.5f;
    }

    private static float tileCenterZ(int tile) {
        return -(tile * BlockChunks.VOXELS_PER_TILE + BlockChunks.VOXELS_PER_TILE * 0.5f);
    }

    private static TileGrid corridor(int width) {
        TileGrid grid = new TileGrid(width, 3);
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < width; x++) {
                grid.set(x, y, y == 1 ? Tile.ROOM_FLOOR : Tile.WALL);
            }
        }
        return grid;
    }
}
