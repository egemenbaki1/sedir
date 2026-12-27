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
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.View;

import java.io.InputStream;
import java.util.function.BooleanSupplier;

/**
 * Fragman ("fragman"): fractured obsidian-basalt sculpture dissolving into micro-shards,
 * cyan & tungsten-amber telemetry traces, and floating digital dust. Runs <= 30fps on Canvas.
 */
final class Fragman {
    private Fragman() { }

    static final float FIG_X = 760f, FIG_W = 754f;

    static final int[][] VARIANTS = {
            // {bgTop, bgBot, accentA, accentB, dustColor}
            {0xFF1A2128, 0xFF0C1015, 0xFFF28D49, 0xFF5CD2E6, 0xFFD2DCE4}, // 0: Obsidyen
            {0xFF1E242E, 0xFF0D1118, 0xFF70DBFF, 0xFFD4ECFF, 0xFFBAC8D8}, // 1: Krom
            {0xFF21181A, 0xFF0E0A0C, 0xFFFF4D5E, 0xFFFFB25E, 0xFFE6C4C8}, // 2: Kor
    };

    static final String[] VARIANT_TAG = {"OBSİDYEN", "KROM", "KOR"};
    static final String[] VARIANT_TAG_EN = {"OBSIDIAN", "CHROME", "EMBER"};
    static String tag(int i) { return L.t(VARIANT_TAG[i], VARIANT_TAG_EN[i]); }

    static ArtHud.Style style(ArtHud.LiveScene sc) {
        return new ArtHud.Style(
                0xFFECEFF2, 0xFFA3ADB7,   // muted a step lighter: the date measured 4.4:1 on the lit rock
                0xC413181F, 0xF0202832, 0x2AECEFF2,
                0xAA11161C, 0xEC202832, 0x24ECEFF2,
                6f, 6f, true, false,
                "bigshoulders", 300, 192, .02f,
                "jetbrainsmono", .20f, 260,
                "spacegrotesk", 316, "spacegrotesk",
                sc::accent);
    }

    static final class Scene extends View implements ArtHud.LiveScene {
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint addPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint hudPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();

        // 36 floating basalt micro-shards drifting upward-left off head & shoulder
        private final float[][] shards = new float[36][5]; // originX, originY, phase, speed, size
        // 14 blinking circuit micro-nodes anchored inside the fractured torso
        private final float[][] nodes = {
                {1385, 295, 0.2f, 0}, {1462, 378, 1.4f, 1}, {1520, 420, 2.7f, 0},
                {1435, 515, 0.9f, 1}, {1488, 560, 3.1f, 0}, {1390, 610, 4.2f, 1},
                {1540, 648, 1.8f, 0}, {1448, 702, 5.0f, 1}, {1372, 745, 2.1f, 0},
                {1492, 795, 3.8f, 1}, {1620, 495, 0.5f, 1}, {1655, 620, 2.9f, 0},
                {1310, 560, 4.6f, 1}, {1260, 695, 1.1f, 0}
        };
        // 8 horizontal circuit trace lines gliding across the sculpture
        private final float[][] traces = new float[8][4]; // yBase, xStart, length, phase

        private Bitmap backdrop, figure, warmGlow, coolGlow;
        private int variant = -1;
        private boolean active, focused = true, visible = true;
        private BooleanSupplier playing = () -> false;
        private final double startMs = SystemClock.uptimeMillis();
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            addPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            linePaint.setStyle(Paint.Style.STROKE);
            fillPaint.setStyle(Paint.Style.FILL);
            hudPaint.setTypeface(ArtHud.font(c, "jetbrainsmono", 400));
            hudPaint.setTextSize(13);
            hudPaint.setLetterSpacing(.22f);
            try (InputStream in = c.getAssets().open("themes/fragman/panorama.webp")) {
                figure = BitmapFactory.decodeStream(in);
            } catch (Exception ignored) { }

