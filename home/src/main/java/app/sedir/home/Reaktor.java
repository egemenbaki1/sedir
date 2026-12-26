package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.util.function.BooleanSupplier;

/**
 * Reaktör ("reaktor" skeleton): biomechanical cybernetic skeleton over a matte slate-charcoal field,
 * with a pulsing ribcage reactor core, warm solar-plexus node, anamorphic horizontal laser flares,
 * rising embers, and crisp left/bottom HUD controls. All live motion runs <= 30 fps on Canvas with
 * pre-allocated Paints and Bitmaps (no BlurMaskFilter).
 */
final class Reaktor {
    private Reaktor() { }

    static final float W = 1920f, H = 1080f;
    static final float FIG_X = 975f, FIG_W = 813f;
    static final float CORE_X = FIG_X + 412f, CORE_Y = 342f;
    static final float NODE_X = FIG_X + 312f, NODE_Y = 740f;
    static final float VISOR_X = FIG_X + 275f, VISOR_Y = 148f;

    static final int INK = 0xFFEEF3F2;
    static final int MUTED = 0xFF9AA8A8;

    static final int[][] VARIANTS = {
            // {bgTop, bgBot, coreColor, flareColor, nodeColor}
            {0xFF293535, 0xFF141A1B, 0xFFFF1F5A, 0xFFFF8AA8, 0xFFFFAE52},   // 0: Kızıl Reaktör
            {0xFF28221D, 0xFF14100D, 0xFFFF8C2B, 0xFFFFCC80, 0xFFFFE07D},   // 1: Altın Çekirdek
            {0xFF1A252C, 0xFF0D1418, 0xFF19E3FF, 0xFFA2F3FF, 0xFFFF4F8B},   // 2: Hayalet Tarama
    };
    static int accent = VARIANTS[0][2];

    static Typeface font(Context c, String name, int weight) {
        return Lazer.font(c, name, weight);
    }

    static int alpha(int col, float a) {
        int ia = Math.max(0, Math.min(255, Math.round(a * 255f)));
        return (col & 0x00FFFFFF) | (ia << 24);
    }

    /** 4/4 reactor pulse: sharp hit + smooth exponential decay, or calm breathing when idle. */
    static float pulse(double uptimeMs, boolean playing) {
        if (playing) {
            double beatMs = 60000.0 / 128.0;
            double b = uptimeMs / beatMs;
            float f = (float) (b - Math.floor(b));
            return (float) (0.35 + 0.65 * Math.exp(-3.8 * f));
        }
        return (float) (0.45 + 0.35 * (0.5 - 0.5 * Math.cos(uptimeMs * 0.0017)));
    }

    // ================================================================== animated backdrop & reactor
    static final class Scene extends View {
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint addPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint emberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint hudPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();
        private final float[][] embers = new float[28][4]; // xOff, yPhase, speed, size

        private Bitmap backdrop, figure, coreGlow, nodeGlow;
        private int variant = -1;
        private boolean active, focused = true, visible = true;
        BooleanSupplier playing = () -> false;
        private double startMs = SystemClock.uptimeMillis();
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            addPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            hudPaint.setTypeface(font(c, "jetbrainsmono", 400));
            hudPaint.setTextSize(13);
            hudPaint.setLetterSpacing(.22f);
            try (InputStream in = c.getAssets().open("themes/reaktor/figure.webp")) {
                figure = BitmapFactory.decodeStream(in);
            } catch (Exception ignored) { }
            for (int i = 0; i < embers.length; i++) {
                float h1 = ((i * 73 + 17) % 100) / 100f;
                float h2 = ((i * 37 + 53) % 100) / 100f;
                embers[i][0] = (h1 - 0.5f) * 280f;
                embers[i][1] = h2;
                embers[i][2] = 0.08f + ((i * 19) % 10) * 0.015f;
                embers[i][3] = 1.6f + (i % 3) * 0.9f;
            }
            setVariant(0);
        }

        void setVariant(int v) {
            int nv = Math.max(0, Math.min(VARIANTS.length - 1, v));
            if (nv == variant) return;
            variant = nv;
            accent = VARIANTS[variant][2];
            bakeBackdrop();
            bakeGlows();
            invalidate();
        }

        private final ArtHud.Depth depth = new ArtHud.Depth();
        /** Focus parallax: where the focus is, −1..1 each way; the running frame loop picks it up. */
        void look(float x, float y) { depth.look(x, y); }

