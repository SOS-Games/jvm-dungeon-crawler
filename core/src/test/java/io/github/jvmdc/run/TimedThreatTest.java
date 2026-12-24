package io.github.jvmdc.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TimedThreatTest {
    @Test
    void warnsThenExpires() {
        TimedThreat threat = TimedThreat.armed(10);
        for (int i = 0; i < 6; i++) {
            assertEquals(TimedThreat.Advance.NONE, threat.tick());
        }
        assertFalse(threat.warning());
        assertEquals(TimedThreat.Advance.WARNING_STARTED, threat.tick());
        assertTrue(threat.warning());
        assertEquals(TimedThreat.Advance.NONE, threat.tick());
        assertEquals(TimedThreat.Advance.NONE, threat.tick());
        assertEquals(TimedThreat.Advance.EXPIRED, threat.tick());
        assertTrue(threat.expired());
        assertEquals(TimedThreat.Advance.NONE, threat.tick());
        assertEquals(0, threat.remainingTicks());
        assertEquals(1.0f, threat.pressure());
    }

    @Test
    void dormantStaysQuietUntilArmed() {
        TimedThreat threat = TimedThreat.dormant(5);
        assertEquals(TimedThreat.Advance.NONE, threat.tick());
        assertEquals(0.0f, threat.pressure());
        threat.arm();
        assertEquals(TimedThreat.Advance.NONE, threat.tick());
        assertEquals(0.2f, threat.pressure(), 0.001f);
        assertEquals(4, threat.remainingTicks());
    }
}
