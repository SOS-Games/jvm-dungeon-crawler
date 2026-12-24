package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.assets.AssetRoots;
import io.github.jvmdc.world.BlockPalette;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

class BiomeProfileTest {
    @Test
    void authoredBiomesLoad() throws Exception {
        BiomeProfile crypt = BiomeProfile.load("crypt");
        assertEquals("crypt", crypt.id);
        assertEquals(0.6, crypt.ambientIntensity, 0.001);
        assertEquals(110.0, crypt.fogRange, 0.001);
        assertEquals(8, crypt.monsterMinBudget);
        assertEquals(20, crypt.monsterMaxBudget);
        assertEquals(3, crypt.trapMix.get("arrow").intValue());
        assertEquals("crypt", crypt.lootTableId);
        assertTrue(crypt.diggableTiles.contains("WALL"));

        BiomeProfile deep = BiomeProfile.load("deep");
        assertEquals("deep", deep.id);
        assertEquals(0.45, deep.ambientIntensity, 0.001);
        assertTrue(deep.paletteFile(AssetRoots.locate().repo).endsWith(Path.of("palettes", "deep.json")));
        assertTrue(Files.isRegularFile(deep.paletteFile(AssetRoots.locate().repo)));
        assertTrue(deep.hazardTiles.contains("DEEP_WATER"));
    }

    @Test
    void biomesSwapPaletteColours() throws Exception {
        Path repo = AssetRoots.locate().repo;
        BlockPalette cryptPalette = BlockPalette.load(BiomeProfile.load("crypt").paletteFile(repo));
        BlockPalette deepPalette = BlockPalette.load(BiomeProfile.load("deep").paletteFile(repo));
        assertTrue(cryptPalette.base(BlockPalette.Kind.WALL, 0) != deepPalette.base(BlockPalette.Kind.WALL, 0)
                || cryptPalette.base(BlockPalette.Kind.WALL, 2) != deepPalette.base(BlockPalette.Kind.WALL, 2));
    }

    @Test
    void missingPaletteFallsBackToDefault() throws Exception {
        BiomeProfile fallback = BiomeProfile.fallback("nowhere");
        Path palette = fallback.paletteFile(AssetRoots.locate().repo);
        assertTrue(palette.endsWith("block_palette.json"));
        assertTrue(Files.isRegularFile(palette));
    }
}
