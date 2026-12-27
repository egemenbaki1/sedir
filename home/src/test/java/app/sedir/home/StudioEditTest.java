package app.sedir.home;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/** Reopening the current Studio design on the phone and previewing a received design before it is installed. */
public class StudioEditTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private ThemeDrop drop;
    private URI uri;
    private FutureTask<Void> transfer;

    private static final String JSON = "{\"format\":1,\"id\":\"studio-abc\",\"name\":\"Salonum\",\"skeleton\":\"vitrin\","
            + "\"studio\":{\"x\":20,\"y\":30,\"size\":120,\"ink\":\"#ffeedd\",\"edge\":\"left\",\"shape\":\"square\"},"
            + "\"background\":{\"type\":\"photos\",\"files\":[\"media/photo.jpg\"],\"dim\":0.3}}";

    @Before public void start() throws Exception {
        drop = new ThemeDrop((Inet4Address) InetAddress.getByName("127.0.0.1"), true);
        uri = URI.create(drop.url());
        File target = tmp.newFile();
        transfer = new FutureTask<>(() -> { try (ThemeDrop server = drop) { server.receive(target); } return null; });
    }
    @After public void stop() { drop.close(); }

    private byte[] get(String path) throws Exception {
        try (Socket socket = new Socket(uri.getHost(), uri.getPort())) {
            socket.setSoTimeout(3000);
            socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: " + uri.getAuthority() + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.shutdownOutput();
            return socket.getInputStream().readAllBytes();
        }
    }
    private static String text(byte[] b) { return new String(b, StandardCharsets.UTF_8); }

    @Test public void pageCarriesCurrentDesignWithoutBreakingOutOfScript() {
        String page = ThemeDrop.withCurrent("<script>const CURRENT=null;</script>", "{\"name\":\"</script><b>\u2028\"}");
        assertTrue(page.startsWith("<script>const CURRENT={"));
        assertFalse(page.contains("</script><b>"));
        assertFalse(page.contains("\u2028"));
        assertTrue(page.contains("\\u003c/script>"));
        assertEquals("<script>const CURRENT=null;</script>", ThemeDrop.withCurrent("<script>const CURRENT=null;</script>", null));
    }

    @Test public void servesCurrentPhotoReadOnly() throws Exception {
        File photo = tmp.newFile("photo.jpg");
        Files.write(photo.toPath(), new byte[]{(byte)0xff,(byte)0xd8,1,2,3});
        drop.currentPhoto = photo;
        new Thread(transfer).start();
        String reply = text(get(uri.getPath() + "/photo.jpg"));
        assertTrue(reply.startsWith("HTTP/1.1 200 OK"));
        assertTrue(reply.contains("Content-Type: image/jpeg"));
        assertTrue(reply.contains("Content-Length: 5\r\n"));
        assertTrue(text(get("/other/photo.jpg")).contains("403 Forbidden"));
        assertFalse("a photo request must not end the session", transfer.isDone());
    }

    @Test public void noPhotoWhenNotEditing() throws Exception {
        new Thread(transfer).start();
        assertTrue(text(get(uri.getPath() + "/photo.jpg")).contains("404 Not Found"));
        assertFalse(transfer.isDone());
    }

    @Test public void peekReadsNameAndPhotoWithoutInstalling() throws Exception {
        File zip = tmp.newFile("in.sedirtema");
        byte[] jpeg = {(byte)0xff,(byte)0xd8,9,9};
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
            z.putNextEntry(new ZipEntry("theme.json")); z.write(JSON.getBytes(StandardCharsets.UTF_8)); z.closeEntry();
            z.putNextEntry(new ZipEntry("media/photo.jpg")); z.write(jpeg); z.closeEntry();
        }
        ThemePacks.Peek p = ThemePacks.peek(zip);
        assertEquals("studio-abc", p.pack.id);
        assertEquals("Salonum", p.pack.nameTr);
        assertArrayEquals(jpeg, p.image);
        assertTrue(zip.isFile());
    }

    @Test public void peekWithoutPhotoAndRejectsBrokenFile() throws Exception {
        File zip = tmp.newFile("c.sedirtema");
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
            z.putNextEntry(new ZipEntry("theme.json"));
            z.write("{\"format\":1,\"id\":\"studio-c\",\"name\":\"Renk\",\"skeleton\":\"vitrin\"}".getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        assertNull(ThemePacks.peek(zip).image);
        File bad = tmp.newFile("bad.sedirtema");
        Files.write(bad.toPath(), new byte[]{1,2,3});
        assertThrows(ThemePack.ThemeError.class, () -> ThemePacks.peek(bad));
    }
}
