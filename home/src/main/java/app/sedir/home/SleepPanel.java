package app.sedir.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The sleep panel (Uyku): turn the screen off now or in 15 minutes to 2 hours, or cancel the timer set. MainActivity opens it from the Sleep feature and the Power menu.
 */
final class SleepPanel {
    private final MainActivity home;

    SleepPanel(MainActivity home) { this.home = home; }

    LinearLayout panel;
    TextView state;

    String sleepText() {
        int m = SleepReceiver.remaining(home);
        if (m < 0) return L.t("Ekranı kapat", "Turn off the screen");
        long at = System.currentTimeMillis() + m * 60_000L;
        String when = new java.text.SimpleDateFormat("HH:mm", L.locale()).format(new java.util.Date(at));
        return "TV " + when + "'de kapanacak · " + (m >= 60 ? (m / 60) + " sa " + (m % 60) + " dk" : m + " dk") + L.t(" kaldı", " left");
    }

    /** Şimdi ya da 15 dk – 2 saat sonra kapat; kurulu zamanlayıcıyı iptal et. */
    void open() {
        if (panel != null) return;
        home.runBg(AdbLocal::probe);   // known by the time a timer is chosen
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(home, Ui.head, 24, Ui.INK);
        t.setText(L.t("Ekranı kapat", "Turn off the screen"));
        panel.addView(t);
        state = Ui.text(home, Ui.sans500, 17, Ui.INK_DIM);
        state.setText(SleepReceiver.remaining(home) < 0 ? L.t("Seçtiğiniz süre dolunca TV kapanır. Şu an kurulu değil.", "The TV turns off when the time you choose is up. Not set right now.") : sleepText());
        panel.addView(state);
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(24);
        panel.addView(row, rl);
        row.addView(chip(L.t("Şimdi", "Now"), 0));
        int[] mins = {5, 15, 30, 60, 120};
        String[] names = {L.t("5 dk sonra", "In 5 min"), L.t("15 dk sonra", "In 15 min"), L.t("30 dk sonra", "In 30 min"),
                L.t("1 saat sonra", "In 1 hour"), L.t("2 saat sonra", "In 2 hours")};
        for (int k = 0; k < mins.length; k++) row.addView(chip(names[k], mins[k]));
        row.addView(chip(L.t("İptal", "Cancel"), -1));
        home.presentPanel(panel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER), row);
        row.getChildAt(SleepReceiver.remaining(home) < 0 ? 2 : row.getChildCount() - 1).requestFocus();
    }

    View chip(String label, int minutes) {
        TextView c = Ui.text(home, Ui.sans600, 19, Ui.INK);
        c.setText(label);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setFocusable(true);
        c.setClickable(true);
        final android.graphics.drawable.GradientDrawable bgd = Ui.rounded(999, Ui.CHIP, Ui.LINE);
        c.setBackground(bgd);
        c.setPadding(Ui.px(26), 0, Ui.px(26), 0);
        c.setOnFocusChangeListener((v, has) -> {
            bgd.setColor(has ? Ui.FOCUS : Ui.CHIP);
            c.setTextColor(has ? Ui.DARK : Ui.INK);
            v.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(150).start();
        });
        c.setOnClickListener(v -> {
            if (minutes == 0) { close(); home.sleepScreen(); return; }
            if (minutes > 0 && !Power.canSleep()) { home.sleepHelp(); return; }   // a timer that cannot fire is worse than none
            SleepReceiver.schedule(home, minutes);
            state.setText(minutes < 0 ? L.t("Zamanlayıcı iptal edildi", "Timer cancelled") : sleepText());
            if (home.sleepLabel != null) home.sleepLabel.setText(sleepText());
            home.ui.postDelayed(this::close, 900);
        });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.px(56));
        lp.rightMargin = Ui.px(12);
        c.setLayoutParams(lp);
        return c;
    }

    void close() {
        if (panel == null) return;
        home.root.removeView(panel);
        panel = null;
        state = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (home.sleepLabel != null) home.sleepLabel.setText(sleepText());
        home.focusBack();
    }
}
