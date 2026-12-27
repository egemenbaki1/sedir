package app.sedir.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Anadolu (the "anadolu" skeleton): a 70s Anatolian psych-rock concert poster and a two-colour 45 sleeve on one
 * wall. A five-coloured string crosses the screen; the apps are glazed tile medallions strung on it, and the focused
 * one opens a 12-tooth kilim border that turns. The dock is a kilim band. Three prints (orange-brown, purple-mustard,
 * petrol-cream) are chosen with the Background key. Everything is measured on the 1920×1080 canvas.
 * <p>
 * Performance (2015 TV GPU): the contour ground, the kilim band, the clock, the sleeve art, the medallion borders and
 * discs are bitmaps drawn once (per print / per minute / per track). The strings live in their own view that covers
 * only the string band (1920×300), so while music plays only that band is repainted (at most 30 fps); with no music
 * they are a cached display list. The focused border turns at 20 fps inside its own 300 px view. The ground
 * "breathes" at 10 fps only while music plays and full motion is allowed. Everything stops in the background.
 */
final class Anadolu {
    private Anadolu() { }

    // ------------------------------------------------------------------ prints (paper + inks)
    static final int ZEMIN = 0, TON1 = 1, TON2 = 2, KREM = 3, HARDAL = 4, TURUNCU = 5, KIREMIT = 6, VURGU = 7,
            SIR1 = 8, SIR2 = 9, KILIM = 10, KILIM2 = 11, KAPAK = 12, KAPAK_MUR = 13, KAPAK_SANAT = 14, KAPAK_SANAT2 = 15, ODAK_YAZI = 16;

    static final int[][] BASKI = {
            // turuncu-kahve
            {0xFF241009, 0xFF2D140B, 0xFF371A0E, 0xFFF4E4C1, 0xFFD9A21B, 0xFFE8641E, 0xFFB8401F, 0xFF2A7A7A,
             0xFF2B8088, 0xFF123F45, 0xFF5E200F, 0xFF4A180B, 0xFFD9A21B, 0xFF2A120A, 0xFFB8401F, 0xFFE8641E, 0xFF241009},
            // mor-hardal
            {0xFF1C0D22, 0xFF24112C, 0xFF2D1636, 0xFFF3E3C4, 0xFFE0AE2A, 0xFFEE7A2B, 0xFFC04A63, 0xFF8A5CB0,
             0xFF6E3E8C, 0xFF2A1238, 0xFF3A1846, 0xFF2C1036, 0xFF7A3E95, 0xFFF3E3C4, 0xFFE0AE2A, 0xFFEE7A2B, 0xFF1C0D22},
            // petrol-krem
            {0xFF0B2427, 0xFF0F2D31, 0xFF14373B, 0xFFF2E6CC, 0xFFDDA83A, 0xFFE06A2C, 0xFFB54A2A, 0xFF4FA39C,
             0xFFA5462A, 0xFF4A1A0C, 0xFF11393C, 0xFF0C2C2F, 0xFFF2E6CC, 0xFF0B2427, 0xFF1F6E6E, 0xFFE06A2C, 0xFF0B2427},
    };

    static String[] baskiNames() {
        return new String[]{L.t("Turuncu-kahve", "Orange-brown"), L.t("Mor-hardal", "Purple-mustard"), L.t("Petrol-krem", "Petrol-cream")};
    }

    static int clampBaski(int v) { return ((v % BASKI.length) + BASKI.length) % BASKI.length; }

    static int nextBaski(int v) { return clampBaski(v + 1); }

    /** The print on screen now; panels read it too. */
    static int baski;

    static int col(int idx) { return BASKI[clampBaski(baski)][idx]; }

    /** a·f + b·(1−f), like CSS color-mix(in srgb, a f, b). */
    static int mix(int a, int b, float f) {
        f = Math.max(0, Math.min(1, f));
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (Math.round(aa * f + ba * (1 - f)) << 24) | (Math.round(ar * f + br * (1 - f)) << 16)
                | (Math.round(ag * f + bg * (1 - f)) << 8) | Math.round(ab * f + bb * (1 - f));
    }

