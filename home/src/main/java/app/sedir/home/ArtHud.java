package app.sedir.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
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

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/**
 * Shared HUD components (AppCard, DockKey, MenuKey, Weather) and helpers for the bespoke animated
 * artwork themes (Fragman, Teras, Moai, Tekillik). Each theme supplies its own {@link Style} so
 * typography, card radius, glass/reticle details, and live accent color stay unique per concept.
 */
final class ArtHud {
    private ArtHud() { }

    static final float W = 1920f, H = 1080f;

    interface LiveScene {
        View view();
        void setVariant(int v);
        int variantCount();
        void setActive(boolean on);
        void setPlaying(BooleanSupplier p);
        int accent();
        /** Where the focus is on the screen, −1..1 on each axis (0 = centre): the scene's layers shift for depth. */
        default void look(float x, float y) { }
    }

    /**
     * Focus parallax: the scene is a window you look through. When the focus moves right the eye follows it, so the
     * picture slides a little the other way, and what floats in front of it (dust, snow, sparks) slides more. The far
     * layer is enlarged just enough that its edges never show. Exponential ease-out (about 0.4 s to settle), and
     * none at all when the scene is still (Still screen, animations off): then it draws exactly as before.
     */
    static final class Depth {
        /** Largest shift of the picture and of the front layer, in 1920×1080 design px (vertical is 60 % of it). */
        static final float FAR = 18f, NEAR = 40f;
        private static final float GROW = 2f * (FAR + 4f) / 1920f;
        /** How much of the depth is in (0..1): eases in and out too, so the slight enlargement never pops. */
        private float tx, ty, x, y, w;
        private long last;

        void look(float nx, float ny) {
            tx = Math.max(-1f, Math.min(1f, nx));
            ty = Math.max(-1f, Math.min(1f, ny));
        }

        /**
         * Eases toward the focus; call once per frame. {@code running}: the scene animates now (a paused scene, under
         * a dialog or before the window has focus, keeps where it was). Animations off or Still screen: the resting
         * picture at once.
         */
        void step(boolean running) {
            long now = SystemClock.uptimeMillis();
            if (!Motion.on()) { x = y = w = 0; last = 0; return; }
            if (!running) { last = 0; return; }
            float dt = last == 0 ? 0 : Math.min(100, now - last) / 1000f;
            last = now;
            float k = 1f - (float) Math.exp(-dt * 7.5f);
            x += (tx - x) * k;
            y += (ty - y) * k;
            w += (1f - w) * k;
        }

        /** The picture and everything pinned to it: shifted and enlarged together, so overlays stay on their spot. */
        void far(Canvas c, boolean on) {
            c.save();
            if (w <= 0f) return;
            c.translate(-x * FAR, -y * FAR * .6f);
            float g = 1f + GROW * w;
            c.scale(g, g, ArtHud.W / 2f, ArtHud.H / 2f);
        }

