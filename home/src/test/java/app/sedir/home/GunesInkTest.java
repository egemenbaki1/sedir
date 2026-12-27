package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Şafak writes on its sky: whatever the hour, the clock's colour must stand out from the sky behind it. */
public class GunesInkTest {
    @Test public void clockReadsAtEveryHourOfTheDay() {
        for (float h = 0; h < 24; h += .25f) {
            int[] cols = Gunes.colours(h, 7.5f, 17f);
            int sky = Gunes.skyAt(cols, 500);
            int ink = Gunes.inkOn(sky) ? Gunes.INK : Gunes.CREAM;
            assertTrue("hour " + h, Gunes.contrast(ink, sky) >= 3.0);   // large text
        }
    }

    @Test public void creamByNightInkAtNoon() {
        assertFalse(Gunes.inkOn(Gunes.skyAt(Gunes.colours(1, 7.5f, 17f), 500)));
        assertTrue(Gunes.inkOn(Gunes.skyAt(Gunes.colours(12.5f, 7.5f, 17f), 500)));
    }

    @Test public void veilLiftsSmallTextToTheTargetAtEveryHour() {
        for (float h = 0; h < 24; h += .25f) {
            int sky = Gunes.skyAt(Gunes.colours(h, 7.5f, 17f), 250);
            boolean ink = Gunes.inkOn(sky);
            float a = Gunes.veil(sky, ink, 4.5);
            int behind = Gunes.mix(sky, ink ? Gunes.VEIL_LIGHT : Gunes.VEIL_SHADE, a);
            assertTrue("hour " + h, Gunes.contrast(ink ? Gunes.INK : Gunes.CREAM, behind) >= 4.5);
            assertTrue("hour " + h + " veil " + a, a <= .5f);   // a glow, never a card
        }
    }

    @Test public void noVeilOnAClearNight() {
        assertTrue(Gunes.veil(Gunes.skyAt(Gunes.colours(1, 7.5f, 17f), 250), false, 4.5) == 0f);
    }
}
