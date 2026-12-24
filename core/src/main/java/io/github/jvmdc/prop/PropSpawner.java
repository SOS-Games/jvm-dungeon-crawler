package io.github.jvmdc.prop;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import io.github.jvmdc.debug.LoadTrace;
import io.github.jvmdc.run.BreakablePlacer;
import io.github.jvmdc.run.LootPlacer;
import io.github.jvmdc.run.MimicPlacer;
import io.github.jvmdc.run.Shop;
import io.github.jvmdc.run.ShopPlacer;
import io.github.jvmdc.run.StationScheduler;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Facing;
import io.github.sosgames.engine.procgen.dungeon.common.Placement;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementType;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.sosgames.engine.procgen.dungeon.common.TrapKind;
import io.github.jvmdc.prop.PropCatalog.ModelDef;
import io.github.jvmdc.prop.PropCatalog.PlaceableDef;
import io.github.jvmdc.prop.PropCatalog.RigDef;
import io.github.jvmdc.prop.PropCatalog.RigPart;
import io.github.jvmdc.world.BlockChunks;

import java.util.Locale;

/**
 * One entity per door, stair, chest, torch, trap, and fixture on a floor.
 * Parts are posed at their resting pivot. They do not animate yet.
 */
public final class PropSpawner {
    private static final ComponentMapper<PropCollider> COLLIDER = ComponentMapper.getFor(PropCollider.class);
    private static final float TILE = BlockChunks.VOXELS_PER_TILE;
    /** Rig parts are laid out on one block, then stood in the middle of the map tile. */
    private static final float BLOCK = BlockChunks.VOXELS_PER_BLOCK;

    private PropSpawner() {
    }

    public static Engine populate(Dungeon dungeon, PropCatalog catalog) {
        return populate(dungeon, catalog, null);
    }

