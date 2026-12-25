package app.sedir.home;

import android.app.ActivityManager;
import android.content.Context;
import android.provider.Settings;
import android.util.Log;

/**
 * Motion and particle performance budget for Theme Engine v2.
 * Never gates on Build.VERSION.SDK_INT so legacy TVs (e.g. 2015 Philips TV) receive full effects
 * unless the device reports low RAM, disables system animations, the user toggles "Reduced effects",
 * or sustained frame drops latch reduced mode once for the session.
 */
final class MotionBudget {
    enum Mode { FULL, REDUCED, OFF }

    static final String PREF_REDUCED = "reduced_effects";
    /** Accessibility: no motion at all (light sensitivity, dizziness), without the system's developer settings. */
    static final String PREF_STILL = "a11y_still";
    static final int MAX_REDUCED_PARTICLES = 16;

    private static final long SETTLE_GRACE_NS = 1_500_000_000L;
    private static final long SLOW_FRAME_NS = 24_000_000L;
    private static final long FAST_FRAME_NS = 20_000_000L;
    private static final long MAX_DT_SAMPLE_NS = 250_000_000L;
    private static final long SUSTAINED_WINDOW_NS = 2_000_000_000L;

    private boolean sessionLatched;
    private final JankWatcher watcher = new JankWatcher();

    void resetResumeWindow(long nowNs) {
        watcher.resetResumeWindow(nowNs);
    }

    Mode currentMode(Context c) {
        boolean lowRam = false;
        ActivityManager am = c.getSystemService(ActivityManager.class);
        if (am != null) lowRam = am.isLowRamDevice();
        boolean scaleZero = Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        android.content.SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        if (p.getBoolean(PREF_STILL, false)) return Mode.OFF;
        return computeMode(lowRam, scaleZero, p.getBoolean(PREF_REDUCED, false), sessionLatched);
    }

    /** Returns true only on the exact frame where reduced mode latches for this session. */
    boolean recordFrame(long nowNs, Mode current) {
        if (current != Mode.FULL || sessionLatched) return false;
        if (watcher.onFrame(nowNs)) {
            sessionLatched = true;
            Log.i("SedirHome", "MotionBudget: latched reduced effects for session after sustained slow frames");
            return true;
        }
        return false;
    }

    boolean isSessionLatched() { return sessionLatched; }

    static Mode computeMode(boolean lowRam, boolean animatorScaleZero, boolean userReduced, boolean sessionLatched) {
        if (animatorScaleZero) return Mode.OFF;
        if (lowRam || userReduced || sessionLatched) return Mode.REDUCED;
        return Mode.FULL;
    }

    static int effectiveParticleCount(int requested, Mode mode) {
        if (mode == Mode.OFF || requested <= 0) return 0;
        int clamped = Math.min(requested, ThemePack.MAX_PARTICLES);
        if (mode == Mode.REDUCED) return Math.min(MAX_REDUCED_PARTICLES, Math.max(1, clamped / 2));
        return clamped;
    }

    /** Pure-Java frame-time accumulator that triggers a one-way latch after >= 2s sustained slow frames. */
    static final class JankWatcher {
        private long resumeAtNs = -1L;
        private long lastFrameNs = -1L;
        private long slowAccumNs;

        void resetResumeWindow(long nowNs) {
            resumeAtNs = nowNs;
            lastFrameNs = nowNs;
            slowAccumNs = 0L;
        }

        boolean onFrame(long nowNs) {
            if (resumeAtNs < 0L) {
                resetResumeWindow(nowNs);
                return false;
            }
            long dt = nowNs - lastFrameNs;
            lastFrameNs = nowNs;
            if (nowNs - resumeAtNs < SETTLE_GRACE_NS) {
                slowAccumNs = 0L;
                return false;
            }
            if (dt <= 0L || dt > MAX_DT_SAMPLE_NS) {
                slowAccumNs = 0L;
                return false;
            }
            if (dt > SLOW_FRAME_NS) {
                slowAccumNs += dt;
                if (slowAccumNs >= SUSTAINED_WINDOW_NS) return true;
            } else if (dt <= FAST_FRAME_NS) {
                slowAccumNs = 0L;
            }
            return false;
        }
    }
}
