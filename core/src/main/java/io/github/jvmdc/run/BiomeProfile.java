package io.github.jvmdc.run;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import io.github.jvmdc.assets.AssetRoots;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** One biome's look and tables, loaded from {@code game_data/biomes/<id>.json}. */
public final class BiomeProfile {
    public final String id;
    public final String palettePath;
    public final String templatesDir;
    public final int[] ambientColor;
    public final double ambientIntensity;
    public final double fogRange;
    public final int[] fogColor;
    public final int monsterMinBudget;
    public final int monsterMaxBudget;
    public final double swarmChance;
    public final double ambushChance;
    public final Map<String, Integer> trapMix;
    public final double corridorWiringChance;
    public final String lootTableId;
    public final double breakableDensity;
    public final Set<String> diggableTiles;
    public final Set<String> hazardTiles;

    private BiomeProfile(String id, String palettePath, String templatesDir, int[] ambientColor,
            double ambientIntensity, double fogRange, int[] fogColor, int monsterMinBudget,
            int monsterMaxBudget, double swarmChance, double ambushChance,
            Map<String, Integer> trapMix, double corridorWiringChance, String lootTableId,
            double breakableDensity, Set<String> diggableTiles, Set<String> hazardTiles) {
        this.id = id;
        this.palettePath = palettePath;
        this.templatesDir = templatesDir;
        this.ambientColor = ambientColor.clone();
        this.ambientIntensity = ambientIntensity;
        this.fogRange = fogRange;
        this.fogColor = fogColor.clone();
        this.monsterMinBudget = monsterMinBudget;
        this.monsterMaxBudget = monsterMaxBudget;
        this.swarmChance = swarmChance;
        this.ambushChance = ambushChance;
        this.trapMix = Map.copyOf(trapMix);
        this.corridorWiringChance = corridorWiringChance;
        this.lootTableId = lootTableId;
        this.breakableDensity = breakableDensity;
        this.diggableTiles = Set.copyOf(diggableTiles);
        this.hazardTiles = Set.copyOf(hazardTiles);
    }

    public static BiomeProfile load(String biomeId) throws IOException {
        return load(AssetRoots.locate().repo.resolve("game_data").resolve("biomes")
                .resolve(biomeId + ".json"));
    }

    public static BiomeProfile load(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return parse(new JsonReader().parse(in));
        }
    }

    public static BiomeProfile fallback(String biomeId) {
        return new BiomeProfile(biomeId, "game_data/block_palette.json", "game_data/templates",
                new int[] {255, 255, 255}, 1.0, 0.0, new int[] {0, 0, 0},
                0, 0, 0.0, 0.0, Map.of(), 0.0, biomeId, 0.0, Set.of("WALL"), Set.of());
    }

    /** The biome palette file, or the shared default palette when the biome file is missing. */
    public Path paletteFile(Path repo) {
        Path candidate = repo.resolve(palettePath);
        if (Files.isRegularFile(candidate)) {
            return candidate;
        }
        return repo.resolve("game_data").resolve("block_palette.json");
    }

    /** Room template directory for this biome, relative to the repo root. */
    public Path templatesPath(Path repo) {
        return repo.resolve(templatesDir);
    }

    static BiomeProfile parse(JsonValue root) {
        String id = root.getString("id", "unknown");
        String palette = root.getString("palette", "game_data/block_palette.json");
        String templates = root.getString("templates", "game_data/templates");

        int[] ambientColor = new int[] {255, 255, 255};
        double ambientIntensity = 1.0;
        JsonValue ambient = root.get("ambient");
        if (ambient != null) {
            ambientColor = colorOr(ambient.get("color"), ambientColor);
            ambientIntensity = ambient.getDouble("intensity", 1.0);
        }
        double fogRange = 0.0;
        int[] fogColor = new int[] {0, 0, 0};
        JsonValue fog = root.get("fog");
        if (fog != null) {
            fogRange = fog.getDouble("range", 0.0);
            fogColor = colorOr(fog.get("color"), fogColor);
        }

        int monsterMin = 0;
        int monsterMax = 0;
        double swarm = 0.0;
        double ambush = 0.0;
        JsonValue monsters = root.get("monsters");
        if (monsters != null) {
            monsterMin = monsters.getInt("minBudget", 0);
            monsterMax = monsters.getInt("maxBudget", 0);
            swarm = monsters.getDouble("swarmChance", 0.0);
            ambush = monsters.getDouble("ambushChance", 0.0);
        }

        Map<String, Integer> trapMix = new LinkedHashMap<>();
        double wiring = 0.0;
        JsonValue traps = root.get("traps");
        if (traps != null) {
            JsonValue mix = traps.get("mix");
            if (mix != null) {
                for (JsonValue node = mix.child; node != null; node = node.next) {
                    trapMix.put(node.name, node.asInt());
                }
            }
            wiring = traps.getDouble("corridorWiringChance", 0.0);
        }

        String lootTable = id;
        double breakableDensity = 0.0;
        JsonValue loot = root.get("loot");
        if (loot != null) {
            lootTable = loot.getString("table", id);
            breakableDensity = loot.getDouble("breakableDensity", 0.0);
        }

        return new BiomeProfile(id, palette, templates, ambientColor, ambientIntensity, fogRange,
                fogColor, monsterMin, monsterMax, swarm, ambush, trapMix, wiring, lootTable,
                breakableDensity, stringSet(root.get("diggable")), stringSet(root.get("hazards")));
    }

    private static int[] colorOr(JsonValue node, int[] fallback) {
        if (node == null || node.size < 3) {
            return fallback;
        }
        return new int[] {node.getInt(0), node.getInt(1), node.getInt(2)};
    }

    private static Set<String> stringSet(JsonValue node) {
        Set<String> out = new LinkedHashSet<>();
        if (node != null) {
            for (JsonValue child = node.child; child != null; child = child.next) {
                out.add(child.asString());
            }
        }
        return out;
    }
}
