package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import org.junit.jupiter.api.Test;

class HazardRulesTest {
    @Test
    void standingEffectsByGround() throws Exception {
        TileGrid grid = new TileGrid(5, 1);
        grid.set(0, 0, Tile.ROOM_FLOOR);
        grid.set(1, 0, Tile.WATER);
        grid.set(2, 0, Tile.DEEP_WATER);
        grid.set(3, 0, Tile.LAVA);
        grid.set(4, 0, Tile.PIT);

        assertEquals(1.0f, HazardRules.standingOn(grid, 0, 0, false).speedFactor());
        assertEquals(0.7f, HazardRules.standingOn(grid, 1, 0, false).speedFactor());
        HazardRules.StandingEffects deep = HazardRules.standingOn(grid, 2, 0, false);
        assertEquals(0.45f, deep.speedFactor());
        assertEquals(1, deep.breathDrain());
        assertEquals(3, HazardRules.standingOn(grid, 3, 0, false).damage());
        assertEquals(0, HazardRules.standingOn(grid, 3, 0, true).damage());
        assertEquals(HazardRules.Ground.PIT, HazardRules.standingOn(grid, 4, 0, false).ground());
    }

    @Test
    void fallsHurtUnlessWaterBreaksThem() {
        assertEquals(0, HazardRules.pitFallDamage(1));
        assertEquals(4, HazardRules.pitFallDamage(2));
        assertEquals(12, HazardRules.pitFallDamage(4));
        assertEquals(0, HazardRules.landingDamage(HazardRules.Ground.WATER, 5));
        assertEquals(0, HazardRules.landingDamage(HazardRules.Ground.DEEP_WATER, 5));
        assertTrue(HazardRules.landingDamage(HazardRules.Ground.LAVA, 1) >= 6);
        assertEquals(12, HazardRules.landingDamage(HazardRules.Ground.DRY, 4));
    }

    @Test
    void diggingFollowsBiomeAndNoDigFlag() throws Exception {
        BiomeProfile crypt = BiomeProfile.load("crypt");
        BiomeProfile deep = BiomeProfile.load("deep");
        TileGrid grid = new TileGrid(4, 2);
        grid.set(0, 0, Tile.WALL);
        grid.set(1, 0, Tile.WALL);
        grid.set(2, 0, Tile.ROCK);
        grid.set(3, 0, Tile.WALL);
        grid.addFlags(3, 0, TileGrid.FLAG_NO_DIG);

        assertTrue(HazardRules.dig(grid, 0, 0, crypt));
        assertEquals(Tile.CORRIDOR_FLOOR, grid.get(0, 0));
        assertFalse(HazardRules.dig(grid, 2, 0, crypt), "crypt cannot dig rock");
        assertTrue(HazardRules.dig(grid, 2, 0, deep), "deep can dig rock");
        assertFalse(HazardRules.dig(grid, 3, 0, deep), "NO_DIG blocks");
        assertEquals(Tile.WALL, grid.get(3, 0));
    }

    @Test
    void biomeHazardListsGateTiles() throws Exception {
        BiomeProfile crypt = BiomeProfile.load("crypt");
        BiomeProfile deep = BiomeProfile.load("deep");
        assertTrue(HazardRules.hazardAllowed(crypt, Tile.LAVA));
        assertFalse(HazardRules.hazardAllowed(crypt, Tile.DEEP_WATER));
        assertTrue(HazardRules.hazardAllowed(deep, Tile.DEEP_WATER));
        assertFalse(HazardRules.hazardAllowed(deep, Tile.ROOM_FLOOR));
    }
}
