package io.github.jvmdc.run;

/** One floor of a run, fully resolved from the progression table and the run seed. */
public final class FloorPlan {
    public final int floorIndex;
    /** Monster-table depth. Equals the floor index for now. */
    public final int depth;
    public final int regionIndex;
    public final String regionName;
    public final String biomeId;
    /** {@code "template"}, {@code "accretion"}, or {@code "fixed"}. */
    public final String layout;
    /** Fixed floor template id, or null for procedural layouts. */
    public final String templateId;
    /** -1 when the slot does not override the generator default. */
    public final int minRooms;
    public final int maxRooms;
    public final int subroomDepth;
    public final int trapBudget;
    public final int lootBudget;
    public final int monsterBudget;
    public final boolean secretBranch;
    public final boolean dark;
    public final boolean timedThreat;
    public final boolean hasShop;
    public final boolean hasBoss;
    public final boolean noExit;
    /** Per-floor generation seed, derived from the run seed. */
    public final long floorSeed;

    FloorPlan(int floorIndex, int depth, int regionIndex, String regionName, String biomeId,
            String layout, String templateId, int minRooms, int maxRooms, int subroomDepth,
            int trapBudget, int lootBudget, int monsterBudget, boolean secretBranch, boolean dark,
            boolean timedThreat, boolean hasShop, boolean hasBoss, boolean noExit, long floorSeed) {
        this.floorIndex = floorIndex;
        this.depth = depth;
        this.regionIndex = regionIndex;
        this.regionName = regionName;
        this.biomeId = biomeId;
        this.layout = layout;
        this.templateId = templateId;
        this.minRooms = minRooms;
        this.maxRooms = maxRooms;
        this.subroomDepth = subroomDepth;
        this.trapBudget = trapBudget;
        this.lootBudget = lootBudget;
        this.monsterBudget = monsterBudget;
        this.secretBranch = secretBranch;
        this.dark = dark;
        this.timedThreat = timedThreat;
        this.hasShop = hasShop;
        this.hasBoss = hasBoss;
        this.noExit = noExit;
        this.floorSeed = floorSeed;
    }

    public boolean isFixed() {
        return templateId != null;
    }
}
