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
 * Tekillik ("tekillik"): black hole event horizon pulling a curved 3D sheet of physics equations
 * into the singularity, with a pulsing molten accretion halo, inward-spiraling gravitational
 * infall sparks, deep-space starfield, and a relativistic light wave sweeping the formula wall.
 */
final class Tekillik {
    private Tekillik() { }

    static final float FIG_X = 1154f, FIG_W = 766f;
    static final float BH_X = 1407f, BH_Y = 496f;

    static final int[][] VARIANTS = {
            // {bgTop, bgBot, accretionHot, accretionCool, starTint}
            {0xFF04060B, 0xFF090B12, 0xFFFF8C3B, 0xFF6EC6FF, 0xFFE6EEFF}, // 0: Gargantua
            {0xFF040812, 0xFF0B0E20, 0xFF3CE8FF, 0xFF9D7BFF, 0xFFDCF6FF}, // 1: Kuantum
            {0xFF0B0508, 0xFF14090D, 0xFFFF3D5A, 0xFFFFBF5E, 0xFFFFE8EC}, // 2: Kızıl Kayma
    };

    static final String[] VARIANT_TAG = {"DEV KARADELİK", "KUANTUM", "KIZIL KAYMA"};
    static final String[] VARIANT_TAG_EN = {"GIANT", "QUANTUM", "REDSHIFT"};
    static String tag(int i) { return L.t(VARIANT_TAG[i], VARIANT_TAG_EN[i]); }

    static ArtHud.Style style(ArtHud.LiveScene sc) {
        return new ArtHud.Style(
                0xFFF3F5FA, 0xFF9CA6BC,
                0xC40A0D15, 0xEE171D2E, 0x2AF3F5FA,
                0xAC080B12, 0xEC161C2C, 0x24F3F5FA,
                16f, 12f, false, true,
                "spacegrotesk", 300, 168, -.02f,
                "jetbrainsmono", .20f, 254,
                "spacegrotesk", 314, "spacegrotesk",
                sc::accent);
    }

    static final class Scene extends View implements ArtHud.LiveScene {
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint addPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint hudPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();
        private final RectF ringRf = new RectF();

        // 48 deep-space stars on the left & outer cosmos
        private final float[][] stars = new float[48][4]; // x, y, size, phase
        // 28 gravitational infall particles spiraling inward into the singularity
        private final float[][] infall = new float[28][5]; // angle0, radiusMax, phase, speed, size

        private Bitmap backdrop, figure, hotGlow, coolGlow, sweepGlow;
        private int variant = -1;
        private boolean active, focused = true, visible = true;
        private BooleanSupplier playing = () -> false;
        private final double startMs = SystemClock.uptimeMillis();
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            addPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            dotPaint.setStyle(Paint.Style.FILL);
            ringPaint.setStyle(Paint.Style.STROKE);
            hudPaint.setTypeface(ArtHud.font(c, "jetbrainsmono", 400));
            hudPaint.setTextSize(13);
            hudPaint.setLetterSpacing(.22f);
            try (InputStream in = c.getAssets().open("themes/tekillik/panorama.png")) {
                figure = BitmapFactory.decodeStream(in);
            } catch (Exception ignored) { }

            for (int i = 0; i < stars.length; i++) {
                stars[i][0] = 28f + ((i * 179 + 43) % 1260);
                stars[i][1] = 28f + ((i * 113 + 71) % 1020);
                stars[i][2] = 0.8f + (i % 4 == 0 ? 1.4f : (i % 3) * 0.4f);
                stars[i][3] = i * 0.82f;
            }
            for (int i = 0; i < infall.length; i++) {
                infall[i][0] = (float) (i * 2.39996); // golden-angle distribution
                infall[i][1] = 170f + (i % 6) * 44f;
                infall[i][2] = ((i * 37 + 13) % 100) / 100f;
                infall[i][3] = 0.085f + (i % 5) * 0.018f;
                infall[i][4] = 1.5f + (i % 3) * 0.85f;
            }
            setVariant(0);
        }

        @Override public View view() { return this; }
        @Override public int variantCount() { return VARIANTS.length; }
        @Override public int accent() { return VARIANTS[Math.max(0, variant)][2]; }
        @Override public void setPlaying(BooleanSupplier p) { playing = p != null ? p : () -> false; }

