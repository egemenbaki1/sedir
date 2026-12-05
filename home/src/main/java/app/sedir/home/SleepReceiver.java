package app.sedir.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Uyku zamanlayıcısı: kurulan saatte ekranı kapatır (cihazın kendi ADB'si üzerinden KEYCODE_SLEEP).
 * Android'in alarm sistemiyle kurulur; ana ekran arka planda olsa (film izlerken) da çalışır.
 */
public class SleepReceiver extends BroadcastReceiver {
    private static final int REQ = 7301;

    private static PendingIntent pi(Context c) {
        Intent i = new Intent(c, SleepReceiver.class).setAction("app.sedir.home.SLEEP");
        return PendingIntent.getBroadcast(c, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** minutes sonra ekranı kapat (0 veya altı: iptal). */
    static void schedule(Context c, int minutes) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        am.cancel(pi(c));
        long at = minutes > 0 ? System.currentTimeMillis() + minutes * 60_000L : 0;
        c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putLong("sleep_at", at).apply();
        if (minutes > 0) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c));
    }

    /** Kalan dakika; kurulu değilse -1. */
    static int remaining(Context c) {
        long at = c.getSharedPreferences("home", Context.MODE_PRIVATE).getLong("sleep_at", 0);
        long left = at - System.currentTimeMillis();
        return at <= 0 || left <= 0 ? -1 : (int) Math.ceil(left / 60_000.0);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        app.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putLong("sleep_at", 0).apply();
        final PendingResult r = goAsync();
        new Thread(() -> {
            try { AdbLocal.shell(app, "input keyevent KEYCODE_SLEEP", 5555); }
            catch (Exception e) { android.util.Log.w("SedirHome", "uyku zamanlayıcısı", e); }
            finally { r.finish(); }
        }, "uyku").start();
    }
}
