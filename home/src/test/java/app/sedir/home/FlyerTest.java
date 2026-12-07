package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Flyer's pure arithmetic: the print pairs' inks, the night pair, the misregistration settle, the beat. */
public class FlyerTest {
    private static int ch(int c, int shift) { return (c >>> shift) & 0xFF; }

    @Test public void multiplyDarkensEachChannel() {
        // the pink ink over the riso paper: each channel a*b/255
        int m = Flyer.multiply(0xFFFF4FA0, 0xFFEEE8DA);
        assertEquals(0xFF, m >>> 24);
        assertEquals(Math.round(0xFF * 0xEE / 255f), ch(m, 16));
        assertEquals(Math.round(0x4F * 0xE8 / 255f), ch(m, 8));
        assertEquals(Math.round(0xA0 * 0xDA / 255f), ch(m, 0));
        assertEquals(0xFF000000, Flyer.multiply(0xFF000000, 0xFFFFFFFF));
    }

    @Test public void screenLightensEachChannel() {
        int s = Flyer.screen(0xFF18E07A, 0xFF161616);
        assertEquals(255 - Math.round((255 - 0x18) * (255 - 0x16) / 255f), ch(s, 16));
        assertEquals(0xFFFFFFFF, Flyer.screen(0xFFFFFFFF, 0xFF000000));
        assertEquals(0xFF123456, Flyer.screen(0xFF123456, 0xFF000000));
    }

    @Test public void whereTheTwoInksMeetAThirdColourIsBorn() {
        // light papers print with multiply (pink over blue = deep violet), the black card with screen
        int[] riso = Flyer.PAIRS[0];
        assertEquals(Flyer.multiply(riso[Flyer.A], riso[Flyer.B]), Flyer.overlap(0));
        int[] night = Flyer.PAIRS[Flyer.NIGHT];
        assertEquals(Flyer.screen(night[Flyer.A], night[Flyer.B]), Flyer.overlap(Flyer.NIGHT));
        // the shifted ink alone sits on the paper the same way
        assertEquals(Flyer.multiply(riso[Flyer.A], riso[Flyer.PAPER]), Flyer.aOnPaper(0));
    }

    @Test public void textInkReadsFromThreeMetresOnEveryPair() {
        for (int p = 0; p < Flyer.PAIRS.length; p++) {
            int[] k = Flyer.PAIRS[p];
            assertTrue("pair " + p + " ink/paper", Flyer.contrast(k[Flyer.B], k[Flyer.PAPER]) >= 7);
            assertTrue("pair " + p + " band text", Flyer.contrast(k[Flyer.BAND_TEXT], k[Flyer.BAND]) >= 7);
            assertTrue("pair " + p + " ink/card", Flyer.contrast(k[Flyer.B], k[Flyer.PAPER2]) >= 7);
        }
    }

    @Test public void contrastMatchesWcag() {
        assertEquals(21, Flyer.contrast(0xFF000000, 0xFFFFFFFF), .01);
        assertEquals(1, Flyer.contrast(0xFF777777, 0xFF777777), .001);
    }

    @Test public void lightPairTurnsToBlackCardAtNight() {
        int m2330 = 23 * 60 + 30, m2245 = 22 * 60 + 45, m0630 = 6 * 60 + 30, m1200 = 12 * 60, m0300 = 3 * 60;
        // no night mode on the screen: 23:00–06:00
        assertEquals(Flyer.NIGHT, Flyer.shownPair(0, true, false, m2330));
        assertEquals(Flyer.NIGHT, Flyer.shownPair(3, true, false, m0300));
        assertEquals(0, Flyer.shownPair(0, true, false, m2245));
        assertEquals(1, Flyer.shownPair(1, true, false, m0630));
        assertEquals(0, Flyer.shownPair(0, true, false, m1200));
        // the screen's own night mode (22:30–07:00) leads when it is on
        assertEquals(Flyer.NIGHT, Flyer.shownPair(0, true, true, m2245));
        assertEquals(Flyer.NIGHT, Flyer.shownPair(1, true, true, m0630));
        assertEquals(0, Flyer.shownPair(0, true, true, m1200));
        // the switch is off: the chosen pair stays
        assertEquals(0, Flyer.shownPair(0, false, false, m2330));
        // the black card is already dark
        assertEquals(Flyer.NIGHT, Flyer.shownPair(Flyer.NIGHT, true, false, m1200));
        // a bad saved value falls back to the first pair
        assertEquals(0, Flyer.shownPair(9, false, false, m1200));
    }

    @Test public void misregistrationSettlesIntoRegister() {
        float[] off = Flyer.shift(0, Flyer.ROOM_DX, Flyer.ROOM_DY);
        assertEquals(Flyer.ROOM_DX, off[0], 1e-4);
        assertEquals(Flyer.ROOM_DY, off[1], 1e-4);
        float[] on = Flyer.shift(1, Flyer.ROOM_DX, Flyer.ROOM_DY);
        assertEquals(0, on[0], 1e-4);
        assertEquals(0, on[1], 1e-4);
        // the curve (.2,.9,.25,1.15) overshoots a little before it lands: the ink passes the register by a hair
        boolean passed = false;
        for (float t = 0; t <= 1; t += .02f) if (Flyer.settle(t) > 1.001f) passed = true;
        assertTrue(passed);
        assertTrue(Flyer.settle(.5f) > .8f);   // most of the way by half time
        // the off-focus shift is at most 6 px (TV check may lower it to 4)
        assertTrue(Math.abs(Flyer.ROOM_DX) <= 6 && Math.abs(Flyer.ROOM_DY) <= 4);
    }

    @Test public void beatSquaresStepOncePerBeat() {
        assertEquals(0, Flyer.beat(0, 120));
        assertEquals(0, Flyer.beat(499, 120));
        assertEquals(1, Flyer.beat(500, 120));
        assertEquals(3, Flyer.beat(1999, 120));
        assertEquals(0, Flyer.beat(2000, 120));
        // under three flashes a second
        assertTrue(1000f / Flyer.beatMs(Flyer.BPM) < 3);
    }

    @Test public void theLineAboveTheDateFollowsTheHour() {
        assertEquals(Flyer.AFTER_MIDNIGHT, Flyer.dayPart(0));
        assertEquals(Flyer.AFTER_MIDNIGHT, Flyer.dayPart(5));
        assertEquals(Flyer.TODAY, Flyer.dayPart(6));
        assertEquals(Flyer.TODAY, Flyer.dayPart(16));
        assertEquals(Flyer.TONIGHT, Flyer.dayPart(17));
        assertEquals(Flyer.TONIGHT, Flyer.dayPart(23));
    }

    @Test public void alarmNoteShowsOnlyForTheNextDay() {
        long now = 1_000_000_000L, h = 3_600_000L;
        assertTrue(Flyer.alarmSoon(now + 8 * h, now));
        assertTrue(Flyer.alarmSoon(now + 24 * h, now));
        assertFalse(Flyer.alarmSoon(now + 25 * h, now));
        assertFalse(Flyer.alarmSoon(now - 1, now));
        assertFalse(Flyer.alarmSoon(0, now));
    }

    @Test public void issueNumberIsTheDayOfTheYear() {
        assertEquals("001", Flyer.issue(1));
        assertEquals("341", Flyer.issue(341));
    }
}
