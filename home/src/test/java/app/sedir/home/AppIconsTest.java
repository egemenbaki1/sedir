package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Map;
import org.junit.Test;

public class AppIconsTest {
    @Test public void choicesRoundTrip() {
        String s = AppIcons.put("", "com.netflix.ninja", AppIcons.BANNER);
        s = AppIcons.put(s, "a.b", AppIcons.LETTER + "3");
        s = AppIcons.put(s, "c.d", AppIcons.APP + "com.google.android.youtube.tv");
        Map<String, String> m = AppIcons.parse(s);
        assertEquals(3, m.size());
        assertEquals("letter:3", m.get("a.b"));
        assertEquals("", AppIcons.put(AppIcons.put("", "a.b", "banner"), "a.b", null));
    }

    @Test public void badChoicesAreDropped() {
        assertFalse(AppIcons.valid("letter:99"));
        assertFalse(AppIcons.valid("letter:x"));
        assertFalse(AppIcons.valid("app:"));
        assertFalse(AppIcons.valid("photo"));
        assertTrue(AppIcons.valid("letter:0"));
        assertEquals(0, AppIcons.parse("a.b=letter:99\nc.d=junk").size());
    }

    @Test public void badgeLetter() {
        assertEquals("N", AppIcons.letter("netflix"));
        assertEquals("İ", AppIcons.letter("  İzle"));
        assertEquals("Ç", AppIcons.letter("+çizgi"));
        assertEquals("?", AppIcons.letter("  "));
    }
}
