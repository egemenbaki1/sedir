package app.sedir.home;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;

/**
 * Focus light: the focused app's own colour (its icon's dominant colour) glows softly in the room behind its tile,
 * on the themes whose background is a photo or a video (Heykel, Sinema, Sinaps, Kokpit, a Studio photo). Moving to
 * another app, the light there comes up as the old one goes down; elsewhere (dock, clock) the room goes dark again.
 *
 * <p>Cost: two pools, each a 64 px picture of the light painted once per change and stretched (bilinear), so the
 * GPU only samples a small texture; the light moves by translation and fades by alpha ({@code hasOverlappingRendering}
 * false: no offscreen layer). A faded-out pool is INVISIBLE and costs nothing at rest.
 *
 * <p>Readable by construction: the light is never brighter than {@link #MAX_LUM}. Laid over a background in sRGB,
 * a pixel darker than the light gets brighter but stays below MAX_LUM (light text keeps ≥ 6.2:1 there), and a pixel
 * brighter than the light only gets darker (light text gains). {@code FocusLightTest} checks it.
 */
final class FocusLight {
    /** Light: at most this relative luminance (WCAG), at most this opacity at the centre. */
    static final float MAX_LUM = .12f, ALPHA = .34f;
    /** Below this saturation an icon has no colour of its own (white, grey, black): no light. */
    static final float MIN_SAT = .25f;
    static final int FADE_MS = 650, QUICK_MS = 120;
    /** Radius of a pool of light, in design px. */
    static final float RADIUS = 460f;

    private final View[] pool = new View[2];
    private final int size;
    private int front = -1;
    private String shown = "";
    /** Where the light goes next: a quick fade in progress reads the latest, never the one it started with. */
    private int pendTone;
    private float pendX, pendY;
    private boolean pending;

    /** Adds the two pools to {@code root} at {@code index} (above the wall, below the home's content). */
    FocusLight(Context c, FrameLayout root, int index) {
        size = Ui.px(2 * RADIUS);
        for (int i = 0; i < 2; i++) {
            View v = new View(c) {
                @Override public boolean hasOverlappingRendering() { return false; }
            };
            BitmapDrawable d = new BitmapDrawable(c.getResources(), Bitmap.createBitmap(SPOT, SPOT, Bitmap.Config.ARGB_8888));
            d.setFilterBitmap(true);   // stretched with bilinear filtering: smooth, and the GPU only samples a texture
            v.setBackground(d);
            v.setAlpha(0f);
            v.setVisibility(View.INVISIBLE);
            v.setFocusable(false);
            v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            root.addView(v, index + i, new FrameLayout.LayoutParams(size, size));
            pool[i] = v;
        }
    }

    /** Light in {@code iconColor} centred on (cx, cy) on the screen; an icon without colour turns the light off. */
    void show(int iconColor, float cx, float cy) {
        final int tone = tone(iconColor);
        if (tone == 0) { off(); return; }
        String key = tone + "@" + Math.round(cx) + "," + Math.round(cy);
        if (key.equals(shown)) return;
        shown = key;
        pendTone = tone;
        pendX = cx;
        pendY = cy;
        if (pending) return;   // the quick fade under way ends in the latest spot
        final int next = front == 0 ? 1 : 0;
        final View v = pool[next];
        v.animate().cancel();
        if (v.getAlpha() > .05f) {   // still fading out from the step before: down quickly, then up in the new spot
            pending = true;
            v.animate().alpha(0f).setDuration(QUICK_MS).setInterpolator(EASE)
                    .withEndAction(() -> { pending = false; cross(next); }).start();
        } else {
            cross(next);
        }
    }

    /** The room dark again (the pools fade out). */
    void off() {
        shown = "";
        front = -1;
        pending = false;   // cancelling drops a quick fade's end action
        for (View v : pool) fadeOut(v);
    }

    /** Off at once (theme change, Still screen). */
    void clear() {
        shown = "";
        front = -1;
        pending = false;
        for (View v : pool) { v.animate().cancel(); v.setAlpha(0f); v.setVisibility(View.INVISIBLE); }
    }

