package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Map;
import org.junit.Test;

public class AppNamesTest {
    @Test public void roundTrip() {
        String s = AppNames.put("", "com.netflix.ninja", "Dizi");
        s = AppNames.put(s, "com.google.android.youtube.tv", "Müzik = Video");
        Map<String, String> m = AppNames.parse(s);
        assertEquals("Dizi", m.get("com.netflix.ninja"));
        assertEquals("Müzik = Video", m.get("com.google.android.youtube.tv"));
    }

    @Test public void clearingRemoves() {
        String s = AppNames.put(AppNames.put("", "a.b", "X"), "a.b", null);
        assertEquals("", s);
        assertEquals("Own", AppNames.label(AppNames.parse(s), "a.b", "Own"));
    }

    @Test public void cleanTrimsAndDropsOwnLabel() {
        assertNull(AppNames.clean("   ", "Netflix"));
        assertNull(AppNames.clean("Netflix", "Netflix"));
        assertEquals("Çocuk kanalı", AppNames.clean("  Çocuk\nkanalı ", "YouTube").replace("  ", " "));
        assertEquals(AppNames.MAX, AppNames.clean("x".repeat(80), "y").length());
    }

    @Test public void brokenLinesAreSkipped() {
        assertEquals(1, AppNames.parse("=bad\nnoequals\na.b=Ok\nc.d=").size());
    }
}
