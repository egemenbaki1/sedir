package app.sedir.home;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Talking reminders (Erişilebilirlik): "İlaç zamanı" at 14:00 every day, said aloud and shown in very large type on
 * a full screen until a key is pressed, repeated a few times if nobody answers. For someone who can't read a clock,
 * can't see a small notification, or can't hear (the screen also flashes when the visual alarm is on). The words
 * are the person's own; nothing leaves the TV.
 */
final class Reminders {
    private static final String PREF = "reminders", TAG = "SedirReminder";
    private static final int REQ = 7601;
    private static final String ARMED = "rem_armed_at";
    /** A reminder is shown at most this late (the box was off, or Android held the alarm): a medicine hours late could be a second dose. */
    static final long LATE_MAX = 30 * 60_000L;

    static final class Item {
        int id, hour, minute, days;   // days: bit0 Monday … bit6 Sunday; 0 = once
        boolean on = true;
        String text = "";

        String time() { return String.format(java.util.Locale.ROOT, "%02d:%02d", hour, minute); }

        String daysText() {
            if (days == 0) return L.t("Bir kez", "Once");
            if (days == 0x7F) return L.t("Her gün", "Every day");
            if (days == 0x1F) return L.t("Hafta içi", "Weekdays");
            if (days == 0x60) return L.t("Hafta sonu", "Weekends");
            return L.t("Seçili günler", "Some days");
        }

        JSONObject json() throws Exception {
            return new JSONObject().put("id", id).put("h", hour).put("m", minute).put("d", days).put("on", on).put("t", text);
        }

        static Item of(JSONObject o) {
            Item i = new Item();
            i.id = o.optInt("id"); i.hour = o.optInt("h"); i.minute = o.optInt("m"); i.days = o.optInt("d");
            i.on = o.optBoolean("on", true); i.text = o.optString("t");
            return i;
        }
    }

