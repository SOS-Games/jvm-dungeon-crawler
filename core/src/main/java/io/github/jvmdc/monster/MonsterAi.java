package io.github.jvmdc.monster;

import com.badlogic.ashley.core.Component;

import java.util.ArrayList;
import java.util.List;

/** Per-spawn behaviour state: what the monster is doing and where it is heading. */
public final class MonsterAi implements Component {
    public enum State {
        IDLE, PATROL, CHASE, ATTACK, BACK, RETURN, DEAD
    }

    public State state = State.IDLE;
    /** Ticked this frame (in range of the focus or a boss). */
    public boolean active;
    /** Has seen the player recently and is hunting. */
    public boolean alerted;
    /** Seconds since the player was last seen while alerted. */
    public float unseenSeconds;
    /** Countdown to the next path recompute. */
    public float repathSeconds;
    /** Seconds until the next attack lands. */
    public float attackCooldownSeconds;
    /** Seconds spent idle (patrol pacing uses this). */
    public float idleSeconds;
    /** Spawn tile the monster returns to. */
    public int homeTileX;
    public int homeTileY;
    public boolean homeSet;
    /** Last tile the player was seen on. */
    public int lastSeenTileX;
    public int lastSeenTileY;
    /** Current tile path (start exclusive, target inclusive); null means none planned. */
    public List<int[]> path;
    public int pathIndex;
    /** Bosses tick regardless of distance and leash to their arena instead of home. */
    public boolean boss;
    /** Rotating neighbour pick for idle roaming. */
    public int patrolStep;
    /** Per-floor spawn index; pack offsets and patrol spread derive from it. */
    public int formationSlot;
    /** Last sampled position for stuck detection. */
    public float stuckX;
    public float stuckZ;
    public float stuckSeconds;
    /** Seconds remaining in a sidestep/back-up manoeuvre, and its world target. */
    public float sidestepSeconds;
    public float sidestepX;
    public float sidestepZ;
    /** Clump-spread manoeuvre: active seconds remaining, cooldown, and world target. */
    public float spreadSeconds;
    public float spreadCooldownSeconds;
    public float spreadX;
    public float spreadZ;

    public void clearPath() {
        path = null;
        pathIndex = 0;
    }
}