        @Override public void setVariant(int v) {
            int nv = Math.max(0, Math.min(VARIANTS.length - 1, v));
            if (nv == variant) return;
            variant = nv;
            bakeBackdrop();
            int[] pal = VARIANTS[variant];
            hotGlow = ArtHud.makeRadial(256, pal[2], 0xFFFFF0D4);
            coolGlow = ArtHud.makeRadial(256, pal[3], 0xFFE8F7FF);
            sweepGlow = ArtHud.makeRadial(256, pal[3], pal[2]);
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
            bg.setShader(new LinearGradient(0, 0, 1920, 1080, pal[0], pal[1], Shader.TileMode.CLAMP));
            k.drawRect(0, 0, 1920, 1080, bg);

            // Ambient gravitational lensing glow bleeding softly into space around the singularity
            Paint halo = new Paint();
            halo.setShader(new RadialGradient(BH_X, BH_Y, 560,
                    new int[]{ArtHud.alpha(pal[2], .18f), ArtHud.alpha(pal[3], .07f), 0},
                    new float[]{0f, .45f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(BH_X, BH_Y, 560, halo);

            // Subtle scientific coordinate rail on left edge
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
            g.setColor(ArtHud.alpha(pal[2], .42f));
            g.setStrokeWidth(2f);
            k.drawLine(46, 70, 46, 520, g);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / ArtHud.W, getHeight() / ArtHud.H);
            if (backdrop != null) c.drawBitmap(backdrop, 0, 0, bmpPaint);

            double now = SystemClock.uptimeMillis();
            double elapsed = now - startMs;
            boolean play = playing.getAsBoolean();
            float p = ArtHud.pulse(now, play, 0.0016f);
            int[] pal = VARIANTS[variant];

            // 1. Deep-space twinkling starfield on the left half
            for (int i = 0; i < stars.length; i++) {
                float tw = 0.5f + 0.5f * (float) Math.sin(elapsed * 0.0015 + stars[i][3]);
                dotPaint.setColor(ArtHud.alpha(pal[4], 0.16f + 0.58f * tw * tw));
                c.drawCircle(stars[i][0], stars[i][1], stars[i][2], dotPaint);
            }

            // 2. Hero event horizon + curved physics equations artwork
            if (figure != null) {
                // Full-bleed artwork, retaining a trace of the animated scene palette underneath.
                dst.set(0, 0, 1920, 1080);
                bmpPaint.setAlpha(238);
                c.drawBitmap(figure, null, dst, bmpPaint);
                bmpPaint.setAlpha(255);
                c.drawColor(0x1C040810);
            }

            // 3. Pulsing molten accretion disk & ice-blue lensing aura around the event horizon
            if (hotGlow != null) {
                float r = 188 + p * 54;
                addPaint.setAlpha(Math.round(255 * (.24f + .32f * p)));
                dst.set(BH_X - r, BH_Y - r * 0.92f, BH_X + r, BH_Y + r * 0.92f);
                c.drawBitmap(hotGlow, null, dst, addPaint);
            }
            if (coolGlow != null) {
                float r2 = 240 + p * 46;
                addPaint.setAlpha(Math.round(255 * (.14f + .18f * p)));
                dst.set(BH_X + 36 - r2, BH_Y - 18 - r2, BH_X + 36 + r2, BH_Y - 18 + r2);
                c.drawBitmap(coolGlow, null, dst, addPaint);
            }

            // 4. Thin orbiting relativistic photon ring
            float rot = (float) ((elapsed * 0.035 * (play ? 1.6f : 1f)) % 360.0);
            c.save();
            c.rotate(-24f, BH_X, BH_Y);
            ringPaint.setStrokeWidth(2.2f);
            ringPaint.setColor(ArtHud.alpha(pal[2], .22f + .34f * p));
            ringRf.set(BH_X - 96, BH_Y - 72, BH_X + 96, BH_Y + 72);
            c.drawArc(ringRf, rot, 130f, false, ringPaint);
            ringPaint.setColor(ArtHud.alpha(pal[3], .18f + .26f * p));
            c.drawArc(ringRf, rot + 180f, 110f, false, ringPaint);
            c.restore();

            // 5. Inward-spiraling gravitational infall sparks pulled toward the black hole
            float speedMul = play ? 1.55f : 1f;
            for (int i = 0; i < infall.length; i++) {
                float prog = (float) ((infall[i][2] + elapsed * 0.00018 * infall[i][3] * speedMul) % 1.0);
                float rad = infall[i][1] * (1f - prog * 0.72f);
                float ang = infall[i][0] + prog * 3.8f;
                float px = BH_X + (float) Math.cos(ang) * rad * 1.15f;
                float py = BH_Y + (float) Math.sin(ang) * rad * 0.85f;
                float a = (float) Math.sin(prog * Math.PI) * (.32f + .52f * p);
                dotPaint.setColor(ArtHud.alpha(i % 3 == 0 ? pal[3] : pal[2], a));
                c.drawCircle(px, py, infall[i][4] * (1.1f - prog * 0.4f), dotPaint);
            }

            // 6. Soft luminescence wave gliding vertically along the curved physics equations sheet
            if (sweepGlow != null) {
                float sy = (float) ((elapsed * 0.095) % 1280.0) - 100f;
                addPaint.setAlpha(Math.round(255 * (.14f + .12f * p)));
                dst.set(1520, sy - 160, 1940, sy + 160);
                c.drawBitmap(sweepGlow, null, dst, addPaint);
            }

            // 7. Scientific HUD telemetry header
            hudPaint.setColor(ArtHud.alpha(pal[2], .62f + .28f * p));
            c.drawText(L.t("TEKİLLİK", "SINGULARITY") + " // " + tag(variant) + " · Rs = 2GM/c²", 96, 52, hudPaint);

            c.restore();
            if (running()) postOnAnimationDelayed(frame, 33);
        }
    }
}
