package app.sedir.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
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
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Pikap (the "pikap" skeleton): a midnight DJ booth. A warm cabin lamp pools over a walnut record crate and
 * an aluminum turntable deck. Selecting a sleeve lifts it out of the crate and slides its vinyl out; when music
 * plays, the center label spins at 33⅓ or 45 RPM, the tonearm tracks inward along the groove, the overview
 * waveform fills in the lamp color, and the 4 beat lights count the tempo.
 * <p>
 * Performance (2015 TV GPU): static wall/slats/lamp pool/crate/desk and turntable platter/grooves/sheen are
 * pre-rendered into bitmaps; each frame draws cached bitmaps plus the rotating 116 px center label, tonearm,
 * waveform progress and beat lights at most 30 fps while playing, with zero continuous motion when idle/paused.
 */
final class Pikap {
    private Pikap() { }

    static final int WALL_TOP = 0xFF17110D, WALL_BOT = 0xFF0B0806;
    static final int BONE = 0xFFF3EAD9, MUTED = 0x9EF3EAD9, ACCENT = 0xFFFFC46B;
    static final int WALNUT_TOP = 0xFF6A4228, WALNUT_BOT = 0xFF3E2414;
    static final int VINYL = 0xFF0F0E0D, GROOVE = 0xFF191816, RED_LAMP = 0xFFFF5A3C;
    static final int PAD_AMBER = 0xFFFFC46B, PAD_CORAL = 0xFFFF6A4D, PAD_SAND = 0xFFE9D9B8;

    /** Active cabin lamp color (cycled by the Background cue pad). */
    static int lampIdx = 0;
    static int lampColor = Plak.LAMPS[0];

    // ------------------------------------------------------------------ fonts & paints
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    static Typeface font(Context c, String name, int weight) {
        String key = name + "@" + weight;
        Typeface t = FONTS.get(key);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf")
                    .setFontVariationSettings("'wght' " + weight).build();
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

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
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

    static int alpha(int c, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0x00FFFFFF);
    }

    private static final Map<String, Ufuk.Glyph> GLYPHS = new HashMap<>();

    static synchronized Ufuk.Glyph glyph(String key) {
        if (key == null) key = "apps";
        if (GLYPHS.isEmpty()) {
            // Music pad: a vinyl record
            GLYPHS.put("menu", new Ufuk.Glyph().d("M3 5h18M3 12h18M3 19h18"));
            GLYPHS.put("music", new Ufuk.Glyph().circle(12, 12, 8.5f).circle(12, 12, 2.8f));
            // Background pad: a cabin lamp shade + beam
            GLYPHS.put("wall", new Ufuk.Glyph().d("M8 4h8l2.5 7H5.5zM12 11v9M8.5 20h7"));
            // Settings pad: three faders
            GLYPHS.put("settings", new Ufuk.Glyph().d("M6 4v16M12 4v16M18 4v16").circle(6, 9, 2).circle(12, 15, 2).circle(18, 10, 2));
        }
        Ufuk.Glyph g = GLYPHS.get(key);
        return g != null ? g : Ufuk.glyph(key);
    }

    // ================================================================== the scene
    static final class Scene extends View {
        private static final int WAVE_N = 140;
        private static final float DECK_X = 1316, DECK_Y = 240, DECK_W = 524, DECK_H = 600;
        private static final float PLATTER_CX = DECK_X + Plak.CENTRE_X, PLATTER_CY = DECK_Y + Plak.CENTRE_Y;
        private static final float PIVOT_X = DECK_X + Plak.PIVOT_X, PIVOT_Y = DECK_Y + Plak.PIVOT_Y;
        private static final float WAVE_X = 96, WAVE_Y = 272, WAVE_W = 1174, WAVE_H = 48;
        private static final float BOARD_X = 90, BOARD_Y = 650, BOARD_W = 1180, BOARD_H = 138;
        private static final long FRAME_MS = 33L; // <= 30 fps

        // Cached bitmaps
        private Bitmap bgBmp, platterBmp, labelBmp, armBmp, nightSpotBmp;
        private final Matrix spotMx = new Matrix();
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint pFill = fill(0xFFFFFFFF), pLine = line(0xFFFFFFFF, 1.5f);
        private final TextPaint tpMono = new TextPaint(Paint.ANTI_ALIAS_FLAG),
                tpBpm = new TextPaint(Paint.ANTI_ALIAS_FLAG),
                tpTitle = new TextPaint(Paint.ANTI_ALIAS_FLAG),
                tpSub = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        // Crate fixed app names + LEDs
        private String[] crateNames = new String[0];
        private float[] crateCenters = new float[0];
        private int crateFocus = 0;
        private boolean crateInFocus = true;

        // Track & playback state
        BooleanSupplier isPlaying = () -> false;
        private boolean active, playingState, nightMode, focused = true, visible = true;
        private String trackTitle = "", trackArtist = "";
        private long trackDurationMs, trackPosMs;
        private float rpm = Plak.RPM33, bpm = 122f;
        private float[] waveBars = Plak.waveform(7, WAVE_N);
        private long waveSeed = 7;