    private Reminders() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static List<Item> all(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString(PREF, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Item.of(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        return out;
    }

    static void save(Context c, List<Item> list) {
        JSONArray a = new JSONArray();
        try { for (Item i : list) a.put(i.json()); } catch (Exception ignored) { }
        prefs(c).edit().putString(PREF, a.toString()).apply();
        rearm(c);
    }

    /** Whether Android lets reminders ring on the minute (Android 12+ asks for it; older boxes always do). */
    static boolean exactAllowed(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 31) return true;
        android.app.AlarmManager am = c.getSystemService(android.app.AlarmManager.class);
        return am != null && am.canScheduleExactAlarms();
    }

    static void add(Context c, Item it) {
        List<Item> list = all(c);
        int max = 0;
        for (Item i : list) max = Math.max(max, i.id);
        it.id = max + 1;
        list.add(it);
        save(c, list);
    }

    static void remove(Context c, int id) {
        List<Item> list = all(c);
        list.removeIf(i -> i.id == id);
        save(c, list);
    }

    /** Changes an existing reminder. A new time turns it on (an edited "once" one rings again); new words alone keep it as it was. */
    static void update(Context c, int id, String text, int hour, int minute, int days, boolean turnOn) {
        List<Item> list = all(c);
        for (Item i : list) if (i.id == id) { i.text = text; i.hour = hour; i.minute = minute; i.days = days; if (turnOn) i.on = true; }
        save(c, list);
    }

    /** The minute list: every 5 minutes, plus the reminder's own minute when it is not one of them (08:07 stays 08:07). Pure: tested. */
    static int[] minuteChoices(int current) {
        boolean extra = current >= 0 && current % 5 != 0;
        int[] out = new int[12 + (extra ? 1 : 0)];
        int k = 0;
        for (int i = 0; i < 12; i++) {
            if (extra && current < i * 5 && (k == i)) out[k++] = current;
            out[k++] = i * 5;
        }
        if (extra && k < out.length) out[k] = current;   // after 55
        return out;
    }

    static void toggle(Context c, int id, boolean on) {
        List<Item> list = all(c);
        for (Item i : list) if (i.id == id) i.on = on;
        save(c, list);
    }

    /**
     * Everything due between the armed time and now: two reminders at the same minute, or one that came while the
     * alarm was late, are all shown, not left for tomorrow. Pure: tested.
     */
    static List<Item> due(List<Item> list, long armedAt, long now) {
        List<Item> out = new ArrayList<>();
        for (Item i : list) {   // from the armed minute on, not the one before; older than half an hour: let go
            long t = next(i, Math.max(armedAt, now - LATE_MAX) - 1);
            if (t > 0 && t <= now) out.add(i);
        }
        return out;
    }

    /** "Once" reminders whose moment passed more than half an hour ago, unseen: turned off, never moved to tomorrow. Pure: tested. */
    static List<Item> expiredOnce(List<Item> list, long armedAt, long now) {
        List<Item> out = new ArrayList<>();
        for (Item i : list) {
            if (i.days != 0 || !i.on) continue;
            long t = next(i, armedAt - 1);
            if (t > 0 && t < now - LATE_MAX) out.add(i);
        }
        return out;
    }

    /** True when this item's moment was more than two minutes before now (said as "missed, at HH:MM"). */
    static boolean isLate(Item i, long now) {
        long at = next(i, now - LATE_MAX - 1);
        return at > 0 && now - at > 2 * 60_000L;
    }

    /** When an item next comes, after {@code now} (ms), or -1. Pure but for the calendar: tested. */
    static long next(Item it, long now) {
        if (!it.on) return -1;
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(now);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        k.set(Calendar.HOUR_OF_DAY, it.hour);
        k.set(Calendar.MINUTE, it.minute);
        for (int d = 0; d < 8; d++) {
            if (k.getTimeInMillis() > now) {
                int dow = (k.get(Calendar.DAY_OF_WEEK) + 5) % 7;   // Monday 0 … Sunday 6
                if (it.days == 0 || (it.days & (1 << dow)) != 0) return k.getTimeInMillis();
            }
            k.add(Calendar.DAY_OF_MONTH, 1);
        }
        return -1;
    }

    /** Too late to say: a "once" reminder over half an hour late is turned off, never set for tomorrow. Every path calls this. */
    static void letGoStale(Context c, long armed, long now) {
        if (armed <= 0 || armed > now) return;
        List<Item> gone = expiredOnce(all(c), armed, now);
        if (gone.isEmpty()) return;
        List<Item> list = all(c);
        for (Item g : gone) for (Item x : list) if (x.id == g.id) x.on = false;
        JSONArray a = new JSONArray();
        try { for (Item i : list) a.put(i.json()); } catch (Exception ignored) { }
        prefs(c).edit().putString(PREF, a.toString()).apply();   // written directly: no rearm from here
        Log.i(TAG, "let go (over 30 min late): " + gone.size());
    }

    /** Sets the one system alarm for the soonest reminder (again after each one, at boot and when the list changes). */
    static void rearm(Context c) {
        long now = System.currentTimeMillis(), best = -1;
        long armed = prefs(c).getLong(ARMED, 0);
        if (armed > 0 && armed <= now) {   // the alarm is late (no exact access) and something is resetting it: show what's due first
            letGoStale(c, armed, now);
            List<Item> due = due(all(c), armed, now);
            if (!due.isEmpty()) { ring(c, due); return; }   // ring() sets the next one
        }
        Item pick = null;
        for (Item i : all(c)) { long t = next(i, now); if (t > 0 && (best < 0 || t < best)) { best = t; pick = i; } }
        AlarmManager am = c.getSystemService(AlarmManager.class);
        Intent fire = new Intent(c, Fire.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, REQ, fire, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        if (pick == null) return;
        prefs(c).edit().putLong(ARMED, best).apply();
        fire.putExtra("id", pick.id);
        pi = PendingIntent.getBroadcast(c, REQ, fire, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            PendingIntent show = PendingIntent.getActivity(c, REQ + 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(best, show), pi);   // on time even while the box sleeps
        } catch (SecurityException noExact) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi);
        }
        Log.i(TAG, "next: " + pick.time() + " " + pick.text);
    }

    static void show(Context c, Item it) { show(c, it.time(), it.text); }

