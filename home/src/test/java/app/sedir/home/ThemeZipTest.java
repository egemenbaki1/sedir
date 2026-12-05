package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

public class ThemeZipTest {

    private static void badEntry(String name) {
        try {
            ThemePacks.unzipEntryName(name);
            fail("should reject " + name);
        } catch (ThemePack.ThemeError expected) { }
    }

    @Test public void rejectsEscapingEntries() {
        badEntry("../a");
        badEntry("/etc/x");
        badEntry("media/../../a");
        badEntry("C:\\x");
        badEntry("media\\..\\a");
        badEntry("other/x.png");
    }

    @Test public void acceptsPackEntries() throws Exception {
        assertEquals("media/a.mp4", ThemePacks.unzipEntryName("media/a.mp4"));
        assertEquals("theme.json", ThemePacks.unzipEntryName("theme.json"));
        assertEquals(null, ThemePacks.unzipEntryName("media/"));     // directories are skipped
        assertEquals(null, ThemePacks.unzipEntryName("__MACOSX/x"));  // macOS zip clutter is skipped
    }

    @Test public void sizeLimits() throws Exception {
        ThemePacks.checkSizes(29_000_000, 19_000_000);
        try { ThemePacks.checkSizes(31_000_000, 1); fail(); } catch (ThemePack.ThemeError expected) { }
        try { ThemePacks.checkSizes(29_000_000, 21_000_000); fail(); } catch (ThemePack.ThemeError expected) { }
    }
}
