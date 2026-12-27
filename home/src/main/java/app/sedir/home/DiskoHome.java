package app.sedir.home;

import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The Disko home (a velvet curtain, a mirror ball, a lit glass dance floor, a lacquer step): its views and what fills
 * them. Built by MainActivity when the theme's skeleton is "disko"; the first theme moved out of MainActivity.
 */
final class DiskoHome {
    private final MainActivity home;

    DiskoHome(MainActivity home) { this.home = home; }

    Disko.Scene scene;
    Disko.Clock clock;
    Disko.Weather weather;
    Disko.Music musicView;
    MusicCard music;
    View lastApp, lastKey;
    long foreAt;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lastApp = lastKey = null;
        foreAt = 0;
        scene = new Disko.Scene(home, home.prefs.getInt("disko_variant", 0));
        scene.setActive(home.resumed);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        // chrome clock and date in the middle, weather on the right
        clock = new Disko.Clock(home);
        scene.addTint(clock);
        home.main.addView(clock, home.box(Disko.Clock.W, Disko.Clock.H, TL, Disko.Clock.X, Disko.Clock.Y, 0, 0));
        updateTime();
        weather = new Disko.Weather(home);
        scene.addTint(weather);
        home.main.addView(weather, home.box(Disko.Weather.W, Disko.Weather.H, TL, 1824 - Disko.Weather.W, 92, 0, 0));
        if (!home.weatherText.isEmpty()) weatherFill();

        // music top left: the mini floor, the track; a headless card follows the media session
        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            musicView = new Disko.Music(home, scene);
            scene.addTint(musicView);
            home.main.addView(musicView, home.box(Disko.Music.W, Disko.Music.H, TL, 96, 100, 0, 0));
            final MusicCard mc = new MusicCard(home, MusicCard.PIKAP);
            music = mc;
            mc.onLists = home::openMusicPanel;
            mc.onState = this::musicFill;
            home.main.addView(mc, home.box(1, 1, TL, 0, 0, 0, 0));
            mc.setAlpha(0f);
            scene.playing = mc::playing;
            scene.onBeat = this::musicFill;
        }

        // ☰ under the music: a chrome-ringed button
        List<View> nav = home.skRow();

        // apps: lenses on the front-row tiles (columns -2…2)
        List<View> apps = new ArrayList<>();
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        int n = Math.min(5, list.size());
        int[] cols = Disko.appCols(n);
        scene.setAppCount(n);
        float pitch = Disko.tileCx(0, 1) - Disko.tileCx(0, 0);
        for (int j = 0; j < n; j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final Disko.App a = new Disko.App(home, pkg, label, icon);
            a.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(a, pkg, label);
            a.setTag(R.id.sedir_pkg, pkg);
            a.onFocused = () -> { lastApp = a; if (scene != null) scene.focusApp(idx); };
            a.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Disko.App.W), Ui.px(Disko.App.H));
            if (j > 0) lp.leftMargin = Math.round((pitch - Disko.App.W) * Ui.s);
            row.addView(a, lp);
            apps.add(a);
            home.skStops.add(a);
        }
        home.actionRow = row;
        home.main.addView(row, home.box(-2, Disko.App.H, TL, Disko.tileCx(0, cols[0]) - Disko.App.W / 2f, Disko.APP_TOP - 40, 0, 0));

        // the dock: lacquer tiles sunk in the step, 2 · 3 · 4 with chrome separators
        List<View> bar = new ArrayList<>();
        final LinearLayout dockRow = new LinearLayout(home);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = home.features();
        boolean gap = false;
        int group = 0;
        for (String id : home.dockKeys()) {
            if (id.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if (gap) {
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, Ui.px(2)), Ui.px(52));
                sl.leftMargin = sl.rightMargin = Ui.px(12);
                sl.topMargin = Ui.px(28);
                dockRow.addView(Disko.separator(home), sl);
                group++;
                gap = false;
            }
            final Disko.Key k = new Disko.Key(home, ft.id, ft.label(), group);
            scene.addTint(k);
            if ("wall".equals(ft.id)) home.sceneOption = () -> cycleVariant();
            k.setOnClickListener(v -> ft.open.run());
            k.onFocused = () -> {
                lastKey = k;
                if (scene != null) scene.focusKey((dockRow.getLeft() + k.getLeft() + k.getWidth() / 2f) / Ui.s);
            };
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastApp != null && lastApp.isAttachedToWindow()) {
                    lastApp.requestFocus();
                    return true;
                }
                return false;
            });
            dockRow.addView(k, new LinearLayout.LayoutParams(Ui.px(Disko.Key.W), Ui.px(Disko.Key.H)));
            home.skStop(bar, k);
        }
        home.dock = dockRow;
        home.main.addView(dockRow, home.box(-2, Disko.Key.H, TC, 0, 924, 0, 0));

        home.skRows.add(apps);
        home.skRows.add(bar);
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if (!apps.isEmpty() && (f == null || !home.skStops.contains(f))) apps.get(0).requestFocus();
        });
    }

    /** The Background key: the floor and velvet colours (Gün batımı, Gece mavisi, Altın çağ, Kadife), kept. */
    void cycleVariant() {
        int next = (home.prefs.getInt("disko_variant", 0) + 1) % Disko.VARIANTS;
        home.prefs.edit().putInt("disko_variant", next).apply();
        if (scene != null) scene.setVariant(next);
    }

    void updateTime() {
        if (clock == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        clock.set(h, c.get(Calendar.MINUTE), (MainActivity.DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " · " + c.get(Calendar.DAY_OF_MONTH) + " " + MainActivity.MONTHS[c.get(Calendar.MONTH)]).toUpperCase(L.locale()));
        if (scene != null) scene.setHour(h);
    }

    void musicFill() {
        if (musicView == null || scene == null) return;
        boolean play = scene.isPlaying();
        if (play && music != null && music.playing()) musicView.setTrack(true, music.trackTitle(), music.trackArtist());
        else if (play) musicView.setTrack(true, "Kadife Gece", "Sedef Orkestrası");   // adb demo only (--es diskostate play): an invented track
        else musicView.setTrack(false, "", "");
        musicView.invalidate();
    }

    void weatherFill() {
        if (weather == null || home.weatherText.isEmpty()) return;
        weather.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Disko.Weather wx = weather;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (weather == wx) wx.setDays(f); });
        });
    }
}
