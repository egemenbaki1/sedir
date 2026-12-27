package app.sedir.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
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
import android.view.animation.PathInterpolator;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Kaset (the "kaset" skeleton): the corner of a room in the early 90s. A boombox crowns the screen: the radio dial
 * shows the weather, a drum counter tells the time, the tape door shows what plays (reels turn, the wind moves from
 * one reel to the other), two VU needles swing with 300 ms ballistics and a VFD strip reads the track. Below, a
 * shelf of hand-made mixtape cases: the selected case turns its front to you; names sit on masking tape on the
 * shelf edge and never move. Piano-type deck keys are the dock.
 * <p>
 * Performance (2015 TV GPU): the wall, the boombox body, the speakers, the dial scale, the shelf and the key bed are
 * one bitmap, drawn again only when the body colour or the night changes. Each case pre-renders its turned poses
 * (52° left, 52° right) into bitmaps once; a focus change cross-fades two bitmaps (no live 3D). Continuous motion
 * (VU, reels, speaker caps) runs at most 30 fps, only while music plays and the screen is in front.
 */
final class Kaset {
    private Kaset() { }

    // ------------------------------------------------------------------ palette (from the concept card)
    static final int FOCUS = 0xFFFFC447, REC = 0xFFE8442E, VFD = 0xFF86E8CC, VFD_TRACK = 0xFFC9F5E7, TEXT = 0xFFF3E9D2;
    static final int PAPER = 0xFFEEE5CE, TAPE = 0xFFEDE3C6, MARKER = 0xFF1D1B18, PEN = 0xFF24347A;
    static final int PETROL = 0xFF1D4A4E, SPINE_DARK = 0xFF2B2824;

    /** Body colour variants (the Background key): Grafit, Gümüş (silver), Kırmızı (red). {body1, body2, body3, ink, rim}. */
    static final int[][] BODIES = {
            {0xFF34302B, 0xFF1C1A17, 0xFF121110, 0xFFCFC6B4, 0xFF5B5650},
            {0xFFC9C7C2, 0xFF8F8D88, 0xFF6E6C68, 0xFF23211E, 0xFFEDEBE6},
            {0xFFB3412F, 0xFF7E2A1F, 0xFF5A1D15, 0xFFF6E7CF, 0xFFD9705C},
    };

    static String[] bodyNames() { return new String[]{L.t("Grafit", "Graphite"), L.t("Gümüş", "Silver"), L.t("Kırmızı", "Red")}; }

    // ------------------------------------------------------------------ pure maths (unit-tested)
    static final int BPM = 92;
    /** VU rest and full-scale needle angles, degrees from vertical. */
    static final float VU_REST = -54f, VU_MAX = 48f;

    /** One VU ballistics step: first-order lag, tau 65 ms (99 % in 300 ms). */
    static float vuStep(float cur, float target, float dtMs) {
        float k = 1f - (float) Math.exp(-Math.max(0f, dtMs) / 65f);
        return cur + (target - cur) * k;
    }

    /** Beat envelope 0..1 at time t for a tempo: a hit on each beat that decays exponentially. */
    static float beatEnv(long tMs, int bpm) {
        float beat = 60000f / Math.max(1, bpm);
        float ph = (tMs % (long) beat) / beat;
        return (float) Math.exp(-ph * 5.0);
    }

    /** Tape wind radii {left, right} in tape-door units for progress 0..1: the tape moves from left to right. */
    static float[] reelRadii(float progress) {
        float p = Math.max(0f, Math.min(1f, progress));
        return new float[]{6f + 6f * (1f - p), 6f + 6f * p};
    }

    /** The three-digit tape counter for a playback position. */
    static String counter(long posMs) {
        long s = Math.max(0, posMs) / 1000L;
        return String.format(java.util.Locale.US, "%03d", s % 1000);
    }

    /** X of the radio-dial pointer for a temperature (scale −10…20 °C across 858 px from x 30). */
    static float dialX(float temp) {
        float t = Math.max(-10f, Math.min(20f, temp));
        return 30f + (t + 10f) / 30f * 858f;
    }

    /** Pose of a case relative to the focused one: −1 turned left (shows its spine), 0 front, +1 turned right. */
    static int poseOf(int index, int focus) { return index < focus ? -1 : index > focus ? 1 : 0; }

    /** Perspective of the shelf slot (CSS perspective 1100, origin 50 % 40 % of the 300×300 slot). */
    static final float PERSP = 1100f, ORIGIN_X = 150f, ORIGIN_Y = 120f, PIVOT_X = 150f, PIVOT_Y = 300f;

    /**
     * Projects four case-local 3D corners (x right, y down, z toward the viewer; pivot at the case's bottom centre)
     * after rotateY(deg), a lift ty and a push tz, into slot coordinates. Writes 8 floats into out.
     */
    static void project(float[] corners12, float deg, float ty, float tz, float[] out) {
        double r = Math.toRadians(deg);
        float cos = (float) Math.cos(r), sin = (float) Math.sin(r);
        for (int i = 0; i < 4; i++) {
            float x = corners12[i * 3], y = corners12[i * 3 + 1], z = corners12[i * 3 + 2];
            float xr = x * cos + z * sin, zr = -x * sin + z * cos;
            float X = PIVOT_X + xr, Y = PIVOT_Y + y + ty, Z = zr + tz;
            float s = PERSP / (PERSP - Z);
            out[i * 2] = ORIGIN_X + (X - ORIGIN_X) * s;
            out[i * 2 + 1] = ORIGIN_Y + (Y - ORIGIN_Y) * s;
        }
    }

    static final float CASE_W = 176f, CASE_H = 272f, CASE_D = 44f;
    static final float[] FRONT = {-88, -272, 22, 88, -272, 22, 88, 0, 22, -88, 0, 22};
    static final float[] SPINE = {-88, -272, -22, -88, -272, 22, -88, 0, 22, -88, 0, -22};
    static final float[] EDGE = {88, -272, 22, 88, -272, -22, 88, 0, -22, 88, 0, 22};
    /** Turned cases: ±52°, pushed back 30. Focused: front, 90 forward, 22 up. Remembered (dock has focus): 10 forward. */
    static final float TURN = 52f, BACK = -30f, LIFT = -22f, FORWARD = 90f, REMEMBER = 10f;

    // ------------------------------------------------------------------ fonts and paints
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    static Typeface font(Context c, String name, int weight) {
        String key = name + "@" + weight;
        Typeface t = FONTS.get(key);
        if (t != null) return t;
        try {
            Typeface.Builder b = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf");
            if (weight > 0) b.setFontVariationSettings("'wght' " + weight);
            t = b.build();
        } catch (Exception e) { t = null; }
        if (t == null) t = name.contains("mono") ? Typeface.MONOSPACE : Typeface.DEFAULT_BOLD;
        FONTS.put(key, t);
        return t;
    }

    static Typeface marker(Context c) { return font(c, "permanentmarker", 0); }
    static Typeface pen(Context c) { return font(c, "caveat", 700); }
    static Typeface mono(Context c) { return font(c, "jetbrainsmono", 800); }
    static Typeface sans(Context c, int w) { return font(c, "manrope", w); }

    static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    static Paint stroke(int color, float w) {
        Paint p = fill(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    static TextPaint text(Typeface tf, float size, int color, float spacing) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(color);
        p.setLetterSpacing(spacing);
        return p;
    }

    static int alpha(int c, float a) { return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0x00FFFFFF); }

    static ColorFilter dim(float f) {
        int v = Math.round(Math.max(0, Math.min(1, f)) * 255);
        return new LightingColorFilter((v << 16) | (v << 8) | v, 0);
    }

    private static final PathInterpolator DECEL = new PathInterpolator(.2f, .8f, .2f, 1f);
    private static final PathInterpolator BUMP = new PathInterpolator(.3f, .7f, .4f, 1f);

