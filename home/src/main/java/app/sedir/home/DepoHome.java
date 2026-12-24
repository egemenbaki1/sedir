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
 * The Depo home (concrete wall, steel rail, spotlights, fusebox): its views and what fills them. Built by MainActivity when the theme's skeleton is "depo".
 */
final class DepoHome {
    private final MainActivity home;

    DepoHome(MainActivity home) { this.home = home; }

    Depo.Scene scene;
    Depo.Weather weather;
    MusicCard music;
    LinearLayout appRow;
    View lastApp, lastKey;
    long foreAt;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        lastApp = lastKey = null;
        scene = new Depo.Scene(home);
        scene.setWall(home.prefs.getInt("depo_wall", Depo.WALL_BETON));
        scene.setActive(home.resumed);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        // Top-left: stencil clock + date
        TextView clk = home.makeClock(262, Depo.font(home, "bigshoulders", 800));
        clk.setLetterSpacing(-.02f);
        clk.setTextColor(Depo.PAINT);
        clk.setIncludeFontPadding(false);
        home.main.addView(clk, home.at(TL, 104, 46, 0, 0));
        TextView dt = home.makeDate(34, .18f);
        dt.setTypeface(Depo.font(home, "bigshoulders", 700));
        dt.setTextColor(Depo.MUTED);
        home.main.addView(dt, home.at(TL, 108, 308, 0, 0));

        // Top-center: music readout under the red caged lamp
        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            music = new MusicCard(home, MusicCard.DEPO);
            home.main.addView(music, home.box(600, -2, TC, 0, 224, 0, 0));
            final MusicCard mc = music;
            scene.playing = mc::playing;
        }

        // Top-right: ☰ steel button + stencil weather
        List<View> nav = home.skRow();

        weather = new Depo.Weather(home);
        home.main.addView(weather, home.at(TR, 0, 108, 112, 0));
        foreAt = 0;
        if (!home.weatherText.isEmpty()) weatherFill();

        // Stage: max 5 apps (4 + All apps) as cast-metal plates under hanging spotlights
        List<View> apps = new ArrayList<>();
        appRow = new LinearLayout(home);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        int max = Math.min(5, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final Depo.AppPlate plate = new Depo.AppPlate(home, pkg, label, icon);
            plate.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(plate, pkg, label);
            plate.setTag(R.id.sedir_pkg, pkg);
            // the plate's place now: the Continue card can arrive later at the front and shift the row
            plate.onFocused = () -> { lastApp = plate; if (scene != null) { placeSpots(); scene.setApp(appRow.indexOfChild(plate)); } };
            plate.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Depo.AppPlate.W), Ui.px(Depo.AppPlate.H));
            if (j > 0) lp.leftMargin = Ui.px(32);
            appRow.addView(plate, lp);
            apps.add(plate);
            home.skStops.add(plate);
        }
        home.actionRow = appRow;
        home.main.addView(appRow, home.box(-2, Depo.AppPlate.H, TC, 0, 560, 0, 0));

        // Fusebox dock: 9 breaker keys in 3 groups
        List<View> bar = buildDock();
        home.skRows.add(apps);
        home.skRows.add(bar);
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            placeSpots();
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** The spotlights hang over the plates where they are now. */
    void placeSpots() {
        if (scene == null || appRow == null || appRow.getChildCount() == 0) return;
        float[] xs = new float[appRow.getChildCount()];
        for (int i = 0; i < xs.length; i++) {
            View ch = appRow.getChildAt(i);
            xs[i] = (appRow.getLeft() + ch.getLeft() + ch.getWidth() / 2f) / Ui.s;
        }
        scene.setAppXs(xs);
    }

    List<View> buildDock() {
        List<View> bar = new ArrayList<>();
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
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Depo.BreakerKey.W), Ui.px(Depo.BreakerKey.H));
            if (gap) { kl.leftMargin = Ui.px(24); gap = false; }
            else if (row.getChildCount() > 0) kl.leftMargin = Ui.px(8);
            Depo.BreakerKey k = new Depo.BreakerKey(home, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) home.sceneOption = () -> cycleWall();
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(MainActivity.chain(k.getOnFocusChangeListener(), (v, has) -> {
                if (has) {
                    lastKey = v;
                    if (scene != null) scene.setZone(1);
                }
            }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastApp != null && lastApp.isAttachedToWindow()) {
                    lastApp.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(k, kl);
            home.skStop(bar, k);
        }
        home.dock = row;
        home.main.addView(row, home.box(-2, Depo.BreakerKey.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 910, 0, 0));
        return bar;
    }

    void cycleWall() {
        int next = (home.prefs.getInt("depo_wall", Depo.WALL_BETON) + 1) % 3;
        home.prefs.edit().putInt("depo_wall", next).apply();
        if (scene != null) scene.setWall(next);
    }

    void weatherFill() {
        if (weather == null || home.weatherText.isEmpty()) return;
        weather.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Depo.Weather wx = weather;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (weather == wx) wx.setDays(f); });
        });
    }
}
