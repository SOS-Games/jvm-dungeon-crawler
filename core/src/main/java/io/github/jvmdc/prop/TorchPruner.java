package io.github.jvmdc.prop;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;

import java.util.ArrayList;
import java.util.List;

/**
 * Removes redundant clustered torches. Entities are scanned in spawn order; a torch too close
 * to an already-kept torch is removed. Dark floors pass a wider spacing so their torches
 * spread out and matter more.
 */
public final class TorchPruner {
    private static final ComponentMapper<PropLight> LIGHT = ComponentMapper.getFor(PropLight.class);

    private TorchPruner() {
    }

    /** Returns how many torches were removed. */
    public static int prune(Engine engine, float minSpacingVoxels) {
        if (engine == null || minSpacingVoxels <= 0f) {
            return 0;
        }
        float spacing2 = minSpacingVoxels * minSpacingVoxels;
        List<float[]> kept = new ArrayList<>();
        List<Entity> doomed = new ArrayList<>();
        ImmutableArray<Entity> entities = engine.getEntitiesFor(
                Family.all(PropLight.class, PropTransform.class).get());
        for (Entity entity : entities) {
            PropLight light = LIGHT.get(entity);
            boolean clustered = false;
            for (float[] pos : kept) {
                float dx = light.x - pos[0];
                float dy = light.y - pos[1];
                float dz = light.z - pos[2];
                if (dx * dx + dy * dy + dz * dz < spacing2) {
                    clustered = true;
                    break;
                }
            }
            if (clustered) {
                doomed.add(entity);
            } else {
                kept.add(new float[] {light.x, light.y, light.z});
            }
        }
        for (Entity entity : doomed) {
            engine.removeEntity(entity);
        }
        return doomed.size();
    }
}
