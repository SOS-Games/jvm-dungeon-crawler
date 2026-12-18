package io.github.jvmdc.assets;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import io.github.jvmdc.converter.VoxMesher;
import io.github.jvmdc.converter.VoxReader;
import io.github.jvmdc.prop.PropCatalog;
import io.github.jvmdc.viewer.AnimalAttrs;
import io.github.jvmdc.viewer.AnimalIdle;
import io.github.jvmdc.viewer.FigureLibrary;
import io.github.jvmdc.viewer.NpcFigure;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomAssetTest {
    private static CustomAssetRegistry realRegistry() {
        return CustomAssetRegistry.load(AssetRoots.locate());
    }

    private static AssetRoots tempRoots(Path root) {
        return new AssetRoots(root, root.resolve("assets"), root.resolve("custom_assets"), null);
    }

    private static AssetDef.PartDef partNamed(AssetDef asset, String name) {
        return asset.parts.stream().filter(part -> name.equals(part.name)).findFirst().orElseThrow();
    }

    private static int packed(int r, int g, int b) {
        return (r & 0xFF) << 24 | (g & 0xFF) << 16 | (b & 0xFF) << 8 | 0xFF;
    }

    @Test
    void all17RealAssetsLoad() {
        CustomAssetRegistry registry = realRegistry();
        assertEquals(17, registry.size(), registry.ids().toString());
        for (AssetDef asset : registry.assets()) {
            for (AssetDef.PartDef part : asset.parts) {
                if (part.file != null) {
                    assertTrue(Files.isRegularFile(part.resolvedPath),
                            asset.id + " part " + part.file);
                }
            }
        }
    }

    @Test
    void malformedJsonIsSkipped() throws Exception {
        Path root = Files.createTempDirectory("custom-good-bad");
        Path goodDir = root.resolve("custom_assets/trap/good");
        Path badDir = root.resolve("custom_assets/trap/bad");
        Files.createDirectories(goodDir);
        Files.createDirectories(badDir);
        Files.writeString(goodDir.resolve("good.json"), """
                { "id": "trap.good", "parts": [ { "name": "good", "file": "good.vox" } ] }
                """);
        Files.write(goodDir.resolve("good.vox"), new byte[] {1});
        Files.writeString(badDir.resolve("bad.json"), "{not json");

        CustomAssetRegistry registry = CustomAssetRegistry.load(tempRoots(root));
        assertEquals(1, registry.size());
        assertNotNull(registry.get("trap.good"));
    }

    @Test
    void idFallsBackToCategoryAndFolder() throws Exception {
        Path root = Files.createTempDirectory("custom-noid");
        Path dir = root.resolve("custom_assets/placement/widget");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("widget.json"), "{ \"parts\": [] }");

        CustomAssetRegistry registry = CustomAssetRegistry.load(tempRoots(root));
        assertNotNull(registry.get("placement.widget"));
    }

    @Test
    void resolverNeverReturnsJson() {
        ModelPaths paths = ModelPaths.locate();
        for (String specifier : new String[] {"trap.lever", "npc.mimic", "trap.lever_base"}) {
            Path found = paths.find(specifier).orElseThrow(() -> new AssertionError(specifier));
            assertTrue(found.toString().endsWith(".vox"), specifier + " -> " + found);
        }
    }

    @Test
    void modelIdsResolve() {
        ModelPaths paths = ModelPaths.locate();
        assertResolves(paths, "trap.lever_base", "trap/lever/", "lever_base.vox");
        assertResolves(paths, "trap.lever_handle", "trap/lever/", "lever_handle.vox");
        assertResolves(paths, "custom.voxel.trap.lever_base", "trap/lever/", "lever_base.vox");
        assertResolves(paths, "trap.spike_shafts", "trap/spike_trap/", "spike_shafts.vox");
        assertResolves(paths, "trap.beartrap_closed", "trap/bear_trap/", "beartrap_closed.vox");
    }

    private static void assertResolves(ModelPaths paths, String specifier, String folder, String file) {
        Path found = paths.find(specifier).orElseThrow(() -> new AssertionError(specifier));
        String normalized = found.toString().replace('\\', '/');
        assertTrue(normalized.contains(folder), specifier + " -> " + normalized);
        assertTrue(normalized.endsWith(file), specifier + " -> " + normalized);
    }

    @Test
    void jointStatesAreVectors() throws Exception {
        CustomAssetRegistry registry = realRegistry();

        AssetDef.PartDef spikes = partNamed(registry.get("trap.spike_trap"), "spikes");
        assertArrayEquals(new float[] {0f, 0f, 11f}, spikes.joint.states.get("extended"), 0.001f);
        assertArrayEquals(new float[] {0f, 0f, 0f}, spikes.joint.states.get("retracted"), 0.001f);

        AssetDef.PartDef button = partNamed(registry.get("trap.button"), "cap");
        assertArrayEquals(new float[] {0f, -2f, 0f}, button.joint.states.get("pressed"), 0.001f);

        AssetDef.PartDef plate = partNamed(registry.get("trap.pressure_plate"), "slab");
        assertArrayEquals(new float[] {0f, 0f, -1f}, plate.joint.states.get("pressed"), 0.001f);

        AssetDef.PartDef handle = partNamed(registry.get("trap.lever"), "handle");
        assertArrayEquals(new float[] {40f}, handle.joint.states.get("up"), 0.001f);

        AssetDef.PartDef gem = partNamed(registry.get("trap.power_crystal"), "gem");
        assertEquals(45f, gem.joint.degPerSec, 0.001f);

        PropCatalog catalog = PropCatalog.load(AssetRoots.locate());
        PropCatalog.RigPart rigShafts = catalog.rigs.get("trap.spike_trap").parts.stream()
                .filter(part -> "trap.spike_shafts".equals(part.model)).findFirst().orElseThrow();
        assertArrayEquals(new float[] {0f, 0f, 11f}, rigShafts.states.get("extended"), 0.001f);
        assertArrayEquals(new float[] {0f, 0f, 0f}, rigShafts.states.get("retracted"), 0.001f);
    }

    @Test
    void attachPoints() {
        CustomAssetRegistry registry = realRegistry();
        assertArrayEquals(new float[] {5f, 3f, 7f},
                registry.get("placement.altar").attachPoints.get("offering"), 0.001f);

        AssetDef.PartDef arrowWall = partNamed(registry.get("trap.arrow_trap"), "main");
        AssetDef.AttachDef spawn = arrowWall.attaches.get("projectile_spawn");
        assertNotNull(spawn);
        assertArrayEquals(new float[] {5.5f, 2f, 6f}, spawn.pos, 0.001f);
        assertArrayEquals(new float[] {0f, 1f, 0f}, spawn.dir, 0.001f);
    }

    @Test
    void partFields() {
        CustomAssetRegistry registry = realRegistry();
        AssetDef altar = registry.get("placement.altar");
        assertEquals("stone", altar.paletteSet);
        int flames = 0;
        for (AssetDef.PartDef part : altar.parts) {
            if ("altar_flame.vox".equals(part.file)) {
                flames++;
                assertTrue(part.emissive, part.name);
                assertEquals("flicker", part.anim, part.name);
            }
        }
        assertTrue(flames > 0, "altar flame parts");
        assertEquals(1f / 11f, partNamed(registry.get("trap.lever"), "handle").scale, 0.000001f);
    }

    @Test
    void tonePalettesOnlyRgb() throws Exception {
        Path root = Files.createTempDirectory("custom-tones");
        Path dir = root.resolve("custom_assets/trap/tone");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("tone.json"), """
                { "id": "trap.tone",
                  "palette": { "single": [10, 20, 30], "multi": [[1, 2, 3], [4, 5, 6]],
                               "word": "red", "obj": { "x": 1 } },
                  "parts": [] }
                """);

        CustomAssetRegistry registry = CustomAssetRegistry.load(tempRoots(root));
        assertEquals(Set.of("single", "multi"), registry.get("trap.tone").tonePalettes.keySet());

        AssetDef spellbook = realRegistry().get("item.spellbook");
        assertFalse(spellbook.tonePalettes.containsKey("cover_indices"));
        assertFalse(spellbook.tonePalettes.containsKey("shared_colors"));
        assertFalse(spellbook.tonePalettes.containsKey("cover_palettes"));
    }

    @Test
    void hiddenInExactMatch() {
        AssetDef mimic = realRegistry().get("npc.mimic");
        Set<String> disguised = mimic.visibleParts("closed_disguised").stream()
                .map(part -> part.slot).collect(Collectors.toSet());
        assertEquals(Set.of("head_upper", "chest"), disguised);
        assertEquals(6, mimic.visibleParts("open_snarl").size());
        assertEquals(6, mimic.visibleParts("d").size());
    }

    @Test
    void propRigsOnlyTrapAndPlacement() throws Exception {
        PropCatalog catalog = PropCatalog.load(AssetRoots.locate());
        assertFalse(catalog.rigs.containsKey("item.spellbook"));
        assertFalse(catalog.rigs.containsKey("npc.mimic"));
        assertFalse(catalog.rigs.containsKey("trap.spikes"));
        assertFalse(catalog.rigs.containsKey("spikes"));
        assertTrue(catalog.rigs.containsKey("trap.spike_trap"));
        assertTrue(catalog.rigs.containsKey("trap.lever"));
        assertTrue(catalog.rigs.containsKey("placement.floor_hatch"));
    }

    @Test
    void spellbookCrimsonSwap() throws Exception {
        Path vox = AssetRoots.locate().custom.resolve("item/spellbook/spellbook_plain.vox");
        VoxReader.VoxScene scene = VoxReader.readScene(vox.toFile());
        int[] saved = scene.palette.clone();

        AssetDef spellbook = realRegistry().get("item.spellbook");
        int[] effective = VoxMesher.effectivePalette(scene, spellbook.paletteSwap("crimson"));

        assertEquals(packed(114, 68, 57), effective[0]);
        assertEquals(packed(215, 201, 166), effective[3]);
        assertArrayEquals(saved, scene.palette);
    }

    @Test
    void mimicPoseRowFromNamedFields() {
        float[] expected = {0f, 0f, -5.5f, 5f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 2f, 0f,
                0f, 0f, 0f, 0f, 5.5f, 4f, 0f, 5.5f, -4f, 0f, 0f, 0f, 1f, 1f};
        assertArrayEquals(expected, AnimalAttrs.get("quadruped_low", "mimic"), 0.001f);
        assertEquals(0, AnimalAttrs.get("quadruped_low", "nonexistent").length);
    }

    @Test
    void mimicAssemblyThroughFigureLibrary() throws Exception {
        NpcFigure.Assembly assembly = FigureLibrary.findAssembly("mimic", "quadruped_low");
        assertNotNull(assembly);
        assertEquals(6, assembly.parts.size());
        for (NpcFigure.Part part : assembly.parts) {
            assertTrue(AnimalIdle.boneIndex("quadruped_low", part.bone) >= 0, part.bone);
        }

        AssetDef mimic = realRegistry().get("npc.mimic");
        NpcFigure.Assembly disguised = NpcFigure.buildAssembly(mimic, "closed_disguised");
        assertNotNull(disguised);
        assertEquals(2, disguised.parts.size());
        for (NpcFigure.Part part : disguised.parts) {
            assertFalse(part.bone.startsWith("front_"), part.bone);
            assertFalse(part.bone.startsWith("back_"), part.bone);
        }
        NpcFigure.Assembly open = NpcFigure.buildAssembly(mimic, "open_snarl");
        assertNotNull(open);
        assertEquals(6, open.parts.size());
    }

    @Test
    void gameDataMatchesHistory() throws Exception {
        Path repo = AssetRoots.locate().repo;
        String monsters = Files.readString(repo.resolve("game_data/monsters.json"));
        assertTrue(monsters.contains("\"batfox/male\""));
        JsonValue palette;
        try (InputStream in = Files.newInputStream(repo.resolve("game_data/block_palette.json"))) {
            palette = new JsonReader().parse(in);
        }
        assertEquals(26, palette.get("wall").getInt("edge"));
    }
}
