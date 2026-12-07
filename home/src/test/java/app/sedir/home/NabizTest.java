package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Depo's pure timing: the red lamp's beat, the strobe's rate, the spotlight's strike and fade, the breaker lever. */
public class NabizTest {
    private static final float E = 1e-3f;

    @Test public void beatIsLockedTo128Bpm() {
        assertEquals(468.75, Nabiz.BEAT_MS, 1e-9);
        assertEquals(0, Nabiz.beat(0));
        assertEquals(0, Nabiz.beat(468));
        assertEquals(1, Nabiz.beat(469));
        assertEquals(4, Nabiz.beat(1875));
        assertEquals(.5f, Nabiz.frac(234.375), E);
    }

    @Test public void stepsCountTheBar() {
        assertEquals(0, Nabiz.step(0));
        assertEquals(3, Nabiz.step(3 * 468.75 + 1));
        assertEquals(0, Nabiz.step(4 * 468.75 + 1));
    }

    @Test public void pulseHitsHardAndDecays() {
        assertEquals(1f, Nabiz.pulse(0), E);
        assertEquals((float) Math.exp(-4.2 * .5), Nabiz.pulse(.5f), E);
        assertTrue(Nabiz.pulse(.99f) < .02f);
        // the lamp: dim floor plus the hit
        assertEquals(1f, Nabiz.lamp(0), E);
        assertEquals(.3f, Nabiz.lamp(Float.POSITIVE_INFINITY), E);
    }

    @Test public void strobeFlashesOnlyOnTheDownbeatAndStaysUnder3Hz() {
        assertTrue(Nabiz.strobe(10));
        assertTrue(Nabiz.strobe(49));
        assertFalse(Nabiz.strobe(51));
        assertFalse(Nabiz.strobe(468.75 + 10));          // beat 2 of the bar: no flash
        assertTrue(Nabiz.strobe(4 * 468.75 + 10));       // next bar
        assertTrue(Nabiz.strobeHz() < 3);
        assertEquals(.533, Nabiz.strobeHz(), 1e-3);
    }

    @Test public void strikeFlickersLikeADischargeLamp() {
        assertEquals(0f, Nabiz.strike(0), E);
        assertEquals(.75f, Nabiz.strike(44), E);          // 20 % of 220 ms
        assertEquals(.25f, Nabiz.strike(88), E);          // 40 %
        assertEquals(1f, Nabiz.strike(220), E);
        assertEquals(1f, Nabiz.strike(5000), E);
        assertTrue(Nabiz.strike(150) > .25f && Nabiz.strike(150) < 1f);
    }

    @Test public void douseFadesSlowlyFromWhereverItWas() {
        assertEquals(.6f, Nabiz.douse(.6f, 0), E);
        assertEquals(0f, Nabiz.douse(.6f, 320), E);
        assertEquals(0f, Nabiz.douse(1f, 9999), E);
        // ease-out: most of the light is gone early, the end is slow
        assertTrue(Nabiz.douse(1f, 80) < .5f);
        assertTrue(Nabiz.douse(1f, 240) > 0f);
    }

    @Test public void cubicBezierMatchesKnownPoints() {
        assertEquals(0f, Nabiz.bezier(.2f, .8f, .2f, 1f, 0), E);
        assertEquals(1f, Nabiz.bezier(.2f, .8f, .2f, 1f, 1), E);
        assertEquals(.5f, Nabiz.bezier(0, 0, 1, 1, .5f), E);            // linear
        assertEquals(.8024f, Nabiz.bezier(.25f, .1f, .25f, 1f, .5f), 2e-3f);   // CSS "ease" at 50 %
    }

    @Test public void leverOvershootsThenSettles() {
        assertEquals(0f, Nabiz.lever(0), E);
        assertEquals(1f, Nabiz.lever(160), E);
        float peak = 0;
        for (int ms = 0; ms <= 160; ms += 4) peak = Math.max(peak, Nabiz.lever(ms));
        assertTrue("overshoot", peak > 1.02f && peak < 1.25f);
    }

    @Test public void fogBreathesOnA26SecondCycle() {
        assertEquals(0f, Nabiz.fog(0), E);
        assertEquals(1f, Nabiz.fog(13000), E);
        assertEquals(0f, Nabiz.fog(26000), E);
    }

    @Test public void capsKeepsBrandsEnglishAndTurkishWordsTurkish() {
        assertEquals("YOUTUBE MUSIC", Nabiz.caps("YouTube Music"));
        assertEquals("ZAPLA TV", Nabiz.caps("Zapla TV"));
        assertEquals("TÜM UYGULAMALAR", Nabiz.caps("Tüm uygulamalar"));
        assertEquals("KİŞİSEL İÇERİK", Nabiz.caps("Kişisel içerik"));
        assertEquals("ALL APPS", Nabiz.caps("All apps"));
        assertEquals("", Nabiz.caps(null));
    }
}
