package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Pikap's turntable maths: speed, the arm in the groove, the strobe dots, the beat lights and the cabin. */
public class PlakTest {
    @Test public void aSingleSpinsAt45AndAnAlbumTrackAt33() {
        assertEquals(45f, Plak.rpm(3 * 60_000L + 56_000L), .001f);          // 3:56, a 7" single
        assertEquals(100f / 3f, Plak.rpm(5 * 60_000L + 48_000L), .001f);    // 5:48, an LP side
        assertEquals(100f / 3f, Plak.rpm(0), .001f);                         // unknown length (a stream)
    }

    @Test public void thirtyThreeAndAThirdIsTwoHundredDegreesASecond() {
        assertEquals(200f, Plak.degPerSec(100f / 3f), .001f);
        assertEquals(270f, Plak.degPerSec(45f), .001f);
        assertEquals(1800, Plak.revMs(100f / 3f));   // 1.8 s a turn, as the concept says
    }

    @Test public void theStylusWalksFromTheOuterToTheInnerGroove() {
        assertEquals(186f, Plak.groove(0), .001f);
        // the concept's arm (368 px from a pivot 270 px off the centre) can't reach closer than 98 px: the run-out is at 104
        assertEquals(104f, Plak.groove(1), .001f);
        assertEquals(145f, Plak.groove(.5f), .001f);
        assertEquals(186f, Plak.groove(-3), .001f);   // clamped
        assertEquals(104f, Plak.groove(9), .001f);
    }

    @Test public void theArmAngleReachesTheRadiusAsked() {
        for (float r : new float[]{186, 145, 104}) {
            float a = Plak.armAngle(r);
            double rad = Math.toRadians(a);
            double x = Plak.PIVOT_X - Plak.ARM * Math.sin(rad), y = Plak.PIVOT_Y + Plak.ARM * Math.cos(rad);
            assertEquals(r, Math.hypot(x - Plak.CENTRE_X, y - Plak.CENTRE_Y), .2);
        }
        assertTrue("inner groove swings further in", Plak.armAngle(104) > Plak.armAngle(186));
        assertTrue("the record's edge is past the rest", Plak.armAngle(186) > Plak.REST_ANGLE);
    }

    @Test public void fiftyFourDotsStandStillAt33AndThirtyFramesASecond() {
        for (int f = 0; f < 90; f++) assertEquals(0f, Plak.strobePhase(100f / 3f, 30, f, 54), .01f);
        assertEquals(0f, Plak.strobePhase(100f / 3f, 15, 7, 54), .01f);   // the 15 fps fallback keeps them frozen
    }

    @Test public void at45TheDotsCreepSlowly() {
        float spacing = 360f / 54;
        assertEquals(9f - spacing, Plak.strobePhase(45f, 30, 1, 54), .01f);
        assertEquals((2 * 9f) % spacing, Plak.strobePhase(45f, 30, 2, 54), .01f);
        for (int f = 0; f < 200; f++) {
            float p = Plak.strobePhase(45f, 30, f, 54);
            assertTrue(p >= 0 && p < spacing);
        }
    }

    @Test public void beatsFollowTheTempoButNeverFlashThreeTimesASecond() {
        assertEquals(60000f / 122f, Plak.beatMs(122f), .01f);
        assertTrue(1000f / Plak.beatMs(200f) < 3f);   // 200 BPM is counted in half time
        assertEquals(0, Plak.beat(0, 122f));
        assertEquals(1, Plak.beat(500, 120f));
        assertEquals(0, Plak.beat(2000, 120f));        // four beats later, the downbeat again
        assertEquals(3, Plak.beat(1500, 120f));
    }

    @Test public void aTrackKeepsOneNominalTempo() {
        float a = Plak.bpm("Gece Treni|Mavi Tünel", 100f / 3f);
        assertEquals(a, Plak.bpm("Gece Treni|Mavi Tünel", 100f / 3f), 0);
        assertTrue(a >= 116 && a <= 126);
        float b = Plak.bpm("Sıcak Asfalt|Kordon", 45f);
        assertTrue(b >= 124 && b <= 132);
        assertEquals(0f, (a * 2) % 1, 0);   // half-BPM steps, shown with one decimal
    }

    @Test public void timesReadLikeADeck() {
        assertEquals("02:17", Plak.mmss(137_000));
        assertEquals("--:--", Plak.mmss(-1));
        assertEquals("1:02:03", Plak.mmss(3_723_000));
    }

    @Test public void theWaveformIsTheSameForTheSameTrack() {
        float[] a = Plak.waveform(7, 220), b = Plak.waveform(7, 220), c = Plak.waveform(8, 220);
        assertEquals(220, a.length);
        for (int i = 0; i < a.length; i++) { assertEquals(a[i], b[i], 0); assertTrue(a[i] >= 2 && a[i] <= 44); }
        boolean differs = false;
        for (int i = 0; i < a.length; i++) differs |= a[i] != c[i];
        assertTrue(differs);
    }

    @Test public void theNightCabinCanFollowTheClock() {
        assertTrue(Plak.night("on", 12));
        assertFalse(Plak.night("off", 23));
        assertTrue(Plak.night("auto", 23));
        assertTrue(Plak.night("auto", 3));
        assertFalse(Plak.night("auto", 7));
        assertFalse(Plak.night("auto", 21));
        assertFalse(Plak.night(null, 23));
    }

    @Test public void sleevesFanAwayFromTheFocus() {
        // {tilt degrees, lift 0..1, record out 0..1}
        assertEquals(-5f, Plak.sleeve(0, 2, true)[0], 0);
        assertEquals(5f, Plak.sleeve(4, 2, true)[0], 0);
        float[] on = Plak.sleeve(2, 2, true);
        assertEquals(0f, on[0], 0); assertEquals(1f, on[1], 0); assertEquals(1f, on[2], 0);
        float[] rest = Plak.sleeve(2, 2, false);   // focus on the pads: the remembered sleeve sits down, the record goes in
        assertEquals(0f, rest[0], 0); assertEquals(0f, rest[1], 0); assertEquals(0f, rest[2], 0);
    }

    @Test public void theCabinLightsAreTheConceptsThree() {
        assertEquals(0xFFFFB14A, Plak.lamp(0));
        assertEquals(0xFFFF6246, Plak.lamp(1));
        assertEquals(0xFFECD6B4, Plak.lamp(2));
        assertEquals(0xFFFFB14A, Plak.lamp(7));   // unknown → the warm lamp
    }
}