    /** Edge push: the item travels 6 px in the move direction and back (140 ms). */
    static void bump(View v, int dir) {
        v.animate().cancel();
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f, 0f);
        a.setDuration(140);
        a.setInterpolator(BUMP);
        final float d = Ui.px(6) * dir;
        a.addUpdateListener(an -> v.setTranslationX(d * (float) an.getAnimatedValue()));
        a.start();
    }

    /** A filled transport-style glyph for a deck key (24-unit box). */
    private static final Map<String, Path> KEY_GLYPHS = new HashMap<>();

    static synchronized Path keyGlyph(String id) {
        if (KEY_GLYPHS.isEmpty()) {
            put("dim", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zm0 3v12a6 6 0 0 0 0-12z");
            KEY_GLYPHS.put("sleep", rrects(new float[]{6, 5, 4.2f, 14, 1, 13.8f, 5, 4.2f, 14, 1}));
            put("alarm", "M12 3a6 6 0 0 0-6 6v4l-2 3h16l-2-3V9a6 6 0 0 0-6-6zM9.5 18a2.5 2.5 0 0 0 5 0z");
            put("today", "M5 6h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1zm1 5v7h12v-7zM8 3h2v4H8zM14 3h2v4h-2z");
            put("menu", "M3 5h18M3 12h18M3 19h18");
            put("music", "M7 4.5v15l12.5-7.5z");
            put("clean", "M14.5 3.5a5 5 0 0 0-5.6 6.6L3.5 15.5l5 5 5.4-5.4a5 5 0 0 0 6.6-5.6l-3 3-3.3-.7-.7-3.3z");
            put("wall", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zm0 6.2a2.8 2.8 0 1 1 0 5.6a2.8 2.8 0 1 1 0-5.6zM12 4.8l1.4 2.6h-2.8zM5.6 15.2l2.9-.6-1.4 2.4zM18.4 15.2l-1.5 1.8-1.4-2.4z");
            put("theme", "M3 6h18a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1h-3l-1.5-3h-9L6 19H3a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1zm4.5 4a2 2 0 1 0 0 4a2 2 0 1 0 0-4zm9 0a2 2 0 1 0 0 4a2 2 0 1 0 0-4z");
            KEY_GLYPHS.put("settings", rrects(new float[]{4, 5, 16, 2.4f, 1.2f, 4, 10.8f, 16, 2.4f, 1.2f, 4, 16.6f, 16, 2.4f, 1.2f,
                    13, 3.4f, 3.4f, 5.6f, 1, 6.5f, 9.2f, 3.4f, 5.6f, 1, 11, 15, 3.4f, 5.6f, 1}));
            put("light", "M9 18h6v1.6H9zM10 20.4h4V22h-4zM12 3a6 6 0 0 0-4 10.5c.8.8 1 1.5 1 2.5h6c0-1 .2-1.7 1-2.5A6 6 0 0 0 12 3z");
            put("apps", "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z");
            put("cast", "M3 6h18v12h-7v-2h5V8H5v2H3zM3 12a6 6 0 0 1 6 6H7a4 4 0 0 0-4-4zM3 16a2 2 0 0 1 2 2H3z");
        }
        Path p = KEY_GLYPHS.get(id);
        return p != null ? p : KEY_GLYPHS.get("apps");
    }

    private static void put(String id, String d) {
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        Ufuk.Svg.append(p, d);
        KEY_GLYPHS.put(id, p);
    }

    private static Path rrects(float[] v) {
        Path p = new Path();
        for (int i = 0; i + 4 < v.length; i += 5) p.addRoundRect(new RectF(v[i], v[i + 1], v[i] + v[i + 2], v[i + 1] + v[i + 3]), v[i + 4], v[i + 4], Path.Direction.CW);
        return p;
    }

    /** A bitmap at the screen's scale for a design-size area; its canvas is pre-scaled to design units. */
    static Bitmap bitmap(float w, float h, Canvas[] out) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, Ui.px(w)), Math.max(1, Ui.px(h)), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(b.getWidth() / w, b.getHeight() / h);
        out[0] = c;
        return b;
    }

    // ================================================================== the scene: wall, boombox, shelf, key bed
    static final class Scene extends View {
        private Bitmap bg;
        private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
        private int body = 0;
        private boolean night;
        private final Context ctx;
        // weather on the radio dial
        private String temp = "--", desc = "", city = "";
        private final String[] foreDay = {"", "", ""}, foreVal = {"", "", ""};
        private float tempValue = Float.NaN;
        private final TextPaint tTemp, tDeg, tDesc, tLab, tFcL, tFcV;
        private final Paint needle = fill(REC), needleGlow = fill(alpha(REC, .35f));
        // the live parts the scene drives
        Counter counter;
        Door door;
        Vu vu;
        Vfd vfd;
        Cap capL, capR;
        Tags tags;
        final List<Case> cases = new ArrayList<>();
        final List<Key> keys = new ArrayList<>();
        Menu menu;
        private boolean active, playing;
        private long lastMs, beatOrigin;
        private float vuL = VU_REST, vuR = VU_REST, reelL, reelR, progress;
        private final Random rnd = new Random(7);
        private float noiseL, noiseR;
        private long noiseAt;
        private static final long FRAME = 33;
        private final Runnable tick = this::step;
        private final RectF full = new RectF();

        Scene(Context c) {
            super(c);
            ctx = c;
            setFocusable(false);
            tTemp = text(sans(c, 700), 60, TEXT, -.02f);
            tDeg = text(sans(c, 700), 34, TEXT, 0);
            tDesc = text(sans(c, 600), 28, TEXT, 0);
            tLab = text(mono(c), 15, alpha(TEXT, .5f), .22f);
            tFcL = text(mono(c), 15, alpha(TEXT, .55f), .2f);
            tFcL.setTextAlign(Paint.Align.CENTER);
            tFcV = text(sans(c, 600), 32, TEXT, 0);
            tFcV.setTextAlign(Paint.Align.CENTER);
        }

        int body() { return body; }
        boolean night() { return night; }

        void setBody(int v) {
            v = Math.max(0, Math.min(BODIES.length - 1, v));
            if (v == body && bg != null) return;
            body = v;
            rebuild();
            if (counter != null) counter.setInk(BODIES[body][3]);
        }

        void setNight(boolean n) {
            if (n == night && bg != null) return;
            night = n;
            rebuild();
            if (door != null) door.setNight(n);
            if (vu != null) vu.setNight(n);
            if (capL != null) { capL.setNight(n); capR.setNight(n); }
            if (counter != null) counter.setNight(n);
            if (tags != null) tags.setNight(n);
            for (Case k : cases) k.setNight(n);
            for (Key k : keys) k.setNight(n);
            if (menu != null) menu.setNight(n);
        }

        private boolean photoBackground;

        void setPhotoBackground(boolean photo) {
            if (photoBackground == photo) return;
            photoBackground = photo;
            rebuild();
        }

        private void rebuild() {
            if (bg != null) bg.recycle();
            Canvas[] cv = new Canvas[1];
            bg = bitmap(1920, 1080, cv);
            paintStatic(cv[0], BODIES[body], night, photoBackground);
            invalidate();
        }

        void setWeather(String t, String d) {
            temp = t == null || t.isEmpty() ? "--" : t.replace("°", "").trim();
            try { tempValue = Float.parseFloat(temp.replace("−", "-")); } catch (Exception e) { tempValue = Float.NaN; }
            String dd = d == null ? "" : d.trim();
            if (!dd.isEmpty()) dd = dd.substring(0, 1).toUpperCase(L.locale()) + dd.substring(1);
            desc = TextUtils.ellipsize(dd, tDesc, 520, TextUtils.TruncateAt.END).toString();
            invalidate();
        }

        void setDays(String[][] f) {
            for (int i = 0; i < 3 && f != null && i + 1 < f.length; i++) {
                foreDay[i] = i == 0 ? L.t("YARIN", "TMRW") : f[i + 1][0].toUpperCase(L.locale());
                foreVal[i] = f[i + 1][1];
            }
            invalidate();
        }

        /** The music state from the player: drives the tape door, VU, speaker caps and the VFD. */
        void setTrack(boolean play, String title, String artist, long posMs, long durMs) {
            boolean had = playing;
            playing = play;
            progress = durMs > 0 ? posMs / (float) durMs : (posMs / 1000f % 2700f) / 2700f;
            boolean hasTrack = title != null && !title.isEmpty();
            if (door != null) door.setTape(hasTrack ? title : null, play, progress);
            if (vfd != null) vfd.set(play, hasTrack ? title : null, artist, posMs);
            if (play && !had) { beatOrigin = SystemClock.uptimeMillis(); kick(); }
            if (!play) settle();
        }

        void setActive(boolean on) {
            if (active == on) return;
            active = on;
            removeCallbacks(tick);
            if (on) kick(); else settle();
            if (counter != null) counter.setActive(on);
        }

        private void kick() {
            removeCallbacks(tick);
            if (active && playing) { lastMs = SystemClock.uptimeMillis(); post(tick); }
        }

        /** Stopped: needles rest left, caps at rest, nothing moves. */
        private void settle() {
            removeCallbacks(tick);
            if (!playing) { vuL = vuR = VU_REST; if (vu != null) vu.set(vuL, vuR); }
            if (capL != null) { capL.breathe(1f); capR.breathe(1f); }
        }

        private void step() {
            if (!active || !playing) return;
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(100, now - lastMs);
            lastMs = now;
            float env = beatEnv(now - beatOrigin, BPM);
            if (now - noiseAt > 90) { noiseAt = now; noiseL = rnd.nextFloat(); noiseR = rnd.nextFloat(); }
            float tL = VU_REST + (VU_MAX - VU_REST) * (.42f + .38f * env + .14f * noiseL);
            float tR = VU_REST + (VU_MAX - VU_REST) * (.40f + .36f * env + .16f * noiseR);
            vuL = vuStep(vuL, tL, dt);
            vuR = vuStep(vuR, tR, dt);
            float[] r = reelRadii(progress);
            reelL = (reelL + 180f * (9f / r[0]) * dt / 1000f) % 360f;
            reelR = (reelR + 180f * (9f / r[1]) * dt / 1000f) % 360f;
            if (vu != null) vu.set(vuL, vuR);
            if (door != null) door.spin(reelL, reelR);
            float s = 1f + .05f * env;
            if (capL != null) { capL.breathe(s); capR.breathe(s); }
            postDelayed(tick, FRAME);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(tick);
        }

        @Override protected void onDraw(Canvas c) {
            if (bg == null) rebuild();
            full.set(0, 0, getWidth(), getHeight());
            c.drawBitmap(bg, null, full, bmp);
            c.save();
            c.scale(getWidth() / 1920f, getHeight() / 1080f);
            c.translate(500, 58);
            // the weather on the radio band
            float tw = tTemp.measureText(temp);
            c.drawText(temp, 26, 64, tTemp);
            c.drawText("°", 26 + tw + 2, 40, tDeg);
            c.drawText(desc, 134, 44, tDesc);
            c.drawText(L.t("HAVA · BUGÜN", "WEATHER · TODAY"), 134, 66, tLab);
            float x = 892;
            for (int i = 2; i >= 0; i--) {
                if (foreVal[i].isEmpty()) continue;
                float w = Math.max(tFcL.measureText(foreDay[i]), tFcV.measureText(foreVal[i]));
                float cx = x - w / 2f;
                c.drawText(foreDay[i], cx, 28, tFcL);
                c.drawText(foreVal[i], cx, 63, tFcV);
                x -= w + 34;
            }
            if (!Float.isNaN(tempValue)) {
                float nx = dialX(tempValue);
                c.drawRect(nx - 3.5f, 70, nx + .5f, 96, needleGlow);
                c.drawRect(nx - 1.5f, 70, nx + 1.5f, 96, needle);
            }
            c.restore();
        }
    }

    // ------------------------------------------------------------------ the static picture
    static void paintStatic(Canvas c, int[] b, boolean night, boolean photoBackground) {
        int body1 = b[0], body2 = b[1], body3 = b[2], ink = b[3], rim = b[4];
        Paint p = fill(0);
        if (!photoBackground) {
            // wall + a warm pool of light, a little grain
            p.setShader(new LinearGradient(0, 0, 0, 1080, 0xFF1B1713, 0xFF0E0C0A, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 1920, 1080, p);
            c.save();
            c.scale(1f, 594f / 1344f * 1.0f, 960, 691);
            p.setShader(new RadialGradient(960, 691, 940, alpha(0xFFFFC478, .10f), 0, Shader.TileMode.CLAMP));
            c.drawCircle(960, 691, 940, p);
            c.restore();
            p.setShader(null);
            Random r = new Random(3);
            Paint g = fill(0);
            for (int i = 0; i < 26000; i++) {
                g.setColor(r.nextBoolean() ? 0x0CFFFFFF : 0x14000000);
                float x = r.nextFloat() * 1920, y = r.nextFloat() * 1080;
                c.drawRect(x, y, x + 1.4f, y + 1.4f, g);
            }
            if (night) c.drawColor(0xA6000000);
        }

        // the boombox: shadow, handle, body
        int dimBody = night ? 0x94000000 : 0;
        Paint sh = fill(0x8C000000);
        sh.setMaskFilter(new BlurMaskFilter(40, BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(new RectF(84, 62, 1836, 518), 46, 46, sh);
        Paint hd = stroke(0xFFD9D6CF, 10);
        hd.setShader(new LinearGradient(790, 0, 1130, 0, new int[]{0xFF8A8780, 0xFFE6E3DC, 0xFFD9D6CF, 0xFF8A8780}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(800, 7, 1120, 62), 20, 20, hd);
        RectF bb = new RectF(64, 22, 1856, 488);
        p.setShader(new LinearGradient(0, 22, 0, 488, new int[]{body1, body2, body3}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(bb, 46, 46, p);
        p.setShader(new LinearGradient(0, 22, 0, 488, new int[]{0x1AFFFFFF, 0, 0, 0x59000000}, new float[]{0, .06f, .93f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(bb, 46, 46, p);
        p.setShader(null);
        Paint hl = stroke(0x1FFFFFFF, 2);
        c.drawArc(new RectF(65, 23, 157, 115), 180, 90, false, hl);
        c.drawLine(110, 24, 1810, 24, hl);
        c.drawArc(new RectF(1763, 23, 1855, 115), 270, 90, false, hl);
        // trim and moulding grooves
        p.setShader(new LinearGradient(484, 0, 1436, 0, new int[]{0, rim, rim, 0}, new float[]{0, .08f, .92f, 1}, Shader.TileMode.CLAMP));
        p.setAlpha(150);
        c.drawRect(484, 28, 1436, 30, p);
        p.setShader(null);
        p.setAlpha(255);
        for (int y = 466; y < 480; y += 7) {
            p.setColor(0x47000000);
            c.drawRect(504, y, 1416, y + 2, p);
            p.setColor(0x0FFFFFFF);
            c.drawRect(504, y + 2, 1416, y + 4, p);
        }
        // speakers: a chrome ring, a perforated grille, the cone's rings (the cap is its own view)
        speaker(c, 290, 262);
        speaker(c, 1630, 262);
        if (night) {   // body, handle and speakers sink to ~45 %
            Paint n = fill(dimBody);
            c.drawRoundRect(bb, 46, 46, n);
            c.drawRect(790, 0, 1130, 40, n);
        }

        // instruments keep their light at night
        // radio dial
        RectF dial = new RectF(500, 58, 1420, 154);
        p.setShader(new LinearGradient(0, 58, 0, 154, 0xFF0F1210, 0xFF191D1A, Shader.TileMode.CLAMP));
        c.drawRoundRect(dial, 14, 14, p);
        p.setShader(new LinearGradient(0, 58, 0, 72, 0xCC000000, 0, Shader.TileMode.CLAMP));
        c.drawRoundRect(dial, 14, 14, p);
        p.setShader(new LinearGradient(500, 58, 640, 860, 0x1AFFFFFF, 0, Shader.TileMode.CLAMP));
        c.drawRoundRect(dial, 14, 14, p);
        p.setShader(null);
        c.drawLine(514, 155, 1406, 155, stroke(0x1FFFFFFF, 1));
        for (int i = 0; i <= 60; i++) {
            float x = 500 + 30 + i * 14.3f;
            boolean big = i % 10 == 0;
            Paint t = stroke(alpha(TEXT, big ? .55f : .25f), big ? 2 : 1.2f);
            t.setStrokeCap(Paint.Cap.BUTT);
            c.drawLine(x, 58 + (big ? 80 : 86), x, 58 + 94, t);
        }
        c.drawLine(530, 152, 1388, 152, stroke(alpha(TEXT, .25f), 1));

        // the counter: silk-screen labels and the window
        TextPaint lab = text(Typeface.MONOSPACE, 15, alpha(ink, .55f), .3f);
        lab.setFakeBoldText(true);
        c.drawText(L.t("SAYAÇ", "COUNTER"), 500, 188, lab);
        lab.setTextAlign(Paint.Align.RIGHT);
        c.drawText(L.t("SA · DK", "HR · MIN"), 872, 188, lab);
        ring(c, new RectF(500, 196, 872, 344), 12, rim, 5);
        p.setColor(0xFF0B0A09);
        c.drawRoundRect(new RectF(500, 196, 872, 344), 12, 12, p);
        // tape door and VU frames
        if (night) glow(c, new RectF(904, 172, 1204, 404), 14, 0x59FFAA50, 40);
        ring(c, new RectF(904, 172, 1204, 404), 14, rim, 4);
        p.setShader(new LinearGradient(0, 172, 0, 404, 0xFF0D0C0B, 0xFF1A1816, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(904, 172, 1204, 404), 14, 14, p);
        p.setShader(null);
        for (int i = 0; i < 2; i++) {
            RectF m = new RectF(1224, 172 + i * 122, 1420, 282 + i * 122);
            if (night) glow(c, m, 10, 0x73FFA03C, 30);
            ring(c, m, 10, rim, 4);
        }
        // VFD strip
        RectF lcd = new RectF(500, 418, 1420, 468);
        p.setShader(new LinearGradient(0, 418, 0, 468, 0xFF081311, 0xFF0C1A17, Shader.TileMode.CLAMP));
        c.drawRoundRect(lcd, 10, 10, p);
        p.setShader(new LinearGradient(0, 418, 0, 428, 0xCC000000, 0, Shader.TileMode.CLAMP));
        c.drawRoundRect(lcd, 10, 10, p);
        p.setShader(null);
        c.drawLine(510, 469, 1410, 469, stroke(0x1AFFFFFF, 1));

        // the shelf recess (the lip and the tape labels are drawn above the cases, by Tags)
        p.setShader(new LinearGradient(0, 520, 0, 820, new int[]{0x8C000000, 0x26000000, 0x0DFFD296}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(120, 520, 1800, 826), 6, 6, p);
        p.setShader(null);
        if (night) c.drawRect(120, 520, 1800, 826, fill(0x47000000));

        // the key bed with grooves between the groups
        RectF kb = new RectF(176, 884, 1744, 1030);
        p.setShader(new LinearGradient(0, 884, 0, 1030, body3, 0xFF0B0A09, Shader.TileMode.CLAMP));
        c.drawRoundRect(kb, 18, 18, p);
        p.setShader(new LinearGradient(0, 884, 0, 904, 0xD9000000, 0, Shader.TileMode.CLAMP));
        c.drawRoundRect(kb, 18, 18, p);
        p.setShader(null);
        c.drawLine(196, 1031, 1724, 1031, stroke(0x14FFFFFF, 1));
        for (float gx : KEY_GROOVES) {
            Paint gp = fill(0);
            gp.setShader(new LinearGradient(0, 898, 0, 994, new int[]{0, 0x1FFFFFFF, 0}, null, Shader.TileMode.CLAMP));
            c.drawRect(gx, 898, gx + 2, 994, gp);
        }
        if (night) c.drawRoundRect(kb, 18, 18, fill(0x73000000));
    }

    private static void ring(Canvas c, RectF r, float rad, int rim, float w) {
        Paint p = fill(0x59000000);
        RectF o = new RectF(r.left - w - 2, r.top - w - 2, r.right + w + 2, r.bottom + w + 2);
        c.drawRoundRect(o, rad + w + 2, rad + w + 2, p);
        p.setColor(rim);
        RectF m = new RectF(r.left - w, r.top - w, r.right + w, r.bottom + w);
        c.drawRoundRect(m, rad + w, rad + w, p);
        p.setColor(0x59000000);
        RectF i = new RectF(r.left - 1.5f, r.top - 1.5f, r.right + 1.5f, r.bottom + 1.5f);
        c.drawRoundRect(i, rad + 1.5f, rad + 1.5f, p);
    }

    private static void glow(Canvas c, RectF r, float rad, int color, float blur) {
        if (c == null) return;
        Paint p = fill(color);
        p.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.OUTER));
        c.drawRoundRect(r, rad, rad, p);
    }

    private static void speaker(Canvas c, float cx, float cy) {
        Paint sh = fill(0x99000000);
        sh.setMaskFilter(new BlurMaskFilter(12, BlurMaskFilter.Blur.NORMAL));
        c.drawCircle(cx, cy + 6, 178, sh);
        Paint rim = fill(0);
        SweepGradient sg = new SweepGradient(cx, cy, new int[]{0xFFF2F0EA, 0xFF7D7A74, 0xFFD9D6CF, 0xFF5F5C57, 0xFFE8E5DE, 0xFF6D6A65, 0xFFF2F0EA},
                new float[]{0, .18f, .32f, .50f, .66f, .82f, 1});
        Matrix m = new Matrix();
        m.setRotate(210 - 90, cx, cy);
        sg.setLocalMatrix(m);
        rim.setShader(sg);
        c.drawCircle(cx, cy, 178, rim);
        c.drawCircle(cx, cy, 178, stroke(0x66000000, 1));
        float gr = 165;
        Paint base = fill(0);
        base.setShader(new RadialGradient(cx - gr * .24f, cy - gr * .4f, gr * 1.5f, new int[]{0xFF8F8C86, 0xFF55524D, 0xFF2A2826}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, gr, base);
        // cone rings
        Paint ringP = fill(0);
        ringP.setShader(new RadialGradient(cx, cy, gr, new int[]{0, 0, 0x73000000, 0, 0, 0x80000000, 0, 0},
                new float[]{0, .22f, .23f, .27f, .62f, .64f, .70f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, gr, ringP);
        // perforation
        Bitmap dot = Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888);
        new Canvas(dot).drawCircle(4.5f, 4.5f, 2.0f, fill(0xEB080706));
        Paint holes = fill(0xFFFFFFFF);
        holes.setShader(new BitmapShader(dot, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        c.drawCircle(cx, cy, gr, holes);
        // inner shadow at the rim
        Paint in = fill(0);
        in.setShader(new RadialGradient(cx, cy + 8, gr, new int[]{0, 0, 0xA6000000}, new float[]{0, .86f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, gr, in);
    }

    /** Groove x positions between the deck key groups (keys 156 + 2·4 margin, gaps 44, centred). */
    static final float[] KEY_GROOVES = {527, 1063};

    // ================================================================== the drum counter (clock) and the date tape
    static final class Counter extends View {
        static final float W = 384, H = 232;
        private final TextPaint digit, dymo;
        private final Paint drumBg = fill(0xFF151412), colon = fill(alpha(0xFFE9E1CF, .85f)), shade = fill(0), lens = fill(0),
                tapeP = fill(0), tapeEdge = stroke(0x4DFFFFFF, 1), nightP = fill(0x33000000), tapeSh = fill(0x73000000);
        private final int[] cur = {-1, -1, -1, -1}, prev = {0, 0, 0, 0};
        private final long[] rollAt = {-1, -1, -1, -1};
        private String date = "";
        private float dateW;
        private boolean active, night;
        private final PathInterpolator roll = new PathInterpolator(.3f, .7f, .2f, 1f);
        private final Runnable minute = this::refresh;
        private final char[] one = new char[1];
        private static final float[] DX = {11, 93, 203, 285};

        Counter(Context c) {
            super(c);
            digit = text(mono(c), 112, 0xFFF1EBDD, -.03f);
            digit.setTextAlign(Paint.Align.CENTER);
            dymo = text(mono(c), 25, 0xFFFBEDE3, .14f);
            dymo.setShadowLayer(0, 0, -1, 0x59000000);
            shade.setShader(new LinearGradient(0, 32, 0, 164, new int[]{0xD9000000, 0x40000000, 0x0DFFFFFF, 0x40000000, 0xE0000000},
                    new float[]{0, .22f, .48f, .76f, 1}, Shader.TileMode.CLAMP));
            lens.setShader(new LinearGradient(0, 24, 30, 172, new int[]{0x29FFFFFF, 0x05FFFFFF, 0}, new float[]{0, .38f, .6f}, Shader.TileMode.CLAMP));
            tapeP.setShader(new LinearGradient(0, 186, 0, 226, 0xFFD23A2B, 0xFFA92A1F, Shader.TileMode.CLAMP));
            tapeSh.setMaskFilter(null);
        }

        void setInk(int ink) { invalidate(); }
        void setNight(boolean n) { night = n; invalidate(); }

        void setActive(boolean on) {
            active = on;
            removeCallbacks(minute);
            if (on) refresh();
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); refresh(); }
        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(minute); }

        private void refresh() {
            Calendar k = Calendar.getInstance();
            int h = k.get(Calendar.HOUR_OF_DAY), m = k.get(Calendar.MINUTE);
            int[] d = {h / 10, h % 10, m / 10, m % 10};
            long now = SystemClock.uptimeMillis();
            for (int i = 0; i < 4; i++) {
                if (cur[i] >= 0 && cur[i] != d[i]) { prev[i] = cur[i]; rollAt[i] = now + i * 40L; }
                cur[i] = d[i];
            }
            String[] days = L.t("PAZAR,PAZARTESİ,SALI,ÇARŞAMBA,PERŞEMBE,CUMA,CUMARTESİ", "SUNDAY,MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY").split(",");
            String[] months = L.t("OCAK,ŞUBAT,MART,NİSAN,MAYIS,HAZİRAN,TEMMUZ,AĞUSTOS,EYLÜL,EKİM,KASIM,ARALIK",
                    "JANUARY,FEBRUARY,MARCH,APRIL,MAY,JUNE,JULY,AUGUST,SEPTEMBER,OCTOBER,NOVEMBER,DECEMBER").split(",");
            date = days[k.get(Calendar.DAY_OF_WEEK) - 1] + " · " + k.get(Calendar.DAY_OF_MONTH) + " " + months[k.get(Calendar.MONTH)];
            dateW = dymo.measureText(date);
            invalidate();
            removeCallbacks(minute);
            if (active || isAttachedToWindow()) postDelayed(minute, 60_000L - (System.currentTimeMillis() % 60_000L) + 30);
        }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            boolean anim = false;
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            for (int i = 0; i < 4; i++) {
                float x = DX[i];
                c.drawRoundRect(x, 32, x + 76, 164, 4, 4, drumBg);
                c.save();
                c.clipRect(x, 32, x + 76, 164);
                float off = 0;
                if (rollAt[i] >= 0) {
                    float u = Math.max(0f, Math.min(1f, (now - rollAt[i]) / 450f));
                    off = roll.getInterpolation(u) * 132f;
                    if (u >= 1f) rollAt[i] = -1; else anim = true;
                    one[0] = (char) ('0' + prev[i]);
                    c.drawText(one, 0, 1, x + 38, 32 + 106 - off, digit);
                }
                one[0] = (char) ('0' + Math.max(0, cur[i]));
                c.drawText(one, 0, 1, x + 38, 32 + 106 + (rollAt[i] >= 0 ? 132 - off : 0), digit);
                c.restore();
                c.drawRect(x, 32, x + 76, 164, shade);
            }
            c.drawRoundRect(178, 72, 190, 84, 2, 2, colon);
            c.drawRoundRect(178, 114, 190, 126, 2, 2, colon);
            c.drawRoundRect(0, 24, 372, 172, 12, 12, lens);
            if (night) c.drawRoundRect(0, 24, 372, 172, 12, 12, nightP);
            // the label-maker tape: the date
            c.save();
            c.rotate(-1f, 0, 206);
            float w = dateW + 36;
            c.drawRect(2, 190, w + 2, 230, tapeSh);
            c.drawRoundRect(0, 186, w, 226, 3, 3, tapeP);
            c.drawLine(3, 187, w - 3, 187, tapeEdge);
            c.drawText(date, 18, 215, dymo);
            c.restore();
            c.restore();
            if (anim) postInvalidateOnAnimation();
        }
    }

    // ================================================================== the tape door
    static final class Door extends View {
        static final float W = 300, H = 232;
        private Bitmap shell;
        private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG), pack = fill(0xFF4A2F1F), glass = fill(0x0FFFFFFF),
                hubW = fill(0xFFEFE8D8), hubD = fill(0xFF1A1816), tooth = fill(0xFFE9E2D2), smoke = fill(0), lit = fill(0),
                ledOff = fill(0xFF3B2A25), ledOn = fill(0xFF8BE38E), ledGlow = fill(0x668BE38E);
        private final TextPaint tag, label;
        private String title;
        private String shown = "";
        private boolean playing, night;
        private float progress, angL, angR;
        private final RectF win = new RectF(25, 23.5f, 75, 36.5f);
        private final Path clip = new Path();

        Door(Context c) {
            super(c);
            tag = text(mono(c), 13, alpha(TEXT, .55f), .24f);
            label = text(marker(c), 7.4f, 0xFF1B1915, 0);
            smoke.setShader(new LinearGradient(0, 0, 120, 300, new int[]{0x2EFFFFFF, 0x08FFFFFF, 0x1F000000, 0x0FFFFFFF}, new float[]{0, .32f, .6f, 1}, Shader.TileMode.CLAMP));
            lit.setShader(new RadialGradient(150, 139, 190, new int[]{0x52FFBE6E, 0}, new float[]{0, .7f}, Shader.TileMode.CLAMP));
            ledGlow.setMaskFilter(null);
            clip.addRoundRect(new RectF(0, 0, W, H), 14, 14, Path.Direction.CW);
            setTape(null, false, 0);
        }

        void setNight(boolean n) { night = n; invalidate(); }

        void setTape(String t, boolean play, float p) {
            title = t;
            playing = play;
            progress = p;
            String s = t == null ? L.t("Boş kaset", "Blank tape") : t;
            shown = TextUtils.ellipsize(s, label, 80, TextUtils.TruncateAt.END).toString();
            invalidate();
        }

        void spin(float l, float r) { angL = l; angR = r; invalidate(); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (shell != null) shell.recycle();
            Canvas[] cv = new Canvas[1];
            shell = bitmap(100, 63.5f, cv);
            drawShell(cv[0]);
        }

        private static void drawShell(Canvas c) {
            Paint p = fill(0);
            p.setShader(new LinearGradient(0, 0, 0, 63.5f, 0xFF3B3834, 0xFF1D1B19, Shader.TileMode.CLAMP));
            c.drawRoundRect(.5f, .5f, 99.5f, 63, 3.5f, 3.5f, p);
            p.setShader(null);
            c.drawRoundRect(.5f, .5f, 99.5f, 63, 3.5f, 3.5f, stroke(0x2EFFFFFF, .5f));
            p.setColor(PAPER);
            c.drawRoundRect(5, 4, 95, 44, 2, 2, p);
            p.setColor(REC);
            c.drawRect(5, 4, 95, 10, p);
            p.setColor(0xFFF5C842);
            c.drawRect(5, 10, 95, 12, p);
            TextPaint a = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            a.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            a.setTextSize(3.6f);
            a.setColor(0xFFFBEDE3);
            c.drawText("A", 9, 9, a);
            c.drawLine(9, 21, 91, 21, stroke(0x663C5AAA, .35f));
            p.setColor(0xFF141311);
            c.drawRoundRect(19, 22, 81, 38, 3, 3, p);
            p.setColor(0xFF2A1D15);
            c.drawRect(25, 23.5f, 75, 36.5f, p);
            Path tr = new Path();
            tr.moveTo(18, 63); tr.lineTo(22, 48); tr.lineTo(78, 48); tr.lineTo(82, 63); tr.close();
            p.setColor(0xFF2B2926);
            c.drawPath(tr, p);
            c.drawPath(tr, stroke(0x1FFFFFFF, .4f));
            p.setColor(0xFF0D0C0B);
            c.drawCircle(30, 56, 1.4f, p);
            c.drawCircle(70, 56, 1.4f, p);
            c.drawRoundRect(45, 52, 55, 57, 1, 1, p);
            c.drawCircle(4, 59, 1, p);
            c.drawCircle(96, 59, 1, p);
        }

        private void hub(Canvas c, float cx, float cy, float ang) {
            c.drawCircle(cx, cy, 4.6f, hubW);
            c.drawCircle(cx, cy, 3.1f, hubD);
            c.save();
            c.rotate(ang, cx, cy);
            for (int k = 0; k < 6; k++) {
                c.rotate(60, cx, cy);
                c.drawRect(cx + 3.2f - .55f, cy - .55f, cx + 3.2f + .55f, cy + .55f, tooth);
            }
            c.restore();
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            c.clipPath(clip);
            if (night) c.drawRect(0, 0, W, H, lit);
            // the tag line: play LED, side A
            c.drawCircle(18.5f, 17, 4.5f, playing ? ledOn : ledOff);
            if (playing) c.drawCircle(18.5f, 17, 7, ledGlow);
            c.drawText(L.t("ÇAL", "PLAY"), 28, 21, tag);
            String side = L.t("TARAF A", "SIDE A");
            c.drawText(side, W - 14 - tag.measureText(side), 21, tag);
            // the cassette: 100×63.5 units in a 272×173 box
            c.translate(14, 30);
            c.scale(2.72f, 2.72f);
            if (shell != null) c.drawBitmap(shell, null, new RectF(0, 0, 100, 63.5f), bmp);
            float[] r = reelRadii(progress);
            c.save();
            c.clipRect(win);
            c.drawCircle(35, 30, r[0], pack);
            c.drawCircle(65, 30, r[1], pack);
            c.drawRect(win, glass);
            c.restore();
            hub(c, 35, 30, angL);
            hub(c, 65, 30, angR);
            c.drawText(shown, 10, 19.2f, label);
            c.restore();
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            c.drawRoundRect(0, 0, W, H, 14, 14, smoke);
            c.restore();
        }
    }

    // ================================================================== VU meters
    static final class Vu extends View {
        static final float W = 196, H = 232;
        private Bitmap faceL, faceR;
        private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG), ndl = stroke(0xFF141210, 2), tip = stroke(0xFFC8321F, 2), glowP = fill(0);
        private float aL = VU_REST, aR = VU_REST;
        private boolean night;
        private final RectF dst = new RectF();

        Vu(Context c) {
            super(c);
            ndl.setStrokeCap(Paint.Cap.BUTT);
            tip.setStrokeCap(Paint.Cap.BUTT);
            glowP.setShader(new RadialGradient(98, 110, 120, new int[]{0x6BFF9628, 0x29FF781E, 0}, new float[]{0, .6f, 1}, Shader.TileMode.CLAMP));
        }

        void setNight(boolean n) { night = n; invalidate(); }
        void set(float l, float r) { aL = l; aR = r; invalidate(); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            faceL = face(getContext(), L.t("SOL", "LEFT"));
            faceR = face(getContext(), L.t("SAĞ", "RIGHT"));
        }

        private static Bitmap face(Context ctx, String ch) {
            Canvas[] cv = new Canvas[1];
            Bitmap b = bitmap(196, 110, cv);
            Canvas c = cv[0];
            float cx = 98, cy = 140, R = 116;
            Paint p = fill(0);
            p.setShader(new LinearGradient(0, 0, 0, 110, 0xFFF3E4B8, 0xFFE2CC92, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 196, 110, p);
            float rr = R - 14;
            RectF arc = new RectF(cx - rr, cy - rr, cx + rr, cy + rr);
            Paint a1 = stroke(0xFF2A2520, 1.4f);
            a1.setStrokeCap(Paint.Cap.BUTT);
            c.drawArc(arc, -90 - 50, 68, false, a1);
            Paint a2 = stroke(0xFFC8321F, 4);
            a2.setStrokeCap(Paint.Cap.BUTT);
            c.drawArc(arc, -90 + 18, 30, false, a2);
            int[][] dB = {{-20, -50}, {-10, -31}, {-7, -21}, {-5, -12}, {-3, -2}, {-1, 10}, {0, 18}, {1, 27}, {2, 37}, {3, 48}};
            TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            t.setTypeface(font(ctx, "jetbrainsmono", 700));
            t.setTextSize(11);
            t.setTextAlign(Paint.Align.CENTER);
            for (int[] d : dB) {
                double r = Math.toRadians(d[1]);
                boolean big = d[0] == -20 || d[0] == -10 || d[0] == -5 || d[0] == 0 || d[0] == 3;
                int col = d[0] >= 0 ? 0xFFC8321F : 0xFF2A2520;
                float in = R - (big ? 24 : 20), out = R - 14;
                Paint l = stroke(col, big ? 2.2f : 1.4f);
                l.setStrokeCap(Paint.Cap.BUTT);
                c.drawLine(cx + (float) Math.sin(r) * in, cy - (float) Math.cos(r) * in, cx + (float) Math.sin(r) * out, cy - (float) Math.cos(r) * out, l);
                if (big) {
                    t.setColor(col);
                    float lr = R - 34;
                    c.drawText(d[0] > 0 ? "+" + d[0] : String.valueOf(d[0]), cx + (float) Math.sin(r) * lr, cy - (float) Math.cos(r) * lr + 4, t);
                }
            }
            TextPaint vu = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            vu.setTypeface(sans(ctx, 800));
            vu.setTextSize(18);
            vu.setTextAlign(Paint.Align.CENTER);
            vu.setColor(alpha(0xFF2A2520, .8f));
            c.drawText("VU", 98, 84, vu);
            p.setShader(null);
            p.setColor(0xFF1B1916);
            c.drawRect(0, 96, 196, 110, p);
            p.setColor(0x26FFFFFF);
            c.drawRect(0, 96, 196, 97, p);
            TextPaint chp = text(mono(ctx), 12, 0xFFD9CDB0, .12f);
            c.drawText(ch, 12, 107, chp);
            return b;
        }

        private void meter(Canvas c, Bitmap face, float top, float ang) {
            dst.set(0, top, 196, top + 110);
            if (face != null) c.drawBitmap(face, null, dst, bmp);
            c.save();
            c.clipRect(0, top, 196, top + 96);
            c.rotate(ang, 98, top + 140);
            c.drawLine(98, top + 140, 98, top + 140 - 108, ndl);
            c.drawLine(98, top + 140 - 86, 98, top + 140 - 108, tip);
            c.restore();
            if (night) { c.save(); c.translate(0, top); c.drawRect(0, 0, 196, 110, glowP); c.restore(); }
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            meter(c, faceL, 0, aL);
            meter(c, faceR, 122, aR);
            c.restore();
        }
    }

    // ================================================================== VFD strip
    static final class Vfd extends View {
        static final float W = 920, H = 50;
        private final TextPaint key, track, artist, small, count;
        private String k = "", t = "", a = "", n = "000";

        Vfd(Context c) {
            super(c);
            key = text(mono(c), 15, alpha(VFD, .75f), .24f);
            track = text(sans(c, 600), 27, VFD_TRACK, 0);
            track.setShadowLayer(10, 0, 0, alpha(VFD, .45f));
            artist = text(sans(c, 600), 27, alpha(VFD_TRACK, .62f), 0);
            small = text(mono(c), 15, alpha(VFD, .7f), .24f);
            count = text(mono(c), 28, VFD, .08f);
            count.setShadowLayer(10, 0, 0, alpha(VFD, .5f));
            set(false, null, null, 0);
        }

        void set(boolean play, String title, String by, long posMs) {
            boolean has = title != null && !title.isEmpty();
            k = play ? L.t("ŞİMDİ ÇALIYOR", "NOW PLAYING") : has ? L.t("DURAKLADI", "PAUSED") : L.t("MÜZİK", "MUSIC");
            float room = 920 - 40 - key.measureText(k) - 18 - 18 - 150;
            if (!has) {
                t = "YouTube";
                a = " · " + L.t("OK ile bir liste seç", "pick a list with OK");
            } else {
                t = TextUtils.ellipsize(title, track, room * .7f, TextUtils.TruncateAt.END).toString();
                a = by == null || by.isEmpty() ? "" : TextUtils.ellipsize(" · " + by, artist, room - track.measureText(t), TextUtils.TruncateAt.END).toString();
            }
            n = has ? counter(posMs) : "000";
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            float x = 20;
            c.drawText(k, x, 31, key);
            x += key.measureText(k) + 18;
            c.drawText(t, x, 35, track);
            c.drawText(a, x + track.measureText(t), 35, artist);
            float nw = count.measureText(n);
            c.drawText(n, W - 20 - nw, 36, count);
            String s = L.t("SAYAÇ", "COUNT");
            c.drawText(s, W - 20 - nw - 10 - small.measureText(s), 34, small);
            c.restore();
        }
    }

    // ================================================================== a speaker dust cap (breathes on the beat)
    static final class Cap extends View {
        static final float W = 124;
        private final Paint ring = fill(0x59000000), cap = fill(0), shadow = fill(0x80000000), dark = fill(0x94000000);
        private boolean night;

        Cap(Context c) {
            super(c);
            shadow.setMaskFilter(new BlurMaskFilter(10, BlurMaskFilter.Blur.NORMAL));
            setLayerType(LAYER_TYPE_SOFTWARE, null);   // blur once into the layer; breathing only scales the view
            cap.setShader(new RadialGradient(62 - 46 * .28f, 62 - 46 * .4f, 80, new int[]{0xFFD8D5CE, 0xFF6C6964, 0xFF262422}, new float[]{0, .45f, .8f}, Shader.TileMode.CLAMP));
        }

        void setNight(boolean n) { night = n; invalidate(); }

        void breathe(float s) { setScaleX(s); setScaleY(s); }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / W);
            c.drawCircle(62, 70, 50, shadow);
            c.drawCircle(62, 62, 53, ring);
            c.drawCircle(62, 62, 46, cap);
            if (night) c.drawCircle(62, 62, 53, dark);
            c.restore();
        }
    }

    // ================================================================== the ☰ chrome knob
    static final class Menu extends View {
        static final float W = 62;
        private final Paint chrome = fill(0), disc = fill(0), bar = fill(0xFFE8E0CE), focusP = stroke(FOCUS, 3), halo = fill(0), dark = fill(0x80000000);
        private boolean night;

        Menu(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            SweepGradient sg = new SweepGradient(31, 31, new int[]{0xFFF4F2EC, 0xFF8A8780, 0xFFE3E0D9, 0xFF6E6B66, 0xFFF4F2EC}, new float[]{0, .25f, .45f, .7f, 1});
            chrome.setShader(sg);
            disc.setShader(new RadialGradient(27, 21, 30, 0xFF3C3934, 0xFF191816, Shader.TileMode.CLAMP));
            halo.setShader(new RadialGradient(31, 31, 31, new int[]{alpha(FOCUS, .5f), 0}, null, Shader.TileMode.CLAMP));
        }

        void setNight(boolean n) { night = n; invalidate(); }

        @Override protected void onFocusChanged(boolean f, int d, android.graphics.Rect r) { super.onFocusChanged(f, d, r); invalidate(); }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / W);
            boolean f = isFocused();
            c.drawCircle(31, 31, 31, chrome);
            c.drawCircle(31, 31, 23, disc);
            for (int i = 0; i < 3; i++) c.drawRoundRect(21, 23 + i * 7.5f, 41, 26 + i * 7.5f, 1.5f, 1.5f, bar);
            if (night && !f) c.drawCircle(31, 31, 31, dark);
            if (f) c.drawCircle(31, 31, 29.5f, focusP);
            c.restore();
        }
    }

    // ================================================================== a mixtape case on the shelf
    static final class Case extends View {
        /** The view covers the 300-wide slot from y 480 to 832 (the slot itself starts at 520). */
        static final float W = 300, H = 352, TOP = 40;
        final int index;
        final String label;
        private Bitmap front, left, right, halo, floor;
        private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG), fade = new Paint(Paint.FILTER_BITMAP_FLAG),
                ring = stroke(FOCUS, 3), ring2 = stroke(0x8C140F0A, 3), sweep = fill(0);
        private final Matrix sweepM = new Matrix();
        private final LinearGradient sweepShader;
        private final ColorFilter dim72 = dim(.72f), dim62 = dim(.62f);
        private final String pkg, style;
        private final Drawable icon;
        private int pose = 1, fromPose = 1;     // -1 left, 0 front, +1 right
        private boolean focused, remembered, night;
        private long poseAt = -1, sweepAt = -1;
        private final RectF fr = new RectF(), dst = new RectF();
        /** −1 first in the row, +1 last, 0 between (edge push). */
        int edge;

        Case(Context c, int index, String pkg, String label, Drawable icon) {
            super(c);
            this.index = index;
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.style = styleFor(pkg, index);
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            sweepShader = new LinearGradient(0, 0, 70, 0, new int[]{0, 0x73FFFFFF, 0}, null, Shader.TileMode.CLAMP);
            sweep.setShader(sweepShader);
        }

        static String styleFor(String pkg, int index) {
            if (pkg == null) return "kraft";
            switch (pkg) {
                case "com.google.android.youtube.tv": return "red";
                case "com.google.android.youtube.tvmusic": return "paper";
                case "com.android.vending": return "yellow";
            }
            return new String[]{"red", "teal", "paper", "yellow"}[index % 4];
        }

        void setNight(boolean n) { night = n; invalidate(); }

        /** focus index of the shelf and whether the shelf row has the focus. */
        void applyPose(int focusIdx, boolean shelfHasFocus, boolean animate) {
            int np = poseOf(index, focusIdx);
            boolean nf = np == 0 && shelfHasFocus, nr = np == 0 && !shelfHasFocus;
            if (np != pose || nf != focused || nr != remembered) {
                fromPose = animate ? pose : np;
                if (nf && !focused && animate) sweepAt = SystemClock.uptimeMillis() + 80;
                pose = np;
                focused = nf;
                remembered = nr;
                poseAt = animate ? SystemClock.uptimeMillis() : -1;
                invalidate();
            }
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && edge < 0 || code == KeyEvent.KEYCODE_DPAD_RIGHT && edge > 0) {
                bump(this, edge);
                return true;
            }
            return super.onKeyDown(code, e);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            build();
        }

        private void build() {
            Canvas[] cv = new Canvas[1];
            front = bitmap(CASE_W, CASE_H, cv);
            paintFront(getContext(), cv[0], style, label, pkg, icon);
            Bitmap spine = bitmap(CASE_D, CASE_H, cv);
            paintSpine(getContext(), cv[0], style, label);
            Bitmap edgeB = bitmap(CASE_D, CASE_H, cv);
            Paint e = fill(0);
            e.setShader(new LinearGradient(0, 0, CASE_D, 0, new int[]{0x4DD2DCE0, 0x8C3C4042, 0xBF282828, 0x8C3C4042, 0x4DD2DCE0}, null, Shader.TileMode.CLAMP));
            cv[0].drawRoundRect(0, 0, CASE_D, CASE_H, 2, 2, e);
            left = posed(spine, true);
            right = posed(edgeB, false);
            spine.recycle();
            edgeB.recycle();
            halo = bitmap(W, H, cv);
            Paint hp = fill(0);
            cv[0].save();
            cv[0].scale(1f, 1.15f, 150, TOP + 175);
            hp.setShader(new RadialGradient(150, TOP + 175, 140, new int[]{0x57FFC45A, 0}, new float[]{0, 1}, Shader.TileMode.CLAMP));
            cv[0].drawCircle(150, TOP + 175, 140, hp);
            cv[0].restore();
            floor = bitmap(W, 40, cv);
            cv[0].save();
            cv[0].scale(1f, .1f, 150, 20);
            Paint fp = fill(0);
            fp.setShader(new RadialGradient(150, 20, 110, new int[]{0x99000000, 0}, new float[]{0, .7f}, Shader.TileMode.CLAMP));
            cv[0].drawCircle(150, 20, 110, fp);
            cv[0].restore();
        }

        /** A turned pose (52° left or right) pre-rendered with perspective: side face + front face. */
        private Bitmap posed(Bitmap side, boolean leftTurn) {
            Canvas[] cv = new Canvas[1];
            Bitmap b = bitmap(W, H, cv);
            Canvas c = cv[0];
            c.translate(0, TOP);
            float deg = leftTurn ? TURN : -TURN;
            float[] q = new float[8];
            project(leftTurn ? SPINE : EDGE, deg, 0, BACK, q);
            drawQuad(c, side, CASE_D, CASE_H, q, 1f);
            project(FRONT, deg, 0, BACK, q);
            drawQuad(c, front, CASE_W, CASE_H, q, leftTurn ? .9f : 1f);
            return b;
        }

        private static void drawQuad(Canvas c, Bitmap b, float w, float h, float[] dstQ, float light) {
            Matrix m = new Matrix();
            float[] src = {0, 0, w, 0, w, h, 0, h};
            m.setPolyToPoly(src, 0, dstQ, 0, 4);
            c.save();
            c.concat(m);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            if (light < 1f) p.setColorFilter(dim(light));
            c.drawBitmap(b, null, new RectF(0, 0, w, h), p);
            c.restore();
        }

        /** The front face rectangle in view coordinates for a focused (lift, forward) or remembered pose. */
        private void frontRect(float lift, float fwd, RectF out) {
            float[] q = new float[8];
            project(FRONT, 0, lift, fwd, q);
            out.set(q[0], q[1] + TOP, q[2], q[5] + TOP);
        }

        @Override protected void onDraw(Canvas c) {
            if (front == null) return;
            long now = SystemClock.uptimeMillis();
            float e = 1f;
            if (poseAt >= 0) {
                float u = Math.min(1f, (now - poseAt) / 240f);
                e = DECEL.getInterpolation(u);
                if (u >= 1f) poseAt = -1;
            }
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            ColorFilter cf = focused ? null : remembered ? dim62 : dim72;
            bmp.setColorFilter(cf);
            fade.setColorFilter(cf);
            // floor shadow and focus halo
            dst.set(0, H - 34, W, H + 6);
            bmp.setAlpha(pose == 0 ? 255 : 150);
            c.drawBitmap(floor, null, dst, bmp);
            bmp.setAlpha(255);
            if (focused) {
                fade.setAlpha(Math.round(255 * e));
                dst.set(0, 0, W, H);
                c.drawBitmap(halo, null, dst, fade);
            }
            if (pose == 0) {
                frontRect(focused ? LIFT : 0, focused ? FORWARD : REMEMBER, fr);
                if (fromPose != 0 && e < 1f) {   // cross-fade out of the turned picture
                    fade.setAlpha(Math.round(255 * (1f - e)));
                    dst.set(0, 0, W, H);
                    c.drawBitmap(fromPose < 0 ? left : right, null, dst, fade);
                    // the front grows from its turned width
                    float k = .62f + .38f * e;
                    float cx = fr.centerX(), bot = fr.bottom;
                    fr.set(cx - fr.width() / 2f * k, bot - fr.height() * (.92f + .08f * e), cx + fr.width() / 2f * k, bot);
                }
                fade.setAlpha(Math.round(255 * (fromPose != 0 ? e : 1f)));
                c.drawBitmap(front, null, fr, fade);
                if (focused) {
                    c.drawRect(fr.left + 1.5f, fr.top + 1.5f, fr.right - 1.5f, fr.bottom - 1.5f, ring);
                    c.drawRect(fr.left + 4.5f, fr.top + 4.5f, fr.right - 4.5f, fr.bottom - 4.5f, ring2);
                    if (sweepAt >= 0) {
                        float u = (now - sweepAt) / 600f;
                        if (u >= 1f) sweepAt = -1;
                        else if (u > 0) {
                            c.save();
                            c.clipRect(fr);
                            float x = fr.left - 90 + (fr.width() + 160) * u;
                            sweepM.setTranslate(x, 0);
                            sweepM.preSkew(-.4f, 0);
                            sweepShader.setLocalMatrix(sweepM);
                            sweep.setAlpha(Math.round(255 * (u < .15f ? u / .15f : 1f - (u - .15f) / .85f)));
                            c.drawRect(fr, sweep);
                            c.restore();
                        }
                    }
                }
            } else {
                Bitmap to = pose < 0 ? left : right;
                dst.set(0, 0, W, H);
                if (fromPose != pose && e < 1f) {
                    if (fromPose == 0) {   // the front shrinks while the turned picture fades in
                        frontRect(0, REMEMBER, fr);
                        float k = 1f - .38f * e;
                        float cx = fr.centerX(), bot = fr.bottom;
                        fr.set(cx - fr.width() / 2f * k, fr.top, cx + fr.width() / 2f * k, bot);
                        fade.setAlpha(Math.round(255 * (1f - e)));
                        c.drawBitmap(front, null, fr, fade);
                    } else {
                        fade.setAlpha(Math.round(255 * (1f - e)));
                        c.drawBitmap(fromPose < 0 ? left : right, null, dst, fade);
                    }
                    fade.setAlpha(Math.round(255 * e));
                    c.drawBitmap(to, null, dst, fade);
                } else {
                    c.drawBitmap(to, null, dst, bmp);
                }
            }
            c.restore();
            if (poseAt >= 0 || sweepAt >= 0) postInvalidateOnAnimation();
        }
    }

    /** The hand-made J-card front of a case (176×272). */
    static void paintFront(Context ctx, Canvas c, String style, String label, String pkg, Drawable icon) {
        Paint p = fill(0);
        int ink;
        c.save();
        c.clipRect(0, 0, CASE_W, CASE_H);
        TextPaint mono = text(mono(ctx), 13, 0, .14f);
        switch (style) {
            case "red": {
                ink = 0xFFF4EBDD;
                p.setShader(new LinearGradient(0, 0, 100, 272, 0xFFD7493A, 0xFFB52F22, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, 176, 272, p);
                p.setShader(null);
                p.setColor(0x52000000);
                for (int y = 0; y < 272; y += 7) for (int x = 0; x < 176; x += 7) if (y > 110 || x > 120) c.drawCircle(x + 3.5f, y + 3.5f, 1.6f, p);
                c.save();
                c.rotate(-7, 88, 143);
                p.setColor(0xFF141210);
                c.drawRect(-20, 120, 196, 166, p);
                mono.setTextSize(15);
                mono.setLetterSpacing(.2f);
                mono.setColor(0xFFE9DFCD);
                c.drawText(L.t("CANLI · KAYIT", "LIVE · TAPE"), 12, 149, mono);
                c.restore();
                mono.setTextSize(13);
                mono.setColor(ink);
                c.drawText("C90", 176 - 12 - mono.measureText("C90"), 31, mono);
                break;
            }
            case "teal": {
                ink = 0xFFF2E6CF;
                c.drawColor(0xFF173B3F);
                c.save();
                c.rotate(-14, 88, 133);
                int[] cols = {0xFFE8442E, 0xFFF2862B, 0xFFF5C842, 0xFF6CBFA8, 0xFF3E7CB8};
                for (int i = 0; i < 5; i++) { p.setColor(cols[i]); c.drawRect(-40, 96 + i * 14.8f, 216, 96 + (i + 1) * 14.8f + .5f, p); }
                c.restore();
                mono.setColor(ink);
                c.drawText("C60", 176 - 12 - mono.measureText("C60"), 31, mono);
                break;
            }
            case "paper": {
                ink = 0xFF16140F;
                c.drawColor(PAPER);
                Paint ln = stroke(0x593C5AAA, 1.5f);
                for (float y = 21.75f; y < 272; y += 22.5f) c.drawLine(0, y, 176, y, ln);
                p.setColor(0x8CD6463C);
                c.drawRect(30, 0, 32, 272, p);
                TextPaint pen = text(pen(ctx), 19, PEN, 0);
                String[] rows = L.tr() ? new String[]{"A1 Sabah Kahvesi", "A2 Uzun Yol", "A3 Sahil Yolu", "B1 Yağmurdan", "      Sonra"}
                        : new String[]{"A1 Morning Coffee", "A2 Long Drive", "A3 Coast Road", "B1 After the", "      Rain"};
                for (int i = 0; i < rows.length; i++) c.drawText(rows[i], 84, 38 + i * 22.5f, pen);
                break;
            }
            case "yellow": {
                ink = 0xFF16140F;
                p.setShader(new LinearGradient(0, 0, 50, 272, 0xFFF6CE3E, 0xFFE9B41F, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, 176, 272, p);
                p.setShader(null);
                Path t = new Path();
                t.moveTo(72, 80); t.lineTo(160, 130); t.lineTo(72, 180); t.close();
                p.setColor(0xE016140F);
                c.drawPath(t, p);
                t.reset();
                t.moveTo(86, 104); t.lineTo(130, 130); t.lineTo(86, 156); t.close();
                p.setColor(0xFFF2C230);
                c.drawPath(t, p);
                c.save();
                c.rotate(34, 134, 43);
                p.setColor(0xC7ECE2C4);
                c.drawRect(92, 30, 176, 56, p);
                c.restore();
                mono.setColor(ink);
                c.drawText(L.t("YENİ", "NEW"), 176 - 12 - mono.measureText(L.t("YENİ", "NEW")), 272 - 52, mono);
                break;
            }
            default: {   // kraft: all apps
                ink = 0xFF1C1712;
                c.drawColor(0xFFB68A55);
                p.setShader(new RadialGradient(53, 54, 150, 0x1FFFFFFF, 0, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, 176, 272, p);
                p.setShader(null);
                int[] cols = {0xFFE8442E, 0xFFF5C842, 0xFF3E7CB8, 0xFF6CBFA8, 0xFFF2E6CF, 0xFFE8442E, 0xFFF2862B, 0xFF1C1712, 0xFFF5C842};
                for (int i = 0; i < 9; i++) {
                    float x = 34 + (i % 3) * 42 + 15, y = 92 + (i / 3) * 42 + 15;
                    p.setColor(0x59000000);
                    c.drawCircle(x, y + 1, 15, p);
                    p.setColor(cols[i]);
                    c.drawCircle(x, y, 15, p);
                }
                mono.setColor(ink);
                c.drawText("C120", 176 - 12 - mono.measureText("C120"), 31, mono);
                break;
            }
        }
        // the title in felt marker, one or two lines
        TextPaint mk = text(marker(ctx), 30, ink, .01f);
        String[] lines = split(label, mk, 150);
        if (lines.length > 1 || mk.measureText(lines[0]) > 150) mk.setTextSize(27);
        float widest = 0;   // a long word ("uygulamalar") drawn smaller (down to 21) before it would end in "…"
        for (String l : lines) widest = Math.max(widest, mk.measureText(l));
        if (widest > 152) mk.setTextSize(Math.max(21f, mk.getTextSize() * 152 / widest));
        float y = 272 - 14;
        for (int i = lines.length - 1; i >= 0; i--) {
            String s = TextUtils.ellipsize(lines[i], mk, 152, TextUtils.TruncateAt.END).toString();
            c.drawText(s, 14, y, mk);
            y -= mk.getTextSize() * .98f;
        }
        // the cream sticker with the app's glyph (or its real icon)
        Paint sh = fill(0x59000000);
        sh.setMaskFilter(new BlurMaskFilter(3, BlurMaskFilter.Blur.NORMAL));
        c.drawCircle(45, 49, 31, sh);
        c.drawCircle(45, 47, 31, fill(0xFFF4EEE2));
        c.drawCircle(45, 47, 30, stroke(0x0F000000, 2));
        Ufuk.Glyph g = Ufuk.glyph(pkg == null ? "apps" : pkg);
        if (g != null) {
            Ufuk.GlyphPainter gp = new Ufuk.GlyphPainter();
            gp.set(g);
            gp.draw(c, 45, 47, 34, stroke(0xFF1C1A17, 2.2f * 34 / 24f));
        } else if (icon != null) {
            icon.setBounds(25, 27, 65, 67);
            icon.draw(c);
        }
        // the hinge and the plastic shine
        c.drawLine(7, 10, 7, 262, stroke(0x40FFFFFF, 1));
        c.drawLine(9, 10, 9, 262, stroke(0x40000000, 1));
        Paint gl = fill(0);
        gl.setShader(new LinearGradient(0, 0, 176 * .42f, 272 * .16f, new int[]{0x33FFFFFF, 0x33FFFFFF, 0x0DFFFFFF, 0, 0, 0x14FFFFFF},
                new float[]{0, .09f, .22f, .34f, .78f, .9f}, Shader.TileMode.MIRROR));
        Matrix gm = new Matrix();
        gm.setRotate(22);
        gl.getShader().setLocalMatrix(gm);
        c.drawRect(0, 0, 176, 272, gl);
        c.drawRoundRect(.75f, .75f, 175.25f, 271.25f, 4, 4, stroke(0x47FFFFFF, 1.5f));
        c.restore();
    }

    static String[] split(String label, Paint p, float max) {
        if (p.measureText(label) <= max || !label.contains(" ")) return new String[]{label};
        int sp = label.indexOf(' ');
        return new String[]{label.substring(0, sp), label.substring(sp + 1)};
    }

    /** The spine of a case (44×272): colour and the name written upward. */
    static void paintSpine(Context ctx, Canvas c, String style, String label) {
        int bg, ink;
        switch (style) {
            case "red": bg = 0xFFC93A2C; ink = 0xFFF4EBDD; break;
            case "teal": bg = PETROL; ink = 0xFFF2E6CF; break;
            case "paper": bg = 0xFFEDE3CB; ink = 0xFF1E2B66; break;
            case "yellow": bg = 0xFFF2C230; ink = 0xFF16140F; break;
            default: bg = 0xFFA9824F; ink = 0xFF1C1712;
        }
        c.drawRoundRect(0, 0, CASE_D, CASE_H, 2, 2, fill(bg));
        TextPaint mk = text(marker(ctx), 21, ink, 0);
        mk.setTextAlign(Paint.Align.CENTER);
        c.save();
        c.rotate(-90, 22, 136);
        c.drawText(TextUtils.ellipsize(label, mk, 250, TextUtils.TruncateAt.END).toString(), 22, 136 + 8, mk);
        c.restore();
        c.drawRoundRect(.75f, .75f, CASE_D - .75f, CASE_H - .75f, 2, 2, stroke(0x47FFFFFF, 1.5f));
    }

    // ================================================================== the shelf lip with masking-tape names
    static final class Tags extends View {
        static final float W = 1712, H = 76;   // from x 104, y 800
        private Bitmap lip;
        private final List<Bitmap> tapes = new ArrayList<>();
        private final List<String> names = new ArrayList<>();
        private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG), under = stroke(REC, 4), nightP = fill(0x47000000);
        private final Path wave = new Path(), seg = new Path();
        private final PathMeasure pm = new PathMeasure();
        private static final float[] TILT = {-1.6f, 1.2f, -.8f, 1.5f, -1.1f};
        private int focus = -1;
        private long focusAt = -1;
        private boolean night;
        private final RectF dst = new RectF();

        Tags(Context c, List<String> labels) {
            super(c);
            names.addAll(labels);
            wave.moveTo(4, 6);
            wave.cubicTo(40, 2, 70, 9, 110, 5);
            wave.cubicTo(150, 1, 170, 3, 196, 6);
        }

        void setNight(boolean n) { night = n; invalidate(); }

        void setFocus(int i) {
            if (i == focus) return;
            focus = i;
            focusAt = SystemClock.uptimeMillis();
            invalidate();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            Canvas[] cv = new Canvas[1];
            lip = bitmap(W, 58, cv);
            Canvas c = cv[0];
            Paint p = fill(0);
            p.setShader(new LinearGradient(0, 0, 0, 10, 0xFFA98A5C, 0xFFCDB083, Shader.TileMode.CLAMP));
            c.drawRoundRect(0, 2, W, 14, 3, 3, p);
            p.setShader(null);
            int[] ply = {0xFFDCC08F, 0xFFC7A672, 0xFFE3CB9E, 0xFFB8945F};
            float[] hgt = {5, 1, 4, 1};
            for (float y = 12; y < 58; ) for (int i = 0; i < 4 && y < 58; i++) { p.setColor(ply[i]); c.drawRect(0, y, W, y + hgt[i], p); y += hgt[i]; }
            p.setShader(new LinearGradient(0, 12, 0, 16, 0x59FFFFFF, 0, Shader.TileMode.CLAMP));
            c.drawRect(0, 12, W, 58, p);
            tapes.clear();
            for (String n : names) tapes.add(tape(getContext(), n));
        }

        private static Bitmap tape(Context ctx, String name) {
            TextPaint t = text(marker(ctx), 29, MARKER, 0);
            float nw = t.measureText(name);   // the whole name on the tape: smaller (down to 22) before "…"
            if (nw > 250) t.setTextSize(Math.max(22f, 29f * 250 / nw));
            String s = TextUtils.ellipsize(name, t, 250, TextUtils.TruncateAt.END).toString();
            float w = t.measureText(s) + 44;
            Canvas[] cv = new Canvas[1];
            Bitmap b = bitmap(w + 8, 56, cv);
            Canvas c = cv[0];
            c.translate(4, 2);
            Path j = new Path();
            float[] xs = {0, .03f, .06f, .09f, 1, .97f, 1, .97f, 1, .97f, 1, .97f, 1, .08f, .05f, .02f, 0, .03f, 0, .03f, 0, .03f};
            float[] ys = {.04f, 0, .06f, 0, 0, .10f, .22f, .36f, .5f, .64f, .78f, .9f, 1, 1, .94f, 1, .96f, .8f, .64f, .48f, .32f, .16f};
            for (int i = 0; i < xs.length; i++) { float x = xs[i] * w, y = ys[i] * 48; if (i == 0) j.moveTo(x, y); else j.lineTo(x, y); }
            j.close();
            Paint sh = fill(0x59000000);
            sh.setMaskFilter(new BlurMaskFilter(3, BlurMaskFilter.Blur.NORMAL));
            c.save(); c.translate(0, 2); c.drawPath(j, sh); c.restore();
            Paint p = fill(0);
            p.setShader(new LinearGradient(0, 0, 0, 48, TAPE, 0xFFE2D5B2, Shader.TileMode.CLAMP));
            c.drawPath(j, p);
            c.drawText(s, 22, 35, t);
            return b;
        }

        @Override protected void onDraw(Canvas c) {
            if (lip == null) return;
            long now = SystemClock.uptimeMillis();
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            dst.set(0, 4, W, 62);
            c.drawBitmap(lip, null, dst, bmp);
            boolean anim = false;
            for (int i = 0; i < tapes.size(); i++) {
                Bitmap b = tapes.get(i);
                float bw = b.getWidth() / Ui.s, bh = b.getHeight() / Ui.s;
                float cx = 106 + 150 + i * 300;
                c.save();
                c.rotate(TILT[i % TILT.length], cx, 40);
                bmp.setAlpha(i == focus ? 255 : 174);
                dst.set(cx - bw / 2f, 16, cx + bw / 2f, 16 + bh);
                c.drawBitmap(b, null, dst, bmp);
                bmp.setAlpha(255);
                if (i == focus) {
                    float u = Math.min(1f, (now - focusAt) / 260f);
                    if (u < 1f) anim = true;
                    pm.setPath(wave, false);
                    seg.reset();
                    pm.getSegment(0, pm.getLength() * DECEL.getInterpolation(u), seg, true);
                    c.save();
                    c.translate(cx - 130, 54);
                    c.scale(260 / 200f, 1f);
                    under.setStrokeWidth(4);
                    c.drawPath(seg, under);
                    c.restore();
                }
                c.restore();
            }
            if (night) c.drawRect(0, 0, W, H, nightP);
            c.restore();
            if (anim) postInvalidateOnAnimation();
        }
    }

    // ================================================================== a piano-type deck key
    static final class Key extends View {
        static final float W = 156, H = 118;
        final String id;
        private final String text;
        private Bitmap up, down;
        private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG), led = fill(REC), ledGlow = fill(alpha(REC, .5f));
        private float press;          // 0 up, 1 pressed
        private ValueAnimator anim;
        private boolean night;
        private final ColorFilter nightDim = dim(.55f);
        private final RectF dst = new RectF();
        int edge;

        Key(Context c, String id, String label) {
            super(c);
            this.id = id;
            this.text = label.toUpperCase(L.locale());
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
        }

        void setNight(boolean n) { night = n; invalidate(); }

        @Override protected void onFocusChanged(boolean f, int d, android.graphics.Rect r) {
            super.onFocusChanged(f, d, r);
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(press, f ? 1f : 0f);
            anim.setDuration(160);
            anim.setInterpolator(DECEL);
            anim.addUpdateListener(a -> { press = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && edge < 0 || code == KeyEvent.KEYCODE_DPAD_RIGHT && edge > 0) {
                bump(this, edge);
                return true;
            }
            return super.onKeyDown(code, e);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            up = cap(false);
            down = cap(true);
        }

        private Bitmap cap(boolean on) {
            Canvas[] cv = new Canvas[1];
            Bitmap b = bitmap(W, H, cv);
            Canvas c = cv[0];
            float top = on ? 9 : 0;
            RectF r = new RectF(0, top, W, top + 106);
            Paint sh = fill(0x99000000);
            sh.setMaskFilter(new BlurMaskFilter(on ? 5 : 9, BlurMaskFilter.Blur.NORMAL));
            c.drawRoundRect(r.left + 2, r.top + (on ? 4 : 12), r.right - 2, r.bottom + (on ? 4 : 10), 8, 8, sh);
            // the front lip under the cap (12 px up, 3 px pressed)
            c.drawRoundRect(r.left, r.top + (on ? 3 : 12), r.right, r.bottom + (on ? 3 : 12), 8, 8, fill(on ? 0xFF8A5F12 : 0xFF0E0D0C));
            if (!on) c.drawRect(r.left + 8, r.bottom + 12, r.right - 8, r.bottom + 13, fill(0x0DFFFFFF));
            Paint p = fill(0);
            p.setShader(on ? new LinearGradient(0, r.top, 0, r.bottom, new int[]{0xFFFFE3A1, 0xFFF7C552, 0xFFE9AE34}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP)
                    : new LinearGradient(0, r.top, 0, r.bottom, new int[]{0xFF3A3631, 0xFF262320, 0xFF1D1B18}, new float[]{0, .6f, 1}, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, 8, 8, p);
            c.drawLine(r.left + 8, r.top + .5f, r.right - 8, r.top + .5f, stroke(on ? 0x99FFFFFF : 0x1FFFFFFF, 1));
            int ink = on ? 0xFF1E1913 : 0xFFD9D1C1;
            Path g = keyGlyph(id);
            c.save();
            c.translate(W / 2f - 17, r.top + 18);
            c.scale(34 / 24f, 34 / 24f);
            c.drawPath(g, fill(ink));
            c.restore();
            TextPaint t = text(sans(getContext(), 800), 22, on ? 0xFF1E1913 : 0xFFCFC6B4, .06f);
            t.setTextAlign(Paint.Align.CENTER);
            String s = TextUtils.ellipsize(text, t, W - 12, TextUtils.TruncateAt.END).toString();
            c.drawText(s, W / 2f, r.top + 82, t);
            // LED socket
            c.drawCircle(W - 16, r.top + 14, 4, fill(on ? 0xFF6B1A10 : 0xFF141210));
            return b;
        }

        @Override protected void onDraw(Canvas c) {
            if (up == null) return;
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            dst.set(0, 0, W, H);
            bmp.setColorFilter(night && press < .5f ? nightDim : null);
            bmp.setAlpha(255);
            if (press < 1f) c.drawBitmap(up, null, dst, bmp);
            if (press > 0f) {
                bmp.setAlpha(Math.round(255 * press));
                c.drawBitmap(down, null, dst, bmp);
                bmp.setAlpha(255);
                led.setAlpha(Math.round(255 * press));
                ledGlow.setAlpha(Math.round(120 * press));
                c.drawCircle(W - 16, 9 + 14, 8, ledGlow);
                c.drawCircle(W - 16, 9 + 14, 4, led);
            }
            c.restore();
        }
    }

    // ================================================================== panels: an opening J-card leaf
    /** Spine colours of the three drawn panels. */
    static int spineFor(String which) {
        switch (which) {
            case "music": return REC;
            case "today": return PETROL;
            default: return SPINE_DARK;
        }
    }

    /** The J-card leaf behind a shared panel: a coloured spine band, a crease, ruled card and a red margin line. */
    static final class Leaf extends Drawable {
        private final int spine;
        private final Paint paper = fill(0), band = fill(0), crease = fill(0), rule = stroke(0x1F86A0E6, 2), margin = fill(0x73D6463C), edge = stroke(0x33F3E9D2, 1), shade = fill(0x2E000000);
        private final float sp = Ui.px(96), radius = Ui.px(6), rowH = Ui.px(64);
        private final RectF r = new RectF();

        Leaf(int spine) {
            this.spine = spine;
            band.setColor(spine);
            rule.setStrokeCap(Paint.Cap.BUTT);
        }

        @Override protected void onBoundsChange(android.graphics.Rect b) {
            paper.setShader(new LinearGradient(0, b.top, 0, b.bottom, 0xFA27231E, 0xFA1A1815, Shader.TileMode.CLAMP));
            crease.setShader(new LinearGradient(0, b.top + sp, 0, b.top + sp + Ui.px(10), 0x59000000, 0, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            r.set(b);
            c.drawRoundRect(r, radius, radius, paper);
            for (float y = b.top + sp + rowH; y < b.bottom - Ui.px(8); y += rowH) c.drawLine(b.left, y, b.right, y, rule);
            c.drawRect(b.left + Ui.px(30), b.top + sp, b.left + Ui.px(32), b.bottom, margin);
            c.save();
            c.clipRect(b.left, b.top, b.right, b.top + sp);
            c.drawRoundRect(r, radius, radius, band);
            c.restore();
            c.drawRect(b.left, b.top + sp - Ui.px(3), b.right, b.top + sp, shade);
            c.drawRect(b.left, b.top + sp, b.right, b.top + sp + Ui.px(10), crease);
            c.drawRoundRect(r, radius, radius, edge);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Opens a panel like a J-card leaf folding up from its bottom hinge: rotateX 88° → 0° in 280 ms. */
    static void unfold(View panel) {
        panel.setCameraDistance(Ui.px(1600) * 8);
        panel.setRotationX(88f);
        panel.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                v.setPivotX((r - l) / 2f);
                v.setPivotY(b - t);
                v.animate().rotationX(0f).setDuration(280).setInterpolator(new PathInterpolator(.05f, .7f, .1f, 1f)).start();
            }
        });
    }
}
