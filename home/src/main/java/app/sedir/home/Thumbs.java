package app.sedir.home;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Haber küçük görselleri: indirir, hedef boya göre küçültür, bellekte (en çok ~6 MB) tutar. */
final class Thumbs {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(6 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static final java.util.Map<String, String> PAGE_IMG = java.util.Collections.synchronizedMap(new java.util.HashMap<>());

    /** Haberin görseli; beslemede yoksa haber sayfasının kapak görselini (og:image) bulur. */
    static void load(final Hub.News n, final ImageView iv, final int wantW) {
        if (n == null) { load((String) null, iv, wantW); return; }
        if (n.img != null || n.link == null) { load(n.img, iv, wantW); return; }
        String known = PAGE_IMG.get(n.link);
        if (known != null) { n.img = known.isEmpty() ? null : known; load(n.img, iv, wantW); return; }
        final String page = n.link;
        iv.setTag(page);
        iv.setImageDrawable(null);
        POOL.execute(() -> {
            String found = ogImage(page);
            PAGE_IMG.put(page, found == null ? "" : found);
            if (found == null) return;
            n.img = found;
            UI.post(() -> { if (page.equals(iv.getTag())) load(found, iv, wantW); });
        });
    }

    private static final java.util.regex.Pattern OG = java.util.regex.Pattern.compile(
            "<meta[^>]+(?:property|name)=[\"'](?:og:image|twitter:image)[\"'][^>]*content=[\"']([^\"']+)|<meta[^>]+content=[\"']([^\"']+)[\"'][^>]*(?:property|name)=[\"'](?:og:image|twitter:image)[\"']");

    /** Sayfanın yalnız başını (en çok 160 KB) okuyup og:image adresini bulur. */
    private static String ogImage(String page) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(page).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) SedirHome");
            if (c.getResponseCode() != 200) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384];
                for (int k; (k = in.read(buf)) > 0 && out.size() < 160_000; ) {
                    out.write(buf, 0, k);
                    if (out.toString("UTF-8").contains("</head>")) break;
                }
            }
            java.util.regex.Matcher m = OG.matcher(out.toString("UTF-8"));
            if (!m.find()) return null;
            String u = (m.group(1) != null ? m.group(1) : m.group(2)).replace("&amp;", "&");
            return u.startsWith("http") ? u : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Görseli yükler; gelene kadar görünüm boş kalır (zemin rengi görünür). */
    static void load(final String url, final ImageView iv, final int wantW) {
        iv.setTag(url);
        if (url == null) { iv.setImageDrawable(null); return; }
        Bitmap hit = CACHE.get(url);
        if (hit != null) { iv.setImageBitmap(hit); return; }
        iv.setImageDrawable(null);
        POOL.execute(() -> {
            Bitmap first = fetch(url, wantW);
            final Bitmap b = first != null ? first : fetch(url, wantW);   // once more: a pooled connection the server already closed fails the first try
            if (b == null) { android.util.Log.w("SedirHome", "görsel alınamadı: " + url); return; }
            CACHE.put(url, b);
            UI.post(() -> {
                if (url.equals(iv.getTag())) {
                    iv.setAlpha(0f);
                    iv.setImageBitmap(b);
                    iv.animate().alpha(1f).setDuration(300).start();
                }
            });
        });
    }

    /** Set by callers that show pictures from other apps (content:// and android.resource:// links). */
    static volatile android.content.Context app;

    private static Bitmap fetch(String url, int wantW) {
        if (!url.startsWith("http")) return local(url, wantW);
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) SedirHome");
            String tok = MediaTokens.forUrl(url);
            if (tok != null) c.setRequestProperty("X-Plex-Token", tok);
            String auth = MediaTokens.authForUrl(url);
            if (auth != null) c.setRequestProperty("Authorization", auth);
            if (c.getResponseCode() != 200) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) > 0; ) { out.write(buf, 0, n); if (out.size() > 4_000_000) return null; }
            }
            return decode(out.toByteArray(), wantW);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** A picture another app shares through its provider or resources. */
    private static Bitmap local(String url, int wantW) {
        android.content.Context a = app;
        if (a == null) return null;
        android.net.Uri u = android.net.Uri.parse(url);
        String scheme = u.getScheme(), auth = u.getAuthority();
        // only what another app shares: never a file path, never Sedir's own provider or resources
        if (!"content".equals(scheme) && !"android.resource".equals(scheme)) return null;
        if (auth == null || auth.startsWith(a.getPackageName())) return null;
        try (InputStream in = a.getContentResolver().openInputStream(u)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) { out.write(buf, 0, n); if (out.size() > 4_000_000) return null; }
            return decode(out.toByteArray(), wantW);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap decode(byte[] data, int wantW) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        int s = 1;
        while (o.outWidth / (s * 2) >= wantW) s *= 2;
        o.inJustDecodeBounds = false;
        o.inSampleSize = s;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }
}
