package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;
import org.junit.Test;

public class KeyTutorTest {
    @Test public void everyKeyHasANameAndAnExplanation() {
        int[] keys = {KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_VOLUME_UP};
        for (int k : keys) {
            String[] d = KeyTutor.describe(k, null);
            assertFalse(d[0].isEmpty());
            assertTrue(d[1].length() > 10);
        }
    }

    @Test public void assistantKeyIsNotSedirSearch() {
        assertNotEquals(KeyTutor.describe(KeyEvent.KEYCODE_SEARCH, null)[0], KeyTutor.describe(KeyEvent.KEYCODE_VOICE_ASSIST, null)[0]);
    }

    @Test public void aShortcutKeySaysItsApp() {
        assertTrue(KeyTutor.describe(KeyEvent.KEYCODE_PROG_RED, "Netflix")[1].contains("Netflix"));
        assertNotEquals(KeyTutor.describe(KeyEvent.KEYCODE_PROG_RED, "Netflix")[1], KeyTutor.describe(KeyEvent.KEYCODE_PROG_RED, null)[1]);
    }
}
