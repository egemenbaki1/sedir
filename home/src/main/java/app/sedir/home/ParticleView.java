package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.io.InputStream;
import java.util.Random;
import java.util.concurrent.ExecutorService;

/**
 * Ambient Theme Engine v2 particle field (`dust`, `ember`, `bokeh`, `petal`, `snow`).
 * Uses pre-allocated flat primitive arrays and pre-rendered soft glow/sprite bitmaps with zero
 * per-frame allocations and zero BlurMaskFilter overhead.
 */
final class ParticleView extends View {
    private static final int MAX = ThemePack.MAX_PARTICLES;

    private final float[] px = new float[MAX];
    private final float[] py = new float[MAX];
    private final float[] speed = new float[MAX];
    private final float[] phase = new float[MAX];
    private final float[] radius = new float[MAX];
    private final float[] baseAlpha = new float[MAX];
    private final float[] spin = new float[MAX];
    private final int[] colors = new int[MAX];
    private final PorterDuffColorFilter[] filters = new PorterDuffColorFilter[MAX];

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint streak = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dst = new RectF();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Bitmap softDot;

    private Bitmap sprite;
    private ThemePack.Particles spec;
    private MotionBudget.Mode mode = MotionBudget.Mode.FULL;
    private int activeCount;
    private float dirX, dirY, baseSpeedPx;
    private int viewW = 1920, viewH = 1080;
    private int generation;
    private String boundKey = "";

    ParticleView(Context c) {
        super(c);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        softDot = makeSoftDot(32);
        streak.setStyle(Paint.Style.STROKE);
        streak.setStrokeCap(Paint.Cap.ROUND);
    }

    /** Binds the theme's own particles, or {@code next} in their place (the weather), or nothing when it is null. */
    void bind(ThemePack pack, ThemePack.Particles next, int w, int h, MotionBudget.Mode mode, ExecutorService bg) {
        viewW = Math.max(1, w);
        viewH = Math.max(1, h);
        this.mode = mode;
        String key = pack == null || next == null ? "" : (pack.id + "|" + next.kind + "|" + next.count + "|" + next.speed
                + "|" + next.sizeMax + "|" + next.sprite + "|" + pack.root);
        if (key.equals(boundKey)) {
            refreshMode(mode);
            return;
        }
        boundKey = key;
        generation++;
        clearSprite();
        spec = next;
        if (spec == null || spec.count <= 0) {
            activeCount = 0;
            setVisibility(GONE);
            return;
        }
        initParticles(spec);
        refreshMode(mode);
        if (spec.sprite != null && pack != null) {
            final int gen = generation;
            final String path = spec.sprite;
            if (bg.isShutdown()) return;
            try {
                bg.execute(() -> {
                    Bitmap b = loadSprite(pack, path);
                    ui.post(() -> {
                        if (gen != generation || b == null) {
                            if (b != null) b.recycle();
                            return;
                        }
                        sprite = b;
                        invalidate();
                    });
                });
            } catch (java.util.concurrent.RejectedExecutionException ignored) { }
        }
    }

    void refreshMode(MotionBudget.Mode m) {
        mode = m;
        activeCount = spec == null ? 0 : MotionBudget.effectiveParticleCount(spec.count, m);
        setVisibility(activeCount > 0 ? VISIBLE : GONE);
        invalidate();
    }

    boolean isActive() {
        return activeCount > 0 && mode != MotionBudget.Mode.OFF;
    }

