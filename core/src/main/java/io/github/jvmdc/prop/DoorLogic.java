package io.github.jvmdc.prop;

import io.github.sosgames.engine.procgen.dungeon.common.Tile;

import java.util.Set;

/**
 * Door state transitions. Pure logic over the {@link Door} component: interact toggles plain
 * doors, a matching key opens a locked door, inspection reveals hidden doors, and breaking a
 * wooden door leaves it BROKEN. Wired gates (non-empty {@code signalId}) ignore manual
 * interaction and wait for the mechanism network.
 */
public final class DoorLogic {
    private DoorLogic() {
    }

    /** Starting state for a door tile: stuck shut, locked, or hidden behind its frame. */
    public static DoorState initialState(Tile tile) {
        if (tile == Tile.LOCKED_DOOR) {
            return DoorState.LOCKED;
        }
        if (tile == Tile.SECRET_DOOR) {
            return DoorState.HIDDEN;
        }
        return DoorState.CLOSED;
    }

    /** Lock ids are assigned in row-major scan order by the spawner and the key placer alike. */
    public static String lockIdFor(int lockedIndex) {
        return "lock_" + (lockedIndex + 1);
    }

    public static boolean canPass(DoorState state) {
        return state == DoorState.OPEN || state == DoorState.BROKEN;
    }

    /** The interact verb: open, close, or unlock-and-open with a matching key. Returns true on change. */
    public static boolean interact(Door door, Set<String> heldKeys) {
        if (!door.signalId.isEmpty()) {
            return false;
        }
        return switch (door.state) {
            case CLOSED -> {
                door.state = DoorState.OPEN;
                yield true;
            }
            case OPEN -> {
                door.state = DoorState.CLOSED;
                yield true;
            }
            case LOCKED -> {
                if (heldKeys != null && heldKeys.contains(door.lockId)) {
                    door.state = DoorState.OPEN;
                    yield true;
                }
                yield false;
            }
            case HIDDEN, BROKEN -> false;
        };
    }

    /** Inspection or a trigger reveals a hidden door as an ordinary closed door. */
    public static boolean reveal(Door door) {
        if (door.state != DoorState.HIDDEN) {
            return false;
        }
        door.state = DoorState.CLOSED;
        return true;
    }

    /** Breaks a wooden door. Already broken stays broken; open doors splinter shut and broken. */
    public static boolean breakDoor(Door door) {
        if (door.state == DoorState.BROKEN) {
            return false;
        }
        door.state = DoorState.BROKEN;
        return true;
    }

    /** Mechanism-driven state for wired gates: only OPEN/CLOSED signals are accepted. */
    public static boolean applySignal(Door door, boolean open) {
        if (door.signalId.isEmpty()) {
            return false;
        }
        DoorState next = open ? DoorState.OPEN : DoorState.CLOSED;
        if (door.state == next || door.state == DoorState.BROKEN) {
            return false;
        }
        door.state = next;
        return true;
    }

    /** Keeps the collider in step: passable doors block neither movement nor sight. */
    public static void syncCollider(Door door, PropCollider collider) {
        boolean passable = canPass(door.state);
        collider.blocksMovement = !passable;
        collider.blocksSight = !passable;
    }
}
