package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.TextView;

/** Tasarım ölçüleri 1920x1080 piksel üzerinden verilir; ekrana göre ölçeklenir. */
final class Ui {
    // tema renkleri (Theme.ALL'dan yüklenir)
    static int INK = 0xFFF6F1E9;
    static int INK_DIM = 0xC7F6F1E9;
    static int DARK = 0xFF14121A;
    static int ACCENT = 0xFFFFCF8A;
    static int PANEL = 0x8C0B0C10, PANEL_FOCUS = 0xB30B0C10, CHIP = 0x1FFFFFFF, FOCUS = 0xFFFFF6EC, WELCOME = 0xF2FFF1DE;
    static int[] CAT = {0xFFF2C994, 0xFFFF9E94, 0xFF9CC0FF, 0xFFCDB2FF};
    static float TINT = 1f, RADIUS = 21;
    static int ICON = 0;
    static int MAT = 0;    // Theme.MAT_*
    static Typeface head;  // temanın başlık yazı tipi
    static int MOVE = 0;   // Theme.MOVE_*   // Theme.LINE / BRAND / BADGE / RING / MONO
    static Theme theme;
    static boolean LIGHT;   // açık zeminli tema: beyaz yarı saydam renkler koyuya çevrilir

    /** Koyu temalar için yazılmış beyaz (yarı saydam) rengi açık temada aynı saydamlıkta koyu mürekkebe çevirir. */
    static int w(int white) { return LIGHT ? (INK & 0x00FFFFFF) | (white & 0xFF000000) : white; }
    static final int GLASS = 0x57121016;
    static final int GLASS_STRONG = 0x8C121016;
    static int LINE = 0x24FFFFFF;
    static final int LINE_STRONG = 0x80FFFFFF;

    static float s = 1f;
    static Typeface serifLight, serifMedium, serifItalic, sans500, sans600, sans700, sans800, sans300, display800, clockBold, script, brand;

    static void init(Context c, int screenWidth) {
        s = screenWidth / 1920f;
        textScale = textScale(c.getResources().getConfiguration().fontScale);
        android.content.SharedPreferences pr = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        String id = pr.getString("theme_id", null);
        if (id == null) {   // v1 → v2: the saved theme number becomes the closest new theme
            id = pr.contains("theme") ? ThemePacks.migrate(pr.getInt("theme", 0)) : ThemePacks.DEFAULT_ID;
            pr.edit().putString("theme_id", id).apply();
        }
        android.util.Log.i("SedirHome", "theme: " + id + " wall: " + pr.getInt("wall", -1));
        applyPack(c, ThemePacks.get(c, id));
        script = Typeface.createFromAsset(c.getAssets(), "fonts/greatvibes.ttf");
    }

    /** Temanın renklerini ve yazı tiplerini yükler (önizlemede kaydetmeden de çağrılır). */
    static void applyTheme(Context c, int index) {
        Theme t = theme = Theme.get(index);
        ICON = Theme.ICON[Math.max(0, Math.min(Theme.ICON.length - 1, index))];
        MAT = Theme.MAT[Math.max(0, Math.min(Theme.MAT.length - 1, index))];
        int hi = Math.max(0, Math.min(Theme.HEAD.length - 1, index));
        MOVE = Theme.MOVE[Math.max(0, Math.min(Theme.MOVE.length - 1, index))];
        head = font(c, Theme.HEAD[hi], Theme.HEADW[hi]);
        LIGHT = t.light;
        INK = t.ink; INK_DIM = t.inkDim; DARK = t.dark; ACCENT = t.accent; PANEL = t.panel; PANEL_FOCUS = t.panelFocus;
        LINE = t.line; CHIP = t.chip; FOCUS = t.focus; WELCOME = t.welcome; CAT = t.cat; TINT = t.tint; RADIUS = t.radius;
        String f = t.textFont;
        serifLight = font(c, t.clockFont, Math.max(200, t.clockW - 300));
        serifMedium = font(c, f, 500);
        serifItalic = font(c, f, 300);
        sans300 = font(c, "fonts/source-sans.ttf", 400);
        sans500 = font(c, "fonts/source-sans.ttf", 500);
        sans600 = font(c, "fonts/source-sans.ttf", 600);
        sans700 = font(c, "fonts/source-sans.ttf", 650);
        sans800 = font(c, "fonts/source-sans.ttf", 750);
        display800 = font(c, t.brandFont, 800);
        clockBold = font(c, t.clockFont, t.clockW);
        brand = font(c, t.brandFont, t.brandW);
    }

