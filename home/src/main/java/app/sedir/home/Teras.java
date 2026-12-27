package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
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
 * Teras ("teras"): snowy twilight rooftop overlooking a misty winter city, with falling snow
 * across two depth planes, a flickering warm amber streetlamp & light cone, a blinking antenna
 * aviation beacon, and twinkling distant city windows. Runs <= 30fps on Canvas.
 */
final class Teras {
    private Teras() { }

    static final float FIG_X = 1079f, FIG_W = 841f;
    static final float LAMP_X = 1569f, LAMP_Y = 592f;
    static final float ANTENNA_X = 1806f, ANTENNA_Y = 236f;

    static final int[][] VARIANTS = {
            // {skyTop, skyHorizon, cityMid, cityBot, accent, lampColor}
            {0xFF474E8A, 0xFF8C538D, 0xFF232C54, 0xFF151E37, 0xFFF06A9E, 0xFFFFB266}, // 0: Alacakaranlık
            {0xFF172246, 0xFF283A6E, 0xFF121C38, 0xFF0A1022, 0xFF6EA8FF, 0xFFFFA54D}, // 1: Gece Karı
            {0xFF543C6E, 0xFFB06285, 0xFF2B2446, 0xFF18162E, 0xFFFF82A3, 0xFFFFCC7A}, // 2: Şafak
    };

    static final String[] VARIANT_TAG = {"ALACAKARANLIK", "GECE KARI", "ŞAFAK"};
    static final String[] VARIANT_TAG_EN = {"DUSK", "NIGHT SNOW", "DAWN"};
    static String tag(int i) { return L.t(VARIANT_TAG[i], VARIANT_TAG_EN[i]); }

    static ArtHud.Style style(ArtHud.LiveScene sc) {
        return new ArtHud.Style(
                0xFFFAF3F7, 0xFFC4B9DB,
                0xB4192140, 0xE828325C, 0x30FAF3F7,
                0xA4151C36, 0xE6263058, 0x28FAF3F7,
                20f, 14f, false, true,
                "outfit", 300, 164, -.02f,
                "manrope", .16f, 248,
                "outfit", 308, "manrope",
                sc::accent);
    }

    static final class Scene extends View implements ArtHud.LiveScene {
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint addPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint snowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint conePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint hudPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();
        private final Path lampCone = new Path();

        // 56 snowflakes: xSeed, yPhase, speed, radius, swayAmp
        private final float[][] snow = new float[56][5];
        // 18 twinkling distant city window lights on the misty left skyline
        private final float[][] windows = new float[18][4]; // x, y, phase, warmFlag

        private Bitmap backdrop, figure, lampGlow, beaconGlow;
        private int variant = -1;
        private boolean active, focused = true, visible = true;
        private BooleanSupplier playing = () -> false;
        private final double startMs = SystemClock.uptimeMillis();
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            addPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            snowPaint.setStyle(Paint.Style.FILL);
            conePaint.setStyle(Paint.Style.FILL);
            hudPaint.setTypeface(ArtHud.font(c, "manrope", 500));
            hudPaint.setTextSize(14);
            hudPaint.setLetterSpacing(.20f);
            try (InputStream in = c.getAssets().open("themes/teras/panorama.webp")) {
                figure = BitmapFactory.decodeStream(in);
            } catch (Exception ignored) { }

            // Pre-build soft downward lamp light cone
            lampCone.moveTo(LAMP_X - 18, LAMP_Y + 6);
            lampCone.lineTo(LAMP_X + 18, LAMP_Y + 6);
            lampCone.lineTo(LAMP_X + 108, LAMP_Y + 215);
            lampCone.lineTo(LAMP_X - 102, LAMP_Y + 215);
            lampCone.close();

