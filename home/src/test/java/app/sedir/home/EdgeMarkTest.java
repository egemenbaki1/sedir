package app.sedir.home;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

public class EdgeMarkTest {
    private static final float W = 1920, H = 1080;

    @Test public void barSitsJustOutsideTheSideItPointsTo() {
        // a 200 × 100 item at (500, 400)
        assertArrayEquals(new float[]{478, 425, 486, 475}, EdgeMark.place(KeyEvent.KEYCODE_DPAD_LEFT, 500, 400, 700, 500, W, H, 1), 0);
        assertArrayEquals(new float[]{714, 425, 722, 475}, EdgeMark.place(KeyEvent.KEYCODE_DPAD_RIGHT, 500, 400, 700, 500, W, H, 1), 0);
        assertArrayEquals(new float[]{550, 378, 650, 386}, EdgeMark.place(KeyEvent.KEYCODE_DPAD_UP, 500, 400, 700, 500, W, H, 1), 0);
        assertArrayEquals(new float[]{550, 514, 650, 522}, EdgeMark.place(KeyEvent.KEYCODE_DPAD_DOWN, 500, 400, 700, 500, W, H, 1), 0);
    }

    @Test public void anItemAtTheScreenEdgeGetsTheBarInside() {
        float[] l = EdgeMark.place(KeyEvent.KEYCODE_DPAD_LEFT, 0, 400, 200, 500, W, H, 1);
        assertTrue(l[0] >= 0 && l[0] < 200);
        float[] d = EdgeMark.place(KeyEvent.KEYCODE_DPAD_DOWN, 500, 980, 700, 1080, W, H, 1);
        assertTrue(d[3] <= H && d[1] > 980);
        float[] r = EdgeMark.place(KeyEvent.KEYCODE_DPAD_RIGHT, 1800, 0, 1920, 1080, W, H, 1);
        assertTrue(r[2] <= W && r[0] > 1800);
    }

    @Test public void scalesWithTheScreenAndIgnoresOtherKeys() {
        assertArrayEquals(new float[]{239, 212.5f, 243, 237.5f}, EdgeMark.place(KeyEvent.KEYCODE_DPAD_LEFT, 250, 200, 350, 250, 960, 540, .5f), 0);
        assertNull(EdgeMark.place(KeyEvent.KEYCODE_DPAD_CENTER, 0, 0, 10, 10, W, H, 1));
    }

    /** The bar's cream with its dark rim is seen on any background: one of the two is at least 3:1 against it. */
    @Test public void visibleOnLightAndDarkBackgrounds() {
        for (int g = 0; g <= 255; g += 5) {
            int bg = 0xFF000000 | g << 16 | g << 8 | g;
            double cream = FocusLight.contrast(EdgeMark.FILL, bg), rim = FocusLight.contrast(EdgeMark.EDGE, bg);   // both drawn opaque
            assertTrue("bg " + g, Math.max(cream, rim) >= 3);
        }
    }

    /** With the bold focus ring on, the bar sits outside the ring (which reaches about 17 px out). */
    @Test public void outsideTheBoldRing() {
        float[] r = EdgeMark.place(KeyEvent.KEYCODE_DPAD_RIGHT, 500, 400, 700, 500, W, H, 1, EdgeMark.RING_GAP);
        assertTrue(r[0] - 700 >= 17 + EdgeMark.RIM);
        assertTrue((EdgeMark.EDGE >>> 24) == 0xFF && (EdgeMark.FILL >>> 24) == 0xFF);
    }
}
