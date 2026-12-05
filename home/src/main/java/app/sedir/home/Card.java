package app.sedir.home;

import android.widget.LinearLayout;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Uygulama (ya da kısayol) kutusu. Temaya göre biçim değişir:
 *  GLASS  243x150  pastel cam, ortada logo + ad (Sinema)
 *  ROUND  92x92    yuvarlak cam düğme, ad odakta üstte ipucu olarak (Minimal, Sade)
 *  TILE   300x170  geniş kutu, logo sol üstte, ad sol altta (Kartlar)
 *  ROW    Wx64     liste satırı: logo + ad + sağda küçük açıklama (Yan Panel, Dergi)
 *  SQUARE 170x130  kare kutu, logo + ad (Izgara, Neon, Pano)
 *  DOCK   84x84    dock simgesi, ad odakta üstte ipucu (Dock)
 * Logolar tek çizgi stilinde (logo_*.xml); bilinmeyen uygulamada baş harf.
 */
final class Card extends FrameLayout {
    static final int GLASS = 0, ROUND = 1, TILE = 2, ROW = 3, SQUARE = 4, DOCK = 5, ART = 6, KTILE = 7, KCARD = 8, NDOT = 9,
            POSTER = 10, TROW = 11, BKEY = 12;
    static final float HEIGHT = 150;   // GLASS yüksekliği (eski düzen hesapları için)
    private static final DecelerateInterpolator EASE = new DecelerateInterpolator(2f);

    final AppItem app;        // kısayol kutusunda null
    final String label, caption;
    final int style;
    private int w, h;
    private GradientDrawable glass, edge;
    private View glow;
    private TextView name, cap;
    private View logo;
    // ART (Cam) / KTILE (Konsol): odakta boyutu büyüyen afiş kutusu
    private int fw, fh;
    private float grow;
    private View glyph;
    private android.animation.ValueAnimator growAnim;
    private int mat;
    private int move;
    private View underline;

    Card(Context c, AppItem app, int style, int widthPx) {
        this(c, app, app.label, app.subtitle, logoRes(app.pkg), app.color, style, widthPx);
    }

    /** Kısayol kutusu (Izgara'daki Wi‑Fi, Ayarlar… gibi). */
    Card(Context c, String label, int iconRes, int style, int widthPx) {
        this(c, null, label, "", iconRes, Ui.ACCENT, style, widthPx);
    }

