package app.sedir.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Caz Kulübü: a midnight jazz club, drawn in code. A velvet curtain carries the music state (closed with a
 * gap = interval, open = on stage), one follow spot finds the stage, smoke drifts while a quartet plays.
 * The clock hangs on the brick wall as a walnut-framed programme poster; apps are brass bell mouths
 * (I.–V. SET with a handwritten note); the dock is an ivory piano keyboard with no black key between groups.
 *
 * <p>Cost on a weak GPU: every texture (brick wall and instruments, curtain, valance, beam, sign, poster,
 * bells, glow) is drawn once into a bitmap; a frame is a handful of drawBitmap calls plus a few short
 * paths. The curtain is kept at half resolution and stretched with filtering; while it moves, smoke and the
 * spot's breathing wait. Continuous motion runs only while music plays (the candles flicker at 3 Hz in their
 * own small views) and stops entirely in the background. Reduced effects: the curtain cross-fades in 400 ms.
 */
final class Caz {
    private Caz() { }

    static final int SALON = 0xFF0B0708, KREM = 0xFFF1E6CF, MUREKKEP = 0xFF1A120D, KEY_INK = 0xFF100A07,
            B0 = 0xFF3B2A14, B1 = 0xFF6E5226, B2 = 0xFFB88A40, B3 = 0xFFE7C47C, B4 = 0xFFFFF0C8;

    /** Curtain variants (Background key): velvet shadow, middle, fold crest, then the poster's block and ink. */
    static final int[][] VARIANTS = {
            {0xFF1C060B, 0xFF4E1420, 0xFF86303D, 0xFF1E4C8C, 0xFFF1E6CF},   // bordo kadife + kapak mavisi
            {0xFF060A18, 0xFF18284C, 0xFF33508A, 0xFFD29A2A, 0xFF1A120D},   // gece mavisi + hardal
            {0xFF03130D, 0xFF0F3D2C, 0xFF246B55, 0xFFC2432C, 0xFFF6EAD2}};  // zümrüt + domates

    static int variant(int v) { return ((v % VARIANTS.length) + VARIANTS.length) % VARIANTS.length; }

    static int nextVariant(int v) { return variant(v + 1); }

    static String variantName(int v) {
        switch (variant(v)) {
            case 1: return L.t("Gece mavisi", "Night blue");
            case 2: return L.t("Zümrüt", "Emerald");
            default: return L.t("Bordo kadife", "Burgundy velvet");
        }
    }

    // ------------------------------------------------------------------ timing (the card's table)
    static final int OPEN_MS = 1600, CLOSE_MS = 1400, CROSS_MS = 400, SIGN_UP_MS = 700, SIGN_DOWN_MS = 1000,
            TEXT_DELAY_MS = 700, TEXT_MS = 800, BEAM_MS = 1200, BREATH_MS = 7000, DIM_MS = 1400,
            FOCUS_MS = 220, HALO_MS = 300, GLINT_MS = 700, KEY_MS = 160, BUMP_MS = 240, FRAME_MS = 33,
            CLOSE_GRACE_MS = 3000, CANDLE_MS = 3100;
    static final float L_CLOSED = .905f, R_CLOSED = .955f, OPENED = .235f;
    private static final long[] SMOKE_MS = {46_000, 58_000, 64_000};
    private static final long[] SMOKE_DELAY = {12_000, 30_000, 0};
    private static final float[][] SMOKE_BOX = {{240, 60, 1100, 420}, {820, 180, 1000, 380}, {-200, 300, 1300, 360}};

    /** CSS cubic-bezier(x1,y1,x2,y2) at progress x (0..1), solved by bisection: monotonic and allocation free. */
    static float bezier(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        float lo = 0, hi = 1, t = x;
        for (int i = 0; i < 22; i++) {
            t = (lo + hi) * .5f;
            if (bz(x1, x2, t) < x) lo = t; else hi = t;
        }
        return bz(y1, y2, t);
    }

    private static float bz(float a, float b, float t) { float u = 1 - t; return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t; }

    static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    /** Horizontal scale of a curtain half: 0 = closed (a gap stays in the middle), 1 = drawn to the wings. */
    static float curtainScale(boolean left, float open) {
        float closed = left ? L_CLOSED : R_CLOSED;
        return closed + (OPENED - closed) * clamp01(open);
    }

    /** The quartet's beat: 96 BPM, the last set after midnight 72. */
    static int beatMs(boolean late) { return Math.round(60000f / (late ? 72 : 96)); }

    /** Amplitude of a plucked bass string, in px: 5 (3 in the last set) on the beat, ×0.9 every 33 ms frame. */
    static float stringAmp(long sinceHitMs, boolean late) {
        if (sinceHitMs < 0) return 0;
        return (late ? 3f : 5f) * (float) Math.pow(.9, sinceHitMs / 33.333);
    }

    /** Which string the n-th beat plucks: a fixed, uneven walk over the four strings. */
    static int stringOf(long beat) { return (int) ((beat * 3 + 1 + (beat / 4)) & 3); }

    /** Spot breathing: opacity 1 → 0.86 → 1 over 7 s, ease-in-out. */
    static float breathe(long ms) { return 1f - .14f * (float) (.5 - .5 * Math.cos(2 * Math.PI * (ms % BREATH_MS) / BREATH_MS)); }

    /** Smoke offset in px (−60 … +70), alternating ease-in-out over the given period. */
    static float drift(long ms, long periodMs) {
        long cyc = ms % (2 * periodMs);
        float ph = cyc / (float) periodMs;
        float tri = ph <= 1 ? ph : 2 - ph;
        return -60f + 130f * (float) (.5 - .5 * Math.cos(Math.PI * tri));
    }

    /** Candle flicker, 9 steps over 3.1 s through the keyframes .9 / .78 / .95 / .84. */
    static float candleAlpha(long ms) {
        int step = (int) ((ms % CANDLE_MS) * 9 / CANDLE_MS);
        float p = step / 9f;
        if (p < .30f) return .9f + (.78f - .9f) * (p / .30f);
        if (p < .55f) return .78f + (.95f - .78f) * ((p - .30f) / .25f);
        if (p < .80f) return .95f + (.84f - .95f) * ((p - .55f) / .25f);
        return .84f + (.9f - .84f) * ((p - .80f) / .20f);
    }

    /** After midnight (until 05:00) the club plays its last set: lights down, a slower tempo. */
    static boolean isLate(int hour) { return hour >= 0 && hour < 5; }

    /** From 18:00 the date reads "... gecesi"; before 05:00 it is still the previous evening. */
    static boolean isNight(int hour) { return hour >= 18 || hour < 5; }

    /** Which set is on: evening 1st, late evening 2nd, after midnight the last one, by day a matinee. */
    static String setLabel(int hour) {
        if (hour >= 18 && hour < 21) return L.t("1. set", "1st set");
        if (hour >= 21) return L.t("2. set", "2nd set");
        if (isLate(hour)) return L.t("son set", "last set");
        return L.t("matine", "matinee");
    }

    static String dateLine(String dayName, int day, String month, boolean night) {
        return dayName + (night ? L.t(" gecesi", " night") : "") + " · " + day + " " + month;
    }

    static String roman(int n) {
        String[] r = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 1 && n <= r.length ? r[n - 1] : String.valueOf(n);
    }

    static String setNumber(int index) { return roman(index + 1) + L.t(". SET", ". SET"); }

    static String fmt(long ms) {
        long s = Math.max(0, ms) / 1000;
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    static float progress(long posMs, long durMs) { return durMs <= 0 ? 0 : clamp01(posMs / (float) durMs); }

    /** The handwritten note under a focused set. */
    static String noteFor(String pkg) {
        if (pkg == null) return L.t("bütün repertuvar", "the whole repertoire");
        switch (pkg) {
            case "com.google.android.youtube.tv": return L.t("uzun doğaçlama", "a long improvisation");
            case "com.google.android.youtube.tvmusic": return L.t("istek parçalar", "requests");
            case "com.android.vending": return L.t("yeni isimler", "new names");
            default: return CastLink.PKG.equals(pkg) ? L.t("film gecesi", "film night") : L.t("bu gecenin seti", "tonight's set");
        }
    }

    // ------------------------------------------------------------------ fonts and glyphs
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    static Typeface font(Context c, String name, int weight) {
        String key = name + "@" + weight;
        Typeface t = FONTS.get(key);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf")
                    .setFontVariationSettings("'wght' " + weight).build();
        } catch (Exception e) { t = null; }
        if (t == null) t = Typeface.SERIF;
        FONTS.put(key, t);
        return t;
    }

    private static final Map<String, Ufuk.Glyph> KEY_GLYPHS = new HashMap<>(), APP_GLYPHS = new HashMap<>();

