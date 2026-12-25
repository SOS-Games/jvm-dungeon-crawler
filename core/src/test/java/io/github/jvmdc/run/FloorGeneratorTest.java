package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.assets.AssetRoots;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.Room;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.sosgames.engine.procgen.dungeon.template.RoomTemplate;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateLibrary;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateStitchConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

class FloorGeneratorTest {
    private static final String START = """
            {
              "id": "fg_start", "width": 5, "height": 5, "roles": ["start"],
              "legend": { "#": { "floor": "WALL" }, ".": { "floor": "ROOM_FLOOR" }, "D": { "floor": "DOOR" } },
              "rows": ["#####", "#...#", "D...D", "#...#", "#####"],
              "connectors": [
                { "id": "w", "edge": "WEST", "offset": 2, "width": 1 },
                { "id": "e", "edge": "EAST", "offset": 2, "width": 1 }
              ]
            }
            """;
    private static final String ROOM = """
            {
              "id": "fg_room", "width": 5, "height": 5, "roles": ["normal"],
              "legend": { "#": { "floor": "WALL" }, ".": { "floor": "ROOM_FLOOR" }, "D": { "floor": "DOOR" } },
              "rows": ["#####", "#...#", "D...D", "#...#", "#####"],
              "connectors": [
                { "id": "w", "edge": "WEST", "offset": 2, "width": 1 },
                { "id": "e", "edge": "EAST", "offset": 2, "width": 1 }
              ]
            }
            """;

