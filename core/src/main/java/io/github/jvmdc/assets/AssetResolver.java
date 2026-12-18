package io.github.jvmdc.assets;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Turns a model specifier into a voxel file on disk. Custom files win over
 * the registry index, which wins over the converted base assets. JSON is
 * never a model result: every candidate ending in {@code .json} is dropped.
 */
public final class AssetResolver {
    private static final String CUSTOM_PREFIX = "custom.";
    private static final String CUSTOM_VOXEL_PREFIX = "custom.voxel.";

    private final AssetRoots roots;
    private final CustomAssetRegistry registry;

    public AssetResolver(AssetRoots roots) {
        this(roots, CustomAssetRegistry.load(roots));
    }

    public AssetResolver(AssetRoots roots, CustomAssetRegistry registry) {
        this.roots = roots;
        this.registry = registry == null ? new CustomAssetRegistry() : registry;
    }

    public CustomAssetRegistry registry() {
        return registry;
    }

    public CustomAssetRegistry getRegistry() {
        return registry;
    }

    public AssetRoots roots() {
        return roots;
    }

    /** First existing voxel file for the specifier, in lookup order. */
    public Optional<Path> find(String specifier) {
        if (specifier == null || specifier.isBlank()) {
            return Optional.empty();
        }
        for (Path candidate : fileCandidates(roots.custom, specifier)) {
            if (isModelFile(candidate) && Files.isRegularFile(candidate)) {
                return Optional.of(candidate);
            }
        }
        Optional<Path> indexed = registry.findModel(specifier);
        if (indexed.isPresent() && isModelFile(indexed.get()) && Files.isRegularFile(indexed.get())) {
            return indexed;
        }
        for (Path candidate : fileCandidates(roots.assets, specifier)) {
            if (isModelFile(candidate) && Files.isRegularFile(candidate)) {
                return Optional.of(candidate);
            }
        }
        if (roots.source != null) {
            for (Path candidate : fileCandidates(roots.source, specifier)) {
                if (isModelFile(candidate) && Files.isRegularFile(candidate)) {
                    return Optional.of(candidate);
                }
            }
        }
        return Optional.empty();
    }

    /** Preferred path, even when the file has not been copied yet. */
    public Path path(String specifier) {
        List<Path> candidates = fileCandidates(roots.custom, specifier);
        for (Path candidate : candidates) {
            if (isModelFile(candidate)) {
                return candidate;
            }
        }
        return candidates.isEmpty() ? Path.of(specifier) : candidates.get(0);
    }

    /** Part files resolve against their own asset folder, never another one. */
    public static Path resolveRelative(Path folder, String file) {
        return folder.resolve(file).normalize();
    }

    private static boolean isModelFile(Path candidate) {
        return candidate != null && !candidate.getFileName().toString().toLowerCase().endsWith(".json");
    }

    private static List<Path> fileCandidates(Path root, String specifier) {
        List<Path> candidates = new ArrayList<>();
        if (root == null || specifier == null || specifier.isBlank()) {
            return candidates;
        }
        Path asPath = Path.of(specifier);
        if (!asPath.isAbsolute() && (specifier.indexOf('/') >= 0 || specifier.indexOf('\\') >= 0)) {
            add(candidates, root.resolve(asPath));
            add(candidates, root.resolve(specifier + ".vox"));
        }
        String dotted = specifier.replace('.', '/');
        add(candidates, root.resolve(dotted));
        add(candidates, root.resolve(dotted + ".vox"));
        if (specifier.startsWith(CUSTOM_VOXEL_PREFIX)) {
            String stripped = specifier.substring(CUSTOM_VOXEL_PREFIX.length()).replace('.', '/');
            add(candidates, root.resolve(stripped));
            add(candidates, root.resolve(stripped + ".vox"));
        } else if (specifier.startsWith(CUSTOM_PREFIX)) {
            String stripped = specifier.substring(CUSTOM_PREFIX.length()).replace('.', '/');
            add(candidates, root.resolve(stripped));
            add(candidates, root.resolve(stripped + ".vox"));
        }
        return candidates;
    }

    private static void add(List<Path> candidates, Path candidate) {
        if (!candidates.contains(candidate)) {
            candidates.add(candidate);
        }
    }
}
