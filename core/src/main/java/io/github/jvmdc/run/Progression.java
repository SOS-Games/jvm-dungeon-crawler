package io.github.jvmdc.run;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import io.github.jvmdc.assets.AssetRoots;
import io.github.sosgames.engine.procgen.dungeon.common.SeedStreams;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The run's floor table, loaded from {@code game_data/progression.json}. Each region holds an
 * ordered list of floor slots; a slot is either procedural (`"layout"` template/accretion) or a
 * fixed floor (`"template"` id). Floors past the defined regions reuse the last region.
 */
public final class Progression {
    public final int floorsPerRegion;
    public final double secretExitChance;
    public final double darkChance;
    public final double timedThreatChance;
    public final double shopChance;
    public final double noExitChance;
    public final List<Region> regions;

    private Progression(int floorsPerRegion, double secretExitChance, double darkChance,
            double timedThreatChance, double shopChance, double noExitChance, List<Region> regions) {
        this.floorsPerRegion = floorsPerRegion;
        this.secretExitChance = secretExitChance;
        this.darkChance = darkChance;
        this.timedThreatChance = timedThreatChance;
        this.shopChance = shopChance;
        this.noExitChance = noExitChance;
        this.regions = List.copyOf(regions);
    }

    public static Progression load() throws IOException {
        return load(AssetRoots.locate().repo.resolve("game_data").resolve("progression.json"));
    }