            for (int i = 0; i < shards.length; i++) {
                float h1 = ((i * 67 + 19) % 100) / 100f;
                float h2 = ((i * 43 + 31) % 100) / 100f;
                shards[i][0] = FIG_X + 180f + h1 * 380f;
                shards[i][1] = 170f + h2 * 560f;
                shards[i][2] = ((i * 29 + 11) % 100) / 100f;
                shards[i][3] = 0.055f + (i % 7) * 0.012f;
                shards[i][4] = 1.6f + (i % 4) * 1.1f;
            }
            for (int i = 0; i < traces.length; i++) {
                traces[i][0] = 240f + i * 92f;
                traces[i][1] = FIG_X + 70f + ((i * 83) % 240);
                traces[i][2] = 150f + ((i * 59) % 220);
                traces[i][3] = i * 0.85f;
            }
            setVariant(0);
        }

        @Override public View view() { return this; }
        private final ArtHud.Depth depth = new ArtHud.Depth();
        @Override public void look(float x, float y) { depth.look(x, y); }   // the running frame loop picks it up
        @Override public int variantCount() { return VARIANTS.length; }
        @Override public int accent() { return VARIANTS[Math.max(0, variant)][2]; }
        @Override public void setPlaying(BooleanSupplier p) { playing = p != null ? p : () -> false; }

        @Override public void setVariant(int v) {
            int nv = Math.max(0, Math.min(VARIANTS.length - 1, v));
            if (nv == variant) return;
            variant = nv;
            bakeBackdrop();
            int[] pal = VARIANTS[variant];
            warmGlow = ArtHud.makeRadial(192, pal[2], 0xFFFFE6C8);
            coolGlow = ArtHud.makeRadial(192, pal[3], 0xFFE6FAFF);
            invalidate();
        }

