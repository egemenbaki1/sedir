package app.sedir.home;

import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * The Ufuk (Şafak) home (the sky of the real hour over a sea, apps as lights on the water): its views and what fills them. Built by MainActivity when the theme's skeleton is "ufuk". The sky itself (ufSky) and the Background menu's preview mode stay MainActivity fields: that menu uses them too.
 */
final class UfukHome {
    private final MainActivity home;

    UfukHome(MainActivity home) { this.home = home; }

    Ufuk.DayArc dayArc;
    TextView tempText, descText;
    /** Words written straight on Şafak's sky, with the canvas height they sit at: they turn to ink on a bright day. */
    final List<Object[]> inkWords = new ArrayList<>();
    /** Blocks of small words on the sky ({view, canvas y}): a soft, edgeless veil behind them where the sky is mid-tone. */
    final List<Object[]> veilWords = new ArrayList<>();

    /** The words inside a frame that carries their veil, with room around them for it to fade out. */
    View veilAround(View words, float y, int padX, int padY, double target) {
        FrameLayout f = new FrameLayout(home);
        f.setPadding(Ui.px(padX), Ui.px(padY), Ui.px(padX), Ui.px(padY));
        f.addView(words, new FrameLayout.LayoutParams(-2, -2));
        veilWords.add(new Object[]{f, y, target});
        return f;
    }

    TextView inkAdd(TextView t, float y) { return inkAdd(t, y, y); }

    /** A tall word (the clock) spans a stretch of sky: the colour is chosen for the worst of its top, middle and bottom. */
    TextView inkAdd(TextView t, float top, float bottom) {
        inkWords.add(new Object[]{t, (top + bottom) / 2, t.getCurrentTextColor(), t.getShadowRadius(), t.getShadowDx(), t.getShadowDy(), t.getShadowColor(), top, bottom});
        return t;
    }

    private int[] lastCols;

    /** What is drawn behind a word at nine points (left, middle, right × top, middle, bottom): the sky and, near it, the sun. */
    private int[] behind(int[] cols, float[] sun, View v, float top, float bottom) {
        float l = 960, r = 960;
        int w = home.main.getWidth();
        if (w > 0 && v.getWidth() > 0) {
            int[] a = new int[2], m = new int[2];
            v.getLocationOnScreen(a);
            home.main.getLocationOnScreen(m);
            float k = 1920f / w;
            l = (a[0] - m[0]) * k;
            r = l + v.getWidth() * k;
        }
        int[] out = new int[9];
        int i = 0;
        for (float y : new float[]{top, (top + bottom) / 2, bottom})
            for (float x : new float[]{l, (l + r) / 2, r}) out[i++] = withSun(Gunes.skyAt(cols, y), sun, x, y);
        return out;
    }

    /** The sky colour with the sun's halo and disc laid over it, as Ufuk.Sky paints them. */
    static int withSun(int sky, float[] sun, float x, float y) {
        if (sun == null || sun[2] < .01f || y >= Gunes.HORIZON) return sky;
        float dx = x - sun[0], dy = y - sun[1];
        double e = Math.hypot(dx / 594, dy / 297);
        if (e < 1) {
            double ha = (e < .5 ? .35 - .2 * e / .5 : .15 * (1 - (e - .5) / .5)) * sun[2] * (.45 + .55 * sun[3]);
            sky = Gunes.mix(sky, 0xFFFFAA6E, (float) ha);
        }
        double d = Math.hypot(dx, dy) / 114;
        if (d < 1) {
            int c; double a;
            if (d < .43) { c = Gunes.mix(0xFFFFF3D6, 0xFFFFD08A, (float) (d / .43)); a = 1; }
            else if (d < .74) { float t = (float) ((d - .43) / .31); c = Gunes.mix(0xFFFFD08A, 0xFFFF965A, t); a = 1 - .45 * t; }
            else { float t = (float) ((d - .74) / .26); c = Gunes.mix(0xFFFF965A, 0xFFFF7850, t); a = .55 * (1 - t); }
            sky = Gunes.mix(sky, c, (float) (a * sun[2]));
        }
        return sky;
    }

