package app.sedir.home;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import app.sedir.home.ThemeViews.Gauge;
import app.sedir.home.ThemeViews.PackDial;

/**
 * Pano: the information-tile home, chosen as a layout in Studio (clock, weather, shortcuts, music, system and today tiles, apps below). Built by MainActivity for the "pano" skeleton.
 */
final class PanoHome {
    private final MainActivity home;

    PanoHome(MainActivity home) { this.home = home; }

    /** Pano: six tiles (clock, weather, shortcuts / music, system, today) and the apps below. */
    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        home.skNav(home.skRow());
        List<View> top = home.skRow(), low = home.skRow();
        // tile 1: the clock (a dial, or digits)
        ThemePack.Slot cs = Ui.pack.slot("clock");
        Heykel.Panel ct = tile("clock");
        boolean dial = "dial".equals(cs.style);
        TextView clk = home.makeClock(dial ? 46 : 104, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        if (dial) {
            ct.addView(new PackDial(home), home.box(236, 236, TL, 27, 27, 0, 0));
            TextView dt = home.makeDate(24, .01f);
            dt.setTypeface(Ui.sans600);
            dt.setSingleLine(false);
            dt.setMaxLines(2);
            ct.addView(dt, home.box(240, -2, TL, 296, 60, 0, 0));
            ct.addView(clk, home.box(-2, -2, TL, 286, 168, 0, 0));
        } else {
            ct.addView(clk, home.box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 40, 0, 0));
            TextView dt = home.makeDate(22, .01f);
            dt.setTextColor(Ui.INK_DIM | 0xFF000000);
            ct.addView(dt, home.box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 196, 0, 0));
        }
        // tile 2: weather, tile 3: shortcuts
        home.skWeather();
        List<View> cuts = home.skShortcuts();
        // tile 4: music
        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {   // the compact player on a tile
            tile("music");
            int[] mz = Skeletons.zone("pano", Skeletons.zoneOf(Ui.pack, "music"));
            home.addMusic(MusicCard.HEYKEL, home.box(440, 176, Gravity.TOP | Gravity.START, mz[0] + (mz[2] - 440) / 2f + 20, mz[1] + (mz[3] - 176) / 2f, 0, 0));
        }
        // tile 5: the box's health
        if (Ui.pack.slot("system").show) {
            Heykel.Panel st = tile("system");
            Gauge g1 = new Gauge(home, "RAM", Ui.ACCENT), g2 = new Gauge(home, L.t("DİSK", "DISK"), Ui.INK);
            home.ramMeter.gauge = g1;
            home.diskMeter.gauge = g2;
            st.addView(g1, home.box(214, 214, TL, 50, 18, 0, 0));
            st.addView(g2, home.box(214, 214, TL, 296, 18, 0, 0));
            st.setFocusable(true);
            st.setOnClickListener(v -> home.openMaintPanel());
            focusRing(st);
            low.add(st);
            home.skStops.add(st);
        }
        // tile 6: today (sleep timer, alarm)
        if (Ui.pack.slot("today").show) {
            Heykel.Panel tt = tile("today");
            TextView h = home.skText(18, Ui.INK, Ui.sans500);
            h.setText(L.t("Bugün", "Today"));
            tt.addView(h, home.box(-2, -2, TL, 30, 26, 0, 0));
            String[][] rows = {{String.valueOf(Heykel.MOON), sleepLine()}, {String.valueOf(Heykel.ALARM), home.alarmText()}};
            for (int i = 0; i < rows.length; i++) {
                tt.addView(new Heykel.Icon(home, Integer.parseInt(rows[i][0]), Ui.INK), home.box(30, 30, TL, 30, 80 + i * 66, 0, 0));
                TextView v = Ui.text(home, Ui.sans300, 19, Ui.INK);
                v.setText(rows[i][1]);
                v.setMaxLines(2);
                v.setEllipsize(TextUtils.TruncateAt.END);
                tt.addView(v, home.box(460, -2, TL, 76, 78 + i * 66, 0, 0));
            }
            tt.setFocusable(true);
            tt.setOnClickListener(v -> home.openTodayPanel());
            focusRing(tt);
            low.add(tt);
            home.skStops.add(tt);
        }
        List<View> apps = home.skApps();
        List<View> bar = home.skDock();
        home.updateMeters();
        home.main.post(() -> {
            top.addAll(cuts);
            if (home.music != null) { List<View> k = home.music.keys(); for (View v : k) home.skStops.add(v); low.addAll(0, k); }
            home.skRows.add(apps);
            home.skRows.add(bar);
            Skeletons.link(home.skRows);
            View cf = home.getCurrentFocus();
            if ((cf == null || !apps.contains(cf) && home.skRows.get(0).contains(cf)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** A tile-sized card in the slot's zone. */
    Heykel.Panel tile(String slot) {
        int[] z = Skeletons.zone(Ui.pack.skeleton, Skeletons.zoneOf(Ui.pack, slot));
        Heykel.Panel p = new Heykel.Panel(home, Math.round(Ui.RADIUS));
        home.main.addView(p, home.zoneBox(slot, z == null ? 560 : z[2], z == null ? 250 : z[3]));
        return p;
    }

    /** Focus look for a whole tile: the theme's focus colour as a thin ring, a slight lift. */
    void focusRing(Heykel.Panel p) {
        p.setForeground(new android.graphics.drawable.Drawable() {
            final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas c) {
                if (!p.isFocused()) return;
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(Ui.px(2.4f));
                ring.setColor(Ui.FOCUS);
                android.graphics.RectF r = new android.graphics.RectF(getBounds());
                r.inset(Ui.px(1.5f), Ui.px(1.5f));
                c.drawRoundRect(r, Ui.px(Ui.RADIUS), Ui.px(Ui.RADIUS), ring);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
        p.setOnFocusChangeListener((v, has) -> { v.animate().scaleX(has ? 1.03f : 1f).scaleY(has ? 1.03f : 1f).setDuration(160).start(); v.invalidate(); });
    }

    String sleepLine() {
        int m = SleepReceiver.remaining(home);
        if (m < 0) return L.t("Uyku zamanlayıcısı kapalı", "Sleep timer off");
        return L.t("Ekran ", "Screen off in ") + (m >= 60 ? (m / 60) + L.t(" sa ", " h ") + (m % 60) + L.t(" dk", " min") : m + L.t(" dk", " min")) + L.t(" sonra kapanacak", "");
    }
}
