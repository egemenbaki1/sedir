package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The way out when Sedir keeps crashing (ACIKLAR #4). The Home key helper always opens Sedir; if Sedir dies at
 * start, every Home press would land in the same crash and the TV's own home screen would be out of reach. So each
 * crash is written down (synchronously, before the process dies), and while Sedir is crash-looping the helper lets
 * Home through to the TV's own home screen. After a quiet spell, or once Sedir has stayed up, Home is Sedir's again.
 */
final class CrashLoop {
    static final int CRASHES = 3;                    // this many crashes...
    static final long WINDOW_MS = 2 * 60_000;        // ...within two minutes is a loop
    static final long HOLD_MS = 10 * 60_000;         // Home goes to the TV's own home screen for ten minutes after the last one
    static final long STABLE_MS = 20_000;            // a home screen that stayed up this long clears the record
    private static final String PREFS = "crashloop", KEY = "times";

    private CrashLoop() { }

    /** Adds a crash at {@code now} to the record "t1,t2,..." and keeps the last {@link #CRASHES}. */
    static String add(String record, long now) {
        StringBuilder out = new StringBuilder();
        long[] t = parse(record);
        int from = Math.max(0, t.length - (CRASHES - 1));
        for (int i = from; i < t.length; i++) out.append(t[i]).append(',');
        return out.append(now).toString();
    }

    /** Is Sedir crash-looping at {@code now}: {@link #CRASHES} crashes within the window, the last one recent? */
    static boolean looping(String record, long now) {
        long[] t = parse(record);
        if (t.length < CRASHES) return false;
        long first = t[t.length - CRASHES], last = t[t.length - 1];
        return last - first <= WINDOW_MS && now >= last && now - last <= HOLD_MS;
    }

    static long[] parse(String record) {
        if (record == null || record.isEmpty()) return new long[0];
        String[] p = record.split(",");
        long[] t = new long[p.length];
        int n = 0;
        for (String s : p) {
            try { t[n] = Long.parseLong(s.trim()); n++; } catch (NumberFormatException ignored) { }
        }
        return java.util.Arrays.copyOf(t, n);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Writes the crash down; commit(), since the process is about to die. */
    static void record(Context c) {
        SharedPreferences p = prefs(c);
        p.edit().putString(KEY, add(p.getString(KEY, ""), System.currentTimeMillis())).commit();
    }

    static boolean looping(Context c) { return looping(prefs(c).getString(KEY, ""), System.currentTimeMillis()); }

    /** The home screen has stayed up: crashes before this no longer count. */
    static void clear(Context c) {
        SharedPreferences p = prefs(c);
        if (p.contains(KEY)) p.edit().remove(KEY).apply();
    }

    /** Puts the recorder in front of the default handler, once per process. */
    static void install(Context c) {
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        if (next instanceof Recorder) return;
        Thread.setDefaultUncaughtExceptionHandler(new Recorder(app, next));
    }

    private static final class Recorder implements Thread.UncaughtExceptionHandler {
        private final Context app;
        private final Thread.UncaughtExceptionHandler next;

        Recorder(Context app, Thread.UncaughtExceptionHandler next) { this.app = app; this.next = next; }

        @Override public void uncaughtException(Thread t, Throwable e) {
            try { record(app); } catch (Throwable ignored) { }
            Diag.saveCrash(app, t, e);
            if (next != null) next.uncaughtException(t, e);
        }
    }
}
