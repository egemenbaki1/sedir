package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class MaintTest {
    private static final String SNAPSHOT =
            "Package Names: [\"old.app\", \"app.one\", \"app.two\"]\n" +
            "App Sizes: [900, 100, 120]\nApp Data Sizes: [0, 10, 20]\nCache Sizes: [10, 1, 2]";

    @Test public void removedPackageCannotOccupyTopSlot() {
        String live = "package:old.app.extra\r\npackage:app.one\r\npackage:app.two\r\n";
        assertEquals("app.two", Maint.installedSizes(live + SNAPSHOT, 1).get(0).pkg);
        assertEquals(2, Maint.installedSizes(live + SNAPSHOT, 7).size());
    }

    @Test public void noLiveInventoryDoesNotShowStaleResults() {
        assertTrue(Maint.installedSizes(SNAPSHOT, 7).isEmpty());
    }

    @Test public void badNumberDoesNotHideOtherApps() {
        String live = "package:app.one\npackage:app.two\n";
        assertEquals("app.two", Maint.installedSizes(live + SNAPSHOT.replace("100", "?"), 7).get(0).pkg);
    }
}
