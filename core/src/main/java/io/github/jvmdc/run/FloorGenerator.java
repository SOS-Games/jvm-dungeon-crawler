package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.Layouts;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.EntranceExitPlacer;
import io.github.sosgames.engine.procgen.dungeon.common.Facing;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementRules;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.Room;
import io.github.sosgames.engine.procgen.dungeon.common.RoomGraph;
import io.github.sosgames.engine.procgen.dungeon.common.SeedStreams;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.sosgames.engine.procgen.dungeon.common.TileLayer;
import io.github.sosgames.engine.procgen.dungeon.place.PlacementPass;
import io.github.sosgames.engine.procgen.dungeon.template.RoomTemplate;
import io.github.sosgames.engine.procgen.dungeon.template.SubroomSlot;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateConnector;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateLibrary;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateStitchConfig;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Generates the floor a run plan asks for. Template slots stitch authored rooms when a library
 * is available and generation succeeds. Fixed slots stamp their one authored template between
 * a start room and an exit room, resolving its subroom slots. Template and fixed floors then
 * run the shared placement pass, filtered against the authored cell flags so no placement
 * lands in a flagged zone. Everything else (accretion slots, missing libraries, failures)
 * falls back to the accretion generator with the same per-floor seed, so a floor plan alone
 * never breaks the app.
 */
public final class FloorGenerator {
    private static final Set<String> EXCLUDED_EXIT_TAGS = Set.of("treasure", "secret_exit", "no-exit");
    private static final String[] CAPPED_ROLES = {"shop", "secret_exit"};
    private static final int FIXED_MARGIN = 2;
    private static final int FIXED_SUBROOM_DEPTH = 3;

    private FloorGenerator() {
    }

    public static Dungeon generate(RunState run, TemplateLibrary templates) {
        return generate(run, templates, true);
    }

    /**
     * When {@code bossFloors} is false, fixed slots are skipped entirely: the run advances to
     * the next procedural floor and generates that instead. When true, fixed slots always
     * stamp their boss template.
     */
    public static Dungeon generate(RunState run, TemplateLibrary templates, boolean bossFloors) {
        FloorPlan plan = run.plan();
        if (plan.isFixed() && !bossFloors) {
            plan = run.skipFixedFloors();
        }
        if (templates != null && !templates.templates().isEmpty()) {
            if (plan.isFixed() && bossFloors) {
                Dungeon fixed = buildFixedOrNull(plan, templates);
                if (fixed != null) {
                    finishPlacements(fixed);
                    return fixed;
                }
            } else if ("template".equals(plan.layout) || plan.isFixed()) {
                try {
                    Dungeon dungeon = Layouts.of("template", stitchConfig(plan, templates))
                            .generate(LayoutConfig.attached(), plan.floorSeed);
                    dungeon = capSpecialRoles(dungeon);
                    finishPlacements(dungeon);
                    return dungeon;
                } catch (RuntimeException failure) {
                    System.err.println("template layout failed for floor " + plan.floorIndex
                            + " (" + failure.getMessage() + "); falling back to accretion");
                }
            }
        }
        return Layouts.of("accretion").generate(LayoutConfig.attached(), plan.floorSeed);
    }

    /** Stamps the plan's fixed template, or returns null (after a stderr warning) to fall back. */
    private static Dungeon buildFixedOrNull(FloorPlan plan, TemplateLibrary templates) {
        RoomTemplate fixed = templates.get(plan.templateId).orElse(null);
        if (fixed == null) {
            System.err.println("fixed template '" + plan.templateId + "' is not in the library for floor "
                    + plan.floorIndex + "; falling back to accretion");
            return null;
        }
        try {
            return buildFixed(plan, templates, fixed);
        } catch (RuntimeException failure) {
            System.err.println("fixed template '" + plan.templateId + "' failed for floor " + plan.floorIndex
                    + " (" + failure.getMessage() + "); falling back to accretion");
            return null;
        }
    }

