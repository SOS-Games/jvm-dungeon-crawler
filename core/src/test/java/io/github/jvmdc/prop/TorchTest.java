package io.github.jvmdc.prop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import org.junit.jupiter.api.Test;

class TorchTest {
    @Test
    void toggleFlipsLitState() {
        Entity torch = torch(0, 0, 0);
        assertTrue(TorchToggle.isLit(torch));
        assertTrue(TorchToggle.toggle(torch));
        assertFalse(TorchToggle.isLit(torch));
        assertTrue(TorchToggle.setLit(torch, true));
        assertTrue(TorchToggle.isLit(torch));
    }

    @Test
    void toggleIgnoresDarkEntities() {
        Entity bare = new Entity();
        assertFalse(TorchToggle.isLit(bare));
        assertFalse(TorchToggle.toggle(bare));
    }

    @Test
    void prunerRemovesClusteredTorches() {
        Engine engine = new Engine();
        engine.addEntity(torch(0, 0, 0));
        engine.addEntity(torch(10, 0, 0));
        engine.addEntity(torch(500, 0, 0));
        engine.addEntity(torch(510, 0, 0));
        engine.addEntity(torch(1000, 0, 0));

        int removed = TorchPruner.prune(engine, 66f);
        assertEquals(2, removed);
        assertEquals(3, engine.getEntitiesFor(Family.all(PropLight.class).get()).size());
    }

    @Test
    void prunerKeepsEverythingWithoutSpacing() {
        Engine engine = new Engine();
        engine.addEntity(torch(0, 0, 0));
        engine.addEntity(torch(1, 0, 0));
        assertEquals(0, TorchPruner.prune(engine, 0f));
        assertEquals(2, engine.getEntitiesFor(Family.all(PropLight.class).get()).size());
    }

    private static Entity torch(float x, float y, float z) {
        Entity entity = new Entity();
        PropTransform transform = new PropTransform();
        transform.x = x;
        transform.y = y;
        transform.z = z;
        PropLight light = new PropLight();
        light.x = x;
        light.y = y;
        light.z = z;
        entity.add(transform);
        entity.add(light);
        return entity;
    }
}
