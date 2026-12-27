package app.sedir.home;

import android.content.Context;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Uyuyakaldınız mı?": gece (23:30–06:00) TV açıkken kumandaya uzun süre (varsayılan 90 dk) dokunulmazsa ekranın
 * ortasında sorar. 60 saniye içinde herhangi bir tuşa basılmazsa video duraklatılır, akıllı ampul kapanır ve TV uyur.
 * Boşta kalma süresi Android'in güç servisinden (son kullanıcı etkinliği) cihazın kendi ADB'si ile okunur.
 */
final class Asleep {
    private Asleep() { }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final long CHECK_MS = 5 * 60_000L;
    private static final Pattern LAST = Pattern.compile("mLastUserActivityTime=(\\d+)");
    private static View prompt;
    private static boolean promptTimer;   // the card on screen is the sleep timer's (not "Still watching?")
    private static Context app;
    private static volatile Runnable stateListener;

    static boolean isShowing() { return prompt != null; }

    static void setStateListener(Runnable r) { stateListener = r; }

    private static void notifyState() {
        Runnable r = stateListener;
        if (r != null) UI.post(r);
    }

    static boolean enabled(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("asleep_on", false); }

    static int minutes(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE).getInt("asleep_min", 90); }

    static final String ALL_DAY = "asleep_allday";

    /** Ask in the daytime too: idle sleep at any hour, except while something plays. */
    static boolean allDay(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean(ALL_DAY, false); }

    /**
     * Whether to ask now. At night it asks even while a video plays: falling asleep in front of one is the point.
     * In the daytime it asks only when the user turned that on, and never while sound or video plays.
     */
    static boolean due(boolean night, boolean allDay, boolean playing, long idleMs, int minutes) {
        return IdleRule.due(night, allDay, playing, idleMs, minutes);
    }

    /** Debug: run the check now instead of in five minutes. */
    static void checkNow(Context c) {
        app = c.getApplicationContext();
        UI.removeCallbacks(check);
        UI.post(check);
    }

    /** RemoteService açılınca: 5 dakikada bir denetim. */
    static void start(Context c) {
        app = c.getApplicationContext();
        UI.removeCallbacks(check);
        UI.postDelayed(check, CHECK_MS);
    }

    static void stop() { UI.removeCallbacks(check); }

    private static boolean night() {
        Calendar c = Calendar.getInstance();
        int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        return m >= 23 * 60 + 30 || m < 6 * 60;
    }

    private static final Runnable check = new Runnable() {
        @Override public void run() {
            UI.postDelayed(this, CHECK_MS);
            if (app == null || prompt != null || !enabled(app)) return;
            final boolean night = night();
            if (!night && !allDay(app)) return;
            final boolean playing = app.getSystemService(AudioManager.class).isMusicActive();
            if (HomeKey.running()) {   // the helper sees every key: no ADB needed
                android.os.PowerManager pm = app.getSystemService(android.os.PowerManager.class);
                long idle = SystemClock.uptimeMillis() - HomeKey.lastKey;
                android.util.Log.i("SedirHome", "asleep check: idle " + idle / 60_000 + " min, night " + night + ", playing " + playing);
                if (pm.isInteractive() && due(night, allDay(app), playing, idle, minutes(app))) show(app, false);
                return;
            }
            new Thread(() -> {
                try {
                    String d = AdbLocal.shellQuiet(app, "dumpsys power", 5555);
                    if (!d.contains("mWakefulness=Awake")) return;
                    Matcher m = LAST.matcher(d);
                    if (!m.find()) return;
                    long idle = SystemClock.uptimeMillis() - Long.parseLong(m.group(1));
                    if (due(night, allDay(app), playing, idle, minutes(app))) UI.post(() -> show(app, false));
                } catch (Exception e) {
                    android.util.Log.w("SedirHome", "uyuyakaldınız denetimi", e);
                }
            }, "uyku-denetim").start();
        }
    };

    /** Soruyu gösterir. test: süre dolunca hiçbir şey yapmadan kapanır. */
    static void show(Context c, boolean test) { show(c, test, 0); }

    /**
     * The sleep timer's last minute: the same card, counting {@code seconds} down; any key gives 15 more minutes,
     * otherwise the TV sleeps (only the TV, as the timer always did: no pause, no light).
     */
    static void showTimer(Context c, int seconds) { show(c, false, Math.max(1, seconds)); }

    private static void show(Context c, boolean test, int timerSec) {
        final Context a = c.getApplicationContext();
        // "Still watching?" already up when the sleep timer's last minute comes: the timer's card takes its place, or
        // the TV turned off with no warning and a key on the old card did not extend the timer
        if (prompt != null && timerSec > 0 && !promptTimer) close(a);
        if (prompt != null) return;
        if (!Dim.allowed(a)) return;
        if (Ui.theme == null) Ui.init(a, a.getResources().getDisplayMetrics().widthPixels);
        WindowManager wm = (WindowManager) a.getSystemService(Context.WINDOW_SERVICE);
        final boolean timer = timerSec > 0;
        final int[] left = {timer ? timerSec : 60};
        FrameLayout root = new FrameLayout(a) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getAction() == KeyEvent.ACTION_UP) {   // herhangi bir tuş: uyanığım
                    close(a);
                    if (timer) {
                        SleepReceiver.schedule(a, SleepReceiver.MORE_MIN);
                        android.util.Log.i("SedirHome", "sleep timer: " + SleepReceiver.MORE_MIN + " more minutes");
                        Access.say(a, L.t("Uyku zamanlayıcısı " + SleepReceiver.MORE_MIN + " dakika uzadı", "Sleep timer: " + SleepReceiver.MORE_MIN + " more minutes"), true);
                    }
                }
                return true;
            }
        };
        root.setBackgroundColor(0xB3000000);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(Ui.px(64), Ui.px(52), Ui.px(64), Ui.px(52));
        card.setBackground(Ui.rounded(32, 0xF0121318, 0x33FFFFFF));
        TextView moon = Ui.text(a, Ui.sans500, 64, 0xFFFFFFFF);
        moon.setText("☾");
        moon.setGravity(Gravity.CENTER);
        card.addView(moon);
        TextView t = Ui.text(a, Ui.head != null ? Ui.head : Ui.sans700, 48, 0xFFFFFFFF);
        t.setText(timer ? L.t("TV birazdan kapanacak", "The TV is about to turn off") : L.t("Uyuyakaldınız mı?", "Still watching?"));
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.px(12);
        card.addView(t, tl);
        TextView d = Ui.text(a, Ui.sans500, 28, 0xE6FFFFFF);   // read from the sofa, by tired or weak eyes
        d.setGravity(Gravity.CENTER);
        d.setLineSpacing(Ui.px(4), 1f);
        d.setText(minutes(a) + L.t(" dakikadır kumandaya dokunulmadı.\nBir tuşa basmazsanız video duraklatılacak, ışık kapanacak ve TV uyuyacak.", " minutes without a key press.\nIf you don't press a key, the video will pause, the light will turn off and the TV will sleep."));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Ui.px(16);
        if (timer) d.setText(L.t("Uyku zamanlayıcısı doluyor.\nBir tuşa basarsanız " + SleepReceiver.MORE_MIN + " dakika uzar.",
                "The sleep timer is ending.\nPress a key for " + SleepReceiver.MORE_MIN + " more minutes."));
        card.addView(d, dl);
        final TextView n = Ui.text(a, Ui.clockBold != null ? Ui.clockBold : Ui.sans700, 96, 0xFFFFC46B);
        n.setText(String.valueOf(left[0]));
        n.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.topMargin = Ui.px(24);
        card.addView(n, nl);
        TextView k = Ui.text(a, Ui.sans600, 26, 0xCCFFFFFF);
        k.setText(timer ? L.t("Uzatmak için herhangi bir tuşa basın", "Press any key for more time") : L.t("Devam etmek için herhangi bir tuşa basın", "Press any key to keep watching"));
        k.setGravity(Gravity.CENTER);
        card.addView(k);
        root.addView(card, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        ColorAid.cover(card);   // the card only: the root is a see-through veil over the video, which Invert would turn white
        try { wm.addView(root, lp); } catch (Exception e) { return; }
        prompt = root;
        promptTimer = timer;
        notifyState();
        root.requestFocus();
        if (timer) Access.say(a, L.t("TV " + left[0] + " saniye sonra kapanacak. Uzatmak için bir tuşa basın.",
                "The TV turns off in " + left[0] + " seconds. Press a key for more time."), true);
        UI.post(new Runnable() {
            @Override public void run() {
                if (prompt != root) return;
                if (left[0] <= 0) {
                    close(a);
                    if (timer) {
                        // the timer's own alarm comes late (inexact, 5–26 s measured): cancel it, or a TV woken
                        // straight after would be put to sleep again
                        SleepReceiver.schedule(a, 0);
                        android.util.Log.i("SedirHome", "sleep timer: no key, sleeping");
                        new Thread(() -> { try { Power.sleepNow(a); } catch (Exception ignored) { } }, "uyku").start();
                    } else if (!test) sleepNow(a);
                    return;
                }
                n.setText(String.valueOf(left[0]--));
                UI.postDelayed(this, 1000);
            }
        });
    }

    /** The timer's own alarm came first: its card goes with it. */
    static void closeTimer(Context a) { if (promptTimer) UI.post(() -> { if (promptTimer) close(a.getApplicationContext()); }); }

    private static void close(Context a) {
        if (prompt == null) return;
        try { ((WindowManager) a.getSystemService(Context.WINDOW_SERVICE)).removeView(prompt); } catch (Exception ignored) { }
        prompt = null;
        promptTimer = false;
        notifyState();
    }

    /** Videoyu duraklat, ışığı kapat, TV'yi uyut. */
    private static void sleepNow(Context a) {
        AudioManager am = a.getSystemService(AudioManager.class);
        long now = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
        new Thread(() -> {
            try { Bulb.set(a, new org.json.JSONObject().put("20", false)); } catch (Exception ignored) { }
            try { Thread.sleep(1500); Power.sleepNow(a); } catch (Exception ignored) { }
        }, "uyuyakaldi").start();
    }
}