    @Test
    void missingLibraryFallsBackToAccretion() throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        assertEquals("template", run.plan().layout);
        Dungeon dungeon = FloorGenerator.generate(run, null);
        assertNotNull(dungeon);
        assertTrue(dungeon.rooms.size() > 1);
        assertTrue(dungeon.graph.allReachable());
    }

    @Test
    void templateLibraryStitches() throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        Dungeon dungeon = FloorGenerator.generate(run, TemplateLibrary.load(START, ROOM));
        assertTrue(dungeon.rooms.size() >= 2, "rooms " + dungeon.rooms.size());
        assertTrue(dungeon.rooms.get(0).hasTag("start"));
        assertTrue(dungeon.graph.allReachable());
        assertTrue(dungeon.stairsUp >= 0 && dungeon.stairsDown >= 0);
    }

    @Test
    void fixedTemplateMissingFromLibraryFallsBackToAccretion() throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        for (int i = 0; i < 4; i++) {
            run.advance();
        }
        assertEquals("fixed", run.plan().layout);
        Dungeon dungeon = FloorGenerator.generate(run, TemplateLibrary.load(START, ROOM));
        assertNotNull(dungeon);
        assertTrue(dungeon.rooms.size() > 1);
    }

    @Test
    void emptyLibraryFallsBackToAccretion() throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        Dungeon dungeon = FloorGenerator.generate(run, TemplateLibrary.load(List.of()));
        assertNotNull(dungeon);
        assertTrue(dungeon.rooms.size() > 1);
    }

    @Test
    void templateFloorRunsPlacementPass() throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        Dungeon dungeon = FloorGenerator.generate(run, realLibrary());
        assertFalse(dungeon.placements.isEmpty(), "template floor should carry placements");
        assertPlacementsClean(dungeon, "template floor");
    }

    @Test
    void placementDumpListsHeaderCountsAndRows() throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        Dungeon dungeon = FloorGenerator.generate(run, realLibrary());
        String dump = PlacementDump.describe(dungeon, run.plan(), false);
        assertTrue(dump.contains("floor 0 (template)"), dump);
        assertTrue(dump.contains(") boss=off biome="), dump);
        assertTrue(dump.contains("seed=" + dungeon.seed), dump);
        assertTrue(dump.contains("placements " + dungeon.placements.size() + ":"), dump);
        for (Placement placement : dungeon.placements) {
            String countLabel = placement.type + "=";
            assertTrue(dump.contains(countLabel), dump);
            assertTrue(dump.contains(placement.type + " " + placement.x + "," + placement.y), dump);
            break;
        }
        long monsters = dungeon.placements.stream()
                .filter(placement -> placement.type.name().equals("MONSTER_SPAWN")).count();
        if (monsters > 0) {
            assertTrue(dump.contains("MONSTER_SPAWN=" + monsters), dump);
        }

        RunState bossRun = RunState.start(3L, Progression.load());
        for (int i = 0; i < 4; i++) {
            bossRun.advance();
        }
        Dungeon bossFloor = FloorGenerator.generate(bossRun, realLibrary());
        String bossDump = PlacementDump.describe(bossFloor, bossRun.plan(), true);
        assertTrue(bossDump.contains("floor 4 (fixed boss_crypt_01)"), bossDump);
        assertTrue(bossDump.contains(") boss=on biome="), bossDump);
        assertTrue(bossDump.contains("tags=[boss, subroom]"), bossDump);
    }

    @Test
    void placementsStayOutOfFlaggedCells() throws Exception {
        TemplateLibrary library = realLibrary();
        int flaggedCells = 0;
        for (long seed : new long[] {3L, 7L}) {
            RunState run = RunState.start(seed, Progression.load());
            for (int floor = 0; floor < 4; floor++) {
                Dungeon dungeon = FloorGenerator.generate(run, library);
                assertPlacementsClean(dungeon, "seed " + seed + " floor " + floor);
                flaggedCells += countFlagged(dungeon.grid);
                run.advance();
            }
        }
        assertTrue(flaggedCells > 0, "scan must actually cross flagged cells");
    }

    @Test
    void fixedBossFloorsStampTheirTemplate() throws Exception {
        TemplateLibrary library = realLibrary();
        assertFixedBoss(library, 4, "boss_crypt_01");
        assertFixedBoss(library, 9, "boss_deep_01");
    }

    @Test
    void bossFloorsOffSkipsBossFloor() throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        for (int i = 0; i < 4; i++) {
            run.advance();
        }
        assertEquals("boss_crypt_01", run.plan().templateId);
        Dungeon dungeon = FloorGenerator.generate(run, realLibrary(), false);
        assertEquals(5, run.plan().floorIndex);
        assertFalse(run.plan().isFixed());
        assertEquals(64, dungeon.grid.width);
        assertTrue(dungeon.rooms.size() > 3, "rooms " + dungeon.rooms.size());
        assertFalse(dungeon.rooms.stream().anyMatch(room -> room.hasTag("boss")),
                "boss room leaked into template fill");
        assertTrue(dungeon.graph.allReachable());
        assertFalse(dungeon.placements.isEmpty());

        RunState deepRun = RunState.start(3L, Progression.load());
        for (int i = 0; i < 9; i++) {
            deepRun.advance();
        }
        assertEquals("boss_deep_01", deepRun.plan().templateId);
        Dungeon deep = FloorGenerator.generate(deepRun, realLibrary(), false);
        assertEquals(10, deepRun.plan().floorIndex);
        assertFalse(deepRun.plan().isFixed());
        assertEquals(64, deep.grid.width);
        assertTrue(deep.rooms.size() > 3, "rooms " + deep.rooms.size());
        assertFalse(deep.rooms.stream().anyMatch(room -> room.hasTag("boss")),
                "boss room leaked into template fill");
        assertTrue(deep.graph.allReachable());
        assertFalse(deep.placements.isEmpty());
    }

    @Test
    void bossFloorsOffNeverStampsAcrossSeeds() throws Exception {
        TemplateLibrary library = realLibrary();
        for (long seed = 0; seed < 20; seed++) {
            for (int floor : new int[] {4, 9, 14, 19}) {
                RunState run = RunState.start(seed, Progression.load());
                for (int i = 0; i < floor; i++) {
                    run.advance();
                }
                assertTrue(run.plan().isFixed(), "seed " + seed + " floor " + floor);
                Dungeon dungeon = FloorGenerator.generate(run, library, false);
                assertFalse(run.plan().isFixed(), "seed " + seed + " floor " + floor + " boss floor not skipped");
                assertEquals(64, dungeon.grid.width, "seed " + seed + " floor " + floor);
                assertFalse(dungeon.rooms.stream().anyMatch(room -> room.hasTag("boss")),
                        "seed " + seed + " floor " + floor + " boss room with bossFloors off");
            }
        }
        // Control: the same floors DO stamp when boss floors are on.
        RunState on = RunState.start(3L, Progression.load());
        for (int i = 0; i < 19; i++) {
            on.advance();
        }
        Dungeon stamped = FloorGenerator.generate(on, library, true);
        assertTrue(stamped.rooms.stream().anyMatch(room -> room.hasTag("boss")));
        assertTrue(stamped.grid.width < 64, "stamped width " + stamped.grid.width);
    }

    @Test
    void stitchConfigIncludesSpecialRolesOnlyWhenEligible() {
        TemplateLibrary library = TemplateLibrary.load(START, ROOM);
        FloorPlan eligible = plan(true, true, 1L);
        TemplateStitchConfig withSpecials = FloorGenerator.stitchConfig(eligible, library);
        assertTrue(withSpecials.fillRoles.contains("treasure"), withSpecials.fillRoles.toString());
        assertTrue(withSpecials.fillRoles.contains("shop"), withSpecials.fillRoles.toString());
        assertTrue(withSpecials.fillRoles.contains("secret_exit"), withSpecials.fillRoles.toString());
        assertFalse(withSpecials.fillRoles.contains("boss"), withSpecials.fillRoles.toString());

        FloorPlan plain = plan(false, false, 1L);
        TemplateStitchConfig withoutSpecials = FloorGenerator.stitchConfig(plain, library);
        assertTrue(withoutSpecials.fillRoles.contains("treasure"), withoutSpecials.fillRoles.toString());
        assertFalse(withoutSpecials.fillRoles.contains("shop"), withoutSpecials.fillRoles.toString());
        assertFalse(withoutSpecials.fillRoles.contains("secret_exit"), withoutSpecials.fillRoles.toString());
        assertFalse(withoutSpecials.fillRoles.contains("boss"), withoutSpecials.fillRoles.toString());
    }

    @Test
    void specialRoomsAppearOnceAndStairsAvoidExcludedTags() throws Exception {
        TemplateLibrary library = realLibrary();
        Progression progression = Progression.load();
        boolean sawTreasure = false;
        boolean sawShop = false;
        boolean sawSecret = false;
        for (long seed = 0; seed < 200 && !(sawTreasure && sawShop && sawSecret); seed++) {
            RunState run = RunState.start(seed, progression);
            FloorPlan plan = run.plan();
            Dungeon dungeon = FloorGenerator.generate(run, library);
            assertTrue(countTag(dungeon, "shop") <= 1, "seed " + seed + " shop rooms");
            assertTrue(countTag(dungeon, "secret_exit") <= 1, "seed " + seed + " secret rooms");
            assertFalse(dungeon.rooms.stream().anyMatch(room -> room.hasTag("boss")),
                    "seed " + seed + " boss room in normal fill");
            if (dungeon.stairsDown >= 0) {
                Room downRoom = roomAt(dungeon, dungeon.stairsDown);
                assertNotNull(downRoom, "seed " + seed + " stairsDown room");
                assertFalse(downRoom.hasTag("treasure"), "seed " + seed + " stairs in treasure");
                assertFalse(downRoom.hasTag("secret_exit"), "seed " + seed + " stairs in secret_exit");
                assertFalse(downRoom.hasTag("no-exit"), "seed " + seed + " stairs in no-exit");
            }
            sawTreasure |= countTag(dungeon, "treasure") > 0;
            sawShop |= plan.hasShop && countTag(dungeon, "shop") > 0;
            sawSecret |= plan.secretBranch && countTag(dungeon, "secret_exit") > 0;
        }
        assertTrue(sawTreasure, "no treasure room generated in scan");
        assertTrue(sawShop, "no shop room generated on a shop floor in scan");
        assertTrue(sawSecret, "no secret_exit room generated on a secret-branch floor in scan");
    }

    private static TemplateLibrary realLibrary() throws Exception {
        return TemplateLibrary.loadDirectory(
                AssetRoots.locate().repo.resolve("game_data").resolve("templates"));
    }

    private static FloorPlan plan(boolean secretBranch, boolean hasShop, long seed) {
        return new FloorPlan(0, 0, 0, "crypt", "crypt", "template", null, 8, 12, 2,
                4, 8, 14, secretBranch, false, false, hasShop, false, false, seed);
    }

    private static void assertFixedBoss(TemplateLibrary library, int floorIndex, String templateId)
            throws Exception {
        RunState run = RunState.start(3L, Progression.load());
        for (int i = 0; i < floorIndex; i++) {
            run.advance();
        }
        FloorPlan plan = run.plan();
        assertEquals(templateId, plan.templateId);
        assertTrue(plan.isFixed());

        Dungeon dungeon = FloorGenerator.generate(run, library);
        RoomTemplate boss = library.get(templateId).orElseThrow();
        Room bossRoom = dungeon.rooms.stream().filter(room -> room.hasTag("boss"))
                .findFirst().orElseThrow(() -> new AssertionError("no boss room on " + templateId));
        assertEquals(boss.width, bossRoom.width, templateId + " stamped width");
        assertEquals(boss.height, bossRoom.height, templateId + " stamped height");
        assertTrue(bossRoom.hasTag("subroom"), templateId + " subroom slots should resolve");
        assertEquals(3, dungeon.rooms.size(), templateId + " room count");
        assertTrue(dungeon.grid.width < 64 && dungeon.grid.height < 64,
                templateId + " should not fall back to the accretion canvas");
        assertTrue(dungeon.graph.allReachable(), templateId + " connectivity");
        assertTrue(dungeon.stairsUp >= 0, templateId + " stairs up");
        assertTrue(dungeon.stairsDown >= 0, templateId + " stairs down");
        Room downRoom = roomAt(dungeon, dungeon.stairsDown);
        assertNotNull(downRoom, templateId + " stairsDown room");
        assertTrue(downRoom.hasTag("exit"), templateId + " stairs down should sit in the exit room");
        assertFalse(dungeon.placements.isEmpty(), templateId + " placements");
        assertPlacementsClean(dungeon, templateId);
    }

    private static void assertPlacementsClean(Dungeon dungeon, String where) {
        for (Placement placement : dungeon.placements) {
            switch (placement.type) {
                case MONSTER_SPAWN, BOSS_SPAWN -> assertFalse(
                        dungeon.grid.hasFlag(placement.x, placement.y, TileGrid.FLAG_NO_SPAWN),
                        where + " spawn on NO_SPAWN at " + placement.x + "," + placement.y);
                case TRAP -> assertFalse(
                        dungeon.grid.hasFlag(placement.x, placement.y, TileGrid.FLAG_NO_HAZARD),
                        where + " trap on NO_HAZARD at " + placement.x + "," + placement.y);
                case CHEST, ITEM_SPAWN, GOLD -> assertFalse(
                        dungeon.grid.hasFlag(placement.x, placement.y, TileGrid.FLAG_NO_PICKUP),
                        where + " pickup on NO_PICKUP at " + placement.x + "," + placement.y);
                default -> {
                }
            }
        }
    }

    private static int countFlagged(TileGrid grid) {
        int count = 0;
        for (int i = 0; i < grid.width * grid.height; i++) {
            if (grid.getFlags(i) != 0) {
                count++;
            }
        }
        return count;
    }

    private static int countTag(Dungeon dungeon, String tag) {
        int count = 0;
        for (Room room : dungeon.rooms) {
            if (room.hasTag(tag)) {
                count++;
            }
        }
        return count;
    }

    private static Room roomAt(Dungeon dungeon, int index) {
        int x = dungeon.grid.x(index);
        int y = dungeon.grid.y(index);
        for (Room room : dungeon.rooms) {
            if (room.contains(x, y)) {
                return room;
            }
        }
        return null;
    }
}
