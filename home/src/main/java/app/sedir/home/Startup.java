package app.sedir.home;

/**
 * "Open at start-up": when the TV starts, go straight to an app (Netflix, Zapla…) or an input (the set-top box),
 * as Projectivy's auto-start does. Pref "boot_open": "", "app:&lt;package&gt;" or "input:&lt;input id&gt;". It runs once per
 * start of the device (Android's boot count), from the home screen's first appearance, so Home never loops back into it.
 */
final class Startup {
    private Startup() { }

    static final String PREF = "boot_open", DONE = "boot_open_done";

    static boolean isApp(String v) { return v != null && v.startsWith("app:") && v.length() > 4; }
    static boolean isInput(String v) { return v != null && v.startsWith("input:") && v.length() > 6; }
    static String target(String v) { return isApp(v) ? v.substring(4) : isInput(v) ? v.substring(6) : null; }

    /** Whether this start of the device still owes the start-up open: a target is set and this boot was not served. */
    static boolean due(String value, int bootCount, int doneBoot) {
        return target(value) != null && bootCount > 0 && bootCount != doneBoot;
    }
}
