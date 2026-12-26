package app.sedir.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * A countdown timer ("in 10 minutes": the oven, a medicine, the laundry). When it ends it is said aloud and shown in
 * very large type on a full screen until a key is pressed, like a talking reminder; the screen also flashes when the
 * visual alarm is on (KULLANICI-ISTEKLERI İ2 item 5: alarm and timer warn by light and large text, not only sound).
 * The sleep timer is a different thing: it turns the TV off.
 */
final class Timers {
    private static final String TAG = "SedirTimer", END = "timer_end", LEN = "timer_len";
    private static final int REQ = 7701;
    /** Minutes offered in the alarm panel. */
    static final int[] CHOICES = {1, 3, 5, 10, 15, 20, 30, 45, 60, 90};

    private Timers() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static void start(Context c, int minutes) { startSeconds(c, minutes * 60); }

    static void startSeconds(Context c, int seconds) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        prefs(c).edit().putLong(END, end).putInt(LEN, seconds).apply();
        arm(c, end);
        Log.i(TAG, "set: " + seconds + " s");
    }

    /**
     * After Sedir is updated, the clock changes or the box starts: Android dropped the alarm, so it is set again for
     * the same end. One that ended meanwhile rings now if it is under 10 minutes late (a cake in the oven), else is dropped.
     */
    static void rearm(Context c) {
        long end = prefs(c).getLong(END, 0), now = System.currentTimeMillis();
        if (end <= 0) return;
        if (end > now) { arm(c, end); Log.i(TAG, "rearmed: " + (end - now) / 1000 + " s left"); }
        else if (now - end <= 10 * 60_000L) { Log.i(TAG, "rearm: ended " + (now - end) / 1000 + " s ago, ringing now"); fire(c.getApplicationContext()); }
        else { prefs(c).edit().remove(END).remove(LEN).apply(); Log.i(TAG, "rearm: ended long ago, dropped"); }
    }

    private static void arm(Context c, long end) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = pi(c);
        am.cancel(pi);
        try {
            PendingIntent show = PendingIntent.getActivity(c, REQ + 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(end, show), pi);   // on time even while the box sleeps
        } catch (SecurityException noExact) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi);
        }
        // Android 14+ gives no exact alarms by default, and the inexact one came 45 s late on a 1-minute timer
        // (emulator, 26 Dec): while Sedir runs, its own clock rings on the second; the alarm stays as the fallback
        final Context app = c.getApplicationContext();
        ui().removeCallbacksAndMessages(TOKEN);
        ui().postAtTime(() -> fire(app), TOKEN, android.os.SystemClock.uptimeMillis() + Math.max(0, end - System.currentTimeMillis()));
    }

    private static android.os.Handler ui;

    private static synchronized android.os.Handler ui() {   // made on first use: the class also loads in plain JVM tests
        if (ui == null) ui = new android.os.Handler(android.os.Looper.getMainLooper());
        return ui;
    }
    private static final Object TOKEN = new Object();

    static void cancel(Context c) {
        prefs(c).edit().remove(END).remove(LEN).apply();
        ui().removeCallbacksAndMessages(TOKEN);
        c.getSystemService(AlarmManager.class).cancel(pi(c));
        Log.i(TAG, "cancelled");
    }

    /** Milliseconds left, or -1 when no timer runs. */
    static long left(Context c) {
        long end = prefs(c).getLong(END, 0);
        return end <= 0 ? -1 : Math.max(0, end - System.currentTimeMillis());
    }

    /** "12 dk kaldı" / "40 sn kaldı" for the panel and the home line. */
    static String leftText(long ms) {
        long s = (ms + 999) / 1000;
        if (s >= 60) { long m = (s + 59) / 60; return L.t(m + " dk kaldı", m + " min left"); }
        return L.t(s + " sn kaldı", s + " s left");
    }

    /** What the end screen says: "Zamanlayıcı bitti (10 dakika)". */
    static String doneText(int seconds) {
        String len = seconds >= 60 && seconds % 60 == 0 ? L.t(seconds / 60 + " dakika", seconds / 60 + (seconds == 60 ? " minute" : " minutes"))
                : L.t(seconds + " saniye", seconds + " seconds");
        return L.t("Zamanlayıcı bitti (" + len + ")", "Timer done (" + len + ")");
    }

    private static PendingIntent pi(Context c) {
        return PendingIntent.getBroadcast(c, REQ, new Intent(c, Fire.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static class Fire extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) { fire(context.getApplicationContext()); }
    }

    /** The end: from Sedir's own clock or the alarm, whichever comes first (the second finds the timer gone). */
    static synchronized void fire(Context app) {
        {
            long end = prefs(app).getLong(END, 0);
            int len = prefs(app).getInt(LEN, 0);
            long now = System.currentTimeMillis();
            if (end <= 0 || now < end - 5000) return;   // cancelled, or not yet (a stale alarm)
            prefs(app).edit().remove(END).remove(LEN).apply();
            boolean late = now - end > Reminders.LATE_MAX;
            String text = doneText(len) + (late ? L.t(" (geç)", " (late)") : "");
            Log.i(TAG, "done: " + text);
            Reminders.louder(app);
            Access.speak(app, text + Reminders.CLOSE_SAID, true);
            String clock = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(new java.util.Date(end));
            try {
                app.startActivity(new Intent(app, Reminders.Screen.class).putExtra("text", text).putExtra("time", clock)
                        .putExtra("spoken", true).putExtra("kind", L.t("Zamanlayıcı", "Timer")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            } catch (Exception e) { Log.w(TAG, "show: " + e); }
        }
    }
}
