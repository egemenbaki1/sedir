package app.sedir.home;

import static org.junit.Assert.*;

import org.junit.Test;

public class SoftenTest {
    @Test public void darkAndMidPhotosUntouched() {
        assertEquals(0f, Soften.veil(.14f), 0f);
        assertEquals(0f, Soften.veil(.53f), 0f);   // the brightest shared wallpaper
    }

    @Test public void brightPhotosGetVeilGrowingWithBrightness() {
        float a = Soften.veil(.65f), b = Soften.veil(.75f);
        assertTrue(a > 0 && b > a);
        assertEquals(.12f, a, .001f);
    }

    @Test public void whitePhotoCapped() {
        assertEquals(Soften.MAX, Soften.veil(1f), 0f);
    }

    @Test public void lumaWeights() {
        assertEquals(1f, Soften.luma(0xFFFFFFFF), .001f);
        assertEquals(0f, Soften.luma(0xFF000000), .001f);
        assertTrue(Soften.luma(0xFF00FF00) > Soften.luma(0xFFFF0000));
    }
}
