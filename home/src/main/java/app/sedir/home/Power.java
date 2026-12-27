package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The power menu's actions, and "remote access while off".
 *
 * When a TV box sleeps, many (the Mi Box among them) cut Wi-Fi within seconds, whatever an app holds: nothing on the
 * network can reach or wake it until the remote does. So "remote access while off" keeps the box from sleeping when
 * the TV goes off: it turns off the HDMI-CEC "turn this device off with the TV" setting. Switching the TV off with
 * the TV's own remote then darkens only the TV; the box stays awake and on the network (a computer, the phone
 * remote, casting). Turning the option off puts the CEC setting back as it was.
 */
final class Power {
    static final String PREF = "remote_awake";
    private static final String CEC_OFF = "hdmi_control_auto_device_off_enabled", SAVED = "remote_awake_cec_was";

    private Power() { }

    static boolean reachable(Context c) { return prefs(c).getBoolean(PREF, false); }

    /** Applies the option to the box's CEC setting (through the local shell, as the other system actions do). */
    static void apply(Context c) {
        SharedPreferences p = prefs(c);
        boolean on = p.getBoolean(PREF, false);
        if (on) {
            shell(c, "settings get global " + CEC_OFF, was -> {
                String v = was == null ? "" : was.trim();
                if (!p.contains(SAVED)) p.edit().putString(SAVED, "0".equals(v) ? "1" : v.isEmpty() || "null".equals(v) ? "1" : v).apply();
                shell(c, "settings put global " + CEC_OFF + " 0", null);
            });
        } else {   // back as it was; Android's default (on) when it was never saved
            String back = p.getString(SAVED, "1");
            p.edit().remove(SAVED).apply();
            shell(c, "settings put global " + CEC_OFF + " " + back, null);
        }
    }

    /** Screen off: the box sleeps and, over HDMI-CEC, the TV with it. */
    static void screenOff(Context c) {
        Context app = c.getApplicationContext();
        new Thread(() -> { try { sleepNow(app); } catch (Exception e) { android.util.Log.w("SedirHome", "screen off", e); } }, "power").start();
    }

    /** Can Sedir turn the screen off here: through the Home key helper, or the box's network debugging. */
    static boolean canSleep() { return HomeKey.canSleep() || !Boolean.FALSE.equals(AdbLocal.lastProbe()); }

    /**
     * Sleeps now. The Home key helper first (no prompt, no debugging); the local shell otherwise.
     * Off the main thread: the shell path blocks. Throws as {@link AdbLocal#shell} does when neither works.
     */
    static void sleepNow(Context c) throws Exception {
        if (HomeKey.sleep()) return;
        AdbLocal.shell(c.getApplicationContext(), "input keyevent KEYCODE_SLEEP", 5555);
    }

    static void restart(Context c) { shell(c, "svc power reboot", null); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    private static void shell(Context c, String cmd, java.util.function.Consumer<String> then) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            String out = null;
            try { out = AdbLocal.shell(app, cmd, 5555); } catch (Exception e) { android.util.Log.w("SedirHome", "power " + cmd, e); }
            if (then != null) then.accept(out);
        }, "power").start();
    }
}