            for (int i = 0; i < snow.length; i++) {
                boolean near = i < 16;
                snow[i][0] = ((i * 137 + 41) % 1920);
                snow[i][1] = ((i * 53 + 17) % 100) / 100f;
                snow[i][2] = near ? (0.09f + (i % 5) * 0.015f) : (0.042f + (i % 6) * 0.008f);
                snow[i][3] = near ? (3.2f + (i % 3) * 1.4f) : (1.5f + (i % 3) * 0.6f);
                snow[i][4] = near ? 36f : 18f;
            }
            for (int i = 0; i < windows.length; i++) {
                windows[i][0] = 68f + ((i * 113 + 29) % 1040);
                windows[i][1] = 365f + ((i * 71 + 13) % 440);
                windows[i][2] = i * 0.9f;
                windows[i][3] = (i % 3 == 0) ? 1f : 0f;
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
            lampGlow = ArtHud.makeRadial(192, pal[5], 0xFFFFF0CE);
            beaconGlow = ArtHud.makeRadial(64, 0xFFFF3855, 0xFFFFC4CC);
            conePaint.setShader(new LinearGradient(LAMP_X, LAMP_Y, LAMP_X, LAMP_Y + 215,
                    ArtHud.alpha(pal[5], .26f), 0, Shader.TileMode.CLAMP));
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

            // Seamless vertical twilight sky matching Teras left-edge color profile
            Paint bg = new Paint();
            bg.setShader(new LinearGradient(0, 0, 0, 1080,
                    new int[]{pal[0], pal[1], pal[2], pal[3]},
                    new float[]{0f, .24f, .54f, 1f}, Shader.TileMode.CLAMP));
            k.drawRect(0, 0, 1920, 1080, bg);

            // Soft magenta twilight sunset glow blooming from the horizon band
            Paint glow = new Paint();
            glow.setShader(new RadialGradient(1180, 235, 920,
                    new int[]{ArtHud.alpha(pal[4], .30f), ArtHud.alpha(pal[4], .08f), 0},
                    new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(1180, 235, 920, glow);

            // Soft atmospheric twilight mist gradient on the left (seamless transition into the painterly city)
            Paint mist = new Paint();
            mist.setShader(new RadialGradient(740, 620, 820,
                    new int[]{ArtHud.alpha(pal[2], .34f), ArtHud.alpha(pal[3], .18f), 0},
                    new float[]{0f, .55f, 1f}, Shader.TileMode.CLAMP));
            k.drawCircle(740, 620, 820, mist);

            // Soft vignette on the left UI side for high text contrast
            Paint vig = new Paint();
            vig.setShader(new LinearGradient(0, 0, 980, 0,
                    ArtHud.alpha(0xFF0A0E1F, .46f), 0, Shader.TileMode.CLAMP));
            k.drawRect(0, 0, 980, 1080, vig);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / ArtHud.W, getHeight() / ArtHud.H);
            boolean deep = running();   // focus parallax: the picture and what is pinned to it shift together
            depth.step(deep);
            depth.far(c, deep);
            if (backdrop != null) c.drawBitmap(backdrop, 0, 0, bmpPaint);

            double now = SystemClock.uptimeMillis();
            double elapsed = now - startMs;
            boolean play = playing.getAsBoolean();
            float p = ArtHud.pulse(now, play, 0.0013f);
            int[] pal = VARIANTS[variant];

            // 1. Twinkling distant city window lights on the left skyline
            for (int i = 0; i < windows.length; i++) {
                float tw = 0.5f + 0.5f * (float) Math.sin(elapsed * 0.0014 + windows[i][2]);
                snowPaint.setColor(ArtHud.alpha(windows[i][3] > 0.5f ? pal[5] : 0xFFDCE6FF, 0.14f + 0.28f * tw));
                c.drawRect(windows[i][0], windows[i][1], windows[i][0] + 5f, windows[i][1] + 3f, snowPaint);
            }

            // 2. Hero artwork
            if (figure != null) {
                // Full-bleed artwork, retaining a trace of the animated scene palette underneath.
                dst.set(0, 0, 1920, 1080);
                bmpPaint.setAlpha(238);
                c.drawBitmap(figure, null, dst, bmpPaint);
                bmpPaint.setAlpha(255);
                c.drawColor(0x62040810);
            }

            // 3. Flickering warm rooftop streetlamp halo + soft downward light cone
            float flicker = 0.86f + 0.14f * (float) Math.sin(elapsed * 0.0038) * (float) Math.cos(elapsed * 0.0019);
            float lampStrength = flicker * (play ? (0.85f + 0.35f * p) : 1f);
            conePaint.setAlpha(Math.round(255 * Math.min(1f, 0.72f * lampStrength)));
            c.drawPath(lampCone, conePaint);
            if (lampGlow != null) {
                float r = 104 + 18 * p;
                addPaint.setAlpha(Math.round(255 * Math.min(1f, (.42f + .26f * p) * flicker)));
                dst.set(LAMP_X - r, LAMP_Y - r, LAMP_X + r, LAMP_Y + r);
                c.drawBitmap(lampGlow, null, dst, addPaint);
            }

            // 4. Blinking red aviation beacon at the tall rooftop antenna tip
            float beacon = (float) Math.pow(0.5 + 0.5 * Math.sin(elapsed * 0.0034), 4.0);
            if (beaconGlow != null && beacon > 0.05f) {
                float br = 22 + 12 * beacon;
                addPaint.setAlpha(Math.round(255 * (.20f + .75f * beacon)));
                dst.set(ANTENNA_X - br, ANTENNA_Y - br, ANTENNA_X + br, ANTENNA_Y + br);
                c.drawBitmap(beaconGlow, null, dst, addPaint);
            }

            depth.near(c, deep);   // in front of the picture: shifts more
            // 5. Two-depth falling winter snow across the entire 1920x1080 scene
            float speedMul = play ? 1.35f : 1f;
            for (int i = 0; i < snow.length; i++) {
                float prog = (float) ((snow[i][1] + elapsed * 0.00012 * snow[i][2] * speedMul) % 1.0);
                float driftX = (float) Math.sin(prog * 6.283 + i) * snow[i][4] - prog * 140f;
                float sx = (snow[i][0] + driftX + 1920f) % 1920f;
                float sy = prog * 1100f - 10f;
                float edgeFade = Math.min(1f, Math.min(prog * 8f, (1f - prog) * 8f));
                float alpha = (i < 16 ? 0.42f : 0.64f) * edgeFade;
                snowPaint.setColor(ArtHud.alpha(0xFFF6F2FF, alpha));
                c.drawCircle(sx, sy, snow[i][3], snowPaint);
            }

            c.restore();   // end of the front layer
            c.restore();   // end of the far layer: the label stays put
            // 6. Subtle editorial label
            hudPaint.setColor(ArtHud.alpha(pal[4], .94f + .06f * p));   // the pulse dipped to 3.8:1, then 4.46 at .86 (kontrast.py)
            hudPaint.setShadowLayer(8, 0, 1, 0xF0000000);   // on the picture: a dark halo, as the app names (kontrast.py)
            c.drawText(L.t("TERAS", "TERRACE") + " // " + tag(variant), 96, 52, hudPaint);

            c.restore();
            removeCallbacks(frame);   // one frame loop only, however often something else redraws the scene
            if (running()) postOnAnimationDelayed(frame, Motion.frameMs(33));
        }
    }
}
