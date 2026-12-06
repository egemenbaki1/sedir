package app.sedir.home;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The link with Zapla TV (a separate, free app: github.com/egemenbaki1/zapla). When it is installed:
 *  - the "continue watching" shelf and the catalog are read from its share provider
 *  - shelf cards and catalog rows open in Zapla TV, at the saved position
 * The provider is protected by a signature permission: only apps signed with the same key can read it.
 * Without Zapla every call here returns nothing and the home screen simply has no shelf.
 */
final class CastLink {
    static final String PKG = "com.zapla.tv";
    private static final Uri LIBRARY = Uri.parse("content://com.zapla.tv.share/library");
    private static final Uri CATALOG = Uri.parse("content://com.zapla.tv.share/catalog");
    private static final Uri ART = Uri.parse("content://com.zapla.tv.share/art");
    /** Page covers already read from Zapla, by page; kept small (a shelf holds at most a few cards). */
    private static final Map<String, Bitmap> PAGE_ART = new java.util.LinkedHashMap<String, Bitmap>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) { return size() > 8; }
    };

    private CastLink() { }

    static boolean installed(Context c) {
        try { c.getPackageManager().getPackageInfo(PKG, 0); return true; } catch (Exception e) { return false; }
    }

    /** Zapla's "continue watching" shelf: a half-watched video or the next episode of a series. */
    static final class Shelf {
        final String kind, show, episode, page;
        final long pos, dur;
        Bitmap art;
        Shelf(String k, String s, String e, String p, long po, long d) { kind = k; show = s; episode = e; page = p; pos = po; dur = d; }
    }

    static List<Shelf> shelf(Context c) {
        List<Shelf> out = new ArrayList<>();
        Map<String, String> posters = posters(c);
        List<String> fetch = new ArrayList<>();
        try (Cursor cur = c.getContentResolver().query(LIBRARY, null, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                Shelf s = new Shelf(cur.getString(0), cur.getString(1), cur.getString(2), cur.getString(3), cur.getLong(4), cur.getLong(5));
                String p = posters.get(norm(s.show));
                if (p != null) s.art = poster(c, p, false);
                if (p != null && s.art == null) fetch.add(p);
                if (s.art == null) s.art = pageArt(c, s.page);   // no TMDB poster (yet): the site's own cover
                out.add(s);
            }
        } catch (Exception ignored) { }   // Zapla not installed, or signed with another key
        if (!fetch.isEmpty()) new Thread(() -> { for (String u : fetch) poster(c, u, true); }, "zapla-posters").start();   // shown on the next rebuild
        return out;
    }

    /** One catalog show, as Zapla TV reports it. */
    static final class Show {
        String kind, name, genres, poster, episode, key;
        int count, year;
        long last, pos, dur;
    }

    /** Catalog shows, newest first; kind = "series", "film", "other" or null for all. */
    static List<Show> catalog(Context c, String kind) {
        List<Show> out = new ArrayList<>();
        Uri u = kind == null ? CATALOG : CATALOG.buildUpon().appendQueryParameter("kind", kind).build();
        try (Cursor cur = c.getContentResolver().query(u, null, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                Show s = new Show();
                s.kind = cur.getString(0);
                s.name = cur.getString(1);
                s.count = cur.getInt(2);
                s.genres = cur.getString(3);
                s.year = cur.getInt(4);
                s.poster = cur.getString(5);
                s.last = cur.getLong(6);
                s.episode = cur.getString(7);
                s.pos = cur.getLong(8);
                s.dur = cur.getLong(9);
                s.key = cur.getString(10);
                out.add(s);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static Map<String, String> posters(Context c) {
        Map<String, String> m = new HashMap<>();
        for (Show s : catalog(c, null)) if (s.poster != null && !s.poster.isEmpty()) m.put(norm(s.name), s.poster);
        return m;
    }

    private static String norm(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).trim(); }

    /** A catalog poster (TMDB image), cached on disk; download only off the main thread. */
    static Bitmap poster(Context c, String url, boolean download) {
        if (url == null || !url.startsWith("https://image.tmdb.org/")) return null;
        File dir = new File(c.getCacheDir(), "zapla-posters");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File f = new File(dir, Integer.toHexString(url.hashCode()) + ".jpg");
        if (!f.exists()) {
            if (!download) return null;
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                h.setConnectTimeout(6000);
                h.setReadTimeout(12000);
                try (InputStream in = h.getInputStream(); FileOutputStream out = new FileOutputStream(f)) {
                    byte[] b = new byte[16384];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                } finally { h.disconnect(); }
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                return null;
            }
        }
        return BitmapFactory.decodeFile(f.getPath());
    }

    /**
     * The cover Zapla saved for a page (the site's own image), read through its share provider and scaled down to at
     * most 960x600. Null when Zapla is missing, has no cover for the page, or refuses access: the card stays as it was.
     * The provider hands over a local file, so this is cheap enough for the main thread; hits are kept in memory.
     */
    static Bitmap pageArt(Context c, String page) {
        if (page == null || page.isEmpty()) return null;
        synchronized (PAGE_ART) { Bitmap b = PAGE_ART.get(page); if (b != null) return b; }
        Uri u = ART.buildUpon().appendQueryParameter("page", page).build();
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            o.inJustDecodeBounds = false;
            o.inSampleSize = Art.sampleSize(o.outWidth, o.outHeight, 960, 600);
            Bitmap b;
            try (InputStream in = c.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b != null) synchronized (PAGE_ART) { PAGE_ART.put(page, b); }
            return b;
        } catch (Exception | OutOfMemoryError e) {   // FileNotFound (no cover / no Zapla), SecurityException (other key)
            return null;
        }
    }

    /** Pure image math, kept apart so unit tests can use it without loading the Android-bound outer class. */
    static final class Art {
        private Art() { }

        /** The smallest power-of-two sample size that brings w x h within maxW x maxH (1 for unknown bounds). */
        static int sampleSize(int w, int h, int maxW, int maxH) {
            int s = 1;
            if (w <= 0 || h <= 0) return s;
            while (w / s > maxW || h / s > maxH) s *= 2;
            return s;
        }
    }

    /** Opens a shelf card or catalog row in Zapla TV, which resumes it from the saved position. */
    static void open(Context c, String page, String title) {
        try {
            c.startActivity(new Intent(PKG + ".OPEN").setClassName(PKG, PKG + ".ReadyActivity")
                    .putExtra("page", page).putExtra("title", title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
    }

    /** Opens Zapla TV's catalog screen, optionally on one kind. */
    static void openCatalog(Context c, String kind) {
        try {
            Intent i = new Intent(PKG + ".CATALOG").setPackage(PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (kind != null) i.putExtra("kind", kind);
            c.startActivity(i);
        } catch (Exception ignored) { }
    }

    static String time(long ms) {
        long s = ms / 1000, h = s / 3600, m = (s % 3600) / 60;
        return h > 0 ? L.t(h + " sa " + m + " dk", h + " h " + m + " min") : L.t(m + " dk", m + " min");
    }
}
