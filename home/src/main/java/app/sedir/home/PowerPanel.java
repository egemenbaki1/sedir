package app.sedir.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The power menu (Güç): screen off, sleep timer, restart, and whether the box stays reachable while the TV is off. */
final class PowerPanel {
    private final MainActivity home;

    PowerPanel(MainActivity home) { this.home = home; }

    LinearLayout panel;
    private boolean restartArmed;

    /** The power menu: screen off, sleep timer, restart, and whether the box stays reachable while the TV is off. */
    void open() {
        if (panel != null) return;
        restartArmed = false;
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(home, Ui.head, 24, Ui.INK);
        t.setText(L.t("Güç", "Power"));
        panel.addView(t);
        TextView sub = Ui.text(home, Ui.sans500, 17, Ui.INK_DIM);
        panel.addView(sub);
        Runnable say = () -> sub.setText(Power.reachable(home)
                ? L.t("TV'yi kendi kumandasıyla kapatın: kutu uyanık ve ağda kalır. \"Ekranı kapat\" ikisini de uyutur.", "Switch the TV off with its own remote: the box stays awake and on the network. \"Screen off\" puts both to sleep.")
                : L.t("TV kapanınca kutu da uyur ve ağdan çıkar. Uzaktan erişim için aşağıdan açın.", "When the TV goes off the box sleeps too and leaves the network. Turn on remote access below."));
        say.run();
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(24);
        panel.addView(row, rl);
        home.runBg(AdbLocal::probe);   // known by the time a chip is pressed
        View off = chip(row, L.t("Ekranı kapat", "Screen off"), v -> {
            if (!Power.canSleep()) { home.sleepHelp(); return; }
            close();
            home.ui.postDelayed(() -> Power.screenOff(home), 350);
        });
        chip(row, L.t("Uyku zamanlayıcı", "Sleep timer"), v -> { close(); home.sp.open(); });
        if (AdbLocal.ON) chip(row, L.t("Yeniden başlat", "Restart"), v -> {
            if (Boolean.FALSE.equals(AdbLocal.lastProbe())) { home.adbHelp(); return; }
            TextView c = (TextView) v;
            if (!restartArmed) { restartArmed = true; c.setText(L.t("Emin misin? Yeniden bas", "Sure? Press again")); c.setTextColor(0xFFFF8A80); return; }
            c.setText(L.t("Yeniden başlıyor…", "Restarting…"));
            Power.restart(home);
        });
        if (AdbLocal.ON) chip(row, (Power.reachable(home) ? "✓  " : "") + L.t("Kapalıyken uzaktan erişim", "Remote access while off"), v -> {
            if (Boolean.FALSE.equals(AdbLocal.lastProbe())) { home.adbHelp(); return; }
            boolean on = !Power.reachable(home);
            home.prefs.edit().putBoolean(Power.PREF, on).apply();
            Power.apply(home);
            ((TextView) v).setText((on ? "✓  " : "") + L.t("Kapalıyken uzaktan erişim", "Remote access while off"));
            say.run();
        });
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pl.bottomMargin = Ui.px(190);
        home.presentPanel(panel, pl, row);
        off.requestFocus();
    }

    private View chip(LinearLayout row, String label, View.OnClickListener click) {
        TextView c = (TextView) home.todayChip(label, click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
        if (row.getChildCount() > 0) lp.leftMargin = Ui.px(12);
        row.addView(c, lp);
        return c;
    }

    void close() {
        if (panel == null) return;
        home.root.removeView(panel);
        panel = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }
}
