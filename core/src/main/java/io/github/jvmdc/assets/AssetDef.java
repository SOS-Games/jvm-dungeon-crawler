package io.github.jvmdc.assets;

import com.badlogic.gdx.utils.JsonValue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One custom asset parsed from its JSON definition. The JSON is read once at
 * load time and kept as {@link #rawJson}; later systems read the typed views
 * built here instead of walking the tree again.
 */
public final class AssetDef {
    public final String id;
    public final String category;
    public final Path jsonPath;
    public final Path folder;
    public final String units;
    public final float scale;
    public final String licence;
    public final String license;
    public final String credit;
    public final String source;
    public final String sourceModelId;
    /** The {@code placeable} object, kept as a JsonValue, or null when absent. */
    public final JsonValue gameplayData;
    public final Map<String, float[]> attachPoints;
    public final String paletteSet;
    public final Map<String, JsonValue> tonePalettes;
    public final PaletteDef palette;
    public final BodyDef body;
    public final float[] skeletonAttr;
    public final JsonValue skeletonJson;
    public final JsonValue pivots;
    public final JsonValue states;
    public final JsonValue rawJson;
    public final List<PartDef> parts;

    public AssetDef(JsonValue root, String category, Path jsonPath) {
        this.rawJson = root;
        this.category = category;
        this.jsonPath = jsonPath;
        this.folder = jsonPath == null ? null : jsonPath.getParent();
        String folderName = this.folder == null ? "" : this.folder.getFileName().toString();
        String rawId = root == null ? null : root.getString("id", null);
        this.id = rawId == null || rawId.isBlank() ? category + "." + folderName : rawId;
        this.units = root == null ? "" : root.getString("units", "");
        this.scale = root == null ? 1f / 11f : root.getFloat("scale", 1f / 11f);
        this.license = root == null ? null : root.getString("license", null);
        this.credit = root == null ? null : root.getString("credit", null);
        this.source = root == null ? null : root.getString("source", null);
        this.licence = joinLicence(this.license, this.credit, this.source);
        this.sourceModelId = root == null ? null : root.getString("source_model_id", null);
        JsonValue placeable = root == null ? null : root.get("placeable");
        this.gameplayData = isMissing(placeable) ? null : placeable;
        this.attachPoints = readAttachPoints(this.gameplayData);
        this.paletteSet = root == null ? null : root.getString("palette_set", null);
        JsonValue paletteNode = root == null ? null : root.get("palette");
        this.tonePalettes = readTonePalettes(paletteNode);
        this.palette = PaletteDef.parse(paletteNode);
        JsonValue bodyNode = root == null ? null : root.get("body");
        this.body = isMissing(bodyNode) || !bodyNode.isObject() ? null : BodyDef.parse(bodyNode);
        JsonValue skeleton = root == null ? null : root.get("skeleton_attr");
        this.skeletonJson = isMissing(skeleton) ? null : skeleton;
        this.skeletonAttr = flattenSkeleton(this.skeletonJson);
        this.pivots = root == null || isMissing(root.get("pivots")) ? null : root.get("pivots");
        this.states = root == null || isMissing(root.get("states")) ? null : root.get("states");
        this.parts = readParts(root == null ? null : root.get("parts"));
    }

    /** Parts with a file, minus the ones hidden in {@code state}. A null or blank state keeps every part. */
    public List<PartDef> visibleParts(String state) {
        boolean all = state == null || state.isBlank();
        List<PartDef> visible = new ArrayList<>();
        for (PartDef part : parts) {
            if (part.file == null) {
                continue;
            }
            if (!all && part.isHiddenIn(state)) {
                continue;
            }
            visible.add(part);
        }
        return visible;
    }

    /**
     * Slot swap for a named cover palette: shared colours under the named
     * palette, the named palette winning per slot. Unknown names give an
     * empty map. Returned arrays are copies.
     */
    public Map<Integer, int[]> paletteSwap(String name) {
        Map<Integer, int[]> swap = new LinkedHashMap<>();
        if (name == null || palette == null) {
            return swap;
        }
        Map<Integer, int[]> named = palette.namedPalettes.get(name);
        if (named == null) {
            named = palette.namedPalettes.get(name.toLowerCase(Locale.ROOT));
        }
        if (named == null) {
            return swap;
        }
        for (Map.Entry<Integer, int[]> entry : palette.sharedColors.entrySet()) {
            swap.put(entry.getKey(), entry.getValue().clone());
        }
        for (Map.Entry<Integer, int[]> entry : named.entrySet()) {
            swap.put(entry.getKey(), entry.getValue().clone());
        }
        return swap;
    }

    public String getId() {
        return id;
    }

    public String getCategory() {
        return category;
    }

    public Path getJsonPath() {
        return jsonPath;
    }

    public Path getFolder() {
        return folder;
    }

    public String getUnits() {
        return units;
    }

    public float getScale() {
        return scale;
    }

    public String getLicence() {
        return licence;
    }

    public JsonValue getGameplayData() {
        return gameplayData;
    }

    public Map<String, float[]> getAttachPoints() {
        return attachPoints;
    }

    public String getPaletteSet() {
        return paletteSet;
    }

    public Map<String, JsonValue> getTonePalettes() {
        return tonePalettes;
    }

    public PaletteDef getPalette() {
        return palette;
    }

    public BodyDef getBody() {
        return body;
    }

    public float[] getSkeletonAttr() {
        return skeletonAttr;
    }

    public List<PartDef> getParts() {
        return parts;
    }

    static boolean isMissing(JsonValue node) {
        return node == null || !(node.isObject() || node.isArray() || node.isNumber() || node.isString() || node.isBoolean());
    }

    private static String joinLicence(String... values) {
        StringBuilder joined = new StringBuilder();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            if (joined.length() > 0) {
                joined.append(" | ");
            }
            joined.append(value);
        }
        return joined.toString();
    }

    private static Map<String, float[]> readAttachPoints(JsonValue placeable) {
        Map<String, float[]> points = new LinkedHashMap<>();
        if (placeable == null) {
            return points;
        }
        JsonValue attach = placeable.get("attach");
        if (attach == null || !attach.isObject()) {
            return points;
        }
        for (JsonValue child = attach.child; child != null; child = child.next) {
            if (child.name == null) {
                continue;
            }
            if (child.isArray()) {
                points.put(child.name, floatArray(child));
            } else if (child.isObject()) {
                points.put(child.name, floatArray(child.get("pos")));
            }
        }
        return points;
    }

    private static final Set<String> NON_TONE_PALETTE_KEYS =
            Set.of("cover_indices", "cover_palettes", "shared_colors", "rules", "colors");

    private static Map<String, JsonValue> readTonePalettes(JsonValue paletteNode) {
        Map<String, JsonValue> tones = new LinkedHashMap<>();
        if (paletteNode == null || !paletteNode.isObject()) {
            return tones;
        }
        for (JsonValue child = paletteNode.child; child != null; child = child.next) {
            if (child.name == null || NON_TONE_PALETTE_KEYS.contains(child.name)) {
                continue;
            }
            if (isRgbArray(child) || isRgbArrayList(child)) {
                tones.put(child.name, child);
            }
        }
        return tones;
    }

    static boolean isRgbArray(JsonValue node) {
        if (node == null || !node.isArray() || node.size != 3) {
            return false;
        }
        for (JsonValue child = node.child; child != null; child = child.next) {
            if (!child.isNumber()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isRgbArrayList(JsonValue node) {
        if (node == null || !node.isArray() || node.size == 0) {
            return false;
        }
        for (JsonValue child = node.child; child != null; child = child.next) {
            if (!isRgbArray(child)) {
                return false;
            }
        }
        return true;
    }

    static int[] rgb(JsonValue node) {
        int[] rgb = new int[3];
        if (node == null || !node.isArray()) {
            return rgb;
        }
        int i = 0;
        for (JsonValue child = node.child; child != null && i < 3; child = child.next, i++) {
            rgb[i] = child.isNumber() ? child.asInt() : 0;
        }
        return rgb;
    }

    static Map<Integer, int[]> slotMap(JsonValue node) {
        Map<Integer, int[]> slots = new LinkedHashMap<>();
        if (node == null || !node.isObject()) {
            return slots;
        }
        for (JsonValue child = node.child; child != null; child = child.next) {
            if (child.name == null || !child.isArray()) {
                continue;
            }
            try {
                slots.put(Integer.parseInt(child.name.trim()), rgb(child));
            } catch (NumberFormatException ignored) {
                // Non-numeric slot names are not palette slots.
            }
        }
        return slots;
    }

    static float[] floatArray(JsonValue node) {
        if (node == null || !node.isArray()) {
            return new float[0];
        }
        float[] values = new float[node.size];
        int i = 0;
        for (JsonValue child = node.child; child != null && i < values.length; child = child.next, i++) {
            values[i] = child.isNumber() ? child.asFloat() : 0f;
        }
        return values;
    }

    static float[] floatArrayOrNull(JsonValue node) {
        if (node == null || !node.isArray()) {
            return null;
        }
        return floatArray(node);
    }

    static int[] intArray(JsonValue node) {
        if (node == null || !node.isArray()) {
            return new int[0];
        }
        int[] values = new int[node.size];
        int i = 0;
        for (JsonValue child = node.child; child != null && i < values.length; child = child.next, i++) {
            values[i] = child.isNumber() ? child.asInt() : 0;
        }
        return values;
    }

    private static float[] flattenSkeleton(JsonValue skeleton) {
        if (skeleton == null || !skeleton.isObject()) {
            return new float[0];
        }
        List<Float> flat = new ArrayList<>();
        for (JsonValue child = skeleton.child; child != null; child = child.next) {
            if (child.name == null || child.name.startsWith("_")) {
                continue;
            }
            if (child.isArray()) {
                for (JsonValue item = child.child; item != null; item = item.next) {
                    if (item.isNumber()) {
                        flat.add(item.asFloat());
                    }
                }
            } else if (child.isNumber()) {
                flat.add(child.asFloat());
            }
        }
        float[] values = new float[flat.size()];
        for (int i = 0; i < flat.size(); i++) {
            values[i] = flat.get(i);
        }
        return values;
    }

    private List<PartDef> readParts(JsonValue partsNode) {
        List<PartDef> parsed = new ArrayList<>();
        if (partsNode == null || !partsNode.isArray()) {
            return parsed;
        }
        for (JsonValue child = partsNode.child; child != null; child = child.next) {
            if (child.isObject()) {
                parsed.add(PartDef.parse(child, folder, scale));
            }
        }
        return parsed;
    }

    /** Cover and shared palette slots from the asset {@code palette} object. */
    public static final class PaletteDef {
        public final int[] coverIndices;
        public final Map<Integer, int[]> sharedColors;
        public final Map<String, Map<Integer, int[]>> namedPalettes;

        private PaletteDef(int[] coverIndices, Map<Integer, int[]> sharedColors,
                Map<String, Map<Integer, int[]>> namedPalettes) {
            this.coverIndices = coverIndices;
            this.sharedColors = sharedColors;
            this.namedPalettes = namedPalettes;
        }

        static PaletteDef parse(JsonValue paletteNode) {
            if (paletteNode == null || !paletteNode.isObject()) {
                return new PaletteDef(new int[0], new LinkedHashMap<>(), new LinkedHashMap<>());
            }
            Map<String, Map<Integer, int[]>> named = new LinkedHashMap<>();
            JsonValue covers = paletteNode.get("cover_palettes");
            if (covers != null && covers.isObject()) {
                for (JsonValue child = covers.child; child != null; child = child.next) {
                    if (child.name != null) {
                        named.put(child.name.toLowerCase(Locale.ROOT), slotMap(child));
                    }
                }
            }
            JsonValue colors = paletteNode.get("colors");
            if (colors != null && colors.isObject()) {
                Map<Integer, int[]> defaults = slotMap(colors);
                if (!defaults.isEmpty()) {
                    named.putIfAbsent("default", defaults);
                }
            }
            return new PaletteDef(intArray(paletteNode.get("cover_indices")),
                    slotMap(paletteNode.get("shared_colors")), named);
        }

        public int[] getCoverIndices() {
            return coverIndices;
        }

        public Map<Integer, int[]> getSharedColors() {
            return sharedColors;
        }

        public Map<String, Map<Integer, int[]>> getNamedPalettes() {
            return namedPalettes;
        }
    }

    /** Figure family, species, and body type for npc assets. */
    public static final class BodyDef {
        public final String family;
        public final String species;
        public final String bodyType;

        private BodyDef(String family, String species, String bodyType) {
            this.family = family;
            this.species = species;
            this.bodyType = bodyType;
        }

        static BodyDef parse(JsonValue node) {
            return new BodyDef(node.getString("family", null), node.getString("species", null),
                    node.getString("body_type", null));
        }

        public String getFamily() {
            return family;
        }

        public String getSpecies() {
            return species;
        }

        public String getBodyType() {
            return bodyType;
        }
    }

    /** A named attach point on a part: position and direction in model voxels. */
    public static final class AttachDef {
        public final float[] pos;
        public final float[] dir;

        public AttachDef(float[] pos, float[] dir) {
            this.pos = pos == null ? new float[0] : pos;
            this.dir = dir == null ? new float[0] : dir;
        }

        public float[] getPos() {
            return pos;
        }

        public float[] getDir() {
            return dir;
        }
    }

    /** How a part moves: rotate, translate, or spin, with named state values. */
    public static final class JointDef {
        public final String type;
        public final float[] axis;
        public final float[] hinge;
        public final float degPerSec;
        public final Map<String, float[]> states;

        private JointDef(String type, float[] axis, float[] hinge, float degPerSec,
                Map<String, float[]> states) {
            this.type = type;
            this.axis = axis;
            this.hinge = hinge;
            this.degPerSec = degPerSec;
            this.states = states;
        }

        static JointDef parse(JsonValue node) {
            Map<String, float[]> states = new LinkedHashMap<>();
            JsonValue statesNode = node.get("states");
            if (statesNode != null && statesNode.isObject()) {
                for (JsonValue child = statesNode.child; child != null; child = child.next) {
                    if (child.name == null) {
                        continue;
                    }
                    String key = child.name.toLowerCase(Locale.ROOT);
                    if (child.isNumber()) {
                        states.put(key, new float[] {child.asFloat()});
                    } else if (child.isArray()) {
                        states.put(key, floatArray(child));
                    }
                }
            }
            return new JointDef(node.getString("type", ""), floatArrayOrNull(node.get("axis")),
                    floatArrayOrNull(node.get("hinge")), node.getFloat("deg_per_sec", 0f), states);
        }

        public String getType() {
            return type;
        }

        public float[] getAxis() {
            return axis;
        }

        public float[] getHinge() {
            return hinge;
        }

        public float getDegPerSec() {
            return degPerSec;
        }

        public Map<String, float[]> getStates() {
            return states;
        }
    }

    /** One entry from the asset {@code parts} list. */
    public static final class PartDef {
        public final String name;
        public final String file;
        public final Path resolvedPath;
        public final int[] size;
        public final float[] offset;
        public final float[] at;
        public final float[] pivot;
        public final float scale;
        public final boolean emissive;
        public final String anim;
        public final String modelId;
        public final String slot;
        public final String kind;
        public final boolean mirror;
        public final Map<String, AttachDef> attaches;
        public final JointDef joint;
        public final Set<String> hiddenIn;

        private PartDef(String name, String file, Path resolvedPath, int[] size, float[] offset, float[] at,
                float[] pivot, float scale, boolean emissive, String anim, String modelId, String slot,
                String kind, boolean mirror, Map<String, AttachDef> attaches, JointDef joint,
                Set<String> hiddenIn) {
            this.name = name;
            this.file = file;
            this.resolvedPath = resolvedPath;
            this.size = size;
            this.offset = offset;
            this.at = at;
            this.pivot = pivot;
            this.scale = scale;
            this.emissive = emissive;
            this.anim = anim;
            this.modelId = modelId;
            this.slot = slot;
            this.kind = kind;
            this.mirror = mirror;
            this.attaches = attaches;
            this.joint = joint;
            this.hiddenIn = hiddenIn;
        }

        static PartDef parse(JsonValue node, Path folder, float assetScale) {
            String file = node.getString("file", null);
            String slot = node.getString("slot", null);
            String name = node.getString("name", null);
            if (name == null) {
                name = slot;
            }
            if (name == null && file != null) {
                name = file.endsWith(".vox") ? file.substring(0, file.length() - ".vox".length()) : file;
            }
            Map<String, AttachDef> attaches = new LinkedHashMap<>();
            JsonValue attachNode = node.get("attach");
            if (attachNode != null && attachNode.isObject()) {
                for (JsonValue child = attachNode.child; child != null; child = child.next) {
                    if (child.name == null) {
                        continue;
                    }
                    if (child.isObject()) {
                        attaches.put(child.name, new AttachDef(floatArray(child.get("pos")),
                                floatArray(child.get("dir"))));
                    } else if (child.isArray()) {
                        attaches.put(child.name, new AttachDef(floatArray(child), new float[0]));
                    }
                }
            }
            JsonValue jointNode = node.get("joint");
            JointDef joint = jointNode != null && jointNode.isObject() ? JointDef.parse(jointNode) : null;
            Set<String> hidden = new LinkedHashSet<>();
            JsonValue hiddenNode = node.get("hidden_in");
            if (hiddenNode != null && hiddenNode.isArray()) {
                for (JsonValue child = hiddenNode.child; child != null; child = child.next) {
                    if (child.isString()) {
                        hidden.add(child.asString().toLowerCase(Locale.ROOT));
                    }
                }
            }
            return new PartDef(name, file, file == null || folder == null ? null : folder.resolve(file),
                    intArray(node.get("size")), floatArray(node.get("offset")), floatArray(node.get("at")),
                    floatArrayOrNull(node.get("pivot")), node.getFloat("scale", assetScale),
                    node.getBoolean("emissive", false), node.getString("anim", null),
                    node.getString("model_id", null), slot, node.getString("kind", null),
                    node.getBoolean("mirror", false), attaches, joint, hidden);
        }

        /** Exact case-insensitive match only; substrings never count. */
        public boolean isHiddenIn(String state) {
            return state != null && hiddenIn.contains(state.toLowerCase(Locale.ROOT));
        }

        public String getName() {
            return name;
        }

        public String getFile() {
            return file;
        }

        public Path getResolvedPath() {
            return resolvedPath;
        }

        public int[] getSize() {
            return size;
        }

        public float[] getOffset() {
            return offset;
        }

        public float[] getAt() {
            return at;
        }

        public float[] getPivot() {
            return pivot;
        }

        public float getScale() {
            return scale;
        }

        public boolean isEmissive() {
            return emissive;
        }

        public String getAnim() {
            return anim;
        }

        public String getModelId() {
            return modelId;
        }

        public String getSlot() {
            return slot;
        }

        public String getKind() {
            return kind;
        }

        public boolean isMirror() {
            return mirror;
        }

        public Map<String, AttachDef> getAttaches() {
            return attaches;
        }

        public JointDef getJoint() {
            return joint;
        }

        public Set<String> getHiddenIn() {
            return hiddenIn;
        }
    }
}
