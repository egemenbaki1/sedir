package app.sedir.home;

/**
 * Pikap's turntable, pure maths (no Android): the speed a track spins at, where the stylus sits in the groove and
 * the arm's angle for it, the strobe dots on the platter's edge, the beat lights, the nominal tempo, the cabin
 * lights and how the sleeves in the crate fan away from the focus. Measures follow the approved concept
 * (ajanlar/deneme-temalar/pikap-konsept.html); deck coordinates are the 524×600 deck's own.
 */
final class Plak {
    private Plak() { }

    /** The tonearm's pivot, the record's centre and the arm's length to the stylus, in deck coordinates. */
    static final float PIVOT_X = 462, PIVOT_Y = 96, CENTRE_X = 237, CENTRE_Y = 245, ARM = 368;
    /** The arm on its rest, beside the platter. */
    static final float REST_ANGLE = -5;
    /** The outer groove and the run-out, px from the centre (the arm reaches no closer than 98 px). */
    static final float OUTER = 186, INNER = 104;
    static final float RPM33 = 100f / 3f, RPM45 = 45f;

    /** A short track is a 7" single at 45; an album side, or a stream of unknown length, turns at 33⅓. */
    static float rpm(long durationMs) { return durationMs > 0 && durationMs <= 270_000L ? RPM45 : RPM33; }

    static float degPerSec(float rpm) { return rpm * 6f; }

    /** Milliseconds a turn takes (1800 at 33⅓). */
    static int revMs(float rpm) { return Math.round(60_000f / rpm); }

    /** The stylus's radius for how far the track has played (0..1): outer groove in, inner groove out. */
    static float groove(float progress) {
        float p = Math.max(0, Math.min(1, progress));
        return OUTER - (OUTER - INNER) * p;
    }

    /** The arm's angle (degrees, positive swings the stylus in over the record) that puts the stylus {@code r} px from the centre. */
    static float armAngle(float r) {
        double lo = 0, hi = 60;
        for (int i = 0; i < 40; i++) {
            double m = (lo + hi) / 2, a = Math.toRadians(m);
            double x = PIVOT_X - ARM * Math.sin(a), y = PIVOT_Y + ARM * Math.cos(a);
            if (Math.hypot(x - CENTRE_X, y - CENTRE_Y) > r) lo = m; else hi = m;
        }
        return (float) ((lo + hi) / 2);
    }

    /**
     * Where the strobe ring stands on frame {@code frame}, 0..spacing degrees. Like a mains-lit strobe: when a
     * frame turns the platter by a whole number of dot spacings the dots look frozen (54 dots, 33⅓, 30 or 15 fps);
     * at 45 they creep slowly.
     */
    static float strobePhase(float rpm, int fps, long frame, int dots) {
        double spacing = 360.0 / dots;
        double x = degPerSec(rpm) / fps / spacing * frame;
        double near = Math.rint(x);
        if (Math.abs(x - near) < 1e-6 * Math.max(1, frame)) return 0;
        return (float) ((x - Math.floor(x)) * spacing);
    }

    /** One beat light step in ms; very fast tempos count in half time so nothing flashes three times a second. */
    static float beatMs(float bpm) {
        float ms = 60_000f / Math.max(1, bpm);
        while (1000f / ms >= 3f) ms *= 2;
        return ms;
    }

    /** Which of the four beat lights is lit after {@code elapsedMs} of play (0 = the downbeat). */
    static int beat(long elapsedMs, float bpm) { return (int) ((long) (Math.max(0, elapsedMs) / beatMs(bpm)) % 4); }

    /**
     * The deck's nominal tempo for a track, in half-BPM steps: steady for the same track, house tempo at 33⅓
     * (116–126), a little faster for 45s (124–132). It is a deck reading, not an analysis of the audio.
     */
    static float bpm(String key, float rpm) {
        int h = Math.floorMod(key == null ? 0 : key.hashCode(), 1 << 16);
        return rpm >= RPM45 ? 124 + (h % 17) * .5f : 116 + (h % 21) * .5f;
    }

    /** "02:17", "1:02:03", or "--:--" when unknown. */
    static String mmss(long ms) {
        if (ms < 0) return "--:--";
        long s = ms / 1000;
        return s >= 3600 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(java.util.Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    /** The overview's bar heights (2..44 px) for a track, from a fixed seed: the same track draws the same strip. */
    static float[] waveform(long seed, int n) {
        float[] out = new float[n];
        long s = Math.floorMod(seed, 233280L);
        for (int i = 0; i < n; i++) {
            s = (s * 9301 + 49297) % 233280;
            double rnd = s / 233280.0;
            double env = .35 + .65 * Math.abs(Math.sin(i / 34.0) * .7 + Math.sin(i / 9.0) * .3);
            out[i] = (float) Math.max(2, env * (12 + rnd * 30));
        }
        return out;
    }

    /** The night cabin: "on", "off", or "auto" (22:00–07:00). */
    static boolean night(String mode, int hour) {
        if ("on".equals(mode)) return true;
        return "auto".equals(mode) && (hour >= 22 || hour < 7);
    }

    /**
     * A sleeve's pose {tilt degrees, lift 0..1, record out 0..1}: the focused one lifts out with its record, the
     * others lean away from it. With the focus on the pads the remembered sleeve sits upright and its record goes in.
     */
    static float[] sleeve(int index, int focus, boolean inCrate) {
        if (index == focus) return inCrate ? new float[]{0, 1, 1} : new float[]{0, 0, 0};
        return new float[]{index < focus ? -5 : 5, 0, 0};
    }

    /** The cabin lights: warm lamp, red booth, pale daylight. */
    static final int[] LAMPS = {0xFFFFB14A, 0xFFFF6246, 0xFFECD6B4};

    static int lamp(int i) { return i >= 0 && i < LAMPS.length ? LAMPS[i] : LAMPS[0]; }
}
