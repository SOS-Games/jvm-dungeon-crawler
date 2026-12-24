package io.github.jvmdc.run;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import io.github.jvmdc.assets.AssetRoots;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Item definitions from {@code game_data/items.json}. */
public final class ItemCatalog {
    /** One item definition. Numbers default to 0 when the authored entry omits them. */
    public static final class ItemDef {
        public final String id;
        public final String name;
        public final ItemKind kind;
        public final int value;
        public final int heal;
        public final int damage;
        public final int armor;
        public final boolean stackable;

        ItemDef(String id, String name, ItemKind kind, int value, int heal, int damage, int armor,
                boolean stackable) {
            this.id = id;
            this.name = name;
            this.kind = kind;
            this.value = value;
            this.heal = heal;
            this.damage = damage;
            this.armor = armor;
            this.stackable = stackable;
        }
    }

    private final Map<String, ItemDef> defs;

    private ItemCatalog(Map<String, ItemDef> defs) {
        this.defs = Map.copyOf(defs);
    }

    public static ItemCatalog load() throws IOException {
        return load(AssetRoots.locate().repo.resolve("game_data").resolve("items.json"));
    }

    public static ItemCatalog load(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return parse(new JsonReader().parse(in));
        }
    }

    static ItemCatalog parse(JsonValue root) throws IOException {
        Map<String, ItemDef> defs = new LinkedHashMap<>();
        JsonValue items = root.get("items");
        if (items != null) {
            for (JsonValue node = items.child; node != null; node = node.next) {
                String id = node.name;
                ItemKind kind;
                try {
                    kind = ItemKind.valueOf(node.getString("kind", "MISC"));
                } catch (IllegalArgumentException ex) {
                    throw new IOException("item '" + id + "' has unknown kind '"
                            + node.getString("kind", "") + "'", ex);
                }
                defs.put(id, new ItemDef(id, node.getString("name", id), kind,
                        node.getInt("value", 0), node.getInt("heal", 0),
                        node.getInt("damage", 0), node.getInt("armor", 0),
                        node.getBoolean("stackable", false)));
            }
        }
        if (defs.isEmpty()) {
            throw new IOException("items.json defines no items");
        }
        return new ItemCatalog(defs);
    }

    /** The definition for an id, or null when the catalog does not know it. */
    public ItemDef get(String id) {
        return defs.get(id);
    }

    public boolean knows(String id) {
        return defs.containsKey(id);
    }

    public List<ItemDef> defs() {
        return new ArrayList<>(defs.values());
    }
}
