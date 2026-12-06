package app.sedir.home;

import android.content.Context;
import android.view.Choreographer;

import java.io.File;
import java.util.concurrent.ExecutorService;

/**
 * Coordinates Stage 1b animated decor layers and particles on a single Choreographer tick,
 * pausing automatically when the activity leaves foreground or while Asleep / DreamService screensaver run.
 */
final class EffectsHost implements Choreographer.FrameCallback {
    private static final long REDUCED_STEP_NS = 34_000_000L;   // ~29 fps cap in reduced-effects mode

    private final Context ctx;
    private final DecorLayerView decorView;
    private final ParticleView particleView;
    private final MotionBudget budget = new MotionBudget();
    private final Choreographer choreographer = Choreographer.getInstance();

    private MotionBudget.Mode mode = MotionBudget.Mode.FULL;
    private ThemePack currentPack;
    private boolean resumed;
    private boolean pausedByOverlay;
    private boolean scheduled;
    private long startNs = -1L;
    private long lastTickNs = -1L;
    private long lastStepNs = -1L;
    private float focusNormX = 0.5f;

    EffectsHost(Context ctx, DecorLayerView decorView, ParticleView particleView) {
        this.ctx = ctx;
        this.decorView = decorView;
        this.particleView = particleView;
        this.mode = budget.currentMode(ctx);
    }

    void bind(ThemePack pack, int w, int h, ExecutorService bg) {
        currentPack = pack;
        mode = budget.currentMode(ctx);
        decorView.bind(pack, w, h, bg);
        particleView.bind(pack, w, h, mode, bg);
        startNs = -1L;
        lastTickNs = -1L;
        lastStepNs = -1L;
        budget.resetResumeWindow(System.nanoTime());
        decorView.applyMotion(0f, focusNormX, mode);
        syncLoop();
    }

    void refreshMode() {
        mode = budget.currentMode(ctx);
        particleView.refreshMode(mode);
        if (mode == MotionBudget.Mode.OFF) decorView.applyMotion(0f, 0.5f, mode);
        syncLoop();
    }

    void setResumed(boolean r) {
        resumed = r;
        if (r) {
            mode = budget.currentMode(ctx);
            particleView.refreshMode(mode);
            budget.resetResumeWindow(System.nanoTime());
            lastTickNs = -1L;
            lastStepNs = -1L;
        }
        syncLoop();
    }

    void setOverlayPaused(boolean overlayActive) {
        if (pausedByOverlay == overlayActive) return;
        pausedByOverlay = overlayActive;
        if (!overlayActive && resumed) {
            budget.resetResumeWindow(System.nanoTime());
            lastTickNs = -1L;
            lastStepNs = -1L;
        }
        syncLoop();
    }

    void setFocusNormX(float normX) {
        focusNormX = normX < 0f ? 0f : Math.min(1f, normX);
    }

    void release() {
        stopLoop();
        decorView.release();
        decorView.invalidateBinding();
        particleView.release();
    }

    private boolean wantsTick() {
        if (!resumed || pausedByOverlay || mode == MotionBudget.Mode.OFF || currentPack == null) return false;
        return decorView.hasAnimatedLayers() || particleView.isActive();
    }

    private void syncLoop() {
        if (wantsTick()) {
            if (!scheduled) {
                scheduled = true;
                choreographer.postFrameCallback(this);
            }
        } else {
            stopLoop();
        }
    }

    private void stopLoop() {
        if (scheduled) {
            scheduled = false;
            choreographer.removeFrameCallback(this);
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        scheduled = false;
        if (!wantsTick()) return;
        if (startNs < 0L) startNs = frameTimeNanos;
        if (lastTickNs < 0L) lastTickNs = frameTimeNanos;
        if (lastStepNs < 0L) lastStepNs = frameTimeNanos;

        if (budget.recordFrame(frameTimeNanos, mode)) {
            mode = budget.currentMode(ctx);
            particleView.refreshMode(mode);
        }

        if (mode == MotionBudget.Mode.REDUCED && (frameTimeNanos - lastStepNs) < REDUCED_STEP_NS) {
            lastTickNs = frameTimeNanos;
            scheduled = true;
            choreographer.postFrameCallback(this);
            return;
        }

        float dt = Math.min(0.1f, Math.max(0f, (frameTimeNanos - lastStepNs) / 1_000_000_000f));
        float total = Math.max(0f, (frameTimeNanos - startNs) / 1_000_000_000f);
        lastTickNs = frameTimeNanos;
        lastStepNs = frameTimeNanos;

        decorView.applyMotion(total, focusNormX, mode);
        particleView.step(dt, total);

        scheduled = true;
        choreographer.postFrameCallback(this);
    }
}
