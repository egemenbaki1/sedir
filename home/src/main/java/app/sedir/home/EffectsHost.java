package app.sedir.home;

import android.content.Context;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;

import java.util.concurrent.ExecutorService;

/**
 * Coordinates Stage 1b/1c animated decor layers, particles, and optional micro-animations on a
 * single Choreographer tick, pausing on background, Asleep prompt, and DreamService screensaver.
 */
final class EffectsHost implements Choreographer.FrameCallback {
    private static final long REDUCED_STEP_NS = 34_000_000L;   // ~29 fps cap in reduced-effects mode
    private static final long WEATHER_STEP_NS = 30_000_000L;   // every 2nd vsync at 60 Hz: 30 fps (34 ms would be every 3rd: 20)
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private final Context ctx;
    private final DecorLayerView decorView;
    private final ParticleView particleView;
    private final MotionBudget budget = new MotionBudget();
    private final Choreographer choreographer = Choreographer.getInstance();

    private MotionBudget.Mode mode = MotionBudget.Mode.FULL;
    private ThemePack currentPack;
    private View clockTarget;
    private ViewGroup cardRowTarget, dockRowTarget;
    private boolean resumed;
    private boolean pausedByOverlay;
    private boolean scheduled;
    private long startNs = -1L;
    private long lastTickNs = -1L;
    private long lastStepNs = -1L;
    private float focusNormX = 0.5f;
    private ThemePack.Particles weather;
    private int boundW = 1920, boundH = 1080;
    private ExecutorService boundBg;

    EffectsHost(Context ctx, DecorLayerView decorView, ParticleView particleView) {
        this.ctx = ctx;
        this.decorView = decorView;
        this.particleView = particleView;
        this.mode = budget.currentMode(ctx);
    }

    void bind(ThemePack pack, int w, int h, ExecutorService bg) {
        currentPack = pack;
        mode = budget.currentMode(ctx);
        boundW = w; boundH = h; boundBg = bg;
        decorView.bind(pack, w, h, bg);
        particleView.bind(pack, particlesFor(pack), w, h, mode, bg);
        startNs = -1L;
        lastTickNs = -1L;
        lastStepNs = -1L;
        budget.resetResumeWindow(System.nanoTime());
        decorView.applyMotion(0f, focusNormX, mode);
        syncLoop();
    }

    /** Only the weather moves (no decor, photo drift or micro motion): ~30 fps is enough for rain and snow. */
    private boolean weatherOnly() {
        return weather != null && WeatherFx.fits(currentPack) && movingPhotos == null && !decorView.hasAnimatedLayers() && !hasMicro();
    }

    private ThemePack.Particles particlesFor(ThemePack pack) {
        if (pack == null) return null;
        return WeatherFx.fits(pack) ? weather : pack.particles;
    }

    /** The weather's particles ("Canlı hava"), or null for none; they show only on a theme without its own. */
    void setWeather(ThemePack.Particles w) {
        if (w == weather) return;
        weather = w;
        if (currentPack == null || boundBg == null || !WeatherFx.fits(currentPack)) return;
        mode = budget.currentMode(ctx);
        particleView.bind(currentPack, w, boundW, boundH, mode, boundBg);
        syncLoop();
    }

    void bindMicroTargets(View clockView, ViewGroup cardRow, ViewGroup dockRow) {
        clockTarget = clockView;
        cardRowTarget = cardRow;
        dockRowTarget = dockRow;
        resetMicroViews();
        syncLoop();
    }

    MotionBudget.Mode currentMode() { return mode; }

    void refreshMode() {
        mode = budget.currentMode(ctx);
        particleView.refreshMode(mode);
        if (mode != MotionBudget.Mode.FULL) resetMicroViews();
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
        resetMicroViews();
        decorView.release();
        decorView.invalidateBinding();
        particleView.release();
    }

    private boolean hasMicro() {
        if (mode != MotionBudget.Mode.FULL || currentPack == null || currentPack.micro == null) return false;
        ThemePack.Micro m = currentPack.micro;
        return !"none".equals(m.clock) || !"none".equals(m.card) || !"none".equals(m.dock);
    }

