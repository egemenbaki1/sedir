package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Lazer (the "lazer" skeleton): a hazy hall at midnight. Two laser heads just above the top corners open thin fans
 * into the haze and sweep them slowly; when an app is selected both heads lock onto it and draw its ring with light.
 * {@link Scene} paints the haze, the beams, the floor beam under the dock, the vector clock, the date and the music
 * oscilloscope; {@link Node} is an app as a light node, {@link Key} a dock key, {@link Weather} the forecast written
 * into the haze, {@link Menu} the ☰ key. Everything is measured on the 1920×1080 canvas.
 * <p>
 * Performance (2015 TV GPU): every texture (beams, haze, glows, the cone, the haze ceiling, the clock) is a bitmap made
 * once; a frame is ~45 drawBitmap, the clock bitmap and one drawLines, with no allocation, blur, shader or saveLayer.
 * Beams add up with {@link PorterDuff.Mode#ADD} (hardware-accelerated on every API this app runs on, 26+). The motion
 * runs at most 30 fps and only while the home screen is in front. The beat swell follows {@link Huzme}'s eye-safety rules.
 */
final class Lazer {
    private Lazer() { }

    static final int BG = 0xFF020304, TEXT = 0xFFDCE6E2, TEXT2 = 0xFFB9C8C2, LABEL = 0xFF8A9C96, SUB = 0xFF8FA19B,
            ICON = 0xFFAFC2BB, KEY_ICON = 0xFF9FB3AC, HOT = 0xFFEFFFF6, CORE = 0xFFE6FFF1;

    /** The colour the beams lock with now (variant or closing time); nodes, keys and the menu read it. */
    static int lock = Huzme.GREEN;

    // ------------------------------------------------------------------ fonts
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    /** Space Grotesk ("spacegrotesk") or JetBrains Mono ("jetbrainsmono") at a weight. */
    static Typeface font(Context c, String name, int weight) {
        String key = name + "@" + weight;
        Typeface t = FONTS.get(key);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf").setFontVariationSettings("'wght' " + weight).build();
        } catch (Exception e) { t = null; }
        if (t == null) t = name.contains("mono") ? Typeface.MONOSPACE : Typeface.DEFAULT;
        FONTS.put(key, t);
        return t;
    }

    static TextView text(Context c, String font, int weight, float size, int color, float spacing) {
        TextView t = new TextView(c);
        t.setTypeface(font(c, font, weight));
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.sized(size));
        t.setTextColor(color);
        t.setLetterSpacing(spacing);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        return t;
    }

    private static Paint line(int color, float w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(w);
        p.setColor(color);
        return p;
    }

    private static int alpha(int c, float a) { return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0x00FFFFFF); }

    // ------------------------------------------------------------------ single-line glyphs (24-unit grid)
    private static final Map<String, Ufuk.Glyph> GLYPHS = new HashMap<>();

    /** The laser-drawn glyph for an app package or a feature id ("apps" = All apps); null: the app's own icon. */
    static synchronized Ufuk.Glyph glyph(String key) {
        if (key == null) key = "apps";
        if (GLYPHS.isEmpty()) {
            GLYPHS.put("com.google.android.youtube.tv", new Ufuk.Glyph().rrect(3, 6, 18, 12, 3.5f).d("M10.2 9.6v4.8l4.2-2.4z"));
            GLYPHS.put("com.google.android.youtube.tvmusic", new Ufuk.Glyph().circle(12, 12, 8.5f).circle(12, 12, 4).d("M11.2 10.6v2.8l2.2-1.4z"));
            GLYPHS.put("com.android.vending", new Ufuk.Glyph().d("M6 3.8 19 12 6 20.2z").d("M6 3.8l8.2 11.2M6 20.2 14.2 9"));
            GLYPHS.put("com.netflix.ninja", new Ufuk.Glyph().d("M8 4v16M16 4v16M8 4l8 16"));
            Ufuk.Glyph dots = new Ufuk.Glyph();   // All apps: a 3×3 grid of laser points
            for (int y = 6; y <= 18; y += 6) for (int x = 6; x <= 18; x += 6) dots.circle(x, y, .8f);
            GLYPHS.put("apps", dots);
            GLYPHS.put("dim", new Ufuk.Glyph().circle(12, 12, 4.2f).d("M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8"));
            GLYPHS.put("sleep", new Ufuk.Glyph().d("M19.5 14.8A8 8 0 1 1 9.2 4.5a6.4 6.4 0 0 0 10.3 10.3z"));
            GLYPHS.put("alarm", new Ufuk.Glyph().circle(12, 13, 7.5f).d("M12 9v4l2.6 2M4.5 4.5 2.8 6.2M19.5 4.5l1.7 1.7"));
            GLYPHS.put("today", new Ufuk.Glyph().rrect(3.5f, 5, 17, 15.5f, 2).d("M3.5 10h17M8.5 3v4M15.5 3v4"));
            GLYPHS.put("menu", new Ufuk.Glyph().d("M3 5h18M3 12h18M3 19h18"));
            GLYPHS.put("music", new Ufuk.Glyph().d("M9 17.5V6.5l11-2.2v11").circle(6.3f, 17.5f, 2.7f).circle(17.3f, 15.3f, 2.7f));
            GLYPHS.put("clean", new Ufuk.Glyph().d("M14.6 5.4a4 4 0 0 0-5.2 5.2L3.8 16.2l4 4 5.6-5.6a4 4 0 0 0 5.2-5.2l-2.6 2.6-2.6-.6-.6-2.6z"));
            // the Background key: one point opening a fan of beams, the theme's own mark
            GLYPHS.put("wall", new Ufuk.Glyph().d("M12 3 3 21M12 3l9 18M12 3v18M12 3 7.5 21M12 3l4.5 18"));
            GLYPHS.put("theme", new Ufuk.Glyph().d("M12 3 20 9.5 17 20H7L4 9.5z").d("M4 9.5h16M12 3 9.5 9.5 12 20l2.5-10.5z"));
            GLYPHS.put("settings", new Ufuk.Glyph().d("M4 7h16M4 12h16M4 17h16").circle(9, 7, 1.9f).circle(15.5f, 12, 1.9f).circle(7.5f, 17, 1.9f));
        }
        Ufuk.Glyph g = GLYPHS.get(key);
        return g != null ? g : Ufuk.glyph(key);
    }

    // ------------------------------------------------------------------ the vector clock digits (100×160 grid)
    /** Single-stroke digits 0–9, smooth curves written out as plain cubics. */
    static final String[] DIGITS = {
            "M50 8C78 8 90 32 90 80C90 128 78 152 50 152C22 152 10 128 10 80C10 32 22 8 50 8Z",
            "M28 38 58 10V152",
            "M14 42C14 20 30 8 50 8 72 8 86 22 86 44 86 72 58 96 14 152H90",
            "M14 24C24 13 37 8 51 8 73 8 86 21 86 40 86 62 70 76 46 76 72 76 90 90 90 113 90 137 72 152 48 152 32 152 18 146 10 134",
            "M66 152V10L8 112H94",
            "M84 10H24L17 72C27 64 38 60 50 60 74 60 90 78 90 104 90 132 72 152 48 152 32 152 18 146 10 134",
            "M82 22C73 12 63 8 52 8 24 8 10 36 10 84 10 128 26 152 52 152 76 152 90 134 90 106 90 80 74 64 52 64 34 64 18 74 10 92",
            "M10 10H90L36 152",
            "M50 76C30 76 16 64 16 42C16 20 30 8 50 8C70 8 84 22 84 42C84 62 70 76 50 76C26 76 10 92 10 114C10 136 28 152 50 152C72 152 90 138 90 114C90 90 74 76 50 76Z",
            "M18 138C27 148 37 152 48 152 76 152 90 124 90 76 90 32 74 8 48 8 24 8 10 26 10 54 10 80 26 96 48 96 66 96 82 86 90 68",
    };

    // ================================================================== the scene
    static final class Scene extends View {
        private boolean photoBackground;
        void setPhotoBackground(boolean enabled) {
            if (photoBackground != enabled) { photoBackground = enabled; invalidate(); }
        }
        private static final int FAN_N = 6, TEX_H = 512, SCOPE_N = 120;
        private static final float CLK_S = 1.3f, CLK_PAD = 14, CLK_TOP = 214, FLOOR_Y = 1012;
        private static final float[] DIGIT_X = {0, 136, 332, 468};

        // ---- textures, all made once
        private final Map<Integer, Bitmap[]> beams = new HashMap<>();   // colour → {fan glow, fan core, lock glow, lock core}
        private final Map<Integer, PorterDuffColorFilter> tints = new HashMap<>();
        private final Bitmap glow, cone, sky, haze1, haze2, scrim;
        private final Bitmap clockBmp;
        private final Canvas clockCanvas;
        // ---- paints
        private final Paint add = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), norm = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG),
                tunnel = line(0xFFFFFFFF, 1.2f), scopeWide = line(0xFFFFFFFF, 9), scopeCore = line(0xFFFFFFFF, 1.8f),
                clkG = line(0xFFFFFFFF, 13 * CLK_S), clkM = line(0xFFFFFFFF, 6 * CLK_S), clkC = line(CORE, 3.4f * CLK_S);
        private final TextPaint date = new TextPaint(Paint.ANTI_ALIAS_FLAG), label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Rect src = new Rect();
        private final RectF dst = new RectF(), ring = new RectF();
        private final float[] touch = new float[4], piece = new float[4], box = new float[4], scope = new float[SCOPE_N * 4];
        // ---- the clock
        private final Path[] digit = new Path[10];
        private final float[] digitLen = new float[10];
        private final int[] shown = {-1, -1, -1, -1};
        private final boolean[] tracing = new boolean[4];
        private final PathMeasure pm = new PathMeasure();
        private final Path seg = new Path();
        private final Matrix mx = new Matrix();
        private final PathInterpolator traceCurve = new PathInterpolator(.4f, 0, .2f, 1);
        private long traceAt = -1;
        private boolean clockDirty = true;
        private String dateText = "";
        private float dateW;
        // ---- state
        private int variant, preview = -1;
        private boolean nightAuto = true, ceilingOn = true, night, musicShown = true;
        private int hour = 12, minute;
        /** adb test hook: "quiet", "playing", "ceiling", "night" or null (real state). */
        private String forced;
        private int zone = 2;   // 0 apps, 1 dock, 2 elsewhere (the ☰ key)
        private float appGoal = 960, lockX = 960, keyX = 960, lockA, dockA, fanLevel = .15f;
        private double phase, last;
        private boolean active, focused = true, visible = true;
        BooleanSupplier playing = () -> false;
        /** Views that read {@link Lazer#lock}: redrawn when it changes. */
        final List<View> lit = new ArrayList<>();
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            add.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            for (Paint p : new Paint[]{tunnel, scopeWide, scopeCore}) p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            tunnel.setPathEffect(new DashPathEffect(new float[]{2, 9}, 0));
            date.setTypeface(font(c, "jetbrainsmono", 400));
            date.setTextSize(24);
            date.setLetterSpacing(.42f);
            date.setColor(TEXT2);
            date.setTextAlign(Paint.Align.CENTER);
            label.setTypeface(font(c, "jetbrainsmono", 400));
            label.setTextSize(15);
            label.setLetterSpacing(.3f);
            label.setColor(LABEL);
            // beams: white profiles tinted once per colour (the core gets 55 % white, like a real laser's hot centre)
            float[] fanG = profile(40, 6, false, 7), fanC = profile(5, .9f, false, 7), lockG = profile(40, 6, true, 11), lockC = profile(5, .9f, true, 11);
            for (int col : new int[]{Huzme.GREEN, Huzme.CYAN, Huzme.RED, Huzme.SKY_BLUE, Huzme.NIGHT_LOCK}) {
                beams.put(col, new Bitmap[]{tint(fanG, 40, col, false), tint(fanC, 5, col, true), tint(lockG, 40, col, false), tint(lockC, 5, col, true)});
                tints.put(col, new PorterDuffColorFilter(col, PorterDuff.Mode.SRC_IN));
            }
            glow = radial(128, new float[]{0, .15f, .5f, 1}, new float[]{.55f, .22f, .05f, 0});
            cone = cone();
            sky = sky();
            haze1 = haze(3, 70);
            haze2 = haze(91, 45);
            scrim = scrim();
            for (int i = 0; i < 10; i++) {
                Path p = new Path();
                Ufuk.Svg.append(p, DIGITS[i]);
                digit[i] = p;
                pm.setPath(p, false);
                float len = 0;
                do { len += pm.getLength(); } while (pm.nextContour());
                digitLen[i] = len * CLK_S;
                mx.setScale(CLK_S, CLK_S);
                p.transform(mx);
            }
            clockBmp = Bitmap.createBitmap(Math.round(604 * CLK_S + 2 * CLK_PAD), Math.round(165 * CLK_S + 2 * CLK_PAD), Bitmap.Config.ARGB_8888);
            clockCanvas = new Canvas(clockBmp);
            applyLook();
        }

        // ---------------------------------------------------------------- texture recipes
        /** Alpha along a beam (512 rows) × across it (gaussian), the haze making the length shimmer. */
        private static float[] profile(int w, float sigma, boolean lockBeam, long seed) {
            float[] hz = new float[24];
            long s = seed;
            for (int i = 0; i < 24; i++) { s = (s * 16807) % 2147483647; hz[i] = .55f + (s / 2147483647f) * .45f; }
            float[] a = new float[w * TEX_H];
            for (int y = 0; y < TEX_H; y++) {
                float u = y / (TEX_H - 1f), k = u * 23;
                int k0 = (int) k, k1 = Math.min(23, k0 + 1);
                float hzv = hz[k0] + (hz[k1] - hz[k0]) * (k - k0);
                float along = Math.min(1, u / .02f) * (lockBeam ? .18f + .82f * (float) Math.pow(u, 1.8) : (float) Math.pow(1 - u, 1.6));
                for (int i = 0; i < w; i++) {
                    float d = (i - (w - 1) / 2f) / sigma;
                    a[y * w + i] = Math.min(1, (float) Math.exp(-d * d / 2) * along * hzv);
                }
            }
            return a;
        }

        private static Bitmap tint(float[] a, int w, int col, boolean hotCore) {
            int r = (col >> 16) & 0xFF, g = (col >> 8) & 0xFF, b = col & 0xFF;
            int[] px = new int[a.length];
            for (int i = 0; i < a.length; i++) {
                float al = a[i];
                if (al <= 0) continue;
                if (!hotCore) { px[i] = (Math.round(al * 255) << 24) | (col & 0xFFFFFF); continue; }
                // premultiplied: colour·a + 0.55·a·white, alpha a + 0.55·a (clamped), then back to straight colour
                float aa = Math.min(1, al * 1.55f);
                int rr = Math.min(255, Math.round((r * al + .55f * al * 255) / aa)), gg = Math.min(255, Math.round((g * al + .55f * al * 255) / aa)),
                        bb = Math.min(255, Math.round((b * al + .55f * al * 255) / aa));
                px[i] = (Math.round(aa * 255) << 24) | (rr << 16) | (gg << 8) | bb;
            }
            return Bitmap.createBitmap(px, w, TEX_H, Bitmap.Config.ARGB_8888);
        }

        private static Bitmap radial(int size, float[] stops, float[] alphas) {
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            int[] cols = new int[alphas.length];
            for (int i = 0; i < cols.length; i++) cols[i] = alpha(0xFFFFFF, alphas[i]);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            p.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f, cols, stops, Shader.TileMode.CLAMP));
            new Canvas(b).drawRect(0, 0, size, size, p);
            return b;
        }

        /** A soft cone of light rising from the floor beam: eight narrowing trapezoids (140×130). */
        private static Bitmap cone() {
            Bitmap b = Bitmap.createBitmap(140, 130, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            p.setShader(new LinearGradient(0, 130, 0, 0, new int[]{0x1CFFFFFF, 0x09FFFFFF, 0x00FFFFFF}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
            Path t = new Path();
            for (int i = 0; i < 8; i++) {
                float f = 1 - i / 8f;
                t.rewind();
                t.moveTo(70 - 14 * f, 130); t.lineTo(70 + 14 * f, 130); t.lineTo(70 + 70 * f, 0); t.lineTo(70 - 70 * f, 0); t.close();
                c.drawPath(t, p);
            }
            return b;
        }

        /** The haze ceiling (liquid sky): marbled streaks, tiling at x ± 512, bright at the laser plane, fading upwards. */
        private static Bitmap sky() {
            Bitmap b = Bitmap.createBitmap(512, 110, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            long s = 17;
            for (int i = 0; i < 110; i++) {
                float[] v = new float[5];
                for (int k = 0; k < 5; k++) { s = (s * 16807) % 2147483647; v[k] = s / 2147483647f; }
                float cx = v[0] * 512, cy = 20 + v[1] * 88, rw = 40 + v[2] * 110, rh = 3 + v[3] * 9, a = .06f + v[4] * .16f;
                p.setShader(new RadialGradient(0, 0, rh, alpha(0xFFFFFF, a), 0x00FFFFFF, Shader.TileMode.CLAMP));
                for (int sh = -512; sh <= 512; sh += 512) {
                    c.save(); c.translate(cx + sh, cy); c.scale(rw / rh, 1); c.drawRect(-rh, -rh, rh, rh, p); c.restore();
                }
            }
            Paint m = new Paint();
            m.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            m.setShader(new LinearGradient(0, 0, 0, 110, new int[]{0x00000000, 0xCC000000, 0xFF000000}, new float[]{0, .75f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 512, 110, m);
            return b;
        }

        /** Haze: soft blue-grey patches on a small texture, drawn five times larger. */
        private static Bitmap haze(long seed, int n) {
            Bitmap b = Bitmap.createBitmap(420, 250, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            long s = seed;
            for (int i = 0; i < n; i++) {
                float[] v = new float[4];
                for (int k = 0; k < 4; k++) { s = (s * 16807) % 2147483647; v[k] = s / 2147483647f; }
                float cx = v[0] * 420, cy = v[1] * 250, r = 18 + v[2] * 70, a = .03f + v[3] * .07f;
                p.setShader(new RadialGradient(cx, cy, r, alpha(0x96AFBE, a), 0x0096AFBE, Shader.TileMode.CLAMP));
                c.drawRect(cx - r, cy - r, cx + r, cy + r, p);
            }
            return b;
        }

        /** The dark veil behind the clock and the date: they stand in front of the haze. */
        private static Bitmap scrim() {
            Bitmap b = Bitmap.createBitmap(400, 190, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            p.setShader(new RadialGradient(0, 0, 95, new int[]{0xFF020304, 0xD9020304, 0x00020304}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            c.translate(200, 95);
            c.scale(2.1f, 1);
            c.drawRect(-95, -95, 95, 95, p);
            return b;
        }

        // ---------------------------------------------------------------- state from MainActivity
        /** The saved colour variant (Background key). */
        void setVariant(int v) { variant = Math.max(0, Math.min(Huzme.VARIANTS.length - 1, v)); applyLook(); }

        /** A variant shown only while its chip has the focus; -1 goes back to the saved one. */
        void preview(int v) { preview = v; applyLook(); }

        void setNightAuto(boolean on) { nightAuto = on; applyLook(); }

        void setCeiling(boolean on) { ceilingOn = on; invalidate(); }

        void setMusicShown(boolean on) { musicShown = on; }

        /** adb test hook: "quiet" | "playing" | "ceiling" | "night"; anything else follows the real state. */
        void force(String state) {
            forced = state == null || state.isEmpty() || state.equals("auto") ? null : state;
            applyLook();
        }

        /** Every minute: the digits that changed are traced again with light; closing time may begin or end. */
        void setClock(int h, int m, String dateLine) {
            hour = h;
            minute = m;
            int[] d = {h / 10, h % 10, m / 10, m % 10};
            boolean any = false;
            for (int i = 0; i < 4; i++) {
                tracing[i] = shown[i] != d[i];
                any |= tracing[i];
                shown[i] = d[i];
            }
            if (any) { traceAt = SystemClock.uptimeMillis(); clockDirty = true; }
            if (!dateLine.equals(dateText)) { dateText = dateLine; dateW = date.measureText(dateText); }
            applyLook();
        }

        private boolean nightNow() {
            if (forced != null) return forced.equals("night");
            return nightAuto && Huzme.isNight(hour, minute);
        }

        private boolean playingNow() {
            if (forced != null) return forced.equals("playing") || forced.equals("ceiling");
            return playing.getAsBoolean();
        }

        private boolean ceilingNow() {
            if (forced != null) return forced.equals("ceiling");
            return ceilingOn && playingNow();
        }

        private int[] pal() {
            if (night) return Huzme.NIGHT;
            return Huzme.VARIANTS[preview >= 0 ? Math.min(preview, Huzme.VARIANTS.length - 1) : variant];
        }

        private void applyLook() {
            night = nightNow();
            int l = pal()[2];
            if (l != lock) {
                lock = l;
                clockDirty = true;
                for (View v : lit) v.invalidate();
            }
            invalidate();
        }

        /** An app has the focus: the beams lock onto its node (centre x on the 1920 canvas). */
        void focusApp(float x) { zone = 0; appGoal = x; kick(); }

        /** A dock key has the focus: the locks fade, the floor beam lights under it. */
        void focusKey(float x) { zone = 1; keyX = x; kick(); }

        /** The ☰ key or a panel: no lock, no cone. */
        void focusOther() { zone = 2; kick(); }

        /** Where the beams start when the screen is built (no sweep in from the middle). */
        void jumpTo(float x) { appGoal = lockX = x; }

        // ---------------------------------------------------------------- the loop
        void setActive(boolean on) { active = on; kick(); }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; kick(); }
        @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); visible = vis == VISIBLE; kick(); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(frame); super.onDetachedFromWindow(); }

        private boolean running() { return active && focused && visible && isAttachedToWindow() && Motion.on(); }

        private void kick() { removeCallbacks(frame); last = 0; invalidate(); }

        // ---------------------------------------------------------------- drawing
        @Override protected void onDraw(Canvas c) {
            double now = SystemClock.uptimeMillis() / 1000.0;
            float dt = last == 0 ? 33 : (float) Math.min(200, (now - last) * 1000);
            last = now;
            int[] p = pal();
            boolean play = playingNow(), ceil = ceilingNow();
            float master = night ? .5f : 1f;
            float bpm = Huzme.NOMINAL_BPM;
            float swell = Huzme.swell(now, bpm, play, night);
            float beat = (swell - 1) / Huzme.MAX_SWELL;
            phase = (phase + dt / 1000f / Huzme.sweepPeriod(play, night, bpm)) % 1.0;
            lockA = Huzme.follow(lockA, zone == 0 ? 1 : 0, dt, 120);
            dockA = Huzme.follow(dockA, zone == 1 ? 1 : 0, dt, 120);
            lockX = Huzme.follow(lockX, appGoal, dt, 110);
            fanLevel = Huzme.follow(fanLevel, zone == 0 ? .15f : .24f, dt, 300);
            if (Math.abs(lockX - appGoal) < .3f) lockX = appGoal;

            float s = getWidth() / 1920f;
            c.save();
            c.scale(s, s);
            if (!photoBackground) c.drawColor(BG);
            // the haze: two layers drifting slowly (normal blend, low alpha)
            norm.setColorFilter(null);
            norm.setAlpha(Math.round(255 * (night ? .35f : .6f)));
            dst.set(0, 0, 2100, 1250);
            dst.offset(-90 + (float) Math.sin(now * .05) * 70, -80 + (float) Math.cos(now * .04) * 30);
            c.drawBitmap(haze1, null, dst, norm);
            norm.setAlpha(Math.round(255 * (night ? .25f : .4f)));
            dst.set(0, 0, 2160, 1290);
            dst.offset(-120 + (float) Math.cos(now * .035) * 90, -60 + (float) Math.sin(now * .03) * 40);
            c.drawBitmap(haze2, null, dst, norm);

            // the heads light the haze at their mouths
            for (int h = 0; h < 2; h++) {
                float[] hd = Huzme.HEADS[h];
                glowAt(c, p[h], hd[0], hd[1], 520, .55f * master);
            }
            // ambient fans: a slow sweep, the two heads in opposite phase
            float sweep = (float) Math.sin(phase * Math.PI * 2);
            for (int h = 0; h < 2; h++) {
                float[] hd = Huzme.HEADS[h];
                int col = p[h];
                Bitmap[] t = beams.get(col);
                float sgn = h == 0 ? 1 : -1, a = fanLevel * master * Huzme.gain(col, swell);
                float centre = 30 + sweep * 16 * sgn;
                for (int i = 0; i < FAN_N; i++) {
                    double r = Math.toRadians(centre + (i - (FAN_N - 1) / 2f) * 9);
                    beam(c, hd[0], hd[1], hd[0] + (float) Math.sin(r) * 1500 * sgn, hd[1] + (float) Math.cos(r) * 1500, t[0], t[1],
                            a * (i % 2 == 1 ? .75f : 1), 34, 3.2f, 0, 1);
                }
            }
            // the haze ceiling: a flat laser plane at y 104, the haze above it flowing like marble
            if (ceil) {
                float off = (float) ((now * 18) % 512);
                add.setColorFilter(tints.get(p[1]));
                add.setAlpha(Math.round(255 * Math.min(1, .6f * master * Huzme.gain(p[1], swell))));
                for (float x = -off; x < 1920; x += 512) c.drawBitmap(sky, x, 104 - 110, add);
                add.setColorFilter(null);
                slice(c, beams.get(p[1])[3], 300, 0, 103, 1920, 104.6f, .45f * master);
            }
            // the lock: two beams from each head touch the selected node's ring
            int lockCol = p[2];
            float lockGain = Huzme.gain(lockCol, swell);
            if (lockA > .02f) {
                Bitmap[] t = beams.get(lockCol);
                Huzme.dateBox(dateW, box);
                for (float[] hd : Huzme.HEADS) {
                    Huzme.touchPoints(hd[0], hd[1], lockX, Huzme.NODE_Y, Huzme.NODE_R, touch);
                    for (int k = 0; k < 2; k++) {
                        float ex = touch[2 * k], ey = touch[2 * k + 1];
                        // the beam passes behind the date line: drawn in pieces around it
                        int n = Huzme.pieces(hd[0], hd[1], ex, ey, box, piece);
                        for (int q = 0; q < n; q += 2)
                            beam(c, hd[0], hd[1], ex, ey, t[2], t[3], .62f * lockA * master * lockGain, 30, 3.6f, piece[q], piece[q + 1]);
                        glowAt(c, lockCol, ex, ey, 64, .7f * lockA * master);
                    }
                }
                glowAt(c, lockCol, lockX, Huzme.NODE_Y, 420, .35f * lockA * master * lockGain);
                // the dashed tunnel ring turns once every 12 s around the selected node
                tunnel.setColor(alpha(p[1], .55f * lockA * master));
                c.save();
                c.rotate((float) ((now % 12) / 12 * 360), lockX, Huzme.NODE_Y);
                ring.set(lockX - 72, Huzme.NODE_Y - 72, lockX + 72, Huzme.NODE_Y + 72);
                c.drawOval(ring, tunnel);
                c.restore();
            }
            // the floor beam under the dock; the focused key lights a hot spot and a cone of light
            slice(c, beams.get(p[1])[1], 20, 230, FLOOR_Y, 1690, FLOOR_Y + 1.6f, .5f * master);
            if (dockA > .02f) {
                add.setColorFilter(tints.get(lockCol));
                add.setAlpha(Math.round(255 * Math.min(1, .75f * dockA * master * lockGain)));
                dst.set(keyX - 70, FLOOR_Y - 130, keyX + 70, FLOOR_Y);
                c.drawBitmap(cone, null, dst, add);
                add.setColorFilter(null);
                slice(c, beams.get(lockCol)[3], 200, keyX - 52, FLOOR_Y - 1, keyX + 52, FLOOR_Y + 1.4f, .9f * dockA * master);
                glowAt(c, lockCol, keyX, FLOOR_Y, 64, .9f * dockA * master);
            }
            // the clock and the date stand in front of the haze: a soft dark veil behind them
            norm.setAlpha(Math.round(255 * .78f));
            dst.set(560, 170, 1360, 550);
            c.drawBitmap(scrim, null, dst, norm);
            norm.setAlpha(Math.round(255 * .6f));
            dst.set(960 - dateW / 2 - 70, 440, 960 + dateW / 2 + 70, 510);
            c.drawBitmap(scrim, null, dst, norm);
            norm.setAlpha(255);
            drawClock(c);
            c.drawText(dateText, 960 + 24 * .42f / 2, 458 + 20, date);
            // music: the label and the oscilloscope (a flat line when silent, a 3:2 Lissajous figure when playing)
            if (musicShown) {
                String k = play ? L.t("ŞİMDİ ÇALIYOR", "NOW PLAYING") : L.t("MÜZİK", "MUSIC");
                c.drawText(k, 112, 118 + 14, label);
                drawScope(c, now, p[1], play, beat, master);
            }
            c.restore();
            if (running()) postOnAnimationDelayed(frame, Motion.frameMs(33));   // ≤ 30 fps
        }

        /** One beam from (x0, y0) to (x1, y1), only its part [t0, t1]: a wide soft glow and a thin hot core. */
        private void beam(Canvas c, float x0, float y0, float x1, float y1, Bitmap g, Bitmap core, float a, float w, float cw, float t0, float t1) {
            if (a <= .004f || t1 <= t0) return;
            float dx = x1 - x0, dy = y1 - y0, len = (float) Math.hypot(dx, dy);
            c.save();
            c.translate(x0, y0);
            c.rotate((float) Math.toDegrees(Math.atan2(dy, dx)) - 90);
            int s0 = Math.round(t0 * TEX_H), s1 = Math.max(s0 + 1, Math.round(t1 * TEX_H));
            add.setAlpha(Math.round(255 * Math.min(1, a * .55f)));
            src.set(0, s0, g.getWidth(), s1);
            dst.set(-w / 2, t0 * len, w / 2, t1 * len);
            c.drawBitmap(g, src, dst, add);
            add.setAlpha(Math.round(255 * Math.min(1, a * 1.1f)));
            src.set(0, s0, core.getWidth(), s1);
            dst.set(-cw / 2, t0 * len, cw / 2, t1 * len);
            c.drawBitmap(core, src, dst, add);
            c.restore();
        }

        /** One row of a beam texture stretched into a horizontal line. */
        private void slice(Canvas c, Bitmap t, int row, float l, float top, float r, float b, float a) {
            add.setAlpha(Math.round(255 * Math.min(1, a)));
            src.set(0, row, t.getWidth(), row + 1);
            dst.set(l, top, r, b);
            c.drawBitmap(t, src, dst, add);
        }

        private void glowAt(Canvas c, int col, float x, float y, float size, float a) {
            if (a <= .004f) return;
            add.setColorFilter(tints.get(col));
            add.setAlpha(Math.round(255 * Math.min(1, a)));
            dst.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2);
            c.drawBitmap(glow, null, dst, add);
            add.setColorFilter(null);
        }

        /** The words this scene paints itself (the vector clock and the date under it), in design px: the YouTube
         *  window keeps clear of them like it does of real text. */
        static float[] wordsBox() {
            float half = 604 * CLK_S / 2;
            return new float[]{960 - half - CLK_PAD, CLK_TOP - CLK_PAD, 960 + half + CLK_PAD, 458 + 30};
        }

        private void drawClock(Canvas c) {
            float left = 960 - 604 * CLK_S / 2;
            long now = SystemClock.uptimeMillis();
            float tp = traceAt < 0 ? 1 : Math.min(1, (now - traceAt) / 1100f);
            if (tp >= 1 && traceAt >= 0) { traceAt = -1; clockDirty = true; for (int i = 0; i < 4; i++) tracing[i] = false; }
            if (clockDirty) renderClock();
            c.drawBitmap(clockBmp, left - CLK_PAD, CLK_TOP - CLK_PAD, norm);
            if (traceAt < 0) return;
            // the changed digits draw themselves again with light (1.1 s)
            float e = traceCurve.getInterpolation(tp);
            for (int i = 0; i < 4; i++) {
                if (!tracing[i] || shown[i] < 0) continue;
                int d = shown[i];
                pm.setPath(digit[d], false);
                seg.rewind();
                float want = digitLen[d] * e;
                do {
                    float l = pm.getLength();
                    pm.getSegment(0, Math.min(l, want), seg, true);
                    want -= l;
                } while (want > 0 && pm.nextContour());
                c.save();
                c.translate(left + DIGIT_X[i] * CLK_S, CLK_TOP);
                for (Paint pt : new Paint[]{clkG, clkM, clkC}) c.drawPath(seg, pt);
                c.restore();
            }
            if (!running()) postInvalidateOnAnimation();   // finish the trace even when idle
        }

        private final Paint[] clockPaints = {clkG, clkM, clkC};

        /** The steady digits and the colon, into the clock bitmap (once a minute and when the colour changes). */
        private void renderClock() {
            clockDirty = false;
            clkG.setColor(alpha(lock, .16f));
            clkM.setColor(alpha(lock, .5f));
            clockBmp.eraseColor(0);
            Canvas k = clockCanvas;
            for (int i = 0; i < 4; i++) {
                if (shown[i] < 0 || (tracing[i] && traceAt >= 0)) continue;
                k.save();
                k.translate(CLK_PAD + DIGIT_X[i] * CLK_S, CLK_PAD);
                for (Paint pt : clockPaints) k.drawPath(digit[shown[i]], pt);
                k.restore();
            }
            float cx = CLK_PAD + (272 + 22) * CLK_S;
            for (float cy : new float[]{54, 112}) {
                k.drawCircle(cx, CLK_PAD + cy * CLK_S, 2.5f * CLK_S, clkG);
                k.drawCircle(cx, CLK_PAD + cy * CLK_S, 2.5f * CLK_S, clkC);
            }
        }

        private void drawScope(Canvas c, double t, int col, boolean play, float beat, float master) {
            float ox = 112, oy = 152, w = 210, h = 70, amp = .78f + beat * .22f;
            float px = 0, py = 0;
            for (int i = 0; i <= SCOPE_N; i++) {
                float u = i / (float) SCOPE_N, x, y;
                if (play) {
                    x = ox + w / 2 + (float) Math.sin(u * Math.PI * 2 * 3 + t * .7) * w / 2 * amp;
                    y = oy + h / 2 + (float) Math.sin(u * Math.PI * 2 * 2) * h / 2 * amp;
                } else {
                    x = ox + u * w;
                    y = oy + h / 2 + (float) Math.sin(u * 40 + t * 2) * .8f;
                }
                if (i > 0) { int o = (i - 1) * 4; scope[o] = px; scope[o + 1] = py; scope[o + 2] = x; scope[o + 3] = y; }
                px = x; py = y;
            }
            scopeWide.setColor(alpha(col, .16f * master));
            c.drawLines(scope, scopeWide);
            scopeCore.setColor(alpha(col, .85f * master));
            c.drawLines(scope, scopeCore);
        }
    }

    // ================================================================== an app: a light node
    /**
     * An app as a node of light: a dark ring, its single-line icon, the name below on one fixed baseline. Focused, the
     * ring draws itself in the lock colour (0.5 s), the icon whitens and glows, the name comes up to full. It never
     * scales or moves. 136×190; the ring's centre is at (68, 64).
     */
    static final class Node extends View {
        static final float W = 136, H = 190, CX = 68, CY = 64, R = 60, ICON = 52;
        final String pkg, label;
        private final Ufuk.GlyphPainter icon = new Ufuk.GlyphPainter();
        private final boolean hasGlyph;
        private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG), edge = line(0x38CDE6DC, 1.5f), hot = line(Huzme.GREEN, 2.4f), halo = line(Huzme.GREEN, 10),
                stroke = line(ICON_C, 1.6f * ICON / 24f), glowStroke = line(Huzme.GREEN, 1.6f * ICON / 24f * 3.2f),
                bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final String shownName;
        private final RectF oval = new RectF(CX - R, CY - R, CX + R, CY + R);
        private boolean ownIcon;
        private float t;
        private android.animation.ValueAnimator anim;
        Runnable onFocused;
        private static final int ICON_C = Lazer.ICON;

        Node(Context c, String pkg, String label, Drawable appIcon) {
            super(c);
            this.pkg = pkg;
            this.label = label;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Ufuk.Glyph g = glyph(pkg);
            hasGlyph = g != null;
            icon.set(g);
            if (!hasGlyph && appIcon != null) {   // a real app icon sits in a 56 px circle inside the ring
                int px = 56;
                Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                appIcon.setBounds(0, 0, px, px);
                appIcon.draw(new Canvas(b));
                BitmapShader bs = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                m.setTranslate(CX - px / 2f, CY - px / 2f);
                bs.setLocalMatrix(m);
                bmp.setShader(bs);
                ownIcon = true;
            }
            name.setTypeface(font(c, "spacegrotesk", 400));
            name.setTextSize(24);
            name.setTextAlign(Paint.Align.CENTER);
            name.setColor(TEXT);
            shownName = TextUtils.ellipsize(label, name, 252, TextUtils.TruncateAt.END).toString();
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = android.animation.ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(has ? 500 : 250);
                anim.setInterpolator(new PathInterpolator(.3f, .7f, .2f, 1f));
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            int lk = lock;
            c.save();
            c.scale(s, s);
            if (t > .01f) { halo.setColor(alpha(lk, .13f * t)); c.drawCircle(CX, CY, R, halo); }
            base.setColor(Ui.lerpColor(0xDB040608, 0xE6060E0B, t));
            c.drawCircle(CX, CY, R, base);
            edge.setAlpha(Math.round(56 * (1 - t)));
            c.drawCircle(CX, CY, R, edge);
            if (t > .01f) {   // the ring draws itself with light
                hot.setColor(alpha(lk, Math.min(1, t * 2)));
                c.drawArc(oval, -90, 360 * t, false, hot);
            }
            if (ownIcon) {
                bmp.setAlpha(Math.round(255 * (.7f + .3f * t)));
                c.drawCircle(CX, CY, 28, bmp);
                if (t > .01f) { halo.setColor(alpha(lk, .35f * t)); halo.setStrokeWidth(3); c.drawCircle(CX, CY, 29, halo); halo.setStrokeWidth(10); }
            } else if (hasGlyph) {
                if (t > .01f) { glowStroke.setColor(alpha(lk, .3f * t)); icon.draw(c, CX, CY, ICON, glowStroke); }
                stroke.setColor(Ui.lerpColor(alpha(ICON_C, .7f), HOT, t));
                icon.draw(c, CX, CY, ICON, stroke);
            }
            name.setAlpha(Math.round(255 * (.6f + .4f * t)));
            c.drawText(shownName, CX, 146 + 22, name);
            c.restore();
        }
    }

    // ================================================================== a dock key
    /** A dock key: a 32 px line icon and a small mono label, no box. The light comes from the floor beam (Scene). 124×112. */
    static final class Key extends View {
        static final float W = 124, H = 112, ICON = 32;
        final String label;
        private final Ufuk.GlyphPainter icon = new Ufuk.GlyphPainter();
        private final Heykel.Icon fallback;
        private final Paint stroke = line(KEY_ICON, 1.5f * ICON / 24f), glowStroke = line(Huzme.GREEN, 1.5f * ICON / 24f * 3.4f);
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private float t;
        private android.animation.ValueAnimator anim;

        Key(Context c, String id, int heykelIcon, String label) {
            super(c);
            this.label = label.toUpperCase(L.locale());
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Ufuk.Glyph g = glyph(id);
            icon.set(g);
            fallback = g == null ? new Heykel.Icon(c, heykelIcon, KEY_ICON) : null;
            if (fallback != null) fallback.layout(0, 0, (int) ICON, (int) ICON);
            text.setTypeface(font(c, "jetbrainsmono", 400));
            text.setTextSize(15);
            text.setLetterSpacing(.14f);
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(TEXT);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = android.animation.ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(300);
                anim.setInterpolator(new PathInterpolator(.3f, .7f, .2f, 1f));
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W, cx = W / 2, iy = 16 + ICON / 2;
            c.save();
            c.scale(s, s);
            if (fallback == null) {
                if (t > .01f) { glowStroke.setColor(alpha(lock, .32f * t)); icon.draw(c, cx, iy, ICON, glowStroke); }
                stroke.setColor(Ui.lerpColor(alpha(KEY_ICON, .75f), HOT, t));
                icon.draw(c, cx, iy, ICON, stroke);
            } else {
                c.save(); c.translate(cx - ICON / 2, iy - ICON / 2); fallback.draw(c); c.restore();
            }
            text.setAlpha(Math.round(255 * (.6f + .4f * t)));   // half opacity was 4.3:1 (kontrast.py)
            c.drawText(label, cx + 15 * .14f / 2, 76, text);
            c.restore();
        }
    }

    /** The thin light between two dock groups, fading at both ends. */
    static View divider(Context c) {
        View d = new View(c);
        d.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00A0BEB4, 0x4DA0BEB4, 0x00A0BEB4}));
        return d;
    }

    // ================================================================== the ☰ key
    /** Three thin lines, the middle one shorter; focused they whiten and glow in the lock colour. 80×52. */
    static final class Menu extends View {
        static final float W = 80, H = 52;
        private final Paint stroke = line(KEY_ICON, 2), glowStroke = line(Huzme.GREEN, 7);
        private float t;

        Menu(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            setOnFocusChangeListener((v, has) -> {
                android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(t, has ? 1 : 0);
                a.setDuration(250);
                a.addUpdateListener(x -> { t = (float) x.getAnimatedValue(); invalidate(); });
                a.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            glowStroke.setColor(alpha(lock, .35f * t));
            stroke.setColor(Ui.lerpColor(KEY_ICON, HOT, t));
            for (Paint p : new Paint[]{glowStroke, stroke}) {
                if (p == glowStroke && t < .01f) continue;
                c.drawLine(19, 16, 61, 16, p);
                c.drawLine(27, 26, 53, 26, p);
                c.drawLine(19, 36, 61, 36, p);
            }
            c.restore();
        }
    }

    // ================================================================== the weather, written into the haze
    /** Right-aligned: HAVA, the temperature, state · city, then three days. */
    static final class Weather extends LinearLayout {
        private final TextView temp, desc;
        private final TextView[] day = new TextView[3], val = new TextView[3];

        Weather(Context c) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(Gravity.END);
            TextView k = text(c, "jetbrainsmono", 400, 15, LABEL, .3f);
            k.setText(L.t("HAVA", "WEATHER"));
            addView(k, new LayoutParams(-2, -2));
            temp = text(c, "spacegrotesk", 300, 76, TEXT, -.01f);
            temp.setText("--°");
            LayoutParams tl = new LayoutParams(-2, -2);
            tl.topMargin = Ui.px(14);
            addView(temp, tl);
            desc = text(c, "spacegrotesk", 400, 21, TEXT2, .04f);
            LayoutParams dl = new LayoutParams(-2, -2);
            dl.topMargin = Ui.px(18);
            addView(desc, dl);
            LinearLayout row = new LinearLayout(c);
            for (int i = 0; i < 3; i++) {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(VERTICAL);
                col.setGravity(Gravity.END);
                day[i] = text(c, "jetbrainsmono", 400, 16, SUB, .12f);   // LABEL at weight 300 measured 4.4:1 in the haze
                day[i].setText("--");
                col.addView(day[i], new LayoutParams(-2, -2));   // its own width: a vertical column would give it the width of "16°" and cut "Tomorrow"
                val[i] = text(c, "spacegrotesk", 400, 26, TEXT, 0);
                val[i].setText("--°");
                LayoutParams vl = new LayoutParams(-2, -2);
                vl.topMargin = Ui.px(8);
                col.addView(val[i], vl);
                LayoutParams cl = new LayoutParams(-2, -2);
                if (i > 0) cl.leftMargin = Ui.px(38);
                row.addView(col, cl);
            }
            LayoutParams rl = new LayoutParams(-2, -2);
            rl.topMargin = Ui.px(24);
            addView(row, rl);
        }

        /** "6°", "Parçalı bulutlu · İzmir". */
        void setNow(String t, String d) {
            temp.setText(t);
            if (d != null && !d.isEmpty()) d = d.substring(0, 1).toUpperCase(L.locale()) + d.substring(1);
            desc.setText(d);
        }

        /** Heykel.forecast() rows: [i][0] the day, [i][1] the temperature; row 0 is today. */
        void setDays(String[][] f) {
            for (int i = 0; i < 3 && i + 1 < f.length; i++) {
                day[i].setText(f[i + 1][0].toUpperCase(L.locale()));
                val[i].setText(f[i + 1][1]);
            }
        }
    }
}
