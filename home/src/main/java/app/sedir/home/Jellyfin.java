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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A Jellyfin server on the home network: "Continue watching" from it on the home screen's Continue panel.
 * Signing in uses Jellyfin's Quick Connect: the TV shows a code, the user approves it in a Jellyfin app or the
 * web page where they are already signed in, so no password is ever typed on the TV. The token stays in the app's
 * private settings (backups are off) and is only sent to the server the user entered.
 */
final class Jellyfin {
    private Jellyfin() { }

    static final String URL_PREF = "jf_url", TOKEN = "jf_token", USER = "jf_user";
    static final String APP = "org.jellyfin.androidtv";

    static final class Item {
        final String id, title, episode, art;
        final long pos, dur;
        Item(String id, String title, String episode, String art, long pos, long dur) {
            this.id = id; this.title = title; this.episode = episode; this.art = art; this.pos = pos; this.dur = dur;
        }
        float progress() { return dur > 0 && pos > 0 ? Math.min(1f, (float) pos / dur) : -1f; }
    }

    static final class Code { final String code, secret; Code(String c, String s) { code = c; secret = s; } }

    /** "192.168.1.5:8096" or "http://nas.local:8096/" → "http://192.168.1.5:8096"; null when nothing usable. */
    static String base(String typed) {
        if (typed == null) return null;
        String t = typed.trim();
        if (t.isEmpty() || t.contains(" ")) return null;
        if (!t.startsWith("http://") && !t.startsWith("https://")) t = "http://" + t;
        while (t.endsWith("/") && !t.endsWith("://")) t = t.substring(0, t.length() - 1);
        String host = t.substring(t.indexOf("://") + 3);
        if (host.isEmpty() || host.startsWith(":") || host.startsWith("/")) return null;
        if (!host.contains(":") && !host.contains("/") && t.startsWith("http://")) t += ":8096";   // Jellyfin's own port
        return t;
    }

    /** Jellyfin counts time in ticks of 100 ns. */
    static long ms(long ticks) { return ticks / 10_000L; }

    /** "S1 · E3 · Title" for an episode; "" otherwise. */
    static String episode(int season, int number, String name, boolean tr) {
        StringBuilder b = new StringBuilder();
        if (season > 0) b.append("S").append(season);
        if (number > 0) { if (b.length() > 0) b.append(" · "); b.append(tr ? "B" : "E").append(number); }
        if (name != null && !name.isEmpty()) { if (b.length() > 0) b.append(" · "); b.append(name); }
        return b.toString();
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }
    static String server(Context c) { return base(prefs(c).getString(URL_PREF, "")); }
    static boolean signedIn(Context c) { return server(c) != null && !prefs(c).getString(TOKEN, "").isEmpty(); }

    static void signOut(Context c) { prefs(c).edit().remove(TOKEN).remove(USER).apply(); }

    private static String auth(Context c, String token) {
        String dev = android.provider.Settings.Secure.getString(c.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        return "MediaBrowser Client=\"Sedir\", Device=\"Android TV\", DeviceId=\"sedir-" + (dev == null ? "tv" : dev) + "\", Version=\"" + BuildConfig.VERSION_NAME + "\""
                + (token == null ? "" : ", Token=\"" + token + "\"");
    }

    private static JSONObject call(Context c, String method, String path, String body, String token) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(server(c) + path).openConnection();
        h.setConnectTimeout(4000);
        h.setReadTimeout(6000);
        h.setRequestMethod(method);
        h.setRequestProperty("Authorization", auth(c, token));
        h.setRequestProperty("Accept", "application/json");
        if (body != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = h.getResponseCode();
        if (code == 401) throw new SecurityException("401");
        if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            String s = out.toString("UTF-8").trim();
            return s.startsWith("{") ? new JSONObject(s) : new JSONObject();
        } finally { h.disconnect(); }
    }

    /** Starts Quick Connect: the code to show on the TV. Throws when the server has Quick Connect turned off. */
    static Code start(Context c) throws Exception {
        JSONObject o = call(c, "POST", "/QuickConnect/Initiate", null, null);
        return new Code(o.getString("Code"), o.getString("Secret"));
    }

    /** True once the user approved the code; then the token is saved. */
    static boolean finish(Context c, Code code) throws Exception {
        JSONObject st = call(c, "GET", "/QuickConnect/Connect?Secret=" + java.net.URLEncoder.encode(code.secret, "UTF-8"), null, null);
        if (!st.optBoolean("Authenticated", false)) return false;
        JSONObject a = call(c, "POST", "/Users/AuthenticateWithQuickConnect", new JSONObject().put("Secret", code.secret).toString(), null);
        String token = a.optString("AccessToken", "");
        String user = a.optJSONObject("User") != null ? a.getJSONObject("User").optString("Id", "") : "";
        if (token.isEmpty() || user.isEmpty()) return false;
        prefs(c).edit().putString(TOKEN, token).putString(USER, user).apply();
        return true;
    }

    /** Half-watched items on the server, newest first. Signs out when the server no longer takes the token. */
    static List<Item> resume(Context c, int max) throws Exception {
        List<Item> out = new ArrayList<>();
        String token = prefs(c).getString(TOKEN, ""), user = prefs(c).getString(USER, "");
        if (server(c) == null || token.isEmpty()) return out;
        JSONObject o;
        try {
            o = call(c, "GET", "/Users/" + user + "/Items/Resume?Limit=" + max + "&MediaTypes=Video&Fields=PrimaryImageAspectRatio", null, token);
        } catch (SecurityException e) { signOut(c); throw e; }
        JSONArray items = o.optJSONArray("Items");
        boolean tr = L.tr();
        if (items != null) for (int i = 0; i < items.length() && out.size() < max; i++) {
            JSONObject it = items.getJSONObject(i);
            String id = it.optString("Id", "");
            if (id.isEmpty()) continue;
            boolean ep = "Episode".equals(it.optString("Type"));
            String title = ep ? it.optString("SeriesName", it.optString("Name")) : it.optString("Name");
            int year = it.optInt("ProductionYear");
            String episode = ep ? episode(it.optInt("ParentIndexNumber"), it.optInt("IndexNumber"), it.optString("Name"), tr) : year > 0 ? String.valueOf(year) : "";
            JSONObject ud = it.optJSONObject("UserData");
            long pos = ud == null ? 0 : ms(ud.optLong("PlaybackPositionTicks"));
            long dur = ms(it.optLong("RunTimeTicks"));
            // the thumb of the episode, or the series' backdrop: pictures need no token on Jellyfin
            String art = server(c) + "/Items/" + id + "/Images/" + (it.has("ImageTags") && it.getJSONObject("ImageTags").has("Thumb") ? "Thumb" : "Primary") + "?maxWidth=640";
            out.add(new Item(id, title, episode, art, pos, dur));
        }
        return out;
    }

    static String left(long pos, long dur) {
        long m = Math.max(0, (dur - pos) / 60000L);
        if (m >= 60) return String.format(Locale.ROOT, L.tr() ? "kalan %d sa %d dk" : "%d h %d min left", m / 60, m % 60);
        return L.tr() ? "kalan " + m + " dk" : m + " min left";
    }
}
