package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Settings backup: Sedir's settings to one file on the TV (Android/data/app.sedir.home/files/sedir-yedek.json),
 * and the user's own Studio themes and photo album beside it (sedir-yedek/themes, sedir-yedek/album), to copy to
 * another TV or to restore after a reset. Secrets (the PIN, the bulb's key, media server sign-ins) are never written. Restoring never
 * deletes anything: files of the same name are replaced, others are kept.
 */
final class Backup {
    static final String FILE = "sedir-yedek.json", DIR = "sedir-yedek";
    /** Never written or restored: secrets, sign-in tokens, and what only means something on this TV. */
    static final String[] SECRET = {Lock.PIN, "bulb_key",
            Jellyfin.TOKEN, Jellyfin.USER, Emby.TOKEN, Emby.USER, Plex.ACCOUNT, Plex.TOKEN, Plex.SERVER, Plex.CLIENT, Kodi.PASS,
            WidgetIds.PREF};   // widget ids are given out by this TV's widget service
    /** Folders in filesDir that hold what the user made. */
    static final String[] FOLDERS = {"themes", "album"};
    /** Set-valued keys that backups before 1.1.0-beta18 wrote as the text of an array. */
    private static final String[] OLD_SETS = {"hidden"};

    private Backup() { }

    static File file(Context c) { return new File(c.getExternalFilesDir(null), FILE); }

    static int export(Context c) throws Exception {
        JSONObject o = encode(prefs(c).getAll());
        Files.write(file(c).toPath(), o.toString(1).getBytes(StandardCharsets.UTF_8));
        File out = new File(c.getExternalFilesDir(null), DIR);
        for (String f : FOLDERS) copyTree(new File(c.getFilesDir(), f), new File(out, f));
        return o.length();
    }

    static int restore(Context c) throws Exception {
        JSONObject o = new JSONObject(new String(Files.readAllBytes(file(c).toPath()), StandardCharsets.UTF_8));
        SharedPreferences.Editor ed = prefs(c).edit();
        int n = apply(o, wrap(ed));
        ed.commit();
        File in = new File(c.getExternalFilesDir(null), DIR);
        for (String f : FOLDERS) copyTree(new File(in, f), new File(c.getFilesDir(), f));
        return n;
    }

    /** Preferences to the backup's JSON; sets as real arrays ("S"), secrets left out. */
    static JSONObject encode(Map<String, ?> all) throws Exception {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            if (secret(e.getKey()) || e.getValue() == null) continue;
            Object v = e.getValue();
            String t = v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l"
                    : v instanceof Float ? "f" : v instanceof Set ? "S" : "s";
            o.put(e.getKey(), new JSONObject().put("t", t).put("v", v instanceof Set ? new JSONArray((Set<?>) v) : v));
        }
        return o;
    }

    /** Writes a backup's values into the editor with their own types; returns how many. */
    static int apply(JSONObject o, Editor ed) throws Exception {
        int n = 0;
        for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            if (secret(k)) continue;
            JSONObject t = o.optJSONObject(k);
            if (t == null) continue;
            switch (t.optString("t")) {
                case "b": ed.putBoolean(k, t.getBoolean("v")); break;
                case "i": ed.putInt(k, t.getInt("v")); break;
                case "l": ed.putLong(k, t.getLong("v")); break;
                case "f": ed.putFloat(k, (float) t.getDouble("v")); break;
                case "S": ed.putStringSet(k, toSet(t.getJSONArray("v"))); break;
                default: {
                    String v = t.getString("v");
                    // an older backup wrote the hidden apps as text; as text they would crash the home screen
                    if (oldSet(k)) { if (v.startsWith("[")) ed.putStringSet(k, toSet(new JSONArray(v))); else continue; }
                    else ed.putString(k, v);
                }
            }
            n++;
        }
        return n;
    }

    /** The few editor calls apply() needs, so it runs in plain unit tests too. */
    interface Editor {
        void putBoolean(String k, boolean v);
        void putInt(String k, int v);
        void putLong(String k, long v);
        void putFloat(String k, float v);
        void putString(String k, String v);
        void putStringSet(String k, Set<String> v);
    }

    private static Editor wrap(SharedPreferences.Editor ed) {
        return new Editor() {
            @Override public void putBoolean(String k, boolean v) { ed.putBoolean(k, v); }
            @Override public void putInt(String k, int v) { ed.putInt(k, v); }
            @Override public void putLong(String k, long v) { ed.putLong(k, v); }
            @Override public void putFloat(String k, float v) { ed.putFloat(k, v); }
            @Override public void putString(String k, String v) { ed.putString(k, v); }
            @Override public void putStringSet(String k, Set<String> v) { ed.putStringSet(k, v); }
        };
    }

    private static Set<String> toSet(JSONArray a) {
        Set<String> s = new HashSet<>();
        for (int i = 0; i < a.length(); i++) s.add(a.optString(i));
        return s;
    }

    /**
     * Copies a folder's regular files into another, keeping sub-folders, replacing files of the same name and
     * deleting nothing. Links are skipped, so a backup folder can never write outside its target.
     */
    static int copyTree(File from, File to) throws IOException {
        if (!from.isDirectory() || Files.isSymbolicLink(from.toPath())) return 0;
        File[] list = from.listFiles();
        if (list == null) return 0;
        String root = to.getCanonicalPath() + File.separator;
        int n = 0;
        for (File f : list) {
            if (Files.isSymbolicLink(f.toPath())) continue;
            File dst = new File(to, f.getName());
            if (!dst.getCanonicalPath().startsWith(root)) continue;
            if (f.isDirectory()) n += copyTree(f, dst);
            else if (f.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                to.mkdirs();
                Files.copy(f.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
                n++;
            }
        }
        return n;
    }

    private static boolean oldSet(String k) { for (String s : OLD_SETS) if (s.equals(k)) return true; return false; }

    /** Secrets, and per-device notes that mean nothing elsewhere (flash-check results, keyed by this TV's file paths). */
    private static boolean secret(String k) {
        if (k.startsWith(FlashScan.KEY)) return true;
        for (String s : SECRET) if (s.equals(k)) return true;
        return false;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }
}
