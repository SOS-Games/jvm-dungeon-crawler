package io.github.jvmdc.prop;

import com.badlogic.gdx.utils.JsonValue;
import io.github.jvmdc.assets.AssetDef;
import io.github.jvmdc.assets.AssetRoots;
import io.github.jvmdc.assets.CustomAssetRegistry;
import io.github.jvmdc.assets.ManifestLibrary;
import io.github.jvmdc.assets.ModelPaths;
import io.github.jvmdc.converter.VoxReader;
import io.github.jvmdc.world.BlockChunks;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Custom models, multi-part rigs, and placeable gameplay data.
 * A rig and a solid model may share a name; both are kept.
 */
public final class PropCatalog {
    public final Map<String, ModelDef> models = new LinkedHashMap<>();
    public final Map<String, RigDef> rigs = new LinkedHashMap<>();
    public final Map<String, PlaceableDef> placeables = new LinkedHashMap<>();
    private final ManifestLibrary library;
    public final CustomAssetRegistry registry;

    private PropCatalog(ManifestLibrary library, CustomAssetRegistry registry) {
        this.library = library;
        this.registry = registry;
    }

    public static PropCatalog load(AssetRoots roots) throws IOException {
        ManifestLibrary library = ManifestLibrary.load(roots);
        CustomAssetRegistry registry = CustomAssetRegistry.load(roots);
        PropCatalog catalog = new PropCatalog(library, registry);
        for (AssetDef asset : registry.assets()) {
            catalog.addModels(asset);
            catalog.addRig(asset);
            catalog.addPlaceable(asset);
        }
        catalog.addSprites();
        return catalog;
    }

    /** Registry asset that owns a model id or asset id, if any. */
    public AssetDef assetForModel(String modelId) {
        if (modelId == null) {
            return null;
        }
        for (AssetDef asset : registry.assets()) {
            if (modelId.equals(asset.id)) {
                return asset;
            }
            for (AssetDef.PartDef part : asset.parts) {
                if (modelId.equals(part.modelId)) {
                    return asset;
                }
            }
        }
        return null;
    }

    /** Voxels deep along the axis that points out from a wall. */
    public int mountDepth(String modelId) {
        ModelDef model = models.get(modelId);
        if (model != null && model.sy > 0f) {
            return Math.max(1, Math.round(model.sy));
        }
        String specifier = vox(modelId);
        if (specifier.isEmpty()) {
            return 1;
        }
        try {
            var file = ModelPaths.locate().find(specifier);
            if (file.isEmpty()) {
                return 1;
            }
            VoxReader.VoxScene scene = VoxReader.readScene(file.get().toFile());
            if (scene.models.isEmpty()) {
                return 1;
            }
            return Math.max(1, scene.models.get(0).sizeY);
        } catch (IOException | RuntimeException e) {
            return 1;
        }
    }

    public String vox(String modelId) {
        ModelDef model = models.get(modelId);
        if (model != null) {
            return model.vox;
        }
        String specifier = library.specifier(modelId);
        return specifier == null ? "" : specifier;
    }

    private void addModels(AssetDef asset) {
        for (AssetDef.PartDef part : asset.parts) {
            if (part.modelId == null) {
                continue;
            }
            ModelDef def = new ModelDef();
            def.id = part.modelId;
            def.vox = "custom.voxel." + part.modelId;
            float[] size = vec3(part.size, 1f);
            def.sx = size[0];
            def.sy = size[1];
            def.sz = size[2];
            float[] offset = vec3(part.offset, 0f);
            def.ox = offset[0];
            def.oy = offset[1];
            def.oz = offset[2];
            if (part.pivot != null) {
                float[] pivot = vec3(part.pivot, 0f);
                def.px = pivot[0];
                def.py = pivot[1];
                def.pz = pivot[2];
                def.hasPivot = true;
            }
            models.put(part.modelId, def);
            if (part.name != null) {
                models.put(asset.id + "." + part.name, def);
            }
        }
    }

    private void addRig(AssetDef asset) {
        if (!"trap".equals(asset.category) && !"placement".equals(asset.category)) {
            return;
        }
        if (asset.parts.size() < 2) {
            return;
        }
        RigDef rig = new RigDef();
        rig.id = asset.id;
        for (AssetDef.PartDef part : asset.parts) {
            RigPart rigPart = new RigPart();
            rigPart.model = part.modelId != null ? part.modelId
                    : part.name != null ? asset.id + "." + part.name : asset.id;
            float[] at = vec3(part.at, 0f);
            rigPart.ax = at[0];
            rigPart.ay = at[1];
            rigPart.az = at[2];
            if (part.joint != null) {
                rigPart.joint = part.joint.type == null ? "" : part.joint.type;
                if (part.joint.axis != null) {
                    float[] axis = vec3(part.joint.axis, 0f);
                    rigPart.axisX = axis[0];
                    rigPart.axisY = axis[1];
                    rigPart.axisZ = axis[2];
                }
                rigPart.degPerSec = part.joint.degPerSec;
                for (Map.Entry<String, float[]> state : part.joint.states.entrySet()) {
                    rigPart.states.put(state.getKey(), state.getValue().clone());
                }
            }
            rigPart.hiddenIn.addAll(part.hiddenIn);
            rig.parts.add(rigPart);
        }
        rigs.put(asset.id, rig);
        String leaf = leafName(asset);
        if (leaf != null) {
            rigs.put(leaf, rig);
        }
    }

    private void addPlaceable(AssetDef asset) {
        if (asset.gameplayData == null) {
            return;
        }
        PlaceableDef def = placeable(asset.gameplayData);
        String leaf = leafName(asset);
        def.id = leaf != null ? leaf : asset.id;
        def.model = asset.id;
        def.palette = coverName(asset);
        placeables.put(asset.id, def);
        if (leaf != null) {
            placeables.put(leaf, def);
        }
    }

