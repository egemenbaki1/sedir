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
 * The bespoke animated art homes (Fragman, Teras, Moai, Tekillik): one shared HUD over each theme's live scene. Built by MainActivity for those four skeletons.
 */
final class ArtHome {
    private final MainActivity home;

    ArtHome(MainActivity home) { this.home = home; }

    ArtHud.LiveScene live;
    ArtHud.Weather weather;
    View lastApp, lastKey;
    volatile long foreAt;

    void build(final String id, final ArtHud.LiveScene scene, final ArtHud.Style st) {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lastApp = lastKey = null;
        foreAt = 0;

        live = scene;
        final String prefKey = id + "_variant";
        live.setVariant(home.prefs.getInt(prefKey, 0));
        live.setActive(home.resumed);
        home.main.addView(live.view(), new FrameLayout.LayoutParams(-1, -1));
        // focus parallax: the scene learns where the focus is; the listener goes with the scene's view
        final android.view.ViewTreeObserver.OnGlobalFocusChangeListener follow = (was, now) -> lookAt(now);
        final android.view.ViewTreeObserver vto = home.getWindow().getDecorView().getViewTreeObserver();
        vto.addOnGlobalFocusChangeListener(follow);
        live.view().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { }
            @Override public void onViewDetachedFromWindow(View v) {
                android.view.ViewTreeObserver o = home.getWindow().getDecorView().getViewTreeObserver();
                if (o.isAlive()) o.removeOnGlobalFocusChangeListener(follow);
                v.removeOnAttachStateChangeListener(this);
            }
        });

        // Top-right ☰
        List<View> nav = home.skRow();

        // Top-left: Clock + Date + Weather + Music
        TextView clk = home.makeClock(st.clockSize, ArtHud.font(home, st.clockFont, st.clockWeight));
        clk.setLetterSpacing(st.clockTracking);
        clk.setTextColor(st.ink);
        clk.setIncludeFontPadding(false);
        home.main.addView(clk, home.at(TL, 96, 62, 0, 0));

        TextView dt = home.makeDate(22, st.dateTracking);
        dt.setTypeface(ArtHud.font(home, st.dateFont, 400));
        dt.setTextColor(st.muted);
        home.main.addView(dt, home.at(TL, 100, st.dateY, 0, 0));

        weather = new ArtHud.Weather(home, st);
        home.main.addView(weather, home.at(TL, 96, st.weatherY, 0, 0));
        if (!home.weatherText.isEmpty()) weatherFill();

        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            MusicCard mc = new MusicCard(home, MusicCard.SLIM);
            home.music = mc;
            home.main.addView(mc, home.box(720, 152, TL, 96, 456, 0, 0));
            live.setPlaying(mc::playing);
        }

        // Apps row (5 cards: 4 apps + All apps)
        final List<View> apps = new ArrayList<>();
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
            final ArtHud.AppCard card = new ArtHud.AppCard(home, st, pkg, label, icon);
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
            float size = "teras".equals(Ui.pack.id) ? .85f : "moai".equals(Ui.pack.id) ? 1.12f : 1f;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(ArtHud.AppCard.W * size), Ui.px(ArtHud.AppCard.H * size));
            if (j > 0) lp.leftMargin = Ui.px(26);
            appRow.addView(card, lp);
            apps.add(card);
            home.skStops.add(card);
        }
        home.actionRow = appRow;
        home.main.addView(appRow, home.box(-2, -2, TL, 96, 668, 0, 0));

        // Bottom dock (9 keys in 3 groups)
        final List<View> bar = new ArrayList<>();
        LinearLayout dockRow = new LinearLayout(home);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = home.features();
        boolean gap = false;
        for (String keyId : home.dockKeys()) {
            if (keyId.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(keyId));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            float scale = "tekillik".equals(Ui.pack.id) ? 1.15f : "teras".equals(Ui.pack.id) ? 1.08f : 1f;
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(ArtHud.DockKey.W * scale), Ui.px(ArtHud.DockKey.H * scale));
            if (gap) { kl.leftMargin = Ui.px(28); gap = false; }
            else if (dockRow.getChildCount() > 0) kl.leftMargin = Ui.px(10);
            ArtHud.DockKey k = new ArtHud.DockKey(home, st, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) home.sceneOption = () -> {
                    int next = (home.prefs.getInt(prefKey, 0) + 1) % live.variantCount();
                    home.prefs.edit().putInt(prefKey, next).apply();
                    live.setVariant(next);
                    for (View av : apps) av.invalidate();
                    for (View bv : bar) bv.invalidate();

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
        home.main.addView(dockRow, home.box(-2, -2, TC, 0, 916, 0, 0));

        home.skRows.add(apps);
        home.skRows.add(bar);
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
            lookAt(home.getCurrentFocus());
        });
    }

    /** The focused view's centre on the screen, −1..1 each way, given to the scene. */
    void lookAt(View f) {
        if (f == null || live == null || !f.isAttachedToWindow()) return;
        int[] at = new int[2];
        f.getLocationOnScreen(at);
        View root = home.getWindow().getDecorView();
        float w = Math.max(1, root.getWidth()), h = Math.max(1, root.getHeight());
        float x = (at[0] + f.getWidth() / 2f) / w * 2f - 1f, y = (at[1] + f.getHeight() / 2f) / h * 2f - 1f;
        live.look(x, y);
        if (BuildConfig.DEBUG) android.util.Log.d("SedirDepth", String.format(java.util.Locale.US, "look %.2f %.2f", x, y));
    }

    void weatherFill() {
        if (weather == null || home.weatherText.isEmpty()) return;
        weather.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final ArtHud.Weather wx = weather;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (weather == wx) wx.setDays(f); });
        });
    }
}
