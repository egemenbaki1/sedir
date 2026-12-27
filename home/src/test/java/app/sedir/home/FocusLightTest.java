package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Random;

import org.junit.Test;

public class FocusLightTest {
    private static int opaque(int argb) { return 0xFF000000 | argb; }

    @Test public void colourfulIconsGiveTheirHue() {
        int red = FocusLight.tone(0xFFE50914);   // a red brand icon
        int r = (red >> 16) & 255, g = (red >> 8) & 255, b = red & 255;
        assertTrue("red stays red: " + Integer.toHexString(red), r > 3 * g && r > 3 * b);
        int green = FocusLight.tone(0xFF1DB954);
        assertTrue("green stays green", ((green >> 8) & 255) > ((green >> 16) & 255));
        assertEquals(Math.round(FocusLight.ALPHA * 255), red >>> 24);
    }

    @Test public void greyWhiteAndBlackIconsGiveNoLight() {
        assertEquals(0, FocusLight.tone(0xFF5D6470));   // Ui.dominantColor's "no colour" answer
        assertEquals(0, FocusLight.tone(0xFFFFFFFF));
        assertEquals(0, FocusLight.tone(0xFF000000));
        assertEquals(0, FocusLight.tone(0xFF808080));
    }

    @Test public void lightNeverPassesItsCap() {
        Random rnd = new Random(7);
        for (int i = 0; i < 5000; i++) {
            int t = FocusLight.tone(0xFF000000 | rnd.nextInt(0x1000000));
            if (t != 0) assertTrue(FocusLight.lum(opaque(t & 0xFFFFFF)) <= FocusLight.MAX_LUM + 1e-4f);
        }
        // and a dark colour is lifted to be seen at all (not left nearly black)
        assertTrue(FocusLight.lum(opaque(FocusLight.tone(0xFF200000) & 0xFFFFFF)) > FocusLight.MAX_LUM * .8f);
    }

    /**
     * Light text over any darker background with the light on top: never below the plain background's contrast, or
     * below 6.2:1 (white) where the light made it brighter.
     */
    @Test public void lightTextStaysReadable() {
        Random rnd = new Random(11);
        int[] inks = {0xFFF4F2EE, 0xFFEDE3D3, 0xFFF6F6FA, 0xFFFFFFFF, 0xFFC6CDD8};
        float floor = (1.05f / (FocusLight.MAX_LUM + .05f));
        int worstCases = 0;
        for (int i = 0; i < 20000; i++) {
            int bg = 0xFF000000 | rnd.nextInt(0x1000000);
            int light = FocusLight.tone(0xFF000000 | rnd.nextInt(0x1000000));
            if (light == 0) continue;
            int lit = FocusLight.over(light, bg);
            for (int ink : inks) {
                if (FocusLight.lum(bg) >= FocusLight.lum(ink)) continue;   // text darker than its ground: unreadable anyway
                float before = FocusLight.contrast(ink, bg), after = FocusLight.contrast(ink, lit);
                float inkFloor = (FocusLight.lum(ink) + .05f) / (FocusLight.MAX_LUM + .05f);
                boolean ok = after >= before - .02f || after >= Math.min(floor, inkFloor) - .05f;
                if (!ok) worstCases++;
            }
        }
        assertEquals("cases where the light hurt light text", 0, worstCases);
    }

    /** The stretched light picture: brightest (the tone's own opacity, never more) at the centre, empty at the rim. */
    @Test public void spotFallsOffToNothing() {
        assertEquals(1f, FocusLight.falloff(0f), 1e-6f);
        assertEquals(.5f, FocusLight.falloff(.5f), 1e-6f);
        assertEquals(0f, FocusLight.falloff(1f), 1e-6f);
        assertEquals(0f, FocusLight.falloff(1.4f), 1e-6f);   // corners of the square
        for (float r = 0; r < 1.5f; r += .01f) assertTrue(FocusLight.falloff(r) >= 0f && FocusLight.falloff(r) <= 1f);
    }

    @Test public void onlyThemesWithLightText() {
        assertTrue(FocusLight.suits(0xFFF4F2EE));
        assertTrue(!FocusLight.suits(0xFF1A1A1A));
    }
}
