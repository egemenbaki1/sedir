package app.sedir.home;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ColorAidTest {
    private static final float[] SIM_DEUTAN = {0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.011820f, 0.042940f, 0.968881f};

    private static int[] sim(float[] s, int[] c) {
        int[] o = new int[3];
        for (int i = 0; i < 3; i++) o[i] = Math.max(0, Math.min(255, Math.round(s[i * 3] * c[0] + s[i * 3 + 1] * c[1] + s[i * 3 + 2] * c[2])));
        return o;
    }

    private static double dist(int[] a, int[] b) {
        return Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
    }

    @Test public void offHasNoMatrix() { assertNull(ColorAid.matrix(ColorAid.OFF)); }

    @Test public void greyAndInvert() {
        int[] g = ColorAid.apply(ColorAid.matrix(ColorAid.GREY), 255, 0, 0);
        assertTrue(g[0] == g[1] && g[1] == g[2]);
        assertArrayEquals(new int[]{245, 235, 225}, ColorAid.apply(ColorAid.matrix(ColorAid.INVERT), 10, 20, 30));
    }

    @Test public void contrastPushesAwayFromGrey() {
        int[] dark = ColorAid.apply(ColorAid.matrix(ColorAid.CONTRAST), 80, 80, 80);
        int[] light = ColorAid.apply(ColorAid.matrix(ColorAid.CONTRAST), 180, 180, 180);
        assertTrue(dark[0] < 80 && light[0] > 180);
    }

    @Test public void redAndGreenFurtherApartForADeuteranope() {
        // the red and green of a typical warning/ok pair, as a deuteranope sees them, before and after the filter
        int[] red = {200, 60, 50}, green = {70, 170, 60};
        double before = dist(sim(SIM_DEUTAN, red), sim(SIM_DEUTAN, green));
        float[] m = ColorAid.matrix(ColorAid.DEUTAN);
        double after = dist(sim(SIM_DEUTAN, ColorAid.apply(m, red[0], red[1], red[2])), sim(SIM_DEUTAN, ColorAid.apply(m, green[0], green[1], green[2])));
        assertTrue("before " + before + " after " + after, after > before * 1.2);
    }
}