    /** The theme pack on screen (v2). Colours, fonts, material and focus effect come from it. */
    static ThemePack pack;
    static Bitmap tileTexture, dockTexture;

    private static Bitmap loadTexture(Context c, ThemePack p, String path) {
        if (path == null) return null;
        try (java.io.InputStream in = ThemePacks.open(c, p, path)) {
            return android.graphics.BitmapFactory.decodeStream(in);
        } catch (java.io.IOException e) {
            android.util.Log.w("SedirHome", "Cannot load texture " + path, e);
            return null;
        }
    }

    static void applyPack(Context c, ThemePack p) {
        if (pack != p) {
            tileTexture = loadTexture(c, p, p.tileTexture);
            dockTexture = loadTexture(c, p, p.dockTexture);
        }
        pack = p;
        Heykel.tint(p);
        theme = Theme.get(0);   // v1 fields still read by shared helpers; overridden below
        LIGHT = false;
        INK = p.text;
        INK_DIM = p.muted;
        ACCENT = p.accent;
        PANEL = p.surface;
        PANEL_FOCUS = (p.surface & 0x00FFFFFF) | Math.min(0xFF, (p.surface >>> 24) + 0x30) << 24;
        FOCUS = p.focusColor;
        WELCOME = (p.text & 0x00FFFFFF) | 0xF2000000;
        LINE = 0x26FFFFFF;
        CHIP = 0x1FFFFFFF;
        DARK = 0xFF14141A;
        RADIUS = p.radius;
        TINT = .5f;
        CAT = new int[]{p.accent, 0xFFFF9E94, 0xFF9CC0FF, 0xFFCDB2FF};
        switch (p.material) {
            case "frost": MAT = Theme.MAT_FROST; break;
            case "metal": MAT = Theme.MAT_METAL; break;
            case "paper": MAT = Theme.MAT_PAPER; break;
            case "solid": MAT = Theme.MAT_NONE; break;
            default: MAT = Theme.MAT_GLASS;
        }
        switch (p.focusEffect) {
            case "scale": MOVE = Theme.MOVE_SCALE; break;
            case "lift": MOVE = Theme.MOVE_LIFT; break;
            case "line": MOVE = Theme.MOVE_LINE; break;
            default: MOVE = Theme.MOVE_GLOW;
        }
        ICON = 0;
        String f = packFont(c, p, p.textFont), clock = packFont(c, p, p.clockFont);
        head = font(c, "fonts/source-sans.ttf", 670);
        serifLight = font(c, clock, Math.max(100, p.clockWeight - 100));
        serifMedium = font(c, f, 500);
        serifItalic = font(c, f, 300);
        sans300 = font(c, "fonts/source-sans.ttf", 400);
        sans500 = font(c, "fonts/source-sans.ttf", 500);
        sans600 = font(c, "fonts/source-sans.ttf", 600);
        sans700 = font(c, "fonts/source-sans.ttf", 650);
        sans800 = font(c, "fonts/source-sans.ttf", 750);
        display800 = font(c, f, 800);
        clockBold = font(c, clock, p.studio != null ? p.clockWeight : Math.max(280, p.clockWeight));
        brand = font(c, f, 700);
    }

    /** The theme's text font at any weight (Şafak uses 200 for the temperature). */
    static Typeface textWeight(Context c, int weight) { return font(c, packFont(c, pack, pack.textFont), weight); }

    /** "outfit" → the bundled asset; "media/x.ttf" → the pack's file (absolute path, read with createFromFile). */
    private static String packFont(Context c, ThemePack p, String name) {
        if (!name.startsWith("media/")) return "fonts/" + name + ".ttf";
        try { return ThemePacks.file(c, p, name).getAbsolutePath(); }
        catch (Exception e) { return "fonts/outfit.ttf"; }
    }

    /** A pack font by id or media path at any weight (Studio's date font). */
    static Typeface packFace(Context c, ThemePack p, String name, int weight) { return font(c, packFont(c, p, name), weight); }

    private static final java.util.HashMap<String, Typeface> FONTS = new java.util.HashMap<>();

    private static Typeface font(Context c, String path, int weight) {
        String key = path + "@" + weight;
        Typeface cached = FONTS.get(key);
        if (cached != null) return cached;
        Typeface made = makeFont(c, path, weight);
        FONTS.put(key, made);
        return made;
    }

