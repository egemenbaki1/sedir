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

    static final long LATE_MAX = 10 * 60_000L;

    /**
     * What to say for an alarm meant for {@code target} that came at {@code now}: that slot's time, said as it was
     * meant; nothing when it is over ten minutes late (a wrong time is worse than none), at night, or already said.
     * Pure: tested.
     */
    static String decide(long target, long now, long lastSaid) {
        if (target <= 0 || target == lastSaid) return null;
        if (now - target > LATE_MAX) return null;
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(target);
        int h = k.get(Calendar.HOUR_OF_DAY);
        if (quiet(h)) return null;
        return words(h, k.get(Calendar.MINUTE));
    }

    private static final String LAST = "chime_last";

    static void rearm(Context c) { rearm(c, System.currentTimeMillis()); }

    /** Sets the alarm for the first slot after {@code after}; the slot's own time rides along in the intent. */
    static void rearm(Context c, long after) {
        Context app = c.getApplicationContext();
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) return;
        int every = Access.prefs(app).getInt(KEY, 0);
        long at = next(after, every);
        PendingIntent pi = PendingIntent.getBroadcast(app, REQ, new Intent(app, Fire.class).putExtra("at", at),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (at < 0) { am.cancel(pi); return; }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); }
    }

    public static class Fire extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            long now = System.currentTimeMillis(), target = intent.getLongExtra("at", -1);
            rearm(app, Math.max(now, target));   // the next one after this slot, even if this alarm came a few seconds early
            if (Access.prefs(app).getInt(KEY, 0) <= 0) return;
            ring(app, target, now);
        }
    }

    /** Says the slot, unless it's late, night, already said, or something is playing. Debug builds call it too. */
    static void ring(Context app, long target, long now) {
        String w = decide(target, now, Access.prefs(app).getLong(LAST, 0));
        if (w == null) { Log.i(TAG, "not said: late " + (now - target) / 1000 + " s, night, or said already"); return; }
        AudioManager au = app.getSystemService(AudioManager.class);
        if (au != null && au.isMusicActive() && !Access.talking()) { Log.i(TAG, "something is playing: not said"); return; }
        Access.prefs(app).edit().putLong(LAST, target).apply();
        Access.speak(app, w, false);   // queued: the guide's sentence is not cut off
    }
}