    static TemplateStitchConfig stitchConfig(FloorPlan plan, TemplateLibrary library) {
        List<String> fillRoles = new ArrayList<>(List.of("normal", "junction", "treasure"));
        if (plan.hasShop) {
            fillRoles.add("shop");
        }
        if (plan.secretBranch) {
            fillRoles.add("secret_exit");
        }
        TemplateStitchConfig.Builder builder = TemplateStitchConfig.builder(library)
                .startRole("start")
                .fillRoles(fillRoles)
                .exitRole("exit")
                .placementRules(PlacementRules.builder()
                        .excludedExitTags(EXCLUDED_EXIT_TAGS)
                        .preferredExitTag("exit")
                        .build())
                .centerStart(true)
                .balanceSpread(true)
                .centerResult(true)
                .loopDoorChance(0.35)
                .maxRooms(plan.maxRooms > 0 ? plan.maxRooms : 12);
        if (plan.minRooms > 0) {
            builder.minRooms(plan.minRooms);
        }
        if (plan.subroomDepth > 0) {
            builder.maxSubroomDepth(plan.subroomDepth);
        }
        return builder.build();
    }

    /**
     * Runs the shared placement pass, then drops every placement whose cell forbids its kind:
     * spawns off NO_SPAWN, traps off NO_HAZARD, pickups off NO_PICKUP. Floor-trap plates stamped
     * onto dropped cells are restored from the pre-pass snapshot so the zone stays clean.
     */
    private static void finishPlacements(Dungeon dungeon) {
        TileGrid grid = dungeon.grid;
        byte[] before = new byte[grid.width * grid.height];
        for (int i = 0; i < before.length; i++) {
            before[i] = grid.get(i).code;
        }
        PlacementPass.apply(dungeon);
        dungeon.placements.removeIf(placement -> {
            if (!violates(placement, grid)) {
                return false;
            }
            int index = grid.index(placement.x, placement.y);
            if (placement.type == PlacementType.TRAP && grid.get(index) == Tile.TRAP_PLATE
                    && before[index] != Tile.TRAP_PLATE.code) {
                grid.set(index, Tile.from(before[index]));
            }
            return true;
        });
    }

    private static boolean violates(Placement placement, TileGrid grid) {
        return switch (placement.type) {
            case MONSTER_SPAWN, BOSS_SPAWN -> grid.hasFlag(placement.x, placement.y, TileGrid.FLAG_NO_SPAWN);
            case TRAP -> grid.hasFlag(placement.x, placement.y, TileGrid.FLAG_NO_HAZARD);
            case CHEST, ITEM_SPAWN, GOLD -> grid.hasFlag(placement.x, placement.y, TileGrid.FLAG_NO_PICKUP);
            default -> false;
        };
    }

    /**
     * The stitcher picks fill rooms by weight and may repeat a special role. Keeps the first
     * shop and secret_exit room (lowest id) and retags any extras as normal rooms.
     */
    private static Dungeon capSpecialRoles(Dungeon dungeon) {
        Set<Integer> extras = new HashSet<>();
        Set<String> capped = new HashSet<>();
        for (Room room : dungeon.rooms) {
            for (String role : CAPPED_ROLES) {
                if (room.hasTag(role) && !capped.add(role)) {
                    extras.add(room.id);
                }
            }
        }
        if (extras.isEmpty()) {
            return dungeon;
        }
        List<Room> rooms = new ArrayList<>(dungeon.rooms.size());
        for (Room room : dungeon.rooms) {
            if (extras.contains(room.id)) {
                Set<String> tags = new LinkedHashSet<>(room.tags());
                tags.removeAll(List.of(CAPPED_ROLES));
                if (tags.isEmpty()) {
                    tags.add("normal");
                }
                rooms.add(new Room(room.id, room.parts(), room.secret, room.locked, tags));
            } else {
                rooms.add(room);
            }
        }
        return new Dungeon(dungeon.seed, dungeon.config, dungeon.grid, List.copyOf(rooms),
                dungeon.corridors, dungeon.graph, dungeon.stairsUp, dungeon.stairsDown);
    }

