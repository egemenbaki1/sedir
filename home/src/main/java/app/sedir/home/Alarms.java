package app.sedir.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * YouTube alarmı: istenen saatte (bir kez ya da seçili günlerde) TV'yi uyandırır, sesi seçilen seviyeye (isteğe bağlı
 * yavaşça) getirir ve YouTube'da şarkıyı ya da canlı yayını açar. Alarmlar telefon kumandası sayfasından kurulur.
 * Android'in alarm saati sistemiyle (setAlarmClock) kurulur: cihaz uyurken de tam saatinde çalışır; açılışta yeniden kurulur.
 */
final class Alarms {
    private Alarms() { }

    static final String YT = "com.google.android.youtube.tv";
    private static final String[] DAY = {L.t("Pzt", "Mon"), L.t("Sal", "Tue"), L.t("Çar", "Wed"), L.t("Per", "Thu"), L.t("Cum", "Fri"), L.t("Cmt", "Sat"), L.t("Paz", "Sun")};

    static final class Alarm {
        int id, hour, minute, days, volume;   // days: bit0 = Pazartesi … bit6 = Pazar; 0 = bir kez
        boolean enabled = true, fade = true, brief = true;
        String url = "", title = "";

        JSONObject json() throws Exception {
            return new JSONObject().put("id", id).put("h", hour).put("m", minute).put("days", days).put("vol", volume)
                    .put("on", enabled).put("fade", fade).put("brief", brief).put("url", url).put("title", title);
        }

        static Alarm of(JSONObject o) {
            Alarm a = new Alarm();
            a.id = o.optInt("id");
            a.hour = o.optInt("h");
            a.minute = o.optInt("m");
            a.days = o.optInt("days");
            a.volume = o.optInt("vol", 40);
            a.enabled = o.optBoolean("on", true);
            a.fade = o.optBoolean("fade", true);
            a.brief = o.optBoolean("brief", true);
            a.url = o.optString("url");
            a.title = o.optString("title");
            return a;
        }

        String time() { return String.format(java.util.Locale.ROOT, "%02d:%02d", hour, minute); }

