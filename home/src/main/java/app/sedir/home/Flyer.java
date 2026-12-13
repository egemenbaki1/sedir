package app.sedir.home;

/**
 * Flyer (the "flyer" skeleton): the home screen as a photocopied 90s night flyer pasted on a wall.
 */
final class Flyer {
    private Flyer() { }

    // ------------------------------------------------------------------ print pairs (the Background key)
    /** Indexes into a pair: paper, the lighter card paper, the shifted ink A, the main ink B, the info band and its text. */
    static final int PAPER = 0, PAPER2 = 1, A = 2, B = 3, BAND = 4, BAND_TEXT = 5;
    /** The black card pair, the one the night switches to. */
    static final int NIGHT = 2;
    static final int[][] PAIRS = {
            {0xFFEEE8DA, 0xFFF7F3EA, 0xFFFF4FA0, 0xFF16389E, 0xFF16389E, 0xFFF7F3EA},   // riso · pink / blue
            {0xFFF2D936, 0xFFF8E76A, 0xFFE8432A, 0xFF141414, 0xFF141414, 0xFFF2D936},   // photocopy · yellow / black
            {0xFF161616, 0xFF212121, 0xFF18E07A, 0xFFEFEBE0, 0xFF262626, 0xFFEFEBE0},   // black card · green / white
            {0xFFD9E6D3, 0xFFE8F0E3, 0xFFFF7A1A, 0xFF46209A, 0xFF46209A, 0xFFE8F0E3},   // stencil · violet / orange
    };

    static boolean screenBlend(int pair) { return pair == NIGHT; }

    static int[] pair(int p) { return PAIRS[p >= 0 && p < PAIRS.length ? p : 0]; }

    static int multiply(int a, int b) {
        int r = Math.round(((a >> 16) & 0xFF) * ((b >> 16) & 0xFF) / 255f);
        int g = Math.round(((a >> 8) & 0xFF) * ((b >> 8) & 0xFF) / 255f);
        int bl = Math.round((a & 0xFF) * (b & 0xFF) / 255f);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    static int screen(int a, int b) {
        int r = 255 - Math.round((255 - ((a >> 16) & 0xFF)) * (255 - ((b >> 16) & 0xFF)) / 255f);
        int g = 255 - Math.round((255 - ((a >> 8) & 0xFF)) * (255 - ((b >> 8) & 0xFF)) / 255f);
        int bl = 255 - Math.round((255 - (a & 0xFF)) * (255 - (b & 0xFF)) / 255f);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private static int blend(int pair, int a, int b) { return screenBlend(pair) ? screen(a, b) : multiply(a, b); }

    /** The third colour where the shifted ink A lies over the main ink B. */
    static int overlap(int p) { int[] k = pair(p); return blend(p, k[A], k[B]); }

    /** Ink A alone, printed on the paper. */
    static int aOnPaper(int p) { int[] k = pair(p); return blend(p, k[A], k[PAPER]); }

    private static double lum(int c) {
        double[] ch = {((c >> 16) & 0xFF) / 255.0, ((c >> 8) & 0xFF) / 255.0, (c & 0xFF) / 255.0};
        for (int i = 0; i < 3; i++) ch[i] = ch[i] <= .03928 ? ch[i] / 12.92 : Math.pow((ch[i] + .055) / 1.055, 2.4);
        return .2126 * ch[0] + .7152 * ch[1] + .0722 * ch[2];
    }

    /** WCAG contrast ratio of two opaque colours. */
    static double contrast(int a, int b) {
        double x = lum(a), y = lum(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }

    /**
     * The pair on screen. A light pair is too bright in a dark room: with the night switch on it becomes the black
     * card at night, following the screen's own night mode (22:30–07:00) when that is on, otherwise 23:00–06:00.
     */
    static int shownPair(int chosen, boolean autoNight, boolean nightMode, int minuteOfDay) {
        int p = chosen >= 0 && chosen < PAIRS.length ? chosen : 0;
        if (!autoNight || p == NIGHT) return p;
        boolean night = nightMode
                ? minuteOfDay >= NightReceiver.START_H * 60 + NightReceiver.START_M || minuteOfDay < NightReceiver.END_H * 60 + NightReceiver.END_M
                : minuteOfDay >= 23 * 60 || minuteOfDay < 6 * 60;
        return night ? NIGHT : p;
    }

    // ------------------------------------------------------------------ motion
    /** Off-focus misregistration of a room name (canvas px); the focused room settles into register. */
    static final float ROOM_DX = 6, ROOM_DY = -4;

    /** cubic-bezier(.2,.9,.25,1.15): fast, a hair past the register, then home. */
    static float settle(float t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        float lo = 0, hi = 1, u = t;
        for (int i = 0; i < 24; i++) {   // x(u) is monotonic: bisect for u with x(u) = t
            u = (lo + hi) / 2;
            if (bez(u, .2f, .25f) < t) lo = u; else hi = u;
        }
        return bez(u, .9f, 1.15f);
    }

    private static float bez(float u, float p1, float p2) {
        float v = 1 - u;
        return 3 * v * v * u * p1 + 3 * v * u * u * p2 + u * u * u;
    }

    /** The shifted ink's offset at focus progress t (0 = off, 1 = focused). */
    static float[] shift(float t, float dx, float dy) {
        float k = 1 - settle(t);
        return new float[]{dx * k, dy * k};
    }

    /** No real tempo comes with the media session: the four squares step at a calm 120 BPM while music plays. */
    static final int BPM = 120;

    static long beatMs(int bpm) { return 60_000L / bpm; }

    static int beat(long elapsedMs, int bpm) { return (int) ((elapsedMs / beatMs(bpm)) % 4); }

    // ------------------------------------------------------------------ words
    static final int TODAY = 0, TONIGHT = 1, AFTER_MIDNIGHT = 2;

    /** The line above the date: today (06–17), tonight (17–24), past midnight (00–06). */
    static int dayPart(int hour) { return hour < 6 ? AFTER_MIDNIGHT : hour < 17 ? TODAY : TONIGHT; }

    /** The taped note by the clock shows an alarm due within a day. */
    static boolean alarmSoon(long at, long now) { return at > now && at - now <= 24 * 3_600_000L; }

    /** The flyer's issue number: the day of the year. */
    static String issue(int dayOfYear) { return String.format(java.util.Locale.US, "%03d", dayOfYear); }
}
