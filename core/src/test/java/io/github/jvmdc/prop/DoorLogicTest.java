package io.github.jvmdc.prop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import org.junit.jupiter.api.Test;

import java.util.Set;

class DoorLogicTest {
    @Test
    void plainDoorTogglesAndSyncsCollider() {
        Door door = door(DoorState.CLOSED, "");
        PropCollider collider = new PropCollider();
        DoorLogic.syncCollider(door, collider);
        assertTrue(collider.blocksMovement);
        assertTrue(collider.blocksSight);

        assertTrue(DoorLogic.interact(door, Set.of()));
        assertEquals(DoorState.OPEN, door.state);
        DoorLogic.syncCollider(door, collider);
        assertFalse(collider.blocksMovement);
        assertFalse(collider.blocksSight);

        assertTrue(DoorLogic.interact(door, Set.of()));
        assertEquals(DoorState.CLOSED, door.state);
    }

    @Test
    void lockedDoorNeedsItsKey() {
        Door door = door(DoorState.LOCKED, "lock_1");
        assertFalse(DoorLogic.interact(door, Set.of()));
        assertEquals(DoorState.LOCKED, door.state);
        assertFalse(DoorLogic.interact(door, Set.of("lock_2")));
        assertTrue(DoorLogic.interact(door, Set.of("lock_1")));
        assertEquals(DoorState.OPEN, door.state);
    }

    @Test
    void hiddenDoorRevealsThenOpens() {
        Door door = door(DoorState.HIDDEN, "");
        assertFalse(DoorLogic.interact(door, Set.of()));
        assertTrue(DoorLogic.reveal(door));
        assertEquals(DoorState.CLOSED, door.state);
        assertTrue(DoorLogic.interact(door, Set.of()));
        assertEquals(DoorState.OPEN, door.state);
    }

    @Test
    void breakingLeavesDoorPassableAndStuck() {
        Door door = door(DoorState.LOCKED, "lock_1");
        assertTrue(DoorLogic.breakDoor(door));
        assertEquals(DoorState.BROKEN, door.state);
        assertTrue(DoorLogic.canPass(door.state));
        assertFalse(DoorLogic.breakDoor(door));
        assertFalse(DoorLogic.interact(door, Set.of("lock_1")));
    }

    @Test
    void wiredGateIgnoresHandsAndFollowsSignals() {
        Door door = door(DoorState.CLOSED, "");
        door.signalId = "gate_a";
        assertFalse(DoorLogic.interact(door, Set.of()));
        assertTrue(DoorLogic.applySignal(door, true));
        assertEquals(DoorState.OPEN, door.state);
        assertTrue(DoorLogic.applySignal(door, false));
        assertEquals(DoorState.CLOSED, door.state);
        assertFalse(DoorLogic.applySignal(door, false));
    }

    @Test
    void initialStatesMatchTiles() {
        assertEquals(DoorState.CLOSED, DoorLogic.initialState(Tile.DOOR));
        assertEquals(DoorState.LOCKED, DoorLogic.initialState(Tile.LOCKED_DOOR));
        assertEquals(DoorState.HIDDEN, DoorLogic.initialState(Tile.SECRET_DOOR));
        assertEquals("lock_1", DoorLogic.lockIdFor(0));
        assertEquals("lock_3", DoorLogic.lockIdFor(2));
    }

    private static Door door(DoorState state, String lockId) {
        Door door = new Door();
        door.state = state;
        door.lockId = lockId;
        return door;
    }
}
