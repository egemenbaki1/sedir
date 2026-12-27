package app.sedir.home;

import android.content.Context;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.view.View;

/**
 * Colour filters for Sedir's own screens (Erişilebilirlik › Renk filtresi): grey, high contrast, inverted, and
 * colour-blind help that moves the colours a person cannot tell apart into ones they can (daltonisation, with the
 * Machado 2009 simulation matrices). Android TV has no system colour correction on many devices (the Mi Box has
 * none), and Sedir's themes lean on colour. It is drawn as one hardware layer over each window, so it covers every
 * theme, photo and dialog of Sedir, but not other apps, and not a video drawn on its own surface.
 */
final class ColorAid {
    private ColorAid() { }

    static final String PREF = "a11y_filter";
    static final int OFF = 0, GREY = 1, CONTRAST = 2, INVERT = 3, DEUTAN = 4, PROTAN = 5, TRITAN = 6;
    /** Bumped on every change: each window checks it before drawing and puts the new filter on. */
    static volatile int gen;

    static String[] names() {
        return new String[]{L.t("Kapalı", "Off"), L.t("Gri tonlama", "Greyscale"), L.t("Yüksek karşıtlık", "High contrast"),
                L.t("Ters renk", "Inverted colours"), L.t("Kırmızı-yeşil (döteranopi)", "Red-green (deuteranopia)"),
                L.t("Kırmızı-yeşil (protanopi)", "Red-green (protanopia)"), L.t("Mavi-sarı (tritanopi)", "Blue-yellow (tritanopia)")};
    }

    /** Held strongly: SharedPreferences keeps listeners weakly. Any writer of the pref (Settings, the phone, a backup
     *  restore, a test) bumps gen, so every window redraws with the new filter. */
    private static android.content.SharedPreferences.OnSharedPreferenceChangeListener listener;

    static int mode(Context c) {
        android.content.SharedPreferences sp = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        if (listener == null) {
            listener = (p, k) -> { if (PREF.equals(k)) { gen++; redraw(); } };
            sp.registerOnSharedPreferenceChangeListener(listener);
        }
        int m = sp.getInt(PREF, OFF);
        return m < OFF || m > TRITAN ? OFF : m;
    }

    static void set(Context c, int m) {
        mode(c);   // the listener is in place, so the write below bumps gen
        c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putInt(PREF, Math.max(OFF, Math.min(TRITAN, m))).apply();
    }

    // Machado, Oliveira & Fernandes (2009), severity 1.0. They are defined for linear RGB; a ColorMatrix works on
    // gamma-encoded values, so here they are an approximation. The tritan help is weaker than the red-green ones.
    private static final float[] SIM_DEUTAN = {0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.011820f, 0.042940f, 0.968881f};
    private static final float[] SIM_PROTAN = {0.152286f, 1.052583f, -0.204868f, 0.114503f, 0.786281f, 0.099216f, -0.003882f, -0.048116f, 1.051998f};
    private static final float[] SIM_TRITAN = {1.255528f, -0.076749f, -0.178779f, -0.078411f, 0.930809f, 0.147602f, 0.004733f, 0.691367f, 0.303900f};
    /** Where the lost difference goes: red's error into green and blue, so it shows as lightness and blue. */
    private static final float[] SHIFT = {0, 0, 0, 0.7f, 1, 0, 0.7f, 0, 1};

    /** The 4×5 colour matrix (Android's ColorMatrix layout) for a mode, or null for Off. */
    static float[] matrix(int m) {
        switch (m) {
            case GREY: {
                float r = 0.2126f, g = 0.7152f, b = 0.0722f;
                return new float[]{r, g, b, 0, 0, r, g, b, 0, 0, r, g, b, 0, 0, 0, 0, 0, 1, 0};
            }
            case CONTRAST: {   // contrast ×1.6 about middle grey, a little more colour
                float c = 1.6f, o = 128f * (1 - c);
                float[] s = saturation(1.2f);
                float[] k = {c, 0, 0, 0, o, 0, c, 0, 0, o, 0, 0, c, 0, o, 0, 0, 0, 1, 0};
                return concat(k, s);
            }
            case INVERT: return new float[]{-1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0};
            case DEUTAN: return daltonise(SIM_DEUTAN);
            case PROTAN: return daltonise(SIM_PROTAN);
            case TRITAN: return daltonise(SIM_TRITAN);
            default: return null;
        }
    }

