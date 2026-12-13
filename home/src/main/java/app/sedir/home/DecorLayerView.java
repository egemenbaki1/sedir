package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * Renders up to 4 declarative {@link ThemePack.Decor} overlay layers above VideoWall and beneath UI widgets.
 * Animations manipulate GPU RenderNode properties only (translation, scale, rotation, alpha) with zero per-frame allocations.
 */
final class DecorLayerView extends FrameLayout {
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private static final class Entry {
        final ThemePack.Decor spec;
        final ImageView view;
        Bitmap bmp;
        float smoothedFocus = 0.5f;

        Entry(ThemePack.Decor spec, ImageView view) {
            this.spec = spec;
            this.view = view;
        }
    }

    private final List<Entry> entries = new ArrayList<>(ThemePack.MAX_DECOR);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int screenW = 1920, screenH = 1080;
    private int generation;
    private String boundKey = "";

    DecorLayerView(Context c) {
        super(c);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    void bind(ThemePack pack, int w, int h, ExecutorService bg) {
        screenW = Math.max(1, w);
        screenH = Math.max(1, h);
        String key = packKey(pack);
        if (key.equals(boundKey)) return;
        boundKey = key;
        release();
        if (pack == null || pack.decor.isEmpty()) return;

        final int gen = ++generation;
        int count = Math.min(pack.decor.size(), ThemePack.MAX_DECOR);
        for (int i = 0; i < count; i++) {
            final ThemePack.Decor d = pack.decor.get(i);
            final ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            iv.setAlpha(d.opacity);
            LayoutParams lp = zoneParams(pack.skeleton, d.zone);
            addView(iv, lp);
            final Entry entry = new Entry(d, iv);
            entries.add(entry);
            if (!bg.isShutdown()) {
                try {
                    bg.execute(() -> {
                        Bitmap decoded = loadDecorBitmap(pack, d, lp.width > 0 ? lp.width : screenW, lp.height > 0 ? lp.height : screenH);
                        ui.post(() -> {
                            if (gen != generation || decoded == null) {
                                if (decoded != null) decoded.recycle();
                                return;
                            }
                            entry.bmp = decoded;
                            iv.setImageBitmap(decoded);
                        });
                    });
                } catch (java.util.concurrent.RejectedExecutionException ignored) { }
            }
        }
    }

    boolean hasAnimatedLayers() {
        for (int i = 0; i < entries.size(); i++) {
            ThemePack.DecorMotion m = entries.get(i).spec.motion;
            if (m != null && !"none".equals(m.kind)) return true;
        }
        return false;
    }

    void applyMotion(float timeSec, float focusNormX, MotionBudget.Mode mode) {
        if (entries.isEmpty()) return;
        float ampFactor = mode == MotionBudget.Mode.REDUCED ? 0.55f : 1f;
        float speedFactor = mode == MotionBudget.Mode.REDUCED ? 0.65f : 1f;
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            ThemePack.Decor d = e.spec;
            ThemePack.DecorMotion m = d.motion;
            ImageView v = e.view;
            if (mode == MotionBudget.Mode.OFF || m == null || "none".equals(m.kind)) {
                v.setTranslationX(0f);
                v.setTranslationY(0f);
                v.setScaleX(1f);
                v.setScaleY(1f);
                v.setRotation(0f);
                v.setAlpha(d.opacity);
                continue;
            }
            float w = v.getWidth() > 0 ? v.getWidth() : screenW;
            float h = v.getHeight() > 0 ? v.getHeight() : screenH;
            float angle = (timeSec * m.speed * speedFactor + m.phase) * TWO_PI;
            float s = (float) Math.sin(angle);
            float c = (float) Math.cos(angle);
            float amp = m.amplitude * ampFactor;

            float tx = 0f, ty = 0f, sc = 1f, rot = 0f, al = d.opacity;
            switch (m.kind) {
                case "breathe":
                    sc = 1f + amp * 0.5f * (0.5f + 0.5f * s);
                    al = clamp01(d.opacity * (1f - amp * 0.45f * (0.5f - 0.5f * c)));
                    break;
                case "drift":
                    tx = s * amp * w;
                    ty = (float) Math.cos(angle * 0.7f) * amp * h * 0.45f;
                    break;
                case "rotate":
                    if (m.amplitude >= 359f) {
                        rot = ((timeSec * m.speed * speedFactor + m.phase) * 360f) % 360f;
                    } else {
                        rot = s * amp;
                    }
                    break;
                case "parallax":
                    e.smoothedFocus += (focusNormX - e.smoothedFocus) * (mode == MotionBudget.Mode.REDUCED ? 0.08f : 0.14f);
                    tx = (e.smoothedFocus - 0.5f) * -2f * amp * w;
                    break;
            }
            v.setTranslationX(tx);
            v.setTranslationY(ty);
            v.setScaleX(sc);
            v.setScaleY(sc);
            v.setRotation(rot);
            v.setAlpha(al);
        }
    }

