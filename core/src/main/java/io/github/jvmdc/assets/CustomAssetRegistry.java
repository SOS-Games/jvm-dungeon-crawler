package io.github.jvmdc.assets;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Every custom asset under the custom root, keyed by its JSON {@code id}.
 * Loading never throws: a malformed definition is logged and skipped.
 */
public final class CustomAssetRegistry {
    private static volatile CustomAssetRegistry instance;

    private final Map<String, AssetDef> assets = new LinkedHashMap<>();
    private final Map<String, Path> modelIndex = new LinkedHashMap<>();

    public CustomAssetRegistry() {
    }

    /** Scan {@code <category>/<asset>/<asset>.json} under the custom root. */
    public static CustomAssetRegistry load(AssetRoots roots) {
        CustomAssetRegistry registry = new CustomAssetRegistry();
        try {
            registry.scan(roots);
        } catch (Exception e) {
            log("Custom asset scan failed", e);
        }
        return registry;
    }

    /** Shared registry for the located roots, built on first use. */
    public static CustomAssetRegistry getInstance() {
        CustomAssetRegistry local = instance;
        if (local == null) {
            synchronized (CustomAssetRegistry.class) {
                local = instance;
                if (local == null) {
                    local = load(AssetRoots.locate());
                    instance = local;
                }
            }
        }
        return local;
    }

    private void scan(AssetRoots roots) throws Exception {
        if (roots == null || roots.custom == null || !Files.isDirectory(roots.custom)) {
            return;
        }
        List<Path> files = new ArrayList<>();
        try (var walk = Files.walk(roots.custom, 3)) {
            walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .filter(path -> path.getParent() != null
                            && path.getFileName().toString().equals(path.getParent().getFileName() + ".json"))
                    .sorted(Comparator.comparing(Path::toString))
                    .forEach(files::add);
        }
        for (Path file : files) {
            Path folder = file.getParent();
            Path categoryDir = folder == null ? null : folder.getParent();
            if (categoryDir == null || categoryDir.getFileName() == null) {
                continue;
            }
            String category = categoryDir.getFileName().toString();
            JsonValue root;
            try (InputStream in = Files.newInputStream(file)) {
                root = new JsonReader().parse(in);
            } catch (Exception e) {
                log("Skipping malformed custom asset " + file, e);
                continue;
            }
            if (root == null || !root.isObject()) {
                log("Skipping custom asset without a JSON object: " + file, null);
                continue;
            }
            try {
                register(new AssetDef(root, category, file));
            } catch (RuntimeException e) {
                log("Skipping custom asset " + file, e);
            }
        }
    }

    /** Add one asset and index every model name that reaches its parts. */
    public void register(AssetDef def) {
        if (def == null) {
            return;
        }
        assets.put(def.id, def);
        Path firstWithFile = null;
        for (AssetDef.PartDef part : def.parts) {
            if (part.resolvedPath == null) {
                continue;
            }
            if (firstWithFile == null) {
                firstWithFile = part.resolvedPath;
            }
            if (part.modelId != null) {
                modelIndex.put(part.modelId, part.resolvedPath);
                modelIndex.put("custom.voxel." + part.modelId, part.resolvedPath);
            }
            if (part.name != null) {
                modelIndex.put(def.id + "." + part.name, part.resolvedPath);
            }
        }
        if (firstWithFile != null) {
            if (def.sourceModelId != null) {
                modelIndex.put(def.sourceModelId, firstWithFile);
            }
            modelIndex.put(def.id, firstWithFile);
        }
    }

    public AssetDef get(String id) {
        return assets.get(id);
    }

    public Optional<AssetDef> find(String id) {
        return Optional.ofNullable(assets.get(id));
    }

    public boolean has(String id) {
        return assets.containsKey(id);
    }

    public Set<String> ids() {
        return new LinkedHashSet<>(assets.keySet());
    }

    public List<AssetDef> assets() {
        return new ArrayList<>(assets.values());
    }

    public List<AssetDef> all() {
        return assets();
    }

    public int size() {
        return assets.size();
    }

    /** Model specifier to voxel file, for every indexed name. */
    public Map<String, Path> modelIndex() {
        return Collections.unmodifiableMap(modelIndex);
    }

    public Optional<Path> findModel(String specifier) {
        return Optional.ofNullable(modelIndex.get(specifier));
    }

    public Path modelPath(String specifier) {
        return modelIndex.get(specifier);
    }

    private static void log(String message, Throwable failure) {
        String text = failure == null ? message : message + ": " + failure;
        try {
            if (Gdx.app != null) {
                Gdx.app.error("CustomAssetRegistry", text);
                return;
            }
        } catch (Throwable ignored) {
            // Fall through to stderr when no application is running.
        }
        System.err.println(text);
    }
}