    /**
     * Stamps one fixed template (unrotated) between a start room on its west connector and an
     * exit room on its east connector, resolves its subroom slots, then derives the room graph
     * and places stairs with the shared exit exclusions. Partner picks are seeded, so replay
     * of a floor seed stays stable.
     */
    private static Dungeon buildFixed(FloorPlan plan, TemplateLibrary templates, RoomTemplate fixed) {
        TemplateConnector west = connectorOn(fixed, Facing.W);
        TemplateConnector east = connectorOn(fixed, Facing.E);
        if (west == null || east == null) {
            throw new IllegalStateException("fixed template '" + fixed.id
                    + "' needs WEST and EAST connectors");
        }
        SeededRandom rng = SeedStreams.forStream(plan.floorSeed, "fixed-floor", 0);
        RoomTemplate start = pickPartner(templates.byRole("start"), Facing.E, west, rng);
        RoomTemplate exit = pickPartner(templates.byRole("exit"), Facing.W, east, rng);
        if (start == null || exit == null) {
            throw new IllegalStateException("no start/exit partner templates pair with fixed template '"
                    + fixed.id + "'");
        }
        TemplateConnector startEast = connectorOn(start, Facing.E);
        TemplateConnector exitWest = connectorOn(exit, Facing.W);

        int[] westAnchor = west.firstCell(fixed.width, fixed.height);
        int[] startFirst = startEast.firstCell(start.width, start.height);
        int startX = westAnchor[0] - startFirst[0];
        int startY = westAnchor[1] - startFirst[1];
        int[] eastAnchor = east.firstCell(fixed.width, fixed.height);
        int[] exitFirst = exitWest.firstCell(exit.width, exit.height);
        int exitX = eastAnchor[0] - exitFirst[0];
        int exitY = eastAnchor[1] - exitFirst[1];

        int minX = Math.min(0, Math.min(startX, exitX));
        int minY = Math.min(0, Math.min(startY, exitY));
        int maxX = Math.max(fixed.width, Math.max(startX + start.width, exitX + exit.width));
        int maxY = Math.max(fixed.height, Math.max(startY + start.height, exitY + exit.height));
        int shiftX = -minX + FIXED_MARGIN;
        int shiftY = -minY + FIXED_MARGIN;
        TileGrid grid = new TileGrid(maxX - minX + 2 * FIXED_MARGIN, maxY - minY + 2 * FIXED_MARGIN);
        for (int i = 0; i < grid.width * grid.height; i++) {
            grid.set(i, Tile.ROCK);
        }
        int bossX = shiftX;
        int bossY = shiftY;
        int startOx = startX + shiftX;
        int startOy = startY + shiftY;
        int exitOx = exitX + shiftX;
        int exitOy = exitY + shiftY;

        blit(grid, start, startOx, startOy);
        blit(grid, fixed, bossX, bossY);
        blit(grid, exit, exitOx, exitOy);
        sealUnused(grid, start, startOx, startOy, startEast);
        sealUnused(grid, exit, exitOx, exitOy, exitWest);
        boolean hasSubroom = resolveSlots(grid, fixed, bossX, bossY, templates, rng, 0);

        Room startRoom = new Room(0, startOx, startOy, start.width, start.height, false, false,
                new LinkedHashSet<>(start.roles));
        Set<String> bossTags = new LinkedHashSet<>(fixed.roles);
        if (hasSubroom) {
            bossTags.add("subroom");
        }
        Room bossRoom = new Room(1, bossX, bossY, fixed.width, fixed.height, false, false, bossTags);
        Room exitRoom = new Room(2, exitOx, exitOy, exit.width, exit.height, false, false,
                new LinkedHashSet<>(exit.roles));
        List<Room> rooms = List.of(startRoom, bossRoom, exitRoom);
        RoomGraph graph = RoomGraph.derive(grid, rooms);
        int[] stairs = EntranceExitPlacer.place(grid, rooms, graph,
                PlacementRules.builder().excludedExitTags(EXCLUDED_EXIT_TAGS).build());
        if (stairs[0] < 0) {
            throw new IllegalStateException("fixed template '" + fixed.id + "' has no stair sites");
        }
        return new Dungeon(plan.floorSeed, LayoutConfig.attached(grid.width, grid.height), grid,
                rooms, List.of(), graph, stairs[0], stairs[1]);
    }

