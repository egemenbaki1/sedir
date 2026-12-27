package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Arka planlar: Wikimedia Commons'tan açık lisanslı, koyu tonlu gerçek fotoğraflar (assets/walls).
 * Fotoğraf adları, fotoğrafçılar ve lisanslar assets/walls/credits.json içinde.
 */
final class Walls {
    static String[] NAMES = new String[0];
    static String[] CREDITS = new String[0];
    static String[] FILES = new String[0];
    static int COUNT = 0;
    private static Context app;

    /** credits.json'u bir kez okur. Arka plan kullanılmadan önce çağrılmalı. */
    static synchronized void init(Context c) {
        if (app != null) return;
        app = c.getApplicationContext();
        try (InputStream in = app.getAssets().open("walls/credits.json")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            JSONArray a = new JSONArray(b.toString("UTF-8"));
            NAMES = new String[a.length()];
            CREDITS = new String[a.length()];
            FILES = new String[a.length()];
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                FILES[i] = o.optString("file");
                NAMES[i] = L.t(o.optString("name"), o.optString("en", o.optString("name")));
                CREDITS[i] = L.t("Fotoğraf: ", "Photo: ") + o.optString("artist") + " · " + o.optString("license");
            }
            COUNT = a.length();
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "arka plan listesi okunamadı", e);
        }
    }

    /** Otomatik seçim: her 2 saatte bir sıradaki fotoğraf; günden güne farklı başlar. */
    static int autoIndex(java.util.Calendar c) {
        if (COUNT == 0) return 0;
        int slot = c.get(java.util.Calendar.DAY_OF_YEAR) * 5 + c.get(java.util.Calendar.HOUR_OF_DAY) / 2;
        return slot % COUNT;
    }

    /** The largest power-of-two step that still leaves the photo at least as big as the screen it fills (4K photos on a 1080p TV: 2). */
    static int sampleFor(int w, int h, int width, int height) {
        int n = 1;
        while (w / (n * 2) >= width && h / (n * 2) >= height) n *= 2;
        return n;
    }

    /** Fotoğrafı istenen boyuta ortadan kırparak ölçekler. Dönen bitmap değiştirilebilir (karartma işlenir). */
    static Bitmap render(int index, int width, int height) {
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        if (COUNT == 0 || app == null) { out.eraseColor(0xFF0B0A0D); return out; }
        long t0 = android.os.SystemClock.uptimeMillis();
        Bitmap src = null;
        String name = "walls/" + FILES[((index % COUNT) + COUNT) % COUNT];
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = app.getAssets().open(name)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = sampleFor(o.outWidth, o.outHeight, width, height);
            o.inJustDecodeBounds = false;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream in = app.getAssets().open(name)) { src = BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "arka plan açılamadı", e);
        }
        if (src == null) { out.eraseColor(0xFF0B0A0D); return out; }
        float s = Math.max(width / (float) src.getWidth(), height / (float) src.getHeight());
        int cw = Math.round(width / s), ch = Math.round(height / s);
        int cx = (src.getWidth() - cw) / 2, cy = (src.getHeight() - ch) / 2;
        new Canvas(out).drawBitmap(src, new Rect(cx, cy, cx + cw, cy + ch), new Rect(0, 0, width, height),
                new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG));
        src.recycle();
        android.util.Log.d("SedirWalls", name + " -> " + width + "x" + height + " in " + (android.os.SystemClock.uptimeMillis() - t0) + " ms");
        return out;
    }
}
