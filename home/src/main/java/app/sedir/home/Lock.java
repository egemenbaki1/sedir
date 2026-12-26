package app.sedir.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Child mode and business mode, behind one PIN.
 *  - Both: Settings and any app outside the allowed list ask for the PIN (an unlock lasts 10 minutes).
 *  - Child mode: a daily screen-time limit and a bedtime; when either is reached the home screen says so, then the screen goes off.
 *  - Business mode: opening hours; the screen turns on at opening and off at closing, every day.
 * A launcher can only guard what starts from it: an app's own links to other apps are that app's business.
 */
final class Lock {
    private Lock() { }

    static final String PIN = "lock_pin", KIDS = "kids_on", BIZ = "biz_on", APPS = "lock_apps",
            LIMIT = "kids_limit", BED = "kids_bed", OPEN = "biz_open", CLOSE = "biz_close";
    static final String STOP_LIMIT = "limit", STOP_BED = "bed", STOP_SESSION = "session";
    /** Timed watching: the parent hands the TV over for N minutes (pref: when it ends, ms; 0: none). */
    static final String SESSION = "kids_session_until";
    private static final long UNLOCK_MS = 10 * 60_000L;
    private static long unlockedUntil;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static boolean kids(Context c) { return p(c).getBoolean(KIDS, false) && hasPin(c); }
    static boolean biz(Context c) { return p(c).getBoolean(BIZ, false) && hasPin(c); }
    static final String GUEST = "guest_on", GUEST_APPS = "guest_apps";

    /** Guest mode: only the apps the owner picked are on the home screen; settings and leaving it need the PIN. */
    static boolean guest(Context c) { return p(c).getBoolean(GUEST, false) && hasPin(c); }
    static List<String> guestApps(Context c) { return Features.parseIds(p(c).getString(GUEST_APPS, "")); }

    /** Whether the home screen shows an app: in guest mode only the picked ones (and Sedir itself). */
    static boolean shows(boolean guest, List<String> picked, String pkg, String own) {
        return !guest || pkg == null || pkg.equals(own) || picked.contains(pkg);
    }

    static boolean shows(Context c, String pkg) { return shows(guest(c), guestApps(c), pkg, c.getPackageName()); }

    static boolean hasPin(Context c) { return p(c).getString(PIN, "").matches("\\d{4,8}"); }
    /** Something is guarded and the PIN has not been given in the last ten minutes. */
    static boolean locked(Context c) { return (kids(c) || biz(c) || guest(c)) && System.currentTimeMillis() > unlockedUntil; }
    static boolean check(Context c, String pin) {
        boolean ok = hasPin(c) && p(c).getString(PIN, "").equals(pin == null ? "" : pin.trim());
        if (ok) unlockedUntil = System.currentTimeMillis() + UNLOCK_MS;
        return ok;
    }
    static void relock() { unlockedUntil = 0; }

    static List<String> apps(Context c) { return Features.parseIds(p(c).getString(APPS, "com.google.android.youtube.tv,com.google.android.youtube.tvkids")); }
    static void setApps(Context c, List<String> pkgs) { p(c).edit().putString(APPS, String.join(",", pkgs)).apply(); }
    static boolean allowed(Context c, String pkg) {
        if (!locked(c) || pkg == null || pkg.equals(c.getPackageName())) return true;
        return guest(c) ? guestApps(c).contains(pkg) && (!kids(c) && !biz(c) || apps(c).contains(pkg)) : apps(c).contains(pkg);
    }

    // ------------------------------------------------------------------ child mode: screen time
    static String today() { Calendar k = Calendar.getInstance(); return String.format(Locale.ROOT, "%04d%02d%02d", k.get(Calendar.YEAR), k.get(Calendar.MONTH) + 1, k.get(Calendar.DAY_OF_MONTH)); }
    static int used(Context c) { return p(c).getInt("kids_used_" + today(), 0); }
    static int extra(Context c) { return p(c).getInt("kids_extra_" + today(), 0); }
    static void addExtra(Context c, int minutes) { p(c).edit().putInt("kids_extra_" + today(), extra(c) + minutes).apply(); }

    /** Why child mode stops the screen now: {@link #STOP_LIMIT}, {@link #STOP_BED} or null. Pure, for tests. */
    static String stopReason(int limit, int used, int extra, int bedHour, int hour) {
        if (bedHour > 0 && (hour >= bedHour || hour < 6)) return STOP_BED;
        if (limit > 0 && used >= limit + extra) return STOP_LIMIT;
        return null;
    }

    /** Timed watching is over: it was started and its time has come. Pure, for tests. */
    static boolean sessionOver(long until, long now) { return until > 0 && now >= until; }

    static long sessionUntil(Context c) { return p(c).getLong(SESSION, 0); }
    static boolean sessionOn(Context c) { return sessionUntil(c) > 0; }

    static void startSession(Context c, int minutes) {
        p(c).edit().putLong(SESSION, System.currentTimeMillis() + minutes * 60_000L).apply();
        RemoteService.start(c);   // the watch that ends it
    }

    static void extendSession(Context c, int minutes) {
        p(c).edit().putLong(SESSION, Math.max(System.currentTimeMillis(), sessionUntil(c)) + minutes * 60_000L).apply();
    }

    static void endSession(Context c) { p(c).edit().remove(SESSION).apply(); RemoteService.start(c); }

