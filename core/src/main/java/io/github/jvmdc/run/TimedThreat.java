package io.github.jvmdc.run;

/**
 * Timed-pursuit floor pressure. A pure tick counter: armed threats warn at 70% of the budget
 * and expire at 100%. The game loop decides what expiry does (pursuit spawn, reset, damage).
 */
public final class TimedThreat {
    public enum Advance { NONE, WARNING_STARTED, EXPIRED }

    private final int budgetTicks;
    private int elapsed;
    private boolean armed;
    private boolean warned;

    private TimedThreat(int budgetTicks, boolean armed) {
        if (budgetTicks < 1) {
            throw new IllegalArgumentException("budgetTicks");
        }
        this.budgetTicks = budgetTicks;
        this.armed = armed;
    }

    public static TimedThreat armed(int budgetTicks) {
        return new TimedThreat(budgetTicks, true);
    }

    public static TimedThreat dormant(int budgetTicks) {
        return new TimedThreat(budgetTicks, false);
    }

    public void arm() {
        armed = true;
    }

    public boolean armed() {
        return armed;
    }

    public Advance tick() {
        if (!armed || expired()) {
            return Advance.NONE;
        }
        elapsed++;
        if (expired()) {
            return Advance.EXPIRED;
        }
        if (!warned && elapsed * 10 >= budgetTicks * 7) {
            warned = true;
            return Advance.WARNING_STARTED;
        }
        return Advance.NONE;
    }

    public boolean warning() {
        return armed && !expired() && elapsed * 10 >= budgetTicks * 7;
    }

    public boolean expired() {
        return elapsed >= budgetTicks;
    }

    public int remainingTicks() {
        return Math.max(0, budgetTicks - elapsed);
    }

    /** 0 at arming, 1 at expiry. */
    public float pressure() {
        return Math.min(1.0f, elapsed / (float) budgetTicks);
    }
}
