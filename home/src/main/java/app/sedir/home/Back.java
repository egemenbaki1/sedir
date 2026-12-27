package app.sedir.home;

import android.app.Activity;
import android.os.Build;
import android.window.OnBackInvokedDispatcher;

/**
 * The Back key on Android 13 and later. With predictive back on (the default for apps that target API 36 on
 * Android 16), the system no longer calls onBackPressed(); it calls the registered OnBackInvokedCallback. Sedir's
 * panels decide in onBackPressed() what Back closes, so one callback per activity sends Back there. Views that read
 * KEYCODE_BACK themselves still get the key first.
 */
final class Back {
    private Back() { }

    @SuppressWarnings("deprecation")
    static void claim(Activity a) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;   // older versions call onBackPressed()
        a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, a::onBackPressed);
    }
}
