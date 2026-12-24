package io.github.jvmdc.prop;

import io.github.jvmdc.run.PlayerState;
import io.github.sosgames.engine.procgen.dungeon.common.SeededRandom;

/**
 * Real use handlers for interactive fixtures. Fountains heal, poison, or cure; altars bless
 * the aligned and curse the rest; stations trade items and gold by fixed recipes; bedrolls
 * rest and mend. Every use respects the fixture cooldown.
 */
public final class FixtureLogic {
    private FixtureLogic() {
    }

    public enum Outcome {
        HEALED, POISONED, CURED, BLESSED, CURSED, SERVED, CRAFTED, REPAIRED, ENCHANTED, RESTED, REFUSED
    }

    public record Result(Outcome outcome, int amount, String message) {
    }

    private static final int FOUNTAIN_COOLDOWN = 50;
    private static final int STATION_COOLDOWN = 5;
    private static final int BEDROLL_COOLDOWN = 100;

    public static Result use(Fixture fixture, PlayerState player, SeededRandom rng) {
        if (fixture.cooldown > 0) {
            return new Result(Outcome.REFUSED, 0, "not ready yet");
        }
        return switch (fixture.kind) {
            case FOUNTAIN -> useFountain(fixture, player, rng);
            case ALTAR -> useAltar(fixture, player);
            case PEDESTAL -> {
                player.cursed = false;
                yield new Result(Outcome.SERVED, 0, "you kneel at the pedestal");
            }
            case WORKBENCH -> useWorkbench(fixture, player);
            case FORGE -> useForge(fixture, player);
            case ANVIL -> useAnvil(fixture, player);
            case BEDROLL -> useBedroll(fixture, player, rng);
        };
    }

    private static Result useFountain(Fixture fixture, PlayerState player, SeededRandom rng) {
        fixture.cooldown = FOUNTAIN_COOLDOWN;
        double roll = rng.nextDouble();
        if (roll < 0.55) {
            int healed = player.heal(4 + rng.nextInt(7));
            return new Result(Outcome.HEALED, healed, "cool water knits your wounds");
        }
        if (roll < 0.75) {
            player.poisoned = true;
            int hurt = player.hurt(2);
            return new Result(Outcome.POISONED, hurt, "the water burns - poisoned");
        }
        player.poisoned = false;
        int healed = player.heal(2);
        return new Result(Outcome.CURED, healed, "the fountain purges the poison");
    }

    private static Result useAltar(Fixture fixture, PlayerState player) {
        if (fixture.alignment != 0 && player.alignment != fixture.alignment) {
            player.cursed = true;
            return new Result(Outcome.CURSED, 0, "a hostile rite marks you");
        }
        player.cursed = false;
        if (fixture.alignment != 0) {
            player.poisoned = false;
            int healed = player.heal(4);
            return new Result(Outcome.BLESSED, healed, "the god accepts your service");
        }
        int healed = player.heal(1);
        return new Result(Outcome.SERVED, healed, "a quiet moment at the altar");
    }

    private static Result useWorkbench(Fixture fixture, PlayerState player) {
        if (!player.inventory().removeItem("torch_bundle", 1)) {
            return new Result(Outcome.REFUSED, 0, "the workbench needs a torch bundle");
        }
        fixture.cooldown = STATION_COOLDOWN;
        player.inventory().addItem("antidote", 1);
        return new Result(Outcome.CRAFTED, 1, "you work the bundle into an antidote");
    }

    private static Result useForge(Fixture fixture, PlayerState player) {
        if (player.inventory().count("rusty_shortsword") < 1) {
            return new Result(Outcome.REFUSED, 0, "the forge needs a rusty shortsword");
        }
        if (!player.inventory().spendGold(20)) {
            return new Result(Outcome.REFUSED, 0, "the forge wants 20 gold");
        }
        player.inventory().removeItem("rusty_shortsword", 1);
        fixture.cooldown = STATION_COOLDOWN;
        player.inventory().addItem("iron_longsword", 1);
        return new Result(Outcome.ENCHANTED, 1, "the forge reforges your blade true");
    }

    private static Result useAnvil(Fixture fixture, PlayerState player) {
        if (player.inventory().count("worn_leather_armor") < 1) {
            return new Result(Outcome.REFUSED, 0, "the anvil needs worn leather armor");
        }
        if (!player.inventory().spendGold(10)) {
            return new Result(Outcome.REFUSED, 0, "repairs cost 10 gold");
        }
        fixture.cooldown = STATION_COOLDOWN;
        player.poisoned = false;
        return new Result(Outcome.REPAIRED, 1, "your armor is mended and cleaned");
    }

    private static Result useBedroll(Fixture fixture, PlayerState player, SeededRandom rng) {
        fixture.cooldown = BEDROLL_COOLDOWN;
        player.poisoned = false;
        int healed = player.heal(3 + rng.nextInt(5));
        return new Result(Outcome.RESTED, healed, "you rest and mend");
    }

    /** Counts one cooldown tick down. */
    public static void tick(Fixture fixture) {
        if (fixture.cooldown > 0) {
            fixture.cooldown--;
        }
    }

    private static Result refused(String message) {
        return new Result(Outcome.REFUSED, 0, message);
    }
}
