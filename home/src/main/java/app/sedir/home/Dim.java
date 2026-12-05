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
 * Seviye 100 = katman yok, 0 = en karanlık (tam siyah değil, ekran okunur kalsın diye en fazla %88).
 */
final class Dim {
    private static View veil;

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
        float alpha = (100 - level) / 100f * .88f;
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
            veil.setAlpha(alpha);
            try { wm.addView(veil, lp); } catch (Exception e) { veil = null; return false; }
        } else {
            veil.setAlpha(alpha);
        }
        return true;
    }
}
