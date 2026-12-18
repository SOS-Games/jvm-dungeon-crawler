package io.github.jvmdc.assets;

import com.badlogic.gdx.utils.JsonValue;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssetCatalogTest {
    @Test
    void customModelResolvesBeforeConvertedAssets() throws Exception {
        Path root = Files.createTempDirectory("models");
        Path assets = root.resolve("assets");
        Path custom = root.resolve("custom_assets");
        Path converted = assets.resolve("voxygen/voxel/sprite/door/door-0.vox");
        Path override = custom.resolve("voxygen/voxel/sprite/door/door-0.vox");
        Path leverJson = custom.resolve("trap/lever/lever.json");
        Path lever = custom.resolve("trap/lever/lever_base.vox");
        Files.createDirectories(converted.getParent());
        Files.createDirectories(override.getParent());
        Files.createDirectories(lever.getParent());
        Files.write(converted, new byte[] {1});
        Files.write(override, new byte[] {2});
        Files.write(lever, new byte[] {3});
        Files.writeString(leverJson, """
                { "id": "trap.lever", "parts": [ { "name": "lever_base", "file": "lever_base.vox",
                    "model_id": "trap.lever_base" } ] }
                """);

        ModelPaths paths = new ModelPaths(new AssetRoots(root, assets, custom, null));
        assertEquals(override, paths.find("voxygen.voxel.sprite.door.door-0").orElseThrow());
        assertEquals(lever, paths.find("custom.voxel.trap.lever_base").orElseThrow());
        assertEquals(lever, paths.find("trap.lever_base").orElseThrow());
    }

    @Test
    void customIdsReplaceConvertedOnes() throws Exception {
        Path root = Files.createTempDirectory("manifests");
        Path assets = root.resolve("assets");
        Path custom = root.resolve("custom_assets");
        Path base = assets.resolve("voxygen/voxel/sprite_manifest.json");
        Path overlay = custom.resolve("trap/door/door.json");
        Path overlayVox = custom.resolve("trap/door/door_base.vox");
        Files.createDirectories(base.getParent());
        Files.createDirectories(overlay.getParent());
        Files.writeString(base, """
                { "Door": [ { "model": "voxygen.voxel.sprite.door.door-0" } ] }
                """);
        Files.writeString(overlay, """
                { "id": "Door", "parts": [ { "name": "base", "file": "door_base.vox",
                    "model_id": "trap.door_base" } ] }
                """);
        Files.write(overlayVox, new byte[] {1});

        ManifestLibrary library = ManifestLibrary.load(new AssetRoots(root, assets, custom, null));
        assertEquals("custom.voxel.trap.door_base", library.specifier("Door"));
        assertNotNull(library.get("Door"));
    }

    @Test
    void shippedManifestsLoad() throws Exception {
        AssetRoots roots = AssetRoots.locate();
        ManifestLibrary library = ManifestLibrary.load(roots);
        assertNotNull(library.get("trap.lever"));
        assertEquals("custom.voxel.trap.lever_base", library.specifier("trap.lever"));
        assertTrue(ModelPaths.locate().find("trap.lever_base").orElseThrow().toString().endsWith(".vox"));
        Assumptions.assumeTrue(Files.isDirectory(roots.assets));
        JsonValue decor = library.get("DungeonWallDecor");
        assertNotNull(decor);
        String model = library.specifier("DungeonWallDecor");
        assertNotNull(model);
        assertTrue(model.startsWith("voxygen.voxel."));
        assertTrue(ModelPaths.locate().find("custom.voxel.trap.lever_base").isPresent());
    }
}
