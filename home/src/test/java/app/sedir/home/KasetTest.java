package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Kaset: the pure maths behind the boombox and the shelf. */
public class KasetTest {
    @Test public void vuNeedleReaches99PercentIn300ms() {
        float a = Kaset.VU_REST;
        for (int t = 0; t < 300; t += 33) a = Kaset.vuStep(a, 0f, 33);
        float done = (a - Kaset.VU_REST) / (0f - Kaset.VU_REST);
        assertTrue("needle " + done, done > .98f && done <= 1f);
        assertEquals(Kaset.VU_REST, Kaset.vuStep(Kaset.VU_REST, 10f, 0), 1e-4);
    }

    @Test public void beatEnvelopePeaksOnTheBeatAt92Bpm() {
        long beat = Math.round(60000.0 / 92);
        assertEquals(1f, Kaset.beatEnv(0, 92), 1e-3);
        assertTrue(Kaset.beatEnv(beat / 2, 92) < .2f);
        assertTrue(Kaset.beatEnv(beat + 1, 92) > .95f);
    }

    @Test public void tapeWindsFromLeftToRight() {
        float[] a = Kaset.reelRadii(0), b = Kaset.reelRadii(1), m = Kaset.reelRadii(.5f);
        assertEquals(12f, a[0], 1e-4);
        assertEquals(6f, a[1], 1e-4);
        assertEquals(6f, b[0], 1e-4);
        assertEquals(12f, b[1], 1e-4);
        assertEquals(m[0], m[1], 1e-4);
        assertEquals(12f, Kaset.reelRadii(-3)[0], 1e-4);
    }

    @Test public void counterHasThreeDigits() {
        assertEquals("000", Kaset.counter(0));
        assertEquals("046", Kaset.counter(46_900));
        assertEquals("001", Kaset.counter(1_001_000));
        assertEquals("000", Kaset.counter(-5));
    }

    @Test public void dialPointerFollowsTheTemperature() {
        assertEquals(30f, Kaset.dialX(-10), 1e-3);
        assertEquals(888f, Kaset.dialX(20), 1e-3);
        assertEquals(30f + 16f / 30f * 858f, Kaset.dialX(6), 1e-3);
        assertEquals(888f, Kaset.dialX(40), 1e-3);
    }

    @Test public void casesTurnAwayFromTheFocus() {
        assertEquals(-1, Kaset.poseOf(0, 2));
        assertEquals(0, Kaset.poseOf(2, 2));
        assertEquals(1, Kaset.poseOf(4, 2));
    }

    @Test public void focusedCaseComesForwardAndUp() {
        float[] q = new float[8];
        Kaset.project(Kaset.FRONT, 0, Kaset.LIFT, Kaset.FORWARD, q);
        float w = q[2] - q[0];
        assertTrue("wider than the case: " + w, w > Kaset.CASE_W * 1.08f);
        assertEquals(Kaset.PIVOT_X, (q[0] + q[2]) / 2f, 1e-3);
        assertTrue("lifted", q[5] < Kaset.PIVOT_Y);
    }

    @Test public void leftCasesShowTheirSpineRightCasesTheirEdge() {
        float[] s = new float[8], f = new float[8];
        Kaset.project(Kaset.SPINE, Kaset.TURN, 0, Kaset.BACK, s);
        Kaset.project(Kaset.FRONT, Kaset.TURN, 0, Kaset.BACK, f);
        assertTrue("spine faces us: " + s[0] + " < " + s[2], s[2] > s[0]);
        assertTrue("spine sits left of the front", s[0] < f[0] + 1e-3);
        float[] e = new float[8];
        Kaset.project(Kaset.EDGE, -Kaset.TURN, 0, Kaset.BACK, e);
        Kaset.project(Kaset.FRONT, -Kaset.TURN, 0, Kaset.BACK, f);
        assertTrue("edge faces us", e[2] > e[0]);
        assertTrue("edge sits right of the front", e[2] > f[2] - 1e-3);
    }

    @Test public void caseStylesFollowTheApp() {
        assertEquals("red", Kaset.Case.styleFor("com.google.android.youtube.tv", 3));
        assertEquals("paper", Kaset.Case.styleFor("com.google.android.youtube.tvmusic", 0));
        assertEquals("kraft", Kaset.Case.styleFor(null, 1));
        assertEquals("teal", Kaset.Case.styleFor("org.example", 1));
    }
}
