package io.github.jvmdc.mechanism;

import io.github.jvmdc.prop.Door;
import io.github.jvmdc.prop.DoorLogic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Headless tile-circuit simulation. Nodes are emitters (switches, plates, buttons, crystals),
 * relays and gates (wires, AND gates, timers), and receivers (gates, builders, wind, sound).
 * {@link #tick()} propagates signals to a fixed point, bounded by a step cap so cyclic wiring
 * always terminates. Registration order is preserved everywhere, so runs are deterministic.
 * Receiver changes are reported as {@link SignalEvent}s, and GATE nodes can drive doors directly.
 */
public final class SignalNetwork {
    public enum Kind {
        WIRE,
        SWITCH,
        TIMED_SWITCH,
        PRESSURE_PLATE,
        WALL_BUTTON,
        WALL_LOCK,
        SIGNAL_TIMER,
        GATE_AND,
        POWER_CRYSTAL,
        PEDESTAL,
        GATE,
        WALL_BUILDER,
        WALL_BUSTER,
        WIND,
        SOUND_SOURCE
    }

    /** A receiver node changed state during a tick. */
    public record SignalEvent(String nodeId, Kind kind, boolean active) {
    }

    /** Outcome of one tick: changed nodes, receiver events, and whether the step cap was hit. */
    public record TickResult(List<String> changedNodeIds, List<SignalEvent> events,
            int steps, boolean overflowed) {
    }

    private static final int DEFAULT_MAX_STEPS = 64;

    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private final List<DoorLink> doorLinks = new ArrayList<>();
    private final int maxSteps;

    public SignalNetwork() {
        this(DEFAULT_MAX_STEPS);
    }

    public SignalNetwork(int maxSteps) {
        if (maxSteps < 1) {
            throw new IllegalArgumentException("maxSteps");
        }
        this.maxSteps = maxSteps;
    }

    /** Adds a node. For TIMED_SWITCH, {@code amount} is its on-duration in ticks (default 10). */
    public void addNode(String id, Kind kind) {
        addNode(id, kind, 0);
    }

    /** Adds a node. For SIGNAL_TIMER, {@code amount} is its delay in ticks. */
    public void addNode(String id, Kind kind, int amount) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("node id must be non-blank");
        }
        if (nodes.containsKey(id)) {
            throw new IllegalArgumentException("duplicate node '" + id + "'");
        }
        if (kind == Kind.SIGNAL_TIMER && amount < 0) {
            throw new IllegalArgumentException("timer delay for '" + id + "' must not be negative");
        }
        Node node = new Node(id, kind);
        node.amount = kind == Kind.TIMED_SWITCH && amount < 1 ? 10 : amount;
        nodes.put(id, node);
    }

    /** Directed signal edge: {@code fromId} feeds {@code toId}. */
    public void wire(String fromId, String toId) {
        Node from = require(fromId);
        Node to = require(toId);
        to.inputs.add(from);
    }

    /** Binds a GATE node's output to a door's signal input. */
    public void linkDoor(String gateNodeId, Door door) {
        require(gateNodeId);
        doorLinks.add(new DoorLink(gateNodeId, door));
    }

    public void setSwitch(String id, boolean on) {
        require(id, Kind.SWITCH).on = on;
    }

    public void toggleSwitch(String id) {
        Node node = require(id, Kind.SWITCH);
        node.on = !node.on;
    }

    /** Turns a timed switch on for its configured duration. */
    public void triggerTimed(String id) {
        Node node = require(id, Kind.TIMED_SWITCH);
        node.remaining = node.amount;
        node.output = true;
    }

    public void setOccupied(String id, boolean occupied) {
        require(id, Kind.PRESSURE_PLATE).occupied = occupied;
    }

    /** Momentary press: the button reads true for the next tick, then releases. */
    public void pulseButton(String id) {
        require(id, Kind.WALL_BUTTON).pulsed = true;
    }

    public void setButtonHeld(String id, boolean held) {
        require(id, Kind.WALL_BUTTON).held = held;
    }

    /** Key-style emitter: output follows whether the matching key is held. */
    public void setKeyHeld(String id, boolean held) {
        require(id, Kind.WALL_LOCK).held = held;
    }

    public void setCharged(String id, boolean charged) {
        Node node = require(id);
        if (node.kind != Kind.POWER_CRYSTAL && node.kind != Kind.PEDESTAL) {
            throw new IllegalArgumentException("node '" + id + "' cannot be charged");
        }
        node.on = charged;
    }

    public boolean output(String id) {
        return require(id).output;
    }

    /** Advances one tick: timed switches count down, signals settle, doors and events update. */
    public TickResult tick() {
        for (Node node : nodes.values()) {
            if (node.kind == Kind.TIMED_SWITCH && node.remaining > 0) {
                node.remaining--;
            }
        }
        List<String> changed = new ArrayList<>();
        List<SignalEvent> events = new ArrayList<>();
        for (Node node : nodes.values()) {
            if (isEmitter(node.kind)) {
                boolean next = compute(node);
                if (next != node.output) {
                    node.output = next;
                    changed.add(node.id);
                }
            }
        }
        for (Node node : nodes.values()) {
            if (node.kind == Kind.SIGNAL_TIMER && node.amount > 0) {
                node.history.addLast(anyInput(node));
                if (node.history.size() > node.amount) {
                    boolean delayed = node.history.pollFirst();
                    if (delayed != node.output) {
                        node.output = delayed;
                        changed.add(node.id);
                    }
                }
            }
        }
        int steps = 0;
        boolean overflowed = false;
        boolean settling = true;
        while (settling) {
            settling = false;
            steps++;
            for (Node node : nodes.values()) {
                boolean next = compute(node);
                if (next != node.output) {
                    node.output = next;
                    settling = true;
                    if (!changed.contains(node.id)) {
                        changed.add(node.id);
                    }
                }
            }
            if (settling && steps >= maxSteps) {
                overflowed = true;
                settling = false;
            }
        }
        for (Node node : nodes.values()) {
            if (node.pulsed) {
                node.pulsed = false;
            }
        }
        for (String id : changed) {
            Node node = nodes.get(id);
            if (isReceiver(node.kind)) {
                events.add(new SignalEvent(node.id, node.kind, node.output));
            }
        }
        for (DoorLink link : doorLinks) {
            DoorLogic.applySignal(link.door(), nodes.get(link.nodeId()).output);
        }
        return new TickResult(List.copyOf(changed), List.copyOf(events), steps, overflowed);
    }

    private boolean compute(Node node) {
        return switch (node.kind) {
            case SWITCH, POWER_CRYSTAL, PEDESTAL -> node.on;
            case TIMED_SWITCH -> node.remaining > 0;
            case PRESSURE_PLATE -> node.occupied;
            case WALL_BUTTON -> node.pulsed || node.held;
            case WALL_LOCK -> node.held;
            case SIGNAL_TIMER -> node.amount == 0 ? anyInput(node) : node.output;
            case GATE_AND -> allInputs(node);
            case WIRE, GATE, WALL_BUILDER, WALL_BUSTER, WIND, SOUND_SOURCE -> anyInput(node);
        };
    }

    private boolean anyInput(Node node) {
        for (Node input : node.inputs) {
            if (input.output) {
                return true;
            }
        }
        return false;
    }

    private boolean allInputs(Node node) {
        if (node.inputs.isEmpty()) {
            return false;
        }
        for (Node input : node.inputs) {
            if (!input.output) {
                return false;
            }
        }
        return true;
    }

    private static boolean isEmitter(Kind kind) {
        return switch (kind) {
            case SWITCH, TIMED_SWITCH, PRESSURE_PLATE, WALL_BUTTON, WALL_LOCK,
                    POWER_CRYSTAL, PEDESTAL -> true;
            default -> false;
        };
    }

    private static boolean isReceiver(Kind kind) {
        return switch (kind) {
            case GATE, WALL_BUILDER, WALL_BUSTER, WIND, SOUND_SOURCE -> true;
            default -> false;
        };
    }

    private Node require(String id) {
        Node node = nodes.get(id);
        if (node == null) {
            throw new IllegalArgumentException("unknown node '" + id + "'");
        }
        return node;
    }

    private Node require(String id, Kind kind) {
        Node node = require(id);
        if (node.kind != kind) {
            throw new IllegalArgumentException("node '" + id + "' is " + node.kind + ", not " + kind);
        }
        return node;
    }

    private record DoorLink(String nodeId, Door door) {
    }

    private static final class Node {
        final String id;
        final Kind kind;
        final List<Node> inputs = new ArrayList<>();
        final Deque<Boolean> history = new ArrayDeque<>();
        int amount;
        int remaining;
        boolean output;
        boolean on;
        boolean occupied;
        boolean pulsed;
        boolean held;

        Node(String id, Kind kind) {
            this.id = id;
            this.kind = kind;
        }
    }
}
