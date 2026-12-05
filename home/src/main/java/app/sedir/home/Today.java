package app.sedir.home;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * "Bugün" panelinin verileri (anahtarsız, ücretsiz kaynaklar; 15 dakikada bir yenilenir):
 *  - Piyasalar: Truncgil (döviz satış, gram/çeyrek altın, ons) — günlük değişimle
 *  - Süper Lig: ESPN (son 3 günün sonuçları, canlı maçlar, önümüzdeki 7 gün, puan durumu)
 *  - Takvim: Nager.Date (Türkiye resmi tatilleri)
 * Ağ işleri ana iş parçacığında çağrılmamalı.
 */
final class Today {
    private Today() { }

    static final class Rate { String name, value, change; boolean up; }
    static final class Match { long time; String home, away, hs, as, state, clock; }
    static final class Team { String name; int played, points; }
    static final class Holiday { String name; long time; }

    static volatile List<Rate> rates = new ArrayList<>();
    static volatile List<Match> matches = new ArrayList<>();
    static volatile List<Team> table = new ArrayList<>();
    static volatile List<Holiday> holidays = new ArrayList<>();
    static volatile long loadedAt;

    static final TimeZone TR = TimeZone.getTimeZone("Europe/Istanbul");

    static boolean fresh() { return System.currentTimeMillis() - loadedAt < 15 * 60_000L; }

    static void load() {
        try { loadRates(); } catch (Exception e) { android.util.Log.w("SedirHome", "piyasa", e); }
        try { if (holidays.isEmpty()) loadHolidays(); } catch (Exception e) { android.util.Log.w("SedirHome", "tatiller", e); }
        loadedAt = System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- piyasalar
    private static void loadRates() throws Exception {
        String raw = get("https://finans.truncgil.com/today.json");
        JSONObject d;
        try { d = new JSONObject(raw); }
        catch (org.json.JSONException e) {   // kaynak bazen yanıtı yarım gönderiyor: gereken kalemleri tek tek ayıkla
            d = new JSONObject();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"([A-Za-z-]+)\":(\\{[^{}]*\\})").matcher(raw);
            while (m.find()) { try { d.put(m.group(1), new JSONObject(m.group(2))); } catch (Exception ignored) { } }
        }
        String[][] want = {{"USD", "Dolar"}, {"EUR", "Euro"}, {"GBP", "Sterlin"}, {"gram-altin", "Gram altın"}, {"ceyrek-altin", "Çeyrek altın"}, {"ons", "Ons altın"}};
        List<Rate> out = new ArrayList<>();
        for (String[] w : want) {
            JSONObject o = d.optJSONObject(w[0]);
            if (o == null) continue;
            Rate r = new Rate();
            r.name = w[1];
            r.value = o.optString("Satış");
            if (!w[0].equals("ons") && !r.value.startsWith("$")) r.value = r.value + " ₺";
            r.change = o.optString("Değişim").replace("%", "%");
            r.up = !r.change.contains("-");
            out.add(r);
        }
        if (!out.isEmpty()) rates = out;
    }

