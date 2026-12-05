package app.sedir.home;

import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Ortak animasyon saati: hareketli görünümler (kadranlar, saat, Wi‑Fi çubukları, ekolayzır) kendi zamanlayıcılarını
 * kurmak yerine buraya kaydolur; hepsi aynı karede yeniden çizilir. Sakin hareketler ~15 kare/sn, hızlı olan (ekolayzır,
 * ibre süpürmesi) istediğinde ~30 kare/sn. Böylece Mi Box'ın ana iş parçacığı boğulmaz.
 */
final class Pulse {
    private Pulse() { }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final List<View> views = new ArrayList<>();
    private static boolean fast, posted;

    /** onDraw sonunda çağrılır: bir sonraki ortak karede yeniden çiz. */
    static void want(View v, boolean quick) {
        if (!Motion.on() || !v.isShown() || !v.hasWindowFocus()) return;
        if (!views.contains(v)) views.add(v);
        fast |= quick;
        if (!posted) { posted = true; UI.postDelayed(TICK, quick ? 33 : 66); }
    }

    private static final Runnable TICK = new Runnable() {
        @Override public void run() {
            posted = false;
            fast = false;
            List<View> now = new ArrayList<>(views);
            views.clear();
            for (View v : now) if (v.isAttachedToWindow()) v.invalidate();
        }
    };
}
