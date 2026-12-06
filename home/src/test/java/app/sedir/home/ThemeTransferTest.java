package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThemeTransferTest {
    @Test public void onlyZaplaTvMayCallThemeProvider() {
        assertTrue(ThemeTransfer.Policy.isAllowedCaller("com.zapla.tv"));
        assertFalse(ThemeTransfer.Policy.isAllowedCaller("com.zapla.app"));
        assertFalse(ThemeTransfer.Policy.isAllowedCaller("app.sedir.home"));
        assertFalse(ThemeTransfer.Policy.isAllowedCaller(""));
        assertFalse(ThemeTransfer.Policy.isAllowedCaller(null));
    }

    @Test public void sizeLimitAllowsUpToThirtyMegabytes() {
        assertNull(ThemeTransfer.Policy.checkDeclaredSize(-1L));
        assertNull(ThemeTransfer.Policy.checkDeclaredSize(0L));
        assertNull(ThemeTransfer.Policy.checkDeclaredSize(ThemePacks.MAX_TOTAL));
        assertNotNull(ThemeTransfer.Policy.checkDeclaredSize(ThemePacks.MAX_TOTAL + 1));
    }
}
