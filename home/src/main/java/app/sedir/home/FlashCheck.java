package app.sedir.home;

/**
 * Flash count for a video, after WCAG 2.3.1 ("Three Flashes or Below Threshold"), pure maths: no Android.
 *
 * A flash is a pair of opposing changes in relative luminance of {@link #STEP} (10 %) or more, where the darker
 * image is below {@link #DARK} (0.80). Content with more than three flashes in any one second can bring on a seizure
 * in people with photosensitive epilepsy, and it is uncomfortable for many with migraine or light sensitivity.
 *
 * Fed frame by frame ({@link #feed}), it follows each point of a {@link #SX} × {@link #SY} grid (a point is a patch of
 * the screen, read at several samples that each keep their own state). A point changes when at least half its samples
 * change together, within {@link #SYNC}: a strobe or a checkerboard finer than the patch (half its squares rising,
 * half falling, which an average would hide) turns them all at once, while a thin strand crossing the patch touches a
 * few samples and a moving texture (sparks, particles) turns single pixels at scattered moments, which is motion, not
 * a flash. The screen is read through overlapping windows on a {@link #FINE} × FINE grid, one starting at every cell,
 * in two sizes; a window changes when enough of its points have changed since its last change, within {@link #SPREAD}
 * seconds of each other: a third of the screen each way (about WCAG's 10° field on a TV) when a quarter of it changes,
 * as WCAG counts the combined flashing area (a strobing mesh, stripes or dots spread over the screen); and a sixth
 * each way when half of it changes, so one solid flash of that size is caught wherever the grid lines fall (it fills
 * at least 56 % of some window). A change the same way as the window's last one is that change going on (a wipe), not
 * a new one. Not counted: red flashes (only luminance is read), and a pattern finer than a patch that flashes over
 * less than half of each patch (sparse single pixels blinking together).
 */
final class FlashCheck {
    static final float STEP = .10f, DARK = .80f, SPREAD = .1f;
    /** A point's samples count together when they change within this: the same frame or the one before, at 24 fps and up. */
    static final float SYNC = .045f;
    /** More than this many flashes in any one second fails. */
    static final int MAX_FLASHES = 3;
    static final int FINE = 12, SX = 96, SY = 48;
    private static final float EPS = 1e-4f;   // 0.3f to 0.4f is a 10 % step, though float subtraction gives 0.0999…
    private static final int CW = SX / FINE, CH = SY / FINE;
    /** Window sizes in grid cells, and the share of a window's points that makes it change. */
    private static final int[] SIZE = {2, 4};
    private static final float[] SHARE = {.5f, .25f};
    /** Each window: first point column, first point row, size in cells, points needed. */
    private static final int[][] WINDOWS;
    static {
        java.util.List<int[]> w = new java.util.ArrayList<>();
        for (int k = 0; k < SIZE.length; k++) {
            int n = SIZE[k];
            for (int wy = 0; wy + n <= FINE; wy++) for (int wx = 0; wx + n <= FINE; wx++)
                w.add(new int[]{wx * CW, wy * CH, n, (int) Math.ceil(SHARE[k] * n * CW * n * CH)});
        }
        WINDOWS = w.toArray(new int[0][]);
    }

    private static final float[] LUM = new float[256];
    static {
        for (int y = 0; y < 256; y++) {
            float v = Math.max(0f, Math.min(1f, (y - 16) / 219f));
            LUM[y] = v <= .04045f ? v / 12.92f : (float) Math.pow((v + .055) / 1.055, 2.4);
        }
    }

    /** Relative luminance (0..1) of a video luma byte (limited range 16..235), from a table. */
    static float luminance(int y) { return LUM[y & 255]; }

    /** Samples per point (a grid of k × k inside its patch). */
    final int k2;
    // each sample: before its first change the lowest and highest so far, then the extreme of the current run
    private final float[] lo, hi, run, sampleAt;
    private final byte[] sampleDir;
    // each point: when at least half its samples last changed together, and which way most went
    private final float[] changedAt = new float[SX * SY];
    private final byte[] dir = new byte[SX * SY];
    private final float[] lastEvent = new float[WINDOWS.length];
    private final byte[] lastSign = new byte[WINDOWS.length];   // which way the window's last change went
    private final float[][] events = new float[WINDOWS.length][];
    private final int[] eventCount = new int[WINDOWS.length];
    private boolean started;
    private int frames;

