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

/**
 * An Emby server on the home network: "Continue watching" from it on the Continue panel, like Jellyfin (which
 * grew out of Emby and kept its API). Emby has no Quick Connect, so the user signs in once with their Emby user
 * name and password on the TV; the password goes to that server only and is never stored, only the token it
 * returns (in the app's private settings, backups off).
 */
final class Emby {
    private Emby() { }

    static final String URL_PREF = "emby_url", TOKEN = "emby_token", USER = "emby_user";
    static final String APP = "tv.emby.embyatv";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }
    static String server(Context c) { return Jellyfin.base(prefs(c).getString(URL_PREF, "")); }
    static boolean signedIn(Context c) { return server(c) != null && !prefs(c).getString(TOKEN, "").isEmpty(); }
    static void signOut(Context c) { prefs(c).edit().remove(TOKEN).remove(USER).apply(); }

    /** Emby's header: who is calling, and the token once signed in. */
    static String auth(String device, String version, String token) {
        return "Emby Client=\"Sedir\", Device=\"Android TV\", DeviceId=\"sedir-" + device + "\", Version=\"" + version + "\""
                + (token == null ? "" : ", Token=\"" + token + "\"");
    }

    private static JSONObject call(Context c, String method, String path, String body, String token) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(server(c) + path).openConnection();
        h.setConnectTimeout(4000);
        h.setReadTimeout(6000);
        h.setRequestMethod(method);
        String dev = android.provider.Settings.Secure.getString(c.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        h.setRequestProperty("X-Emby-Authorization", auth(dev == null ? "tv" : dev, BuildConfig.VERSION_NAME, token));
        if (token != null) h.setRequestProperty("X-Emby-Token", token);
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

    /** Signs in; throws SecurityException on a wrong name or password. The password is not kept. */
    static void signIn(Context c, String user, String password) throws Exception {
        JSONObject a = call(c, "POST", "/Users/AuthenticateByName", new JSONObject().put("Username", user).put("Pw", password).toString(), null);
        String token = a.optString("AccessToken", "");
        String id = a.optJSONObject("User") != null ? a.getJSONObject("User").optString("Id", "") : "";
        if (token.isEmpty() || id.isEmpty()) throw new SecurityException("no token");
        prefs(c).edit().putString(TOKEN, token).putString(USER, id).apply();
    }

    static List<Jellyfin.Item> resume(Context c, int max) throws Exception {
        List<Jellyfin.Item> out = new ArrayList<>();
        String token = prefs(c).getString(TOKEN, ""), user = prefs(c).getString(USER, "");
        if (server(c) == null || token.isEmpty()) return out;
        JSONObject o;
        try { o = call(c, "GET", "/Users/" + user + "/Items/Resume?Limit=" + max + "&MediaTypes=Video", null, token); }
        catch (SecurityException e) { signOut(c); throw e; }
        JSONArray items = o.optJSONArray("Items");
        boolean tr = L.tr();
        if (items != null) for (int i = 0; i < items.length() && out.size() < max; i++) {
            JSONObject it = items.getJSONObject(i);
            String id = it.optString("Id", "");
            if (id.isEmpty()) continue;
            boolean ep = "Episode".equals(it.optString("Type"));
            int year = it.optInt("ProductionYear");
            String title = ep ? it.optString("SeriesName", it.optString("Name")) : it.optString("Name");
            String episode = ep ? Jellyfin.episode(it.optInt("ParentIndexNumber"), it.optInt("IndexNumber"), it.optString("Name"), tr) : year > 0 ? String.valueOf(year) : "";
            JSONObject ud = it.optJSONObject("UserData");
            long pos = ud == null ? 0 : Jellyfin.ms(ud.optLong("PlaybackPositionTicks"));
            JSONObject tags = it.optJSONObject("ImageTags");
            String art = server(c) + "/Items/" + id + "/Images/" + (tags != null && tags.has("Thumb") ? "Thumb" : "Primary") + "?maxWidth=640";
            out.add(new Jellyfin.Item(id, title, episode, art, pos, Jellyfin.ms(it.optLong("RunTimeTicks"))));
        }
        return out;
    }
}