    private View[] movingPhotos;
    private float photoTime;

    void setPhotoMotion(boolean enabled, View first, View second) {
        if (enabled == (movingPhotos != null)) return;
        if (enabled) {
            movingPhotos = new View[] {first, second};
            photoTime = 0f;
        } else {
            for (View v : movingPhotos) {
                v.setScaleX(1f);
                v.setScaleY(1f);
                v.setPivotX(v.getWidth() * .5f);
                v.setPivotY(v.getHeight() * .5f);
            }
            movingPhotos = null;
        }
        syncLoop();
    }

    private void movePhoto(float dt) {
        if (movingPhotos == null) return;
        photoTime = (photoTime + dt) % 48f;
        float z = 1f + .044f * (1f - (float)Math.cos(photoTime * TWO_PI / 24f));
        for (View v : movingPhotos) {
            v.setPivotX(v.getWidth() * (.55f + .29f * (float)Math.sin(photoTime * TWO_PI / 48f)));
            v.setPivotY(v.getHeight() * .20f);
            v.setScaleX(z);
            v.setScaleY(z);
        }
    }

    private boolean wantsTick() {
        if (!resumed || pausedByOverlay || mode == MotionBudget.Mode.OFF || currentPack == null) return false;
        return movingPhotos != null || decorView.hasAnimatedLayers() || particleView.isActive() || hasMicro();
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

        long step = mode == MotionBudget.Mode.REDUCED ? REDUCED_STEP_NS : weatherOnly() ? WEATHER_STEP_NS : 0L;
        if (step > 0L && (frameTimeNanos - lastStepNs) < step) {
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
        movePhoto(dt);
        particleView.step(dt, total);
        applyMicro(total);

        scheduled = true;
        choreographer.postFrameCallback(this);
    }

    private void applyMicro(float total) {
        if (mode != MotionBudget.Mode.FULL || currentPack == null || currentPack.micro == null) return;
        ThemePack.Micro m = currentPack.micro;
        if (clockTarget != null && !"none".equals(m.clock)) {
            if ("tick-glow".equals(m.clock)) {
                float p = (float) Math.pow(0.5 + 0.5 * Math.sin(total * TWO_PI), 4.0);
                clockTarget.setAlpha(0.92f + 0.08f * p);
            } else {
                float p = 0.5f + 0.5f * (float) Math.sin(total * (TWO_PI / 6.0f));
                clockTarget.setAlpha(0.90f + 0.10f * p);
            }
        }
        if (cardRowTarget != null && !"none".equals(m.card)) {
            for (int i = 0; i < cardRowTarget.getChildCount(); i++) {
                View v = cardRowTarget.getChildAt(i);
                if (v == null) continue;
                if (v.isFocused()) {
                    float s = 0.96f + 0.04f * (0.5f + 0.5f * (float) Math.sin(total * 2.2f));
                    v.setAlpha(s);
                } else if (v.getAlpha() != 1f) {
                    v.setAlpha(1f);
                }
            }
        }
        if (dockRowTarget != null && !"none".equals(m.dock)) {
            int n = dockRowTarget.getChildCount();
            for (int i = 0; i < n; i++) {
                View v = dockRowTarget.getChildAt(i);
                if (v == null || !v.isFocusable()) continue;
                float p = 0.5f + 0.5f * (float) Math.sin(total * 1.8f - i * 0.45f);
                v.setAlpha(v.isFocused() ? 1f : (0.84f + 0.16f * p));
            }
        }
    }

    private void resetMicroViews() {
        if (clockTarget != null) clockTarget.setAlpha(1f);
        if (cardRowTarget != null) for (int i = 0; i < cardRowTarget.getChildCount(); i++) {
            View v = cardRowTarget.getChildAt(i);
            if (v != null) v.setAlpha(1f);
        }
        if (dockRowTarget != null) for (int i = 0; i < dockRowTarget.getChildCount(); i++) {
            View v = dockRowTarget.getChildAt(i);
            if (v != null) v.setAlpha(1f);
        }
    }
}
