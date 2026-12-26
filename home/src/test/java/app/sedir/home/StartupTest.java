package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StartupTest {
    @Test public void targets() {
        assertEquals("com.netflix.ninja", Startup.target("app:com.netflix.ninja"));
        assertEquals("com.x/.Hdmi/HW1", Startup.target("input:com.x/.Hdmi/HW1"));
        assertNull(Startup.target(""));
        assertNull(Startup.target("app:"));
        assertNull(Startup.target(null));
    }

    @Test public void oncePerBoot() {
        assertTrue(Startup.due("app:a", 12, 11));
        assertFalse(Startup.due("app:a", 12, 12));   // served this boot: Home goes home
        assertFalse(Startup.due("", 12, 11));        // nothing chosen
        assertFalse(Startup.due("app:a", 0, -1));    // boot count unknown: never open by surprise
    }
}
