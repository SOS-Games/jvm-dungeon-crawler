package io.github.jvmdc.run;

/** The runner's vital state between floors. Combat systems read and write this directly. */
public final class PlayerState {
    public int hp = 20;
    public int maxHp = 20;
    public boolean poisoned;
    public boolean cursed;
    /** -1, 0, or 1 for god alignment. Altars check it; nothing sets it yet. */
    public int alignment;
    private final Inventory inventory = new Inventory();

    public Inventory inventory() {
        return inventory;
    }

    /** Heals up to the cap. Returns the amount actually recovered. */
    public int heal(int amount) {
        int before = hp;
        hp = Math.min(maxHp, hp + Math.max(0, amount));
        return hp - before;
    }

    /** Deals damage down to 0. Returns the amount actually dealt. */
    public int hurt(int amount) {
        int before = hp;
        hp = Math.max(0, hp - Math.max(0, amount));
        return before - hp;
    }

    public boolean alive() {
        return hp > 0;
    }
}
