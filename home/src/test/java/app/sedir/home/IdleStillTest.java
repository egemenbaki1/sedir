package app.sedir.home;

import static org.junit.Assert.*;

import org.junit.Test;

public class IdleStillTest {
    @Test public void restsAfterTheMinutes() {
        assertFalse(IdleRule.still(9 * 60_000L, 10, false));
        assertTrue(IdleRule.still(10 * 60_000L, 10, false));
    }

    @Test public void neverWhileSoundPlays() {
        assertFalse(IdleRule.still(3 * 3600_000L, 10, true));
    }

    @Test public void zeroMeansOff() {
        assertFalse(IdleRule.still(24 * 3600_000L, 0, false));
    }

    @Test public void calmAfterAMinuteWithoutAKey() {
        assertFalse(IdleRule.calm(59_000L, false));
        assertTrue(IdleRule.calm(60_000L, false));
    }

    @Test public void neverCalmWhileSoundPlays() {
        assertFalse(IdleRule.calm(3 * 3600_000L, true));
    }
}
