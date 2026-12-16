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
            String dump = AdbLocal.shell(c, "pm list packages --user current && dumpsys diskstats", 5555);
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

    /** Tüm uygulamaların önbelleğini temizler (veriye dokunmaz). Boşalan alanı döndürür. */
    static long trimCaches(Context c) {
        long before = storage()[1] - storage()[0];
        try { AdbLocal.shell(c, "pm trim-caches 999G", 5555); } catch (Exception e) { return -1; }
        long after = storage()[1] - storage()[0];
        return Math.max(0, after - before);
    }
}
