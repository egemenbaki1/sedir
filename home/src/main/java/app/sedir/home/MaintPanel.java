package app.sedir.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.text.TextUtils;
import java.util.List;

/**
 * The upkeep panel (Bakım): speed test, Wi-Fi, RAM and disk bars, freeing RAM, trimming caches and the apps that take most room. MainActivity opens it from the Upkeep feature and Pano's system tile.
 */
final class MaintPanel {
    private final MainActivity home;

    MaintPanel(MainActivity home) { this.home = home; }

    LinearLayout panel, maintApps;
    TextView maintSpeed, maintWifi, maintRam, maintDisk;
    View maintRamBar, maintDiskBar;

    void open() {
        if (panel != null) return;
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(48), Ui.px(36), Ui.px(48), Ui.px(40));
        TextView t = Ui.text(home, Ui.head, 32, Ui.INK);
        t.setText(L.t("Bakım", "Maintenance"));
        panel.addView(t);
        TextView sub = Ui.text(home, Ui.sans500, 18, Ui.INK_DIM);
        sub.setText(android.os.Build.MODEL + "   ·   Android " + android.os.Build.VERSION.RELEASE);
        panel.addView(sub);

        LinearLayout cols = new LinearLayout(home);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.px(24);
        panel.addView(cols, cl);

        LinearLayout left = home.todayCol(L.t("İNTERNET", "INTERNET"));
        maintSpeed = Ui.text(home, Ui.head, 40, Ui.INK);
        maintSpeed.setText("—");
        left.addView(maintSpeed);
        TextView sh = Ui.text(home, Ui.sans500, 16, Ui.INK_DIM);
        sh.setText(L.t("indirme hızı · \"Hız testi\" ile ölçülür", "download speed · measured with \"Speed test\""));
        left.addView(sh);
        TextView wh = home.caps("WI‑FI");
        wh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        left.addView(wh);
        maintWifi = Ui.text(home, Ui.sans600, 18, Ui.INK);
        maintWifi.setText(Maint.wifiText(home));
        left.addView(maintWifi);
        TextView rh = home.caps(L.t("BELLEK", "MEMORY"));
        rh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        left.addView(rh);
        maintRam = Ui.text(home, Ui.sans600, 18, Ui.INK);
        left.addView(maintRam);
        maintRamBar = maintBar(left);
        TextView dh = home.caps(L.t("DEPOLAMA", "STORAGE"));
        dh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        left.addView(dh);
        maintDisk = Ui.text(home, Ui.sans600, 18, Ui.INK);
        left.addView(maintDisk);
        maintDiskBar = maintBar(left);
        cols.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        maintApps = null;
        if (AdbLocal.ON) {   // app sizes come from "dumpsys diskstats" over self-ADB, which the Play build leaves out
            cols.addView(home.todayGap());
            LinearLayout right = home.todayCol(L.t("EN ÇOK YER KAPLAYANLAR", "LARGEST APPS"));
            maintApps = new LinearLayout(home);
            maintApps.setOrientation(LinearLayout.VERTICAL);
            maintApps.addView(home.todayNote(L.t("Hesaplanıyor…", "Calculating…")));
            right.addView(maintApps);
            cols.addView(right, new LinearLayout.LayoutParams(0, -2, 1f));
        }

        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(28);
        panel.addView(row, rl);
        View speed = maintChip(L.t("Hız testi", "Speed test"), v -> runSpeedTest());
        row.addView(speed);
        {   // through network debugging when it is there; without it the TV's storage screen and Android's own process closing
            row.addView(maintChip(L.t("Önbellekleri temizle", "Clear caches"), v -> trimCaches()));
            View ram = maintChip(home.cleaning ? L.t("Boşaltılıyor…", "Freeing…") : L.t("RAM boşalt", "Free up RAM"), v -> home.cleanRam());
            home.cleanLabel = (TextView) ram;   // cleanRam() reports progress and the result on this chip
            row.addView(ram);
        }
        row.addView(maintChip(L.t("Kapat", "Close"), v -> close()));

