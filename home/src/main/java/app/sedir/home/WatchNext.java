package app.sedir.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.net.Uri;

import java.util.ArrayList;
import java.util.List;

/**
 * Half-watched shows and next episodes that TV apps (YouTube, Netflix, Prime Video, Plex…) publish to Android's
 * "Watch Next" list, the same list Google TV's own home shows.
 *
 * Android gives a third-party home app these rows only with READ_TV_LISTINGS, a runtime permission the user grants
 * once; then it returns every app's rows that are marked searchable (the default). Without it, nothing: no error.
 * Sedir only reads them, on the TV, and never stores or sends them.
 */
final class WatchNext {
    static final String PERMISSION = "android.permission.READ_TV_LISTINGS";
    static final int CONTINUE = 0, NEXT = 1, NEW = 2, WATCHLIST = 3;

    static final class Item {
        final String pkg, title, episode, art, intent;
        final long pos, dur, at;
        final int type;
        Item(String pkg, String title, String episode, String art, String intent, long pos, long dur, long at, int type) {
            this.pkg = pkg; this.title = title; this.episode = episode; this.art = art; this.intent = intent;
            this.pos = pos; this.dur = dur; this.at = at; this.type = type;
        }
        /** 0..1 watched, or -1 when the app gave no position. */
        float progress() { return dur > 0 && pos > 0 ? Math.min(1f, (float) pos / dur) : -1f; }
    }

    private WatchNext() { }

    /** The one show the home screen offers to continue: the newest half-watched show or next episode. */
    static Item pickHome(List<Item> items) {
        if (items == null) return null;
        for (Item it : items)
            if (it != null && (it.type == CONTINUE || it.type == NEXT) && it.title != null && !it.title.isEmpty()) return it;
        return null;
    }

    /** Same show, same episode, within the same minute: the home tile need not change. */
    static boolean same(Item a, Item b) {
        if (a == null || b == null) return a == b;
        return java.util.Objects.equals(a.pkg, b.pkg) && java.util.Objects.equals(a.title, b.title)
                && java.util.Objects.equals(a.episode, b.episode) && a.pos / 60_000 == b.pos / 60_000;
    }

    /** The TV has Android's TV provider (every Android TV and Google TV does). */
    static boolean available(Context c) {
        return c.getPackageManager().resolveContentProvider(TvContract.AUTHORITY, 0) != null;
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * The newest rows first, own and hidden rows left out, one row per show. Off the main thread.
     * No selection or sort is passed: the provider refuses a selection from a non-system caller.
     */
    static List<Item> read(Context c, int max) {
        List<Item> out = new ArrayList<>();
        if (!allowed(c)) return out;
        String[] cols = {
                TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME,
                TvContract.WatchNextPrograms.COLUMN_TITLE,
                TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,
                TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER,
                TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
                TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
                TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI,
                TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
                TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
                TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS,
                TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
                TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE,
                TvContract.WatchNextPrograms.COLUMN_BROWSABLE,
        };
        java.util.Set<String> seen = new java.util.HashSet<>();
        try (Cursor cur = c.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI, cols, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                String pkg = cur.getString(0), title = cur.getString(1);
                if (pkg == null || title == null || title.trim().isEmpty() || pkg.equals(c.getPackageName())) continue;
                if (!cur.isNull(12) && cur.getInt(12) == 0) continue;   // the app hid it
                String ep = episode(cur.getString(3), cur.getString(4), cur.getString(2));
                String art = cur.isNull(6) ? cur.getString(5) : cur.getString(6);   // the 16:9 still first
                out.add(new Item(pkg, title.trim(), ep, art, cur.getString(7),
                        cur.getLong(8), cur.getLong(9), cur.getLong(10), cur.isNull(11) ? CONTINUE : cur.getInt(11)));
            }
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "watch next", e);
        }
        out.sort((a, b) -> Long.compare(b.at, a.at));
        List<Item> top = new ArrayList<>();
        for (Item it : out) {
            if (!seen.add(it.pkg + "\n" + it.title.toLowerCase(java.util.Locale.ROOT))) continue;
            top.add(it);
            if (top.size() >= max) break;
        }
        return top;
    }

    /** "S2 · E5 · The title", whatever parts the app gave. */
    static String episode(String season, String number, String title) {
        StringBuilder b = new StringBuilder();
        if (season != null && !season.isEmpty()) b.append(L.t("S", "S")).append(season);
        if (number != null && !number.isEmpty()) b.append(b.length() > 0 ? " · " : "").append(L.t("B", "E")).append(number);
        if (title != null && !title.trim().isEmpty()) b.append(b.length() > 0 ? " · " : "").append(title.trim());
        return b.toString();
    }

    /**
     * Opens the item where the app said; the app itself when its link is missing, broken or points elsewhere.
     * The link comes from another app, so it may only open that app: never Sedir's own screens or a third app,
     * and never with URI permission grants.
     */
    static boolean open(Context c, Item it) {
        if (it.intent != null) {
            Intent i = null;
            try { i = Intent.parseUri(it.intent, Intent.URI_INTENT_SCHEME); } catch (Exception ignored) { }
            if (i == null || i.getAction() == null && i.getData() == null && i.getComponent() == null)
                i = new Intent(Intent.ACTION_VIEW, Uri.parse(it.intent));   // some apps store a plain deep link
            i.setSelector(null);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);   // drops any FLAG_GRANT_* the link carried
            if (i.getComponent() == null) i.setPackage(it.pkg);
            android.content.pm.ResolveInfo ri = c.getPackageManager().resolveActivity(i, 0);
            if (ri != null && ri.activityInfo != null && it.pkg.equals(ri.activityInfo.packageName) && ri.activityInfo.exported) {
                try { c.startActivity(i); return true; } catch (Exception ignored) { }
            }
        }
        Intent launch = c.getPackageManager().getLeanbackLaunchIntentForPackage(it.pkg);
        if (launch == null) launch = c.getPackageManager().getLaunchIntentForPackage(it.pkg);
        if (launch == null) return false;
        c.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    /** "38 min left", "Next episode", "Watchlist", "New". */
    static String meta(Item it) {
        switch (it.type) {
            case NEXT: return L.t("Sıradaki bölüm", "Next episode");
            case NEW: return L.t("Yeni", "New");
            case WATCHLIST: return L.t("İzleme listesi", "Watchlist");
            default:
                if (it.dur > 0 && it.pos > 0) return L.t("kalan ", "") + CastLink.time(Math.max(0, it.dur - it.pos)) + L.t("", " left");
                return L.t("Devam et", "Continue");
        }
    }
}