    public static Progression load(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return parse(new JsonReader().parse(in));
        }
    }

    /** One accretion region, used when the authored table cannot be loaded. */
    public static Progression fallback() {
        Slot slot = new Slot("accretion", null, null, -1, -1, -1, -1, -1, -1,
                null, null, null, null, null, null, null, null);
        return new Progression(1, 0.0, 0.0, 0.0, 0.0, 0.0,
                List.of(new Region("fallback", "crypt", List.of(slot))));
    }

    /** Resolves one floor. Pure in (runSeed, floorIndex): modifier rolls use their own stream. */
    public FloorPlan plan(long runSeed, int floorIndex) {
        int regionIndex = Math.min(regions.size() - 1, floorIndex / floorsPerRegion);
        Region region = regions.get(regionIndex);
        int slotIndex = Math.min(region.floors.size() - 1, floorIndex % floorsPerRegion);
        Slot slot = region.floors.get(slotIndex);

        SeededRandom rng = SeedStreams.forStream(runSeed, "floor-modifiers", floorIndex);
        boolean secretBranch = rng.nextDouble() < chance(slot.secretExitChance, secretExitChance);
        boolean dark = rng.nextDouble() < chance(slot.darkChance, darkChance);
        boolean timedThreat = rng.nextDouble() < chance(slot.timedThreatChance, timedThreatChance);
        boolean shop = rng.nextDouble() < chance(slot.shopChance, shopChance);
        boolean noExit = rng.nextDouble() < chance(slot.noExitChance, noExitChance);
        if (slot.shop != null) {
            shop = slot.shop;
        }
        if (slot.noExit != null) {
            noExit = slot.noExit;
        }
        boolean boss = slot.boss != null ? slot.boss : slot.isFixed();
        String biome = slot.biome != null ? slot.biome : region.biome;
        return new FloorPlan(floorIndex, floorIndex, regionIndex, region.name, biome,
                slot.layout(), slot.templateId, slot.minRooms, slot.maxRooms, slot.subroomDepth,
                slot.trapBudget, slot.lootBudget, slot.monsterBudget,
                secretBranch, dark, timedThreat, shop, boss, noExit,
                SeedStreams.deriveSeed(runSeed, "floor", floorIndex));
    }

    private static double chance(Double override, double global) {
        return override != null ? override : global;
    }

    static Progression parse(JsonValue root) throws IOException {
        int floorsPerRegion = root.getInt("floorsPerRegion", 5);
        if (floorsPerRegion < 1) {
            throw new IOException("progression floorsPerRegion must be at least 1");
        }
        double secretExitChance = chanceValue(root, "secretExitChance");
        double darkChance = chanceValue(root, "darkChance");
        double timedThreatChance = chanceValue(root, "timedThreatChance");
        double shopChance = chanceValue(root, "shopChance");
        double noExitChance = chanceValue(root, "noExitChance");

        List<Region> regions = new ArrayList<>();
        JsonValue regionRows = root.get("regions");
        if (regionRows != null) {
            for (JsonValue node = regionRows.child; node != null; node = node.next) {
                regions.add(parseRegion(node));
            }
        }
        if (regions.isEmpty()) {
            throw new IOException("progression needs at least one region");
        }
        return new Progression(floorsPerRegion, secretExitChance, darkChance, timedThreatChance,
                shopChance, noExitChance, regions);
    }

    private static Region parseRegion(JsonValue node) throws IOException {
        String name = node.getString("name", "region");
        String biome = node.getString("biome", "crypt");
        List<Slot> floors = new ArrayList<>();
        JsonValue rows = node.get("floors");
        if (rows != null) {
            for (JsonValue row = rows.child; row != null; row = row.next) {
                floors.add(parseSlot(row));
            }
        }
        if (floors.isEmpty()) {
            throw new IOException("progression region '" + name + "' has no floors");
        }
        return new Region(name, biome, floors);
    }

    private static Slot parseSlot(JsonValue node) throws IOException {
        String layout = node.has("layout") ? node.getString("layout", null) : null;
        String templateId = node.has("template") ? node.getString("template", null) : null;
        if (layout == null && templateId == null) {
            throw new IOException("progression floor slot needs \"layout\" or \"template\"");
        }
        if (layout != null && !"template".equals(layout) && !"accretion".equals(layout)) {
            throw new IOException("unknown progression layout '" + layout + "'");
        }
        return new Slot(layout, templateId,
                node.has("biome") ? node.getString("biome", null) : null,
                node.getInt("minRooms", -1),
                node.getInt("maxRooms", -1),
                node.getInt("subroomDepth", -1),
                node.getInt("trapBudget", -1),
                node.getInt("lootBudget", -1),
                node.getInt("monsterBudget", -1),
                boolOrNull(node, "boss"),
                boolOrNull(node, "shop"),
                boolOrNull(node, "noExit"),
                doubleOrNull(node, "secretExitChance"),
                doubleOrNull(node, "darkChance"),
                doubleOrNull(node, "timedThreatChance"),
                doubleOrNull(node, "shopChance"),
                doubleOrNull(node, "noExitChance"));
    }

    private static double chanceValue(JsonValue node, String key) throws IOException {
        double value = node.getDouble(key, 0.0);
        return checkChance(key, value);
    }

    private static Double doubleOrNull(JsonValue node, String key) throws IOException {
        if (!node.has(key)) {
            return null;
        }
        return checkChance(key, node.getDouble(key, 0.0));
    }

    private static double checkChance(String key, double value) throws IOException {
        if (Double.isNaN(value) || value < 0.0 || value > 1.0) {
            throw new IOException("progression chance '" + key + "' must be within 0..1");
        }
        return value;
    }

    private static Boolean boolOrNull(JsonValue node, String key) {
        return node.has(key) ? node.getBoolean(key, false) : null;
    }

    public static final class Region {
        public final String name;
        public final String biome;
        public final List<Slot> floors;

        Region(String name, String biome, List<Slot> floors) {
            this.name = name;
            this.biome = biome;
            this.floors = List.copyOf(floors);
        }
    }

    public static final class Slot {
        private final String layout;
        public final String templateId;
        public final String biome;
        public final int minRooms;
        public final int maxRooms;
        public final int subroomDepth;
        public final int trapBudget;
        public final int lootBudget;
        public final int monsterBudget;
        public final Boolean boss;
        public final Boolean shop;
        public final Boolean noExit;
        public final Double secretExitChance;
        public final Double darkChance;
        public final Double timedThreatChance;
        public final Double shopChance;
        public final Double noExitChance;

        Slot(String layout, String templateId, String biome, int minRooms, int maxRooms,
                int subroomDepth, int trapBudget, int lootBudget, int monsterBudget,
                Boolean boss, Boolean shop, Boolean noExit, Double secretExitChance,
                Double darkChance, Double timedThreatChance, Double shopChance, Double noExitChance) {
            this.layout = layout;
            this.templateId = templateId;
            this.biome = biome;
            this.minRooms = minRooms;
            this.maxRooms = maxRooms;
            this.subroomDepth = subroomDepth;
            this.trapBudget = trapBudget;
            this.lootBudget = lootBudget;
            this.monsterBudget = monsterBudget;
            this.boss = boss;
            this.shop = shop;
            this.noExit = noExit;
            this.secretExitChance = secretExitChance;
            this.darkChance = darkChance;
            this.timedThreatChance = timedThreatChance;
            this.shopChance = shopChance;
            this.noExitChance = noExitChance;
        }

        public String layout() {
            return templateId != null ? "fixed" : layout;
        }

        public boolean isFixed() {
            return templateId != null;
        }
    }
}
