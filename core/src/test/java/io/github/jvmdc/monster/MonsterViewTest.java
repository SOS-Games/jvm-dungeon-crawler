package io.github.jvmdc.monster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Matrix4;
import io.github.jvmdc.render.ForwardRenderer;
import io.github.jvmdc.viewer.FigureAnim;
import org.junit.jupiter.api.Test;

class MonsterViewTest {
    @Test
    void clipChoiceFollowsBehaviourState() {
        FakeRig rig = new FakeRig();
        assertEquals(1, MonsterView.clipIndexFor(rig, MonsterAi.State.IDLE));
        assertEquals(2, MonsterView.clipIndexFor(rig, MonsterAi.State.PATROL));
        assertEquals(2, MonsterView.clipIndexFor(rig, MonsterAi.State.RETURN));
        assertEquals(4, MonsterView.clipIndexFor(rig, MonsterAi.State.CHASE));
        assertEquals(5, MonsterView.clipIndexFor(rig, MonsterAi.State.ATTACK));
    }

    @Test
    void clipChoiceFallsBackWhenClipMissing() {
        FakeRig rig = new FakeRig();
        rig.names = new String[] {"No anim", "Idle", "Walk"};
        assertEquals(2, MonsterView.clipIndexFor(rig, MonsterAi.State.CHASE));
        assertEquals(2, MonsterView.clipIndexFor(rig, MonsterAi.State.ATTACK));
        rig.names = new String[] {"No anim"};
        assertEquals(-1, MonsterView.clipIndexFor(rig, MonsterAi.State.CHASE));
    }

    @Test
    void attackOutranksChase() {
        assertTrue(MonsterView.statePriority(MonsterAi.State.ATTACK)
                > MonsterView.statePriority(MonsterAi.State.CHASE));
        assertTrue(MonsterView.statePriority(MonsterAi.State.CHASE)
                > MonsterView.statePriority(MonsterAi.State.PATROL));
        assertTrue(MonsterView.statePriority(MonsterAi.State.PATROL)
                > MonsterView.statePriority(MonsterAi.State.IDLE));
    }

    private static final class FakeRig implements FigureAnim {
        String[] names = {"No anim", "Idle", "Walk", "Run", "Fly", "Strike"};
        int clip;

        @Override
        public void tick(float dt) {
        }

        @Override
        public void draw(ForwardRenderer renderer, Camera camera, Matrix4 view) {
        }

        @Override
        public void dispose() {
        }

        @Override
        public int clipCount() {
            return names.length;
        }

        @Override
        public String clipName(int index) {
            return names[index];
        }

        @Override
        public void setClip(int index) {
            clip = index;
        }

        @Override
        public int clip() {
            return clip;
        }
    }
}
