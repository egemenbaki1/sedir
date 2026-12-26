package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Kodi (on this TV or another box at home): its half-watched films and episodes on the Continue panel, through
 * Kodi's own JSON-RPC web interface (Kodi › Settings › Services › Control › "Allow remote control via HTTP").
 * Kodi has no tokens, so its web user name and password are kept in the app's private settings (never in a backup)
 * and go to that Kodi only. Kodi answers only while it is running.
 */
final class Kodi {
    private Kodi() { }

    static final String URL_PREF = "kodi_url", USER = "kodi_user", PASS = "kodi_pass";
    static final String APP = "org.xbmc.kodi";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    /** "127.0.0.1" or "http://box.local:8080/" → "http://127.0.0.1:8080"; null when nothing usable. Kodi's port is 8080. */
    static String base(String typed) {
        if (typed == null) return null;
        String t = typed.trim();
        if (t.isEmpty() || t.contains(" ")) return null;
        if (!t.startsWith("http://") && !t.startsWith("https://")) t = "http://" + t;
        while (t.endsWith("/") && !t.endsWith("://")) t = t.substring(0, t.length() - 1);
        String host = t.substring(t.indexOf("://") + 3);
        if (host.isEmpty() || host.startsWith(":") || host.startsWith("/")) return null;
        if (!host.contains(":") && !host.contains("/") && t.startsWith("http://")) t += ":8080";
        return t;
    }

    static String server(Context c) { return base(prefs(c).getString(URL_PREF, "")); }
    static boolean on(Context c) { return server(c) != null; }

    /** True when the Kodi set up is the one on this TV (so tapping a card can bring its app to the front). */
    static boolean local(String base) {
        if (base == null) return false;
        String h = base.substring(base.indexOf("://") + 3);
        return h.startsWith("127.0.0.1") || h.startsWith("localhost");
    }

    /** Kodi's web login as a Basic header; null when none is set. */
    static String auth(Context c) {
        String user = prefs(c).getString(USER, "kodi"), pass = prefs(c).getString(PASS, "");
        if (user.isEmpty() && pass.isEmpty()) return null;
        return "Basic " + android.util.Base64.encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
    }

    private static JSONObject rpc(Context c, String method, JSONObject params) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(server(c) + "/jsonrpc").openConnection();
        h.setConnectTimeout(3000);
        h.setReadTimeout(6000);
        h.setRequestMethod("POST");
        String auth = auth(c);
        if (auth != null) h.setRequestProperty("Authorization", auth);
        h.setRequestProperty("Content-Type", "application/json");
        h.setDoOutput(true);
        JSONObject req = new JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params);
        try (OutputStream o = h.getOutputStream()) { o.write(req.toString().getBytes(StandardCharsets.UTF_8)); }
        int code = h.getResponseCode();
        if (code == 401) throw new SecurityException("401");
        if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            JSONObject r = new JSONObject(out.toString("UTF-8"));
            if (r.has("error")) throw new java.io.IOException("Kodi: " + r.getJSONObject("error").optString("message"));
            return r.optJSONObject("result") == null ? new JSONObject() : r.getJSONObject("result");
        } finally { h.disconnect(); }
    }

    private static JSONObject query(int max, String... props) throws Exception {
        JSONArray p = new JSONArray();
        for (String s : props) p.put(s);
        return new JSONObject()
                .put("filter", new JSONObject().put("field", "inprogress").put("operator", "true").put("value", ""))
                .put("properties", p)
                .put("sort", new JSONObject().put("method", "lastplayed").put("order", "descending"))
                .put("limits", new JSONObject().put("start", 0).put("end", max));
    }

    /** Half-watched films and episodes, the most recently played first. */
    static List<Jellyfin.Item> resume(Context c, int max) throws Exception {
        if (server(c) == null) return new ArrayList<>();
        JSONObject movies = rpc(c, "VideoLibrary.GetMovies", query(max, "title", "year", "resume", "art", "lastplayed"));
        JSONObject episodes = rpc(c, "VideoLibrary.GetEpisodes", query(max, "title", "showtitle", "season", "episode", "resume", "art", "lastplayed"));
        MediaTokens.putAuth(server(c), auth(c));   // the cards' pictures come from the same Kodi, behind the same login
        return parse(movies, episodes, server(c), L.tr(), max);
    }

    /** Both answers as cards, newest first; ids are "movie:12" / "episode:34". Plain Java for unit tests. */
    static List<Jellyfin.Item> parse(JSONObject movies, JSONObject episodes, String base, boolean tr, int max) {
        List<Object[]> all = new ArrayList<>();   // {lastplayed, item}
        JSONArray m = movies == null ? null : movies.optJSONArray("movies");
        if (m != null) for (int i = 0; i < m.length(); i++) {
            JSONObject it = m.optJSONObject(i);
            if (it == null || !it.has("movieid")) continue;
            int year = it.optInt("year");
            all.add(new Object[]{it.optString("lastplayed", ""), item("movie:" + it.optInt("movieid"), it.optString("title"),
                    year > 0 ? String.valueOf(year) : "", it, base, "fanart")});
        }
        JSONArray e = episodes == null ? null : episodes.optJSONArray("episodes");
        if (e != null) for (int i = 0; i < e.length(); i++) {
            JSONObject it = e.optJSONObject(i);
            if (it == null || !it.has("episodeid")) continue;
            all.add(new Object[]{it.optString("lastplayed", ""), item("episode:" + it.optInt("episodeid"), it.optString("showtitle", it.optString("title")),
                    Jellyfin.episode(it.optInt("season"), it.optInt("episode"), it.optString("title"), tr), it, base, "thumb")});
        }
        Collections.sort(all, (a, b) -> ((String) b[0]).compareTo((String) a[0]));   // "2026-12-24 10:00:00" sorts as text
        List<Jellyfin.Item> out = new ArrayList<>();
        for (Object[] o : all) { if (out.size() >= max) break; out.add((Jellyfin.Item) o[1]); }
        return out;
    }

    private static Jellyfin.Item item(String id, String title, String sub, JSONObject it, String base, String artKey) {
        JSONObject r = it.optJSONObject("resume");
        long pos = r == null ? 0 : Math.round(r.optDouble("position") * 1000), dur = r == null ? 0 : Math.round(r.optDouble("total") * 1000);
        JSONObject art = it.optJSONObject("art");
        String a = art == null ? "" : art.optString(artKey, art.optString("thumb", art.optString("fanart", "")));
        return new Jellyfin.Item(id, title, sub, image(base, a), pos, dur);
    }

    /** Kodi's "image://…" art through its web server; null when there is none. */
    static String image(String base, String kodiArt) {
        if (base == null || kodiArt == null || kodiArt.isEmpty()) return null;
        try { return base + "/image/" + URLEncoder.encode(kodiArt, "UTF-8"); }
        catch (java.io.UnsupportedEncodingException e) { return null; }
    }

    /** Plays the card's item on that Kodi from where it stopped. */
    static void play(Context c, String id) throws Exception {
        int colon = id.indexOf(':');
        String kind = id.substring(0, colon);
        int n = Integer.parseInt(id.substring(colon + 1));
        rpc(c, "Player.Open", new JSONObject()
                .put("item", new JSONObject().put("movie".equals(kind) ? "movieid" : "episodeid", n))
                .put("options", new JSONObject().put("resume", true)));
    }
}
