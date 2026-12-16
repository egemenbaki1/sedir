package app.sedir.home;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Local playlists contain only YouTube references, never downloaded media. */
final class VideoLibrary {
    static final class Video {
        final String id, title;
        final boolean playlist;
        Video(String id, String title, boolean playlist) {
            if (!id.matches(playlist ? "[A-Za-z0-9_-]{12,100}" : "[A-Za-z0-9_-]{11}"))
                throw new IllegalArgumentException("Invalid YouTube identifier");
            this.id = id;
            this.title = title.isEmpty() ? id : title;
            this.playlist = playlist;
        }
        String url() {
            return "https://www.youtube.com/" + (playlist ? "playlist?list=" : "watch?v=") + id;
        }
    }

    static Video parse(String raw, String title) {
        try {
            String input = raw.trim();
            if (input.matches("[a-zA-Z0-9_-]{11}")) return new Video(input, title, false);
            if (input.matches("(PL|OLAK5uy_|UU|RD)[a-zA-Z0-9_-]{10,90}")) return new Video(input,title,true);
            URI u = URI.create(input.contains("://") ? input : "https://" + input);
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getUserInfo()!=null) return null;
            String host = u.getHost().toLowerCase(Locale.ROOT);
            String path = u.getPath();
            if (host.equals("youtu.be")) return new Video(path.substring(1),title,false);
            if (!host.matches("((www|music|m)\\.)?youtube\\.com")) return null;
            if (path.startsWith("/shorts/") || path.startsWith("/live/"))
                return new Video(path.split("/")[2],title,false);
            String list = null;
            for (String p : u.getRawQuery().split("&")) {
                if (p.startsWith("v=")) return new Video(p.substring(2),title,false);
                if (p.startsWith("list=")) list = p.substring(5);
            }
            if (list!=null) return new Video(list,title,true);
        } catch (RuntimeException ignored) { /* Not a supported link. */ }
        return null;
    }

    static final class Group {
        final String name;
        final List<Video> items = new ArrayList<>();
        Group(String name) { this.name = name; }
        boolean add(Video item) {
            for (Video v : items) if (item.id.equals(v.id)) return false;
            items.add(item);
            return true;
        }
    }
    final List<Group> groups = new ArrayList<>();
    Group create(String name) {
        String s = name.trim();
        if (s.isEmpty() || s.length()>60) return null;
        for (Group g : groups) if (g.name.equalsIgnoreCase(s)) return null;
        Group g = new Group(s);
        groups.add(g);
        return g;
    }
    VideoLibrary(String json) {
        try {
            JSONArray a = new JSONArray(json);
            for (int i=0;i<a.length();i++) {
                JSONObject o = a.optJSONObject(i);
                if (o==null) continue;
                Group g = create(o.optString("name"));
                if (g==null) continue;
                JSONArray b = o.optJSONArray("items");
                if (b!=null) for (int k=0;k<b.length();k++) {
                    JSONObject item = b.optJSONObject(k);
                    if (item==null) continue;
                    Video v = parse(item.optString("url"),item.optString("title"));
                    if (v!=null) g.add(v);
                }
            }
        } catch (JSONException ignored) { }
    }
    String encode() {
        JSONArray a = new JSONArray();
        try {
            for (Group g : groups) {
                JSONArray b = new JSONArray();
                for (Video v : g.items)
                    b.put(new JSONObject().put("title",v.title).put("url",v.url()));
                a.put(new JSONObject().put("name",g.name).put("items",b));
            }
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        return a.toString();
    }
}
