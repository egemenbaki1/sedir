package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.TimeZone;

import org.junit.Test;

/** Official times read from namazvakitleri.diyanet.gov.tr (İzmir 9560, İstanbul 9541) on 17 Dec 2026. */
public class PrayerTest {
    private static Calendar day(int y, int m, int d) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul"));
        c.clear();
        c.set(y, m - 1, d, 9, 0);
        return c;
    }

    private static void near(String[] want, int[] got) {
        for (int i = 0; i < 6; i++) {
            String[] p = want[i].split(":");
            int w = Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
            assertTrue(Prayer.TR[i] + " want " + want[i] + " got " + Prayer.hhmm(got[i]), Math.abs(w - got[i]) <= 2);
        }
    }

    @Test public void izmirWinter() {
        near(new String[]{"06:47", "08:15", "13:12", "15:38", "17:59", "19:22"}, Prayer.times(38.4189, 27.1287, day(2026, 12, 17)));
    }

    @Test public void izmirSummer() {
        near(new String[]{"03:50", "05:41", "13:18", "17:12", "20:46", "22:28"}, Prayer.times(38.4189, 27.1287, day(2026, 6, 21)));
    }

    @Test public void istanbulWinter() {
        near(new String[]{"06:44", "08:16", "13:05", "15:23", "17:44", "19:11"}, Prayer.times(41.0082, 28.9784, day(2026, 12, 17)));
    }

    @Test public void nextSkipsPassedTimes() {
        int[] t = {400, 480, 790, 940, 1080, 1160};
        assertEquals(0, Prayer.next(t, 10));
        assertEquals(4, Prayer.next(t, 1000));
        assertEquals(-1, Prayer.next(t, 1200));
    }
}
