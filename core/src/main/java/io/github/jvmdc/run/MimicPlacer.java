package io.github.jvmdc.run;

import io.github.jvmdc.monster.MonsterTable;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;

import java.util.ArrayList;
import java.util.List;

/**
 * Some chests are mimics. Conversion walks the rolled chests in order and, with the caller's
 * chance, swaps a chest for a mimic carrying the same loot and a monster kind from the table.
 */
public final class MimicPlacer {
    private MimicPlacer() {
    }

    public record MimicSpot(int x, int y, String kindId, List<LootPlacer.PickupSpot> contents) {
    }

    public record Conversion(LootPlacer.Result result, List<MimicSpot> mimics) {
    }

    public static Conversion convert(LootPlacer.Result result, MonsterTable monsters, int depth,
            SeededRandom rng, double mimicChance) {
        List<LootPlacer.ChestLoot> chests = new ArrayList<>();
        List<MimicSpot> mimics = new ArrayList<>();
        for (LootPlacer.ChestLoot chest : result.chests()) {
            MonsterTable.Kind kind = rng.nextDouble() < mimicChance
                    ? monsters.roll(rng, depth) : null;
            if (kind == null) {
                chests.add(chest);
            } else {
                mimics.add(new MimicSpot(chest.x(), chest.y(), kind.id, chest.contents()));
            }
        }
        LootPlacer.Result updated = new LootPlacer.Result(result.pickups(), List.copyOf(chests));
        return new Conversion(updated, List.copyOf(mimics));
    }
}
