package app.sedir.home;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * Picture test patterns, to set the TV's brightness, contrast, colour and sharpness by eye (Projectivy and LeTa have
 * them too). Left / Right: next pattern · OK: show or hide the caption · Back: close. Every pattern is drawn in code
 * at the window's own pixel size, one image pixel to one screen pixel where the pattern needs it.
 */
public class PatternActivity extends Activity {
    static final int COUNT = 7;
    private PatternView view;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Back.claim(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Ui.sans500 == null) Ui.init(this, Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels));
        view = new PatternView(this);
        view.index = Math.max(0, Math.min(COUNT - 1, getIntent().getIntExtra("pattern", 0)));   // adb: --ei pattern n
        view.setFocusable(true);
        setContentView(view);
        Access.attach(this);
        view.requestFocus();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_MEDIA_NEXT) { view.step(1); return true; }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_MEDIA_PREVIOUS) { view.step(-1); return true; }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) { view.caption = !view.caption; view.invalidate(); return true; }
        return super.onKeyDown(code, e);
    }

    @Override
    public void onBackPressed() { finish(); }

    static String title(int i) {
        switch (i) {
            case 0: return L.t("Siyah seviyesi", "Black level");
            case 1: return L.t("Beyaz seviyesi", "White level");
            case 2: return L.t("Renk çubukları", "Colour bars");
            case 3: return L.t("Gri geçiş", "Grey ramp");
            case 4: return L.t("Keskinlik", "Sharpness");
            case 5: return L.t("Kenarlar ve taşma", "Edges and overscan");
            default: return L.t("Düz renkler ve ölü piksel", "Solid colours and dead pixels");
        }
    }

    static String help(int i) {
        switch (i) {
            case 0: return L.t("Parlaklığı, en soldaki %1 kutusu zar zor seçilecek kadar ayarlayın; zemin simsiyah kalmalı.",
                    "Set brightness so the 1% box on the left is barely visible while the background stays pure black.");
            case 1: return L.t("Kontrastı, %99 kutusu beyazdan ayrılacak kadar ayarlayın.",
                    "Set contrast so the 99% box still stands apart from the white.");
            case 2: return L.t("Renkler doygun ama taşmadan görünmeli; ten rengi doğal kalmalı.",
                    "Colours should look rich without bleeding; skin tones should stay natural.");
            case 3: return L.t("Geçiş pürüzsüz olmalı; belirgin bantlar görüyorsanız görüntü işlemeyi azaltın.",
                    "The ramp should be smooth; if you see clear bands, turn down picture processing.");
            case 4: return L.t("Tek piksellik çizgiler net ve titreşimsiz olmalı; çevrelerinde hale varsa keskinliği azaltın.",
                    "One-pixel lines should be crisp and steady; if they have halos, turn sharpness down.");
            case 5: return L.t("Dış çizgi ekranın kenarına değmeli; görünmüyorsa TV'de \"Tam piksel\" ya da \"Ekrana sığdır\" seçin.",
                    "The outer line should touch the screen's edge; if it is missing, choose \"Just scan\" or \"Fit to screen\" on the TV.");
            default: return L.t("Renk her yerde aynı olmalı; Sağ / Sol ile renk değişince hep aynı kalan nokta ölü pikseldir.",
                    "The colour should be even everywhere; a dot that stays the same as Right / Left change the colour is a dead pixel.");
        }
    }

    static final class PatternView extends View {
        int index, solid;
        boolean caption = true;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
        private static final int[] SOLIDS = {Color.WHITE, Color.RED, Color.GREEN, Color.BLUE, Color.BLACK};

        PatternView(Context c) {
            super(c);
            t.setTypeface(Ui.sans500);
        }

        void step(int d) {
            if (index == 6) {   // the solid colours page steps through its colours first
                int next = solid + d;
                if (next >= 0 && next < SOLIDS.length) { solid = next; invalidate(); return; }
            }
            index = (index + d + COUNT) % COUNT;
            solid = d > 0 ? 0 : SOLIDS.length - 1;
            android.util.Log.i("SedirHome", "pattern " + index);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            p.setShader(null);
            p.setAntiAlias(false);
            p.setStyle(Paint.Style.FILL);
            switch (index) {
                case 0: steps(c, w, h, Color.BLACK, new int[]{1, 2, 3, 4, 5, 7, 10}, false); break;
                case 1: steps(c, w, h, Color.WHITE, new int[]{90, 93, 95, 97, 98, 99}, true); break;
                case 2: bars(c, w, h); break;
                case 3: ramp(c, w, h); break;
                case 4: sharp(c, w, h); break;
                case 5: edges(c, w, h); break;
                default: c.drawColor(SOLIDS[solid]); break;
            }
            if (caption) caption(c, w, h);
        }

        /** Boxes a few percent away from black (or white), labelled: the TV should still tell them apart. */
        private void steps(Canvas c, int w, int h, int bg, int[] pct, boolean white) {
            c.drawColor(bg);
            int n = pct.length, bw = w / (n + 2), bh = h / 3, y = (h - bh) / 2;
            t.setTextSize(Ui.px(26));
            t.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < n; i++) {
                int v = Math.round(pct[i] * 255 / 100f);
                p.setColor(Color.rgb(v, v, v));
                int x = bw + i * bw;
                c.drawRect(x + Ui.px(8), y, x + bw - Ui.px(8), y + bh, p);
                t.setColor(white ? 0xFF444444 : 0xFF777777);
                c.drawText("%" + pct[i], x + bw / 2f, y + bh + Ui.px(44), t);
            }
        }

        /** 75% colour bars, then a row of pure colours and a black-to-white step row. */
        private void bars(Canvas c, int w, int h) {
            int[] top = {0xFFBFBFBF, 0xFFBFBF00, 0xFF00BFBF, 0xFF00BF00, 0xFFBF00BF, 0xFFBF0000, 0xFF0000BF};
            int[] mid = {0xFFFFFFFF, 0xFFFFFF00, 0xFF00FFFF, 0xFF00FF00, 0xFFFF00FF, 0xFFFF0000, 0xFF0000FF};
            int bw = (int) Math.ceil(w / 7f), h1 = h * 55 / 100, h2 = h * 20 / 100;
            for (int i = 0; i < 7; i++) {
                p.setColor(top[i]); c.drawRect(i * bw, 0, (i + 1) * bw, h1, p);
                p.setColor(mid[i]); c.drawRect(i * bw, h1, (i + 1) * bw, h1 + h2, p);
            }
            int sw = (int) Math.ceil(w / 11f);
            for (int i = 0; i <= 10; i++) { int v = i * 255 / 10; p.setColor(Color.rgb(v, v, v)); c.drawRect(i * sw, h1 + h2, (i + 1) * sw, h, p); }
        }

        /** A smooth black-to-white ramp over a 32-step one: banding shows as stripes in the smooth half. */
        private void ramp(Canvas c, int w, int h) {
            c.drawColor(Color.BLACK);
            p.setShader(new LinearGradient(0, 0, w, 0, Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h / 2f, p);
            p.setShader(null);
            int n = 32;
            for (int i = 0; i < n; i++) { int v = Math.round(i * 255f / (n - 1)); p.setColor(Color.rgb(v, v, v)); c.drawRect(i * w / (float) n, h / 2f, (i + 1) * w / (float) n, h, p); }
            p.setShader(new LinearGradient(0, 0, w, 0, Color.BLACK, Color.RED, Shader.TileMode.CLAMP));
            c.drawRect(0, h * 0.40f, w, h * 0.46f, p);
            p.setShader(new LinearGradient(0, 0, w, 0, Color.BLACK, Color.GREEN, Shader.TileMode.CLAMP));
            c.drawRect(0, h * 0.46f, w, h * 0.50f, p);
            p.setShader(null);
        }

        /** A tiny tile repeated pixel for pixel: one image pixel is one screen pixel. */
        private static android.graphics.BitmapShader tile(int w, int h, int[] px) {
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888);
            return new android.graphics.BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        }

        private android.graphics.BitmapShader vLines, hLines, checker, vLines2;

        /** Single-pixel lines, a one-pixel checkerboard, two-pixel lines and a circle, on grey. */
        private void sharp(Canvas c, int w, int h) {
            c.drawColor(0xFF808080);
            final int K = Color.BLACK, W = Color.WHITE;
            if (vLines == null) {
                vLines = tile(2, 1, new int[]{K, W});
                hLines = tile(1, 2, new int[]{K, W});
                checker = tile(2, 2, new int[]{K, W, W, K});
                vLines2 = tile(4, 1, new int[]{K, K, W, W});
            }
            int q = w / 4;
            android.graphics.BitmapShader[] sh = {vLines, hLines, checker, vLines2};
            for (int i = 0; i < 4; i++) { p.setShader(sh[i]); c.drawRect(i * q, 0, i == 3 ? w : (i + 1) * q, h / 2f, p); }
            p.setShader(null);
            p.setAntiAlias(true);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2);
            p.setColor(Color.WHITE);
            float r = h * 0.13f;   // clear of the caption
            c.drawCircle(w / 2f, h * 0.66f, r, p);
            c.drawLine(w / 2f - r, h * 0.66f, w / 2f + r, h * 0.66f, p);
            c.drawLine(w / 2f, h * 0.66f - r, w / 2f, h * 0.66f + r, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** Lines at the very edge and at 2.5% and 5% in: the ones that are missing are cut by the TV's overscan. */
        private void edges(Canvas c, int w, int h) {
            c.drawColor(Color.BLACK);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1);
            float[] in = {0, .025f, .05f};
            int[] col = {Color.RED, Color.YELLOW, Color.GREEN};
            t.setTextSize(Ui.px(20));
            t.setTextAlign(Paint.Align.LEFT);
            for (int i = 0; i < in.length; i++) {
                float dx = w * in[i], dy = h * in[i];
                p.setColor(col[i]);
                c.drawRect(dx + .5f, dy + .5f, w - dx - .5f, h - dy - .5f, p);
                t.setColor(col[i]);
                if (i > 0) c.drawText("%" + (in[i] * 100), dx + Ui.px(8), h / 2f + i * Ui.px(28), t);
            }
            p.setColor(0xFF555555);
            c.drawLine(w / 2f, 0, w / 2f, h, p);
            c.drawLine(0, h / 2f, w, h / 2f, p);
            p.setStyle(Paint.Style.FILL);
        }

        private void caption(Canvas c, int w, int h) {
            String a = title(index) + "   " + (index + 1) + " / " + COUNT, b = help(index), k = L.t("Sağ / Sol: sonraki   ·   OK: yazıyı gizle   ·   Geri: kapat", "Right / Left: next   ·   OK: hide text   ·   Back: close")
                    + "   ·   " + w + "×" + h;
            float pad = Ui.px(28), bh = Ui.px(150), top = h - bh - Ui.px(60);
            Paint bg = new Paint();
            bg.setColor(0xD9000000);
            c.drawRoundRect(Ui.px(120), top, w - Ui.px(120), top + bh, Ui.px(18), Ui.px(18), bg);
            t.setTextAlign(Paint.Align.LEFT);
            t.setColor(0xFFF6F4EF); t.setTextSize(Ui.px(30));
            c.drawText(a, Ui.px(120) + pad, top + pad + Ui.px(26), t);
            t.setColor(0xFFDEDEE2); t.setTextSize(Ui.px(22));
            c.drawText(b, Ui.px(120) + pad, top + pad + Ui.px(66), t);
            t.setColor(0xFF9A9AA2); t.setTextSize(Ui.px(18));
            c.drawText(k, Ui.px(120) + pad, top + pad + Ui.px(100), t);
        }
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (Access.key(this, e)) return true;
        return super.dispatchKeyEvent(e);
    }
}