    void release() {
        generation++;
        removeAllViews();
        for (int i = 0; i < entries.size(); i++) {
            Bitmap b = entries.get(i).bmp;
            if (b != null) b.recycle();
        }
        entries.clear();
    }

    void invalidateBinding() {
        boundKey = "";
    }

    private LayoutParams zoneParams(String skeleton, String zone) {
        if ("stage".equals(zone) || zone == null) {
            return new LayoutParams(screenW, screenH, Gravity.TOP | Gravity.START);
        }
        int[] r = Skeletons.zone(skeleton, zone);
        if (r == null) return new LayoutParams(screenW, screenH, Gravity.TOP | Gravity.START);
        float sx = screenW / 1920f, sy = screenH / 1080f;
        int w = r[2] > 0 ? Math.round(r[2] * sx) : screenW;
        int h = r[3] > 0 ? Math.round(r[3] * sy) : screenH;
        LayoutParams lp = new LayoutParams(w, h, Gravity.TOP | Gravity.START);
        lp.leftMargin = Math.round(r[0] * sx);
        lp.topMargin = Math.round(r[1] * sy);
        return lp;
    }

    private Bitmap loadDecorBitmap(ThemePack pack, ThemePack.Decor d, int targetW, int targetH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ThemePacks.open(getContext(), pack, d.file)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            // decor layers are soft light: half resolution is invisible on the TV and quarters the memory
            opts.inSampleSize = Math.max(2, sampleSize(bounds.outWidth, bounds.outHeight, targetW, targetH));
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp;
            try (InputStream in = ThemePacks.open(getContext(), pack, d.file)) {
                bmp = BitmapFactory.decodeStream(in, null, opts);
            }
            if (bmp == null) return null;
            if (("screen".equals(d.blend) || "add".equals(d.blend)) && !hasTransparentBorder(bmp)) {
                return convertBlackToAlpha(bmp);
            }
            return bmp;
        } catch (Throwable e) { // OutOfMemoryError on the bg thread must not kill the process
            Log.w("SedirHome", "decor load: " + d.file, e);
            return null;
        }
    }

    private static int sampleSize(int w, int h, int maxW, int maxH) {
        int s = 1;
        while ((w / (s * 2)) >= maxW && (h / (s * 2)) >= maxH) s *= 2;
        return s;
    }

    private static boolean hasTransparentBorder(Bitmap b) {
        if (!b.hasAlpha()) return false;
        int w = b.getWidth(), h = b.getHeight();
        return Color.alpha(b.getPixel(0, 0)) < 250
                || Color.alpha(b.getPixel(w - 1, 0)) < 250
                || Color.alpha(b.getPixel(0, h - 1)) < 250;
    }

    /** Keying helper so opaque screen/add overlays never draw black boxes above SurfaceView video. */
    private static Bitmap convertBlackToAlpha(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        src.recycle();
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            int lum = Math.max(r, Math.max(g, b));
            int a = (lum * Color.alpha(c)) / 255;
            if (lum == 0) {
                px[i] = 0;
            } else {
                int nr = Math.min(255, (r * 255) / lum);
                int ng = Math.min(255, (g * 255) / lum);
                int nb = Math.min(255, (b * 255) / lum);
                px[i] = Color.argb(a, nr, ng, nb);
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    private static String packKey(ThemePack p) {
        if (p == null) return "";
        StringBuilder sb = new StringBuilder(p.id).append('|').append(p.root);
        for (int i = 0; i < p.decor.size(); i++) sb.append('|').append(p.decor.get(i).file).append(':').append(p.decor.get(i).zone);
        return sb.toString();
    }

    private static float clamp01(float v) { return v < 0f ? 0f : Math.min(1f, v); }
}
