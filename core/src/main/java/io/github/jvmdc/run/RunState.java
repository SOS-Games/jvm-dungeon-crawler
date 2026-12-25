package io.github.jvmdc.run;

/** One run: a seed, the progression table, and the floor currently being generated. */
public final class RunState {
    private final long runSeed;
    private final Progression progression;
    private final Inventory inventory = new Inventory();
    private final StationScheduler stationScheduler;
    private int floorIndex;
    private FloorPlan plan;

    private RunState(long runSeed, Progression progression, int floorIndex) {
        this.runSeed = runSeed;
        this.progression = progression;
        this.stationScheduler = new StationScheduler(runSeed);
        this.floorIndex = floorIndex;
        this.plan = progression.plan(runSeed, floorIndex);
    }

    public static RunState start(long runSeed, Progression progression) {
        return new RunState(runSeed, progression, 0);
    }

    /** Starts a fresh run (new inventory and scheduling) at the given floor. */
    public static RunState startAt(long runSeed, Progression progression, int floorIndex) {
        if (floorIndex < 0) {
            throw new IllegalArgumentException("floorIndex");
        }
        return new RunState(runSeed, progression, floorIndex);
    }

    public long runSeed() {
        return runSeed;
    }

    public Progression progression() {
        return progression;
    }

    public int floorIndex() {
        return floorIndex;
    }

    public int depth() {
        return plan.depth;
    }

    public String biomeId() {
        return plan.biomeId;
    }

    public FloorPlan plan() {
        return plan;
    }

    public long floorSeed() {
        return plan.floorSeed;
    }

    /** Items, gold, and keys carried between floors. */
    public Inventory inventory() {
        return inventory;
    }

    /** Which stations appear on which floors of this run. */
    public StationScheduler stationScheduler() {
        return stationScheduler;
    }

    /** Moves to the next floor and resolves its plan. */
    public FloorPlan advance() {
        floorIndex++;
        plan = progression.plan(runSeed, floorIndex);
        return plan;
    }

    /** Advances past fixed floors until a procedural floor (boss floors hidden). */
    public FloorPlan skipFixedFloors() {
        while (plan.isFixed()) {
            advance();
        }
        return plan;
    }

    /** Steps back past fixed floors until a procedural floor (boss floors hidden). */
    public FloorPlan skipFixedFloorsBackward() {
        while (plan.isFixed() && floorIndex > 0) {
            jumpTo(floorIndex - 1);
        }
        return plan;
    }

    /** Jumps straight to a floor (testing aid): re-resolves the plan, keeps carried state. */
    public FloorPlan jumpTo(int targetFloorIndex) {
        if (targetFloorIndex < 0) {
            throw new IllegalArgumentException("floorIndex");
        }
        floorIndex = targetFloorIndex;
        plan = progression.plan(runSeed, floorIndex);
        return plan;
    }
}