        @Override public void setActive(boolean on) {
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

            // Subtle architectural blueprint grid & crosshairs
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
            g.setColor(0x0CECEFF2);
            g.setStrokeWidth(1f);
            for (int x = 96; x < 1920; x += 192) k.drawLine(x, 0, x, 1080, g);
            for (int y = 90; y < 1080; y += 180) k.drawLine(0, y, 1920, y, g);

            // Soft obsidian studio spotlight behind the figure
            Paint halo = new Paint();
            halo.setShader(new RadialGradient(FIG_X + 380, 420, 560,
                    new int[]{ArtHud.alpha(pal[3], .14f), ArtHud.alpha(pal[2], .05f), 0},
                    new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(FIG_X + 380, 420, 560, halo);

            // Left architectural telemetry rail & corner crop marks
            g.setColor(ArtHud.alpha(pal[2], .48f));
            g.setStrokeWidth(2f);
            k.drawLine(46, 68, 46, 480, g);
            g.setColor(ArtHud.alpha(pal[3], .32f));
            k.drawLine(46, 494, 46, 540, g);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / ArtHud.W, getHeight() / ArtHud.H);
            boolean deep = running();   // focus parallax: the picture and what is pinned to it shift together
            depth.step(deep);
            depth.far(c, deep);
            if (figure == null && backdrop != null) c.drawBitmap(backdrop, 0, 0, bmpPaint);
            if (figure != null) {
                // Full-bleed artwork, no colour layer under the photograph.
                dst.set(0, 0, 1920, 1080);
                bmpPaint.setAlpha(255);
                c.drawBitmap(figure, null, dst, bmpPaint);
                c.drawColor(0x49040810);
            }

            double now = SystemClock.uptimeMillis();
            double elapsed = now - startMs;
            boolean play = playing.getAsBoolean();
            float p = ArtHud.pulse(now, play, 0.0014f);
            int[] pal = VARIANTS[variant];

            // 1. Subtle dual-tone ambient glow inside the fractured core & shoulder
            if (coolGlow != null) {
                float r = 160 + p * 40;
                addPaint.setAlpha(Math.round(255 * (.14f + .18f * p)));
                dst.set(FIG_X + 360 - r, 520 - r, FIG_X + 360 + r, 520 + r);
                c.drawBitmap(coolGlow, null, dst, addPaint);
            }
            if (warmGlow != null) {
                float r = 120 + p * 34;
                addPaint.setAlpha(Math.round(255 * (.16f + .22f * p)));
                dst.set(FIG_X + 430 - r, 680 - r, FIG_X + 430 + r, 680 + r);
                c.drawBitmap(warmGlow, null, dst, addPaint);
            }

            // 2. Gliding horizontal micro-circuit trace streaks
            linePaint.setStrokeWidth(1.5f);
            for (int i = 0; i < traces.length; i++) {
                float wave = (float) Math.sin(elapsed * 0.0011 * (play ? 1.5f : 1f) + traces[i][3]);
                float a = Math.max(0f, wave) * (.22f + .34f * p);
                if (a < 0.03f) continue;
                float shift = (float) Math.cos(elapsed * 0.0005 + i) * 32f;
                float x0 = traces[i][1] + shift;
                float y0 = traces[i][0];
                linePaint.setColor(ArtHud.alpha(i % 2 == 0 ? pal[3] : pal[2], a));
                c.drawLine(x0, y0, x0 + traces[i][2], y0, linePaint);
                // Crisp terminal node square
                fillPaint.setColor(ArtHud.alpha(i % 2 == 0 ? pal[3] : pal[2], a * 1.4f));
                c.drawRect(x0 - 2.5f, y0 - 2.5f, x0 + 2.5f, y0 + 2.5f, fillPaint);
            }

            // 3. Blinking circuit telemetry micro-nodes
            for (int i = 0; i < nodes.length; i++) {
                float blink = 0.5f + 0.5f * (float) Math.sin(elapsed * 0.0024 * (play ? 1.4f : 1f) + nodes[i][2]);
                float a = 0.16f + 0.72f * blink * blink;
                int col = nodes[i][3] == 0 ? pal[2] : pal[3];
                fillPaint.setColor(ArtHud.alpha(col, a));
                float sz = 2.6f + blink * 1.8f;
                c.drawRect(nodes[i][0] - sz, nodes[i][1] - sz, nodes[i][0] + sz, nodes[i][1] + sz, fillPaint);
            }

            depth.near(c, deep);   // in front of the picture: shifts more
            // 4. Floating basalt shards & digital dust drifting upward-left
            for (int i = 0; i < shards.length; i++) {
                float prog = (float) ((shards[i][2] + elapsed * 0.00014 * shards[i][3] * (play ? 1.5f : 1f)) % 1.0);
                float sx = shards[i][0] - prog * 210f + (float) Math.sin(prog * 5.2 + i) * 14f;
                float sy = shards[i][1] - prog * 150f;
                float sa = (float) Math.sin(prog * Math.PI) * (.28f + .44f * p);
                int col = (i % 5 == 0) ? pal[2] : (i % 4 == 0 ? pal[3] : pal[4]);
                fillPaint.setColor(ArtHud.alpha(col, sa));
                float sz = shards[i][4];
                if (i % 3 == 0) {
                    c.drawRect(sx - sz, sy - sz * 0.5f, sx + sz, sy + sz * 0.5f, fillPaint);
                } else {
                    c.drawCircle(sx, sy, sz * 0.65f, fillPaint);
                }
            }

            c.restore();   // end of the front layer
            c.restore();   // end of the far layer: the label stays put
            // 5. Left HUD header tag
            hudPaint.setColor(ArtHud.alpha(pal[2], .84f + .16f * p));
            hudPaint.setShadowLayer(8, 0, 1, 0xD0000000);   // on the picture: a dark halo, as the app names (kontrast.py)
            c.drawText(L.t("FRAGMAN", "TRAILER") + " // " + tag(variant), 96, 52, hudPaint);

            c.restore();
            removeCallbacks(frame);   // one frame loop only, however often something else redraws the scene
            if (running()) postOnAnimationDelayed(frame, Motion.frameMs(33));
        }
    }
}