    static void show(Context c, String time, String text) {
        try {
            c.startActivity(new Intent(c, Screen.class).putExtra("text", text).putExtra("time", time)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Exception e) { Log.w(TAG, "show: " + e); }
    }

    public static class Fire extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            long now = System.currentTimeMillis();
            long armed = prefs(app).getLong(ARMED, now);
            letGoStale(app, armed, now);   // an alarm itself over 30 min late: the stale "once" ones go first
            List<Item> due = due(all(app), armed, now);
            if (due.isEmpty()) { prefs(app).edit().remove(ARMED).apply(); rearm(app); return; }
            ring(app, due);
        }
    }

    /** Shows and says the due reminders, turns off the "once" ones and sets the next. */
    static void ring(Context app, List<Item> due) {
        long now = System.currentTimeMillis();
        List<Item> sorted = new ArrayList<>(due);   // on time first, then the late ones, each said with its own time
        java.util.Collections.sort(sorted, (x, y) -> Boolean.compare(isLate(x, now), isLate(y, now)));
        due = sorted;
        boolean late = isLate(due.get(0), now);   // the first one heads the screen: only all-late says "missed"
        List<Item> list = all(app);
        for (Item d : due) if (d.days == 0) for (Item x : list) if (x.id == d.id) x.on = false;   // once: done
        prefs(app).edit().remove(ARMED).apply();   // these are handled: rearm must not show them again
        save(app, list);   // also sets the next one
        StringBuilder words = new StringBuilder();
        for (Item d : due) words.append(words.length() > 0 ? "\n" : "").append(d.text)
                .append(isLate(d, now) && (!late || !d.time().equals(due.get(0).time()))
                        ? L.t(" (kaçırılan, saat ", " (missed, ") + d.time() + ")" : "");
        Log.i(TAG, "now: " + due.get(0).time() + " " + words.toString().replace('\n', '/'));
        louder(app);
        // said at once from here too: if Android keeps the screen from opening, the words are still heard
        String head = late ? L.t("Kaçırılan hatırlatma, saat " + due.get(0).time() + ": ", "Missed reminder, " + due.get(0).time() + ": ")
                : L.t("Hatırlatma: ", "Reminder: ");
        Access.speak(app, head + words.toString().replace("\n", ". ") + CLOSE_SAID, true);
        try {
            app.startActivity(new Intent(app, Screen.class).putExtra("text", words.toString()).putExtra("time", due.get(0).time())
                    .putExtra("late", late).putExtra("spoken", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Exception e) { Log.w(TAG, "show: " + e); }
    }

    static final String CLOSE_SAID = L.t(". Kapatmak için bir tuşa basın.", ". Press any key to close.");

    /** A TV turned all the way down would say the reminder to nobody: at least half volume, for a minute and a half. */
    static void louder(Context c) {
        android.media.AudioManager am = c.getSystemService(android.media.AudioManager.class);
        if (am == null) return;
        int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC), was = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
        int want = Math.max(1, max / 2);
        final boolean muted = am.isStreamMute(android.media.AudioManager.STREAM_MUSIC);
        if (am.isVolumeFixed()) { Log.i(TAG, "volume fixed by the TV: left as it is"); return; }
        if (was >= want && !muted) return;
        try {
            am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, want, 0);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    if (am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) != want) return;   // changed meanwhile: theirs
                    if (!muted) am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, was, 0);   // muted, the level reads 0: keep this one under the mute
                    if (muted) am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_MUTE, 0);   // muted before: muted again
                } catch (Exception ignored) { }
            }, 95_000);
            Log.i(TAG, "volume " + was + (muted ? " (muted)" : "") + " -> " + want + " for the reminder");
        } catch (Exception e) { Log.w(TAG, "volume: " + e); }
    }

    /** The reminder itself: the words very large, said aloud every 30 s (3 times), until any key. */
    public static final class Screen extends Activity {
        private final Handler h = new Handler(Looper.getMainLooper());
        private String text = "";
        private int said;
        private boolean flash, lit;
        private LinearLayout box;
        private TextView timeV, wordsV, hintV;
        private long createdAt, heldDown = -1;

        private final Runnable sayAgain = new Runnable() {
            @Override public void run() {
                if (said >= 3) return;
                said++;
                if (said > 1 || !getIntent().getBooleanExtra("spoken", false))
                    Access.speak(Screen.this, (getIntent().getBooleanExtra("late", false)
                            ? L.t("Kaçırılan hatırlatma, saat " + getIntent().getStringExtra("time") + ": ", "Missed reminder, " + getIntent().getStringExtra("time") + ": ")
                            : getIntent().hasExtra("kind") ? getIntent().getStringExtra("kind") + ": " : L.t("Hatırlatma: ", "Reminder: ")) + text.replace("\n", ". ")
                            + CLOSE_SAID, true);
                h.postDelayed(this, 30_000);
            }
        };

        private final Runnable blink = new Runnable() {
            @Override public void run() {
                lit = !lit;
                box.setBackgroundColor(lit ? 0xFFFFC24D : Color.BLACK);
                int ink = lit ? Color.BLACK : Color.WHITE;   // readable on both: black on amber, white on black
                wordsV.setTextColor(ink);
                hintV.setTextColor(ink);
                timeV.setTextColor(lit ? Color.BLACK : 0xFFFFC24D);
                wordsV.setShadowLayer(lit ? 0 : Ui.px(6), 0, 0, Color.BLACK);
                h.postDelayed(this, 1000);
            }
        };

        @Override protected void onCreate(Bundle b) {
            super.onCreate(b);
            if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            createdAt = android.os.SystemClock.uptimeMillis();
            text = getIntent().getStringExtra("text");
            if (text == null) text = "";
            flash = Access.on(this, Access.FLASH);
            box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setBackgroundColor(Color.BLACK);
            TextView time = new TextView(this);
            boolean late = getIntent().getBooleanExtra("late", false);
            String kind = getIntent().getStringExtra("kind");   // another sender's name for the screen (Timers: "Zamanlayıcı")
            time.setText((late ? L.t("Kaçırılan hatırlatma  ·  saat ", "Missed reminder  ·  ") : kind != null ? kind + "  ·  " : L.t("Hatırlatma  ·  ", "Reminder  ·  "))
                    + getIntent().getStringExtra("time"));
            time.setTextColor(0xFFFFC24D);
            time.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(44));
            time.setGravity(Gravity.CENTER);
            box.addView(time);
            timeV = time;
            TextView words = new TextView(this);
            words.setText(text);
            words.setTextColor(Color.WHITE);
            words.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            words.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(120));
            words.setGravity(Gravity.CENTER);
            words.setShadowLayer(Ui.px(6), 0, 0, Color.BLACK);
            words.setPadding(Ui.px(80), Ui.px(24), Ui.px(80), Ui.px(40));
            box.addView(words);
            wordsV = words;
            TextView hint = new TextView(this);
            hint.setText(L.t("Kapatmak için bir tuşa basın", "Press any key to close"));
            hint.setTextColor(0xFFDEDEE2);
            hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(34));
            hint.setGravity(Gravity.CENTER);
            box.addView(hint);
            hintV = hint;
            setContentView(box);
            ColorAid.cover(getWindow().getDecorView());
            box.setContentDescription(text);
            h.postDelayed(sayAgain, 600);
            if (flash) h.post(blink);
            h.postDelayed(this::finish, 10 * 60_000L);   // nobody there: gone after ten minutes
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            int c = e.getKeyCode();
            if (c == KeyEvent.KEYCODE_VOLUME_UP || c == KeyEvent.KEYCODE_VOLUME_DOWN || c == KeyEvent.KEYCODE_VOLUME_MUTE) return super.dispatchKeyEvent(e);
            // only a press that began on this screen, after a moment: a key already held when it came up doesn't close it
            int slow = Access.prefs(this).getInt(Access.SLOW, 0);
            if (e.getDownTime() < createdAt + Math.max(800, slow)) return true;
            // key slowdown on: a held key (it repeats) is ignored, as everywhere in Sedir; only a short press closes it
            if (slow > 0 && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() > 0) { heldDown = e.getDownTime(); return true; }
            if (slow > 0 && e.getAction() == KeyEvent.ACTION_UP && heldDown == e.getDownTime()) return true;
            if (e.getAction() == KeyEvent.ACTION_UP) {
                Log.i(TAG, "done: " + text);
                Access.speak(this, L.t("Tamam", "Done"), true);
                finish();
            }
            return true;
        }

        private boolean stopped;

        /** Out of sight (Home, another app on top): no talking to an empty room. The reminder stays, and goes on when seen again. */
        @Override protected void onStop() {
            super.onStop();
            stopped = true;
            h.removeCallbacks(sayAgain);
            h.removeCallbacks(blink);
        }

        @Override protected void onStart() {
            super.onStart();
            if (!stopped) return;
            stopped = false;
            if (said < 3) h.postDelayed(sayAgain, 1500);
            if (flash) h.post(blink);
        }

        // Home needs no handling here: the screen opens in Sedir's task, and Home brings MainActivity (singleTask) back,
        // which closes everything above it. A window from another app on top leaves the reminder in place.
        @Override protected void onDestroy() {
            h.removeCallbacksAndMessages(null);
            super.onDestroy();
        }
    }
}
