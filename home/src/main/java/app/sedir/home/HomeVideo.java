package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

/** The playlist shown on the home screen's mini screen. A copy is kept so the card never depends on the YouTube page. */
final class HomeVideo {
    static final String PREF = "video_home_v1";

    private HomeVideo() { }

    /** The chosen list, or null when none is chosen or it is empty. */
    static VideoLibrary.Group chosen(Context c) {
        return decode(c.getSharedPreferences("home", Context.MODE_PRIVATE).getString(PREF, ""));
    }

    static VideoLibrary.Group decode(String json) {
        if (json == null || json.isEmpty()) return null;
        VideoLibrary lib = new VideoLibrary(json);
        return lib.groups.isEmpty() || lib.groups.get(0).items.isEmpty() ? null : lib.groups.get(0);
    }

    static String encode(VideoLibrary.Group g) {
        VideoLibrary lib = new VideoLibrary("[]");
        VideoLibrary.Group copy = lib.create(g.name);
        if (copy == null) return "";
        for (VideoLibrary.Video v : g.items) copy.add(v);
        return lib.encode();
    }

    /** Sedir's own picks: what the home screen's mini screen plays until the user chooses a list. */
    static final String[] PICKS = {"K4DyBUG242c Cartoon, Jéja · On & On", "3nQNiWdeH2Q Janji · Heroes Tonight",
            "J2X5mJ3HDYE DEAF KEV · Invincible", "60ItHLz5WEA Alan Walker · Faded",
            "OPf0YbXqDm0 Mark Ronson · Uptown Funk", "fJ9rUzIMcZQ Queen · Bohemian Rhapsody",
            "2Vv-BfVoq4g Ed Sheeran · Perfect", "09R8_2nJtjg Maroon 5 · Sugar"};

    /** 24/7 live radios (checked live on 17 Dec 2026). A stream that ends fails to embed and the window skips it. */
    static final String[] LIVE = {"5yx6BWlEVcY Chillhop · Jazzy & lofi beats", "7NOSDKb0HlU Chillhop · Lofi hip hop radio",
            "4xDzrJKXOOY Lofi Girl · Synthwave radio", "S_MOd40zlYU Lofi Girl · Dark ambient radio",
            "Dx5qFachd3A Cafe Music BGM · Jazz piano radio", "36YnV9STBqc The Good Life Radio · Chill house"};

    static boolean isLive(String id) {
        for (String row : LIVE) if (row.startsWith(id + " ")) return true;
        return false;
    }

    static VideoLibrary.Group live() {
        VideoLibrary.Group g = new VideoLibrary.Group(L.t("Canlı radyo", "Live radio"));
        for (String row : LIVE) g.add(new VideoLibrary.Video(row.substring(0, 11), row.substring(12), false));
        return g;
    }

    static VideoLibrary.Group picks() {
        VideoLibrary.Group g = new VideoLibrary.Group(L.t("Seçkiler", "Picks"));
        for (String row : PICKS) g.add(new VideoLibrary.Video(row.substring(0, 11), row.substring(12), false));
        return g;
    }

    /** What the mini screen plays: the chosen list, else the picks. */
    static VideoLibrary.Group forHome(Context c) {
        VideoLibrary.Group g = chosen(c);
        return g != null ? g : picks();
    }

    /** Every list the window can play from: Sedir's picks first, then the lists made on the YouTube page. */
    static java.util.List<VideoLibrary.Group> shelves(Context c) {
        java.util.List<VideoLibrary.Group> out = new java.util.ArrayList<>();
        out.add(picks());
        out.add(live());
        VideoLibrary lib = new VideoLibrary(c.getSharedPreferences("home", Context.MODE_PRIVATE).getString("video_lists_v1", "[]"));
        for (VideoLibrary.Group g : lib.groups) if (!g.items.isEmpty()) out.add(g);
        VideoLibrary.Group now = chosen(c);   // the list playing now, even if it was renamed or deleted on the YouTube page
        if (now != null) {
            boolean listed = false;
            for (VideoLibrary.Group g : out) listed |= g.name.equals(now.name);
            if (!listed) out.add(now);
        }
        return out;
    }

    static boolean isChosen(Context c, VideoLibrary.Group g) {
        VideoLibrary.Group now = chosen(c);
        return g != null && now != null && now.name.equals(g.name);
    }

    static void choose(Context c, VideoLibrary.Group g) {
        SharedPreferences.Editor e = c.getSharedPreferences("home", Context.MODE_PRIVATE).edit();
        if (g == null || g.items.isEmpty()) e.remove(PREF); else e.putString(PREF, encode(g));
        e.apply();
    }
}
