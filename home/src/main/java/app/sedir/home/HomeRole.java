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
     * Choosing the home app cannot move the Home key, so only the helper can make Home open Sedir: on Google TV
     * (its launcher takes Home whatever the setting says), and on Android TV builds whose stock launcher outranks
     * the choice (Android TV 16: Sedir holds the home role, yet the system still resolves Home to tvlauncher).
     */
    static boolean homeKeyLocked(Context c) {
        return locked(googleTv(c), roleHeld(c), isDefault(c));
    }

    static boolean locked(boolean googleTv, boolean roleHeld, boolean resolvesToSedir) {
        return googleTv || (roleHeld && !resolvesToSedir);
    }

    /** Google TV's launcher is on the device (a held Home opens its dashboard). */
    static boolean googleTv(Context c) {
        try {
            c.getPackageManager().getPackageInfo(GOOGLE_TV_HOME, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Sedir already holds the system's home role (the choice was made), API 29+. */
    static boolean roleHeld(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 29) return false;
        try {
            android.app.role.RoleManager rm = c.getSystemService(android.app.role.RoleManager.class);
            return rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME);
        } catch (Exception e) {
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

    /**
     * Prominent disclosure before the accessibility settings (Google Play policy, and plain honesty): what the
     * helper does, and only that.
     */
    static void disclose(android.app.Activity a) {
        Access.dialog(new android.app.AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Home tuşu yardımcısı", "Home key helper"))
                .setMessage(L.t("Yardımcı, Android'in erişilebilirlik özelliğini kullanarak iki iş yapar:\n\n"
                                + "• Bazı TV'ler (Google TV) Home tuşunu her zaman kendi ana ekranına gönderir. Yardımcı yalnızca Home tuşunu tanır ve Sedir'i açar.\n"
                                + "• Siz Ekranı kapat'ı seçtiğinizde ya da uyku zamanlayıcı dolduğunda TV'yi uyutur.\n\n"
                                + "Diğer bütün tuşlar olduğu gibi geçer. Ekranı okumaz, hiçbir şey saklamaz ve göndermez.\n\n"
                                + "Açılacak ekranda Hizmetler altındaki \"Sedir Home tuşu\"nu seçip Etkinleştir'e basın. Android, bu tür hizmetlerin yapabileceği her şeyi sayan genel bir uyarı gösterir; Sedir'in yardımcısı bunlardan yalnızca bu ikisini kullanır. Kapatmak için aynı yere dönmeniz yeter.",
                        "The helper uses Android's accessibility feature for two things:\n\n"
                                + "• Some TVs (Google TV) always send Home to their own home screen. The helper recognises only the Home key and opens Sedir.\n"
                                + "• When you choose Screen off, or the sleep timer runs out, it puts the TV to sleep.\n\n"
                                + "Every other key goes through unchanged. It does not read the screen, store anything or send anything.\n\n"
                                + "On the next screen, choose \"Sedir Home key\" under Services and press Enable. Android then shows a general warning listing everything such services could do; Sedir's helper uses only these two. To turn it off, come back to the same place."))
                .setPositiveButton(L.t("Ayarları aç", "Open settings"), (d, w) -> openAccessibilitySettings(a))
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show());
    }

    /**
     * Ways to make Home open Sedir. The helper first: it works on every TV from Android 9, Google TV included;
     * choosing the home app only where the system honours it.
     */
    static void fix(android.app.Activity a) {
        java.util.List<String> items = new java.util.ArrayList<>();
        java.util.List<Runnable> acts = new java.util.ArrayList<>();
        items.add(helperOn(a) ? L.t("Home tuşu yardımcısı (açık)", "Home key helper (on)") : L.t("Home tuşu yardımcısını aç", "Turn on the Home key helper"));
        acts.add(() -> disclose(a));
        if (!homeKeyLocked(a)) {   // where the setting cannot move the Home key, it is not offered
            items.add(L.t("Ana ekran uygulamasını seç", "Choose the home app"));
            acts.add(() -> { if (!openHomeSettings(a)) disclose(a); });
        }
        if (acts.size() == 1) { acts.get(0).run(); return; }   // one way: no menu in front of it
        Access.dialog(new android.app.AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Home tuşu", "Home key"))
                .setItems(items.toArray(new String[0]), (d, which) -> acts.get(which).run())
                .show());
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
