package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Lazer's pure maths: the beat swell (eye safety), the beam geometry and the date gap. */
public class HuzmeTest {

    // ------------------------------------------------------------------ eye safety: the beat

    @Test public void pulseRateStaysBelowThreePerSecondForAnyTempo() {
        for (float bpm = 1; bpm <= 600; bpm += .5f) {
            float r = Huzme.pulsesPerSecond(bpm);
            assertTrue("bpm " + bpm + " gives " + r + "/s", r < 3f);
            assertTrue("bpm " + bpm + " gives " + r + "/s", r <= Huzme.MAX_PULSE_RATE);
            assertTrue(r > 0);
        }
    }

    @Test public void fastTracksPulseOnHalfBeats() {
        assertEquals(122 / 60f, Huzme.pulsesPerSecond(122), 1e-4);
        assertEquals(168 / 60f, Huzme.pulsesPerSecond(168), 1e-4);   // 2.8 a second, the ceiling
        assertEquals(170 / 120f, Huzme.pulsesPerSecond(170), 1e-4);  // 2.83 would pass it: half beats
        assertEquals(174 / 120f, Huzme.pulsesPerSecond(174), 1e-4);
        assertEquals(0f, Huzme.pulsesPerSecond(0), 0);
    }

    @Test public void swellNeverBrightensMoreThan35Percent() {
        float max = 0, min = 9;
        for (double t = 0; t < 20; t += .001) {
            float s = Huzme.swell(t, 122, true, false);
            max = Math.max(max, s);
            min = Math.min(min, s);
        }
        assertTrue("max " + max, max <= 1.35f + 1e-5f);
        assertTrue("reaches the full swell, max " + max, max > 1.34f);
        assertEquals(1f, min, 1e-3f);   // never dips below the base light: nothing goes dark and comes back
    }

    @Test public void swellIsAGentleRiseNotAFlash() {
        // a flash is a step; the swell moves at most ~35 % × π × rate per second (cos³ envelope)
        double dt = .001;
        float prev = Huzme.swell(0, 174, true, false);
        float steepest = 0;
        for (double t = dt; t < 10; t += dt) {
            float s = Huzme.swell(t, 174, true, false);
            steepest = Math.max(steepest, Math.abs(s - prev));
            prev = s;
        }
        assertTrue("no jump bigger than 0.5 % in 1 ms, got " + steepest, steepest < .005f);
    }

    @Test public void swellPeaksFewerThanThreeTimesASecond() {
        for (float bpm : new float[]{60, 122, 128, 140, 170, 171, 200, 300, 400}) {
            int peaks = 0;
            float a = Huzme.swell(0, bpm, true, false), b = Huzme.swell(.001, bpm, true, false);
            for (double t = .002; t < 10; t += .001) {
                float c = Huzme.swell(t, bpm, true, false);
                if (b > a && b >= c && b > 1.3f) peaks++;
                a = b; b = c;
            }
            assertTrue("bpm " + bpm + ": " + peaks + " peaks in 10 s", peaks < 30);
        }
    }

    @Test public void noSwellWhenSilentOrAtNight() {
        for (double t = 0; t < 5; t += .01) {
            assertEquals(1f, Huzme.swell(t, 122, false, false), 0);
            assertEquals(1f, Huzme.swell(t, 122, true, true), 0);   // closing time: red light, no pulse at all
        }
    }

    @Test public void redLightNeverPulses() {
        int[][] all = new int[Huzme.VARIANTS.length + 1][];
        System.arraycopy(Huzme.VARIANTS, 0, all, 0, Huzme.VARIANTS.length);
        all[Huzme.VARIANTS.length] = Huzme.NIGHT;
        int reds = 0;
        for (int[] v : all) for (int col : v) {
            boolean red = Huzme.isRed(col);
            if (red) reds++;
            for (double t = 0; t < 4; t += .005) {
                float s = Huzme.swell(t, 122, true, false);
                float g = Huzme.gain(col, s);
                if (red) assertEquals("red " + Integer.toHexString(col) + " pulsed", 1f, g, 0);
                else assertEquals(s, g, 0);
            }
        }
        assertTrue("the palettes do hold red beams", reds >= 4);
    }

    @Test public void knowsRedFromGreenAndCyan() {
        assertTrue(Huzme.isRed(0xFFFF3448));
        assertTrue(Huzme.isRed(0xFFFF4654));
        assertFalse(Huzme.isRed(0xFF2BFF88));
        assertFalse(Huzme.isRed(0xFF19E3FF));
        assertFalse(Huzme.isRed(0xFF5AC8FF));
        assertFalse(Huzme.isRed(0xFFDCE6E2));
    }

    @Test public void sweepLocksToFourBarsWhenPlaying() {
        assertEquals(22f, Huzme.sweepPeriod(false, false, 122), 1e-4);
        assertEquals(16 * 60 / 122f, Huzme.sweepPeriod(true, false, 122), 1e-4);
        assertEquals(40f, Huzme.sweepPeriod(true, true, 122), 1e-4);
        assertEquals(40f, Huzme.sweepPeriod(false, true, 122), 1e-4);
    }

