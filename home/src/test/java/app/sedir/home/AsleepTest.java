package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AsleepTest {
    private static final long MIN = 60_000L;

    @Test public void nightAsksEvenWhilePlaying() {
        assertTrue(IdleRule.due(true, false, true, 90 * MIN, 90));
        assertFalse(IdleRule.due(true, false, true, 89 * MIN, 90));
    }

    @Test public void daytimeOnlyWhenTurnedOn() {
        assertFalse(IdleRule.due(false, false, false, 500 * MIN, 90));
        assertTrue(IdleRule.due(false, true, false, 90 * MIN, 90));
    }

    @Test public void daytimeNeverWhilePlaying() {
        assertFalse(IdleRule.due(false, true, true, 500 * MIN, 90));
    }
}
