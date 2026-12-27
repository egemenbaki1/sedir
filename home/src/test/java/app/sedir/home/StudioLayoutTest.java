package app.sedir.home;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONArray;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/** Studio beta11: pixel positions anywhere on the 1920×1080 canvas, wider limits and the bundled font catalog. */
public class StudioLayoutTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static ThemePack.Studio studio(String json) throws Exception {
        return ThemePack.parse("{\"format\":1,\"id\":\"studio-t\",\"name\":\"T\",\"skeleton\":\"vitrin\",\"studio\":" + json + "}", f -> false).studio;
    }

    @Test public void legacyPacksKeepTheirLayout() throws Exception {
        ThemePack.Studio s = studio("{\"x\":50,\"y\":40,\"size\":142,\"edge\":\"left\",\"shape\":\"square\"}");
        assertEquals(522 + 8.76f * 50, s.clockX, .01f);
        assertEquals(198 + 2.18f * 40, s.clockY, .01f);
        assertEquals("center", s.clockAlign);
        assertEquals(142, s.size);
        assertEquals(s.clockY + 142 * 1.16f, s.dateY, .01f);
        assertEquals(30, s.dateSize);
        assertEquals("left", s.edge);
        assertEquals(44, s.dockMargin);
        assertEquals(92, s.dockGap);
        assertEquals("center", s.dockAlong);
        assertTrue(s.appsShow);
        assertEquals(730, s.appsY, .01f);
    }

    @Test public void everyPixelAndFlushEdges() throws Exception {
        ThemePack.Studio s = studio("{\"clock\":{\"x\":0,\"y\":1080,\"size\":640,\"align\":\"left\",\"spacing\":-20,\"shadow\":0},"
                + "\"date\":{\"x\":1920,\"y\":0,\"size\":200,\"align\":\"right\",\"font\":\"bebasneue\",\"ink\":\"#ff0000\",\"caps\":true},"
                + "\"dock\":{\"edge\":\"right\",\"align\":\"end\",\"margin\":0,\"shift\":-40,\"gap\":60,\"scale\":250,\"labels\":false},"
                + "\"apps\":{\"show\":false,\"x\":3,\"y\":5,\"align\":\"left\"}}");
        assertEquals(0, s.clockX, 0);
        assertEquals(1080, s.clockY, 0);
        assertEquals(640, s.size);
        assertEquals("left", s.clockAlign);
        assertEquals(-20, s.clockSpacing);
        assertEquals(0, s.shadow);
        assertEquals(1920, s.dateX, 0);
        assertEquals("right", s.dateAlign);
        assertEquals("bebasneue", s.dateFont);
        assertEquals(0xffff0000, s.dateInk);
        assertTrue(s.dateCaps);
        assertEquals("right", s.edge);
        assertEquals("end", s.dockAlong);
        assertEquals(0, s.dockMargin);
        assertEquals(-40, s.dockShift);
        assertEquals(250, s.dockScale);
        assertFalse(s.dockLabels);
        assertFalse(s.appsShow);
    }

    @Test public void outOfRangeValuesAreClamped() throws Exception {
        ThemePack.Studio s = studio("{\"clock\":{\"x\":-50,\"y\":99999,\"size\":5000},\"dock\":{\"margin\":-5,\"scale\":9}}");
        assertEquals(0, s.clockX, 0);
        assertEquals(1080, s.clockY, 0);
        assertEquals(640, s.size);
        assertEquals(0, s.dockMargin);
        assertEquals(40, s.dockScale);
    }

    @Test public void rejectsUnknownFontAndAlignment() {
        assertThrows(ThemePack.ThemeError.class, () -> studio("{\"date\":{\"font\":\"comic\"}}"));
        assertThrows(ThemePack.ThemeError.class, () -> studio("{\"clock\":{\"align\":\"middle\"}}"));
        assertThrows(ThemePack.ThemeError.class, () -> studio("{\"dock\":{\"align\":\"middle\"}}"));
    }

    @Test public void catalogMatchesBundledFonts() throws Exception {
        File dir = new File("src/main/assets/fonts");
        JSONArray cat = new JSONArray(new String(Files.readAllBytes(new File(dir, "catalog.json").toPath()), StandardCharsets.UTF_8));
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < cat.length(); i++) {
            String id = cat.getJSONObject(i).getString("id");
            ids.add(id);
            assertTrue(id + ".ttf", new File(dir, id + ".ttf").isFile());
            assertTrue(id + " licence", new File(dir, id + "-OFL.txt").isFile() || new File(dir, id + "-LICENSE.txt").isFile()
                    || Arrays.asList("outfit", "manrope", "spacegrotesk", "jetbrainsmono", "cormorant", "greatvibes").contains(id));
            assertFalse(cat.getJSONObject(i).getString("name").isEmpty());
        }
        assertEquals(Arrays.asList(ThemePack.BUILT_IN_FONTS), ids);
        assertTrue(ids.size() >= 60);
        assertEquals(new HashSet<>(ids).size(), ids.size());
    }

    @Test public void fontCatalogInjectionCannotCloseScript() {
        String page = ThemeDrop.withFonts("<script>const FONTS=[];</script>", "[{\"id\":\"a\",\"name\":\"</script>\"}]\n");
        assertFalse(page.contains("</script>\""));
        assertTrue(page.startsWith("<script>const FONTS=[{"));
    }

    @Test public void servesFontsInParallelWithAnIdlePreconnect() throws Exception {
        ThemeDrop drop = new ThemeDrop((Inet4Address) InetAddress.getByName("127.0.0.1"), true);
        URI uri = URI.create(drop.url());
        drop.fonts = id -> "inter".equals(id) ? new byte[]{0, 1, 0, 0, 7} : null;
        File target = tmp.newFile();
        FutureTask<Void> transfer = new FutureTask<>(() -> { try (ThemeDrop server = drop) { server.receive(target); } return null; });
        new Thread(transfer).start();
        try (Socket idle = new Socket(uri.getHost(), uri.getPort())) {   // a browser preconnect that never speaks
            ExecutorService pool = Executors.newFixedThreadPool(4);
            List<Future<String>> replies = new ArrayList<>();
            for (int i = 0; i < 4; i++) replies.add(pool.submit(() -> get(uri, uri.getPath() + "/font/inter.ttf")));
            for (Future<String> r : replies) {
                String reply = r.get(3, TimeUnit.SECONDS);
                assertTrue(reply.startsWith("HTTP/1.1 200 OK"));
                assertTrue(reply.contains("Content-Type: font/ttf"));
            }
            assertTrue(get(uri, uri.getPath() + "/font/comic.ttf").contains("404 Not Found"));
            assertTrue(get(uri, uri.getPath() + "/font/../x.ttf").contains("404 Not Found"));
            pool.shutdownNow();
        } finally { drop.close(); }
        assertThrows(ExecutionException.class, () -> transfer.get(3, TimeUnit.SECONDS));
    }

    private static String get(URI uri, String path) throws IOException {
        try (Socket socket = new Socket(uri.getHost(), uri.getPort())) {
            socket.setSoTimeout(3000);
            socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: " + uri.getAuthority() + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.shutdownOutput();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
