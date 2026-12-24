package io.github.jvmdc.prop;

/** Runtime state of a door prop. OPEN and BROKEN let actors and sight through. */
public enum DoorState {
    CLOSED,
    OPEN,
    LOCKED,
    HIDDEN,
    BROKEN
}