    /** WCAG AA for small text. */
    static final double LEGIBLE = 4.5;

    /** Ink or cream, whichever is clearer against the worst of what is behind the word. */
    static boolean inkFor(int[] behind) {
        double ink = 99, cream = 99;
        for (int b : behind) { ink = Math.min(ink, Gunes.contrast(Gunes.INK, b)); cream = Math.min(cream, Gunes.contrast(Gunes.CREAM, b)); }
        return ink > cream;
    }

    /** The colour behind the word that is hardest to read {@code text} on. */
    static int worst(int[] behind, int text) {
        int w = behind[0];
        for (int b : behind) if (Gunes.contrast(text, b) < Gunes.contrast(text, w)) w = b;
        return w;
    }

    /** Ink or cream, whichever is clearer against the worst sky behind the word. */
    static boolean inkFor(int[] cols, float top, float bottom) {
        double ink = 99, cream = 99;
        for (float y : new float[]{top, (top + bottom) / 2, bottom}) {
            int sky = Gunes.skyAt(cols, y);
            ink = Math.min(ink, Gunes.contrast(Gunes.INK, sky));
            cream = Math.min(cream, Gunes.contrast(Gunes.CREAM, sky));
        }
        return ink > cream;
    }

    /** Cream (with its glow) on a dark sky, ink (with a faint light halo) on a bright one; the alpha stays the theme's. */
    void inkApply(int[] cols) {
        lastCols = cols;
        float[] sun = home.ufSky == null ? null : home.ufSky.sunGoal();
        for (Object[] o : veilWords) {
            View v = (View) o[0];
            float y = (Float) o[1];
            int[] behind = behind(cols, sun, v, y, y);
            boolean ink = inkFor(behind);
            int sky = worst(behind, ink ? Gunes.INK : Gunes.CREAM);
            // aimed at 6:1 on the drawn sky (haze and clouds make the real one lighter), and the centre carries 1.4×
            // so the words near the edge of the glow still get enough
            float a = Math.min(.75f, Gunes.veil(sky, ink, (Double) o[2]) * 1.4f);
            if (a <= 0) { v.setBackground(null); continue; }
            int c = (Math.round(a * 255) << 24) | ((ink ? Gunes.VEIL_LIGHT : Gunes.VEIL_SHADE) & 0xFFFFFF);
            if (v.getBackground() instanceof Ufuk.Veil && ((Ufuk.Veil) v.getBackground()).color() == c) continue;   // every minute: only when it changes
            v.setBackground(new Ufuk.Veil(c));
        }
        for (Object[] o : inkWords) {
            TextView t = (TextView) o[0];
            int base = (Integer) o[2];
            float top = (Float) o[7], bottom = (Float) o[8];
            int[] behind = behind(cols, sun, t, top, bottom);   // the sky and the sun behind the word's corners and middle
            boolean ink = inkFor(behind);
            int sky = worst(behind, Gunes.CREAM);   // cream on the worst of it gets the soft shade
            // mid-blue morning sky: neither ink nor cream reaches 4.5:1 (WCAG AA for small text); a soft plate behind the word lifts it
            int hard = worst(behind, ink ? Gunes.INK : Gunes.CREAM);
            if (t.getBackground() == null || t.getBackground() instanceof Ufuk.Veil) {
                float a = Gunes.contrast(ink ? Gunes.INK : Gunes.CREAM, hard) >= LEGIBLE ? 0 : Math.min(.75f, Gunes.veil(hard, ink, LEGIBLE + .5) * 1.4f);
                int c = a <= 0 ? 0 : (Math.round(a * 255) << 24) | ((ink ? Gunes.VEIL_LIGHT : Gunes.VEIL_SHADE) & 0xFFFFFF);
                if (c == 0) { if (t.getBackground() != null) t.setBackground(null); }
                else if (!(t.getBackground() instanceof Ufuk.Veil) || ((Ufuk.Veil) t.getBackground()).color() != c) t.setBackground(new Ufuk.Veil(c));
            }
            if (ink) {
                t.setTextColor(0xFF000000 | (Gunes.INK & 0xFFFFFF));   // full ink: thin, widely spaced capitals lose too much at 85%
                t.setShadowLayer(Ui.px(10), 0, 0, 0x40FFFFFF);
            } else if (Gunes.contrast(Gunes.CREAM, sky) < 7) {   // any daylight blue (clouds and haze lighten it further): full cream and a soft shade
                t.setTextColor(0xFF000000 | (base & 0xFFFFFF));
                t.setShadowLayer(Ui.px(8), 0, Ui.px(1), 0x66101828);
            } else {
                t.setTextColor(base);
                t.setShadowLayer((Float) o[3], (Float) o[4], (Float) o[5], (Integer) o[6]);
            }
        }
    }
    LinearLayout foreRow;
    volatile long foreAt;
    MusicCard musicCard;
    LinearLayout appRow;
    View lastBuoy, lastKey;


