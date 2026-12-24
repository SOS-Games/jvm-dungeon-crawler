package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.assets.AssetRoots;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateLibrary;
import io.github.sosgames.engine.procgen.dungeon.template.RoomTemplate;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

class TemplateAuthoringTest {
    @Test
    void starterSetLoadsWithAllRoles() throws Exception {
        TemplateLibrary library = TemplateLibrary.loadDirectory(
                AssetRoots.locate().repo.resolve("game_data").resolve("templates"));
        assertTrue(library.templates().size() >= 15,
                "templates " + library.templates().size());
        Set<String> roles = new HashSet<>();
        for (RoomTemplate template : library.templates()) {
            roles.addAll(template.roles);
        }
        for (String role : new String[] {"start", "normal", "junction", "nook", "exit",
                "secret_exit", "treasure", "boss", "shop"}) {
            assertTrue(roles.contains(role), "missing role " + role + " in " + roles);
        }
    }

    @Test
    void authoredFloorsStayConnectedAndSealedAcrossSeeds() throws Exception {
        TemplateLibrary library = TemplateLibrary.loadDirectory(
                AssetRoots.locate().repo.resolve("game_data").resolve("templates"));
        Progression progression = Progression.load();
        int exitFloors = 0;
        for (int seed = 1; seed <= 20; seed++) {
            RunState run = RunState.start(seed, progression);
            Dungeon dungeon = FloorGenerator.generate(run, library);
            String where = "seed " + seed;
            assertTrue(dungeon.rooms.size() >= 3, where + " rooms " + dungeon.rooms.size());
            assertTrue(dungeon.rooms.stream().anyMatch(room -> room.hasTag("start")), where);
            assertTrue(dungeon.graph.allReachable(), where);
            assertTrue(dungeon.stairsUp >= 0 && dungeon.stairsDown >= 0, where);
            if (dungeon.rooms.stream().anyMatch(room -> room.hasTag("exit"))) {
                exitFloors++;
            }
            assertNoDoorOpensOntoRock(dungeon, where);
        }
        assertTrue(exitFloors >= 10, "exit room on " + exitFloors + " of 20 seeds");
    }

    @Test
    void generationIsDeterministicPerSeed() throws Exception {
        TemplateLibrary library = TemplateLibrary.loadDirectory(
                AssetRoots.locate().repo.resolve("game_data").resolve("templates"));
        Progression progression = Progression.load();
        Dungeon first = FloorGenerator.generate(RunState.start(7L, progression), library);
        Dungeon second = FloorGenerator.generate(RunState.start(7L, progression), library);
        assertEquals(first.rooms.size(), second.rooms.size());
        assertEquals(first.stairsUp, second.stairsUp);
        assertEquals(first.stairsDown, second.stairsDown);
        for (int i = 0; i < first.grid.width * first.grid.height; i++) {
            assertEquals(first.grid.get(i), second.grid.get(i), "cell " + i);
        }
    }

    private static void assertNoDoorOpensOntoRock(Dungeon dungeon, String where) {
        int[] dx = {0, 0, -1, 1};
        int[] dy = {-1, 1, 0, 0};
        for (int y = 0; y < dungeon.grid.height; y++) {
            for (int x = 0; x < dungeon.grid.width; x++) {
                if (dungeon.grid.get(x, y) != Tile.DOOR) {
                    continue;
                }
                for (int d = 0; d < 4; d++) {
                    int nx = x + dx[d];
                    int ny = y + dy[d];
                    assertTrue(dungeon.grid.inBounds(nx, ny), where + " door at edge");
                    assertFalse(dungeon.grid.get(nx, ny) == Tile.ROCK,
                            where + " door onto rock at " + x + "," + y);
                }
            }
        }
    }
}
