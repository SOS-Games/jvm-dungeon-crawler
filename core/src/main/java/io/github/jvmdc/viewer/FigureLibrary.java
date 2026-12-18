package io.github.jvmdc.viewer;

import io.github.jvmdc.assets.AssetRoots;

import java.io.IOException;
import java.nio.file.Path;

/** Loads one posed body from the converted figure manifests. */
public final class FigureLibrary {
    private FigureLibrary() {
    }

    public static boolean available(String species, String body) {
        try {
            return find(species, body) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** Idle clip when the body has one. The rig is ready to draw. */
    public static FigureAnim load(String species, String body) throws IOException {
        return load(species, body, null);
    }

    /** Idle clip when the body has one, with the rig set to the given state. */
    public static FigureAnim load(String species, String body, String state) throws IOException {
        NpcFigure.Assembly assembly = findAssembly(species, body);
        if (assembly == null) {
            return null;
        }
        FigureAnim rig = "bird_medium".equals(assembly.body)
                ? BirdIdle.load(assembly)
                : AnimalIdle.load(assembly);
        if (rig == null) {
            return null;
        }
        if (rig instanceof AnimalIdle.Rig animalRig) {
            animalRig.setState(state);
        }
        for (int i = 0; i < rig.clipCount(); i++) {
            if ("Idle".equals(rig.clipName(i))) {
                rig.setClip(i);
                break;
            }
        }
        return rig;
    }

    /** Assembly with this species and body, if one is available. */
    public static NpcFigure.Assembly findAssembly(String species, String body) throws IOException {
        AssetRoots roots = AssetRoots.locate();
        Path assets = roots.source != null ? roots.source : roots.assets;
        for (NpcFigure.Assembly assembly : NpcFigure.bodies(assets)) {
            if (body.equals(assembly.body) && species.equals(assembly.species)) {
                return assembly;
            }
        }
        return null;
    }

    private static NpcFigure.Assembly find(String species, String body) throws IOException {
        return findAssembly(species, body);
    }
}
