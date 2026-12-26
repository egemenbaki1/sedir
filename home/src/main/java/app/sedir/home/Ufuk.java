package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * Şafak (the "ufuk" skeleton): a sky over a sea, drawn in code. {@link Sky} paints the sky and the sea with the
 * real hour's light (Gunes), the sun rising in the east and setting in the west half sunk in the sea, stars at
 * night, two slow clouds and the sun's glitter on the water. By default the sun comes to the selected app
 * (its height still follows the hour); it can also stand at its real place.
 * {@link Buoy} is an app floating on the sea as a light (no box), {@link Key} a labelled feature key of the
 * dock, {@link DayArc} the daylight arc. Everything is measured on the 1920×1080 canvas.
 * Performance (2015 TV GPU): no allocation in onDraw; shaders are made when the light changes (once a minute);
 * the only continuous motion is cheap (stars, the glitter, clouds), at most 30 fps and only while the
 * window is visible and focused.
 */
final class Ufuk {
    private Ufuk() { }

    static final int CREAM = 0xFFF7F1E8, PEACH = 0xFFFFE2C2, SUNLIT = 0xFFFFD699, GLOW = 0xFFFFBE78;

    // ------------------------------------------------------------------ line glyphs (24-unit SVG paths)
    /** A thin-line icon in 24 units, built once from SVG path data, circles and rounded rects. */
    static final class Glyph {
        final Path path = new Path();

        Glyph d(String svg) { Svg.append(path, svg); return this; }
        Glyph circle(float cx, float cy, float r) { path.addCircle(cx, cy, r, Path.Direction.CW); return this; }
        Glyph rrect(float x, float y, float w, float h, float r) { path.addRoundRect(new RectF(x, y, x + w, y + h), r, r, Path.Direction.CW); return this; }
    }

    private static final Map<String, Glyph> GLYPHS = new HashMap<>();

    /** The glyph for an app package or a feature id; null when there is none (the app's own icon is used). */
    static synchronized Glyph glyph(String key) {
        if (key == null) key = "apps";
        if (GLYPHS.isEmpty()) {
            GLYPHS.put("com.google.android.youtube.tv", new Glyph().rrect(3, 6, 18, 12, 4).d("M10 9.5l5 2.5-5 2.5z"));
            GLYPHS.put("com.google.android.youtube.tvmusic", new Glyph().circle(12, 12, 8).circle(12, 12, 3.5f).d("M11 10.5l2.5 1.5-2.5 1.5z"));
            GLYPHS.put("com.android.vending", new Glyph().d("M6 4l12 8-12 8zM6 4l8 8M6 20l8-8"));
            GLYPHS.put("com.netflix.ninja", new Glyph().d("M8 4v16M16 4v16M8 4l8 16"));
            GLYPHS.put("apps", new Glyph().rrect(4, 4, 6, 6, 1.5f).rrect(14, 4, 6, 6, 1.5f).rrect(4, 14, 6, 6, 1.5f).rrect(14, 14, 6, 6, 1.5f));
            GLYPHS.put("dim", new Glyph().d("M12 3v2M12 19v2M4.2 4.2l1.4 1.4M18.4 18.4l1.4 1.4M3 12h2M19 12h2M4.2 19.8l1.4-1.4M18.4 5.6l1.4-1.4").circle(12, 12, 4));
            GLYPHS.put("sleep", new Glyph().d("M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z"));
            GLYPHS.put("alarm", new Glyph().circle(12, 13, 7).d("M12 9.5V13l2.2 1.8M5 4L3 6M19 4l2 2"));
            GLYPHS.put("today", new Glyph().rrect(4, 5, 16, 15, 2.5f).d("M4 10h16M9 3v4M15 3v4"));
            GLYPHS.put("menu", new Glyph().d("M3 5h18M3 12h18M3 19h18"));
            GLYPHS.put("music", new Glyph().d("M9 18V6l11-2v12").circle(6, 18, 3).circle(17, 16, 3));
            GLYPHS.put("catalog", new Glyph().rrect(3, 5, 18, 12, 2).d("M10.5 8.5l4 2.5-4 2.5zM8 21h8"));
            GLYPHS.put("clean", new Glyph().d("M14.5 5.5a4 4 0 0 0-5.3 5.3L4 16l4 4 5.2-5.2a4 4 0 0 0 5.3-5.3l-2.5 2.5-2.5-.5-.5-2.5z"));
            // the Background key: a framed picture, hills and a sun
            GLYPHS.put("wall", new Glyph().rrect(3, 4, 18, 16, 2.5f).d("M3 16l5-5 4 4 3-3 6 6").circle(16, 9, 1.6f));
            GLYPHS.put("theme", new Glyph().d("M4 18h16M7 15a5 5 0 0 1 10 0M12 5v3M5.5 8.5l2 2M18.5 8.5l-2 2"));
            GLYPHS.put("settings", new Glyph().circle(12, 12, 3).d("M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"));
            GLYPHS.put("light", new Glyph().d("M9 18h6M10 21h4M12 3a6 6 0 0 0-4 10.5c.8.8 1 1.5 1 2.5h6c0-1 .2-1.7 1-2.5A6 6 0 0 0 12 3z"));
            GLYPHS.put("cast", new Glyph().d("M2 16a5 5 0 0 1 4 4M2 12a9 9 0 0 1 8 8M2 8V6a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-6"));
            GLYPHS.put("menu", new Glyph().d("M3 6h18M3 12h18M3 18h18"));
        }
        return GLYPHS.get(key);
    }

