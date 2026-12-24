package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateLibrary;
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
    void fixedSlotFallsBackToAccretion() throws Exception {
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
}
