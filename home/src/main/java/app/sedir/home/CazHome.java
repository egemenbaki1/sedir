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
 * The Caz Kulübü home (velvet curtain, brass bells, piano keys): its views and what fills them. Built by MainActivity when the theme's skeleton is "caz".
 */
final class CazHome {
    private final MainActivity home;

    CazHome(MainActivity home) { this.home = home; }

    Caz.Scene scene;
    Caz.Poster poster;
    Caz.Weather weather;
    Caz.Dim dim;
    MusicCard music;
    final List<Caz.Candle> candles = new ArrayList<>();
    View lastApp, lastKey;
    volatile long foreAt;
    boolean demoLate;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lastApp = lastKey = null;
        foreAt = 0;
        candles.clear();
        int curtain = Caz.variant(home.prefs.getInt("caz_perde", 0));

        scene = new Caz.Scene(home);
        scene.setVariant(curtain);
        scene.mode = () -> home.effectsHost != null ? home.effectsHost.currentMode() : MotionBudget.Mode.FULL;
        scene.setActive(home.resumed);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        // the curtain follows the real player: a headless session tracker
        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            final MusicCard mc = new MusicCard(home, MusicCard.PIKAP);
            music = mc;
            mc.onState = () -> {
                if (scene != null && music == mc)
                    scene.setTrack(mc.playing(), mc.trackTitle(), mc.trackArtist(), mc.trackPositionMs(), mc.trackDurationMs());
            };
            mc.onLists = home::openMusicPanel;
            home.main.addView(mc, home.box(1, 1, TL, 0, 0, 0, 0));
            mc.setAlpha(0f);
            mc.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        // two table candles in the hall, out of focus
        for (int i = 0; i < 2; i++) {
            Caz.Candle cd = new Caz.Candle(home, i == 0 ? 0 : 1300);
            cd.setActive(home.resumed);
            candles.add(cd);
            home.main.addView(cd, home.box(Caz.Candle.SIZE, Caz.Candle.SIZE, TL, (i == 0 ? 96 : 1830) - 110, (i == 0 ? 1000 : 986) - 110, 0, 0));
        }

        // the programme poster on the wall carries the clock; the weather is set on the right curtain
        poster = new Caz.Poster(home);
        poster.setVariant(curtain);
        home.main.addView(poster, home.box(Caz.Poster.W, Caz.Poster.H, TL, Caz.Poster.X, Caz.Poster.Y, 0, 0));
        weather = new Caz.Weather(home);
        home.main.addView(weather, home.box(Caz.Weather.W, Caz.Weather.H, TL, 1920 - 96 - Caz.Weather.W, 150, 0, 0));
        if (!home.weatherText.isEmpty()) weatherFill();

        // ☰ brass cartouche on the valance
        List<View> nav = home.skRow();

        // the sets: up to 4 apps + All apps as brass bells, I.–V. SET
        List<View> apps = new ArrayList<>();
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final Caz.Bell bell = new Caz.Bell(home, j, pkg, label, icon);
            bell.first = j == 0;
            bell.last = j == list.size() - 1;
            bell.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(bell, pkg, label);
            bell.setTag(R.id.sedir_pkg, pkg);
            bell.onFocused = () -> lastApp = bell;
            bell.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(bell, new LinearLayout.LayoutParams(Ui.px(Caz.Bell.W), Ui.px(Caz.Bell.H)));
            apps.add(bell);
            home.skStops.add(bell);
        }
        home.actionRow = row;
        home.main.addView(row, home.box(-2, Caz.Bell.H, TC, 0, 646, 0, 0));

        List<View> bar = buildDock();
        home.skRows.add(apps);
        home.skRows.add(bar);

        // after midnight: the last set, house lights down
        dim = new Caz.Dim(home);
        home.main.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        dim.set(demoLate || Caz.isLate(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)), false);
        updateTime();
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Piano dock: ivory keys from the theme's bar; a black key inside a group, none across a group's edge. */
    List<View> buildDock() {
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = home.features();
        List<Float> blacks = new ArrayList<>();
        boolean gap = false;
        float x = 14, prevX = -1;
        for (String id : home.dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Caz.Key.W), Ui.px(Caz.Key.H));
            if (row.getChildCount() > 0) {
                float m = gap ? 16 : 2;
                kl.leftMargin = Ui.px(m);
                x = prevX + Caz.Key.W + m;
                if (!gap) blacks.add(prevX + 121);
            }
            gap = false;
            prevX = x;
            Caz.Key k = new Caz.Key(home, ft.id, ft.label());
            if ("wall".equals(ft.id)) home.sceneOption = () -> cycleCurtain();
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(MainActivity.chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) lastKey = v; }));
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
        home.main.addView(row, home.box(-2, Caz.Key.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 932, 0, 0));
        float feltW = prevX < 0 ? 0 : prevX + Caz.Key.W + 14;
        Caz.Keybed bed = new Caz.Keybed(home, Math.max(1, feltW));
        float[] xs = new float[blacks.size()];
        for (int i = 0; i < xs.length; i++) xs[i] = blacks.get(i);
        bed.setBlacks(xs);
        if (feltW > 0) home.main.addView(bed, home.box(feltW, Caz.Keybed.H, Gravity.TOP | Gravity.START, (1920 - feltW) / 2f, 920, 0, 0));
        return bar;
    }

    /** Background key: velvet and poster colours cycle Bordo → Gece mavisi → Zümrüt, kept across restarts. */
    void cycleCurtain() {
        int next = Caz.nextVariant(home.prefs.getInt("caz_perde", 0));
        home.prefs.edit().putInt("caz_perde", next).apply();
        if (scene != null) scene.setVariant(next);
        if (poster != null) poster.setVariant(next);
    }

    void updateTime() {
        if (poster == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        boolean late = demoLate || Caz.isLate(h);
        Calendar d = (Calendar) c.clone();
        if (h < 5) d.add(Calendar.DAY_OF_MONTH, -1);   // 01:30 is still Saturday night
        String dt = Caz.dateLine(MainActivity.DAYS[d.get(Calendar.DAY_OF_WEEK) - 1], d.get(Calendar.DAY_OF_MONTH), MainActivity.MONTHS[d.get(Calendar.MONTH)], Caz.isNight(h));
        poster.setTime(home.clockText, dt, late);
        if (scene != null) scene.setLate(late);
        if (dim != null) dim.set(late, true);
    }

    void weatherFill() {
        if (weather == null || home.weatherText.isEmpty()) return;
        weather.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Caz.Weather wx = weather;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (weather == wx) wx.setDays(f); });
        });
    }

    /** adb test hook for screenshots without playing music: ara | sahnede | sonset | off, optionally ",<curtain 0-2>". */
    void demo(String arg) {
        if (scene == null || arg == null) return;
        String[] a = arg.split(",");
        String st = a[0].trim();
        if (a.length > 1) try {
            int v = Caz.variant(Integer.parseInt(a[1].trim()));
            home.prefs.edit().putInt("caz_perde", v).apply();
            scene.setVariant(v);
            if (poster != null) poster.setVariant(v);
        } catch (NumberFormatException ignored) { }
        demoLate = "sonset".equals(st);
        scene.setDemo("off".equals(st) ? null : st);
        updateTime();
        if ("off".equals(st) && music != null && music.onState != null) music.onState.run();
    }
}
