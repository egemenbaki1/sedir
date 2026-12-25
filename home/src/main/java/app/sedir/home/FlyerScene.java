package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Custom Canvas views for the "flyer" skeleton (Risograph / photocopied 90s night flyer).
 * {@link Poster} draws the paper, 15-degree halftone gradient circle, 8 fps grain jitter, giant Anton clock,
 * date block, taped alarm note, tilted weather & music cassette boxes, dotted room route map, and bottom info band.
 * {@link RoomCol} draws each app column with misregistration settle, reverse-print ink fill, and "ŞİMDİ" sticker.
 * {@link BandKey} draws each dock key with a hand-drawn marker loop on focus.
 * {@link MenuStamp} draws the tilted ☰ MENÜ stamp in the top-right corner.
 */
final class FlyerScene {
    private FlyerScene() { }

    // ------------------------------------------------------------------ fonts
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    static Typeface font(Context c, String name, int weight) {
        String key = name + "@" + weight;
        Typeface t = FONTS.get(key);
        if (t != null) return t;
        try {
            if ("jetbrainsmono".equals(name)) {
                t = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf")
                        .setFontVariationSettings("'wght' " + weight).build();
            } else {
                t = Typeface.createFromAsset(c.getAssets(), "fonts/" + name + ".ttf");
            }
        } catch (Exception e) {
            t = null;
        }
        if (t == null) t = name.contains("mono") ? Typeface.MONOSPACE : Typeface.DEFAULT;
        FONTS.put(key, t);
        return t;
    }

    static int alpha(int c, float a) {
        return (Math.round(Math.max(0f, Math.min(1f, a)) * 255) << 24) | (c & 0x00FFFFFF);
    }

    private static Paint strokePaint(int color, float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
        return p;
    }

