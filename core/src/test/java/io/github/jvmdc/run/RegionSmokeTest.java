package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.assets.AssetRoots;
import io.github.jvmdc.mechanism.Traps;
import io.github.jvmdc.monster.MonsterSpawner;
import io.github.jvmdc.monster.MonsterTable;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.SeedStreams;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateLibrary;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * End-to-end headless run: two regions, ten floors, every system exercised per floor with no
 * exceptions, solvable keys, connected rooms, and deterministic replay.
 */
class RegionSmokeTest {
    @Test
    void tenFloorsAcrossTwoRegionsGenerateCleanly() throws Exception {
        Progression progression = Progression.load();
        TemplateLibrary library = TemplateLibrary.loadDirectory(
                AssetRoots.locate().repo.resolve("game_data").resolve("templates"));
        LootTable loot = LootTable.load();
        ItemCatalog items = ItemCatalog.load();
        MonsterTable monsters = MonsterTable.load();

        RunState run = RunState.start(2024L, progression);
        for (int floor = 0; floor < 10; floor++) {
            FloorPlan plan = run.plan();
            String where = "floor " + floor + " (" + plan.layout + "/" + plan.biomeId + ")";
            BiomeProfile biome = BiomeProfile.load(plan.biomeId);
            Atmosphere atmosphere = Atmosphere.resolve(biome, plan.dark);
            assertTrue(atmosphere.sunScale() > 0, where);

            Dungeon dungeon = FloorGenerator.generate(run, library);
            assertTrue(dungeon.rooms.size() >= 2, where + " rooms " + dungeon.rooms.size());
            assertTrue(dungeon.graph.allReachable(), where);
            assertTrue(dungeon.stairsUp >= 0, where);
            assertTrue(plan.noExit || dungeon.stairsDown >= 0, where);

            Traps traps = Traps.wire(dungeon,
                    SeedStreams.forStream(run.runSeed(), "trap-wiring", floor),
                    10, biome.corridorWiringChance, 0.05, 3);
            traps.tick(java.util.Set.of());

            LootPlacer.Result lootResult = LootPlacer.place(dungeon, loot, biome.lootTableId,
                    SeedStreams.forStream(run.runSeed(), "loot", floor), plan.lootBudget);
            MimicPlacer.Conversion conversion = MimicPlacer.convert(lootResult, monsters,
                    run.depth(), SeedStreams.forStream(run.runSeed(), "mimics", floor),
                    biome.ambushChance);
            List<BreakablePlacer.BreakableSpot> breakables = BreakablePlacer.place(dungeon, loot,
                    biome.lootTableId, SeedStreams.forStream(run.runSeed(), "breakables", floor),
                    biome.breakableDensity);
            for (BreakablePlacer.BreakableSpot spot : breakables) {
                assertTrue(dungeon.grid.get(spot.x(), spot.y()).isOpen(), where + " breakable");
            }
            List<KeyPlacer.KeySpot> keys = new ArrayList<>();
            for (LootPlacer.PickupSpot spot : conversion.result().pickups()) {
                if ("key".equals(spot.itemId())) {
                    keys.add(new KeyPlacer.KeySpot(spot.x(), spot.y(), spot.lockId()));
                }
                if (!spot.itemId().isEmpty() && !"key".equals(spot.itemId())) {
                    assertTrue(items.knows(spot.itemId()), where + " unknown item " + spot.itemId());
                }
            }
            assertTrue(KeyPlacer.allLocksSolvable(dungeon, keys), where + " keys solvable");
            for (LootPlacer.PickupSpot spot : conversion.result().pickups()) {
                run.inventory().collect(spot);
            }

            List<StationScheduler.FixtureSpot> stations = StationScheduler.placeStations(
                    dungeon, run.stationScheduler(), floor,
                    SeedStreams.forStream(run.runSeed(), "stations", floor));
            for (StationScheduler.FixtureSpot spot : stations) {
                assertTrue(run.stationScheduler().availableOn(spot.kind(), floor), where);
            }

            if (plan.hasShop) {
                ShopPlacer.ShopSpot spot = ShopPlacer.place(dungeon,
                        SeedStreams.forStream(run.runSeed(), "shops", floor));
                assertTrue(spot == null || spot.roomId() >= 0, where + " shop spot");
            }

            // The placement pass now feeds the spawner on every layout; planning must answer calmly.
            MonsterSpawner.plan(dungeon, monsters, run.depth(), biome);
            run.advance();
        }
        assertEquals(10, run.floorIndex());
        assertTrue(run.inventory().gold() >= 0);
    }

    @Test
    void replayingASeedReproducesTheRun() throws Exception {
        Progression progression = Progression.load();
        TemplateLibrary library = TemplateLibrary.loadDirectory(
                AssetRoots.locate().repo.resolve("game_data").resolve("templates"));
        List<Long> first = floorSignatures(77L, progression, library);
        List<Long> second = floorSignatures(77L, progression, library);
        assertEquals(first, second);
    }

    private static List<Long> floorSignatures(long seed, Progression progression,
            TemplateLibrary library) {
        RunState run = RunState.start(seed, progression);
        List<Long> signatures = new ArrayList<>();
        for (int floor = 0; floor < 10; floor++) {
            Dungeon dungeon = FloorGenerator.generate(run, library);
            long signature = dungeon.stairsUp * 1000003L + dungeon.stairsDown * 1009L
                    + dungeon.rooms.size() * 9176L;
            for (int i = 0; i < dungeon.grid.width * dungeon.grid.height; i++) {
                signature = signature * 31 + dungeon.grid.get(i).code;
            }
            signatures.add(signature);
            run.advance();
        }
        return signatures;
    }
}