    // ---------------------------------------------------------------- Süper Lig
    private static void loadFootball() throws Exception {
        List<Match> out = new ArrayList<>();
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        day.setTimeZone(TR);
        Calendar c = Calendar.getInstance(TR);
        c.add(Calendar.DAY_OF_YEAR, -3);
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ROOT);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        for (int i = 0; i < 11; i++) {
            try {
                JSONObject d = new JSONObject(get("https://site.api.espn.com/apis/site/v2/sports/soccer/tur.1/scoreboard?dates=" + day.format(c.getTime())));
                JSONArray ev = d.optJSONArray("events");
                if (ev != null) for (int k = 0; k < ev.length(); k++) {
                    JSONObject e = ev.getJSONObject(k);
                    JSONObject comp = e.getJSONArray("competitions").getJSONObject(0);
                    JSONArray cs = comp.getJSONArray("competitors");
                    Match m = new Match();
                    for (int j = 0; j < cs.length(); j++) {
                        JSONObject t = cs.getJSONObject(j);
                        String name = team(t.getJSONObject("team").optString("shortDisplayName", t.getJSONObject("team").optString("displayName")));
                        if ("home".equals(t.optString("homeAway"))) { m.home = name; m.hs = t.optString("score"); }
                        else { m.away = name; m.as = t.optString("score"); }
                    }
                    String ds = e.optString("date");
                    m.time = iso.parse(ds.length() >= 16 ? ds.substring(0, 16) : ds).getTime();
                    JSONObject st = e.getJSONObject("status");
                    m.state = st.getJSONObject("type").optString("state");   // pre | in | post
                    m.clock = st.optString("displayClock");
                    boolean dup = false;
                    for (Match o : out) if (o.time == m.time && o.home.equals(m.home)) dup = true;
                    if (!dup && m.home != null && m.away != null) out.add(m);
                }
            } catch (Exception ignored) { }
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        out.sort((a, b) -> Long.compare(a.time, b.time));
        if (!out.isEmpty()) matches = out;

        JSONObject s = new JSONObject(get("https://site.api.espn.com/apis/v2/sports/soccer/tur.1/standings"));
        JSONArray entries = s.getJSONArray("children").getJSONObject(0).getJSONObject("standings").getJSONArray("entries");
        List<Team> tb = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject e = entries.getJSONObject(i);
            Team t = new Team();
            t.name = team(e.getJSONObject("team").optString("shortDisplayName", e.getJSONObject("team").optString("displayName")));
            JSONArray stats = e.getJSONArray("stats");
            for (int j = 0; j < stats.length(); j++) {
                JSONObject x = stats.getJSONObject(j);
                if ("points".equals(x.optString("name"))) t.points = (int) x.optDouble("value");
                if ("gamesPlayed".equals(x.optString("name"))) t.played = (int) x.optDouble("value");
            }
            tb.add(t);
        }
        tb.sort((a, b) -> b.points - a.points);
        if (!tb.isEmpty()) table = tb;
    }

    /** ESPN'in İngilizce yazdığı takım adlarının Türkçesi. */
    static String team(String n) {
        if (n == null) return "";
        switch (n.trim()) {
            case "Besiktas": return "Beşiktaş";
            case "Fenerbahce": return "Fenerbahçe";
            case "Goztepe": return "Göztepe";
            case "Eyupspor": return "Eyüpspor";
            case "Istanbul BB": case "Istanbul Basaksehir": case "Basaksehir": return "Başakşehir";
            case "Kasimpasa": return "Kasımpaşa";
            case "Genclerbirligi": return "Gençlerbirliği";
            case "Karagumruk": case "Fatih Karagumruk": return "Karagümrük";
            case "Caykur Rizespor": case "Rizespor": return "Çaykur Rizespor";
            case "Corum FK": return "Çorum FK";
            case "Gaziantep": case "Gaziantep FK": return "Gaziantep FK";
            default: return n.trim();
        }
    }

    // ---------------------------------------------------------------- takvim
    private static void loadHolidays() throws Exception {
        List<Holiday> out = new ArrayList<>();
        int y = Calendar.getInstance(TR).get(Calendar.YEAR);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(TR);
        long today = startOfDay(System.currentTimeMillis());
        for (int yy = y; yy <= y + 1; yy++) {
            JSONArray a = new JSONArray(get("https://date.nager.at/api/v3/PublicHolidays/" + yy + "/TR"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Holiday h = new Holiday();
                h.name = o.optString("localName").replace(" (Tentative Date)", " (tahmini)");
                h.time = f.parse(o.optString("date")).getTime();
                if (h.time >= today) out.add(h);
            }
        }
        out.sort((a, b) -> Long.compare(a.time, b.time));
        holidays = out;
    }

    static long startOfDay(long t) {
        Calendar c = Calendar.getInstance(TR);
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static String fmt(String pattern, long t) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, new Locale("tr"));
        f.setTimeZone(TR);
        return f.format(new Date(t));
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) SedirHome");
            c.setRequestProperty("Accept", "application/json");
            InputStream in = c.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            while ((r = in.read(buf)) > 0) b.write(buf, 0, r);
            in.close();
            return b.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
