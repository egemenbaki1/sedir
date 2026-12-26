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
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * Disko (the "disko" skeleton): a Saturday night in the 70s. A night-blue velvet curtain, one mirror ball turning slowly
 * on a chrome rod, its light dots sliding over the velvet and the glass, a perspective dance floor of frosted glass tiles
 * lit from below, a chrome lip, a lacquered step with a bulb strip and nine lacquer tiles sunk into it as the dock.
 * Focus is light from below: the focused tile burns gold, its light leaks into the neighbours; nothing scales or slides.
 * While music plays half the tiles cross-fade to the next colour on every beat (no flashing, about one change per tile
 * per second). Everything is measured on the 1920×1080 canvas of disko-konsept.html.
 *
 * Cost: the velvet, the floor base, the lip and the step are one bitmap per colour variant; tiles are path fills with
 * pre-tinted radial bitmap shaders inside a hardware layer that re-renders only while a tile is changing; the mirror
 * ball is a pre-rendered 24-frame loop (one facet column) drawn through a circle shader; at most 40 dot sprites. All
 * motion is capped at 30 fps and stops when the home screen is not in front.
 */
final class Disko {
    private Disko() { }

    // ================================================================== colours
    static final int CREAM = 0xFFF6E9DA, GOLD_LABEL = 0xFFF2B35A, PLUM = 0xFF2A0B24, GOLD_ICON = 0xFFFFD889;
    /** RGB (no alpha). */
    static final int GOLD = 0xFFCD6E, AMBER = 0xFFB060, WHITE = 0xFFFFFF;
    /** The four floor colours of each variant: Gün batımı, Gece mavisi, Altın çağ, Kadife. */
    static final int[][] TILES = {
            {0xFF2E88, 0xFF7A28, 0xFFC446, 0x7846FF},
            {0x466EFF, 0xAA46FF, 0xFF34A0, 0x28BEFF},
            {0xFFBA3C, 0xFF8C28, 0xFFDE82, 0xE65A32},
            {0xDC1E50, 0xFF5A78, 0xFFAA5A, 0x961E6E}};
    static final int[] WALL = {0x10123A, 0x0A0E30, 0x160E28, 0x1E0822};
    static final int[] SHADOW = {0xFFB0145E, 0xFF3A2AC8, 0xFFA8501A, 0xFF7A0A3A};
    static final int VARIANTS = 4;
    /** Pick-up colour of the dock groups (Ekran-Uyku, Alarm-Bugün-Müzik, Bakım…Ayarlar). */
    static final int[] GROUP_TILE = {0, 1, 3};

    static String variantName(int v) {
        switch (((v % VARIANTS) + VARIANTS) % VARIANTS) {
            case 1: return L.t("Gece mavisi", "Midnight blue");
            case 2: return L.t("Altın çağ", "Golden age");
            case 3: return L.t("Kadife", "Velvet");
            default: return L.t("Gün batımı", "Sunset");
        }
    }

    // ================================================================== geometry (the same constants as the draft)
    static final float F = 1250, K = 905, TW = .2f, GAP = .0055f;
    static final int ROWS = 3, C0 = -7, C1 = 7, COLS = C1 - C0 + 1, TILE_N = ROWS * COLS;
    /** The wall meets the floor here (≈ 566). */
    static final float BACK = K / (1 + ROWS * TW);
    static final float BALL_X = 662, BALL_Y = 236, BALL_R = 126;
    static final int BALL_FRAMES = 24, BALL_FACETS = 34, BALL_BANDS = 15, BALL_PX = 260;
    static final float BPM = 118;
    static final int ZONE_APPS = 0, ZONE_DOCK = 1, ZONE_OTHER = 2;
    static final float BULB_X0 = 214, BULB_GAP = 20.6f, BULB_Y = K + 24;
    static final int BULBS = 73;
    static final int SPOTS = 40, SPOTS_NIGHT = 20, SPOTS_REDUCED = 12;
    /** Column of the app tiles in front: x = 506 / 733 / 960 / 1187 / 1414. */
    static final float APP_TOP = 762;

    static float projX(float u, float z) { return 960 + u * F / z; }
    static float projY(float z) { return K / z; }
    static int tileIndex(int r, int c) { return r * COLS + (c - C0); }
    /** Diagonal stripes of the four colours: magenta, orange, gold, violet. */
    static int baseColor(int r, int c) { return ((c - C0) + r * 3) % 4; }
    static float tileCx(int r, int c) { return projX(c * TW, 1 + r * TW + TW / 2); }
    static float tileCy(int r) { return projY(1 + r * TW + TW / 2); }

    /** Corners front-left, front-right, back-right, back-left as {x0,y0,…,x3,y3}; row 0 is the front row. */
    static float[] tileQuad(int r, int c) {
        float z0 = 1 + r * TW, z1 = z0 + TW, u0 = (c - .5f) * TW, u1 = (c + .5f) * TW;
        float zf = z0 + GAP * .6f, zb = z1 - GAP * .6f;
        return new float[]{projX(u0 + GAP, zf), projY(zf), projX(u1 - GAP, zf), projY(zf),
                projX(u1 - GAP, zb), projY(zb), projX(u0 + GAP, zb), projY(zb)};
    }

    /** The front-row columns of n apps, centred (5 → -2…2). */
    static int[] appCols(int n) {
        n = Math.max(1, Math.min(5, n));
        int[] c = new int[n];
        for (int i = 0; i < n; i++) c[i] = i - n / 2;
        return c;
    }

    /** On every beat half the tiles step to the next colour; each tile changes on every second beat. */
    static int beatColor(int ci, int c, int r, int beatN) {
        int k = (beatN + ((c + 9) + r) % 2) / 2;
        return (ci + k) % 4;
    }

    static boolean beatBright(int c, int r, int beatN) { return ((c + r + beatN) % 3) == 0; }

    /**
     * The target light of one tile: out[0] intensity (0…1), out[1] colour index (0…3, or -1 = gold focus).
     * zone: ZONE_APPS / ZONE_DOCK / ZONE_OTHER; focusCol: the focused app's column; appMin/appMax: app columns.
     */
    static void target(int r, int c, boolean playing, boolean night, int zone, int focusCol, int appMin, int appMax, int beatN, float[] out) {
        float i = night ? .16f : .3f;
        int ci = baseColor(r, c);
        if (playing) {
            ci = beatColor(ci, c, r, beatN);
            i = .4f + (beatBright(c, r, beatN) ? .12f : 0);
        }
        if (r == 0 && c >= appMin && c <= appMax) i = Math.min(i + .08f, .46f);
        if (zone == ZONE_APPS) {
            int d = Math.abs(c - focusCol);
            if (r == 0 && d == 0) { i = 1; ci = -1; }
            else if (d + r == 1) i = Math.max(i, night ? .36f : .56f);          // the light leaks into the neighbours
            else if (d <= 1 && r == 1) i = Math.max(i, night ? .26f : .42f);
        }
        if (zone == ZONE_DOCK && r == 0) i *= .8f;
        out[0] = night ? Math.min(i, ci == -1 ? .85f : .36f) : i;
        out[1] = ci;
    }

    /** Revolutions per minute of the ball: 0.55 playing, 0.25 at night, 0.4 otherwise. */
    static float rpm(boolean playing, boolean night) { return playing ? .55f : night ? .25f : .4f; }

    /** The pre-rendered loop is one facet column (2π/34); 24 frames per column. */
    static int ballFrame(double rot) {
        double col = Math.PI * 2 / BALL_FACETS;
        double f = rot / col;
        f -= Math.floor(f);
        return Math.min(BALL_FRAMES - 1, (int) (f * BALL_FRAMES));
    }

    /** A light dot slides linearly across a 2400 px strip (it enters and leaves off screen). */
    static float spotX(double lon, double rot) {
        double f = (lon + rot) / (Math.PI * 2);
        f -= Math.floor(f);
        return (float) (f * 2400 - 240);
    }

    static boolean nightHour(int h) { return h >= 0 && h < 6; }

