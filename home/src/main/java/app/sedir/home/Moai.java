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
 * Moai ("moai"): Easter Island monolith gazing left under a starry Milky Way sky and rose-peach
 * twilight horizon, with a 76-star twinkling field, periodic shooting stars, and breathing galactic
 * luminescence. Runs <= 30fps on Canvas.
 */
final class Moai {
    private Moai() { }

    static final float FIG_X = 1209f, FIG_W = 711f;

    static final int[][] VARIANTS = {
            // {skyTop, skyMid, horizonGlow, horizonBot, accent, starTint}
            {0xFF070B1E, 0xFF17274E, 0xFFBC7B8C, 0xFF493246, 0xFFE89892, 0xFFE6EEFF}, // 0: Samanyolu
            {0xFF050E1C, 0xFF0F2D42, 0xFF39A89B, 0xFF13313B, 0xFF5CE6CC, 0xFFD9FFF8}, // 1: Kutup
            {0xFF0B0915, 0xFF1E1B33, 0xFFC78452, 0xFF3A2324, 0xFFF2B366, 0xFFFFEED9}, // 2: Tutulma
    };

    static final String[] VARIANT_TAG = {"SAMANYOLU", "KUTUP", "TUTULMA"};
    static final String[] VARIANT_TAG_EN = {"MILKY WAY", "POLAR", "ECLIPSE"};
    static String tag(int i) { return L.t(VARIANT_TAG[i], VARIANT_TAG_EN[i]); }

    static ArtHud.Style style(ArtHud.LiveScene sc) {
        return new ArtHud.Style(
                0xFFF5F2EE, 0xFFB0B7CE,
                0xAC0F172E, 0xE61C294D, 0x2AF5F2EE,
                0x9E0D1428, 0xE41B2748, 0x24F5F2EE,
                14f, 12f, false, true,
                "cormorant", 400, 172, .01f,
                "manrope", .18f, 272,
                "manrope", 330, "manrope",
                sc::accent);
    }

    static final class Scene extends View implements ArtHud.LiveScene {
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint addPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint meteorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint hudPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();

        // 76 twinkling stars seamlessly extending the Milky Way across the left & upper sky
        private final float[][] stars = new float[76][5]; // x, y, size, phase, speed

        private Bitmap backdrop, figure, nebulaGlow, horizonGlow;
        private int variant = -1;
        private boolean active, focused = true, visible = true;
        private BooleanSupplier playing = () -> false;
        private final double startMs = SystemClock.uptimeMillis();
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            addPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            starPaint.setStyle(Paint.Style.FILL);
            meteorPaint.setStyle(Paint.Style.STROKE);
            meteorPaint.setStrokeCap(Paint.Cap.ROUND);
            hudPaint.setTypeface(ArtHud.font(c, "manrope", 500));
            hudPaint.setTextSize(14);
            hudPaint.setLetterSpacing(.24f);
            try (InputStream in = c.getAssets().open("themes/moai/panorama.webp")) {
                figure = BitmapFactory.decodeStream(in);
            } catch (Exception ignored) { }

            for (int i = 0; i < stars.length; i++) {
                float h1 = ((i * 193 + 37) % 1000) / 1000f;
                float h2 = ((i * 97 + 61) % 1000) / 1000f;
                // Concentrate more stars in upper 76% of sky (above the rose horizon band)
                stars[i][0] = 24f + h1 * 1840f;
                stars[i][1] = 18f + (h2 * h2 * 0.35f + h2 * 0.65f) * 780f;
                stars[i][2] = 0.9f + (i % 4 == 0 ? 1.5f : (i % 3) * 0.45f);
                stars[i][3] = i * 0.73f;
                stars[i][4] = 0.0012f + (i % 5) * 0.00055f;
            }
            setVariant(0);
        }

        @Override public View view() { return this; }
        private final ArtHud.Depth depth = new ArtHud.Depth();
        @Override public void look(float x, float y) { depth.look(x, y); }   // the running frame loop picks it up
        @Override public int variantCount() { return VARIANTS.length; }
        @Override public int accent() { return VARIANTS[Math.max(0, variant)][4]; }
        @Override public void setPlaying(BooleanSupplier p) { playing = p != null ? p : () -> false; }

