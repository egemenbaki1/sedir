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
}
