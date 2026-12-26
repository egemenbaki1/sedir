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

    private static final int REQ_WARN = 7302;
    static final int WARN_SEC = 60, MORE_MIN = 15;
    private static final String WARN = "app.sedir.home.SLEEP_WARN";

    private static PendingIntent pi(Context c) {
        Intent i = new Intent(c, SleepReceiver.class).setAction("app.sedir.home.SLEEP");
        return PendingIntent.getBroadcast(c, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** A minute before: a warning on the screen (and aloud with the spoken guide); any key gives 15 more minutes. */
    private static PendingIntent warnPi(Context c) {
        Intent i = new Intent(c, SleepReceiver.class).setAction(WARN);
        return PendingIntent.getBroadcast(c, REQ_WARN, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** When the warning comes: {@code WARN_SEC} before the end, or at once for a timer shorter than that. */
    static long warnAt(long now, long at) { return Math.max(now, at - WARN_SEC * 1000L); }

    /** minutes sonra ekranı kapat (0 veya altı: iptal). */
    static void schedule(Context c, int minutes) { scheduleSeconds(c, minutes * 60); }

    static void scheduleSeconds(Context c, int seconds) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        am.cancel(pi(c));
        am.cancel(warnPi(c));
        long now = System.currentTimeMillis(), at = seconds > 0 ? now + seconds * 1000L : 0;
        c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putLong("sleep_at", at)
                .putLong("sleep_at_el", seconds > 0 ? android.os.SystemClock.elapsedRealtime() + seconds * 1000L : 0)
                .putInt("sleep_boot", Timers.bootCount(c)).apply();
        if (seconds <= 0) return;
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c));   // kept as it was: the TV sleeps even if no warning can show
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, warnAt(now, at), warnPi(c));
        android.util.Log.i("SedirHome", "sleep timer: " + seconds + " s, warning " + (warnAt(now, at) - now) / 1000 + " s from now");
    }

    /**
     * After Sedir is updated or the clock changes, Android has dropped the alarms: set again for the same moment, so an
     * update never quietly cancels a timer someone counts on. After a restart the timer is gone, as on the TV's own.
     */
    static void rearm(Context c, boolean boot) {
        long at = c.getSharedPreferences("home", Context.MODE_PRIVATE).getLong("sleep_at", 0), left = at - System.currentTimeMillis();
        if (at <= 0) return;
        if (!boot) {   // the clock moved (TIME_SET): the timer is a length of time, kept on the box's own clock
            android.content.SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
            long fixed = Timers.wallEnd(at, p.getLong("sleep_at_el", 0), p.getInt("sleep_boot", -1), Timers.bootCount(c),
                    System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime());
            left = fixed - System.currentTimeMillis();
        }
        if (boot || left <= 0) { c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putLong("sleep_at", 0).apply(); return; }
        scheduleSeconds(c, (int) Math.ceil(left / 1000.0));
        android.util.Log.i("SedirHome", "sleep timer rearmed, " + left / 1000 + " s left");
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
        if (WARN.equals(intent.getAction())) {
            long left = app.getSharedPreferences("home", Context.MODE_PRIVATE).getLong("sleep_at", 0) - System.currentTimeMillis();
            android.util.Log.i("SedirHome", "sleep timer warning, " + left / 1000 + " s left");
            if (left > 0 && left <= (WARN_SEC + 30) * 1000L) Asleep.showTimer(app, (int) Math.ceil(left / 1000.0));
            return;
        }
        app.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putLong("sleep_at", 0).apply();
        Asleep.closeTimer(app);
        final PendingResult r = goAsync();
        new Thread(() -> {
            try { Power.sleepNow(app); }
            catch (Exception e) { android.util.Log.w("SedirHome", "uyku zamanlayıcısı", e); }
            finally { r.finish(); }
        }, "uyku").start();
    }
}
