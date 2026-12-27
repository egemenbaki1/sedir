package app.sedir.home;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class SettingsFocusTest {
    @Test public void aGoneRowHandsTheFocusToItsNeighbours() {
        assertEquals(Arrays.asList("rem:1", "rem:new", "about", "alarm:new", "alarm:2", "exact-alarm"),
                SettingsActivity.around(Arrays.asList("exact-alarm", "alarm:2", "alarm:new", "rem-exact", "rem:1", "rem:new", "about", "privacy"), 3));
        assertEquals(Arrays.asList("b"), SettingsActivity.around(Arrays.asList("a", "b"), 0));
        assertEquals(Arrays.asList("a"), SettingsActivity.around(Arrays.asList("a", "b"), 1));   // the last row: the one above
        assertEquals(Collections.emptyList(), SettingsActivity.around(Arrays.asList("a", "b"), -1));
    }
}
