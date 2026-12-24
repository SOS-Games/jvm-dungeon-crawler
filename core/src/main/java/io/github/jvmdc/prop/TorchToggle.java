package io.github.jvmdc.prop;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Entity;

/** Toggling wall torches on and off. */
public final class TorchToggle {
    private static final ComponentMapper<PropLight> LIGHT = ComponentMapper.getFor(PropLight.class);

    private TorchToggle() {
    }

    public static boolean isLit(Entity entity) {
        PropLight light = LIGHT.get(entity);
        return light != null && light.lit;
    }

    public static boolean setLit(Entity entity, boolean lit) {
        PropLight light = LIGHT.get(entity);
        if (light == null) {
            return false;
        }
        light.lit = lit;
        return true;
    }

    public static boolean toggle(Entity entity) {
        PropLight light = LIGHT.get(entity);
        if (light == null) {
            return false;
        }
        light.lit = !light.lit;
        return true;
    }
}