    /** Minimal SVG path reader: M L H V C A Z (absolute and relative), enough for the glyphs above. */
    static final class Svg {
        private Svg() { }

        static void append(Path p, String d) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("[MmLlHhVvCcAaZz]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?").matcher(d);
            java.util.List<String> t = new java.util.ArrayList<>();
            while (m.find()) t.add(m.group());
            float x = 0, y = 0, sx = 0, sy = 0;
            char cmd = 'M';
            int i = 0;
            while (i < t.size()) {
                String s = t.get(i);
                if (Character.isLetter(s.charAt(0))) { cmd = s.charAt(0); i++; if (cmd == 'Z' || cmd == 'z') { p.close(); x = sx; y = sy; } continue; }
                boolean rel = Character.isLowerCase(cmd);
                switch (Character.toUpperCase(cmd)) {
                    case 'M': {
                        float nx = f(t, i++), ny = f(t, i++);
                        if (rel) { nx += x; ny += y; }
                        p.moveTo(nx, ny); x = sx = nx; y = sy = ny;
                        cmd = rel ? 'l' : 'L';   // further pairs are lines
                        break;
                    }
                    case 'L': { float nx = f(t, i++), ny = f(t, i++); if (rel) { nx += x; ny += y; } p.lineTo(nx, ny); x = nx; y = ny; break; }
                    case 'H': { float nx = f(t, i++); if (rel) nx += x; p.lineTo(nx, y); x = nx; break; }
                    case 'V': { float ny = f(t, i++); if (rel) ny += y; p.lineTo(x, ny); y = ny; break; }
                    case 'C': {
                        float a = f(t, i++), b = f(t, i++), c = f(t, i++), e = f(t, i++), g = f(t, i++), h = f(t, i++);
                        if (rel) { a += x; b += y; c += x; e += y; g += x; h += y; }
                        p.cubicTo(a, b, c, e, g, h); x = g; y = h;
                        break;
                    }
                    case 'A': {
                        float rx = f(t, i++), ry = f(t, i++); i++;   // x-axis rotation: always 0 here
                        boolean large = f(t, i++) != 0, sweep = f(t, i++) != 0;
                        float nx = f(t, i++), ny = f(t, i++);
                        if (rel) { nx += x; ny += y; }
                        arc(p, x, y, rx, ry, large, sweep, nx, ny);
                        x = nx; y = ny;
                        break;
                    }
                    default: i++;
                }
            }
        }

        private static float f(java.util.List<String> t, int i) { return Float.parseFloat(t.get(i)); }

