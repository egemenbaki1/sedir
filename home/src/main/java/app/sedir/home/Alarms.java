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

    static final String YT = "com.google.android.youtube.tv", YT_MUSIC = "com.google.android.youtube.tvmusic";
    private static final String AGAIN = "app.sedir.home.ALARM_AGAIN";
    private static final String[] DAY = {L.t("Pzt", "Mon"), L.t("Sal", "Tue"), L.t("Çar", "Wed"), L.t("Per", "Thu"), L.t("Cum", "Fri"), L.t("Cmt", "Sat"), L.t("Paz", "Sun")};

    static final class Alarm {
        int repeatCount, repeatEvery;          // susturulmazsa repeatEvery dakikada bir repeatCount kez yeniden çalar; 0 = yok
        int id, hour, minute, days, volume;   // days: bit0 = Pazartesi … bit6 = Pazar; 0 = bir kez
        boolean enabled = true, fade = true, brief = true;
        String url = "", title = "";

        JSONObject json() throws Exception {
            return new JSONObject().put("id", id).put("h", hour).put("m", minute).put("days", days).put("vol", volume)
                    .put("on", enabled).put("fade", fade).put("brief", brief).put("url", url).put("title", title)
                    .put("rep", repeatCount).put("every", repeatEvery);
        }

        Alarm copy() {
            try { return of(json()); } catch (Exception e) { return new Alarm(); }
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
            a.repeatCount = Math.max(0, o.optInt("rep", 0));   // eski kayıtlarda yok: tekrar yok
            a.repeatEvery = Math.max(0, o.optInt("every", 0));
            return a;
        }

        /** "3 kez, 5 dk arayla" ya da boş. */
        String repeatText() {
            if (repeatCount <= 0 || repeatEvery <= 0) return "";
            return L.t(repeatCount + " kez, " + repeatEvery + " dk arayla", repeatCount + "×, every " + repeatEvery + " min");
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

    /** Aynı kimlikli alarmı yenisiyle değiştirir (Düzenle); kimliği yoksa ekler. */
    static synchronized void update(Context c, Alarm a) {
        List<Alarm> list = all(c);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id == a.id) { list.set(i, a); found = true; }
        if (!found) { add(c, a); return; }
        save(c, list);
    }

    /** Kopyaların yerini tutan saatler: aynı saatte, açık ve kopyanın her gününde çalan alarmlar (bkz. AlarmPlan.takenKeys). */
    private static java.util.Set<Integer> taken(List<Alarm> list, Alarm src) {
        java.util.Set<Integer> t = new java.util.HashSet<>();
        for (Alarm x : list) if (x.id != src.id) t.addAll(AlarmPlan.takenKeys(x.enabled, x.days, x.hour * 60 + x.minute, src.days));
        return t;
    }

    /** Klonlanınca kaç kopya oluşur (aynı saatte onu karşılayan alarm olanlar atlanır). */
    static synchronized int clonePreview(Context c, Alarm src, int end, int step) {
        return AlarmPlan.cloneTimes(src.hour * 60 + src.minute, end, step, taken(all(c), src)).size();
    }

    /** Alarmı aynı ayarlarla end'e (gün dakikası) kadar step dakikada bir kopyalar. Dönüş: eklenen kopya sayısı. */
    static synchronized int cloneRange(Context c, int id, int end, int step) {
        List<Alarm> list = all(c);
        Alarm src = null;
        for (Alarm x : list) if (x.id == id) src = x;
        if (src == null) return 0;
        int max = 0;
        for (Alarm x : list) max = Math.max(max, x.id);
        List<Integer> times = AlarmPlan.cloneTimes(src.hour * 60 + src.minute, end, step, taken(list, src));
        for (int t : times) {
            Alarm k = src.copy();
            k.id = ++max;
            k.hour = (t % 1440) / 60;
            k.minute = t % 60;
            if (t >= 1440) k.days = AlarmPlan.shiftDays(src.days);   // gece yarısından sonra: aynı sabahın ertesi günü
            list.add(k);
        }
        if (!times.isEmpty()) save(c, list);
        return times.size();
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

    private static void armAt(Context c, PendingIntent pi, long at) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        try {
            PendingIntent show = PendingIntent.getActivity(c, 7502, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    // ---------------------------------------------------------------- tekrar
    /**
     * Susturulmazsa tekrar: alarm çaldıktan repeatEvery dakika sonra bir kez daha bakılır. O arada kumandaya
     * dokunulduysa (Android'in son kullanıcı etkinliği; Sedir'e dönmek, YouTube'u kapatmak, TV'yi kapatmak dahil)
     * kalan tekrarlar iptal; dokunulmadıysa yeniden çalar. Tek bekleyen tekrar vardır: yeni bir alarm eskisini ezer.
     */
    static void scheduleAgain(Context c, Alarm a, int left) {
        Intent i = new Intent(c, Fire.class).setAction(AGAIN);
        if (left <= 0 || a.repeatEvery <= 0) {
            c.getSystemService(AlarmManager.class).cancel(PendingIntent.getBroadcast(c, 7503, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            return;
        }
        i.putExtra("id", a.id).putExtra("left", left);
        PendingIntent pi = PendingIntent.getBroadcast(c, 7503, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        armAt(c, pi, System.currentTimeMillis() + a.repeatEvery * 60_000L);
    }

    /** Tekrar anı (arka plan iş parçacığında): kumandaya dokunulmadıysa yeniden çalar ve sıradakini kurar. */
    static void again(Context app, int id, int left) {
        Alarm a = null;
        for (Alarm x : all(app)) if (x.id == id) a = x;
        if (a == null || (a.days != 0 && !a.enabled)) return;   // silindi ya da kapatıldı
        long rang = prefs(app).getLong("alarm_rang_up", -1), now = android.os.SystemClock.uptimeMillis();
        if (rang < 0 || rang > now) { android.util.Log.i("SedirHome", "alarm tekrarı: TV yeniden başlamış, iptal"); return; }
        long last = -1;
        try { last = AlarmPlan.lastActivity(AdbLocal.shellQuiet(app, "dumpsys power", 5555)); } catch (Exception e) { android.util.Log.w("SedirHome", "alarm tekrarı: etkinlik okunamadı (ADB yok); Sedir'in kendi işaretlerine bakılıyor"); }
        boolean screenOn = app.getSystemService(android.os.PowerManager.class).isInteractive();
        boolean paused = musicPausedByHand(app);
        if (AlarmPlan.awake(last, rang, lastKeyUp, screenOn, paused)) {
            android.util.Log.i("SedirHome", "alarm tekrarı: susturuldu (kumanda " + (last > rang) + ", Sedir'de tuş " + (lastKeyUp > rang) + ", ekran açık " + screenOn + ", müzik duraklatıldı " + paused + ")");
            return;
        }
        android.util.Log.i("SedirHome", "alarm tekrarı: " + a.time() + " yeniden çalıyor, kalan " + (left - 1));
        final Alarm ring = a;
        new Handler(Looper.getMainLooper()).post(() -> ring(app, ring));
        scheduleAgain(app, a, left - 1);
    }

    /** Uptime of the last key Sedir's own window saw (MainActivity); -1 since the process started. */
    static volatile long lastKeyUp = -1;

    /** The alarm's player (YouTube, YouTube Music, Sedir's own) is paused and none of them plays: someone pressed pause. */
    private static boolean musicPausedByHand(Context app) {
        try {
            boolean paused = false;
            for (android.media.session.MediaController m : app.getSystemService(android.media.session.MediaSessionManager.class)
                    .getActiveSessions(new android.content.ComponentName(app, MediaListener.class))) {
                String pkg = m.getPackageName();
                if (!YT.equals(pkg) && !YT_MUSIC.equals(pkg) && !app.getPackageName().equals(pkg)) continue;
                android.media.session.PlaybackState st = m.getPlaybackState();
                if (st == null) continue;
                if (st.getState() == android.media.session.PlaybackState.STATE_PLAYING) return false;
                if (st.getState() == android.media.session.PlaybackState.STATE_PAUSED) paused = true;
            }
            return paused;
        } catch (RuntimeException noAccess) { return false; }   // no notification access: unknown, ring again
    }

    /** Debug builds (adb): runs a repeat of alarm id as if it rang secondsAgo seconds ago. */
    static void testAgain(Context app, int id, int secondsAgo) {
        prefs(app).edit().putLong("alarm_rang_up", android.os.SystemClock.uptimeMillis() - secondsAgo * 1000L).commit();
        new Thread(() -> again(app, id, 1), "alarm-tekrar-deneme").start();
    }

    // ---------------------------------------------------------------- YouTube bağlantısı
    private static final Pattern YT_ID = Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|live/|embed/)|youtu\\.be/)([A-Za-z0-9_-]{11})");

    /** YouTube TV uygulamasının açabileceği adres. */
    static String playable(String url) {
        Matcher m = YT_ID.matcher(url);
        return m.find() ? "https://www.youtube.com/watch?v=" + m.group(1) : url;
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
            if (AGAIN.equals(intent.getAction())) {   // tekrar: kumanda etkinliğini okumak ağ işi
                final int left = intent.getIntExtra("left", 0);
                final PendingResult pr = goAsync();
                new Thread(() -> {
                    try { again(app, id, left); } finally { pr.finish(); }
                }, "alarm-tekrar").start();
                return;
            }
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
            scheduleAgain(app, alarm, alarm.repeatCount);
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
        // tekrarın susturulması için çalma anı; kendi uyandırma tuşumuz da etkinlik sayıldığından tuştan sonra yeniden yazılır
        prefs(app).edit().putLong("alarm_rang_up", android.os.SystemClock.uptimeMillis()).apply();
        new Thread(() -> {
            try {
                AdbLocal.shellQuiet(app, "input keyevent KEYCODE_WAKEUP", 5555);
                prefs(app).edit().putLong("alarm_rang_up", android.os.SystemClock.uptimeMillis()).apply();
            } catch (Exception ignored) { }
        }, "alarm-uyandir").start();
        Handler ui = new Handler(Looper.getMainLooper());
        final Runnable open = () -> {
            final Intent home = new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            int route = AlarmPlan.route(a.url, installed(app, YT_MUSIC));
            if (route == AlarmPlan.AUTO) {   // bağlantı yoksa sessiz kalmasın: duvar çalarda otomatik müzik
                MusicService.send(app, MusicService.A_AUTO, null);
                try { app.startActivity(home); } catch (Exception ignored) { }
                return;
            }
            if (route == AlarmPlan.MUSIC_APP) {   // YouTube Music uygulaması; açılmazsa YouTube'a düşer
                android.util.Log.i("SedirHome", "alarm: YouTube Music'te " + a.url);
                if (view(app, AlarmPlan.musicUrl(a.url), YT_MUSIC)) return;
                route = AlarmPlan.YOUTUBE;
            }
            if (route == AlarmPlan.YOUTUBE || route == AlarmPlan.OTHER) {
                boolean opened = route == AlarmPlan.YOUTUBE
                        ? view(app, playable(AlarmPlan.youtubeUrl(a.url)), YT) : view(app, a.url, null);
                if (!opened) AlarmGuard.failed();
                return;
            }
            MusicService.send(app, MusicService.A_REQUEST, a.url);
            try { app.startActivity(home); } catch (Exception ignored) { }
        };
        AlarmGuard.begin(app, a, target, open);
        ui.postDelayed(() -> Access.flash(app, L.t("ALARM  ", "ALARM  ") + a.time()), 2500);   // visual alarm: over whatever the alarm opened
        if (fade) {   // 1'den hedefe yaklaşık 40 saniyede
            for (int k = 2; k <= target; k++) {
                final int v = k;
                ui.postDelayed(() -> AlarmGuard.fadeStep(a, am, v), 4000L + (k - 1) * 40_000L / Math.max(1, target));
            }
        }
    }

    private static boolean view(Context app, String url, String pkg) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (pkg != null) i.setPackage(pkg);
        try { app.startActivity(i); return true; } catch (Exception e) { return false; }
    }

    static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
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