    void step(float dtSec, float totalSec) {
        if (activeCount <= 0 || spec == null || mode == MotionBudget.Mode.OFF) return;
        float driftAmp = spec.drift * (Ui.s > 0f ? Ui.s : 1f) * 32f;
        float w = getWidth() > 0 ? getWidth() : viewW;
        float h = getHeight() > 0 ? getHeight() : viewH;
        float speedMul = mode == MotionBudget.Mode.REDUCED ? 0.7f : 1f;
        for (int i = 0; i < activeCount; i++) {
            float sp = speed[i] * speedMul;
            float sway = (float) Math.sin(totalSec * (0.9f + (i % 5) * 0.18f) + phase[i]) * driftAmp;
            px[i] += (dirX * sp + (-dirY) * sway) * dtSec;
            py[i] += (dirY * sp + dirX * sway) * dtSec;
            if (px[i] < -40f) px[i] = w + 32f;
            else if (px[i] > w + 40f) px[i] = -32f;
            if (py[i] < -40f) py[i] = h + 32f;
            else if (py[i] > h + 40f) py[i] = -32f;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (activeCount <= 0 || spec == null || mode == MotionBudget.Mode.OFF) return;
        Bitmap bmp = sprite != null ? sprite : softDot;
        boolean tintSprite = sprite == null;
        boolean rain = "rain".equals(spec.kind);
        for (int i = 0; i < activeCount; i++) {
            float r = radius[i];
            int a = Math.round(baseAlpha[i] * 255f);
            paint.setAlpha(a);
            paint.setColorFilter(tintSprite ? filters[i] : null);
            if (rain) {   // a thin streak along the fall
                float sp = speed[i] * (mode == MotionBudget.Mode.REDUCED ? 0.7f : 1f);
                float len = Math.max(r * 9f, sp / 30f);   // at least one 30 fps step long: a streak, never strobing dashes
                streak.setColor(colors[i]);
                streak.setAlpha(a);
                streak.setStrokeWidth(Math.max(1f, r * .32f));
                canvas.drawLine(px[i], py[i], px[i] - dirX * len, py[i] - dirY * len, streak);
                continue;
            }
            dst.set(px[i] - r, py[i] - r, px[i] + r, py[i] + r);
            if ("petal".equals(spec.kind)) {
                canvas.save();
                canvas.rotate(spin[i], px[i], py[i]);
                canvas.drawBitmap(bmp, null, dst, paint);
                canvas.restore();
            } else {
                canvas.drawBitmap(bmp, null, dst, paint);
            }
        }
        paint.setColorFilter(null);
    }

    void release() {
        generation++;
        boundKey = "";
        activeCount = 0;
        clearSprite();
        setVisibility(GONE);
    }

    private void initParticles(ThemePack.Particles s) {
        double rad = Math.toRadians(s.angle);
        dirX = (float) Math.cos(rad);
        dirY = (float) Math.sin(rad);
        float scale = Ui.s > 0f ? Ui.s : 1f;
        baseSpeedPx = Math.max(8f, s.speed * 78f * scale);
        Random rng = new Random(0x5EDA1BL ^ s.kind.hashCode());
        int n = Math.min(s.count, MAX);
        float minR = Math.max(1f, s.sizeMin * scale);
        float maxR = Math.max(minR, s.sizeMax * scale);
        for (int i = 0; i < n; i++) {
            px[i] = rng.nextFloat() * viewW;
            py[i] = rng.nextFloat() * viewH;
            speed[i] = baseSpeedPx * (0.65f + 0.7f * rng.nextFloat());
            phase[i] = rng.nextFloat() * (float) (Math.PI * 2.0);
            radius[i] = minR + (maxR - minR) * rng.nextFloat();
            baseAlpha[i] = (0.28f + 0.56f * rng.nextFloat()) * ("rain".equals(s.kind) ? .5f : 1f);   // rain stays faint over text
            spin[i] = rng.nextFloat() * 360f;
            colors[i] = blendColor(s.color, s.color2, rng.nextFloat());
            filters[i] = new PorterDuffColorFilter(colors[i], PorterDuff.Mode.SRC_IN);
        }
    }

    private Bitmap loadSprite(ThemePack p, String rel) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream in = ThemePacks.open(getContext(), p, rel)) {
                return BitmapFactory.decodeStream(in, null, o);
            }
        } catch (Exception e) {
            Log.w("SedirHome", "particle sprite load: " + rel, e);
            return null;
        }
    }

    private void clearSprite() {
        if (sprite != null) {
            sprite.recycle();
            sprite = null;
        }
    }

    private static int blendColor(int c1, int c2, float t) {
        if (c1 == c2) return c1;
        int a = Math.round(Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t);
        int r = Math.round(Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t);
        int g = Math.round(Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t);
        int b = Math.round(Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t);
        return Color.argb(a, r, g, b);
    }

    private static Bitmap makeSoftDot(int size) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        float c = (size - 1) * 0.5f;
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = (x - c) / c, dy = (y - c) / c;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = d >= 1f ? 0f : (float) Math.pow(1f - d, 2.1);
                px[y * size + x] = Color.argb(Math.round(a * 255f), 255, 255, 255);
            }
        }
        bmp.setPixels(px, 0, size, 0, 0, size, size);
        return bmp;
    }
}
