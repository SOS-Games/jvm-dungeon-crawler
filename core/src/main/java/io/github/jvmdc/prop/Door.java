package io.github.jvmdc.prop;

import com.badlogic.ashley.core.Component;

/** A door prop's mutable state. The collider beside it is kept in sync by {@link DoorLogic}. */
public final class Door implements Component {
    public DoorState state = DoorState.CLOSED;
    /** Key id that opens this door, or empty when no key is involved. */
    public String lockId = "";
    /** Circuit signal that drives this door, or empty for manual doors. */
    public String signalId = "";
    public int tileX;
    public int tileY;
}
