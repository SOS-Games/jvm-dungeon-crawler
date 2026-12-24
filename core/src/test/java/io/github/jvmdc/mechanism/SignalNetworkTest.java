package io.github.jvmdc.mechanism;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmdc.mechanism.SignalNetwork.Kind;
import io.github.jvmdc.prop.Door;
import io.github.jvmdc.prop.DoorState;
import org.junit.jupiter.api.Test;

class SignalNetworkTest {
    @Test
    void switchDrivesGateAndDoor() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("sw", Kind.SWITCH);
        network.addNode("gate", Kind.GATE);
        network.wire("sw", "gate");
        Door door = new Door();
        door.state = DoorState.CLOSED;
        door.signalId = "gate";
        network.linkDoor("gate", door);

        SignalNetwork.TickResult first = network.tick();
        assertFalse(network.output("gate"));
        assertEquals(DoorState.CLOSED, door.state);

        network.setSwitch("sw", true);
        SignalNetwork.TickResult second = network.tick();
        assertTrue(network.output("gate"));
        assertEquals(DoorState.OPEN, door.state);
        assertTrue(second.events().stream().anyMatch(
                event -> event.nodeId().equals("gate") && event.active()));
        assertFalse(second.overflowed());
        assertTrue(first.changedNodeIds().isEmpty());

        network.toggleSwitch("sw");
        network.tick();
        assertFalse(network.output("gate"));
        assertEquals(DoorState.CLOSED, door.state);
    }

    @Test
    void andGateTruthTable() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("a", Kind.SWITCH);
        network.addNode("b", Kind.SWITCH);
        network.addNode("and", Kind.GATE_AND);
        network.addNode("out", Kind.GATE);
        network.wire("a", "and");
        network.wire("b", "and");
        network.wire("and", "out");

        assertAnd(network, false, false, false);
        assertAnd(network, true, false, false);
        assertAnd(network, false, true, false);
        assertAnd(network, true, true, true);
    }

    private static void assertAnd(SignalNetwork network, boolean a, boolean b, boolean expected) {
        network.setSwitch("a", a);
        network.setSwitch("b", b);
        network.tick();
        assertEquals(expected, network.output("out"), "a=" + a + " b=" + b);
    }

    @Test
    void timedSwitchAutoResets() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("t", Kind.TIMED_SWITCH, 3);
        network.addNode("lamp", Kind.GATE);
        network.wire("t", "lamp");

        network.triggerTimed("t");
        assertTrue(network.output("t"));
        network.tick();
        assertTrue(network.output("lamp"));
        network.tick();
        assertTrue(network.output("t"));
        network.tick();
        assertFalse(network.output("t"));
        assertFalse(network.output("lamp"));
    }

    @Test
    void signalTimerDelaysByTicks() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("sw", Kind.SWITCH);
        network.addNode("slow", Kind.SIGNAL_TIMER, 2);
        network.addNode("out", Kind.GATE);
        network.wire("sw", "slow");
        network.wire("slow", "out");

        network.setSwitch("sw", true);
        network.tick();
        assertFalse(network.output("out"));
        network.tick();
        assertFalse(network.output("out"));
        network.tick();
        assertTrue(network.output("out"));

        network.setSwitch("sw", false);
        network.tick();
        assertTrue(network.output("out"));
        network.tick();
        assertTrue(network.output("out"));
        network.tick();
        assertFalse(network.output("out"));
    }

    @Test
    void zeroDelayTimerPassesThrough() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("sw", Kind.SWITCH);
        network.addNode("thru", Kind.SIGNAL_TIMER, 0);
        network.wire("sw", "thru");
        network.setSwitch("sw", true);
        network.tick();
        assertTrue(network.output("thru"));
    }

    @Test
    void pressurePlateAndButtonMomentary() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("plate", Kind.PRESSURE_PLATE);
        network.addNode("btn", Kind.WALL_BUTTON);
        network.addNode("or", Kind.WIRE);
        network.addNode("lamp", Kind.GATE);
        network.wire("plate", "or");
        network.wire("btn", "or");
        network.wire("or", "lamp");

        network.tick();
        assertFalse(network.output("lamp"));
        network.setOccupied("plate", true);
        network.tick();
        assertTrue(network.output("lamp"));
        network.setOccupied("plate", false);
        network.tick();
        assertFalse(network.output("lamp"));

        network.pulseButton("btn");
        network.tick();
        assertTrue(network.output("lamp"));
        network.tick();
        assertFalse(network.output("lamp"));
    }

    @Test
    void cyclicWiringSettles() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("sw", Kind.SWITCH);
        network.addNode("w1", Kind.WIRE);
        network.addNode("w2", Kind.WIRE);
        network.addNode("out", Kind.GATE);
        network.wire("sw", "w1");
        network.wire("w1", "w2");
        network.wire("w2", "w1");
        network.wire("w2", "out");

        network.setSwitch("sw", true);
        SignalNetwork.TickResult result = network.tick();
        assertTrue(network.output("out"));
        assertFalse(result.overflowed());
        network.setSwitch("sw", false);
        // The cycle is monotone OR wiring: with the switch off the loop holds its last
        // settled state only if a node feeds itself; w1/w2 feed each other, so they stay
        // on. That is the documented latch behaviour of a wired loop.
        network.tick();
        assertTrue(network.output("w1"));
    }

    @Test
    void crystalAndWallLockEmitters() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("crystal", Kind.POWER_CRYSTAL);
        network.addNode("lock", Kind.WALL_LOCK);
        network.addNode("and", Kind.GATE_AND);
        network.wire("crystal", "and");
        network.wire("lock", "and");

        network.setCharged("crystal", true);
        network.tick();
        assertFalse(network.output("and"));
        network.setKeyHeld("lock", true);
        network.tick();
        assertTrue(network.output("and"));
    }

    @Test
    void unknownAndDuplicateNodesFail() {
        SignalNetwork network = new SignalNetwork();
        network.addNode("a", Kind.SWITCH);
        assertThrows(IllegalArgumentException.class, () -> network.addNode("a", Kind.WIRE));
        assertThrows(IllegalArgumentException.class, () -> network.wire("a", "missing"));
        assertThrows(IllegalArgumentException.class, () -> network.setSwitch("missing", true));
        assertThrows(IllegalArgumentException.class, () -> network.addNode("bad", Kind.SIGNAL_TIMER, -1));
    }
}
