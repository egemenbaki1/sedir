package app.sedir.home;

import android.app.Application;

/** Runs before any activity or the Home key helper: puts the crash recorder in place (CrashLoop). */
public final class SedirApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        CrashLoop.install(this);
        L.init(this);
    }
}
