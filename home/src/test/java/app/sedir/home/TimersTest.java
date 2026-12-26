package app.sedir.home;

import static org.junit.Assert.assertEquals;

import java.util.Locale;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class TimersTest {
    private Locale was;

    @Before public void english() { was = Locale.getDefault(); Locale.setDefault(Locale.ENGLISH); }
    @After public void back() { Locale.setDefault(was); }

    @Test public void leftRoundsUpToWholeMinutes() {
        assertEquals("10 min left", Timers.leftText(10 * 60_000L));
        assertEquals("2 min left", Timers.leftText(61_000L));
        assertEquals("59 s left", Timers.leftText(58_200L));
    }

    @Test public void doneSaysHowLong() {
        assertEquals("Timer done (10 minutes)", Timers.doneText(600));
        assertEquals("Timer done (1 minute)", Timers.doneText(60));
        assertEquals("Timer done (20 seconds)", Timers.doneText(20));
    }

    @Test public void turkishToo() {
        Locale.setDefault(new Locale("tr"));
        assertEquals("Zamanlayıcı bitti (5 dakika)", Timers.doneText(300));
        assertEquals("3 dk kaldı", Timers.leftText(150_000L));
    }
}