    // ================================================================== small colour helpers (RGB ints)
    static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (clamp8(ar + (br - ar) * t) << 16) | (clamp8(ag + (bg - ag) * t) << 8) | clamp8(ab + (bb - ab) * t);
    }

    static int scale(int c, float k) {
        return (clamp8(((c >> 16) & 255) * k) << 16) | (clamp8(((c >> 8) & 255) * k) << 8) | clamp8((c & 255) * k);
    }

    static int argb(float a, int rgb) { return (clamp8(a * 255) << 24) | (rgb & 0xFFFFFF); }

    private static int clamp8(float v) { return Math.max(0, Math.min(255, Math.round(v))); }

    static Typeface font(Context c, String name, int weight) { return Depo.font(c, name, weight); }

    private static final PathInterpolator EASE = new PathInterpolator(.2f, .8f, .2f, 1f);

    /** Baseline of a text line whose box starts at top; lineH ≤ 0 means the font's own line height. */
    static float baseline(Paint p, float top, float lineH) {
        Paint.FontMetrics fm = p.getFontMetrics();
        float content = fm.descent - fm.ascent;
        return top + (lineH > 0 ? (lineH - content) / 2f : 0) - fm.ascent;
    }

    /** Things re-tinted when the colour variant changes. */
    interface Tint { void tint(int variant); }

    // ================================================================== sprites
    private static Bitmap dotSprite() {
        Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(32, 32, 32, new int[]{0xFFFFFFFF, 0xF2FFFFFF, 0x59FFFFFF, 0x00FFFFFF},
                new float[]{0, .16f, .3f, 1}, Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, 64, 64, p);
        return b;
    }

    private static Bitmap starSprite(Bitmap dot) {
        Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(dot, null, new RectF(16, 16, 48, 48), p);
        p.setShader(new RadialGradient(32, 32, 32, 0xE6FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(0, 31, 64, 33, p);
        c.drawRect(31, 0, 33, 64, p);
        return b;
    }

    /** The sprite tinted toward a colour (the draft's mix(col, white, .55)). */
    private static Bitmap tinted(Bitmap base, int rgb) {
        Bitmap b = Bitmap.createBitmap(base.getWidth(), base.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawBitmap(base, 0, 0, null);
        Paint p = new Paint();
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        p.setColor(0xFF000000 | mix(rgb, WHITE, .55f));
        c.drawRect(0, 0, b.getWidth(), b.getHeight(), p);
        return b;
    }

    /** Radial glow of a lit tile at intensity I: warm core, coloured middle, dark corners (fog = 1). */
    static Bitmap glowBitmap(int col, float in) {
        Bitmap b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        float k = (float) Math.min(1, Math.sqrt(in));
        int[] cs = {argb(k, mix(col, 0xFFFAEB, .3f + .4f * in)), argb(.85f * k, mix(col, 0xFFF5E6, .08f + .3f * in)),
                argb(k * (.3f + .4f * in), col), argb(k * .05f + in * .25f, mix(col, 0, .6f))};
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(64, 64, 64, cs, new float[]{0, .18f, .5f, 1}, Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, 128, 128, p);
        return b;
    }

    // ================================================================== the stage: velvet, floor base, lip, step (one bitmap per variant)
    static Bitmap makeStage(int v) {
        Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        int w = WALL[v];
        int[] t = TILES[v];
        Random rnd = new Random(7);
        int back = (int) Math.ceil(BACK);

        // velvet: dark ceiling, the colour, slightly lighter where it meets the floor
        p.setShader(new LinearGradient(0, 0, 0, BACK, new int[]{0xFF000000 | scale(w, .45f), 0xFF000000 | w, 0xFF000000 | scale(w, 1.15f)},
                new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 1920, BACK, p);
        // pleats: irregular soft vertical bands
        int lit1 = mixToward(w, 4, 40), lit2 = mixToward(w, 5, 60);
        float x = -20;
        while (x < 1960) {
            float pw = 46 + rnd.nextFloat() * 40, a = .05f + rnd.nextFloat() * .07f;
            p.setShader(new LinearGradient(x, 0, x + pw, 0, new int[]{0x38000000, argb(a, lit1), argb(a * 1.4f, lit2), 0x3D000000},
                    new float[]{0, .42f, .55f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(x, 0, x + pw, BACK, p);
            x += pw;
        }
        p.setShader(null);
        // velvet pile: fine grain (also breaks the gradient banding on an 8-bit panel)
        int[] px = new int[1920];
        for (int y = 0; y < back; y++) {
            b.getPixels(px, 0, 1920, 0, y, 1920, 1);
            for (int i = 0; i < 1920; i++) {
                int n = Math.round((rnd.nextFloat() - .5f) * 10), cc = px[i];
                int r = Math.max(0, Math.min(255, ((cc >> 16) & 255) + n)), g = Math.max(0, Math.min(255, ((cc >> 8) & 255) + n)), bl = Math.max(0, Math.min(255, (cc & 255) + n));
                px[i] = 0xFF000000 | (r << 16) | (g << 8) | bl;
            }
            b.setPixels(px, 0, 1920, 0, y, 1920, 1);
        }
        // ceiling darkness
        p.setShader(new LinearGradient(0, 0, 0, 260, 0xD903020A, 0x0003020A, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 1920, 260, p);
        // the floor's light on the lower velvet
        p.setShader(new LinearGradient(0, BACK - 240, 0, BACK, new int[]{argb(0, t[0]), argb(.10f, t[0]), argb(.22f, t[1])},
                new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, BACK - 240, 1920, BACK, p);
        // the pin spot's soft halo around the ball
        p.setShader(new RadialGradient(BALL_X, BALL_Y, 330, new int[]{0x29D2C8FF, 0x29D2C8FF, 0x00D2C8FF},
                new float[]{0, 40 / 330f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 1920, BACK, p);
        // chrome skirting
        float ry = BACK - 7;
        p.setShader(new LinearGradient(0, ry, 0, ry + 9, new int[]{0xFF2B2238, 0xFFEFE6F6, 0xFF6D5D82, 0xFF120C1C},
                new float[]{0, .35f, .55f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, ry, 1920, ry + 9, p);
        p.setShader(null);

        // ---- floor: dark grout, tile bodies, frosted glass, glass edges, chrome grid
        p.setColor(0xFF0A0610);
        c.drawRect(0, BACK, 1920, 1080, p);
        Bitmap frost = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        {
            Canvas fc = new Canvas(frost);
            Paint fp = new Paint();
            Random fr = new Random(3);
            for (int i = 0; i < 380; i++) {
                fp.setColor(argb(fr.nextFloat() * .5f, WHITE));
                float fx = fr.nextFloat() * 64, fy = fr.nextFloat() * 64;
                fc.drawRect(fx, fy, fx + 1, fy + 1, fp);
            }
        }
        Paint frostP = new Paint(Paint.ANTI_ALIAS_FLAG);
        frostP.setShader(new BitmapShader(frost, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        frostP.setAlpha(18);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.2f);
        edge.setColor(0x1AFFF0FA);
        Path q = new Path();
        for (int r = 0; r < ROWS; r++) for (int col = C0; col <= C1; col++) {
            float[] qd = tileQuad(r, col);
            quadPath(q, qd);
            p.setColor(0xFF000000 | mix(0x0C0714, t[baseColor(r, col)], .07f));
            c.drawPath(q, p);
            c.drawPath(q, frostP);
            c.drawLine(qd[6], qd[7] + .5f, qd[4], qd[5] + .5f, edge);
        }
        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setStrokeWidth(1);
        grid.setColor(0x1AEBD7FA);
        for (int col = C0; col <= C1 + 1; col++) {
            float u = (col - .5f) * TW;
            c.drawLine(projX(u, 1), projY(1), projX(u, 1 + ROWS * TW), projY(1 + ROWS * TW), grid);
        }
        for (int r = 1; r < ROWS; r++) { float y = projY(1 + r * TW); c.drawLine(0, y, 1920, y, grid); }

        // ---- front edge: chrome lip, lacquered step, two gloss bands, the bulb channel
        float y0 = K;
        p.setShader(new LinearGradient(0, y0, 0, y0 + 12, new int[]{0xFFF4ECF8, 0xFFA596B8, 0xFF3B2F4A, 0xFF0D0814},
                new float[]{0, .3f, .6f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, y0, 1920, y0 + 12, p);
        p.setShader(new LinearGradient(0, y0 + 12, 0, 1080, new int[]{0xFF1E0C22, 0xFF14081A, 0xFF07040C},
                new float[]{0, .25f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, y0 + 12, 1920, 1080, p);
        p.setShader(new LinearGradient(0, y0 + 14, 0, y0 + 40, 0x1AFFDCF0, 0x00FFDCF0, Shader.TileMode.CLAMP));
        c.drawRect(0, y0 + 14, 1920, y0 + 40, p);
        p.setShader(new LinearGradient(0, y0 + 120, 0, y0 + 175, new int[]{0x00FFC8E6, 0x12FFC8E6, 0x00FFC8E6},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, y0 + 120, 1920, y0 + 175, p);
        p.setShader(null);
        p.setColor(0xFF06030A);
        c.drawRect(196, y0 + 15, 1724, y0 + 33, p);
        p.setColor(0x4DDECCEC);
        c.drawRect(196, y0 + 33, 1724, y0 + 34.5f, p);
        p.setColor(0xCC000000);
        c.drawRect(196, y0 + 14, 1724, y0 + 15.5f, p);

        // ---- the ball's chrome rod, motor cap and its shadow (the ball itself is the loop)
        float cx = BALL_X, cy = BALL_Y, br = BALL_R;
        p.setShader(new LinearGradient(cx - 5, 0, cx + 5, 0, new int[]{0xFF3A3046, 0xFFE8E0F2, 0xFF2A2236}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(cx - 3, 0, cx + 3, cy - br + 6, p);
        p.setShader(null);
        p.setColor(0xFF0D0816);
        c.drawOval(cx - 20, cy - br - 3, cx + 20, cy - br + 11, p);
        p.setShader(new LinearGradient(cx - 18, 0, cx + 18, 0, new int[]{0xFF4B405C, 0xFFF1EAF8, 0xFF3A3048}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(cx - 16, cy - br - 14, cx + 16, cy - br + 2, p);
        return b;
    }

    private static int mixToward(int w, int mul, int add) {
        int r = Math.min(255, ((w >> 16) & 255) * mul + add), g = Math.min(255, ((w >> 8) & 255) * mul + add), b = Math.min(255, (w & 255) * mul + add);
        return (r << 16) | (g << 8) | b;
    }

    static void quadPath(Path p, float[] q) {
        p.rewind();
        p.moveTo(q[0], q[1]);
        p.lineTo(q[2], q[3]);
        p.lineTo(q[4], q[5]);
        p.lineTo(q[6], q[7]);
        p.close();
    }

    // ================================================================== the mirror ball loop
    private static final float[] LIGHT = norm(-.55f, .62f, .56f);

    private static float[] norm(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    /** A hash in 0…1 for (band, slot): the facet noise belongs to the screen slot so the loop closes without a seam. */
    private static float hash(int b, int j) {
        int h = b * 73856093 ^ j * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535f;
    }

    /** One frame of the loop (frame 0…23): each band slides by one of its own facets per loop, so frame 24 = frame 0. */
    static Bitmap ballFrameBitmap(int v, int frame, Bitmap glint) {
        Bitmap bmp = Bitmap.createBitmap(BALL_PX, BALL_PX, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        c.drawColor(0xFF0A0712);
        float cx = BALL_PX / 2f, cy = BALL_PX / 2f, r = BALL_R;
        int[] t = TILES[v];
        int wall = scale(WALL[v], 2.4f);
        Path q = new Path();
        float f = frame / (float) BALL_FRAMES;
        float[] gx = new float[64], gy = new float[64], gs = new float[64];
        int gn = 0;
        for (int b = 0; b < BALL_BANDS; b++) {
            double la0 = -Math.PI / 2 + b * Math.PI / BALL_BANDS, la1 = la0 + Math.PI / BALL_BANDS, lam = (la0 + la1) / 2;
            int n = Math.max(6, (int) Math.round(BALL_FACETS * Math.cos(lam)));
            double step = Math.PI * 2 / n, shift = f * step;
            for (int j = 0; j < n; j++) {
                double lo0 = j * step + shift, lo1 = lo0 + step, lom = (lo0 + lo1) / 2;
                double nz = Math.cos(lam) * Math.cos(lom);
                if (nz < -.05) continue;
                double sh = .07, a0 = la0 + sh * (la1 - la0), a1 = la1 - sh * (la1 - la0), o0 = lo0 + sh * step, o1 = lo1 - sh * step;
                q.rewind();
                q.moveTo((float) (cx + r * Math.cos(a0) * Math.sin(o0)), (float) (cy - r * Math.sin(a0)));
                q.lineTo((float) (cx + r * Math.cos(a0) * Math.sin(o1)), (float) (cy - r * Math.sin(a0)));
                q.lineTo((float) (cx + r * Math.cos(a1) * Math.sin(o1)), (float) (cy - r * Math.sin(a1)));
                q.lineTo((float) (cx + r * Math.cos(a1) * Math.sin(o0)), (float) (cy - r * Math.sin(a1)));
                q.close();
                double n0 = Math.cos(lam) * Math.sin(lom), n1 = Math.sin(lam);
                double r0 = 2 * nz * n0, r1 = 2 * nz * n1, r2 = 2 * nz * nz - 1;
                double spec = r0 * LIGHT[0] + r1 * LIGHT[1] + r2 * LIGHT[2];
                float noise = hash(b, j) + (hash(b, (j + 1) % n) - hash(b, j)) * f;
                int col;
                if (r1 > .15) col = mix(0x121028, 0x383860, noise * .8f);                                  // the dark ceiling
                else if (r1 < -.25) col = mix(t[(int) Math.floor((r0 + 1) * 3.5 + noise * 2) % 4], 0x1E0A1E, .25f + noise * .35f);   // DS3: the floor
                else col = mix(wall, 0x968CBE, noise * .45f);                                              // the velvet
                float rim = (float) Math.max(.25, Math.pow(Math.max(0, nz), .55));
                col = scale(col, rim);
                if (spec > .93) col = mix(col, 0xFFFAF0, (float) Math.min(1, (spec - .93) / .06));
                p.setColor(0xFF000000 | col);
                c.drawPath(q, p);
                if (spec > .975 && gn < gx.length) {
                    gx[gn] = (float) (cx + r * Math.cos(lam) * Math.sin(lom));
                    gy[gn] = (float) (cy - r * Math.sin(lam));
                    gs[gn] = (float) ((spec - .975) / .025);
                    gn++;
                }
            }
        }
        // rim darkening and a soft top sheen
        p.setColor(0xFF000000);
        p.setShader(new RadialGradient(cx - r * .15f, cy - r * .17f, r * 1.15f, new int[]{0x0FFFFFFF, 0x0FFFFFFF, 0x00000000, 0x8C000000},
                new float[]{0, .2f, .68f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, BALL_PX, BALL_PX, p);
        p.setShader(null);
        Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        gp.setAlpha(230);
        RectF rf = new RectF();
        for (int i = 0; i < gn; i++) {
            float s = 14 + gs[i] * 18;
            rf.set(gx[i] - s / 2, gy[i] - s / 2, gx[i] + s / 2, gy[i] + s / 2);
            c.drawBitmap(glint, null, rf, gp);
        }
        return bmp;
    }

    // ================================================================== the scene (velvet + floor in a layer, dots + ball on top)
    static final class Scene extends FrameLayout {
        private final Floor floor;
        private final Fx fx;
        /** Is music playing (the wall player's media session). */
        BooleanSupplier playing = () -> false;
        /** Called when the beat or the play state changes (the music view's mini floor). */
        Runnable onBeat;
        /** Views re-tinted with the variant (dock keys, clock, weather, music). */
        final List<Tint> tints = new ArrayList<>();

        int variant = -1;
        private int zone = ZONE_APPS, focusCol = 0;
        private float litX = -1;
        private int[] cols = appCols(5);
        private boolean nightHour;
        private String demo;
        private MotionBudget.Mode mode = MotionBudget.Mode.FULL;

        private boolean active, winFocus = true, visible = true, scheduled, wasPlay, dirty = true;
        private long last;
        double rot;
        private float beatClock;
        int beatN;
        private int shownFrame = -1;

        // tiles: intensity, colour A → colour B cross-fade (index 0…3, 4 = gold)
        private final float[] curI = new float[TILE_N], mixT = new float[TILE_N];
        private final int[] colA = new int[TILE_N], colB = new int[TILE_N];
        private final float[] tgt = new float[2];
        private final float[][] quads = new float[TILE_N][];
        private final Path[] paths = new Path[TILE_N];

        // art (per variant)
        private Bitmap stage;
        private final int[] pal = new int[5];
        private BitmapShader[][][] tileSh;   // [tile][colour 0…4][low, high]
        private final Shader[] reflSh = new Shader[5];
        private Bitmap[] spotSpr;            // [colour 0…3] dots, [4…7] stars
        private Bitmap bulbAmber, bulbGold, ballStar;
        private final Bitmap dot = dotSprite(), star = starSprite(dot);
        private volatile int ballGen;
        private BitmapShader[] ballSh;
        private Bitmap[] ballFrames;

        // light dots
        private final float[] spLon = new float[SPOTS], spY = new float[SPOTS], spS = new float[SPOTS], spA = new float[SPOTS];
        private final int[] spC = new int[SPOTS];
        private final boolean[] spStar = new boolean[SPOTS];
        private final float starX, starY;

        Scene(Context c, int startVariant) {
            super(c);
            setWillNotDraw(true);
            setClipChildren(false);
            for (int r = 0; r < ROWS; r++) for (int col = C0; col <= C1; col++) {
                int i = tileIndex(r, col);
                quads[i] = tileQuad(r, col);
                paths[i] = new Path();
                quadPath(paths[i], quads[i]);
            }
            Random sr = new Random(21);
            for (int i = 0; i < SPOTS; i++) {
                spLon[i] = (float) (sr.nextFloat() * Math.PI * 2);
                spY[i] = i < 26 ? 30 + sr.nextFloat() * (BACK - 60) : BACK + 12 + sr.nextFloat() * 330;
                spS[i] = 12 + sr.nextFloat() * 16;
                spStar[i] = sr.nextFloat() < .25f;
                spC[i] = (int) (sr.nextFloat() * 4);
                spA[i] = .55f + sr.nextFloat() * .4f;
            }
            float[] h = norm(LIGHT[0], LIGHT[1], LIGHT[2] + 1);
            starX = BALL_X + BALL_R * h[0];
            starY = BALL_Y - BALL_R * h[1];
            mode = new MotionBudget().currentMode(c);
            floor = new Floor(c);
            fx = new Fx(c);
            addView(floor, new LayoutParams(-1, -1));
            addView(fx, new LayoutParams(-1, -1));
            setVariant(startVariant);
            stepTiles(0, false, false, true);
        }

        // ---------------------------------------------------------- state from the activity
        void setVariant(int v) {
            v = ((v % VARIANTS) + VARIANTS) % VARIANTS;
            if (v == variant) return;
            variant = v;
            buildArt();
            buildBall();
            for (Tint t : tints) t.tint(v);
            dirty = true;
            kick();
        }

        void addTint(Tint t) {
            tints.add(t);
            if (variant >= 0) t.tint(variant);
        }

        /** The apps' front-row columns (count of apps). */
        void setAppCount(int n) {
            cols = appCols(n);
            dirty = true;
            kick();
        }

        void focusApp(int index) {
            zone = ZONE_APPS;
            focusCol = cols[Math.max(0, Math.min(cols.length - 1, index))];
            litX = -1;
            dirty = true;
            kick();
        }

        void focusKey(float x) {
            zone = ZONE_DOCK;
            litX = x;
            dirty = true;
            kick();
        }

        void focusOther() {
            zone = ZONE_OTHER;
            litX = -1;
            dirty = true;
            kick();
        }

        void setHour(int h) {
            boolean n = nightHour(h);
            if (n == nightHour) return;
            nightHour = n;
            dirty = true;
            kick();
        }

        /** adb test hook: "play", "night", "idle" or null (real state). */
        void setDemo(String d) {
            demo = d == null || d.isEmpty() || "off".equals(d) ? null : d;
            dirty = true;
            if (onBeat != null) onBeat.run();
            kick();
        }

        boolean isPlaying() {
            if (demo != null) return "play".equals(demo);
            try { return playing.getAsBoolean(); } catch (Exception e) { return false; }
        }

        boolean isNight(boolean play) {
            if (demo != null) return "night".equals(demo);
            return nightHour && !play;
        }

        int palette(int i) { return pal[i]; }

        void setActive(boolean a) {
            if (active == a) return;
            active = a;
            if (a) {
                mode = new MotionBudget().currentMode(getContext());
                last = 0;
                kick();
            } else { removeCallbacks(loop); scheduled = false; }   // else a later kick() would wait for a frame that never comes
        }

        @Override public void onWindowFocusChanged(boolean has) {
            super.onWindowFocusChanged(has);
            winFocus = has;
            if (has) { last = 0; kick(); }
        }

        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            visible = v == VISIBLE;
            if (visible) { last = 0; kick(); }
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(loop);
            scheduled = false;
        }

        private boolean running() { return active && winFocus && visible && isAttachedToWindow(); }

        // ---------------------------------------------------------- the 30 fps loop
        private final Runnable loop = () -> { scheduled = false; frame(); };

        private void kick() {
            if (scheduled) return;
            scheduled = true;
            postOnAnimation(loop);
        }

        private void frame() {
            long now = SystemClock.uptimeMillis();
            float dt = last == 0 ? 1 / 30f : Math.min(.1f, (now - last) / 1000f);
            last = now;
            boolean run = running();
            boolean play = isPlaying(), night = isNight(play);
            boolean moving = run && mode != MotionBudget.Mode.OFF;
            boolean beat = false;
            if (moving) {
                rot += dt * rpm(play, night) * Math.PI * 2 / 60;
                if (play) {
                    beatClock += dt;
                    float per = 60f / BPM;
                    while (beatClock >= per) { beatClock -= per; beatN++; beat = true; }
                }
            }
            if (play != wasPlay) { wasPlay = play; beat = true; dirty = true; }
            boolean changed = stepTiles(dt, play && mode == MotionBudget.Mode.FULL, night, !moving);
            if (changed || dirty) { dirty = false; floor.invalidate(); changed = true; }
            int bf = mode == MotionBudget.Mode.FULL ? ballFrame(rot) : 0;
            if (moving || bf != shownFrame) fx.invalidate();
            if (beat && onBeat != null) onBeat.run();
            if (run && (moving || changed)) {
                scheduled = true;
                postOnAnimationDelayed(loop, Motion.frameMs(33));   // ≤ 30 fps
            }
        }

        /** Moves every tile toward its target light; returns whether anything changed. */
        private boolean stepTiles(float dt, boolean beats, boolean night, boolean snap) {
            float k = snap ? 1 : 1 - (float) Math.exp(-dt / (beats ? .16f : .07f));
            float kf = snap ? 1 : 1 - (float) Math.exp(-dt / .06f);
            boolean any = false;
            int amin = cols[0], amax = cols[cols.length - 1];
            for (int r = 0; r < ROWS; r++) for (int c = C0; c <= C1; c++) {
                int i = tileIndex(r, c);
                target(r, c, beats, night, zone, focusCol, amin, amax, beatN, tgt);
                int tc = tgt[1] < 0 ? 4 : (int) tgt[1];
                float ti = tgt[0];
                if (tc != colB[i]) {
                    if (mixT[i] >= .5f) colA[i] = colB[i];
                    colB[i] = tc;
                    mixT[i] = colA[i] == tc ? 1 : 0;
                    any = true;
                }
                float kk = tc == 4 || curI[i] > .9f ? kf : k;
                if (mixT[i] < 1) {
                    mixT[i] += (1 - mixT[i]) * kk;
                    if (1 - mixT[i] < .004f) { mixT[i] = 1; colA[i] = colB[i]; }
                    any = true;
                }
                if (curI[i] != ti) {
                    curI[i] += (ti - curI[i]) * kk;
                    if (Math.abs(ti - curI[i]) < .002f) curI[i] = ti;
                    any = true;
                }
            }
            return any;
        }

        // ---------------------------------------------------------- art
        private void buildArt() {
            int v = variant;
            stage = makeStage(v);
            for (int i = 0; i < 4; i++) pal[i] = TILES[v][i];
            pal[4] = GOLD;
            Bitmap[][] glow = new Bitmap[5][2];
            for (int i = 0; i < 5; i++) { glow[i][0] = glowBitmap(pal[i], .3f); glow[i][1] = glowBitmap(pal[i], 1f); }
            BitmapShader[][][] sh = new BitmapShader[TILE_N][5][2];
            Matrix m = new Matrix();
            for (int r = 0; r < ROWS; r++) for (int c = C0; c <= C1; c++) {
                int i = tileIndex(r, c);
                float z0 = 1 + r * TW, zm = z0 + TW / 2;
                float tw = TW * F / zm, th = projY(z0) - projY(z0 + TW);
                float rx = tw * .78f, ry = rx * (th / tw * 1.1f);
                float cx = tileCx(r, c), cy = tileCy(r);
                m.setScale(2 * rx / 128f, 2 * ry / 128f);
                m.postTranslate(cx - rx, cy - ry);
                for (int col = 0; col < 5; col++) for (int pr = 0; pr < 2; pr++) {
                    if (col == 4 && r > 0) continue;   // only the front row turns gold
                    BitmapShader s = new BitmapShader(glow[col][pr], Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    s.setLocalMatrix(m);
                    sh[i][col][pr] = s;
                }
            }
            tileSh = sh;
            for (int i = 0; i < 5; i++) reflSh[i] = new LinearGradient(0, K + 12, 0, K + 60, 0xFF000000 | pal[i], pal[i] & 0xFFFFFF, Shader.TileMode.CLAMP);
            Bitmap[] spr = new Bitmap[8];
            for (int i = 0; i < 4; i++) {
                int col = i == 3 ? WHITE : pal[i];
                spr[i] = tinted(dot, col);
                spr[4 + i] = tinted(star, col);
            }
            spotSpr = spr;
            if (bulbAmber == null) {
                bulbAmber = tinted(dot, AMBER);
                bulbGold = tinted(dot, GOLD);
                ballStar = tinted(star, 0xFFF8EC);
            }
        }

        private void buildBall() {
            final int gen = ++ballGen;
            final int v = variant;
            final int n = mode == MotionBudget.Mode.FULL ? BALL_FRAMES : 1;   // reduced: one still frame
            final Bitmap glint = tinted(star, 0xFFFAF0);
            Thread t = new Thread(() -> {
                Bitmap[] fr = new Bitmap[n];
                BitmapShader[] sh = new BitmapShader[n];
                Matrix m = new Matrix();
                m.setTranslate(BALL_X - BALL_PX / 2f, BALL_Y - BALL_PX / 2f);
                for (int i = 0; i < n; i++) {
                    if (gen != ballGen) return;
                    fr[i] = ballFrameBitmap(v, i, glint);
                    sh[i] = new BitmapShader(fr[i], Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    sh[i].setLocalMatrix(m);
                }
                post(() -> {
                    if (gen != ballGen) return;
                    ballFrames = fr;
                    ballSh = sh;
                    shownFrame = -1;
                    fx.invalidate();
                });
            }, "disko-ball");
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        }

        /** Bytes held by the ball loop (for the memory note in the PR). */
        long ballBytes() {
            Bitmap[] f = ballFrames;
            long s = 0;
            if (f != null) for (Bitmap b : f) if (b != null) s += b.getAllocationByteCount();
            return s;
        }

        // ---------------------------------------------------------- the floor layer
        final class Floor extends View {
            private final Paint pBmp = new Paint(Paint.FILTER_BITMAP_FLAG);
            private final Paint pTile = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint pDepth = new Paint();
            private final Paint pAdd = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            private final Paint pHaze = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            private final Paint pLake = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            private final Paint pRefl = new Paint();
            private final Paint pBulb = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rf = new RectF();
            private final float[] fog = {1, .78f, .6f};

            Floor(Context c) {
                super(c);
                setLayerType(LAYER_TYPE_HARDWARE, null);   // re-rendered only while a tile is changing
                pLine.setStyle(Paint.Style.STROKE);
                pLine.setStrokeWidth(2);
                pLine.setStrokeCap(Paint.Cap.ROUND);
                pDepth.setShader(new LinearGradient(0, BACK, 0, BACK + 120, 0x8C06030E, 0x0006030E, Shader.TileMode.CLAMP));
                PorterDuffXfermode add = new PorterDuffXfermode(PorterDuff.Mode.ADD);
                pAdd.setXfermode(add);
                pHaze.setXfermode(add);
                pHaze.setShader(new RadialGradient(0, 0, 260, 0xFFFFC878, 0x00FFAA5A, Shader.TileMode.CLAMP));
                pLake.setXfermode(add);
                pLake.setShader(new RadialGradient(0, 0, 150, 0x4DFFBE64, 0x00FF9650, Shader.TileMode.CLAMP));
            }

            @Override protected void onDraw(Canvas c) {
                float s = getWidth() / 1920f;
                if (s <= 0 || stage == null) return;
                c.save();
                c.scale(s, s);
                c.drawBitmap(stage, 0, 0, pBmp);
                boolean play = wasPlay, night = isNight(play);
                for (int r = 0; r < ROWS; r++) for (int col = C0; col <= C1; col++) drawTile(c, r, tileIndex(r, col));
                c.drawRect(0, BACK, 1920, BACK + 120, pDepth);

                // a warm haze over the lit app tile (additive sprite, squashed)
                for (int col : cols) {
                    int i = tileIndex(0, col);
                    float g = Math.max(0, Math.min(1, (curI[i] - .6f) / .4f)) * (colB[i] == 4 ? 1 : mixT[i] < 1 && colA[i] == 4 ? 1 - mixT[i] : 0);
                    if (g < .01f) continue;
                    pHaze.setAlpha(Math.round(255 * g * (night ? .16f : .26f)));
                    c.save();
                    c.translate(tileCx(0, col), tileCy(0) - 20);
                    c.scale(1, .62f);
                    c.drawCircle(0, 0, 260, pHaze);
                    c.restore();
                }

                // the floor's light on the lacquer, column by column
                for (int col = C0; col <= C1; col++) {
                    int i = tileIndex(0, col);
                    float[] q = quads[i];
                    float a = curI[i] * .38f;
                    if (colA[i] != colB[i] && mixT[i] < 1) {
                        refl(c, q, colA[i], a * (1 - mixT[i]));
                        refl(c, q, colB[i], a * mixT[i]);
                    } else refl(c, q, colB[i], a);
                }

                // the bulb strip
                float lx = zone == ZONE_APPS ? tileCx(0, focusCol) : -9999;
                for (int b = 0; b < BULBS; b++) {
                    float x = BULB_X0 + b * BULB_GAP, a = .42f;
                    boolean gold = false;
                    if (zone == ZONE_APPS && Math.abs(x - lx) < 104) { a = .55f; gold = true; }
                    if (zone == ZONE_DOCK && litX >= 0) {
                        if (Math.abs(x - litX) < 66) { a = 1; gold = true; } else { a = .32f; gold = false; }
                    }
                    if (night) a *= .7f;
                    int col = gold ? GOLD : AMBER;
                    pBulb.setColor(0xFF000000 | mix(0x3C1E28, col, Math.min(1, a + .2f)));
                    c.drawCircle(x, BULB_Y, 4.4f, pBulb);
                    if (a > .3f) {
                        float gs = a > .9f ? 34 : 20;
                        pAdd.setAlpha(Math.round(255 * a * .8f));
                        rf.set(x - gs / 2, BULB_Y - gs / 2, x + gs / 2, BULB_Y + gs / 2);
                        c.drawBitmap(gold ? bulbGold : bulbAmber, null, rf, pAdd);
                    }
                }
                if (zone == ZONE_DOCK && litX >= 0) {   // warm light under the focused key
                    c.save();
                    c.translate(litX, BULB_Y + 6);
                    c.scale(1, .55f);
                    c.drawCircle(0, 0, 150, pLake);
                    c.restore();
                }
                c.restore();
            }

            private void refl(Canvas c, float[] q, int col, float a) {
                if (a < .004f) return;
                pRefl.setShader(reflSh[col]);
                pRefl.setAlpha(Math.round(255 * Math.min(1, a)));
                c.drawRect(q[0], K + 12, q[2], K + 60, pRefl);
            }

            private void drawTile(Canvas c, int r, int i) {
                float in = curI[i], fg = fog[r];
                float lo, hi;
                if (in <= .3f) { lo = (float) Math.sqrt(in / .3f); hi = 0; }
                else { hi = (in - .3f) / .7f; lo = 1 - hi; }
                if (colA[i] != colB[i] && mixT[i] < 1) {
                    layer(c, i, colA[i], fg * (1 - mixT[i]), lo, hi);
                    layer(c, i, colB[i], fg * mixT[i], lo, hi);
                } else layer(c, i, colB[i], fg, lo, hi);
                // the glass's front edge catches its own light
                int col = mixT[i] >= .5f ? colB[i] : colA[i];
                float[] q = quads[i];
                pLine.setColor(argb(.15f + in * .5f, mix(pal[col], WHITE, .3f)));
                c.drawLine(q[0] + 3, q[1] - 1, q[2] - 3, q[3] - 1, pLine);
            }

            private void layer(Canvas c, int i, int col, float w, float lo, float hi) {
                BitmapShader[] s = tileSh[i][col];
                if (s[0] == null) return;
                if (lo * w > .004f) {
                    pTile.setShader(s[0]);
                    pTile.setAlpha(Math.round(255 * Math.min(1, lo * w)));
                    c.drawPath(paths[i], pTile);
                }
                if (hi * w > .004f) {
                    pTile.setShader(s[1]);
                    pTile.setAlpha(Math.round(255 * Math.min(1, hi * w)));
                    c.drawPath(paths[i], pTile);
                }
            }
        }

        // ---------------------------------------------------------- light dots and the ball
        final class Fx extends View {
            private final Paint pSpot = new Paint(Paint.FILTER_BITMAP_FLAG);
            private final Paint pBall = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            private final RectF rf = new RectF();

            Fx(Context c) { super(c); }

            @Override protected void onDraw(Canvas c) {
                float s = getWidth() / 1920f;
                if (s <= 0 || spotSpr == null) return;
                c.save();
                c.scale(s, s);
                boolean play = wasPlay, night = isNight(play);
                int n = mode == MotionBudget.Mode.FULL ? (night ? SPOTS_NIGHT : SPOTS) : SPOTS_REDUCED;
                float dim = night ? .55f : 1;
                for (int i = 0; i < n; i++) {
                    double f = (spLon[i] + rot) / (Math.PI * 2);
                    f -= Math.floor(f);
                    float x = (float) (f * 2400 - 240);
                    if (x < -40 || x > 1960) continue;
                    float cz = (float) Math.min(1, Math.sin(f * Math.PI) * 2.5);
                    boolean onFloor = spY[i] > BACK;
                    float w = spS[i] * (onFloor ? 1.3f : 1), h = w * (onFloor ? .4f : 1);
                    float a = spA[i] * cz * dim * (onFloor ? .5f : 1);
                    if (a < .01f) continue;
                    pSpot.setAlpha(Math.round(255 * Math.min(1, a)));
                    rf.set(x - w / 2, spY[i] - h / 2, x + w / 2, spY[i] + h / 2);
                    c.drawBitmap(spotSpr[(spStar[i] ? 4 : 0) + spC[i]], null, rf, pSpot);
                }
                BitmapShader[] bs = ballSh;
                if (bs != null && bs.length > 0) {
                    int fi = mode == MotionBudget.Mode.FULL ? ballFrame(rot) % bs.length : 0;
                    shownFrame = fi;
                    pBall.setShader(bs[fi]);
                    c.drawCircle(BALL_X, BALL_Y, BALL_R, pBall);
                    pSpot.setAlpha(242);
                    rf.set(starX - 42, starY - 42, starX + 42, starY + 42);
                    c.drawBitmap(ballStar, null, rf, pSpot);   // the pin spot's reflection stays put while the ball turns
                }
                c.restore();
            }
        }
    }

    // ================================================================== glyphs (24-unit line icons from the draft)
    private static Ufuk.Glyph glyph(String key) {
        if (key == null) return new Ufuk.Glyph().circle(7, 7, 2.4f).circle(17, 7, 2.4f).circle(7, 17, 2.4f).circle(17, 17, 2.4f).circle(12, 12, 1.2f);
        switch (key) {
            case "com.google.android.youtube.tv": return new Ufuk.Glyph().rrect(2.5f, 5.5f, 19, 13, 4.5f).d("M10 9.2l5 2.8-5 2.8z");
            case "com.google.android.youtube.tvmusic": return new Ufuk.Glyph().circle(12, 12, 9).circle(12, 12, 4.6f).d("M11 10.3l2.6 1.7-2.6 1.7z");
            case "com.android.vending": return new Ufuk.Glyph().d("M6.5 3.8L19 12L6.5 20.2z").d("M6.5 3.8l8.2 8.2-8.2 8.2");
            case "dim": return new Ufuk.Glyph().circle(12, 12, 4.2f).d("M12 2.8v2.4M12 18.8v2.4M2.8 12h2.4M18.8 12h2.4M5.5 5.5l1.7 1.7M16.8 16.8l1.7 1.7M5.5 18.5l1.7-1.7M16.8 7.2l1.7-1.7");
            case "sleep": return new Ufuk.Glyph().d("M19.5 14.6A8 8 0 1 1 9.4 4.5a6.4 6.4 0 0 0 10.1 10.1z");
            case "alarm": return new Ufuk.Glyph().circle(12, 13, 7.5f).d("M12 9v4.2l2.6 2M4.5 4.2L2.8 6M19.5 4.2L21.2 6");
            case "today": return new Ufuk.Glyph().rrect(3.5f, 5, 17, 15.5f, 4).d("M3.5 10h17M8.5 3v4M15.5 3v4");
            case "tube": return new Ufuk.Glyph().rrect(2.5f, 5.5f, 19, 13, 4.5f).d("M10 9.2l5 2.8-5 2.8z");
            case "power": return new Ufuk.Glyph().d("M7.2 6.6A7.8 7.8 0 1 0 16.8 6.6M12 2.6v8.6");
            case "music": return new Ufuk.Glyph().d("M9 17.5V5.5l11-2v12").circle(6.2f, 17.5f, 2.9f).circle(17.2f, 15.5f, 2.9f);
            case "clean": return new Ufuk.Glyph().d("M14.6 5.2a4.2 4.2 0 0 0-5.4 5.4L3.8 16a2.2 2.2 0 0 0 3.1 3.1l5.4-5.4a4.2 4.2 0 0 0 5.4-5.4l-2.6 2.6-2.4-.6-.6-2.4z");
            case "wall": return new Ufuk.Glyph().d("M3 18a9 9 0 0 1 18 0M6.5 18a5.5 5.5 0 0 1 11 0M10 18a2 2 0 0 1 4 0");   // a three-band rainbow
            case "theme": return new Ufuk.Glyph().d("M12 1.8v2.4").circle(12, 13, 8.6f)
                    .d("M3.4 13h17.2M5 8.4h14M5 17.6h14M12 4.4c-3 2.6-3 14.6 0 17.2M12 4.4c3 2.6 3 14.6 0 17.2");   // a mirror ball
            case "settings": return new Ufuk.Glyph().d("M4 7h16M4 12h16M4 17h16").circle(9, 7, 2.1f).circle(15.5f, 12, 2.1f).circle(7.5f, 17, 2.1f);
            case "menu": return new Ufuk.Glyph().d("M5 7h14M5 12h14M5 17h14");
            default: return Ufuk.glyph(key);
        }
    }

    private static Paint iconPaint() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    /** A focus animation 0 → 1 in 180 ms on the draft's cubic-bezier(.2,.8,.2,1); an edge push; an OK press. */
    abstract static class Lit extends View {
        float t;
        private ValueAnimator anim;
        Runnable onFocused;

        Lit(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                if (!Motion.on()) { t = has ? 1 : 0; invalidate(); }
                else {
                    anim = ValueAnimator.ofFloat(t, has ? 1 : 0);
                    anim.setDuration(180);
                    anim.setInterpolator(EASE);
                    anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                    anim.start();
                }
                if (has && onFocused != null) onFocused.run();
            });
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (e.getRepeatCount() == 0 && Motion.on()) {
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT && getNextFocusRightId() == getId()) push(6);
                else if (code == KeyEvent.KEYCODE_DPAD_LEFT && getNextFocusLeftId() == getId()) push(-6);
                else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) press();
            }
            return super.onKeyDown(code, e);
        }

        private void push(float px) {   // the row ends: a 6 px push and a spring back in 120 ms, no wrap
            animate().cancel();
            setTranslationX(0);
            animate().translationX(Ui.px(px)).setDuration(60).withEndAction(() -> animate().translationX(0).setDuration(60).start()).start();
        }

        private void press() {   // OK: a 0.95 press in 200 ms
            animate().cancel();
            animate().scaleX(.95f).scaleY(.95f).setDuration(70).withEndAction(() -> animate().scaleX(1).scaleY(1).setDuration(130).start()).start();
        }
    }

    // ================================================================== an app: a lens sunk in its tile
    static final class App extends Lit {
        static final float W = 240, H = 180, LENS_CY = 79, LENS_R = 39, NAME_TOP = 132;
        private final Ufuk.GlyphPainter icon = new Ufuk.GlyphPainter();
        private final boolean hasGlyph;
        private final Drawable real;
        private final String name;
        private final Paint pIcon = iconPaint(), pFill = new Paint(Paint.ANTI_ALIAS_FLAG), pDark = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG),
                pLight = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), pGlow = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG),
                pDrop = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final TextPaint pName = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final float nameBase;

        App(Context c, String pkg, String label, Drawable appIcon) {
            super(c);
            setContentDescription(label);
            Ufuk.Glyph g = glyph(pkg);
            hasGlyph = g != null;
            icon.set(g);
            real = hasGlyph ? null : appIcon;
            float cx = W / 2f, top = LENS_CY - LENS_R;
            pDark.setShader(new RadialGradient(cx, top + .32f * 78, 65.8f, new int[]{0xEB281234, 0xF00C0616, 0xF00C0616}, new float[]{0, .72f, 1}, Shader.TileMode.CLAMP));
            pLight.setShader(new RadialGradient(cx, top + .35f * 78, 64f, new int[]{0xFFFFFDF6, 0xFFFFEFC9, 0xFFFFEFC9}, new float[]{0, .75f, 1}, Shader.TileMode.CLAMP));
            pGlow.setShader(new RadialGradient(cx, LENS_CY, LENS_R + 40, new int[]{0xA6FFD68C, 0x59FFD68C, 0x00FFD68C}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            pDrop.setShader(new RadialGradient(cx, LENS_CY + 8, LENS_R + 16, new int[]{0x73000000, 0x73000000, 0x00000000}, new float[]{0, .62f, 1}, Shader.TileMode.CLAMP));
            clip.addCircle(cx, LENS_CY, 28, Path.Direction.CW);
            pName.setTypeface(font(c, "outfit", 600));
            pName.setTextSize(26);
            pName.setLetterSpacing(.01f);
            pName.setTextAlign(Paint.Align.CENTER);
            name = TextUtils.ellipsize(label == null ? "" : label, pName, W - 10, TextUtils.TruncateAt.END).toString();
            nameBase = baseline(pName, NAME_TOP, 0);
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            float cx = W / 2f, r = LENS_R;
            c.drawCircle(cx, LENS_CY + 8, r + 16, pDrop);
            if (t > .01f) { pGlow.setAlpha(Math.round(255 * t)); c.drawCircle(cx, LENS_CY, r + 40, pGlow); }
            pFill.setColor(Ui.lerpColor(0xB30A0512, 0x80963C1E, t));
            c.drawCircle(cx, LENS_CY, r + 6, pFill);
            pFill.setColor(Ui.lerpColor(0x80DECCEC, 0xFFFFF4DA, t));
            c.drawCircle(cx, LENS_CY, r + 4.5f, pFill);
            pFill.setColor(Ui.lerpColor(0xE60A0512, 0x8C78281E, t));
            c.drawCircle(cx, LENS_CY, r + 2, pFill);
            c.drawCircle(cx, LENS_CY, r, pDark);
            if (t > .01f) { pLight.setAlpha(Math.round(255 * t)); c.drawCircle(cx, LENS_CY, r, pLight); }
            if (hasGlyph) {
                pIcon.setColor(Ui.lerpColor(0xDBF6E9DA, PLUM, t));
                pIcon.setStrokeWidth((2.1f + .2f * t) * 38 / 24f);
                icon.draw(c, cx, LENS_CY, 38, pIcon);
            } else if (real != null) {   // a real app icon sits in the lens under a 56 px circle mask
                c.save();
                c.clipPath(clip);
                real.setBounds(Math.round(cx - 28), Math.round(LENS_CY - 28), Math.round(cx + 28), Math.round(LENS_CY + 28));
                real.draw(c);
                c.restore();
            }
            pName.setColor(Ui.lerpColor(CREAM, PLUM, t));
            if (t < .5f) pName.setShadowLayer(8, 0, 1, argb(.9f * (1 - 2 * t), 0x080414));
            else pName.clearShadowLayer();
            c.drawText(name, cx, nameBase, pName);
            c.restore();
        }
    }

    // ================================================================== a dock key: a small lacquer tile sunk in the step
    static final class Key extends Lit implements Tint {
        static final float W = 142, H = 124;
        /** The plaque inside the view: screen y 940…1026 when the view's top is at 924. */
        private static final float PL = 7, PT = 16, PR = 135, PB = 102, RAD = 20;
        private final Ufuk.GlyphPainter icon = new Ufuk.GlyphPainter();
        private final String label;
        private final int group;
        private final Paint pIcon = iconPaint(), pBase = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG),
                pTint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), pOn = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG),
                pHalo = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), pLine = new Paint(Paint.ANTI_ALIAS_FLAG), pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint pText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final float textBase;

        Key(Context c, String id, String label, int group) {
            super(c);
            setContentDescription(label);
            this.label = label;
            this.group = Math.max(0, Math.min(2, group));
            icon.set(glyph(id));
            float cx = (PL + PR) / 2f, h = PB - PT;
            pBase.setShader(new LinearGradient(0, PT, 0, PB, new int[]{0xFF2A1230, 0xFF160A1C, 0xFF0D0612}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            RadialGradient on = new RadialGradient(0, 0, 1, new int[]{0xFFFFF4D6, 0xFFFFD27A, 0xFFF08A3A}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(.75f * (PR - PL), .85f * h);
            m.postTranslate(cx, PT + .4f * h);
            on.setLocalMatrix(m);
            pOn.setShader(on);
            RadialGradient halo = new RadialGradient(0, 0, 1, new int[]{0x8CFFB45A, 0x40FFB45A, 0x00FFB45A}, new float[]{0, .6f, 1}, Shader.TileMode.CLAMP);
            Matrix hm = new Matrix();
            hm.setScale((PR - PL) / 2f + 34, h / 2f + 30);
            hm.postTranslate(cx, (PT + PB) / 2f);
            halo.setLocalMatrix(hm);
            pHalo.setShader(halo);
            pLine.setStyle(Paint.Style.STROKE);
            pText.setTypeface(font(c, "outfit", 600));
            pText.setTextSize(24);
            pText.setLetterSpacing(.06f);
            pText.setTextAlign(Paint.Align.CENTER);
            textBase = baseline(pText, PT + 2 + 45, 0);
        }

        @Override public void tint(int v) {
            int col = TILES[v][GROUP_TILE[group]];
            RadialGradient g = new RadialGradient(0, 0, 1, new int[]{argb(.30f, col), argb(0, col), argb(0, col)}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(.7f * (PR - PL), .8f * (PB - PT));
            m.postTranslate((PL + PR) / 2f, PT + 1.05f * (PB - PT));
            g.setLocalMatrix(m);
            pTint.setShader(g);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            if (t > .01f) { pHalo.setAlpha(Math.round(255 * t)); c.drawRect(PL - 40, PT - 34, PR + 40, PB + 34, pHalo); }
            // the step's shadow under the tile, then the tile
            pFill.setColor(0x80000000);
            rf.set(PL + 2, PT + 6, PR - 2, PB + 8);
            c.drawRoundRect(rf, RAD, RAD, pFill);
            pFill.setColor(0xFF05030A);
            rf.set(PL, PT + 3, PR, PB + 3);
            c.drawRoundRect(rf, RAD, RAD, pFill);
            rf.set(PL, PT, PR, PB);
            c.drawRoundRect(rf, RAD, RAD, pBase);
            c.drawRoundRect(rf, RAD, RAD, pTint);
            if (t > .01f) { pOn.setAlpha(Math.round(255 * t)); c.drawRoundRect(rf, RAD, RAD, pOn); }
            // chrome rim and the light line on top
            pLine.setStrokeWidth(1.5f + .5f * t);
            pLine.setColor(Ui.lerpColor(0x4DDECCEC, 0xFFFFF1CF, t));
            rf.set(PL + .75f, PT + .75f, PR - .75f, PB - .75f);
            c.drawRoundRect(rf, RAD - .75f, RAD - .75f, pLine);
            pLine.setStrokeWidth(2);
            pLine.setColor(argb(.16f * (1 - t), 0xFFECFA));
            c.drawLine(PL + RAD, PT + 2, PR - RAD, PT + 2, pLine);
            if (t > .01f) {
                pLine.setStrokeWidth(3);
                pLine.setColor(argb(.45f * t, 0xA03C14));
                c.drawLine(PL + RAD, PB - 1.5f, PR - RAD, PB - 1.5f, pLine);
            }
            pIcon.setColor(Ui.lerpColor(0xCCF6E9DA, PLUM, t));
            pIcon.setStrokeWidth(2.1f * 34 / 24f);
            icon.draw(c, W / 2f, PT + 2 + 9 + 17, 34, pIcon);
            pText.setColor(Ui.lerpColor(0xD1F6E9DA, PLUM, t));
            c.drawText(label, W / 2f, textBase, pText);
            c.restore();
        }
    }

    /** The chrome separator between dock groups. */
    static View separator(Context c) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00DECCEC, 0x73DECCEC, 0x00DECCEC});
        g.setCornerRadius(Ui.px(2));
        v.setBackground(g);
        v.setFocusable(false);
        return v;
    }

    // ================================================================== ☰ control centre: a chrome-ringed round button
    static final class Menu extends Lit {
        static final float W = 300, H = 138, CX = 69, CY = 69, R = 29;
        private final Ufuk.GlyphPainter icon = new Ufuk.GlyphPainter();
        private final Paint pIcon = iconPaint(), pFill = new Paint(Paint.ANTI_ALIAS_FLAG), pDark = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG),
                pOn = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), pHalo = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG),
                pDrop = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final TextPaint pText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final String label;
        private final float textBase;

        Menu(Context c) {
            super(c);
            label = L.t("Kontrol", "Control").toUpperCase(L.locale());
            setContentDescription(L.t("Kontrol merkezi", "Control centre"));
            icon.set(glyph("menu"));
            pDark.setShader(new RadialGradient(CX, CY - R + .35f * 2 * R, 2 * R * .82f, new int[]{0xFF3A1F48, 0xFF140A22, 0xFF140A22}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
            pOn.setShader(new RadialGradient(CX, CY - R * .2f, R * 1.25f, new int[]{0xFFFFF4D6, 0xFFFFD27A, 0xFFF08A3A}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            pHalo.setShader(new RadialGradient(CX, CY, R + 38, new int[]{0x8CFFB45A, 0x40FFB45A, 0x00FFB45A}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            pDrop.setShader(new RadialGradient(CX, CY + 6, R + 18, new int[]{0x99000000, 0x99000000, 0x00000000}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            pText.setTypeface(font(c, "outfit", 600));
            pText.setTextSize(22);
            pText.setLetterSpacing(.18f);
            pText.setShadowLayer(10, 0, 2, 0xD9060416);
            Paint.FontMetrics fm = pText.getFontMetrics();
            textBase = CY - (fm.ascent + fm.descent) / 2f;
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            c.drawCircle(CX, CY + 6, R + 18, pDrop);
            if (t > .01f) { pHalo.setAlpha(Math.round(255 * t)); c.drawCircle(CX, CY, R + 38, pHalo); }
            pFill.setColor(Ui.lerpColor(0xE6140A1E, 0x80963C1E, t));
            c.drawCircle(CX, CY, R + 5, pFill);
            pFill.setColor(Ui.lerpColor(0x8CD6C4E6, 0xFFFFF1CF, t));
            c.drawCircle(CX, CY, R + 4, pFill);
            pFill.setColor(0xFF0B0614);
            c.drawCircle(CX, CY, R + 2, pFill);
            c.drawCircle(CX, CY, R, pDark);
            if (t > .01f) { pOn.setAlpha(Math.round(255 * t)); c.drawCircle(CX, CY, R, pOn); }
            pIcon.setColor(Ui.lerpColor(CREAM, PLUM, t));
            pIcon.setStrokeWidth(2.4f * 26 / 24f);
            icon.draw(c, CX, CY, 26, pIcon);
            pText.setColor(Ui.lerpColor(0x9EF6E9DA, GOLD_ICON, t));
            c.drawText(label, CX + R + 16, textBase, pText);
            c.restore();
        }
    }

    // ================================================================== chrome lettering (Shrikhand): sky above the horizon, sunset below
    private static final int[] CHROME = {0xFFFFFBF4, 0xFFF6E4F0, 0xFFB9A6DA, 0xFF2A1846, 0xFF4A2350, 0xFFB63E6E, 0xFFFF8E4E, 0xFFFFD889};
    private static final float[] CHROME_AT = {0, .24f, .47f, .495f, .56f, .70f, .84f, 1};

    /** Layers of one chrome word: an offset colour shadow, a dark contour, the chrome fill and a thin light rim. */
    static final class ChromeText {
        final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
                fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float size, dx, dy;
        float base;

        ChromeText(Context c, float size, float stroke, float rimW, float dx, float dy, float top, Paint.Align align) {
            this.size = size;
            this.dx = dx;
            this.dy = dy;
            Typeface tf = font(c, "shrikhand", 400);
            for (Paint p : new Paint[]{shadow, edge, fill, rim}) {
                p.setTypeface(tf);
                p.setTextSize(size);
                p.setTextAlign(align);
                p.setLetterSpacing(.01f);
            }
            edge.setStyle(Paint.Style.FILL_AND_STROKE);
            edge.setStrokeWidth(stroke);
            edge.setStrokeJoin(Paint.Join.ROUND);
            edge.setColor(0xFF120A24);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(rimW);
            rim.setColor(0x8CFFECDC);
            base = baseline(fill, top, size);
            fill.setShader(new LinearGradient(0, top, 0, top + size, CHROME, CHROME_AT, Shader.TileMode.CLAMP));
        }

        void setShadow(int color) { shadow.setColor(color); }

        void draw(Canvas c, String s, float x) {
            c.drawText(s, x + dx, base + dy, shadow);
            c.drawText(s, x, base, edge);
            c.drawText(s, x, base, fill);
            c.drawText(s, x, base, rim);
        }
    }

    /** The clock (Shrikhand 200 px, chrome) at (842, 96) and the gold date at (850, 340). */
    static final class Clock extends View implements Tint {
        static final float X = 842, Y = 96, W = 760, H = 300;
        private final ChromeText chrome;
        private final TextPaint pDate = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final float dateBase;
        private String time = "", date = "";

        Clock(Context c) {
            super(c);
            chrome = new ChromeText(c, 200, 10, 1.2f, 7, 8, 0, Paint.Align.LEFT);
            chrome.fill.setFontFeatureSettings("'tnum'");
            chrome.edge.setFontFeatureSettings("'tnum'");
            chrome.shadow.setFontFeatureSettings("'tnum'");
            chrome.rim.setFontFeatureSettings("'tnum'");
            pDate.setTypeface(font(c, "outfit", 600));
            pDate.setTextSize(30);
            pDate.setLetterSpacing(.26f);
            pDate.setColor(GOLD_LABEL);
            pDate.setShadowLayer(10, 0, 2, 0xD9060416);
            dateBase = baseline(pDate, 340 - Y, 0);
        }

        @Override public void tint(int v) { chrome.setShadow(SHADOW[v]); invalidate(); }

        void set(int h, int m, String dateLine) {
            String tm = String.format(java.util.Locale.US, "%02d:%02d", h, m);
            String d = dateLine == null ? "" : dateLine;
            if (tm.equals(time) && d.equals(date)) return;
            time = tm;
            date = d;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            chrome.draw(c, time, 0);
            c.drawText(date, 850 - X, dateBase, pDate);
            c.restore();
        }
    }

    /** Weather, right-aligned to x 1824: chrome degrees (100 px), condition · city (28 px), three lacquer day pills. */
    static final class Weather extends View implements Tint {
        static final float W = 700, H = 280, RIGHT = 700;
        private final ChromeText chrome;
        private final TextPaint pDesc = new TextPaint(Paint.ANTI_ALIAS_FLAG), pDay = new TextPaint(Paint.ANTI_ALIAS_FLAG), pVal = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pPill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final float descBase, dayBase, valBase;
        private static final float PILL_TOP = 169, PILL_H = 85;
        private String temp = "--°", desc = "";
        private final String[] day = {"", "", ""}, val = {"", "", ""};
        private final float[] pw = new float[3];

        Weather(Context c) {
            super(c);
            chrome = new ChromeText(c, 100, 8, 1, 5, 6, 0, Paint.Align.RIGHT);
            pDesc.setTypeface(font(c, "outfit", 500));
            pDesc.setTextSize(28);
            pDesc.setLetterSpacing(.02f);
            pDesc.setColor(CREAM);
            pDesc.setTextAlign(Paint.Align.RIGHT);
            pDesc.setShadowLayer(10, 0, 2, 0xD9060416);
            descBase = baseline(pDesc, 112, 0);
            pDay.setTypeface(font(c, "outfit", 600));
            pDay.setTextSize(22);
            pDay.setLetterSpacing(.12f);
            pDay.setColor(GOLD_LABEL);
            pDay.setTextAlign(Paint.Align.CENTER);
            pDay.setShadowLayer(8, 0, 2, 0xB3060416);
            pVal.setTypeface(font(c, "outfit", 600));
            pVal.setTextSize(30);
            pVal.setColor(CREAM);
            pVal.setTextAlign(Paint.Align.CENTER);
            pVal.setShadowLayer(8, 0, 2, 0xB3060416);
            dayBase = baseline(pDay, PILL_TOP + 8, 0);
            valBase = baseline(pVal, PILL_TOP + 8 + 28 + 2, 0);
            pPill.setShader(new LinearGradient(0, PILL_TOP, 0, PILL_TOP + PILL_H, 0x8C3C1846, 0x8C140A24, Shader.TileMode.CLAMP));
            pLine.setStyle(Paint.Style.STROKE);
        }

        @Override public void tint(int v) { chrome.setShadow(SHADOW[v]); invalidate(); }

        void setNow(String t, String d) {
            temp = t == null || t.isEmpty() ? "--°" : t;
            desc = TextUtils.ellipsize(d == null ? "" : d, pDesc, W - 20, TextUtils.TruncateAt.END).toString();
            invalidate();
        }

        void setDays(String[][] f) {
            for (int i = 0; i < 3; i++) {
                boolean has = f != null && i + 1 < f.length && f[i + 1] != null && f[i + 1].length > 1;
                day[i] = has ? f[i + 1][0].toUpperCase(L.locale()) : "";
                val[i] = has ? f[i + 1][1] : "";
                pw[i] = Math.max(86, Math.max(pDay.measureText(day[i]), pVal.measureText(val[i])) + 8);
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            chrome.draw(c, temp, RIGHT);
            c.drawText(desc, RIGHT, descBase, pDesc);
            float x = RIGHT;
            for (int i = 2; i >= 0; i--) {
                if (day[i].isEmpty()) continue;
                float l = x - pw[i];
                rf.set(l, PILL_TOP, x, PILL_TOP + PILL_H);
                c.drawRoundRect(rf, 40, 40, pPill);
                pLine.setStrokeWidth(1);
                pLine.setColor(0x33DECCEC);
                c.drawRoundRect(rf, 40, 40, pLine);
                pLine.setColor(0x38FFDCF0);
                c.drawLine(l + 24, PILL_TOP + 1, x - 24, PILL_TOP + 1, pLine);
                c.drawText(day[i], (l + x) / 2f + 1.3f, dayBase, pDay);
                c.drawText(val[i], (l + x) / 2f, valBase, pVal);
                x = l - 12;
            }
            c.restore();
        }
    }

    /** The music state at (96, 100): an 8×2 mini floor that lights with the beat, a gold label, the track and the artist. */
    static final class Music extends View implements Tint {
        static final float W = 600, H = 170;
        private final Scene scene;
        private final Paint pBox = new Paint(Paint.ANTI_ALIAS_FLAG), pCell = new Paint(Paint.ANTI_ALIAS_FLAG), pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint pCap = new TextPaint(Paint.ANTI_ALIAS_FLAG), pTitle = new TextPaint(Paint.ANTI_ALIAS_FLAG), pSub = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final float capBase, titleBase, subBase;
        private boolean playing;
        private String title = "", sub = "", cap = "";
        private boolean menuHint;

        Music(Context c, Scene scene) {
            super(c);
            this.scene = scene;
            pCap.setTypeface(font(c, "outfit", 600));
            pCap.setTextSize(22);
            pCap.setLetterSpacing(.22f);
            pCap.setColor(GOLD_LABEL);
            pCap.setShadowLayer(10, 0, 2, 0xD9060416);
            Paint.FontMetrics fm = pCap.getFontMetrics();
            capBase = 24 - (fm.ascent + fm.descent) / 2f;
            pTitle.setTypeface(font(c, "outfit", 600));
            pTitle.setTextSize(36);
            pTitle.setColor(CREAM);
            pTitle.setShadowLayer(10, 0, 2, 0xD9060416);
            titleBase = baseline(pTitle, 70, 0);
            pSub.setTypeface(font(c, "outfit", 500));
            pSub.setTextSize(26);
            pSub.setColor(0xC7F6E9DA);
            pSub.setShadowLayer(10, 0, 2, 0xD9060416);
            Paint.FontMetrics tf = pTitle.getFontMetrics();
            subBase = baseline(pSub, 70 + (tf.descent - tf.ascent) + 6, 0);
            pLine.setStyle(Paint.Style.STROKE);
            pLine.setStrokeCap(Paint.Cap.ROUND);
            pLine.setStrokeWidth(2.2f);
            pLine.setColor(0xC7F6E9DA);
            setTrack(false, "", "");
        }

        @Override public void tint(int v) { invalidate(); }

        void setTrack(boolean play, String t, String artist) {
            playing = play;
            if (play) {
                cap = L.t("Şimdi çalıyor", "Now playing").toUpperCase(L.locale());
                title = TextUtils.ellipsize(t == null || t.isEmpty() ? L.t("Bilinmeyen parça", "Unknown track") : t, pTitle, 430, TextUtils.TruncateAt.END).toString();
                sub = TextUtils.ellipsize(artist == null ? "" : artist, pSub, 430, TextUtils.TruncateAt.END).toString();
                menuHint = false;
            } else {
                cap = L.t("Müzik", "Music").toUpperCase(L.locale());
                title = "YouTube";
                sub = L.t("OK · Videolar", "OK · Videos");
                menuHint = false;
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W;
            c.save();
            c.scale(s, s);
            // the mini floor: 8×2 cells of 15 px, 4 px apart, in a 162×48 dark tray
            rf.set(0, 0, 162, 48);
            pBox.setColor(0x99000000);
            c.drawRoundRect(-1, -1, 163, 49, 7, 7, pBox);
            pBox.setColor(0xFF0D0618);
            c.drawRoundRect(rf, 6, 6, pBox);
            pBox.setStyle(Paint.Style.STROKE);
            pBox.setStrokeWidth(1);
            pBox.setColor(0x24FFDCF0);
            rf.set(.5f, .5f, 161.5f, 47.5f);
            c.drawRoundRect(rf, 6, 6, pBox);
            pBox.setStyle(Paint.Style.FILL);
            boolean play = scene.isPlaying();
            int b = scene.beatN;
            for (int i = 0; i < 16; i++) {
                int col = scene.palette((i + (play ? b >> 1 : 0)) % 4);
                boolean on = play && ((i % 8 + (i >> 3) + b) % 3 == 0);
                float x = 7 + (i % 8) * 19, y = 7 + (i >> 3) * 19;
                if (on) {
                    pCell.setColor(argb(.35f, col));
                    c.drawRoundRect(x - 3, y - 3, x + 18, y + 18, 5, 5, pCell);
                }
                pCell.setColor(0xFF000000 | (on ? mix(col, WHITE, .25f) : mix(col, 0x140A1C, .82f)));
                c.drawRoundRect(x, y, x + 15, y + 15, 2, 2, pCell);
            }
            c.drawText(cap, 178, capBase, pCap);
            c.drawText(title, 0, titleBase, pTitle);
            if (menuHint) {   // "OK ile bir liste seç", the ☰ drawn as three lines
                float y = subBase - 9.5f;
                c.drawLine(2, y - 7, 22, y - 7, pLine);
                c.drawLine(2, y, 22, y, pLine);
                c.drawLine(2, y + 7, 22, y + 7, pLine);
                c.drawText(sub, 30, subBase, pSub);
            } else c.drawText(sub, 0, subBase, pSub);
            c.restore();
        }
    }
}
