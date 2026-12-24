package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A shopkeeper's stock and purse. Stock is rolled from a loot table at a markup over item
 * values; buying spends gold, selling pays half the item's value back.
 */
public final class Shop {
    /** One stocked item and its price. Count drops as the player buys. */
    public static final class StockEntry {
        public final String itemId;
        public final int price;
        public int count;

        StockEntry(String itemId, int price, int count) {
            this.itemId = itemId;
            this.price = price;
            this.count = count;
        }
    }

    private final List<StockEntry> stock = new ArrayList<>();
    private final ItemCatalog catalog;

    private Shop(ItemCatalog catalog) {
        this.catalog = catalog;
    }

    public static Shop open(LootTable tables, String tableId, ItemCatalog catalog,
            SeededRandom rng, double markup, int rolls) {
        Shop shop = new Shop(catalog);
        Map<String, StockEntry> byItem = new LinkedHashMap<>();
        for (LootTable.Roll roll : tables.roll(tableId, rng, rolls)) {
            if (roll.itemId() == null) {
                continue;
            }
            ItemCatalog.ItemDef def = catalog.get(roll.itemId());
            if (def == null) {
                continue;
            }
            StockEntry entry = byItem.get(roll.itemId());
            if (entry == null) {
                int price = Math.max(1, (int) Math.round(def.value * markup));
                entry = new StockEntry(roll.itemId(), price, 0);
                byItem.put(roll.itemId(), entry);
            }
            entry.count += roll.count();
        }
        shop.stock.addAll(byItem.values());
        return shop;
    }

    public List<StockEntry> stock() {
        return List.copyOf(stock);
    }

    /** Sells one stocked item. False when out of stock or short on gold. */
    public boolean buy(Inventory inventory, String itemId) {
        for (StockEntry entry : stock) {
            if (entry.itemId.equals(itemId) && entry.count > 0) {
                if (!inventory.spendGold(entry.price)) {
                    return false;
                }
                entry.count--;
                inventory.addItem(itemId, 1);
                return true;
            }
        }
        return false;
    }

    /** Buys one item back at half value. False when the player does not hold it. */
    public boolean sell(Inventory inventory, String itemId) {
        ItemCatalog.ItemDef def = catalog.get(itemId);
        if (def == null) {
            return false;
        }
        if (!inventory.removeItem(itemId, 1)) {
            return false;
        }
        inventory.addGold(Math.max(1, def.value / 2));
        return true;
    }
}
