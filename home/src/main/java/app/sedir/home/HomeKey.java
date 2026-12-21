package app.sedir.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Home key helper (optional, the user turns it on in the TV's accessibility settings).
 *
 * It sees key presses only to answer one: Home. When Sedir is not the system's home app (Google TV keeps its
 * own), Home opens Sedir instead. Every other key passes through untouched and at once, so volume, the
 * Netflix/YouTube keys, Assistant and Cast behave exactly as before. It reads no screen content, keeps nothing
 * and sends nothing. When Sedir is the system's home app it does nothing at all.
 */
public final class HomeKey extends AccessibilityService {
    private static volatile HomeKey live;
    private static volatile long defaultCheckedAt;
    private static volatile boolean defaultCached;

    /** The system has bound the helper in this process. */
    static boolean running() { return live != null; }

    @Override
    protected void onServiceConnected() {
        live = this;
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
        if (e.getKeyCode() != KeyEvent.KEYCODE_HOME) return false;   // everything else: untouched
        if (sedirIsDefault()) return false;                         // the system opens Sedir itself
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

    /** Cached for a few seconds: the check runs on every Home press. */
    private boolean sedirIsDefault() {
        long now = SystemClock.elapsedRealtime();
        if (now - defaultCheckedAt > 5000) {
            defaultCached = HomeRole.isDefault(this);
            defaultCheckedAt = now;
        }
        return defaultCached;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }
}
