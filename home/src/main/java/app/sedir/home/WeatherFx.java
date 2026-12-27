package app.sedir.home;

/**
 * "Canlı hava": the weather outside drawn on the home screen through the theme's particle layer. Rain falls as thin
 * streaks, snow as soft flakes, fog as a few slow haze spots. It only fills a theme that has no particles of its own,
 * it never flashes (a thunderstorm is rain, no lightning: light sensitivity), and like every particle it follows the
 * motion budget: "Still screen" turns it off, "Reduced effects" halves it, and the idle pause stops it.
 */
final class WeatherFx {
    static final String PREF = "weather_fx";
    /** Debug builds only: a WMO code that replaces the real weather, for tests on the emulator. */
    static final String TEST_CODE = "weather_fx_test";

    private WeatherFx() { }

    /** The particles for a WMO weather code, or null for clear, cloudy and unknown skies. */
    static ThemePack.Particles forCode(int c) {
        ThemePack.Particles p = new ThemePack.Particles();
        if (c >= 51 && c <= 57) rain(p, 16, 5.5f, 2f, 3.2f);                                // drizzle
        else if (c == 65 || c == 67 || c == 82 || (c >= 95 && c <= 99)) rain(p, 36, 9f, 2.6f, 4.6f);     // heavy rain, storm
        else if ((c >= 61 && c <= 67) || (c >= 80 && c <= 82)) rain(p, 26, 7.5f, 2.4f, 4f); // rain, showers
        else if ((c >= 71 && c <= 77) || c == 85 || c == 86) {
            p.kind = "snow";
            p.count = c == 75 || c == 86 ? 34 : 24;
            p.sizeMin = 1.8f; p.sizeMax = 4.6f; p.speed = .42f; p.angle = 90f; p.drift = .45f;
            p.color = p.color2 = 0xF2FFFFFF;
        } else if (c == 45 || c == 48) {
            p.kind = "bokeh";
            p.count = 7;
            p.sizeMin = 16f; p.sizeMax = 24f; p.speed = .06f; p.angle = 0f; p.drift = .12f;
            p.color = p.color2 = 0x66E8EEF2;
        } else return null;
        return p;
    }

    private static void rain(ThemePack.Particles p, int n, float speed, float min, float max) {
        p.kind = "rain";
        p.count = n;
        p.sizeMin = min; p.sizeMax = max; p.speed = speed; p.angle = 100f; p.drift = .03f;
        p.color = p.color2 = 0xFFCFE0EE;
    }

    /** Whether weather may fill this theme: only when the theme has no particles of its own. */
    static boolean fits(ThemePack pack) {
        return pack != null && (pack.particles == null || pack.particles.count <= 0);
    }
}
