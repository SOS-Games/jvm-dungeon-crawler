package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.world.BlockChunks;
import org.junit.jupiter.api.Test;

class AtmosphereTest {
    @Test
    void darkFloorDimsSunFogAndShowsHint() throws Exception {
        BiomeProfile crypt = BiomeProfile.load("crypt");
        Atmosphere lit = Atmosphere.resolve(crypt, false);
        Atmosphere dark = Atmosphere.resolve(crypt, true);

        assertTrue(dark.sunScale() < lit.sunScale());
        assertEquals(110f * BlockChunks.VOXELS_PER_TILE, lit.fogRange());
        assertTrue(dark.fogR() < lit.fogR());
        assertTrue(dark.hint().contains("dark"));
        assertTrue(lit.hint().isEmpty());
    }

    @Test
    void biomesResolveDifferentAtmospheres() throws Exception {
        Atmosphere crypt = Atmosphere.resolve(BiomeProfile.load("crypt"), false);
        Atmosphere deep = Atmosphere.resolve(BiomeProfile.load("deep"), false);
        assertTrue(deep.sunScale() < crypt.sunScale());
        assertTrue(deep.fogRange() < crypt.fogRange());
        assertFalse(deep.equals(crypt));
    }

    @Test
    void fallbackProfileResolvesSensibleDefaults() {
        Atmosphere atmosphere = Atmosphere.resolve(BiomeProfile.fallback("nowhere"), false);
        assertEquals(0.08f, atmosphere.sunScale(), 0.0001f);
        assertEquals(0f, atmosphere.fogRange());
    }
}
