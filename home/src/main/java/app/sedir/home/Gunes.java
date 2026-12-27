package app.sedir.home;

/**
 * Şafak's sky clock, pure maths (no Android): today's sunrise and sunset for a place, the phase of the sky for an
 * hour (night, dawn, day, dusk and the blends between them), its colours, and where the sun sits on the
 * 1920×1080 canvas. The palettes and timings follow the approved concept (ajanlar/deneme-temalar/safak-konsept.html).
 */
final class Gunes {
    private Gunes() { }

    static final float HORIZON = 667f;   // the horizon, on the golden ratio of 1080

    static final int NIGHT = 0, DAWN = 1, DAY = 2, DUSK = 3;
    /** [phase][sky top, sky mid, horizon, sea top, sea bottom] as 0xRRGGBB. */
    static final int[][] PALETTE = {
            {0x060814, 0x0E1028, 0x281E3C, 0x0A0E1E, 0x020308},   // night
            {0x161234, 0x60345C, 0xFF9660, 0x28223C, 0x060814},   // dawn
            {0x285AA0, 0x6EA0D2, 0xF0DCC8, 0x285078, 0x0A1E3C},   // day
            {0x1E143C, 0x963C5A, 0xFF8250, 0x321E32, 0x080612},   // dusk
    };

    /** Sky modes the user can pin from the Background panel; "live" follows the real clock. */
    static final String[] MODES = {"live", "dawn", "day", "dusk", "night"};