        /**
         * Tells {@code look} where the focus is (−1..1 each way) whenever it moves in the home's window, for as long
         * as {@code scene} stays attached; the listener goes away with the scene's view.
         */
        static void follow(android.app.Activity home, View scene, java.util.function.BiConsumer<Float, Float> look) {
            final android.view.ViewTreeObserver.OnGlobalFocusChangeListener l = (was, now) -> tell(home, now, look);
            home.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(l);
            scene.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) { }
                @Override public void onViewDetachedFromWindow(View v) {
                    android.view.ViewTreeObserver o = home.getWindow().getDecorView().getViewTreeObserver();
                    if (o.isAlive()) o.removeOnGlobalFocusChangeListener(l);
                    v.removeOnAttachStateChangeListener(this);
                }
            });
        }

        /** The focused view's centre on the screen, −1..1 each way. */
        static void tell(android.app.Activity home, View f, java.util.function.BiConsumer<Float, Float> look) {
            if (f == null || !f.isAttachedToWindow()) return;
            int[] at = new int[2];
            f.getLocationOnScreen(at);
            View root = home.getWindow().getDecorView();
            float w = Math.max(1, root.getWidth()), h = Math.max(1, root.getHeight());
            float x = (at[0] + f.getWidth() / 2f) / w * 2f - 1f, y = (at[1] + f.getHeight() / 2f) / h * 2f - 1f;
            look.accept(x, y);
            if (BuildConfig.DEBUG) android.util.Log.d("SedirDepth", String.format(java.util.Locale.US, "look %.2f %.2f", x, y));
        }

        /** The layer in front (call inside far): the extra shift that makes it nearer. */
        void near(Canvas c, boolean on) {
            c.save();
            if (w > 0f) c.translate(-x * (NEAR - FAR), -y * (NEAR - FAR) * .6f);
        }
    }

    static final class Style {
        final int ink, muted;
        final int cardFillIdle, cardFillFocus, cardRingIdle;
        final int dockFillIdle, dockFillFocus, dockRingIdle;
        final float cardRadius, dockRadius;
        final boolean reticle, glassSheen;
        final String clockFont, dateFont, weatherFont, labelFont;
        final int clockWeight, clockSize, dateY, weatherY;
        final float clockTracking, dateTracking;
        final IntSupplier accent;

        Style(int ink, int muted,
              int cardFillIdle, int cardFillFocus, int cardRingIdle,
              int dockFillIdle, int dockFillFocus, int dockRingIdle,
              float cardRadius, float dockRadius, boolean reticle, boolean glassSheen,
              String clockFont, int clockWeight, int clockSize, float clockTracking,
              String dateFont, float dateTracking, int dateY,
              String weatherFont, int weatherY, String labelFont,
              IntSupplier accent) {
            this.ink = ink;
            this.muted = muted;
            this.cardFillIdle = cardFillIdle;
            this.cardFillFocus = cardFillFocus;
            this.cardRingIdle = cardRingIdle;
            this.dockFillIdle = dockFillIdle;
            this.dockFillFocus = dockFillFocus;
            this.dockRingIdle = dockRingIdle;
            this.cardRadius = cardRadius;
            this.dockRadius = dockRadius;
            this.reticle = reticle;
            this.glassSheen = glassSheen;
            this.clockFont = clockFont;
            this.clockWeight = clockWeight;
            this.clockSize = clockSize;
            this.clockTracking = clockTracking;
            this.dateFont = dateFont;
            this.dateTracking = dateTracking;
            this.dateY = dateY;
            this.weatherFont = weatherFont;
            this.weatherY = weatherY;
            this.labelFont = labelFont;
            this.accent = accent;
        }
    }

    static Typeface font(Context c, String name, int weight) {
        return Lazer.font(c, name, weight);
    }

    static int alpha(int col, float a) {
        int ia = Math.max(0, Math.min(255, Math.round(a * 255f)));
        return (col & 0x00FFFFFF) | (ia << 24);
    }

    static float pulse(double uptimeMs, boolean playing, float idleRate) {
        if (playing) {
            double beatMs = 60000.0 / 124.0;
            double b = uptimeMs / beatMs;
            float f = (float) (b - Math.floor(b));
            return (float) (0.35 + 0.65 * Math.exp(-3.6 * f));
        }
        return (float) (0.45 + 0.35 * (0.5 - 0.5 * Math.cos(uptimeMs * idleRate)));
    }

    static Bitmap makeRadial(int size, int col, int hot) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(b);
        Paint p = new Paint();
        float r = size / 2f;
        p.setShader(new RadialGradient(r, r, r,
                new int[]{alpha(hot, .86f), alpha(col, .42f), alpha(col, .10f), 0},
                new float[]{0f, .24f, .62f, 1f}, Shader.TileMode.CLAMP));
        k.drawCircle(r, r, r, p);
        return b;
    }

    // ================================================================== AppCard
    static final class AppCard extends View {
        static final float W = 132, H = 166, BOX = 116, ICON = 54;
        private final Style st;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint detail = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF((W - BOX) / 2f, 4, (W + BOX) / 2f, 4 + BOX);
        private final RectF iconDst = new RectF(W / 2f - 32, 4 + BOX / 2f - 32, W / 2f + 32, 4 + BOX / 2f + 32);
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Bitmap appBmp;
        private final String shown;
        private float t;
        private ValueAnimator anim;
        Runnable onFocused;

        AppCard(Context c, Style st, String pkg, String label, Drawable icon) {
            super(c);
            this.st = st;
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
            detail.setStyle(Paint.Style.STROKE);
            detail.setStrokeWidth(2f);

            title.setTypeface(font(c, st.labelFont, 500));
            title.setTextSize(19);
            title.setTextAlign(Paint.Align.CENTER);
            // the app names sit on the theme's picture (Tekillik's bright plasma, Moai's sky): a dark halo keeps them
            // readable on any part of it (kontrast.py measured 1.6–3.4:1 without it)
            title.setShadowLayer(12, 0, 1, 0xFA000000);   // Moai's brightest sky still read 3.5:1 at 9 px
            // the whole name under the card ("Tüm uygulamalar"): smaller type for a long one (down to 15), "…" only past that
            String name = label == null ? "" : label;
            float w = title.measureText(name);
            if (w > W + 24) title.setTextSize(Math.max(15f, 19f * (W + 24) / w));
            shown = TextUtils.ellipsize(name, title, W + 24, TextUtils.TruncateAt.END).toString();

            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(220);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            c.translate(0, -4f * t);
            int acc = st.accent.getAsInt();
            fill.setColor(Ui.lerpColor(st.cardFillIdle, st.cardFillFocus, t));
            c.drawRoundRect(rf, st.cardRadius, st.cardRadius, fill);

            if (st.glassSheen) {
                detail.setColor(alpha(0xFFFFFFFF, .10f + .16f * t));
                detail.setStrokeWidth(1.4f);
                c.drawLine(rf.left + st.cardRadius * .7f, rf.top + 1.5f,
                        rf.right - st.cardRadius * .7f, rf.top + 1.5f, detail);
            }

            ring.setColor(Ui.lerpColor(st.cardRingIdle, acc, t));
            c.drawRoundRect(rf, st.cardRadius, st.cardRadius, ring);

            if (st.reticle && t > 0.05f) {
                detail.setColor(alpha(acc, .85f * t));
                detail.setStrokeWidth(2.2f);
                float tick = 10f;
                c.drawLine(rf.left - 3, rf.top + tick, rf.left - 3, rf.top - 3, detail);
                c.drawLine(rf.left - 3, rf.top - 3, rf.left + tick, rf.top - 3, detail);
                c.drawLine(rf.right + 3, rf.bottom - tick, rf.right + 3, rf.bottom + 3, detail);
                c.drawLine(rf.right + 3, rf.bottom + 3, rf.right - tick, rf.bottom + 3, detail);
            }

            float cx = W / 2f, cy = 4 + BOX / 2f;
            if (appBmp != null) {
                bmpPaint.setAlpha(Math.round(255 * (.80f + .20f * t)));
                c.drawBitmap(appBmp, null, iconDst, bmpPaint);
            } else {
                stroke.setColor(Ui.lerpColor(alpha(st.ink, .76f), 0xFFFFFFFF, t));
                glyph.draw(c, cx, cy, ICON, stroke);
            }
            title.setColor(Ui.lerpColor(alpha(st.ink, .94f), st.ink, t));   // grey on a bright picture was 1.6–3.4:1; the card's ring marks focus
            c.drawText(shown, cx, 148, title);
            c.drawText(shown, cx, 148, title);   // twice: the halo doubles where one pass read 3.7:1 on Moai's sunset glow (kontrast.py)
            c.restore();
        }
    }

    // ================================================================== DockKey
    static final class DockKey extends View {
        static final float W = 104, H = 76;
        private final Style st;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF(2, 2, W - 2, H - 2);
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Heykel.Icon fallback;
        private final String txt;
        private float t;
        private ValueAnimator anim;

        DockKey(Context c, Style st, String id, int iconRes, String name) {
            super(c);
            this.st = st;
            this.txt = name;
            setFocusable(true);
            setClickable(true);
            setContentDescription(name);
            Ufuk.Glyph g = Lazer.glyph(id);
            glyph.set(g);
            fallback = g == null ? new Heykel.Icon(c, iconRes, st.ink) : null;
            if (fallback != null) fallback.layout(0, 0, 26, 26);

            fill.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(2f);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setStrokeWidth(2.1f);
            label.setTypeface(font(c, st.labelFont, 500));
            label.setTextSize(14);
            label.setTextAlign(Paint.Align.CENTER);
            label.setShadowLayer(6, 0, 1, 0xE0000000);   // dock labels on the picture, as the app names

            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(200);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / W, getHeight() / H);
            fill.setColor(Ui.lerpColor(st.dockFillIdle, st.dockFillFocus, t));
            c.drawRoundRect(rf, st.dockRadius, st.dockRadius, fill);
            ring.setColor(Ui.lerpColor(st.dockRingIdle, st.accent.getAsInt(), t));
            c.drawRoundRect(rf, st.dockRadius, st.dockRadius, ring);

            if (fallback == null) {
                stroke.setColor(Ui.lerpColor(alpha(st.muted, .85f), st.ink, t));
                glyph.draw(c, W / 2f, 27, 26, stroke);
            } else {
                c.save();
                c.translate(W / 2f - 13, 14);
                fallback.draw(c);
                c.restore();
            }
            label.setColor(Ui.lerpColor(alpha(st.muted, .86f), st.ink, t));   // ≥4.5:1 resting (kontrast.py)
            c.drawText(txt, W / 2f, 61, label);
            c.restore();
        }
    }

    // ================================================================== MenuKey
    static final class MenuKey extends View {
        static final float W = 56, H = 56;
        private final Style st;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF(2, 2, W - 2, H - 2);
        private float t;

        MenuKey(Context c, Style st) {
            super(c);
            this.st = st;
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
            fill.setColor(Ui.lerpColor(st.dockFillIdle, st.dockFillFocus, t));
            c.drawRoundRect(rf, st.dockRadius, st.dockRadius, fill);
            ring.setColor(Ui.lerpColor(st.dockRingIdle, st.accent.getAsInt(), t));
            c.drawRoundRect(rf, st.dockRadius, st.dockRadius, ring);
            bar.setColor(Ui.lerpColor(alpha(st.ink, .76f), 0xFFFFFFFF, t));
            c.drawLine(17, 19, 39, 19, bar);
            c.drawLine(21, 28, 35, 28, bar);
            c.drawLine(17, 37, 39, 37, bar);
            c.restore();
        }
    }

    // ================================================================== Weather
    static final class Weather extends LinearLayout {
        private final TextView temp, desc;
        private final TextView[] day = new TextView[3], val = new TextView[3];

        Weather(Context c, Style st) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            temp = Ui.text(c, font(c, st.weatherFont, 300), 62, st.ink);
            temp.setText("--°");
            addView(temp);

            LinearLayout right = new LinearLayout(c);
            right.setOrientation(VERTICAL);
            LayoutParams rl = new LayoutParams(-2, -2);
            rl.leftMargin = Ui.px(22);
            desc = Ui.text(c, font(c, st.labelFont, 400), 20, st.muted);
            right.addView(desc);

            LinearLayout row = new LinearLayout(c);
            LayoutParams fpl = new LayoutParams(-2, -2);
            fpl.topMargin = Ui.px(8);
            for (int i = 0; i < 3; i++) {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(HORIZONTAL);
                // 14 px on the picture: half way to the ink and a dark halo (muted grey read 2.7–2.8:1 on Fragman's rock)
                day[i] = Ui.text(c, font(c, st.dateFont, 400), 14, Ui.lerpColor(st.muted, st.ink, .45f));
                day[i].setShadowLayer(6, 0, 1, 0xE0000000);
                day[i].setText("--");
                col.addView(day[i], new LayoutParams(-2, -2));   // its own width: a vertical column would give it the width of "16°" and cut "Tomorrow"
                val[i] = Ui.text(c, font(c, st.labelFont, 500), 16, st.ink);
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
