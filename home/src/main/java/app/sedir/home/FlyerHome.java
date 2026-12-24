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
 * The Flyer home (a photocopied 90s night flyer: room lineup, riso print): its views and what fills them. Built by MainActivity when the theme's skeleton is "flyer".
 */
final class FlyerHome {
    private final MainActivity home;

    FlyerHome(MainActivity home) { this.home = home; }

    FlyerScene.Poster scene;
    FlyerScene.MenuStamp menuStamp;
    final List<FlyerScene.RoomCol> rooms = new ArrayList<>();
    final List<FlyerScene.BandKey> keys = new ArrayList<>();
    View lastRoom, lastKey;
    volatile long foreAt;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lastRoom = lastKey = null;
        foreAt = 0;

        scene = new FlyerScene.Poster(home);
        scene.setActive(home.resumed);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        // ☰ MENÜ stamp (top-right, tilted -4°)
        List<View> nav = home.skRow();

        // 5 room columns (ODA 1..4 + ARKA ODA)
        List<View> apps = new ArrayList<>();
        LinearLayout appRow = new LinearLayout(home);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        int max = Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4;
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        final float[] centers = new float[list.size()];
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final FlyerScene.RoomCol col = new FlyerScene.RoomCol(home, j, pkg, label, icon);
            col.setContentDescription(label);   // drawn text: TalkBack and voice control need the name
            col.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(col, pkg, label);
            col.setTag(R.id.sedir_pkg, pkg);
            col.onFocused = () -> {
                lastRoom = col;
                if (scene != null) scene.setFocusedRoom(idx);
            };
            col.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(FlyerScene.RoomCol.W), Ui.px(FlyerScene.RoomCol.H));
            if (j > 0) lp.leftMargin = Ui.px(12);
            appRow.addView(col, lp);
            rooms.add(col);
            apps.add(col);
            home.skStops.add(col);
            centers[j] = 72 + j * (FlyerScene.RoomCol.W + 12) + FlyerScene.RoomCol.W * 0.5f;
        }
        scene.setRoomCenters(centers);
        home.actionRow = appRow;
        home.main.addView(appRow, home.box(-2, FlyerScene.RoomCol.H, TL, 72, 694, 0, 0));

        // 9 home.dock keys on the bottom info band
        List<View> bar = new ArrayList<>();
        LinearLayout dockRow = new LinearLayout(home);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = home.features();
        final List<Integer> dividerAfter = new ArrayList<>();
        boolean gap = false;
        for (String id : home.dockKeys()) {
            if (id.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if (gap) {
                dividerAfter.add(dockRow.getChildCount() - 1);
                gap = false;
            }
            final FlyerScene.BandKey k = new FlyerScene.BandKey(home, ft.id, ft.label());
            k.setContentDescription(ft.label());
            if ("wall".equals(ft.id)) home.sceneOption = () -> {
                    int next = (home.prefs.getInt("flyer_pair", 0) + 1) % Flyer.PAIRS.length;
                    home.prefs.edit().putInt("flyer_pair", next).apply();
                    refreshPair();
                };
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(MainActivity.chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) lastKey = v; }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && MainActivity.NAV_MEMORY && lastRoom != null && lastRoom.isAttachedToWindow()) {
                    lastRoom.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(k.desiredWidth()), Ui.px(FlyerScene.BandKey.H));
            if (dockRow.getChildCount() > 0) {
                kl.leftMargin = Ui.px(dividerAfter.contains(dockRow.getChildCount() - 1) ? 44 : 10);
            }
            dockRow.addView(k, kl);
            keys.add(k);
            home.skStop(bar, k);
        }
        home.dock = dockRow;
        home.main.addView(dockRow, home.box(-2, FlyerScene.BandKey.H, TC, 0, 968, 0, 0));

        home.skRows.add(apps);
        home.skRows.add(bar);

        refreshPair();
        updateTime();
        if (!home.weatherText.isEmpty()) weatherFill();
        refreshMusic();

        home.main.post(() -> {
            Skeletons.link(home.skRows);
            if (scene != null && !dividerAfter.isEmpty()) {
                float[] xs = new float[dividerAfter.size()];
                for (int i = 0; i < dividerAfter.size(); i++) {
                    int idx = dividerAfter.get(i);
                    if (idx >= 0 && idx + 1 < dockRow.getChildCount()) {
                        View left = dockRow.getChildAt(idx);
                        View right = dockRow.getChildAt(idx + 1);
                        xs[i] = dockRow.getLeft() + (left.getRight() + right.getLeft()) * 0.5f;
                    }
                }
                scene.setBandDividers(xs);
            }
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    void refreshPair() {
        if (scene == null) return;
        Calendar c = Calendar.getInstance();
        int minuteOfDay = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        boolean autoNight = home.prefs.getBoolean("flyer_auto_night", true);
        boolean nightMode = home.prefs.getBoolean("night_on", false);
        int chosen = home.prefs.getInt("flyer_pair", 0);
        int p = Flyer.shownPair(chosen, autoNight, nightMode, minuteOfDay);
        scene.setPair(p);
        if (menuStamp != null) menuStamp.setPair(p);
        for (FlyerScene.RoomCol r : rooms) r.setPair(p);
        for (FlyerScene.BandKey k : keys) k.setPair(p);
    }

    void updateTime() {
        if (scene == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1, day = c.get(Calendar.DAY_OF_MONTH), mon = c.get(Calendar.MONTH);
        String dt = (MainActivity.DAYS[dow] + " · " + day + " " + MainActivity.MONTHS[mon]).toUpperCase(L.locale());
        long now = System.currentTimeMillis();
        long at = home.prefs.getLong("alarm_next_at", 0);
        String alarmHm = Flyer.alarmSoon(at, now)
                ? new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date(at))
                : null;
        scene.setTime(home.clockText, dt, h, c.get(Calendar.DAY_OF_YEAR), alarmHm);
        refreshPair();
        refreshMusic();
    }

    void weatherFill() {
        if (scene == null || home.weatherText.isEmpty()) return;
        scene.setWeather(home.wxTemp(), home.wxDesc().replace("  ", " "), null);
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final FlyerScene.Poster poster = scene;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            home.postUi(() -> {
                if (scene == poster) poster.setWeather(home.wxTemp(), home.wxDesc().replace("  ", " "), f);
            });
        });
    }

    void refreshMusic() {
        if (scene == null) return;
        boolean playing = false;
        String title = "", artist = "";
        try {
            android.media.session.MediaSessionManager msm = home.getSystemService(android.media.session.MediaSessionManager.class);
            if (msm != null) {
                java.util.List<android.media.session.MediaController> list = msm.getActiveSessions(new android.content.ComponentName(home, MediaListener.class));
                for (android.media.session.MediaController ctl : list) {
                    android.media.session.PlaybackState s = ctl.getPlaybackState();
                    if (s != null && s.getState() == android.media.session.PlaybackState.STATE_PLAYING) {
                        android.media.MediaMetadata md = ctl.getMetadata();
                        playing = true;
                        if (md != null) {
                            String t = md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
                            String a = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
                            if (t != null) title = t;
                            if (a != null) artist = a;
                        }
                        break;
                    }
                }
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) { }
        scene.setMusic(playing, title, artist);
    }
}
