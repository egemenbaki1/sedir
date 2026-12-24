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
 * The Kaset (Mixtape) home (a boombox, a shelf of tapes, piano keys): its views and what fills them. Built by MainActivity when the theme's skeleton is "kaset". The scene itself stays a MainActivity field (ksScene): panels and the Background menu use it too.
 */
final class KasetHome {
    private final MainActivity home;

    KasetHome(MainActivity home) { this.home = home; }

    MusicCard music;
    View lastCase, lastKey;
    int focusIdx;
    volatile long foreAt;

    /**
     * Kaset: a boombox crowns the screen (radio dial = weather, drum counter = clock, tape door + VU + VFD = music),
     * a shelf of mixtape cases (the selected one turns its front to you), piano-type deck keys. All drawing lives in
     * Kaset.java; this only wires real data, focus and the features.
     */
    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        home.main.setClipChildren(false);
        home.ksScene = new Kaset.Scene(home);
        home.ksScene.setBody(home.prefs.getInt("kaset_body", 0));
        home.main.addView(home.ksScene, new FrameLayout.LayoutParams(-1, -1));
        home.ksScene.capL = new Kaset.Cap(home);
        home.ksScene.capR = new Kaset.Cap(home);
        home.main.addView(home.ksScene.capL, home.box(Kaset.Cap.W, Kaset.Cap.W, TL, 290 - Kaset.Cap.W / 2, 262 - Kaset.Cap.W / 2, 0, 0));
        home.main.addView(home.ksScene.capR, home.box(Kaset.Cap.W, Kaset.Cap.W, TL, 1630 - Kaset.Cap.W / 2, 262 - Kaset.Cap.W / 2, 0, 0));
        home.ksScene.counter = new Kaset.Counter(home);
        home.main.addView(home.ksScene.counter, home.box(Kaset.Counter.W, Kaset.Counter.H, TL, 500, 172, 0, 0));
        home.ksScene.door = new Kaset.Door(home);
        home.main.addView(home.ksScene.door, home.box(Kaset.Door.W, Kaset.Door.H, TL, 904, 172, 0, 0));
        home.ksScene.vu = new Kaset.Vu(home);
        home.main.addView(home.ksScene.vu, home.box(Kaset.Vu.W, Kaset.Vu.H, TL, 1224, 172, 0, 0));
        home.ksScene.vfd = new Kaset.Vfd(home);
        home.main.addView(home.ksScene.vfd, home.box(Kaset.Vfd.W, Kaset.Vfd.H, TL, 500, 418, 0, 0));

        List<View> nav = home.skRow();

        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            music = new MusicCard(home, MusicCard.PIKAP);   // headless tracker: the boombox draws the music
            music.onState = () -> {
                if (home.ksScene == null || music == null) return;
                Object[] n = home.nowPlaying(music);   // one player: the window's video when it is on
                boolean card = !home.tubeShown();
                home.ksScene.setTrack((Boolean) n[0], (String) n[1], (String) n[2], card ? music.trackPositionMs() : 0, card ? music.trackDurationMs() : 0);
            };
            music.onLists = home::openMusicPanel;
            home.main.addView(music, home.box(1, 1, TL, 0, 0, 0, 0));
            music.setAlpha(0f);
            music.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            music.onState.run();
        }

        // the shelf: 4 apps + All apps as mixtape cases
        List<View> apps = new ArrayList<>();
        LinearLayout shelfRow = new LinearLayout(home);
        shelfRow.setClipChildren(false);
        shelfRow.setClipToPadding(false);
        List<String[]> list = home.skAppList(Math.max(1, Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4)));
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        List<String> names = new ArrayList<>();
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            names.add(label);
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final Kaset.Case k = new Kaset.Case(home, idx, pkg, label, icon);
            k.edge = j == 0 ? -1 : j == list.size() - 1 ? 1 : 0;
            k.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(k, pkg, label);
            k.setTag(R.id.sedir_pkg, pkg);
            k.setOnFocusChangeListener((v, has) -> {
                if (!has) return;
                lastCase = k;
                focusIdx = idx;
                updateShelf(true);
            });
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            shelfRow.addView(k, new LinearLayout.LayoutParams(Ui.px(Kaset.Case.W), Ui.px(Kaset.Case.H)));
            home.ksScene.cases.add(k);
            apps.add(k);
            home.skStops.add(k);
        }
        home.actionRow = shelfRow;
        int n = list.size();
        home.main.addView(shelfRow, home.box(-2, Kaset.Case.H, TL, 960 - n * Kaset.Case.W / 2f, 480, 0, 0));
        home.ksScene.tags = new Kaset.Tags(home, names);
        home.main.addView(home.ksScene.tags, home.box(Kaset.Tags.W, Kaset.Tags.H, TL, 104 + (5 - n) * 150, 800, 0, 0));

        List<View> bar = buildDock();
        home.skRows.add(apps);
        home.skRows.add(bar);
        home.ksScene.setNight(home.ksNight());
        home.ksScene.setActive(home.resumed);
        if (!home.weatherText.isEmpty()) weatherFill();
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            updateShelf(true);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    void updateShelf(boolean onShelf) {
        if (home.ksScene == null) return;
        for (Kaset.Case k : home.ksScene.cases) k.applyPose(focusIdx, onShelf, true);
        if (home.ksScene.tags != null) home.ksScene.tags.setFocus(onShelf ? focusIdx : -1);
    }

    /** Nine piano-type deck keys in three groups: dim, sleep | alarm, today, music | clean, wall, theme, settings. */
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
            Kaset.Key key = new Kaset.Key(home, ft.id, ft.label());
            key.setOnClickListener(v -> ft.open.run());
            key.setOnFocusChangeListener(MainActivity.chain(key.getOnFocusChangeListener(), (v, has) -> {
                if (!has) return;
                lastKey = v;
                updateShelf(false);
            }));
            key.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastCase != null && lastCase.isAttachedToWindow()) {
                    lastCase.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Kaset.Key.W), Ui.px(Kaset.Key.H));
            if (gap) { lp.leftMargin = Ui.px(52); gap = false; }
            else if (row.getChildCount() > 0) lp.leftMargin = Ui.px(8);
            row.addView(key, lp);
            home.ksScene.keys.add(key);
            home.skStop(bar, key);
        }
        for (int i = 0; i < home.ksScene.keys.size(); i++) home.ksScene.keys.get(i).edge = i == 0 ? -1 : i == home.ksScene.keys.size() - 1 ? 1 : 0;
        home.dock = row;
        home.main.addView(row, home.box(-2, Kaset.Key.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 892, 0, 0));
        return bar;
    }

    void weatherFill() {
        if (home.ksScene == null || home.weatherText.isEmpty()) return;
        home.ksScene.setWeather(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Kaset.Scene sc = home.ksScene;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (home.ksScene == sc) sc.setDays(f); });
        });
    }
}
