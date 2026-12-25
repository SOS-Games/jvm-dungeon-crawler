package io.github.jvmdc.monster;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Matrix4;
import io.github.jvmdc.prop.PropCollider;
import io.github.jvmdc.prop.PropTransform;
import io.github.jvmdc.world.BlockChunks;
import io.github.jvmdc.render.ForwardRenderer;
import io.github.jvmdc.viewer.FigureAnim;
import io.github.jvmdc.viewer.FigureLibrary;

import java.util.HashMap;
import java.util.Map;

/** Draws spawned bodies with the same lights already uploaded for props. */
public final class MonsterView {
    private static final ComponentMapper<PropTransform> TRANSFORM = ComponentMapper.getFor(PropTransform.class);
    private static final ComponentMapper<MonsterBody> BODY = ComponentMapper.getFor(MonsterBody.class);
    private static final ComponentMapper<PropCollider> COLLIDER = ComponentMapper.getFor(PropCollider.class);

    private final Map<String, FigureAnim> rigs = new HashMap<>();
    private final Map<String, float[]> bounds = new HashMap<>();
    private final Matrix4 model = new Matrix4();
    private float requestedScale = 1f;

    public void setScale(float scale) {
        requestedScale = scale;
    }

    public void attach(Engine engine) {
        if (engine == null) {
            return;
        }
        ImmutableArray<Entity> entities = engine.getEntitiesFor(Family.all(PropTransform.class, MonsterBody.class).get());
        for (Entity entity : entities) {
            MonsterBody body = BODY.get(entity);
            FigureAnim rig = rig(body);
            if (rig == null) {
                continue;
            }
            float[] box = bounds.get(body.id);
            float scale = MonsterFit.scaleToTile(requestedScale, box);
            body.scale = scale;
            PropTransform transform = TRANSFORM.get(entity);
            transform.y = body.flyer
                    ? BlockChunks.FLOOR + BlockChunks.STORY * 0.5f
                    : MonsterFit.footY(scale, box[1]);
            PropCollider collider = COLLIDER.get(entity);
            if (collider != null) {
                collider.halfX = Math.max(1f, (box[3] - box[0]) * 0.5f * scale);
                collider.halfY = Math.max(1f, (box[4] - box[1]) * 0.5f * scale);
                collider.halfZ = Math.max(1f, (box[5] - box[2]) * 0.5f * scale);
            }
        }
    }

    /**
     * Advances every rig, first switching each kind's clip to match the most
     * active behaviour state on the floor (attack over chase over locomotion).
     */
    public void tick(Engine engine, float dt) {
        if (engine != null) {
            ComponentMapper<MonsterAi> aiMapper = ComponentMapper.getFor(MonsterAi.class);
            Map<String, MonsterAi.State> dominant = new HashMap<>();
            ImmutableArray<Entity> entities = engine.getEntitiesFor(
                    Family.all(MonsterBody.class, MonsterAi.class).get());
            for (Entity entity : entities) {
                MonsterBody body = BODY.get(entity);
                MonsterAi ai = aiMapper.get(entity);
                if (body == null || ai == null) {
                    continue;
                }
                dominant.merge(body.id, ai.state,
                        (a, b) -> statePriority(a) >= statePriority(b) ? a : b);
            }
            for (Map.Entry<String, MonsterAi.State> entry : dominant.entrySet()) {
                FigureAnim rig = rigs.get(entry.getKey());
                int index = rig != null ? clipIndexFor(rig, entry.getValue()) : -1;
                if (rig != null && index >= 0 && rig.clip() != index) {
                    rig.setClip(index);
                }
            }
        }
        for (FigureAnim rig : rigs.values()) {
            rig.tick(dt);
        }
    }

    static int statePriority(MonsterAi.State state) {
        return switch (state) {
            case ATTACK -> 5;
            case CHASE -> 4;
            case BACK -> 3;
            case RETURN, PATROL -> 2;
            case IDLE, DEAD -> 0;
        };
    }

    /** First preferred clip this rig actually has for the state, or -1. */
    static int clipIndexFor(FigureAnim rig, MonsterAi.State state) {
        String[] preferences = switch (state) {
            case ATTACK -> new String[] {"Strike", "Walk", "Idle"};
            case CHASE -> new String[] {"Fly", "Run", "Walk", "Idle"};
            case BACK, RETURN, PATROL -> new String[] {"Walk", "Idle"};
            case IDLE, DEAD -> new String[] {"Idle"};
        };
        for (String preference : preferences) {
            for (int i = 0; i < rig.clipCount(); i++) {
                if (preference.equals(rig.clipName(i))) {
                    return i;
                }
            }
        }
        return -1;
    }

    public void draw(Engine engine, ForwardRenderer renderer, Camera camera) {
        if (engine == null) {
            return;
        }
        ImmutableArray<Entity> entities = engine.getEntitiesFor(Family.all(PropTransform.class, MonsterBody.class).get());
        for (Entity entity : entities) {
            MonsterBody body = BODY.get(entity);
            FigureAnim rig = rigs.get(body.id);
            if (rig == null) {
                continue;
            }
            PropTransform transform = TRANSFORM.get(entity);
            model.idt();
            model.translate(transform.x, transform.y, transform.z);
            model.rotate(0f, 1f, 0f, transform.yaw);
            model.scale(body.scale, body.scale, body.scale);
            rig.draw(renderer, camera, model);
        }
    }

    public int clip(String id) {
        FigureAnim rig = rigs.get(id);
        return rig == null ? -1 : rig.clip();
    }

    public String clipName(String id) {
        FigureAnim rig = rigs.get(id);
        if (rig == null) {
            return "";
        }
        return rig.clipName(rig.clip());
    }

    public void dispose() {
        for (FigureAnim rig : rigs.values()) {
            rig.dispose();
        }
        rigs.clear();
        bounds.clear();
    }

    private FigureAnim rig(MonsterBody body) {
        if (rigs.containsKey(body.id)) {
            return rigs.get(body.id);
        }
        FigureAnim rig;
        try {
            rig = FigureLibrary.load(body.species, body.body);
        } catch (Exception e) {
            rig = null;
        }
        rigs.put(body.id, rig);
        if (rig != null) {
            bounds.put(body.id, rig.stoodBounds());
        }
        return rig;
    }
}
