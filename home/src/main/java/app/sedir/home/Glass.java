package app.sedir.home;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Buzlu cam zemini (Cam teması). Cihazda canlı bulanıklaştırma yok: duvar kâğıdının küçültülmüş
 * (yarıya yarıya inerek ortalanmış) bir kopyası, panelin ekrandaki yerine denk gelecek şekilde
 * büyütülerek çizilir; üstüne renk perdesi, üst kenar parıltısı ve ince açık kenar gelir.
 * Yalnız duvar kâğıdı değişince yeniden çizilir; boşta hiç kare harcamaz.
 */
final class Glass extends Drawable {
    private static Bitmap blur;
    private static int pad, fullW;
    private static final Set<View> HOSTS = Collections.newSetFromMap(new WeakHashMap<>());

    /** Arka plan iş parçacığında: tam boy duvar kâğıdından küçük, yumuşak kopya üretir. */
    static Bitmap makeBlur(Bitmap src) {
        Bitmap cur = src;
        int target = Math.max(32, src.getWidth() / 28);
        while (cur.getWidth() / 2 >= target) {
            Bitmap next = Bitmap.createScaledBitmap(cur, cur.getWidth() / 2, Math.max(1, cur.getHeight() / 2), true);
            if (cur != src) cur.recycle();
            cur = next;
        }
        return cur == src ? Bitmap.createScaledBitmap(src, target, Math.max(1, src.getHeight() * target / src.getWidth()), true) : cur;
    }

    /** Ana iş parçacığında: yeni kopyayı kullan, cam yüzeyleri yeniden çiz. */
    static void setBlur(Bitmap b, int padPx, int fullWidthPx) {
        blur = b;
        pad = padPx;
        fullW = fullWidthPx;
        for (View v : HOSTS.toArray(new View[0])) if (v != null) v.invalidate();
    }

    private final View host;
    private final float r;
    private final int tintTop, tintBottom, edge;
    private final Paint img = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG), sheen = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix m = new Matrix();
    private final RectF rf = new RectF();
    private final int[] loc = new int[2];
    private Bitmap shaderFor;
    private BitmapShader shader;

    Glass(View host, float radiusPx, int tintTop, int tintBottom) { this(host, radiusPx, tintTop, tintBottom, 0x38FFFFFF); }

    Glass(View host, float radiusPx, int tintTop, int tintBottom, int edge) {
        this.host = host;
        this.r = radiusPx;
        this.tintTop = tintTop;
        this.tintBottom = tintBottom;
        this.edge = edge;
        HOSTS.add(host);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1, Ui.px(1.2f)));
    }

    @Override
    protected void onBoundsChange(Rect b) {
        tint.setShader(new LinearGradient(0, b.top, 0, b.bottom, tintTop, tintBottom, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, b.top, 0, b.top + b.height() * .55f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        line.setShader(new LinearGradient(0, b.top, 0, b.bottom, edge, (edge & 0x00FFFFFF) | ((edge >>> 24) / 3 << 24), Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        rf.set(b);
        float rr = Math.min(r, b.height() / 2f);
        Bitmap bl = blur;
        if (bl != null && !bl.isRecycled() && fullW > 0) {
            if (shaderFor != bl) {
                shader = new BitmapShader(bl, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                shaderFor = bl;
                img.setShader(shader);
            }
            host.getLocationOnScreen(loc);
            float k = fullW / (float) bl.getWidth();
            m.setScale(k, k);
            m.postTranslate(-pad - loc[0], -pad - loc[1]);
            shader.setLocalMatrix(m);
            c.drawRoundRect(rf, rr, rr, img);
        }
        c.drawRoundRect(rf, rr, rr, tint);
        c.drawRoundRect(rf, rr, rr, sheen);
        float h = line.getStrokeWidth() / 2f;
        rf.inset(h, h);
        c.drawRoundRect(rf, rr, rr, line);
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
