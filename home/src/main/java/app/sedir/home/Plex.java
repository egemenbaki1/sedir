package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Plex "On Deck" (what to keep watching) on the home screen's Continue panel. Signing in uses plex.tv/link: the
 * TV shows a 4-letter code, the user enters it at plex.tv/link where they are already signed in, so no password
 * is typed on the TV. The tokens stay in the app's private settings (backups are off); the account token is only
 * sent to plex.tv, the server's token only to that server, as a header, never in a link.
 */
final class Plex {
    private Plex() { }

    static final String ON = "plex_on", ACCOUNT = "plex_account", SERVER = "plex_server", TOKEN = "plex_token", CLIENT = "plex_client";
    static final String APP = "com.plexapp.android";
    /** plex.tv; a debug build may point it elsewhere (a stand-in server on the computer) for tests. */
    static volatile String tv = "https://plex.tv";

    static final class Item {
        final String title, episode, art;
        final long pos, dur;
        Item(String title, String episode, String art, long pos, long dur) { this.title = title; this.episode = episode; this.art = art; this.pos = pos; this.dur = dur; }
        float progress() { return dur > 0 && pos > 0 ? Math.min(1f, (float) pos / dur) : -1f; }
    }

    static final class Pin { final long id; final String code; Pin(long i, String c) { id = i; code = c; } }

    /** The server's address to use: a local one first (no trip through the internet), then any https one. */
    static String pickUri(JSONArray connections) {
        if (connections == null) return null;
        String any = null;
        for (int i = 0; i < connections.length(); i++) {
            JSONObject c = connections.optJSONObject(i);
            if (c == null || c.optBoolean("relay")) continue;
            String uri = c.optString("uri", "");
            if (uri.isEmpty()) continue;
            if (c.optBoolean("local")) return uri;
            if (any == null) any = uri;
        }
        return any;
    }

    /** "S1 · E3 · Title" for an episode, the year for a film. */
    static String label(String type, int season, int number, String name, int year, boolean tr) {
        if ("episode".equals(type)) return Jellyfin.episode(season, number, name, tr);
        return year > 0 ? String.valueOf(year) : "";
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }
    static boolean on(Context c) { return prefs(c).getBoolean(ON, false); }
    static boolean signedIn(Context c) { return !prefs(c).getString(SERVER, "").isEmpty() && !prefs(c).getString(TOKEN, "").isEmpty(); }

    static void signOut(Context c) {
        String server = prefs(c).getString(SERVER, "");
        if (!server.isEmpty()) MediaTokens.put(server, null);
        prefs(c).edit().remove(ACCOUNT).remove(SERVER).remove(TOKEN).apply();
    }

    private static String client(Context c) {
        String id = prefs(c).getString(CLIENT, "");
        if (id.isEmpty()) { id = "sedir-" + UUID.randomUUID(); prefs(c).edit().putString(CLIENT, id).apply(); }
        return id;
    }

    private static Object call(Context c, String method, String url, String token) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(5000);
        h.setReadTimeout(8000);
        h.setRequestMethod(method);
        h.setRequestProperty("Accept", "application/json");
        h.setRequestProperty("X-Plex-Product", "Sedir");
        h.setRequestProperty("X-Plex-Version", BuildConfig.VERSION_NAME);
        h.setRequestProperty("X-Plex-Client-Identifier", client(c));
        h.setRequestProperty("X-Plex-Device-Name", "Sedir (Android TV)");
        if (token != null) h.setRequestProperty("X-Plex-Token", token);
        if ("POST".equals(method)) { h.setDoOutput(true); h.getOutputStream().close(); }
        int code = h.getResponseCode();
        if (code == 401) throw new SecurityException("401");
        if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            String s = out.toString("UTF-8").trim();
            return s.startsWith("[") ? new JSONArray(s) : s.startsWith("{") ? new JSONObject(s) : new JSONObject();
        } finally { h.disconnect(); }
    }

    static Pin start(Context c) throws Exception {
        JSONObject o = (JSONObject) call(c, "POST", tv + "/api/v2/pins?strong=false", null);
        return new Pin(o.getLong("id"), o.getString("code"));
    }

    /** True once the code was entered at plex.tv/link and a server of the account was found. */
    static boolean finish(Context c, Pin pin) throws Exception {
        JSONObject o = (JSONObject) call(c, "GET", tv + "/api/v2/pins/" + pin.id, null);
        String account = o.optString("authToken", "");
        if (account.isEmpty() || "null".equals(account)) return false;
        Object res = call(c, "GET", tv + "/api/v2/resources?includeHttps=1&includeRelay=0", account);
        JSONArray all = res instanceof JSONArray ? (JSONArray) res : new JSONArray();
        String server = null, token = null;
        for (int pass = 0; pass < 2 && server == null; pass++)   // the account's own server first, then a shared one
            for (int i = 0; i < all.length(); i++) {
                JSONObject r = all.getJSONObject(i);
                if (!r.optString("provides").contains("server")) continue;
                if (pass == 0 && !r.optBoolean("owned")) continue;
                String uri = pickUri(r.optJSONArray("connections"));
                if (uri == null) continue;
                server = uri;
                token = r.optString("accessToken", account);
                break;
            }
        if (server == null) throw new IllegalStateException("no server");
        prefs(c).edit().putString(ACCOUNT, account).putString(SERVER, server).putString(TOKEN, token).apply();
        return true;
    }

    static List<Item> onDeck(Context c, int max) throws Exception {
        List<Item> out = new ArrayList<>();
        String server = prefs(c).getString(SERVER, ""), token = prefs(c).getString(TOKEN, "");
        if (server.isEmpty() || token.isEmpty()) return out;
        MediaTokens.put(server, token);
        JSONObject o;
        try { o = (JSONObject) call(c, "GET", server + "/library/onDeck?X-Plex-Container-Size=" + max, token); }
        catch (SecurityException e) { signOut(c); throw e; }
        JSONObject mc = o.optJSONObject("MediaContainer");
        JSONArray md = mc == null ? null : mc.optJSONArray("Metadata");
        boolean tr = L.tr();
        if (md != null) for (int i = 0; i < md.length() && out.size() < max; i++) {
            JSONObject m = md.getJSONObject(i);
            String type = m.optString("type");
            boolean ep = "episode".equals(type);
            String title = ep ? m.optString("grandparentTitle", m.optString("title")) : m.optString("title");
            String thumb = m.optString(ep ? "thumb" : "art", m.optString("thumb", ""));
            String art = thumb.isEmpty() ? null : server + "/photo/:/transcode?width=640&height=360&minSize=1&url=" + java.net.URLEncoder.encode(thumb, "UTF-8");
            out.add(new Item(title, label(type, m.optInt("parentIndex"), m.optInt("index"), m.optString("title"), m.optInt("year"), tr), art, m.optLong("viewOffset"), m.optLong("duration")));
        }
        return out;
    }
}
