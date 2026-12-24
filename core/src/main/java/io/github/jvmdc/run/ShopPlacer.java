package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Room;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;

import java.util.ArrayList;
import java.util.List;

/**
 * Picks the shopkeeper's room: the largest non-start room with open floor, ties broken by
 * room order, seeded choice among its floor cells.
 */
public final class ShopPlacer {
    private ShopPlacer() {
    }

    public record ShopSpot(int x, int y, int roomId) {
    }

    /** The shop spot, or null when no room qualifies. */
    public static ShopSpot place(Dungeon dungeon, SeededRandom rng) {
        Room startRoom = null;
        if (dungeon.stairsUp >= 0) {
            int sx = dungeon.grid.x(dungeon.stairsUp);
            int sy = dungeon.grid.y(dungeon.stairsUp);
            for (Room room : dungeon.rooms) {
                if (room.contains(sx, sy)) {
                    startRoom = room;
                    break;
                }
            }
        }
        Room best = null;
        int bestArea = -1;
        for (Room room : dungeon.rooms) {
            if (room == startRoom || room.secret || room.locked) {
                continue;
            }
            List<int[]> cells = floorCells(dungeon, room);
            if (cells.isEmpty()) {
                continue;
            }
            int area = room.width * room.height;
            if (area > bestArea) {
                bestArea = area;
                best = room;
            }
        }
        if (best == null) {
            return null;
        }
        List<int[]> cells = floorCells(dungeon, best);
        int[] cell = cells.get(rng.nextInt(cells.size()));
        return new ShopSpot(cell[0], cell[1], best.id);
    }

    private static List<int[]> floorCells(Dungeon dungeon, Room room) {
        List<int[]> cells = new ArrayList<>();
        for (int y = room.y; y < room.y + room.height; y++) {
            for (int x = room.x; x < room.x + room.width; x++) {
                if (room.contains(x, y) && dungeon.grid.get(x, y) == Tile.ROOM_FLOOR) {
                    cells.add(new int[] {x, y});
                }
            }
        }
        return cells;
    }
}
