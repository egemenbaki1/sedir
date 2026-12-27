package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TimerClockTest {
    @Test public void aCountdownIgnoresAClockJump() {
        long start = 1_000_000_000L, el = 50_000L;            // wall clock and box clock when the 10-min timer starts
        long end = start + 600_000, endEl = el + 600_000;
        // 2 min later the network sets the wall clock 1 hour forward
        long now = start + 120_000 + 3_600_000, elNow = el + 120_000;
        assertEquals(now + 480_000, Timers.wallEnd(end, endEl, 7, 7, now, elNow));   // still 8 minutes left
        // set back by an hour instead
        now = start + 120_000 - 3_600_000;
        assertEquals(now + 480_000, Timers.wallEnd(end, endEl, 7, 7, now, elNow));
    }

    @Test public void afterARestartTheWallClockEndStays() {
        assertEquals(42L, Timers.wallEnd(42L, 999L, 7, 8, 0L, 0L));   // the box clock started again
        assertEquals(42L, Timers.wallEnd(42L, 0L, 7, 7, 0L, 0L));     // a timer set before this version
        assertEquals(42L, Timers.wallEnd(42L, 999L, -1, -1, 0L, 0L)); // boot count unknown
    }
}
