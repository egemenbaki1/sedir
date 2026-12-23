package app.sedir.home;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Names the user gave apps ("Rename" in an app's menu): every theme's row and All apps show them instead of the
 * app's own label. Stored as one line per app, "package=name"; plain Java so it runs in unit tests.
 */
final class AppNames {
    private AppNames() { }

    static final String PREF = "app_names";
    static final int MAX = 40;

    static Map<String, String> parse(String s) {
        Map<String, String> out = new LinkedHashMap<>();
        if (s == null) return out;
        for (String line : s.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String name = line.substring(eq + 1).trim();
            if (!name.isEmpty()) out.put(line.substring(0, eq).trim(), name);
        }
        return out;
    }

    static String format(Map<String, String> names) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : names.entrySet()) {
            if (b.length() > 0) b.append('\n');
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        return b.toString();
    }

    /** The name to keep: trimmed, one line, at most MAX characters; empty or the app's own label means none. */
    static String clean(String typed, String own) {
        if (typed == null) return null;
        String t = typed.replace('\n', ' ').replace('\r', ' ').trim();
        if (t.length() > MAX) t = t.substring(0, MAX).trim();
        return t.isEmpty() || t.equals(own) ? null : t;
    }

    /** Sets (or, with a null name, clears) one app's name and returns the new stored text. */
    static String put(String stored, String pkg, String name) {
        Map<String, String> m = parse(stored);
        if (name == null) m.remove(pkg); else m.put(pkg, name);
        return format(m);
    }

    static String label(Map<String, String> names, String pkg, String own) {
        String n = names.get(pkg);
        return n != null ? n : own;
    }
}
