package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Fotoğraf albümü (ekran koruyucu için): telefondan gönderilen fotoğraflar TV'de küçültülüp (en uzun kenar 2560 px)
 * yönleri düzeltilerek saklanır. En çok 60 fotoğraf; fazlası en eskiden silinir.
 */
final class Album {
    private Album() { }

    private static final int MAX = 60, EDGE = 2560;

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "album");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    static List<File> photos(Context c) {
        File[] f = dir(c).listFiles((d, n) -> n.endsWith(".jpg"));
        List<File> out = new ArrayList<>(f == null ? new ArrayList<>() : Arrays.asList(f));
        out.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        return out;
    }

    static int count(Context c) { return photos(c).size(); }

    /** Gönderilen görüntüyü kaydeder; görüntü değilse false. */
    static synchronized boolean add(Context c, byte[] data) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (o.outWidth < 64 || o.outHeight < 64) return false;
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= EDGE) o.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (b == null) return false;
            int rot = 0;
            try {
                android.media.ExifInterface ex = new android.media.ExifInterface(new ByteArrayInputStream(data));
                switch (ex.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    case android.media.ExifInterface.ORIENTATION_ROTATE_90: rot = 90; break;
                    case android.media.ExifInterface.ORIENTATION_ROTATE_180: rot = 180; break;
                    case android.media.ExifInterface.ORIENTATION_ROTATE_270: rot = 270; break;
                }
            } catch (Exception ignored) { }
            float scale = Math.min(1f, EDGE / (float) Math.max(b.getWidth(), b.getHeight()));
            if (rot != 0 || scale < 1f) {
                Matrix m = new Matrix();
                m.postScale(scale, scale);
                m.postRotate(rot);
                Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                if (r != b) b.recycle();
                b = r;
            }
            File f = new File(dir(c), "p_" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 88, out); }
            b.recycle();
            List<File> all = photos(c);
            for (int i = 0; i < all.size() - MAX; i++) //noinspection ResultOfMethodCallIgnored
                all.get(i).delete();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static void clear(Context c) {
        for (File f : photos(c)) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** Ekranı dolduracak şekilde (kırparak) çözülmüş fotoğraf. */
    static Bitmap render(File f, int w, int h) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }
}
