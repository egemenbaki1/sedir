package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Heykel teması: altın çatlaklı mermer heykel, ışık halkası, ıslak zemin. Arka plan döngü videosu
 * (assets/loops/heykel.mp4); bu sınıf üstündeki arayüz parçalarını çizer: ince çizgi simgeler, buzlu cam kartlar,
 * altın ışıklı odak, ses dalgası, kaydırıcılar ve uygulama sırasının zemindeki yansıması.
 * Ölçüler 1920x1080 tasarım pikseli (Ui.px).
 */
final class Heykel {
    static final int SUN = 0xFFFFC23D;
    /** Set from the theme pack (Ui.applyPack): text, muted text, focus colour, its glow, card surface. */
    static int INK = 0xFFF4F2EE, DIM = 0xFFA8A39B, GOLD = 0xFFF5C995, GOLD_DEEP = 0xFFE9A86A, GLOW = 0xCCE9A86A,
            SURF_TOP = 0xB31C1C1F, SURF_BOTTOM = 0xC70C0C0E;

    static void tint(ThemePack p) {
        INK = p.text;
        DIM = p.muted | 0xFF000000;
        GOLD = p.focusColor;
        GOLD_DEEP = p.focusColor;
        GLOW = (p.focusColor & 0x00FFFFFF) | 0xCC000000;
        int a = p.surface >>> 24, rgb = p.surface & 0x00FFFFFF;
        SURF_BOTTOM = p.surface;
        SURF_TOP = (Math.max(0, a - 0x14) << 24) | lighten(rgb, 16);
    }

