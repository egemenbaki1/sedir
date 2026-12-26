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
 * The Pikap (Turntable) home (record crate, deck, cue pads): its views and what fills them. Built by MainActivity when the theme's skeleton is "pikap".
 */
final class PikapHome {
    private final MainActivity home;

    PikapHome(MainActivity home) { this.home = home; }

    Pikap.Scene scene;
    Pikap.Weather weather;
    MusicCard music;
    LinearLayout appRow;
    final List<Pikap.Sleeve> sleeves = new ArrayList<>();
    Pikap.Sleeve lastSleeve;
    View lastPad;
    int focusIdx;
    volatile long foreAt;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        scene = new Pikap.Scene(home);
        scene.setLamp(home.prefs.getInt("pikap_lamp", 0));
        scene.setNight(Plak.night(home.prefs.getString("pikap_night", "auto"), Calendar.getInstance().get(Calendar.HOUR_OF_DAY)));
        scene.setActive(home.resumed);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        List<View> nav = home.skRow();

        TextView clk = home.makeClock(150, Pikap.font(home, "spacegrotesk", 300));
        clk.setTextColor(Pikap.BONE);
        home.main.addView(clk, home.at(TL, 96, 68, 0, 0));

        TextView dt = home.makeDate(18, .28f);
        dt.setTypeface(Pikap.font(home, "jetbrainsmono", 400));
        dt.setTextColor(Pikap.MUTED);
        home.main.addView(dt, home.at(TL, 96, 228, 0, 0));

        weather = new Pikap.Weather(home);
        home.main.addView(weather, home.at(TR, 0, 54, 184, 0));
        foreAt = 0;
        if (!home.weatherText.isEmpty()) weatherFill();

        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            music = new MusicCard(home, MusicCard.PIKAP);
            music.onState = () -> {
                if (scene != null && music != null) {
                    Object[] n = home.nowPlaying(music);   // one player: the window's video when it is on
                    scene.setTrackState((Boolean) n[0], (String) n[1], (String) n[2], (Long) n[3], (Long) n[4]);
                }
            };
            music.onLists = home::openMusicPanel;
            home.main.addView(music, home.box(1, 1, TL, 0, 0, 0, 0));
            music.setAlpha(0f);
            music.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            scene.isPlaying = () -> (Boolean) home.nowPlaying(music)[0];
            music.onState.run();
        }

        // 5 apps + All apps record sleeves in the walnut crate
        List<View> apps = new ArrayList<>();
        appRow = new LinearLayout(home);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        List<String[]> list = home.skAppList(5);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        String[] names = new String[list.size()];
        float[] centers = new float[list.size()];
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            names[j] = label;
            centers[j] = 96 + 113 + j * 190f;
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final Pikap.Sleeve s = new Pikap.Sleeve(home, idx, pkg, label, icon);
            s.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(s, pkg, label);
            s.setTag(R.id.sedir_pkg, pkg);
            s.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    lastSleeve = s;
                    focusIdx = idx;
                    updateSleeves(true, true);
                } else home.main.post(() -> {   // focus left the crate for the window or the weather: the crate lets go of its pick, so one place is lit
                    if (!(home.getCurrentFocus() instanceof Pikap.Sleeve)) updateSleeves(false, true);
                });
            });
            s.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastPad != null && lastPad.isAttachedToWindow()) {
                    lastPad.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Pikap.Sleeve.W), Ui.px(Pikap.Sleeve.H));
            if (j > 0) lp.leftMargin = Ui.px(-36);
            appRow.addView(s, lp);
            sleeves.add(s);
            apps.add(s);
            home.skStops.add(s);
        }
        scene.setCrateApps(names, centers);
        home.actionRow = appRow;
        home.main.addView(appRow, home.box(-2, Pikap.Sleeve.H, TL, 96, 408, 0, 0));

        // 9 cue pads: dim, sleep | alarm, today, music | clean, wall, theme, settings
        List<View> bar = buildDock();
        home.skRows.add(apps);
        home.skRows.add(bar);
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            updateSleeves(true, false);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    void updateSleeves(boolean inCrate, boolean animate) {
        if (scene != null) scene.setCrateFocus(focusIdx, inCrate);
        for (Pikap.Sleeve s : sleeves) s.applyPose(focusIdx, inCrate, animate);
    }

    List<View> buildDock() {
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = home.features();
        int group = 0;
        boolean gap = false;
        for (String id : home.dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; group++; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            final int gCol = group == 0 ? Pikap.PAD_AMBER : group == 1 ? Pikap.PAD_CORAL : Pikap.PAD_SAND;
            Pikap.CuePad pad = new Pikap.CuePad(home, ft.id, ft.icon, ft.label(), gCol);
            if ("wall".equals(ft.id)) home.sceneOption = () -> {
                    int next = (Pikap.lampIdx + 1) % Plak.LAMPS.length;
                    home.prefs.edit().putInt("pikap_lamp", next).apply();
                    scene.setLamp(next);
                };
            pad.setOnClickListener(v -> ft.open.run());
            pad.setOnFocusChangeListener(MainActivity.chain(pad.getOnFocusChangeListener(), (v, has) -> {
                if (has) {
                    lastPad = v;
                    updateSleeves(false, true);
                }
            }));
            pad.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastSleeve != null && lastSleeve.isAttachedToWindow()) {
                    lastSleeve.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Pikap.CuePad.W), Ui.px(Pikap.CuePad.H));
            if (gap) { lp.leftMargin = Ui.px(28); gap = false; }
            else if (row.getChildCount() > 0) lp.leftMargin = Ui.px(12);
            row.addView(pad, lp);
            home.skStop(bar, pad);
        }
        home.dock = row;
        home.main.addView(row, home.box(-2, Pikap.CuePad.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 884, 0, 0));
        return bar;
    }

    void weatherFill() {
        if (weather == null || home.weatherText.isEmpty()) return;
        weather.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Pikap.Weather wv = weather;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (weather == wv) wv.setDays(f); });
        });
    }
}
