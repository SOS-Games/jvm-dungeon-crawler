package io.github.jvmdc.viewer;

import io.github.jvmdc.assets.AssetRoots;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoxCatalogTest {
    @Test
    void customVoxelsAreListed() throws Exception {
        List<VoxCatalog.Entry> entries = VoxCatalog.listFolder(AssetRoots.locate().custom, "assets/custom/");
        assertTrue(entries.stream().anyMatch(entry ->
                entry.path.endsWith("trap/lever/lever_base.vox") && entry.name.equals("lever_base")));
        assertTrue(entries.stream().anyMatch(entry ->
                entry.path.endsWith("placement/altar/altar.vox")));
        assertTrue(entries.stream().anyMatch(entry ->
                entry.path.endsWith("item/spellbook/spellbook_plain.vox")));
        assertTrue(entries.stream().noneMatch(entry -> entry.path.endsWith(".json")));
    }

    @Test
    void assetsRootFallsBackToSiblingCheckout() throws Exception {
        Path parent = Files.createTempDirectory("viewer-root");
        Path repo = parent.resolve("jvm-dungeon-crawler");
        Path siblingAssets = parent.resolve("veloren/assets");
        Files.createDirectories(repo);
        Files.createDirectories(siblingAssets);

        // A stale absolute path and a missing value both reach the sibling.
        assertEquals(siblingAssets, VoxCatalog.resolveAssetsRoot("D:/coding/veloren", repo));
        assertEquals(siblingAssets, VoxCatalog.resolveAssetsRoot(null, repo));
        // A relative configured path resolves against the repo root.
        assertEquals(siblingAssets, VoxCatalog.resolveAssetsRoot("../veloren", repo));

        // A valid configured path still wins over the sibling.
        Path configuredAssets = parent.resolve("elsewhere/assets");
        Files.createDirectories(configuredAssets);
        assertEquals(configuredAssets,
                VoxCatalog.resolveAssetsRoot(parent.resolve("elsewhere").toString(), repo));
    }
}
