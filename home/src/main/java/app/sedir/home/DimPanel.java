package app.sedir.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The screen brightness panel (0–100 %, 0 darkens the screen with the box awake), split out of MainActivity. */
final class DimPanel {
    private final MainActivity home;
    DimPanel(MainActivity home) { this.home = home; }

    LinearLayout panel;
    TextView value;
    View fill, rest;
    int level, opened;
    String back;   // package OK returns to while the panel is open, or null

    /** The app OK should go back to: opened from here within three hours and still installed. */
    String backTarget() {
        if (home.lastAppPkg == null || android.os.SystemClock.elapsedRealtime() - home.lastAppAt > 3 * 3_600_000L) return null;
        try { home.getPackageManager().getPackageInfo(home.lastAppPkg, 0); return home.lastAppPkg; } catch (Exception gone) { return null; }
    }

    String hintText() {
        String base = L.t("◀ ▶  5'er   ·   ▲ ▼  10'ar   ·   %0: ekran kararır, bir tuş açar", "◀ ▶  by 5   ·   ▲ ▼  by 10   ·   0%: the screen goes dark, any key brings it back");
        return back == null ? base + L.t("   ·   OK / Geri  kapat", "   ·   OK / Back  close")
                : base + "\n" + L.t("OK: geri dön (" + home.lastAppLabel + "), ekran kısık kalır   ·   Geri: kapat", "OK: back to " + home.lastAppLabel + ", still dimmed   ·   Back: close");
    }
    final Runnable darkNow = this::darkNow;

    private void darkNow() {
        if (panel == null || level != 0) return;
        close();
        if (!Dim.darken(home, opened)) { home.grantOverlay(); return; }
        home.still = true;   // nothing moves behind the dark: the next key brings motion back with the picture
        home.syncSceneMotion();
        home.rebuildDockLabels();
        android.util.Log.i("SedirHome", "dark: screen dark, box awake");
    }


    /** Parlaklık göstergesi: ◀▶ 5'er, ▲▼ 10'ar; değişiklik anında uygulanır. OK/Geri kapatır. */
    void open() {
        if (panel != null) return;
        level = Dim.level(home);
        opened = level;
        back = backTarget();
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setFocusable(true);
        home.panelBg(panel);
        panel.setPadding(Ui.px(48), Ui.px(30), Ui.px(48), Ui.px(30));
        TextView t = Ui.text(home, Ui.head, 22, Ui.INK);
        t.setText(L.t("Ekran parlaklığı", "Screen brightness"));
        panel.addView(t);
        value = Ui.text(home, Ui.clockBold, 88, Ui.INK);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
        vl.topMargin = Ui.px(8);
        panel.addView(value, vl);
        LinearLayout bar = new LinearLayout(home);
        bar.setBackground(Ui.rounded(6, Ui.LINE, 0));
        fill = new View(home);
        fill.setBackground(Ui.rounded(6, Ui.ACCENT, 0));
        rest = new View(home);
        bar.addView(fill, new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(rest, new LinearLayout.LayoutParams(0, -1, 0f));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.px(560), Ui.px(12));
        bl.topMargin = Ui.px(18);
        panel.addView(bar, bl);
        TextView h = Ui.text(home, Ui.sans500, 16, Ui.INK_DIM);
        h.setText(hintText());
        h.setGravity(Gravity.CENTER_HORIZONTAL);
        hint = h;
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = Ui.px(18);
        panel.addView(h, hl);
        panel.setOnKeyListener((v, code, e) -> {
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (down) set(level - 5); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) set(level + 5); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (down) set(level - 10); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (down) set(level + 10); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                    if (!down) {
                        String to = level > 0 ? back : null;
                        close();
                        if (to != null) { android.util.Log.i("SedirHome", "dim: back to " + to); home.launchPkg(to, home.lastAppLabel); }
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    if (!down) close();
                    return true;
                default: return false;
            }
        });
        home.presentPanel(panel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER), null);
        panel.requestFocus();
        show();
        if (!Dim.allowed(home)) home.grantOverlay();
    }

    TextView hint;

    void set(int l) {
        level = Math.max(0, Math.min(100, l));
        show();
        home.ui.removeCallbacks(darkNow);
        if (level == 0) {   // the panel says what comes, then the screen goes dark; an arrow within 2 s takes it back
            if (value != null) value.setText(L.t("Karanlık", "Dark"));
            if (hint != null) hint.setText(L.t("Ekran 2 saniye içinde kararacak. TV açık kalır; açmak için herhangi bir tuşa basın.",
                    "The screen goes dark in 2 seconds. The box stays on; press any key to bring it back."));
            home.ui.postDelayed(darkNow, 2000);
            return;
        }
        if (!Dim.apply(home, level)) { value.setText(L.t("İzin bekleniyor", "Waiting for permission")); home.grantOverlay(); }
    }

    void show() {
        if (value == null) return;
        value.setText("%" + level);
        ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = Math.max(.001f, level / 100f);
        ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = Math.max(.001f, 1f - level / 100f);
        fill.requestLayout();
    }

    void close() {
        home.ui.removeCallbacks(darkNow);
        if (panel != null) home.root.removeView(panel);
        panel = null;
        value = null;
        hint = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.rebuildDockLabels();
        home.focusBack();
    }

    /** Back on the home screen with the panel open: the dimming is put on again (another app may have cleared it). */
    void resumed() {
        if (panel != null && level > 0 && Dim.allowed(home)) { Dim.apply(home, level); show(); }
    }
}