    @Test public void closingTimeFollowsTheNightHours() {
        assertTrue(Huzme.isNight(22, 30));
        assertTrue(Huzme.isNight(3, 0));
        assertTrue(Huzme.isNight(6, 59));
        assertFalse(Huzme.isNight(7, 0));
        assertFalse(Huzme.isNight(22, 29));
        assertFalse(Huzme.isNight(13, 0));
    }

    // ------------------------------------------------------------------ geometry

    @Test public void appsAreCentredOnTheScreen() {
        assertEquals(420, Huzme.appX(0, 5), 1e-3);
        assertEquals(960, Huzme.appX(2, 5), 1e-3);
        assertEquals(1500, Huzme.appX(4, 5), 1e-3);
        assertEquals(960 - 135, Huzme.appX(0, 2), 1e-3);
        assertEquals(960, Huzme.appX(0, 1), 1e-3);
    }

    @Test public void lockBeamsTouchTheRingNeverTheIcon() {
        float[] out = new float[4];
        for (float[] h : Huzme.HEADS) for (int i = 0; i < 5; i++) {
            float nx = Huzme.appX(i, 5), ny = Huzme.NODE_Y;
            Huzme.touchPoints(h[0], h[1], nx, ny, Huzme.NODE_R, out);
            for (int k = 0; k < 2; k++) {
                float d = (float) Math.hypot(out[2 * k] - nx, out[2 * k + 1] - ny);
                assertEquals(Huzme.NODE_R + 1, d, 1e-3);
            }
            // the two points sit ±31.5° either side of the line towards the head
            double toHead = Math.atan2(h[1] - ny, h[0] - nx);
            double a0 = Math.atan2(out[1] - ny, out[0] - nx), a1 = Math.atan2(out[3] - ny, out[2] - nx);
            assertEquals(-.55, wrap(a0 - toHead), 1e-4);
            assertEquals(.55, wrap(a1 - toHead), 1e-4);
        }
    }

    @Test public void segmentGapFindsTheCrossing() {
        float[] g = new float[2];
        assertTrue(Huzme.gap(0, 0, 100, 0, 40, -5, 60, 5, g));
        assertEquals(.4f, g[0], 1e-4);
        assertEquals(.6f, g[1], 1e-4);
        assertFalse(Huzme.gap(0, 0, 100, 0, 40, 5, 60, 15, g));
        assertFalse(Huzme.gap(0, 0, 30, 0, 40, -5, 60, 5, g));
    }

    @Test public void theOppositeHeadsBeamCrossesTheDateWithoutTheGap() {
        // the concept's open issue: the rightmost app, the left head; its beam runs through the date line
        float[] out = new float[4], g = new float[2];
        float[] h = Huzme.HEADS[0];
        Huzme.touchPoints(h[0], h[1], Huzme.appX(4, 5), Huzme.NODE_Y, Huzme.NODE_R, out);
        float[] date = Huzme.dateBox(540);
        assertTrue(Huzme.gap(h[0], h[1], out[0], out[1], date[0], date[1], date[2], date[3], g));
    }

    @Test public void noLockBeamIsDrawnAcrossTheDate() {
        float[] out = new float[4], g = new float[2];
        for (float width : new float[]{300, 420, 540, 640}) {
            float[] date = Huzme.dateBox(width);
            for (float[] h : Huzme.HEADS) for (int n = 1; n <= 6; n++) for (int i = 0; i < n; i++) {
                Huzme.touchPoints(h[0], h[1], Huzme.appX(i, n), Huzme.NODE_Y, Huzme.NODE_R, out);
                for (int k = 0; k < 2; k++) {
                    float ex = out[2 * k], ey = out[2 * k + 1];
                    // the pieces the scene draws: [0, a] and [b, 1]
                    float[] pieces = new float[4];
                    int np = Huzme.pieces(h[0], h[1], ex, ey, date, pieces);
                    assertTrue(np == 2 || np == 4);
                    for (int p = 0; p < np; p += 2) {
                        float t0 = pieces[p], t1 = pieces[p + 1];
                        for (float t = t0; t <= t1; t += .002f) {
                            float x = h[0] + (ex - h[0]) * t, y = h[1] + (ey - h[1]) * t;
                            boolean inside = x > date[0] + .5f && x < date[2] - .5f && y > date[1] + .5f && y < date[3] - .5f;
                            assertFalse("app " + i + "/" + n + " head " + h[0] + " at t=" + t, inside);
                        }
                    }
                }
            }
        }
    }

    @Test public void beamsThatMissTheDateAreDrawnWhole() {
        float[] pieces = new float[4];
        assertEquals(2, Huzme.pieces(250, -4, 100, 700, Huzme.dateBox(400), pieces));
        assertEquals(0f, pieces[0], 0);
        assertEquals(1f, pieces[1], 0);
    }

    @Test public void smoothingSettlesInAboutThreeTau() {
        float v = 0;
        for (int i = 0; i < 11; i++) v = Huzme.follow(v, 100, 33, 110);   // ~363 ms
        assertTrue("v " + v, v > 95 && v <= 100);
        assertEquals(50f, Huzme.follow(50, 50, 33, 110), 0);
    }

    private static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }
}