    private Card(Context c, AppItem app, String label, String caption, int res, int color, int style, int widthPx) {
        super(c);
        this.app = app;
        this.label = label;
        this.caption = caption == null ? "" : caption;
        this.style = style;
        setFocusable(true);
        setClickable(true);
        setLongClickable(app != null);
        switch (style) {
            case ROUND: w = h = Ui.px(92); break;
            case TILE: w = Ui.px(300); h = Ui.px(170); break;
            case ROW: w = widthPx > 0 ? widthPx : Ui.px(380); h = Ui.px(64); break;
            case SQUARE: w = widthPx > 0 ? widthPx : Ui.px(170); h = Ui.px(130); break;
            case DOCK: w = h = Ui.px(84); break;
            case ART: w = Ui.px(210); h = Ui.px(126); fw = Ui.px(300); fh = Ui.px(180); break;
            case KTILE: w = h = Ui.px(116); fw = fh = Ui.px(208); break;
            case KCARD: w = Ui.px(280); h = Ui.px(214); break;
            case NDOT: w = Ui.px(176); h = Ui.px(200); break;
            case POSTER: w = Ui.px(300); h = Ui.px(170); break;
            case TROW: w = widthPx > 0 ? widthPx : Ui.px(420); h = Ui.px(44); break;
            case BKEY: w = Ui.px(196); h = Ui.px(132); break;
            default: w = Ui.px(243); h = Ui.px(150);
        }
        final int pastel = pastel(color);
        final float rad = style == POSTER ? 10 : style == BKEY ? 22 : style == TROW ? 0 : style == ART ? 28 : style == KTILE ? 26 : style == KCARD ? 24 : style == ROUND ? 999 : style == ROW ? Math.min(14, Ui.RADIUS) : style == DOCK ? Math.min(21, Ui.RADIUS) : Ui.RADIUS;
        final int r = Ui.px(rad);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Math.min(r, v.getHeight() / 2)); }
        });
        setClipToOutline(true);
        if (style == TROW) { buildTerm(c, label, this.caption); return; }
        if (style == BKEY) { buildBraun(c, res, color, label, Ui.px(22)); return; }
        if (style == POSTER) { buildArt(c, app, res, color, label, Ui.px(10)); buildPoster(c, label); return; }
        if (style == ART || style == KTILE) { buildArt(c, app, res, color, label, r); return; }
        if (style == KCARD) { buildCockpit(c, app, res, color, label, r); return; }
        if (style == NDOT) { buildNokta(c, res, label); return; }

        // kart malzemesi: temaya göre cam / buzlu cam / kâğıt / neon çizgi / metal / canlı renk
        float tint = Ui.TINT;
        int mat = style == ROW ? -1 : Ui.MAT;
        int[] fill;
        GradientDrawable.Orientation orient = GradientDrawable.Orientation.TL_BR;
        int glowTop, glowBottom;
        boolean sheenOn = true;
        switch (mat) {
            case -1:   // liste satırı
                fill = new int[]{0, 0};
                glowTop = glowBottom = Ui.FOCUS;
                sheenOn = false;
                break;
            case Theme.MAT_FROST:   // renksiz buzlu cam
                fill = new int[]{0x2EFFFFFF, 0x14FFFFFF};
                glowTop = 0x40FFFFFF; glowBottom = 0x14FFFFFF;
                break;
            case Theme.MAT_PAPER:   // mat, opak, sıcak kâğıt
                fill = new int[]{mix(Ui.PANEL | 0xFF000000, 0xFF2A2218, .5f), mix(Ui.PANEL | 0xFF000000, 0xFF1C1712, .5f)};
                orient = GradientDrawable.Orientation.TOP_BOTTOM;
                glowTop = withAlpha(Ui.ACCENT, 0x24); glowBottom = withAlpha(Ui.ACCENT, 0x0A);
                sheenOn = false;
                break;
            case Theme.MAT_NEON:    // içi boş, ışık çizgisi
                fill = new int[]{0x8C05070C, 0x8C05070C};
                glowTop = withAlpha(Ui.ACCENT, 0x33); glowBottom = withAlpha(Ui.ACCENT, 0x08);
                sheenOn = false;
                break;
            case Theme.MAT_METAL:   // fırçalanmış metal
                fill = new int[]{0xE63A3D44, 0xE6202227, 0xE6141518};
                orient = GradientDrawable.Orientation.TOP_BOTTOM;
                glowTop = withAlpha(Ui.ACCENT, 0x2E); glowBottom = withAlpha(Ui.ACCENT, 0x0A);
                break;
            case Theme.MAT_VIVID: { // uygulamanın kendi renginde canlı kutu
                float[] hsv = new float[3];
                Color.colorToHSV(color, hsv);
                if (hsv[1] < .15f) { hsv[1] = .25f; hsv[2] = .42f; }
                else { hsv[1] = Math.max(hsv[1], .55f); hsv[2] = Math.min(Math.max(hsv[2], .55f), .72f); }
                int v = Color.HSVToColor(hsv);
                fill = new int[]{withAlpha(mix(v, 0xFFFFFFFF, .12f), 0xEB), withAlpha(mix(v, 0xFF000000, .35f), 0xEB)};
                glowTop = 0x33FFFFFF; glowBottom = 0x0AFFFFFF;
                break;
            }
            case Theme.MAT_NONE:    // kart yok: yalnız rozet
                fill = new int[]{0, 0};
                glowTop = 0x26FFFFFF; glowBottom = 0x00FFFFFF;
                sheenOn = false;
                break;
            default:                // pastel cam (Sinema)
                fill = new int[]{withAlpha(pastel, Math.round(0x52 * tint)), withAlpha(mix(pastel, 0xFF101114, .55f), Math.round(0x59 * tint)), (Ui.PANEL & 0x00FFFFFF) | 0x66000000};
                glowTop = withAlpha(pastel, Math.round(0x66 * Math.max(.5f, tint))); glowBottom = withAlpha(pastel, 0x1A);
        }
        this.mat = mat;
        glass = new GradientDrawable(orient, fill);
        glass.setCornerRadius(r);
        setBackground(glass);

        glow = new View(c);
        glow.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{glowTop, glowBottom}));
        glow.setAlpha(0f);
        addView(glow, new LayoutParams(-1, -1));

        if (sheenOn) {
            View sheen = new View(c);
            if (mat == Theme.MAT_METAL) {   // metal: üstte ince parlama çizgisi
                sheen.setBackgroundColor(0x40FFFFFF);
                addView(sheen, new LayoutParams(-1, Math.max(1, Ui.px(1.5f))));
            } else {
                sheen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x26FFFFFF, 0x00FFFFFF}));
                addView(sheen, new LayoutParams(-1, h / 2));
            }
        }

        // logo: temanın logo diline göre
        int ls = style == ROUND ? Ui.px(42) : style == ROW ? Ui.px(30) : style == TILE ? Ui.px(44) : style == DOCK ? Ui.px(44) : style == SQUARE ? Ui.px(46) : Ui.px(56);
        int box = ls;
        if (Ui.ICON == Theme.ICON_BRAND || Ui.ICON == Theme.ICON_BADGE || Ui.ICON == Theme.ICON_RING)
            box = style == ROUND || style == DOCK ? Math.round(ls * 1.25f) : Math.round(ls * 1.3f);
        logo = buildLogo(c, res, label, color, ls, box);
        LayoutParams lp = new LayoutParams(box, box);
        switch (style) {
            case ROUND: case DOCK: lp.gravity = Gravity.CENTER; break;
            case TILE: lp.gravity = Gravity.TOP | Gravity.START; lp.leftMargin = lp.topMargin = Ui.px(21); break;
            case ROW: lp.gravity = Gravity.CENTER_VERTICAL | Gravity.START; lp.leftMargin = Ui.px(14); break;
            case SQUARE: lp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP; lp.topMargin = Ui.px(box > ls ? 16 : 24); break;
            default: lp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP; lp.topMargin = Ui.px(box > ls ? 20 : 30);
        }
        addView(logo, lp);

        // ad
        name = Ui.text(c, Ui.head, style == TILE ? 22 : style == ROW ? 21 : style == SQUARE ? 17 : 19, Ui.INK);
        name.setText(label);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams np;
        switch (style) {
            case ROUND: case DOCK: name.setVisibility(GONE); np = new LayoutParams(0, 0); break;   // ad üstteki ipucunda
            case TILE: np = new LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START); np.leftMargin = np.rightMargin = Ui.px(21); np.bottomMargin = Ui.px(18); break;
            case ROW: np = new LayoutParams(-1, -2, Gravity.CENTER_VERTICAL | Gravity.START); np.leftMargin = Ui.px(Ui.ICON == Theme.ICON_LINE || Ui.ICON == Theme.ICON_MONO ? 64 : 72); np.rightMargin = Ui.px(110); break;
            case SQUARE: name.setGravity(Gravity.CENTER); np = new LayoutParams(-1, -2, Gravity.BOTTOM); np.leftMargin = np.rightMargin = Ui.px(10); np.bottomMargin = Ui.px(18); break;
            default: name.setGravity(Gravity.CENTER); np = new LayoutParams(-1, -2, Gravity.BOTTOM); np.leftMargin = np.rightMargin = Ui.px(13); np.bottomMargin = Ui.px(21);
        }
        addView(name, np);

        // ROW: sağda küçük açıklama (Dergi/Yan panel: "devam", "yayın"...)
        cap = Ui.text(c, Ui.sans600, 13, Ui.INK_DIM);
        cap.setLetterSpacing(.14f);
        cap.setSingleLine(true);
        cap.setText(shortCaption(app).toUpperCase(L.locale()));
        if (style == ROW) {
            LayoutParams cp = new LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.END);
            cp.rightMargin = Ui.px(18);
            addView(cap, cp);
        }

        // odak hareketi (temaya göre); yuvarlak kutularda alt çizgi yerine parlayan halka
        move = Ui.MOVE;
        if (move == Theme.MOVE_LINE && (style == ROUND || style == DOCK || style == ROW)) move = Theme.MOVE_GLOW;
        if (move == Theme.MOVE_LINE) {
            underline = new View(c);
            underline.setBackground(Ui.rounded(2, Ui.ACCENT, 0));
            underline.setScaleX(0f);
            LayoutParams ul = new LayoutParams(-1, Math.max(2, Ui.px(3)), Gravity.BOTTOM);
            ul.leftMargin = ul.rightMargin = Ui.px(18);
            ul.bottomMargin = Ui.px(8);
            addView(underline, ul);
        }

        View ring = new View(c);
        edge = new GradientDrawable();
        edge.setCornerRadius(r);
        edge.setColor(0);
        edge.setStroke(Math.max(1, Ui.px(1.2f)), idleEdge());
        ring.setBackground(edge);
        addView(ring, new LayoutParams(-1, -1));
        if (app != null && app.isResume() && app.poster != null) applyPoster(c, app);
    }

    /**
     * Zapla "kaldığın yerden" kartı: afiş kartı kaplar (temanın kart çerçevesi, odak hareketi ve halkası aynı kalır),
     * altta koyu geçişin üstünde ad ve bölüm, yarım kalanlarda ince ilerleme çizgisi. Liste satırında afiş küçük resimdir.
     */
    private void applyPoster(Context c, AppItem app) {
        ImageView pv = new ImageView(c);
        pv.setImageBitmap(app.poster);
        pv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (style == ROW) {
            if (logo != null) logo.setVisibility(GONE);
            LayoutParams tl = new LayoutParams(Ui.px(42), Ui.px(52), Gravity.CENTER_VERTICAL | Gravity.START);
            tl.leftMargin = Ui.px(14);
            pv.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.px(6)); }
            });
            pv.setClipToOutline(true);
            addView(pv, 1, tl);
            if (cap != null) cap.setText(app.subtitle.toUpperCase(L.locale()));
            return;
        }
        addView(pv, 0, new LayoutParams(-1, -1));
        if (logo != null) logo.setVisibility(GONE);
        boolean small = style == ROUND || style == DOCK || h < Ui.px(110);
        if (small) return;   // küçük yuvarlak kutularda yalnız afiş; ad ipucunda
        View shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x33000000, 0xE6000000}));
        addView(shade, 1, new LayoutParams(-1, -1));
        if (name != null) {
            name.setTextColor(0xFFFFFFFF);
            name.setGravity(Gravity.START);
            LayoutParams np = (LayoutParams) name.getLayoutParams();
            np.gravity = Gravity.BOTTOM | Gravity.START;
            np.leftMargin = np.rightMargin = Ui.px(16);
            np.bottomMargin = Ui.px(app.subtitle.isEmpty() ? 16 : 40);
            name.setLayoutParams(np);
        }
        TextView ep = Ui.text(c, Ui.sans600, 14, 0xD9FFFFFF);
        ep.setText(app.subtitle);
        ep.setSingleLine(true);
        ep.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams el = new LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
        el.leftMargin = el.rightMargin = Ui.px(16);
        el.bottomMargin = Ui.px(18);
        addView(ep, el);
        if (app.progress > 0f) {
            LinearLayout track = new LinearLayout(c);
            track.setBackgroundColor(0x40FFFFFF);
            View fill = new View(c);
            fill.setBackgroundColor(0xFFFF3B30);
            track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(.04f, Math.min(1f, app.progress))));
            track.addView(new View(c), new LinearLayout.LayoutParams(0, -1, 1f - Math.max(.04f, Math.min(1f, app.progress))));
            addView(track, new LayoutParams(-1, Math.max(2, Ui.px(4)), Gravity.BOTTOM));
        }
    }


    /** Afiş kutusu: uygulamanın TV afişi (varsa, Cam'de) ya da uygulama renginde katmanlı çizim + beyaz simge + parlama. */
    private void buildArt(Context c, AppItem app, int res, int color, String label, int r) {
        int[] art = app != null ? artFor(app.pkg) : null;
        boolean poster = app != null && app.isResume() && app.poster != null;   // Zapla: içeriğin afişi
        boolean banner = poster || (art == null && (style == ART || style == POSTER) && app != null && app.banner != null);
        if (banner) {
            ImageView iv = new ImageView(c);
            if (poster) iv.setImageBitmap(app.poster); else iv.setImageDrawable(app.banner);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(iv, new LayoutParams(-1, -1));
        } else if (art != null) {   // maketteki özel çizim: marka renginde katmanlı zemin + kendi simgesi
            GradientDrawable g = new GradientDrawable();
            g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g.setColors(new int[]{art[1], art[2], art[3]});
            g.setGradientCenter(art[4] / 100f, art[5] / 100f);
            g.setGradientRadius(Ui.px(style == ART ? 360 : 280));
            setBackground(g);
            ImageView iv = new ImageView(c);
            iv.setImageResource(art[0]);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            glyph = iv;
            addView(glyph, new LayoutParams(Math.round(Math.min(w, h) * .5f), Math.round(Math.min(w, h) * .5f), Gravity.CENTER));
        } else {
            float[] hsv = new float[3];
            Color.colorToHSV(color, hsv);
            int v;
            if (hsv[1] < .15f) v = 0xFF2E3446;
            else { hsv[1] = Math.max(hsv[1], .62f); hsv[2] = Math.min(Math.max(hsv[2], .66f), .86f); v = Color.HSVToColor(hsv); }
            GradientDrawable g = new GradientDrawable();
            g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g.setColors(new int[]{mix(v, 0xFFFFFFFF, .28f), v, mix(v, 0xFF000000, .58f)});
            g.setGradientCenter(.22f, .08f);
            g.setGradientRadius(Ui.px(style == ART ? 340 : 260));
            setBackground(g);
            if (res != 0) {
                ImageView iv = new ImageView(c);
                iv.setImageResource(res);
                iv.setColorFilter(0xFFFFFFFF);
                glyph = iv;
            } else if (app != null && app.icon != null) {
                ImageView iv = new ImageView(c);
                iv.setImageDrawable(app.icon);
                glyph = iv;
            } else {
                TextView t = Ui.text(c, Ui.sans800, 40, 0xFFFFFFFF);
                t.setText(label.isEmpty() ? "?" : label.substring(0, 1).toUpperCase(L.locale()));
                t.setGravity(Gravity.CENTER);
                glyph = t;
            }
            addView(glyph, new LayoutParams(Math.round(Math.min(w, h) * .46f), Math.round(Math.min(w, h) * .46f), Gravity.CENTER));
        }
        View sheen = new View(c);
        sheen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0x59FFFFFF, 0x14FFFFFF, 0x00FFFFFF, 0x00000000}));
        addView(sheen, new LayoutParams(-1, -1));
        View ring = new View(c);
        edge = new GradientDrawable();
        edge.setCornerRadius(r);
        edge.setColor(0);
        edge.setStroke(Math.max(1, Ui.px(1)), 0x33FFFFFF);
        ring.setBackground(edge);
        addView(ring, new LayoutParams(-1, -1));
        setElevation(Ui.px(10));
        if (style == KTILE && android.os.Build.VERSION.SDK_INT >= 28) { setOutlineSpotShadowColor(0xFF5A8CFF); setOutlineAmbientShadowColor(0xFF2A3A80); }
    }

    // ---------------------------------------------------------------- v19: Afiş / Terminal / Braun
    private View posterShade;

    /** Afiş: sinema afişi gibi kutu; altta koyu geçiş ve kalın ad, odakta beyaz çerçeve. */
    private void buildPoster(Context c, String label) {
        posterShade = new View(c);
        posterShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x00000000, 0xD9000000}));
        addView(posterShade, getChildCount() - 1, new LayoutParams(-1, -1));
        name = Ui.text(c, Ui.head, 19, 0xFFFFFFFF);
        name.setText(label);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams np = new LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
        np.leftMargin = np.rightMargin = Ui.px(16);
        np.bottomMargin = Ui.px(14);
        addView(name, getChildCount() - 1, np);
        edge.setCornerRadius(Ui.px(10));
        edge.setStroke(Math.max(1, Ui.px(1)), 0x1FFFFFFF);
        setElevation(Ui.px(6));
    }

    private TextView termCap;

    /** Terminal: tek satırlık eşit aralıklı liste satırı; odakta amber zemin, siyah yazı, ▶ imleç. */
    private void buildTerm(Context c, String label, String caption) {
        setClipToOutline(false);
        glass = new GradientDrawable();
        glass.setColor(0x00000000);
        setBackground(glass);
        name = Ui.text(c, Ui.sans600, 19, 0xFFFFFFFF);
        name.setShadowLayer(0, 0, 0, 0);
        name.setText("  " + label.toUpperCase(L.locale()));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams np = new LayoutParams(-1, -2, Gravity.CENTER_VERTICAL | Gravity.START);
        np.leftMargin = Ui.px(12);
        np.rightMargin = Ui.px(200);
        addView(name, np);
        termCap = Ui.text(c, Ui.sans500, 16, 0xFF8A6A1A);
        termCap.setShadowLayer(0, 0, 0, 0);
        String cp0 = caption.isEmpty() ? L.t("UYGULAMA", "APP") : caption.split("[,·]")[0].trim();
        termCap.setText(cp0.toUpperCase(L.locale()));
        termCap.setMaxWidth(Ui.px(180));
        termCap.setEllipsize(TextUtils.TruncateAt.END);
        termCap.setSingleLine(true);
        LayoutParams cp = new LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.END);
        cp.rightMargin = Ui.px(14);
        addView(termCap, cp);
        View rule = new View(c);
        rule.setBackgroundColor(0xFF1F1800);
        addView(rule, new LayoutParams(-1, Math.max(1, Ui.px(1)), Gravity.BOTTOM));
    }

    private GradientDrawable keyBg, keyRing;

    /** Braun: kabarık açık gri tuş; sol üstte uygulama renginde simge karesi, altta ad; odakta turuncu halka. */
    private void buildBraun(Context c, int res, int color, String label, int r) {
        setClipToOutline(false);
        setClipChildren(false);
        keyBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2C2C29, 0xFF1F1F1D});
        keyBg.setCornerRadius(r);
        keyBg.setStroke(Math.max(1, Ui.px(1)), 0xFF3A3A36);
        setBackground(keyBg);
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        int fill;
        if (hsv[1] < .15f) fill = 0xFF2B2B29;
        else { hsv[1] = Math.max(hsv[1], .62f); hsv[2] = Math.min(Math.max(hsv[2], .62f), .82f); fill = Color.HSVToColor(hsv); }
        FrameLayout sq = new FrameLayout(c);
        sq.setBackground(Ui.rounded(14, fill, 0));
        View g;
        if (res != 0) { ImageView iv = new ImageView(c); iv.setImageResource(res); iv.setColorFilter(0xFFFFFFFF); g = iv; }
        else if (app != null && app.icon != null) { ImageView iv = new ImageView(c); iv.setImageDrawable(app.icon); g = iv; }
        else { TextView t = Ui.text(c, Ui.sans800, 26, 0xFFFFFFFF); t.setText(label.isEmpty() ? "?" : label.substring(0, 1)); t.setGravity(Gravity.CENTER); g = t; }
        sq.addView(g, new LayoutParams(Ui.px(30), Ui.px(30), Gravity.CENTER));
        LayoutParams sl = new LayoutParams(Ui.px(52), Ui.px(52), Gravity.TOP | Gravity.START);
        sl.leftMargin = sl.topMargin = Ui.px(18);
        addView(sq, sl);
        name = Ui.text(c, Ui.head, 19, 0xFFEDEBE6);
        name.setText(label);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams np = new LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
        np.leftMargin = np.rightMargin = Ui.px(18);
        np.bottomMargin = Ui.px(16);
        addView(name, np);
        // odak halkası tuşun dışında (kenar boşluğu bırakılmış çerçeve)
        View ring = new View(c);
        keyRing = new GradientDrawable();
        keyRing.setCornerRadius(r + Ui.px(5));
        keyRing.setColor(0);
        keyRing.setStroke(Ui.px(4), 0xFFFF6A13);
        ring.setBackground(keyRing);
        ring.setAlpha(0f);
        LayoutParams rl = new LayoutParams(-1, -1);
        rl.leftMargin = rl.topMargin = rl.rightMargin = rl.bottomMargin = -Ui.px(6);
        addView(ring, rl);
        glow = ring;
        setElevation(Ui.px(5));
        if (android.os.Build.VERSION.SDK_INT >= 28) { setOutlineSpotShadowColor(0xFF000000); setOutlineAmbientShadowColor(0x99000000); }
    }

    // Nokta: yuvarlak tek renk simge + altında eşit aralıklı büyük harf ad; odakta beyaz daire, siyah simge, kırmızı nokta
    private View ndCircle, ndPip;
    private ImageView ndIcon;
    private GradientDrawable ndBg;

    private void buildNokta(Context c, int res, String label) {
        setClipToOutline(false);
        setClipChildren(false);
        ndBg = new GradientDrawable();
        ndBg.setShape(GradientDrawable.OVAL);
        ndBg.setColor(0xFF151515);
        ndBg.setStroke(Math.max(1, Ui.px(1)), 0xFF2A2A2A);
        FrameLayout circle = new FrameLayout(c);
        circle.setBackground(ndBg);
        ndIcon = new ImageView(c);
        ndIcon.setImageResource(res != 0 ? res : R.drawable.logo_play);
        ndIcon.setColorFilter(0xFFFFFFFF);
        circle.addView(ndIcon, new LayoutParams(Ui.px(54), Ui.px(54), Gravity.CENTER));
        ndCircle = circle;
        addView(circle, new LayoutParams(Ui.px(132), Ui.px(132), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        ndPip = new View(c);
        ndPip.setBackground(Ui.rounded(999, 0xFFD71921, 0));
        ndPip.setVisibility(INVISIBLE);
        LayoutParams pl = new LayoutParams(Ui.px(13), Ui.px(13), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        pl.topMargin = Ui.px(8);
        pl.leftMargin = Ui.px(92);
        addView(ndPip, pl);
        name = Ui.text(c, Ui.head, 15, 0xFF8A8A8A);
        name.setText(label.toUpperCase(L.locale()));
        name.setLetterSpacing(.12f);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setShadowLayer(0, 0, 0, 0);
        addView(name, new LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    /** Kokpit kartı: koyu metal, köşede uygulama renginde ışık lekesi, sol üstte renkli simge, altta ad + açıklama. */
    private void buildCockpit(Context c, AppItem app, int res, int color, String label, int r) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF26272C, 0xFF16171A, 0xFF111214});
        base.setCornerRadius(r);
        setBackground(base);
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        int v;
        if (hsv[1] < .15f) v = 0xFF6B7488;
        else { hsv[1] = Math.max(hsv[1], .65f); hsv[2] = Math.min(Math.max(hsv[2], .7f), .9f); v = Color.HSVToColor(hsv); }
        int[] art = app != null ? artFor(app.pkg) : null;
        if (art != null) v = art[2];
        glow = new View(c);
        GradientDrawable blob = new GradientDrawable();
        blob.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        blob.setColors(new int[]{withAlpha(v, 0x8C), withAlpha(v, 0x26), withAlpha(v, 0)});
        blob.setGradientRadius(Ui.px(150));
        glow.setBackground(blob);
        glow.setAlpha(.7f);
        LayoutParams gl = new LayoutParams(Ui.px(300), Ui.px(300), Gravity.TOP | Gravity.END);
        gl.topMargin = -Ui.px(110);
        gl.rightMargin = -Ui.px(110);
        addView(glow, gl);
        View top = new View(c);   // üst kenarda ince metal parıltı
        top.setBackgroundColor(0x1FFFFFFF);
        addView(top, new LayoutParams(-1, Math.max(1, Ui.px(1))));
        FrameLayout ic = new FrameLayout(c);
        GradientDrawable ig = art != null ? new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{art[1], art[2], art[3]})
                : new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{mix(v, 0xFFFFFFFF, .22f), mix(v, 0xFF000000, .35f)});
        ig.setCornerRadius(Ui.px(16));
        ic.setBackground(ig);
        ic.setElevation(Ui.px(6));
        View g;
        if (art != null) { ImageView iv = new ImageView(c); iv.setImageResource(art[0]); g = iv; }
        else if (res != 0) { ImageView iv = new ImageView(c); iv.setImageResource(res); iv.setColorFilter(0xFFFFFFFF); g = iv; }
        else if (app != null && app.icon != null) { ImageView iv = new ImageView(c); iv.setImageDrawable(app.icon); g = iv; }
        else { TextView tv = Ui.text(c, Ui.sans700, 24, 0xFFFFFFFF); tv.setText(label.isEmpty() ? "?" : label.substring(0, 1)); tv.setGravity(Gravity.CENTER); g = tv; }
        ic.addView(g, new LayoutParams(Ui.px(32), Ui.px(32), Gravity.CENTER));
        LayoutParams il = new LayoutParams(Ui.px(60), Ui.px(60), Gravity.TOP | Gravity.START);
        il.leftMargin = il.topMargin = Ui.px(22);
        addView(ic, il);
        name = Ui.text(c, Ui.head, 22, 0xFFFFFFFF);
        name.setText(label);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        cap = Ui.text(c, Ui.sans500, 15, 0xFF8E929C);
        cap.setText(app != null ? app.subtitle : "");
        cap.setSingleLine(true);
        cap.setEllipsize(TextUtils.TruncateAt.END);
        android.widget.LinearLayout txt = new android.widget.LinearLayout(c);
        txt.setOrientation(android.widget.LinearLayout.VERTICAL);
        txt.addView(name);
        txt.addView(cap);
        LayoutParams tl = new LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
        tl.leftMargin = tl.rightMargin = Ui.px(22);
        tl.bottomMargin = Ui.px(20);
        addView(txt, tl);
        View ring = new View(c);
        edge = new GradientDrawable();
        edge.setCornerRadius(r);
        edge.setColor(0);
        edge.setStroke(Math.max(1, Ui.px(1)), 0x17FFFFFF);
        ring.setBackground(edge);
        addView(ring, new LayoutParams(-1, -1));
        setElevation(Ui.px(10));
        if (android.os.Build.VERSION.SDK_INT >= 28) { setOutlineSpotShadowColor(0xFFFF8A3D); }
    }

    /** Bilinen uygulamalar için maketteki çizim: {simge, açık, orta, koyu, merkezX%, merkezY%}. */
    static int[] artFor(String pkg) {
        switch (pkg) {
            case "com.google.android.youtube.tv": case "com.google.android.youtube":
                return new int[]{R.drawable.art_youtube, 0xFFFF4B5C, 0xFFD1001F, 0xFF7A0012, 20, 10};
            case "com.zapla.tv": return new int[]{R.drawable.art_sedir, 0xFF4A3A2E, 0xFF231C17, 0xFF0F0C0A, 50, 0};
            case "com.instantbits.cast.receiver": return new int[]{R.drawable.art_wvc, 0xFF2FE39A, 0xFF0F9E63, 0xFF05462C, 10, 100};
            case "com.android.vending": return new int[]{R.drawable.art_play, 0xFF2A3245, 0xFF161A26, 0xFF0D1018, 20, 0};
            case "com.mitv.videoplayer": return new int[]{R.drawable.art_folder, 0xFFFFC95C, 0xFFF08A00, 0xFF7A3C00, 30, 0};
            default: return null;
        }
    }

    @Override
    protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        super.onSizeChanged(nw, nh, ow, oh);
        if (glyph != null) {
            int s = Math.round(Math.min(nw * .42f, nh * .62f));
            LayoutParams lp = (LayoutParams) glyph.getLayoutParams();
            if (lp.width != s) { lp.width = lp.height = s; glyph.post(glyph::requestLayout); }
        }
    }

    private void focusArt(boolean gain) {
        if (growAnim != null) growAnim.cancel();
        growAnim = android.animation.ValueAnimator.ofFloat(grow, gain ? 1f : 0f);
        growAnim.setDuration(gain ? 260 : 200);
        growAnim.setInterpolator(EASE);
        growAnim.addUpdateListener(a -> { grow = (float) a.getAnimatedValue(); requestLayout(); });
        growAnim.start();
        boolean k = style == KTILE;
        edge.setStroke(gain ? Ui.px(k ? 4 : 2) : Math.max(1, Ui.px(1)), gain ? (k ? 0xFFFFFFFF : 0xCCFFFFFF) : 0x33FFFFFF);
        animate().translationZ(gain ? Ui.px(k ? 30 : 24) : 0).setDuration(240).setInterpolator(EASE).start();
    }

    /** Temanın logo dili: çizgi / renkli rozet / vurgu rozeti / ışıklı halka / serif baş harf. */
    private static View buildLogo(Context c, int res, String label, int appColor, int ls, int box) {
        String initial = label.isEmpty() ? "?" : label.substring(0, 1).toUpperCase(L.locale());
        int st = Ui.ICON;
        if (st == Theme.ICON_MONO) {
            TextView m = Ui.text(c, Ui.clockBold, Math.round(ls * 1.05f / Ui.s), Ui.ACCENT);
            m.setText(initial);
            m.setGravity(Gravity.CENTER);
            m.setIncludeFontPadding(false);
            return m;
        }
        int iconColor;
        FrameLayout wrap = new FrameLayout(c);
        if (st == Theme.ICON_BRAND) {
            float[] hsv = new float[3];
            Color.colorToHSV(appColor, hsv);
            if (hsv[1] < .15f) { hsv[1] = 0f; hsv[2] = .28f; }          // renksiz simge: koyu grafit rozet
            else { hsv[1] = Math.max(hsv[1], .62f); hsv[2] = Math.min(Math.max(hsv[2], .62f), .82f); }
            int fill = Color.HSVToColor(hsv);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{mix(fill, 0xFFFFFFFF, .18f), mix(fill, 0xFF000000, .22f)});
            g.setCornerRadius(box * .28f);
            wrap.setBackground(g);
            iconColor = 0xFFFFFFFF;
        } else if (st == Theme.ICON_BADGE) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(box * .3f);
            g.setColor(Ui.ACCENT);
            wrap.setBackground(g);
            iconColor = Ui.DARK;
        } else if (st == Theme.ICON_RING) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor((Ui.ACCENT & 0x00FFFFFF) | 0x1A000000);
            g.setStroke(Math.max(2, Ui.px(2.2f)), Ui.ACCENT);
            wrap.setBackground(g);
            iconColor = Ui.ACCENT;
        } else {
            iconColor = Ui.INK;
        }
        View inner;
        if (res != 0) {
            ImageView iv = new ImageView(c);
            iv.setImageResource(res);
            iv.setColorFilter(iconColor);
            inner = iv;
        } else {
            TextView mono = Ui.text(c, Ui.sans700, Math.round(ls * .55f / Ui.s), iconColor);
            mono.setText(initial);
            mono.setGravity(Gravity.CENTER);
            if (st == Theme.ICON_LINE) {
                GradientDrawable b = new GradientDrawable();
                b.setCornerRadius(Ui.px(Math.min(12, Ui.RADIUS)));
                b.setStroke(Math.max(1, Ui.px(2)), iconColor);
                mono.setBackground(b);
            }
            inner = mono;
        }
        if (st == Theme.ICON_LINE) return inner;
        int is = Math.round(box * (st == Theme.ICON_RING ? .52f : .58f));
        wrap.addView(inner, new LayoutParams(is, is, Gravity.CENTER));
        return wrap;
    }

    /** Dururken kenar: malzemeye göre (neon'da sönük vurgu çizgisi, kâğıtta ince sıcak çizgi). */
    private int idleEdge() {
        if (style == ROW || mat == Theme.MAT_NONE) return 0;
        if (mat == Theme.MAT_NEON) return withAlpha(Ui.ACCENT, 0x80);
        if (mat == Theme.MAT_PAPER) return withAlpha(Ui.ACCENT, 0x33);
        if (mat == Theme.MAT_METAL) return 0x33FFFFFF;
        return 0x40FFFFFF;
    }

    /** Liste satırındaki kısa tür adı. */
    private static String shortCaption(AppItem a) {
        if (a == null) return "";
        switch (a.pkg) {
            case "com.google.android.youtube.tv": return "Video";
            case "com.zapla.tv": return L.t("Yayın", "Cast");
            case "com.instantbits.cast.receiver": return L.t("Yansıt", "Mirror");
            case "com.netflix.ninja": case "com.disney.disneyplus": case "com.amazon.amazonvideo.livingroom": return L.t("Dizi · Film", "Series · Movies");
            case "com.google.android.youtube.tvmusic": return L.t("Müzik", "Music");
            default: return L.t("Uygulama", "App");
        }
    }

    static int logoRes(String pkg) {
        switch (pkg) {
            case "com.google.android.youtube.tv": case "com.google.android.youtube": return R.drawable.logo_play;
            case "com.google.android.youtube.tvmusic": return R.drawable.logo_music;
            case "com.android.vending": return R.drawable.logo_store;
            case "com.android.tv.settings": case "com.android.settings": return R.drawable.logo_settings;
            case "com.instantbits.cast.receiver": return R.drawable.logo_cast;
            case "com.zapla.tv": return R.drawable.logo_tv;
            case "com.mitv.videoplayer": return R.drawable.logo_folder;
            case "com.netflix.ninja": case "com.disney.disneyplus": case "com.amazon.amazonvideo.livingroom":
            case "tv.blutv.android": case "com.dmc.blutv": return R.drawable.logo_film;
            default: return 0;
        }
    }

    private static int withAlpha(int color, int a) { return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, a)) << 24); }

    private static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    /** Doygun rengi yumuşak, açık bir pastele çevirir (göz yormayan ton). */
    private static int pastel(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (hsv[1] < .12f) { hsv[1] = .08f; hsv[2] = .80f; }
        else { hsv[1] = Math.min(hsv[1], .50f); hsv[2] = Math.max(hsv[2], .86f); }
        return Color.HSVToColor(hsv);
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int cw = fw > 0 ? Math.round(w + (fw - w) * grow) : w, ch = fh > 0 ? Math.round(h + (fh - h) * grow) : h;
        super.onMeasure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, Rect prev) {
        super.onFocusChanged(gain, direction, prev);
        if (style == POSTER) {
            edge.setStroke(gain ? Ui.px(4) : Math.max(1, Ui.px(1)), gain ? 0xFFFFFFFF : 0x1FFFFFFF);
            animate().scaleX(gain ? 1.08f : 1f).scaleY(gain ? 1.08f : 1f).translationZ(gain ? Ui.px(20) : 0).setDuration(220).setInterpolator(EASE).start();
            return;
        }
        if (style == TROW) {
            glass.setColor(gain ? 0xFFFFB000 : 0x00000000);
            String t = name.getText().toString().substring(2);
            name.setText((gain ? "▶ " : "  ") + t);
            name.setTextColor(gain ? 0xFF000000 : 0xFFFFFFFF);
            termCap.setTextColor(gain ? 0xFF000000 : 0xFF8A6A1A);
            return;
        }
        if (style == BKEY) {
            glow.animate().alpha(gain ? 1f : 0f).setDuration(160).start();
            keyBg.setColors(gain ? new int[]{0xFF363632, 0xFF262624} : new int[]{0xFF2C2C29, 0xFF1F1F1D});
            animate().translationY(gain ? -Ui.px(6) : 0).translationZ(gain ? Ui.px(14) : 0).setDuration(200).setInterpolator(EASE).start();
            return;
        }
        if (style == ART || style == KTILE) { focusArt(gain); return; }
        if (style == NDOT) {
            ndBg.setColor(gain ? 0xFFFFFFFF : 0xFF151515);
            ndBg.setStroke(Math.max(1, Ui.px(1)), gain ? 0xFFFFFFFF : 0xFF2A2A2A);
            ndIcon.setColorFilter(gain ? 0xFF000000 : 0xFFFFFFFF);
            name.setTextColor(gain ? 0xFFFFFFFF : 0xFF8A8A8A);
            ndPip.setVisibility(gain ? VISIBLE : INVISIBLE);
            ndCircle.animate().scaleX(gain ? 1.12f : 1f).scaleY(gain ? 1.12f : 1f).setDuration(200).setInterpolator(EASE).start();
            return;
        }
        if (style == KCARD) {
            edge.setStroke(gain ? Ui.px(2) : Math.max(1, Ui.px(1)), gain ? 0xFFFF8A3D : 0x17FFFFFF);
            glow.animate().alpha(gain ? 1f : .7f).setDuration(220).start();
            animate().translationZ(gain ? Ui.px(22) : 0).translationY(gain ? -Ui.px(6) : 0).setDuration(240).setInterpolator(EASE).start();
            return;
        }
        glow.animate().alpha(gain ? 1f : 0f).setDuration(200).start();
        if (style == ROW) {
            // liste satırı: odakta açık zemin, koyu yazı (büyüme yok, liste kaymaz)
            name.setTextColor(gain ? Ui.DARK : Ui.INK);
            cap.setTextColor(gain ? (Ui.DARK & 0x00FFFFFF) | 0x99000000 : Ui.INK_DIM);
            if (logo instanceof ImageView && Ui.ICON == Theme.ICON_LINE) ((ImageView) logo).setColorFilter(gain ? Ui.DARK : Ui.INK);
            return;
        }
        int focusCol = mat == Theme.MAT_NEON || mat == Theme.MAT_PAPER ? Ui.ACCENT : Ui.FOCUS;
        float focusW = mat == Theme.MAT_PAPER ? 2f : mat == Theme.MAT_NEON ? 3.5f : 3f;
        edge.setStroke(gain ? Ui.px(focusW) : Math.max(1, Ui.px(mat == Theme.MAT_NEON ? 1.6f : 1.2f)), gain ? focusCol : idleEdge());
        float sc = style == ROUND || style == DOCK ? 1.14f : mat == Theme.MAT_PAPER ? 1.03f : 1.08f;
        switch (move) {
            case Theme.MOVE_GLOW:   // büyümeden: kalın parlak halka + iç ışık
                edge.setStroke(gain ? Ui.px(4) : Math.max(1, Ui.px(1.2f)), gain ? Ui.ACCENT : idleEdge());
                animate().scaleX(gain ? 1.03f : 1f).scaleY(gain ? 1.03f : 1f).setDuration(260).setInterpolator(EASE).start();
                break;
            case Theme.MOVE_LIFT:   // yukarı kalkma + hafif büyüme
                animate().translationY(gain ? -Ui.px(12) : 0).scaleX(gain ? 1.05f : 1f).scaleY(gain ? 1.05f : 1f)
                        .setDuration(240).setInterpolator(EASE).start();
                break;
            case Theme.MOVE_LINE:   // altta soldan sağa çizilen vurgu çizgisi, kenar ince kalır
                edge.setStroke(Math.max(1, Ui.px(1.2f)), idleEdge());
                underline.setPivotX(0);
                underline.animate().scaleX(gain ? 1f : 0f).setDuration(320).setInterpolator(EASE).start();
                break;
            default:
                animate().scaleX(gain ? sc : 1f).scaleY(gain ? sc : 1f).setDuration(220).setInterpolator(EASE).start();
        }
    }
}
