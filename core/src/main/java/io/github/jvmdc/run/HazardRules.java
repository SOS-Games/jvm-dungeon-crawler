package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;

/**
 * Ground hazard semantics and digging rules. Standing effects are per movement tick:
 * deep water slows the runner and drains breath, lava burns (unless flying), and pits are
 * handled as falls on entry. Digging follows the biome's diggable tile list and always
 * respects {@code FLAG_NO_DIG}.
 */
public final class HazardRules {
    private HazardRules() {
    }

    public enum Ground { DRY, WATER, DEEP_WATER, LAVA, PIT }

    /** What standing on one tile does for one tick. */
    public record StandingEffects(Ground ground, float speedFactor, int damage, int breathDrain) {
    }

    public static Ground groundAt(TileGrid grid, int x, int y) {
        if (!grid.inBounds(x, y)) {
            return Ground.DRY;
        }
        return switch (grid.get(x, y)) {
            case WATER -> Ground.WATER;
            case DEEP_WATER -> Ground.DEEP_WATER;
            case LAVA -> Ground.LAVA;
            case PIT -> Ground.PIT;
            default -> Ground.DRY;
        };
    }

    public static StandingEffects standingOn(TileGrid grid, int x, int y, boolean flying) {
        Ground ground = groundAt(grid, x, y);
        return switch (ground) {
            case WATER -> new StandingEffects(ground, 0.7f, 0, 0);
            case DEEP_WATER -> new StandingEffects(ground, 0.45f, 0, 1);
            case LAVA -> new StandingEffects(ground, 0.7f, flying ? 0 : 3, 0);
            case PIT -> new StandingEffects(ground, 1.0f, 0, 0);
            case DRY -> new StandingEffects(ground, 1.0f, 0, 0);
        };
    }

    /** Fall damage for dropping {@code depthTiles} into a pit; soft landings forgive the first tile. */
    public static int pitFallDamage(int depthTiles) {
        return depthTiles <= 1 ? 0 : (depthTiles - 1) * 4;
    }

    /** Damage from landing after a fall onto a ground type. Water breaks the fall. */
    public static int landingDamage(Ground ground, int fallDepthTiles) {
        return switch (ground) {
            case WATER, DEEP_WATER -> 0;
            case LAVA -> Math.max(pitFallDamage(fallDepthTiles), 6);
            default -> pitFallDamage(fallDepthTiles);
        };
    }

    /** Whether the biome allows this hazard tile to exist in its floors. */
    public static boolean hazardAllowed(BiomeProfile biome, Tile tile) {
        return biome.hazardTiles.contains(tile.name());
    }

    public static boolean canDig(TileGrid grid, int x, int y, BiomeProfile biome) {
        if (!grid.inBounds(x, y) || grid.hasFlag(x, y, TileGrid.FLAG_NO_DIG)) {
            return false;
        }
        return biome.diggableTiles.contains(grid.get(x, y).name());
    }

    /** Digs one tile into corridor floor. Returns false when the rules refuse. */
    public static boolean dig(TileGrid grid, int x, int y, BiomeProfile biome) {
        if (!canDig(grid, x, y, biome)) {
            return false;
        }
        grid.set(x, y, Tile.CORRIDOR_FLOOR);
        return true;
    }
}
