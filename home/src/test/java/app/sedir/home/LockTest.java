package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LockTest {
    @Test public void limitCountsTheParentsExtraMinutes() {
        assertNull(Lock.stopReason(60, 59, 0, 0, 15));
        assertEquals(Lock.STOP_LIMIT, Lock.stopReason(60, 60, 0, 0, 15));
        assertNull(Lock.stopReason(60, 70, 30, 0, 15));
        assertNull(Lock.stopReason(0, 500, 0, 0, 15));   // no limit
    }

    @Test public void bedtimeLastsUntilSix() {
        assertEquals(Lock.STOP_BED, Lock.stopReason(0, 0, 0, 21, 21));
        assertEquals(Lock.STOP_BED, Lock.stopReason(0, 0, 0, 21, 3));
        assertNull(Lock.stopReason(0, 0, 0, 21, 6));
        assertNull(Lock.stopReason(0, 0, 0, 21, 20));
    }

    @Test public void openingHoursWrapPastMidnight() {
        assertTrue(Lock.openAt(9, 22, 9));
        assertFalse(Lock.openAt(9, 22, 22));
        assertFalse(Lock.openAt(9, 22, 8));
        assertTrue(Lock.openAt(18, 2, 23));
        assertTrue(Lock.openAt(18, 2, 1));
        assertFalse(Lock.openAt(18, 2, 2));
        assertTrue(Lock.openAt(9, 9, 4));   // same hour: never closes
    }
}
