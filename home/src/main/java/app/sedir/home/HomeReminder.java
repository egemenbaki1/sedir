package app.sedir.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;

/**
 * Whoever skipped the Home test during setup, on a TV where Home still opens its own home screen, hears about it
 * twice: a day after setup and a week after that. Then never again (Settings › Home key always shows the state).
 */
final class HomeReminder {
    static final String AT = "home_setup_at", COUNT = "home_remind_count", LAST = "home_remind_last";
    static final long DAY = 86_400_000L;

    private HomeReminder() { }

    /** Pure rule, for tests: Home does not open Sedir, and the first or second reminder is due. */
    static boolean due(boolean homeWorks, long setupAt, long now, int shown, long lastShown) {
        if (homeWorks || setupAt <= 0 || shown >= 2) return false;
        return shown == 0 ? now - setupAt >= DAY : now - lastShown >= 6 * DAY;
    }

    static void maybeShow(Activity a, SharedPreferences prefs) {
        long now = System.currentTimeMillis();
        if (!prefs.contains(AT)) { prefs.edit().putLong(AT, now).apply(); return; }   // installs from before: start counting now
        boolean works = HomeRole.state(a) != HomeRole.State.NONE;
        if (!due(works, prefs.getLong(AT, 0), now, prefs.getInt(COUNT, 0), prefs.getLong(LAST, 0))) return;
        prefs.edit().putInt(COUNT, prefs.getInt(COUNT, 0) + 1).putLong(LAST, now).apply();
        Access.dialog(new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Home tuşu Sedir'i açmıyor", "Home does not open Sedir"))
                .setMessage(L.t("Kumandadaki Home tuşu hâlâ TV'nin kendi ana ekranına gidiyor. Bir kez düzeltirsen Home her zaman Sedir'i açar. Bu durumu Ayarlar › Home tuşu satırında da görebilirsin.",
                        "The Home key on your remote still goes to the TV's own home screen. Fix it once and Home always opens Sedir. Settings › Home key shows this too."))
                .setPositiveButton(L.t("Düzelt", "Fix it"), (d, w) -> HomeRole.fix(a))
                .setNegativeButton(L.t("Sonra", "Later"), null)
                .show());
    }
}
