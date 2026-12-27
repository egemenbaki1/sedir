package app.sedir.home;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Small self-drawn views of the older themes (Braun clock and VU meter, departure-board flaps, Nokta dot-matrix
 * clock and gauges, Kokpit dials and rolling clock, the theme dial): they need only a Context, no MainActivity state.
 */
final class ThemeViews {
    private ThemeViews() {}

    /** Nokta's 5x7 dot font: digits, colon and per cent. */
    static final java.util.HashMap<Character, String[]> DOTFONT = new java.util.HashMap<>();
    static {
        String[][] g = {
                {"0", "01110", "10001", "10011", "10101", "11001", "10001", "01110"}, {"1", "00100", "01100", "00100", "00100", "00100", "00100", "01110"},
                {"2", "01110", "10001", "00001", "00010", "00100", "01000", "11111"}, {"3", "11110", "00001", "00001", "01110", "00001", "00001", "11110"},
                {"4", "00010", "00110", "01010", "10010", "11111", "00010", "00010"}, {"5", "11111", "10000", "11110", "00001", "00001", "10001", "01110"},
                {"6", "00110", "01000", "10000", "11110", "10001", "10001", "01110"}, {"7", "11111", "00001", "00010", "00100", "01000", "01000", "01000"},
                {"8", "01110", "10001", "10001", "01110", "10001", "10001", "01110"}, {"9", "01110", "10001", "10001", "01111", "00001", "00010", "01100"},
                {":", "0", "0", "1", "0", "1", "0", "0"}, {"%", "11001", "11010", "00010", "00100", "01000", "01011", "10011"}};
        for (String[] r : g) DOTFONT.put(r[0].charAt(0), java.util.Arrays.copyOfRange(r, 1, 8));
    }

