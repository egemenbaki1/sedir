package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FlashScanKeyTest {
    @Test public void scanKeysOfEveryVersionStayOutOfBackups() {
        assertTrue(FlashScan.old("flash2:/data/x.mp4|1|2"));
        assertTrue(FlashScan.old("flash3:/data/x.mp4|1|2"));
        assertTrue(FlashScan.old(FlashScan.KEY + "ab12"));
        assertTrue(FlashScan.old(FlashScan.SUM + "/data/x.mp4|1|2;"));
        assertFalse(FlashScan.old(FlashScan.PREF));
        assertFalse(FlashScan.old("flashlight:on"));
    }

    @Test public void onlyAnswersByPathAreStale() {
        assertTrue(FlashScan.stale("flash2:/data/x.mp4|1|2"));
        assertTrue(FlashScan.stale(FlashScan.KEY + "/data/x.mp4|1|2"));
        assertFalse(FlashScan.stale(FlashScan.KEY + "ab12"));
        assertFalse(FlashScan.stale(FlashScan.KEY + "ab12#tries"));
        assertFalse(FlashScan.stale(FlashScan.SUM + "/data/x.mp4|1|2;"));
        assertFalse(FlashScan.stale(FlashScan.PREF));
    }
}
