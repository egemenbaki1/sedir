package app.sedir.home;

/**
 * Lazer's pure maths (no Android types, so it is unit-tested): the colour variants, the beat swell with its eye-safety
 * rules, the sweep period, the closing-time hours and the beam geometry on the 1920×1080 canvas.
 *
 * Eye safety (WCAG 2.3.1): the beat is a soft cos³ swell, never a flash. It brightens the beams by at most 35 %,
 * fewer than three times a second (fast tracks pulse on half beats), never dips below the base light, and red
 * light never pulses at all. At closing time (red, dim) there is no pulse whatever plays.
 */
final class Huzme {
    private Huzme() { }

    static final float MAX_SWELL = .35f, MAX_PULSE_RATE = 2.8f;
    /** The player gives no tempo, so a playing track swells at a steady club tempo. */
    static final float NOMINAL_BPM = 122f;

    static final int GREEN = 0xFF2BFF88, CYAN = 0xFF19E3FF, RED = 0xFFFF3448, SKY_BLUE = 0xFF5AC8FF, NIGHT_LOCK = 0xFFFF4654;
    /** Background key variants: {left fan, right fan, lock}. The lock colour also lights the focus, the icons and the clock. */
    static final int[][] VARIANTS = {
            {GREEN, CYAN, GREEN},   // green · cyan (default)
            {RED, CYAN, CYAN},      // red · cyan
            {GREEN, GREEN, GREEN},  // pure green
            {CYAN, SKY_BLUE, CYAN}, // cyan
    };
    static final int[] NIGHT = {RED, RED, NIGHT_LOCK};

    /** The two laser heads, just outside the top of the frame. */
    static final float[][] HEADS = {{250, -4}, {1670, -4}};
    static final float NODE_Y = 712, NODE_R = 60, APP_GAP = 270, SPREAD = .55f;
    /** The date line: its top and the clear margin kept around its text. */
    static final float DATE_TOP = 446, DATE_BOTTOM = 494, DATE_PAD = 22;

    // ------------------------------------------------------------------ the beat

    /** Swells per second for a tempo: one per beat, halved (and halved again) until it is at most 2.8 a second. */
    static float pulsesPerSecond(float bpm) {
        if (!(bpm > 0)) return 0;
        float r = bpm / 60f;
        while (r > MAX_PULSE_RATE) r /= 2;
        return r;
    }

    /** The beams' brightness factor at time t: 1 when silent or at closing time, up to 1.35 on the beat. */
    static float swell(double t, float bpm, boolean playing, boolean night) {
        if (!playing || night) return 1f;
        float rate = pulsesPerSecond(bpm);
        if (rate <= 0) return 1f;
        double ph = (t * rate) % 1.0;
        double env = Math.pow(.5 + .5 * Math.cos(ph * Math.PI * 2), 3);
        return 1f + MAX_SWELL * (float) env;
    }

    /** The swell a beam of this colour takes: red never pulses. */
    static float gain(int color, float swell) { return isRed(color) ? 1f : swell; }

    /** A clearly red light (hue near red, red channel far above the others). */
    static boolean isRed(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return r > 120 && r > 1.6f * g && r > 1.6f * b;
    }

    /** One full sweep of the ambient fans in seconds: 22 s idle, four bars while playing, 40 s at closing time. */
    static float sweepPeriod(boolean playing, boolean night, float bpm) {
        if (night) return 40f;
        if (playing && bpm > 0) return 16 * 60f / bpm;
        return 22f;
    }

    /** Closing time follows Sedir's night hours (22:30 – 07:00). */
    static boolean isNight(int h, int m) {
        int t = h * 60 + m;
        return t >= NightReceiver.START_H * 60 + NightReceiver.START_M || t < NightReceiver.END_H * 60 + NightReceiver.END_M;
    }

    // ------------------------------------------------------------------ geometry

    /** Centre x of app i of n, the row centred on the screen. */
    static float appX(int i, int n) { return 960 + (i - (n - 1) / 2f) * APP_GAP; }

    /** Where a head's two lock beams touch a node's ring: ±31.5° either side of the line to the head, just outside it. */
    static void touchPoints(float hx, float hy, float nx, float ny, float r, float[] out) {
        double a = Math.atan2(hy - ny, hx - nx);
        for (int k = 0; k < 2; k++) {
            double b = a + (k == 0 ? -SPREAD : SPREAD);
            out[2 * k] = nx + (float) Math.cos(b) * (r + 1);
            out[2 * k + 1] = ny + (float) Math.sin(b) * (r + 1);
        }
    }

    /** The box around the date text (its width in canvas px) that beams pass behind. {left, top, right, bottom}. */
    static float[] dateBox(float textWidth) {
        float[] b = new float[4];
        dateBox(textWidth, b);
        return b;
    }

    static void dateBox(float textWidth, float[] b) {
        b[0] = 960 - textWidth / 2 - DATE_PAD;
        b[1] = DATE_TOP;
        b[2] = 960 + textWidth / 2 + DATE_PAD;
        b[3] = DATE_BOTTOM;
    }

    /** Liang–Barsky: the part [t0, t1] of the segment inside the box, if any. */
    static boolean gap(float x0, float y0, float x1, float y1, float l, float t, float r, float b, float[] out) {
        float dx = x1 - x0, dy = y1 - y0;
        float lo = 0, hi = 1;
        for (int i = 0; i < 4; i++) {   // no arrays: this runs in onDraw
            float p = i == 0 ? -dx : i == 1 ? dx : i == 2 ? -dy : dy;
            float q = i == 0 ? x0 - l : i == 1 ? r - x0 : i == 2 ? y0 - t : b - y0;
            if (p == 0) { if (q < 0) return false; continue; }
            float v = q / p;
            if (p < 0) { if (v > hi) return false; if (v > lo) lo = v; }
            else { if (v < lo) return false; if (v < hi) hi = v; }
        }
        if (hi - lo <= 0) return false;
        out[0] = lo;
        out[1] = hi;
        return true;
    }

    private static final float[] GAP = new float[2];

    /**
     * The pieces of a beam to draw so it passes behind the date: {t0, t1[, t2, t3]} along the beam (0 = head, 1 = end).
     * Returns how many numbers it wrote (2 or 4; 0 when the beam lies wholly behind the date). UI thread only.
     */
    static int pieces(float x0, float y0, float x1, float y1, float[] box, float[] out) {
        if (!gap(x0, y0, x1, y1, box[0], box[1], box[2], box[3], GAP)) { out[0] = 0; out[1] = 1; return 2; }
        int n = 0;
        if (GAP[0] > 0) { out[n++] = 0; out[n++] = GAP[0]; }
        if (GAP[1] < 1) { out[n++] = GAP[1]; out[n++] = 1; }
        return n;
    }

    /** Exponential follow: τ is the time constant, so after 3τ the value is 95 % of the way. */
    static float follow(float cur, float goal, float dtMs, float tauMs) {
        if (cur == goal) return goal;
        return cur + (goal - cur) * (1 - (float) Math.exp(-dtMs / tauMs));
    }
}
