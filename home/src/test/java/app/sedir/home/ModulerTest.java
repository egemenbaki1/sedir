package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The pure parts of Modüler: the patch cable's springs, the sequencer clock, the 7-segment digits and the faders. */
public class ModulerTest {

    // ------------------------------------------------------------------ the focus cable

    private static Moduler.Cable cableAt(float sx, float sy, float px, float py) {
        Moduler.Cable c = new Moduler.Cable();
        c.snap(sx, sy, px, py, 40);
        return c;
    }

    @Test public void snappedCableRestsOnItsJacks() {
        Moduler.Cable c = cableAt(134, 758, 586, 734);
        assertFalse(c.moving());
        assertEquals(586, c.px, 0);
        assertEquals(734, c.py, 0);
        assertEquals(134, c.sx, 0);
    }

    @Test public void aimedPlugFirstLiftsOutOfItsJack() {
        Moduler.Cable c = cableAt(134, 758, 586, 734);
        c.aim(134, 758, 826, 734, 40);
        assertTrue(c.moving());
        c.step(1 / 30f);
        assertTrue("the plug rises before it flies", c.py < 734);
    }

    @Test public void plugIsAlmostHomeAfter700ms() {
        Moduler.Cable c = cableAt(134, 758, 586, 734);
        c.aim(134, 758, 1306, 734, 40);
        for (int i = 0; i < 21; i++) c.step(1 / 30f);   // 0.7 s at 30 fps
        assertEquals(1306, c.px, 12);
        assertEquals(734, c.py, 12);
    }

    @Test public void cableComesToRestExactlyOnTheTarget() {
        Moduler.Cable c = cableAt(134, 758, 586, 734);
        c.aim(154, 1002, 1011, 997, 60);
        int frames = 0;
        while (c.moving() && frames < 300) { c.step(1 / 30f); frames++; }
        assertFalse("settles", c.moving());
        assertTrue("within 3 s, was " + frames + " frames", frames <= 90);
        assertEquals(1011, c.px, 0);
        assertEquals(997, c.py, 0);
        assertEquals(154, c.sx, 0);
        assertEquals(1002, c.sy, 0);
        assertEquals(0, c.swing, 0);
        assertEquals(60, c.sag, 0.5f);
    }

    @Test public void cableSwingsAgainstTheWayThePlugTravels() {
        Moduler.Cable c = cableAt(134, 758, 586, 734);
        c.aim(134, 758, 1066, 734, 40);   // the plug flies right
        for (int i = 0; i < 3; i++) c.step(1 / 30f);
        assertTrue("swing is thrown left, was " + c.swing, c.swing < 0);
    }

    @Test public void motionDoesNotDependOnTheFrameRate() {
        Moduler.Cable a = cableAt(134, 758, 586, 734), b = cableAt(134, 758, 586, 734);
        a.aim(134, 758, 1066, 734, 40);
        b.aim(134, 758, 1066, 734, 40);
        for (int i = 0; i < 9; i++) a.step(1 / 30f);
        for (int i = 0; i < 18; i++) b.step(1 / 60f);
        assertEquals(a.px, b.px, 1);
        assertEquals(a.py, b.py, 1);
        assertEquals(a.swing, b.swing, 1);
    }

    @Test public void aLongFrameDropDoesNotExplode() {
        Moduler.Cable c = cableAt(134, 758, 586, 734);
        c.aim(134, 758, 1306, 734, 40);
        c.step(0.5f);   // a hiccup: the step is capped, the springs stay stable
        assertTrue(Math.abs(c.px) < 3000 && Math.abs(c.py) < 3000);
    }

    @Test public void curveHangsBelowBothPlugsButNotBelowTheFloor() {
        Moduler.Cable c = cableAt(134, 758, 586, 734);
        float[] p = new float[8];
        c.curve(p, 1060);
        assertEquals(134, p[0], 0);
        assertEquals(758 + Moduler.Cable.TAIL, p[1], 0);
        assertEquals(586, p[6], 0);
        assertEquals(734 + Moduler.Cable.TAIL, p[7], 0);
        assertEquals(758 + Moduler.Cable.TAIL + 40, p[3], 0.01f);   // the low point: the lower plug's tail plus the sag
        c.snap(154, 1002, 1011, 997, 80);
        c.curve(p, 1060);
        assertEquals(1060, p[3], 0);
    }

    // ------------------------------------------------------------------ the sequencer

    @Test public void tempoIs124ByDayAnd138AtNight() {
        assertEquals(124, Moduler.Seq.bpm(false));
        assertEquals(138, Moduler.Seq.bpm(true));
    }