    private static RoomTemplate pickPartner(List<RoomTemplate> candidates, Facing partnerEdge,
            TemplateConnector fixedConnector, SeededRandom rng) {
        List<RoomTemplate> fitting = new ArrayList<>();
        for (RoomTemplate candidate : candidates) {
            TemplateConnector connector = connectorOn(candidate, partnerEdge);
            if (connector != null && connector.width == fixedConnector.width
                    && groupsCompatible(connector.group, fixedConnector.group)) {
                fitting.add(candidate);
            }
        }
        return fitting.isEmpty() ? null : fitting.get(rng.nextInt(fitting.size()));
    }

    private static TemplateConnector connectorOn(RoomTemplate template, Facing edge) {
        for (TemplateConnector connector : template.connectors) {
            if (connector.edge == edge) {
                return connector;
            }
        }
        return null;
    }

    private static boolean groupsCompatible(String a, String b) {
        return a.isEmpty() || b.isEmpty() || a.equals(b);
    }

    private static boolean resolveSlots(TileGrid grid, RoomTemplate template, int ox, int oy,
            TemplateLibrary templates, SeededRandom rng, int depth) {
        if (depth >= FIXED_SUBROOM_DEPTH) {
            return false;
        }
        boolean any = false;
        for (SubroomSlot slot : template.subroomSlots) {
            List<RoomTemplate> fitting = new ArrayList<>();
            for (RoomTemplate candidate : templates.byRole(slot.role)) {
                if (candidate.width <= slot.width && candidate.height <= slot.height) {
                    fitting.add(candidate);
                }
            }
            if (fitting.isEmpty()) {
                if (!slot.optional) {
                    throw new IllegalStateException("no template fits required subroom slot '" + slot.id
                            + "' (role '" + slot.role + "', " + slot.width + "x" + slot.height + ")");
                }
                continue;
            }
            RoomTemplate child = fitting.get(rng.nextInt(fitting.size()));
            int childX = ox + slot.x;
            int childY = oy + slot.y;
            blit(grid, child, childX, childY);
            any = true;
            any |= resolveSlots(grid, child, childX, childY, templates, rng, depth + 1);
        }
        return any;
    }

    private static void sealUnused(TileGrid grid, RoomTemplate template, int ox, int oy,
            TemplateConnector paired) {
        for (TemplateConnector connector : template.connectors) {
            if (connector == paired) {
                continue;
            }
            for (int[] cell : connector.cells(template.width, template.height)) {
                int x = ox + cell[0];
                int y = oy + cell[1];
                if (grid.inBounds(x, y) && grid.get(x, y) == Tile.DOOR) {
                    grid.set(x, y, Tile.WALL);
                }
            }
        }
    }

    private static void blit(TileGrid grid, RoomTemplate template, int ox, int oy) {
        boolean hasObstacleRows = !template.obstacleRows.isEmpty();
        boolean hasCeilingRows = !template.ceilingRows.isEmpty();
        boolean hasFlagRows = !template.flagRows.isEmpty();
        for (int y = 0; y < template.height; y++) {
            for (int x = 0; x < template.width; x++) {
                RoomTemplate.CellLegend base = template.legend.get(template.rows.get(y).charAt(x));
                int gx = ox + x;
                int gy = oy + y;
                grid.set(gx, gy, base.floor());
                Byte obstacle = hasObstacleRows
                        ? orEmpty(template.legend.get(template.obstacleRows.get(y).charAt(x)).obstacle())
                        : base.obstacle();
                if (obstacle != null) {
                    grid.setLayer(TileLayer.OBSTACLE, gx, gy, obstacle);
                }
                Byte ceiling = hasCeilingRows
                        ? orEmpty(template.legend.get(template.ceilingRows.get(y).charAt(x)).ceiling())
                        : base.ceiling();
                if (ceiling != null) {
                    grid.setLayer(TileLayer.CEILING, gx, gy, ceiling);
                }
                int flags = base.flags();
                if (hasFlagRows) {
                    flags |= template.legend.get(template.flagRows.get(y).charAt(x)).flags();
                }
                if (flags != 0) {
                    grid.addFlags(gx, gy, flags);
                }
            }
        }
    }

    private static Byte orEmpty(Byte value) {
        return value == null ? TileGrid.EMPTY_LAYER : value;
    }
}
