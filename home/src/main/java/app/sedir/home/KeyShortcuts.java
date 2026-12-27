package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

/**
 * Remote keys that open an app from the home screen: the four colour keys and the digits 1–9 (TV remotes have
 * them; Projectivy users ask for it). Each key is free until the user gives it an app in Settings › Key shortcuts.
 */
final class KeyShortcuts {
    private KeyShortcuts() { }

    /** The keys in the order Settings lists them. */
    static final int[] KEYS = {KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_PROG_BLUE,
            KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5,
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_9};

    /** The preference that holds a key's app, or null for a key that cannot be given one. */
    static String pref(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_PROG_RED: return "key_red";
            case KeyEvent.KEYCODE_PROG_GREEN: return "key_green";
            case KeyEvent.KEYCODE_PROG_YELLOW: return "key_yellow";
            case KeyEvent.KEYCODE_PROG_BLUE: return "key_blue";
            default:
                if (code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_9) return "key_" + (code - KeyEvent.KEYCODE_0);
                return null;
        }
    }

    /** The key's name as the user sees it on the remote. */
    static String name(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_PROG_RED: return L.t("Kırmızı tuş", "Red key");
            case KeyEvent.KEYCODE_PROG_GREEN: return L.t("Yeşil tuş", "Green key");
            case KeyEvent.KEYCODE_PROG_YELLOW: return L.t("Sarı tuş", "Yellow key");
            case KeyEvent.KEYCODE_PROG_BLUE: return L.t("Mavi tuş", "Blue key");
            default: return L.t("Tuş ", "Key ") + (code - KeyEvent.KEYCODE_0);
        }
    }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    /** The package given to this key, or null. */
    static String app(Context c, int code) {
        String k = pref(code);
        if (k == null) return null;
        String v = sp(c).getString(k, "");
        return v == null || v.isEmpty() ? null : v;
    }

    static void set(Context c, int code, String pkg) {
        String k = pref(code);
        if (k != null) sp(c).edit().putString(k, pkg == null ? "" : pkg).apply();
    }

    /** How many keys have an app. */
    static int count(Context c) {
        int n = 0;
        for (int k : KEYS) if (app(c, k) != null) n++;
        return n;
    }
}
