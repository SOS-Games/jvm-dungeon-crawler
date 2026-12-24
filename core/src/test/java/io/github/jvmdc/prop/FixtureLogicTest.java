package io.github.jvmdc.prop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.run.PlayerState;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;
import org.junit.jupiter.api.Test;

class FixtureLogicTest {
    @Test
    void fountainHealsPoisonsCuresAndCoolsDown() {
        PlayerState player = new PlayerState();
        player.hurt(15);
        Fixture fountain = fixture(FixtureKind.FOUNTAIN);

        FixtureLogic.Result result = FixtureLogic.use(fountain, player, new SeededRandom(1L));
        assertTrue(result.outcome() == FixtureLogic.Outcome.HEALED
                || result.outcome() == FixtureLogic.Outcome.POISONED
                || result.outcome() == FixtureLogic.Outcome.CURED);
        assertTrue(fountain.cooldown > 0);
        assertEquals(FixtureLogic.Outcome.REFUSED,
                FixtureLogic.use(fountain, player, new SeededRandom(2L)).outcome());

        for (int i = 0; i < 50; i++) {
            FixtureLogic.tick(fountain);
        }
        assertEquals(0, fountain.cooldown);
    }

    @Test
    void fountainOutcomesAreSeeded() {
        PlayerState first = new PlayerState();
        PlayerState second = new PlayerState();
        first.hurt(10);
        second.hurt(10);
        FixtureLogic.Result a = FixtureLogic.use(fixture(FixtureKind.FOUNTAIN), first,
                new SeededRandom(42L));
        FixtureLogic.Result b = FixtureLogic.use(fixture(FixtureKind.FOUNTAIN), second,
                new SeededRandom(42L));
        assertEquals(a.outcome(), b.outcome());
        assertEquals(first.hp, second.hp);
        assertEquals(first.poisoned, second.poisoned);
    }

    @Test
    void altarBlessesAlignedAndCursesOthers() {
        Fixture altar = fixture(FixtureKind.ALTAR);
        altar.alignment = 1;

        PlayerState aligned = new PlayerState();
        aligned.alignment = 1;
        aligned.cursed = true;
        aligned.poisoned = true;
        FixtureLogic.Result blessed = FixtureLogic.use(altar, aligned, new SeededRandom(1L));
        assertEquals(FixtureLogic.Outcome.BLESSED, blessed.outcome());
        assertFalse(aligned.cursed);
        assertFalse(aligned.poisoned);

        PlayerState hostile = new PlayerState();
        hostile.alignment = -1;
        FixtureLogic.Result cursed = FixtureLogic.use(altar, hostile, new SeededRandom(1L));
        assertEquals(FixtureLogic.Outcome.CURSED, cursed.outcome());
        assertTrue(hostile.cursed);
    }

    @Test
    void bedrollRestsAndMends() {
        PlayerState player = new PlayerState();
        player.hurt(12);
        player.poisoned = true;
        FixtureLogic.Result result = FixtureLogic.use(fixture(FixtureKind.BEDROLL), player,
                new SeededRandom(3L));
        assertEquals(FixtureLogic.Outcome.RESTED, result.outcome());
        assertTrue(player.hp > 8);
        assertFalse(player.poisoned);
    }

    @Test
    void stationsTradeByRecipe() {
        PlayerState player = new PlayerState();
        player.inventory().addItem("torch_bundle", 1);
        FixtureLogic.Result crafted = FixtureLogic.use(fixture(FixtureKind.WORKBENCH), player,
                new SeededRandom(1L));
        assertEquals(FixtureLogic.Outcome.CRAFTED, crafted.outcome());
        assertEquals(0, player.inventory().count("torch_bundle"));
        assertEquals(1, player.inventory().count("antidote"));

        PlayerState smith = new PlayerState();
        smith.inventory().addItem("rusty_shortsword", 1);
        smith.inventory().addGold(20);
        FixtureLogic.Result forged = FixtureLogic.use(fixture(FixtureKind.FORGE), smith,
                new SeededRandom(1L));
        assertEquals(FixtureLogic.Outcome.ENCHANTED, forged.outcome());
        assertEquals(0, smith.inventory().count("rusty_shortsword"));
        assertEquals(1, smith.inventory().count("iron_longsword"));
        assertEquals(0, smith.inventory().gold());

        PlayerState broke = new PlayerState();
        broke.inventory().addItem("rusty_shortsword", 1);
        assertEquals(FixtureLogic.Outcome.REFUSED,
                FixtureLogic.use(fixture(FixtureKind.FORGE), broke, new SeededRandom(1L)).outcome());
        assertEquals(1, broke.inventory().count("rusty_shortsword"));
    }

    @Test
    void anvilRepairsArmorForGold() {
        PlayerState player = new PlayerState();
        player.inventory().addItem("worn_leather_armor", 1);
        player.inventory().addGold(10);
        player.poisoned = true;
        FixtureLogic.Result result = FixtureLogic.use(fixture(FixtureKind.ANVIL), player,
                new SeededRandom(1L));
        assertEquals(FixtureLogic.Outcome.REPAIRED, result.outcome());
        assertEquals(0, player.inventory().gold());
        assertFalse(player.poisoned);
        assertEquals(1, player.inventory().count("worn_leather_armor"));
    }

    private static Fixture fixture(FixtureKind kind) {
        Fixture fixture = new Fixture();
        fixture.kind = kind;
        return fixture;
    }
}