    private static String coverName(AssetDef asset) {
        JsonValue data = asset.gameplayData;
        if (data != null) {
            for (String key : new String[] {"palette", "cover_name", "palette_name", "cover"}) {
                String value = data.getString(key, null);
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        }
        if (asset.palette != null && !asset.palette.namedPalettes.isEmpty()) {
            return asset.palette.namedPalettes.keySet().iterator().next();
        }
        return "";
    }

    private static String leafName(AssetDef asset) {
        if (asset.folder == null || asset.folder.getFileName() == null) {
            return null;
        }
        return asset.folder.getFileName().toString();
    }

    private static float[] vec3(float[] values, float fill) {
        float[] out = {fill, fill, fill};
        if (values != null) {
            for (int i = 0; i < values.length && i < 3; i++) {
                out[i] = values[i];
            }
        }
        return out;
    }

    private static float[] vec3(int[] values, float fill) {
        float[] out = {fill, fill, fill};
        if (values != null) {
            for (int i = 0; i < values.length && i < 3; i++) {
                out[i] = values[i];
            }
        }
        return out;
    }

    /** Doors, chests, and torches live in the converted manifests, not the placeable list. */
    private void addSprites() {
        placeables.put("chest", sprite("chest", "Chest", true, false, "open", false));
        placeables.put("torch", lightSprite("torch", "WallSconce", false, true, 4f, 8f, 4.2f, 1.4f));
        placeables.put("door", sprite("door", "Door", true, true, "open", false));
        placeables.put("door_locked", sprite("door_locked", "KeyDoor", true, true, "unlock", false));
        placeables.put("door_secret", sprite("door_secret", "DoorDark", true, true, "open", false));
        PlaceableDef crystal = placeables.get("power_crystal");
        if (crystal != null) {
            crystal.light = true;
            crystal.lightR = 2.2f;
            crystal.lightG = 4.5f;
            crystal.lightB = 6.5f;
            crystal.lightRadius = 3.5f * BlockChunks.VOXELS_PER_TILE;
        }
    }

    private static PlaceableDef sprite(String id, String manifestId, boolean blocksMovement, boolean blocksSight,
                                       String verb, boolean wall) {
        PlaceableDef def = new PlaceableDef();
        def.id = id;
        def.model = manifestId;
        def.blocksMovement = blocksMovement;
        def.blocksSight = blocksSight;
        def.verb = verb;
        def.wall = wall;
        def.placement = wall ? "wall" : "floor";
        def.state = "idle";
        return def;
    }

    private static PlaceableDef lightSprite(String id, String manifestId, boolean blocksMovement, boolean wall,
                                            float tiles, float r, float g, float b) {
        PlaceableDef def = sprite(id, manifestId, blocksMovement, false, "", wall);
        def.light = true;
        def.lightR = r;
        def.lightG = g;
        def.lightB = b;
        def.lightRadius = tiles * BlockChunks.VOXELS_PER_TILE;
        return def;
    }

    private static PlaceableDef placeable(JsonValue node) {
        PlaceableDef def = new PlaceableDef();
        def.id = node.name;
        def.model = node.getString("model", "");
        def.blocksMovement = node.getBoolean("blocks_movement", false);
        def.blocksSight = node.getBoolean("blocks_sight", false);
        String where = node.getString("placement", "floor");
        def.wall = "wall".equals(where) || "wall_face".equals(where);
        def.placement = where;
        JsonValue states = node.get("states");
        if (states != null && states.child != null && states.child.isString()) {
            def.state = states.child.asString();
        }
        JsonValue interact = node.get("interactable");
        if (interact != null && interact.isObject()) {
            def.verb = interact.getString("verb", "");
        }
        JsonValue light = node.get("light");
        if (light != null && light.isObject()) {
            def.light = true;
            JsonValue color = light.get("color");
            if (color != null && color.size >= 3) {
                def.lightR = color.getFloat(0) / 255f * 8f;
                def.lightG = color.getFloat(1) / 255f * 8f;
                def.lightB = color.getFloat(2) / 255f * 8f;
            }
            def.lightRadius = light.getFloat("radius_tiles", 3f) * BlockChunks.VOXELS_PER_TILE;
        }
        return def;
    }

    public static final class ModelDef {
        public String id = "";
        public String vox = "";
        public float sx = 1f;
        public float sy = 1f;
        public float sz = 1f;
        public float ox;
        public float oy;
        public float oz;
        public float px;
        public float py;
        public float pz;
        public boolean hasPivot;
    }

    public static final class RigDef {
        public String id = "";
        public final List<RigPart> parts = new ArrayList<>();
    }

    public static final class RigPart {
        public String model = "";
        public float ax;
        public float ay;
        public float az;
        public String joint = "";
        public float axisX;
        public float axisY;
        public float axisZ = 1f;
        public float degPerSec;
        public final Map<String, float[]> states = new LinkedHashMap<>();
        public final Set<String> hiddenIn = new LinkedHashSet<>();
    }

    public static final class PlaceableDef {
        public String id = "";
        public String model = "";
        public boolean blocksMovement;
        public boolean blocksSight;
        public boolean wall;
        /** floor, wall, or wall_face. Wall mounts use the facing as the outward normal. */
        public String placement = "floor";
        public String verb = "";
        public String state = "";
        /** Cover palette name from placement data, or the first cover name. */
        public String palette = "";
        public boolean light;
        public float lightR = 8f;
        public float lightG = 4.6f;
        public float lightB = 1.3f;
        public float lightRadius = 44f;
    }
}
