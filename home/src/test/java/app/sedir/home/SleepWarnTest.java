package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SleepWarnTest {
    @Test public void theWarningComesAMinuteBeforeOrAtOnce() {
        assertEquals(1_000_000L + 30 * 60_000L - 60_000L, SleepReceiver.warnAt(1_000_000L, 1_000_000L + 30 * 60_000L));
        assertEquals(1_000_000L, SleepReceiver.warnAt(1_000_000L, 1_000_000L + 40_000L));   // a timer shorter than the warning
    }
}
