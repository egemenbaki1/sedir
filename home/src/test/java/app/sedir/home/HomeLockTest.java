package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** When choosing the home app cannot move the Home key, Sedir offers only the helper. */
public class HomeLockTest {
    @Test public void googleTvIsAlwaysLocked() {
        assertTrue(HomeRole.locked(true, false, false));
        assertTrue(HomeRole.locked(true, true, true));
    }

    @Test public void androidTvWhoseStockLauncherOutranksTheChoice() {
        assertTrue(HomeRole.locked(false, true, false));   // role held, Home still resolves elsewhere (Android TV 16)
    }

    @Test public void choosingStillHelps() {
        assertFalse(HomeRole.locked(false, false, false));   // not chosen yet: the home app setting may work
        assertFalse(HomeRole.locked(false, true, true));     // chosen and honoured
    }
}
