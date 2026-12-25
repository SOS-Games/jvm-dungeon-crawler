package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Facing;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.Room;

import java.util.EnumMap;
import java.util.Map;

/** Plain-text debug dump of one generated floor: header, per-type counts, rooms, placements. */
public final class PlacementDump {
    private PlacementDump() {
    }

    public static String describe(Dungeon dungeon, FloorPlan plan, boolean bossFloors) {
        StringBuilder out = new StringBuilder();
        out.append("== floor ").append(plan.floorIndex)
                .append(" (").append(plan.layout);
        if (plan.isFixed()) {
            out.append(' ').append(plan.templateId);
        }
        out.append(") boss=").append(bossFloors ? "on" : "off")
                .append(" biome=").append(plan.biomeId)
                .append(" seed=").append(dungeon.seed)
                .append(" rooms=").append(dungeon.rooms.size())
                .append(" grid=").append(dungeon.grid.width).append('x').append(dungeon.grid.height)
                .append(" stairsUp=").append(dungeon.stairsUp)
                .append(" stairsDown=").append(dungeon.stairsDown)
                .append('\n');

        Map<PlacementType, Integer> counts = new EnumMap<>(PlacementType.class);
        for (Placement placement : dungeon.placements) {
            counts.merge(placement.type, 1, Integer::sum);
        }
        out.append("placements ").append(dungeon.placements.size()).append(':');
        for (PlacementType type : PlacementType.values()) {
            Integer count = counts.get(type);
            if (count != null) {
                out.append(' ').append(type).append('=').append(count);
            }
        }
        out.append('\n');

        out.append("rooms:\n");
        for (Room room : dungeon.rooms) {
            out.append("  #").append(room.id)
                    .append(' ').append(room.width).append('x').append(room.height)
                    .append('@').append(room.x).append(',').append(room.y)
                    .append(" tags=").append(room.tags())
                    .append('\n');
        }

        out.append("placements:\n");
        for (Placement placement : dungeon.placements) {
            out.append("  ").append(placement.type)
                    .append(' ').append(placement.x).append(',').append(placement.y);
            if (placement.facing != Facing.NONE) {
                out.append(" facing=").append(placement.facing);
            }
            if (placement.trap != null) {
                out.append(" trap=").append(placement.trap);
            }
            if (placement.roomId >= 0) {
                out.append(" room=").append(placement.roomId);
            }
            if (placement.regionId >= 0) {
                out.append(" region=").append(placement.regionId);
            }
            if (placement.dangerTier >= 0) {
                out.append(" tier=").append(placement.dangerTier);
            }
            if (!placement.tags.isEmpty()) {
                out.append(" tags=").append(placement.tags);
            }
            out.append('\n');
        }
        return out.toString();
    }
}
