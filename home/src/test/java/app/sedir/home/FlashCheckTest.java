package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FlashCheckTest {
    private static final int SX = FlashCheck.SX, SY = FlashCheck.SY;

    /** The luminance of point (x, y) at time t; x, y in 0..1 across the screen. */
    private interface Scene { float at(float t, float x, float y); }

    private static final int K = FlashScan.K;

    private static FlashCheck run(float fps, float secs, Scene s) {
        FlashCheck c = new FlashCheck(K);
        int n = Math.round(fps * secs);
        for (int f = 0; f < n; f++) c.feed(f / fps, frame(f / fps, s));
        return c;
    }

    /** As FlashScan lays it out: K × K samples per point, evenly inside the point's patch. */
    private static float[] frame(float t, Scene s) {
        float[] l = new float[SX * SY * K * K];
        for (int j = 0; j < SY * K; j++) for (int i = 0; i < SX * K; i++)
            l[((j / K) * SX + i / K) * K * K + (j % K) * K + i % K] = s.at(t, (i + .5f) / (SX * K), (j + .5f) / (SY * K));
        return l;
    }

    private static boolean on(float t, float hz) { return ((int) Math.floor(t * hz * 2)) % 2 == 1; }

    @Test public void aFiveHertzStrobeFails() {
        int ch = run(30, 3, (t, x, y) -> on(t, 5) ? .6f : .05f).worstChanges();
        assertEquals(10, ch);
        assertTrue(FlashCheck.fails(ch));
    }

    @Test public void threeFlashesASecondIsTheLimit() {
        assertFalse(FlashCheck.fails(run(30, 3, (t, x, y) -> on(t, 3) ? .6f : .05f).worstChanges()));
        assertTrue(FlashCheck.fails(run(30, 3, (t, x, y) -> on(t, 4) ? .6f : .05f).worstChanges()));
    }

    @Test public void slowAndSmallChangesPass() {
        assertFalse(FlashCheck.fails(run(30, 6, (t, x, y) -> .05f + .5f * (float) (0.5 - 0.5 * Math.cos(t * Math.PI / 2))).worstChanges()));
        assertEquals(0, run(30, 3, (t, x, y) -> on(t, 10) ? .36f : .30f).worstChanges());   // 6 %: below the step
        assertEquals(0, run(30, 3, (t, x, y) -> on(t, 5) ? 1f : .82f).worstChanges());     // the darker side above 0.8
    }

    @Test public void anExactTenPercentStepCounts() {
        assertTrue(FlashCheck.fails(run(30, 3, (t, x, y) -> on(t, 5) ? .4f : .3f).worstChanges()));
    }

    @Test public void aCellSizedFlashAnywhereIsCaught() {
        // one sixth of the screen each way, at offsets that cut the grid's cells
        for (float ox : new float[]{0f, .04f, .083f, .3f, .79f}) {
            final float x0 = ox, y0 = ox * .9f;
            int ch = run(30, 3, (t, x, y) -> x >= x0 && x < x0 + 1 / 6f && y >= y0 && y < y0 + 1 / 6f && on(t, 5) ? .6f : .05f).worstChanges();
            assertTrue("offset " + ox + ": " + ch, FlashCheck.fails(ch));
        }
    }

    @Test public void aFlashOnACellCornerIsCaught() {
        // the reviewer's case: 1.5 cells wide, centred where four 6×6 cells meet; each one only 56 % covered
        int ch = run(30, 3, (t, x, y) -> Math.abs(x - 1 / 3f) < .125f && Math.abs(y - 1 / 3f) < .125f && on(t, 5) ? .20f : .05f).worstChanges();
        assertTrue(String.valueOf(ch), FlashCheck.fails(ch));
    }

    @Test public void aSwappingCheckerboardIsCaught() {
        // squares much smaller than a cell, half rising while half fall: the mean does not move
        int ch = run(30, 3, (t, x, y) -> {
            boolean odd = (((int) (x * 48)) + ((int) (y * 24))) % 2 == 1;
            return odd ^ on(t, 5) ? .6f : .05f;
        }).worstChanges();
        assertTrue(String.valueOf(ch), FlashCheck.fails(ch));
    }

    @Test public void aFlashSpreadOverTheScreenIsCaught() {
        // the reviewer's cases: every third row of points, and an even 45 % dot pattern, strobing over the whole screen
        int rows = run(30, 3, (t, x, y) -> ((int) (y * SY)) % 3 == 0 && on(t, 5) ? .9f : .05f).worstChanges();
        assertTrue("rows " + rows, FlashCheck.fails(rows));
        int dots = run(30, 3, (t, x, y) -> (((int) (x * SX)) * 7 + ((int) (y * SY)) * 3) % 20 < 9 && on(t, 5) ? .9f : .05f).worstChanges();
        assertTrue("dots " + dots, FlashCheck.fails(dots));
    }

    @Test public void aCheckerboardFinerThanAPatchIsCaught() {
        // the reviewer's case: 8–12 px squares on a 1080p screen, smaller than one 20 px patch; one square per sample
        int ch = run(30, 3, (t, x, y) -> {
            boolean odd = (((int) (x * SX * K)) + ((int) (y * SY * K))) % 2 == 1;
            return odd ^ on(t, 5) ? .6f : .05f;
        }).worstChanges();
        assertTrue(String.valueOf(ch), FlashCheck.fails(ch));
    }

    @Test public void finelyMovingStrandsAreNotFlashes() {
        // many thin bright strands (a sample wide, every patch has one) drifting across: a few samples of each patch change
        int ch = run(30, 4, (t, x, y) -> ((int) ((x + t * .05f) * SX * K)) % K == 0 ? .9f : .05f).worstChanges();
        assertFalse(String.valueOf(ch), FlashCheck.fails(ch));
    }

    /** A fixed pseudo-random number in 0..1 for a sample. */
    private static float hash(float x, float y) {
        int h = Float.floatToIntBits(x * 7919f) * 31 + Float.floatToIntBits(y * 104729f);
        h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
        return (h & 0xffffff) / (float) 0x1000000;
    }

    @Test public void scatteredSparksAreNotFlashes() {
        // dense sparkling texture: every pixel blinks hard twice a second, each at its own moment (the mean stays flat)
        int ch = run(30, 4, (t, x, y) -> on(t + hash(x, y), 2) ? .7f : .05f).worstChanges();
        assertFalse(String.valueOf(ch), FlashCheck.fails(ch));
    }

    @Test public void sparksBlinkingTogetherOverEveryPatchAreAFlash() {
        // sparks over 60 % of the pixels (more than half of each patch), all at once, five times a second
        int ch = run(30, 3, (t, x, y) -> hash(x, y) < .6f && on(t, 5) ? .7f : .05f).worstChanges();
        assertTrue(String.valueOf(ch), FlashCheck.fails(ch));
    }

    @Test public void smallFlashesPass() {
        // a quarter of a cell flashing hard is below WCAG's area
        assertEquals(0, run(30, 3, (t, x, y) -> x < 1 / 12f && y < 1 / 12f && on(t, 5) ? .9f : .05f).worstChanges());
    }

    @Test public void aMovingThinLineIsNotAFlash() {
        // a bright line a 48th of the screen wide sweeping across twice a second
        int ch = run(30, 4, (t, x, y) -> Math.abs(x - ((t * 2) % 1f)) < 1 / 96f ? .9f : .05f).worstChanges();
        assertFalse(String.valueOf(ch), FlashCheck.fails(ch));
    }

    @Test public void theLoopSeamIsJudged() {
        // a 0.27 s ramp from black to white: once through it is one change; looped as it plays, it flashes
        float fps = 30, len = 8 / fps;
        Scene ramp = (t, x, y) -> .05f + .9f * ((t % (len + 1 / fps)) / len);
        FlashCheck once = new FlashCheck(K);
        for (int f = 0; f <= 8; f++) once.feed(f / fps, frame(f / fps, ramp));
        assertFalse(FlashCheck.fails(once.worstChanges()));
        // what FlashScan does: after the end, the first second again, one frame on
        FlashCheck looped = new FlashCheck(K);
        for (int f = 0; f <= 8; f++) looped.feed(f / fps, frame(f / fps, ramp));
        float off = 9 / fps;
        for (int r = 0; r < 4; r++, off += 9 / fps) for (int f = 0; f <= 8; f++) looped.feed(off + f / fps, frame(f / fps, ramp));
        assertTrue(String.valueOf(looped.worstChanges()), FlashCheck.fails(looped.worstChanges()));
    }

    @Test public void aSoftWipeIsOneChange() {
        // a light edge crossing the screen left to right over half a second, once: one change, not two
        assertEquals(1, run(30, 2, (t, x, y) -> x < t * 2 - .25f ? .6f : .05f).worstChanges());
    }

    @Test public void lumaTableFollowsSrgb() {
        assertEquals(0f, FlashCheck.luminance(16), 1e-6);
        assertEquals(1f, FlashCheck.luminance(235), 1e-6);
        assertEquals(.214f, FlashCheck.luminance(16 + 110), .01f);
    }
}
