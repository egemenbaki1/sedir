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
 * The Reaktör home (biomechanical cybernetic core): its views and what fills them. Built by MainActivity when the theme's skeleton is "reaktor".
 */
final class ReaktorHome {
    private final MainActivity home;

    ReaktorHome(MainActivity home) { this.home = home; }

    Reaktor.Scene scene;
    Reaktor.Weather weather;
    View lastApp, lastKey;
    volatile long foreAt;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lastApp = lastKey = null;
        foreAt = 0;

        scene = new Reaktor.Scene(home);
        scene.setVariant(home.prefs.getInt("reaktor_variant", 0));
        scene.setActive(home.resumed);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));
        final Reaktor.Scene sc = scene;
        ArtHud.Depth.follow(home, sc, sc::look);   // focus parallax

        // Top-right ☰
        List<View> nav = home.skRow();

        // Top-left: Clock + Date + Weather + Music
        TextView clk = home.makeClock(168, Reaktor.font(home, "spacegrotesk", 300));
        clk.setLetterSpacing(-.02f);
        clk.setTextColor(Reaktor.INK);
        clk.setIncludeFontPadding(false);
        home.main.addView(clk, home.at(TL, 96, 62, 0, 0));

        TextView dt = home.makeDate(22, .22f);
        dt.setTypeface(Reaktor.font(home, "jetbrainsmono", 400));
        dt.setTextColor(Reaktor.MUTED);
        home.main.addView(dt, home.at(TL, 100, 254, 0, 0));

        weather = new Reaktor.Weather(home);
        home.main.addView(weather, home.at(TL, 96, 314, 0, 0));
        if (!home.weatherText.isEmpty()) weatherFill();

        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            MusicCard mc = new MusicCard(home, MusicCard.SLIM);
            home.music = mc;
            home.main.addView(mc, home.box(720, 152, TL, 96, 456, 0, 0));
            scene.playing = mc::playing;
        }

        // Apps row (5 cards: 4 apps + All apps)
        List<View> apps = new ArrayList<>();
        LinearLayout appRow = new LinearLayout(home);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final Reaktor.AppCard card = new Reaktor.AppCard(home, pkg, label, icon);
            card.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(card, pkg, label);
            card.setTag(R.id.sedir_pkg, pkg);
            card.onFocused = () -> lastApp = card;
            card.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Reaktor.AppCard.W), Ui.px(Reaktor.AppCard.H));
            if (j > 0) lp.leftMargin = Ui.px(26);
            appRow.addView(card, lp);
            apps.add(card);
            home.skStops.add(card);
        }
        home.actionRow = appRow;
        home.main.addView(appRow, home.box(-2, Reaktor.AppCard.H, TL, 96, 668, 0, 0));

        // Bottom dock (9 keys in 3 groups)
        List<View> bar = new ArrayList<>();
        LinearLayout dockRow = new LinearLayout(home);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = home.features();
        boolean gap = false;
        for (String id : home.dockKeys()) {
            if (id.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Reaktor.DockKey.W), Ui.px(Reaktor.DockKey.H));
            if (gap) { kl.leftMargin = Ui.px(28); gap = false; }
            else if (dockRow.getChildCount() > 0) kl.leftMargin = Ui.px(10);
            Reaktor.DockKey k = new Reaktor.DockKey(home, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) home.sceneOption = () -> {
                    int next = (home.prefs.getInt("reaktor_variant", 0) + 1) % Reaktor.VARIANTS.length;
                    home.prefs.edit().putInt("reaktor_variant", next).apply();
                    if (scene != null) scene.setVariant(next);
                };
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener((v, has) -> { if (has) lastKey = v; });
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastApp != null && lastApp.isAttachedToWindow()) {
                    lastApp.requestFocus();
                    return true;
                }
                return false;
            });
            dockRow.addView(k, kl);
            home.skStop(bar, k);
        }
        home.dock = dockRow;
        home.main.addView(dockRow, home.box(-2, Reaktor.DockKey.H, TC, 0, 916, 0, 0));

        home.skRows.add(apps);
        home.skRows.add(bar);
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
            ArtHud.Depth.tell(home, home.getCurrentFocus(), sc::look);
        });
    }

    void weatherFill() {
        if (weather == null || home.weatherText.isEmpty()) return;
        weather.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Reaktor.Weather wx = weather;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (weather == wx) wx.setDays(f); });
        });
    }
}
