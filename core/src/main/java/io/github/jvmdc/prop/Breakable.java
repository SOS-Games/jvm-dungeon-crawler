package io.github.jvmdc.prop;

import com.badlogic.ashley.core.Component;
import io.github.jvmdc.run.LootPlacer;

import java.util.ArrayList;
import java.util.List;

/** A smashable container (pot, barrel, crate) and what spills out. */
public final class Breakable implements Component {
    public String containerId = "";
    public boolean broken;
    public final List<LootPlacer.PickupSpot> contents = new ArrayList<>();
}