    /** {@code k} × {@code k} samples per point. */
    FlashCheck(int k) {
        k2 = k * k;
        int n = SX * SY * k2;
        lo = new float[n]; hi = new float[n]; run = new float[n]; sampleAt = new float[n]; sampleDir = new byte[n];
        java.util.Arrays.fill(sampleAt, Float.NEGATIVE_INFINITY);
        java.util.Arrays.fill(changedAt, Float.NEGATIVE_INFINITY);
        java.util.Arrays.fill(lastEvent, Float.NEGATIVE_INFINITY);
        for (int w = 0; w < events.length; w++) events[w] = new float[16];
    }

    int frames() { return frames; }

    /** One frame at time {@code t} (seconds, rising): {@code lum[(y * SX + x) * k2 + sample]}, relative luminance. */
    void feed(float t, float[] lum) {
        frames++;
        if (!started) {
            started = true;
            for (int i = 0; i < lum.length; i++) { lo[i] = hi[i] = run[i] = lum[i]; }
            return;
        }
        // each point: its samples' states, then whether half of them turned together (one pass over the memory)
        int half = (k2 + 1) / 2;
        for (int p = 0, i = 0; p < changedAt.length; p++) {
            float since = Math.max(changedAt[p], t - SYNC);
            int n = 0, net = 0;
            for (int e = i + k2; i < e; i++) {
                float v = lum[i];
                int d = sampleDir[i];
                if (d == 0) {
                    float l = Math.min(lo[i], v), h = Math.max(hi[i], v);
                    lo[i] = l;
                    hi[i] = h;
                    if (v - l >= STEP - EPS && l < DARK) { sampleDir[i] = 1; run[i] = v; sampleAt[i] = t; }
                    else if (h - v >= STEP - EPS && v < DARK) { sampleDir[i] = -1; run[i] = v; sampleAt[i] = t; }
                } else if (d > 0) {
                    float r = run[i];
                    if (v > r) run[i] = v;   // still rising: the peak moves
                    else if (r - v >= STEP - EPS && v < DARK) { sampleDir[i] = -1; run[i] = v; sampleAt[i] = t; }
                } else {
                    float r = run[i];
                    if (v < r) run[i] = v;
                    else if (v - r >= STEP - EPS && r < DARK) { sampleDir[i] = 1; run[i] = v; sampleAt[i] = t; }
                }
                if (sampleAt[i] > since) { n++; net += sampleDir[i]; }
            }
            if (n >= half) { changedAt[p] = t; dir[p] = (byte) Integer.signum(net); }
        }
        for (int w = 0; w < WINDOWS.length; w++) {
            int[] win = WINDOWS[w];
            int n = 0, net = 0;
            float since = Math.max(lastEvent[w], t - SPREAD);
            for (int y = win[1], y1 = y + win[2] * CH; y < y1; y++)
                for (int x = win[0], x1 = x + win[2] * CW, i = y * SX + x; x < x1; x++, i++)
                    if (changedAt[i] > since) { n++; net += dir[i]; }
            if (n < win[3]) continue;
            lastEvent[w] = t;
            // a change the same way as the last one is that change going on (a wipe crossing the window over a few
            // frames), not a new one; half rising and half falling (net 0, a pattern swapping) is always new
            byte sign = (byte) Integer.signum(net * 4 / n);
            if (sign != 0 && sign == lastSign[w]) continue;
            lastSign[w] = sign;
            if (eventCount[w] == events[w].length) events[w] = java.util.Arrays.copyOf(events[w], eventCount[w] * 2);
            events[w][eventCount[w]++] = t;
        }
    }

    /** The most changes (half-flashes) one window made in any one-second window so far. */
    int worstChanges() {
        int worst = 0;
        for (int w = 0; w < events.length; w++) {
            float[] at = events[w];
            int n = eventCount[w];
            for (int i = 0, j = 0; i < n; i++) {   // the most changes in [at[i], at[i] + 1 s)
                if (j < i) j = i;
                while (j < n && at[j] - at[i] < 1f - 1e-3f) j++;   // half-open: a change one second on is the next window's
                worst = Math.max(worst, j - i);
            }
        }
        return worst;
    }

    /** Flashes (pairs of changes) for that many changes. */
    static float flashes(int changes) { return changes / 2f; }

    /** True when the video flashes more than three times in some second. */
    static boolean fails(int changes) { return flashes(changes) > MAX_FLASHES; }
}
