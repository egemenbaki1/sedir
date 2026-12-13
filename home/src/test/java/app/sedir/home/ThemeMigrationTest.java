package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class ThemeMigrationTest {
    @Test public void mapsEveryOldThemeToABuiltIn() {
        assertEquals("sinema", ThemePacks.migrate(0));
        assertEquals("kokpit", ThemePacks.migrate(9));
        assertEquals("heykel", ThemePacks.migrate(13));
        assertEquals("heykel", ThemePacks.migrate(7));
        assertEquals("heykel", ThemePacks.migrate(-1));
        assertEquals("heykel", ThemePacks.migrate(99));
        for (int i = -2; i < 40; i++) assertTrue(Arrays.asList(ThemePacks.BUILT_IN).contains(ThemePacks.migrate(i)));
    }
}
