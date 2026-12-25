package app.sedir.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Modüler ("moduler" skeleton): a 3U modular synthesizer chassis at midnight.
 * <ul>
 *   <li>{@link Rack} draws the static pre-baked chassis/panels/screws/decorative cables plus the live 7-segment
 *   clock, 16-step sequencer LEDs, weather faders, acid oscilloscope, VU meters and filter knobs.</li>
 *   <li>{@link CableLayer} draws the signature orange patch cable ({@link Moduler.Cable}) on top of the modules.</li>
 *   <li>{@link AppSlot}, {@link StepKey} and {@link MenuKey} are the focusable 1920×1080-scaled controls.</li>
 * </ul>
 * All animations run at most 30 fps and stop immediately when {@code setActive(false)} or idle.
 */
final class ModulerScene {
    private ModulerScene() { }

    // ------------------------------------------------------------------ finishes & palette
    static final int FINISH_ALU = 0, FINISH_BLACK = 1, FINISH_IVORY = 2;

    static final int CHASSIS_TOP = 0xFF0B0C0D, CHASSIS_BOT = 0xFF17181A;
    static final int GLASS = 0xFF0B0C0D;
    static final int CLOCK_LED = 0xFFFF5A1F, CLOCK_GHOST = 0x13FF5A1F;
    static final int AMBER = 0xFFFFB22E, AMBER_EDGE = 0xFFE0760A;
    static final int CABLE_CORE = 0xFFFF6B1A, CABLE_BODY = 0xFF9C3507;
    static final int PHOSPHOR = 0xFFC9FF5A;
    static final int DECO_YELLOW = 0xFFF2C230, DECO_CYAN = 0xFF2FB5A4;

    static int panelTop(int f) { return f == FINISH_BLACK ? 0xFF34373B : f == FINISH_IVORY ? 0xFFECE3CF : 0xFFD3D6D9; }
    static int panelMid(int f) { return f == FINISH_BLACK ? 0xFF26282B : f == FINISH_IVORY ? 0xFFDBD0B6 : 0xFFB9BDC1; }
    static int panelBot(int f) { return f == FINISH_BLACK ? 0xFF1B1D20 : f == FINISH_IVORY ? 0xFFC6B897 : 0xFFB2B6BA; }   // aluminium was 0x9DA2A7: dock labels at its dark end read 3.4:1 (kontrast.py)
    static int ink(int f) { return f == FINISH_BLACK ? 0xFFECE8DF : f == FINISH_IVORY ? 0xFF1A130C : 0xFF131517; }   // ivory was 0x2B2118: dock labels on its darker foot read 4.2:1 at night (kontrast.py)
    static int inkDim(int f) { return (ink(f) & 0x00FFFFFF) | 0xC8000000; }   // 58 % was 2.5–2.8:1 on aluminium (kontrast.py)

    static String finishName(int f) {
        if (f == FINISH_BLACK) return L.t("Siyah Eloksal", "Black Anodized");
        if (f == FINISH_IVORY) return L.t("Fildişi", "Ivory");
        return L.t("Alüminyum", "Aluminum");
    }

    // ------------------------------------------------------------------ 1920x1080 layout constants
    static final float ROW1_Y = 36, ROW1_H = 344;
    static final float ROW2_Y = 424, ROW2_H = 372;
    static final float ROW3_Y = 836, ROW3_H = 200;

    static final float TIME_X = 44, TIME_W = 660;
    static final float ENV_X = 712, ENV_W = 400;
    static final float SCOPE_X = 1120, SCOPE_W = 560;
    static final float CTRL_X = 1688, CTRL_W = 188;

    static final float MASTER_X = 44, MASTER_W = 180;
    static final float APP_X0 = 228, APP_W = 236, APP_GAP = 4;
    static final float FILTER_W = 300;

    static final float POWER_X = 44, POWER_W = 220;
    static final float CMD_GAP = 8, CMD_PAD = 12;

    static final float MASTER_JACK_X = 134, MASTER_JACK_Y = 758;
    static final float POWER_JACK_X = 154, POWER_JACK_Y = 1002;
    static final float SCOPE_JACK_X = 1636, SCOPE_JACK_Y = 344;
    static final float MENU_JACK_X = 1782, MENU_JACK_Y = 344;
    static final float CABLE_FLOOR = 1060;

