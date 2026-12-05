package app.sedir.home;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Everything the home screen can do besides opening apps, in one list. The control centre shows the
 * available ones; the shortcuts area shows the ones the user picked (pref "shortcuts", comma-separated ids).
 */
final class Features {
    private Features() { }

    static final class F {
        final String id, tr, en;
        final int icon;   // Heykel.Icon kind
        final BooleanSupplier available;
        final Runnable open;

        F(String id, int icon, String tr, String en, BooleanSupplier available, Runnable open) {
            this.id = id;
            this.icon = icon;
            this.tr = tr;
            this.en = en;
            this.available = available;
            this.open = open;
        }

        String label() { return L.t(tr, en); }
    }

    /** The picked features that exist and are available now, in the user's order. */
    static List<F> resolve(List<F> all, List<String> ids) {
        List<F> out = new ArrayList<>();
        for (String id : ids) for (F f : all) if (f.id.equals(id) && f.available.getAsBoolean()) { out.add(f); break; }
        return out;
    }

    static List<String> parseIds(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) return out;
        for (String s : csv.split(",")) { s = s.trim(); if (!s.isEmpty() && !out.contains(s)) out.add(s); }
        return out;
    }

    static List<String> shortcutIds(SharedPreferences p) { return parseIds(p.getString("shortcuts", "")); }

    /** Adds the feature to the shortcuts, or removes it if it's there. Returns true if it's now a shortcut. */
    static boolean toggleShortcut(SharedPreferences p, String id) {
        List<String> ids = shortcutIds(p);
        boolean add = !ids.remove(id);
        if (add) ids.add(id);
        p.edit().putString("shortcuts", String.join(",", ids)).apply();
        return add;
    }
}
