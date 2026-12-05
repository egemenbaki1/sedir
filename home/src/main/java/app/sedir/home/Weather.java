package app.sedir.home;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Anahtarsız hava durumu: konum ipapi.co (internet adresinden yaklaşık şehir), hava Open-Meteo. */
final class Weather {
    static String city = "";
    static double lat = Double.NaN, lon = Double.NaN;

    /** @return "12° Parçalı bulutlu · İstanbul" ya da hata durumunda null */
    static String fetch() {
        try {
            if (Double.isNaN(lat)) {
                JSONObject loc = new JSONObject(get("https://ipapi.co/json/"));
                lat = loc.getDouble("latitude");
                lon = loc.getDouble("longitude");
                city = loc.optString("city", "");
            }
            JSONObject w = new JSONObject(get(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code&timezone=auto", lat, lon)));
            JSONObject cur = w.getJSONObject("current");
            long t = Math.round(cur.getDouble("temperature_2m"));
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