        @Override public void setVariant(int v) {
            int nv = Math.max(0, Math.min(VARIANTS.length - 1, v));
            if (nv == variant) return;
            variant = nv;
            bakeBackdrop();
            int[] pal = VARIANTS[variant];
            nebulaGlow = ArtHud.makeRadial(256, pal[5], 0xFFFFFFFF);
            horizonGlow = ArtHud.makeRadial(256, pal[2], pal[4]);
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

            // Seamless cosmic gradient aligned with Moai photo's vertical profile (night -> twilight rose horizon)
            Paint bg = new Paint();
            bg.setShader(new LinearGradient(0, 0, 0, 1080,
                    new int[]{pal[0], pal[1], ArtHud.alpha(pal[2], .78f) | 0xFF000000, pal[3]},
                    new float[]{0f, .54f, .86f, 1f}, Shader.TileMode.CLAMP));
            k.drawRect(0, 0, 1920, 1080, bg);

            // Soft rose/aurora horizon mist across the lower edge
            Paint mist = new Paint();
            mist.setShader(new RadialGradient(1120, 920, 980,
                    new int[]{ArtHud.alpha(pal[2], .42f), ArtHud.alpha(pal[2], .14f), 0},
                    new float[]{0f, .46f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(1120, 920, 980, mist);

            // Subtle diagonal Milky Way dust lane extending upward-left from the Moai
            Paint mw = new Paint();
            mw.setShader(new RadialGradient(1420, 290, 680,
                    new int[]{ArtHud.alpha(pal[5], .16f), ArtHud.alpha(pal[1], .08f), 0},
                    new float[]{0f, .52f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(1420, 290, 680, mw);

            // Gentle readability darken on the far-left UI zone
            Paint vig = new Paint();
            vig.setShader(new LinearGradient(0, 0, 980, 0,
                    ArtHud.alpha(0xFF050816, .48f), 0, Shader.TileMode.CLAMP));
            k.drawRect(0, 0, 980, 1080, vig);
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
                c.drawColor(0x24040810);
            }

            double now = SystemClock.uptimeMillis();
            double elapsed = now - startMs;
            boolean play = playing.getAsBoolean();
            float p = ArtHud.pulse(now, play, 0.0010f);
            int[] pal = VARIANTS[variant];

            // 1. Breathing Milky Way luminescence behind the Moai's crown
            if (nebulaGlow != null) {
                float rx = 260 + p * 60, ry = 360 + p * 75;
                addPaint.setAlpha(Math.round(255 * (.10f + .16f * p)));
                dst.set(1020 - rx, 310 - ry, 1020 + rx, 310 + ry);
                c.drawBitmap(nebulaGlow, null, dst, addPaint);
            }
            // 2. Soft horizon twilight breath along lower left/center
            if (horizonGlow != null) {
                float r = 420 + p * 70;
                addPaint.setAlpha(Math.round(255 * (.12f + .14f * p)));
                dst.set(170 - r, 843 - r * 0.45f, 170 + r, 843 + r * 0.45f);
                c.drawBitmap(horizonGlow, null, dst, addPaint);
            }

            // 3. 76 twinkling stars
            for (int i = 0; i < stars.length; i++) {
                float tw = 0.5f + 0.5f * (float) Math.sin(elapsed * stars[i][4] * (play ? 1.5f : 1f) + stars[i][3]);
                float a = 0.20f + 0.72f * tw * tw;
                starPaint.setColor(ArtHud.alpha(i % 7 == 0 ? pal[4] : pal[5], a));
                c.drawCircle(stars[i][0], stars[i][1], stars[i][2] * (0.75f + 0.35f * tw), starPaint);
            }

            // 4. Periodic shooting star streaking across upper sky every ~5.8 seconds
            double cycle = (elapsed % 5800.0) / 5800.0;
            if (cycle < 0.14) {
                float mp = (float) (cycle / 0.14);
                int idx = (int) (elapsed / 5800.0) % 3;
                float sx0 = idx == 0 ? 1180f : (idx == 1 ? 880f : 1460f);
                float sy0 = idx == 0 ? 95f : (idx == 1 ? 140f : 72f);
                float dx = -340f, dy = 148f;
                float hx = sx0 + dx * mp, hy = sy0 + dy * mp;
                float tx = hx - dx * 0.22f, ty = hy - dy * 0.22f;
                float ma = (float) Math.sin(mp * Math.PI);
                meteorPaint.setStrokeWidth(2.2f);
                meteorPaint.setColor(ArtHud.alpha(0xFFFFFFFF, ma * 0.85f));
                c.drawLine(tx, ty, hx, hy, meteorPaint);
                starPaint.setColor(ArtHud.alpha(0xFFFFFFFF, ma));
                c.drawCircle(hx, hy, 2.8f, starPaint);
            }

            c.restore();   // end of the far layer: the label stays put
            // 5. Left HUD header tag
            hudPaint.setColor(ArtHud.alpha(pal[4], .86f + .14f * p));
            hudPaint.setShadowLayer(8, 0, 1, 0xD0000000);   // on the picture: a dark halo, as the app names (kontrast.py)
            c.drawText(L.t("MOAİ", "MOAI") + " // " + tag(variant), 96, 52, hudPaint);

            c.restore();
            removeCallbacks(frame);   // one frame loop only, however often something else redraws the scene
            if (running()) postOnAnimationDelayed(frame, Motion.frameMs(33));
        }
    }
}
