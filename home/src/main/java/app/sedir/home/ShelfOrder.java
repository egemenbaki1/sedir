package app.sedir.home;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * The order of the apps on the home row, as the user set it. Once the user moves an app, the whole row as it was
 * shown is written down (pref "pinned", packages in order), so the apps stay where they were put: muscle memory.
 * Apps installed later come after the pinned ones, in the usual order.
 */
final class ShelfOrder {
    private ShelfOrder() { }

    static final String PREF = "pinned";
    static final int FIRST = 0, LEFT = 1, RIGHT = 2;

    static List<String> parse(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) return out;
        for (String s : csv.split(",")) { s = s.trim(); if (!s.isEmpty() && !out.contains(s)) out.add(s); }
        return out;
    }

    /** The pinned apps that are still here, in their order, then the others in the order given. */
    static List<String> merge(List<String> pinned, List<String> available) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String p : pinned) if (available.contains(p)) out.add(p);
        out.addAll(available);
        return new ArrayList<>(out);
    }

    /** The row after moving pkg: to the start, one to the left or one to the right. Unchanged if it can't move. */
    static List<String> move(List<String> row, String pkg, int how) {
        List<String> out = new ArrayList<>(row);
        int i = out.indexOf(pkg);
        if (i < 0) return out;
        int to = how == FIRST ? 0 : how == LEFT ? i - 1 : i + 1;
        if (to < 0 || to >= out.size() || to == i) return out;
        out.remove(i);
        out.add(to, pkg);
        return out;
    }

    /** Where pkg can go: {can move left (or to the start), can move right}. */
    static boolean[] room(List<String> row, String pkg) {
        int i = row.indexOf(pkg);
        return new boolean[]{i > 0, i >= 0 && i < row.size() - 1};
    }
}