    static String stopReason(Context c) {
        if (sessionOver(sessionUntil(c), System.currentTimeMillis())) return STOP_SESSION;   // with or without child mode
        if (!kids(c)) return null;
        int bed = p(c).getInt(BED, 0);
        if (bed > 0 && p(c).getLong("kids_bed_pass", 0) > System.currentTimeMillis()) bed = 0;   // the parent allowed a while longer
        return stopReason(p(c).getInt(LIMIT, 0), used(c), extra(c), bed, Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
    }

    static void passBedtime(Context c, int minutes) { p(c).edit().putLong("kids_bed_pass", System.currentTimeMillis() + minutes * 60_000L).apply(); }

    /** Business mode: should the screen be on at this hour? Pure, for tests (open == close: always open). */
    static boolean openAt(int open, int close, int hour) {
        if (open == close) return true;
        return open < close ? hour >= open && hour < close : hour >= open || hour < close;
    }

    // ------------------------------------------------------------------ the watch (runs in RemoteService)
    static boolean needsWatch(Context c) { return kids(c) || biz(c) || sessionOn(c); }

    private static Handler watch;

    static void start(Context c) {
        if (watch != null) return;
        final Context app = c.getApplicationContext();
        watch = new Handler(Looper.getMainLooper());
        watch.post(new Runnable() {
            @Override public void run() {
                try { tick(app); } catch (Exception e) { android.util.Log.w("SedirHome", "lock", e); }
                if (watch != null) watch.postDelayed(this, 60_000);
            }
        });
    }

    static void stop() { if (watch != null) watch.removeCallbacksAndMessages(null); watch = null; }

    private static void tick(Context c) {
        PowerManager pm = c.getSystemService(PowerManager.class);
        boolean on = pm != null && pm.isInteractive();
        String day = today();
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (on && !kids(c) && sessionOver(sessionUntil(c), System.currentTimeMillis())) stopNow(c, STOP_SESSION);   // timed watching without child mode
        if (kids(c) && on) {
            p(c).edit().putInt("kids_used_" + day, used(c) + 1).apply();
            String why = stopReason(c);
            if (why != null) stopNow(c, why);
        }
        if (biz(c)) {
            boolean open = openAt(p(c).getInt(OPEN, 9), p(c).getInt(CLOSE, 22), hour);
            String key = "biz_did_" + day + (open ? "_open" : "_close");
            if (!p(c).getBoolean(key, false)) {   // once per change: staff may still turn it on after hours
                p(c).edit().putBoolean(key, true).apply();
                if (open && !on) wake(c);
                else if (!open && on) sleep(c);
                android.util.Log.i("SedirHome", "business hours: " + (open ? "open" : "closed"));
            }
        }
    }

    /**
     * Time is up: the home screen says so and then turns the screen off. Android lets Sedir come to the front from
     * the background only while it is already showing or while the Home key helper runs; otherwise the screen goes
     * off straight away (the helper's lock action, or ADB), and the home screen says why when it is next opened.
     */
    private static void stopNow(Context c, String why) {
        android.util.Log.i("SedirHome", "lock: " + why + " (home shown " + MainActivity.shown + ", helper " + HomeKey.running() + ")");
        if (MainActivity.shown || HomeKey.running())   // running, not only switched on: Android counts the bound service
            c.startActivity(new Intent(c, MainActivity.class).putExtra("lockstop", why)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        else {
            android.util.Log.i("SedirHome", "lock: " + why + ", Sedir can't come forward: screen off");
            sleep(c);
        }
    }

    static void wake(Context c) {
        Alarms.PendingResultHolder.wake(c);
        new Thread(() -> { try { AdbLocal.shellQuiet(c, "input keyevent KEYCODE_WAKEUP", 5555); } catch (Exception ignored) { } }, "lock-wake").start();
        c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    static void sleep(Context c) {
        new Thread(() -> { try { Power.sleepNow(c); } catch (Exception e) { android.util.Log.w("SedirHome", "lock sleep", e); } }, "lock-sleep").start();
    }

    /** Asks for the PIN on the TV; {@code ok} runs when it is right, {@code cancel} (may be null) otherwise. */
    static void ask(android.app.Activity a, String why, Runnable ok, Runnable cancel) {
        final android.widget.EditText in = new android.widget.EditText(a);
        in.setSingleLine(true);
        in.setHint(L.t("PIN", "PIN"));   // an empty field says what it is for (a screen reader read nothing: adlar-ekran.py)
        in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(a);
        wrap.setPadding(Ui.px(40), Ui.px(10), Ui.px(40), 0);
        wrap.addView(in);
        final boolean[] done = {false};
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("PIN", "PIN"))
                .setMessage(why)
                .setView(ScanKeys.wrap(a, wrap, in, true))
                .setPositiveButton(L.t("Aç", "Unlock"), (x, w) -> {
                    done[0] = true;
                    if (check(a, in.getText().toString())) ok.run();
                    else {
                        android.widget.Toast.makeText(a, L.t("PIN yanlış", "Wrong PIN"), android.widget.Toast.LENGTH_SHORT).show();
                        if (cancel != null) cancel.run();
                    }
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), (x, w) -> { done[0] = true; if (cancel != null) cancel.run(); })
                .setOnDismissListener(x -> { if (!done[0] && cancel != null) cancel.run(); })
                .create();
        d.show(); Access.dialog(d);
        in.requestFocus();
    }

    static List<String> hours() { List<String> h = new ArrayList<>(); for (int i = 0; i < 24; i++) h.add(String.format(Locale.ROOT, "%02d:00", i)); return h; }
}