    /**
     * Sunrise and sunset in local hours (e.g. 7.97 = 07:58) for the day of the year, from the NOAA approximation.
     * {@code tzHours} is the local offset from UTC (with daylight saving). Polar day / night returns
     * {6, 18}-like fallbacks so the sky still has a day.
     */
    static double[] riseSet(int dayOfYear, double lat, double lon, double tzHours) {
        double g = 2 * Math.PI / 365.0 * (dayOfYear - 1);
        double eq = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g)
                - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g));
        double decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) - 0.006758 * Math.cos(2 * g)
                + 0.000907 * Math.sin(2 * g) - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g);
        double la = Math.toRadians(lat);
        double cosH = Math.cos(Math.toRadians(90.833)) / (Math.cos(la) * Math.cos(decl)) - Math.tan(la) * Math.tan(decl);
        double noon = (720 - 4 * lon - eq) / 60.0 + tzHours;
        if (cosH >= 1) return new double[]{noon - 3, noon + 3};    // polar night: a short twilight day
        if (cosH <= -1) return new double[]{noon - 9, noon + 9};   // midnight sun
        double ha = Math.toDegrees(Math.acos(cosH));
        double rise = (720 - 4 * (lon + ha) - eq) / 60.0 + tzHours;
        double set = (720 - 4 * (lon - ha) - eq) / 60.0 + tzHours;
        return new double[]{wrap(rise), wrap(set)};
    }

    private static double wrap(double h) { return ((h % 24) + 24) % 24; }

    /** A place when the TV doesn't know where it is: Ankara for UTC+3 (Türkiye), else the time zone's meridian at 45°N. */
    static double[] fallbackPlace(double tzHours) {
        if (Math.abs(tzHours - 3) < .01) return new double[]{39.93, 32.85};
        return new double[]{45, tzHours * 15};
    }

    /** The hour the sky shows for a mode: the real hour when live, otherwise a fixed moment of today's light. */
    static float skyHour(String mode, float now, float rise, float set) {
        if (mode == null) return now;
        switch (mode) {
            case "dawn": return rise + .28f;
            case "day": return (rise + set) / 2f;
            case "dusk": return set - .3f;
            case "night": return Math.min(23.5f, set + 4.6f);
            default: return now;
        }
    }

    /** {from phase, to phase, blend 0..1} for an hour, as in the concept's phase(). */
    static float[] phase(float h, float rise, float set) {
        if (h < rise - 1.2f || h > set + 1.5f) return new float[]{NIGHT, NIGHT, 0};
        if (h < rise + 1) return h < rise ? new float[]{NIGHT, DAWN, (h - (rise - 1.2f)) / 1.2f} : new float[]{DAWN, DAY, h - rise};
        if (h < set - 1) return new float[]{DAY, DAY, 0};
        return h < set ? new float[]{DAY, DUSK, h - (set - 1)} : new float[]{DUSK, NIGHT, (h - set) / 1.5f};
    }

    /** The five sky / sea colours (opaque ARGB) for an hour. */
    static int[] colours(float h, float rise, float set) {
        float[] p = phase(h, rise, set);
        int[] a = PALETTE[(int) p[0]], b = PALETTE[(int) p[1]];
        float t = Math.max(0, Math.min(1, p[2]));
        int[] out = new int[5];
        for (int i = 0; i < 5; i++) out[i] = mix(a[i], b[i], t);
        return out;
    }

    /** Ink for words written on a bright daytime sky, where the night's cream would vanish. */
    static final int INK = 0xFF1A2030, CREAM = 0xFFF7F1E8;

    /** The sky's colour at canvas height {@code y}, from the colours of {@link #colours} (stops 0, .62 and 1 of the horizon). */
    static int skyAt(int[] cols, float y) {
        float t = Math.max(0, Math.min(1, y / HORIZON));
        return t < .62f ? mix(cols[0], cols[1], t / .62f) : mix(cols[1], cols[2], (t - .62f) / .38f);
    }

    /** WCAG contrast ratio of two opaque colours. */
    static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + .05) / (Math.min(la, lb) + .05);
    }

    private static double luminance(int c) {
        double r = lin((c >> 16 & 255) / 255.0), g = lin((c >> 8 & 255) / 255.0), b = lin((c & 255) / 255.0);
        return .2126 * r + .7152 * g + .0722 * b;
    }

    private static double lin(double v) { return v <= .03928 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4); }

    /** Light behind ink, shade behind cream. */
    static final int VEIL_LIGHT = 0xFFFFF8EE, VEIL_SHADE = 0xFF0E1428;

    /**
     * The least veil (0 to .6) that lifts small text to {@code target}:1 on this sky: a soft light behind ink, a
     * soft shade behind cream. 0 when the sky alone is enough.
     */
    static float veil(int sky, boolean ink, double target) {
        int text = ink ? INK : CREAM, toward = ink ? VEIL_LIGHT : VEIL_SHADE;
        for (int i = 0; i <= 12; i++) {
            float a = i * .05f;
            if (contrast(text, mix(sky, toward, a)) >= target) return a;
        }
        return .6f;
    }

    /** Cream by night, ink by day: whichever stands out more from the sky behind. */
    static boolean inkOn(int sky) { return contrast(INK, sky) > contrast(CREAM, sky); }

    static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** How far through the day the sun is, 0 at sunrise, 1 at sunset (clamped). */
    static float dayFraction(float h, float rise, float set) {
        return Math.max(0, Math.min(1, (h - rise) / Math.max(.1f, set - rise)));
    }

    /**
     * The sun on the canvas: {centre x, centre y, opacity}. It rises in the east (left), is highest at noon and
     * sets in the west; at the horizon it sits half in the sea. Below the horizon it waits at the centre and fades out within an hour.
     */
    static float[] sun(float h, float rise, float set) {
        float d = dayFraction(h, rise, set);
        boolean below = h < rise || h > set;
        float up = (float) Math.sin(Math.PI * d);
        float y = below ? 700 : HORIZON - up * 470;
        float x = below ? 960 : 375 + d * 1170;
        float a = below ? (h < rise ? Math.max(0, 1 - (rise - h)) : Math.max(0, 1 - (h - set))) : 1;
        return new float[]{x, y, a};
    }

    /** The sun's height over the horizon, 0..1 (0 while it is below). */
    static float height(float h, float rise, float set) {
        if (h < rise || h > set) return 0;
        return (float) Math.sin(Math.PI * dayFraction(h, rise, set));
    }

    /**
     * The sun's glitter on the sea in "sun" mode: {bottom half-width, length} in px. A low sun throws a long, wide
     * path (160, 270); a high sun a short, narrow one (70, 140).
     */
    static float[] glitter(float height) {
        float k = 1 - Math.max(0, Math.min(1, height));
        return new float[]{70 + k * 90, 140 + k * 130};
    }

    /** Stars' opacity: full at night, fading through dawn and dusk. */
    static float stars(float h, float rise, float set) {
        float[] p = phase(h, rise, set);
        float t = Math.max(0, Math.min(1, p[2]));
        if (p[0] == NIGHT && p[1] == NIGHT) return 1;
        if (p[0] == NIGHT) return 1 - t;
        if (p[1] == NIGHT) return t;
        return 0;
    }

    /** How warm the horizon glows (0..1): strongest at dawn and dusk, quiet at noon, faint at night. */
    static float warmth(float h, float rise, float set) {
        float[] p = phase(h, rise, set);
        float[] w = {.25f, 1f, .45f, 1f};
        float t = Math.max(0, Math.min(1, p[2]));
        return w[(int) p[0]] + (w[(int) p[1]] - w[(int) p[0]]) * t;
    }

    /** "07:58" for 7.97 h. */
    static String hhmm(double h) {
        int m = (int) Math.round(wrap(h) * 60) % (24 * 60);
        return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60);
    }
}