    // ------------------------------------------------------------------ fonts & helpers
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    static Typeface font(Context c, String name, int weight) {
        String k = name + "@" + weight;
        Typeface t = FONTS.get(k);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf")
                    .setFontVariationSettings("'wght' " + weight).build();
        } catch (Exception ignored) { t = null; }
        if (t == null) t = name.contains("mono") ? Typeface.MONOSPACE : Typeface.DEFAULT;
        FONTS.put(k, t);
        return t;
    }

    private static int alpha(int c, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0x00FFFFFF);
    }

    private static int lerpColor(int a, int b, float t) {
        float u = Math.max(0, Math.min(1, t));
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * u) << 24)
                | (Math.round(ar + (br - ar) * u) << 16)
                | (Math.round(ag + (bg - ag) * u) << 8)
                | Math.round(ab + (bb - ab) * u);
    }

    private static Bitmap makeBrushedTile() {
        Bitmap b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        long s = 4219;
        for (int y = 0; y < 256; y += 3) {
            s = (s * 16807) % 2147483647;
            int a = (int) (4 + (s % 10));
            p.setColor((s & 1) == 0 ? (a << 24) | 0xFFFFFF : (a << 24));
            c.drawRect(0, y, 256, y + 1, p);
        }
        return b;
    }

    private static Bitmap makeGlowSprite(int color, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f,
                new int[]{alpha(color, .85f), alpha(color, .30f), alpha(color, 0f)},
                new float[]{0f, .42f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, size, size, p);
        return b;
    }

    private static void drawPanel(Canvas c, float x, float y, float w, float h, int finish,
                                  Paint fill, Paint brushed, Paint stroke, Paint shadow) {
        RectF r = new RectF(x, y, x + w, y + h);
        // drop shadow onto rack chassis
        shadow.setColor(0x88000000);
        c.drawRoundRect(new RectF(x, y + 4, x + w, y + h + 8), 6, 6, shadow);
        // metallic gradient
        fill.setShader(new LinearGradient(x, y, x + w * .25f, y + h,
                new int[]{panelTop(finish), panelMid(finish), panelBot(finish)},
                new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 6, 6, fill);
        fill.setShader(null);
        // brushed horizontal lines
        c.drawRoundRect(r, 6, 6, brushed);
        // 1px top bevel highlight, 1px bottom bevel shadow
        stroke.setStrokeWidth(1.2f);
        stroke.setColor(finish == FINISH_BLACK ? 0x26FFFFFF : 0x55FFFFFF);
        c.drawLine(x + 5, y + 1, x + w - 5, y + 1, stroke);
        stroke.setColor(0x55000000);
        c.drawLine(x + 5, y + h - 1, x + w - 5, y + h - 1, stroke);
    }

    private static void drawScrew(Canvas c, float cx, float cy, float angleDeg, int finish, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(finish == FINISH_BLACK ? 0xFF4A4E54 : 0xFF8C9197);
        c.drawCircle(cx, cy, 6.5f, p);
        p.setColor(0x66000000);
        c.drawCircle(cx, cy, 5.2f, p);
        p.setColor(finish == FINISH_BLACK ? 0xFF6A6E75 : 0xFFB8BDC3);
        c.drawCircle(cx - .5f, cy - .5f, 4.5f, p);
        c.save();
        c.translate(cx, cy);
        c.rotate(angleDeg);
        p.setColor(0xCC1A1C1E);
        c.drawRect(-3.6f, -.9f, 3.6f, .9f, p);
        c.restore();
    }

    private static void drawModuleScrews(Canvas c, float x, float y, float w, float h, int finish, long seed, Paint p) {
        long s = seed;
        float[][] pts = w > 280
                ? new float[][]{{x + 14, y + 14}, {x + w - 14, y + 14}, {x + 14, y + h - 14}, {x + w - 14, y + h - 14}}
                : new float[][]{{x + 14, y + 14}, {x + w - 14, y + h - 14}};
        for (float[] pt : pts) {
            s = (s * 16807) % 2147483647;
            drawScrew(c, pt[0], pt[1], (s % 180), finish, p);
        }
    }

    private static void drawRecessedGlass(Canvas c, float x, float y, float w, float h, float r, Paint p) {
        RectF rf = new RectF(x, y, x + w, y + h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(GLASS);
        c.drawRoundRect(rf, r, r, p);
        // subtle inner top shadow & diagonal glass sheen
        p.setColor(0x66000000);
        c.drawRoundRect(new RectF(x + 1, y + 1, x + w - 1, y + 6), r, r, p);
        p.setColor(0x0DFFFFFF);
        Path sheen = new Path();
        sheen.moveTo(x + w * .15f, y);
        sheen.lineTo(x + w * .45f, y);
        sheen.lineTo(x + w * .18f, y + h);
        sheen.lineTo(x, y + h);
        sheen.close();
        c.save();
        Path clip = new Path();
        clip.addRoundRect(rf, r, r, Path.Direction.CW);
        c.clipPath(clip);
        c.drawPath(sheen, p);
        c.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(0x33000000);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawJack(Canvas c, float cx, float cy, float r, int finish, Paint p) {
        // hex nut
        Path hex = new Path();
        float hr = r * 1.38f;
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(i * 60 + 30);
            float hx = cx + (float) Math.cos(a) * hr, hy = cy + (float) Math.sin(a) * hr;
            if (i == 0) hex.moveTo(hx, hy); else hex.lineTo(hx, hy);
        }
        hex.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(finish == FINISH_BLACK ? 0xFF70757C : 0xFF9EA3AA);
        c.drawPath(hex, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(0x55000000);
        c.drawPath(hex, p);
        // metal collar & dark sleeve hole
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFD5D8DC);
        c.drawCircle(cx, cy, r * .92f, p);
        p.setColor(0xFF0A0B0C);
        c.drawCircle(cx, cy, r * .55f, p);
    }

    private static void drawKnobBase(Canvas c, float cx, float cy, float r, int finish, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x66000000);
        c.drawCircle(cx, cy + 3, r + 2, p);
        p.setColor(0xFF1D1F22);
        c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(finish == FINISH_BLACK ? 0xFF4A4E54 : 0xFF3A3D42);
        c.drawCircle(cx, cy, r - 2, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF2B2E33);
        c.drawCircle(cx, cy, r * .72f, p);
    }

    private static void drawKnobPointer(Canvas c, float cx, float cy, float r, float norm, Paint p) {
        float deg = -135f + Math.max(0, Math.min(1, norm)) * 270f;
        c.save();
        c.translate(cx, cy);
        c.rotate(deg);
        p.setStyle(Paint.Style.FILL);
        p.setColor(AMBER);
        c.drawRoundRect(-2f, -r * .88f, 2f, -r * .25f, 1.5f, 1.5f, p);
        c.restore();
    }

    private static void drawMonoLabel(Canvas c, String text, float x, float y, int color, TextPaint tp) {
        tp.setColor(color);
        c.drawText(text, x, y, tp);
    }

    // ================================================================== 1. The Rack Scene
    static final class Rack extends View {
        private boolean photoBackground;

        void setPhotoBackground(boolean photo) {
            if (photoBackground == photo) return;
            photoBackground = photo;
            invalidate();
        }

        private static final int SCOPE_PTS = 126;

        private final Bitmap brushed, glowAmber, glowRed, glowOrange;
        private final Bitmap rackBmp;
        private final Canvas rackCanvas;
        private boolean rackDirty = true;

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint brushedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint segOn = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint segGhost = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint scopeGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint scopeCore = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint nightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint mono = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint monoSmall = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint tempPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        private final Path segPath = new Path();
        private final Path scopePath = new Path();
        private final RectF rf = new RectF();

        private int finish = FINISH_ALU;
        private int appCount = 5;
        private String brand = "SEDIR";

        // clock
        private int hour = 12, minute = 0, second = 0;
        private boolean colonDim;
        private String dateText = "";

        // weather & faders
        private String wxTemp = "--°", wxDesc = "";
        private final String[] dayNames = {"--", "--", "--"};
        private final String[] dayTemps = {"--°", "--°", "--°"};
        private final int[] dayInts = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        private int scaleLo = 0, scaleHi = 15;

        // sequencer & audio state
        private final Moduler.Seq seq = new Moduler.Seq();
        private boolean night;
        private float scopeLevel;
        BooleanSupplier playing = () -> false;

        // loop timing
        private boolean active, focused = true, visible = true;
        private long lastMs;
        private final Runnable frame = this::invalidate;

        Rack(Context c) {
            super(c);
            brushed = makeBrushedTile();
            BitmapShader bs = new BitmapShader(brushed, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            brushedPaint.setShader(bs);

            glowAmber = makeGlowSprite(AMBER, 64);
            glowRed = makeGlowSprite(0xFFFF3B2F, 48);
            glowOrange = makeGlowSprite(CLOCK_LED, 64);

            rackBmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
            rackCanvas = new Canvas(rackBmp);

            mono.setTypeface(font(c, "jetbrainsmono", 700));
            mono.setTextSize(12);
            mono.setLetterSpacing(.14f);

            monoSmall.setTypeface(font(c, "jetbrainsmono", 700));
            monoSmall.setTextSize(11);
            monoSmall.setLetterSpacing(.12f);

            titlePaint.setTypeface(font(c, "spacegrotesk", 600));
            titlePaint.setTextSize(26);

            tempPaint.setTypeface(font(c, "spacegrotesk", 600));
            tempPaint.setTextSize(54);

            segOn.setStyle(Paint.Style.FILL);
            segOn.setColor(CLOCK_LED);
            segGhost.setStyle(Paint.Style.FILL);
            segGhost.setColor(CLOCK_GHOST);

            scopeGlow.setStyle(Paint.Style.STROKE);
            scopeGlow.setStrokeCap(Paint.Cap.ROUND);
            scopeGlow.setStrokeJoin(Paint.Join.ROUND);
            scopeGlow.setStrokeWidth(7f);
            scopeGlow.setColor(alpha(PHOSPHOR, .26f));

            scopeCore.setStyle(Paint.Style.STROKE);
            scopeCore.setStrokeCap(Paint.Cap.ROUND);
            scopeCore.setStrokeJoin(Paint.Join.ROUND);
            scopeCore.setStrokeWidth(2.2f);
            scopeCore.setColor(PHOSPHOR);

            nightPaint.setShader(new RadialGradient(960, 180, 1180,
                    new int[]{0x00080706, 0x0C080706, 0x24050506},   // was up to 72 %: the dock labels fell to 1.4–3:1 at night (kontrast.py)
                    new float[]{0f, .52f, 1f}, Shader.TileMode.CLAMP));
        }

        void setFinish(int f) {
            int nf = ((f % 3) + 3) % 3;
            if (finish != nf) { finish = nf; rackDirty = true; invalidate(); }
        }

        int getFinish() { return finish; }

        void setAppCount(int count) {
            int c = Math.max(1, Math.min(5, count));
            if (appCount != c) { appCount = c; rackDirty = true; invalidate(); }
        }

        void setBrand(String b) {
            String nb = b == null || b.trim().isEmpty() ? "SEDIR" : b.trim().toUpperCase(L.locale());
            if (!nb.equals(brand)) { brand = nb; rackDirty = true; invalidate(); }
        }

        void setTime(int h, int m, int s, String date, boolean colonDim) {
            this.hour = h;
            this.minute = m;
            this.second = s;
            this.dateText = date == null ? "" : date;
            this.colonDim = colonDim;
            invalidate();
        }

        void setWeather(String temp, String desc, String[] names, String[] temps) {
            if (temp != null && !temp.isEmpty()) this.wxTemp = temp;
            if (desc != null) this.wxDesc = desc;
            if (names != null && temps != null) {
                for (int i = 0; i < 3 && i < names.length && i < temps.length; i++) {
                    dayNames[i] = names[i] != null ? names[i] : "--";
                    dayTemps[i] = temps[i] != null ? temps[i] : "--°";
                    dayInts[i] = Moduler.Fader.degrees(dayTemps[i]);
                }
                int[] sc = Moduler.Fader.scale(dayInts);
                scaleLo = sc[0];
                scaleHi = sc[1];
            }
            invalidate();
        }

        void setNight(boolean n) {
            if (night != n) { night = n; invalidate(); }
        }

        void setActive(boolean on) {
            if (active == on) return;
            active = on;
            kick();
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; kick(); }
        @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); visible = vis == VISIBLE; kick(); }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(frame);
        }

        private boolean running() { return active && focused && visible && isAttachedToWindow() && Motion.on(); }

        /** Drops any pending frame; restarts the loop only while the rack is on screen. */
        private void kick() {
            removeCallbacks(frame);
            if (running()) {
                lastMs = SystemClock.uptimeMillis();
                invalidate();
            }
        }

        private float filterX() { return APP_X0 + appCount * (APP_W + APP_GAP); }

        /** Pre-bakes all static hardware: chassis, rails, brushed panels, screws, labels, windows, jacks, deco cables. */
        private void bakeRack() {
            rackDirty = false;
            Canvas c = rackCanvas;
            int inkC = ink(finish), dimC = inkDim(finish);
            // 1. Dark chassis & 3U rails
            fill.setShader(new LinearGradient(0, 0, 0, 1080, CHASSIS_TOP, CHASSIS_BOT, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 1920, 1080, fill);
            fill.setShader(null);

            float[] railYs = {ROW1_Y - 10, ROW1_Y + ROW1_H + 2, ROW2_Y - 10, ROW2_Y + ROW2_H + 2, ROW3_Y - 10, ROW3_Y + ROW3_H + 2};
            for (float ry : railYs) {
                fill.setColor(0xFF22252A);
                c.drawRect(36, ry, 1884, ry + 8, fill);
                fill.setColor(0xFF3A3E44);
                c.drawRect(36, ry, 1884, ry + 2, fill);
                fill.setColor(0xFF101214);
                c.drawRect(36, ry + 6, 1884, ry + 8, fill);
            }

            // 2. Row 1 panels: Time Generator, Environment, Oscilloscope, Control
            drawPanel(c, TIME_X, ROW1_Y, TIME_W, ROW1_H, finish, fill, brushedPaint, stroke, shadow);
            drawModuleScrews(c, TIME_X, ROW1_Y, TIME_W, ROW1_H, finish, 101, fill);
            drawMonoLabel(c, L.t("ZAMAN ÜRETECİ", "TIME GENERATOR"), TIME_X + 32, ROW1_Y + 26, dimC, mono);
            drawRecessedGlass(c, TIME_X + 32, ROW1_Y + 42, 430, 168, 8, fill);

            drawPanel(c, ENV_X, ROW1_Y, ENV_W, ROW1_H, finish, fill, brushedPaint, stroke, shadow);
            drawModuleScrews(c, ENV_X, ROW1_Y, ENV_W, ROW1_H, finish, 202, fill);
            drawMonoLabel(c, L.t("ORTAM", "ENVIRONMENT"), ENV_X + 30, ROW1_Y + 26, dimC, mono);
            drawRecessedGlass(c, ENV_X + 26, ROW1_Y + 48, 154, 152, 8, fill);
            // fader tracks
            for (int i = 0; i < 3; i++) {
                float fx = ENV_X + 244 + i * 48;
                fill.setColor(0xFF0A0B0C);
                c.drawRoundRect(new RectF(fx - 3, ENV_Y_TOP, fx + 3, ENV_Y_BOT), 3, 3, fill);
            }

            drawPanel(c, SCOPE_X, ROW1_Y, SCOPE_W, ROW1_H, finish, fill, brushedPaint, stroke, shadow);
            drawModuleScrews(c, SCOPE_X, ROW1_Y, SCOPE_W, ROW1_H, finish, 303, fill);
            drawMonoLabel(c, L.t("OSİLOSKOP", "OSCILLOSCOPE"), SCOPE_X + 30, ROW1_Y + 26, dimC, mono);
            drawRecessedGlass(c, SCOPE_X + 26, ROW1_Y + 42, SCOPE_W - 52, 168, 8, fill);
            // scope CRT grid
            stroke.setStrokeWidth(1f);
            stroke.setColor(0x16C9FF5A);
            for (int gx = 1; gx < 8; gx++) {
                float x = SCOPE_X + 26 + gx * (SCOPE_W - 52) / 8f;
                c.drawLine(x, ROW1_Y + 44, x, ROW1_Y + 208, stroke);
            }
            for (int gy = 1; gy < 4; gy++) {
                float y = ROW1_Y + 42 + gy * 168 / 4f;
                c.drawLine(SCOPE_X + 28, y, SCOPE_X + SCOPE_W - 28, y, stroke);
            }
            drawJack(c, SCOPE_JACK_X, SCOPE_JACK_Y, 14, finish, fill);
            monoSmall.setTextAlign(Paint.Align.CENTER);
            drawMonoLabel(c, L.t("ÇIKIŞ", "OUT"), SCOPE_JACK_X, SCOPE_JACK_Y - 22, dimC, monoSmall);
            monoSmall.setTextAlign(Paint.Align.LEFT);

            drawPanel(c, CTRL_X, ROW1_Y, CTRL_W, ROW1_H, finish, fill, brushedPaint, stroke, shadow);
            drawModuleScrews(c, CTRL_X, ROW1_Y, CTRL_W, ROW1_H, finish, 404, fill);
            mono.setTextAlign(Paint.Align.CENTER);
            drawMonoLabel(c, L.t("KONTROL", "CONTROL"), CTRL_X + CTRL_W / 2f, ROW1_Y + 26, dimC, mono);
            mono.setTextAlign(Paint.Align.LEFT);
            drawJack(c, MENU_JACK_X, MENU_JACK_Y, 14, finish, fill);
            monoSmall.setTextAlign(Paint.Align.CENTER);
            drawMonoLabel(c, L.t("GİRİŞ", "IN"), MENU_JACK_X, MENU_JACK_Y - 22, dimC, monoSmall);
            monoSmall.setTextAlign(Paint.Align.LEFT);

            // 3. Row 2 panels: Master Output, App slots, Filter, Empty rack slot
            drawPanel(c, MASTER_X, ROW2_Y, MASTER_W, ROW2_H, finish, fill, brushedPaint, stroke, shadow);
            drawModuleScrews(c, MASTER_X, ROW2_Y, MASTER_W, ROW2_H, finish, 505, fill);
            mono.setTextAlign(Paint.Align.CENTER);
            drawMonoLabel(c, L.t("ANA ÇIKIŞ", "MASTER OUT"), MASTER_X + MASTER_W / 2f, ROW2_Y + 28, dimC, mono);
            mono.setTextAlign(Paint.Align.LEFT);
            drawKnobBase(c, MASTER_X + 64, ROW2_Y + 124, 34, finish, fill);
            drawKnobPointer(c, MASTER_X + 64, ROW2_Y + 124, 34, .78f, fill);
            monoSmall.setTextAlign(Paint.Align.CENTER);
            drawMonoLabel(c, L.t("SEVİYE", "LEVEL"), MASTER_X + 64, ROW2_Y + 182, dimC, monoSmall);
            drawMonoLabel(c, L.t("ÇIKIŞ", "OUT"), MASTER_JACK_X, MASTER_JACK_Y - 24, dimC, monoSmall);
            monoSmall.setTextAlign(Paint.Align.LEFT);
            drawJack(c, MASTER_JACK_X, MASTER_JACK_Y, 16, finish, fill);

            // App module base panels (AppSlot views draw their own dynamic content/dimming on top)
            for (int i = 0; i < appCount; i++) {
                float ax = APP_X0 + i * (APP_W + APP_GAP);
                drawPanel(c, ax, ROW2_Y, APP_W, ROW2_H, finish, fill, brushedPaint, stroke, shadow);
            }

            // Filter module
            float fx = filterX();
            drawPanel(c, fx, ROW2_Y, FILTER_W, ROW2_H, finish, fill, brushedPaint, stroke, shadow);
            drawModuleScrews(c, fx, ROW2_Y, FILTER_W, ROW2_H, finish, 606, fill);
            drawMonoLabel(c, L.t("FİLTRE", "FILTER"), fx + 28, ROW2_Y + 28, dimC, mono);
            monoSmall.setTextAlign(Paint.Align.RIGHT);
            drawMonoLabel(c, "24 dB", fx + FILTER_W - 28, ROW2_Y + 28, dimC, monoSmall);
            monoSmall.setTextAlign(Paint.Align.CENTER);
            drawKnobBase(c, fx + 92, ROW2_Y + 126, 40, finish, fill);
            drawMonoLabel(c, L.t("KESİM", "CUTOFF"), fx + 92, ROW2_Y + 188, dimC, monoSmall);
            drawKnobBase(c, fx + 210, ROW2_Y + 126, 40, finish, fill);
            drawMonoLabel(c, L.t("REZONANS", "RES"), fx + 210, ROW2_Y + 188, dimC, monoSmall);
            drawKnobBase(c, fx + 150, ROW2_Y + 266, 36, finish, fill);
            drawMonoLabel(c, L.t("ZARF", "ENV"), fx + 150, ROW2_Y + 322, dimC, monoSmall);
            monoSmall.setTextAlign(Paint.Align.LEFT);

            // Decorative cables (yellow & cyan) baked into the static background
            drawDecoCable(c, TIME_X + 610, ROW1_Y + 306, fx + 62, ROW2_Y + 340, 26, DECO_YELLOW);
            drawDecoCable(c, fx + 244, ROW2_Y + 340, SCOPE_X + 46, ROW1_Y + 306, 22, DECO_CYAN);
            drawJack(c, TIME_X + 610, ROW1_Y + 306, 11, finish, fill);
            drawJack(c, fx + 62, ROW2_Y + 340, 11, finish, fill);
            drawJack(c, fx + 244, ROW2_Y + 340, 11, finish, fill);
            drawJack(c, SCOPE_X + 46, ROW1_Y + 306, 11, finish, fill);

            // 4. Row 3 panels: Power + 3 Command modules (GÖRÜNTÜ, GÜN, SİSTEM)
            drawPanel(c, POWER_X, ROW3_Y, POWER_W, ROW3_H, finish, fill, brushedPaint, stroke, shadow);
            drawModuleScrews(c, POWER_X, ROW3_Y, POWER_W, ROW3_H, finish, 707, fill);
            drawMonoLabel(c, L.t("GÜÇ", "POWER"), POWER_X + 26, ROW3_Y + 26, dimC, mono);
            // rocker switch
            fill.setColor(0xFF15171A);
            c.drawRoundRect(new RectF(POWER_X + 28, ROW3_Y + 58, POWER_X + 68, ROW3_Y + 122), 5, 5, fill);
            fill.setColor(CLOCK_LED);
            c.drawRoundRect(new RectF(POWER_X + 32, ROW3_Y + 62, POWER_X + 64, ROW3_Y + 90), 3, 3, fill);
            // brand badge
            titlePaint.setColor(inkC);
            titlePaint.setTextSize(22);
            c.drawText(brand, POWER_X + 86, ROW3_Y + 100, titlePaint);
            titlePaint.setTextSize(26);
            monoSmall.setTextAlign(Paint.Align.CENTER);
            drawMonoLabel(c, L.t("ÇIKIŞ", "OUT"), POWER_JACK_X, POWER_JACK_Y - 22, dimC, monoSmall);
            monoSmall.setTextAlign(Paint.Align.LEFT);
            drawJack(c, POWER_JACK_X, POWER_JACK_Y, 14, finish, fill);

            float cx = POWER_X + POWER_W + CMD_GAP;
            int[] counts = {2, 3, 4};
            String[] titles = {L.t("GÖRÜNTÜ", "DISPLAY"), L.t("GÜN", "DAY"), L.t("SİSTEM", "SYSTEM")};
            for (int g = 0; g < 3; g++) {
                float cw = counts[g] * StepKey.W + CMD_PAD * 2;
                drawPanel(c, cx, ROW3_Y, cw, ROW3_H, finish, fill, brushedPaint, stroke, shadow);
                drawModuleScrews(c, cx, ROW3_Y, cw, ROW3_H, finish, 808 + g, fill);
                drawMonoLabel(c, titles[g], cx + 26, ROW3_Y + 24, dimC, mono);
                cx += cw + CMD_GAP;
            }
        }

        private static final float ENV_Y_TOP = ROW1_Y + 56, ENV_Y_BOT = ROW1_Y + 272;

        private void drawDecoCable(Canvas c, float x0, float y0, float x1, float y1, float sag, int col) {
            Path p = new Path();
            float low = Math.max(y0, y1) + sag;
            p.moveTo(x0, y0);
            p.cubicTo(x0, low, x1, low, x1, y1);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeWidth(10);
            stroke.setColor(0x55000000);
            c.drawPath(p, stroke);
            stroke.setStrokeWidth(7);
            stroke.setColor(alpha(col, .85f));
            c.drawPath(p, stroke);
            stroke.setStrokeWidth(2);
            stroke.setColor(0x44FFFFFF);
            c.drawPath(p, stroke);
        }

        @Override protected void onDraw(Canvas c) {
            if (rackDirty) bakeRack();
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(.05f, Math.max(0f, (now - lastMs) / 1000f));
            lastMs = now;

            boolean isPlaying = playing.getAsBoolean();
            float targetLevel = isPlaying ? 1f : 0f;
            scopeLevel += (targetLevel - scopeLevel) * Math.min(1f, dt * 8f);
            if (!isPlaying && scopeLevel < .01f) scopeLevel = 0f;
            if (isPlaying) seq.advance(dt, Moduler.Seq.bpm(night));

            float s = getWidth() / 1920f;
            c.save();
            c.scale(s, s);
            bmpPaint.setAlpha(photoBackground ? 148 : 255);
            c.drawBitmap(rackBmp, 0, 0, bmpPaint);
            bmpPaint.setAlpha(255);

            int inkC = ink(finish), dimC = inkDim(finish);

            // 1. 7-Segment Clock & 16-Step Sequencer LEDs
            drawClockDigits(c);
            titlePaint.setColor(inkC);
            titlePaint.setTextSize(26);
            c.drawText(dateText, TIME_X + 32, ROW1_Y + 252, titlePaint);

            int activeStep = isPlaying ? seq.step : Moduler.Seq.idleStep(second);
            for (int i = 0; i < 16; i++) {
                float lx = TIME_X + 42 + i * 36.5f, ly = ROW1_Y + 306;
                boolean cur = i == activeStep;
                boolean pat = isPlaying && Moduler.Seq.PATTERN[i] == 1;
                fill.setColor(cur ? AMBER : pat ? 0xFF70241A : 0xFF1D1F22);
                c.drawCircle(lx, ly, 6.5f, fill);
                if (cur) {
                    rf.set(lx - 18, ly - 18, lx + 18, ly + 18);
                    c.drawBitmap(glowAmber, null, rf, bmpPaint);
                }
            }

            // 2. Environment: current temp + 3-day faders
            tempPaint.setColor(CLOCK_LED);
            c.drawText(wxTemp, ENV_X + 42, ROW1_Y + 122, tempPaint);
            titlePaint.setColor(0xFFDCE0E4);
            titlePaint.setTextSize(17);
            String clippedDesc = TextUtils.ellipsize(wxDesc, titlePaint, 130, TextUtils.TruncateAt.END).toString();
            c.drawText(clippedDesc, ENV_X + 42, ROW1_Y + 168, titlePaint);

            monoSmall.setTextAlign(Paint.Align.RIGHT);
            // the environment panel is dark on every finish: its labels take light ink, not the finish's (dark ink on
            // it measured 1.2:1)
            final int envInk = 0xFFDCE0E4, envDim = 0xB3DCE0E4;
            drawMonoLabel(c, scaleHi + "°", ENV_X + 224, ENV_Y_TOP + 6, envDim, monoSmall);
            drawMonoLabel(c, scaleLo + "°", ENV_X + 224, ENV_Y_BOT, envDim, monoSmall);
            monoSmall.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < 3; i++) {
                float fx = ENV_X + 244 + i * 48;
                float norm = dayInts[i] == Integer.MIN_VALUE ? .5f : Moduler.Fader.pos(dayInts[i], scaleLo, scaleHi);
                float cy = ENV_Y_TOP + 12 + norm * (ENV_Y_BOT - ENV_Y_TOP - 24);
                fill.setColor(0xFF23262A);
                c.drawRoundRect(new RectF(fx - 13, cy - 11, fx + 13, cy + 11), 3, 3, fill);
                fill.setColor(AMBER);
                c.drawRect(fx - 10, cy - 1.2f, fx + 10, cy + 1.2f, fill);
                drawMonoLabel(c, dayNames[i], fx, ROW1_Y + 302, envDim, monoSmall);
                drawMonoLabel(c, dayTemps[i], fx, ROW1_Y + 322, envInk, monoSmall);
            }
            monoSmall.setTextAlign(Paint.Align.LEFT);

            // 3. Oscilloscope live wave
            float cut = isPlaying ? (.45f + .45f * seq.env) : .35f;
            float res = night && isPlaying ? .88f : .48f;
            drawScopeWave(c, now / 1000f, cut, res, scopeLevel);

            // 4. Master Output VU LEDs
            float vu = isPlaying ? Math.min(1f, .28f + seq.env * .72f) : 0f;
            for (int i = 0; i < 8; i++) {
                float vy = ROW2_Y + 206 - i * 18;
                float vx = MASTER_X + 138;
                boolean lit = vu > (i + .5f) / 8f;
                int col = i >= 6 ? 0xFFFF3B2F : i >= 4 ? AMBER : 0xFF39D96B;
                fill.setColor(lit ? col : 0xFF1D1F22);
                c.drawCircle(vx, vy, 5f, fill);
                if (lit) {
                    rf.set(vx - 12, vy - 12, vx + 12, vy + 12);
                    c.drawBitmap(i >= 6 ? glowRed : glowAmber, null, rf, bmpPaint);
                }
            }

            // 5. Filter dynamic knobs & beat LED
            float fx = filterX();
            drawKnobPointer(c, fx + 92, ROW2_Y + 126, 40, cut, fill);
            drawKnobPointer(c, fx + 210, ROW2_Y + 126, 40, res, fill);
            drawKnobPointer(c, fx + 150, ROW2_Y + 266, 36, isPlaying ? seq.env : .2f, fill);
            boolean beat = isPlaying && seq.beatLight();
            float blx = fx + 150, bly = ROW2_Y + 196;
            fill.setColor(beat ? CLOCK_LED : 0xFF231715);
            c.drawCircle(blx, bly, 6f, fill);
            if (beat) {
                rf.set(blx - 18, bly - 18, blx + 18, bly + 18);
                c.drawBitmap(glowOrange, null, rf, bmpPaint);
            }

            // 6. Power LED
            float plx = POWER_X + 54, ply = ROW3_Y + 154;
            fill.setColor(AMBER);
            c.drawCircle(plx, ply, 5.5f, fill);
            rf.set(plx - 16, ply - 16, plx + 16, ply + 16);
            c.drawBitmap(glowAmber, null, rf, bmpPaint);

            // 7. Night studio rack lamp shadow
            if (night) c.drawRect(0, 0, 1920, 1080, nightPaint);

            c.restore();

            if (running() && (isPlaying || scopeLevel > .01f)) {
                removeCallbacks(frame);
                postDelayed(frame, 33);
            }
        }

        private void drawClockDigits(Canvas c) {
            int[] d = {hour / 10, hour % 10, minute / 10, minute % 10, second / 10, second % 10};
            float[] xs = {TIME_X + 54, TIME_X + 114, TIME_X + 194, TIME_X + 254, TIME_X + 332, TIME_X + 380};
            for (int i = 0; i < 6; i++) {
                float w = i < 4 ? 44 : 32, h = i < 4 ? 86 : 62, y = i < 4 ? ROW1_Y + 84 : ROW1_Y + 108;
                draw7Seg(c, d[i], xs[i], y, w, h);
            }
            // colon
            fill.setColor(colonDim ? CLOCK_GHOST : CLOCK_LED);
            c.drawCircle(TIME_X + 176, ROW1_Y + 108, 4.5f, fill);
            c.drawCircle(TIME_X + 176, ROW1_Y + 144, 4.5f, fill);
        }

        private void draw7Seg(Canvas c, int digit, float x, float y, float w, float h) {
            int mask = Moduler.Seg.mask(digit);
            float t = w * .18f, m = y + h * .5f, g = 2.2f;
            drawSegH(c, x + g, y, w - 2 * g, t, (mask & Moduler.Seg.A) != 0);
            drawSegV(c, x + w - t, y + g, h * .5f - 1.5f * g, t, (mask & Moduler.Seg.B) != 0);
            drawSegV(c, x + w - t, m + g * .5f, h * .5f - 1.5f * g, t, (mask & Moduler.Seg.C) != 0);
            drawSegH(c, x + g, y + h - t, w - 2 * g, t, (mask & Moduler.Seg.D) != 0);
            drawSegV(c, x, m + g * .5f, h * .5f - 1.5f * g, t, (mask & Moduler.Seg.E) != 0);
            drawSegV(c, x, y + g, h * .5f - 1.5f * g, t, (mask & Moduler.Seg.F) != 0);
            drawSegH(c, x + g, m - t * .5f, w - 2 * g, t, (mask & Moduler.Seg.G) != 0);
        }

        private void drawSegH(Canvas c, float x, float y, float w, float t, boolean on) {
            float k = t * .5f;
            segPath.rewind();
            segPath.moveTo(x, y + k);
            segPath.lineTo(x + k, y);
            segPath.lineTo(x + w - k, y);
            segPath.lineTo(x + w, y + k);
            segPath.lineTo(x + w - k, y + t);
            segPath.lineTo(x + k, y + t);
            segPath.close();
            c.drawPath(segPath, on ? segOn : segGhost);
        }

        private void drawSegV(Canvas c, float x, float y, float h, float t, boolean on) {
            float k = t * .5f;
            segPath.rewind();
            segPath.moveTo(x + k, y);
            segPath.lineTo(x + t, y + k);
            segPath.lineTo(x + t, y + h - k);
            segPath.lineTo(x + k, y + h);
            segPath.lineTo(x, y + h - k);
            segPath.lineTo(x, y + k);
            segPath.close();
            c.drawPath(segPath, on ? segOn : segGhost);
        }

        private void drawScopeWave(Canvas c, float timeSec, float cut, float res, float level) {
            float ox = SCOPE_X + 34, oy = ROW1_Y + 126, w = SCOPE_W - 68, h = 62;
            scopePath.rewind();
            for (int i = 0; i < SCOPE_PTS; i++) {
                float u = i / (float) (SCOPE_PTS - 1);
                float x = ox + u * w;
                float v = level > .01f
                        ? Moduler.Seq.wave(u + timeSec * 1.4f, 3.2f, cut, res, level)
                        : (float) Math.sin(u * 38 + timeSec * 3) * .025f;
                float y = oy - v * h;
                if (i == 0) scopePath.moveTo(x, y); else scopePath.lineTo(x, y);
            }
            c.drawPath(scopePath, scopeGlow);
            c.drawPath(scopePath, scopeCore);
        }
    }

    // ================================================================== 2. The Signature Patch Cable Overlay
    static final class CableLayer extends View {
        private final Moduler.Cable cable = new Moduler.Cable();
        private final float[] pts = new float[8];
        private final Path path = new Path();
        private final Paint pShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pBody = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pCore = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pShine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pPlug = new Paint(Paint.ANTI_ALIAS_FLAG);

        private boolean active, hasTarget, focused = true, visible = true;
        private long lastMs;
        private final Runnable frame = this::invalidate;

        CableLayer(Context c) {
            super(c);
            setFocusable(false);
            setClickable(false);
            for (Paint p : new Paint[]{pShadow, pBody, pCore, pShine}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            pShadow.setStrokeWidth(18);
            pShadow.setColor(0x66000000);
            pBody.setStrokeWidth(13);
            pBody.setColor(CABLE_BODY);
            pCore.setStrokeWidth(9.5f);
            pCore.setColor(CABLE_CORE);
            pShine.setStrokeWidth(2.4f);
            pShine.setColor(0x55FFD2A6);
        }

        void aim(float sx, float sy, float dx, float dy, float sag, boolean snap) {
            if (!hasTarget || snap || !Motion.on()) {   // animations off: the plug lands at once
                cable.snap(sx, sy, dx, dy, sag);
                hasTarget = true;
            } else {
                cable.aim(sx, sy, dx, dy, sag);
                lastMs = SystemClock.uptimeMillis();
            }
            invalidate();
        }

        void setActive(boolean on) {
            if (active == on) return;
            active = on;
            kick();
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; kick(); }
        @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); visible = vis == VISIBLE; kick(); }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(frame);
        }

        private boolean running() { return active && focused && visible && isAttachedToWindow() && Motion.on(); }

        private void kick() {
            removeCallbacks(frame);
            if (running() && cable.moving()) {
                lastMs = SystemClock.uptimeMillis();
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas c) {
            if (!hasTarget) return;
            long now = SystemClock.uptimeMillis();
            if (running() && cable.moving()) {
                float dt = Math.min(.05f, Math.max(0f, (now - lastMs) / 1000f));
                lastMs = now;
                cable.step(dt);
            }
            cable.curve(pts, CABLE_FLOOR);
            path.rewind();
            path.moveTo(pts[0], pts[1]);
            path.cubicTo(pts[2], pts[3], pts[4], pts[5], pts[6], pts[7]);

            float s = getWidth() / 1920f;
            c.save();
            c.scale(s, s);
            c.save();
            c.translate(0, 7);
            c.drawPath(path, pShadow);
            c.restore();
            c.drawPath(path, pBody);
            c.drawPath(path, pCore);
            c.drawPath(path, pShine);
            drawPlug(c, cable.sx, cable.sy, pts[0], pts[1]);
            drawPlug(c, cable.px, cable.py, pts[6], pts[7]);
            c.restore();

            if (running() && cable.moving()) {
                removeCallbacks(frame);
                postDelayed(frame, 16);
            }
        }

        private void drawPlug(Canvas c, float jx, float jy, float tx, float ty) {
            // plug barrel + orange strain-relief boot
            pPlug.setStyle(Paint.Style.FILL);
            pPlug.setColor(0xFF141618);
            c.drawRoundRect(new RectF(jx - 11, jy - 8, jx + 11, jy + 26), 4, 4, pPlug);
            pPlug.setColor(CABLE_CORE);
            c.drawRoundRect(new RectF(jx - 8, jy + 22, jx + 8, ty + 4), 4, 4, pPlug);
            pPlug.setColor(0xFFD5D8DC);
            c.drawCircle(jx, jy, 6f, pPlug);
        }
    }

    // ================================================================== 3. App Module Slot (236x372)
    static final class AppSlot extends View {
        static final float W = APP_W, H = ROW2_H;
        final int index;
        final String pkg, label;
        private int finish = FINISH_ALU;

        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final boolean hasGlyph;
        private Bitmap iconBmp;
        private final Bitmap amberBack;

        private final TextPaint mono = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF rf = new RectF();
        private final String code, shownName;

        private float focusT;
        private ValueAnimator anim;
        Runnable onFocused;

        AppSlot(Context c, int index, String pkg, String label, Drawable appIcon) {
            super(c);
            this.index = index;
            this.pkg = pkg;
            this.label = label;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);

            code = String.format(java.util.Locale.US, "%02d", index + 1);
            Ufuk.Glyph g = Ufuk.glyph(pkg);
            hasGlyph = g != null;
            glyph.set(g);
            if (!hasGlyph && appIcon != null) {
                int px = 92;
                iconBmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                appIcon.setBounds(0, 0, px, px);
                appIcon.draw(new Canvas(iconBmp));
            }
            amberBack = makeGlowSprite(AMBER, 160);

            mono.setTypeface(font(c, "jetbrainsmono", 700));
            mono.setTextSize(12);
            mono.setLetterSpacing(.14f);

            name.setTypeface(font(c, "spacegrotesk", 600));
            name.setTextSize(24);
            name.setTextAlign(Paint.Align.CENTER);
            shownName = TextUtils.ellipsize(label, name, 200, TextUtils.TruncateAt.END).toString();

            iconStroke.setStyle(Paint.Style.STROKE);
            iconStroke.setStrokeCap(Paint.Cap.SQUARE);
            iconStroke.setStrokeJoin(Paint.Join.MITER);
            iconStroke.setStrokeWidth(1.65f * 68f / 24f);

            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(focusT, has ? 1f : 0f);
                anim.setDuration(220);
                anim.setInterpolator(new DecelerateInterpolator());
                anim.addUpdateListener(a -> { focusT = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        void setFinish(int f) { finish = f; invalidate(); }

        float jackX() { return APP_X0 + index * (APP_W + APP_GAP) + W / 2f; }
        float jackY() { return ROW2_Y + 310; }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            int inkC = ink(finish), dimC = inkDim(finish);
            drawModuleScrews(c, 0, 0, W, H, finish, 900 + index, p);

            // 1. Mono code
            mono.setColor(inkC);   // small print on the lower, darker part of the plate: full ink (dim was 2.2–2.8:1)
            c.drawText(code, 28, 30, mono);

            // 2. Title + 44px orange focus underline
            name.setColor(inkC);
            c.drawText(shownName, W / 2f, 68, name);
            if (focusT > .01f) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(alpha(CABLE_CORE, focusT));
                c.drawRoundRect(new RectF(W / 2f - 22 * focusT, 78, W / 2f + 22 * focusT, 81), 1.5f, 1.5f, p);
            }

            // 3. 140x140 recessed window + amber backlight on focus
            float wx = (W - 140) / 2f, wy = 96;
            drawRecessedGlass(c, wx, wy, 140, 140, 8, p);
            if (focusT > .01f) {
                bmpPaint.setAlpha(Math.round(210 * focusT));
                rf.set(wx - 10, wy - 10, wx + 150, wy + 150);
                c.drawBitmap(amberBack, null, rf, bmpPaint);
                bmpPaint.setAlpha(255);
            }
            if (hasGlyph) {
                iconStroke.setColor(lerpColor(0xFF6B7075, 0xFFFFF7E8, focusT));
                glyph.draw(c, W / 2f, wy + 70, 68, iconStroke);
            } else if (iconBmp != null) {
                bmpPaint.setAlpha(Math.round(255 * (.62f + .38f * focusT)));
                c.drawBitmap(iconBmp, W / 2f - 46, wy + 70 - 46, bmpPaint);
                bmpPaint.setAlpha(255);
            }

            // 4. SIGNAL LED
            mono.setTextAlign(Paint.Align.CENTER);
            mono.setColor(inkC);
            c.drawText(L.t("SİNYAL", "SIGNAL"), W / 2f + 12, 266, mono);
            mono.setTextAlign(Paint.Align.LEFT);
            p.setStyle(Paint.Style.FILL);
            p.setColor(lerpColor(0xFF1D1F22, AMBER, focusT));
            c.drawCircle(W / 2f - 38, 262, 5.5f, p);

            // 5. IN jack
            drawJack(c, W / 2f, 310, 15, finish, p);

            // 6. Unfocused dimming overlay: 18 %, it covers the print too and 36 % left the labels at 3.3–4.3:1 (kontrast.py)
            if (focusT < .99f) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(alpha(0xFF060708, .18f * (1f - focusT)));
                c.drawRoundRect(new RectF(0, 0, W, H), 6, 6, p);
            }
            c.restore();
        }
    }

    // ================================================================== 4. Dock Sequencer Key (166x164)
    static final class StepKey extends View {
        static final float W = 166, H = 164;
        final String id, label;
        final float canvasX, canvasY;
        private int finish = FINISH_ALU;

        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cap = new RectF();

        private float focusT, pressT;
        private ValueAnimator focusAnim, pressAnim;
        Runnable onFocused;

        StepKey(Context c, String id, String label, float canvasX, float canvasY) {
            super(c);
            this.id = id;
            this.label = label;
            this.canvasX = canvasX;
            this.canvasY = canvasY;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);

            glyph.set(Ufuk.glyph(id));
            name.setTypeface(font(c, "spacegrotesk", 600));
            name.setTextSize(19);
            name.setTextAlign(Paint.Align.CENTER);

            iconStroke.setStyle(Paint.Style.STROKE);
            iconStroke.setStrokeCap(Paint.Cap.SQUARE);
            iconStroke.setStrokeJoin(Paint.Join.MITER);
            iconStroke.setStrokeWidth(1.65f * 30f / 24f);

            setOnFocusChangeListener((v, has) -> {
                if (focusAnim != null) focusAnim.cancel();
                focusAnim = ValueAnimator.ofFloat(focusT, has ? 1f : 0f);
                focusAnim.setDuration(140);
                focusAnim.addUpdateListener(a -> { focusT = (float) a.getAnimatedValue(); invalidate(); });
                focusAnim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        void setFinish(int f) { finish = f; invalidate(); }

        float jackX() { return canvasX + W / 2f; }
        float jackY() { return canvasY + 132; }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) animatePress(true);
            return super.onKeyDown(code, e);
        }

        @Override public boolean onKeyUp(int code, KeyEvent e) {
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) animatePress(false);
            return super.onKeyUp(code, e);
        }

        private void animatePress(boolean down) {
            if (pressAnim != null) pressAnim.cancel();
            pressAnim = ValueAnimator.ofFloat(pressT, down ? 1f : 0f);
            pressAnim.setDuration(down ? 80 : 140);
            pressAnim.addUpdateListener(a -> { pressT = (float) a.getAnimatedValue(); invalidate(); });
            pressAnim.start();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);

            // Key name above button
            name.setColor(ink(finish));
            c.drawText(label, W / 2f, 24, name);

            // Left LED
            p.setStyle(Paint.Style.FILL);
            p.setColor(lerpColor(0xFF1D1F22, AMBER, focusT));
            c.drawCircle(24, 68, 5f, p);

            // Sequencer-style lit square button (76x60), depresses 2px on OK
            float bx = (W - 76) / 2f, by = 38 + pressT * 2f;
            cap.set(bx, by, bx + 76, by + 60);
            p.setColor(0x66000000);
            c.drawRoundRect(new RectF(bx, by + 3, bx + 76, by + 64), 6, 6, p);

            int capTop = lerpColor(0xFF2B2E33, 0xFFFFC46B, focusT);
            int capBot = lerpColor(0xFF1E2024, 0xFFE9701A, focusT);
            p.setShader(new LinearGradient(bx, by, bx, by + 60, capTop, capBot, Shader.TileMode.CLAMP));
            c.drawRoundRect(cap, 6, 6, p);
            p.setShader(null);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f);
            p.setColor(lerpColor(0x44FFFFFF, AMBER_EDGE, focusT));
            c.drawRoundRect(cap, 6, 6, p);

            iconStroke.setColor(lerpColor(0xFFCFD4DA, 0xFF1A1208, focusT));
            glyph.draw(c, W / 2f, by + 30, 30, iconStroke);

            // Small jack below button
            drawJack(c, W / 2f, 132, 11, finish, p);
            c.restore();
        }
    }

    // ================================================================== 4b. Power switch (over the POWER module)
    /** Focus frame over the POWER module's rocker and name: the module the scene draws is the power key. */
    static final class PowerSwitch extends View {
        static final float X = POWER_X + 14, Y = ROW3_Y + 46, W = POWER_W - 28, H = 84;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float focusT;
        private ValueAnimator anim;

        PowerSwitch(Context c, String label) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(focusT, has ? 1f : 0f);
                anim.setDuration(140);
                anim.addUpdateListener(a -> { focusT = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            if (focusT <= 0f) return;
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            r.set(3, 3, W - 3, H - 3);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb(Math.round(38 * focusT), 0xFF, 0xC4, 0x6B));
            c.drawRoundRect(r, 10, 10, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor((Math.round(255 * focusT) << 24) | (AMBER_EDGE & 0x00FFFFFF));
            c.drawRoundRect(r, 10, 10, p);
            c.restore();
        }
    }

    // ================================================================== 5. Control Menu Key (☰)
    static final class MenuKey extends View {
        static final float W = CTRL_W, H = 220;
        private int finish = FINISH_ALU;
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cap = new RectF();
        private float focusT;
        private ValueAnimator anim;
        Runnable onFocused;

        MenuKey(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            glyph.set(Ufuk.glyph("menu"));
            iconStroke.setStyle(Paint.Style.STROKE);
            iconStroke.setStrokeCap(Paint.Cap.SQUARE);
            iconStroke.setStrokeWidth(1.8f * 44f / 24f);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(focusT, has ? 1f : 0f);
                anim.setDuration(140);
                anim.addUpdateListener(a -> { focusT = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        void setFinish(int f) { finish = f; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            float bx = (W - 108) / 2f, by = 52;
            cap.set(bx, by, bx + 108, by + 108);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x66000000);
            c.drawRoundRect(new RectF(bx, by + 4, bx + 108, by + 114), 10, 10, p);
            p.setShader(new LinearGradient(bx, by, bx, by + 108,
                    lerpColor(0xFF2B2E33, 0xFFFFC46B, focusT),
                    lerpColor(0xFF1E2024, 0xFFE9701A, focusT), Shader.TileMode.CLAMP));
            c.drawRoundRect(cap, 10, 10, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f);
            p.setColor(lerpColor(0x44FFFFFF, AMBER_EDGE, focusT));
            c.drawRoundRect(cap, 10, 10, p);

            iconStroke.setColor(lerpColor(0xFFCFD4DA, 0xFF1A1208, focusT));
            glyph.draw(c, W / 2f, by + 54, 44, iconStroke);
            c.restore();
        }
    }
}