        home.presentPanel(panel, new FrameLayout.LayoutParams(Ui.px(1500), -2, Gravity.CENTER), null);
        speed.requestFocus();
        fill();
    }

    View maintBar(LinearLayout parent) {
        LinearLayout track = new LinearLayout(home);
        track.setBackground(Ui.rounded(4, 0x26FFFFFF, 0));
        View fill = new View(home);
        fill.setBackground(Ui.rounded(4, Ui.ACCENT, 0));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, 0f));
        track.addView(new View(home), new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.px(8));
        lp.topMargin = Ui.px(10);
        lp.rightMargin = Ui.px(20);
        parent.addView(track, lp);
        return fill;
    }

    static void setBar(View fill, float frac) {
        LinearLayout track = (LinearLayout) fill.getParent();
        ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = frac;
        ((LinearLayout.LayoutParams) track.getChildAt(1).getLayoutParams()).weight = 1f - frac;
        track.requestLayout();
    }

    void fill() {
        if (panel == null) return;
        long[] r = Maint.ram(home), d = Maint.storage();
        maintRam.setText(Maint.size(r[0]) + " / " + Maint.size(r[1]) + L.t(" kullanılıyor   ·   ", " used   ·   ") + Maint.size(r[1] - r[0]) + L.t(" boş", " free"));
        setBar(maintRamBar, r[0] / (float) r[1]);
        maintDisk.setText(Maint.size(d[0]) + " / " + Maint.size(d[1]) + L.t(" dolu   ·   ", " used   ·   ") + Maint.size(d[1] - d[0]) + L.t(" boş", " free"));
        setBar(maintDiskBar, d[0] / (float) d[1]);
        maintWifi.setText(Maint.wifiText(home));
        if (maintApps != null) home.runBg(() -> {
            List<Maint.AppSize> list = Maint.apps(home, 7);
            home.postUi(() -> {
                if (panel == null || maintApps == null) return;
                maintApps.removeAllViews();
                if (list.isEmpty()) maintApps.addView(home.todayNote(L.t("Uygulama boyutları okunamadı", "Couldn't read app sizes")));
                for (Maint.AppSize a : list) {
                    LinearLayout row = home.todayRow();
                    TextView n = Ui.text(home, Ui.sans600, 18, Ui.INK);
                    n.setText(a.label);
                    n.setSingleLine(true);
                    n.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
                    TextView c = Ui.text(home, Ui.sans500, 15, Ui.INK_DIM);
                    c.setText(a.cache > (5L << 20) ? L.t("önbellek ", "cache ") + Maint.size(a.cache) + "   " : "");
                    row.addView(c);
                    TextView s = Ui.text(home, Ui.sans700, 18, Ui.INK);
                    s.setText(Maint.size(a.total));
                    s.setGravity(Gravity.END);
                    row.addView(s, new LinearLayout.LayoutParams(Ui.px(110), -2));
                    maintApps.addView(row);
                }
            });
        });
    }

    void runSpeedTest() {
        if (maintSpeed == null) return;
        maintSpeed.setText(L.t("Ölçülüyor…", "Measuring…"));
        home.runBg(() -> {
            double[] r = Maint.speedTest();
            home.postUi(() -> {
                if (maintSpeed == null) return;
                maintSpeed.setText(r == null ? L.t("Ölçülemedi", "Couldn't measure") : String.format(L.locale(), "%.0f Mbps  ·  %.0f ms", r[0], r[1]));
            });
        });
    }

    void trimCaches() {
        Access.toast(home, L.t("Önbellekler temizleniyor…", "Clearing caches…"), Toast.LENGTH_SHORT);
        home.runBg(() -> {
            long freed = Maint.trimCaches(home);
            android.util.Log.i("SedirHome", "caches: " + freed);
            home.postUi(() -> {
                if (freed < 0) {   // no network debugging: the TV's own storage screen clears them, a few presses away
                    Access.toast(home, L.t("Ağ hata ayıklama olmadan TV'nin Depolama ekranı açılıyor: oradan önbelleği temizleyin", "Without network debugging, the TV's Storage screen opens: clear the cache there"), Toast.LENGTH_LONG);
                    boolean opened = Maint.openStorageSettings(home);
                    android.util.Log.i("SedirHome", "storage screen opened: " + opened);
                    if (!opened) Access.toast(home, L.t("Temizlenemedi", "Couldn't clear"), Toast.LENGTH_LONG);
                    return;
                }
                Access.toast(home, Maint.size(freed) + L.t(" boşaldı", " freed"), Toast.LENGTH_LONG);
                fill();
            });
        });
    }

    View maintChip(String label, View.OnClickListener click) {
        View c = home.todayChip(label, click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; }
            return false;
        });
        ((LinearLayout.LayoutParams) c.getLayoutParams()).rightMargin = Ui.px(12);
        c.setOnFocusChangeListener((v, has) -> {
            ((android.graphics.drawable.GradientDrawable) v.getBackground()).setColor(has ? Ui.FOCUS : Ui.CHIP);
            ((TextView) v).setTextColor(has ? Ui.DARK : Ui.INK);
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(150).start();
        });
        return c;
    }

    void close() {
        if (panel == null) return;
        home.root.removeView(panel);
        panel = null;
        maintSpeed = maintWifi = maintRam = maintDisk = null;
        home.cleanLabel = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }

    // ---------------------------------------------------------------- "Bugün" paneli: piyasalar, Süper Lig, takvim
}