    /** Pool {@code n} up in the pending spot, the other down. */
    private void cross(int n) {
        View v = pool[n], other = pool[1 - n];
        front = n;
        int tone = pendTone;
        BitmapDrawable d = (BitmapDrawable) v.getBackground();
        spot(d.getBitmap(), tone);
        d.invalidateSelf();
        v.setTranslationX(pendX - size / 2f);
        v.setTranslationY(pendY - size / 2f);
        v.animate().cancel();
        v.setAlpha(0f);
        v.setVisibility(View.VISIBLE);
        v.animate().alpha(1f).setDuration(FADE_MS).setInterpolator(EASE).start();
        fadeOut(other);
    }

    /** Down to 0, then out of the drawing pass. */
    private static void fadeOut(View v) {
        v.animate().cancel();
        if (v.getAlpha() <= 0f) { v.setVisibility(View.INVISIBLE); return; }
        v.animate().alpha(0f).setDuration(FADE_MS).setInterpolator(EASE)
                .withEndAction(() -> v.setVisibility(View.INVISIBLE)).start();
    }

    /** Side of the small light picture that is stretched over a pool. */
    static final int SPOT = 64;

    /**
     * Paints the light into {@code b}: {@code tone} at the centre, half its opacity halfway out, nothing at the rim
     * and beyond (the corners stay empty), straight lines between, as a three-stop radial gradient would.
     */
    static void spot(Bitmap b, int tone) {
        int n = b.getWidth();
        int[] px = new int[n * n];
        float c = (n - 1) / 2f, a = Color.alpha(tone);
        int rgb = tone & 0xFFFFFF;
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++) {
                float r = (float) Math.hypot(x - c, y - c) / (n / 2f);
                px[y * n + x] = Math.round(a * falloff(r)) << 24 | rgb;
            }
        b.setPixels(px, 0, n, 0, 0, n, n);
    }

    /** Opacity of the light at {@code r} (0 centre, 1 rim) as a share of the centre's. */
    static float falloff(float r) {
        return r >= 1f ? 0f : 1f - r;   // 1 → .5 at the middle → 0 at the rim
    }

    private static final AccelerateDecelerateInterpolator EASE = new AccelerateDecelerateInterpolator();

    // ------------------------------------------------------------------ pure colour arithmetic (unit-tested)

    /**
     * The light for an icon colour: same hue and saturation, as bright as it can be without passing
     * {@link #MAX_LUM}, opacity {@link #ALPHA}. 0 when the icon has no colour of its own.
     */
    static int tone(int argb) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (max == 0 || (max - min) / (float) max < MIN_SAT) return 0;
        // scale the colour (keeps hue and saturation) to the brightest that stays at or under MAX_LUM
        float k = 255f / max;
        int rr = 0, gg = 0, bb = 0;
        for (int i = 0; i < 60; i++, k *= .97f) {
            rr = Math.min(255, Math.round(r * k));
            gg = Math.min(255, Math.round(g * k));
            bb = Math.min(255, Math.round(b * k));
            if (lum(0xFF000000 | rr << 16 | gg << 8 | bb) <= MAX_LUM) break;
        }
        return Math.round(ALPHA * 255) << 24 | rr << 16 | gg << 8 | bb;
    }

    /** Only where the home's text is light (a Studio theme with dark text gets no light: it would darken behind it). */
    static boolean suits(int textColor) { return lum(textColor) >= .5f; }

    /** WCAG relative luminance of an opaque colour. */
    static float lum(int argb) {
        return .2126f * lin((argb >> 16) & 255) + .7152f * lin((argb >> 8) & 255) + .0722f * lin(argb & 255);
    }

    private static float lin(int c) {
        float s = c / 255f;
        return s <= .03928f ? s / 12.92f : (float) Math.pow((s + .055f) / 1.055f, 2.4f);
    }

    /** {@code top} (with its alpha) over the opaque {@code under}, mixed in sRGB as the screen does. */
    static int over(int top, int under) {
        float a = ((top >>> 24) & 255) / 255f;
        int r = Math.round(((top >> 16) & 255) * a + ((under >> 16) & 255) * (1 - a));
        int g = Math.round(((top >> 8) & 255) * a + ((under >> 8) & 255) * (1 - a));
        int b = Math.round((top & 255) * a + (under & 255) * (1 - a));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static float contrast(int a, int b) {
        float la = lum(a), lb = lum(b);
        return (Math.max(la, lb) + .05f) / (Math.min(la, lb) + .05f);
    }
}