        // Motion state
        private float labelAngle = 0f;
        private float armAngle = Plak.REST_ANGLE;
        private float armStart = Plak.REST_ANGLE, armTarget = Plak.REST_ANGLE;
        private long armAnimAt = -1L;
        private boolean armSnapped = false;
        private long lastFrameMs = 0L, frameCount = 0L;
        private final PathInterpolator armCurve = new PathInterpolator(.45f, .05f, .25f, 1f);

        // Night spotlight tracking
        private float spotX = 300f;

        /** Views that read Pikap.lampColor; redrawn when lamp changes. */
        final List<View> lit = new ArrayList<>();

        private final Runnable tick = () -> {
            if (!running()) return;   // onDraw decides whether another frame is needed (play or arm swing)
            invalidate();
        };

        Scene(Context c) {
            super(c);
            tpMono.setTypeface(font(c, "jetbrainsmono", 400));
            tpMono.setTextSize(13);
            tpMono.setLetterSpacing(.22f);
            tpMono.setColor(MUTED);

            tpBpm.setTypeface(font(c, "jetbrainsmono", 500));
            tpBpm.setTextSize(52);
            tpBpm.setColor(BONE);

            tpTitle.setTypeface(font(c, "spacegrotesk", 500));
            tpTitle.setTextSize(22);
            tpTitle.setColor(BONE);

            tpSub.setTypeface(font(c, "spacegrotesk", 400));
            tpSub.setTextSize(16);
            tpSub.setColor(MUTED);

            buildStaticBitmaps();
            buildPlatterBitmap();
            buildLabelBitmap();
            buildArmBitmap();
            buildNightSpotBitmap();
        }

