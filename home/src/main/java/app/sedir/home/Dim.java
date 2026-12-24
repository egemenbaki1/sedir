package app.sedir.home;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * Ekranı kısma: Mi Box HDMI'dan görüntü verdiği için televizyonun arka ışığına erişilemez; bunun yerine
 * tüm ekranın (başka uygulamalar dahil) üstüne dokunulmaz, odak almayan, ayarlanabilir koyu bir katman serilir.
 * Seviye 100 = katman yok; 5–95 arası en fazla %88 koyu, ekran okunur kalır.
 * Seviye 0 = karartma: tam siyah, TV kapanmış gibi; ama Mi Box uyumaz (ekran açık tutulur), ağ ve uzaktan erişim sürer.
 * Karartma yalnızca Sedir öndeyken durur; bir tuş ya da başka bir uygulama onu kaldırır (MainActivity).
 */
final class Dim {
    private static View veil;
    private static WindowManager.LayoutParams veilLp;
    static final String BEFORE_DARK = "dim_before_dark";

    /** Karartmanın katman koyuluğu: 0 tam siyah, diğerleri en fazla %88. */
    static float alpha(int level) { return level <= 0 ? 1f : (100 - Math.min(100, level)) / 100f * .88f; }

    /** Tuşla dönülecek parlaklık: karartmadan önceki seviye; çok karanlıksa okunur bir değer. */
    static int wakeLevel(int before) { return before <= 0 ? 50 : Math.max(20, Math.min(100, before)); }

    static boolean dark(Context c) { return level(c) <= 0; }

    /** Ekranı karartır; bir tuşla dönülecek seviyeyi hatırlar. */
    static boolean darken(Context c, int before) {
        c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putInt(BEFORE_DARK, before).apply();
        return apply(c, 0);
    }

    /** Karartmayı kaldırır: karartmadan önceki parlaklığa döner. */
    static void lift(Context c) {
        if (!dark(c)) return;
        apply(c, wakeLevel(c.getSharedPreferences("home", Context.MODE_PRIVATE).getInt(BEFORE_DARK, 100)));
    }

    static int level(Context c) {
        return c.getSharedPreferences("home", Context.MODE_PRIVATE).getInt("dim_level", 100);
    }

    static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    /** Seviyeyi uygular ve hatırlar. İzin yoksa false döner. */
    static boolean apply(Context c, int level) {
        level = Math.max(0, Math.min(100, level));
        c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putInt("dim_level", level).apply();
        Context app = c.getApplicationContext();
        WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        float alpha = alpha(level);
        // Dark, not asleep: the box stays reachable. Android 12+ caps a touch-through overlay at 80 % opacity, so the dark
        // veil takes touches instead (a TV has none; keys still go to the app, the veil never takes focus).
        int keepOn = level <= 0 ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0;
        int touch = level <= 0 ? 0 : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (level >= 100) {
            if (veil != null) { try { wm.removeView(veil); } catch (Exception ignored) { } veil = null; }
            return true;
        }
        if (!allowed(app)) return false;
        if (veil == null) {
            veil = new View(app);
            veil.setBackgroundColor(0xFF000000);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.flags = (lp.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) | keepOn | touch;
            veil.setAlpha(alpha);
            try { wm.addView(veil, lp); veilLp = lp; } catch (Exception e) { veil = null; return false; }
        } else {
            veil.setAlpha(alpha);
            int mask = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            if (veilLp != null && (veilLp.flags & mask) != (keepOn | touch)) {
                veilLp.flags = (veilLp.flags & ~mask) | keepOn | touch;
                try { wm.updateViewLayout(veil, veilLp); } catch (Exception ignored) { }
            }
        }
        return true;
    }
}
