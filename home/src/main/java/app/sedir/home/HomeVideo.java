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
