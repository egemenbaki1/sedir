package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Locale;

/** The Caz Kulübü theme's pure maths: curtain, tempo, strings, smoke, night and set labels. */
public class CazTest {
    private Locale saved;

    @Before public void turkish() { saved = Locale.getDefault(); Locale.setDefault(new Locale("tr", "TR")); }

    @After public void restore() { Locale.setDefault(saved); }

    @Test public void bezierMatchesItsEndsAndIsMonotonic() {
        assertEquals(0f, Caz.bezier(.62f, 0, .22f, 1, 0), 1e-6);
        assertEquals(1f, Caz.bezier(.62f, 0, .22f, 1, 1), 1e-6);
        assertEquals(.5f, Caz.bezier(0, 0, 1, 1, .5f), 1e-3);   // linear control points stay linear
        float prev = 0;
        for (int i = 1; i <= 100; i++) {
            float v = Caz.bezier(.62f, 0, .22f, 1, i / 100f);
            assertTrue(v >= prev - 1e-4f);
            prev = v;
        }
        assertTrue(Caz.bezier(.62f, 0, .22f, 1, .2f) < .1f);   // the curtain starts heavy
    }

    @Test public void curtainLeavesAnAsymmetricGapWhenClosed() {
        float left = 961 * Caz.curtainScale(true, 0), right = 1920 - 961 * Caz.curtainScale(false, 0);
        float gap = right - left;
        assertTrue("gap " + gap, gap > 120 && gap < 140);
        assertTrue(left < 960 && right > 960);   // not centred on the screen's middle by the same amount
        assertEquals(.235f, Caz.curtainScale(true, 1), 1e-6);
        assertEquals(.235f, Caz.curtainScale(false, 1), 1e-6);
        assertEquals(.905f, Caz.curtainScale(true, -3), 1e-6);
    }

    @Test public void tempoIs96ThenTheLastSet72() {
        assertEquals(625, Caz.beatMs(false));
        assertEquals(833, Caz.beatMs(true));
    }

    @Test public void pluckedStringDecaysByNinetyPercentAFrame() {
        assertEquals(5f, Caz.stringAmp(0, false), 1e-4);
        assertEquals(3f, Caz.stringAmp(0, true), 1e-4);
        assertEquals(4.5f, Caz.stringAmp(33, false), .01);
        assertTrue(Caz.stringAmp(1000, false) < .3f);
        assertEquals(0f, Caz.stringAmp(-1, false), 0);
        for (long b = 0; b < 64; b++) { int s = Caz.stringOf(b); assertTrue(s >= 0 && s < 4); }
    }

    @Test public void spotBreathesBetweenOneAnd086() {
        assertEquals(1f, Caz.breathe(0), 1e-4);
        assertEquals(.86f, Caz.breathe(3500), 1e-4);
        assertEquals(1f, Caz.breathe(7000), 1e-4);
    }

    @Test public void smokeDriftsBetweenItsEdges() {
        assertEquals(-60f, Caz.drift(0, 46_000), 1e-3);
        assertEquals(70f, Caz.drift(46_000, 46_000), 1e-3);
        assertEquals(-60f, Caz.drift(92_000, 46_000), 1e-3);
        for (long t = 0; t < 100_000; t += 777) {
            float d = Caz.drift(t, 46_000);
            assertTrue(d >= -60.001f && d <= 70.001f);
        }
    }

    @Test public void candleFlickersInNineSteps() {
        assertEquals(.9f, Caz.candleAlpha(0), 1e-4);
        java.util.Set<Float> seen = new java.util.HashSet<>();
        for (long t = 0; t < Caz.CANDLE_MS; t += 10) {
            float a = Caz.candleAlpha(t);
            assertTrue(a >= .78f - 1e-4 && a <= .95f + 1e-4);
            seen.add(a);
        }
        assertEquals(9, seen.size());
    }

    @Test public void nightAndLateSet() {
        assertTrue(Caz.isLate(0));
        assertTrue(Caz.isLate(4));
        assertFalse(Caz.isLate(5));
        assertFalse(Caz.isLate(23));
        assertTrue(Caz.isNight(18));
        assertTrue(Caz.isNight(2));
        assertFalse(Caz.isNight(13));
        assertEquals("1. set", Caz.setLabel(19));
        assertEquals("2. set", Caz.setLabel(23));
        assertEquals("son set", Caz.setLabel(1));
        assertEquals("matine", Caz.setLabel(14));
        assertEquals("Pazar gecesi · 6 Aralık", Caz.dateLine("Pazar", 6, "Aralık", true));
        assertEquals("Pazar · 13 Aralık", Caz.dateLine("Pazar", 13, "Aralık", false));
    }

    @Test public void setsAreRomanAndNotesFollowTheApp() {
        assertEquals("I. SET", Caz.setNumber(0));
        assertEquals("V. SET", Caz.setNumber(4));
        assertEquals("IV", Caz.roman(4));
        assertEquals("bütün repertuvar", Caz.noteFor(null));
        assertEquals("film gecesi", Caz.noteFor(CastLink.PKG));
        assertEquals("uzun doğaçlama", Caz.noteFor("com.google.android.youtube.tv"));
        assertEquals("bu gecenin seti", Caz.noteFor("org.example.player"));
    }

    @Test public void timesAndProgress() {
        assertEquals("03:12", Caz.fmt(192_000));
        assertEquals("07:48", Caz.fmt(468_000));
        assertEquals(.5f, Caz.progress(100, 200), 1e-6);
        assertEquals(0f, Caz.progress(100, 0), 0);
        assertEquals(1f, Caz.progress(300, 200), 0);
    }

    @Test public void curtainVariantsCycleThroughThree() {
        assertEquals(1, Caz.nextVariant(0));
        assertEquals(2, Caz.nextVariant(1));
        assertEquals(0, Caz.nextVariant(2));
        assertEquals(2, Caz.variant(-1));
        assertEquals(3, Caz.VARIANTS.length);
        for (int[] v : Caz.VARIANTS) assertEquals(5, v.length);
    }
}
