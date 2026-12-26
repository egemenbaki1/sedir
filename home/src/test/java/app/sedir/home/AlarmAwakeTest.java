package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AlarmAwakeTest {
    private static final long RANG = 100_000;

    @Test public void asleepWithoutAdbRingsAgain() {
        assertFalse(AlarmPlan.awake(-1, RANG, -1, true, false));
        assertFalse(AlarmPlan.awake(-1, RANG, RANG - 50_000, true, false));   // a key before the alarm
    }

    @Test public void keyInSedirAfterTheAlarm() {
        assertTrue(AlarmPlan.awake(-1, RANG, RANG + 20_000, true, false));
        assertFalse(AlarmPlan.awake(-1, RANG, RANG + 1_000, true, false));   // within the grace: the alarm's own wake-up
    }

    @Test public void screenTurnedOff() { assertTrue(AlarmPlan.awake(-1, RANG, -1, false, false)); }

    @Test public void musicPausedByHand() { assertTrue(AlarmPlan.awake(-1, RANG, -1, true, true)); }

    @Test public void adbStillCounts() {
        assertTrue(AlarmPlan.awake(RANG + 20_000, RANG, -1, true, false));
        assertFalse(AlarmPlan.awake(RANG + 1_000, RANG, -1, true, false));
    }
}
