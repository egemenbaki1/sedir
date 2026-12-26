package app.sedir.home;

import static org.junit.Assert.assertEquals;

import java.util.Calendar;
import java.util.Locale;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class ChimeTest {
    private Locale was;
    @Before public void tr() { was = Locale.getDefault(); Locale.setDefault(new Locale("tr", "TR")); }
    @After public void back() { Locale.setDefault(was); }

    private static long at(int h, int m) {
        Calendar k = Calendar.getInstance();
        k.set(2026, Calendar.DECEMBER, 25, h, m, 20);
        return k.getTimeInMillis();
    }
    private static String hm(long t) {
        Calendar k = Calendar.getInstance(); k.setTimeInMillis(t);
        return k.get(Calendar.HOUR_OF_DAY) + ":" + k.get(Calendar.MINUTE) + ":" + k.get(Calendar.SECOND);
    }

    @Test public void nextSlot() {
        assertEquals(-1, Chime.next(at(14, 10), 0));
        assertEquals("15:0:0", hm(Chime.next(at(14, 10), 60)));
        assertEquals("15:0:0", hm(Chime.next(at(14, 0), 60)));   // just rung: the next hour, not the same minute
        assertEquals("14:30:0", hm(Chime.next(at(14, 10), 30)));
        assertEquals("15:0:0", hm(Chime.next(at(14, 30), 30)));
        assertEquals("0:0:0", hm(Chime.next(at(23, 59), 60)));
    }

    @Test public void quietAtNight() {
        assertEquals(true, Chime.quiet(22));
        assertEquals(true, Chime.quiet(3));
        assertEquals(true, Chime.quiet(7));
        assertEquals(false, Chime.quiet(8));
        assertEquals(false, Chime.quiet(21));
    }

    @Test public void words() {
        assertEquals("Saat 14", Chime.words(14, 0));
        assertEquals("Saat 9 buçuk", Chime.words(9, 30));
    }

    private static long exact(int h, int m) {
        Calendar k = Calendar.getInstance();
        k.set(2026, Calendar.DECEMBER, 25, h, m, 0); k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    @Test public void aLateAlarmSaysItsOwnSlotOrNothing() {
        assertEquals("Saat 15", Chime.decide(exact(15, 0), exact(15, 0) + 3 * 60_000, 0));     // 3 min late: still 15, not "15 buçuk"
        assertEquals(null, Chime.decide(exact(15, 0), exact(15, 16), 0));                       // 16 min late: nothing
        assertEquals("Saat 14 buçuk", Chime.decide(exact(14, 30), exact(14, 30) + 5000, 0));
        assertEquals(null, Chime.decide(exact(14, 0), exact(14, 0), exact(14, 0)));             // said already
        assertEquals("Saat 14", Chime.decide(exact(14, 0), exact(14, 0) - 2000, 0));            // 2 s early: the 14:00 slot
        assertEquals(null, Chime.decide(exact(23, 0), exact(23, 0), 0));                        // night
    }

    @Test public void anEarlyAlarmArmsTheNextSlotNotTheSameOne() {
        // Fire re-arms from max(now, target): 13:59:58 with target 14:00 → 15:00, so 14:00 is not said twice
        assertEquals("15:0:0", hm(Chime.next(Math.max(exact(14, 0) - 2000, exact(14, 0)), 60)));
    }
}
