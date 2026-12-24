package io.github.jvmdc.prop;

import com.badlogic.ashley.core.Component;

/** An interactive fixture and its cooldown. Altar alignment is -1, 0, or 1. */
public final class Fixture implements Component {
    public FixtureKind kind = FixtureKind.FOUNTAIN;
    public int alignment;
    public int cooldown;
}