        void setActive(boolean on) {
            active = on;
            removeCallbacks(frame);
            if (running()) invalidate();
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; if (!running()) removeCallbacks(frame); else invalidate(); }
        @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); visible = vis == VISIBLE; if (!running()) removeCallbacks(frame); else invalidate(); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(frame); super.onDetachedFromWindow(); }

        private boolean running() { return active && focused && visible && isAttachedToWindow() && Motion.on(); }

        private void bakeBackdrop() {
            if (backdrop == null) backdrop = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(backdrop);
            int[] pal = VARIANTS[variant];
            Paint bg = new Paint();
            bg.setShader(new LinearGradient(0, 0, 0, 1080, pal[0], pal[1], Shader.TileMode.CLAMP));
            k.drawRect(0, 0, 1920, 1080, bg);

            // Subtle architectural HUD grid lines
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
            g.setColor(0x0EEEF3F2);
            g.setStrokeWidth(1);
            for (int x = 96; x < 1920; x += 192) k.drawLine(x, 0, x, 1080, g);
            for (int y = 90; y < 1080; y += 180) k.drawLine(0, y, 1920, y, g);

            // Ambient core halo behind the figure
            Paint halo = new Paint();
            halo.setShader(new RadialGradient(CORE_X, CORE_Y, 560,
                    new int[]{alpha(pal[2], .22f), alpha(pal[2], .06f), 0},
                    new float[]{0f, .45f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(CORE_X, CORE_Y, 560, halo);

            // Vertical telemetry accent rule on the left edge
            g.setColor(alpha(pal[2], .42f));
            g.setStrokeWidth(2);
            k.drawLine(46, 72, 46, 540, g);
        }

        private void bakeGlows() {
            int[] pal = VARIANTS[variant];
            coreGlow = makeRadial(256, pal[2], pal[3]);
            nodeGlow = makeRadial(128, pal[4], 0xFFFFE8C2);
        }

        private static Bitmap makeRadial(int size, int col, int hot) {
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(b);
            Paint p = new Paint();
            float r = size / 2f;
            p.setShader(new RadialGradient(r, r, r,
                    new int[]{alpha(hot, .88f), alpha(col, .42f), alpha(col, .10f), 0},
                    new float[]{0f, .22f, .60f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(r, r, r, p);
            return b;
        }

        @Override protected void onDraw(Canvas c) {
            float sx = getWidth() / W, sy = getHeight() / H;
            c.save();
            c.scale(sx, sy);
            boolean deep = running();   // focus parallax: the picture and what is pinned to it shift together
            depth.step(deep);
            depth.far(c, deep);
            if (backdrop != null) c.drawBitmap(backdrop, 0, 0, bmpPaint);
            if (figure != null) c.drawBitmap(figure, FIG_X, 0, bmpPaint);

            double now = SystemClock.uptimeMillis();
            double elapsed = now - startMs;
            boolean play = playing.getAsBoolean();
            float p = pulse(now, play);
            int[] pal = VARIANTS[variant];

            // 1. Pulsing ribcage reactor glow
            if (coreGlow != null) {
                float r = 210 + p * 75;
                addPaint.setAlpha(Math.round(255 * (.32f + .48f * p)));
                dst.set(CORE_X - r, CORE_Y - r, CORE_X + r, CORE_Y + r);
                c.drawBitmap(coreGlow, null, dst, addPaint);
            }

            // 2. Pulsing lower solar-plexus gold node
            if (nodeGlow != null) {
                float r2 = 66 + p * 22;
                addPaint.setAlpha(Math.round(255 * (.26f + .44f * p)));
                dst.set(NODE_X - r2, NODE_Y - r2, NODE_X + r2, NODE_Y + r2);
                c.drawBitmap(nodeGlow, null, dst, addPaint);
            }

            // 3. Anamorphic horizontal laser flares across ribcage & visor
            float drift = (float) Math.sin(elapsed * 0.0011) * 14f;
            drawFlare(c, CORE_X, CORE_Y - 12 + drift * 0.35f, 340 + p * 160, pal[2], .22f + .38f * p);
            drawFlare(c, CORE_X + 22, CORE_Y + 26 - drift * 0.25f, 240 + p * 110, pal[3], .14f + .26f * p);
            drawFlare(c, VISOR_X, VISOR_Y, 120 + p * 40, pal[2], .14f + .20f * p);

            // 4. Slow vertical HUD scanline across the figure column
            float scanY = (float) ((elapsed * 0.065) % 1080.0);
            linePaint.setColor(alpha(pal[3], .14f));
            linePaint.setStrokeWidth(2);
            c.drawLine(FIG_X + 70, scanY, FIG_X + FIG_W - 70, scanY, linePaint);

            depth.near(c, deep);   // in front of the figure: shifts more
            // 5. Rising cybernetic embers
            for (int i = 0; i < embers.length; i++) {
                float prog = (float) ((embers[i][1] + elapsed * 0.00018 * embers[i][2] * (play ? 1.6f : 1f)) % 1.0);
                float ex = CORE_X + embers[i][0] + (float) Math.sin(prog * 6.28 + i) * 18f;
                float ey = CORE_Y + 90 - prog * 310f;
                float ea = (float) Math.sin(prog * Math.PI) * (.35f + .45f * p);
                emberPaint.setColor(alpha(i % 4 == 0 ? pal[4] : pal[3], ea));
                c.drawCircle(ex, ey, embers[i][3], emberPaint);
            }

            c.restore();   // end of the front layer
            c.restore();   // end of the far layer: the label stays put
            // 6. Subtle left HUD telemetry label
            hudPaint.setColor(alpha(pal[3], .80f + .2f * p));   // the pulse dipped to 3.9:1 (kontrast.py)
            c.drawText(play ? L.t("REAKTÖR // AKTİF", "REACTOR // ACTIVE") : L.t("REAKTÖR // BEKLEME", "REACTOR // STANDBY"), 96, 52, hudPaint);

            c.restore();
            removeCallbacks(frame);   // one frame loop only, however often something else redraws the scene
            if (running()) postOnAnimationDelayed(frame, Motion.frameMs(33));
        }

        private void drawFlare(Canvas c, float cx, float cy, float halfW, int col, float a) {
            linePaint.setShader(new LinearGradient(cx - halfW, cy, cx + halfW, cy,
                    new int[]{0, alpha(col, a), alpha(0xFFFFFFFF, a * 0.7f), alpha(col, a), 0},
                    new float[]{0f, .35f, .5f, .65f, 1f}, Shader.TileMode.CLAMP));
            linePaint.setStrokeWidth(2.4f);
            c.drawLine(cx - halfW, cy, cx + halfW, cy, linePaint);
            linePaint.setShader(null);
        }
    }

    // ================================================================== app card
    static final class AppCard extends View {
        static final float W = 132, H = 166, BOX = 116, ICON = 54;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF((W - BOX) / 2f, 4, (W + BOX) / 2f, 4 + BOX);
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Bitmap appBmp;
        private final String shown;
        private float t;
        private android.animation.ValueAnimator anim;
        Runnable onFocused;

        AppCard(Context c, String pkg, String label, Drawable icon) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Ufuk.Glyph g = Lazer.glyph(pkg);
            glyph.set(g);
            if (g == null && icon != null) {
                int px = 72;
                appBmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                icon.setBounds(0, 0, px, px);
                icon.draw(new Canvas(appBmp));
            } else appBmp = null;

            fill.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(2.6f);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setStrokeWidth(3.4f);

            title.setTypeface(font(c, "spacegrotesk", 500));
            title.setTextSize(19);
            title.setTextAlign(Paint.Align.CENTER);
            shown = TextUtils.ellipsize(label, title, W + 24, TextUtils.TruncateAt.END).toString();

            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = android.animation.ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(220);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float sx = getWidth() / W, sy = getHeight() / H;
            c.save();
            c.scale(sx, sy);
            float lift = -4f * t;
            c.translate(0, lift);
            fill.setColor(Ui.lerpColor(0xB8181F20, 0xEC242D2E, t));
            c.drawRoundRect(rf, 16, 16, fill);
            ring.setColor(Ui.lerpColor(0x28EEF3F2, accent, t));
            c.drawRoundRect(rf, 16, 16, ring);

            float cx = W / 2f, cy = 4 + BOX / 2f;
            if (appBmp != null) {
                bmpPaint.setAlpha(Math.round(255 * (.78f + .22f * t)));
                c.drawBitmap(appBmp, null, new RectF(cx - 32, cy - 32, cx + 32, cy + 32), bmpPaint);
            } else {
                stroke.setColor(Ui.lerpColor(0xAAEEF3F2, 0xFFFFFFFF, t));
                glyph.draw(c, cx, cy, ICON, stroke);
            }
            title.setColor(Ui.lerpColor(0xE09AA8A8, INK, t));   // was 67 % opaque: 3.85:1 (kontrast.py)
            c.drawText(shown, cx, 148, title);
            c.restore();
        }
    }

    // ================================================================== dock key
    static final class DockKey extends View {
        static final float W = 104, H = 76;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF(2, 2, W - 2, H - 2);
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Heykel.Icon fallback;
        private final String txt;
        private float t;
        private android.animation.ValueAnimator anim;

        DockKey(Context c, String id, int iconRes, String name) {
            super(c);
            this.txt = name;
            setFocusable(true);
            setClickable(true);
            setContentDescription(name);
            Ufuk.Glyph g = Lazer.glyph(id);
            glyph.set(g);
            fallback = g == null ? new Heykel.Icon(c, iconRes, INK) : null;
            if (fallback != null) fallback.layout(0, 0, 26, 26);

            fill.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(2f);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setStrokeWidth(2.1f);
            label.setTypeface(font(c, "spacegrotesk", 500));
            label.setTextSize(14);
            label.setTextAlign(Paint.Align.CENTER);

            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = android.animation.ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(200);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            fill.setColor(Ui.lerpColor(0x99161C1D, 0xE6262E30, t));
            c.drawRoundRect(rf, 12, 12, fill);
            ring.setColor(Ui.lerpColor(0x22EEF3F2, accent, t));
            c.drawRoundRect(rf, 12, 12, ring);

            if (fallback == null) {
                stroke.setColor(Ui.lerpColor(0xAA9AA8A8, INK, t));
                glyph.draw(c, W / 2f, 27, 26, stroke);
            } else {
                c.save();
                c.translate(W / 2f - 13, 14);
                fallback.draw(c);
                c.restore();
            }
            label.setColor(Ui.lerpColor(0xD09AA8A8, INK, t));   // was 60 % opaque: 3.2–3.9:1 (kontrast.py)
            c.drawText(txt, W / 2f, 61, label);
            c.restore();
        }
    }

    // ================================================================== ☰ menu key
    static final class MenuKey extends View {
        static final float W = 56, H = 56;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float t;

        MenuKey(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            fill.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(2f);
            bar.setStrokeWidth(2.4f);
            bar.setStrokeCap(Paint.Cap.ROUND);
            setOnFocusChangeListener((v, has) -> { t = has ? 1 : 0; invalidate(); });
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            fill.setColor(Ui.lerpColor(0x88161C1D, 0xE6262E30, t));
            c.drawRoundRect(new RectF(2, 2, W - 2, H - 2), 12, 12, fill);
            ring.setColor(Ui.lerpColor(0x28EEF3F2, accent, t));
            c.drawRoundRect(new RectF(2, 2, W - 2, H - 2), 12, 12, ring);
            bar.setColor(Ui.lerpColor(0xAAEEF3F2, 0xFFFFFFFF, t));
            c.drawLine(17, 19, 39, 19, bar);
            c.drawLine(21, 28, 35, 28, bar);
            c.drawLine(17, 37, 39, 37, bar);
            c.restore();
        }
    }

    // ================================================================== weather readout
    static final class Weather extends LinearLayout {
        private final TextView temp, desc;
        private final TextView[] day = new TextView[3], val = new TextView[3];

        Weather(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            temp = Ui.text(c, font(c, "spacegrotesk", 300), 62, INK);
            temp.setText("--°");
            addView(temp);

            LinearLayout right = new LinearLayout(c);
            right.setOrientation(VERTICAL);
            LayoutParams rl = new LayoutParams(-2, -2);
            rl.leftMargin = Ui.px(22);
            desc = Ui.text(c, font(c, "spacegrotesk", 400), 20, MUTED);
            right.addView(desc);

            LinearLayout row = new LinearLayout(c);
            LayoutParams fpl = new LayoutParams(-2, -2);
            fpl.topMargin = Ui.px(8);
            for (int i = 0; i < 3; i++) {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(HORIZONTAL);
                day[i] = Ui.text(c, font(c, "jetbrainsmono", 400), 14, MUTED);
                day[i].setText("--");
                col.addView(day[i], new LayoutParams(-2, -2));   // its own width: a vertical column would give it the width of "16°" and cut "Tomorrow"
                val[i] = Ui.text(c, font(c, "spacegrotesk", 500), 16, INK);
                val[i].setText(" --°");
                col.addView(val[i]);
                LayoutParams cl = new LayoutParams(-2, -2);
                if (i > 0) cl.leftMargin = Ui.px(18);
                row.addView(col, cl);
            }
            right.addView(row, fpl);
            addView(right, rl);
        }

        void setNow(String t, String d) {
            temp.setText(t);
            desc.setText(d);
        }

        void setDays(String[][] f) {
            for (int i = 0; i < 3 && i + 1 < f.length; i++) {
                day[i].setText(f[i + 1][0].toUpperCase(L.locale()) + " ");
                val[i].setText(f[i + 1][1]);
            }
        }
    }
}
