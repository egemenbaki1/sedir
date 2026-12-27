package app.sedir.home;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

/**
 * Background upkeep that must run while other apps are in front: the "still watching?" check at night.
 * Starts on boot and after an update, together with the night mode and alarm timers.
 */
public class RemoteService extends Service {
    static void start(Context c) {
        if (!Asleep.enabled(c) && !AlarmGuard.running() && !Lock.needsWatch(c)) {
            Lock.stop();
            c.stopService(new Intent(c, RemoteService.class));
            return;
        }
        try { c.startForegroundService(new Intent(c, RemoteService.class)); } catch (Exception ignored) { }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Weather.init(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("remote", L.t("Sedir arka plan", "Sedir background"), NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "remote")
                .setSmallIcon(R.drawable.ic_phone)
                .setContentTitle(L.t("Sedir çalışıyor", "Sedir is running"))
                .setOngoing(true)
                .build();
        startForeground(8787, n);
        Asleep.start(this);
        if (Lock.needsWatch(this)) Lock.start(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Asleep.enabled(this) && !AlarmGuard.running() && !Lock.needsWatch(this)) stopSelf();
        if (Lock.needsWatch(this)) Lock.start(this); else Lock.stop();
        return Asleep.enabled(this) || Lock.needsWatch(this) ? START_STICKY : START_NOT_STICKY;
    }
    @Override public void onDestroy() { Asleep.stop(); Lock.stop(); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }

    /** On boot and after an update: upkeep, night mode and alarms. */
    public static class Boot extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            start(c);
            NightReceiver.rearm(c);
            Alarms.rearm(c);
            Reminders.rearm(c);
            Chime.rearm(c);
            SleepReceiver.rearm(c, Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()));
            Timers.rearm(c);
            // "Open at start-up" on a TV that starts on its own home screen (Google TV): with the Home key helper on,
            // Android lets Sedir come to the front from here, and the home screen then opens the chosen app or input.
            if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())
                    && Startup.target(c.getSharedPreferences("home", Context.MODE_PRIVATE).getString(Startup.PREF, "")) != null
                    && HomeRole.helperOn(c)) {
                try {
                    c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    android.util.Log.w("SedirHome", "start-up open from boot", e);
                }
            }
        }
    }
}
