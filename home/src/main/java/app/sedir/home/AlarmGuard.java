package app.sedir.home;

import android.app.Activity;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.LinearLayout; import android.widget.TextView; import android.widget.Button;
import java.util.List;

/** One alarm attempt at a time, on the main thread in the launcher process. */
final class AlarmGuard {
    private static final String TAG = "SedirBell";
    private static AlarmGuard active;
    private final Context app;
    private final AudioManager audio;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Alarms.Alarm alarm;
    private final int target;
    private final long started = SystemClock.elapsedRealtime();
    private MediaPlayer bell;
    private AudioFocusRequest focus;
    private Screen screen;
    private boolean fallback, opening, internal;
    private String expected;
    private int heard;
    private boolean quiet;
    private long deadline;

    static void begin(Context context, Alarms.Alarm a, int volume, Runnable open) {
        if (active != null) active.stop(false);
        AlarmGuard g = new AlarmGuard(context, a, volume);
        active = g;
        RemoteService.start(context);
        g.timer.postDelayed(() -> g.ready(open), 2500);
    }

    private AlarmGuard(Context c, Alarms.Alarm a, int volume) {
        app = c.getApplicationContext();
        alarm = a;
        target = volume;
        audio = app.getSystemService(AudioManager.class);
    }

    private boolean online() {
        try {
            ConnectivityManager cm = app.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (RuntimeException unavailable) { return true; }
    }

    private void ready(Runnable open) {
        if (!online()) {
            if (SystemClock.elapsedRealtime() - started < 5000) timer.postDelayed(() -> ready(open), 500);
            else backup("offline");
            return;
        }
        if (!alarm.brief) { launch(open); return; }
        timer.postDelayed(() -> launch(open), 52000);
        new Thread(() -> {
            String text;
            try { text = Brief.text(); } catch (Exception e) { text = ""; }
            String summary = text;
            timer.post(() -> {
                if (active != this || opening || fallback) return;
                if (!online()) { backup("offline"); return; }
                if (summary == null || summary.isEmpty()) { launch(open); return; }
                try { Brief.speak(app, summary, () -> launch(open)); }
                catch (RuntimeException e) { launch(open); }
            });
        }, "alarm-brief").start();
    }

    private void launch(Runnable open) {
        if (active != this || opening || fallback) return;
        opening = true;
        timer.removeCallbacksAndMessages(null);
        if (!online()) { backup("offline"); return; }
        quiet = !audio.isMusicActive();
        int route = AlarmPlan.route(alarm.url, Alarms.installed(app, Alarms.YT_MUSIC));
        internal = route == AlarmPlan.OWN_PLAYER || route == AlarmPlan.AUTO;
        expected = internal ? app.getPackageName() : route == AlarmPlan.OTHER ? null :
                route == AlarmPlan.MUSIC_APP ? Alarms.YT_MUSIC : Alarms.YT;
        deadline = SystemClock.elapsedRealtime() + 20000;
        try { open.run(); } catch (RuntimeException e) { backup("launch failed"); }
        if (!fallback) timer.postDelayed(this::poll, 500);
    }

    static void failed() { if (active != null) active.backup("launch failed"); }

    private boolean playing() {
        if (!audio.isMusicActive()) { quiet = true; return false; }
        if (expected == null) return quiet;
        try {
            List<MediaController> sessions = app.getSystemService(MediaSessionManager.class)
                    .getActiveSessions(new ComponentName(app, MediaListener.class));
            for (MediaController session : sessions) {
                String pkg = session.getPackageName();
                if (!expected.equals(pkg) && !(Alarms.YT_MUSIC.equals(expected) && Alarms.YT.equals(pkg))) continue;
                PlaybackState state = session.getPlaybackState();
                if (state != null && state.getState() == PlaybackState.STATE_PLAYING &&
                        (quiet || state.getLastPositionUpdateTime() >= started)) return true;
            }
            return false;
        } catch (RuntimeException noAccess) { return quiet; }
    }

    private void poll() {
        if (active != this || fallback) return;
        heard = playing() ? heard + 1 : 0;
        if (heard >= 3) {
            Log.i(TAG, "playback confirmed");
            timer.postDelayed(() -> stop(false), 45000);
        } else if (SystemClock.elapsedRealtime() >= deadline) backup("no playback");
        else timer.postDelayed(this::poll, 500);
    }

    static void fadeStep(Alarms.Alarm a, AudioManager am, int v) {
        if (active != null && active.alarm == a && !active.fallback)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
    }

    private void backup(String reason) {
        if (active != this || fallback) return;
        fallback = true;
        timer.removeCallbacksAndMessages(null);
        if (internal) app.stopService(new Intent(app, MusicService.class));
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
        AudioAttributes attrs = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change -> {}).build();
        try { audio.requestAudioFocus(focus); } catch (RuntimeException ignored) { }
        try {
            bell = MediaPlayer.create(app, R.raw.sedir_bell, attrs, AudioManager.AUDIO_SESSION_ID_GENERATE);
            if (bell == null) throw new IllegalStateException("bell unavailable");
            bell.setLooping(true);
            bell.start();
            Log.i(TAG, "local bell started: " + reason);
        } catch (RuntimeException e) { Log.e(TAG, "cannot play local bell", e); }
        try {
            app.startActivity(new Intent(app, Screen.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (RuntimeException ignored) { }
        timer.postDelayed(() -> stop(false), 180000);
    }

    static boolean running() { return active != null; }

    private void stop(boolean manual) {
        if (active != this) return;
        active = null;
        if (!Asleep.enabled(app)) RemoteService.start(app);
        timer.removeCallbacksAndMessages(null);
        if (bell != null) bell.release();
        if (focus != null) audio.abandonAudioFocusRequest(focus);
        if (manual) Alarms.scheduleAgain(app, alarm, 0);
        if (screen != null) screen.finish();
        if (fallback) Log.i(TAG, "local bell stopped");
    }

    public static final class Screen extends Activity {
        private AlarmGuard owner;
        @Override protected void onCreate(Bundle saved) {
            super.onCreate(saved); Back.claim(this);
            owner = active;
            if (owner == null || !owner.fallback) { finish(); return; }
            owner.screen = this;
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setBackgroundColor(0xff100f12);
            setContentView(box);
            ColorAid.cover(getWindow().getDecorView());
            TextView title = new TextView(this);
            title.setText(L.t("Sedir  \u00b7  Yedek alarm", "Sedir  \u00b7  Backup alarm"));
            title.setTextColor(0xffffc483);
            title.setTextSize(23);
            title.setGravity(Gravity.CENTER); box.addView(title);
            TextView time = new TextView(this);
            time.setText(owner.alarm.time());
            time.setTextSize(74);
            time.setTextColor(0xfffaf6f1);
            time.setGravity(Gravity.CENTER); box.addView(time);
            Button dismiss = new Button(this);
            dismiss.setText(L.t("Alarm\u0131 durdur", "Stop alarm"));
            dismiss.setOnClickListener(v -> owner.stop(true));
            dismiss.setTextColor(0xff20160d); dismiss.setBackgroundColor(0xffffc483); box.addView(dismiss, new LinearLayout.LayoutParams(getResources().getDisplayMetrics().widthPixels / 4, -2));
            dismiss.requestFocus();
        }
        @Override public void onBackPressed() { if (owner != null) owner.stop(true); else finish(); }
        @Override protected void onUserLeaveHint() { super.onUserLeaveHint(); if (owner != null) owner.stop(true); }
        @Override protected void onDestroy() {
            if (owner != null && owner.screen == this) owner.screen = null;
            super.onDestroy();
        }
    }
}



