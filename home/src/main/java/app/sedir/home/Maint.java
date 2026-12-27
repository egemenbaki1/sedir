package app.sedir.home;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Environment;
import android.os.StatFs;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;

/**
 * Bakım paneli verileri: internet hız testi, Wi‑Fi sinyali, bellek, depolama, en çok yer kaplayan uygulamalar ve
 * önbellek temizliği (cihazın kendi ADB'si üzerinden). Ağ ve ADB işleri ana iş parçacığında çağrılmamalı.
 */
final class Maint {
    private Maint() { }

    // ---------------------------------------------------------------- internet
    /** {indirme Mbps, gecikme ms}; başarısızsa null. */
    static double[] speedTest() {
        try {
            long best = Long.MAX_VALUE;
            for (int i = 0; i < 3; i++) {
                long t0 = System.nanoTime();
                read("https://speed.cloudflare.com/__down?bytes=0", 0);
                best = Math.min(best, (System.nanoTime() - t0) / 1_000_000);
            }
            int bytes = 15_000_000;
            long t0 = System.nanoTime();
            long got = read("https://speed.cloudflare.com/__down?bytes=" + bytes, bytes);
            double secs = (System.nanoTime() - t0) / 1e9;
            return new double[]{got * 8 / secs / 1e6, best};
        } catch (Exception e) {
            return null;
        }
    }

