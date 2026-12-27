package app.sedir.home;

import static org.junit.Assert.*;

import org.junit.Test;

/** A tall word on a graded sky takes the colour that is clearest against the worst part behind it. */
public class UfukInkTest {
    private static double worst(int colour, int[] cols, float top, float bottom) {
        double w = 99;
        for (float y : new float[]{top, (top + bottom) / 2, bottom}) w = Math.min(w, Gunes.contrast(colour, Gunes.skyAt(cols, y)));
        return w;
    }

    @Test public void picksTheColourWithTheBetterWorstCase() {
        int[][] skies = {
                {0xFF2A2350, 0xFF8A5A88, 0xFFF2A066},   // dusk: dark top, warm horizon
                {0xFF3D6FB8, 0xFF8FB4DE, 0xFFE8EEF4},   // day
                {0xFF0B1024, 0xFF1A2244, 0xFF2C2A4A},   // night
        };
        for (int[] cols : skies) {
            boolean ink = UfukHome.inkFor(cols, 410, 590);
            double chosen = worst(ink ? Gunes.INK : Gunes.CREAM, cols, 410, 590);
            double other = worst(ink ? Gunes.CREAM : Gunes.INK, cols, 410, 590);
            assertTrue(chosen >= other);
        }
    }

    @Test public void nightSkyGetsCream() {
        assertFalse(UfukHome.inkFor(new int[]{0xFF0B1024, 0xFF1A2244, 0xFF2C2A4A}, 410, 590));
    }

    @Test public void theSunBehindAWordTurnsItToInk() {
        int dusk = 0xFF6A4A7A;   // a dusky violet: cream reads better on it alone
        assertFalse(UfukHome.inkFor(new int[]{dusk}));
        float[] sun = {960, 640, 1, 1};   // x, y, alpha, warmth: right behind the date
        int lit = UfukHome.withSun(dusk, sun, 960, 625);
        assertTrue(UfukHome.inkFor(new int[]{dusk, lit}) || Gunes.contrast(Gunes.CREAM, lit) >= 3);
        assertTrue(Gunes.contrast(Gunes.INK, lit) > Gunes.contrast(Gunes.CREAM, lit));
    }

    @Test public void farFromTheSunTheSkyIsUntouched() {
        assertEquals(0xFF6A4A7A, UfukHome.withSun(0xFF6A4A7A, new float[]{200, 640, 1, 1}, 1700, 200));
        assertEquals(0xFF6A4A7A, UfukHome.withSun(0xFF6A4A7A, null, 960, 625));
    }
}