    /** Braun ibreli saat: 60 çentik, siyah akrep/yelkovan, sarı saniye ibresi. Saniyede bir çizilir. */
    static final class BraunClock extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        BraunClock(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float R = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF171716);
            c.drawCircle(cx, cy, R, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.px(2));
            p.setColor(0xFF3A3A36);
            c.drawCircle(cx, cy, R - Ui.px(2), p);
            p.setColor(0xFFD8D5CE);
            p.setStrokeCap(Paint.Cap.BUTT);
            for (int i = 0; i < 60; i++) {
                double a = Math.toRadians(i * 6);
                boolean big = i % 5 == 0;
                float r1 = R - Ui.px(14), r2 = R - Ui.px(big ? 46 : 28);
                p.setStrokeWidth(Ui.px(big ? 6 : 2));
                c.drawLine(cx + (float) Math.sin(a) * r1, cy - (float) Math.cos(a) * r1, cx + (float) Math.sin(a) * r2, cy - (float) Math.cos(a) * r2, p);
            }
            Calendar k = Calendar.getInstance();
            float h = k.get(Calendar.HOUR) + k.get(Calendar.MINUTE) / 60f, m = k.get(Calendar.MINUTE) + k.get(Calendar.SECOND) / 60f, s = k.get(Calendar.SECOND);
            p.setStrokeCap(Paint.Cap.ROUND);
            hand(c, cx, cy, h * 30, R * .55f, 0, Ui.px(14), 0xFFEDEBE6);
            hand(c, cx, cy, m * 6, R * .82f, 0, Ui.px(9), 0xFFEDEBE6);
            hand(c, cx, cy, s * 6, R * .86f, R * .16f, Ui.px(3), 0xFFF2B705);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFF2B705);
            c.drawCircle(cx, cy, Ui.px(10), p);
        }
        private void hand(Canvas c, float cx, float cy, float deg, float len, float tail, float w, int col) {
            double a = Math.toRadians(deg);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w);
            p.setColor(col);
            c.drawLine(cx - (float) Math.sin(a) * tail, cy + (float) Math.cos(a) * tail, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
        }
    }

    /** Braun VU ölçeri: krem kadran, yay, çentikler (son ikisi turuncu), turuncu ibre, altta ad ve yüzde. */
    static final class Vu extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String name;
        private final boolean lowBad;
        private float v;
        Vu(Context c, String name, boolean lowBad) { super(c); this.name = name; this.lowBad = lowBad; }
        void set(float f) { if (Math.abs(f - v) > .004f) { v = f; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF171716);
            c.drawRoundRect(0, 0, w, h, Ui.px(16), Ui.px(16), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1, Ui.px(1)));
            p.setColor(0xFF34342F);
            c.drawRoundRect(0, 0, w, h, Ui.px(16), Ui.px(16), p);
            float cx = w / 2f, cy = h * 1.02f, R = Math.min(w * .42f, h * .78f);
            p.setColor(0xFFB8B5AE);
            p.setStrokeWidth(Ui.px(1.5f));
            c.drawArc(cx - R, cy - R, cx + R, cy + R, -140, 100, false, p);
            for (int i = 0; i <= 10; i++) {
                double a = Math.toRadians(-50 + 10 * i);
                boolean warn = lowBad ? i < 2 : i > 8;
                p.setColor(warn ? 0xFFFF6A13 : 0xFFB8B5AE);
                p.setStrokeWidth(Ui.px(i % 5 == 0 ? 3 : 2));
                float r2 = R - Ui.px(i % 5 == 0 ? 20 : 12);
                c.drawLine(cx + (float) Math.sin(a) * R, cy - (float) Math.cos(a) * R, cx + (float) Math.sin(a) * r2, cy - (float) Math.cos(a) * r2, p);
            }
            double a = Math.toRadians(-50 + 100 * Math.max(0, Math.min(1, v)));
            p.setColor(0xFFFF6A13);
            p.setStrokeWidth(Ui.px(3));
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(cx, cy, cx + (float) Math.sin(a) * (R + Ui.px(4)), cy - (float) Math.cos(a) * (R + Ui.px(4)), p);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Ui.sans600);
            p.setTextSize(Ui.px(14));
            p.setLetterSpacing(.2f);
            p.setColor(0xFF8F8B82);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText(name, Ui.px(18), h - Ui.px(18), p);
            p.setLetterSpacing(0f);
            p.setTypeface(Ui.head);
            p.setTextSize(Ui.px(22));
            p.setColor(0xFFEDEBE6);
            p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(Math.round(v * 100) + "%", w - Ui.px(18), h - Ui.px(16), p);
        }
    }

    /** Kalkış panosu satırı: her karakter kendi koyu hücresinde, ortasında ince ayırma çizgisi. */
    static final class Flap extends View {
        private final int n, cellH, color;
        private String text = "";
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG), mid = new Paint();
        Flap(Context c, int n, int cellH, int color) {
            super(c);
            this.n = n;
            this.cellH = cellH;
            this.color = color;
            bg.setColor(0xFF1B1A18);
            mid.setColor(0xFF050505);
            ink.setTypeface(Ui.clockBold);
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setTextSize(cellH * .66f);
            ink.setColor(color);
        }
        void set(String t) { if (!t.equals(text)) { text = t; invalidate(); } }
        @Override protected void onMeasure(int w, int h) {
            int cw = Math.round(cellH * .64f), gap = Math.max(2, cellH / 14);
            setMeasuredDimension(n * cw + (n - 1) * gap, cellH);
        }
        @Override protected void onDraw(Canvas c) {
            int cw = Math.round(cellH * .64f), gap = Math.max(2, cellH / 14);
            float r = cellH * .08f;
            Paint.FontMetrics fm = ink.getFontMetrics();
            float base = cellH / 2f - (fm.ascent + fm.descent) / 2f;
            for (int i = 0; i < n; i++) {
                float x = i * (cw + gap);
                c.drawRoundRect(x, 0, x + cw, cellH, r, r, bg);
                if (i < text.length()) c.drawText(String.valueOf(text.charAt(i)), x + cw / 2f, base, ink);
                c.drawRect(x, cellH / 2f - 1, x + cw, cellH / 2f + 1, mid);
            }
        }
    }

    /** Nokta matris yazı (5x7): saat ve gösterge değerleri. İki nokta üst üste kırmızı ve yanıp söner. */
    static final class Dots extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), colon = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final float d, gap;
        private String text = "";
        private boolean dim;

        Dots(Context c, float dotPx, float gapPx) {
            super(c);
            d = dotPx;
            gap = gapPx;
            on.setColor(0xFFFFFFFF);
            off.setColor(0xFF171717);
            colon.setColor(0xFFD71921);
        }

        void set(String t, boolean dimColon) {
            if (t.equals(text) && dim == dimColon) return;
            boolean resize = t.length() != text.length();
            text = t;
            dim = dimColon;
            if (resize) requestLayout();
            invalidate();
        }

        private float widthFor(String t) {
            float p = d + gap, w = 0;
            for (int i = 0; i < t.length(); i++) { String[] g = DOTFONT.get(t.charAt(i)); w += ((g == null ? 2 : g[0].length()) + 1) * p; }
            return Math.max(0, w - p - gap + d);
        }

        @Override protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(Math.round(widthFor(text)) + 2, Math.round(7 * (d + gap) - gap) + 2);
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float p = d + gap, x = 0, r = d / 2f;
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                String[] g = DOTFONT.get(ch);
                if (g == null) { x += 3 * p; continue; }
                int w = g[0].length();
                for (int row = 0; row < 7; row++)
                    for (int col = 0; col < w; col++) {
                        boolean lit = g[row].charAt(col) == '1';
                        if (!lit || (ch == ':' && dim)) continue;   // gerçek LED gibi: yanmayan nokta görünmez
                        android.graphics.Paint pt = ch == ':' ? colon : on;
                        c.drawCircle(x + col * p + r + 1, row * p + r + 1, r, pt);
                    }
                x += (w + 1) * p;
            }
        }
    }

    /** Nokta çubuk gösterge: iki sıra nokta, doluluk kadar beyaz. */
    static final class DotBar extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int n;
        private float f = -1;

        DotBar(Context c, int n) { super(c); this.n = n; on.setColor(0xFFFFFFFF); off.setColor(0xFF151515); }

        void set(float v) { if (Math.abs(v - f) < .01f) return; f = v; invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float p = getWidth() / (float) n, r = Math.min(p * .33f, getHeight() / 4.4f);
            int lit = Math.round(Math.max(0, f) * n);
            for (int row = 0; row < 2; row++)
                for (int i = 0; i < n; i++) c.drawCircle(i * p + p / 2f, getHeight() * (row == 0 ? .27f : .73f), r, i < lit ? on : off);
        }
    }

    /** Nokta Wi‑Fi çubukları: yükselen yuvarlak uçlu çubuklar. */
    static final class NBars extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1;

        NBars(Context c) { super(c); on.setColor(0xFFFFFFFF); off.setColor(0xFF151515); }

        void set(float v) { if (Math.abs(v - f) < .01f) return; f = v; invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            int n = 10;
            float p = getWidth() / (float) n, bw = p * .52f, H = getHeight();
            int lit = Math.round(Math.max(0, f) * n);
            for (int i = 0; i < n; i++) {
                float h = H * (.12f + .88f * i / (n - 1));
                rf.set(i * p, H - h, i * p + bw, H);
                c.drawRoundRect(rf, bw / 2, bw / 2, i < lit ? on : off);
            }
        }
    }

    /** Kokpit kadranı: çentikler, ışıklı yay, ibre, ortada değer. Yalnız değer değişince çizilir. */
    static final class Gauge extends View {
        private final android.graphics.Paint face = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                tick = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                track = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                arc = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                halo = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                needle = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                big = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                small = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final String label;
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1;
        private boolean warn;
        // animasyon: gösterilen değer hedefe kayar; ilk açılışta otomobil gibi sona süpürüp değere iner
        private float aFrom, aTo, chainTo = -1;
        private long aStart, aDur;
        private final long born = android.os.SystemClock.uptimeMillis();
        private final android.graphics.Paint sheen = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        Gauge(Context c, String label, int color) {
            super(c);
            this.label = label;
            this.color = color;
            tick.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            for (android.graphics.Paint p : new android.graphics.Paint[]{track, arc, halo}) { p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeCap(android.graphics.Paint.Cap.ROUND); }
            track.setColor(0x12FFFFFF);
            needle.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            big.setTypeface(Ui.clockBold);
            big.setColor(0xFFFFFFFF);
            big.setTextAlign(android.graphics.Paint.Align.CENTER);
            small.setTypeface(Ui.sans500);
            small.setColor(0xFF8B8F99);
            small.setTextAlign(android.graphics.Paint.Align.CENTER);
            small.setLetterSpacing(.3f);
        }

        void set(float v, boolean w) {
            if (Math.abs(v - f) < .005f && w == warn) return;
            boolean first = f < 0;
            f = v;
            warn = w;
            if (!Motion.on()) { aFrom = aTo = v; aDur = 0; invalidate(); return; }
            long now = android.os.SystemClock.uptimeMillis();
            if (first) { aFrom = 0; aTo = 1; aStart = now + 250; aDur = 760; chainTo = v; }   // açılış süpürmesi
            else { aFrom = shown(now); aTo = v; aStart = now; aDur = 900; chainTo = -1; }
            invalidate();
        }

        /** Şu an gösterilen değer (titreşimsiz). */
        private float shown(long now) {
            if (aDur <= 0 || now >= aStart + aDur) {
                if (chainTo >= 0 && aDur > 0) { aFrom = aTo; aTo = chainTo; chainTo = -1; aStart = now + 120; aDur = 980; return aFrom; }
                return aTo;
            }
            if (now < aStart) return aFrom;
            return aFrom + (aTo - aFrom) * Motion.IN_OUT.getInterpolation((now - aStart) / (float) aDur);
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float W = getWidth(), cx = W / 2f, cy = getHeight() / 2f, R = Math.min(W, getHeight()) / 2f - Ui.px(4);
            if (face.getShader() == null)
                face.setShader(new android.graphics.RadialGradient(cx, cy * .8f, R, 0xFF1F2025, 0xFF0B0B0D, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, R, face);
            tick.setColor(0x4DFFFFFF);
            for (int i = 0; i <= 30; i++) {
                double a = Math.toRadians(135 + 270.0 * i / 30);
                boolean major = i % 5 == 0;
                float L = Ui.px(major ? 16 : 8), r0 = R - Ui.px(8);
                tick.setStrokeWidth(Ui.px(major ? 3 : 1.5f));
                c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                        cx + (float) Math.cos(a) * (r0 - L), cy + (float) Math.sin(a) * (r0 - L), tick);
            }
            float ar = R - Ui.px(34);
            rf.set(cx - ar, cy - ar, cx + ar, cy + ar);
            track.setStrokeWidth(Ui.px(6));
            c.drawArc(rf, 135, 270, false, track);
            int col = warn ? 0xFFFF6B5E : color;
            long now = android.os.SystemClock.uptimeMillis();
            float base = Math.max(0, shown(now));
            boolean moving = aDur > 0 && (now < aStart + aDur || chainTo >= 0);
            float v = base;
            if (!moving && base > 0 && Motion.on())   // canlı ibre: fark edilmeyecek kadar küçük titreşim
                v = Math.max(0, Math.min(1, base + .0028f * (float) (Math.sin((now - born) / 610.0) + .6 * Math.sin((now - born) / 270.0 + 1))));
            if (v > 0) {
                halo.setStrokeWidth(Ui.px(16));
                halo.setColor((col & 0x00FFFFFF) | 0x30000000);
                c.drawArc(rf, 135, 270 * v, false, halo);
                arc.setStrokeWidth(Ui.px(6));
                arc.setColor(col);
                c.drawArc(rf, 135, 270 * v, false, arc);
                if (!moving && Motion.on()) {   // ara ara dolu yay boyunca yavaş bir ışık geçer
                    long cyc = (now - born) % 6400;
                    if (cyc < 2600) {
                        float t = Motion.IN_OUT.getInterpolation(cyc / 2600f);
                        float ang = 135 + 270 * v * t, bell = (float) Math.sin(Math.PI * t);
                        sheen.setStyle(android.graphics.Paint.Style.STROKE);
                        sheen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                        sheen.setStrokeWidth(Ui.px(6));
                        sheen.setColor(android.graphics.Color.argb(Math.round(170 * bell), 255, 255, 255));
                        float span = Math.min(16, 270 * v * .5f);
                        if (ang - 135 > 1) c.drawArc(rf, Math.max(135, ang - span), Math.min(span, ang - 135), false, sheen);
                    }
                }
            }
            double na = Math.toRadians(135 + 270 * v);
            float nl = ar - Ui.px(8);
            needle.setColor((col & 0x00FFFFFF) | 0x40000000);
            needle.setStrokeWidth(Ui.px(10));
            c.drawLine(cx, cy, cx + (float) Math.cos(na) * nl, cy + (float) Math.sin(na) * nl, needle);
            needle.setColor(col);
            needle.setStrokeWidth(Ui.px(4));
            c.drawLine(cx, cy, cx + (float) Math.cos(na) * nl, cy + (float) Math.sin(na) * nl, needle);
            tick.setColor(0xFF1B1C20);
            c.drawCircle(cx, cy, Ui.px(15), tick);
            big.setTextSize(Ui.px(46));
            c.drawText(Math.round((moving ? base : Math.max(0, f)) * 100) + "%", cx, cy + Ui.px(70), big);
            small.setTextSize(Ui.px(14));
            c.drawText(label, cx, cy + Ui.px(98), small);
            if (Motion.on() && isShown() && hasWindowFocus()) {
                Pulse.want(this, moving);   // ortak saat: süpürmede hızlı, sonra sakin
            }
        }
    }

    /** Kokpit Wi‑Fi çubukları: ekolayzer gibi, doluluk kadar turuncu yanar. */
    static final class Bars extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                onGlow = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                lite = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1, from, shownF;
        private long at;
        private final long born = android.os.SystemClock.uptimeMillis();

        Bars(Context c) {
            super(c);
            on.setColor(0xFFFF8A3D);
            onGlow.setColor(0x33FF8A3D);
            off.setColor(0xFF2A2B30);
        }

        void set(float v) {
            if (Math.abs(v - f) < .01f) return;
            from = f < 0 ? 0 : shownF;
            f = v;
            at = android.os.SystemClock.uptimeMillis() + (from == 0 ? 400 : 0);
            invalidate();
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            int n = 24;
            float gap = Ui.px(6), bw = (getWidth() - gap * (n - 1)) / n, H = getHeight();
            long now = android.os.SystemClock.uptimeMillis();
            boolean anim = Motion.on();
            float target = Math.max(0, f);
            float k = !anim ? 1 : Math.max(0, Math.min(1, (now - at) / 900f));
            shownF = from + (target - from) * Motion.OUT.getInterpolation(k);
            float lit = shownF * n;
            float t = (now - born) / 1000f;
            float wave = ((now - born) % 3400) / 3400f * 1.6f - .3f;   // soldan sağa geçen ışık
            for (int i = 0; i < n; i++) {
                float h = H * (.42f + .58f * ((i * 7) % 22) / 21f);
                boolean isOn = i < lit;
                if (isOn && anim) h = Math.min(H, h * (1 + .07f * (float) Math.sin(t * 1.7 + i * .55)));   // nefes alan çubuklar
                float x = i * (bw + gap);
                rf.set(x, H - h, x + bw, H);
                c.drawRoundRect(rf, Ui.px(2), Ui.px(2), off);
                if (!isOn) continue;
                float part = Math.min(1, lit - i);   // dolarken son çubuk yavaşça yanar
                onGlow.setAlpha(Math.round(0x33 * part));
                on.setAlpha(Math.round(255 * part));
                rf.inset(-Ui.px(2), -Ui.px(2));
                c.drawRoundRect(rf, Ui.px(3), Ui.px(3), onGlow);
                rf.inset(Ui.px(2), Ui.px(2));
                c.drawRoundRect(rf, Ui.px(2), Ui.px(2), on);
                if (anim) {
                    float d = (i + .5f) / n - wave;
                    float gl = (float) Math.exp(-d * d / .006f);
                    if (gl > .02f) { lite.setColor(android.graphics.Color.argb(Math.round(120 * gl * part), 255, 236, 214)); c.drawRoundRect(rf, Ui.px(2), Ui.px(2), lite); }
                }
            }
            if (anim) Pulse.want(this, k < 1);
        }
    }

    /** Kokpit saati: değişen rakam kilometre sayacı gibi yukarı kayar, iki nokta yavaşça nefes alır. */
    static final class RollClock extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.SUBPIXEL_TEXT_FLAG);
        private String now = "", prev = "";
        private long changed;
        private float slot, colonW, asc, desc;
        private final long born = android.os.SystemClock.uptimeMillis();

        RollClock(Context c, float sizePx) {
            super(c);
            p.setTypeface(Ui.clockBold);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(sizePx);
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            for (char d = '0'; d <= '9'; d++) slot = Math.max(slot, p.measureText(String.valueOf(d)));
            colonW = p.measureText(":") * 1.1f;
            android.graphics.Paint.FontMetrics fm = p.getFontMetrics();
            asc = -fm.ascent * .76f;
            desc = fm.descent * .3f;
        }

        void set(String t) {
            if (t.equals(now)) return;
            prev = now.length() == t.length() ? now : t;
            now = t;
            changed = android.os.SystemClock.uptimeMillis();
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(Math.round(slot * 4 + colonW + Ui.px(12)), Math.round(asc + desc + Ui.px(24)));
        }

        /** Rakamın gösterilen genişliği: doğal genişlik ("1" dar), harf aralığı biraz sıkı. */
        private float wOf(char ch) { return p.measureText(String.valueOf(ch)) * .97f; }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            if (now.length() != 5) return;
            long t = android.os.SystemClock.uptimeMillis();
            boolean anim = Motion.on();
            float k = !anim ? 1 : Math.max(0, Math.min(1, (t - changed) / 520f));
            float e = Motion.OUT.getInterpolation(k);
            float base = Ui.px(12) + asc, travel = asc * .62f;
            float total = colonW;
            for (int i = 0; i < 5; i++) if (i != 2) total += wOf(now.charAt(i));
            float x = (getWidth() - total) / 2f;
            c.save();
            c.clipRect(0, Ui.px(4), getWidth(), getHeight() - Ui.px(2));   // sayaç penceresi
            for (int i = 0; i < 5; i++) {
                float w = i == 2 ? colonW : wOf(now.charAt(i)), cx = x + w / 2;
                x += w;
                char nc = now.charAt(i), oc = prev.length() == 5 ? prev.charAt(i) : nc;
                if (i == 2) {   // iki nokta: 2,4 sn'de bir yumuşak nefes
                    float br = anim ? .45f + .55f * (float) (.5 + .5 * Math.cos((t - born) / 2400.0 * 2 * Math.PI)) : 1f;
                    p.setAlpha(Math.round(220 * br));
                    c.drawText(":", cx, base - asc * .05f, p);
                    continue;
                }
                if (oc == nc || k >= 1) {
                    p.setAlpha(255);
                    c.drawText(String.valueOf(nc), cx, base, p);
                    continue;
                }
                p.setAlpha(Math.round(255 * (1 - e)));
                c.drawText(String.valueOf(oc), cx, base - travel * e, p);
                p.setAlpha(Math.round(255 * e));
                c.drawText(String.valueOf(nc), cx, base + travel * (1 - e), p);
            }
            c.restore();
            if (anim) Pulse.want(this, k < 1);
        }
    }

    /** Halka gösterge (Cam / Konsol): yalnız değer değişince çizilir. */
    static final class Ring extends View {
        private final android.graphics.Paint bgP = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                fgP = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1;

        Ring(Context c, int color, int stroke) {
            super(c);
            this.color = color;
            for (android.graphics.Paint p : new android.graphics.Paint[]{bgP, fgP}) {
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(stroke);
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            }
            bgP.setColor(0x2EFFFFFF);
            fgP.setColor(color);
        }

        void set(float v, int warn) {
            int c = warn != 0 ? warn : color;
            if (Math.abs(v - f) < .005f && fgP.getColor() == c) return;
            f = v;
            fgP.setColor(c);
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float h = fgP.getStrokeWidth() / 2f + 1;
            rf.set(h, h, getWidth() - h, getHeight() - h);
            c.drawArc(rf, 0, 360, false, bgP);
            if (f > 0) c.drawArc(rf, -90, 360 * f, false, fgP);
        }
    }

    /** Analogue clock in the theme's colours: ticks, hour and minute hands, an accent second hand. */
    static final class PackDial extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        PackDial(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float R = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Ui.px(1.4f));
            p.setColor((Ui.INK & 0x00FFFFFF) | 0x33000000);
            c.drawCircle(cx, cy, R - Ui.px(2), p);
            for (int i = 0; i < 60; i++) {
                boolean big = i % 5 == 0;
                double a = Math.toRadians(i * 6);
                float r1 = R - Ui.px(10), r2 = R - Ui.px(big ? 28 : 18);
                p.setStrokeWidth(Ui.px(big ? 4 : 1.5f));
                p.setColor(big ? Ui.INK : (Ui.INK & 0x00FFFFFF) | 0x66000000);
                c.drawLine(cx + (float) Math.sin(a) * r1, cy - (float) Math.cos(a) * r1, cx + (float) Math.sin(a) * r2, cy - (float) Math.cos(a) * r2, p);
            }
            Calendar k = Calendar.getInstance();
            float h = k.get(Calendar.HOUR) + k.get(Calendar.MINUTE) / 60f, m = k.get(Calendar.MINUTE) + k.get(Calendar.SECOND) / 60f, s = k.get(Calendar.SECOND);
            hand(c, cx, cy, h * 30, R * .52f, 0, Ui.px(9), Ui.INK);
            hand(c, cx, cy, m * 6, R * .78f, 0, Ui.px(6), Ui.INK);
            hand(c, cx, cy, s * 6, R * .84f, R * .16f, Ui.px(2.4f), Ui.ACCENT);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.ACCENT);
            c.drawCircle(cx, cy, Ui.px(7), p);
            postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000);
        }
        private void hand(Canvas c, float cx, float cy, float deg, float len, float tail, float w, int col) {
            double a = Math.toRadians(deg);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w);
            p.setColor(col);
            c.drawLine(cx - (float) Math.sin(a) * tail, cy + (float) Math.cos(a) * tail, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
        }
    }
}