    /** The dock's line icons, in the concept's 30-unit grid: the Background key is a candle flame, Theme a brush. */
    static synchronized Ufuk.Glyph keyGlyph(String id) {
        if (KEY_GLYPHS.isEmpty()) {
            KEY_GLYPHS.put("dim", new Ufuk.Glyph().circle(15, 15, 5).d("M15 3v3M15 24v3M3 15h3M24 15h3M6.5 6.5l2 2M21.5 21.5l2 2M6.5 23.5l2-2M21.5 8.5l2-2"));
            KEY_GLYPHS.put("sleep", new Ufuk.Glyph().d("M24 18A10 10 0 1 1 12 6a8 8 0 0 0 12 12z"));
            KEY_GLYPHS.put("alarm", new Ufuk.Glyph().circle(15, 16, 10).d("M15 11v5l3 3M5 6l4-3M25 6l-4-3"));
            KEY_GLYPHS.put("today", new Ufuk.Glyph().rrect(4, 6, 22, 20, 2).d("M4 12h22M10 3v5M20 3v5"));
            KEY_GLYPHS.put("menu", new Ufuk.Glyph().d("M3 5h18M3 12h18M3 19h18"));
            KEY_GLYPHS.put("music", new Ufuk.Glyph().d("M11 22V7l13-3v15").circle(8, 22, 3).circle(21, 19, 3));
            KEY_GLYPHS.put("clean", new Ufuk.Glyph().d("M19 4a6 6 0 0 0-5 8L5 21a2.5 2.5 0 0 0 4 4l9-9a6 6 0 0 0 8-5l-4 1-3-3z"));
            KEY_GLYPHS.put("wall", new Ufuk.Glyph().d("M15 4c-2 3-8 6-8 12a8 8 0 0 0 16 0c0-6-6-9-8-12zM15 26v-9"));
            KEY_GLYPHS.put("theme", new Ufuk.Glyph().d("M9 23c6-1 13-7 13-16M9 23c-4 0-5-4-3-6l11-11").circle(22, 7, 3));
            KEY_GLYPHS.put("settings", new Ufuk.Glyph().d("M7 4v8M7 18v8M15 4v4M15 14v12M23 4v12M23 22v4").circle(7, 15, 3).circle(15, 11, 3).circle(23, 19, 3));
        }
        return KEY_GLYPHS.get(id);
    }

    /** App icons on the bell's mute disc, 42-unit grid; null = the app's own icon, cut to the disc. */
    static synchronized Ufuk.Glyph appGlyph(String pkg) {
        if (APP_GLYPHS.isEmpty()) {
            APP_GLYPHS.put("com.google.android.youtube.tv", new Ufuk.Glyph().rrect(4, 9, 34, 24, 6).d("M18 15.5v11l9-5.5z"));
            APP_GLYPHS.put(CastLink.PKG, new Ufuk.Glyph().rrect(4, 7, 34, 23, 3).d("M14 13h14l-14 11h14M15 36h12"));
            APP_GLYPHS.put("com.google.android.youtube.tvmusic", new Ufuk.Glyph().circle(21, 21, 16).circle(21, 21, 9).d("M19 17.5v7l6-3.5z"));
            APP_GLYPHS.put("com.android.vending", new Ufuk.Glyph().d("M11 6l22 15-22 15zM11 6l14 15-14 15"));
            APP_GLYPHS.put("apps", new Ufuk.Glyph().rrect(7, 7, 11, 11, 2).rrect(24, 7, 11, 11, 2).rrect(7, 24, 11, 11, 2).rrect(24, 24, 11, 11, 2));
        }
        return APP_GLYPHS.get(pkg == null ? "apps" : pkg);
    }

    /** Draws a glyph of any unit grid into a box, path scaled once per size. */
    static final class Painter {
        private final Path scaled = new Path();
        private final Matrix m = new Matrix();
        private Ufuk.Glyph g;
        private float unit = 24, size = -1;

        void set(Ufuk.Glyph glyph, float unitGrid) { g = glyph; unit = unitGrid; size = -1; }

        boolean has() { return g != null; }

        void draw(Canvas c, float left, float top, float sizePx, Paint stroke) {
            if (g == null) return;
            if (sizePx != size) {
                size = sizePx;
                m.setScale(sizePx / unit, sizePx / unit);
                g.path.transform(m, scaled);
            }
            c.save();
            c.translate(left, top);
            c.drawPath(scaled, stroke);
            c.restore();
        }
    }

    // ------------------------------------------------------------------ small paint helpers
    static int alpha(int color, float a) { return (Math.round(255 * clamp01(a)) << 24) | (color & 0x00FFFFFF); }

