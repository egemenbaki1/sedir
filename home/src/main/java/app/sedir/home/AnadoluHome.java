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
 * The Anadolu home (poster contours, a five-coloured string, tile medallions, a kilim dock): its views and what fills them. Built by MainActivity when the theme's skeleton is "anadolu".
 */
final class AnadoluHome {
    private final MainActivity home;

    AnadoluHome(MainActivity home) { this.home = home; }

    Anadolu.Scene scene;
    Anadolu.Teller teller;
    Anadolu.Isik isik;
    Anadolu.Saat saat;
    Anadolu.Hava hava;
    Anadolu.Kapak kapak;
    MusicCard music;
    final List<View> views = new ArrayList<>();
    View lastApp, lastKey;
    long foreAt;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        lastApp = lastKey = null;
        views.clear();
        foreAt = 0;
        Anadolu.Madalyon.clearCache();
        Anadolu.baski = Anadolu.clampBaski(home.prefs.getInt("anadolu_baski", 0));
        scene = new Anadolu.Scene(home);
        scene.setNight(home.prefs.getBoolean("night_on", false));
        scene.setBaski(Anadolu.baski, false);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        teller = new Anadolu.Teller(home);
        teller.vibrate = scene.fullMotion;
        home.main.addView(teller, home.box(1920, Anadolu.BAND_H, TL, 0, Anadolu.BAND_TOP, 0, 0));
        scene.ride(teller);
        isik = new Anadolu.Isik(home);
        isik.setAlpha(0f);
        home.main.addView(isik, home.box(Anadolu.Isik.SIZE, Anadolu.Isik.SIZE, TL, 0, 0, 0, 0));

        saat = new Anadolu.Saat(home);
        home.main.addView(saat, home.box(Anadolu.Saat.W, Anadolu.Saat.H, TL, 58, 6, 0, 0));
        hava = new Anadolu.Hava(home);
        hava.narrow = home.tubeOn();   // the mini screen sits beside it
        home.main.addView(hava, home.box(Anadolu.Hava.W, Anadolu.Hava.H, TL, 1010, 84, 0, 0));
        if (!home.weatherText.isEmpty()) weatherFill();

        kapak = new Anadolu.Kapak(home);
        home.main.addView(kapak, home.box(Anadolu.Kapak.W, Anadolu.Kapak.W, TL, 1484 - Anadolu.Kapak.PAD, 130 - Anadolu.Kapak.PAD, 0, 0));
        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            music = new MusicCard(home, MusicCard.PIKAP);   // headless session tracker; the sleeve draws it
            music.onState = () -> {
                if (music == null) return;
                boolean pl = music.playing();
                if (kapak != null) kapak.setTrack(pl, music.trackTitle(), music.trackArtist(), music.trackPositionMs(), music.trackDurationMs());
                if (teller != null) teller.setPlaying(pl);
                if (scene != null) scene.setPlaying(pl);
            };
            music.onLists = home::openMusicPanel;
            home.main.addView(music, home.box(1, 1, TL, 0, 0, 0, 0));
            music.setAlpha(0f);
            music.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            music.onState.run();
        }

        List<View> nav = home.skRow();


        // Medallions strung on the string (at most 4 apps + All apps), names on one baseline
        List<View> apps = new ArrayList<>();
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        int first = (Anadolu.NODE_X.length - list.size()) / 2;
        for (int j = 0; j < list.size(); j++) {
            final int node = first + j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            float top = Anadolu.NODE_Y[node] - Anadolu.Madalyon.CY;
            final Anadolu.Madalyon m = new Anadolu.Madalyon(home, pkg, label, icon, top);
            m.rotate = scene.fullMotion;
            m.edgeL = j == 0;
            m.edgeR = j == list.size() - 1;
            m.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(m, pkg, label);
            m.setTag(R.id.sedir_pkg, pkg);
            m.onFocused = () -> { lastApp = m; adGlow(node); };
            m.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            home.main.addView(m, home.box(Anadolu.Madalyon.W, Anadolu.NAME_TOP + 44 - top, TL, Anadolu.NODE_X[node] - Anadolu.Madalyon.CX, top, 0, 0));
            scene.ride(m);
            apps.add(m);
            home.skStops.add(m);
            views.add(m);
        }

        // Kilim dock: 9 keys in 3 groups, ram's-horn dividers between them
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        List<Features.F> all = home.features();
        boolean gap = false;
        List<Anadolu.Anahtar> keys = new ArrayList<>();
        for (String id : home.dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if (gap) {
                row.addView(new Anadolu.Ayrac(home), new LinearLayout.LayoutParams(Ui.px(Anadolu.Ayrac.W), Ui.px(Anadolu.Ayrac.H)));
                gap = false;
            }
            Anadolu.Anahtar k = new Anadolu.Anahtar(home, ft.id, ft.label());
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(MainActivity.chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) { lastKey = v; adGlow(-1); } }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastApp != null && lastApp.isAttachedToWindow()) {
                    lastApp.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(k, new LinearLayout.LayoutParams(Ui.px(Anadolu.Anahtar.W), Ui.px(Anadolu.Anahtar.H)));
            keys.add(k);
            home.skStop(bar, k);
            views.add(k);
        }
        if (!keys.isEmpty()) { keys.get(0).edgeL = true; keys.get(keys.size() - 1).edgeR = true; }
        home.dock = row;
        home.main.addView(row, home.box(-2, Anadolu.Anahtar.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 888, 0, 0));
        home.skRows.add(apps);
        home.skRows.add(bar);
        updateTime();
        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** The warm light slides behind the focused medallion (260 ms); it goes out off the string. */
    void adGlow(int node) {
        if (isik == null) return;
        isik.animate().cancel();
        if (node < 0) { isik.animate().alpha(0f).setDuration(300).start(); return; }
        float tx = Ui.px(Anadolu.NODE_X[node] - Anadolu.Isik.SIZE / 2), ty = Ui.px(Anadolu.NODE_Y[node] - Anadolu.Isik.SIZE / 2);
        if (isik.getAlpha() < .05f) { isik.setTranslationX(tx); isik.setTranslationY(ty); }
        isik.animate().translationX(tx).translationY(ty).alpha(1f).setDuration(260).setInterpolator(new android.view.animation.PathInterpolator(.2f, .8f, .2f, 1f)).start();
    }

    /** Shows a print (preview or chosen); every view re-reads the palette. */
    void showBaski(int v) {
        if (scene == null) return;
        scene.setBaski(v, true);
        Anadolu.Madalyon.clearCache();
        if (saat != null) saat.refresh();
        if (isik != null) isik.invalidate();
        if (teller != null) teller.invalidate();
        if (hava != null) hava.invalidate();
        if (kapak != null) kapak.invalidate();
        for (View x : views) x.invalidate();
        if (home.dock instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) home.dock).getChildCount(); i++) ((ViewGroup) home.dock).getChildAt(i).invalidate();
    }

    void updateTime() {
        if (saat == null) return;
        Calendar c = Calendar.getInstance();
        String hm = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        saat.set(hm, MainActivity.DAYS[c.get(Calendar.DAY_OF_WEEK) - 1], c.get(Calendar.DAY_OF_MONTH) + " " + MainActivity.MONTHS[c.get(Calendar.MONTH)]);
        if (scene != null) scene.setNight(home.prefs.getBoolean("night_on", false));
    }

    void weatherFill() {
        if (hava == null || home.weatherText.isEmpty()) return;
        hava.setNow(home.wxTemp(), home.wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final Anadolu.Hava wx = hava;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> { if (hava == wx) wx.setDays(f); });
        });
    }
}