    /** The colour moved part of the way to white (opaque). */
    static int towardWhite(int c, float t) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return 0xFF000000 | Math.round(r + (255 - r) * t) << 16 | Math.round(g + (255 - g) * t) << 8 | Math.round(b + (255 - b) * t);
    }

    /** Focus edge: a step lighter than the focus colour, much lighter when a theme picks a dark one. */
    static int focusEdge(int c) {
        float luma = (.299f * (c >> 16 & 255) + .587f * (c >> 8 & 255) + .114f * (c & 255)) / 255f;
        return towardWhite(c, luma < .35f ? .75f : .4f);
    }

    private static int lighten(int rgb, int d) {
        int r = Math.min(255, (rgb >> 16 & 255) + d), g = Math.min(255, (rgb >> 8 & 255) + d), b = Math.min(255, (rgb & 255) + d);
        return r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------------ simgeler
    static final int HOME = 0, WIFI = 1, BT = 2, GEAR = 3, MOONCLOUD = 4, SUNNY = 5, PIN = 6, HOUSE = 7, ARROW = 8,
            BULB = 9, THERMO = 10, SHIELD = 11, CAMERA = 12, MIC = 13, VOLUME = 14, BRIGHT = 15, FULL = 16, GRID = 17, EQ = 18,
            SUNCLOUD = 19, CLOUD = 20, RAIN = 21,
            MENU = 22, MOON = 23, ALARM = 24, PHONE = 25, CAST = 26, CLEAN = 27, THEME = 28, WALL = 30, SCREEN_PLAY = 31, POWER = 32, RESUME = 33;

    /** İnce çizgi simge; şekiller yolla çizilir (yazı tipinden bağımsız, her boyutta net). */
    static final class Icon extends View {
        int kind;
        private final int color;
        private final Paint st = new Paint(Paint.ANTI_ALIAS_FLAG), fl = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path p = new Path();
        private final RectF r = new RectF();
        float level = 1f;   // EQ: çalarken dalgalanır

        Icon(Context c, int kind, int color) {
            super(c);
            this.kind = kind;
            this.color = color;
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeCap(Paint.Cap.ROUND);
            st.setStrokeJoin(Paint.Join.ROUND);
            fl.setStyle(Paint.Style.FILL);
        }

        void setKind(int k) { if (k != kind) { kind = k; invalidate(); } }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h), cx = w / 2, cy = h / 2, u = s / 24f;
            st.setColor(color);
            fl.setColor(color);
            st.setStrokeWidth(Math.max(1.2f, u * 1.6f));
            p.reset();
            switch (kind) {
                case HOME: case HOUSE: {
                    p.moveTo(cx, cy - 9 * u); p.lineTo(cx + 9 * u, cy - 1 * u); p.lineTo(cx + 6.5f * u, cy - 1 * u);
                    p.lineTo(cx + 6.5f * u, cy + 8 * u); p.lineTo(cx + 2 * u, cy + 8 * u); p.lineTo(cx + 2 * u, cy + 3 * u);
                    p.lineTo(cx - 2 * u, cy + 3 * u); p.lineTo(cx - 2 * u, cy + 8 * u); p.lineTo(cx - 6.5f * u, cy + 8 * u);
                    p.lineTo(cx - 6.5f * u, cy - 1 * u); p.lineTo(cx - 9 * u, cy - 1 * u); p.close();
                    c.drawPath(p, fl);
                    break;
                }
                case WIFI: {
                    st.setStrokeWidth(u * 2.2f);
                    for (int i = 1; i <= 3; i++) {
                        float rr = i * 5.2f * u;
                        r.set(cx - rr, cy + 6 * u - rr, cx + rr, cy + 6 * u + rr);
                        c.drawArc(r, 225, 90, false, st);
                    }
                    c.drawCircle(cx, cy + 6 * u, 1.9f * u, fl);
                    break;
                }
                case BT: {
                    p.moveTo(cx - 5 * u, cy - 5 * u); p.lineTo(cx + 5 * u, cy + 4.5f * u); p.lineTo(cx, cy + 9.5f * u);
                    p.lineTo(cx, cy - 9.5f * u); p.lineTo(cx + 5 * u, cy - 4.5f * u); p.lineTo(cx - 5 * u, cy + 5 * u);
                    c.drawPath(p, st);
                    break;
                }
                case GEAR: {
                    int teeth = 8;
                    float ro = 10 * u, ri = 7.6f * u;
                    for (int i = 0; i < teeth * 4; i++) {
                        double a = Math.PI * 2 * i / (teeth * 4) - Math.PI / 2;
                        float rr = (i % 4 == 1 || i % 4 == 2) ? ro : ri;
                        float x = cx + (float) Math.cos(a) * rr, y = cy + (float) Math.sin(a) * rr;
                        if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                    }
                    p.close();
                    c.drawPath(p, st);
                    c.drawCircle(cx, cy, 3.4f * u, st);
                    break;
                }
                case MOONCLOUD: case SUNCLOUD: {
                    if (kind == MOONCLOUD) {   // altın hilal, bulutun arkasında
                        fl.setColor(SUN);
                        p.addCircle(cx - 3 * u, cy - 4 * u, 7 * u, Path.Direction.CW);
                        Path cut = new Path();
                        cut.addCircle(cx + 1 * u, cy - 7 * u, 6.2f * u, Path.Direction.CW);
                        p.op(cut, Path.Op.DIFFERENCE);
                        c.drawPath(p, fl);
                    } else {
                        sun(c, cx - 3.5f * u, cy - 4 * u, 4.2f * u, u);
                    }
                    cloud(c, cx + 2 * u, cy + 4 * u, u, 0xFFF2F2F4);
                    break;
                }
                case CLOUD: cloud(c, cx, cy + 1 * u, u * 1.05f, 0xFFE8E8EC); break;
                case RAIN: {
                    cloud(c, cx, cy - 2 * u, u, 0xFFE8E8EC);
                    st.setColor(0xFF8CC8FF);
                    for (int i = -1; i <= 1; i++) c.drawLine(cx + i * 4 * u, cy + 6 * u, cx + i * 4 * u - 1.5f * u, cy + 10 * u, st);
                    break;
                }
                case SUNNY: sun(c, cx, cy, 4.6f * u, u); break;
                case PIN: {
                    p.moveTo(cx, cy + 9 * u);
                    r.set(cx - 6 * u, cy - 9 * u, cx + 6 * u, cy + 3 * u);
                    p.arcTo(r, 135, 270, false);
                    p.close();
                    c.drawPath(p, st);
                    c.drawCircle(cx, cy - 3 * u, 2 * u, st);
                    break;
                }
                case ARROW: {
                    c.drawLine(cx - 7 * u, cy, cx + 7 * u, cy, st);
                    c.drawLine(cx + 7 * u, cy, cx + 2 * u, cy - 5 * u, st);
                    c.drawLine(cx + 7 * u, cy, cx + 2 * u, cy + 5 * u, st);
                    break;
                }
                case BULB: {
                    fl.setColor(0xFFF4ECDD);
                    c.drawCircle(cx, cy - 3 * u, 6.6f * u, fl);
                    r.set(cx - 3.6f * u, cy + 1 * u, cx + 3.6f * u, cy + 5.5f * u);
                    c.drawRect(r, fl);
                    fl.setColor(0xFFBDB6A8);
                    r.set(cx - 3.4f * u, cy + 6.2f * u, cx + 3.4f * u, cy + 7.6f * u); c.drawRoundRect(r, u, u, fl);
                    r.set(cx - 2.6f * u, cy + 8.3f * u, cx + 2.6f * u, cy + 9.7f * u); c.drawRoundRect(r, u, u, fl);
                    break;
                }
                case THERMO: {
                    r.set(cx - 2.6f * u, cy - 10 * u, cx + 2.6f * u, cy + 4 * u);
                    p.addRoundRect(r, 2.6f * u, 2.6f * u, Path.Direction.CW);
                    p.addCircle(cx, cy + 6 * u, 4.4f * u, Path.Direction.CW);
                    p.setFillType(Path.FillType.WINDING);
                    c.drawPath(p, st);
                    fl.setColor(0xFFE8E4DC);
                    c.drawCircle(cx, cy + 6 * u, 2.6f * u, fl);
                    c.drawRect(cx - .9f * u, cy - 3 * u, cx + .9f * u, cy + 5 * u, fl);
                    for (int i = 0; i < 3; i++) c.drawLine(cx + 4.5f * u, cy - 7 * u + i * 3 * u, cx + 6.5f * u, cy - 7 * u + i * 3 * u, st);
                    break;
                }
                case SHIELD: {
                    p.moveTo(cx, cy - 10 * u); p.lineTo(cx + 8 * u, cy - 7 * u); p.lineTo(cx + 8 * u, cy);
                    p.cubicTo(cx + 8 * u, cy + 5 * u, cx + 4 * u, cy + 8.5f * u, cx, cy + 10 * u);
                    p.cubicTo(cx - 4 * u, cy + 8.5f * u, cx - 8 * u, cy + 5 * u, cx - 8 * u, cy);
                    p.lineTo(cx - 8 * u, cy - 7 * u); p.close();
                    c.drawPath(p, st);
                    c.drawLine(cx - 3.6f * u, cy, cx - .8f * u, cy + 3 * u, st);
                    c.drawLine(cx - .8f * u, cy + 3 * u, cx + 4 * u, cy - 3 * u, st);
                    break;
                }
                case CAMERA: {
                    r.set(cx - 10 * u, cy - 6 * u, cx + 10 * u, cy + 8 * u);
                    c.drawRoundRect(r, 2.5f * u, 2.5f * u, st);
                    c.drawLine(cx - 4 * u, cy - 6 * u, cx - 2.5f * u, cy - 9 * u, st);
                    c.drawLine(cx - 2.5f * u, cy - 9 * u, cx + 2.5f * u, cy - 9 * u, st);
                    c.drawLine(cx + 2.5f * u, cy - 9 * u, cx + 4 * u, cy - 6 * u, st);
                    c.drawCircle(cx, cy + 1 * u, 4.2f * u, st);
                    c.drawCircle(cx + 7 * u, cy - 3 * u, .9f * u, fl);
                    break;
                }
                case MIC: {
                    r.set(cx - 3.4f * u, cy - 9 * u, cx + 3.4f * u, cy + 3 * u);
                    c.drawRoundRect(r, 3.4f * u, 3.4f * u, fl);
                    r.set(cx - 6.5f * u, cy - 4 * u, cx + 6.5f * u, cy + 6 * u);
                    c.drawArc(r, 0, 180, false, st);
                    c.drawLine(cx, cy + 6 * u, cx, cy + 9.5f * u, st);
                    break;
                }
                case VOLUME: {
                    p.moveTo(cx - 9 * u, cy - 3.5f * u); p.lineTo(cx - 5 * u, cy - 3.5f * u); p.lineTo(cx, cy - 8 * u);
                    p.lineTo(cx, cy + 8 * u); p.lineTo(cx - 5 * u, cy + 3.5f * u); p.lineTo(cx - 9 * u, cy + 3.5f * u); p.close();
                    c.drawPath(p, st);
                    r.set(cx - 2 * u, cy - 5 * u, cx + 8 * u, cy + 5 * u); c.drawArc(r, -50, 100, false, st);
                    r.set(cx - 5 * u, cy - 9 * u, cx + 12 * u, cy + 9 * u); c.drawArc(r, -50, 100, false, st);
                    break;
                }
                case BRIGHT: {
                    c.drawCircle(cx, cy, 4.6f * u, st);
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI * 2 * i / 8;
                        c.drawLine(cx + (float) Math.cos(a) * 7.6f * u, cy + (float) Math.sin(a) * 7.6f * u,
                                cx + (float) Math.cos(a) * 10 * u, cy + (float) Math.sin(a) * 10 * u, st);
                    }
                    break;
                }
                case FULL: {
                    float a = 9 * u, b = 4 * u;
                    for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                        c.drawLine(cx + sx * a, cy + sy * a, cx + sx * (a - b), cy + sy * a, st);
                        c.drawLine(cx + sx * a, cy + sy * a, cx + sx * a, cy + sy * (a - b), st);
                    }
                    break;
                }
                case GRID: {
                    float g = 8.2f * u, gap = 1.6f * u;
                    for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                        float x = cx - g - gap / 2 + i * (g + gap), y = cy - g - gap / 2 + j * (g + gap);
                        r.set(x, y, x + g, y + g);
                        c.drawRoundRect(r, 2 * u, 2 * u, fl);
                    }
                    break;
                }
                case MENU: {
                    for (int i = -1; i <= 1; i++) c.drawLine(cx - 8 * u, cy + i * 6 * u, cx + 8 * u, cy + i * 6 * u, st);
                    break;
                }
                case MOON: {   // hilal: dolu daire, üstünden kaydırılmış bir daire oyulur
                    p.addCircle(cx, cy, 8 * u, Path.Direction.CW);
                    Path bite = new Path();
                    bite.addCircle(cx + 4.5f * u, cy - 3.5f * u, 7 * u, Path.Direction.CW);
                    p.op(bite, Path.Op.DIFFERENCE);
                    c.drawPath(p, fl);
                    break;
                }
                case ALARM: {
                    c.drawCircle(cx, cy + 1 * u, 8 * u, st);
                    c.drawLine(cx, cy + 1 * u, cx, cy - 4 * u, st);
                    c.drawLine(cx, cy + 1 * u, cx + 3.5f * u, cy + 3 * u, st);
                    c.drawLine(cx - 9 * u, cy - 6 * u, cx - 5.5f * u, cy - 9 * u, st);
                    c.drawLine(cx + 9 * u, cy - 6 * u, cx + 5.5f * u, cy - 9 * u, st);
                    break;
                }
                case PHONE: {
                    r.set(cx - 5.5f * u, cy - 10 * u, cx + 5.5f * u, cy + 10 * u);
                    c.drawRoundRect(r, 2.5f * u, 2.5f * u, st);
                    c.drawLine(cx - 1.6f * u, cy + 7 * u, cx + 1.6f * u, cy + 7 * u, st);
                    break;
                }
                case POWER: {   // the power symbol: a ring open at the top and a stroke through the gap
                    r.set(cx - 9 * u, cy - 8 * u, cx + 9 * u, cy + 10 * u);
                    c.drawArc(r, -55, 290, false, st);
                    c.drawLine(cx, cy - 11 * u, cx, cy + 0.5f * u, st);
                    break;
                }
                case RESUME: {   // continue watching: a ring two-thirds round, the watched part, around a play mark
                    r.set(cx - 10 * u, cy - 10 * u, cx + 10 * u, cy + 10 * u);
                    c.drawArc(r, -90, 250, false, st);
                    p.moveTo(cx - 2.8f * u, cy - 4.4f * u); p.lineTo(cx + 4.6f * u, cy); p.lineTo(cx - 2.8f * u, cy + 4.4f * u); p.close();
                    c.drawPath(p, st);
                    break;
                }
                case SCREEN_PLAY: {   // a small screen with a play mark: the YouTube window
                    r.set(cx - 10.5f * u, cy - 7.5f * u, cx + 10.5f * u, cy + 7.5f * u);
                    c.drawRoundRect(r, 3.5f * u, 3.5f * u, st);
                    p.moveTo(cx - 2.6f * u, cy - 3.8f * u); p.lineTo(cx + 4.2f * u, cy); p.lineTo(cx - 2.6f * u, cy + 3.8f * u); p.close();
                    c.drawPath(p, st);
                    break;
                }
                case CAST: {
                    p.moveTo(cx - 10 * u, cy - 3 * u); p.lineTo(cx - 10 * u, cy - 8 * u); p.lineTo(cx + 10 * u, cy - 8 * u);
                    p.lineTo(cx + 10 * u, cy + 8 * u); p.lineTo(cx + 2 * u, cy + 8 * u);
                    c.drawPath(p, st);
                    for (int i = 1; i <= 2; i++) { r.set(cx - 10 * u - i * 5 * u, cy + 8 * u - i * 5 * u, cx - 10 * u + i * 5 * u, cy + 8 * u + i * 5 * u); c.drawArc(r, -90, 90, false, st); }
                    c.drawCircle(cx - 10 * u, cy + 8 * u, 1.3f * u, fl);
                    break;
                }
                case CLEAN: {   // üç parıltı
                    float[][] sp = {{0, -1, 7}, {-6, 6, 4}, {7, 5, 3.2f}};
                    for (float[] k : sp) {
                        float x = cx + k[0] * u, y = cy + k[1] * u, q = k[2] * u, t = q * .28f;
                        p.reset();
                        p.moveTo(x, y - q); p.quadTo(x + t, y - t, x + q, y); p.quadTo(x + t, y + t, x, y + q);
                        p.quadTo(x - t, y + t, x - q, y); p.quadTo(x - t, y - t, x, y - q); p.close();
                        c.drawPath(p, fl);
                    }
                    break;
                }
                case WALL: {   // arka plan: çerçeveli manzara, tepeler ve güneş (ince çizgi)
                    r.set(cx - 9 * u, cy - 8 * u, cx + 9 * u, cy + 8 * u);
                    c.drawRoundRect(r, 2.5f * u, 2.5f * u, st);
                    p.moveTo(cx - 9 * u, cy + 4 * u); p.lineTo(cx - 4 * u, cy - 1 * u); p.lineTo(cx, cy + 3 * u);
                    p.lineTo(cx + 3 * u, cy); p.lineTo(cx + 9 * u, cy + 6 * u);
                    c.drawPath(p, st);
                    c.drawCircle(cx + 4 * u, cy - 3 * u, 1.6f * u, st);
                    break;
                }
                case THEME: {   // yarısı dolu daire
                    c.drawCircle(cx, cy, 8.5f * u, st);
                    r.set(cx - 8.5f * u, cy - 8.5f * u, cx + 8.5f * u, cy + 8.5f * u);
                    c.drawArc(r, 90, 180, true, fl);
                    break;
                }
                case EQ: {   // ses düzeyi çubukları: ortada uzun, kenarlarda kısa; altın tonlu
                    float[] hh = {.30f, .55f, .42f, .78f, .62f, 1f, .7f, .86f, .5f, .66f, .38f, .48f, .26f};
                    int n = hh.length;
                    float bw = w / (n * 1.7f), x0 = (w - (n * 1.7f - .7f) * bw) / 2;
                    for (int i = 0; i < n; i++) {
                        float v = hh[i] * (.55f + .45f * level * (float) Math.abs(Math.sin(i * 1.7 + level * 5)));
                        float top = h - h * Math.max(.15f, v);
                        fl.setShader(new LinearGradient(0, top, 0, h, 0xFFF7E9D6, 0xFFC9925E, Shader.TileMode.CLAMP));
                        c.drawRect(x0 + i * 1.7f * bw, top, x0 + i * 1.7f * bw + bw, h, fl);
                    }
                    fl.setShader(null);
                    break;
                }
            }
        }

        private void sun(Canvas c, float x, float y, float rad, float u) {
            fl.setColor(SUN);
            c.drawCircle(x, y, rad, fl);
            st.setColor(SUN);
            st.setStrokeWidth(Math.max(1.2f, u * 1.5f));
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                c.drawLine(x + (float) Math.cos(a) * (rad + 2.2f * u), y + (float) Math.sin(a) * (rad + 2.2f * u),
                        x + (float) Math.cos(a) * (rad + 4.6f * u), y + (float) Math.sin(a) * (rad + 4.6f * u), st);
            }
            st.setColor(color);
        }

        private void cloud(Canvas c, float x, float y, float u, int col) {
            fl.setColor(col);
            Path q = new Path();
            q.addCircle(x - 4.5f * u, y + 1 * u, 4.2f * u, Path.Direction.CW);
            q.addCircle(x + .5f * u, y - 2.5f * u, 5.6f * u, Path.Direction.CW);
            q.addCircle(x + 5.6f * u, y + 1.2f * u, 4 * u, Path.Direction.CW);
            r.set(x - 8.7f * u, y + 1 * u, x + 9.6f * u, y + 5.2f * u);
            q.addRoundRect(r, 2.1f * u, 2.1f * u, Path.Direction.CW);
            c.drawPath(q, fl);
        }
    }

    // ------------------------------------------------------------------ buzlu cam kart
    /** Koyu buzlu cam: yukarıdan hafif aydınlanan dolgu, ince parlak kenar. */
    static class Panel extends FrameLayout {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float rad;

        Panel(Context c, float radiusDesign) {
            super(c);
            rad = Ui.px(radiusDesign);
            setWillNotDraw(false);
            setClipChildren(false);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, Ui.px(1.2f)));
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            r.set(0, 0, w, h);
            r.inset(edge.getStrokeWidth() / 2, edge.getStrokeWidth() / 2);
            fill.setShader(new LinearGradient(0, 0, 0, h, SURF_TOP, SURF_BOTTOM, Shader.TileMode.CLAMP));
            edge.setShader(new LinearGradient(0, 0, w * .3f, h, 0x40FFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            c.drawRoundRect(r, rad, rad, fill);
            c.drawRoundRect(r, rad, rad, edge);
        }
    }

    /** Ev durumu kartındaki küçük kutu: odakta altın kenar. */
    static final class Cell extends Panel {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rr = new RectF();
        Cell(Context c) {
            super(c, 12);
            setFocusable(true);
            setClickable(true);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(Ui.px(2.2f));
            ring.setColor(GOLD);
            ring.setShadowLayer(Ui.px(10), 0, 0, GLOW);
            setOnFocusChangeListener((v, has) -> { animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(160).start(); invalidate(); });
        }
        @Override protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            if (isFocused()) {
                rr.set(0, 0, getWidth(), getHeight());
                rr.inset(Ui.px(1.1f), Ui.px(1.1f));
                c.drawRoundRect(rr, Ui.px(12), Ui.px(12), ring);
            }
        }
    }

    // ------------------------------------------------------------------ üst menü öğesi
    /** Metin; seçiliyse (Ana Sayfa) ve odaktayken altın ışıklı hap kenarı. */
    static final class Nav extends TextView {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG), tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        boolean selected;

        Nav(Context c, String label, boolean selected) {
            super(c);
            this.selected = selected;
            setText(label);
            setTypeface(Ui.sans500);
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.sized(23));
            setTextColor(INK);
            setIncludeFontPadding(false);
            setGravity(android.view.Gravity.CENTER);
            setSingleLine(true);
            setPadding(Ui.px(22), 0, Ui.px(22), 0);
            setFocusable(true);
            setClickable(true);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(Ui.px(2f));
            ring.setColor(GOLD);
            ring.setShadowLayer(Ui.px(9), 0, 0, GLOW);
            tint.setColor((GOLD & 0x00FFFFFF) | 0x14000000);
            setBackground(new android.graphics.drawable.Drawable() {   // hap kenarı arka plan olarak: metinden bağımsız çizilir
                @Override public void draw(Canvas c) { pill(c); }
                @Override public void setAlpha(int a) { }
                @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
                @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            });
            setOnFocusChangeListener((v, has) -> { invalidate(); getBackground().invalidateSelf(); });
        }

        private void pill(Canvas c) {
            boolean f = isFocused();
            if (selected || f) {
                r.set(0, 0, getWidth(), getHeight());
                r.inset(Ui.px(3), Ui.px(3));
                float rad = r.height() / 2;
                c.drawRoundRect(r, rad, rad, tint);
                ring.setStrokeWidth(Ui.px(f ? 2.6f : 2f));
                ring.setColor(GOLD);
                c.drawRoundRect(r, rad, rad, ring);
            }
        }
    }

    private static Shader surfaceShader(Bitmap texture, android.graphics.Rect bounds) {
        if (texture == null || bounds.isEmpty()) return null;
        float scale = Math.max((float) bounds.width() / texture.getWidth(),
                (float) bounds.height() / texture.getHeight());
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate(bounds.exactCenterX() - texture.getWidth() * scale / 2,
                bounds.exactCenterY() - texture.getHeight() * scale / 2);
        android.graphics.BitmapShader shader = new android.graphics.BitmapShader(texture,
                Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setLocalMatrix(matrix);
        return shader;
    }

    /** Yuvarlak simge düğmesi (ev, mikrofon): ince halka, odakta altın. */
    static final class Round extends FrameLayout {
        Round(Context c, int kind, float iconDesign) {
            super(c);
            setFocusable(true);
            setClickable(true);
            KeyPlate plate = new KeyPlate(0x33101012, 0x4DFFFFFF, false, Ui.dockTexture);
            setBackground(plate);
            Icon i = new Icon(c, kind, INK);
            addView(i, new LayoutParams(Ui.px(iconDesign), Ui.px(iconDesign), android.view.Gravity.CENTER));
            setOnFocusChangeListener((v, has) -> plate.light(has));
        }
    }

    /**
     * A dock key's plate, lit like a system shell's focus: no outline ring. Focused, the dark glass turns into bright
     * frosted glass with a sheen on top, a hairline edge, and a soft glow in the theme's focus colour behind it.
     * The glow is drawn past the key's bounds, so the key's parent must not clip its children.
     */
    static final class KeyPlate extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final int idleFill, idleEdge;
        private final boolean square;
        private final Bitmap texture;
        private Shader textureShader;
        private float lit;
        private android.animation.ValueAnimator anim;

        KeyPlate(int idleFill, int idleEdge, boolean square, Bitmap texture) {
            this.idleFill = idleFill;
            this.idleEdge = idleEdge;
            this.square = square;
            this.texture = texture;
            p.setFilterBitmap(true);
        }

        @Override protected void onBoundsChange(android.graphics.Rect bounds) {
            textureShader = surfaceShader(texture, bounds);
        }

        void light(boolean on) {
            if (anim != null) anim.cancel();
            anim = android.animation.ValueAnimator.ofFloat(lit, on ? 1f : 0f);
            anim.setDuration(on ? 220 : 160);
            anim.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
            anim.addUpdateListener(a -> { lit = (float) a.getAnimatedValue(); invalidateSelf(); });
            anim.start();
        }

        /** A quick extra flash when the key is pressed. */
        void flash() {
            if (anim != null) anim.cancel();
            anim = android.animation.ValueAnimator.ofFloat(1.6f, 1f);
            anim.setDuration(320);
            anim.addUpdateListener(a -> { lit = (float) a.getAnimatedValue(); invalidateSelf(); });
            anim.start();
        }

        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            float w = b.width(), h = b.height(), cx = b.exactCenterX(), cy = b.exactCenterY();
            float rad = square ? Ui.px(14) : Math.min(w, h) / 2f;
            float l = Math.min(1f, lit), extra = Math.max(0f, lit - 1f);
            if (l > 0.01f) {   // the glow: the focus colour fading out around the plate
                float gr = Math.max(w, h) * 0.95f;
                int a = Math.round(150 * l + 90 * extra);
                p.setShader(new android.graphics.RadialGradient(cx, cy, gr,
                        new int[]{(Math.min(255, a) << 24) | (GOLD & 0xFFFFFF), ((Math.min(255, a) / 3) << 24) | (GOLD & 0xFFFFFF), GOLD & 0xFFFFFF},
                        new float[]{0.42f, 0.7f, 1f}, android.graphics.Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, gr, p);
                p.setShader(null);
            }
            r.set(b);
            p.setStyle(Paint.Style.FILL);
            p.setColor(mix(idleFill, 0xD9F4F1EC & 0xFFFFFF | 0x5E000000, l));
            if (textureShader != null) {
                p.setShader(textureShader);
                p.setColor(0xFFFFFFFF);
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
            } else {
                c.drawRoundRect(r, rad, rad, p);
            }
            if (l > 0.01f) {   // the sheen: light from above on the glass
                p.setShader(new android.graphics.LinearGradient(0, r.top, 0, r.centerY(),
                        (Math.round(70 * l) << 24) | 0xFFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
            }
            int edge = mix(idleEdge, 0x99FFFFFF, l);
            if (android.graphics.Color.alpha(edge) > 0) {
                float sw = Ui.px(1.2f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw);
                p.setColor(edge);
                r.inset(sw / 2, sw / 2);
                c.drawRoundRect(r, rad - sw / 2, rad - sw / 2, p);
                p.setStyle(Paint.Style.FILL);
            }
        }

        private static int mix(int a, int b, float t) {
            return (int) new android.animation.ArgbEvaluator().evaluate(Math.max(0f, Math.min(1f, t)), a, b);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Üst sağdaki çıplak simge (Wi‑Fi, Bluetooth, ayarlar): odakta altın parıltı. */
    static final class Bare extends FrameLayout {
        private final Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bare(Context c, int kind, float iconDesign) {
            super(c);
            setWillNotDraw(false);
            setFocusable(true);
            setClickable(true);
            addView(new Icon(c, kind, INK), new LayoutParams(Ui.px(iconDesign), Ui.px(iconDesign), android.view.Gravity.CENTER));
            g.setStyle(Paint.Style.STROKE);
            g.setStrokeWidth(Ui.px(2.2f));
            g.setColor(GOLD);
            g.setShadowLayer(Ui.px(10), 0, 0, GLOW);
            setOnFocusChangeListener((v, has) -> invalidate());
        }
        @Override protected void onDraw(Canvas c) {
            if (!isFocused()) return;
            float w = getWidth(), h = getHeight();
            c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2 - Ui.px(3), g);
        }
    }

    // ------------------------------------------------------------------ uygulama kutusu
    /** Uygulama kutusu: koyu cam, ortada logo; odakta büyür, altın ışıklı kenar ve iç parıltı. */
    static final class Tile extends FrameLayout {
        final String pkg, label;
        private final Bitmap logo;
        private final Bitmap texture = Ui.tileTexture;
        private final boolean cover;   // uygulamanın kendi TV afişi: kutuyu doldurur, köşeleri yuvarlanır
        private final android.graphics.Path clip = new android.graphics.Path();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
                glow = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
                inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF(), d = new RectF();
        private final float rad = Ui.px(Ui.pack != null && Ui.pack.format >= 2 ? Math.min(28f, Ui.RADIUS) : 16f);
        Runnable onFocusMoved;

        Tile(Context c, String pkg, String label, int logoRes) { this(c, pkg, label, decode(c, logoRes), false); }

        private static Bitmap decode(Context c, int res) {
            if (res == 0) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            return BitmapFactory.decodeResource(c.getResources(), res, o);
        }

        Tile(Context c, String pkg, String label, Bitmap logo, boolean cover) {
            super(c);
            this.pkg = pkg;
            this.label = label;
            this.cover = cover;
            setWillNotDraw(false);
            setClipChildren(false);
            setFocusable(true);
            setClickable(true);
            this.logo = logo;
            edge.setStyle(Paint.Style.STROKE);
            glow.setStyle(Paint.Style.STROKE);
            glow.setColor(GOLD);
            inner.setStyle(Paint.Style.STROKE);
            setOnFocusChangeListener((v, has) -> {
                animate().scaleX(has ? 1.11f : 1f).scaleY(has ? 1.11f : 1f).setDuration(180)
                        .setUpdateListener(a -> { if (onFocusMoved != null) onFocusMoved.run(); }).start();
                setTranslationZ(has ? Ui.px(10) : 0);   // sırayı bozmadan öne çıkar
                invalidate();
            });
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            r.set(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);
            Shader surface = surfaceShader(texture, new android.graphics.Rect(0, 0, w, h));
            fill.setFilterBitmap(true);
            fill.setShader(surface != null ? surface
                    : new LinearGradient(0, 0, 0, h, 0xE61D1D21, 0xF00B0B0D, Shader.TileMode.CLAMP));
            edge.setShader(new LinearGradient(0, 0, 0, h, 0x38FFFFFF, 0x0FFFFFFF, Shader.TileMode.CLAMP));
        }

        /** Kutu çizimi: hem kendisi hem zemin yansıması için. */
        void paint(Canvas c, boolean focused) {
            float w = getWidth(), h = getHeight();
            c.drawRoundRect(r, rad, rad, fill);
            if (focused) {   // the whole card lifts in the theme's focus colour (an edge-only glow read as a dark centre)
                inner.setShader(null);
                inner.setStyle(Paint.Style.FILL);
                inner.setColor((focusEdge(GOLD) & 0x00FFFFFF) | 0x26000000);
                c.drawRoundRect(r, rad, rad, inner);
            }
            if (logo != null && cover) {
                float s = Math.max(w / logo.getWidth(), h / logo.getHeight());
                float lw = logo.getWidth() * s, lh = logo.getHeight() * s;
                d.set((w - lw) / 2, (h - lh) / 2, (w + lw) / 2, (h + lh) / 2);
                c.save();
                c.clipPath(clip);
                c.drawBitmap(logo, null, d, bmp);
                c.restore();
            } else if (logo != null) {
                float s = Math.min((w - Ui.px(8)) / logo.getWidth(), (h - Ui.px(8)) / logo.getHeight());
                s = Math.min(s, Ui.s);
                float lw = logo.getWidth() * s, lh = logo.getHeight() * s;
                d.set((w - lw) / 2, (h - lh) / 2, (w + lw) / 2, (h + lh) / 2);
                c.drawBitmap(logo, null, d, bmp);
            }
            if (focused) {
                d.set(r);
                d.inset(Ui.px(1.6f), Ui.px(1.6f));
                glow.setStrokeWidth(Ui.px(1.6f));
                glow.setColor(0xE6FFFFFF);   // a bright glass hairline, as on the dock keys; the glow below keeps the theme colour
                glow.setShadowLayer(Ui.px(18), 0, 0, GOLD_DEEP | 0xFF000000);
                c.drawRoundRect(d, rad, rad, glow);
            } else {
                edge.setStrokeWidth(Math.max(1, Ui.px(1.2f)));
                c.drawRoundRect(r, rad, rad, edge);
            }
        }

        @Override protected void onDraw(Canvas c) { paint(c, isFocused()); }
    }

    /** "Tüm Uygulamalar": dört kare ızgara ve ad. */
    /** Logosu çizilmemiş kurulu bir uygulama: TV afişi varsa onu, yoksa simgesi ve adı. */
    static Tile app(Context c, String pkg, String label) {
        // one look for every box: the app's icon and its name (banners differ in colour and style, so none are used)
        Tile t = new Tile(c, pkg, label, null, false);
        android.widget.ImageView ic = new android.widget.ImageView(c);
        PackIcons.bindAppIcon(ic, c, Ui.pack, pkg);
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(Ui.px(52), Ui.px(52), android.view.Gravity.CENTER_HORIZONTAL | android.view.Gravity.TOP);
        gl.topMargin = Ui.px(20);
        t.addView(ic, gl);
        TextView l = Ui.text(c, Ui.sans500, 19, INK);
        l.setSingleLine(true);
        l.setText(label);
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER_HORIZONTAL | android.view.Gravity.BOTTOM);
        ll.bottomMargin = Ui.px(20);
        t.addView(l, ll);
        return t;
    }

    private static Bitmap draw(android.graphics.drawable.Drawable d, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(b));
        return b;
    }

    static Tile allApps(Context c) {
        Tile t = new Tile(c, null, L.t("Tüm uygulamalar", "All apps"), 0);
        View g = PackIcons.dockIcon(c, Ui.pack, "apps", GRID, INK);
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(Ui.px(40), Ui.px(40), android.view.Gravity.CENTER_HORIZONTAL | android.view.Gravity.TOP);
        gl.topMargin = Ui.px(28);
        t.addView(g, gl);
        TextView l = Ui.text(c, Ui.sans500, 19, INK);
        l.setText(L.t("Tüm uygulamalar", "All apps"));
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER_HORIZONTAL | android.view.Gravity.BOTTOM);
        ll.bottomMargin = Ui.px(26);
        t.addView(l, ll);
        return t;
    }

    // ------------------------------------------------------------------ zemin yansıması
    /** Uygulama sırasının ıslak zemindeki soluk, aşağı doğru sönen yansıması. */
    // ------------------------------------------------------------------ ses dalgası
    /** Alttaki ses dalgası: ince dikey çubuklar; müzik çalarken akar, dururken hafifçe nefes alır. */
    static final class Wave extends View {
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] base;
        private final java.util.Random rnd = new java.util.Random(4);
        private long t0 = System.currentTimeMillis();
        java.util.function.BooleanSupplier playing = () -> false;
        private final Runnable tick = new Runnable() { @Override public void run() { invalidate(); postDelayed(this, 66); } };

        Wave(Context c, int n) {
            super(c);
            base = new float[n];
            for (int i = 0; i < n; i++) {
                double env = .35 + .65 * Math.pow(Math.sin(Math.PI * (i + .5) / n), .7);
                base[i] = (float) (env * (.25 + .75 * rnd.nextDouble()));
            }
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(tick); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }
        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            removeCallbacks(tick);
            if (v == VISIBLE) post(tick);
        }

        @Override protected void onDraw(Canvas c) {
            int n = base.length;
            float w = getWidth(), h = getHeight(), step = w / n, bw = Math.max(1.5f, step * .32f);
            double t = (System.currentTimeMillis() - t0) / 1000.0;
            boolean on = playing.getAsBoolean();
            for (int i = 0; i < n; i++) {
                double mv = on ? .5 + .5 * Math.sin(t * 5.3 + i * .55) * Math.sin(t * 2.1 + i * .17)
                        : .5 + .12 * Math.sin(t * 1.2 + i * .3);
                float v = (float) Math.max(.06, base[i] * (on ? .45 + .9 * Math.abs(mv) : .55 + mv * .3));
                float edgeFade = (float) Math.min(1, Math.min(i, n - 1 - i) / (n * .12));
                float top = h - h * v, x = i * step + (step - bw) / 2;
                bar.setShader(new LinearGradient(0, top, 0, h, 0xFFFFF4E6, 0x40FFE7CC, Shader.TileMode.CLAMP));
                bar.setAlpha((int) (255 * (.35 + .65 * edgeFade)));
                c.drawRect(x, top, x + bw, h, bar);
            }
        }
    }

    // ------------------------------------------------------------------ kaydırıcı
    /** İnce çizgi kaydırıcı (ses, parlaklık); odakta sağ/sol ile değişir, düğme altın parlar. */
    static final class Slider extends View {
        interface Change { void set(float v); }
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float value;
        Change onChange;

        Slider(Context c, float v) {
            super(c);
            value = v;
            setFocusable(true);
            setClickable(true);
            setOnFocusChangeListener((x, has) -> invalidate());
        }

        void set(float v) { value = Math.max(0, Math.min(1, v)); invalidate(); }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_LEFT) {
                boolean up = code == KeyEvent.KEYCODE_DPAD_RIGHT;
                if (up ? value >= .999f : value <= .001f) return false;   // at the end: the arrow moves on to the next key
                set(value + (up ? .0667f : -.0667f));
                if (onChange != null) onChange.set(value);
                return true;
            }
            return super.onKeyDown(code, e);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cy = h / 2, kr = Ui.px(isFocused() ? 9 : 6.5f), x0 = kr, x1 = w - kr;
            float x = x0 + (x1 - x0) * value;
            p.setShadowLayer(0, 0, 0, 0);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Ui.px(3.4f));
            p.setColor(0x47FFFFFF);
            c.drawLine(x0, cy, x1, cy, p);
            p.setColor(INK);
            c.drawLine(x0, cy, x, cy, p);
            if (isFocused()) p.setShadowLayer(Ui.px(10), 0, 0, GOLD_DEEP | 0xFF000000);
            p.setColor(isFocused() ? GOLD : INK);
            c.drawCircle(x, cy, kr, p);
        }
    }

    static Slider volume(Context c) {
        AudioManager am = c.getSystemService(AudioManager.class);
        int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        Slider s = new Slider(c, am.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max);
        s.onChange = v -> am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * max), 0);
        return s;
    }

    // ------------------------------------------------------------------ 3 günlük tahmin
    /** [gün kısaltması, en yüksek sıcaklık, WMO kodu] × 3 (yarından başlayarak); hata olursa null. */
    static String[][] forecast() {
        try {
            if (Double.isNaN(Weather.lat)) return null;
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(String.format(java.util.Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=apparent_temperature,relative_humidity_2m,wind_speed_10m"
                            + "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max&forecast_days=4&timezone=auto",
                    Weather.lat, Weather.lon)).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            org.json.JSONObject all = new org.json.JSONObject(bo.toString("UTF-8"));
            org.json.JSONObject d = all.getJSONObject("daily"), cur = all.optJSONObject("current");
            org.json.JSONArray days = d.getJSONArray("time"), tmax = d.getJSONArray("temperature_2m_max"), tmin = d.getJSONArray("temperature_2m_min"),
                    code = d.getJSONArray("weather_code"), rain = d.optJSONArray("precipitation_probability_max");
            String[] names = {L.t("Paz", "Sun"), L.t("Pzt", "Mon"), L.t("Sal", "Tue"), L.t("Çar", "Wed"), L.t("Per", "Thu"), L.t("Cum", "Fri"), L.t("Cmt", "Sat")};
            // [0] bugün: {en yüksek, en düşük, hissedilen, nem, rüzgâr, yağış olasılığı}; [1..3] {gün, en yüksek, kod, en düşük}
            String[][] out = new String[4][];
            out[0] = new String[]{Math.round(tmax.getDouble(0)) + "°", Math.round(tmin.getDouble(0)) + "°",
                    cur == null ? "" : Math.round(cur.optDouble("apparent_temperature", Double.NaN)) + "°",
                    cur == null ? "" : "%" + cur.optInt("relative_humidity_2m"),
                    cur == null ? "" : Math.round(cur.optDouble("wind_speed_10m", 0)) + L.t(" km/s", " km/h"),
                    rain == null ? "" : "%" + rain.optInt(0)};
            for (int i = 1; i <= 3; i++) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.setTime(new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(days.getString(i)));
                out[i] = new String[]{i == 1 ? L.t("Yarın", "Tomorrow") : names[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1], Math.round(tmax.getDouble(i)) + "°",
                        String.valueOf(code.getInt(i)), Math.round(tmin.getDouble(i)) + "°"};
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** WMO kodu → simge. */
    static int iconFor(int code, boolean night) {
        if (code == 0) return night ? MOONCLOUD : SUNNY;
        if (code <= 2) return night ? MOONCLOUD : SUNCLOUD;
        if (code == 3 || code == 45 || code == 48) return CLOUD;
        return RAIN;
    }

    private Heykel() { }
}
