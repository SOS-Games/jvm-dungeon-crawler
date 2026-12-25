package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.Layouts;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.jvmdc.monster.MonsterSpawner;
import io.github.jvmdc.monster.MonsterSpawner.MonsterSpot;
import io.github.jvmdc.monster.MonsterTable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

class RunProgressionTest {
    @Test
    void authoredTableLoadsAndResolvesRegions() throws Exception {
        Progression progression = Progression.load();
        assertEquals(5, progression.floorsPerRegion);
        assertEquals(2, progression.regions.size());

        FloorPlan first = progression.plan(42L, 0);
        assertEquals(0, first.regionIndex);
        assertEquals("crypt", first.biomeId);
        assertEquals("template", first.layout);
        assertEquals(20, first.minRooms);
        assertEquals(26, first.maxRooms);
        assertEquals(first.floorIndex, first.depth);

        FloorPlan boss = progression.plan(42L, 4);
        assertEquals("fixed", boss.layout);
        assertEquals("boss_crypt_01", boss.templateId);
        assertTrue(boss.hasBoss);
        assertTrue(boss.isFixed());

        FloorPlan deep = progression.plan(42L, 5);
        assertEquals(1, deep.regionIndex);
        assertEquals("deep", deep.biomeId);

        FloorPlan farFuture = progression.plan(42L, 99);
        assertEquals(1, farFuture.regionIndex);
        assertEquals("boss_deep_01", farFuture.templateId);
    }

    @Test
    void runsAreRepeatableAcrossFloors() throws Exception {
        Progression progression = Progression.load();
        List<String> firstRun = describeRun(RunState.start(99L, progression), 10);
        List<String> secondRun = describeRun(RunState.start(99L, progression), 10);
        assertEquals(firstRun, secondRun);
    }

    @Test
    void floorSeedsDifferPerFloorAndPerRun() throws Exception {
        Progression progression = Progression.load();
        assertNotEquals(progression.plan(7L, 0).floorSeed, progression.plan(7L, 1).floorSeed);
        assertNotEquals(progression.plan(7L, 0).floorSeed, progression.plan(8L, 0).floorSeed);
    }

    @Test
    void advanceTracksIndexAndDepth() throws Exception {
        RunState run = RunState.start(5L, Progression.load());
        assertEquals(0, run.floorIndex());
        assertEquals(0, run.depth());
        run.advance();
        run.advance();
        run.advance();
        assertEquals(3, run.floorIndex());
        assertEquals(3, run.depth());
        assertEquals(run.plan().floorSeed, run.floorSeed());
    }

    @Test
    void jumpToAndStartAtResolvePlans() throws Exception {
        Progression progression = Progression.load();
        RunState run = RunState.start(42L, progression);
        FloorPlan boss = run.jumpTo(4);
        assertEquals(4, run.floorIndex());
        assertEquals("boss_crypt_01", boss.templateId);
        assertEquals(progression.plan(42L, 4).floorSeed, run.floorSeed());
        assertEquals(4, run.depth());

        run.jumpTo(0);
        assertEquals(0, run.floorIndex());
        assertEquals("template", run.plan().layout);

        RunState restarted = RunState.startAt(43L, progression, 4);
        assertEquals(43L, restarted.runSeed());
        assertEquals(4, restarted.floorIndex());
        assertEquals(progression.plan(43L, 4).floorSeed, restarted.floorSeed());
        assertNotEquals(progression.plan(42L, 4).floorSeed, restarted.floorSeed());

        assertThrows(IllegalArgumentException.class, () -> run.jumpTo(-1));
        assertThrows(IllegalArgumentException.class, () -> RunState.startAt(1L, progression, -1));
    }

    @Test
    void skipFixedFloorsMovesPastBossSlots() throws Exception {
        Progression progression = Progression.load();
        RunState run = RunState.start(42L, progression);
        run.jumpTo(4);
        assertTrue(run.plan().isFixed());
        run.skipFixedFloors();
        assertEquals(5, run.floorIndex());
        assertFalse(run.plan().isFixed());

        run.jumpTo(4);
        run.skipFixedFloorsBackward();
        assertEquals(3, run.floorIndex());
        assertFalse(run.plan().isFixed());

        run.jumpTo(9);
        assertTrue(run.plan().isFixed());
        run.skipFixedFloors();
        assertEquals(10, run.floorIndex());
    }

    @Test
    void fallbackProgressionPlansAccretion() {
        FloorPlan plan = Progression.fallback().plan(3L, 0);
        assertEquals("accretion", plan.layout);
        assertEquals("crypt", plan.biomeId);
        assertFalse(plan.hasBoss);
    }

    @Test
    void monsterSpawningScalesWithRunDepth() throws Exception {
        RunState run = RunState.start(11L, Progression.load());
        MonsterTable table = MonsterTable.load();
        Dungeon dungeon = Layouts.of("accretion").generate(LayoutConfig.attached(36, 36), run.floorSeed());

        Set<String> shallow = kinds(MonsterSpawner.plan(dungeon, table, run.depth()));
        assertFalse(shallow.isEmpty());
        assertTrue(Set.of("batfox", "frog", "boar", "cavespider").containsAll(shallow),
                "depth 0 kinds: " + shallow);

        run.advance();
        run.advance();
        run.advance();
        Dungeon deepDungeon = Layouts.of("accretion").generate(
                LayoutConfig.attached(36, 36), run.floorSeed());
        Set<String> deep = kinds(MonsterSpawner.plan(deepDungeon, table, run.depth()));
        assertFalse(deep.isEmpty());
        assertTrue(Set.of("wolf", "bear", "troll").containsAll(deep),
                "depth 3 kinds: " + deep);
    }

    private static List<String> describeRun(RunState run, int floors) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < floors; i++) {
            FloorPlan plan = run.plan();
            out.add(plan.floorIndex + ":" + plan.biomeId + ":" + plan.layout + ":" + plan.templateId
                    + ":" + plan.secretBranch + ":" + plan.dark + ":" + plan.timedThreat
                    + ":" + plan.hasShop + ":" + plan.hasBoss + ":" + plan.noExit + ":" + plan.floorSeed);
            run.advance();
        }
        return out;
    }

    private static Set<String> kinds(List<MonsterSpot> spots) {
        Set<String> out = new java.util.HashSet<>();
        for (MonsterSpot spot : spots) {
            out.add(spot.kind.id);
        }
        return out;
    }
}
