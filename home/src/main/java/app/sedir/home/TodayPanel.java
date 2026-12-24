package app.sedir.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import java.util.Calendar;
import java.util.ArrayList;

/**
 * The Today panel (Bugün): the date, the weather in detail, prayer times and their note, the calendar and what's on today. MainActivity opens it from the Today feature and Pano's today tile, and ticks the prayer note each minute.
 */
final class TodayPanel {
    private final MainActivity home;

    TodayPanel(MainActivity home) { this.home = home; }

    LinearLayout panel, cols;

    void open() {
        if (panel != null) return;
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(48), Ui.px(36), Ui.px(48), Ui.px(40));
        LinearLayout head = new LinearLayout(home);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(home);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(home, Ui.head, 32, Ui.INK);
        t.setText(L.t("Bugün", "Today"));
        titles.addView(t);
        TextView d = Ui.text(home, Ui.sans500, 19, Ui.INK_DIM);
        d.setText(Today.fmt("d MMMM yyyy, EEEE", System.currentTimeMillis()));
        titles.addView(d);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        View close = home.todayChip(L.t("Kapat", "Close"), v -> close());
        head.addView(close);
        panel.addView(head);
        cols = new LinearLayout(home);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.px(26);
        panel.addView(cols, cl);
        fill();
        home.presentPanel(panel, new FrameLayout.LayoutParams(Ui.px(Prayer.on(home) ? 1500 : 1180), -2, Gravity.CENTER), null);
        close.requestFocus();
        if (!Today.fresh()) home.runBg(() -> { Today.load(); home.postUi(() -> { if (panel != null) fill(); }); });
    }

    void fill() {
        cols.removeAllViews();
        long now = System.currentTimeMillis();
        boolean loading = Today.loadedAt == 0;

        // piyasalar
        LinearLayout c1 = home.todayCol(L.t("PİYASALAR", "MARKETS"));
        if (Today.rates.isEmpty()) c1.addView(home.todayNote(loading ? L.t("Yükleniyor…", "Loading…") : L.t("Piyasa bilgisine ulaşılamadı", "Couldn't reach market data")));
        for (Today.Rate r : Today.rates) {
            LinearLayout row = home.todayRow();
            TextView n = Ui.text(home, Ui.sans500, 19, Ui.INK_DIM);
            n.setText(r.name);
            row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView v = Ui.text(home, Ui.sans700, 23, Ui.INK);
            v.setText(r.value);
            row.addView(v);
            TextView ch = Ui.text(home, Ui.sans600, 16, r.up ? 0xFF2FD06B : 0xFFFF5A52);
            ch.setText((r.up ? "▲ " : "▼ ") + r.change.replace("-", ""));
            ch.setGravity(Gravity.END);
            row.addView(ch, new LinearLayout.LayoutParams(Ui.px(110), -2));
            c1.addView(row);
        }
        cols.addView(c1, new LinearLayout.LayoutParams(0, -2, 1f));
        cols.addView(home.todayGap());

        // takvim
        LinearLayout c3 = home.todayCol(L.t("TAKVİM", "CALENDAR"));
        TextView big = Ui.text(home, Ui.head, 54, Ui.INK);
        big.setText(Today.fmt("d", now));
        c3.addView(big);
        TextView mon = Ui.text(home, Ui.sans600, 21, Ui.INK);
        mon.setText(Today.fmt("MMMM · EEEE", now));
        c3.addView(mon);
        TextView hh = home.caps(L.t("YAKLAŞAN TATİLLER", "UPCOMING HOLIDAYS"));
        hh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        c3.addView(hh);
        if (Today.holidays.isEmpty()) c3.addView(home.todayNote(loading ? L.t("Yükleniyor…", "Loading…") : L.t("Takvime ulaşılamadı", "Couldn't reach the calendar")));
        long day0 = Today.startOfDay(now);
        for (int i = 0; i < Math.min(5, Today.holidays.size()); i++) {
            Today.Holiday h = Today.holidays.get(i);
            long days = Math.round((h.time - day0) / 86_400_000.0);
            LinearLayout row = home.todayRow();
            LinearLayout tc = new LinearLayout(home);
            tc.setOrientation(LinearLayout.VERTICAL);
            TextView hn = Ui.text(home, Ui.sans600, 18, Ui.INK);
            hn.setText(h.name);
            tc.addView(hn);
            TextView hd = Ui.text(home, Ui.sans500, 15, Ui.INK_DIM);
            hd.setText(Today.fmt("d MMMM EEEE", h.time));
            tc.addView(hd);
            row.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView left = Ui.text(home, Ui.sans700, 17, days == 0 ? Ui.ACCENT : Ui.INK);
            left.setText(days == 0 ? L.t("Bugün", "Today") : days == 1 ? L.t("Yarın", "Tomorrow") : days + L.t(" gün", " days"));
            row.addView(left);
            c3.addView(row);
        }
        cols.addView(c3, new LinearLayout.LayoutParams(0, -2, 1f));

        if (Prayer.on(home)) {   // namaz vakitleri: the next one in the accent colour
            cols.addView(home.todayGap());
            LinearLayout c4 = home.todayCol(L.t("NAMAZ VAKİTLERİ", "PRAYER TIMES"));
            int[] pt = Prayer.today(home);
            if (pt == null) c4.addView(home.todayNote(L.t("Konum bekleniyor: Ayarlar › Hava durumu konumu", "Waiting for a place: Settings › Weather location")));
            else {
                Calendar cn = Calendar.getInstance();
                int nx = Prayer.next(pt, cn.get(Calendar.HOUR_OF_DAY) * 60 + cn.get(Calendar.MINUTE));
                for (int i = 0; i < 6; i++) {
                    LinearLayout row = home.todayRow();
                    TextView n = Ui.text(home, i == nx ? Ui.sans700 : Ui.sans500, 19, i == nx ? Ui.ACCENT : Ui.INK_DIM);
                    n.setText(Prayer.name(i));
                    row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
                    TextView v = Ui.text(home, Ui.sans700, 23, i == nx ? Ui.ACCENT : Ui.INK);
                    v.setText(Prayer.hhmm(pt[i]));
                    row.addView(v);
                    c4.addView(row);
                }
            }
            cols.addView(c4, new LinearLayout.LayoutParams(0, -2, 0.8f));
        }
    }


    int prayerNoted = -1;

    /** At a prayer time: a short note, and the YouTube window is muted if it plays with sound. */
    void prayerTick(int minute) {
        if (!Prayer.on(home) || prayerNoted == minute) return;
        int[] t = Prayer.today(home);
        if (t == null) return;
        for (int i = 0; i < 6; i++) {
            if (t[i] != minute || i == 1) continue;   // sunrise is not a prayer time
            prayerNoted = minute;
            boolean hushed = home.prefs.getBoolean(Prayer.PREF_MUTE, true) && home.tube != null && home.tube.quiet();
            if (home.resumed) Toast.makeText(home, L.t(Prayer.name(i) + " vakti · " + Prayer.hhmm(t[i]), Prayer.name(i) + " · " + Prayer.hhmm(t[i]))
                    + (hushed ? L.t("  ·  YouTube sessize alındı", "  ·  YouTube muted") : ""), Toast.LENGTH_LONG).show();
            android.util.Log.i("SedirHome", "prayer " + i + " " + Prayer.hhmm(t[i]) + (hushed ? " hushed" : ""));
        }
    }

    void close() {
        if (panel == null) return;
        home.root.removeView(panel);
        panel = null;
        cols = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }
}