    public static Engine populate(Dungeon dungeon, PropCatalog catalog, LoadTrace trace) {
        Engine engine = new Engine();
        TileGrid grid = dungeon.grid;
        for (Placement placement : dungeon.placements) {
            String id = placeableId(placement);
            if (id == null) {
                continue;
            }
            PlaceableDef def = catalog.placeables.get(id);
            if (def == null) {
                continue;
            }
            float yaw = yawOf(placement.facing);
            boolean wall = def.wall || placement.facing != Facing.NONE && placement.type == PlacementType.LIGHT;
            Entity entity = spawn(engine, catalog, def, placement.x, placement.y, yaw, wall, placement.facing, trace);
            if (entity != null) {
                FixtureKind fixtureKind = fixtureKindOf(placement);
                if (fixtureKind != null) {
                    Fixture fixture = new Fixture();
                    fixture.kind = fixtureKind;
                    entity.add(fixture);
                }
            }
        }
        int lockedCount = 0;
        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                Tile tile = grid.get(x, y);
                if (tile.isDoor()) {
                    String id = tile == Tile.LOCKED_DOOR ? "door_locked"
                            : tile == Tile.SECRET_DOOR ? "door_secret" : "door";
                    float yaw = doorYaw(grid, x, y);
                    Entity entity = spawn(engine, catalog, catalog.placeables.get(id), x, y, yaw, false, Facing.NONE, trace);
                    if (entity != null) {
                        Door door = new Door();
                        door.state = DoorLogic.initialState(tile);
                        door.tileX = x;
                        door.tileY = y;
                        if (tile == Tile.LOCKED_DOOR) {
                            door.lockId = DoorLogic.lockIdFor(lockedCount++);
                        }
                        entity.add(door);
                        PropCollider collider = COLLIDER.get(entity);
                        if (collider != null) {
                            DoorLogic.syncCollider(door, collider);
                        }
                    }
                } else if (tile == Tile.STAIRS_UP) {
                    spawn(engine, catalog, catalog.placeables.get("stairs_up"), x, y, 0f, false, Facing.NONE, trace);
                } else if (tile == Tile.STAIRS_DOWN) {
                    spawn(engine, catalog, catalog.placeables.get("stairs_down"), x, y, 0f, false, Facing.NONE, trace);
                }
            }
        }
        return engine;
    }

    static String placeableId(Placement placement) {
        return switch (placement.type) {
            case TRAP -> switch (placement.trap == null ? TrapKind.SPIKE_FLOOR : placement.trap) {
                case SPIKE_FLOOR -> "spike_trap";
                case ARROW_WALL -> "arrow_trap";
                case PIT_LID -> "floor_hatch";
                case MAGIC_WALL -> "beam_trap";
                case BEAR_TRAP -> "bear_trap";
            };
            case CHEST -> "chest";
            case LIGHT -> "torch";
            case DECOR -> decorId(placement);
            case FOUNTAIN -> "sink";
            default -> null;
        };
    }

    private static FixtureKind fixtureKindOf(Placement placement) {
        if (placement.type == PlacementType.FOUNTAIN) {
            return FixtureKind.FOUNTAIN;
        }
        if (placement.type == PlacementType.DECOR) {
            if (placement.tags.contains("altar")) {
                return FixtureKind.ALTAR;
            }
            if (placement.tags.contains("sink")) {
                return FixtureKind.FOUNTAIN;
            }
            if (placement.tags.contains("pedestal")) {
                return FixtureKind.PEDESTAL;
            }
        }
        return null;
    }

    private static String decorId(Placement placement) {
        if (placement.tags.contains("altar")) {
            return "altar";
        }
        if (placement.tags.contains("sink")) {
            return "sink";
        }
        if (placement.tags.contains("pedestal")) {
            return "pedestal";
        }
        return switch ((placement.x * 17 + placement.y) & 3) {
            case 0 -> "sink";
            case 1 -> "altar";
            case 2 -> "pedestal";
            default -> "power_crystal";
        };
    }

    private static Entity spawn(Engine engine, PropCatalog catalog, PlaceableDef def,
                              int tileX, int tileY, float yaw, boolean wall, Facing facing, LoadTrace trace) {
        if (def == null) {
            return null;
        }
        Entity entity = engine.createEntity();
        PropTransform transform = new PropTransform();
        transform.tileX = tileX;
        transform.tileY = tileY;
        transform.yaw = yaw;
        int depth = 0;
        if (wall) {
            if (trace == null) {
                depth = catalog.mountDepth(def.model);
            } else {
                trace.begin("wall depth");
                try {
                    depth = catalog.mountDepth(def.model);
                } finally {
                    trace.end();
                }
            }
        }
        float[] point = mountPoint(tileX, tileY, facing, wall, depth);
        transform.x = point[0];
        transform.y = point[1];
        transform.z = point[2];
        PropModel model = new PropModel();
        model.id = def.id;
        model.palette = def.palette;
        RigDef rig = catalog.rigs.get(def.model);
        float top = 11f;
        if (rig != null) {
            top = addRig(catalog, model, rig, def.state);
        } else {
            PropModel.Part part = new PropModel.Part();
            part.mesh = catalog.vox(def.model);
            part.sit = !wall;
            model.parts.add(part);
            ModelDef solid = catalog.models.get(def.model);
            if (solid != null) {
                top = solid.sz;
            }
        }
        PropCollider collider = new PropCollider();
        collider.halfX = BLOCK * 0.45f;
        collider.halfZ = BLOCK * 0.45f;
        collider.halfY = Math.max(4f, top * 0.5f);
        collider.blocksMovement = def.blocksMovement;
        collider.blocksSight = def.blocksSight;
        PropInteractable interactable = new PropInteractable();
        interactable.verb = def.verb;
        interactable.state = def.state;
        entity.add(transform);
        entity.add(model);
        entity.add(collider);
        entity.add(interactable);
        if (def.light) {
            PropLight light = new PropLight();
            light.x = transform.x;
            light.y = transform.y + (wall ? 4f : Math.min(top, 12f));
            light.z = transform.z;
            light.r = def.lightR;
            light.g = def.lightG;
            light.b = def.lightB;
            light.radius = def.lightRadius;
            entity.add(light);
        }
        engine.addEntity(entity);
        return entity;
    }

    private static float addRig(PropCatalog catalog, PropModel model, RigDef rig, String state) {
        float top = 1f;
        for (RigPart source : rig.parts) {
            if (state != null && source.hiddenIn.contains(state.toLowerCase(Locale.ROOT))) {
                continue;
            }
            ModelDef solid = catalog.models.get(source.model);
            float sz = solid == null ? 1f : solid.sz;
            float ox = solid == null ? 0f : solid.ox;
            float oy = solid == null ? 0f : solid.oy;
            float oz = solid == null ? 0f : solid.oz;
            float jx = 0f;
            float jy = 0f;
            float jz = 0f;
            float angle = 0f;
            float[] pose = source.states.get(state);
            if (pose == null && !source.states.isEmpty()) {
                pose = source.states.values().iterator().next();
            }
            if (pose != null && "translate".equals(source.joint)) {
                jx = pose[0];
                jy = pose.length > 1 ? pose[1] : 0f;
                jz = pose.length > 2 ? pose[2] : 0f;
            } else if (pose != null && "rotate".equals(source.joint)) {
                angle = pose[0];
            }
            PropModel.Part part = new PropModel.Part();
            part.mesh = catalog.vox(source.model);
            part.local = true;
            part.vx = Math.round(source.ax + ox + jx);
            part.vy = Math.round(source.ay + oy + jy);
            part.vz = Math.round(source.az + oz + jz);
            if (solid != null && solid.hasPivot) {
                part.pivotX = solid.px;
                part.pivotY = solid.pz;
                part.pivotZ = -solid.py;
            }
            if ("rotate".equals(source.joint) || "spin".equals(source.joint)) {
                part.rotates = true;
                part.angle = angle;
                part.axisX = source.axisX;
                part.axisY = source.axisZ;
                part.axisZ = -source.axisY;
            }
            model.parts.add(part);
            top = Math.max(top, part.vz + sz);
        }
        return top;
    }

    /**
     * Floor props stand on the floor top. Wall props sit one voxel out from the
     * wall face, along the facing from placeables (wall or wall_face).
     */
    static float[] mountPoint(int tileX, int tileY, Facing facing, boolean wall, int depth) {
        float x = tileX * TILE + TILE * 0.5f;
        float z = -(tileY * TILE + TILE * 0.5f);
        float y = BlockChunks.FLOOR;
        if (!wall || facing == Facing.NONE) {
            return new float[] {x, y, z};
        }
        float ox = facing.dx;
        float oz = -facing.dy;
        float out = TILE * 0.5f + 1f + depth * 0.5f;
        return new float[] {x + ox * out, y + 14f, z + oz * out};
    }

    static float yawOf(Facing facing) {
        return switch (facing) {
            case N -> 180f;
            case E -> 90f;
            case S -> 0f;
            case W -> -90f;
            case NONE -> 0f;
        };
    }

    /** Spawns floor pickups when the catalog carries a generic pickup prop. */
    public static void addPickups(Engine engine, PropCatalog catalog,
            java.util.List<LootPlacer.PickupSpot> spots, LoadTrace trace) {
        if (engine == null || spots == null) {
            return;
        }
        PlaceableDef def = catalog.placeables.get("pickup");
        if (def == null) {
            return;
        }
        for (LootPlacer.PickupSpot spot : spots) {
            Entity entity = spawn(engine, catalog, def, spot.x(), spot.y(), 0f, false, Facing.NONE, trace);
            if (entity != null) {
                Pickup pickup = new Pickup();
                pickup.itemId = spot.itemId() == null ? "" : spot.itemId();
                pickup.count = spot.count();
                pickup.gold = spot.gold();
                pickup.lockId = spot.lockId() == null ? "" : spot.lockId();
                entity.add(pickup);
            }
        }
    }

    /** Mimics wear the chest prop until revealed. */
    public static void addMimics(Engine engine, PropCatalog catalog,
            java.util.List<MimicPlacer.MimicSpot> spots, LoadTrace trace) {
        if (engine == null || spots == null) {
            return;
        }
        PlaceableDef def = catalog.placeables.get("chest");
        if (def == null) {
            return;
        }
        for (MimicPlacer.MimicSpot spot : spots) {
            Entity entity = spawn(engine, catalog, def, spot.x(), spot.y(), 0f, false, Facing.NONE, trace);
            if (entity != null) {
                Mimic mimic = new Mimic();
                mimic.kindId = spot.kindId();
                mimic.contents.addAll(spot.contents());
                entity.add(mimic);
            }
        }
    }

    /** Smashable pots, barrels, and crates where the catalog knows them. */
    public static void addBreakables(Engine engine, PropCatalog catalog,
            java.util.List<BreakablePlacer.BreakableSpot> spots, LoadTrace trace) {
        if (engine == null || spots == null) {
            return;
        }
        for (BreakablePlacer.BreakableSpot spot : spots) {
            PlaceableDef def = catalog.placeables.get(spot.containerId());
            if (def == null) {
                continue;
            }
            Entity entity = spawn(engine, catalog, def, spot.x(), spot.y(), 0f, false, Facing.NONE, trace);
            if (entity != null) {
                Breakable breakable = new Breakable();
                breakable.containerId = spot.containerId();
                breakable.contents.addAll(spot.contents());
                entity.add(breakable);
            }
        }
    }

    /** Scheduled stations (workbench, forge, anvil, bedroll) for this floor. */
    public static void addFixtures(Engine engine, PropCatalog catalog,
            java.util.List<StationScheduler.FixtureSpot> spots, LoadTrace trace) {
        if (engine == null || spots == null) {
            return;
        }
        for (StationScheduler.FixtureSpot spot : spots) {
            String id = spot.kind().name().toLowerCase(java.util.Locale.ROOT);
            PlaceableDef def = catalog.placeables.get(id);
            if (def == null) {
                continue;
            }
            Entity entity = spawn(engine, catalog, def, spot.x(), spot.y(), 0f, false, Facing.NONE, trace);
            if (entity != null) {
                Fixture fixture = new Fixture();
                fixture.kind = spot.kind();
                entity.add(fixture);
            }
        }
    }

    /** The shopkeeper in the shop room, when the catalog knows the prop. */
    public static void addShopkeeper(Engine engine, PropCatalog catalog, ShopPlacer.ShopSpot spot,
            Shop shop, LoadTrace trace) {
        if (engine == null || spot == null || shop == null) {
            return;
        }
        PlaceableDef def = catalog.placeables.get("shopkeeper");
        if (def == null) {
            return;
        }
        Entity entity = spawn(engine, catalog, def, spot.x(), spot.y(), 0f, false, Facing.NONE, trace);
        if (entity != null) {
            Shopkeeper keeper = new Shopkeeper();
            keeper.shop = shop;
            entity.add(keeper);
        }
    }

    private static float doorYaw(TileGrid grid, int x, int y) {
        boolean north = open(grid, x, y - 1);
        boolean south = open(grid, x, y + 1);
        boolean east = open(grid, x + 1, y);
        boolean west = open(grid, x - 1, y);
        if (north && south) {
            return 0f;
        }
        if (east && west) {
            return 90f;
        }
        return 0f;
    }

    private static boolean open(TileGrid grid, int x, int y) {
        if (!grid.inBounds(x, y)) {
            return false;
        }
        Tile tile = grid.get(x, y);
        return tile.isOpen() || tile.isDoor();
    }
}
