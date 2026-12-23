package app.sedir.home;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Folders in All apps: an app is in at most one folder; a folder with no apps left is gone. Stored as one line per
 * folder, "Name=pkg1,pkg2"; plain Java so it runs in unit tests. Taking an app out of a folder or breaking a folder up
 * never touches the apps themselves.
 */
final class Folders {
    private Folders() { }

    static final String PREF = "folders";
    static final int MAX_NAME = 24;

    static Map<String, List<String>> parse(String s) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        if (s == null) return out;
        for (String line : s.split("\n")) {
            int eq = line.lastIndexOf('=');
            if (eq <= 0) continue;
            String name = line.substring(0, eq).trim();
            List<String> pkgs = new ArrayList<>();
            for (String p : line.substring(eq + 1).split(",")) {
                p = p.trim();
                if (!p.isEmpty() && !pkgs.contains(p) && folderOf(out, p) == null) pkgs.add(p);
            }
            if (!name.isEmpty() && !pkgs.isEmpty()) out.put(name, pkgs);
        }
        return out;
    }

    static String format(Map<String, List<String>> folders) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, List<String>> e : folders.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            if (b.length() > 0) b.append('\n');
            b.append(e.getKey()).append('=').append(String.join(",", e.getValue()));
        }
        return b.toString();
    }

    static String folderOf(Map<String, List<String>> folders, String pkg) {
        for (Map.Entry<String, List<String>> e : folders.entrySet()) if (e.getValue().contains(pkg)) return e.getKey();
        return null;
    }

    /** A usable folder name: one line, no '=', at most MAX_NAME characters; null when nothing is left. */
    static String cleanName(String typed) {
        if (typed == null) return null;
        String t = typed.replace('\n', ' ').replace('\r', ' ').replace('=', '-').trim();
        if (t.length() > MAX_NAME) t = t.substring(0, MAX_NAME).trim();
        return t.isEmpty() ? null : t;
    }

    /** Puts an app in a folder (made if new), taking it out of any other; folder null only takes it out. */
    static String put(String stored, String pkg, String folder) {
        Map<String, List<String>> m = parse(stored);
        for (List<String> l : m.values()) l.remove(pkg);
        if (folder != null) {
            List<String> l = m.get(folder);
            if (l == null) { l = new ArrayList<>(); m.put(folder, l); }
            l.add(pkg);
        }
        return format(m);
    }

    /** Renames a folder; onto an existing name, the two folders become one. */
    static String rename(String stored, String from, String to) {
        Map<String, List<String>> m = parse(stored);
        List<String> moving = m.get(from);
        if (moving == null || to == null || to.equals(from)) return format(m);
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : m.entrySet()) {
            String key = e.getKey().equals(from) ? to : e.getKey();
            List<String> l = out.get(key);
            if (l == null) { l = new ArrayList<>(); out.put(key, l); }
            for (String p : e.getValue()) if (!l.contains(p)) l.add(p);
        }
        return format(out);
    }

    /** Breaks a folder up: its apps go back to All apps. */
    static String dissolve(String stored, String folder) {
        Map<String, List<String>> m = parse(stored);
        m.remove(folder);
        return format(m);
    }
}
