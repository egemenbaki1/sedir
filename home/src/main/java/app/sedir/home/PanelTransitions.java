package app.sedir.home;

import android.animation.TimeInterpolator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

/**
 * Declarative menu & panel transition runner for Theme Engine v2 ({@code transitions}).
 * Honors {@link MotionBudget.Mode}: {@code OFF} snaps immediately; {@code REDUCED} falls back to a
 * short fade with zero stagger.
 */
final class PanelTransitions {
    private PanelTransitions() { }

    static final class Resolved {
        final String panel;
        final int durationMs;
        final int staggerMs;
        final String curve;

        Resolved(String panel, int durationMs, int staggerMs, String curve) {
            this.panel = panel;
            this.durationMs = durationMs;
            this.staggerMs = staggerMs;
            this.curve = curve;
        }
    }

    static Resolved resolve(ThemePack pack, MotionBudget.Mode mode) {
        ThemePack.Transitions t = pack == null ? null : pack.transitions;
        // a theme that does not ask for transitions (every format-1 theme) keeps today's instant panels
        if (t == null) return new Resolved("instant", 0, 0, "linear");
        String kind = t != null && t.panel != null ? t.panel : "fade";
        String curve = t != null && t.curve != null ? t.curve : "ease-out-cubic";
        int dur = t != null ? Math.max(0, Math.min(ThemePack.MAX_TRANSITION_MS, t.durationMs)) : 220;
        int stag = t != null ? Math.max(0, Math.min(ThemePack.MAX_STAGGER_MS, t.staggerMs)) : 0;

        if (mode == MotionBudget.Mode.OFF || "instant".equals(kind) || dur == 0) {
            return new Resolved("instant", 0, 0, "linear");
        }
        if (mode == MotionBudget.Mode.REDUCED) {
            return new Resolved("fade", Math.min(150, dur), 0, "linear");
        }
        return new Resolved(kind, dur, stag, curve);
    }

    /** Cells past this index start together, so a long grid is never invisible for seconds. */
    static final int MAX_STAGGER_STEPS = 8;
    /** No cell waits longer than this, whatever the theme's stagger (80 ms × 8 steps would be 640 ms). */
    static final int MAX_TOTAL_STAGGER_MS = 300;

    /** Start delay of the cell at {@code index}: even steps, frozen after {@link #MAX_STAGGER_STEPS}, never past 300 ms. */
    static long staggerDelay(int index, int staggerMs) {
        if (index <= 0 || staggerMs <= 0) return 0;
        return Math.min(MAX_TOTAL_STAGGER_MS, (long) Math.min(index, MAX_STAGGER_STEPS) * staggerMs);
    }

    static void enter(View panel, ThemePack pack, MotionBudget.Mode mode, ViewGroup staggerContainer) {
        if (panel == null) return;
        Resolved r = resolve(pack, mode);
        if (r.durationMs <= 0 || "instant".equals(r.panel)) {
            panel.setAlpha(1f);
            panel.setScaleX(1f);
            panel.setScaleY(1f);
            panel.setTranslationX(0f);
            panel.setTranslationY(0f);
            return;
        }
        TimeInterpolator interp = interpolator(r.curve);
        panel.setAlpha(0f);
        switch (r.panel) {
            case "scale":
                panel.setScaleX(0.94f);
                panel.setScaleY(0.94f);
                panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(r.durationMs).setInterpolator(interp).start();
                break;
            case "rise":
                panel.setTranslationY(Ui.px(26));
                panel.animate().alpha(1f).translationY(0f).setDuration(r.durationMs).setInterpolator(interp).start();
                break;
            case "slide":
                panel.setTranslationX(Ui.px(36));
                panel.animate().alpha(1f).translationX(0f).setDuration(r.durationMs).setInterpolator(interp).start();
                break;
            default:
                panel.animate().alpha(1f).setDuration(r.durationMs).setInterpolator(interp).start();
                break;
        }
        if (r.staggerMs > 0 && staggerContainer != null) {
            int n = staggerContainer.getChildCount();
            for (int i = 0; i < n; i++) {
                View child = staggerContainer.getChildAt(i);
                if (child == null) continue;
                child.setAlpha(0f);
                child.setTranslationY(Ui.px(12));
                child.animate().alpha(1f).translationY(0f)
                        .setStartDelay(staggerDelay(i, r.staggerMs))
                        .setDuration(Math.max(120, r.durationMs))
                        .setInterpolator(interp)
                        .start();
            }
        }
    }

    private static TimeInterpolator interpolator(String curve) {
        if ("linear".equals(curve)) return new LinearInterpolator();
        if ("overshoot-soft".equals(curve)) return new OvershootInterpolator(0.85f);
        return new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    }
}
