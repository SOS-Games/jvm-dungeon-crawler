package io.github.jvmdc.prop;

import com.badlogic.ashley.core.Component;

/** A floor pickup waiting to be walked over. Gold pickups carry no item id. */
public final class Pickup implements Component {
    public String itemId = "";
    public int count = 1;
    public int gold;
    /** Lock this key opens, for {@code "key"} pickups. */
    public String lockId = "";
    public boolean taken;
}
