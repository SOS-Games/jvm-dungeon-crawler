package io.github.jvmdc.assets;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Turns a dotted model name into a .vox file. Custom names are read from the
 * custom folder first. Resolution itself lives in {@link AssetResolver}.
 */
public final class ModelPaths {
    private final AssetRoots roots;
    private final AssetResolver resolver;

    public ModelPaths(AssetRoots roots) {
        this.roots = roots;
        this.resolver = new AssetResolver(roots);
    }

    public ModelPaths(AssetRoots roots, AssetResolver resolver) {
        this.roots = roots;
        this.resolver = resolver;
    }

    public static ModelPaths locate() {
        return new ModelPaths(AssetRoots.locate());
    }

    public AssetRoots roots() {
        return roots;
    }

    public AssetResolver resolver() {
        return resolver;
    }

    /** First path that exists, if the file is on disk. Never a JSON file. */
    public Optional<Path> find(String specifier) {
        return resolver.find(specifier);
    }

    /** Preferred path, even when the file has not been copied yet. */
    public Path path(String specifier) {
        return resolver.path(specifier);
    }
}
