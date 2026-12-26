package app.sedir.home;

import android.content.Intent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.text.TextUtils;
import java.util.List;

/**
 * The alarm panel: the alarms set (a song or a live stream on YouTube), adding and removing one. MainActivity opens it from the Alarm feature; the alarm line itself (alarmText) stays in MainActivity, other layouts show it too.
 */
final class AlarmPanel {
    private final MainActivity home;

    AlarmPanel(MainActivity home) { this.home = home; }

    LinearLayout panel, rows;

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
        t.setText("Alarm");
        titles.addView(t);
        TextView d = Ui.text(home, Ui.sans500, 18, Ui.INK_DIM);
        d.setText(L.t("Saatinde TV açılır ve YouTube'da seçtiğiniz şarkı ya da canlı yayın başlar.", "At the set time the TV turns on and plays the song or live stream you chose on YouTube."));
        d.setLineSpacing(Ui.px(3), 1f);
        titles.addView(d);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        // the panel stays open under the new-alarm page; Back or saving returns here (onResume refreshes the list)
        View phone = chip(L.t("Yeni alarm", "New alarm"), v -> home.startActivity(new Intent(home, SettingsActivity.class).putExtra("alarm", "new")));
        head.addView(phone);
        View close = chip(L.t("Kapat", "Close"), v -> close());
        head.addView(close);
        panel.addView(head);
        rows = new LinearLayout(home);
        rows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
        ll.topMargin = Ui.px(20);
        panel.addView(rows, ll);
        fill();
        home.presentPanel(panel, new FrameLayout.LayoutParams(Ui.px(1300), -2, Gravity.CENTER), rows);
        (rows.getChildCount() > 0 && Alarms.all(home).size() > 0 ? rows : close).requestFocus();
    }

    void fill() {
        rows.removeAllViews();
        rows.addView(timerRow());
        List<Alarms.Alarm> list = Alarms.all(home);
        if (list.isEmpty()) { rows.addView(home.todayNote(L.t("Kurulu alarm yok.", "No alarms set."))); return; }
        for (Alarms.Alarm a : list) {
            LinearLayout row = new LinearLayout(home);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.px(12), 0, Ui.px(12));
            row.setAlpha(a.enabled ? 1f : .45f);
            TextView tm = Ui.text(home, Ui.head, 46, Ui.INK);
            tm.setText(a.time());
            row.addView(tm, new LinearLayout.LayoutParams(Ui.px(170), -2));
            LinearLayout col = new LinearLayout(home);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView ti = Ui.text(home, Ui.sans600, 20, Ui.INK);
            ti.setText(a.title);
            ti.setSingleLine(true);
            ti.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(ti);
            TextView w = Ui.text(home, Ui.sans500, 16, Ui.INK_DIM);
            w.setText(a.daysText() + "   ·   " + L.t("ses", "volume") + " %" + a.volume + (a.fade ? L.t(" (yavaşça)", " (gently)") : "")
                    + (a.repeatText().isEmpty() ? "" : "   ·   " + a.repeatText()) + (a.enabled ? "" : L.t("   ·   kapalı", "   ·   off")));
            col.addView(w);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            final int id = a.id;
            final boolean on = a.enabled;
            row.addView(chip(on ? L.t("Kapat", "Close") : L.t("Aç", "On"), v -> { Alarms.toggle(home, id, !on); fill(); refreshLabel(); }));
            row.addView(chip(L.t("Şimdi dene", "Try now"), v -> { close(); Alarms.ring(home, a); }));
            row.addView(chip(L.t("Sil", "Delete"), v -> { Alarms.remove(home, id); fill(); refreshLabel(); }));
            rows.addView(row);
        }
    }

    TextView label;
    private TextView timerLeft;
    // one chain on the panel's own handler: removeCallbacks on a new, not yet attached row reached nothing, so each
    // refresh while a timer ran added another chain (and each called fill() again at the end)
    private final android.os.Handler tickH = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {   // the countdown on the timer row, once a second while the panel is open
        @Override public void run() {
            if (panel == null || timerLeft == null) return;
            long left = Timers.left(home);
            if (left < 0) { fill(); return; }
            timerLeft.setText(Timers.leftText(left));
            tickH.postDelayed(this, 1000);
        }
    };

    /** Countdown timer: said aloud and shown in large type when it ends (Timers). */
    private View timerRow() {
        LinearLayout row = new LinearLayout(home);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.px(8), 0, Ui.px(16));
        LinearLayout col = new LinearLayout(home);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView ti = Ui.text(home, Ui.sans600, 24, Ui.INK);
        ti.setText(L.t("Zamanlayıcı", "Timer"));
        col.addView(ti);
        timerLeft = Ui.text(home, Ui.sans500, 18, Ui.INK_DIM);
        long left = Timers.left(home);
        timerLeft.setText(left >= 0 ? Timers.leftText(left) : L.t("Bitince sesli ve büyük yazıyla uyarır.", "When it ends it speaks and shows large text."));
        col.addView(timerLeft);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        if (left >= 0) {
            row.addView(chip(L.t("İptal", "Cancel"), v -> { Timers.cancel(home); fill(); }));
            tickH.removeCallbacks(tick);
            tickH.postDelayed(tick, 1000);
        } else row.addView(chip(L.t("Başlat", "Start"), v -> pickTimer()));
        return row;
    }

    private void pickTimer() {
        String[] names = new String[Timers.CHOICES.length];
        for (int i = 0; i < names.length; i++) { int m = Timers.CHOICES[i]; names[i] = L.t(m + " dakika", m + (m == 1 ? " minute" : " minutes")); }
        Access.dialog(new android.app.AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Zamanlayıcı", "Timer"))
                .setItems(names, (d, w) -> { Timers.start(home, Timers.CHOICES[w]); fill(); if (rows.getChildCount() > 0) rows.getChildAt(0).requestFocus(); })
                .show());
    }

    void refreshLabel() { if (label != null) label.setText(home.alarmText()); }

    View chip(String label, View.OnClickListener click) {
        View c = home.todayChip(label, click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; }
            return false;
        });
        ((LinearLayout.LayoutParams) c.getLayoutParams()).leftMargin = Ui.px(12);
        return c;
    }

    void close() {
        if (panel == null) return;
        home.root.removeView(panel);
        panel = null;
        rows = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }
}
