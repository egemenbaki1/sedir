package app.sedir.home;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import app.sedir.home.ThemeViews.Bars;
import app.sedir.home.ThemeViews.Gauge;
import app.sedir.home.ThemeViews.RollClock;

/**
 * Kokpit: a car's instrument panel home (RAM and disk dials, the rolling clock with Wi-Fi bars and data flow). Built by MainActivity for the "kokpit" skeleton; the date line (kokDay) and the sleep line (kokStatus) stay in MainActivity, other layouts use them too.
 */
final class KokpitHome {
    private final MainActivity home;

    KokpitHome(MainActivity home) { this.home = home; }

    /**
     * Kokpit: a car's instrument panel. RAM dial, the rolling clock with Wi‑Fi bars and data flow, disk dial;
     * the weather beside it; one row of apps; the theme's few keys. Nothing else, on purpose.
     */
    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        List<View> top = home.skRow();
        home.kokDay = home.skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans500);
        home.kokDay.setText(home.dateText);
        home.main.addView(home.kokDay, home.at(TL, 92, 64, 0, 0));
        // the instrument panel
        int[] dz = Skeletons.zone("kokpit", "dash");
        Heykel.Panel dash = new Heykel.Panel(home, Math.round(Ui.RADIUS));
        home.main.addView(dash, home.box(dz[2], dz[3], TL, dz[0], dz[1], 0, 0));
        Gauge g1 = new Gauge(home, "RAM", Ui.ACCENT), g2 = new Gauge(home, L.t("DİSK", "DISK"), Ui.INK);
        home.ramMeter.gauge = g1;
        home.diskMeter.gauge = g2;
        dash.addView(g1, home.box(320, 320, Gravity.CENTER_VERTICAL | Gravity.START, 40, 0, 0, 0));
        dash.addView(g2, home.box(320, 320, Gravity.CENTER_VERTICAL | Gravity.END, 0, 0, 40, 0));
        LinearLayout mid = new LinearLayout(home);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView hidden = home.makeClock(132, Ui.clockBold);   // the text clock keeps time; the rolling one is shown
        clock = new RollClock(home, hidden.getTextSize());
        clock.set(home.clockText);
        mid.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        Bars bars = new Bars(home);
        home.netMeter.bars = bars;
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.px(300), Ui.px(40));
        bl.topMargin = Ui.px(30);
        mid.addView(bars, bl);
        TextView wl = skCaps("WI‑FI", Ui.INK_DIM | 0xFF000000);
        home.netMeter.ext = wl;
        LinearLayout.LayoutParams wll = new LinearLayout.LayoutParams(-2, -2);
        wll.topMargin = Ui.px(12);
        mid.addView(wl, wll);
        flow = home.skText(19, Ui.INK, Ui.sans500);
        flow.setText(L.t("Veri akışı ölçülüyor", "Measuring data flow"));
        flowRx = -1;
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
        fl.topMargin = Ui.px(18);
        mid.addView(flow, fl);
        dash.addView(mid, home.box(440, -2, Gravity.CENTER, 0, 0, 0, 0));
        // the weather, the apps, the keys
        home.skWeather();
        List<View> apps = home.skApps();
        List<View> bar = home.skDock();
        home.updateMeters();
        home.main.post(() -> {
            home.skRows.add(apps);
            home.skRows.add(bar);
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();   // start on the first app, not ☰
        });
    }

    TextView skCaps(String t, int color) {
        TextView l = home.skText(14, color, Ui.sans600);
        l.setText(t);
        l.setLetterSpacing(.28f);
        return l;
    }

    // Kokpit data flow: bytes per second since the last meter tick
    TextView flow;
    RollClock clock;
    long flowRx = -1, flowTx, flowAt;

    void updateFlow() {
        if (flow == null) return;
        long rx = android.net.TrafficStats.getTotalRxBytes(), tx = android.net.TrafficStats.getTotalTxBytes();
        long now = android.os.SystemClock.elapsedRealtime();
        if (rx == android.net.TrafficStats.UNSUPPORTED) { flow.setText(""); return; }
        if (flowRx >= 0 && now > flowAt) {
            float s = (now - flowAt) / 1000f;
            flow.setText(L.t("İndirme ", "Down ") + rate((rx - flowRx) / s) + "     " + L.t("Yükleme ", "Up ") + rate((tx - flowTx) / s));
        }
        flowRx = rx; flowTx = tx; flowAt = now;
    }

    static String rate(float bytesPerSec) {
        if (bytesPerSec < 0) bytesPerSec = 0;
        if (bytesPerSec < 1_000_000f) return Math.round(bytesPerSec / 1000f) + " KB/s";
        return String.format(L.locale(), "%.1f MB/s", bytesPerSec / 1_000_000f);
    }
}
