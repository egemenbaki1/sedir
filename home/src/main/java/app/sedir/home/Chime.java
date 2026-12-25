package app.sedir.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.util.Log;

import java.util.Calendar;

/**
 * The talking clock: every hour (or half hour) Sedir says the time, so someone who can't see the screen always knows it.
 * Quiet at night (22:00–08:00) and while something is playing, so it never talks over a film or a sleeping house.
 */
final class Chime {
    private Chime() { }

    static final String KEY = "a11y_chime";   // minutes between: 0 off, 30, 60
    private static final String TAG = "SedirChime";
    private static final int REQ = 7701;
    static final int QUIET_FROM = 22, QUIET_TO = 8;

    /** The next whole hour (or half hour) after now; -1 when off. Pure: tested. */
    static long next(long now, int every) {
        if (every <= 0) return -1;
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(now);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        int m = k.get(Calendar.MINUTE);
        int step = every >= 60 ? 60 : 30;
        int add = step - (m % step);
        k.add(Calendar.MINUTE, add);
        return k.getTimeInMillis();
    }

    /** Night: nothing is said. Pure: tested. */
    static boolean quiet(int hour) { return hour >= QUIET_FROM || hour < QUIET_TO; }

    /** "Saat 14" or "Saat 14 buçuk": short, and read naturally by Turkish voices. Pure: tested. */
    static String words(int hour, int minute) {
        if (minute == 30) return L.t("Saat " + hour + " buçuk", "It's half past " + hour);
        if (minute == 0) return L.t("Saat " + hour, "It's " + hour + " o'clock");
        return L.t(String.format(java.util.Locale.ROOT, "Saat %d:%02d", hour, minute), String.format(java.util.Locale.ROOT, "It's %d:%02d", hour, minute));
    }

    static void rearm(Context c) {
        Context app = c.getApplicationContext();
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getBroadcast(app, REQ, new Intent(app, Fire.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        int every = Access.prefs(app).getInt(KEY, 0);
        long at = next(System.currentTimeMillis(), every);
        if (at < 0) { am.cancel(pi); return; }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); }
    }

    public static class Fire extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            rearm(app);   // the next one first
            if (Access.prefs(app).getInt(KEY, 0) <= 0) return;
            Calendar k = Calendar.getInstance();
            ring(app, k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE));
        }
    }

    /** Says the slot this hour and minute belong to, unless it's night or something is playing. Debug builds call it too. */
    static void ring(Context app, int h, int m) {
        {
            // the alarm can come a little late: round to the slot it was for
            int slot = m < 15 ? 0 : m < 45 ? 30 : 0;
            if (m >= 45) h = (h + 1) % 24;
            if (quiet(h)) { Log.i(TAG, "quiet hours: " + h + ":" + slot); return; }
            AudioManager au = app.getSystemService(AudioManager.class);
            if (au != null && au.isMusicActive() && !Access.talking()) { Log.i(TAG, "something is playing: not said"); return; }
            Access.speak(app, words(h, slot), true);
        }
    }
}
