package app.sedir.home;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Anahtarsız hava durumu. Konum: ayarlardaki "Hava durumu konumu" (Open-Meteo yer arama),
 * boşsa internet adresinden yaklaşık şehir (ipapi.co; servis sağlayıcının çıkışı başka ilçede olabilir). Hava: Open-Meteo.
 */
final class Weather {
    static final String PREF = "weather_city";
    static String city = "";
    static double lat = Double.NaN, lon = Double.NaN;
    /** The last WMO weather code fetched, and when (wall clock); -1 / 0 before the first. */
    static volatile int code = -1;
    static volatile long codeAt;
    private static android.content.Context app;
    /** Konumun hangi ayar değeri için çözüldüğü; ayar değişince yeniden çözülür. */
    private static String resolvedFor;

    static void init(android.content.Context c) { if (app == null && c != null) app = c.getApplicationContext(); }

    /** Ayar değişti: sonraki fetch konumu yeniden bulur. */
    static void reset() { lat = Double.NaN; lon = Double.NaN; city = ""; resolvedFor = null; code = -1; codeAt = 0; }

    /** The last weather code if it is under 2 hours old, else -1: rain must not keep falling after the network went down. */
    static int freshCode(long now) {
        return codeAt > 0 && now - codeAt >= 0 && now - codeAt < 2 * 3600_000L ? code : -1;
    }

    private static String wanted() {
        return app == null ? "" : app.getSharedPreferences("home", android.content.Context.MODE_PRIVATE).getString(PREF, "").trim();
    }

    /** "Bornova" ya da "Bornova, İzmir" gibi bir adı koordinata çevirir; bulamazsa false. */
    private static boolean geocode(String q) throws Exception {
        String name = q, region = "";
        int comma = q.indexOf(',');
        if (comma > 0) { name = q.substring(0, comma).trim(); region = q.substring(comma + 1).trim().toLowerCase(L.locale()); }
        JSONObject r = new JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=10&format=json&language="
                + (L.tr() ? "tr" : "en") + "&name=" + java.net.URLEncoder.encode(name, "UTF-8")));
        org.json.JSONArray a = r.optJSONArray("results");
        if (a == null || a.length() == 0) return false;
        JSONObject best = a.getJSONObject(0);
        if (!region.isEmpty()) for (int k = 0; k < a.length(); k++) {
            JSONObject o = a.getJSONObject(k);
            String where = (o.optString("admin1") + " " + o.optString("admin2") + " " + o.optString("country")).toLowerCase(L.locale());
            if (where.contains(region)) { best = o; break; }
        }
        lat = best.getDouble("latitude");
        lon = best.getDouble("longitude");
        city = best.optString("name", name);
        return true;
    }

    /** @return "12° Parçalı bulutlu · İstanbul" ya da hata durumunda null */
    static synchronized String fetch() {   // Hub and "Canlı hava" may ask at once: one lookup, one place
        try {
            String want = wanted();
            if (!want.equals(resolvedFor)) { lat = Double.NaN; lon = Double.NaN; }
            if (Double.isNaN(lat)) {
                boolean ok = false;
                if (!want.isEmpty()) try { ok = geocode(want); } catch (Exception ignored) { }
                if (!ok) {
                    JSONObject loc = new JSONObject(get("https://ipapi.co/json/"));
                    lat = loc.getDouble("latitude");
                    lon = loc.getDouble("longitude");
                    city = loc.optString("city", "");
                }
                if (ok || want.isEmpty()) resolvedFor = want;   // yer arama ağ yüzünden düştüyse sonraki seferde yeniden dener
            }
            if (app != null) app.getSharedPreferences("home", android.content.Context.MODE_PRIVATE).edit()
                    .putFloat("place_lat", (float) lat).putFloat("place_lon", (float) lon).apply();   // prayer times work offline from here on
            JSONObject w = new JSONObject(get(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code&timezone=auto", lat, lon)));
            JSONObject cur = w.getJSONObject("current");
            long t = Math.round(cur.getDouble("temperature_2m"));
            code = cur.getInt("weather_code");
            codeAt = System.currentTimeMillis();
            return t + "°  " + describe(cur.getInt("weather_code")) + (city.isEmpty() ? "" : "  ·  " + city);
        } catch (Exception e) {
            return null;
        }
    }

    /** WMO hava kodları */
    static String describe(int c) {
        if (c == 0) return L.t("Açık", "Clear");
        if (c <= 2) return L.t("Parçalı bulutlu", "Partly cloudy");
        if (c == 3) return L.t("Bulutlu", "Cloudy");
        if (c == 45 || c == 48) return L.t("Sisli", "Foggy");
        if (c >= 51 && c <= 57) return L.t("Çisenti", "Drizzle");
        if (c >= 61 && c <= 67) return L.t("Yağmurlu", "Rain");
        if (c >= 71 && c <= 77) return L.t("Karlı", "Snow");
        if (c >= 80 && c <= 82) return L.t("Sağanak", "Showers");
        if (c == 85 || c == 86) return L.t("Kar sağanağı", "Snow showers");
        if (c >= 95) return L.t("Fırtına", "Thunderstorm");
        return "";
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "SedirHome/1.0");
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
