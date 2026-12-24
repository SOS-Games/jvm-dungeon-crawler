package io.github.jvmdc.prop;

import com.badlogic.ashley.core.Component;
import io.github.jvmdc.run.LootPlacer;

import java.util.ArrayList;
import java.util.List;

/** A chest that is not a chest. Until revealed it draws exactly like one. */
public final class Mimic implements Component {
    /** Monster kind id used when the mimic wakes. */
    public String kindId = "";
    public boolean revealed;
    /** Loot dropped when it dies, shared with the chest it replaced. */
    public final List<LootPlacer.PickupSpot> contents = new ArrayList<>();
}