        String daysText() {
            if (days == 0) return L.t("Bir kez", "Once");
            if (days == 0x7F) return L.t("Her gün", "Every day");
            if (days == 0x1F) return L.t("Hafta içi", "Weekdays");
            if (days == 0x60) return L.t("Hafta sonu", "Weekends");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 7; i++) if ((days & (1 << i)) != 0) sb.append(sb.length() > 0 ? " " : "").append(DAY[i]);
            return sb.toString();
        }
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static synchronized List<Alarm> all(Context c) {
        List<Alarm> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("alarms", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Alarm.of(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        out.sort((x, y) -> x.hour * 60 + x.minute - (y.hour * 60 + y.minute));
        return out;
    }

    private static synchronized void save(Context c, List<Alarm> list) {
        JSONArray a = new JSONArray();
        try { for (Alarm x : list) a.put(x.json()); } catch (Exception ignored) { }
        prefs(c).edit().putString("alarms", a.toString()).apply();
        rearm(c);
    }

    static synchronized Alarm add(Context c, Alarm a) {
        List<Alarm> list = all(c);
        int max = 0;
        for (Alarm x : list) max = Math.max(max, x.id);
        a.id = max + 1;
        list.add(a);
        save(c, list);
        return a;
    }

    /** adb: alarmı verilen saate kurar (varsa aynı saatteki ya da en son eklenen gerçek alarm; yoksa yeni). Önce listeyi günlüğe yazar. */
    static synchronized String setTime(Context c, int h, int m) {
        List<Alarm> list = all(c);
        StringBuilder log = new StringBuilder("alarmlar önce:");
        for (Alarm x : list) log.append(" [").append(x.id).append(' ').append(x.time()).append(x.enabled ? " açık " : " kapalı ").append(x.daysText()).append(' ').append(x.url).append(']');
        Alarm pick = null;
        for (Alarm x : list) if (x.hour == h && x.minute == m) pick = x;
        if (pick == null) for (Alarm x : list) if (!"Deneme alarmı".equals(x.title) && (pick == null || x.id > pick.id)) pick = x;
        if (pick == null) {
            pick = new Alarm();
            int max = 0;
            for (Alarm x : list) max = Math.max(max, x.id);
            pick.id = max + 1;
            pick.volume = 40;
            pick.brief = false;
            pick.title = L.t("Sabah alarmı", "Morning alarm");
            list.add(pick);
        }
        list.removeIf(x -> "Deneme alarmı".equals(x.title));
        pick.hour = h;
        pick.minute = m;
        pick.enabled = true;
        save(c, list);
        log.append(" → kuruldu: ").append(pick.id).append(' ').append(pick.time()).append(' ').append(pick.daysText()).append(' ').append(pick.url)
                .append(" · sonraki çalma ").append(new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.ROOT).format(new java.util.Date(prefs(c).getLong("alarm_next_at", 0))));
        android.util.Log.i("SedirHome", log.toString());
        return log.toString();
    }

    static synchronized void remove(Context c, int id) {
        List<Alarm> list = all(c);
        list.removeIf(x -> x.id == id);
        save(c, list);
    }

    static synchronized void toggle(Context c, int id, boolean on) {
        List<Alarm> list = all(c);
        for (Alarm x : list) if (x.id == id) x.enabled = on;
        save(c, list);
    }

    // ---------------------------------------------------------------- zamanlama
    /** Bir sonraki çalma anı (ms); kapalıysa ya da bir kerelik alarm geçtiyse -1. */
    static long next(Alarm a, long now) {
        if (!a.enabled) return -1;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, a.hour);
        c.set(Calendar.MINUTE, a.minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 8; i++) {
            if (c.getTimeInMillis() > now) {
                int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;   // Pazartesi = 0
                if (a.days == 0 || (a.days & (1 << dow)) != 0) return c.getTimeInMillis();
            }
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return -1;
    }

    /** En yakın alarmı Android'in alarm saati olarak kurar (tek bekleyen alarm; çalınca sıradaki kurulur). */
    static void rearm(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        Intent i = new Intent(c, Fire.class).setAction("app.sedir.home.ALARM");
        PendingIntent pi = PendingIntent.getBroadcast(c, 7501, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        long now = System.currentTimeMillis(), best = Long.MAX_VALUE;
        int bestId = -1;
        for (Alarm a : all(c)) {
            long t = next(a, now);
            if (t > 0 && t < best) { best = t; bestId = a.id; }
        }
        prefs(c).edit().putInt("alarm_next_id", bestId).putLong("alarm_next_at", bestId < 0 ? 0 : best).apply();
        if (bestId < 0) return;
        i.putExtra("id", bestId);
        pi = PendingIntent.getBroadcast(c, 7501, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            PendingIntent show = PendingIntent.getActivity(c, 7502, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(best, show), pi);
        } catch (SecurityException e) {   // tam zamanlı alarm izni yoksa: birkaç saniye sapabilir
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi);
        }
    }

    // ---------------------------------------------------------------- YouTube bağlantısı
    private static final Pattern YT_ID = Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|live/|embed/)|youtu\\.be/)([A-Za-z0-9_-]{11})");

    /** YouTube TV uygulamasının açabileceği adres. */
    static String playable(String url) {
        Matcher m = YT_ID.matcher(url);
        return m.find() ? "https://www.youtube.com/watch?v=" + m.group(1) : url;
    }

    /** YouTube Music bağlantısı ya da video içermeyen çalma listesi mi? (Bunları TV'nin YouTube uygulaması açamaz.) */
    static boolean ownPlayer(String url) {
        if (url == null) return false;
        if (url.contains("music.youtube.com")) return true;
        return url.contains("youtu") && url.contains("list=") && !YT_ID.matcher(url).find();
    }

    /** Başlığı YouTube'dan öğrenir (oEmbed; anahtarsız). Ağ işi. */
    static String titleOf(String url) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                    "https://www.youtube.com/oembed?format=json&url=" + java.net.URLEncoder.encode(playable(url), "UTF-8")).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) b.write(buf, 0, r);
            in.close();
            c.disconnect();
            return new JSONObject(b.toString("UTF-8")).optString("title");
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- çalma
    /** Alarm anı: TV'yi uyandır, sesi ayarla, YouTube'da aç, sıradaki alarmı kur. */
    public static class Fire extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            final Context app = context.getApplicationContext();
            int id = intent.getIntExtra("id", -1);
            Alarm alarm = null;
            for (Alarm a : all(app)) if (a.id == id) alarm = a;
            if (alarm != null && alarm.days == 0) {   // bir kerelik: çaldıktan sonra kapanır (deneme alarmı silinir)
                List<Alarm> list = all(app);
                if ("Deneme alarmı".equals(alarm.title)) list.removeIf(x -> x.id == id);
                else for (Alarm x : list) if (x.id == id) x.enabled = false;
                save(app, list);
            } else rearm(app);
            if (alarm == null) return;
            ring(app, alarm);
        }
    }

    static void ring(Context app, Alarm a) {
        PendingResultHolder.wake(app);
        final AudioManager am = app.getSystemService(AudioManager.class);
        final int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        final int target = Math.max(1, Math.round(max * a.volume / 100f));
        final boolean fade = a.fade && !a.brief;   // brifing varsa konuşma hedef seste, müzik ardından aynı seste
        am.setStreamVolume(AudioManager.STREAM_MUSIC, fade ? 1 : target, 0);
        if (Dim.level(app) < 100) Dim.apply(app, 100);   // gece kısması açıksa sabah görünür olsun
        new Thread(() -> {
            try { AdbLocal.shell(app, "input keyevent KEYCODE_WAKEUP", 5555); } catch (Exception ignored) { }
        }, "alarm-uyandir").start();
        Handler ui = new Handler(Looper.getMainLooper());
        final Runnable open = () -> {
            if (a.url == null || a.url.trim().isEmpty()) {   // bağlantı yoksa sessiz kalmasın: duvar çalarda otomatik müzik
                MusicService.send(app, MusicService.A_AUTO, null);
                try { app.startActivity(new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (Exception ignored) { }
                return;
            }
            if (ownPlayer(a.url)) {   // YouTube Music / çalma listesi: TV'deki YouTube açamıyor, kendi müzik çalarımızda çal
                android.util.Log.i("SedirHome", "alarm: müzik çalarda " + a.url);
                MusicService.send(app, MusicService.A_REQUEST, a.url);
                try { app.startActivity(new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (Exception ignored) { }
                return;
            }
            Intent i =new Intent(Intent.ACTION_VIEW, Uri.parse(playable(a.url))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (a.url.contains("youtu")) i.setPackage(YT);
            try { app.startActivity(i); }
            catch (Exception e) {
                try { app.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(a.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
            }
        };
        if (a.brief) {   // önce sabah brifingi (Türkçe sesli özet), sonra müzik
            ui.postDelayed(() -> new Thread(() -> {
                String text = Brief.text();
                ui.post(() -> Brief.speak(app, text, open));
            }, "brifing").start(), 2500);
        } else ui.postDelayed(open, 2500);
        if (fade) {   // 1'den hedefe yaklaşık 40 saniyede
            for (int k = 2; k <= target; k++) {
                final int v = k;
                ui.postDelayed(() -> am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0), 4000L + (k - 1) * 40_000L / Math.max(1, target));
            }
        }
    }

    /** Ekranı uyandıran kısa kilit (ACQUIRE_CAUSES_WAKEUP); TV HDMI-CEC ile açılır. */
    static final class PendingResultHolder {
        @SuppressWarnings("deprecation")
        static void wake(Context c) {
            try {
                PowerManager pm = c.getSystemService(PowerManager.class);
                PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP
                        | PowerManager.ON_AFTER_RELEASE, "SedirHome:alarm");
                wl.acquire(60_000);
            } catch (Exception ignored) { }
        }
    }
}
