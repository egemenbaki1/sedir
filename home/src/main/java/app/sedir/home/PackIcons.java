package app.sedir.home;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorMatrixColorFilter;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Resolves Format 2 custom icon packs ({@code icons.apps}, {@code icons.dock}) and coherent
 * fallback tinting for unmapped third-party apps so every tile keeps the pack's visual language.
 */
final class PackIcons {
    private PackIcons() { }

    private static final Map<String, Bitmap> CACHE = new HashMap<>();
    private static String cachedOwner = "";

    static synchronized void clearCache() {
        for (Bitmap b : CACHE.values()) if (b != null) b.recycle();
        CACHE.clear();
        cachedOwner = "";
    }

    static Bitmap appBitmap(Context c, ThemePack pack, String pkg) {
        if (c == null || pack == null || pack.icons == null || pkg == null) return null;
        String rel = pack.icons.apps.get(pkg);
        return rel == null ? null : loadBitmap(c, pack, rel);
    }

    static Bitmap dockBitmap(Context c, ThemePack pack, String key) {
        if (c == null || pack == null || pack.icons == null || key == null) return null;
        String rel = pack.icons.dock.get(key);
        return rel == null ? null : loadBitmap(c, pack, rel);
    }

    /** Populates an ImageView with the pack's custom app bitmap or falls back to the system icon (+ optional tint). */
    static void bindAppIcon(ImageView iv, Context c, ThemePack pack, String pkg) {
        if (AppIcons.has(c, pkg)) {   // the user's own pick wins over the theme's icon pack
            iv.clearColorFilter();
            iv.setImageDrawable(AppIcons.icon(c, pkg));
            return;
        }
        Bitmap custom = appBitmap(c, pack, pkg);
        if (custom != null) {
            iv.clearColorFilter();
            iv.setImageBitmap(custom);
            return;
        }
        PackageManager pm = c.getPackageManager();
        try {
            iv.setImageDrawable(pm.getApplicationIcon(pkg));
        } catch (Exception ignored) { }
        if (pack != null && pack.icons != null && pack.icons.fallbackTint) {
            iv.setColorFilter(fallbackFilter(pack.text, pack.accent));
        } else {
            iv.clearColorFilter();
        }
    }

    /** Returns an ImageView with the theme's custom dock icon if mapped, otherwise a vector {@link Heykel.Icon}. */
    static View dockIcon(Context c, ThemePack pack, String key, int fallbackKind, int fallbackColor) {
        Bitmap custom = dockBitmap(c, pack, key);
        if (custom != null) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageBitmap(custom);
            return iv;
        }
        return new Heykel.Icon(c, fallbackKind, fallbackColor);
    }

    static ColorMatrixColorFilter fallbackFilter(int inkColor, int accentColor) {
        return new ColorMatrixColorFilter(computeFallbackTintMatrix(0.32f, accentColor));
    }

    /** Pure-Java BT.709 desaturation + subtle accent-tint matrix (100% unit-testable). */
    static float[] computeFallbackTintMatrix(float saturation, int accentColor) {
        float s = Math.max(0f, Math.min(1f, saturation));
        float inv = 1f - s;
        float rW = 0.2126f * inv, gW = 0.7152f * inv, bW = 0.0722f * inv;
        float tr = 0.88f + 0.12f * (((accentColor >> 16) & 0xFF) / 255f);
        float tg = 0.88f + 0.12f * (((accentColor >> 8) & 0xFF) / 255f);
        float tb = 0.88f + 0.12f * ((accentColor & 0xFF) / 255f);
        return new float[]{
                (rW + s) * tr, gW * tr, bW * tr, 0f, 0f,
                rW * tg, (gW + s) * tg, bW * tg, 0f, 0f,
                rW * tb, gW * tb, (bW + s) * tb, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
        };
    }

    private static synchronized Bitmap loadBitmap(Context c, ThemePack pack, String rel) {
        String owner = pack.id + "|" + pack.root;
        if (!owner.equals(cachedOwner)) {
            clearCache();
            cachedOwner = owner;
        }
        if (CACHE.containsKey(rel)) return CACHE.get(rel);
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp;
            try (InputStream in = ThemePacks.open(c, pack, rel)) {
                bmp = BitmapFactory.decodeStream(in, null, o);
            }
            if (bmp != null) CACHE.put(rel, bmp);
            return bmp;
        } catch (Exception e) {
            Log.w("SedirHome", "icon load " + rel, e);
            CACHE.put(rel, null);
            return null;
        }
    }
}
