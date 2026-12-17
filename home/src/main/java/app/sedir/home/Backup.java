package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Settings backup: Sedir's settings to one file on the TV (Android/data/app.sedir.home/files/sedir-yedek.json),
 * to copy to another TV or to restore after a reset. Secrets (the PIN, the bulb's key) are never written.
 */
final class Backup {
    static final String FILE = "sedir-yedek.json";
    private static final String[] SECRET = {Lock.PIN, "bulb_key"};

    private Backup() { }

    static File file(Context c) { return new File(c.getExternalFilesDir(null), FILE); }

    static int export(Context c) throws Exception {
        JSONObject o = new JSONObject();
        int n = 0;
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            if (secret(e.getKey())) continue;
            Object v = e.getValue();
            JSONObject t = new JSONObject().put("t", v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof Float ? "f" : "s");
            o.put(e.getKey(), t.put("v", v instanceof java.util.Set ? new org.json.JSONArray((java.util.Set<?>) v).toString() : v));
            n++;
        }
        java.nio.file.Files.write(file(c).toPath(), o.toString(1).getBytes(StandardCharsets.UTF_8));
        return n;
    }

    static int restore(Context c) throws Exception {
        JSONObject o = new JSONObject(new String(java.nio.file.Files.readAllBytes(file(c).toPath()), StandardCharsets.UTF_8));
        SharedPreferences.Editor ed = prefs(c).edit();
        int n = 0;
        for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            if (secret(k)) continue;
            JSONObject t = o.getJSONObject(k);
            switch (t.optString("t")) {
                case "b": ed.putBoolean(k, t.getBoolean("v")); break;
                case "i": ed.putInt(k, t.getInt("v")); break;
                case "l": ed.putLong(k, t.getLong("v")); break;
                case "f": ed.putFloat(k, (float) t.getDouble("v")); break;
                default: ed.putString(k, t.getString("v"));
            }
            n++;
        }
        ed.commit();
        return n;
    }

    private static boolean secret(String k) { for (String s : SECRET) if (s.equals(k)) return true; return false; }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }
}