    /** 8x8 halftone dot shader used for frame drop shadows. */
    private static BitmapShader makeDotShadowShader(int color) {
        int sz = Math.max(4, Ui.px(8));
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        float r = sz * 0.24f;
        c.drawCircle(sz * 0.25f, sz * 0.25f, r, p);
        c.drawCircle(sz * 0.75f, sz * 0.75f, r, p);
        return new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    /** Draw a translucent piece of masking tape with slightly jagged ends. */
    private static void drawTape(Canvas canvas, float cx, float cy, float w, float h, float angleDeg, Paint paint) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        float hw = w * 0.5f, hh = h * 0.5f;
        Path path = new Path();
        path.moveTo(-hw, -hh);
        path.lineTo(hw, -hh);
        path.lineTo(hw - h * 0.15f, -hh * 0.3f);
        path.lineTo(hw, hh * 0.3f);
        path.lineTo(hw - h * 0.1f, hh);
        path.lineTo(-hw, hh);
        path.lineTo(-hw + h * 0.12f, hh * 0.2f);
        path.lineTo(-hw, -hh * 0.4f);
        path.close();
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    // ================================================================== Poster (full-screen Canvas)
    static final class Poster extends View {
        private boolean photoBackground;

        void setPhotoBackground(boolean photo) {
            if (photoBackground == photo) return;
            photoBackground = photo;
            invalidate();
        }

        private static final long GRAIN_INTERVAL_MS = 125L; // 8 fps
        private int pairIdx = 0;
        private boolean active = false, focused = true, visible = true;

        // Data
        private String clockText = "00:00";
        private String dateText = "";
        private int hourOfDay = 22;
        private String issueNum = "001";
        private String cityLine = L.t("SALON KATI", "MAIN FLOOR");
        private String alarmTime = null; // non-null when alarmSoon

        private String wxTemp = "--°";
        private String wxCond = "";
        private final String[] foreDay = {"--", "--", "--"};
        private final String[] foreTemp = {"--°", "--°", "--°"};

        private boolean musicPlaying = false;
        private String musicTitle = "";
        private String musicArtist = "";
        private long musicStartMs = 0L;

        private int focusedRoom = 0;
        private float[] roomCenters = {244, 588, 932, 1276, 1620};
        private float[] bandDividers = {};

        // Pre-rendered bitmaps & shaders
        private Bitmap grainBmp;
        private BitmapShader grainShader;
        private final Matrix grainMatrix = new Matrix();
        private final Paint grainPaint = new Paint();

        private Bitmap dustBmp;
        private Bitmap halftoneBmp;
        private int halftonePair = -1;

        private Bitmap clockBmp;
        private String cachedClock = "";
        private int cachedClockPair = -1;

        // Reusable paints & geometry
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaintEllip = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mapPath = new Path();
        private final RectF rf = new RectF();
        private final Rect srcRect = new Rect();
        private final Rect dstRect = new Rect();
        private final Random rng = new Random(49L);

        private final Typeface anton;
        private final Typeface caveat;
        private final Typeface mono700;
        private final Typeface mono800;

        private final Runnable ticker = new Runnable() {
            @Override public void run() {
                if (!running()) return;
                grainMatrix.setTranslate(rng.nextInt(240) * Ui.s, rng.nextInt(240) * Ui.s);
                if (grainShader != null) grainShader.setLocalMatrix(grainMatrix);
                invalidate();
                postDelayed(this, GRAIN_INTERVAL_MS);
            }
        };

        Poster(Context c) {
            super(c);
            anton = font(c, "anton", 400);
            caveat = font(c, "caveatbrush", 400);
            mono700 = font(c, "jetbrainsmono", 700);
            mono800 = font(c, "jetbrainsmono", 800);

            dashPaint.setStyle(Paint.Style.STROKE);
            dashPaint.setStrokeWidth(Math.max(1f, Ui.px(3)));
            dashPaint.setPathEffect(new DashPathEffect(new float[]{Ui.px(10), Ui.px(8)}, 0));

            initGrainAndDust();
        }

        private void initGrainAndDust() {
            int gSz = 240;
            grainBmp = Bitmap.createBitmap(gSz, gSz, Bitmap.Config.ARGB_8888);
            int[] px = new int[gSz * gSz];
            Random r = new Random(1994L);
            for (int i = 0; i < px.length; i++) {
                int v = r.nextInt(256);
                int a = v > 190 ? 18 : (v < 65 ? 14 : 0);
                int c = v > 128 ? 0xFF : 0x00;
                px[i] = (a << 24) | (c << 16) | (c << 8) | c;
            }
            grainBmp.setPixels(px, 0, gSz, 0, 0, gSz, gSz);
            grainShader = new BitmapShader(grainBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            grainPaint.setShader(grainShader);

            // Static dust/speckle bitmap (960x540, drawn 2x)
            dustBmp = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888);
            Canvas dc = new Canvas(dustBmp);
            Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int i = 0; i < 140; i++) {
                dp.setColor(i % 3 == 0 ? 0x22FFFFFF : 0x18000000);
                float x = r.nextFloat() * 960f;
                float y = r.nextFloat() * 540f;
                float rad = 0.6f + r.nextFloat() * 1.1f;
                dc.drawCircle(x, y, rad, dp);
            }
        }

        private void ensureHalftone(int pair) {
            if (halftonePair == pair && halftoneBmp != null) return;
            halftonePair = pair;
            int[] k = Flyer.pair(pair);
            int sz = 600;
            if (halftoneBmp == null) {
                halftoneBmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
            } else {
                halftoneBmp.eraseColor(0);
            }
            Canvas hc = new Canvas(halftoneBmp);
            Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
            hp.setColor(k[Flyer.A]);
            float cx = sz * 0.5f, cy = sz * 0.5f, maxR = sz * 0.48f;
            float step = 18f;
            double rad = Math.toRadians(15.0);
            float cos = (float) Math.cos(rad), sin = (float) Math.sin(rad);
            for (float gy = -sz; gy <= sz; gy += step) {
                for (float gx = -sz; gx <= sz; gx += step) {
                    float px = cx + gx * cos - gy * sin;
                    float py = cy + gx * sin + gy * cos;
                    float dist = (float) Math.hypot(px - cx, py - cy);
                    if (dist > maxR) continue;
                    float norm = 1f - (dist / maxR);
                    float dotR = 1.2f + norm * 6.8f;
                    hp.setAlpha(Math.round(140 + 95 * norm));
                    hc.drawCircle(px, py, dotR, hp);
                }
            }
        }

        private void ensureClockBitmap(int pair) {
            if (cachedClockPair == pair && clockText.equals(cachedClock) && clockBmp != null) return;
            cachedClockPair = pair;
            cachedClock = clockText;
            int[] k = Flyer.pair(pair);
            int w = Math.max(1, Ui.px(920)), h = Math.max(1, Ui.px(440));
            if (clockBmp != null && (clockBmp.getWidth() != w || clockBmp.getHeight() != h)) {
                clockBmp.recycle();
                clockBmp = null;
            }
            if (clockBmp == null) clockBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            else clockBmp.eraseColor(0);

            Canvas cc = new Canvas(clockBmp);
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setTypeface(anton);
            tp.setTextSize(Ui.px(430));
            tp.setLetterSpacing(-0.02f);

            float baseline = Ui.px(372);
            // Shifted ink A layer
            tp.setColor(alpha(k[Flyer.A], 0.82f));
            cc.drawText(clockText, Ui.px(8), baseline - Ui.px(5), tp);
            // Main ink B layer
            tp.setColor(k[Flyer.B]);
            cc.drawText(clockText, 0, baseline, tp);
        }

        void setPair(int pair) {
            if (this.pairIdx == pair) return;
            this.pairIdx = pair;
            invalidate();
        }

        int getPair() { return pairIdx; }

        void setActive(boolean on) {
            if (this.active == on) return;
            this.active = on;
            kick();
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; kick(); }
        @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); visible = vis == VISIBLE; kick(); }

        private boolean running() { return active && focused && visible && isAttachedToWindow() && Motion.on(); }

        /** One grain ticker at most: drop any pending run, restart only while the poster is on screen. */
        private void kick() {
            removeCallbacks(ticker);
            if (running()) post(ticker);
        }

        void setTime(String clock, String date, int hour, int dayOfYear, String alarmHm) {
            this.clockText = clock != null ? clock : "00:00";
            this.dateText = date != null ? date : "";
            this.hourOfDay = hour;
            this.issueNum = Flyer.issue(dayOfYear);
            this.alarmTime = alarmHm;
            invalidate();
        }

        void setWeather(String temp, String condCity, String[][] forecast) {
            this.wxTemp = (temp != null && !temp.isEmpty()) ? temp : "--°";
            this.wxCond = condCity != null ? condCity : "";
            if (!Weather.city.isEmpty()) {
                this.cityLine = Weather.city.toUpperCase(L.locale()) + " · SALON KATI";
            }
            if (forecast != null) {
                for (int i = 0; i < 3 && i + 1 < forecast.length; i++) {
                    foreDay[i] = forecast[i + 1][0];
                    foreTemp[i] = forecast[i + 1][1];
                }
            }
            invalidate();
        }

        void setMusic(boolean playing, String title, String artist) {
            boolean wasPlaying = this.musicPlaying;
            this.musicPlaying = playing;
            this.musicTitle = title != null ? title : "";
            this.musicArtist = artist != null ? artist : "";
            if (playing && !wasPlaying) musicStartMs = SystemClock.uptimeMillis();
            invalidate();
        }

        void setFocusedRoom(int index) {
            if (this.focusedRoom == index) return;
            this.focusedRoom = index;
            invalidate();
        }

        void setRoomCenters(float[] centers) {
            if (centers != null && centers.length > 0) {
                this.roomCenters = centers;
                invalidate();
            }
        }

        void setBandDividers(float[] xs) {
            this.bandDividers = xs != null ? xs : new float[0];
            invalidate();
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(ticker);
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int[] k = Flyer.pair(pairIdx);
            int paper = k[Flyer.PAPER];
            int paper2 = k[Flyer.PAPER2];
            int inkA = k[Flyer.A];
            int inkB = k[Flyer.B];

            // 1. Paper background
            // Light paper needs more opacity to keep dark ink legible over a night photo.
            float opacity = android.graphics.Color.luminance(paper) > .5f ? .72f : .63f;
            canvas.drawColor(photoBackground ? alpha(paper, opacity) : paper);

            // 2. Halftone dot gradient circle behind/beside clock
            ensureHalftone(pairIdx);
            if (halftoneBmp != null) {
                srcRect.set(0, 0, halftoneBmp.getWidth(), halftoneBmp.getHeight());
                dstRect.set(Ui.px(560), Ui.px(56), Ui.px(1160), Ui.px(656));
                canvas.drawBitmap(halftoneBmp, srcRect, dstRect, null);
            }

            // 3. Static dust spots
            if (dustBmp != null) {
                srcRect.set(0, 0, dustBmp.getWidth(), dustBmp.getHeight());
                dstRect.set(0, 0, getWidth(), getHeight());
                canvas.drawBitmap(dustBmp, srcRect, dstRect, null);
            }

            // 4. Top header (y = 44)
            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(20));
            textPaint.setLetterSpacing(0.14f);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(inkB);
            canvas.drawText(L.t("SEDİR SES SİSTEMİ SUNAR", "SEDIR SOUND SYSTEM PRESENTS"), Ui.px(56), Ui.px(56), textPaint);

            textPaint.setTypeface(mono700);
            textPaint.setColor(inkB);
            canvas.drawText(L.t("SAYI ", "ISSUE ") + issueNum + "  ·  " + cityLine, Ui.px(520), Ui.px(56), textPaint);

            // Thin header rule
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(2)));
            linePaint.setColor(alpha(inkB, 0.35f));
            canvas.drawLine(Ui.px(56), Ui.px(74), Ui.px(1720), Ui.px(74), linePaint);

            // 5. Giant Anton clock (x = 56, y = 88)
            ensureClockBitmap(pairIdx);
            if (clockBmp != null) {
                canvas.drawBitmap(clockBmp, Ui.px(56), Ui.px(88), null);
            }

            // 6. Date block (y = 466..620)
            int dp = Flyer.dayPart(hourOfDay);
            String eyebrow = dp == Flyer.AFTER_MIDNIGHT ? L.t("GECE YARISINI GEÇTİ ·", "PAST MIDNIGHT ·")
                    : dp == Flyer.TODAY ? L.t("BUGÜN ·", "TODAY ·")
                    : L.t("BU GECE ·", "TONIGHT ·");
            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(22));
            textPaint.setLetterSpacing(0.12f);
            textPaint.setColor(inkB);
            canvas.drawText(eyebrow, Ui.px(56), Ui.px(492), textPaint);

            textPaint.setTypeface(anton);
            textPaint.setTextSize(Ui.px(86));
            textPaint.setLetterSpacing(0f);
            textPaint.setColor(alpha(inkA, 0.85f));
            canvas.drawText(dateText, Ui.px(60), Ui.px(568), textPaint);
            textPaint.setColor(inkB);
            canvas.drawText(dateText, Ui.px(56), Ui.px(572), textPaint);

            textPaint.setTypeface(mono700);
            textPaint.setTextSize(Ui.px(20));
            textPaint.setLetterSpacing(0.1f);
            textPaint.setColor(inkB);
            canvas.drawText(L.t("KAPILAR 22.00 / SABAHA KADAR / GİRİŞ SERBEST", "DOORS 22.00 / TILL SUNRISE / FREE ENTRY"), Ui.px(56), Ui.px(608), textPaint);

            // "SABAHA KADAR" stamp after midnight, tucked between clock and music
            if (dp == Flyer.AFTER_MIDNIGHT) {
                drawRubberStamp(canvas, L.t("SABAHA KADAR", "TILL SUNRISE"), Ui.px(1080), Ui.px(500), -7f, inkA);
            }

            // 7. Taped handwritten alarm note when alarm is soon
            if (alarmTime != null && !alarmTime.isEmpty()) {
                drawAlarmNote(canvas, alarmTime, paper2, inkA, inkB);
            }

            // 8. Tilted (-2°) Weather box (x = 1318, y = 140, 530x236)
            drawWeatherBox(canvas, paper2, inkA, inkB);

            // 9. Tilted (+1.4°) Music cassette label box (x = 1342, y = 415, 500x165)
            drawMusicBox(canvas, paper2, inkA, inkB);

            // 10. Dotted route map strip (y = 646)
            drawMapStrip(canvas, paper, inkA, inkB);

            // 11. Bottom full-width ink info band (y = 930..1080)
            drawInfoBand(canvas, k);

            // 12. Subtle 8fps grain jitter overlay
            if (grainShader != null) {
                canvas.drawRect(0, 0, getWidth(), getHeight(), grainPaint);
            }
        }

        private void drawRubberStamp(Canvas canvas, String label, float cx, float cy, float angle, int color) {
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(angle);
            textPaint.setTypeface(anton);
            textPaint.setTextSize(Ui.px(28));
            textPaint.setLetterSpacing(0.08f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            float tw = textPaint.measureText(label);
            float padX = Ui.px(16), padY = Ui.px(10);
            rf.set(-tw * 0.5f - padX, -Ui.px(22) - padY, tw * 0.5f + padX, Ui.px(6) + padY);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(3)));
            linePaint.setColor(alpha(color, 0.88f));
            canvas.drawRect(rf, linePaint);
            textPaint.setColor(alpha(color, 0.92f));
            canvas.drawText(label, 0, 0, textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.restore();
        }

        private void drawAlarmNote(Canvas canvas, String hm, int paper2, int inkA, int inkB) {
            float x = Ui.px(910), y = Ui.px(445), w = Ui.px(340), h = Ui.px(92);
            canvas.save();
            canvas.translate(x + w * 0.5f, y + h * 0.5f);
            canvas.rotate(-3f);
            rf.set(-w * 0.5f, -h * 0.5f, w * 0.5f, h * 0.5f);
            // Offset shadow
            fillPaint.setColor(alpha(inkA, 0.35f));
            canvas.drawRect(rf.left + Ui.px(6), rf.top + Ui.px(6), rf.right + Ui.px(6), rf.bottom + Ui.px(6), fillPaint);
            // Note paper
            fillPaint.setColor(paper2);
            canvas.drawRect(rf, fillPaint);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(3)));
            linePaint.setColor(inkB);
            canvas.drawRect(rf, linePaint);

            tapePaint.setColor(alpha(inkA, 0.45f));
            drawTape(canvas, 0, rf.top, Ui.px(88), Ui.px(22), 2f, tapePaint);

            textPaint.setTypeface(caveat);
            textPaint.setTextSize(Ui.px(38));
            textPaint.setLetterSpacing(0.01f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(inkB);
            canvas.drawText("unutma! " + hm + " alarm", 0, Ui.px(12), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.restore();
        }

        private void drawWeatherBox(Canvas canvas, int paper2, int inkA, int inkB) {
            float x = Ui.px(1318), y = Ui.px(140), w = Ui.px(530), h = Ui.px(236);
            canvas.save();
            canvas.translate(x + w * 0.5f, y + h * 0.5f);
            canvas.rotate(-2f);
            float l = -w * 0.5f, t = -h * 0.5f, r = w * 0.5f, b = h * 0.5f;

            // Offset shadow
            fillPaint.setColor(alpha(inkA, 0.35f));
            canvas.drawRect(l + Ui.px(10), t + Ui.px(10), r + Ui.px(10), b + Ui.px(10), fillPaint);

            // Paper2 box + 4px ink border
            fillPaint.setColor(paper2);
            canvas.drawRect(l, t, r, b, fillPaint);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(4)));
            linePaint.setColor(inkB);
            canvas.drawRect(l, t, r, b, linePaint);

            // Reverse-print "HAVA" tab sticking out top
            fillPaint.setColor(inkB);
            canvas.drawRect(l + Ui.px(18), t - Ui.px(26), l + Ui.px(110), t, fillPaint);
            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(18));
            textPaint.setLetterSpacing(0.12f);
            textPaint.setColor(paper2);
            canvas.drawText(L.t("HAVA", "WEATHER"), l + Ui.px(32), t - Ui.px(6), textPaint);

            // Two tape pieces
            tapePaint.setColor(alpha(inkA, 0.4f));
            drawTape(canvas, r - Ui.px(50), t, Ui.px(74), Ui.px(20), 22f, tapePaint);
            drawTape(canvas, l + Ui.px(160), b, Ui.px(66), Ui.px(18), -12f, tapePaint);

            // 150px Anton temperature
            textPaint.setTypeface(anton);
            textPaint.setTextSize(Ui.px(150));
            textPaint.setLetterSpacing(-0.02f);
            textPaint.setColor(inkB);
            canvas.drawText(wxTemp, l + Ui.px(22), t + Ui.px(148), textPaint);

            // Condition + city
            String cond = wxCond.isEmpty() ? L.t("HAVA DURUMU", "WEATHER") : wxCond.toUpperCase(L.locale());
            textPaintEllip.setTypeface(mono800);
            textPaintEllip.setTextSize(Ui.px(19));
            textPaintEllip.setLetterSpacing(0.06f);
            textPaintEllip.setColor(inkB);
            CharSequence clippedCond = TextUtils.ellipsize(cond, textPaintEllip, Ui.px(260), TextUtils.TruncateAt.END);
            canvas.drawText(clippedCond, 0, clippedCond.length(), l + Ui.px(236), t + Ui.px(62), textPaintEllip);

            // Divider line
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(2)));
            linePaint.setColor(alpha(inkB, 0.3f));
            canvas.drawLine(l + Ui.px(236), t + Ui.px(84), r - Ui.px(20), t + Ui.px(84), linePaint);

            // 3-day strip
            for (int i = 0; i < 3; i++) {
                float fx = l + Ui.px(236 + i * 92);
                textPaint.setTypeface(mono700);
                textPaint.setTextSize(Ui.px(16));
                textPaint.setLetterSpacing(0.06f);
                textPaint.setColor(alpha(inkB, 0.72f));
                canvas.drawText(foreDay[i], fx, t + Ui.px(116), textPaint);

                textPaint.setTypeface(anton);
                textPaint.setTextSize(Ui.px(32));
                textPaint.setLetterSpacing(0f);
                textPaint.setColor(inkB);
                canvas.drawText(foreTemp[i], fx, t + Ui.px(156), textPaint);
            }

            // Bottom subtle bar
            textPaint.setTypeface(mono700);
            textPaint.setTextSize(Ui.px(15));
            textPaint.setLetterSpacing(0.1f);
            textPaint.setColor(alpha(inkB, 0.8f));   // 0.65 was 4.2:1 (kontrast.py)
            canvas.drawText("3 GÜNLÜK TAHMİN", l + Ui.px(24), b - Ui.px(20), textPaint);

            canvas.restore();
        }

        private void drawMusicBox(Canvas canvas, int paper2, int inkA, int inkB) {
            float x = Ui.px(1342), y = Ui.px(415), w = Ui.px(500), h = Ui.px(165);
            canvas.save();
            canvas.translate(x + w * 0.5f, y + h * 0.5f);
            canvas.rotate(1.4f);
            float l = -w * 0.5f, t = -h * 0.5f, r = w * 0.5f, b = h * 0.5f;

            // Offset shadow
            fillPaint.setColor(alpha(inkA, 0.35f));
            canvas.drawRect(l + Ui.px(8), t + Ui.px(8), r + Ui.px(8), b + Ui.px(8), fillPaint);

            // Paper2 box + 4px border
            fillPaint.setColor(paper2);
            canvas.drawRect(l, t, r, b, fillPaint);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(4)));
            linePaint.setColor(inkB);
            canvas.drawRect(l, t, r, b, linePaint);

            // Reverse-print "KASET" tab
            // sized to its word (a fixed 106 px left the "B" outside it) and lifted clear of the YouTube window, which
            // reaches a few px above the card
            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(17));
            textPaint.setLetterSpacing(0.12f);
            String tab = L.t("KASET · B", "TAPE · B");
            float tabW = textPaint.measureText(tab) + Ui.px(20);
            fillPaint.setColor(inkB);
            canvas.drawRect(l + Ui.px(18), t - Ui.px(30), l + Ui.px(18) + tabW, t - Ui.px(6), fillPaint);
            textPaint.setColor(paper2);
            canvas.drawText(tab, l + Ui.px(28), t - Ui.px(11), textPaint);

            tapePaint.setColor(alpha(inkA, 0.42f));
            drawTape(canvas, r - Ui.px(56), t, Ui.px(70), Ui.px(18), -18f, tapePaint);

            if (musicPlaying) {
                textPaint.setTypeface(mono800);
                textPaint.setTextSize(Ui.px(16));
                textPaint.setLetterSpacing(0.12f);
                textPaint.setColor(inkB);
                canvas.drawText("● ŞİMDİ ÇALIYOR", l + Ui.px(20), t + Ui.px(32), textPaint);

                textPaintEllip.setTypeface(anton);
                textPaintEllip.setTextSize(Ui.px(44));
                textPaintEllip.setLetterSpacing(0f);
                textPaintEllip.setColor(inkB);
                String tStr = musicTitle.isEmpty() ? L.t("MÜZİK", "MUSIC") : musicTitle.toUpperCase(L.locale());
                CharSequence ct = TextUtils.ellipsize(tStr, textPaintEllip, w - Ui.px(44), TextUtils.TruncateAt.END);
                canvas.drawText(ct, 0, ct.length(), l + Ui.px(20), t + Ui.px(88), textPaintEllip);

                textPaintEllip.setTypeface(mono700);
                textPaintEllip.setTextSize(Ui.px(18));
                textPaintEllip.setLetterSpacing(0.05f);
                String sub = (musicArtist.isEmpty() ? "" : musicArtist + " · ") + Flyer.BPM + " BPM";
                CharSequence cs = TextUtils.ellipsize(sub, textPaintEllip, w - Ui.px(160), TextUtils.TruncateAt.END);
                canvas.drawText(cs, 0, cs.length(), l + Ui.px(20), b - Ui.px(24), textPaintEllip);

                // 4 stepping beat squares
                int activeBeat = Flyer.beat(SystemClock.uptimeMillis() - musicStartMs, Flyer.BPM);
                for (int i = 0; i < 4; i++) {
                    float bx = r - Ui.px(120 - i * 26), by = b - Ui.px(40), bs = Ui.px(18);
                    if (i == activeBeat) {
                        fillPaint.setColor(inkA);
                        canvas.drawRect(bx, by, bx + bs, by + bs, fillPaint);
                    }
                    linePaint.setStrokeWidth(Math.max(1f, Ui.px(2.5f)));
                    linePaint.setColor(inkB);
                    canvas.drawRect(bx, by, bx + bs, by + bs, linePaint);
                }
            } else {
                textPaint.setTypeface(anton);
                textPaint.setTextSize(Ui.px(36));
                textPaint.setLetterSpacing(0f);
                textPaint.setColor(inkB);
                canvas.drawText("YouTube", l + Ui.px(20), t + Ui.px(66), textPaint);

                textPaint.setTypeface(mono700);
                textPaint.setTextSize(Ui.px(17));
                textPaint.setLetterSpacing(0.06f);
                textPaint.setColor(alpha(inkB, 0.78f));
                canvas.drawText(L.t("OK · Videolar", "OK · Videos"), l + Ui.px(20), b - Ui.px(26), textPaint);

                drawRubberStamp(canvas, L.t("SESSİZ", "SILENT"), r - Ui.px(84), t + Ui.px(52), -8f, inkA);
            }

            canvas.restore();
        }

        private void drawMapStrip(Canvas canvas, int paper, int inkA, int inkB) {
            float y = Ui.px(652);
            dashPaint.setColor(alpha(inkB, 0.65f));
            mapPath.reset();
            if (roomCenters.length > 0) {
                mapPath.moveTo(Ui.px(roomCenters[0]), y);
                for (int i = 1; i < roomCenters.length; i++) {
                    float prevX = Ui.px(roomCenters[i - 1]);
                    float nextX = Ui.px(roomCenters[i]);
                    float midX = (prevX + nextX) * 0.5f;
                    float arcY = y + (i % 2 == 0 ? -Ui.px(8) : Ui.px(8));
                    mapPath.quadTo(midX, arcY, nextX, y);
                }
                canvas.drawPath(mapPath, dashPaint);
            }

            for (int i = 0; i < roomCenters.length; i++) {
                float cx = Ui.px(roomCenters[i]);
                if (i == focusedRoom) {
                    fillPaint.setColor(inkA);
                    canvas.drawCircle(cx, y, Ui.px(12), fillPaint);
                    fillPaint.setColor(inkB);
                    canvas.drawCircle(cx, y, Ui.px(5), fillPaint);
                } else {
                    float s = Ui.px(6);
                    fillPaint.setColor(paper);
                    canvas.drawRect(cx - s, y - s, cx + s, y + s, fillPaint);
                    linePaint.setStyle(Paint.Style.STROKE);
                    linePaint.setStrokeWidth(Math.max(1f, Ui.px(2.5f)));
                    linePaint.setColor(inkB);
                    canvas.drawRect(cx - s, y - s, cx + s, y + s, linePaint);
                }
            }

            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(16));
            textPaint.setLetterSpacing(0.14f);
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setColor(inkB);
            canvas.drawText(L.t("HARİTA · ", "MAP · ") + roomCenters.length + L.t(" ODA", " ROOMS"), Ui.px(1848), y - Ui.px(12), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawInfoBand(Canvas canvas, int[] k) {
            float top = Ui.px(930);
            // Thin A ink misregistration strip along top edge
            fillPaint.setColor(k[Flyer.A]);
            canvas.drawRect(0, top - Ui.px(4), getWidth(), top, fillPaint);

            // Full-width ink band
            fillPaint.setColor(k[Flyer.BAND]);
            canvas.drawRect(0, top, getWidth(), getHeight(), fillPaint);

            // Top info line inside band
            textPaint.setTypeface(mono700);
            textPaint.setTextSize(Ui.px(15));
            textPaint.setLetterSpacing(0.18f);
            textPaint.setColor(alpha(k[Flyer.BAND_TEXT], 0.72f));
            canvas.drawText("0 800 SEDİR 00  ·  PROGRAM AKIŞI", Ui.px(56), top + Ui.px(26), textPaint);

            // Slanted "/" Anton dividers between dock key groups
            textPaint.setTypeface(anton);
            textPaint.setTextSize(Ui.px(34));
            textPaint.setLetterSpacing(0f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(alpha(k[Flyer.BAND_TEXT], 0.45f));
            for (float x : bandDividers) {
                canvas.drawText("/", x, Ui.px(1018), textPaint);
            }
            textPaint.setTextAlign(Paint.Align.LEFT);
        }
    }

    // ================================================================== RoomCol (5+1 app columns)
    static final class RoomCol extends View {
        static final int W = 344, H = 228;

        private final int roomIndex;
        private final String roomLabel;
        private final String pkg;
        private final String appName;
        private final Drawable appIcon;
        private final Ufuk.Glyph glyph;
        private final float stickerAngle;

        private int pairIdx = 0;
        private float focusT = 0f;
        private long animStart = 0L;
        private boolean targetFocus = false;
        private boolean animating = false;

        private final Typeface anton;
        private final Typeface mono700;
        private final Typeface mono800;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint ellipPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path glyphPath = new Path();
        private final Matrix glyphMatrix = new Matrix();
        private int cachedShadowPair = -1;
        private BitmapShader dotShader;

        Runnable onFocused;

        RoomCol(Context c, int roomIndex, String pkg, String label, Drawable icon) {
            super(c);
            this.roomIndex = roomIndex;
            this.roomLabel = roomIndex < 4 ? L.t("ODA ", "ROOM ") + (roomIndex + 1) : L.t("ARKA ODA", "BACK ROOM");
            this.pkg = pkg;
            this.appName = (label != null ? label : "").toUpperCase(L.locale());
            this.appIcon = icon;
            this.glyph = Ufuk.glyph(pkg == null ? "apps" : pkg);
            float[] angles = {8f, -6f, 11f, -9f, 6f};
            this.stickerAngle = angles[roomIndex % angles.length];

            anton = font(c, "anton", 400);
            mono700 = font(c, "jetbrainsmono", 700);
            mono800 = font(c, "jetbrainsmono", 800);

            setFocusable(true);
            setFocusableInTouchMode(true);
            setOnFocusChangeListener((v, has) -> {
                targetFocus = has;
                animStart = SystemClock.uptimeMillis();
                animating = true;
                invalidate();
                if (has && onFocused != null) onFocused.run();
            });
        }

        void setPair(int pair) {
            if (this.pairIdx == pair) return;
            this.pairIdx = pair;
            invalidate();
        }

        private void stepAnim() {
            if (!animating) return;
            long elapsed = SystemClock.uptimeMillis() - animStart;
            float dur = 200f;
            float p = Math.min(1f, elapsed / dur);
            focusT = targetFocus ? p : (1f - p);
            if (p >= 1f) {
                focusT = targetFocus ? 1f : 0f;
                animating = false;
            } else {
                postInvalidateOnAnimation();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            stepAnim();
            int[] k = Flyer.pair(pairIdx);
            int paper = k[Flyer.PAPER];
            int paper2 = k[Flyer.PAPER2];
            int inkA = k[Flyer.A];
            int inkB = k[Flyer.B];

            float pad = Ui.px(12);
            float colW = getWidth() - pad;

            // Top rule line
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(3)));
            linePaint.setColor(inkB);
            canvas.drawLine(0, Ui.px(4), colW, Ui.px(4), linePaint);

            // Room label ("ODA 1".."ARKA ODA")
            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(17));
            textPaint.setLetterSpacing(0.12f);
            textPaint.setColor(inkB);
            canvas.drawText(roomLabel, 0, Ui.px(30), textPaint);

            // 92x92 icon frame with 10px halftone dot shadow
            float boxX = 0, boxY = Ui.px(42), boxSz = Ui.px(92);
            float sh = Ui.px(10);
            if (cachedShadowPair != pairIdx || dotShader == null) {
                cachedShadowPair = pairIdx;
                dotShader = makeDotShadowShader(inkB);
            }
            shadowPaint.setShader(dotShader);
            canvas.drawRect(boxX + sh, boxY + sh, boxX + boxSz + sh, boxY + boxSz + sh, shadowPaint);

            // Icon stamp pulse (180ms: 1.06 -> 1)
            float stampT = Math.min(1f, focusT / 0.9f);
            float iconScale = targetFocus && stampT < 1f ? (1f + 0.06f * (1f - stampT)) : 1f;
            canvas.save();
            canvas.scale(iconScale, iconScale, boxX + boxSz * 0.5f, boxY + boxSz * 0.5f);

            fillPaint.setColor(focusT > 0.1f ? inkA : paper2);
            canvas.drawRect(boxX, boxY, boxX + boxSz, boxY + boxSz, fillPaint);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(4)));
            linePaint.setColor(inkB);
            canvas.drawRect(boxX, boxY, boxX + boxSz, boxY + boxSz, linePaint);

            if (glyph != null) {
                float icSz = Ui.px(52);
                float ox = boxX + (boxSz - icSz) * 0.5f;
                float oy = boxY + (boxSz - icSz) * 0.5f;
                glyphMatrix.reset();
                glyphMatrix.setScale(icSz / 24f, icSz / 24f);
                glyphMatrix.postTranslate(ox, oy);
                glyph.path.transform(glyphMatrix, glyphPath);
                linePaint.setStrokeWidth(Math.max(1.5f, Ui.px(2.4f)));
                linePaint.setColor(inkB);
                canvas.drawPath(glyphPath, linePaint);
            } else if (appIcon != null) {
                int padIcon = Ui.px(18);
                appIcon.setBounds((int) (boxX + padIcon), (int) (boxY + padIcon),
                        (int) (boxX + boxSz - padIcon), (int) (boxY + boxSz - padIcon));
                appIcon.draw(canvas);
            }
            canvas.restore();

            // Short room sub-line beside the icon
            textPaint.setTypeface(mono700);
            textPaint.setTextSize(Ui.px(16));
            textPaint.setLetterSpacing(0.06f);
            textPaint.setColor(alpha(inkB, 0.78f));
            String sub = pkg == null ? L.t("TÜM KATLAR", "ALL FLOORS") : L.t("22.00 · SAHNE", "22.00 · STAGE");
            canvas.drawText(sub, boxX + boxSz + Ui.px(18), boxY + Ui.px(36), textPaint);
            // Pink underline under time/sub
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(3)));
            linePaint.setColor(inkA);
            canvas.drawLine(boxX + boxSz + Ui.px(18), boxY + Ui.px(46), boxX + boxSz + Ui.px(138), boxY + Ui.px(46), linePaint);

            // Tilted "ŞİMDİ" sticker in top-right when focused (200ms: 1.35 -> 0.95 -> 1)
            if (focusT > 0.01f) {
                float stScale;
                if (focusT < 0.6f) stScale = 1.35f - 0.40f * (focusT / 0.6f);
                else stScale = 0.95f + 0.05f * ((focusT - 0.6f) / 0.4f);
                float sx = colW - Ui.px(52), sy = Ui.px(52);
                canvas.save();
                canvas.translate(sx, sy);
                canvas.rotate(stickerAngle);
                canvas.scale(stScale, stScale);
                // dark ink disc with paper-coloured letters, the accent as its ring: accent letters on an accent
                // disc read at 1.5–4.4:1 depending on the palette (kontrast.py)
                fillPaint.setColor(inkB);
                canvas.drawCircle(0, 0, Ui.px(34), fillPaint);
                linePaint.setStrokeWidth(Math.max(1f, Ui.px(3)));
                linePaint.setColor(inkA);
                canvas.drawCircle(0, 0, Ui.px(34), linePaint);
                textPaint.setTypeface(anton);
                textPaint.setTextSize(Ui.px(20));
                textPaint.setLetterSpacing(0.04f);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(k[Flyer.PAPER2]);
                canvas.drawText(L.t("ŞİMDİ", "NOW"), 0, Ui.px(7), textPaint);
                textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.restore();
            }

            // App name in Anton 44px with reverse-print ink fill + misregistration settle
            float nameTop = Ui.px(156);
            float nameBase = Ui.px(204);
            float nameBot = Ui.px(216);

            ellipPaint.setTypeface(anton);
            ellipPaint.setTextSize(Ui.px(44));
            ellipPaint.setLetterSpacing(0f);
            CharSequence clipped = TextUtils.ellipsize(appName, ellipPaint, colW - Ui.px(12), TextUtils.TruncateAt.END);

            float fillProgress = Math.min(1f, focusT / 0.6f); // 120ms / 200ms = 0.6
            float fillW = colW * fillProgress;

            // Shifted A layer (settles over 160ms: 0.8 of 200ms)
            float settleT = Math.min(1f, focusT / 0.8f);
            float[] off = Flyer.shift(settleT, Flyer.ROOM_DX, Flyer.ROOM_DY);
            if (Math.abs(off[0]) > 0.1f || Math.abs(off[1]) > 0.1f) {
                ellipPaint.setColor(alpha(inkA, 0.85f));
                canvas.drawText(clipped, 0, clipped.length(), Ui.px(off[0]), nameBase + Ui.px(off[1]), ellipPaint);
            }

            // Unfilled portion in B ink
            ellipPaint.setColor(inkB);
            canvas.drawText(clipped, 0, clipped.length(), Ui.px(4), nameBase, ellipPaint);

            // Reverse-print fill sweeping left-to-right
            if (fillW > 1f) {
                fillPaint.setColor(inkB);
                canvas.drawRect(0, nameTop, fillW, nameBot, fillPaint);
                canvas.save();
                canvas.clipRect(0, nameTop, fillW, nameBot);
                ellipPaint.setColor(paper);
                canvas.drawText(clipped, 0, clipped.length(), Ui.px(4), nameBase, ellipPaint);
                canvas.restore();
            }
        }
    }

    // ================================================================== BandKey (dock keys on the bottom band)
    static final class BandKey extends View {
        static final int H = 76;

        private final String id;
        private final String label;
        private int pairIdx = 0;

        private float loopT = 0f;
        private long animStart = 0L;
        private boolean targetFocus = false;
        private boolean animating = false;

        private final Typeface mono800;
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint loopPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path loopPath = new Path();
        private final Path drawPath = new Path();
        private final PathMeasure pm = new PathMeasure();
        private float textW = 0f;

        BandKey(Context c, String id, String label) {
            super(c);
            this.id = id;
            this.label = (label != null ? label : "").toUpperCase(L.locale());
            mono800 = font(c, "jetbrainsmono", 800);

            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(29));
            textPaint.setLetterSpacing(0.08f);
            textW = textPaint.measureText(this.label);

            loopPaint.setStyle(Paint.Style.STROKE);
            loopPaint.setStrokeCap(Paint.Cap.ROUND);
            loopPaint.setStrokeJoin(Paint.Join.ROUND);
            loopPaint.setStrokeWidth(Math.max(1.5f, Ui.px(3.5f)));

            setFocusable(true);
            setFocusableInTouchMode(true);
            setOnFocusChangeListener((v, has) -> {
                targetFocus = has;
                animStart = SystemClock.uptimeMillis();
                animating = true;
                invalidate();
            });
        }

        int desiredWidth() {
            return Math.round(textW / Ui.s) + 44;
        }

        void setPair(int pair) {
            if (this.pairIdx == pair) return;
            this.pairIdx = pair;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            buildLoopPath(w, h);
        }

        private void buildLoopPath(int w, int h) {
            loopPath.reset();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f, cy = h * 0.5f;
            float rx = w * 0.46f, ry = h * 0.40f;
            // Hand-drawn marker oval with slight overshoot at the end
            loopPath.moveTo(cx - rx * 0.7f, cy - ry * 0.85f);
            loopPath.cubicTo(cx + rx * 0.4f, cy - ry * 1.1f, cx + rx * 1.05f, cy - ry * 0.45f, cx + rx * 0.96f, cy + ry * 0.12f);
            loopPath.cubicTo(cx + rx * 0.88f, cy + ry * 0.88f, cx - rx * 0.35f, cy + ry * 1.08f, cx - rx * 0.95f, cy + ry * 0.42f);
            loopPath.cubicTo(cx - rx * 1.12f, cy - ry * 0.25f, cx - rx * 0.55f, cy - ry * 0.98f, cx + rx * 0.15f, cy - ry * 0.92f);
            pm.setPath(loopPath, false);
        }

        private void stepAnim() {
            if (!animating) return;
            float p = Math.min(1f, (SystemClock.uptimeMillis() - animStart) / 260f);
            loopT = targetFocus ? p : (1f - p);
            if (p >= 1f) {
                loopT = targetFocus ? 1f : 0f;
                animating = false;
            } else {
                postInvalidateOnAnimation();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            stepAnim();
            int[] k = Flyer.pair(pairIdx);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(k[Flyer.BAND_TEXT]);   // the hand-drawn ring marks focus; accent letters on the band were 2.8:1 (kontrast.py)
            float baseY = getHeight() * 0.5f + Ui.px(10);
            canvas.drawText(label, getWidth() * 0.5f, baseY, textPaint);

            if (loopT > 0.01f && pm.getLength() > 0) {
                drawPath.reset();
                pm.getSegment(0, pm.getLength() * loopT, drawPath, true);
                loopPaint.setColor(k[Flyer.A]);
                canvas.drawPath(drawPath, loopPaint);
            }
        }
    }

    // ================================================================== MenuStamp (☰ MENÜ)
    static final class MenuStamp extends View {
        static final int SIZE = 92;

        private int pairIdx = 0;
        private boolean focused = false;
        private final Typeface mono800;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        MenuStamp(Context c) {
            super(c);
            mono800 = font(c, "jetbrainsmono", 800);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setOnFocusChangeListener((v, has) -> {
                focused = has;
                invalidate();
            });
        }

        void setPair(int pair) {
            if (this.pairIdx == pair) return;
            this.pairIdx = pair;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int[] k = Flyer.pair(pairIdx);
            int paper2 = k[Flyer.PAPER2];
            int inkA = k[Flyer.A];
            int inkB = k[Flyer.B];

            canvas.save();
            canvas.rotate(-4f, getWidth() * 0.5f, getHeight() * 0.5f);
            float pad = Ui.px(6);
            rf.set(pad, pad, getWidth() - pad, getHeight() - pad);

            fillPaint.setColor(focused ? inkA : paper2);
            canvas.drawRect(rf, fillPaint);

            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(4)));
            linePaint.setColor(inkB);
            canvas.drawRect(rf, linePaint);

            // ☰ three bars
            linePaint.setStrokeWidth(Math.max(1f, Ui.px(3.5f)));
            float lx1 = getWidth() * 0.30f, lx2 = getWidth() * 0.70f;
            for (int i = 0; i < 3; i++) {
                float ly = getHeight() * (0.28f + i * 0.13f);
                canvas.drawLine(lx1, ly, lx2, ly, linePaint);
            }

            textPaint.setTypeface(mono800);
            textPaint.setTextSize(Ui.px(15));
            textPaint.setLetterSpacing(0.1f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(inkB);
            canvas.drawText(L.t("MENÜ", "MENU"), getWidth() * 0.5f, getHeight() * 0.79f, textPaint);
            canvas.restore();
        }
    }
}
