package app.sedir.home;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class GalleryIndexTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private final Map<String, String[]> types = new HashMap<>(), fams = new HashMap<>();
    private final List<String> typeOrder = new ArrayList<>(), famOrder = new ArrayList<>();

    @Before public void turkish() { Locale.setDefault(new Locale("tr")); }

    private static String index(String themes) {
        return "{\"v\":1,\"labels\":{\"types\":{\"video\":[\"Video\",\"Video\"],\"minimal\":[\"Minimal\",\"Minimal\"]},"
                + "\"families\":{\"mavi\":[\"Mavi\",\"Blue\",\"#4a7bd0\"],\"sari\":[\"Sarı\",\"Yellow\",\"#e0b340\"]}},\"themes\":[" + themes + "]}";
    }

    /** A theme entry; the fields in {@code extra} replace the defaults. */
    private static String theme(String id, String source, String extra) throws Exception {
        JSONObject o = new JSONObject("{\"id\":\"" + id + "\",\"name\":{\"tr\":\"" + id + "\",\"en\":\"" + id + "\"},\"type\":\"video\",\"tone\":\"koyu\",\"source\":\""
                + source + "\",\"preview\":\"onizleme/" + id + ".webp\",\"families\":[\"mavi\"],\"colors\":[\"#102030\"],\"added\":\"2026-12-01\"}");
        JSONObject more = new JSONObject("{" + (extra.startsWith(",") ? extra.substring(1) : extra) + "}");
        for (java.util.Iterator<String> it = more.keys(); it.hasNext(); ) { String k = it.next(); o.put(k, more.get(k)); }
        return o.toString();
    }

    @Test public void readsThemesAndLabels() throws Exception {
        List<GalleryActivity.Item> list = GalleryActivity.parseIndex(new JSONObject(index(
                theme("sinema", "builtin", "") + "," + theme("kapadokya", "pack", ",\"file\":\"paketler/kapadokya.sedirtema\",\"sha256\":\""
                        + "ab".repeat(32) + "\",\"size\":1600000"))), types, typeOrder, fams, famOrder);
        assertEquals(2, list.size());
        assertEquals(new java.util.HashSet<>(List.of("video", "minimal")), new java.util.HashSet<>(typeOrder));   // the device keeps the file's order
        assertTrue(list.get(1).pack());
        assertEquals(1_600_000L, list.get(1).size);
    }

    @Test public void dropsEntriesPointingOutsideTheGallery() throws Exception {
        List<GalleryActivity.Item> list = GalleryActivity.parseIndex(new JSONObject(index(
                theme("kotu", "pack", ",\"file\":\"https://evil.example/x.sedirtema\",\"sha256\":\"" + "ab".repeat(32) + "\",\"size\":10") + ","
                        + theme("imzasiz", "pack", ",\"file\":\"paketler/imzasiz.sedirtema\",\"size\":10") + ","
                        + theme("Bad Id", "builtin", "") + ","
                        + "{\"id\":\"resim\",\"name\":\"x\",\"preview\":\"../../etc/passwd\"}")), types, typeOrder, fams, famOrder);
        assertTrue(list.isEmpty());
    }

    @Test public void filtersAndSorts() throws Exception {
        List<GalleryActivity.Item> list = GalleryActivity.parseIndex(new JSONObject(index(
                theme("bir", "builtin", "") + "," + theme("iki", "builtin", ",\"added\":\"2026-12-10\"")
                        + "," + theme("uc", "builtin", ",\"families\":[\"sari\"],\"tone\":\"acik\""))), types, typeOrder, fams, famOrder);
        Map<String, Integer> votes = new HashMap<>();
        votes.put("uc", 5);
        assertEquals("uc", GalleryActivity.visible(list, "", "", "", "pop", votes).get(0).id);
        assertEquals("iki", GalleryActivity.visible(list, "", "", "", "new", votes).get(0).id);
        assertEquals(2, GalleryActivity.visible(list, "", "mavi", "", "pop", votes).size());
        assertEquals(1, GalleryActivity.visible(list, "", "", "acik", "pop", votes).size());
        assertEquals(0, GalleryActivity.visible(list, "minimal", "", "", "pop", votes).size());
        assertEquals("bir", GalleryActivity.visible(list, "", "", "", "az", votes).get(0).id);
    }

    @Test public void downloadKeepsOnlyAnExactMatch() throws Exception {
        byte[] data = "sedir galeri".getBytes("UTF-8");
        java.net.ServerSocket server = new java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"));
        Thread serve = new Thread(() -> {   // a tiny web server that always answers with the data
            while (!server.isClosed()) try (java.net.Socket sock = server.accept()) {
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(sock.getInputStream()));
                for (String line; (line = r.readLine()) != null && !line.isEmpty(); ) { }
                java.io.OutputStream o = sock.getOutputStream();
                o.write(("HTTP/1.1 200 OK\r\nContent-Length: " + data.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                o.write(data);
                o.flush();
            } catch (java.io.IOException ignored) { }
        });
        serve.start();
        String url = "http://127.0.0.1:" + server.getLocalPort() + "/p";
        try {
        String sha = GalleryActivity.hex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
        File to = new File(tmp.getRoot(), "out.bin");
        GalleryActivity.download(url, to, data.length, sha, null);
        assertTrue(to.isFile());
        try { GalleryActivity.download(url, to, data.length, "00".repeat(32), null); fail(); }
        catch (java.io.IOException expected) { assertFalse(to.exists()); }
        try { GalleryActivity.download(url, to, data.length - 1, sha, null); fail(); }
        catch (java.io.IOException expected) { assertFalse(to.exists()); }
        } finally { server.close(); }
    }

    @Test public void zipsAThemeFolderWithoutHiddenFiles() throws Exception {
        File dir = tmp.newFolder("tema");
        Files.write(new File(dir, "theme.json").toPath(), "{}".getBytes());
        new File(dir, "media").mkdirs();
        Files.write(new File(dir, "media/a.jpg").toPath(), new byte[]{1, 2});
        Files.write(new File(dir, ".gizli").toPath(), new byte[]{1});
        List<String> names = new ArrayList<>();
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(GalleryActivity.zipFolder(dir)))) {
            for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) names.add(e.getName());
        }
        assertEquals(List.of("media/a.jpg", "theme.json"), names);
    }

    @Test public void sizesReadLikeSizes() {
        assertEquals("1 KB", GalleryActivity.sizeLabel(492, true));     // never "0.0 MB"
        assertEquals("1 KB", GalleryActivity.sizeLabel(1, true));
        assertEquals("240 KB", GalleryActivity.sizeLabel(245_760, true));
        assertEquals("1,3 MB", GalleryActivity.sizeLabel(1_363_149, true));
        assertEquals("1.3 MB", GalleryActivity.sizeLabel(1_363_149, false));
    }
}
