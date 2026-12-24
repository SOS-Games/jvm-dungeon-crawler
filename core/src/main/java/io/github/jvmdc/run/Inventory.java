package io.github.jvmdc.run;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** What the runner carries between floors: item counts, gold, and the keys they hold. */
public final class Inventory {
    private final Map<String, Integer> items = new LinkedHashMap<>();
    private final Set<String> keys = new LinkedHashSet<>();
    private int gold;

    public void addItem(String itemId, int count) {
        if (count <= 0) {
            return;
        }
        items.merge(itemId, count, Integer::sum);
    }

    public void addGold(int amount) {
        if (amount > 0) {
            gold += amount;
        }
    }

    /** Removes items when the full count is held. Returns false and changes nothing otherwise. */
    public boolean removeItem(String itemId, int amount) {
        int held = count(itemId);
        if (amount <= 0 || held < amount) {
            return false;
        }
        if (held == amount) {
            items.remove(itemId);
        } else {
            items.put(itemId, held - amount);
        }
        return true;
    }

    /** Spends gold when the purse covers it. */
    public boolean spendGold(int amount) {
        if (amount < 0 || gold < amount) {
            return false;
        }
        gold -= amount;
        return true;
    }

    public void addKey(String lockId) {
        if (lockId != null && !lockId.isEmpty()) {
            keys.add(lockId);
        }
    }

    public int count(String itemId) {
        return items.getOrDefault(itemId, 0);
    }

    public int gold() {
        return gold;
    }

    public boolean hasKey(String lockId) {
        return keys.contains(lockId);
    }

    /** Key ids held, in the shape {@code DoorLogic.interact} expects. */
    public Set<String> keys() {
        return Collections.unmodifiableSet(keys);
    }

    public Map<String, Integer> items() {
        return Collections.unmodifiableMap(items);
    }

    /** Takes a placed pickup into the inventory. */
    public void collect(LootPlacer.PickupSpot spot) {
        if (spot.gold() > 0) {
            addGold(spot.gold());
        }
        if ("key".equals(spot.itemId())) {
            addKey(spot.lockId());
        } else if (spot.itemId() != null && !spot.itemId().isEmpty()) {
            addItem(spot.itemId(), spot.count());
        }
    }
}
