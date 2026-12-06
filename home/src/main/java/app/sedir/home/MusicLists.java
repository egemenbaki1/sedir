package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Kullanıcının kendi çalma listeleri (duvar çaları ≡ panelinde görünür). Telefondan bir YouTube / YouTube Music çalma
 * listesi bağlantısı ya da kanal bağlantısı yapıştırılır; kanal ise herkese açık / liste dışı tüm listeleri eklenir.
 * Gizli listeler ve "Beğendiğin müzikler" hesap gerektirdiği için okunamaz.
 */
final class MusicLists {
    private MusicLists() { }

    static final class Item {
        String title, url;
        int count;
    }

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static synchronized List<Item> all(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("music_lists", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.title = o.optString("title");
                it.url = o.optString("url");
                it.count = o.optInt("count", -1);
                out.add(it);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static synchronized void save(Context c, List<Item> l) {
        JSONArray a = new JSONArray();
        try {
            for (Item it : l) a.put(new JSONObject().put("title", it.title).put("url", it.url).put("count", it.count));
        } catch (Exception ignored) { }
        p(c).edit().putString("music_lists", a.toString()).apply();
    }

    static String json(Context c) {
        JSONArray a = new JSONArray();
        try {
            for (Item it : all(c)) a.put(new JSONObject().put("title", it.title).put("url", it.url).put("count", it.count));
        } catch (Exception ignored) { }
        return a.toString();
    }

    /** Bağlantıyı ekler (ağ işi; ana iş parçacığında çağrılmaz). Dönüş: eklenen liste sayısı, hata ise -1. */
    static int add(Context c, String url) {
        url = Yt.normalizeList(url == null ? "" : url.trim());
        if (!url.startsWith("http")) return -1;
        List<Item> found = new ArrayList<>();
        try {
            if (url.contains("list=") && !url.contains("list=RDAMVM")) {
                Item it = new Item();
                String[] m = Yt.playlistMeta(url);
                it.title = m[0];
                it.url = m[1];
                it.count = Integer.parseInt(m[2]);
                found.add(it);
            } else if (url.contains("/channel/") || url.contains("/@") || url.contains("/c/") || url.contains("/user/")) {
                for (String[] m : Yt.channelPlaylists(url)) {
                    Item it = new Item();
                    it.title = m[0];
                    it.url = m[1];
                    it.count = Integer.parseInt(m[2]);
                    found.add(it);
                }
            } else return -1;
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "çalma listesi eklenemedi: " + url, e);
            return -1;
        }
        if (found.isEmpty()) return 0;
        List<Item> l = all(c);
        int added = 0;
        for (Item f : found) {
            boolean have = false;
            for (Item x : l) if (x.url.equals(f.url)) { x.title = f.title; x.count = f.count; have = true; }
            if (!have) { l.add(f); added++; }
        }
        save(c, l);
        return added;
    }

    static void remove(Context c, int i) {
        List<Item> l = all(c);
        if (i >= 0 && i < l.size()) { l.remove(i); save(c, l); }
    }

    static boolean removeByUrl(Context c, String url) {
        if (url == null) return false;
        List<Item> l = all(c);
        boolean changed = removeByUrl(l, url);
        if (changed) save(c, l);
        return changed;
    }

    static boolean removeByUrl(List<Item> l, String url) {
        if (l == null || url == null) return false;
        boolean changed = false;
        for (int i = l.size() - 1; i >= 0; i--) {
            if (url.equals(l.get(i).url)) { l.remove(i); changed = true; }
        }
        return changed;
    }
}
