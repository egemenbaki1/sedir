package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Şafak's sky clock: sunrise / sunset, the phase of the sky and the sun's place on the canvas. */
public class GunesTest {
    private static final float RISE = 7 + 58 / 60f, SET = 17 + 24 / 60f;

    @Test public void izmirInDecemberMatchesTheAlmanac() {
        // İzmir, 6 December (day 340), UTC+3 all year: sunrise ~08:14, sunset ~17:50 (solar noon ~13:02)
        double[] rs = Gunes.riseSet(340, 38.42, 27.14, 3);
        assertEquals(8 + 14 / 60.0, rs[0], 6 / 60.0);
        assertEquals(17 + 50 / 60.0, rs[1], 6 / 60.0);
        assertEquals("07:57", Gunes.hhmm(7 + 57 / 60.0));
    }

    @Test public void midsummerDayIsLongerThanMidwinter() {
        double[] june = Gunes.riseSet(172, 41.0, 29.0, 3), dec = Gunes.riseSet(355, 41.0, 29.0, 3);
        assertTrue(june[1] - june[0] > 14.5);
        assertTrue(dec[1] - dec[0] < 9.5);
    }

    @Test public void polarNightStillHasAShortDay() {
        double[] rs = Gunes.riseSet(355, 78.2, 15.6, 1);   // Svalbard in December
        assertTrue(rs[1] > rs[0]);
    }

    @Test public void fallbackPlaceForTurkeyIsAnkara() {
        assertEquals(39.93, Gunes.fallbackPlace(3)[0], .01);
        assertEquals(30, Gunes.fallbackPlace(2)[1], .01);
    }

    @Test public void phasesFollowTheDay() {
        float[] p = Gunes.phase(2, RISE, SET);
        assertEquals(Gunes.NIGHT, p[0], 0); assertEquals(Gunes.NIGHT, p[1], 0);
        p = Gunes.phase(RISE - .6f, RISE, SET);
        assertEquals(Gunes.NIGHT, p[0], 0); assertEquals(Gunes.DAWN, p[1], 0); assertEquals(.5f, p[2], .01);
        p = Gunes.phase(13, RISE, SET);
        assertEquals(Gunes.DAY, p[0], 0); assertEquals(Gunes.DAY, p[1], 0);
        p = Gunes.phase(SET + .75f, RISE, SET);
        assertEquals(Gunes.DUSK, p[0], 0); assertEquals(Gunes.NIGHT, p[1], 0); assertEquals(.5f, p[2], .01);
        assertEquals(1f, Gunes.stars(23, RISE, SET), 0);
        assertEquals(0f, Gunes.stars(13, RISE, SET), 0);
    }

    @Test public void coloursBlendBetweenPalettes() {
        assertEquals(0xFF060814, Gunes.colours(1, RISE, SET)[0]);
        assertEquals(0xFF285AA0, Gunes.colours(13, RISE, SET)[0]);
        // half-way from night to dawn, the horizon is between the two palettes
        int mid = Gunes.colours(RISE - .6f, RISE, SET)[2];
        assertEquals(Gunes.mix(0x281E3C, 0xFF9660, .5f), mid);
    }

    @Test public void sunRisesEastPeaksAtNoonAndSetsWest() {
        float[] rise = Gunes.sun(RISE, RISE, SET), noon = Gunes.sun((RISE + SET) / 2, RISE, SET), set = Gunes.sun(SET, RISE, SET);
        assertEquals(Gunes.HORIZON, rise[1], .5);   // half in the sea at sunrise
        assertEquals(375, rise[0], .5);
        assertEquals(960, noon[0], .5);
        assertEquals(Gunes.HORIZON - 470, noon[1], .5);
        assertEquals(1545, set[0], .5);
        assertEquals(0f, Gunes.sun(2, RISE, SET)[2], 0);   // gone at night
        assertEquals(.5f, Gunes.sun(SET + .5f, RISE, SET)[2], .01);
    }

    @Test public void glitterIsLongAndWideForALowSun() {
        float[] low = Gunes.glitter(Gunes.height(RISE + .05f, RISE, SET)), high = Gunes.glitter(Gunes.height((RISE + SET) / 2, RISE, SET));
        assertEquals(160, low[0], 3); assertEquals(270, low[1], 4);
        assertEquals(70, high[0], .01); assertEquals(140, high[1], .01);
        assertEquals(0f, Gunes.height(2, RISE, SET), 0);
    }

    @Test public void pinnedModesPickAMomentOfToday() {
        assertEquals(12.5f, Gunes.skyHour("live", 12.5f, RISE, SET), 0);
        assertEquals(RISE + .28f, Gunes.skyHour("dawn", 3, RISE, SET), .001);
        assertEquals(Gunes.DAY, Gunes.phase(Gunes.skyHour("day", 3, RISE, SET), RISE, SET)[0], 0);
        assertEquals(1f, Gunes.stars(Gunes.skyHour("night", 12, RISE, SET), RISE, SET), 0);
        float dusk = Gunes.skyHour("dusk", 3, RISE, SET);
        assertEquals(Gunes.DUSK, Gunes.phase(dusk, RISE, SET)[1], 0);
    }
}
