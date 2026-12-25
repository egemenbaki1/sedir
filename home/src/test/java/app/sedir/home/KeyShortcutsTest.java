package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.view.KeyEvent;

import org.junit.Test;

public class KeyShortcutsTest {
    @Test public void eachKeyHasItsOwnSetting() {
        assertEquals("key_red", KeyShortcuts.pref(KeyEvent.KEYCODE_PROG_RED));
        assertEquals("key_blue", KeyShortcuts.pref(KeyEvent.KEYCODE_PROG_BLUE));
        assertEquals("key_1", KeyShortcuts.pref(KeyEvent.KEYCODE_1));
        assertEquals("key_9", KeyShortcuts.pref(KeyEvent.KEYCODE_9));
        assertNull(KeyShortcuts.pref(KeyEvent.KEYCODE_0));   // 0 stays free
        assertNull(KeyShortcuts.pref(KeyEvent.KEYCODE_DPAD_CENTER));
        assertNull(KeyShortcuts.pref(KeyEvent.KEYCODE_HOME));
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int k : KeyShortcuts.KEYS) assertEquals(true, seen.add(KeyShortcuts.pref(k)));
    }
}
