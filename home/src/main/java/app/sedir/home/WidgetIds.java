package app.sedir.home;

import java.util.ArrayList;
import java.util.List;

/** The widgets on Sedir's widget panel, in order, stored as "12,15,3". At most MAX. */
final class WidgetIds {
    private WidgetIds() { }

    static final String PREF = "widget_ids";
    static final int MAX = 4;

    static List<Integer> parse(String s) {
        List<Integer> out = new ArrayList<>();
        if (s == null) return out;
        for (String p : s.split(",")) {
            try { int id = Integer.parseInt(p.trim()); if (id > 0 && !out.contains(id) && out.size() < MAX) out.add(id); }
            catch (NumberFormatException ignored) { }
        }
        return out;
    }

    static String add(String s, int id) {
        List<Integer> l = parse(s);
        if (!l.contains(id) && l.size() < MAX) l.add(id);
        return join(l);
    }

    static String remove(String s, int id) {
        List<Integer> l = parse(s);
        l.remove(Integer.valueOf(id));
        return join(l);
    }

    static String join(List<Integer> l) {
        StringBuilder b = new StringBuilder();
        for (Integer i : l) { if (b.length() > 0) b.append(','); b.append(i); }
        return b.toString();
    }
}
