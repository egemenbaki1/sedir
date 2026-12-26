package app.sedir.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * The screensaver's art mode: public-domain paintings from Wikimedia Commons (each checked "Public domain" there on
 * 17 Dec 2026), fetched once at the screen's width and kept on the device. A painting is shown whole, never cropped.
 */
final class Art {
    private Art() { }

    static final String PREF = "saver_art";

    /** Commons file name | title (tr) | title (en) | artist, year. */
    static final String[][] WORKS = {
            {"Van_Gogh_-_Starry_Night_-_Google_Art_Project.jpg", "Yıldızlı Gece", "The Starry Night", "Vincent van Gogh, 1889"},
            {"Tsunami_by_hokusai_19th_century.jpg", "Kanagava Açıklarında Büyük Dalga", "The Great Wave off Kanagawa", "Katsushika Hokusai, 1831"},
            {"Osman_Hamdi_Bey_-_The_Tortoise_Trainer_-_Google_Art_Project.jpg", "Kaplumbağa Terbiyecisi", "The Tortoise Trainer", "Osman Hamdi Bey, 1906"},
            {"1665_Girl_with_a_Pearl_Earring.jpg", "İnci Küpeli Kız", "Girl with a Pearl Earring", "Johannes Vermeer, 1665"},
            {"Claude_Monet_-_Water_Lilies_-_1906,_Ryerson.jpg", "Nilüferler", "Water Lilies", "Claude Monet, 1906"},
            {"Caspar_David_Friedrich_-_Wanderer_above_the_sea_of_fog.jpg", "Sis Denizi Üzerinde Gezgin", "Wanderer above the Sea of Fog", "Caspar David Friedrich, 1818"},
            {"The_Kiss_-_Gustav_Klimt_-_Google_Cultural_Institute.jpg", "Öpücük", "The Kiss", "Gustav Klimt, 1908"},
            {"Hovhannes_Aivazovsky_-_The_Ninth_Wave_-_Google_Art_Project.jpg", "Dokuzuncu Dalga", "The Ninth Wave", "Ivan Ayvazovski, 1850"},
            {"Sandro_Botticelli_-_La_nascita_di_Venere_-_Google_Art_Project_-_edited.jpg", "Venüs'ün Doğuşu", "The Birth of Venus", "Sandro Botticelli, 1485"},
            {"Claude_Monet,_Impression,_soleil_levant.jpg", "İzlenim, Gün Doğumu", "Impression, Sunrise", "Claude Monet, 1872"},
            {"Pieter_Bruegel_the_Elder_-_Hunters_in_the_Snow_(Winter)_-_Google_Art_Project.jpg", "Karda Avcılar", "Hunters in the Snow", "Pieter Bruegel, 1565"},
            {"Starry_Night_Over_the_Rhone.jpg", "Rhône Üzerinde Yıldızlı Gece", "Starry Night Over the Rhône", "Vincent van Gogh, 1888"},
            {"Johannes_Vermeer_-_Het_melkmeisje_-_Google_Art_Project.jpg", "Sütçü Kız", "The Milkmaid", "Johannes Vermeer, 1658"},
            {"Georges_Seurat_-_A_Sunday_on_La_Grande_Jatte_--_1884_-_Google_Art_Project.jpg", "La Grande Jatte Adasında Bir Pazar", "A Sunday on La Grande Jatte", "Georges Seurat, 1884"},
            {"Claude_Monet_-_Woman_with_a_Parasol_-_Madame_Monet_and_Her_Son_-_Google_Art_Project.jpg", "Şemsiyeli Kadın", "Woman with a Parasol", "Claude Monet, 1875"},
            {"Vincent_van_Gogh_-_Wheatfield_with_crows_-_Google_Art_Project.jpg", "Kargalı Buğday Tarlası", "Wheatfield with Crows", "Vincent van Gogh, 1890"},
    };

    static boolean on(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean(PREF, false); }

    static String caption(int i) {
        String[] w = WORKS[i];
        return (L.tr() ? w[1] : w[2]) + "   ·   " + w[3] + "   ·   Wikimedia Commons";
    }

    /** The painting fitted inside w×h (downloaded on first use), or null when it is not here and cannot be fetched. Call off the main thread. */
    static Bitmap render(Context c, int i, int w, int h) {
        File f = file(c, i, w);
        if (!f.exists()) {
            try { download(WORKS[i][0], w, f); } catch (Exception e) { android.util.Log.w("SedirHome", "art " + WORKS[i][0] + ": " + e); return null; }
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0) { f.delete(); return null; }
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        double fit = Math.min((double) w / o.outWidth, (double) h / o.outHeight);   // the painting's size on screen
        while (o.inSampleSize * 2 <= 1 / fit) o.inSampleSize *= 2;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private static File file(Context c, int i, int w) {
        File dir = new File(c.getFilesDir(), "art");
        dir.mkdirs();
        return new File(dir, Integer.toHexString(WORKS[i][0].hashCode()) + "-" + w + ".jpg");
    }

    private static void download(String name, int width, File out) throws Exception {
        String at = "https://commons.wikimedia.org/wiki/Special:FilePath/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20") + "?width=" + width;
        for (int hop = 0; hop < 4; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(at).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "SedirLauncher/1.1 (https://github.com/egemenbaki1/sedir)");
            int code = c.getResponseCode();
            if (code / 100 == 3) { at = new URL(new URL(at), c.getHeaderField("Location")).toString(); c.disconnect(); continue; }
            if (code != 200) throw new java.io.IOException("HTTP " + code);
            File part = new File(out.getPath() + ".part");
            try (InputStream in = c.getInputStream(); FileOutputStream os = new FileOutputStream(part)) {
                byte[] buf = new byte[16384];
                long total = 0;
                for (int n; (n = in.read(buf)) > 0; ) { os.write(buf, 0, n); if ((total += n) > 25_000_000) throw new java.io.IOException("too big"); }
            }
            if (!part.renameTo(out)) throw new java.io.IOException("rename");
            return;
        }
        throw new java.io.IOException("too many redirects");
    }
}
