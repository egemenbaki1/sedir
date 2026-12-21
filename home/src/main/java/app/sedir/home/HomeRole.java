package app.sedir.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.util.List;

/**
 * Who answers the Home key. On many Android TV boxes the user picks Sedir as the home app once; on Google TV
 * (and some Android TV 9+ builds) the system keeps the stock home and never asks. There the optional
 * {@link HomeKey} helper opens Sedir when Home is pressed. This class tells the three states apart and opens
 * the right system screen, and always offers the way back to the stock home.
 */
final class HomeRole {
    private HomeRole() { }

    enum State { DEFAULT, HELPER, HELPER_STUCK, NONE }

    /** Sedir is the home app the system itself opens on Home. */
    static boolean isDefault(Context c) {
        ResolveInfo ri = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return ri != null && ri.activityInfo != null && c.getPackageName().equals(ri.activityInfo.packageName);
    }

    /**
     * Google TV's launcher is on the device: the Home key goes to it whatever the home app setting says,
     * so only the helper can make Home open Sedir.
     */
    static boolean homeKeyLocked(Context c) {
        try {
            c.getPackageManager().getPackageInfo(GOOGLE_TV_HOME, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static final String GOOGLE_TV_HOME = "com.google.android.apps.tv.launcherx";

    /** The helper is switched on in the system's accessibility settings. */
    static boolean helperOn(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        ComponentName me = new ComponentName(c, HomeKey.class);
        for (String s : on.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(s.trim());
            if (me.equals(cn)) return true;
        }
        return false;
    }

    static State state(Context c) {
        if (helperOn(c)) return HomeKey.running() ? State.HELPER : State.HELPER_STUCK;
        if (isDefault(c) && !homeKeyLocked(c)) return State.DEFAULT;
        return State.NONE;
    }

    /** One line for the settings row. */
    static String label(Context c) {
        switch (state(c)) {
            case DEFAULT: return L.t("Sedir ana ekran ✓", "Sedir is the home app ✓");
            case HELPER: return L.t("Yardımcı açık ✓", "Helper on ✓");
            case HELPER_STUCK: return L.t("Yardımcı takıldı: kapatıp açın", "Helper stuck: turn it off and on");
            default: return L.t("Home Sedir'i açmıyor", "Home does not open Sedir");
        }
    }

    /** The system's "home app" choice, where the device has one. */
    static boolean openHomeSettings(Context c) {
        return open(c, new Intent(Settings.ACTION_HOME_SETTINGS))
                || open(c, new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
    }

    static boolean openAccessibilitySettings(Context c) {
        return open(c, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) || open(c, new Intent(Settings.ACTION_SETTINGS));
    }

    /** The other home app (the TV's own), so Sedir is never the only way home. */
    static ComponentName stockHome(Context c) {
        PackageManager pm = c.getPackageManager();
        List<ResolveInfo> all = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        for (ResolveInfo ri : all) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName())) continue;
            // the settings app's FallbackHome only shows while the device boots
            if (pkg.equals("com.android.settings") || pkg.equals("com.android.tv.settings")) continue;
            return new ComponentName(pkg, ri.activityInfo.name);
        }
        return null;
    }

    static boolean openStockHome(Context c) {
        ComponentName cn = stockHome(c);
        return cn != null && open(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(cn));
    }

    private static boolean open(Context c, Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(c.getPackageManager()) == null) return false;
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
