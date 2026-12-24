package io.github.jvmdc.run;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import io.github.jvmdc.assets.AssetRoots;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Weighted loot tables from {@code game_data/loot_tables.json}. Each entry is either an item
 * (with a count range) or a gold amount range. Rolls draw from the caller's seeded stream.
 */
public final class LootTable {
    /** One roll outcome: an item stack, or gold, never both. */
    public record Roll(String itemId, int count, int gold) {
    }

    private static final class Entry {
        final String itemId;
        final int goldMin;
        final int goldMax;
        final int weight;
        final int countMin;
        final int countMax;

        Entry(String itemId, int goldMin, int goldMax, int weight, int countMin, int countMax) {
            this.itemId = itemId;
            this.goldMin = goldMin;
            this.goldMax = goldMax;
            this.weight = weight;
            this.countMin = countMin;
            this.countMax = countMax;
        }
    }

    private final Map<String, List<Entry>> tables;

    private LootTable(Map<String, List<Entry>> tables) {
        this.tables = tables;
    }

    public static LootTable load() throws IOException {
        return load(AssetRoots.locate().repo.resolve("game_data").resolve("loot_tables.json"));
    }

    public static LootTable load(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return parse(new JsonReader().parse(in));
        }
    }

    static LootTable parse(JsonValue root) throws IOException {
        Map<String, List<Entry>> tables = new LinkedHashMap<>();
        JsonValue tablesNode = root.get("tables");
        if (tablesNode != null) {
            for (JsonValue tableNode = tablesNode.child; tableNode != null; tableNode = tableNode.next) {
                List<Entry> entries = new ArrayList<>();
                JsonValue rolls = tableNode.get("rolls");
                if (rolls != null) {
                    for (JsonValue node = rolls.child; node != null; node = node.next) {
                        entries.add(parseEntry(tableNode.name, node));
                    }
                }
                tables.put(tableNode.name, List.copyOf(entries));
            }
        }
        if (tables.isEmpty()) {
            throw new IOException("loot_tables.json defines no tables");
        }
        return new LootTable(tables);
    }

    private static Entry parseEntry(String tableId, JsonValue node) throws IOException {
        int weight = node.getInt("weight", 1);
        if (weight < 1) {
            throw new IOException("loot table '" + tableId + "' entry weight must be at least 1");
        }
        if (node.has("gold")) {
            JsonValue gold = node.get("gold");
            int min = gold.size > 0 ? gold.getInt(0) : 1;
            int max = gold.size > 1 ? gold.getInt(1) : min;
            if (min < 0 || max < min) {
                throw new IOException("loot table '" + tableId + "' gold range is invalid");
            }
            return new Entry(null, min, max, weight, 1, 1);
        }
        String itemId = node.getString("item", null);
        if (itemId == null) {
            throw new IOException("loot table '" + tableId + "' entry needs \"item\" or \"gold\"");
        }
        int countMin = node.getInt("countMin", 1);
        int countMax = node.getInt("countMax", countMin);
        if (countMin < 1 || countMax < countMin) {
            throw new IOException("loot table '" + tableId + "' entry for '" + itemId
                    + "' has an invalid count range");
        }
        return new Entry(itemId, 0, 0, weight, countMin, countMax);
    }

    /** Rolls {@code rolls} entries from a table. */
    public List<Roll> roll(String tableId, SeededRandom rng, int rolls) {
        List<Entry> entries = requireTable(tableId);
        List<Roll> out = new ArrayList<>(Math.max(0, rolls));
        for (int i = 0; i < rolls; i++) {
            Entry entry = pick(entries, rng);
            out.add(entry.itemId != null
                    ? new Roll(entry.itemId, countIn(entry, rng), 0)
                    : new Roll(null, 0, amountIn(entry, rng)));
        }
        return out;
    }

    /** One gold amount from the table's gold entries (1–10 when the table has none). */
    public int rollGoldAmount(String tableId, SeededRandom rng) {
        List<Entry> gold = new ArrayList<>();
        for (Entry entry : requireTable(tableId)) {
            if (entry.itemId == null) {
                gold.add(entry);
            }
        }
        if (gold.isEmpty()) {
            return rng.nextInt(1, 11);
        }
        return amountIn(pick(gold, rng), rng);
    }

    private List<Entry> requireTable(String tableId) {
        List<Entry> entries = tables.get(tableId);
        if (entries == null || entries.isEmpty()) {
            throw new IllegalArgumentException("unknown loot table '" + tableId + "'");
        }
        return entries;
    }

    private static Entry pick(List<Entry> entries, SeededRandom rng) {
        int total = 0;
        for (Entry entry : entries) {
            total += entry.weight;
        }
        int roll = rng.nextInt(total);
        int seen = 0;
        for (Entry entry : entries) {
            seen += entry.weight;
            if (roll < seen) {
                return entry;
            }
        }
        return entries.get(entries.size() - 1);
    }

    private static int countIn(Entry entry, SeededRandom rng) {
        return entry.countMax <= entry.countMin
                ? entry.countMin
                : rng.nextInt(entry.countMin, entry.countMax + 1);
    }

    private static int amountIn(Entry entry, SeededRandom rng) {
        return entry.goldMax <= entry.goldMin
                ? entry.goldMin
                : rng.nextInt(entry.goldMin, entry.goldMax + 1);
    }
}
