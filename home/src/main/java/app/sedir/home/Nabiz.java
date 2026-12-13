package app.sedir.home;

import java.util.Locale;

/**
 * Depo's timing, pure maths (no Android): the red lamp's 4/4 pulse, the bar's step lights and the optional strobe
 * (once a bar, far under the 3 Hz photosensitive limit), the spotlight's discharge-lamp strike and slow fade,
 * the breaker lever's overshoot and the fog's breathing. The numbers follow the approved concept
 * (ajanlar/deneme-temalar/depo-konsept.html).
 */
final class Nabiz {
    private Nabiz() { }

    /** The media session doesn't tell the tempo: the lamp keeps a warehouse-techno 128 BPM. */
    static final int BPM = 128;
    static final double BEAT_MS = 60000.0 / BPM;
    /** Strobe flash length (ms) and its strength (opacity) when it is turned on. */
    static final int STROBE_MS = 50;
    static final float STROBE_ALPHA = .07f;
    /** Spotlight on (with its flicker) and off, the breaker lever, the work light, the fog cycle. */
    static final int STRIKE_MS = 220, DOUSE_MS = 320, LEVER_MS = 160, WORK_MS = 300, FOG_MS = 26000;
    /** Continuous motion runs at most at 30 fps. */
    static final int FRAME_MS = 33;

    static long beat(double ms) { return (long) Math.floor(ms / BEAT_MS); }

    /** How far into the current beat, 0..1. */
    static float frac(double ms) { double b = ms / BEAT_MS; return (float) (b - Math.floor(b)); }

    /** Which of the bar's four step lights is on. */
    static int step(double ms) { return (int) (beat(ms) % 4); }

    /** Hard on the beat, then an exponential fall (e^(−4.2 f)). */
    static float pulse(float f) { return (float) Math.exp(-4.2 * f); }

    /** The red lamp's strength for a beat fraction: a dim floor (.3) plus the hit. */
    static float lamp(float f) { return .3f + .7f * pulse(f); }

    /** A strobe flash: only in the first 50 ms of the bar's first beat. */
    static boolean strobe(double ms) { return step(ms) == 0 && frac(ms) * BEAT_MS < STROBE_MS; }

    /** Flashes per second: one per bar. */
    static double strobeHz() { return BPM / 60.0 / 4; }

    /** The spotlight striking: 0 → .75 → .25 → 1 over 220 ms, straight segments (a discharge lamp's flicker). */
    static float strike(double ms) {
        float t = (float) Math.max(0, Math.min(1, ms / STRIKE_MS));
        if (t < .2f) return .75f * t / .2f;
        if (t < .4f) return .75f - .5f * (t - .2f) / .2f;
        return .25f + .75f * (t - .4f) / .6f;
    }

    /** The spotlight going out from {@code from}: 320 ms, cubic-bezier(.2,.8,.2,1) (a warm lamp dies slowly). */
    static float douse(float from, double ms) {
        float t = (float) Math.max(0, Math.min(1, ms / DOUSE_MS));
        return from * (1 - bezier(.2f, .8f, .2f, 1f, t));
    }

    /** The breaker lever going up (0 → 1) with a small overshoot: 160 ms, cubic-bezier(.3,1.6,.5,1). */
    static float lever(double ms) {
        float t = (float) Math.max(0, Math.min(1, ms / LEVER_MS));
        return bezier(.3f, 1.6f, .5f, 1f, t);
    }

    /** The mix between the two fog layers in a lit cone: 0 → 1 → 0 every 26 s. */
    static float fog(double ms) { return (float) (.5 - .5 * Math.cos(2 * Math.PI * ms / FOG_MS)); }

    /** CSS cubic-bezier(x1, y1, x2, y2) at progress x (0..1). */
    static float bezier(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        float lo = 0, hi = 1, t = x;
        for (int i = 0; i < 40; i++) {   // the curve's x is monotonic: bisect for the parameter
            float cx = cubic(x1, x2, t);
            if (Math.abs(cx - x) < 1e-6f) break;
            if (cx < x) lo = t; else hi = t;
            t = (lo + hi) / 2;
        }
        return cubic(y1, y2, t);
    }

    private static float cubic(float a, float b, float t) {
        float u = 1 - t;
        return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t;
    }

    /**
     * An app's name in capitals: Turkish rules only when the name has Turkish letters ("Tüm uygulamalar" →
     * "TÜM UYGULAMALAR", "Kişisel" → "KİŞİSEL"), English otherwise so brands stay right ("YOUTUBE MUSIC", not "MUSİC").
     */
    static String caps(String label) {
        if (label == null) return "";
        boolean tr = false;
        for (int i = 0; i < label.length() && !tr; i++) tr = "çğıöşüÇĞİÖŞÜ".indexOf(label.charAt(i)) >= 0;
        return label.toUpperCase(tr ? Locale.forLanguageTag("tr-TR") : Locale.ENGLISH);
    }
}
