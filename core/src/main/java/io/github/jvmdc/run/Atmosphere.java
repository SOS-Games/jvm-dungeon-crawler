package io.github.jvmdc.run;

import io.github.jvmdc.world.BlockChunks;

/**
 * Resolved floor atmosphere for one floor: how strong the sun/sky term is, where fog closes
 * in, and the hint shown to the player. Biome values come from the profile; a dark floor
 * multiplies the sun term down and dims the fog colour so point lights carry the scene.
 * Authored fog ranges are in tiles and are converted to voxels here.
 */
public record Atmosphere(float sunScale, float fogRange, float fogR, float fogG, float fogB,
        String hint) {
    /** Sun scale for a biome of intensity 1.0 on a lit floor. */
    private static final float BASE_SUN = 0.08f;
    private static final float DARK_FACTOR = 0.15f;

    public static Atmosphere resolve(BiomeProfile biome, boolean dark) {
        float sun = (float) biome.ambientIntensity * BASE_SUN * (dark ? DARK_FACTOR : 1.0f);
        float fogRange = (float) biome.fogRange * BlockChunks.VOXELS_PER_TILE;
        float dim = dark ? 0.4f : 1.0f;
        return new Atmosphere(sun, fogRange,
                biome.fogColor[0] / 255.0f * dim,
                biome.fogColor[1] / 255.0f * dim,
                biome.fogColor[2] / 255.0f * dim,
                dark ? "dark floor - torches matter here" : "");
    }
}
