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
 * The Lazer home (two laser heads in haze, a vector clock, beam lock): its views and what fills them. Built by MainActivity when the theme's skeleton is "lazer".
 */
final class LazerHome {
    private final MainActivity home;

    LazerHome(MainActivity home) { this.home = home; }

    Lazer.Scene scene;
    Lazer.Weather weather;
    View lastNode, lastKey;
    long foreAt;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        scene = new Lazer.Scene(home);
        scene.setVariant(home.prefs.getInt("lazer_variant", 0));
        scene.setActive(home.resumed);
        Calendar cal = Calendar.getInstance();
        String dtLine = (MainActivity.DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + ", " + cal.get(Calendar.DAY_OF_MONTH) + " " + MainActivity.MONTHS[cal.get(Calendar.MONTH)]).toUpperCase(L.locale());
        scene.setClock(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), dtLine);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        List<View> nav = home.skRow();

        weather = new Lazer.Weather(home);
        home.main.addView(weather, home.at(TR, 0, 118, 112, 0));
        if (!home.weatherText.isEmpty()) weatherFill();

        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            MusicCard mc = new MusicCard(home, MusicCard.LAZER);
            home.main.addView(mc, home.box(440, -2, TL, 112, 236, 0, 0));
            scene.playing = mc::playing;
        }

        List<View> apps = new ArrayList<>();
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int max = Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 5;
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        int n = list.size();
        for (int j = 0; j < n; j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final float cx = Huzme.appX(j, n);
            final Lazer.Node node = new Lazer.Node(home, pkg, label, icon);
            node.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(node, pkg, label);
            node.setTag(R.id.sedir_pkg, pkg);
            node.onFocused = () -> { lastNode = node; scene.focusApp(cx); };
            node.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Lazer.Node.W), Ui.px(Lazer.Node.H));
            if (j > 0) lp.leftMargin = Ui.px(Huzme.APP_GAP - Lazer.Node.W);
            row.addView(node, lp);
            scene.lit.add(node);
            apps.add(node);
            home.skStops.add(node);
        }
        home.actionRow = row;
        home.main.addView(row, home.box(-2, Lazer.Node.H, TC, 0, 648, 0, 0));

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
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Lazer.Key.W), Ui.px(Lazer.Key.H));
            if (gap) {
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, Ui.px(1)), Ui.px(44));
                sl.leftMargin = sl.rightMargin = Ui.px(14);
                sl.topMargin = Ui.px(18);
                dockRow.addView(Lazer.divider(home), sl);
                gap = false;
            } else if (dockRow.getChildCount() > 0) kl.leftMargin = Ui.px(6);
            final Lazer.Key k = new Lazer.Key(home, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) home.sceneOption = () -> {
                    int next = (home.prefs.getInt("lazer_variant", 0) + 1) % Huzme.VARIANTS.length;
                    home.prefs.edit().putInt("lazer_variant", next).apply();
                    scene.setVariant(next);
                };
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(MainActivity.chain(k.getOnFocusChangeListener(), (v, has) -> {
                if (has) {
                    lastKey = v;
                    scene.focusKey((dockRow.getLeft() + k.getLeft() + k.getWidth() / 2f) / Ui.s);
                }
            }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastNode != null && lastNode.isAttachedToWindow()) {
                    lastNode.requestFocus();
                    return true;
                }
                return false;
            });
            dockRow.addView(k, kl);
            scene.lit.add(k);
            home.skStop(bar, k);
        }
        home.dock = dockRow;
        home.main.addView(dockRow, home.box(-2, Lazer.Key.H, TC, 0, 906, 0, 0));

        home.skRows.add(apps);
        home.skRows.add(bar);
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if (!apps.isEmpty()) {
                if (scene != null) scene.jumpTo(Huzme.appX(0, n));
                if (f == null || !home.skStops.contains(f)) apps.get(0).requestFocus();
            }
        });
    }

    void weatherFill() {
        if (weather == null || home.weatherText.isEmpty()) return;
        weather.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Lazer.Weather wx = weather;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (weather == wx) wx.setDays(f); });
        });
    }
}
