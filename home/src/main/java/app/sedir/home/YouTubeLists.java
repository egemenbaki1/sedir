package app.sedir.home;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The signed-in user's own playlists (YouTube and YouTube Music share them) and a playlist's videos, read with the
 * YouTube Data API v3. Liked videos (LL) come first. Answers are kept for 10 minutes, so browsing costs little of
 * the shared daily quota; when Google can't be reached the last answer is shown.
 */
final class YouTubeLists {
    private YouTubeLists() { }

    static final String LIKED = "LL";
    static final long KEEP_MS = 10 * 60_000L;
    /** The Data API; a debug build may point it at a stand-in on the computer for tests. */
    static volatile String api = "https://www.googleapis.com/youtube/v3";

    static final class Entry {
        final String id, title, art;
        final int count;
        Entry(String id, String title, String art, int count) { this.id = id; this.title = title; this.art = art; this.count = count; }
    }

    private static final class Kept { final long at; final List<Entry> list; Kept(long a, List<Entry> l) { at = a; list = l; } }
    private static final Map<String, Kept> CACHE = new HashMap<>();

    static boolean fresh(long at, long now) { return now - at < KEEP_MS; }

    /** The best picture in a snippet's thumbnails: high, then medium, then default. */
    static String art(JSONObject snippet) {
        JSONObject t = snippet == null ? null : snippet.optJSONObject("thumbnails");
        if (t == null) return "";
        for (String k : new String[]{"high", "medium", "default"}) {
            JSONObject o = t.optJSONObject(k);
            if (o != null && !o.optString("url", "").isEmpty()) return o.optString("url");
        }
        return "";
    }

    /** playlists?mine=true items → entries. */
    static List<Entry> parsePlaylists(JSONObject page) {
        List<Entry> out = new ArrayList<>();
        JSONArray items = page.optJSONArray("items");
        if (items == null) return out;
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null || it.optString("id", "").isEmpty()) continue;
            JSONObject sn = it.optJSONObject("snippet");
            JSONObject cd = it.optJSONObject("contentDetails");
            out.add(new Entry(it.optString("id"), sn == null ? "" : sn.optString("title", ""), art(sn), cd == null ? -1 : cd.optInt("itemCount", -1)));
        }
        return out;
    }

    /** playlistItems items → videos (id = videoId); deleted and private videos are left out. */
    static List<Entry> parseVideos(JSONObject page) {
        List<Entry> out = new ArrayList<>();
        JSONArray items = page.optJSONArray("items");
        if (items == null) return out;
        for (int i = 0; i < items.length(); i++) {
            JSONObject sn = items.optJSONObject(i) == null ? null : items.optJSONObject(i).optJSONObject("snippet");
            JSONObject rid = sn == null ? null : sn.optJSONObject("resourceId");
            String vid = rid == null ? "" : rid.optString("videoId", "");
            String title = sn == null ? "" : sn.optString("title", "");
            if (vid.isEmpty() || title.equals("Deleted video") || title.equals("Private video")) continue;
            out.add(new Entry(vid, title, art(sn), -1));
        }
        return out;
    }

    /** Liked videos first, then the user's playlists, every page. */
    static List<Entry> playlists(Context c, String likedTitle) throws Exception {
        return cached("lists", () -> {
            List<Entry> all = new ArrayList<>();
            String likedArt = "";   // the newest liked video's picture, so the row has a cover like the others
            try {
                org.json.JSONArray it = get(c, "/playlistItems?part=snippet&playlistId=" + LIKED + "&maxResults=1").optJSONArray("items");
                if (it != null && it.length() > 0) likedArt = art(it.getJSONObject(0).optJSONObject("snippet"));
            } catch (Exception ignored) { }   // no picture is fine: the row keeps its icon
            all.add(new Entry(LIKED, likedTitle, likedArt, -1));
            String next = "";
            do {
                JSONObject p = get(c, "/playlists?part=snippet,contentDetails&mine=true&maxResults=50" + (next.isEmpty() ? "" : "&pageToken=" + enc(next)));
                all.addAll(parsePlaylists(p));
                next = p.optString("nextPageToken", "");
            } while (!next.isEmpty() && all.size() < 500);
            return all;
        });
    }

    static List<Entry> videos(Context c, String playlist) throws Exception {
        return cached("v:" + playlist, () -> {
            List<Entry> all = new ArrayList<>();
            String next = "";
            do {
                JSONObject p = get(c, "/playlistItems?part=snippet&maxResults=50&playlistId=" + enc(playlist) + (next.isEmpty() ? "" : "&pageToken=" + enc(next)));
                all.addAll(parseVideos(p));
                next = p.optString("nextPageToken", "");
            } while (!next.isEmpty() && all.size() < 400);
            return all;
        });
    }

    /** The channel's name for "Account: name". */
    static String channelName(Context c) throws Exception {
        JSONArray items = get(c, "/channels?part=snippet&mine=true").optJSONArray("items");
        JSONObject sn = items == null || items.length() == 0 ? null : items.optJSONObject(0).optJSONObject("snippet");
        return sn == null ? "" : sn.optString("title", "");
    }

    static synchronized void forget() { CACHE.clear(); }

    interface Load { List<Entry> run() throws Exception; }

    private static List<Entry> cached(String key, Load load) throws Exception {
        Kept k;
        synchronized (YouTubeLists.class) { k = CACHE.get(key); }
        if (k != null && fresh(k.at, System.currentTimeMillis())) return k.list;
        try {
            List<Entry> l = load.run();
            synchronized (YouTubeLists.class) { CACHE.put(key, new Kept(System.currentTimeMillis(), l)); }
            return l;
        } catch (Exception e) {
            if (k != null) return k.list;   // offline or out of quota: the last answer
            throw e;
        }
    }

    private static JSONObject get(Context c, String path) throws Exception {
        String token = YouTubeAccount.token(c);
        if (token == null) throw new IllegalStateException("signed out");
        HttpURLConnection h = (HttpURLConnection) new URL(api + path).openConnection();
        h.setConnectTimeout(6000);
        h.setReadTimeout(10000);
        h.setRequestProperty("Authorization", "Bearer " + token);
        int status = h.getResponseCode();
        if (status != 200) { h.disconnect(); throw new IllegalStateException("youtube " + status); }
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            return new JSONObject(b.toString("UTF-8"));
        } finally { h.disconnect(); }
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }
}
