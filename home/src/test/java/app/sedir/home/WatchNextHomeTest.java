package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

public class WatchNextHomeTest {
    private static WatchNext.Item item(String title, int type, long pos) {
        return new WatchNext.Item("com.netflix.ninja", title, "S1:E2", null, null, pos, 3_000_000, 0, type);
    }

    @Test public void newestContinueOrNextWins() {
        WatchNext.Item a = item("Dizi", WatchNext.WATCHLIST, 0), b = item("Film", WatchNext.NEXT, 0), c = item("Belgesel", WatchNext.CONTINUE, 0);
        assertEquals(b, WatchNext.pickHome(Arrays.asList(a, b, c)));
    }
    @Test public void nothingToContinue() {
        assertNull(WatchNext.pickHome(Arrays.asList(item("Dizi", WatchNext.NEW, 0), item("", WatchNext.CONTINUE, 0))));
        assertNull(WatchNext.pickHome(null));
    }
    @Test public void sameMinuteIsTheSameTile() {
        assertTrue(WatchNext.same(item("Dizi", 0, 61_000), item("Dizi", 0, 100_000)));
        assertFalse(WatchNext.same(item("Dizi", 0, 61_000), item("Dizi", 0, 125_000)));
        assertFalse(WatchNext.same(null, item("Dizi", 0, 0)));
        assertTrue(WatchNext.same(null, null));
    }
}