    private static Paint fill(int color) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG); p.setColor(color); return p; }

    private static Paint stroke(int color, float w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        return p;
    }

    private static Path svg(String d) { Path p = new Path(); Ufuk.Svg.append(p, d); return p; }

    private static TextPaint text(Context c, String font, int weight, float size, int color) {
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(font(c, font, weight));
        t.setTextSize(size);
        t.setColor(color);
        return t;
    }

    // ================================================================== the stage: wall, instruments, spot, curtain
    static final class Scene extends View {
        static final float STAGE_H = 640, CUR_TOP = 84, CUR_W = 961, CUR_H = 552, LIP_Y = 628, HALL_Y = 652;
        static final float SIGN_X = 735 - 48, SIGN_Y = 84 - 8;
        private static final float STR_X = 680, STR_Y = 288, STR_W = 560, BEAM_L = 320, BEAM_R = 1300;

        private final Bitmap stage, beam, smoke, sign;
        private Bitmap curtain, valance;
        private int vi = -1;

        private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final Paint pAlpha = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final Paint pPool = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint pShade = new Paint(Paint.DITHER_FLAG);
        private final Paint pBass = stroke(0xFFE8D3A8, 1.2f);
        private final Paint pPlayed = stroke(B3, 2f), pRest = stroke(KREM, 2f);
        private final Paint pCursor = fill(B4);
        private final TextPaint tTitle, tStage, tSub, tTime, tSlash;
        private final Shader poolShader, hallShader, lipShader, lipShadow;
        private final Matrix mx = new Matrix();
        private final RectF dst = new RectF();
        private final Path str = new Path();
        private final Rect beamSrc;

        // music (set from the headless MusicCard twice a second)
        private boolean playing, late, primed, demo;
        private long posMs, durMs, posAt;
        private String title = "", subStage = "", subRest = "", tA = "", tB = "";
        private float subW, subStageW, tAW, tBW, slashW;
        private String artist = "", rawTitle = "";

        // curtain and its queue
        private boolean open;
        private float from, to = 0, cur = 0;
        private long curtainAt = -1;
        private int curtainMs = OPEN_MS;
        private long signAt = -1, textAt = -1, beamAt = -1, motionMs, lastFrame = -1, beatBase;
        private float beamFrom = .35f, beamTo = .35f;
        private long lastBeat = -1;
        private final long[] hitAt = {-9999, -9999, -9999, -9999};
        private final Runnable closeLater = () -> setOpen(false);

        Supplier<MotionBudget.Mode> mode = () -> MotionBudget.Mode.FULL;

        private boolean active, focused = true, visible = true;
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            stage = makeStage();
            beam = makeBeam();
            beamSrc = new Rect(0, 0, beam.getWidth(), beam.getHeight());
            smoke = makeSmoke();
            sign = makeSign(c);
            poolShader = new RadialGradient(0, 0, 1, new int[]{0x8CFFD9A0, 0x2EFFB870, 0x00FFB870}, new float[]{0, .6f, 1}, Shader.TileMode.CLAMP);
            Matrix pm = new Matrix();
            pm.setScale(300, 38);
            pm.postTranslate(1010, 600);
            poolShader.setLocalMatrix(pm);
            hallShader = new RadialGradient(0, 0, 1, new int[]{0xFF1A1012, SALON, SALON}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP);
            Matrix hm = new Matrix();
            hm.setScale(1152, 300);
            hm.postTranslate(960, HALL_Y);
            hallShader.setLocalMatrix(hm);
            lipShader = new LinearGradient(0, LIP_Y, 0, HALL_Y, new int[]{B3, B2, 0xFF3A2213, 0xFF24140B, 0xFF120A06},
                    new float[]{0, 2 / 24f, 3 / 24f, .6f, 1}, Shader.TileMode.CLAMP);
            lipShadow = new LinearGradient(0, HALL_Y, 0, HALL_Y + 40, 0x8C000000, 0x00000000, Shader.TileMode.CLAMP);

            tTitle = text(c, "playfair_italic", 500, 64, KREM);
            tTitle.setTextAlign(Paint.Align.CENTER);
            tStage = text(c, "manrope", 600, 28, B3);
            tSub = text(c, "manrope", 600, 28, alpha(KREM, .8f));
            tTime = text(c, "manrope", 600, 24, alpha(KREM, .7f));
            tTime.setFontFeatureSettings("'tnum'");
            tSlash = text(c, "manrope", 600, 24, B2);
            slashW = tSlash.measureText("/");
            pAlpha.setAlpha(255);
            setVariant(0);
            beatBase = SystemClock.uptimeMillis();
        }

        void setVariant(int v) {
            int k = variant(v);
            if (k == vi && curtain != null) return;
            vi = k;
            if (curtain != null) curtain.recycle();
            if (valance != null) valance.recycle();
            curtain = makeCurtain(VARIANTS[k]);
            valance = makeValance(VARIANTS[k]);
            invalidate();
        }

        /** Real music state; the curtain opens at once and closes only after 3 s of silence. */
        void setTrack(boolean isPlaying, String t, String a, long pos, long dur) {
            if (demo) return;
            applyTrack(isPlaying, t, a, pos, dur);
        }

        /** adb test hook: a fixed quartet, so the open stage can be photographed without playing anything. */
        void setDemo(String state) {
            demo = state != null;
            if (!demo) { applyTrack(false, "", "", 0, 0); return; }
            late = "sonset".equals(state);
            boolean on = !"ara".equals(state);
            applyTrack(on, L.t("Islak Kaldırım", "Wet Pavement"), L.t("Gece Vardiyası Dörtlüsü", "Night Shift Quartet"), 192_000, 468_000);
            primed = false;
            primeNow();
        }

        /** Every minute: the last set after midnight, and which set the subtitle names. */
        void setLate(boolean l) {
            if (demo) return;
            late = l;
            rebuildSub();
            if (open) invalidate();
        }

        private void applyTrack(boolean isPlaying, String t, String a, long pos, long dur) {
            playing = isPlaying;
            posMs = pos;
            durMs = dur;
            posAt = SystemClock.uptimeMillis();
            if (!t.equals(rawTitle) || !a.equals(artist)) {
                rawTitle = t;
                artist = a;
                title = TextUtils.ellipsize(t.isEmpty() ? L.t("Adsız parça", "Untitled") : t, tTitle, 980, TextUtils.TruncateAt.END).toString();
                rebuildSub();
            }
            tA = dur > 0 ? fmt(Math.min(pos, dur)) : "";
            tB = dur > 0 ? fmt(dur) : "";
            tAW = tTime.measureText(tA);
            tBW = tTime.measureText(tB);
            if (!primed) { primeNow(); return; }
            if (isPlaying) { removeCallbacks(closeLater); setOpen(true); }
            else if (open) { removeCallbacks(closeLater); postDelayed(closeLater, CLOSE_GRACE_MS); }
            if (isPlaying) invalidate();
        }

        private void rebuildSub() {
            subStage = L.t("Sahnede", "On stage");
            Calendar now = Calendar.getInstance();
            String set = late ? L.t("son set", "last set") : setLabel(now.get(Calendar.HOUR_OF_DAY));
            subRest = (artist.isEmpty() ? "" : " · " + artist) + " · " + set;
            subStageW = tStage.measureText(subStage);
            float restW = tSub.measureText(subRest);
            if (subStageW + restW > 1100) {
                subRest = TextUtils.ellipsize(subRest, tSub, 1100 - subStageW, TextUtils.TruncateAt.MIDDLE).toString();
                restW = tSub.measureText(subRest);
            }
            subW = subStageW + restW;
        }

        /** First state after building: no theatre, just show it. */
        private void primeNow() {
            primed = true;
            open = playing;
            cur = to = from = open ? 1 : 0;
            curtainAt = signAt = textAt = beamAt = -1;
            beamFrom = beamTo = open ? 1 : .35f;
            invalidate();
        }

        private void setOpen(boolean o) {
            if (o == open) return;
            long now = SystemClock.uptimeMillis();
            open = o;
            from = cur;
            to = o ? 1 : 0;
            curtainMs = o ? OPEN_MS : CLOSE_MS;
            curtainAt = now;
            signAt = now;
            textAt = now;
            beamFrom = beamLevel(now);
            beamTo = o ? 1 : .35f;
            beamAt = now;
            invalidate();
        }

        boolean isOpen() { return open; }

        void setActive(boolean a) {
            if (active == a) return;
            active = a;
            if (!a) removeCallbacks(frame);
            else { lastFrame = -1; invalidate(); }
        }

        @Override public void onWindowFocusChanged(boolean has) {
            super.onWindowFocusChanged(has);
            focused = has;
            if (!has) removeCallbacks(frame);
            else if (active) { lastFrame = -1; invalidate(); }
        }

        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            visible = v == VISIBLE;
            if (!visible) removeCallbacks(frame);
            else if (active) { lastFrame = -1; invalidate(); }
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(frame);
            removeCallbacks(closeLater);
        }

        private boolean running() { return active && focused && visible; }

        private float beamLevel(long now) {
            if (beamAt < 0) return beamTo;
            float p = clamp01((now - beamAt) / (float) BEAM_MS);
            if (p >= 1) beamAt = -1;
            return beamFrom + (beamTo - beamFrom) * p;
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / 1920f;
            if (s <= 0) return;
            long now = SystemClock.uptimeMillis();
            MotionBudget.Mode m = mode.get();
            boolean run = running() && m != MotionBudget.Mode.OFF;
            boolean animating = false;

            // the curtain's progress; sade kademe (reduced) cross-fades in 400 ms, OFF snaps
            boolean moving = false;
            float cross = -1;
            if (curtainAt >= 0) {
                long el = now - curtainAt;
                if (!run) { cur = to; curtainAt = -1; }
                else if (m == MotionBudget.Mode.REDUCED) {
                    float q = clamp01(el / (float) CROSS_MS);
                    cross = to > from ? q : 1 - q;
                    cur = q >= 1 ? to : from;
                    if (q >= 1) { curtainAt = -1; cross = -1; cur = to; } else moving = true;
                } else {
                    float p = clamp01(el / (float) curtainMs);
                    cur = from + (to - from) * bezier(.62f, 0, .22f, 1, p);
                    if (p >= 1) curtainAt = -1; else moving = true;
                }
            }
            animating |= moving;

            // motion clock: smoke and breathing wait while the curtain moves (the card's animation queue)
            boolean live = run && open && playing && !moving;
            if (live && lastFrame >= 0) motionMs += Math.min(100, now - lastFrame);
            lastFrame = live ? now : -1;

            c.save();
            c.scale(s, s);

            // 1. brick wall, floor, stool, microphone and the leaning double bass (one bitmap)
            c.drawBitmap(stage, 0, 0, null);

            // 2. floor pool and follow spot (soft edge baked into a half-resolution bitmap)
            float bl = beamLevel(now);
            if (beamAt >= 0) animating = true;
            float breath = live ? breathe(motionMs) : 1f;
            pPool.setShader(poolShader);
            pPool.setAlpha(Math.round(255 * clamp01(.55f + (bl - .35f) / .65f * .45f)));
            c.drawOval(710, 562, 1310, 638, pPool);
            pAlpha.setAlpha(Math.round(255 * bl * breath));
            dst.set(BEAM_L, 0, BEAM_R, STAGE_H);
            c.drawBitmap(beam, beamSrc, dst, pAlpha);

            // 3. the bass's strings tremble on the beat
            if (live) {
                long beat = (now - beatBase) / beatMs(late);
                if (beat != lastBeat) { lastBeat = beat; hitAt[stringOf(beat)] = now; }
            }
            c.save();
            c.translate(1290, 500);
            c.rotate(-8);
            c.scale(.95f, .95f);
            for (int i = 0; i < 4; i++) {
                float a = live ? stringAmp(now - hitAt[i], late) * (float) Math.sin(now / 22.0 + i) : 0;
                float x = -5 + i * 3.33f;
                str.reset();
                str.moveTo(x, -396);
                str.quadTo(x + a * .6f, -142, x, 112);
                pBass.setAlpha(Math.round(255 * (.55f + Math.min(.35f, Math.abs(a) * .08f))));
                c.drawPath(str, pBass);
            }
            c.restore();

            // 4. smoke drifts (three soft blobs)
            if (cur > .01f || cross >= 0) {
                float sa = (open ? 1f : .35f) * Math.max(cur, cross < 0 ? 0 : cross);
                int n = m == MotionBudget.Mode.REDUCED ? 1 : 3;
                for (int i = 0; i < n; i++) {
                    float off = drift(motionMs + SMOKE_DELAY[i], SMOKE_MS[i]);
                    float[] b = SMOKE_BOX[i];
                    dst.set(b[0] + off, b[1], b[0] + off + b[2], b[1] + b[3]);
                    pAlpha.setAlpha(Math.round(255 * sa));
                    c.drawBitmap(smoke, null, dst, pAlpha);
                }
            }

            // 5. on stage: title, players and set, the four bass strings as a progress bar, time
            float ta;
            if (textAt >= 0) {
                long el = now - textAt;
                if (open) { ta = clamp01((el - TEXT_DELAY_MS) / (float) TEXT_MS); if (el >= TEXT_DELAY_MS + TEXT_MS) textAt = -1; }
                else { ta = 1 - clamp01(el / 300f); if (el >= 300) textAt = -1; }
                if (!run) { ta = open ? 1 : 0; textAt = -1; }
                if (textAt >= 0) animating = true;
            } else ta = open ? 1 : 0;
            if (cross >= 0) ta = cross;
            if (ta > .01f) drawNow(c, now, ta, live);

            // 6. the curtain halves (half-resolution bitmaps, stretched; pivots on the outer edges)
            if (cross >= 0) {
                drawCurtains(c, 0, 1 - cross);
                drawCurtains(c, 1, cross);
            } else drawCurtains(c, cur, 1);

            // 7. "Ara" sign on brass chains, pulled up when the music starts
            float sy, sa;
            if (signAt >= 0 && run && cross < 0) {
                long el = now - signAt;
                if (open) {
                    sy = -360 * bezier(.6f, 0, .8f, .4f, clamp01(el / (float) SIGN_UP_MS));
                    sa = 1 - clamp01((el - 300) / 400f);
                    if (el >= SIGN_UP_MS) signAt = -1;
                } else {
                    sy = -360 * (1 - bezier(.5f, 0, .3f, 1, clamp01(el / (float) SIGN_DOWN_MS)));
                    sa = clamp01(el / 500f);
                    if (el >= SIGN_DOWN_MS) signAt = -1;
                }
                if (signAt >= 0) animating = true;
            } else {
                if (cross < 0) signAt = -1;
                sy = 0;
                sa = cross >= 0 ? 1 - cross : open ? 0 : 1;
            }
            if (sa > .01f) {
                pAlpha.setAlpha(Math.round(255 * sa));
                c.drawBitmap(sign, SIGN_X, SIGN_Y + sy, pAlpha);
            }

            // 8. valance with brass fringe, stage lip, the dark hall
            c.drawBitmap(valance, 0, 0, null);
            pShade.setShader(lipShader);
            c.drawRect(0, LIP_Y, 1920, HALL_Y, pShade);
            pShade.setShader(hallShader);
            c.drawRect(0, HALL_Y, 1920, 1080, pShade);
            pShade.setShader(lipShadow);
            c.drawRect(0, HALL_Y, 1920, HALL_Y + 40, pShade);
            pShade.setShader(null);

            c.restore();

            if (running() && (animating || live)) {
                postOnAnimationDelayed(frame, live && !animating && m == MotionBudget.Mode.REDUCED ? FRAME_MS * 2 : FRAME_MS);
            }
        }

        private void drawCurtains(Canvas c, float open, float a) {
            if (a <= .01f) return;
            pBmp.setAlpha(Math.round(255 * a));
            float wl = CUR_W * curtainScale(true, open), wr = CUR_W * curtainScale(false, open);
            dst.set(0, CUR_TOP, wl, CUR_TOP + CUR_H);
            c.drawBitmap(curtain, null, dst, pBmp);
            c.save();
            c.scale(-1, 1, 960, 0);   // the right half is the left one mirrored
            dst.set(0, CUR_TOP, wr, CUR_TOP + CUR_H);
            c.drawBitmap(curtain, null, dst, pBmp);
            c.restore();
            pBmp.setAlpha(255);
        }

        private void drawNow(Canvas c, long now, float a, boolean live) {
            int ai = Math.round(255 * a);
            tTitle.setAlpha(ai);
            c.drawText(title, 960, 206, tTitle);
            float x = 960 - subW / 2;
            tStage.setAlpha(ai);
            c.drawText(subStage, x, 256, tStage);
            tSub.setAlpha(Math.round(.8f * ai));
            c.drawText(subRest, x + subStageW, 256, tSub);

            // four bass strings: the played part brass, the rest faint cream; the plucked one trembles
            long pos = posMs + (playing && durMs > 0 ? now - posAt : 0);
            float prog = durMs > 0 ? progress(pos, durMs) : (live ? .5f : 0);
            float px = 8 + prog * 544;
            for (int i = 0; i < 4; i++) {
                float y = STR_Y + 8 + i * 10;
                float amp = live ? stringAmp(now - hitAt[i], late) * (float) Math.sin(now / 22.0 + i) : 0;
                float w = 1.4f + i * .6f;
                pPlayed.setStrokeWidth(w);
                pRest.setStrokeWidth(w);
                pPlayed.setAlpha(Math.round(.95f * ai));
                pRest.setAlpha(Math.round(.28f * ai));
                str.reset();
                str.moveTo(STR_X + 8, y);
                str.quadTo(STR_X + (8 + px) / 2, y + amp, STR_X + px, y);
                c.drawPath(str, pPlayed);
                str.reset();
                str.moveTo(STR_X + px, y);
                str.quadTo(STR_X + (px + 552) / 2, y + amp * .6f, STR_X + 552, y);
                c.drawPath(str, pRest);
            }
            pCursor.setAlpha(ai);
            dst.set(STR_X + px - 3, STR_Y + 2, STR_X + px + 3, STR_Y + 44);
            c.drawRoundRect(dst, 2, 2, pCursor);

            if (!tA.isEmpty()) {
                float total = tAW + 14 + slashW + 14 + tBW, tx = 960 - total / 2;
                tTime.setAlpha(Math.round(.7f * ai));
                tSlash.setAlpha(ai);
                c.drawText(tA, tx, 362, tTime);
                c.drawText("/", tx + tAW + 14, 362, tSlash);
                c.drawText(tB, tx + tAW + 28 + slashW, 362, tTime);
            }
        }

        // ---------------------------------------------------------------- one-time textures
        private static Bitmap makeStage() {
            Bitmap b = Bitmap.createBitmap(1920, (int) STAGE_H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Bitmap tile = Bitmap.createBitmap(96, 40, Bitmap.Config.ARGB_8888);
            Canvas tc = new Canvas(tile);
            tc.drawColor(0xFF170D0D);
            Paint mortar = new Paint();
            mortar.setColor(0xFF0A0506);
            mortar.setStrokeWidth(3);
            tc.drawLine(0, 19.5f, 96, 19.5f, mortar);
            tc.drawLine(0, 39.5f, 96, 39.5f, mortar);
            tc.drawLine(24, 0, 24, 19.5f, mortar);
            tc.drawLine(72, 19.5f, 72, 40, mortar);
            Paint p = new Paint(Paint.DITHER_FLAG);
            p.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            c.drawRect(0, 0, 1920, STAGE_H, p);
            p.setShader(new RadialGradient(1000, 420, 620, new int[]{0x8C6A3A28, 0x403A1C16, 0x00000000}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 1920, STAGE_H, p);
            p.setShader(null);
            c.drawColor(0x40000000);
            // stage floor in perspective planks
            p.setShader(new LinearGradient(0, 560, 0, 630, 0xFF1A0E09, 0xFF2E1A0F, Shader.TileMode.CLAMP));
            c.drawRect(0, 560, 1920, 630, p);
            p.setShader(null);
            Paint plank = new Paint();
            plank.setColor(0xCC0C0604);
            plank.setStrokeWidth(2);
            for (float y : new float[]{574, 590, 608}) c.drawLine(0, y, 1920, y, plank);

            c.save();
            c.translate(1290, 500);
            c.rotate(-8);
            c.scale(.95f, .95f);
            drawBass(c);
            c.restore();

            c.save();
            c.translate(990, 622);
            c.scale(.74f, .74f);
            c.translate(-990, -622);
            drawStool(c, 820);
            drawMic(c, 990);
            c.restore();
            tile.recycle();
            return b;
        }

        /** Double bass, not a cello: sloping shoulders into the neck, a narrow upper bout, a wide lower one, a long neck. */
        private static void drawBass(Canvas c) {
            Paint dark = fill(0xFF120A06);
            c.drawRoundRect(-7, -400, 7, -138, 5, 5, dark);
            Paint scroll = fill(0xFF1C0F08);
            c.drawPath(svg("M-6 -422 C-22 -422 -22 -400 -6 -400 Z"), scroll);
            c.drawCircle(-8, -416, 11, scroll);
            Paint wood = fill(0xFF000000);
            wood.setShader(new LinearGradient(-76, 0, 76, 0, new int[]{0xFF2A140A, 0xFF6A3818, 0xFF8A4C22, 0xFF2A140A}, new float[]{0, .45f, .6f, 1}, Shader.TileMode.CLAMP));
            c.drawPath(svg("M-10 -150 C-20 -146 -30 -128 -40 -108 C-48 -92 -48 -60 -36 -38 C-30 -24 -30 -8 -34 4 C-60 26 -76 50 -76 84 "
                    + "C-76 118 -44 136 0 136 C44 136 76 118 76 84 C76 50 60 26 34 4 C30 -8 30 -24 36 -38 C48 -60 48 -92 40 -108 "
                    + "C30 -128 20 -146 10 -150 Z"), wood);
            c.drawPath(svg("M-10 -150 C-20 -146 -30 -128 -40 -108 C-48 -92 -48 -60 -36 -38 C-30 -24 -30 -8 -34 4 C-60 26 -76 50 -76 84"),
                    stroke(0xBFFFC98A, 3));
            c.drawPath(svg("M-26 -10 c-6 14 6 22 0 40 M26 -10 c6 14 -6 22 0 40"), stroke(0xFF0A0503, 5));
            c.drawRoundRect(-22, 46, 22, 53, 2, 2, fill(0xB3D9C29A));
            c.drawRoundRect(-12, 80, 12, 114, 4, 4, fill(0xFF0E0806));
            Paint pin = stroke(0xFF8A8070, 3);
            pin.setStrokeCap(Paint.Cap.BUTT);
            c.drawLine(0, 136, 0, 168, pin);
        }

        private static void drawStool(Canvas c, float x) {
            c.save();
            c.translate(x, 0);
            c.drawOval(-50, 489, 50, 511, fill(0xFF2A1A10));
            c.drawOval(-48, 490, 40, 504, stroke(0xB3FFC98A, 2.5f));
            Paint leg = stroke(0xFF1A100A, 6);
            c.drawLine(-40, 506, -56, 618, leg);
            c.drawLine(40, 506, 56, 618, leg);
            c.drawLine(-14, 510, -18, 624, leg);
            c.drawLine(14, 510, 18, 624, leg);
            c.drawOval(-40, 561, 40, 575, stroke(0xFF3A2414, 4));
            c.restore();
        }

        private static void drawMic(Canvas c, float x) {
            c.save();
            c.translate(x, 0);
            c.drawOval(-46, 607, 46, 625, fill(0xFF141010));
            Paint chrome = fill(0xFF000000);
            int[] cc = {0xFF2A2420, 0xFFE8D8C0, 0xFF6E6256, 0xFF1A1614};
            float[] cp = {0, .35f, .6f, 1};
            chrome.setShader(new LinearGradient(-3, 0, 3, 0, cc, cp, Shader.TileMode.CLAMP));
            c.drawRect(-3, 372, 3, 616, chrome);
            Paint neck = stroke(0xFF8A7E6E, 5);
            neck.setStrokeCap(Paint.Cap.BUTT);
            c.drawLine(0, 372, 0, 356, neck);
            c.save();
            c.translate(0, 330);
            c.rotate(-8);
            chrome.setShader(new LinearGradient(-21, 0, 21, 0, cc, cp, Shader.TileMode.CLAMP));
            c.drawRoundRect(-21, -38, 21, 36, 20, 20, chrome);
            Paint grill = stroke(0xBF1A1614, 2);
            grill.setStrokeCap(Paint.Cap.BUTT);
            float[] hw = {17, 19, 20, 20, 20, 19, 17};
            for (int i = 0; i < hw.length; i++) c.drawLine(-hw[i], -26 + i * 8, hw[i], -26 + i * 8, grill);
            c.drawRoundRect(-23, -4, 23, 4, 3, 3, fill(0xFFC9B79C));
            c.restore();
            c.restore();
        }

        private static Bitmap makeBeam() {
            Bitmap b = Bitmap.createBitmap(Math.round((BEAM_R - BEAM_L) / 2), 320, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(.5f, .5f);
            c.translate(-BEAM_L, 0);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            p.setShader(new LinearGradient(380, 40, 1000, 610, new int[]{0x4DFFE2B0, 0x21FFCB8A, 0x12FFC07A}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            p.setMaskFilter(new BlurMaskFilter(24, BlurMaskFilter.Blur.NORMAL));
            Path poly = new Path();
            poly.moveTo(372, 30);
            poly.lineTo(426, 44);
            poly.lineTo(1250, 598);
            poly.lineTo(780, 612);
            poly.close();
            c.drawPath(poly, p);
            return b;
        }

        private static Bitmap makeSmoke() {
            Bitmap b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            p.setShader(new RadialGradient(64, 64, 64, new int[]{0x14E2C4AA, 0x09E2C4AA, 0x00E2C4AA}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 128, 128, p);
            return b;
        }

        /** One velvet half at half resolution: two fold rhythms, shade top and bottom (footlights), a seam at the gap. */
        private static Bitmap makeCurtain(int[] v) {
            Bitmap b = Bitmap.createBitmap(481, 276, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(.5f, .5f);
            int[] folds = {v[0], v[1], v[2], v[1], v[0], v[0]};
            float[] fp = {0, .22f, .45f, .62f, .9f, 1};
            Paint p = new Paint(Paint.DITHER_FLAG);
            p.setShader(new LinearGradient(0, 0, 92, 0, folds, fp, Shader.TileMode.REPEAT));
            c.drawRect(0, 0, CUR_W, CUR_H, p);
            p.setShader(new LinearGradient(0, 0, 143, 0, folds, fp, Shader.TileMode.REPEAT));
            p.setAlpha(107);
            c.drawRect(0, 0, CUR_W, CUR_H, p);
            p.setAlpha(255);
            p.setShader(new LinearGradient(0, 0, 0, CUR_H, new int[]{0x8C000000, 0x1A000000, 0x00000000, 0x38FFB060}, new float[]{0, .35f, .8f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, CUR_W, CUR_H, p);
            p.setShader(new LinearGradient(0, 0, CUR_W, 0, new int[]{0x00000000, 0x00000000, 0x8C000000}, new float[]{0, .86f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, CUR_W, CUR_H, p);
            return b;
        }

        private static Bitmap makeValance(int[] v) {
            Bitmap b = Bitmap.createBitmap(1920, 150, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Path sc = new Path();
            sc.moveTo(0, 0);
            sc.lineTo(1920, 0);
            sc.lineTo(1920, 96);
            for (int x = 1920; x > 0; x -= 160) sc.quadTo(x - 80, 136, x - 160, 96);
            sc.close();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            p.setShader(new LinearGradient(0, 0, 92, 0, new int[]{v[0], v[1], v[2], v[1], v[0], v[0]}, new float[]{0, .22f, .45f, .62f, .9f, 1}, Shader.TileMode.REPEAT));
            c.drawPath(sc, p);
            p.setShader(new LinearGradient(0, 0, 0, 136, 0x80000000, 0x0D000000, Shader.TileMode.CLAMP));
            c.drawPath(sc, p);
            Path fringe = new Path(), rope = new Path();
            fringe.moveTo(0, 100);
            rope.moveTo(0, 95);
            for (int x = 0; x < 1920; x += 160) {
                fringe.quadTo(x + 80, 140, x + 160, 100);
                rope.quadTo(x + 80, 135, x + 160, 95);
            }
            Paint fr = new Paint(Paint.ANTI_ALIAS_FLAG);
            fr.setStyle(Paint.Style.STROKE);
            fr.setStrokeWidth(13);
            fr.setColor(alpha(B2, .85f));
            fr.setPathEffect(new DashPathEffect(new float[]{2, 3}, 0));
            c.drawPath(fringe, fr);
            c.drawPath(rope, stroke(B3, 3));
            return b;
        }

        /** "Ara" plate on brass chains, with its frame and soft shadow. */
        private static Bitmap makeSign(Context ctx) {
            int W = 450 + 96, H = 360;
            Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.translate(48, 8);
            Paint chain = new Paint(Paint.ANTI_ALIAS_FLAG);
            chain.setStyle(Paint.Style.STROKE);
            chain.setStrokeWidth(3);
            chain.setColor(B2);
            chain.setPathEffect(new DashPathEffect(new float[]{7, 5}, 0));
            c.drawLine(120, 0, 170, 152, chain);
            c.drawLine(330, 0, 280, 152, chain);
            float top = 150, h = 196;
            RectF r = new RectF(0, top, 450, top + h);
            Paint ring = fill(0x8CE7C47C);
            ring.setShadowLayer(20, 0, 24, 0x99000000);
            RectF o = new RectF(r);
            o.inset(-8, -8);
            c.drawRoundRect(o, 14, 14, ring);
            o.set(r);
            o.inset(-7, -7);
            c.drawRoundRect(o, 13, 13, fill(0xFF120B0A));
            o.set(r);
            o.inset(-2, -2);
            c.drawRoundRect(o, 8, 8, fill(B2));
            Paint plate = fill(0xFF000000);
            plate.setShader(new LinearGradient(0, top, 0, top + h, 0xFF1B1210, 0xFF120B0A, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, 6, 6, plate);
            TextPaint t = text(ctx, "playfair_italic", 500, 62, B3);
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText(L.t("Ara", "Interval"), 225, top + 80, t);
            t = text(ctx, "manrope", 600, 28, KREM);
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText(L.t("Müzik çalmıyor", "No music playing"), 225, top + 128, t);
            t = text(ctx, "manrope", 500, 24, alpha(KREM, .66f));
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText(L.t("OK · Çalma listeleri", "OK · Playlists"), 225, top + 166, t);
            return b;
        }
    }

    // ================================================================== programme poster on the wall: the clock
    static final class Poster extends View {
        static final float W = 620, H = 470, X = 60, Y = 96;
        private static final float BL = 36, BT = 72, BW = 500, BH = 318;
        private Bitmap art;
        private int vi = -1, ink = KREM;
        private final TextPaint tClock, tDate, tImprint;
        private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Paint pDim = fill(0x47000000);
        private String hh = "--", mm = "--", date = "";
        private float hhW, colonW;
        private boolean late;
        private final String imprint;

        Poster(Context c) {
            super(c);
            tClock = text(c, "playfair", 800, 150, KREM);
            tClock.setLetterSpacing(-.02f);
            tClock.setFontFeatureSettings("'tnum','lnum'");
            tDate = text(c, "playfair_italic", 400, 32, KREM);
            tImprint = text(c, "manrope", 700, 22, KREM);
            tImprint.setLetterSpacing(.34f);
            imprint = L.t("SEDİR KULÜBÜ", "SEDIR CLUB");
            colonW = tClock.measureText(":");
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setVariant(0);
        }

        void setVariant(int v) {
            int k = variant(v);
            if (k == vi && art != null) return;
            vi = k;
            if (art != null) art.recycle();
            art = makeArt(VARIANTS[k][3]);
            ink = VARIANTS[k][4];
            invalidate();
        }

        void setTime(String clock, String dateLine, boolean isLate) {
            if (clock != null && clock.length() == 5) { hh = clock.substring(0, 2); mm = clock.substring(3); }
            date = dateLine == null ? "" : dateLine;
            late = isLate;
            hhW = tClock.measureText(hh);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            c.rotate(-1.2f, BL + BW / 2, BT + BH / 2);
            c.drawBitmap(art, 0, 0, pBmp);
            tClock.setColor(ink);
            tDate.setColor(ink);
            tImprint.setColor(alpha(ink, .72f));
            float x = BL + 42;
            c.drawText(hh, x, BT + 176, tClock);
            c.drawText(":", x + hhW - 3, BT + 164, tClock);
            c.drawText(mm, x + hhW + colonW - 6, BT + 176, tClock);
            c.drawText(date, BL + 48, BT + 235, tDate);
            c.drawText(imprint, BL + 48, BT + 278, tImprint);
            if (late) c.drawRect(BL, BT, BL + BW, BT + BH, pDim);   // the last set: the block goes dim
            c.restore();
        }

        /** Walnut frame on a brass wire and nail, the coloured block with paper grain and a brass rule inside. */
        private static Bitmap makeArt(int block) {
            Bitmap b = Bitmap.createBitmap((int) W, (int) H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            RectF r = new RectF(BL, BT, BL + BW, BT + BH), o = new RectF();
            Paint shadow = fill(0x99000000);
            shadow.setShadowLayer(17, 14, 26, 0xB3000000);
            o.set(r);
            o.inset(-15, -15);
            c.drawRect(o, shadow);
            o.set(r);
            o.inset(-14, -14);
            c.drawRect(o, fill(0xFF5A3A1E));
            o.set(r);
            o.inset(-12, -12);
            Paint walnut = fill(0xFF24140B);
            walnut.setShader(new LinearGradient(o.left, o.top, o.right, o.bottom, new int[]{0xFF2E1A0E, 0xFF1E1008, 0xFF2A170C}, null, Shader.TileMode.CLAMP));
            c.drawRect(o, walnut);
            c.drawRect(r, fill(block));
            // paper grain: black specks multiplied at 16 %
            Bitmap grain = Bitmap.createBitmap(220, 220, Bitmap.Config.ALPHA_8);
            Random rnd = new Random(7);
            byte[] px = new byte[220 * 220];
            for (int i = 0; i < px.length; i++) px[i] = (byte) (Math.min(255, Math.max(0, (int) (128 + rnd.nextGaussian() * 64))));
            grain.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(px));
            Paint g = new Paint();
            g.setColor(0xFF000000);
            g.setAlpha(37);
            g.setShader(new BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            c.drawRect(r, g);
            grain.recycle();
            o.set(r);
            o.inset(13, 13);
            Paint rule = new Paint(Paint.ANTI_ALIAS_FLAG);
            rule.setStyle(Paint.Style.STROKE);
            rule.setStrokeWidth(2);
            rule.setColor(B2);
            c.drawRect(o, rule);
            // wire and nail (the proscenium leg it hangs from)
            Paint wire = stroke(B2, 2.5f);
            Path w = new Path();
            w.moveTo(114, 84);
            w.lineTo(290, 26);
            w.lineTo(466, 84);
            c.drawPath(w, wire);
            c.drawCircle(290, 26, 8, fill(B3));
            c.drawCircle(290, 26, 8, stroke(B0, 2));
            c.drawCircle(288, 24, 2.5f, fill(B4));
            return b;
        }
    }

    // ================================================================== weather set on the right curtain
    static final class Weather extends View {
        static final float W = 820, H = 240;
        private final TextPaint tTemp, tDeg, tDesc, tDay, tVal;
        private String temp = "--", desc = "";
        private final String[] day = {"", "", ""}, val = {"", "", ""};
        private final float[] dayW = new float[3], valW = new float[3];
        private float degW;

        Weather(Context c) {
            super(c);
            tTemp = text(c, "playfair", 700, 118, KREM);
            tTemp.setLetterSpacing(-.02f);
            tTemp.setTextAlign(Paint.Align.RIGHT);
            tDeg = text(c, "manrope", 300, 72, B3);
            tDesc = text(c, "manrope", 600, 30, KREM);
            tDesc.setTextAlign(Paint.Align.RIGHT);
            tDay = text(c, "manrope", 500, 27, alpha(KREM, .78f));
            tVal = text(c, "manrope", 800, 30, KREM);
            degW = tDeg.measureText("°");
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setNow(String t, String d) {
            String v = t == null ? "" : t.trim();
            if (v.endsWith("°")) v = v.substring(0, v.length() - 1);
            if (v.endsWith("C")) v = v.substring(0, v.length() - 1);
            temp = v.isEmpty() ? "--" : v;
            desc = d == null ? "" : d;
            invalidate();
        }

        void setDays(String[][] f) {
            for (int i = 0; i < 3; i++) {
                day[i] = i + 1 < f.length ? f[i + 1][0] : "";
                val[i] = i + 1 < f.length ? f[i + 1][1] : "";
                dayW[i] = tDay.measureText(day[i]);
                valW[i] = tVal.measureText(val[i]);
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            float r = W - degW;
            c.drawText(temp, r - 4, 108, tTemp);
            c.drawText("°", r, 68, tDeg);
            c.drawText(desc, W, 152, tDesc);
            float x = W;
            for (int i = 2; i >= 0; i--) {
                if (day[i].isEmpty()) continue;
                x -= valW[i];
                c.drawText(val[i], x, 212, tVal);
                x -= 8 + dayW[i];
                c.drawText(day[i], x, 212, tDay);
                x -= 34;
            }
            c.restore();
        }
    }

    // ================================================================== ☰ brass cartouche on the valance
    static final class Menu extends View {
        static final float W = 240, H = 134, X = 840, Y = 0;
        private static final float CX = 120, CY = 58;
        private final RectF oval = new RectF(48, 20, 192, 96), r = new RectF();
        private final Paint body = fill(0xFF000000), shade = fill(0x47000000), glow = fill(0xFF000000), drop = fill(0xFF000000);
        private final Paint ringIn = stroke(0x40FFF0C8, 3), ringDark = stroke(0x2E000000, 9), ringOn = stroke(B4, 3), lines = stroke(0xFF2A1A0A, 3.6f);
        private final TextPaint label;
        private final String labelText;
        private float t;
        private ValueAnimator anim;

        Menu(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            RadialGradient g = new RadialGradient(0, 0, 1, new int[]{B3, B2, B1, B0}, new float[]{0, .45f, .8f, 1}, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(124, 65);
            m.postTranslate(CX, 20 + 76 * .3f);
            g.setLocalMatrix(m);
            body.setShader(g);
            RadialGradient gl = new RadialGradient(0, 0, 1, new int[]{0x8CFFBE64, 0x33FFBE64, 0x00FFBE64}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
            Matrix gm = new Matrix();
            gm.setScale(118, 62);
            gm.postTranslate(CX, CY + 10);
            gl.setLocalMatrix(gm);
            glow.setShader(gl);
            RadialGradient dr = new RadialGradient(0, 0, 1, new int[]{0x99000000, 0x00000000}, null, Shader.TileMode.CLAMP);
            Matrix dm = new Matrix();
            dm.setScale(86, 48);
            dm.postTranslate(CX, CY + 8);
            dr.setLocalMatrix(dm);
            drop.setShader(dr);
            label = text(c, "manrope", 700, 22, B3);
            label.setLetterSpacing(.3f);
            label.setTextAlign(Paint.Align.CENTER);
            labelText = L.t("MENÜ", "MENU");
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(200);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            float e = bezier(.2f, .8f, .2f, 1, t);
            if (t > .01f) {
                glow.setAlpha(Math.round(255 * t));
                c.drawOval(CX - 118, CY - 52, CX + 118, CY + 72, glow);
            }
            c.save();
            float k = 1 + .1f * e;
            c.scale(k, k, CX, CY);
            c.drawOval(CX - 86, CY - 40, CX + 86, CY + 56, drop);
            c.drawOval(oval, body);
            r.set(oval);
            r.inset(4.5f, 4.5f);
            ringDark.setAlpha(Math.round(255 * (.18f - .06f * t)));
            c.drawOval(r, ringDark);
            r.set(oval);
            r.inset(1.5f, 1.5f);
            ringIn.setColor(Ui.lerpColor(0x40FFF0C8, 0x99FFF8DC, t));
            c.drawOval(r, ringIn);
            c.drawLine(CX - 18, CY - 10, CX + 18, CY - 10, lines);
            c.drawLine(CX - 14, CY, CX + 14, CY, lines);
            c.drawLine(CX - 18, CY + 10, CX + 18, CY + 10, lines);
            if (t < .99f) {
                shade.setAlpha(Math.round(71 * (1 - t)));
                c.drawOval(oval, shade);
            }
            if (t > .01f) {
                r.set(oval);
                r.inset(-1.5f, -1.5f);
                ringOn.setAlpha(Math.round(255 * t));
                c.drawOval(r, ringOn);
            }
            c.restore();
            if (t > .01f) {
                label.setAlpha(Math.round(255 * t));
                c.drawText(labelText, CX + 3, 128, label);
            }
            c.restore();
        }
    }

    // ================================================================== a set: brass bell mouth with a mute disc
    static final class Bell extends View {
        static final float W = 270, H = 290, CX = 135, CY = 104, R = 68, DISC = 39;
        private static Bitmap dullBmp, litBmp, haloBmp;
        private static final float BMP_R = R * 1.1f, BMP_C = 120;

        final String pkg;
        private final String num, name, note;
        private final Painter glyph = new Painter();
        private final Drawable realIcon;
        private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Paint discDull = fill(0xFF000000), discLit = fill(0xFF000000), discShadow = fill(0x80000000);
        private final Paint icon = stroke(MUREKKEP, 2.29f), glint = stroke(0xFFFFFFFF, 12), rule = fill(0xFF000000);
        private final TextPaint tNum, tName, tNote;
        private final Path clip = new Path();
        private final RectF rf = new RectF();
        private float u;   // 0..1 over HALO_MS
        private long glintAt = -1, bumpAt = -1;
        private int bumpDir;
        private ValueAnimator anim;
        boolean first, last;
        Runnable onFocused;

        Bell(Context c, int index, String pkg, String label, Drawable appIcon) {
            super(c);
            this.pkg = pkg;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            ensureBitmaps();
            num = setNumber(index);
            note = noteFor(pkg);
            Ufuk.Glyph g = appGlyph(pkg);
            if (g != null) glyph.set(g, 42);
            else if (Ufuk.glyph(pkg) != null) glyph.set(Ufuk.glyph(pkg), 24);
            realIcon = glyph.has() ? null : appIcon;
            discDull.setShader(new RadialGradient(CX - DISC + .40f * 2 * DISC, CY - DISC + .35f * 2 * DISC, 69,
                    0xFF8D8271, 0xFF6A604F, Shader.TileMode.CLAMP));
            discLit.setShader(new RadialGradient(CX - DISC + .40f * 2 * DISC, CY - DISC + .35f * 2 * DISC, 69,
                    0xFFFFF7E4, 0xFFEADCBE, Shader.TileMode.CLAMP));
            float ringR = 62;
            SweepGradient sw = new SweepGradient(CX, CY, new int[]{0x00FFFAE8, 0x00FFFAE8, 0xD9FFFAE8, 0x00FFFAE8, 0x00FFFAE8},
                    new float[]{0, 20 / 360f, 34 / 360f, 52 / 360f, 1});
            glint.setShader(sw);
            glint.setStrokeCap(Paint.Cap.BUTT);
            clip.addCircle(CX, CY, DISC, Path.Direction.CW);
            rule.setShader(new LinearGradient(CX - 60, 0, CX + 60, 0, new int[]{0x00E7C47C, B3, 0x00E7C47C}, null, Shader.TileMode.CLAMP));
            tNum = text(c, "manrope", 700, 24, B3);
            tNum.setLetterSpacing(.32f);
            tNum.setTextAlign(Paint.Align.CENTER);
            tName = text(c, "playfair_italic", 500, 32, KREM);
            tName.setTextAlign(Paint.Align.CENTER);
            name = TextUtils.ellipsize(label, tName, W + 30, TextUtils.TruncateAt.END).toString();
            tNote = text(c, "caveat", 600, 30, B3);
            tNote.setTextAlign(Paint.Align.CENTER);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(u, has ? 1 : 0);
                anim.setDuration(Math.round(HALO_MS * Math.abs((has ? 1 : 0) - u)) + 1);
                anim.setInterpolator(null);
                anim.addUpdateListener(a -> { u = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has) {
                    glintAt = SystemClock.uptimeMillis();
                    if (onFocused != null) onFocused.run();
                } else glintAt = -1;
            });
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if ((code == KeyEvent.KEYCODE_DPAD_LEFT && first) || (code == KeyEvent.KEYCODE_DPAD_RIGHT && last)) {
                bumpDir = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                bumpAt = SystemClock.uptimeMillis();
                invalidate();
                return true;
            }
            return super.onKeyDown(code, e);
        }

        private static synchronized void ensureBitmaps() {
            if (dullBmp != null) return;
            dullBmp = makeBell(false);
            litBmp = makeBell(true);
            haloBmp = Bitmap.createBitmap(330, 330, Bitmap.Config.ARGB_8888);
            Paint h = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            h.setShader(new RadialGradient(165, 165, 165, new int[]{0x6BFFC46E, 0x1FFFA050, 0x00FFA050}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            new Canvas(haloBmp).drawCircle(165, 165, 165, h);
        }

        /** The bell seen from the front: lip, widening mouth, dark throat (CSS farthest-corner gradients, baked). */
        private static Bitmap makeBell(boolean lit) {
            Bitmap b = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            float r = BMP_R, cx = BMP_C, cy = BMP_C;
            Paint sh = fill(0xFF000000);
            sh.setShadowLayer(lit ? 17 : 12, 0, lit ? 15 : 11, lit ? 0x8C000000 : 0x99000000);
            c.drawCircle(cx, cy, r - 1, sh);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            if (!lit) {
                p.setShader(new RadialGradient(cx, cy, r * 1.4142f,
                        new int[]{0xFF120C08, 0xFF120C08, 0xFF2A1E10, 0xFF4A3618, 0xFF6B5128, 0xFF2A1D0E, 0xFF5A4420, 0xFF1A120A},
                        new float[]{0, .40f, .52f, .76f, .88f, .93f, .97f, 1}, Shader.TileMode.CLAMP));
            } else {
                float fx = cx - r + .42f * 2 * r, fy = cy - r + .36f * 2 * r;
                p.setShader(new RadialGradient(fx, fy, r * 1.7274f,
                        new int[]{0xFF2B1C0C, 0xFF2B1C0C, 0xFF7A5820, 0xFFC99A48, 0xFFF2D58E, 0xFFFFF4D2, 0xFFB8893F, 0xFFFBE3A2, 0xFF6B4C1E},
                        new float[]{0, .40f, .50f, .66f, .82f, .87f, .92f, .96f, 1}, Shader.TileMode.CLAMP));
            }
            c.drawCircle(cx, cy, r, p);
            float a = lit ? .55f : .65f, e = lit ? .44f : .45f, f = lit ? .56f : .58f;
            p.setShader(new RadialGradient(cx, cy, r * 1.4142f,
                    new int[]{0, 0, alpha(0xFF000000, a), alpha(0xFF000000, a), 0, 0},
                    new float[]{0, .41f, .4101f, e, f, 1}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
            if (lit) c.drawCircle(cx, cy, r + 1, stroke(0x59FFECBE, 2));
            return b;
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            long now = SystemClock.uptimeMillis();
            float el = u * HALO_MS;
            float e = bezier(.2f, .8f, .2f, 1, clamp01(el / FOCUS_MS));
            float halo = clamp01(u);
            float ruleP = bezier(.2f, .8f, .2f, 1, clamp01(el / 240f));
            float noteA = clamp01((el - 80) / 200f);
            boolean more = false;
            c.save();
            c.scale(s, s);

            if (halo > .01f) {
                pBmp.setAlpha(Math.round(255 * halo));
                c.drawBitmap(haloBmp, CX - 165, CY - 165, pBmp);
            }

            float bx = 0;
            if (bumpAt >= 0) {
                float p = clamp01((now - bumpAt) / (float) BUMP_MS);
                bx = bumpDir * 6 * (p < .4f ? p / .4f : (1 - p) / .6f);
                if (p >= 1) bumpAt = -1; else more = true;
            }
            c.save();
            c.translate(bx, 0);
            float k = (1 + .1f * e) / 1.1f;
            c.save();
            c.scale(k, k, CX, CY);
            pBmp.setAlpha(255);
            c.drawBitmap(dullBmp, CX - BMP_C, CY - BMP_C, pBmp);
            if (e > .01f) {
                pBmp.setAlpha(Math.round(255 * clamp01(el / FOCUS_MS)));
                c.drawBitmap(litBmp, CX - BMP_C, CY - BMP_C, pBmp);
            }
            c.restore();
            float kd = 1 + .1f * e;
            c.save();
            c.scale(kd, kd, CX, CY);
            // a single arc of light turns once round the bell's lip
            if (glintAt >= 0) {
                float p = clamp01((now - glintAt) / (float) GLINT_MS);
                float rot = -70 + 220 * bezier(.3f, .6f, .3f, 1, p);
                float ga = p < .8f ? 1 : (1 - p) / .2f;
                glint.setAlpha(Math.round(255 * ga));
                c.save();
                c.rotate(rot - 90, CX, CY);
                c.drawCircle(CX, CY, 62, glint);
                c.restore();
                if (p >= 1) glintAt = -1; else more = true;
            }
            c.drawCircle(CX, CY + 2, DISC + 1, discShadow);
            c.drawCircle(CX, CY, DISC, discDull);
            if (e > .01f) {
                discLit.setAlpha(Math.round(255 * clamp01(el / FOCUS_MS)));
                c.drawCircle(CX, CY, DISC, discLit);
            }
            if (glyph.has()) {
                glyph.draw(c, CX - 20, CY - 20, 40, icon);
            } else if (realIcon != null) {
                c.save();
                c.clipPath(clip);
                realIcon.setBounds(Math.round(CX - DISC), Math.round(CY - DISC), Math.round(CX + DISC), Math.round(CY + DISC));
                realIcon.setAlpha(Math.round(255 * (.62f + .38f * e)));
                realIcon.draw(c);
                c.restore();
            }
            c.restore();
            c.restore();

            tNum.setColor(Ui.lerpColor(alpha(B3, .55f), B3, e));
            c.drawText(num, CX + 4, 22, tNum);
            tName.setColor(Ui.lerpColor(alpha(KREM, .6f), KREM, e));
            c.drawText(name, CX, 216, tName);
            if (ruleP > .01f) {
                c.save();
                c.scale(ruleP, 1, CX, 0);
                c.drawRect(CX - 60, 226, CX + 60, 228, rule);
                c.restore();
            }
            if (noteA > .01f) {
                tNote.setAlpha(Math.round(255 * noteA));
                c.drawText(note, CX, 256, tNote);
            }
            c.restore();
            if (more) postInvalidateOnAnimation();
        }
    }

    // ================================================================== an ivory piano key
    static final class Key extends View {
        static final float W = 148, H = 88;
        private static Bitmap glowBmp;
        final String id;
        private final String label;
        private final Painter glyph = new Painter();
        private final Paint rest = fill(0xFF000000), lit = fill(0xFF000000), edge = fill(0xFF5E5648), edgeOn = fill(0xFFCDBE9E),
                topLine = fill(0x66000000), topShade = fill(0xFF000000), side = fill(0x80000000), ring = stroke(B3, 3), pGlow = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint icon = stroke(KEY_INK, 1.9f);
        private final TextPaint tLabel;
        private final Path shape = new Path();
        private final RectF rf = new RectF();
        private float t;
        private ValueAnimator anim;

        Key(Context c, String id, String label) {
            super(c);
            this.id = id;
            this.label = label;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Ufuk.Glyph g = keyGlyph(id);
            if (g != null) glyph.set(g, 30);
            else if (Ufuk.glyph(id) != null) glyph.set(Ufuk.glyph(id), 24);
            rest.setShader(new LinearGradient(0, 0, 0, H, new int[]{0xFF4A443B, 0xFF7A7163, 0xFF8A806E}, new float[]{0, .34f, 1}, Shader.TileMode.CLAMP));
            lit.setShader(new LinearGradient(0, 0, 0, H, new int[]{0xFFC9BB9C, 0xFFF6EBD3, 0xFFFFF6E3}, new float[]{0, .26f, 1}, Shader.TileMode.CLAMP));
            topShade.setShader(new LinearGradient(0, 0, 0, 16, 0x8C5A3C14, 0x005A3C14, Shader.TileMode.CLAMP));
            shape.addRoundRect(new RectF(0, 0, W, H), new float[]{0, 0, 0, 0, 7, 7, 7, 7}, Path.Direction.CW);
            tLabel = text(c, "manrope", 800, 24, KEY_INK);
            tLabel.setTextAlign(Paint.Align.CENTER);
            ensureGlow();
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(KEY_MS);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        private static synchronized void ensureGlow() {
            if (glowBmp != null) return;
            glowBmp = Bitmap.createBitmap((int) W + 140, (int) H + 140, Bitmap.Config.ARGB_8888);
            Paint p = fill(0x73FFC878);
            p.setMaskFilter(new BlurMaskFilter(40, BlurMaskFilter.Blur.NORMAL));
            new Canvas(glowBmp).drawRoundRect(70, 70, 70 + W, 70 + H, 7, 7, p);
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            if (t > .01f) {
                pGlow.setAlpha(Math.round(255 * t));
                c.drawBitmap(glowBmp, -70, -70 + 2 * t, pGlow);
            }
            c.translate(0, 2 * t);   // the key goes down
            c.save();
            c.clipPath(shape);
            c.drawRect(0, 0, W, H, rest);
            c.drawRect(0, H - 6, W, H, edge);
            c.drawRect(0, 0, W, 1, topLine);
            c.drawRect(W - 1, 0, W, H, side);
            if (t > .01f) {
                int a = Math.round(255 * t);
                lit.setAlpha(a);
                c.drawRect(0, 0, W, H, lit);
                edgeOn.setAlpha(a);
                c.drawRect(0, H - 3, W, H, edgeOn);
                topShade.setAlpha(a);
                c.drawRect(0, 0, W, 16, topShade);
            }
            c.restore();
            if (t > .01f) {
                ring.setAlpha(Math.round(255 * t));
                rf.set(-1.5f, -1.5f, W + 1.5f, H + 1.5f);
                c.drawRoundRect(rf, 8, 8, ring);
            }
            glyph.draw(c, 61, 10, 26, icon);
            c.drawText(label, W / 2, 69, tLabel);
            c.restore();
        }
    }

    /** Felt strip with a brass rail over the keys, and the black keys inside each group (none between groups). */
    static final class Keybed extends View {
        static final float H = 52;
        private final float w;
        private float[] blacks = new float[0];
        private final Paint felt = fill(0xFF000000), black = fill(0xFF000000), shadow = fill(0x5C000000), shine = fill(0x14FFFFFF), line = fill(0x99000000);
        private final RectF rf = new RectF();

        Keybed(Context c, float width) {
            super(c);
            w = width;
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            felt.setShader(new LinearGradient(0, 0, 0, 12, new int[]{B2, B1, 0xFF5A1520, 0xFF3A0C14}, new float[]{0, 2 / 12f, 3 / 12f, 1}, Shader.TileMode.CLAMP));
            black.setShader(new LinearGradient(0, 12, 0, 50, new int[]{0xFF0A0706, 0xFF1E1715, 0xFF2E2522, 0xFF0E0A09}, new float[]{0, .7f, .86f, 1}, Shader.TileMode.CLAMP));
        }

        /** x of each black key's left edge, relative to the felt's left edge. */
        void setBlacks(float[] xs) { blacks = xs; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / w;
            c.save();
            c.scale(s, s);
            c.drawRect(0, 0, w, 1, line);
            rf.set(0, 1, w, 13);
            c.drawRoundRect(rf, 3, 3, felt);
            c.drawRect(0, 9, w, 13, felt);
            for (float x : blacks) {
                rf.set(x + 1, 16, x + 53, 54);
                c.drawRoundRect(rf, 5, 5, shadow);
                rf.set(x, 12, x + 52, 50);
                c.drawRoundRect(rf, 5, 5, black);
                c.drawRect(x, 12, x + 52, 18, black);
                c.drawRect(x + 3, 46, x + 49, 48, shine);
            }
            c.restore();
        }
    }

    // ================================================================== a table candle in the hall, out of focus
    static final class Candle extends View {
        static final float SIZE = 220;
        private static Bitmap bmp;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final long phase;
        private boolean active, focused = true, visible = true;
        private final Runnable step = this::invalidate;

        Candle(Context c, long phaseMs) {
            super(c);
            phase = phaseMs;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            ensure();
        }

        private static synchronized void ensure() {
            if (bmp != null) return;
            bmp = Bitmap.createBitmap((int) SIZE, (int) SIZE, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            g.setShader(new RadialGradient(110, 110, 110, new int[]{0x8CFFC478, 0x2EFF8C3C, 0x00FF8C3C}, new float[]{0, .38f, 1}, Shader.TileMode.CLAMP));
            c.drawCircle(110, 110, 110, g);
            RadialGradient fl = new RadialGradient(0, 0, 1, new int[]{0xFFFFF4D8, 0xFFFFC870, 0x00FF963C}, new float[]{0, .45f, .75f}, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(15.6f, 33.6f);
            m.postTranslate(110, 86 + 34 * .7f);
            fl.setLocalMatrix(m);
            g.setShader(fl);
            c.drawOval(99, 86, 121, 120, g);
        }

        void setActive(boolean a) {
            if (active == a) return;
            active = a;
            if (!a) removeCallbacks(step); else invalidate();
        }

        @Override public void onWindowFocusChanged(boolean has) {
            super.onWindowFocusChanged(has);
            focused = has;
            if (!has) removeCallbacks(step); else if (active) invalidate();
        }

        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            visible = v == VISIBLE;
            if (!visible) removeCallbacks(step); else if (active) invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / SIZE;
            long now = SystemClock.uptimeMillis() + phase;
            p.setAlpha(Math.round(255 * candleAlpha(now)));
            c.save();
            c.scale(s, s);
            c.drawBitmap(bmp, 0, 0, p);
            c.restore();
            removeCallbacks(step);
            if (active && focused && visible) postDelayed(step, CANDLE_MS / 9 - (now % (CANDLE_MS / 9)) + 4);
        }
    }

    // ================================================================== the last set: house lights down, navy
    static final class Dim extends View {
        private final Paint p = new Paint(Paint.DITHER_FLAG);
        private float level, target;
        private long at = -1;

        Dim(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            RadialGradient g = new RadialGradient(0, 0, 1, 0x40040612, 0x9E03040C, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(1344, 648);
            m.postTranslate(960, 756);
            g.setLocalMatrix(m);
            p.setShader(g);
        }

        void set(boolean on, boolean animate) {
            float tgt = on ? 1 : 0;
            if (tgt == target) return;
            target = tgt;
            if (!animate) { level = tgt; at = -1; }
            else {   // continue from where the level is now
                float done = on ? level : 1 - level;
                at = SystemClock.uptimeMillis() - Math.round(done * DIM_MS);
            }
            setVisibility(level > 0 || tgt > 0 ? VISIBLE : GONE);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / 1920f;
            if (at >= 0) {
                float q = clamp01((SystemClock.uptimeMillis() - at) / (float) DIM_MS);
                level = target > 0 ? q : 1 - q;
                if (q >= 1) at = -1; else postInvalidateOnAnimation();
            }
            if (level <= .005f) { if (target == 0) setVisibility(GONE); return; }
            p.setAlpha(Math.round(255 * level));
            c.save();
            c.scale(s, s);
            c.drawRect(0, 0, 1920, 1080, p);
            c.restore();
        }
    }
}
