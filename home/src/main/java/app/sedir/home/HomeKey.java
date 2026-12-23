package app.sedir.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Home key helper (optional, the user turns it on in the TV's accessibility settings).
 *
 * It sees key presses only to answer one: Home. When Sedir is not the system's home app (Google TV keeps its
 * own), Home opens Sedir instead. Every other key passes through untouched and at once, so volume, the
 * Netflix/YouTube keys, Assistant and Cast behave exactly as before. It reads no screen content, keeps nothing
 * and sends nothing.
 *
 * It opens Sedir even when Sedir is the system's home app: Google TV sends Home to its own launcher whatever the
 * home app setting says (tested on the Google TV 16 image, Sedir as the HOME role holder). Where the setting does
 * work the helper is simply not needed, and opening Sedir is what the system would have done.
 */
public final class HomeKey extends AccessibilityService {
    private static volatile HomeKey live;

    /** The system has bound the helper in this process. */
    static boolean running() { return live != null; }

    /** Uptime of the last remote key the helper saw: how long the TV has gone untouched, with no ADB. */
    static volatile long lastKey = android.os.SystemClock.uptimeMillis();

    /** The helper can put the box to sleep: Android 9+ and the helper bound. */
    static boolean canSleep() { return live != null && android.os.Build.VERSION.SDK_INT >= 28; }

    /**
     * Puts the box to sleep (and the TV with it over HDMI-CEC), as the power key would, with no prompt and no
     * network debugging. Only when the user asks for it: screen off, the sleep timer, the child-lock bedtime.
     */
    static boolean sleep() {
        HomeKey k = live;
        if (k == null || android.os.Build.VERSION.SDK_INT < 28) return false;
        return k.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    @Override
    protected void onServiceConnected() {
        live = this;
        lastKey = android.os.SystemClock.uptimeMillis();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        live = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        live = null;
        super.onDestroy();
    }

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        lastKey = android.os.SystemClock.uptimeMillis();
        if (android.util.Log.isLoggable("SedirHomeKey", android.util.Log.DEBUG))
            android.util.Log.d("SedirHomeKey", "key " + e.getKeyCode() + " action " + e.getAction());
        if (e.getKeyCode() != KeyEvent.KEYCODE_HOME) return false;   // everything else: untouched
        if (CrashLoop.looping(this)) {   // Sedir keeps crashing: Home goes to the TV's own home screen, the way out
            if (e.getAction() == KeyEvent.ACTION_UP) android.util.Log.w("SedirHomeKey", "Sedir is crash-looping: Home passed to the system");
            return false;
        }
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()
                && e.getEventTime() - e.getDownTime() >= android.view.ViewConfiguration.getLongPressTimeout()) {
            longPress();   // a held Home keeps the TV's own meaning: Google TV's panel, Android TV's app list
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
            try {
                startActivity(new Intent(this, MainActivity.class)
                        .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            } catch (Exception ex) {
                return false;   // could not open Sedir: let the system's Home through rather than doing nothing
            }
        }
        return true;
    }

    /** What the TV does for a held Home key, which the helper would otherwise swallow. */
    private void longPress() {
        boolean done = false;
        if (HomeRole.googleTv(this)) done = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);   // Google TV: the dashboard
        if (!done) {   // Android TV starts ALL_APPS itself for a held Home
            try {
                startActivity(new Intent(Intent.ACTION_ALL_APPS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { }
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }
}
