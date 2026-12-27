package app.sedir.home;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Finds theme packs: built-in ones in assets/themes/<id>/, imported ones in files/themes/<id>/.
 * Built-in packs may also point at the shared wallpapers and loops (media/walls/…, media/loops/…)
 * so the APK doesn't carry the same photo twice.
 */
final class ThemePacks {
    static final long MAX_TOTAL = 30_000_000L, MAX_VIDEO = 20_000_000L;
    static final int MAX_ZIP_ENTRIES = 512;
    static final String DEFAULT_ID = "heykel";
    static final String[] BUILT_IN = {"heykel", "kokpit", "sinema", "safak", "depo", "caz", "pikap", "kaset", "lazer", "disko", "moduler", "flyer", "anadolu", "reaktor", "fragman", "teras", "moai", "tekillik", "sinaps", "kolay", "kobalt", "kizil-kum"};

    private static List<ThemePack> cache;

    static synchronized List<ThemePack> all(Context c) {
        if (cache != null) return cache;
        List<ThemePack> out = new ArrayList<>();
        for (String id : BUILT_IN) {
            try {
                ThemePack p = ThemePack.parse(asset(c, "themes/" + id + "/theme.json"), f -> assetExists(c, builtInPath(id, f)));
                p.root = "themes/" + id;
                p.builtIn = true;
                out.add(p);
            } catch (Exception e) {
                android.util.Log.e("SedirHome", "built-in theme " + id + " is broken", e);
            }
        }
        File[] dirs = dir(c).listFiles();
        if (dirs != null) for (File d : dirs) {
            if (!d.isDirectory() || d.getName().startsWith(".")) continue;
            try {
                ThemePack p = ThemePack.parse(read(new File(d, "theme.json")), f -> new File(d, f).isFile());
                if (isBuiltIn(p.id)) continue;
                p.root = d.getAbsolutePath();
                out.add(p);
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "imported theme " + d.getName() + " skipped: " + e.getMessage());
            }
        }
        return cache = out;
    }

    static synchronized void invalidate() { cache = null; }

    /** Loads a validated Format 2 folder for Stage 1b benchmarking without opening runtime zip import yet. */
    static ThemePack loadStage1bPreview(File dir) throws Exception {
        ThemePack p = ThemePack.parse(read(new File(dir, "theme.json")), f -> new File(dir, f).isFile(), true);
        p.root = dir.getAbsolutePath();
        checkMediaAssets(dir, p);
        return p;
    }

    /** The pack with this id, or the default one. */
    static ThemePack get(Context c, String id) {
        List<ThemePack> a = all(c);
        for (ThemePack p : a) if (p.id.equals(id)) return p;
        for (ThemePack p : a) if (p.id.equals(DEFAULT_ID)) return p;
        return a.get(0);
    }

    /** Returns the pack index, or -1 if no loaded pack matches {@code id}. */
    static int findIndex(Context c, String id) {
        if (id == null || id.isEmpty()) return -1;
        List<ThemePack> a = all(c);
        for (int i = 0; i < a.size(); i++) if (a.get(i).id.equals(id)) return i;
        return -1;
    }

    static int indexOf(Context c, String id) {
        int i = findIndex(c, id);
        return i >= 0 ? i : 0;
    }

    /** v1 theme index (Theme.ALL order) → the v2 theme closest to it. */
    static String migrate(int oldIndex) {
        String[] map = {
                "sinema",   // 0 Sinema
                "sinema",   // 1 Gece
                "heykel",   // 2 Şerit
                "kokpit",   // 3 Pencere
                "sinema",   // 4 Dergi
                "heykel",   // 5 Vitrin
                "kokpit",   // 6 Pano
                "heykel",   // 7 Cam
                "heykel",   // 8 Konsol
                "kokpit",   // 9 Kokpit
                "kokpit",   // 10 Nokta
                "sinema",   // 11 Salon
                "kokpit",   // 12 Evim
                "heykel",   // 13 Afiş
                "kokpit",   // 14 Terminal
                "kokpit",   // 15 Braun
        };
        return oldIndex >= 0 && oldIndex < map.length ? map[oldIndex] : DEFAULT_ID;
    }

    static boolean isBuiltIn(String id) {
        for (String b : BUILT_IN) if (b.equals(id)) return true;
        return false;
    }

    static InputStream open(Context c, ThemePack p, String media) throws IOException {
        if (p.builtIn) return c.getAssets().open(builtInPath(p.id, media));
        return new FileInputStream(new File(p.root, media));
    }

    /** A file path for media players that want one; built-in media is copied to the cache once. */
    static File file(Context c, ThemePack p, String media) throws IOException {
        if (!p.builtIn) return new File(p.root, media);
        // Named after this install, so an update that brings new media never plays an old copy.
        final String mark = "-" + installStamp(c) + "-";
        File f = new File(c.getCacheDir(), "theme-" + p.id + mark + media.replace('/', '_'));
        File[] old = c.getCacheDir().listFiles((d, n) -> n.startsWith("theme-") && !n.contains(mark));
        if (old != null) for (File o : old) o.delete();   // copies from an earlier install
        if (!f.isFile()) {
            File tmp = new File(f.getPath() + ".part");
            try (InputStream in = open(c, p, media); FileOutputStream out = new FileOutputStream(tmp)) { copy(in, out); }
            if (!tmp.renameTo(f)) throw new IOException("cache rename failed");
        }
        return f;
    }

    /** The 4K variant of a theme video when this TV can show it and the pack has one; otherwise the video itself. */
    static String bestVideo(Context c, ThemePack p, String media) {
        String uhd = Quality.uhdName(media);
        if (uhd == null || !Quality.uhdVideo(c)) return media;
        if (!p.builtIn) return new File(p.root, uhd).isFile() ? uhd : media;
        try (InputStream in = c.getAssets().open(builtInPath(p.id, uhd))) { return uhd; }
        catch (IOException e) { return media; }
    }

    private static String installStamp(Context c) {
        try { return Long.toString(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime, 36); }
        catch (Exception e) { return "0"; }
    }

    static String builtInPath(String id, String media) {
        if (media.startsWith("media/walls/")) return "walls/" + media.substring(12);
        if (media.startsWith("media/loops/")) return "loops/" + media.substring(12);
        if (media.startsWith("media/fonts/")) return "fonts/" + media.substring(12);
        return "themes/" + id + "/" + media;
    }

    // ------------------------------------------------------------------ import

    /** Installs a .sedirtema (zip). The current theme is untouched if anything is wrong. */
    static ThemePack importZip(Context c, InputStream zip) throws ThemePack.ThemeError {
        return importZip(dir(c), zip);
    }

    /** importZip into this themes folder (files/themes on the TV; a temp folder in tests). */
    private static final Object IMPORT_LOCK = new Object();
    static ThemePack importZip(File themes, InputStream zip) throws ThemePack.ThemeError {
        synchronized (IMPORT_LOCK) { return unpack(themes, zip); }
    }

    private static ThemePack unpack(File themes, InputStream zip) throws ThemePack.ThemeError {
        File tmp = new File(themes, ".tmp");
        deleteTree(tmp);
        if (!tmp.mkdirs()) throw new ThemePack.ThemeError("can't write the theme folder");
        long total = 0, biggestVideo = 0;
        int entries = 0;
        try (ZipInputStream z = new ZipInputStream(zip)) {
            ZipEntry e;
            byte[] buf = new byte[16384];
            while ((e = z.getNextEntry()) != null) {
                checkEntryCount(++entries);
                String name = unzipEntryName(e.getName());
                if (name == null) continue;
                File out = new File(tmp, name);
                if (!out.getCanonicalPath().startsWith(tmp.getCanonicalPath() + File.separator))
                    throw new ThemePack.ThemeError("bad file name in the theme: " + e.getName());
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                long size = 0;
                try (FileOutputStream o = new FileOutputStream(out)) {
                    int n;
                    while ((n = z.read(buf)) > 0) {
                        size += n;
                        total += n;
                        if (total > MAX_TOTAL) throw new ThemePack.ThemeError("the theme is bigger than 30 MB");
                        o.write(buf, 0, n);
                    }
                }
                if (name.endsWith(".mp4") || name.endsWith(".webm")) biggestVideo = Math.max(biggestVideo, size);
            }
            checkSizes(total, biggestVideo);
            File json = new File(tmp, "theme.json");
            if (!json.isFile()) throw new ThemePack.ThemeError("theme.json is missing");
            ThemePack p = ThemePack.parse(read(json), f -> new File(tmp, f).isFile());
            checkMediaAssets(tmp, p);
            if (isBuiltIn(p.id)) throw new ThemePack.ThemeError("id \"" + p.id + "\" belongs to a built-in theme; pick another id");
            File dest = new File(themes, p.id);
            deleteTree(dest);
            if (!tmp.renameTo(dest)) throw new ThemePack.ThemeError("can't install the theme");
            invalidate();
            p.root = dest.getAbsolutePath();
            return p;
        } catch (IOException e) {
            throw new ThemePack.ThemeError("the theme file can't be read: " + e.getMessage());
        } finally {
            deleteTree(tmp);
        }
    }

    /** What a received .sedirtema will install, read before the user confirms. Nothing is written. */
    static final class Peek {
        final ThemePack pack;
        /** The first background photo (encoded), or null. */
        final byte[] image;
        Peek(ThemePack pack, byte[] image) { this.pack = pack; this.image = image; }
    }

    static Peek peek(File zip) throws ThemePack.ThemeError {
        java.util.Set<String> names = new java.util.HashSet<>();
        String json = null;
        try (ZipInputStream z = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry e;
            int entries = 0;
            while ((e = z.getNextEntry()) != null) {
                checkEntryCount(++entries);
                String name = unzipEntryName(e.getName());
                if (name == null) continue;
                names.add(name);
                if (name.equals("theme.json")) json = readLimited(z, 1_000_000);
            }
        } catch (IOException e) {
            throw new ThemePack.ThemeError("the theme file can't be read: " + e.getMessage());
        }
        if (json == null) throw new ThemePack.ThemeError("theme.json is missing");
        ThemePack p = ThemePack.parse(json, names::contains);
        String photo = "photos".equals(p.bg.type) && !p.bg.files.isEmpty() ? p.bg.files.get(0) : null;
        byte[] image = null;
        if (photo != null) try (ZipInputStream z = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (!photo.equals(unzipEntryName(e.getName()))) continue;
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = z.read(buf)) > 0) {
                    b.write(buf, 0, n);
                    if (b.size() > 12_000_000) throw new IOException("photo too large to preview");
                }
                image = b.toByteArray();
                break;
            }
        } catch (IOException e) {
            image = null; // The preview is optional; install still validates everything.
        }
        return new Peek(p, image);
    }

    private static String readLimited(InputStream in, int max) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
            if (b.size() > max) throw new IOException("theme.json is too large");
        }
        return b.toString("UTF-8");
    }

    /** The theme.json and first photo of an imported Studio design, so the phone can reopen it; null for other themes. */
    static String studioSource(ThemePack p) {
        if (p == null || p.builtIn || p.studio == null || p.root == null) return null;
        try { return read(new File(p.root, "theme.json")); }
        catch (IOException e) { return null; }
    }

    /**
     * Writes a Studio design made on the TV. {@code root} is the design's own folder when it already exists (its photo stays),
     * or null for a new design. The file is checked before it replaces anything.
     */
    static ThemePack saveStudio(Context c, String json, File root) throws ThemePack.ThemeError {
        return saveStudio(dir(c), json, root);
    }

    static ThemePack saveStudio(File themes, String json, File root) throws ThemePack.ThemeError {
        synchronized (IMPORT_LOCK) {
            File dest = root;
            try {
                String id;
                try { id = new org.json.JSONObject(json).optString("id"); }
                catch (org.json.JSONException e) { throw new ThemePack.ThemeError("theme.json is not valid JSON"); }
                if (!id.matches("[a-z0-9-]{2,32}") || isBuiltIn(id)) throw new ThemePack.ThemeError("can't save over this theme");
                if (dest == null) dest = new File(themes, id);
                if (!dest.getCanonicalPath().startsWith(themes.getCanonicalPath() + File.separator))
                    throw new ThemePack.ThemeError("can't save over this theme");
                File folder = dest;
                ThemePack p = ThemePack.parse(json, f -> new File(folder, f).isFile());
                if (p.studio == null) throw new ThemePack.ThemeError("not a Studio theme");
                if (!folder.isDirectory() && !folder.mkdirs()) throw new ThemePack.ThemeError("can't write the theme folder");
                File tmp = new File(folder, "theme.json.tmp");
                try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(json.getBytes("UTF-8")); o.getFD().sync(); }
                if (!tmp.renameTo(new File(folder, "theme.json"))) { tmp.delete(); throw new ThemePack.ThemeError("can't save the theme"); }
                invalidate();
                p.root = folder.getAbsolutePath();
                return p;
            } catch (IOException e) {
                throw new ThemePack.ThemeError("can't save the theme: " + e.getMessage());
            }
        }
    }

    static File studioPhoto(ThemePack p) {
        if (p == null || p.builtIn || p.studio == null || p.root == null) return null;
        if (!"photos".equals(p.bg.type) || p.bg.files.isEmpty()) return null;
        File f = new File(p.root, p.bg.files.get(0));
        return f.isFile() ? f : null;
    }

    static boolean delete(Context c, String id) {
        if (isBuiltIn(id) || !id.matches("[a-z0-9-]{2,32}")) return false;
        File d = new File(dir(c), id);
        boolean ok = d.isDirectory() && deleteTree(d);
        invalidate();
        return ok;
    }

    /** The name to extract a zip entry to, or null to skip it. Rejects anything that could leave the theme folder. */
    static String unzipEntryName(String raw) throws ThemePack.ThemeError {
        if (raw == null || raw.endsWith("/")) return null;
        if (raw.startsWith("__MACOSX/") || raw.endsWith(".DS_Store")) return null;
        if (raw.contains("\\") || raw.contains("..") || raw.startsWith("/") || raw.contains(":"))
            throw new ThemePack.ThemeError("bad file name in the theme: " + raw);
        if (!raw.equals("theme.json") && !raw.startsWith("media/"))
            throw new ThemePack.ThemeError("only theme.json and media/ are allowed in a theme, found " + raw);
        return raw;
    }

    static void checkEntryCount(int entries) throws ThemePack.ThemeError {
        if (entries > MAX_ZIP_ENTRIES)
            throw new ThemePack.ThemeError("the theme has more than " + MAX_ZIP_ENTRIES + " zip entries");
    }

    static void checkSizes(long total, long biggestVideo) throws ThemePack.ThemeError {
        if (total > MAX_TOTAL) throw new ThemePack.ThemeError("the theme is bigger than 30 MB");
        if (biggestVideo > MAX_VIDEO) throw new ThemePack.ThemeError("a video in the theme is bigger than 20 MB");
    }

    /** Enforces per-asset byte and pixel bounds on parsed format 2 graphics. */
    static void checkMediaAssets(File root, ThemePack p) throws ThemePack.ThemeError {
        if (p == null || root == null || p.format < 2) return;
        for (int i = 0; i < p.decor.size(); i++) {
            ThemePack.Decor d = p.decor.get(i);
            if (d.file != null) checkImageAsset(root, d.file, "decor[" + i + "].file", ThemePack.MAX_DECOR_BYTES, ThemePack.MAX_DECOR_W, ThemePack.MAX_DECOR_H, "1.5 MB");
        }
        if (p.icons != null) {
            for (java.util.Map.Entry<String, String> e : p.icons.apps.entrySet())
                checkImageAsset(root, e.getValue(), "icons.apps." + e.getKey(), ThemePack.MAX_ICON_BYTES, ThemePack.MAX_ICON_PX, ThemePack.MAX_ICON_PX, "128 KB");
            for (java.util.Map.Entry<String, String> e : p.icons.dock.entrySet())
                checkImageAsset(root, e.getValue(), "icons.dock." + e.getKey(), ThemePack.MAX_ICON_BYTES, ThemePack.MAX_ICON_PX, ThemePack.MAX_ICON_PX, "128 KB");
        }
        if (p.tileTexture != null)
            checkImageAsset(root, p.tileTexture, "cards.texture", 256 * 1024L, 512, 512, "256 KB");
        if (p.dockTexture != null)
            checkImageAsset(root, p.dockTexture, "cards.dockTexture", ThemePack.MAX_ICON_BYTES,
                    ThemePack.MAX_ICON_PX, ThemePack.MAX_ICON_PX, "128 KB");
        if (p.particles != null && p.particles.sprite != null)
            checkImageAsset(root, p.particles.sprite, "particles.sprite", ThemePack.MAX_ICON_BYTES, ThemePack.MAX_SPRITE_PX, ThemePack.MAX_SPRITE_PX, "128 KB");
    }

    private static void checkImageAsset(File root, String path, String field, long maxBytes, int maxW, int maxH, String limitLabel) throws ThemePack.ThemeError {
        File f = new File(root, path);
        if (f.length() > maxBytes)
            throw new ThemePack.ThemeError(field + " (" + path + ") exceeds " + limitLabel);
        try {
            int[] dims = ThemeMedia.imageDimensions(f);
            if (dims == null)
                throw new ThemePack.ThemeError(field + " (" + path + ") is not a valid image");
            if (dims[0] > maxW || dims[1] > maxH)
                throw new ThemePack.ThemeError(field + " (" + dims[0] + "x" + dims[1] + ") exceeds " + maxW + "x" + maxH + " px");
        } catch (IOException e) {
            throw new ThemePack.ThemeError(field + " (" + path + ") cannot be read: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ helpers

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "themes");
        d.mkdirs();
        return d;
    }

    private static boolean assetExists(Context c, String path) {
        try (InputStream in = c.getAssets().open(path)) { return true; }
        catch (IOException e) { return false; }
    }

    private static String asset(Context c, String path) throws IOException {
        try (InputStream in = c.getAssets().open(path)) { return readAll(in); }
    }

    private static String read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return readAll(in); }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        copy(in, b);
        return b.toString("UTF-8");
    }

    private static void copy(InputStream in, java.io.OutputStream out) throws IOException {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    private static boolean deleteTree(File f) {
        if (f.isDirectory()) { File[] k = f.listFiles(); if (k != null) for (File x : k) deleteTree(x); }
        return !f.exists() || f.delete();
    }
}
