package app.sedir.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.View;

/**
 * Edge mark: when an arrow finds nothing more that way, a short bar shows on that side of the focused item, so the
 * press is seen to have been heard and where the items end. The visual twin of the spoken "nothing more to the left"
 * and the audio cue's double knock, for someone who does not hear them (or has the sound off). The bar only fades
 * in and out, it never moves; with Still screen (or animations off) it simply shows and then goes.
 */
final class EdgeMark extends View {
    static final String PREF = "edge_mark";

    /** Bar thickness, gap from the item and how much of the item's side it covers (design px, 1920 wide). */
    static final float THICK = 8, GAP = 14, FRACTION = .5f;
    static final int SHOW_MS = 110, HOLD_MS = 600, FADE_MS = 350, STILL_MS = 1000;
    static final int FILL = 0xFFF6F1E6, EDGE = 0xFF0B0B0E;
    /** The dark rim around the cream bar (design px): wide enough to be seen on a light theme. */
    static final float RIM = 3;
    /** With the bold focus ring on, the bar sits outside the ring (it reaches about 17 px out). */
    static final float RING_GAP = 30;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private final int[] me = new int[2], it = new int[2];
    private final Runnable hide = () -> { setVisibility(INVISIBLE); shownFor = null; };
    private float scale = 1;

    EdgeMark(Context c) {
        super(c);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(INVISIBLE);
        fill.setColor(FILL);
        edge.setColor(EDGE);
    }

    @Override public boolean hasOverlappingRendering() { return false; }

    /**
     * Where the bar goes for an item at (l, t, r, b) and an arrow, in a w × h screen: {left, top, right, bottom}. Just
     * outside the item's side, centred on it; an item that touches the screen's edge gets the bar just inside instead,
     * so it is never off screen. Null for a key that is not an arrow.
     */
    static float[] place(int code, float l, float t, float r, float b, float w, float h, float s) {
        return place(code, l, t, r, b, w, h, s, GAP);
    }

    static float[] place(int code, float l, float t, float r, float b, float w, float h, float s, float gapPx) {
        float th = THICK * s, gap = gapPx * s;
        float cx = (l + r) / 2, cy = (t + b) / 2, half;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT: {
                half = (b - t) * FRACTION / 2;
                boolean left = code == KeyEvent.KEYCODE_DPAD_LEFT;
                float x = left ? l - gap - th : r + gap;
                if (x < 0 || x + th > w) x = left ? l + gap : r - gap - th;
                return new float[]{x, Math.max(0, cy - half), x + th, Math.min(h, cy + half)};
            }
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN: {
                half = (r - l) * FRACTION / 2;
                boolean up = code == KeyEvent.KEYCODE_DPAD_UP;
                float y = up ? t - gap - th : b + gap;
                if (y < 0 || y + th > h) y = up ? t + gap : b - gap - th;
                return new float[]{Math.max(0, cx - half), y, Math.min(w, cx + half), y + th};
            }
            default: return null;
        }
    }

    private View shownFor;
    private int shownCode;

    /** Shows the bar beside v for the arrow code; ring: the bold focus ring is on, so the bar goes outside it. */
    void show(View v, int code, boolean still, boolean ring) {
        if (v == null || !v.isAttachedToWindow() || v.getWidth() == 0 || getWidth() == 0) return;
        if (getVisibility() == VISIBLE && v == shownFor && code == shownCode) {   // pressed again at the same edge:
            removeCallbacks(hide);                                             // the bar stays up, no blinking
            animate().cancel();
            setAlpha(1);
            if (still || !Motion.on()) postDelayed(hide, STILL_MS);
            else animate().alpha(0).setStartDelay(HOLD_MS).setDuration(FADE_MS).withEndAction(hide).start();
            return;
        }
        scale = getWidth() / 1920f;
        getLocationOnScreen(me);
        v.getLocationOnScreen(it);   // already the grown and magnified item's corner
        float sx = v.getScaleX(), sy = v.getScaleY();
        for (android.view.ViewParent q = v.getParent(); q instanceof View; q = q.getParent()) { sx *= ((View) q).getScaleX(); sy *= ((View) q).getScaleY(); }   // the magnifier
        float l = it[0] - me[0], t = it[1] - me[1];
        float[] p = place(code, l, t, l + v.getWidth() * sx, t + v.getHeight() * sy, getWidth(), getHeight(), scale, ring ? RING_GAP : GAP);
        if (p == null) return;
        shownFor = v;
        shownCode = code;
        bar.set(p[0], p[1], p[2], p[3]);
        if (BuildConfig.DEBUG) android.util.Log.d("SedirEdge", "bar " + bar.toShortString() + " item " + it[0] + "," + it[1] + " " + v.getWidth() + "x" + v.getHeight() + " me " + me[0] + "," + me[1]);
        removeCallbacks(hide);
        animate().cancel();
        setVisibility(VISIBLE);
        invalidate();
        if (still || !Motion.on()) {
            setAlpha(1);
            postDelayed(hide, STILL_MS);
            return;
        }
        setAlpha(0);
        animate().alpha(1).setStartDelay(0).setDuration(SHOW_MS).withEndAction(() ->
                animate().alpha(0).setStartDelay(HOLD_MS).setDuration(FADE_MS).withEndAction(hide).start()).start();
    }

    /** Hides the bar at once (another key, the focus moved, a panel opened, the screen was left). */
    boolean showing(View v, int code) { return getVisibility() == VISIBLE && v == shownFor && code == shownCode; }

    void clear() {
        shownFor = null;
        removeCallbacks(hide);
        animate().cancel();
        setVisibility(INVISIBLE);
    }

    @Override protected void onDraw(Canvas c) {
        float rad = THICK * scale / 2, o = RIM * scale;
        c.drawRoundRect(bar.left - o, bar.top - o, bar.right + o, bar.bottom + o, rad + o, rad + o, edge);
        c.drawRoundRect(bar, rad, rad, fill);
    }
}