    /** M = I + SHIFT·(I − SIM): the colour plus the part of it this eye loses, moved to channels it sees. */
    static float[] daltonise(float[] sim) {
        float[] err = new float[9];
        for (int i = 0; i < 9; i++) err[i] = (i % 4 == 0 ? 1 : 0) - sim[i];
        float[] m3 = new float[9];
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 3; c++) {
                float v = r == c ? 1 : 0;
                for (int k = 0; k < 3; k++) v += SHIFT[r * 3 + k] * err[k * 3 + c];
                m3[r * 3 + c] = v;
            }
        return new float[]{m3[0], m3[1], m3[2], 0, 0, m3[3], m3[4], m3[5], 0, 0, m3[6], m3[7], m3[8], 0, 0, 0, 0, 0, 1, 0};
    }

    private static float[] saturation(float s) {
        float r = 0.2126f * (1 - s), g = 0.7152f * (1 - s), b = 0.0722f * (1 - s);
        return new float[]{r + s, g, b, 0, 0, r, g + s, b, 0, 0, r, g, b + s, 0, 0, 0, 0, 0, 1, 0};
    }

    /** a·b for 4×5 colour matrices (b first, then a). */
    static float[] concat(float[] a, float[] b) {
        float[] out = new float[20];
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 5; c++) {
                float v = c == 4 ? a[r * 5 + 4] : 0;
                for (int k = 0; k < 4; k++) v += a[r * 5 + k] * b[k * 5 + c];
                out[r * 5 + c] = v;
            }
        }
        return out;
    }

    /** Applies a colour to a pixel the way the filter does (for tests): rgb 0–255 in, clamped out. */
    static int[] apply(float[] m, int r, int g, int b) {
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            float v = m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 4];
            out[i] = Math.max(0, Math.min(255, Math.round(v)));
        }
        return out;
    }

    /** Windows that carry the filter, so a change redraws them at once even when nothing on them moves. */
    private static final java.util.List<java.lang.ref.WeakReference<View>> WATCHED = new java.util.ArrayList<>();

    static void watch(View decor) {
        synchronized (WATCHED) {
            for (java.util.Iterator<java.lang.ref.WeakReference<View>> it = WATCHED.iterator(); it.hasNext(); ) if (it.next().get() == null) it.remove();
            WATCHED.add(new java.lang.ref.WeakReference<>(decor));
        }
    }

    private static void redraw() {
        synchronized (WATCHED) {
            for (java.lang.ref.WeakReference<View> r : WATCHED) { View v = r.get(); if (v != null) v.postInvalidate(); }
        }
    }

    /** For a window Access.hook does not cover (screensaver, alarm and reminder screens, the asleep card):
     *  the filter now, and again whenever the setting changes while it is up. */
    static void cover(View root) {
        final Context c = root.getContext();
        final int[] drawn = {gen - 1};
        watch(root);
        root.getViewTreeObserver().addOnPreDrawListener(() -> {
            if (drawn[0] != gen) { drawn[0] = gen; put(root, mode(c)); }
            return true;
        });
    }

    /** Puts the current filter on a window's root view (or takes it off). */
    static void put(View decor, int mode) {
        float[] m = matrix(mode);
        if (m == null) { if (decor.getLayerType() != View.LAYER_TYPE_NONE) decor.setLayerType(View.LAYER_TYPE_NONE, null); return; }
        Paint p = new Paint();
        p.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(m)));
        decor.setLayerType(View.LAYER_TYPE_HARDWARE, p);
    }
}