    @Test public void oneStepIsASixteenthNote() {
        assertEquals(60.0 / 124 / 4, Moduler.Seq.stepSeconds(124), 1e-6);
    }

    @Test public void idleStepCountsTheSeconds() {
        assertEquals(0, Moduler.Seq.idleStep(0));
        assertEquals(15, Moduler.Seq.idleStep(15));
        assertEquals(2, Moduler.Seq.idleStep(34));
    }

    @Test public void sequencerRunsSixteenthsAndWraps() {
        Moduler.Seq s = new Moduler.Seq();
        float step = Moduler.Seq.stepSeconds(124);
        int changes = 0;
        for (int i = 0; i < 16 * 30; i++) if (s.advance(step / 30, 124)) changes++;   // 16 steps, 30 frames each
        assertEquals(16, changes, 1);
        assertTrue(s.step >= 0 && s.step < 16);
    }

    @Test public void patternStepsHitHarderThanRests() {
        Moduler.Seq s = new Moduler.Seq();
        float step = Moduler.Seq.stepSeconds(124);
        s.step = 15;
        s.advance(step * 1.01f, 124);   // lands on step 0, a pattern step
        assertEquals(0, s.step);
        float hit = s.env;
        s.advance(step * 1.01f, 124);   // step 1, a rest
        assertTrue(hit > s.env);
    }

    @Test public void aFrameDropNeverSkipsMoreThanOneVisibleStep() {
        Moduler.Seq s = new Moduler.Seq();
        s.advance(1.0f, 124);   // one second late: the clock catches up but stays a valid step
        assertTrue(s.step >= 0 && s.step < 16);
        assertTrue(s.env <= 1);
    }

    @Test public void beatLightFlashesFewerThanThreeTimesASecond() {
        for (boolean night : new boolean[]{false, true}) {
            int bpm = Moduler.Seq.bpm(night);
            Moduler.Seq s = new Moduler.Seq();
            boolean was = false;
            int flashes = 0;
            for (int i = 0; i < 300; i++) {   // 10 s at 30 fps
                s.advance(1 / 30f, bpm);
                boolean on = s.beatLight();
                if (on && !was) flashes++;
                was = on;
            }
            assertTrue(bpm + " BPM flashed " + flashes + " times in 10 s", flashes < 30);
            assertTrue("it does flash", flashes > 10);
        }
    }

    @Test public void silentScopeIsFlat() {
        for (int i = 0; i <= 10; i++) assertEquals(0, Moduler.Seq.wave(i / 10f, 3, .4f, .85f, 0), 0);
    }

    @Test public void scopeStaysInsideItsScreen() {
        for (int i = 0; i <= 200; i++) {
            float v = Moduler.Seq.wave(i / 200f, 5, 1, 1.25f, 1);
            assertTrue("v=" + v, Math.abs(v) <= 1.3f);
        }
    }

    // ------------------------------------------------------------------ 7-segment digits

    @Test public void segmentMasks() {
        assertEquals(0x7F, Moduler.Seg.mask(8));
        assertEquals(Moduler.Seg.B | Moduler.Seg.C, Moduler.Seg.mask(1));
        assertEquals(Moduler.Seg.mask(8) & ~Moduler.Seg.G, Moduler.Seg.mask(0));
        assertEquals(0, Moduler.Seg.mask(-1));
    }

    // ------------------------------------------------------------------ weather faders

    @Test public void faderScaleCoversTheThreeDays() {
        int[] s = Moduler.Fader.scale(new int[]{6, 7, 10});
        assertEquals(0, s[0]);
        assertEquals(15, s[1]);
        s = Moduler.Fader.scale(new int[]{-3, 4, 22});
        assertTrue(s[0] <= -3 && s[1] >= 22);
        assertEquals(0, s[0] % 5);
        assertEquals(0, s[1] % 5);
    }

    @Test public void faderPositionIsClamped() {
        assertEquals(1, Moduler.Fader.pos(0, 0, 15), 0);
        assertEquals(0, Moduler.Fader.pos(15, 0, 15), 0);
        assertEquals(0, Moduler.Fader.pos(40, 0, 15), 0);
        assertEquals(.6f, Moduler.Fader.pos(6, 0, 15), 1e-6);
    }

    @Test public void temperatureTextIsRead() {
        assertEquals(6, Moduler.Fader.degrees("6°"));
        assertEquals(-4, Moduler.Fader.degrees("−4°"));
        assertEquals(-4, Moduler.Fader.degrees("-4°"));
        assertEquals(Integer.MIN_VALUE, Moduler.Fader.degrees("--"));
    }
}
