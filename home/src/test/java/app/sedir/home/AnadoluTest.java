package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AnadoluTest {
    @Test public void stringPassesThroughEveryMedallion() {
        for (int i = 0; i < Anadolu.NODE_X.length; i++)
            assertEquals(Anadolu.NODE_Y[i], Anadolu.baseY(Anadolu.NODE_X[i]), 0.01f);
    }

    @Test public void standingWaveIsStillAtTheMedallions() {
        for (float phase = 0; phase < 7; phase += 0.7f)
            for (int k = 0; k < Anadolu.TELS; k++)
                for (float x : Anadolu.NODE_X) assertEquals(0f, Anadolu.wave(k, x, phase), 0.001f);
    }

    @Test public void waveStaysWithinItsAmplitude() {
        float max = 0;
        for (float phase = 0; phase < 7; phase += 0.05f)
            for (int k = 0; k < Anadolu.TELS; k++)
                for (float x = -120; x <= 2040; x += 16) max = Math.max(max, Math.abs(Anadolu.wave(k, x, phase)));
        assertTrue(max <= 13.4f);
        assertTrue(max > 12f);
    }

    @Test public void stringBandHoldsAllStrings() {
        for (float x = -120; x <= 2040; x += 16) {
            float y = Anadolu.baseY(x);
            float top = y - 2 * Anadolu.TEL_GAP - Anadolu.TEL_W / 2 - 13.4f, bottom = y + 2 * Anadolu.TEL_GAP + Anadolu.TEL_W / 2 + 13.4f;
            assertTrue("top at " + x, top >= Anadolu.BAND_TOP);
            assertTrue("bottom at " + x, bottom <= Anadolu.BAND_TOP + Anadolu.BAND_H);
        }
    }

    @Test public void phaseStepKeepsTheThreeSecondPeriod() {
        assertEquals(0.105f, Anadolu.phaseStep(30), 1e-6f);
        assertEquals(0.105f * 30, Anadolu.phaseStep(20) * 20, 1e-4f);
    }

    @Test public void printsCycleThroughThree() {
        assertEquals(3, Anadolu.BASKI.length);
        assertEquals(1, Anadolu.nextBaski(0));
        assertEquals(2, Anadolu.nextBaski(1));
        assertEquals(0, Anadolu.nextBaski(2));
        assertEquals(0, Anadolu.clampBaski(3));
        assertEquals(2, Anadolu.clampBaski(-1));
        for (int[] p : Anadolu.BASKI) assertEquals(17, p.length);
    }

    @Test public void borderOpensFromMinus15AndSmall() {
        assertEquals(-15f, Anadolu.borderAngle(0), 1e-6f);
        assertEquals(0f, Anadolu.borderAngle(1), 1e-6f);
        assertEquals(0.97f, Anadolu.borderScale(0), 1e-6f);
        assertEquals(1.08f, Anadolu.borderScale(1), 1e-6f);
    }

    @Test public void bezierEndsAndOvershootFreeMiddle() {
        assertEquals(0f, Anadolu.bez(.16f, .9f, .24f, 1f, 0), 1e-6f);
        assertEquals(1f, Anadolu.bez(.16f, .9f, .24f, 1f, 1), 1e-6f);
        float mid = Anadolu.bez(.16f, .9f, .24f, 1f, .5f);
        assertTrue(mid > .8f && mid < 1f);
        assertEquals(.5f, Anadolu.bez(.25f, .25f, .75f, .75f, .5f), 1e-3f);   // linear curve
    }

    @Test public void breathGoesZeroToPeakToZero() {
        assertEquals(0f, Anadolu.breath(0), 1e-6f);
        assertEquals(1f, Anadolu.breath(3750), 1e-6f);
        assertEquals(0f, Anadolu.breath(7500), 1e-6f);
    }

    @Test public void colourMixMatchesCss() {
        assertEquals(0xFFFFFFFF, Anadolu.mix(0xFFFFFFFF, 0xFF000000, 1));
        assertEquals(0xFF000000, Anadolu.mix(0xFFFFFFFF, 0xFF000000, 0));
        assertEquals(0xFF808080, Anadolu.mix(0xFFFFFFFF, 0xFF000000, .5f));
    }
}
