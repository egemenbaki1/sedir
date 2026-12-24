package app.sedir.home;

import android.graphics.Bitmap;

/**
 * Very bright photos (snow, beach, a white wall) wash out the white clock and labels. Before a photo background goes
 * on screen its brightness is measured (the photo itself, before the vignette) and a bright one gets an even dark veil. Dark and mid
 * photos are left exactly as they are. Settings › Look › "Soften bright photos" turns it off.
 */
final class Soften {
    private Soften() {}

    static final String PREF = "soft_bright";
    /** Mean brightness above which a veil starts (sRGB luma, 0..1). */
    static final float START = .55f;
    /** The strongest veil, so a white photo still reads as a photo. */
    static final float MAX = .45f;

    /** How dark a veil (0..MAX alpha) a photo of this mean brightness gets. */
    static float veil(float luma) {
        if (luma <= START) return 0f;
        return Math.min(MAX, (luma - START) * 1.2f);
    }

    /** Mean luma of the visible part (the bitmap is {@code pad} larger on every side), sampled on a 64×36 grid. */
    static float meanLuma(Bitmap b, int pad, int w, int h) {
        final int cols = 64, rows = 36;
        double sum = 0;
        for (int j = 0; j < rows; j++) {
            int y = Math.min(b.getHeight() - 1, pad + (int) ((j + .5f) * h / rows));
            for (int i = 0; i < cols; i++) {
                int x = Math.min(b.getWidth() - 1, pad + (int) ((i + .5f) * w / cols));
                sum += luma(b.getPixel(x, y));
            }
        }
        return (float) (sum / (cols * rows));
    }

    static float luma(int argb) {
        return (.2126f * ((argb >> 16) & 0xFF) + .7152f * ((argb >> 8) & 0xFF) + .0722f * (argb & 0xFF)) / 255f;
    }
}
