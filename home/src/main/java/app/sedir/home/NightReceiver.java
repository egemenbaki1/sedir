package app.sedir.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.Calendar;

/**
 * Gece modu: açıkken her gece 22:30'da ekran kısılır ve ampul sıcak/loş "Gece" ışığına geçer; 07:00'de ekran eski
 * haline döner. Android'in alarm sistemiyle kurulur (ana ekran arka plandayken de çalışır); her tetiklenmede bir
 * sonraki gün yeniden kurulur.
 */
public class NightReceiver extends BroadcastReceiver {
    static final String ON = "app.sedir.home.NIGHT_ON", OFF = "app.sedir.home.NIGHT_OFF";
    static final int START_H = 22, START_M = 30, END_H = 7, END_M = 0;
    static final int NIGHT_DIM = 60;   // gece ekran seviyesi (100 = kısma yok)

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static boolean enabled(Context c) { return prefs(c).getBoolean("night_mode", false); }

    private static PendingIntent pi(Context c, String action, int req) {
        Intent i = new Intent(c, NightReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Ayarı değiştirir ve alarmları kurar/kaldırır. Şu an gece saatleri içindeyse hemen uygular. */
    static void set(Context c, boolean on) {
        prefs(c).edit().putBoolean("night_mode", on).apply();
        rearm(c);
        if (on && isNight()) apply(c, true);
        else if (!on && prefs(c).getBoolean("night_active", false)) apply(c, false);
    }

    /** Açılışta ve her tetiklenmeden sonra: sıradaki 22:30 ve 07:00 alarmlarını kur. */
    static void rearm(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent on = pi(c, ON, 7401), off = pi(c, OFF, 7402);
        am.cancel(on);
        am.cancel(off);
        if (!enabled(c)) return;
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(START_H, START_M), on);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(END_H, END_M), off);
    }

    static boolean isNight() {
        Calendar n = Calendar.getInstance();
        int m = n.get(Calendar.HOUR_OF_DAY) * 60 + n.get(Calendar.MINUTE);
        return m >= START_H * 60 + START_M || m < END_H * 60 + END_M;
    }

    private static long next(int h, int m) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    /** Gece: ekranı kıs + ampul gece ışığı (ampul açıksa). Sabah: ekranı eski seviyesine döndür. */
    static void apply(Context c, boolean night) {
        Context app = c.getApplicationContext();
        SharedPreferences p = prefs(app);
        if (night) {
            if (!p.getBoolean("night_active", false)) p.edit().putInt("night_prev_dim", Dim.level(app)).apply();
            p.edit().putBoolean("night_active", true).apply();
            Dim.apply(app, Math.min(Dim.level(app), NIGHT_DIM));
            new Thread(() -> {
                try {
                    org.json.JSONObject st = Bulb.status(app);
                    if (st != null && st.optBoolean("20"))   // yalnız açık ampulün rengini değiştir; kapalıysa açma
                        Bulb.set(app, new org.json.JSONObject().put("21", "colour").put("24", Bulb.hsv(28, 900, 120)));
                } catch (Exception ignored) { }
            }, "gece-modu").start();
        } else {
            p.edit().putBoolean("night_active", false).apply();
            Dim.apply(app, p.getInt("night_prev_dim", 100));
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!enabled(context)) return;
        apply(context, ON.equals(intent.getAction()));
        rearm(context);
    }
}
