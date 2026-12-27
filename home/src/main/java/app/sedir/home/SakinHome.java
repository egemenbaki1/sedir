package app.sedir.home;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Sakin: the calm home (the home name, a big clock with the date and weather, music, one quiet row of apps) and its scene variants Editorial, HUD, Aurora and Pillar. Built by MainActivity for the "sakin" skeleton.
 */
final class SakinHome {
    private final MainActivity home;

    SakinHome(MainActivity home) { this.home = home; }

    /** Sakin: the home name at the top, a big clock with the date and weather, home.music, one quiet row of apps. */
    void build() {
        String sc = Ui.pack.slot("scene").style;
        if ("editorial".equals(sc)) { editorial(); return; }
        if ("hud".equals(sc)) { hud(); return; }
        if ("aurora".equals(sc)) { aurora(); return; }
        if ("pillar".equals(sc)) { pillar(); return; }
        if ("kolay".equals(sc)) { kolay(); return; }
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        List<View> nav = home.skRow();
        ThemePack.Slot bs = Ui.pack.slot("brand");
        String name = home.homeName();
        if (bs.show && !name.isEmpty()) {
            TextView b = home.skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans600);
            b.setText(name.toUpperCase(L.locale()));
            b.setLetterSpacing(.42f);
            home.main.addView(b, home.at(Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 66, 0, 0));
        }
        // the clock, the date and one line of weather, centred
        int[] cz = Skeletons.zone("sakin", "center");
        ThemePack.Slot cs = Ui.pack.slot("clock");
        float size = "s".equals(cs.size) ? 120 : "m".equals(cs.size) ? 160 : 200;
        LinearLayout col = new LinearLayout(home);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        if (cs.show) {
            TextView clk = home.makeClock(size, Ui.clockBold);
            clk.setTextColor(Ui.INK);
            clk.setIncludeFontPadding(false);
            col.addView(clk, new LinearLayout.LayoutParams(-2, -2));
            TextView dt = home.makeDate(size * .13f, .06f);
            dt.setTypeface(Ui.sans300);
            dt.setTextColor(Ui.INK_DIM | 0xFF000000);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
            dlp.topMargin = Ui.px(4);
            col.addView(dt, dlp);
        }
        if (Ui.pack.slot("weather").show) {
            LinearLayout wl = new LinearLayout(home);
            wl.setGravity(Gravity.CENTER_VERTICAL);
            home.hkWx = new Heykel.Icon(home, Heykel.MOONCLOUD, Ui.INK);
            wl.addView(home.hkWx, new LinearLayout.LayoutParams(Ui.px(34), Ui.px(30)));
            home.hkTemp = home.skText(24, Ui.INK, Ui.sans500);
            home.hkTemp.setText("--°C");
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.leftMargin = Ui.px(12);
            wl.addView(home.hkTemp, tl);
            home.hkDesc = home.skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans300);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
            dl.leftMargin = Ui.px(16);
            wl.addView(home.hkDesc, dl);
            home.hkCity = home.skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans300);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.leftMargin = Ui.px(16);
            wl.addView(home.hkCity, cl);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
            wlp.topMargin = Ui.px(18);
            col.addView(wl, wlp);
            if (!home.weatherText.isEmpty()) home.skWeatherFill();
        }
        home.main.addView(col, home.box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, cz[1] - 122, 0, 0));
        List<View> mid = home.skRow();
        if (Ui.pack.slot("music").show) home.addMusic(MusicCard.SLIM, home.box(840, 162, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 540, 0, 0));
        List<View> apps = home.skApps();
        home.skRows.add(apps);
        home.skRows.add(home.skDock());
        home.main.post(() -> {
            if (home.music != null) for (View k : home.music.keys()) { mid.add(k); home.skStops.add(k); }
            Skeletons.link(home.skRows);
            // after a theme switch the old focused view is gone: start on the first app so the focus is never invisible
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Common header helper for bespoke Sakin art scenes (brand + menu). */
    void skSceneHeader(int brandGravity, int brandLeftMargin, int brandTopMargin) {
        List<View> nav = home.skRow();
        ThemePack.Slot bs = Ui.pack.slot("brand");
        String name = home.homeName();
        if (bs.show && !name.isEmpty()) {
            TextView b = home.skText(20, Ui.INK_DIM | 0xFF000000, Ui.sans600);
            b.setText(name.toUpperCase(L.locale()));
            b.setLetterSpacing(.42f);
            home.main.addView(b, home.at(brandGravity, brandLeftMargin, brandTopMargin, 0, 0));
        }
    }

    /** Compact single-line weather widget for bespoke scenes. */
    LinearLayout skCompactWeather() {
        LinearLayout wl = new LinearLayout(home);
        wl.setGravity(Gravity.CENTER_VERTICAL);
        home.hkWx = new Heykel.Icon(home, Heykel.MOONCLOUD, Ui.INK);
        wl.addView(home.hkWx, new LinearLayout.LayoutParams(Ui.px(32), Ui.px(28)));
        home.hkTemp = home.skText(24, Ui.INK, Ui.sans500);
        home.hkTemp.setText("--°C");
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.leftMargin = Ui.px(10);
        wl.addView(home.hkTemp, tl);
        home.hkDesc = home.skText(20, Ui.INK_DIM | 0xFF000000, Ui.sans300);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.leftMargin = Ui.px(14);
        wl.addView(home.hkDesc, dl);
        home.hkCity = home.skText(20, Ui.INK_DIM | 0xFF000000, Ui.sans300);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = Ui.px(14);
        wl.addView(home.hkCity, cl);
        if (!home.weatherText.isEmpty()) home.skWeatherFill();
        return wl;
    }

    /**
     * Renders custom borderless app controls ("medallion", "prism", or "row") so each
     * signature theme has distinct icon geometry instead of generic 232x128 boxes.
     */
    List<View> skBespokeApps(String style, int max, int x, int y, int gravity) {
        List<View> out = new ArrayList<>();
        boolean vertical = "row".equals(style);
        home.actionRow = new LinearLayout(home);
        home.actionRow.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        home.actionRow.setClipChildren(false);
        home.actionRow.setClipToPadding(false);
        List<String[]> list = home.skAppList(max > 0 ? max : 5);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            View item = buildBespokeAppItem(style, pkg, label);
            item.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(item, pkg, label);
            item.setTag(R.id.sedir_pkg, pkg);
            LinearLayout.LayoutParams lp = vertical
                    ? new LinearLayout.LayoutParams(Ui.px(428), Ui.px(64))
                    : new LinearLayout.LayoutParams(-2, -2);
            if (j > 0) {
                if (vertical) lp.topMargin = Ui.px(12);
                else lp.leftMargin = Ui.px("prism".equals(style) ? 26 : 34);
            }
            home.actionRow.addView(item, lp);
            out.add(item);
            home.skStops.add(item);
        }
        home.main.addView(home.actionRow, home.box(-2, -2, gravity, x, y, 0, 0));
        return out;
    }

    View buildBespokeAppItem(String style, String pkg, String label) {
        if ("row".equals(style)) {
            LinearLayout row = new LinearLayout(home);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setFocusable(true);
            row.setFocusableInTouchMode(true);
            row.setPadding(Ui.px(18), Ui.px(8), Ui.px(18), Ui.px(8));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(Ui.px(14));
            bg.setColor(0x38000000);
            bg.setStroke(Ui.px(1), 0x26FFFFFF);
            row.setBackground(bg);
            View ic;
            if (pkg == null) ic = PackIcons.dockIcon(home, Ui.pack, "apps", Heykel.GRID, Ui.INK);
            else {
                android.widget.ImageView iv = new android.widget.ImageView(home);
                PackIcons.bindAppIcon(iv, home, Ui.pack, pkg);
                ic = iv;
            }
            row.addView(ic, new LinearLayout.LayoutParams(Ui.px(36), Ui.px(36)));
            TextView tv = home.skText(19, Ui.INK, Ui.sans500);
            tv.setSingleLine(true);
            tv.setText(label);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.leftMargin = Ui.px(18);
            row.addView(tv, tlp);
            row.setOnFocusChangeListener((v, has) -> {
                bg.setColor(has ? 0x661C120E : 0x38000000);
                bg.setStroke(Ui.px(has ? 2 : 1), has ? Ui.FOCUS : 0x26FFFFFF);
                v.animate().scaleX(has ? 1.03f : 1f).scaleY(has ? 1.03f : 1f).setDuration(160).start();
            });
            return row;
        }
        if ("prism".equals(style)) {
            LinearLayout box = new LinearLayout(home);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setFocusable(true);
            box.setFocusableInTouchMode(true);
            box.setPadding(Ui.px(14), Ui.px(12), Ui.px(14), Ui.px(8));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(Ui.px(10));
            bg.setColor(0x6608051A);
            bg.setStroke(Ui.px(1), 0x383CF2FF);
            box.setBackground(bg);
            View ic;
            if (pkg == null) ic = PackIcons.dockIcon(home, Ui.pack, "apps", Heykel.GRID, Ui.INK);
            else {
                android.widget.ImageView iv = new android.widget.ImageView(home);
                PackIcons.bindAppIcon(iv, home, Ui.pack, pkg);
                ic = iv;
            }
            box.addView(ic, new LinearLayout.LayoutParams(Ui.px(52), Ui.px(52)));
            TextView tv = home.skText(16, Ui.INK, Ui.sans500);
            tv.setSingleLine(true);
            tv.setText(label);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.topMargin = Ui.px(10);
            box.addView(tv, tlp);
            View bar = new View(home);
            bar.setBackgroundColor(Ui.FOCUS);
            bar.setAlpha(0f);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.px(64), Ui.px(3));
            blp.topMargin = Ui.px(8);
            box.addView(bar, blp);
            box.setOnFocusChangeListener((v, has) -> {
                bg.setColor(has ? 0x99120A2E : 0x6608051A);
                bg.setStroke(Ui.px(has ? 2 : 1), has ? Ui.FOCUS : 0x383CF2FF);
                bar.animate().alpha(has ? 1f : 0f).setDuration(140).start();
                v.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f).setDuration(160).start();
            });
            return box;
        }
        // "medallion": circular floating seal icon with label below
        LinearLayout col = new LinearLayout(home);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setFocusable(true);
        col.setFocusableInTouchMode(true);
        col.setClipChildren(false);
        FrameLayout disc = new FrameLayout(home);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor((Ui.PANEL & 0x00FFFFFF) | 0x88000000);
        bg.setStroke(Ui.px(1), 0x44FFFFFF);
        disc.setBackground(bg);
        View ic;
        if (pkg == null) ic = PackIcons.dockIcon(home, Ui.pack, "apps", Heykel.GRID, Ui.INK);
        else {
            android.widget.ImageView iv = new android.widget.ImageView(home);
            PackIcons.bindAppIcon(iv, home, Ui.pack, pkg);
            ic = iv;
        }
        disc.addView(ic, new FrameLayout.LayoutParams(Ui.px(50), Ui.px(50), Gravity.CENTER));
        col.addView(disc, new LinearLayout.LayoutParams(Ui.px(96), Ui.px(96)));
        TextView tv = home.skText(16, Ui.INK, Ui.sans500);
        tv.setSingleLine(true);
        tv.setText(label);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.topMargin = Ui.px(10);
        col.addView(tv, tlp);
        col.setOnFocusChangeListener((v, has) -> {
            bg.setStroke(Ui.px(has ? 3 : 1), has ? Ui.FOCUS : 0x44FFFFFF);
            v.animate().scaleX(has ? 1.09f : 1f).scaleY(has ? 1.09f : 1f).setDuration(160).start();
        });
        return col;
    }

    /** Hat ve Varak: asymmetric editorial gallery (left-third serif clock, vertical gold hairline, right medallions). */
    void editorial() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(TL, 140, 58);
        LinearLayout left = new LinearLayout(home);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView clk = home.makeClock(186, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        left.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = home.makeDate(24, .08f);
        dt.setTypeface(Ui.sans300);
        dt.setTextColor(Ui.INK_DIM | 0xFF000000);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(8);
        left.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(26);
        left.addView(wx, wlp);
        home.main.addView(left, home.box(-2, -2, TL, 140, 260, 0, 0));
        // Vertical gold architectural hairline divider
        home.main.addView(home.skLine((Ui.ACCENT & 0x00FFFFFF) | 0x66000000), home.box(1, 560, TL, 740, 230, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(home, MusicCard.UFUK);
            home.music = mc;
            home.main.addView(mc, home.box(580, -2, TL, 1220, 250, 0, 0));
        }
        List<View> apps = skBespokeApps("medallion", Ui.pack.slot("apps").max, 820, 740, TL);
        home.skRows.add(apps);
        home.skRows.add(home.skDock());
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Gece Otobani: widescreen synthwave HUD (top/bottom neon rails, corner tabular clock, open center sun/road, bottom prism badges). */
    void hud() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 42);
        int railColor = (Ui.ACCENT & 0x00FFFFFF) | 0x4D000000;
        home.main.addView(home.skLine(railColor), home.box(1760, 1, TL, 80, 96, 0, 0));
        home.main.addView(home.skLine(railColor), home.box(1760, 1, TL, 80, 898, 0, 0));
        LinearLayout corner = new LinearLayout(home);
        corner.setOrientation(LinearLayout.VERTICAL);
        TextView clk = home.makeClock(112, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        corner.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = home.makeDate(19, .14f);
        dt.setTypeface(Ui.sans500);
        dt.setTextColor(Ui.ACCENT);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(4);
        corner.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(10);
        corner.addView(wx, wlp);
        home.main.addView(corner, home.box(-2, -2, TL, 96, 120, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(home, MusicCard.UFUK);
            home.music = mc;
            home.main.addView(mc, home.box(580, -2, TL, 1244, 132, 0, 0));
        }
        List<View> apps = skBespokeApps("prism", Ui.pack.slot("apps").max, 0, 722, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        home.skRows.add(apps);
        home.skRows.add(home.skDock());
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Kuzey Isiklari: Apple TV ambient layout (bottom-left bare clock, bottom-right home.music, top-center floating medallions, 75% open aurora sky). */
    void aurora() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(TL, 96, 52);
        List<View> apps = skBespokeApps("medallion", Ui.pack.slot("apps").max, 0, 88, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        home.skRows.add(apps);
        home.skRows.add(home.skDock());
        LinearLayout bl = new LinearLayout(home);
        bl.setOrientation(LinearLayout.VERTICAL);
        TextView clk = home.makeClock(148, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        bl.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = home.makeDate(22, .10f);
        dt.setTypeface(Ui.sans300);
        dt.setTextColor(Ui.INK_DIM | 0xFF000000);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(4);
        bl.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(14);
        bl.addView(wx, wlp);
        home.main.addView(bl, home.box(-2, -2, TL, 96, 605, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(home, MusicCard.UFUK);
            home.music = mc;
            home.main.addView(mc, home.box(560, -2, TL, 1264, 770, 0, 0));
        }
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Kapadokya Sabahi: right-side frosted limestone glass pillar (clock + home.music + vertical app list) + 70% open left balloon valley. */
    void pillar() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(TL, 96, 54);
        // Right architectural frosted stone pillar
        FrameLayout pillar = new FrameLayout(home);
        android.graphics.drawable.GradientDrawable pbg = new android.graphics.drawable.GradientDrawable();
        pbg.setCornerRadius(Ui.px(22));
        pbg.setColor((Ui.PANEL & 0x00FFFFFF) | 0xB8000000);
        pbg.setStroke(Ui.px(1), (Ui.ACCENT & 0x00FFFFFF) | 0x44000000);
        pillar.setBackground(pbg);
        home.main.addView(pillar, home.box(488, 932, TL, 1348, 74, 0, 0));
        LinearLayout head = new LinearLayout(home);
        head.setOrientation(LinearLayout.VERTICAL);
        TextView clk = home.makeClock(116, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        head.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = home.makeDate(19, .08f);
        dt.setTypeface(Ui.sans300);
        dt.setTextColor(Ui.INK_DIM | 0xFF000000);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(4);
        head.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(14);
        head.addView(wx, wlp);
        home.main.addView(head, home.box(-2, -2, TL, 1380, 128, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(home, MusicCard.UFUK);
            home.music = mc;
            home.main.addView(mc, home.box(428, -2, TL, 1380, 368, 0, 0));
        }
        List<View> apps = skBespokeApps("row", Ui.pack.slot("apps").max, 1378, 429, TL);
        home.skRows.add(apps);
        home.skRows.add(home.skDock());
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /**
     * Kolay (Easy): for low vision, older eyes and anyone who wants fewer things on the screen. Pure black, white
     * type at the largest sizes in Sedir, six big tiles in two rows (icon and name side by side), and focus as a
     * solid yellow tile with black words: the highest contrast a TV can show, readable from across the room.
     */
    void kolay() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        TextView clk = home.makeClock(170, Ui.clockBold);
        clk.setTextColor(0xFFFFFFFF);
        clk.setIncludeFontPadding(false);
        home.main.addView(clk, home.at(TC, 0, 36, 0, 0));
        TextView dt = home.makeDate(46, .02f);
        dt.setTypeface(Ui.sans600);
        dt.setTextColor(0xFFFFFFFF);
        home.main.addView(dt, home.at(TC, 0, 238, 0, 0));
        LinearLayout wx = skCompactWeather();
        home.hkWx.setLayoutParams(new LinearLayout.LayoutParams(Ui.px(56), Ui.px(48)));
        for (TextView t : new TextView[]{home.hkTemp, home.hkDesc, home.hkCity}) {
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(38));
            t.setTextColor(0xFFFFE14D);
            t.setTypeface(Ui.sans600);
        }
        home.main.addView(wx, home.at(TC, 0, 306, 0, 0));
        // the part of the day in words, top left (as day clocks for memory loss do): "Şimdi / öğleden sonra"
        LinearLayout dp = new LinearLayout(home);
        dp.setOrientation(LinearLayout.VERTICAL);
        TextView now = home.skText(36, 0xFFFFFFFF, Ui.sans600);
        now.setText(L.t("Şimdi", "Now"));
        now.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        dp.addView(now, new LinearLayout.LayoutParams(-2, -2));
        TextView part = home.skText(66, 0xFFFFE14D, Ui.sans700);
        part.setSingleLine(false);   // skText makes one scrolling line; a long translation wraps instead
        part.setMaxLines(2);
        part.setMaxWidth(Ui.px(600));
        part.setLineSpacing(0, .9f);
        part.setShadowLayer(0, 0, 0, 0);
        dp.addView(part, new LinearLayout.LayoutParams(-2, -2));
        home.dayPart = part;
        home.main.addView(dp, home.at(TL, 120, 84, 0, 0));
        List<String[]> list = home.skAppList(5);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        List<View> top = new ArrayList<>(), bottom = new ArrayList<>();
        int w = 520, h = 196, gap = 40, x0 = (1920 - 3 * w - 2 * gap) / 2;
        for (int j = 0; j < list.size() && j < 6; j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            View tile = kolayTile(pkg, label);
            tile.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(tile, pkg, label);
            tile.setTag(R.id.sedir_pkg, pkg);
            home.main.addView(tile, home.box(w, h, TL, x0 + (j % 3) * (w + gap), j < 3 ? 400 : 400 + h + 30, 0, 0));
            (j < 3 ? top : bottom).add(tile);
            home.skStops.add(tile);
        }
        home.skRows.add(top);
        if (!bottom.isEmpty()) home.skRows.add(bottom);
        home.skRows.add(home.skDock());
        home.main.post(() -> {   // the bottom bar's words large and white too
            if (home.skDockRow != null) kolayWords(home.skDockRow);
        });
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !top.isEmpty()) top.get(0).requestFocus();
        });
    }

    private static void kolayWords(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Math.max(t.getTextSize(), Ui.px(24)));
            t.setTextColor(0xFFFFFFFF);
            t.setTypeface(Ui.sans700);
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) kolayWords(((ViewGroup) v).getChildAt(i));
    }

    private View kolayTile(String pkg, String label) {
        LinearLayout t = new LinearLayout(home);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        t.setPadding(Ui.px(30), 0, Ui.px(24), 0);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(Ui.px(26));
        bg.setColor(0xFF1C1C1C);
        bg.setStroke(Ui.px(3), 0xFF5A5A5A);
        t.setBackground(bg);
        View ic;
        final View[] pair = new View[2];   // all apps: a white grid, and a black one on the yellow focus
        if (pkg == null) {
            FrameLayout two = new FrameLayout(home);
            pair[0] = new Heykel.Icon(home, Heykel.GRID, 0xFFFFFFFF);
            pair[1] = new Heykel.Icon(home, Heykel.GRID, 0xFF000000);
            pair[1].setVisibility(View.INVISIBLE);
            two.addView(pair[0], new FrameLayout.LayoutParams(-1, -1));
            two.addView(pair[1], new FrameLayout.LayoutParams(-1, -1));
            ic = two;
        } else {
            android.widget.ImageView iv = new android.widget.ImageView(home);
            PackIcons.bindAppIcon(iv, home, Ui.pack, pkg);
            ic = iv;
        }
        t.addView(ic, new LinearLayout.LayoutParams(Ui.px(112), Ui.px(112)));
        TextView name = home.skText(42, 0xFFFFFFFF, Ui.sans700);
        name.setText(label);
        name.setShadowLayer(0, 0, 0, 0);   // crisp edges on the yellow focus
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setLineSpacing(0, .92f);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1);
        nl.leftMargin = Ui.px(26);
        t.addView(name, nl);
        t.setContentDescription(label);
        t.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0xFFFFE14D : 0xFF1C1C1C);
            bg.setStroke(Ui.px(3), has ? 0xFFFFFFFF : 0xFF5A5A5A);
            name.setTextColor(has ? 0xFF000000 : 0xFFFFFFFF);
            if (pair[0] != null) { pair[0].setVisibility(has ? View.INVISIBLE : View.VISIBLE); pair[1].setVisibility(has ? View.VISIBLE : View.INVISIBLE); }
            v.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f).setDuration(140).start();
        });
        return t;
    }
}