    private static Typeface makeFont(Context c, String path, int weight) {
        try {
            if (path.startsWith("/")) {   // a theme's own font file
                Typeface t = new Typeface.Builder(new java.io.File(path)).setFontVariationSettings("'wght' " + weight).build();
                return t != null ? t : Typeface.DEFAULT;
            }
            Typeface t = new Typeface.Builder(c.getAssets(), path)
                    .setFontVariationSettings("'wght' " + weight)
                    .build();
            return t != null ? t : Typeface.DEFAULT;
        } catch (Exception e) {
            return Typeface.DEFAULT;
        }
    }

    static int px(float designPx) { return Math.round(designPx * s); }

    static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }

    static int lerpColor(int a, int b, float t) {
        return Color.argb(
                Math.round(lerp(Color.alpha(a), Color.alpha(b), t)),
                Math.round(lerp(Color.red(a), Color.red(b), t)),
                Math.round(lerp(Color.green(a), Color.green(b), t)),
                Math.round(lerp(Color.blue(a), Color.blue(b), t)));
    }

    /** The TV's own text size setting (Settings › Display › Text size), kept to 1–1.3 so the design still holds. */
    static float textScale = 1f;
    static float textScale(float fontScale) { return Math.max(1f, Math.min(1.3f, fontScale)); }
    /** Font size in pixels for a design size: small text follows the TV's text size, display text (clocks, 40+) keeps its drawn size. */
    static float sized(float designPx) { return px(designPx) * (designPx >= 40f ? 1f : textScale); }

    /**
     * For a one-line label in a box the design fixed: with the TV's large text on, a word that no longer fits is drawn
     * smaller, never below its normal size, instead of being cut. At normal text size it does nothing.
     */
    static void shrinkToFit(TextView t) {
        if (textScale <= 1f) return;
        final float full = t.getTextSize(), floor = full / textScale;
        final android.graphics.Paint probe = new android.graphics.Paint(t.getPaint());
        Runnable fit = () -> {
            int room = t.getWidth() - t.getPaddingLeft() - t.getPaddingRight();
            if (room <= 0) return;
            probe.setTextSize(full);
            float need = probe.measureText(String.valueOf(t.getText()));
            float want = need <= room ? full : Math.max(floor, full * room / need);
            if (Math.abs(want - t.getTextSize()) > .5f) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, want);
        };
        t.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, or, ob) -> { if (r - l != or - ol) t.post(fit); });
        t.addTextChangedListener(new android.text.TextWatcher() {   // the text often arrives after the box is laid out
            @Override public void beforeTextChanged(CharSequence x, int st, int c, int a) { }
            @Override public void onTextChanged(CharSequence x, int st, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) { fit.run(); }
        });
    }

    static TextView text(Context c, Typeface tf, float sizePx, int color) {
        TextView t = new TextView(c);
        t.setTypeface(tf);
        textScale = textScale(c.getResources().getConfiguration().fontScale);   // read each time: a screen opened before the setting changed stays right
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sized(sizePx));
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.SUBPIXEL_TEXT_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);
        // açık renkli yazılara hafif gölge: değişken arka planlarda kenarlar net kalsın
        if (Color.red(color) > 200) t.setShadowLayer(Math.max(2f, px(6)), 0, Math.max(1f, px(1)), 0x96000000);
        return t;
    }

    static GradientDrawable rounded(float radiusPx, int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(radiusPx));
        g.setColor(fill);
        if (stroke != 0) g.setStroke(Math.max(1, px(1)), stroke);
        return g;
    }

    /** Simgenin baskın (doygun) rengini bulur; kartın renk tonu için. */
    static int dominantColor(Drawable d) {
        try {
            Bitmap b = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, 24, 24);
            d.draw(c);
            float r = 0, g = 0, bl = 0, wsum = 0;
            float[] hsv = new float[3];
            for (int y = 0; y < 24; y++)
                for (int x = 0; x < 24; x++) {
                    int p = b.getPixel(x, y);
                    if (Color.alpha(p) < 128) continue;
                    Color.colorToHSV(p, hsv);
                    float w = hsv[1] * hsv[1] * hsv[2] + 0.02f;
                    r += Color.red(p) * w; g += Color.green(p) * w; bl += Color.blue(p) * w; wsum += w;
                }
            b.recycle();
            if (wsum <= 0) return 0xFF5D6470;
            int col = Color.rgb(Math.round(r / wsum), Math.round(g / wsum), Math.round(bl / wsum));
            Color.colorToHSV(col, hsv);
            if (hsv[1] < .15f) return 0xFF5D6470;
            hsv[2] = Math.min(hsv[2], .85f);
            return Color.HSVToColor(hsv);
        } catch (Exception e) {
            return 0xFF5D6470;
        }
    }
}
