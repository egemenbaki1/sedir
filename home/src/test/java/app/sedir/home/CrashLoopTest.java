package app.sedir.home;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CrashLoopTest {
    private static final long T = 1_700_000_000_000L;

    private static String crashes(long... at) {
        String r = "";
        for (long a : at) r = CrashLoop.add(r, a);
        return r;
    }

    @Test public void threeQuickCrashesAreALoop() {
        assertTrue(CrashLoop.looping(crashes(T, T + 5_000, T + 10_000), T + 11_000));
    }

    @Test public void twoCrashesAreNot() {
        assertFalse(CrashLoop.looping(crashes(T, T + 5_000), T + 6_000));
        assertFalse(CrashLoop.looping("", T));
        assertFalse(CrashLoop.looping(null, T));
    }

    @Test public void slowCrashesAreNot() {   // three crashes spread over more than the window
        assertFalse(CrashLoop.looping(crashes(T, T + 70_000, T + 130_000), T + 131_000));
    }

    @Test public void theLoopLapsesAfterTheHold() {
        String r = crashes(T, T + 1_000, T + 2_000);
        assertTrue(CrashLoop.looping(r, T + 2_000 + CrashLoop.HOLD_MS));
        assertFalse(CrashLoop.looping(r, T + 2_001 + CrashLoop.HOLD_MS));
    }

    @Test public void aClockSetBackDoesNotTrapHome() {   // a crash "in the future" does not hold Home
        assertFalse(CrashLoop.looping(crashes(T, T + 1_000, T + 2_000), T - 60_000));
    }

    @Test public void onlyTheLastCrashesAreKept() {
        String r = crashes(T, T + 1, T + 2, T + 3, T + 4);
        assertArrayEquals(new long[]{T + 2, T + 3, T + 4}, CrashLoop.parse(r));
        assertEquals(CrashLoop.CRASHES, CrashLoop.parse(r).length);
    }

    @Test public void aDamagedRecordIsRead() {
        assertArrayEquals(new long[]{5, 7}, CrashLoop.parse("5,x,7,"));
    }
}
