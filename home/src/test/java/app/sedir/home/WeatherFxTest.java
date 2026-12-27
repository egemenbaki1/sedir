package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WeatherFxTest {
    @Test public void clearAndCloudySkiesDrawNothing() {
        for (int c : new int[] {-1, 0, 1, 2, 3, 4, 44, 49, 58, 60, 68, 70, 78, 79, 83, 84, 87, 94}) assertNull("code " + c, WeatherFx.forCode(c));
    }

    @Test public void rainDrizzleAndStormsFallAsRain() {
        for (int c : new int[] {51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99}) {
            ThemePack.Particles p = WeatherFx.forCode(c);
            assertNotNull("code " + c, p);
            assertEquals("code " + c, "rain", p.kind);
            assertTrue("falls downward", p.angle > 45f && p.angle < 135f);
        }
        assertTrue("drizzle is lighter than rain", WeatherFx.forCode(51).count < WeatherFx.forCode(61).count);
        assertTrue("heavy rain is heavier", WeatherFx.forCode(61).count < WeatherFx.forCode(65).count);
        assertNull("not a WMO code", WeatherFx.forCode(120));
    }

    @Test public void oldWeatherIsForgotten() {
        Weather.code = 63;
        Weather.codeAt = 1_000_000L;
        assertEquals(63, Weather.freshCode(1_000_000L + 3600_000L));
        assertEquals("rain must not fall all day after the network went down", -1, Weather.freshCode(1_000_000L + 2 * 3600_000L));
        assertEquals("a clock that went back", -1, Weather.freshCode(1_000L));
        Weather.reset();
        assertEquals("a new place forgets the old weather", -1, Weather.freshCode(1_000_000L));
    }

    @Test public void snowAndFog() {
        for (int c : new int[] {71, 73, 75, 77, 85, 86}) assertEquals("code " + c, "snow", WeatherFx.forCode(c).kind);
        assertEquals("bokeh", WeatherFx.forCode(45).kind);
        assertEquals("bokeh", WeatherFx.forCode(48).kind);
    }

    @Test public void everySpecStaysInsideTheThemeLimits() {
        for (int c = 0; c <= 99; c++) {
            ThemePack.Particles p = WeatherFx.forCode(c);
            if (p == null) continue;
            assertTrue(p.count > 0 && p.count <= ThemePack.MAX_PARTICLES);
            assertTrue(p.sizeMin > 0 && p.sizeMin <= p.sizeMax);
            assertEquals("one colour, no fade to transparent", p.color, p.color2);
            assertEquals(MotionBudget.effectiveParticleCount(p.count, MotionBudget.Mode.OFF), 0);
        }
    }

    @Test public void onlyThemesWithoutParticlesGetWeather() {
        assertFalse(WeatherFx.fits(null));
        ThemePack bare = new ThemePack();
        assertTrue(WeatherFx.fits(bare));
        bare.particles = new ThemePack.Particles();
        assertTrue("a zero count is no particles", WeatherFx.fits(bare));
        bare.particles.count = 12;
        assertFalse(WeatherFx.fits(bare));
    }
}