        void setActive(boolean on) {
            if (active == on) return;
            active = on;
            kick();
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; kick(); }
        @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); visible = vis == VISIBLE; kick(); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }

        private boolean running() { return active && focused && visible && isAttachedToWindow() && Motion.on(); }

        /** Drops any pending frame and restarts the loop only while the deck is on screen. */
        private void kick() {
            removeCallbacks(tick);
            if (running() && playingState) {
                lastFrameMs = SystemClock.uptimeMillis();
                invalidate();
            }
        }

        void setLamp(int idx) {
            lampIdx = Math.floorMod(idx, Plak.LAMPS.length);
            lampColor = Plak.lamp(lampIdx);
            buildStaticBitmaps();
            buildLabelBitmap();
            for (View v : lit) v.invalidate();
            invalidate();
        }

        void setNight(boolean night) {
            if (nightMode == night) return;
            nightMode = night;
            buildStaticBitmaps();
            invalidate();
        }

        void setCrateApps(String[] names, float[] centersX) {
            crateNames = names != null ? names : new String[0];
            crateCenters = centersX != null ? centersX : new float[0];
            if (crateFocus >= 0 && crateFocus < crateCenters.length) spotX = crateCenters[crateFocus];
            invalidate();
        }

        void setCrateFocus(int index, boolean inCrate) {
            crateFocus = index;
            crateInFocus = inCrate;
            if (index >= 0 && index < crateCenters.length) spotX = crateCenters[index];
            invalidate();
        }

        void setTrackState(boolean playing, String title, String artist, long posMs, long durMs) {
            boolean wasPlaying = playingState;
            playingState = playing;
            trackTitle = title == null ? "" : title;
            trackArtist = artist == null ? "" : artist;
            trackDurationMs = Math.max(0, durMs);
            trackPosMs = Math.max(0, posMs);

            String key = trackTitle + "|" + trackArtist;
            long seed = Math.abs((long) key.hashCode()) + 1L;
            if (seed != waveSeed) {
                waveSeed = seed;
                waveBars = Plak.waveform(seed, WAVE_N);
            }
            float newRpm = Plak.rpm(trackDurationMs);
            if (newRpm != rpm) {
                rpm = newRpm;
                buildLabelBitmap();
            }
            bpm = Plak.bpm(key, rpm);

            float progress = trackDurationMs > 0 ? Math.max(0f, Math.min(1f, trackPosMs / (float) trackDurationMs)) : 0f;
            float wantArm = playingState ? Plak.armAngle(Plak.groove(progress)) : Plak.REST_ANGLE;

            if (!armSnapped) {
                armAngle = wantArm;
                armTarget = wantArm;
                armSnapped = true;
            } else if (wasPlaying != playingState) {
                armStart = armAngle;
                armTarget = wantArm;
                armAnimAt = SystemClock.uptimeMillis();
            } else if (playingState) {
                if (armAnimAt < 0) armAngle = wantArm;
                armTarget = wantArm;
            }

            if (running() && playingState && !wasPlaying) {
                lastFrameMs = SystemClock.uptimeMillis();
                removeCallbacks(tick);
                invalidate();
            } else if (!playingState) {
                removeCallbacks(tick);
                invalidate();
            } else {
                invalidate();
            }
        }

        private boolean photoBackground;

        void setPhotoBackground(boolean photo) {
            if (photoBackground == photo) return;
            photoBackground = photo;
            buildStaticBitmaps();
            invalidate();
        }

        private void buildStaticBitmaps() {
            if (bgBmp == null) bgBmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(bgBmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            bgBmp.eraseColor(0);
            if (!photoBackground) {
                // 1. Warm dark cabin wall
                p.setShader(new LinearGradient(0, 0, 0, 1080, WALL_TOP, WALL_BOT, Shader.TileMode.CLAMP));
                k.drawRect(0, 0, 1920, 1080, p);
                p.setShader(null);

                // Vertical slat lines
                Paint slat = line(0x12000000, 2);
                Paint slatHi = line(0x07F3EAD9, 1);
                for (int x = 24; x < 1920; x += 48) {
                    k.drawLine(x, 0, x, 856, slat);
                    k.drawLine(x + 2, 0, x + 2, 856, slatHi);
                }

                // Cabin lamp pool
                float poolAlpha = nightMode ? .08f : .18f;
                p.setShader(new RadialGradient(980, 220, 920,
                        new int[]{alpha(lampColor, poolAlpha), alpha(lampColor, poolAlpha * .35f), 0x00000000},
                        new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
                k.drawRect(0, 0, 1920, 900, p);
                p.setShader(null);
            }

            // 2. Walnut crate back wall + colored record spines peeking
            p.setShader(new LinearGradient(0, 336, 0, 660, 0xFF28180F, 0xFF140C07, Shader.TileMode.CLAMP));
            k.drawRoundRect(new RectF(90, 336, 1270, 668), 10, 10, p);
            p.setShader(null);
            Paint crateRim = line(0x28F3EAD9, 1.5f);
            k.drawRoundRect(new RectF(90, 336, 1270, 668), 10, 10, crateRim);

            int[] spineColors = {0xFF8B3A2B, 0xFFC87D32, 0xFF3B5F6B, 0xFF6B4E71, 0xFF9E8259, 0xFF4A6B53, 0xFFA54A3A, 0xFF4B6D84};
            for (int i = 0; i < 24; i++) {
                float sx = 122 + i * 47f;
                p.setColor(alpha(spineColors[i % spineColors.length], nightMode ? .42f : .82f));
                k.drawRoundRect(new RectF(sx, 356 + (i % 3) * 6, sx + 10, 440), 2, 2, p);
            }

            // 3. Walnut front board
            int wTop = nightMode ? 0xFF3B2416 : WALNUT_TOP;
            int wBot = nightMode ? 0xFF21130A : WALNUT_BOT;
            p.setShader(new LinearGradient(0, BOARD_Y, 0, BOARD_Y + BOARD_H, wTop, wBot, Shader.TileMode.CLAMP));
            k.drawRoundRect(new RectF(BOARD_X, BOARD_Y, BOARD_X + BOARD_W, BOARD_Y + BOARD_H), 12, 12, p);
            p.setShader(null);
            k.drawLine(BOARD_X + 12, BOARD_Y + 1.5f, BOARD_X + BOARD_W - 12, BOARD_Y + 1.5f, line(0x2EF3EAD9, 2));

            // 4. Turntable deck plinth (1316..1840, 240..840)
            p.setShader(new LinearGradient(DECK_X, DECK_Y, DECK_X, DECK_Y + DECK_H, 0xFF24201D, 0xFF141210, Shader.TileMode.CLAMP));
            k.drawRoundRect(new RectF(DECK_X, DECK_Y, DECK_X + DECK_W, DECK_Y + DECK_H), 18, 18, p);
            p.setShader(null);
            k.drawRoundRect(new RectF(DECK_X, DECK_Y, DECK_X + DECK_W, DECK_Y + DECK_H), 18, 18, line(0x28F3EAD9, 1.5f));

            // Corner screws + arm rest post
            p.setColor(0xFF4D4742);
            for (float[] sc : new float[][]{{DECK_X + 22, DECK_Y + 22}, {DECK_X + DECK_W - 22, DECK_Y + 22},
                    {DECK_X + 22, DECK_Y + DECK_H - 22}, {DECK_X + DECK_W - 22, DECK_Y + DECK_H - 22}}) {
                k.drawCircle(sc[0], sc[1], 4, p);
            }
            // Tonearm gimbal base
            p.setColor(0xFF302C29);
            k.drawCircle(PIVOT_X, PIVOT_Y, 34, p);
            p.setColor(0xFF56504B);
            k.drawCircle(PIVOT_X, PIVOT_Y, 24, p);
            // Arm rest post beside platter
            double restRad = Math.toRadians(Plak.REST_ANGLE);
            float rx = PIVOT_X - 240 * (float) Math.sin(restRad);
            float ry = PIVOT_Y + 240 * (float) Math.cos(restRad);
            p.setColor(0xFF45403B);
            k.drawRoundRect(new RectF(rx - 7, ry - 5, rx + 7, ry + 5), 3, 3, p);

            // 5. Bottom desk strip + carved grooves between the 3 cue groups (2 | 3 | 4)
            p.setShader(new LinearGradient(0, 856, 0, 1080, 0xFF16110E, 0xFF0A0806, Shader.TileMode.CLAMP));
            k.drawRect(0, 856, 1920, 1080, p);
            p.setShader(null);
            k.drawLine(0, 856.5f, 1920, 856.5f, line(0x22F3EAD9, 1.5f));
            // Grooves separating groups: 9 pads centered at y=884..960
            // 2 pads (width 220) | groove | 3 pads (width 336) | groove | 4 pads (width 452)
            // Total width with 28px grooves = 220 + 28 + 336 + 28 + 452 = 1064, left = 428
            for (float gx : new float[]{428 + 220 + 14, 428 + 220 + 28 + 336 + 14}) {
                k.drawLine(gx, 878, gx, 968, line(0xFF050403, 3));
                k.drawLine(gx + 2, 878, gx + 2, 968, line(0x18F3EAD9, 1));
            }
        }

        private void buildPlatterBitmap() {
            int size = 440;
            platterBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(platterBmp);
            float cx = size / 2f, cy = size / 2f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            // Aluminum platter
            p.setColor(0xFF33302D);
            k.drawCircle(cx, cy, 215, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2);
            p.setColor(0x38F3EAD9);
            k.drawCircle(cx, cy, 214, p);

            // Vinyl disc
            p.setStyle(Paint.Style.FILL);
            p.setColor(VINYL);
            k.drawCircle(cx, cy, 200, p);

            // Concentric grooves
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1);
            p.setColor(GROOVE);
            for (int r = 68; r <= 194; r += 4) k.drawCircle(cx, cy, r, p);

            // Static sweep sheen (does not rotate)
            p.setStyle(Paint.Style.FILL);
            p.setShader(new SweepGradient(cx, cy,
                    new int[]{0x00FFFFFF, 0x22FFFFFF, 0x00FFFFFF, 0x16FFFFFF, 0x00FFFFFF},
                    new float[]{0f, .18f, .38f, .68f, 1f}));
            k.drawCircle(cx, cy, 198, p);
            p.setShader(null);
        }

        private void buildLabelBitmap() {
            int size = 120;
            labelBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(labelBmp);
            float cx = size / 2f, cy = size / 2f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            int ringCol = rpm >= Plak.RPM45 ? PAD_AMBER : lampColor;
            p.setColor(0xFFF3EAD9);
            k.drawCircle(cx, cy, 58, p);
            p.setColor(ringCol);
            k.drawCircle(cx, cy, 46, p);
            p.setColor(0xFF1D1815);
            k.drawCircle(cx, cy, 28, p);

            // Label mark so rotation is clearly readable
            p.setColor(0xFFF3EAD9);
            k.drawRect(cx - 2, 14, cx + 2, 26, p);
            p.setColor(0xFF0A0908);
            k.drawCircle(cx, cy, 5.5f, p);
        }

        private void buildArmBitmap() {
            // Pivot at (60, 80), arm points straight down along +Y by Plak.ARM (368)
            int w = 120, h = 470;
            armBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(armBmp);
            float px = 60, py = 80;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            // Counterweight (shortened so it stays inside deck)
            p.setColor(0xFF7B746E);
            k.drawRoundRect(new RectF(px - 14, py - 46, px + 14, py - 14), 4, 4, p);
            // Main tube
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(7);
            p.setColor(0xFFBDB6AE);
            k.drawLine(px, py - 18, px, py + Plak.ARM - 32, p);
            p.setStrokeWidth(2);
            p.setColor(0x44FFFFFF);
            k.drawLine(px - 1.5f, py - 16, px - 1.5f, py + Plak.ARM - 32, p);
            // Angled headshell + cartridge
            k.save();
            k.translate(px, py + Plak.ARM - 32);
            k.rotate(18);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF282421);
            k.drawRoundRect(new RectF(-9, -4, 9, 34), 3, 3, p);
            p.setColor(0xFFD8D0C5);
            k.drawRect(-3, 28, 3, 35, p);
            k.restore();
            // Pivot cap
            p.setColor(0xFF47413D);
            k.drawCircle(px, py, 14, p);
            p.setColor(0xFF9C948C);
            k.drawCircle(px, py, 6, p);
        }

        private void buildNightSpotBitmap() {
            int w = 540, h = 420;
            nightSpotBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(nightSpotBmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(w / 2f, h / 2f, w / 2f,
                    new int[]{alpha(lampColor, .22f), alpha(lampColor, .08f), 0x00000000},
                    new float[]{0f, .5f, 1f}, Shader.TileMode.CLAMP));
            k.drawRect(0, 0, w, h, p);
        }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            if (lastFrameMs == 0) lastFrameMs = now;
            long dt = Math.min(100, Math.max(0, now - lastFrameMs));
            lastFrameMs = now;

            if (running() && playingState) {
                labelAngle = (labelAngle + Plak.degPerSec(rpm) * (dt / 1000f)) % 360f;
                frameCount++;
            }

            if (armAnimAt >= 0) {
                float u = Motion.on() ? Math.min(1f, (now - armAnimAt) / 1400f) : 1f;   // animations off: the arm lands at once
                float e = armCurve.getInterpolation(u);
                armAngle = armStart + (armTarget - armStart) * e;
                if (u >= 1f) armAnimAt = -1L;
            }

            float sx = getWidth() / 1920f, sy = getHeight() / 1080f;
            c.save();
            c.scale(sx, sy);

            // 1. Static background (wall, lamp pool, crate back & spines, front walnut board, deck plinth, desk)
            c.drawBitmap(bgBmp, 0, 0, bmpPaint);

            // Night cabin spotlight over focused sleeve
            if (nightMode) {
                spotMx.setTranslate(spotX - nightSpotBmp.getWidth() / 2f, 340);
                c.save();
                c.clipRect(90, 318, 1270, 788);
                c.drawBitmap(nightSpotBmp, spotMx, bmpPaint);
                c.restore();
            }

            // 2. Top-left labels & BPM + 4-beat lights next to clock
            c.drawText(L.t("SAAT", "CLOCK"), 96, 54 + 13, tpMono);
            drawBpmSection(c, now);

            // 3. Overview waveform bar above the crate
            drawWaveform(c);

            // 4. Fixed app names + LEDs on the walnut crate front board
            drawCrateBoardLabels(c);

            // 5. Right-side turntable deck (platter, strobe dots, rotating label, tonearm, track info)
            drawDeck(c);

            c.restore();

            if (running() && (playingState || armAnimAt >= 0)) {
                removeCallbacks(tick);
                postDelayed(tick, FRAME_MS);
            }
        }

        private void drawBpmSection(Canvas c, long now) {
            float bx = 560;
            c.drawText("BPM", bx, 54 + 13, tpMono);
            String bpmStr = playingState ? String.format(Locale.ROOT, "%.1f", bpm) : "—";
            tpBpm.setColor(playingState ? BONE : MUTED);
            c.drawText(bpmStr, bx, 134, tpBpm);

            tpMono.setColor(MUTED);
            c.drawText(playingState ? "±0.0%" : "--.-%", bx, 162, tpMono);

            int activeBeat = playingState ? Plak.beat(trackPosMs + (now % 1000), bpm) : -1;
            for (int i = 0; i < 4; i++) {
                float lx = bx + i * 28f, ly = 182;
                boolean on = i == activeBeat;
                int col = on ? (i == 0 ? RED_LAMP : lampColor) : 0x22F3EAD9;
                pFill.setColor(col);
                rf.set(lx, ly, lx + 20, ly + 10);
                c.drawRoundRect(rf, 4, 4, pFill);
            }
        }

        private void drawWaveform(Canvas c) {
            float progress = trackDurationMs > 0 ? Math.max(0f, Math.min(1f, trackPosMs / (float) trackDurationMs)) : 0f;
            float step = WAVE_W / WAVE_N;
            float cy = WAVE_Y + WAVE_H / 2f;
            int playedCol = playingState ? lampColor : 0x44F3EAD9;
            int unplayedCol = 0x2AF3EAD9;
            for (int i = 0; i < WAVE_N; i++) {
                float u = i / (float) WAVE_N;
                float bh = waveBars[i];
                pFill.setColor(u <= progress ? playedCol : unplayedCol);
                float x = WAVE_X + i * step;
                rf.set(x, cy - bh / 2f, x + Math.max(2f, step - 3f), cy + bh / 2f);
                c.drawRoundRect(rf, 1.5f, 1.5f, pFill);
            }
            if (playingState && trackDurationMs > 0) {
                float hx = WAVE_X + progress * WAVE_W;
                pFill.setColor(0xFFFFFFFF);
                c.drawRect(hx - 1.5f, WAVE_Y, hx + 1.5f, WAVE_Y + WAVE_H, pFill);
            }
        }

        private void drawCrateBoardLabels(Canvas c) {
            tpSub.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < crateNames.length && i < crateCenters.length; i++) {
                boolean focused = crateInFocus && i == crateFocus;
                float cx = crateCenters[i];
                // LED above name
                pFill.setColor(focused ? lampColor : 0x2BF3EAD9);
                c.drawCircle(cx, BOARD_Y + 34, focused ? 5f : 3.5f, pFill);
                if (focused) {
                    pFill.setColor(alpha(lampColor, .25f));
                    c.drawCircle(cx, BOARD_Y + 34, 12f, pFill);
                }
                tpSub.setColor(focused ? ACCENT : alpha(BONE, .62f));   // ≥4.5:1 resting (kontrast.py)
                String name = TextUtils.ellipsize(crateNames[i], tpSub, 175, TextUtils.TruncateAt.END).toString();
                c.drawText(name, cx, BOARD_Y + 72, tpSub);
            }
            tpSub.setTextAlign(Paint.Align.LEFT);
        }

        private void drawDeck(Canvas c) {
            // Platter + vinyl + sheen
            c.drawBitmap(platterBmp, PLATTER_CX - platterBmp.getWidth() / 2f, PLATTER_CY - platterBmp.getHeight() / 2f, bmpPaint);

            // Strobe dots around platter edge
            int dots = 54;
            float phase = playingState ? Plak.strobePhase(rpm, 30, frameCount, dots) : 0f;
            float spacing = 360f / dots;
            pFill.setColor(0x66F3EAD9);
            for (int i = 0; i < dots; i++) {
                double a = Math.toRadians(phase + i * spacing);
                float dx = PLATTER_CX + 207f * (float) Math.cos(a);
                float dy = PLATTER_CY + 207f * (float) Math.sin(a);
                c.drawCircle(dx, dy, 1.5f, pFill);
            }

            // Rotating center label (116px)
            c.save();
            c.rotate(labelAngle, PLATTER_CX, PLATTER_CY);
            c.drawBitmap(labelBmp, PLATTER_CX - labelBmp.getWidth() / 2f, PLATTER_CY - labelBmp.getHeight() / 2f, bmpPaint);
            c.restore();

            // Tonearm
            c.save();
            c.rotate(armAngle, PIVOT_X, PIVOT_Y);
            c.drawBitmap(armBmp, PIVOT_X - 60, PIVOT_Y - 80, bmpPaint);
            c.restore();

            // Night cabin red indicator lamp on deck
            if (nightMode) {
                pFill.setColor(RED_LAMP);
                c.drawCircle(DECK_X + 36, DECK_Y + 492, 5, pFill);
                pFill.setColor(alpha(RED_LAMP, .3f));
                c.drawCircle(DECK_X + 36, DECK_Y + 492, 13, pFill);
            }

            // Bottom deck readout strip
            float sx = DECK_X + 32, sy = DECK_Y + 516;
            tpMono.setColor(playingState ? lampColor : MUTED);
            String status = playingState ? L.t("ŞİMDİ ÇALIYOR", "NOW PLAYING") : L.t("KOL DİNLENMEDE", "ARM RESTING");
            c.drawText(status, sx, sy, tpMono);

            // 33⅓ / 45 LEDs on right side of strip
            boolean is45 = playingState && rpm >= Plak.RPM45;
            boolean is33 = playingState && rpm < Plak.RPM45;
            pFill.setColor(is33 ? lampColor : 0x26F3EAD9);
            c.drawCircle(DECK_X + DECK_W - 118, sy - 4, 4, pFill);
            tpMono.setColor(is33 ? BONE : MUTED);
            c.drawText("33⅓", DECK_X + DECK_W - 108, sy, tpMono);

            pFill.setColor(is45 ? lampColor : 0x26F3EAD9);
            c.drawCircle(DECK_X + DECK_W - 60, sy - 4, 4, pFill);
            tpMono.setColor(is45 ? BONE : MUTED);
            c.drawText("45", DECK_X + DECK_W - 50, sy, tpMono);

            // Track title & artist
            String t = trackTitle.isEmpty() ? L.t("Plak seçilmedi", "No record spinning") : trackTitle;
            String a = trackArtist.isEmpty() ? L.t("OK · Videolar", "OK · Videos") : trackArtist;
            tpTitle.setColor(BONE);
            c.drawText(TextUtils.ellipsize(t, tpTitle, DECK_W - 150, TextUtils.TruncateAt.END).toString(), sx, sy + 32, tpTitle);
            tpSub.setColor(MUTED);
            c.drawText(TextUtils.ellipsize(a, tpSub, DECK_W - 150, TextUtils.TruncateAt.END).toString(), sx, sy + 58, tpSub);

            // Time mmss
            tpMono.setTextAlign(Paint.Align.RIGHT);
            tpMono.setColor(BONE);
            String timeStr = trackDurationMs > 0 ? Plak.mmss(trackPosMs) : (playingState ? Plak.mmss(trackPosMs) : "--:--");
            c.drawText(timeStr, DECK_X + DECK_W - 32, sy + 56, tpMono);
            tpMono.setTextAlign(Paint.Align.LEFT);
        }
    }

    // ================================================================== record sleeve app card
    /**
     * A 226 px record sleeve in the walnut crate. Focused: lifts 68 px, flattens to 0°, slides its vinyl
     * record 92 px right and takes a 2 px lamp-colored border + halo. Unfocused: leans ±5° away from focus.
     */
    static final class Sleeve extends View {
        static final float W = 226, H = 226;
        final int index;
        final String pkg, label;
        private final Bitmap coverBmp, vinylBmp;
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint border = line(ACCENT, 2), halo = line(ACCENT, 12);
        private final RectF rf = new RectF(0, 0, W, H);
        private float lift, recordOut, tilt;
        private ValueAnimator sleeveAnim, recordAnim;
        Runnable onFocused;

        Sleeve(Context c, int index, String pkg, String label, Drawable appIcon) {
            super(c);
            this.index = index;
            this.pkg = pkg;
            this.label = label;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            vinylBmp = makeVinylBitmap();
            coverBmp = makeCoverBitmap(c, pkg, label, appIcon);
        }

        void applyPose(int focusIndex, boolean inCrate, boolean animate) {
            float[] pose = Plak.sleeve(index, focusIndex, inCrate);
            float goalTilt = pose[0], goalLift = pose[1], goalOut = pose[2];
            if (!animate) {
                tilt = goalTilt; lift = goalLift; recordOut = goalOut;
                invalidate();
                return;
            }
            if (sleeveAnim != null) sleeveAnim.cancel();
            final float startTilt = tilt, startLift = lift;
            sleeveAnim = ValueAnimator.ofFloat(0f, 1f);
            sleeveAnim.setDuration(550);
            sleeveAnim.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1f));
            sleeveAnim.addUpdateListener(a -> {
                float u = (float) a.getAnimatedValue();
                tilt = startTilt + (goalTilt - startTilt) * u;
                lift = startLift + (goalLift - startLift) * u;
                invalidate();
            });
            sleeveAnim.start();

            if (recordAnim != null) recordAnim.cancel();
            final float startOut = recordOut;
            recordAnim = ValueAnimator.ofFloat(0f, 1f);
            recordAnim.setDuration(700);
            recordAnim.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1f));
            recordAnim.addUpdateListener(a -> {
                float u = (float) a.getAnimatedValue();
                recordOut = startOut + (goalOut - startOut) * u;
                invalidate();
            });
            recordAnim.start();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            c.translate(0, -68f * lift);
            c.rotate(tilt, W / 2f, H);

            // Sliding vinyl record behind sleeve (92 px right + 140 deg rotation)
            if (recordOut > .01f) {
                c.save();
                c.translate(92f * recordOut, 7f);
                c.rotate(140f * recordOut, 106, 106);
                c.drawBitmap(vinylBmp, 0, 0, bmpPaint);
                c.restore();
            }

            // Warm halo + 2 px border when lifted
            if (lift > .02f) {
                halo.setColor(alpha(lampColor, .25f * lift));
                c.drawRoundRect(rf, 8, 8, halo);
            }
            c.drawBitmap(coverBmp, 0, 0, bmpPaint);
            if (lift > .02f) {
                border.setColor(alpha(lampColor, lift));
                c.drawRoundRect(rf, 8, 8, border);
            }
            c.restore();
        }

        private static Bitmap makeVinylBitmap() {
            int sz = 212;
            Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(b);
            float cx = sz / 2f, cy = sz / 2f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(VINYL);
            k.drawCircle(cx, cy, 104, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(GROOVE);
            for (int r = 42; r <= 98; r += 4) k.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(ACCENT);
            k.drawCircle(cx, cy, 34, p);
            p.setColor(VINYL);
            k.drawCircle(cx, cy, 4, p);
            return b;
        }

        private static Bitmap makeCoverBitmap(Context c, String pkg, String label, Drawable icon) {
            int sz = (int) W;
            Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            if ("com.google.android.youtube.tv".equals(pkg)) {
                p.setColor(0xFFB52B23);
                k.drawRoundRect(new RectF(0, 0, sz, sz), 8, 8, p);
                TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp.setTypeface(font(c, "spacegrotesk", 700));
                tp.setTextSize(34);
                tp.setColor(0xFFF3EAD9);
                k.drawText("VIDEO", 18, 178, tp);
                k.drawText("STREAM", 18, 210, tp);
            } else if ("com.google.android.youtube.tvmusic".equals(pkg)) {
                // Die-cut kraft sleeve revealing vinyl center
                p.setColor(0xFF8C6643);
                k.drawRoundRect(new RectF(0, 0, sz, sz), 8, 8, p);
                Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
                clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                k.drawCircle(sz / 2f, sz / 2f, 44, clear);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2);
                p.setColor(0x55F3EAD9);
                k.drawCircle(sz / 2f, sz / 2f, 45, p);
                p.setStyle(Paint.Style.FILL);
            } else if ("com.android.vending".equals(pkg)) {
                p.setColor(0xFF23332C);
                k.drawRoundRect(new RectF(0, 0, sz, sz), 8, 8, p);
                p.setColor(0xFF70A88F);
                for (int y = 36; y < sz - 24; y += 22) {
                    for (int x = 24; x < sz - 24; x += 22) {
                        k.drawCircle(x, y, 4.5f, p);
                    }
                }
            } else if (pkg == null) {
                p.setColor(0xFF26211D);
                k.drawRoundRect(new RectF(0, 0, sz, sz), 8, 8, p);
                p.setColor(0xFFD9CEBC);
                for (int r = 0; r < 3; r++) {
                    for (int col = 0; col < 3; col++) {
                        float rx = 56 + col * 42, ry = 56 + r * 42;
                        k.drawRoundRect(new RectF(rx, ry, rx + 26, ry + 26), 4, 4, p);
                    }
                }
            } else {
                int h = Math.abs(pkg.hashCode());
                int[] bg = {0xFF2E3A47, 0xFF473138, 0xFF2D4036, 0xFF3E3548};
                p.setColor(bg[h % bg.length]);
                k.drawRoundRect(new RectF(0, 0, sz, sz), 8, 8, p);
                TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp.setTypeface(font(c, "playfair", 700));
                tp.setTextSize(32);
                tp.setColor(0xBBF3EAD9);
                // the whole name on the sleeve: smaller type for a long one (down to 22), "…" only past that
                String name = label == null ? "" : label;
                float room = sz - 36;
                float w = tp.measureText(name);
                if (w > room) tp.setTextSize(Math.max(22f, 32f * room / w));
                k.drawText(TextUtils.ellipsize(name, tp, room, TextUtils.TruncateAt.END).toString(), 18, 200, tp);
            }

            // 60px cream hype sticker at top-right (182, 44) holding real app icon or abstract glyph
            float hx = 182, hy = 44;
            p.setColor(BONE);
            k.drawCircle(hx, hy, 30, p);
            if (icon != null) {
                k.save();
                Path clip = new Path();
                clip.addCircle(hx, hy, 22, Path.Direction.CW);
                k.clipPath(clip);
                icon.setBounds((int) (hx - 20), (int) (hy - 20), (int) (hx + 20), (int) (hy + 20));
                icon.draw(k);
                k.restore();
            } else {
                Ufuk.Glyph g = glyph(pkg);
                if (g != null) {
                    Ufuk.GlyphPainter gp = new Ufuk.GlyphPainter();
                    gp.set(g);
                    gp.draw(k, hx, hy, 30, line(0xFF1A120A, 2.2f));
                }
            }
            return b;
        }
    }

    // ================================================================== rubber cue pad
    /** 104×76 rubber cue pad with 2 px group-colored LED border; focused it fills with group color and glows. */
    static final class CuePad extends View {
        static final float W = 104, H = 76;
        final String id, label;
        final int groupColor;
        private final Ufuk.GlyphPainter icon = new Ufuk.GlyphPainter();
        private final Heykel.Icon fallback;
        private final Paint fill = fill(0xFF1B1613), border = line(PAD_AMBER, 2), glow = line(PAD_AMBER, 14);
        private final Paint iconPaint = line(BONE, 1.6f);
        private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF(4, 4, W - 4, H - 4);
        private float t;
        private ValueAnimator anim;

        CuePad(Context c, String id, int heykelIcon, String label, int groupColor) {
            super(c);
            this.id = id;
            this.label = label;
            this.groupColor = groupColor;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Ufuk.Glyph g = glyph(id);
            icon.set(g);
            fallback = g == null ? new Heykel.Icon(c, heykelIcon, BONE) : null;
            if (fallback != null) fallback.layout(0, 0, 24, 24);
            text.setTypeface(font(c, "spacegrotesk", 500));
            text.setTextSize(16);
            text.setTextAlign(Paint.Align.CENTER);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1f : 0f);
                anim.setDuration(250);
                anim.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1f));
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            if (t > .01f) {
                glow.setColor(alpha(groupColor, .28f * t));
                c.drawRoundRect(rf, 12, 12, glow);
            }
            fill.setColor(Ui.lerpColor(0xFF1A1512, groupColor, t));
            c.drawRoundRect(rf, 12, 12, fill);

            border.setColor(alpha(groupColor, .65f + .35f * t));
            c.drawRoundRect(rf, 12, 12, border);

            int fg = Ui.lerpColor(alpha(BONE, .85f), 0xFF1A120A, t);
            if (fallback == null) {
                iconPaint.setColor(fg);
                icon.draw(c, W / 2f, 26, 24, iconPaint);
            } else {
                c.save(); c.translate(W / 2f - 12, 14); fallback.draw(c); c.restore();
            }
            text.setColor(Ui.lerpColor(alpha(BONE, .75f), 0xFF1A120A, t));
            c.drawText(TextUtils.ellipsize(label, text, W - 12, TextUtils.TruncateAt.END).toString(), W / 2f, 62, text);
            c.restore();
        }
    }

    // ================================================================== aluminum ☰ button
    static final class MenuKey extends View {
        static final float W = 80, H = 52;
        private final Paint bg = fill(0xFF282320), rim = line(0x44F3EAD9, 1.5f), stroke = line(BONE, 2.2f);
        private float t;
        private ValueAnimator anim;

        MenuKey(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = ValueAnimator.ofFloat(t, has ? 1f : 0f);
                anim.setDuration(220);
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            bg.setColor(Ui.lerpColor(0xFF282320, 0xFF3E352F, t));
            c.drawRoundRect(new RectF(1, 1, W - 1, H - 1), 10, 10, bg);
            rim.setColor(Ui.lerpColor(0x44F3EAD9, lampColor, t));
            c.drawRoundRect(new RectF(1, 1, W - 1, H - 1), 10, 10, rim);
            stroke.setColor(Ui.lerpColor(BONE, lampColor, t));
            c.drawLine(22, 17, 58, 17, stroke);
            c.drawLine(22, 26, 58, 26, stroke);
            c.drawLine(22, 35, 58, 35, stroke);
            c.restore();
        }
    }

    // ================================================================== weather readout
    static final class Weather extends LinearLayout {
        private final TextView temp, desc;
        private final TextView[] day = new TextView[3], val = new TextView[3];

        Weather(Context c) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(Gravity.END);
            temp = text(c, "spacegrotesk", 300, 84, BONE, -.02f);
            temp.setText("--°");
            addView(temp, new LayoutParams(-2, -2));

            desc = text(c, "spacegrotesk", 400, 18, MUTED, .04f);
            LayoutParams dl = new LayoutParams(-2, -2);
            dl.topMargin = Ui.px(6);
            addView(desc, dl);

            LinearLayout row = new LinearLayout(c);
            for (int i = 0; i < 3; i++) {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(VERTICAL);
                col.setGravity(Gravity.END);
                day[i] = text(c, "jetbrainsmono", 400, 13, MUTED, .14f);
                day[i].setText("--");
                col.addView(day[i], new LayoutParams(-2, -2));   // its own width: a vertical column would give it the width of "16°" and cut "Tomorrow"
                val[i] = text(c, "jetbrainsmono", 400, 18, BONE, 0);
                val[i].setText("--°");
                LayoutParams vl = new LayoutParams(-2, -2);
                vl.topMargin = Ui.px(4);
                col.addView(val[i], vl);
                LayoutParams cl = new LayoutParams(-2, -2);
                if (i > 0) cl.leftMargin = Ui.px(28);
                row.addView(col, cl);
            }
            LayoutParams rl = new LayoutParams(-2, -2);
            rl.topMargin = Ui.px(12);
            addView(row, rl);
        }

        void setNow(String t, String d) {
            temp.setText(t);
            if (d != null && !d.isEmpty()) d = d.substring(0, 1).toUpperCase(L.locale()) + d.substring(1);
            desc.setText(d);
        }

        void setDays(String[][] f) {
            for (int i = 0; i < 3 && i + 1 < f.length; i++) {
                day[i].setText(f[i + 1][0].toUpperCase(L.locale()));
                val[i].setText(f[i + 1][1]);
            }
        }
    }
}