    private static long read(String url, int expect) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(15000);
            c.setUseCaches(false);
            InputStream in = c.getInputStream();
            byte[] buf = new byte[65536];
            long n = 0;
            int r;
            while ((r = in.read(buf)) > 0) n += r;
            in.close();
            return n;
        } finally {
            c.disconnect();
        }
    }

    // ---------------------------------------------------------------- Wi‑Fi
    /**
     * Etkin bağlantının Wi‑Fi bilgisi. Android 10+ konum izni olmayan uygulamaya WifiManager bilgisini gizler
     * (ağ numarası -1 gelir, "bağlı değil" sanılıyordu); bağlantı türü ve sinyal NetworkCapabilities'ten okunur.
     */
    private static WifiInfo activeWifi(Context c) {
        android.net.ConnectivityManager cm = c.getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (nc == null || !nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) return null;
        if (android.os.Build.VERSION.SDK_INT >= 31 && nc.getTransportInfo() instanceof WifiInfo) return (WifiInfo) nc.getTransportInfo();
        return c.getApplicationContext().getSystemService(WifiManager.class).getConnectionInfo();
    }

    private static boolean ethernet(Context c) {
        android.net.ConnectivityManager cm = c.getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return nc != null && nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET);
    }

    /** Wi-Fi gucu yuzde: -90 dBm = %0, -40 dBm = %100 (ana ekran ile Bakim ayni olcegi kullanir). */
    static int pct(int dbm) {
        if (dbm == Integer.MIN_VALUE || dbm >= 0) return 0;
        return Math.max(0, Math.min(100, Math.round((dbm + 90) * 2f)));
    }

    static int wifiPercent(Context c) {
        try {
            WifiInfo wi = activeWifi(c);
            return wi == null ? -1 : pct(wi.getRssi());
        } catch (Exception e) {
            return -1;
        }
    }

    static String wifiText(Context c) {
        try {
            WifiInfo wi = activeWifi(c);
            if (wi == null) return ethernet(c) ? L.t("Kablolu (Ethernet) bağlantı", "Wired (Ethernet) connection") : L.t("Ağ bağlantısı yok", "No network connection");
            int pct = pct(wi.getRssi());
            String band = wi.getFrequency() >= 4900 ? "5 GHz" : "2,4 GHz";
            String q = pct >= 75 ? L.t("çok iyi", "excellent") : pct >= 50 ? L.t("iyi", "good") : pct >= 30 ? L.t("orta", "fair") : L.t("zayıf", "weak");
            return L.t("Sinyal %", "Signal %") + pct + " (" + q + ")   ·   " + wi.getLinkSpeed() + " Mbps   ·   " + band + "   ·   " + wi.getRssi() + " dBm";
        } catch (Exception e) {
            return L.t("Wi‑Fi bilgisi alınamadı", "Couldn't read Wi‑Fi details");
        }
    }

    // ---------------------------------------------------------------- bellek ve depolama
    /** {kullanılan, toplam} bayt. */
    static long[] ram(Context c) {
        ActivityManager am = c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return new long[]{mi.totalMem - mi.availMem, mi.totalMem};
    }

    static long[] storage() {
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        long total = s.getTotalBytes();
        return new long[]{total - s.getAvailableBytes(), total};
    }

    static String size(long b) {
        if (b >= 1L << 30) return String.format(new Locale("tr"), "%.1f GB", b / (double) (1L << 30));
        if (b >= 1L << 20) return String.format(new Locale("tr"), "%.0f MB", b / (double) (1L << 20));
        return Math.max(1, b >> 10) + " KB";
    }

    // ---------------------------------------------------------------- uygulama boyutları
    static final class AppSize { String label, pkg; long total, cache; }

    /** En çok yer kaplayan uygulamalar (uygulama + veri + önbellek), büyükten küçüğe. */
    static List<AppSize> apps(Context c, int max) {
        try {
            // The diskstats snapshot can retain uninstalled packages until Android refreshes it.
            // shellQuiet: opening the panel must not put a debugging question on the TV; a press of a button may
            String dump = AdbLocal.shellQuiet(c, "pm list packages --user current && dumpsys diskstats", 5555);
            List<AppSize> rows = installedSizes(dump, max);
            PackageManager pm = c.getPackageManager();
            for (AppSize a : rows) {
                try { a.label = pm.getApplicationLabel(pm.getApplicationInfo(a.pkg, 0)).toString(); }
                catch (PackageManager.NameNotFoundException ignored) { a.label = a.pkg; }
            }
            return rows;
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "uygulama boyutları", e);
            return new ArrayList<>();
        }
    }

    static List<AppSize> installedSizes(String dump, int max) {
        Set<String> installed = new HashSet<>();
        for (String line : dump.split("\n")) {
            if (line.startsWith("package:")) installed.add(line.substring(8).trim());
        }
        List<AppSize> out = new ArrayList<>();
        String[] names = arr(dump, "Package Names:"), app = arr(dump, "App Sizes:"),
                data = arr(dump, "App Data Sizes:"), cache = arr(dump, "Cache Sizes:");
        for (int i = 0; i < names.length && i < app.length && i < data.length && i < cache.length; i++) {
            AppSize a = new AppSize();
            a.pkg = names[i].replace("\"", "").trim();
            if (!installed.contains(a.pkg)) continue;
            try {
                a.cache = Long.parseLong(cache[i].trim());
                a.total = Long.parseLong(app[i].trim()) + Long.parseLong(data[i].trim()) + a.cache;
                out.add(a);
            } catch (NumberFormatException ignored) { /* Skip an invalid row without losing the rest. */ }
        }
        out.sort((a, b) -> Long.compare(b.total, a.total));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    private static String[] arr(String dump, String key) {
        int i = dump.indexOf(key);
        if (i < 0) return new String[0];
        int a = dump.indexOf('[', i), b = dump.indexOf(']', a);
        if (a < 0 || b < 0) return new String[0];
        String body = dump.substring(a + 1, b).trim();
        return body.isEmpty() ? new String[0] : body.split(",");
    }

    /** Players never closed by "Free up RAM": a paused one would lose its queue and place. */
    private static final java.util.Set<String> PLAYERS = new java.util.HashSet<>(java.util.Arrays.asList(
            "com.google.android.youtube.tv", "com.google.android.youtube.tvmusic", "com.google.android.youtube.tvkids",
            "com.zapla.tv", "com.google.android.apps.mediashell", "com.spotify.tv.android", "com.netflix.ninja",
            "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus", "org.videolan.vlc", "org.xbmc.kodi",
            "com.plexapp.android", "org.jellyfin.androidtv", "com.liskovsoft.smarttubetv.beta", "com.teamsmart.videomanager.tv"));

    /**
     * Without network debugging: closes the apps waiting in the background (Android 13 and older allow it to any app
     * with the permission; Android 14 limited it to the app itself). Android itself keeps apps in front and those with a
     * foreground service; besides, every app with a media session (playing or paused, seen through Sedir's notification
     * access) and the known players are left alone. @return apps asked to close, −1 where this Android does not allow it
     */
    static int closeBackground(Context c) {
        if (android.os.Build.VERSION.SDK_INT >= 34) return -1;
        android.app.ActivityManager am = c.getSystemService(android.app.ActivityManager.class);
        if (am == null) return -1;
        java.util.Set<String> keep = new java.util.HashSet<>(PLAYERS);
        try {
            android.media.session.MediaSessionManager msm = c.getSystemService(android.media.session.MediaSessionManager.class);
            for (android.media.session.MediaController mc : msm.getActiveSessions(new android.content.ComponentName(c, MediaListener.class)))
                keep.add(mc.getPackageName());
        } catch (Exception noAccess) {
            // without notification access the sessions are not known: if anything is sounding, close nothing
            android.media.AudioManager au = c.getSystemService(android.media.AudioManager.class);
            if (au != null && au.isMusicActive()) return 0;
        }
        int n = 0;
        for (android.content.pm.ApplicationInfo ai : c.getPackageManager().getInstalledApplications(0)) {
            if (ai.packageName.equals(c.getPackageName()) || keep.contains(ai.packageName)) continue;
            try { am.killBackgroundProcesses(ai.packageName); n++; } catch (SecurityException e) { return -1; }
        }
        return n;
    }

    /** Opens the TV's own storage screen (it clears caches itself); false if this TV has none. */
    static boolean openStorageSettings(Context c) {
        for (String action : new String[]{android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS, android.provider.Settings.ACTION_MEMORY_CARD_SETTINGS, android.provider.Settings.ACTION_SETTINGS}) {
            try { c.startActivity(new android.content.Intent(action).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
            catch (Exception ignored) { }
        }
        return false;
    }

    /** Tüm uygulamaların önbelleğini temizler (veriye dokunmaz). Boşalan alanı döndürür. */
    static long trimCaches(Context c) {
        long before = storage()[1] - storage()[0];
        try { AdbLocal.shell(c, "pm trim-caches 999G", 5555); } catch (Exception e) { return -1; }
        long after = storage()[1] - storage()[0];
        return Math.max(0, after - before);
    }
}