    /**
     * Ufuk: the horizon on the golden ratio (y 667). Above it the sky of the real hour, the brand, the daylight arc,
     * the weather and the music written on the sky without cards, the thin clock resting on the horizon. Below it
     * the sea: apps float as lights, the sun comes over the selected one, and the dock lies on the water.
     */
    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        lastBuoy = lastKey = null;
        if (!"video".equals(Ui.pack.bg.type)) { // built-in Safak is "color"; only a video pack draws media behind the sea
            home.ufSky = new Ufuk.Sky(home);
            home.ufSky.setOverApp(!"real".equals(home.prefs.getString("sun_place", "app")));
            home.ufSky.setActive(home.resumed);
            home.main.addView(home.ufSky, new FrameLayout.LayoutParams(-1, -1));
            home.ufSky.onSun = () -> { if (lastCols != null) inkApply(lastCols); };   // the sun moved to another app: the words over it choose again
        }
        // brand and ☰
        List<View> nav = home.skRow();
        String name = home.homeName();
        if (Ui.pack.slot("brand").show && !name.isEmpty()) {
            TextView b = home.skText(20, 0xBFF7F1E8, Ui.sans300);
            b.setText(name.toUpperCase(L.locale()));
            b.setLetterSpacing(.5f);
            b.setPadding(Ui.px(10), 0, 0, 0);   // the tracking after the last letter, mirrored: the word stays centred
            home.main.addView(veilAround(inkAdd(b, 70), 70, 70, 12, 4.5), home.at(TC, 0, 58 - 12, 0, 0));
        }
        // the daylight arc
        dayArc = new Ufuk.DayArc(home);
        home.main.addView(dayArc, home.box(300, 150, TL, 110, 130, 0, 0));
        // the weather, no card
        LinearLayout wx = new LinearLayout(home);
        wx.setOrientation(LinearLayout.VERTICAL);
        wx.setGravity(Gravity.END);
        tempText = home.skText(64, Ufuk.CREAM, Ui.textWeight(home, 200));
        tempText.setText("--°");
        inkAdd(tempText, 250);   // the weather block decides as one
        wx.addView(tempText, new LinearLayout.LayoutParams(-2, -2));
        descText = home.skText(20, 0xBFF7F1E8, Ui.sans500);
        descText.setLetterSpacing(.2f);
        inkAdd(descText, 240);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Ui.px(6);
        wx.addView(descText, dl);
        foreRow = new LinearLayout(home);
        foreRow.setGravity(Gravity.END);
        for (int i = 0; i < 3; i++) {
            LinearLayout col = new LinearLayout(home);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.END);
            TextView d = home.skText(18, 0xCCF7F1E8, Ui.sans500);
            d.setText("--");
            inkAdd(d, 250);
            col.addView(d, new LinearLayout.LayoutParams(-2, -2));   // its own width: "Tomorrow" was cut to the width of "16°"
            TextView v = home.skText(26, 0xCCF7F1E8, Ui.sans300);
            v.setText("--°");
            inkAdd(v, 250);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
            vl.topMargin = Ui.px(4);
            col.addView(v, vl);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) cl.leftMargin = Ui.px(34);
            foreRow.addView(col, cl);
        }
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
        fl.topMargin = Ui.px(18);
        wx.addView(foreRow, fl);
        wx.setPadding(Ui.px(90), Ui.px(30), Ui.px(90), Ui.px(30));   // room for the veil to fade out (60 left the last forecast at its edge)
        veilWords.add(new Object[]{wx, 250f, 7.5});   // 6.0 measured 4.1:1 at dusk: the glow lightens the drawn sky
        home.main.addView(wx, home.at(TR, 0, 150 - 12 - 30, 110 - 90, 0));
        foreAt = 0;
        if (!home.weatherText.isEmpty()) weatherFill();
        // music, two quiet lines under the weather
        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            musicCard = new MusicCard(home, MusicCard.UFUK);
            home.main.addView(musicCard, home.box(560, -2, TL, 1920 - 110 - 560, 392, 0, 0));
            final MusicCard mc = musicCard;
            if (home.ufSky != null) home.ufSky.playing = mc::playing;
        }
        // the clock rests on the horizon
        TextView clk = home.makeClock(210, Ui.clockBold);
        clk.setLetterSpacing(.06f);
        clk.setTextColor(Ufuk.CREAM);
        clk.setShadowLayer(Ui.px(40), 0, 0, 0x59FFBE82);
        home.main.addView(inkAdd(clk, 410, 590), home.at(TC, 0, 372, 0, 0));   // the digits run from ~410 to ~590
        TextView dt = home.makeDate(22, .38f);
        dt.setTypeface(Ui.sans500);   // 300 was too thin on the bright horizon of a morning sky
        dt.setTextColor(0xD9FFE2C2);
        dt.setShadowLayer(Ui.px(12), 0, Ui.px(1), 0xCC140A1E);
        dt.setPadding(Ui.px(8), 0, 0, 0);
        home.main.addView(veilAround(inkAdd(dt, 625), 625, 80, 14, 6.0), home.at(TC, 0, 610 - 14, 0, 0));
        // the apps, floating on the sea
        List<View> apps = new ArrayList<>();
        appRow = new LinearLayout(home);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        int max = Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 5;
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final Ufuk.Buoy b = new Ufuk.Buoy(home, pkg, label, icon);
            b.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(b, pkg, label);
            b.setTag(R.id.sedir_pkg, pkg);
            b.onFocused = () -> { lastBuoy = b; sunTo(b); };
            b.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Ufuk.Buoy.W), Ui.px(Ufuk.Buoy.H));
            if (j > 0) lp.leftMargin = Ui.px(58);
            appRow.addView(b, lp);
            apps.add(b);
            home.skStops.add(b);
        }
        home.actionRow = appRow;   // focusFirstCard starts here
        home.main.addView(appRow, home.box(-2, Ufuk.Buoy.H, TC, 0, 738, 0, 0));
        // the dock on the water
        List<View> bar = buildDock();
        home.skRows.add(apps);
        home.skRows.add(bar);
        updateSky(false);
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            if (lastCols != null) inkApply(lastCols);   // laid out now: the words know where they are against the sun
            View f = home.getCurrentFocus();
            if (f instanceof Ufuk.Buoy) sunTo(f);
            else if (!apps.isEmpty()) sunTo(apps.get(0));
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** The sun comes over this app: its centre from the layout (not the animation), on the 1920 canvas. */
    void sunTo(View b) {
        if (home.ufSky == null || appRow == null || b.getWidth() == 0) return;
        home.ufSky.setApp((appRow.getLeft() + b.getLeft() + b.getWidth() / 2f) / Ui.s);
    }

    /** The dock: thin-line keys with their names, no boxes; a faint light line above, dividers between groups. */
    List<View> buildDock() {
        List<View> bar = new ArrayList<>();
        home.main.addView(Ufuk.dockLine(home), home.box(-1, 1, Gravity.TOP | Gravity.START, 200, 944, 200, 0));
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = home.features();
        boolean gap = false;
        for (String id : home.dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Ufuk.Key.W), Ui.px(Ufuk.Key.H));
            if (gap) {
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, Ui.px(1)), Ui.px(44));
                sl.leftMargin = sl.rightMargin = Ui.px(14);
                sl.topMargin = Ui.px(18);
                row.addView(Ufuk.divider(home), sl);
                gap = false;
            } else if (row.getChildCount() > 0) kl.leftMargin = Ui.px(6);
            Ufuk.Key k = new Ufuk.Key(home, ft.id, ft.icon, ft.label());
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(MainActivity.chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) lastKey = v; }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastBuoy != null && lastBuoy.isAttachedToWindow()) {
                    lastBuoy.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(k, kl);
            home.skStop(bar, k);
        }
        home.dock = row;   // the adb hook "focus dock:N" counts its keys
        home.main.addView(row, home.box(-2, Ufuk.Key.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 952, 0, 0));
        return bar;
    }

    /** Today's sunrise and sunset {rise, set} in local home.hours, for where the TV is (or a fallback place). */
    float[] sunHours() {
        double lat = Weather.lat, lon = Weather.lon;
        if (!Double.isNaN(lat)) home.prefs.edit().putFloat("sun_lat", (float) lat).putFloat("sun_lon", (float) lon).apply();
        else if (home.prefs.contains("sun_lat")) { lat = home.prefs.getFloat("sun_lat", 0); lon = home.prefs.getFloat("sun_lon", 0); }
        Calendar c = Calendar.getInstance();
        double tz = java.util.TimeZone.getDefault().getOffset(c.getTimeInMillis()) / 3_600_000.0;
        if (Double.isNaN(lat)) { double[] p = Gunes.fallbackPlace(tz); lat = p[0]; lon = p[1]; }
        double[] rs = Gunes.riseSet(c.get(Calendar.DAY_OF_YEAR), lat, lon, tz);
        return new float[]{(float) rs[0], (float) rs[1]};
    }

    static float hourNow() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f + c.get(Calendar.SECOND) / 3600f;
    }

    /** Paints the sky for the chosen mode (live = the real hour) and moves the arc's sun to the real hour. */
    void updateSky(boolean glide) {
        if (home.ufSky == null) return;
        float[] rs = sunHours();
        float now = hourNow();
        String mode = home.ufPreviewMode != null ? home.ufPreviewMode : home.prefs.getString("sky_mode", "live");
        float sh = Gunes.skyHour(mode, now, rs[0], rs[1]);
        home.ufSky.setHour(sh, rs[0], rs[1], glide);
        inkApply(Gunes.colours(sh, rs[0], rs[1]));
        if (dayArc != null) dayArc.set(rs[0], rs[1], now);
    }

    /** Weather written on the sky: the temperature, the state and the city, the next three days. */
    void weatherFill() {
        if (tempText == null || home.weatherText.isEmpty()) return;
        tempText.setText(home.wxTemp());
        descText.setText(home.wxDesc().replace("  ", " ").toUpperCase(L.locale()));
        if (foreRow == null) return;
        if (lastFore != null) foreFill(foreRow, lastFore);   // a rebuilt row (sky change, theme) shows the forecast at once, not "--" until the next fetch
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        updateSky(true);   // the place may be known now: sunrise and sunset for it
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            android.util.Log.d("SedirHome", "ufuk forecast: " + (f == null ? "none" : f.length + " days"));
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { lastFore = f; if (foreRow != null) foreFill(foreRow, f); });
        });
    }

    private static String[][] lastFore;   // process-wide: each rebuild makes a new UfukHome

    private static void foreFill(LinearLayout fore, String[][] f) {
        for (int i = 0; i < 3 && i < fore.getChildCount() && i + 1 < f.length; i++) {
            LinearLayout col = (LinearLayout) fore.getChildAt(i);
            ((TextView) col.getChildAt(0)).setText(f[i + 1][0]);
            ((TextView) col.getChildAt(1)).setText(f[i + 1][1]);
        }
    }
}
