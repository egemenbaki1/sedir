package app.sedir.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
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
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * Depo (the "depo" skeleton): a closed warehouse at 3 AM. Raw concrete/soot/steel wall with formwork ties,
 * a full-width riveted I-beam rail at y=372..406, five hanging spotlights, a 4/4 pulsing red caged lamp for music,
 * and a fusebox breaker panel at the bottom. Everything is measured on the 1920×1080 canvas.
 */
final class Depo {
    private Depo() { }

    static final int PAINT = 0xFFD6D1C6, MUTED = 0xFF8E8A82, APP_DIM = 0xFF77736C,
            STEEL_1 = 0xFF2A2D30, STEEL_2 = 0xFF34373A, STEEL_3 = 0xFF4A4E52,
            LIGHT = 0xFFF4EEE2, RED = 0xFFE0241B, ICON_DIM = 0xFF6E6A63,
            PAPER = 0xFF8D8980, PAPER_LIT = 0xFFEFEAE0, INK_DARK = 0xFF121212;

    static final int WALL_BETON = 0, WALL_KURUM = 1, WALL_CELIK = 2;

    private static final Map<String, Typeface> FONTS = new HashMap<>();

    static Typeface font(Context c, String name, int weight) {
        String key = name + "@" + weight;
        Typeface t = FONTS.get(key);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf")
                    .setFontVariationSettings("'wght' " + weight)
                    .build();
        } catch (Exception e) { t = null; }
        if (t == null) {
            try { t = Typeface.createFromAsset(c.getAssets(), "fonts/" + name + ".ttf"); }
            catch (Exception e) { t = Typeface.DEFAULT; }
        }
        FONTS.put(key, t);
        return t;
    }

    static TextView text(Context c, String font, int weight, float size, int color, float spacing) {
        TextView t = new TextView(c);
        t.setTypeface(font(c, font, weight));
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sized(size));
        t.setTextColor(color);
        t.setLetterSpacing(spacing);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        return t;
    }

    private static int alpha(int c, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0x00FFFFFF);
    }

    // ================================================================== the warehouse scene
    static final class Scene extends View {
        private static final int DUST_N = 34;
        private static final float RAIL_TOP = 372, RAIL_BOT = 406, FLOOR_Y = 764, LENS_Y = 442;

        private final Bitmap fogBmp;
        private Bitmap wallBmp;
        private int wallKind = -1;

        private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint pFog = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint pDust = new Paint();
        private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pGlow = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF rf = new RectF();
        private final Path conePath = new Path();
        private final Matrix fogMx = new Matrix();

        // Pre-built radial shaders (reused each frame with alpha only, zero per-frame allocation)
        private final Shader redGlowShader = new RadialGradient(960, 120, 320,
                new int[]{0x88E0241B, 0x33E0241B, 0x00E0241B}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP);
        private final Shader workGlowShader = new RadialGradient(960, 910, 440,
                new int[]{0x4DF4EEE2, 0x1AF4EEE2, 0x00F4EEE2}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
        private final Shader poolUnitShader = new RadialGradient(0, 0, 1,
                new int[]{0x42F4EEE2, 0x18F4EEE2, 0x00F4EEE2}, new float[]{0, .52f, 1}, Shader.TileMode.CLAMP);
        private final Shader wallReflectUnitShader = new RadialGradient(0, 0, 1,
                new int[]{0x22F4EEE2, 0x0BF4EEE2, 0x00F4EEE2}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
        private final Matrix shaderMx = new Matrix();

        // Dust specks in normalized cone coordinates: u (0..1 down), v (-1..1 across), speed, size
        private final float[] dustU = new float[DUST_N], dustV = new float[DUST_N],
                dustSpd = new float[DUST_N], dustSz = new float[DUST_N];

        // Spotlight positions (on 1920 canvas)
        private float[] spotXs = {416, 688, 960, 1232, 1504};
        private int activeApp = 0, dousingApp = -1;
        private float douseFrom = 0;
        private long strikeAt = -1, douseAt = -1;
        private int zone = 0; // 0 = apps, 1 = dock/menu/panel
        private float workLevel = 0;
        private long workAt = -1;
        private boolean workTarget = false;

        // Music & strobe
        BooleanSupplier playing = () -> false;
        boolean strobeEnabled = false;
        private long musicStartMs = SystemClock.uptimeMillis();
        private boolean wasPlaying = false;

        // Lifecycle
        private boolean active, focused = true, visible = true;
        private final Runnable frame = this::invalidate;

        Scene(Context c) {
            super(c);
            fogBmp = makeFogBitmap();
            Random r = new Random(42);
            for (int i = 0; i < DUST_N; i++) {
                dustU[i] = r.nextFloat();
                dustV[i] = (r.nextFloat() * 2f - 1f) * .85f;
                dustSpd[i] = .012f + r.nextFloat() * .022f;
                dustSz[i] = 1.2f + r.nextFloat() * 1.4f;
            }
            setWall(WALL_BETON);
            strikeAt = SystemClock.uptimeMillis();
        }

        void setWall(int kind) {
            int k = ((kind % 3) + 3) % 3;
            if (k == wallKind && wallBmp != null) return;
            wallKind = k;
            if (wallBmp != null) wallBmp.recycle();
            wallBmp = makeWallBitmap(k, spotXs);
            invalidate();
        }

        int getWall() { return wallKind; }

        void setAppXs(float[] xs) {
            if (xs == null || xs.length == 0) return;
            boolean same = xs.length == spotXs.length;
            if (same) for (int i = 0; i < xs.length; i++) if (Math.abs(xs[i] - spotXs[i]) > 1f) { same = false; break; }
            if (same) return;
            spotXs = xs.clone();
            if (wallBmp != null) wallBmp.recycle();
            wallBmp = makeWallBitmap(wallKind, spotXs);
            invalidate();
        }

        void setApp(int index) {
            if (index < 0 || index >= spotXs.length) return;
            long now = SystemClock.uptimeMillis();
            if (zone != 0) {
                setZone(0);
                activeApp = index;
                strikeAt = now;
                invalidate();
                return;
            }
            if (index == activeApp) return;
            dousingApp = activeApp;
            douseFrom = spotIntensity(activeApp, now);
            douseAt = now;
            activeApp = index;
            strikeAt = now;
            invalidate();
        }

        void setZone(int z) {
            if (z == zone) return;
            long now = SystemClock.uptimeMillis();
            if (z != 0 && zone == 0 && activeApp >= 0) {
                dousingApp = activeApp;
                douseFrom = spotIntensity(activeApp, now);
                douseAt = now;
            } else if (z == 0 && zone != 0) {
                strikeAt = now;
            }
            zone = z;
            workTarget = z != 0;
            workAt = now;
            invalidate();
        }

        void setActive(boolean a) {
            if (active == a) return;
            active = a;
            kick();
        }

        @Override public void onWindowFocusChanged(boolean has) {
            super.onWindowFocusChanged(has);
            focused = has;
            kick();
        }

        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            visible = v == VISIBLE;
            kick();
        }

        @Override protected void onDetachedFromWindow() { removeCallbacks(frame); super.onDetachedFromWindow(); }

        private boolean running() {
            return active && focused && visible && isAttachedToWindow() && Motion.on();
        }

        /** One frame callback at most: drop any pending one, restart only while the scene is on screen. */
        private void kick() {
            removeCallbacks(frame);
            if (running()) invalidate();
        }

        private float spotIntensity(int idx, long now) {
            if (zone == 0 && idx == activeApp) {
                return strikeAt < 0 ? 1f : Nabiz.strike(now - strikeAt);
            }
            if (idx == dousingApp && douseAt >= 0) {
                return Nabiz.douse(douseFrom, now - douseAt);
            }
            return 0f;
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / 1920f;
            if (s <= 0) return;
            long now = SystemClock.uptimeMillis();
            if (!Motion.on()) { strikeAt = -1; dousingApp = -1; douseAt = -1; workAt = -1; }   // animations off: lights switch at once
            boolean isPlay = running() && playing.getAsBoolean();
            if (isPlay && !wasPlaying) musicStartMs = now;
            wasPlaying = isPlay;

            c.save();
            c.scale(s, s);

            // 1. Pre-rendered concrete/soot/steel wall + I-beam rail + hanging spotlight bodies
            if (wallBmp != null) c.drawBitmap(wallBmp, 0, 0, null);

            // 2. Red caged lamp at top center (120×150 at x=900..1020, y=44..194) + 4-step measure bar
            drawRedLamp(c, now, isPlay);

            // 3. Work light above fusebox dock (animates over 300 ms)
            if (workAt >= 0) {
                float wt = Math.min(1f, (now - workAt) / (float) Nabiz.WORK_MS);
                workLevel = workTarget ? wt : 1f - wt;
                if (wt >= 1f) workAt = -1;
            } else {
                workLevel = workTarget ? 1f : 0f;
            }
            if (workLevel > .01f) {
                pGlow.setShader(workGlowShader);
                pGlow.setAlpha(Math.round(255 * workLevel));
                c.drawOval(500, 860, 1420, 1080, pGlow);
                pGlow.setShader(null);
                pGlow.setAlpha(255);
                pFill.setColor(alpha(LIGHT, .85f * workLevel));
                c.drawRoundRect(760, 886, 1160, 892, 3, 3, pFill);
            }

            // 4. Dousing spotlight (if fading out)
            boolean animating = workAt >= 0;
            if (dousingApp >= 0 && douseAt >= 0) {
                float di = Nabiz.douse(douseFrom, now - douseAt);
                if (di > .005f) {
                    drawSpotLight(c, spotXs[dousingApp], di, now, false);
                    animating = true;
                } else {
                    dousingApp = -1;
                    douseAt = -1;
                }
            }

            // 5. Active spotlight (with fog drift + 34 dust specks + floor pool + wall reflection)
            if (zone == 0 && activeApp >= 0 && activeApp < spotXs.length) {
                long el = strikeAt < 0 ? Nabiz.STRIKE_MS : now - strikeAt;
                float ai = Nabiz.strike(el);
                if (el < Nabiz.STRIKE_MS) animating = true;
                if (ai > .005f) drawSpotLight(c, spotXs[activeApp], ai, now, true);
            }

            // 6. Optional strobe flash (50 ms on beat 0 of bar, ~0.53 Hz, default off)
            if (isPlay && strobeEnabled && Nabiz.strobe(now - musicStartMs)) {
                c.drawColor(alpha(LIGHT, Nabiz.STROBE_ALPHA));
            }

            c.restore();

            // Schedule next frame at <= 30 fps only when running and either music plays, a spot is lit (fog/dust), or transitioning
            if (running() && (isPlay || (zone == 0) || animating)) {
                removeCallbacks(frame);
                postOnAnimationDelayed(frame, Nabiz.FRAME_MS);
            }
        }

        private void drawSpotLight(Canvas c, float x, float intensity, long now, boolean withFogAndDust) {
            // Wall reflection behind app
            shaderMx.setScale(180f, 190f);
            shaderMx.postTranslate(x, 620f);
            wallReflectUnitShader.setLocalMatrix(shaderMx);
            pGlow.setShader(wallReflectUnitShader);
            pGlow.setAlpha(Math.round(255 * intensity));
            c.drawOval(x - 180, 430, x + 180, 810, pGlow);

            // Floor pool at y~792
            shaderMx.setScale(156f, 40f);
            shaderMx.postTranslate(x, 792f);
            poolUnitShader.setLocalMatrix(shaderMx);
            pGlow.setShader(poolUnitShader);
            pGlow.setAlpha(Math.round(255 * intensity));
            c.drawOval(x - 156, 752, x + 156, 832, pGlow);
            pGlow.setShader(null);
            pGlow.setAlpha(255);

            // Cone trapezoid
            conePath.rewind();
            conePath.moveTo(x - 18, LENS_Y);
            conePath.lineTo(x + 18, LENS_Y);
            conePath.lineTo(x + 152, 816);
            conePath.lineTo(x - 152, 816);
            conePath.close();

            pFill.setShader(new LinearGradient(x, LENS_Y, x, 816,
                    new int[]{alpha(LIGHT, .25f * intensity), alpha(LIGHT, .10f * intensity), alpha(LIGHT, .01f * intensity)},
                    new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            c.drawPath(conePath, pFill);
            pFill.setShader(null);

            if (withFogAndDust) {
                // Fog drift inside cone clipPath
                c.save();
                c.clipPath(conePath);
                float fogMix = Nabiz.fog(now);
                float shiftX = (fogMix - .5f) * 90f;
                fogMx.setTranslate(x - 205 + shiftX, LENS_Y + 20);
                pFog.setAlpha(Math.round(255 * .22f * intensity));
                c.drawBitmap(fogBmp, fogMx, pFog);

                // 34 dust specks drifting slowly inside cone
                double tSec = now / 1000.0;
                for (int i = 0; i < DUST_N; i++) {
                    float u = (float) ((dustU[i] + tSec * dustSpd[i]) % 1.0);
                    float y = LENS_Y + u * (790 - LENS_Y);
                    float halfW = 16 + u * 130;
                    float dx = x + dustV[i] * halfW + (float) Math.sin(tSec * 0.9 + i) * 6f;
                    float a = (.2f + .5f * (1f - Math.abs(dustV[i]))) * intensity * (float) Math.sin(u * Math.PI);
                    pDust.setColor(alpha(LIGHT, a));
                    float sz = dustSz[i];
                    c.drawRect(dx, y, dx + sz, y + sz, pDust);
                }
                c.restore();
            }

            // Bright lens at spotlight mouth
            pFill.setColor(alpha(LIGHT, .9f * intensity));
            c.drawRoundRect(x - 16, LENS_Y - 3, x + 16, LENS_Y + 3, 2, 2, pFill);
        }

        private void drawRedLamp(Canvas c, long now, boolean isPlay) {
            float lvl = .16f;
            int step = -1;
            if (isPlay) {
                double mMs = now - musicStartMs;
                lvl = Nabiz.lamp(Nabiz.frac(mMs));
                step = Nabiz.step(mMs);
            }

            // Red glow on concrete wall behind the lamp
            pGlow.setShader(redGlowShader);
            pGlow.setAlpha(Math.round(255 * lvl));
            c.drawOval(640, -140, 1280, 380, pGlow);
            pGlow.setShader(null);
            pGlow.setAlpha(255);

            // Lamp housing (120×150 centered at x=960, y=44..194)
            float lx = 900, ty = 44, w = 120, h = 150;
            pFill.setColor(STEEL_1);
            c.drawRoundRect(lx, ty, lx + w, ty + h, 8, 8, pFill);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(2);
            pStroke.setColor(STEEL_3);
            c.drawRoundRect(lx, ty, lx + w, ty + h, 8, 8, pStroke);

            // Red glass inside
            rf.set(lx + 14, ty + 14, lx + w - 14, ty + h - 14);
            pFill.setColor(Ui.lerpColor(0xFF3A0C0A, RED, lvl));
            c.drawRoundRect(rf, 6, 6, pFill);
            if (lvl > .25f) {
                pFill.setColor(alpha(0xFFFF7A70, (lvl - .25f) * .85f));
                c.drawOval(lx + 34, ty + 38, lx + w - 34, ty + h - 38, pFill);
            }

            // Steel cage bars
            pStroke.setColor(STEEL_2);
            pStroke.setStrokeWidth(3);
            for (int i = 1; i <= 3; i++) {
                float gx = lx + (w * i / 4f);
                c.drawLine(gx, ty + 6, gx, ty + h - 6, pStroke);
            }
            for (int i = 1; i <= 3; i++) {
                float gy = ty + (h * i / 4f);
                c.drawLine(lx + 6, gy, lx + w - 6, gy, pStroke);
            }

            // 4-step measure bar below lamp (y=204)
            float bx = 960 - (4 * 22 + 3 * 8) / 2f;
            for (int i = 0; i < 4; i++) {
                boolean lit = isPlay && i == step;
                pFill.setColor(lit ? RED : STEEL_1);
                c.drawRoundRect(bx + i * 30, 204, bx + i * 30 + 22, 210, 1.5f, 1.5f, pFill);
            }
        }

        private static Bitmap makeFogBitmap() {
            int w = 410, h = 330;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cc = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            Random r = new Random(19);
            for (int i = 0; i < 28; i++) {
                float cx = r.nextFloat() * w;
                float cy = r.nextFloat() * h;
                float rad = 45 + r.nextFloat() * 80;
                p.setShader(new RadialGradient(cx, cy, rad,
                        new int[]{0x1FF4EEE2, 0x09F4EEE2, 0x00F4EEE2}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
                cc.drawCircle(cx, cy, rad, p);
            }
            return b;
        }

        private static Bitmap makeWallBitmap(int kind, float[] spotXs) {
            Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            int cInner, cOuter, seamDark, seamLight, floorCol;
            if (kind == WALL_KURUM) {
                cInner = 0xFF141413; cOuter = 0xFF0B0B0B; seamDark = 0xFF070707; seamLight = 0xFF1C1C1B; floorCol = 0xFF080808;
            } else if (kind == WALL_CELIK) {
                cInner = 0xFF1E242B; cOuter = 0xFF12161B; seamDark = 0xFF0C1014; seamLight = 0xFF283038; floorCol = 0xFF0D1014;
            } else {
                cInner = 0xFF1C1C1A; cOuter = 0xFF131312; seamDark = 0xFF0C0C0B; seamLight = 0xFF242422; floorCol = 0xFF0D0D0C;
            }

            Paint p = new Paint();
            p.setShader(new RadialGradient(960, 420, 1150, new int[]{cInner, cOuter}, new float[]{0, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 1920, FLOOR_Y, p);

            // Subtle material grain tile
            Bitmap grain = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
            Random r = new Random(kind * 31 + 7);
            for (int y = 0; y < 128; y++) {
                for (int x = 0; x < 128; x++) {
                    int v = r.nextInt(14);
                    int col = r.nextBoolean() ? (v << 24) | 0x00FFFFFF : (v << 24);
                    grain.setPixel(x, y, col);
                }
            }
            p.setShader(new BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            c.drawRect(0, 0, 1920, FLOOR_Y, p);
            p.setShader(null);
            grain.recycle();

            // Concrete / steel panel seams & formwork tie holes (low contrast material evidence)
            Paint seam = new Paint();
            seam.setStrokeWidth(1.5f);
            for (int x = 320; x < 1920; x += 320) {
                seam.setColor(seamDark); c.drawLine(x, 0, x, FLOOR_Y, seam);
                seam.setColor(seamLight); c.drawLine(x + 1.5f, 0, x + 1.5f, FLOOR_Y, seam);
            }
            for (int y = 186; y < FLOOR_Y; y += 186) {
                seam.setColor(seamDark); c.drawLine(0, y, 1920, y, seam);
                seam.setColor(seamLight); c.drawLine(0, y + 1.5f, 1920, y + 1.5f, seam);
            }
            // 2 tie holes per panel
            Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int px = 0; px < 1920; px += 320) {
                for (int py = 0; py < FLOOR_Y; py += 186) {
                    if (py >= 372 && py < 410) continue;
                    for (int hx : new int[]{px + 64, px + 256}) {
                        hole.setColor(seamDark); c.drawCircle(hx, py + 93, 3.2f, hole);
                        hole.setColor(seamLight); c.drawCircle(hx + .6f, py + 93.8f, 1.8f, hole);
                    }
                }
            }

            // Floor (y = 764..1080)
            p.setShader(new LinearGradient(0, FLOOR_Y, 0, 1080, floorCol, 0xFF070707, Shader.TileMode.CLAMP));
            c.drawRect(0, FLOOR_Y, 1920, 1080, p);
            p.setShader(null);
            seam.setColor(seamDark); c.drawLine(0, FLOOR_Y, 1920, FLOOR_Y, seam);
            seam.setColor(seamLight); c.drawLine(0, FLOOR_Y + 1.5f, 1920, FLOOR_Y + 1.5f, seam);

            // Full-width I-beam steel rail (y = 372..406) with rivets every 120 px
            p.setColor(STEEL_2); c.drawRect(0, RAIL_TOP, 1920, RAIL_TOP + 7, p);
            p.setShader(new LinearGradient(0, RAIL_TOP + 7, 0, RAIL_BOT - 7, 0xFF1D2023, 0xFF141618, Shader.TileMode.CLAMP));
            c.drawRect(0, RAIL_TOP + 7, 1920, RAIL_BOT - 7, p);
            p.setShader(null);
            p.setColor(STEEL_1); c.drawRect(0, RAIL_BOT - 7, 1920, RAIL_BOT, p);
            seam.setColor(STEEL_3); c.drawLine(0, RAIL_TOP, 1920, RAIL_TOP, seam);
            seam.setColor(0xFF0A0B0C); c.drawLine(0, RAIL_BOT, 1920, RAIL_BOT, seam);
            for (int rx = 60; rx < 1920; rx += 120) {
                hole.setColor(0xFF101214); c.drawCircle(rx + 1, 389 + 1, 3.5f, hole);
                hole.setColor(STEEL_3); c.drawCircle(rx, 389, 3.2f, hole);
            }

            // Hanging spotlight bodies above the apps
            for (float sx : spotXs) {
                p.setColor(STEEL_1);
                c.drawRect(sx - 6, RAIL_BOT, sx + 6, RAIL_BOT + 12, p);
                p.setShader(new LinearGradient(sx - 22, RAIL_BOT + 12, sx + 22, RAIL_BOT + 36, STEEL_2, 0xFF151719, Shader.TileMode.CLAMP));
                c.drawRoundRect(sx - 22, RAIL_BOT + 12, sx + 22, LENS_Y, 4, 4, p);
                p.setShader(null);
                seam.setColor(STEEL_3);
                c.drawLine(sx - 20, RAIL_BOT + 13, sx + 20, RAIL_BOT + 13, seam);
            }

            // Fusebox steel housing behind dock (x = 407..1513, y = 898..1056)
            p.setColor(0xFF17191B);
            c.drawRoundRect(407, 898, 1513, 1056, 6, 6, p);
            seam.setColor(STEEL_2);
            c.drawLine(407, 898, 1513, 898, seam);
            c.drawLine(407, 940, 1513, 940, seam); // DIN rail line
            for (int cx : new int[]{423, 1497}) {
                for (int cy : new int[]{912, 1042}) {
                    hole.setColor(STEEL_3); c.drawCircle(cx, cy, 4, hole);
                    hole.setColor(0xFF0D0E0F); c.drawLine(cx - 2.5f, cy, cx + 2.5f, cy, hole);
                }
            }
            return b;
        }
    }

    // ================================================================== cast-metal app plate (132×132 + label)
    static final class AppPlate extends View {
        static final float W = 240, H = 252, PLATE = 132, PLATE_TOP = 20, ICON_SIZE = 56, REAL_ICON = 96;
        final String pkg;
        private final String shownName;
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final boolean hasGlyph;
        private final Drawable realIcon;
        private final Paint plateBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private float t;
        private ValueAnimator anim;
        Runnable onFocused;

        AppPlate(Context c, String pkg, String label, Drawable appIcon) {
            super(c);
            this.pkg = pkg;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Ufuk.Glyph g = Ufuk.glyph(pkg);
            hasGlyph = g != null;
            glyph.set(g);
            realIcon = !hasGlyph ? appIcon : null;

            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(3);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(2);
            iconStroke.setStyle(Paint.Style.STROKE);
            iconStroke.setStrokeCap(Paint.Cap.ROUND);
            iconStroke.setStrokeJoin(Paint.Join.ROUND);
            iconStroke.setStrokeWidth(1.55f * ICON_SIZE / 24f);

            text.setTypeface(font(c, "spacegrotesk", 500));
            text.setTextSize(21);
            text.setLetterSpacing(.08f);
            text.setTextAlign(Paint.Align.CENTER);
            shownName = TextUtils.ellipsize(Nabiz.caps(label), text, W - 12, TextUtils.TruncateAt.END).toString();

            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(has ? Nabiz.STRIKE_MS : Nabiz.DOUSE_MS);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);

            float left = (W - PLATE) / 2f;
            rf.set(left, PLATE_TOP, left + PLATE, PLATE_TOP + PLATE);

            // Cast metal plate body
            plateBg.setColor(Ui.lerpColor(0xFF181A1C, 0xFF232629, t));
            c.drawRoundRect(rf, 14, 14, plateBg);

            // Top rim highlight when lit by overhead spotlight
            if (t > .02f) {
                rim.setColor(alpha(LIGHT, .75f * t));
                c.drawLine(left + 14, PLATE_TOP + 1.5f, left + PLATE - 14, PLATE_TOP + 1.5f, rim);
            }

            // Border / 3px white focus ring
            if (t > .01f) {
                ring.setColor(alpha(LIGHT, t));
                c.drawRoundRect(rf, 14, 14, ring);
            } else {
                rim.setColor(STEEL_1);
                c.drawRoundRect(rf, 14, 14, rim);
            }

            // Icon inside plate
            float cx = W / 2f, cy = PLATE_TOP + PLATE / 2f;
            if (hasGlyph) {
                iconStroke.setColor(Ui.lerpColor(ICON_DIM, LIGHT, t));
                glyph.draw(c, cx, cy, ICON_SIZE, iconStroke);
            } else if (realIcon != null) {
                int half = Math.round(REAL_ICON / 2f);
                realIcon.setBounds(Math.round(cx - half), Math.round(cy - half), Math.round(cx + half), Math.round(cy + half));
                realIcon.setAlpha(Math.round(255 * (.58f + .42f * t)));
                realIcon.draw(c);
            }

            // Label at y ~ 232 (screen y ~ 792)
            text.setColor(Ui.lerpColor(APP_DIM, LIGHT, t));
            c.drawText(shownName, cx, 232, text);

            c.restore();
        }
    }

    // ================================================================== fusebox breaker switch
    static final class BreakerKey extends View {
        static final float W = 104, H = 136;
        private final String label;
        private final Ufuk.GlyphPainter glyph = new Ufuk.GlyphPainter();
        private final Heykel.Icon fallback;
        private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pIcon = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private float t, leverPos;
        private ValueAnimator anim;

        BreakerKey(Context c, String id, int heykelIcon, String label) {
            super(c);
            this.label = Nabiz.caps(label);
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Ufuk.Glyph g = Ufuk.glyph(id);
            glyph.set(g);
            fallback = g == null ? new Heykel.Icon(c, heykelIcon, MUTED) : null;
            if (fallback != null) fallback.layout(0, 0, 20, 20);

            pStroke.setStyle(Paint.Style.STROKE);
            pIcon.setStyle(Paint.Style.STROKE);
            pIcon.setStrokeCap(Paint.Cap.ROUND);
            pIcon.setStrokeJoin(Paint.Join.ROUND);
            pIcon.setStrokeWidth(1.5f * 20f / 24f);

            text.setTypeface(font(c, "spacegrotesk", 600));
            text.setTextSize(12);
            text.setLetterSpacing(.03f);
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(INK_DARK);

            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                final float from = leverPos;
                final boolean toOn = has;
                anim = ValueAnimator.ofFloat(0, 1);
                anim.setDuration(Nabiz.LEVER_MS);
                anim.addUpdateListener(a -> {
                    float f = (float) a.getAnimatedValue();
                    t = toOn ? f : 1f - f;
                    float curve = Nabiz.lever(f * Nabiz.LEVER_MS);
                    leverPos = toOn ? from + (1f - from) * curve : from * (1f - f);
                    invalidate();
                });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);

            // Module housing
            rf.set(2, 2, W - 2, H - 2);
            pFill.setColor(Ui.lerpColor(0xFF1D2023, 0xFF282B30, t));
            c.drawRoundRect(rf, 4, 4, pFill);

            // Border or 3px white focus ring
            if (t > .02f) {
                pStroke.setStrokeWidth(3);
                pStroke.setColor(alpha(LIGHT, Math.min(1, t * 1.4f)));
                c.drawRoundRect(rf, 4, 4, pStroke);
            } else {
                pStroke.setStrokeWidth(1.5f);
                pStroke.setColor(STEEL_2);
                c.drawRoundRect(rf, 4, 4, pStroke);
            }

            // Icon top-left
            if (fallback == null) {
                pIcon.setColor(Ui.lerpColor(MUTED, LIGHT, t));
                glyph.draw(c, 22, 20, 20, pIcon);
            } else {
                c.save(); c.translate(12, 10); fallback.draw(c); c.restore();
            }

            // Pilot LED top-right
            if (t > .1f) {
                pFill.setColor(alpha(LIGHT, .35f * t));
                c.drawCircle(W - 18, 20, 7, pFill);
            }
            pFill.setColor(Ui.lerpColor(STEEL_1, LIGHT, t));
            c.drawCircle(W - 18, 20, 3.2f, pFill);

            // Lever slot & movable lever (OFF down -> ON up)
            pFill.setColor(0xFF0E1012);
            c.drawRoundRect(24, 42, W - 24, 84, 3, 3, pFill);
            float ly = 68 - leverPos * 20f;
            pFill.setColor(Ui.lerpColor(0xFF3E4247, LIGHT, Math.max(0, Math.min(1, leverPos))));
            c.drawRoundRect(20, ly, W - 20, ly + 14, 3, 3, pFill);

            // Printed paper label strip at bottom
            pFill.setColor(Ui.lerpColor(PAPER, PAPER_LIT, t));
            c.drawRoundRect(8, 98, W - 8, 126, 2, 2, pFill);
            String shown = TextUtils.ellipsize(label, text, W - 22, TextUtils.TruncateAt.END).toString();
            c.drawText(shown, W / 2f, 116, text);

            c.restore();
        }
    }

    // ================================================================== top-right steel ☰ menu key
    static final class MenuKey extends View {
        static final float W = 68, H = 56;
        private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private float t;
        private ValueAnimator anim;

        MenuKey(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeCap(Paint.Cap.ROUND);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(200);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            rf.set(2, 2, W - 2, H - 2);
            pFill.setColor(Ui.lerpColor(0xFF1E2023, 0xFF2A2D30, t));
            c.drawRoundRect(rf, 4, 4, pFill);
            if (t > .02f) {
                pStroke.setStrokeWidth(3);
                pStroke.setColor(alpha(LIGHT, t));
                c.drawRoundRect(rf, 4, 4, pStroke);
            } else {
                pStroke.setStrokeWidth(1.5f);
                pStroke.setColor(STEEL_2);
                c.drawRoundRect(rf, 4, 4, pStroke);
            }
            pStroke.setStrokeWidth(2.4f);
            pStroke.setColor(Ui.lerpColor(MUTED, LIGHT, t));
            c.drawLine(18, 18, 50, 18, pStroke);
            c.drawLine(24, 28, 44, 28, pStroke);
            c.drawLine(18, 38, 50, 38, pStroke);
            c.restore();
        }
    }

    // ================================================================== stencil weather block
    static final class Weather extends LinearLayout {
        private final TextView temp, desc;
        private final TextView[] day = new TextView[3], val = new TextView[3];

        Weather(Context c) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(Gravity.END);
            temp = text(c, "bigshoulders", 800, 150, PAINT, -.02f);
            temp.setText("--°");
            addView(temp, new LayoutParams(-2, -2));

            desc = text(c, "spacegrotesk", 500, 20, MUTED, .06f);
            LayoutParams dl = new LayoutParams(-2, -2);
            dl.topMargin = Ui.px(4);
            addView(desc, dl);

            LinearLayout row = new LinearLayout(c);
            for (int i = 0; i < 3; i++) {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(VERTICAL);
                col.setGravity(Gravity.END);
                day[i] = text(c, "spacegrotesk", 500, 14, MUTED, .1f);
                day[i].setText("--");
                col.addView(day[i], new LayoutParams(-2, -2));   // its own width: a vertical column would give it the width of "16°" and cut "Tomorrow"
                val[i] = text(c, "bigshoulders", 700, 32, PAINT, .02f);
                val[i].setText("--°");
                LayoutParams vl = new LayoutParams(-2, -2);
                vl.topMargin = Ui.px(2);
                col.addView(val[i], vl);
                LayoutParams cl = new LayoutParams(-2, -2);
                if (i > 0) cl.leftMargin = Ui.px(32);
                row.addView(col, cl);
            }
            LayoutParams rl = new LayoutParams(-2, -2);
            rl.topMargin = Ui.px(16);
            addView(row, rl);
        }

        void setNow(String t, String d) {
            temp.setText(t == null || t.isEmpty() ? "--°" : t);
            desc.setText(Nabiz.caps(d));
        }

        void setDays(String[][] f) {
            for (int i = 0; i < 3 && i + 1 < f.length; i++) {
                day[i].setText(Nabiz.caps(f[i + 1][0]));
                val[i].setText(f[i + 1][1]);
            }
        }
    }
}