    static int alpha(int c, float a) { return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0x00FFFFFF); }

    // ------------------------------------------------------------------ the string (pure geometry, unit-tested)
    /** Medallion nodes (the string passes through them); names sit on one common baseline. */
    static final float[] NODE_X = {360, 660, 960, 1260, 1560}, NODE_Y = {628, 654, 624, 652, 630};
    static final float NAME_TOP = 772, BAND_TOP = 500, BAND_H = 300;
    static final float[] XS = {-120, 360, 660, 960, 1260, 1560, 2040}, YS = {716, 628, 654, 624, 652, 630, 580};
    static final float TEL_STEP = 16, TEL_W = 22, TEL_GAP = 24;
    static final int TELS = 5;

    static int segOf(float x) {
        int i = 0;
        while (i < XS.length - 2 && x > XS[i + 1]) i++;
        return i;
    }

    static float segT(float x) {
        int i = segOf(x);
        return (x - XS[i]) / (XS[i + 1] - XS[i]);
    }

    /** Catmull-Rom through the nodes: the string's centre line. */
    static float baseY(float x) {
        int i = segOf(x);
        float p0 = YS[Math.max(0, i - 1)], p1 = YS[i], p2 = YS[i + 1], p3 = YS[Math.min(YS.length - 1, i + 2)];
        float t = (x - XS[i]) / (XS[i + 1] - XS[i]);
        return 0.5f * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t);
    }

    /** Standing wave of string k: zero at the medallions, 7–13 px between them, each string in its own phase. */
    static float wave(int k, float x, float phase) {
        int i = segOf(x);
        float t = (x - XS[i]) / (XS[i + 1] - XS[i]);
        return (7 + k * 1.6f) * (float) Math.sin(Math.PI * t) * (float) Math.sin(phase * (1 + (i % 2) * 0.18f) + k * 0.55f);
    }

    /** Phase step per frame so the period stays ≈3 s (0.105 rad at 30 fps). */
    static float phaseStep(int fps) { return 0.105f * 30f / Math.max(1, fps); }

    /** The ground's breath (0..1..0 every 7.5 s, ease-in-out). */
    static float breath(long ms) {
        double p = (ms % 7500L) / 7500.0;
        return (float) ((1 - Math.cos(2 * Math.PI * p)) / 2);
    }

    /** CSS cubic-bezier(x1,y1,x2,y2) at x (0..1), solved by Newton steps; no allocation. */
    static float bez(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        float t = x;
        for (int n = 0; n < 8; n++) {
            float cx = 3 * x1 * t * (1 - t) * (1 - t) + 3 * x2 * t * t * (1 - t) + t * t * t - x;
            float d = 3 * x1 * (1 - t) * (1 - t) + 6 * (x2 - x1) * t * (1 - t) + 3 * (1 - x2) * t * t;
            if (Math.abs(cx) < 1e-4f || d == 0) break;
            t = Math.max(0, Math.min(1, t - cx / d));
        }
        return 3 * y1 * t * (1 - t) * (1 - t) + 3 * y2 * t * t * (1 - t) + t * t * t;
    }

    /** Border opening: −15°→0° and 0.97→1.08 on (.16,.9,.24,1). */
    static float borderAngle(float e) { return -15f * (1 - e); }

    static float borderScale(float e) { return 0.97f + 0.11f * e; }

    // ------------------------------------------------------------------ fonts
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    /** Shrikhand (display), Fraunces SOFT 100 (text) and Fraunces italic WONK 1 (the date). */
    static Typeface font(Context c, String name, int weight) {
        String key = name + "@" + weight;
        Typeface t = FONTS.get(key);
        if (t != null) return t;
        String file = name.equals("shrikhand") ? "shrikhand" : name.equals("italic") ? "fraunces_italic" : "fraunces";
        String axes = name.equals("shrikhand") ? null : "'wght' " + weight + ", 'SOFT' 100, 'WONK' " + (name.equals("italic") ? 1 : 0) + ", 'opsz' 36";
        try {
            Typeface.Builder b = new Typeface.Builder(c.getAssets(), "fonts/" + file + ".ttf");
            if (axes != null) b.setFontVariationSettings(axes);
            t = b.build();
        } catch (Exception e) { t = null; }
        if (t == null) t = Typeface.SERIF;
        FONTS.put(key, t);
        return t;
    }

    private static TextPaint text(Context c, String font, int weight, float size) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(font(c, font, weight));
        p.setTextSize(size);
        return p;
    }

    private static Paint fill() { return new Paint(Paint.ANTI_ALIAS_FLAG); }

    private static Paint stroke(float w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    /** The offset-print halftone: dots of {@code r} every {@code step} px. */
    private static Shader tram(int step, float r, int color) {
        Bitmap b = Bitmap.createBitmap(step, step, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = fill();
        p.setColor(color);
        c.drawCircle(2, 2, r, p);
        return new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    /** Something that runs a loop and must stop when the home screen is in the background. */
    interface Animated { void setActive(boolean a); }

    // ================================================================== the ground: contours + kilim band
    static final class Scene extends View {
        private Bitmap ground, prevGround, kilim;
        private int shownBaski = -1;
        private boolean night, shownNight;
        private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG), pFade = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Matrix mx = new Matrix();
        private long fadeAt = -1;
        private boolean active, focused = true, visible = true, playing;
        final boolean fullMotion;
        private final List<Animated> riders = new ArrayList<>();
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            MotionBudget.Mode m = MotionBudget.Mode.FULL;
            try { m = new MotionBudget().currentMode(c); } catch (Exception ignored) { }
            fullMotion = m == MotionBudget.Mode.FULL;
        }

        void ride(Animated a) { riders.add(a); a.setActive(active && focused && visible); }

        void setBaski(int v, boolean fade) {
            v = clampBaski(v);
            if (v == shownBaski && night == shownNight && ground != null) return;
            baski = v;
            if (prevGround != null) { prevGround.recycle(); prevGround = null; }
            if (fade && ground != null) { prevGround = ground; fadeAt = SystemClock.uptimeMillis(); }
            else if (ground != null) ground.recycle();
            ground = makeGround(v, night);
            if (kilim != null && v != shownBaski) { kilim.recycle(); kilim = null; }
            if (kilim == null) kilim = makeKilim(v);
            shownBaski = v;
            shownNight = night;
            invalidate();
        }

        /** Night (the lamp is low): only the ground darkens; strings, type and medallions stay at full strength. */
        void setNight(boolean n) {
            if (n == night) return;
            night = n;
            setBaski(shownBaski < 0 ? baski : shownBaski, true);
        }

        void setPlaying(boolean p) {
            if (p == playing) return;
            playing = p;
            invalidate();
        }

        void setActive(boolean a) { active = a; changed(); }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; changed(); }

        @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); visible = v == VISIBLE; changed(); }

        private void changed() {
            boolean run = active && focused && visible;
            if (!run) removeCallbacks(frame);
            else invalidate();
            for (Animated a : riders) a.setActive(run);
        }

        private boolean running() { return active && focused && visible; }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / 1920f;
            if (s <= 0 || ground == null) return;
            long now = SystemClock.uptimeMillis();
            c.save();
            c.scale(s, s);
            boolean breathe = playing && fullMotion && running();
            float b = breathe ? breath(now) : 0;
            if (b > 0.001f) {
                c.drawColor(col(ZEMIN));
                mx.setScale(1 + 0.018f * b, 1 + 0.018f * b, 1590, 250);
                mx.postRotate(0.6f * b, 1590, 250);
                c.drawBitmap(ground, mx, pBmp);
            } else c.drawBitmap(ground, 0, 0, null);
            boolean fading = false;
            if (prevGround != null && fadeAt >= 0) {
                float f = (now - fadeAt) / 600f;
                if (f >= 1) { prevGround.recycle(); prevGround = null; fadeAt = -1; }
                else { pFade.setAlpha(Math.round(255 * (1 - f))); c.drawBitmap(prevGround, 0, 0, pFade); fading = true; }
            }
            if (kilim != null) c.drawBitmap(kilim, 0, 828, null);
            c.restore();
            if (fading && running()) postOnAnimationDelayed(frame, Motion.frameMs(33));
            else if (breathe) postOnAnimationDelayed(frame, Motion.frameMs(100));   // a slow breath: 10 fps is enough
        }

        private static Bitmap makeGround(int v, boolean night) {
            int[] P = BASKI[v];
            Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(P[ZEMIN]);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            Path path = new Path();
            int k = 0;
            for (int R = 1500; R > 40; R -= 52, k++) {
                path.rewind();
                for (int a = 0; a <= 360; a += 4) {
                    double t = Math.toRadians(a);
                    double r = R * (1 + 0.07 * Math.sin(3 * t + R / 260.0) + 0.035 * Math.sin(5 * t - R / 170.0) + 0.02 * Math.sin(8 * t + R / 90.0));
                    float x = (float) (1590 + r * Math.cos(t)), y = (float) (250 + r * 0.82 * Math.sin(t));
                    if (a == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                p.setColor(k % 2 == 1 ? P[TON1] : P[TON2]);
                c.drawPath(path, p);
            }
            Paint dots = new Paint();
            dots.setShader(tram(5, 1.25f, 0x12000000));
            c.drawRect(0, 0, 1920, 1080, dots);
            if (night) c.drawColor(0x61050200);   // #050200 at 38 %, like the approved draft
            return b;
        }

        /** The kilim band from y 828 down: wolf-mouth teeth, a water-path zigzag, weft lines and fringe triangles. */
        private static Bitmap makeKilim(int v) {
            int[] P = BASKI[v];
            Bitmap b = Bitmap.createBitmap(1920, 252, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(P[KILIM]);
            c.drawRect(0, 14, 1920, 252, p);
            p.setColor(alpha(P[KILIM2], .5f));
            for (int y = 18; y < 252; y += 5) c.drawRect(0, y, 1920, y + 2, p);
            Path t = new Path();
            for (int x = 0; x < 1920; x += 48) {
                t.rewind();
                t.moveTo(x, 14); t.lineTo(x, 22); t.lineTo(x + 8, 22); t.lineTo(x + 8, 30); t.lineTo(x + 16, 30); t.lineTo(x + 16, 38);
                t.lineTo(x + 32, 38); t.lineTo(x + 32, 30); t.lineTo(x + 40, 30); t.lineTo(x + 40, 22); t.lineTo(x + 48, 22); t.lineTo(x + 48, 14);
                t.close();
                p.setColor(P[ZEMIN]);
                c.drawPath(t, p);
                diamond(t, x + 48, 22, 4);
                p.setColor(P[HARDAL]);
                c.drawPath(t, p);
            }
            Paint z = stroke(3);
            z.setStrokeCap(Paint.Cap.BUTT);
            z.setStrokeJoin(Paint.Join.MITER);
            z.setColor(P[TURUNCU]);
            t.rewind();
            t.moveTo(0, 6);
            for (int j = 0; j <= 160; j++) t.lineTo(j * 12, j % 2 == 1 ? 2 : 10);
            c.drawPath(t, z);
            // fringe at y 1052..1080
            p.setColor(P[KILIM2]);
            c.drawRect(0, 224, 1920, 252, p);
            for (int x = 0; x < 1920; x += 24) {
                t.rewind();
                t.moveTo(x, 252); t.lineTo(x + 12, 234); t.lineTo(x + 24, 252); t.close();
                p.setColor(alpha((x / 24) % 2 == 1 ? P[KIREMIT] : P[HARDAL], .85f));
                c.drawPath(t, p);
            }
            Paint dots = new Paint();
            dots.setShader(tram(5, 1.25f, 0x12000000));
            c.drawRect(0, 14, 1920, 252, dots);
            return b;
        }
    }

    static void diamond(Path t, float cx, float cy, float r) {
        t.rewind();
        t.moveTo(cx, cy - r); t.lineTo(cx + r, cy); t.lineTo(cx, cy + r); t.lineTo(cx - r, cy); t.close();
    }

    // ================================================================== the five-coloured string (own view: the band only)
    static final class Teller extends View implements Animated {
        static final int FPS = 30;
        private static final int TEL_COL[] = {KREM, HARDAL, TURUNCU, KIREMIT, VURGU};
        private final int n;
        private final float[] xs, base, sinT;
        private final int[] seg;
        private final Path[] paths = new Path[TELS];
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float phase;
        private boolean playing, run;
        boolean vibrate = true;
        private final Runnable frame = this::invalidate;

        Teller(Context c) {
            super(c);
            n = (int) ((2040 - -120) / TEL_STEP) + 1;
            xs = new float[n]; base = new float[n]; sinT = new float[n]; seg = new int[n];
            for (int j = 0; j < n; j++) {
                float x = -120 + j * TEL_STEP;
                xs[j] = x;
                base[j] = baseY(x) - BAND_TOP;
                seg[j] = segOf(x);
                sinT[j] = (float) Math.sin(Math.PI * segT(x));
            }
            for (int k = 0; k < TELS; k++) paths[k] = new Path();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(TEL_W);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStrokeJoin(Paint.Join.ROUND);
            build(false);
        }

        void setPlaying(boolean pl) {
            if (pl == playing) return;
            playing = pl;
            if (!pl) build(false);
            invalidate();
        }

        @Override public void setActive(boolean a) {
            run = a;
            if (!a) removeCallbacks(frame);
            else if (playing) invalidate();
        }

        private void build(boolean moving) {
            for (int k = 0; k < TELS; k++) {
                Path path = paths[k];
                path.rewind();
                float off = (k - 2) * TEL_GAP;
                float s0 = (float) Math.sin(phase + k * 0.55f), s1 = (float) Math.sin(phase * 1.18f + k * 0.55f);
                float amp = 7 + k * 1.6f;
                for (int j = 0; j < n; j++) {
                    float a = moving ? amp * sinT[j] * (seg[j] % 2 == 0 ? s0 : s1) : 0;
                    float y = base[j] + off + a;
                    if (j == 0) path.moveTo(xs[j], y); else path.lineTo(xs[j], y);
                }
            }
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / 1920f;
            if (s <= 0) return;
            boolean moving = playing && run && vibrate;
            if (moving) { phase += phaseStep(FPS); build(true); }
            c.save();
            c.scale(s, s);
            for (int k = 0; k < TELS; k++) {
                p.setColor(col(TEL_COL[k]));
                c.drawPath(paths[k], p);
            }
            c.restore();
            if (moving) postOnAnimationDelayed(frame, 1000 / FPS);
        }
    }

    // ================================================================== the warm light behind the focused medallion
    static final class Isik extends View {
        static final float SIZE = 380;
        private final Paint p = new Paint(Paint.DITHER_FLAG);
        private int shown = -1;

        Isik(Context c) { super(c); }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / SIZE;
            if (shown != baski) {
                shown = baski;
                int o = col(TURUNCU);
                p.setShader(new RadialGradient(SIZE / 2, SIZE / 2, SIZE / 2, new int[]{alpha(o, .42f), alpha(o, .21f), alpha(o, 0)},
                        new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
            }
            c.save();
            c.scale(s, s);
            c.drawCircle(SIZE / 2, SIZE / 2, SIZE / 2, p);
            c.restore();
        }
    }

    // ================================================================== clock on an arc + date
    static final class Saat extends View {
        static final float W = 960, H = 460;
        private final TextPaint tp, dp;
        private final Path arc = new Path();
        private final float arcLen;
        private Bitmap bmp;
        private String hm = "", day = "", rest = "";
        private int shownBaski = -1;

        Saat(Context c) {
            super(c);
            tp = text(c, "shrikhand", 400, 262);
            tp.setLetterSpacing(4f / 262f);
            tp.setStrokeJoin(Paint.Join.ROUND);
            dp = text(c, "italic", 600, 46);
            arc.moveTo(20, 318);
            arc.quadTo(470, 238, 940, 318);
            arcLen = new PathMeasure(arc, false).getLength();
        }

        void set(String hhmm, String dayName, String dateRest) {
            if (hhmm.equals(hm) && dayName.equals(day) && dateRest.equals(rest) && shownBaski == baski && bmp != null) return;
            hm = hhmm; day = dayName; rest = dateRest;
            redraw();
        }

        void refresh() { if (shownBaski != baski) redraw(); }

        private void redraw() {
            shownBaski = baski;
            if (bmp == null) bmp = Bitmap.createBitmap((int) W, (int) H, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(0);
            Canvas c = new Canvas(bmp);
            float off = (arcLen - tp.measureText(hm)) / 2f;
            // five layers: mustard / paper / orange / paper strokes, then the cream letters (thinned echo)
            float[] w = {42, 32, 20, 10, 0};
            int[] cl = {col(HARDAL), col(ZEMIN), col(TURUNCU), col(ZEMIN), col(KREM)};
            for (int i = 0; i < 5; i++) {
                tp.setStyle(w[i] > 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.FILL);
                tp.setStrokeWidth(w[i]);
                tp.setColor(cl[i]);
                c.drawTextOnPath(hm, arc, off, 0, tp);
            }
            dp.setColor(col(HARDAL));
            float x = 54, y = 434;
            c.drawText(day, x, y, dp);
            x += dp.measureText(day) + 18 + 8.5f;
            Paint d = fill();
            d.setColor(col(TURUNCU));
            Path dm = new Path();
            diamond(dm, x, y - 15, 8.5f);
            c.drawPath(dm, d);
            c.drawText(rest, x + 8.5f + 18, y, dp);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            if (bmp == null) return;
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            c.drawBitmap(bmp, 0, 0, null);
            c.restore();
        }
    }

    // ================================================================== weather: a poster's info block, no box
    static final class Hava extends View {
        static final float W = 440, H = 300;
        private final TextPaint big, desc, dayP, dayV;
        private final Paint sun = fill(), ring = stroke(4), cloud = fill(), cloudLine = stroke(4), inner = stroke(3), rule = fill();
        private final Path cloudPath = new Path(), innerPath = new Path();
        private String temp = "--°", d1 = "", d2 = "";
        private final String[] dn = {"", "", ""}, dv = {"", "", ""};
        private boolean sunOnly;
        private float dotX, d2X;
        /** Room for the YouTube mini screen on the right: the condition without the town, two days. */
        boolean narrow;

        Hava(Context c) {
            super(c);
            big = text(c, "shrikhand", 400, 118);
            desc = text(c, "fraunces", 600, 30);
            dayP = text(c, "fraunces", 600, 26);
            dayV = text(c, "shrikhand", 400, 40);
            ring.setStrokeCap(Paint.Cap.BUTT);
            ring.setPathEffect(new DashPathEffect(new float[]{6, 5}, 0));
            Ufuk.Svg.append(cloudPath, "M18 82 h58 a16 16 0 0 0 -4 -31 a22 22 0 0 0 -41 4 a14 14 0 0 0 -13 27z");
            Ufuk.Svg.append(innerPath, "M26 74 h46 a9 9 0 0 0 -3 -17");
        }

        void setNow(String t, String description) {
            temp = t == null || t.isEmpty() ? "--°" : t;
            String s = description == null ? "" : description.trim();
            int i = s.indexOf('·');
            d1 = i >= 0 ? s.substring(0, i).trim() : s;
            d2 = i >= 0 ? s.substring(i + 1).trim() : "";
            String low = d1.toLowerCase(L.locale());
            dotX = desc.measureText(d1 + " ");
            d2X = dotX + desc.measureText("· ");
            sunOnly = low.contains("açık") || low.contains("güneş") || low.contains("clear") || low.contains("sunny");
            invalidate();
        }

        void setDays(String[][] f) {
            for (int i = 0; i < 3 && i + 1 < f.length; i++) { dn[i] = f[i + 1][0]; dv[i] = f[i + 1][1]; }
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            c.save();
            c.translate(0, 7);
            if (sunOnly) c.translate(-10, 14);
            sun.setColor(col(HARDAL));
            c.drawCircle(62, 38, 20, sun);
            ring.setColor(col(TURUNCU));
            c.drawCircle(62, 38, 28, ring);
            if (!sunOnly) {
                cloud.setColor(col(ZEMIN));
                c.drawPath(cloudPath, cloud);
                cloudLine.setColor(col(KREM));
                c.drawPath(cloudPath, cloudLine);
                inner.setColor(col(HARDAL));
                c.drawPath(innerPath, inner);
            }
            c.restore();
            big.setColor(col(KREM));
            c.drawText(temp, 122, 96, big);
            desc.setColor(col(KREM));
            c.drawText(d1, 0, 161, desc);
            if (!d2.isEmpty() && !narrow) {
                desc.setColor(col(HARDAL));
                c.drawText("·", dotX, 161, desc);
                desc.setColor(col(KREM));
                c.drawText(d2, d2X, 161, desc);
            }
            rule.setColor(mix(col(HARDAL), col(ZEMIN), .45f));
            c.drawRect(0, 189, narrow ? 250 : 430, 191, rule);
            dayP.setColor(alpha(col(KREM), .62f));
            dayV.setColor(col(KREM));
            for (int i = 0; i < (narrow ? 2 : 3); i++) {
                float cx = i * 143.3f;
                c.drawText(dn[i], cx, 233, dayP);
                c.drawText(dv[i], cx, 284, dayV);
            }
            c.restore();
        }
    }

    // ================================================================== the 45's sleeve: music state
    static final class Kapak extends View {
        static final float PAD = 60, SIDE = 340, W = SIDE + 2 * PAD;
        private final TextPaint devir, title, idleTitle, group, small, idleSub;
        private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG), line = fill();
        private final Path dm = new Path();
        private Bitmap bmp;
        private int shownBaski = -1;
        private boolean shownIdle;
        private boolean playing;
        private String ttl = "", art = "";
        private long pos, dur;
        private StaticLayout tLayout, idleLayout;
        private String posText = "", durText = "", groupText = "";
        private int laidBaski = -1;
        private final String devirText = L.t("45 DEVİR", "45 RPM"), sideText = L.t("A YÜZÜ", "SIDE A"),
                idleText = "YouTube", idleSubText = L.t("OK · Videolar", "OK · Videos");

        Kapak(Context c) {
            super(c);
            devir = text(c, "fraunces", 800, 24);
            devir.setLetterSpacing(.06f);
            title = text(c, "shrikhand", 400, 52);
            idleTitle = text(c, "shrikhand", 400, 46);
            group = text(c, "italic", 600, 28);
            small = text(c, "fraunces", 700, 24);
            small.setFontFeatureSettings("'tnum'");
            idleSub = text(c, "fraunces", 600, 26);
        }

        void setTrack(boolean pl, String t, String a, long p, long d) {
            boolean was = playing;
            String nt = t == null ? "" : t, na = a == null ? "" : a;
            playing = pl && !nt.isEmpty();
            if (!nt.equals(ttl) || !na.equals(art) || tLayout == null) {
                ttl = nt;
                art = na;
                groupText = TextUtils.ellipsize(art, group, SIDE - 52, TextUtils.TruncateAt.END).toString();
                tLayout = layout(ttl, title);
            }
            if (p / 1000 != pos / 1000 || d != dur || was != playing || posText.isEmpty()) {
                posText = fmt(p);
                durText = fmt(d);
            }
            pos = p;
            dur = d;
            invalidate();
        }

        private void ensure() {
            boolean idle = !playing;
            if (bmp != null && shownBaski == baski && shownIdle == idle) return;
            shownBaski = baski;
            shownIdle = idle;
            if (bmp == null) bmp = Bitmap.createBitmap((int) W, (int) W, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(0);
            Canvas c = new Canvas(bmp);
            Paint sh = fill();
            sh.setColor(0x73000000);
            sh.setMaskFilter(new BlurMaskFilter(22, BlurMaskFilter.Blur.NORMAL));
            c.drawRect(PAD + 6, PAD + 22, PAD + SIDE - 6, PAD + SIDE + 10, sh);
            c.save();
            c.translate(PAD, PAD);
            c.clipRect(0, 0, SIDE, SIDE);
            c.drawColor(col(KAPAK));
            Bitmap artB = Bitmap.createBitmap((int) SIDE, (int) SIDE, Bitmap.Config.ARGB_8888);
            Canvas a = new Canvas(artB);
            Paint p = fill();
            Paint st = stroke(5);
            Path path = new Path();
            for (int R = 230, k = 0; R > 16; R -= 22, k++) {
                path.rewind();
                for (int g = 0; g <= 360; g += 5) {
                    double t = Math.toRadians(g);
                    double r = R * (1 + 0.09 * Math.sin(4 * t + R / 60.0) + 0.04 * Math.sin(7 * t));
                    float x = (float) (272 + r * Math.cos(t)), y = (float) (46 + r * 0.78 * Math.sin(t));
                    if (g == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                p.setColor(k % 2 == 0 ? col(KAPAK_SANAT) : col(KAPAK));
                a.drawPath(path, p);
            }
            // misregistered second plate, 4 px off, multiplied
            st.setColor(col(KAPAK_SANAT2));
            st.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
            a.save();
            a.translate(4, 3);
            for (int R = 230, k = 0; R > 16; R -= 22, k++) {
                if (k % 3 != 1) continue;
                path.rewind();
                for (int g = 0; g <= 360; g += 5) {
                    double t = Math.toRadians(g);
                    double r = R * (1 + 0.09 * Math.sin(4 * t + R / 60.0) + 0.04 * Math.sin(7 * t));
                    float x = (float) (272 + r * Math.cos(t)), y = (float) (46 + r * 0.78 * Math.sin(t));
                    if (g == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                a.drawPath(path, st);
            }
            a.restore();
            Paint ap = new Paint(Paint.FILTER_BITMAP_FLAG);
            ap.setAlpha(Math.round(255 * .9f * (idle ? .5f : 1f)));
            c.drawBitmap(artB, 0, 0, ap);
            artB.recycle();
            Paint dots = new Paint();
            dots.setShader(tram(6, 1.4f, 0x29000000));
            c.drawRect(0, 0, SIDE, SIDE, dots);
            c.restore();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            ensure();
            c.save();
            c.scale(s, s);
            c.drawBitmap(bmp, 0, 0, pBmp);
            c.translate(PAD, PAD);
            int ink = col(KAPAK_MUR);
            devir.setColor(ink);
            c.drawText(devirText, 26, 46, devir);
            c.drawText(sideText, SIDE - 26 - devir.measureText(sideText), 46, devir);
            title.setColor(ink);
            idleTitle.setColor(ink);
            if (laidBaski != baski || idleLayout == null) {   // StaticLayout keeps the paint, the colour follows it
                laidBaski = baski;
                idleLayout = layout(idleText, idleTitle);
            }
            if (!playing) {
                float top = 318 - 26 - 10 - idleLayout.getHeight();
                c.save(); c.translate(26, top); idleLayout.draw(c); c.restore();
                idleSub.setColor(ink);
                c.drawText(idleSubText, 26, 312, idleSub);
            } else {
                boolean bar = dur > 0;
                float bottom = 318;
                if (bar) {
                    small.setColor(ink);
                    String a = posText, b = durText;
                    float y = bottom - 6;
                    c.drawText(a, 26, y, small);
                    float bw = small.measureText(b);
                    c.drawText(b, SIDE - 26 - bw, y, small);
                    float x0 = 26 + small.measureText(a) + 14, x1 = SIDE - 26 - bw - 14, ly = y - 9;
                    line.setColor(alpha(ink, .3f));
                    c.drawRect(x0, ly - 2, x1, ly + 2, line);
                    float f = Math.max(0, Math.min(1, pos / (float) dur)), xe = x0 + (x1 - x0) * f;
                    line.setColor(ink);
                    c.drawRect(x0, ly - 2, xe, ly + 2, line);
                    diamond(dm, xe, ly, 9.9f);
                    c.drawPath(dm, line);
                    bottom -= 44;
                }
                group.setColor(ink);
                c.drawText(groupText, 26, bottom - 8, group);
                bottom -= 44;
                if (tLayout == null) tLayout = layout(ttl, title);
                c.save(); c.translate(26, bottom - tLayout.getHeight()); tLayout.draw(c); c.restore();
            }
            c.restore();
        }

        private StaticLayout layout(String s, TextPaint p) {
            return StaticLayout.Builder.obtain(s, 0, s.length(), p, (int) (SIDE - 52))
                    .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0, 0.98f)
                    .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
        }

        private static String fmt(long ms) {
            long s = Math.max(0, ms / 1000);
            return String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60);
        }
    }

    // ================================================================== ☰ : a small octagon
    static final class Menu extends View {
        static final float W = 64;
        private final Paint f = fill(), s = stroke(2.5f), l = stroke(3.2f);
        private final Path oct = new Path();
        private float t;
        private ValueAnimator anim;

        Menu(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            float[] pts = {20, 2, 44, 2, 62, 20, 62, 44, 44, 62, 20, 62, 2, 44, 2, 20};
            oct.moveTo(pts[0], pts[1]);
            for (int i = 2; i < pts.length; i += 2) oct.lineTo(pts[i], pts[i + 1]);
            oct.close();
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(180);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float k = getWidth() / W;
            c.save();
            c.scale(k, k);
            f.setColor(mix(col(TURUNCU), col(TON2), t));
            c.drawPath(oct, f);
            s.setColor(mix(col(KREM), mix(col(HARDAL), col(ZEMIN), .7f), t));
            c.drawPath(oct, s);
            l.setColor(mix(col(ODAK_YAZI), col(KREM), t));
            c.drawLine(20, 23, 44, 23, l);
            c.drawLine(20, 32, 44, 32, l);
            c.drawLine(20, 41, 44, 41, l);
            c.restore();
        }
    }

    // ================================================================== a medallion strung on the string
    static final class Madalyon extends View implements Animated {
        static final float W = 300, CX = 150, CY = 135, B = 256;
        private static final Bitmap[][] BORDERS = new Bitmap[BASKI.length][2];
        private static final Bitmap[] DISKS = new Bitmap[BASKI.length];
        private final String label;
        private final Path icon = new Path(), iconFill = new Path();
        private final boolean hasGlyph;
        private final Drawable realIcon;
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG), bant = stroke(12), cember = stroke(4), nokta = stroke(4),
                iconS = stroke(2.1f), iconF = fill();
        private final TextPaint name;
        private String shown;
        private final float nameBase;
        private float t, spin;
        private long spinAt = -1;
        private boolean run, pressed;
        private ValueAnimator anim;
        boolean edgeL, edgeR, rotate = true;
        Runnable onFocused;
        private final Runnable frame = this::invalidate;

        /** {@code top} is the view's top on the 1080 canvas, so the name lands on the common baseline. */
        Madalyon(Context c, String pkg, String label, Drawable appIcon, float top) {
            super(c);
            this.label = label;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            hasGlyph = glyphFor(pkg, icon, iconFill);
            Ufuk.Glyph g = hasGlyph ? null : Ufuk.glyph(pkg);
            glyph.set(g);
            realIcon = !hasGlyph && g == null ? appIcon : null;
            bant.setStrokeCap(Paint.Cap.BUTT);
            cember.setStrokeCap(Paint.Cap.BUTT);
            nokta.setPathEffect(new DashPathEffect(new float[]{.1f, 11.2f}, 0));
            name = text(c, "fraunces", 650, 30);
            name.setTextAlign(Paint.Align.CENTER);
            shown = TextUtils.ellipsize(label, name, W - 4, TextUtils.TruncateAt.END).toString();
            nameBase = NAME_TOP + 29 - top;
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(has ? 520 : 300);
                anim.setInterpolator(null);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                spinAt = -1;
                if (has && onFocused != null) onFocused.run();
            });
        }

        @Override public void setActive(boolean a) {
            run = a;
            spinAt = -1;
            if (!a) removeCallbacks(frame);
            else invalidate();
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if ((code == KeyEvent.KEYCODE_DPAD_LEFT && edgeL) || (code == KeyEvent.KEYCODE_DPAD_RIGHT && edgeR)) push(this, code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                pressed = true;
                invalidate();
                postDelayed(() -> { pressed = false; invalidate(); }, 140);
            }
            return super.onKeyDown(code, e);
        }

        private static Bitmap border(boolean bright) {
            int v = clampBaski(baski);
            Bitmap b = BORDERS[v][bright ? 1 : 0];
            if (b != null) return b;
            b = Bitmap.createBitmap((int) B, (int) B, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.translate(B / 2, B / 2);
            Path tooth = new Path();
            Ufuk.Svg.append(tooth, "M-17 -88 V-96 H-11 V-104 H-5 V-113 H5 V-104 H11 V-96 H17 V-88Z");
            Path ek = new Path();
            Ufuk.Svg.append(ek, "M0 -104 L5 -98 L0 -92 L-5 -98Z");
            Paint p = fill();
            int t0 = bright ? col(HARDAL) : mix(col(HARDAL), col(ZEMIN), .92f);
            int t1 = bright ? col(TURUNCU) : col(KIREMIT);
            int e = bright ? col(KREM) : mix(col(KREM), col(ZEMIN), .30f);
            for (int k = 0; k < 12; k++) {
                c.save(); c.rotate(k * 30);
                p.setColor(k % 2 == 0 ? t0 : t1);
                c.drawPath(tooth, p);
                c.restore();
                c.save(); c.rotate(k * 30 + 15);
                p.setColor(e);
                c.drawPath(ek, p);
                c.restore();
            }
            BORDERS[v][bright ? 1 : 0] = b;
            return b;
        }

        private static Bitmap disk() {
            int v = clampBaski(baski);
            Bitmap b = DISKS[v];
            if (b != null) return b;
            b = Bitmap.createBitmap(176, 176, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.translate(88, 88);
            Paint p = fill();
            p.setShader(new RadialGradient(-19.7f, -29.5f, 123, col(SIR1), col(SIR2), Shader.TileMode.CLAMP));
            c.drawCircle(0, 0, 82, p);
            p.setShader(null);
            p.setColor(alpha(col(KREM), .40f));
            Path sirk = new Path();
            Ufuk.Svg.append(sirk, "M-52 -50 A72 72 0 0 1 22 -70 A80 80 0 0 0 -52 -50Z");
            c.drawPath(sirk, p);
            Paint r = stroke(2);
            r.setColor(alpha(col(KREM), .35f));
            c.drawCircle(0, 0, 74, r);
            DISKS[v] = b;
            return b;
        }

        /** Drops the cached borders and discs (a new skeleton build). Prints are cached side by side, so a preview is instant. */
        static void clearCache() {
            for (int v = 0; v < BASKI.length; v++) {
                for (int i = 0; i < 2; i++) { if (BORDERS[v][i] != null) BORDERS[v][i].recycle(); BORDERS[v][i] = null; }
                if (DISKS[v] != null) DISKS[v].recycle();
                DISKS[v] = null;
            }
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            long now = SystemClock.uptimeMillis();
            float e = bez(.16f, .9f, .24f, 1f, t);
            float ed = bez(.2f, .8f, .2f, 1f, Math.min(1, t * 520f / 220f));
            boolean spinning = t >= 1 && run && rotate && isFocused();
            if (spinning) {
                if (spinAt >= 0) spin = (spin + (now - spinAt) * 0.0045f) % 360f;
                spinAt = now;
            }
            c.save();
            c.scale(s, s);
            c.translate(CX, CY);
            bant.setColor(mix(col(KIREMIT), mix(col(KIREMIT), col(ZEMIN), .7f), e));
            c.drawCircle(0, 0, 91, bant);
            c.save();
            c.rotate(borderAngle(e) + spin);
            float bs = borderScale(e);
            c.scale(bs, bs);
            c.drawBitmap(border(false), -B / 2, -B / 2, pBmp);
            if (e > .01f) {
                pBmp.setAlpha(Math.round(255 * e));
                c.drawBitmap(border(true), -B / 2, -B / 2, pBmp);
                pBmp.setAlpha(255);
            }
            c.restore();
            cember.setColor(mix(col(KREM), mix(col(HARDAL), col(ZEMIN), .6f), e));
            c.drawCircle(0, 0, 88, cember);
            if (e > .01f) {
                nokta.setColor(alpha(col(KREM), .9f * e));
                c.drawCircle(0, 0, 95, nokta);
            }
            c.save();
            float ds = pressed ? .95f : 1 + .05f * ed;
            c.scale(ds, ds);
            c.drawBitmap(disk(), -88, -88, pBmp);
            int k = col(KREM);
            if (hasGlyph) {
                iconS.setColor(k);
                iconF.setColor(k);
                c.drawPath(icon, iconS);
                c.drawPath(iconFill, iconF);
            } else if (realIcon != null) {
                realIcon.setBounds(-48, -48, 48, 48);
                realIcon.draw(c);
            } else {
                iconS.setStrokeWidth(1.6f * 64 / 24f);
                iconS.setColor(k);
                glyph.draw(c, 0, 0, 64, iconS);
                iconS.setStrokeWidth(2.1f);
            }
            c.restore();
            c.restore();
            c.save();
            c.scale(s, s);
            name.setColor(mix(col(KREM), alpha(col(KREM), .62f), e));
            c.drawText(shown, CX, nameBase, name);
            c.restore();
            if (spinning) postOnAnimationDelayed(frame, Motion.frameMs(50));   // 4.5°/s at 20 fps
        }

        /** The draft's own line icons for the five shelf apps, in a ±32 box. */
        private static boolean glyphFor(String pkg, Path s, Path f) {
            if (pkg == null) {   // all apps: 3×3 kilim diamonds
                for (int y = -20; y <= 20; y += 20) for (int x = -20; x <= 20; x += 20) {
                    f.moveTo(x, y - 8); f.lineTo(x + 8, y); f.lineTo(x, y + 8); f.lineTo(x - 8, y); f.close();
                }
                return true;
            }
            switch (pkg) {
                case "com.google.android.youtube.tv":
                    s.addRoundRect(new RectF(-30, -21, 30, 21), 12, 12, Path.Direction.CW);
                    Ufuk.Svg.append(f, "M-8 -11 L12 0 L-8 11Z");
                    return true;
                case "com.google.android.youtube.tvmusic":
                    s.addCircle(0, 0, 28, Path.Direction.CW);
                    s.addCircle(0, 0, 12, Path.Direction.CW);
                    Ufuk.Svg.append(f, "M-4 -6 L7 0 L-4 6Z");
                    return true;
                case "com.android.vending":
                    Ufuk.Svg.append(s, "M-20 -28 L28 0 L-20 28Z");
                    return true;
                default:
                    return false;
            }
        }
    }

    /** The 7 px nudge at a row's end (140 ms). */
    static void push(View v, int dir) {
        v.animate().cancel();
        v.setTranslationX(0);
        v.animate().translationX(dir * 7 * Ui.s).setDuration(56).withEndAction(() -> v.animate().translationX(0).setDuration(84).start()).start();
    }

    // ================================================================== a kilim key (hexagon cartouche)
    static final class Anahtar extends View {
        static final float W = 172, H = 140, TOP = 12;
        private final Path hex = new Path(), hexIn = new Path(), uc = new Path(), icon = new Path(), iconFill = new Path();
        private final boolean own;
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Paint dolgu = fill(), cizgi = stroke(2.5f), ucP = fill(), iconS = stroke(2), iconF = fill();
        private final TextPaint txt, txtOn;
        private final String shown;
        private float t;
        private boolean pressed;
        private ValueAnimator anim;
        boolean edgeL, edgeR;

        Anahtar(Context c, String id, String label) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            poly(hex, new float[]{20, 4, 152, 4, 170, 58, 152, 112, 20, 112, 2, 58});
            poly(hexIn, new float[]{24, 10, 148, 10, 164, 58, 148, 106, 24, 106, 8, 58});
            Ufuk.Svg.append(uc, "M80 -6 L86 -12 L92 -6 L86 0Z M80 122 L86 116 L92 122 L86 128Z");
            cizgi.setStrokeJoin(Paint.Join.MITER);
            own = keyIcon(id, icon, iconFill);
            if (!own) glyph.set(Ufuk.glyph(id));
            txt = text(c, "fraunces", 650, 28);
            txtOn = text(c, "fraunces", 750, 28);
            txt.setTextAlign(Paint.Align.CENTER);
            txtOn.setTextAlign(Paint.Align.CENTER);
            shown = TextUtils.ellipsize(label, txtOn, W + 8, TextUtils.TruncateAt.END).toString();
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(has ? 200 : 160);
                anim.setInterpolator(null);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        private static void poly(Path p, float[] pts) {
            p.moveTo(pts[0], pts[1]);
            for (int i = 2; i < pts.length; i += 2) p.lineTo(pts[i], pts[i + 1]);
            p.close();
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if ((code == KeyEvent.KEYCODE_DPAD_LEFT && edgeL) || (code == KeyEvent.KEYCODE_DPAD_RIGHT && edgeR)) push(this, code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                pressed = true;
                invalidate();
                postDelayed(() -> { pressed = false; invalidate(); }, 140);
            }
            return super.onKeyDown(code, e);
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            float e = bez(.2f, .8f, .2f, 1f, t);
            c.save();
            c.scale(s, s);
            if (pressed) c.scale(.95f, .95f, W / 2, H / 2);
            c.translate(0, TOP);
            if (e > .01f) {
                c.save();
                c.scale(.7f + .3f * e, 1, 86, 58);
                dolgu.setColor(alpha(col(TURUNCU), Math.min(1, t * 1.25f)));
                c.drawPath(hex, dolgu);
                c.restore();
                int a = Math.round(255 * Math.min(1, t * 1.25f));
                cizgi.setColor(col(KREM));
                cizgi.setAlpha(a);
                c.drawPath(hexIn, cizgi);
                ucP.setColor(col(HARDAL));
                ucP.setAlpha(a);
                c.drawPath(uc, ucP);
            }
            int ink = mix(col(ODAK_YAZI), alpha(col(KREM), .82f), e);
            c.save();
            c.translate(62, 12);
            c.scale(1.2f, 1.2f);
            if (own) {
                iconS.setColor(ink);
                iconF.setColor(ink);
                c.drawPath(icon, iconS);
                c.drawPath(iconFill, iconF);
            } else {
                iconS.setColor(ink);
                glyph.draw(c, 20, 20, 36, iconS);
            }
            c.restore();
            TextPaint tp = e > .5f ? txtOn : txt;
            tp.setColor(mix(col(ODAK_YAZI), alpha(col(KREM), .86f), e));
            c.drawText(shown, W / 2, 96, tp);
            c.restore();
        }

        /** The draft's key icons (40-unit box): one line weight and a filled kilim diamond as the signature. */
        private static boolean keyIcon(String id, Path s, Path f) {
            switch (id) {
                case "dim":
                    s.addRoundRect(new RectF(4, 6, 36, 28), 2, 2, Path.Direction.CW);
                    Ufuk.Svg.append(s, "M14 34h12M20 28v6M20 11 L14 17 L20 23");
                    Ufuk.Svg.append(f, "M20 11 L26 17 L20 23Z");
                    return true;
                case "sleep":
                    Ufuk.Svg.append(s, "M9 10h11L9 24h11M24 20h8l-8 10h8");
                    return true;
                case "alarm":
                    Ufuk.Svg.append(s, "M20 6 L31 14 V27 H9 V14Z M6 27h28M17 32h6");
                    Ufuk.Svg.append(f, "M20 13 L23 17 L20 21 L17 17Z");
                    return true;
                case "today":
                    s.addRoundRect(new RectF(5, 8, 35, 35), 2, 2, Path.Direction.CW);
                    Ufuk.Svg.append(s, "M5 15h30M13 4v7M27 4v7");
                    Ufuk.Svg.append(f, "M20 19 L25 25 L20 31 L15 25Z");
                    return true;
                case "tube":
                    s.addRoundRect(new RectF(4, 9, 36, 31), 5, 5, Path.Direction.CW);
                    Ufuk.Svg.append(f, "M17 14 L26 20 L17 26Z");
                    return true;
                case "power":
                    Ufuk.Svg.append(s, "M12 11 A13 13 0 1 0 28 11M20 5v14");
                    return true;
                case "menu":
                    Ufuk.Svg.append(s, "M5 10h30M5 20h30M5 30h30");
                    return true;
                case "music":   // a bağlama silhouette
                    s.addOval(new RectF(5, 21, 21, 35), Path.Direction.CW);
                    Ufuk.Svg.append(s, "M18 23 L33 6M27 9l3 3M24 12.5l3 3");
                    Ufuk.Svg.append(f, "M31 3 L36 4 L35 9 L32 7Z");
                    return true;
                case "clean":
                    Ufuk.Svg.append(s, "M25 6a8 8 0 0 0-8 11L6 28l6 6 11-11a8 8 0 0 0 11-8l-5 4-4-1-1-4z");
                    return true;
                case "wall":
                    s.addRect(new RectF(4, 12, 22, 30), Path.Direction.CW);
                    s.addRect(new RectF(11, 8, 29, 26), Path.Direction.CW);
                    f.addRect(new RectF(18, 4, 36, 22), Path.Direction.CW);
                    return true;
                case "theme":
                    s.addCircle(20, 20, 9, Path.Direction.CW);
                    Ufuk.Svg.append(s, "M20 3v5M20 32v5M3 20h5M32 20h5M8 8l4 4M28 28l4 4M8 32l4-4M28 12l4-4");
                    return true;
                case "settings":   // three strings, three diamond beads
                    Ufuk.Svg.append(s, "M5 11h30M5 20h30M5 29h30");
                    Ufuk.Svg.append(f, "M13 7 L17 11 L13 15 L9 11Z M26 16 L30 20 L26 24 L22 20Z M17 25 L21 29 L17 33 L13 29Z");
                    return true;
                default:
                    return false;
            }
        }
    }

    // ================================================================== the double ram's-horn divider
    static final class Ayrac extends View {
        static final float W = 64, H = 96;
        private final Path top = new Path(), bot = new Path(), mid = new Path();
        private final Paint a = stroke(3), b = stroke(3), m = fill();

        Ayrac(Context c) {
            super(c);
            Ufuk.Svg.append(top, "M20 6 V78 M20 18 C6 18 6 34 14 34 C20 34 18 26 14 27 M20 18 C34 18 34 34 26 34 C20 34 22 26 26 27");
            Ufuk.Svg.append(bot, "M20 50 C6 50 6 66 14 66 C20 66 18 58 14 59 M20 50 C34 50 34 66 26 66 C20 66 22 58 26 59");
            Ufuk.Svg.append(mid, "M20 39 L24 43 L20 47 L16 43Z");
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            c.translate(12, 6);
            a.setColor(col(HARDAL));
            c.drawPath(top, a);
            b.setColor(col(TURUNCU));
            c.drawPath(bot, b);
            m.setColor(col(KREM));
            c.drawPath(mid, m);
            c.restore();
        }
    }

    // ================================================================== panel ground: ton1 with a vertical kilim edge
    static final class PanelBg extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), line = stroke(2);
        private final Path t = new Path();

        @Override public void draw(Canvas c) {
            android.graphics.Rect r = getBounds();
            float u = Ui.s;
            p.setColor(alpha(col(TON1), .98f));
            c.drawRect(r, p);
            float w = 40 * u;
            p.setColor(col(KILIM));
            c.drawRect(r.left, r.top, r.left + w, r.bottom, p);
            for (float y = r.top; y < r.bottom; y += 40 * u) {
                t.rewind();
                t.moveTo(r.left + w, y); t.lineTo(r.left + 32 * u, y); t.lineTo(r.left + 32 * u, y + 8 * u); t.lineTo(r.left + 24 * u, y + 8 * u);
                t.lineTo(r.left + 24 * u, y + 16 * u); t.lineTo(r.left + 18 * u, y + 16 * u); t.lineTo(r.left + 18 * u, y + 24 * u);
                t.lineTo(r.left + 24 * u, y + 24 * u); t.lineTo(r.left + 24 * u, y + 32 * u); t.lineTo(r.left + 32 * u, y + 32 * u);
                t.lineTo(r.left + 32 * u, y + 40 * u); t.lineTo(r.left + w, y + 40 * u); t.close();
                p.setColor(col(TON1));
                c.drawPath(t, p);
                diamond(t, r.left + 8 * u, y + 20 * u, 4 * u);
                p.setColor(col(HARDAL));
                c.drawPath(t, p);
            }
            line.setStrokeWidth(Math.max(1, 1.5f * u));
            line.setColor(alpha(col(HARDAL), .55f));
            c.drawRect(r.left + 1, r.top + 1, r.right - 1, r.bottom - 1, line);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