        /** SVG endpoint arc → centre form → Path.arcTo (unrotated ellipses). */
        static void arc(Path p, float x1, float y1, float rx, float ry, boolean large, boolean sweep, float x2, float y2) {
            if (rx == 0 || ry == 0) { p.lineTo(x2, y2); return; }
            rx = Math.abs(rx); ry = Math.abs(ry);
            double dx = (x1 - x2) / 2.0, dy = (y1 - y2) / 2.0;
            double lam = dx * dx / (rx * rx) + dy * dy / (ry * ry);
            if (lam > 1) { rx *= Math.sqrt(lam); ry *= Math.sqrt(lam); }
            double num = rx * rx * ry * ry - rx * rx * dy * dy - ry * ry * dx * dx, den = rx * rx * dy * dy + ry * ry * dx * dx;
            double co = (large == sweep ? -1 : 1) * Math.sqrt(Math.max(0, num / den));
            double cxp = co * rx * dy / ry, cyp = -co * ry * dx / rx;
            double cx = cxp + (x1 + x2) / 2.0, cy = cyp + (y1 + y2) / 2.0;
            double a1 = Math.atan2((dy - cyp) / ry, (dx - cxp) / rx);
            double a2 = Math.atan2((-dy - cyp) / ry, (-dx - cxp) / rx);
            double da = a2 - a1;
            if (sweep && da < 0) da += 2 * Math.PI;
            if (!sweep && da > 0) da -= 2 * Math.PI;
            p.arcTo(new RectF((float) (cx - rx), (float) (cy - ry), (float) (cx + rx), (float) (cy + ry)),
                    (float) Math.toDegrees(a1), (float) Math.toDegrees(da), false);
        }
    }

    /** Draws a glyph (24 units) into a square of {@code size} px; the scaled path is kept for re-use. */
    static final class GlyphPainter {
        private final Path scaled = new Path();
        private final Matrix m = new Matrix();
        private Glyph g;
        private float size = -1;

        void set(Glyph glyph) { g = glyph; size = -1; }

        void draw(Canvas c, float cx, float cy, float sizePx, Paint stroke) {
            if (g == null) return;
            if (sizePx != size) {
                size = sizePx;
                m.setScale(sizePx / 24f, sizePx / 24f);
                g.path.transform(m, scaled);
            }
            c.save();
            c.translate(cx - sizePx / 2f, cy - sizePx / 2f);
            c.drawPath(scaled, stroke);
            c.restore();
        }
    }

    private static Paint line(int color, float w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(w);
        p.setColor(color);
        return p;
    }

    private static int alpha(int c, float a) { return (Math.round(Math.max(0, Math.min(1, a)) * (c >>> 24)) << 24) | (c & 0x00FFFFFF); }

    // ------------------------------------------------------------------ a veil behind small words
    /** An edgeless elliptical glow filling its bounds: full {@code color} at the centre, nothing at the edge. */
    static final class Veil extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.DITHER_FLAG);
        private final android.graphics.Matrix m = new android.graphics.Matrix();
        private final int color;

        Veil(int color) {
            this.color = color;
            p.setShader(new RadialGradient(0, 0, 1, new int[]{color, color, color & 0xFFFFFF}, new float[]{0, .35f, 1}, Shader.TileMode.CLAMP));
        }

        int color() { return color; }

        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            m.setScale(b.width() / 2f, b.height() / 2f);
            m.postTranslate(b.exactCenterX(), b.exactCenterY());
            p.getShader().setLocalMatrix(m);
            c.drawRect(b, p);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    // ------------------------------------------------------------------ the sky and the sea
    static final class Sky extends View {
        private static final int STARS = 90, ROWS = 60;
        private final float[] sx = new float[STARS], sy = new float[STARS], sp = new float[STARS], sr = new float[STARS];
        private final float[][] seeds = new float[ROWS][6];
        private final Random rnd = new Random(11);
        private final Paint fill = new Paint(Paint.DITHER_FLAG), soft = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG),
                star = new Paint(Paint.ANTI_ALIAS_FLAG), glint = new Paint(Paint.DITHER_FLAG), wave = line(0x80FFD6A0, 1.5f);
        private Shader skyShader, seaShader, cloudShader;
        private final Shader sunShader, haloShader, horizonShader;
        private final Path ripple = new Path();
        // what is shown now: colours and {sun x, sun y, sun alpha, stars, warmth, sun height, path alpha}
        private int[] cols = Gunes.colours(12, 7, 17);
        private float[] v = {960, 300, 1, 0, .5f, 1, 1};
        private int cloudCol = 0x1FFFBEA0;
        // every change of light glides over 1.6 s (the sun and its halo slide, colours blend)
        private int[] fromCols, toCols;
        private float[] fromV, toV;
        private int fromCloud, toCloud;
        private long glideAt = -1;
        // the glitter on the sea: {start x at the horizon, end x, bottom half-width, length}, following its goal
        private final float[] cur = {960, 960, 120, 200};
        // the sun sits over the selected app (default) or at its real place by the hour; it glides 1.6 s
        private boolean overApp = true;
        private float appX = 960, shownX = Float.NaN, fromX, toX = Float.NaN;
        private long slideAt;
        private final android.view.animation.PathInterpolator slide = new android.view.animation.PathInterpolator(.3f, .7f, .3f, 1f);
        private long last, shuffledAt;
        private boolean active, focused = true, visible = true;
        BooleanSupplier playing = () -> false;
        private final DecelerateInterpolator ease = new DecelerateInterpolator(1.6f);
        private final Runnable frame = this::invalidate;

        Sky(Context c) {
            super(c);
            // Some virtual GPUs terminate while compiling the animated sky shaders.
            if (android.os.Build.HARDWARE.startsWith("ranchu")
                    || android.os.Build.HARDWARE.startsWith("goldfish")) setLayerType(LAYER_TYPE_SOFTWARE, null);
            Random r = new Random(7);
            for (int i = 0; i < STARS; i++) {
                sx[i] = r.nextFloat() * 1920; sy[i] = r.nextFloat() * 560; sp[i] = r.nextFloat(); sr[i] = .7f + r.nextFloat() * .7f;
            }
            for (float[] k : seeds) for (int j = 0; j < 6; j++) k[j] = rnd.nextFloat();
            star.setColor(0xFFFFFFFF);
            sunShader = new RadialGradient(0, 0, 114, new int[]{0xFFFFF3D6, 0xFFFFD08A, 0x8CFF965A, 0x00FF7850}, new float[]{0, .43f, .74f, 1}, Shader.TileMode.CLAMP);
            haloShader = new RadialGradient(0, 0, 1, new int[]{0x59FFAA6E, 0x26FF9A6A, 0x00FF785A}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
            horizonShader = new LinearGradient(0, 0, 1920, 0, new int[]{0x00FFC88C, 0xE6FFC88C, 0xFFFFE2B8, 0xE6FFC88C, 0x00FFC88C},
                    new float[]{0, .3f, .5f, .7f, 1}, Shader.TileMode.CLAMP);
            // one glitter dash: full in the middle, soft at both ends (the concept's ~2.5 px horizontal blur)
            glint.setShader(new LinearGradient(-1, 0, 1, 0, new int[]{0x00FFDEB0, 0xFFFFDEB0, 0xFFFFDEB0, 0x00FFDEB0}, new float[]{0, .14f, .86f, 1}, Shader.TileMode.CLAMP));
            build();
        }

        /** The light for an hour of the sky clock; {@code glide} slides the sun and blends the colours over 1.6 s. */
        void setHour(float h, float rise, float set, boolean glide) {
            int[] c = Gunes.colours(h, rise, set);
            float[] s = Gunes.sun(h, rise, set);
            boolean below = h < rise || h > set;
            float[] nv = {s[0], s[1], s[2], Gunes.stars(h, rise, set), Gunes.warmth(h, rise, set), Gunes.height(h, rise, set), below ? .25f : 1};
            float[] p = Gunes.phase(h, rise, set);
            int[] cc = {0x0DA0AAD2, 0x1FFFBEA0, 0x24FFFFFF, 0x1FFFBEA0};
            float pt = Math.max(0, Math.min(1, p[2]));
            int cloud = Ui.lerpColor(cc[(int) p[0]], cc[(int) p[1]], pt);
            if (glide && isAttachedToWindow()) {
                fromCols = cols.clone(); fromV = v.clone(); fromCloud = cloudCol;
                toCols = c; toV = nv; toCloud = cloud;
                glideAt = SystemClock.uptimeMillis();
                invalidate();
                return;
            }
            glideAt = -1;
            cols = c; v = nv; cloudCol = cloud;
            build();
            invalidate();
        }

        private void build() {
            skyShader = new LinearGradient(0, 0, 0, Gunes.HORIZON, new int[]{cols[0], cols[1], cols[2]}, new float[]{0, .62f, 1}, Shader.TileMode.CLAMP);
            seaShader = new LinearGradient(0, Gunes.HORIZON, 0, 1080, cols[3], cols[4], Shader.TileMode.CLAMP);
            cloudShader = new RadialGradient(0, 0, 1, new int[]{cloudCol, alpha(cloudCol, .5f), cloudCol & 0xFFFFFF}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
        }

        /** true (default): the sun comes to the selected app. false: the sun stands where the hour puts it. */
        void setOverApp(boolean on) { overApp = on; invalidate(); if (onSun != null) onSun.run(); }

        /** The selected app's centre on the canvas (from its layout position, not its animation). The dock keeps the last one. */
        void setApp(float canvasX) { boolean moved = appX != canvasX; appX = canvasX; invalidate(); if (moved && onSun != null) onSun.run(); }

        /** Runs when the sun is sent somewhere else (the words over the sky choose their colour again). */
        Runnable onSun;

        /** Where the sun is going and how it shines: {x, y, alpha, warmth} on the 1920 canvas. */
        float[] sunGoal() {
            float[] t = glideAt >= 0 && toV != null ? toV : v;
            return new float[]{overApp ? appX : t[0], t[1], t[2], t[4]};
        }

        /** Runs the gentle motion only while the home screen is in front (onResume / onPause). */
        void setActive(boolean on) { active = on; kick(); }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); focused = has; kick(); }
        @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); visible = vis == VISIBLE; kick(); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(frame); super.onDetachedFromWindow(); }

        private boolean running() { return active && focused && visible && isAttachedToWindow(); }

        private void kick() { removeCallbacks(frame); last = 0; if (running()) postInvalidateOnAnimation(); }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            float dt = last == 0 ? 16 : Math.min(200, now - last);
            last = now;
            if (glideAt >= 0) {
                float t = ease.getInterpolation(Math.min(1, (now - glideAt) / 1600f));
                for (int i = 0; i < 5; i++) cols[i] = Ui.lerpColor(fromCols[i], toCols[i], t);
                for (int i = 0; i < v.length; i++) v[i] = fromV[i] + (toV[i] - fromV[i]) * t;
                cloudCol = Ui.lerpColor(fromCloud, toCloud, t);
                build();   // only while a glide runs (1.6 s)
                if (t >= 1) glideAt = -1;
            }
            float sunY = v[1], sunA = v[2], starA = v[3], warmth = v[4], height = v[5], pathA = v[6];
            float goalX = overApp ? appX : v[0];
            if (Float.isNaN(shownX)) shownX = toX = goalX;
            if (goalX != toX) { fromX = shownX; toX = goalX; slideAt = now; }
            float st = Math.min(1, (now - slideAt) / 1600f);
            float sunX = shownX = fromX + (toX - fromX) * (st >= 1 ? 1 : slide.getInterpolation(st));
            if (st >= 1) shownX = sunX = toX;
            // the glitter lies right under the sun; its ends follow at the concept's 0.06 per 60 Hz frame
            float[] g = Gunes.glitter(height);
            float k = 1 - (float) Math.pow(.94, dt / 16.7f);
            cur[0] += (sunX - cur[0]) * k; cur[1] += (sunX - cur[1]) * k; cur[2] += (g[0] - cur[2]) * k; cur[3] += (g[1] - cur[3]) * k;
            if (now - shuffledAt > 400) {   // the water stirs: six rows re-dealt every 0.4 s
                shuffledAt = now;
                for (int n = 0; n < 6; n++) { float[] row = seeds[rnd.nextInt(ROWS)]; for (int j = 0; j < 6; j++) row[j] = rnd.nextFloat(); }
            }
            double ts = now / 1000.0;
            float s = getWidth() / 1920f;
            c.save();
            c.scale(s, s);
            // sky and sea
            fill.setShader(skyShader);
            c.drawRect(0, 0, 1920, Gunes.HORIZON, fill);
            fill.setShader(seaShader);
            c.drawRect(0, Gunes.HORIZON, 1920, 1080, fill);
            fill.setShader(null);
            // stars: slow twinkle (4 s), gone by day
            if (starA > .01f) for (int i = 0; i < STARS; i++) {
                double tw = .5 - .5 * Math.cos(2 * Math.PI * (ts / 4 + sp[i]));
                star.setAlpha(Math.round(255 * starA * (float) (1 - .8 * tw)));
                c.drawCircle(sx[i], sy[i], sr[i], star);
            }
            // the sun with its halo, half sunk at the horizon
            if (sunA > .01f) {
                c.save();
                c.clipRect(0, 0, 1920, Gunes.HORIZON);
                soft.setShader(haloShader);
                soft.setAlpha(Math.round(255 * sunA * (.45f + .55f * warmth)));
                c.save(); c.translate(sunX, sunY); c.scale(594, 297); c.drawCircle(0, 0, 1, soft); c.restore();
                soft.setShader(sunShader);
                soft.setAlpha(Math.round(255 * sunA));
                c.save(); c.translate(sunX, sunY); c.drawCircle(0, 0, 114, soft); c.restore();
                c.restore();
            }
            // two soft clouds drifting (90 s across)
            soft.setShader(cloudShader);
            soft.setAlpha(255);
            for (float[] cl : CLOUDS) {
                float x = (float) (-200 + ((ts + 90 + cl[2]) % 90.0) / 90.0 * 2400);
                c.save(); c.translate(x, cl[0]); c.scale(cl[1] / 2, 26); c.drawCircle(0, 0, 1, soft); c.restore();
                c.save(); c.translate(x + cl[1] * .18f, cl[0] - 10); c.scale(cl[1] * .28f, 22); c.drawCircle(0, 0, 1, soft); c.restore();
            }
            // horizon line
            fill.setShader(horizonShader);
            fill.setAlpha(Math.round(255 * (.3f + .7f * warmth)));
            c.drawRect(0, Gunes.HORIZON - 1, 1920, Gunes.HORIZON + 1, fill);
            fill.setAlpha(255);
            fill.setShader(null);
            // the glitter: broken lines row by row, narrow at the horizon, wider and sparser towards the viewer
            float shimmer = pathA * (.85f + .15f * (float) Math.cos(2 * Math.PI * ts / 4));
            float y = 2, gap = 5, sx0 = cur[0], ex = cur[1], b = cur[2], len = cur[3];
            for (int i = 0; i < ROWS && y < len; i++) {
                float t = y / len, cx = sx0 + (ex - sx0) * t, hw = 22 + (b - 22) * t, h = 1.4f + 1.6f * t;
                float mask = t < .55f ? 1 - .45f * t / .55f : .55f * (1 - (t - .55f) / .45f);
                float[] sd = seeds[i];
                dash(c, cx - hw * (.35f + sd[0] * .25f), hw * (.7f + sd[1] * .5f), Gunes.HORIZON + 1 + y, h, (.75f - t * .35f) * mask * shimmer);
                for (int sg = -1; sg <= 1; sg += 2) if (sd[sg < 0 ? 2 : 3] > .35f)
                    dash(c, cx + sg * hw * (.55f + sd[4] * .35f) - hw * .12f, hw * (.12f + sd[5] * .18f), Gunes.HORIZON + 1 + y, h, (.4f - t * .25f) * mask * shimmer);
                y += gap;
                gap *= 1.06f;
            }
            // music playing: slow rings on the water under the clock
            if (playing.getAsBoolean()) {
                ripple.rewind();
                double ph = ts * 1.8;
                for (int x = 0; x <= 620; x += 8) {
                    float yy = 700 + (float) (Math.sin(x / 38.0 + ph) * 3 * Math.sin(x / 620.0 * Math.PI));
                    if (x == 0) ripple.moveTo(650 + x, yy); else ripple.lineTo(650 + x, yy);
                }
                c.drawPath(ripple, wave);
            }
            c.restore();
            if (running()) postOnAnimationDelayed(frame, Motion.frameMs(33));   // ≤ 30 fps
            else if ((st < 1 || glideAt >= 0) && visible) postInvalidateOnAnimation();   // finish a slide even when idle
        }

        private static final float[][] CLOUDS = {{250, 420, -20}, {330, 300, -55}};

        private void dash(Canvas c, float x, float w, float y, float h, float a) {
            if (a <= .01f || w <= 1) return;
            glint.setAlpha(Math.round(255 * Math.min(1, a)));
            c.save();
            c.translate(x + w / 2, y);
            c.scale(w / 2, 1);
            c.drawRect(-1, 0, 1, h, glint);
            c.restore();
        }
    }

    // ------------------------------------------------------------------ an app floating on the sea
    /**
     * An app: the item itself (focus and click area, 150×170) never moves. Only the buoy (orb and icon) rises
     * 18 px; the name stays on one baseline for every app (one line, may spill 30 px either side); the reflection
     * stays on the water right under the buoy's centre and grows from its top when focused.
     */
    static final class Buoy extends View {
        static final float W = 150, H = 170, ORB = 104, CY = 52;
        final String pkg, label;
        private final GlyphPainter icon = new GlyphPainter();
        private final Paint orbOff = new Paint(Paint.ANTI_ALIAS_FLAG), orbOn = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG),
                ring = line(0x8CFFD699, 2), edge = line(0x38FFE2BE, 1), stroke = line(CREAM, 1.6f * 44 / 24f),
                name = new Paint(Paint.ANTI_ALIAS_FLAG), refl = new Paint(Paint.ANTI_ALIAS_FLAG),
                bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private Bitmap appIcon;
        private float t;   // focus 0..1
        private android.animation.ValueAnimator anim;
        Runnable onFocused;

        Buoy(Context c, String pkg, String label, Drawable ownIcon) {
            super(c);
            this.pkg = pkg;
            this.label = label;
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Glyph g = glyph(pkg);
            icon.set(g);
            if (g == null && ownIcon != null) {   // an app without a drawn glyph: its own icon, round, inside the orb
                int px = 56;
                Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                ownIcon.setBounds(0, 0, px, px);
                ownIcon.draw(new Canvas(b));
                appIcon = b;
                BitmapShader bs = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                m.setTranslate(-px / 2f, -px / 2f);
                bs.setLocalMatrix(m);
                bmp.setShader(bs);
            }
            glow.setShader(new RadialGradient(0, 0, 112, new int[]{0x33FFBE78, 0x73FFBE78, 0x30FFBE78, 0x00FFBE78}, new float[]{0, .46f, .66f, 1}, Shader.TileMode.CLAMP));
            orbOff.setShader(new RadialGradient(0, -20.8f, 89.5f, new int[]{0x29FFFFFF, 0x08FFFFFF, 0x08FFFFFF}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
            orbOn.setShader(new RadialGradient(0, -20.8f, 89.5f, new int[]{0x52FFE2B4, 0x14FFB478, 0x14FFB478}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
            // reflection lines fade inside an ellipse hanging from their top (46 × 58): full to 25 %, gone at 72 %
            RadialGradient rg = new RadialGradient(0, 0, 1, new int[]{0xE6FFDEB0, 0xE6FFDEB0, 0x00FFDEB0}, new float[]{0, .25f, .72f}, Shader.TileMode.CLAMP);
            Matrix rm = new Matrix();
            rm.setScale(46, 58);
            rg.setLocalMatrix(rm);
            refl.setShader(rg);
            name.setTypeface(Ui.sans300);
            name.setTextSize(19);
            name.setLetterSpacing(.06f);
            name.setTextAlign(Paint.Align.CENTER);
            name.setColor(CREAM);
            name.setShadowLayer(10, 0, 1, 0xD90A081E);
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = android.animation.ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(500);
                anim.setInterpolator(new android.view.animation.PathInterpolator(.2f, .8f, .2f, 1f));
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                anim.start();
                if (has && onFocused != null) onFocused.run();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W, cx = W / 2, lift = -18 * t;
            c.save();
            c.scale(s, s);
            // the reflection: on the water right under the buoy, it doesn't rise with it
            c.save();
            c.translate(cx, 106);
            c.scale(1 + .12f * t, 1 + .3f * t);
            refl.setAlpha(Math.round(255 * (.3f + .5f * t)));
            for (float y = 0; y < 58; y += 7) c.drawRect(-46, y, 46, y + 2, refl);
            c.restore();
            // the buoy: glow and ring (focus), the glass orb, its edge, the icon
            c.save();
            c.translate(cx, CY + lift);
            if (t > .01f) { glow.setAlpha(Math.round(255 * t)); c.drawCircle(0, 0, 112, glow); }
            orbOff.setAlpha(Math.round(255 * (1 - t)));
            c.drawCircle(0, 0, ORB / 2, orbOff);
            if (t > .01f) { orbOn.setAlpha(Math.round(255 * t)); c.drawCircle(0, 0, ORB / 2, orbOn); }
            edge.setColor(Ui.lerpColor(0x38FFE2BE, 0xFFFFD699, t));
            c.drawCircle(0, 0, ORB / 2 - .5f, edge);
            if (t > .01f) { ring.setAlpha(Math.round(140 * t)); c.drawCircle(0, 0, ORB / 2 + 1.5f, ring); }
            if (appIcon != null) {
                bmp.setAlpha(Math.round(255 * (.86f + .14f * t)));
                c.drawCircle(0, 0, 28, bmp);
            }
            c.restore();
            if (appIcon == null) icon.draw(c, cx, CY + lift, 44, stroke);
            // the name, fixed on one baseline above the reflection
            name.setAlpha(Math.round(255 * (.65f + .35f * t)));   // 55% measured 4.4:1 on the sea, under AA
            c.drawText(label, cx, 128 + 17, name);
            c.restore();
        }
    }

    // ------------------------------------------------------------------ a dock key
    static final class Key extends View {
        static final float W = 118, H = 84;
        final String label;
        private final GlyphPainter icon = new GlyphPainter();
        private final Heykel.Icon fallback;
        private final Paint stroke = line(PEACH, 1.5f * 30 / 24f), halo = line(GLOW, 1.5f * 30 / 24f * 3.2f), text = new Paint(Paint.ANTI_ALIAS_FLAG),
                bg = new Paint(Paint.ANTI_ALIAS_FLAG), under = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float t;
        private android.animation.ValueAnimator anim;

        Key(Context c, String id, int heykelIcon, String label) {
            super(c);
            this.label = label.toUpperCase(L.locale());
            setFocusable(true);
            setClickable(true);
            setContentDescription(label);
            Glyph g = glyph(id);
            icon.set(g);
            fallback = g == null ? new Heykel.Icon(c, heykelIcon, PEACH) : null;
            if (fallback != null) fallback.layout(0, 0, 30, 30);   // drawn by hand in onDraw, in canvas units
            text.setTypeface(Ui.sans300);
            text.setTextSize(15);
            text.setLetterSpacing(.16f);
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(PEACH);
            bg.setShader(new RadialGradient(0, 0, 1, new int[]{0x33FFBE78, 0x00FFBE78}, new float[]{0, 1}, Shader.TileMode.CLAMP));
            under.setShader(new LinearGradient(-1, 0, 1, 0, new int[]{0x00FFBE78, 0xFFFFE2B8, 0x00FFBE78}, null, Shader.TileMode.CLAMP));
            setOnFocusChangeListener((v, has) -> {
                if (anim != null) anim.cancel();
                anim = android.animation.ValueAnimator.ofFloat(t, has ? 1 : 0);
                anim.setDuration(350);
                anim.setInterpolator(new DecelerateInterpolator(2.4f));
                anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); setTranslationY(-Ui.px(6) * t); invalidate(); });
                anim.start();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / W, cx = W / 2;
            c.save();
            c.scale(s, s);
            if (t > .01f) {   // a warm light rising from the water under the key
                bg.setAlpha(Math.round(255 * t));
                c.save(); c.translate(cx, H); c.scale(W * .7f, H * .9f); c.drawCircle(0, 0, 1, bg); c.restore();
            }
            float iy = 12 + 15;
            if (fallback == null) {
                if (t > .01f) { halo.setAlpha(Math.round(60 * t)); icon.draw(c, cx, iy, 30, halo); }
                stroke.setColor(Ui.lerpColor(alpha(PEACH, .7f), SUNLIT, t));
                icon.draw(c, cx, iy, 30, stroke);
            } else {
                c.save(); c.translate(cx - 15, iy - 15); fallback.draw(c); c.restore();
            }
            text.setColor(Ui.lerpColor(PEACH, 0xFFFFE9CC, t));
            text.setAlpha(Math.round(255 * (.55f + .45f * t)));
            c.drawText(label, cx, 12 + 30 + 8 + 13, text);
            if (t > .01f) {
                under.setAlpha(Math.round(255 * t));
                c.save(); c.translate(cx, H - 4); c.scale(42 * t, 1); c.drawRect(-1, 0, 1, 2, under); c.restore();
            }
            c.restore();
        }

    }

    /** The thin light between two dock groups. */
    static View divider(Context c) {
        View d = new View(c);
        d.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00FFD6A0, 0x59FFD6A0, 0x00FFD6A0}));
        return d;
    }

    /** The light line above the dock: fades in from both ends. */
    static View dockLine(Context c) {
        View d = new View(c);
        d.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x00FFD6A0, 0x47FFD6A0, 0x47FFD6A0, 0x47FFD6A0, 0x00FFD6A0}));
        return d;
    }

    // ------------------------------------------------------------------ the daylight arc
    /** Sunrise to sunset as a dotted arc, the sun on today's spot, the two times below. 300×150 on the canvas. */
    static final class DayArc extends View {
        private final Paint arc = line(0x59FFE2C2, 1.5f), base = line(0x80FFE2C2, 1), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
                dotGlow = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), arrow = line(0xB3FFE2C2, 1.4f),
                plate = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF(10, -30, 290, 250);
        private String rise = "--:--", set = "--:--";
        private float frac = .5f;
        private boolean up = true;

        DayArc(Context c) {
            super(c);
            arc.setPathEffect(new DashPathEffect(new float[]{3, 6}, 0));
            dot.setColor(SUNLIT);
            dotGlow.setShader(new RadialGradient(0, 0, 22, new int[]{0x66FFBE78, 0x00FFBE78}, null, Shader.TileMode.CLAMP));
            text.setTypeface(Ui.sans500);   // 300 at 70% was 2.2:1 on a daylight sky
            text.setTextSize(16);
            text.setLetterSpacing(.25f);
            text.setColor(PEACH);
            // small light times on a mid-blue daylight sky were 2.2:1: a soft dusk-blue capsule behind each keeps them readable
            plate.setColor(0x9E0E1A30);
            plate.setMaskFilter(new android.graphics.BlurMaskFilter(4, android.graphics.BlurMaskFilter.Blur.NORMAL));
            setLayerType(LAYER_TYPE_SOFTWARE, null);   // the blur needs software drawing; a small, rarely redrawn view
        }

        void set(float riseH, float setH, float hour) {
            rise = Gunes.hhmm(riseH);
            set = Gunes.hhmm(setH);
            up = hour >= riseH && hour <= setH;
            frac = Gunes.dayFraction(hour, riseH, setH);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / 300f;
            c.save();
            c.scale(s, s);
            c.drawArc(oval, 180, 180, false, arc);
            c.drawLine(0, 110, 300, 110, base);
            double a = Math.PI * (1 - frac);
            float x = 150 + 140 * (float) Math.cos(a), y = up ? 110 - 140 * (float) Math.sin(a) : 110;
            c.save(); c.translate(x, y); c.drawCircle(0, 0, 22, dotGlow); c.restore();
            dot.setAlpha(up ? 255 : 130);
            c.drawCircle(x, y, 7, dot);
            float ty = 110 + 10 + 16;
            {   // the capsules first, inside the view so their soft edge is not cut
                float rw0 = text.measureText(rise), tw0 = text.measureText(set);
                c.drawRoundRect(5, ty - 19, Math.min(150, 26 + rw0 + 2), ty + 7, 13, 13, plate);
                c.drawRoundRect(Math.max(150, 290 - tw0 - 24), ty - 19, 295, ty + 7, 13, 13, plate);
            }
            // ↑ rise (left), ↓ set (right), drawn as thin arrows so no font glyph is needed
            c.drawLine(14, ty, 14, ty - 12, arrow); c.drawLine(14, ty - 12, 10, ty - 8, arrow); c.drawLine(14, ty - 12, 18, ty - 8, arrow);
            float rw = text.measureText(rise), tw = text.measureText(set);
            text.setTextAlign(Paint.Align.LEFT);
            c.drawText(rise, 26, ty, text);
            text.setTextAlign(Paint.Align.RIGHT);
            c.drawText(set, 290, ty, text);
            float ax = 290 - tw - 14;
            c.drawLine(ax, ty - 12, ax, ty, arrow); c.drawLine(ax, ty, ax - 4, ty - 4, arrow); c.drawLine(ax, ty, ax + 4, ty - 4, arrow);
            c.restore();
        }
    }
}
