package app.sedir.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Debug measurement (scripts/kontrast.py): the text a view paints on its own canvas, with no TextView to find. The
 * view draws once into this canvas, which records each text call (string, box on the screen) and paints nothing.
 * Themes that draw their words themselves (Anadolu, Caz, Disko, Flyer, Kaset, Modüler) become measurable this way.
 */
final class TextProbe extends Canvas {
    /** {left, top, right, bottom} in screen pixels and the text. */
    static final class Hit {
        final int l, t, r, b; final String text;
        Hit(int l, int t, int r, int b, String text) { this.l = l; this.t = t; this.r = r; this.b = b; this.text = text; }
    }

    /** Share (0–1) of the box l,t,r,b that lies inside the cover cl,ct,cr,cb. */
    static float coveredShare(int l, int t, int r, int b, int cl, int ct, int cr, int cb) {
        long area = (long) Math.max(0, r - l) * Math.max(0, b - t);
        if (area == 0) return 0f;
        long w = Math.max(0, Math.min(r, cr) - Math.max(l, cl)), h = Math.max(0, Math.min(b, cb) - Math.max(t, ct));
        return (float) (w * h) / area;
    }

    /** True when more than half of the word lies under one of the covers (a window drawn above the scene). */
    static boolean covered(Hit h, List<android.graphics.Rect> covers) {
        for (android.graphics.Rect c : covers)
            if (coveredShare(h.l, h.t, h.r, h.b, c.left, c.top, c.right, c.bottom) > .5f) return true;
        return false;
    }

    private final int ox, oy;
    final List<Hit> hits = new ArrayList<>();

    private TextProbe(Bitmap b, int ox, int oy) { super(b); this.ox = ox; this.oy = oy; }

    /** The text {@code v} paints itself, placed on the screen. */
    static List<Hit> of(View v) {
        int w = v.getWidth(), h = v.getHeight();
        if (w <= 0 || h <= 0) return new ArrayList<>();
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        TextProbe p = new TextProbe(Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8), at[0], at[1]);
        try { v.draw(p); } catch (RuntimeException ignored) { }
        return p.hits;
    }

    /** A pure box for a line of {@code width} drawn at x with the paint's alignment; vertical from the glyphs. */
    static float[] box(float x, float y, float width, Paint.Align align, int glyphTop, int glyphBottom) {
        float left = align == Paint.Align.CENTER ? x - width / 2 : align == Paint.Align.RIGHT ? x - width : x;
        return new float[]{left, y + glyphTop, left + width, y + glyphBottom};
    }

    private void record(CharSequence s, int start, int end, float x, float y, Paint p) {
        if (s == null || end <= start || p == null || p.getAlpha() < 8) return;
        String text = s.subSequence(start, end).toString();
        if (text.trim().isEmpty()) return;
        // the line's box like a TextView's (ascent to descent), not the glyphs' tight box: the contrast estimate
        // needs a little of the background around the letters
        Paint.FontMetricsInt fm = p.getFontMetricsInt();
        float[] b = box(x, y, p.measureText(text), p.getTextAlign(), fm.ascent, fm.descent);
        @SuppressWarnings("deprecation") Matrix m = getMatrix();
        RectF r = new RectF(b[0], b[1], b[2], b[3]);
        m.mapRect(r);
        hits.add(new Hit(Math.round(r.left) + ox, Math.round(r.top) + oy, Math.round(r.right) + ox, Math.round(r.bottom) + oy, text));
    }

    @Override public void drawText(String s, float x, float y, Paint p) { record(s, 0, s == null ? 0 : s.length(), x, y, p); }
    @Override public void drawText(String s, int start, int end, float x, float y, Paint p) { record(s, start, end, x, y, p); }
    @Override public void drawText(CharSequence s, int start, int end, float x, float y, Paint p) { record(s, start, end, x, y, p); }
    @Override public void drawText(char[] s, int index, int count, float x, float y, Paint p) { record(new String(s), index, index + count, x, y, p); }
    @Override public void drawTextRun(CharSequence s, int start, int end, int cs, int ce, float x, float y, boolean rtl, Paint p) { record(s, start, end, x, y, p); }
    @Override public void drawTextRun(char[] s, int index, int count, int cs, int cc, float x, float y, boolean rtl, Paint p) { record(new String(s), index, index + count, x, y, p); }
}
