package app.sedir.home;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ThemeDropTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private ThemeDrop drop;
    private URI uri;
    private File file;
    private FutureTask<Void> transfer;

    @Before public void start() throws Exception {
        drop = new ThemeDrop((Inet4Address) InetAddress.getByName("127.0.0.1"), true);
        uri = URI.create(drop.url());
        file = tmp.newFile();
        transfer = new FutureTask<>(() -> { try (ThemeDrop server = drop) { server.receive(file); } return null; });
        new Thread(transfer).start();
    }
    @After public void stop() { drop.close(); }

    private String call(String line, String headers, byte[] body) throws Exception {
        try (Socket socket = new Socket(uri.getHost(), uri.getPort())) {
            socket.setSoTimeout(3000);
            OutputStream out = socket.getOutputStream();
            out.write((line + " HTTP/1.1\r\nHost: " + uri.getAuthority() + "\r\n" + headers + "\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(body);
            socket.shutdownOutput();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
    private String post(String origin, int length, byte[] bytes) throws Exception {
        return call("POST " + uri.getPath(), "Origin: " + origin + "\r\nContent-Type: application/octet-stream\r\nContent-Length: " + length + "\r\n", bytes);
    }

    private String photo(String origin, String type, byte[] bytes) throws Exception {
        return call("POST " + uri.getPath() + "/album", "Origin: " + origin + "\r\nContent-Type: " + type + "\r\nContent-Length: " + bytes.length + "\r\n", bytes);
    }

    @Test public void albumPhotosKeepTheSessionOpen() throws Exception {
        java.util.List<byte[]> got = new java.util.ArrayList<>();
        drop.album = data -> { if (data.length < 3) return -1; got.add(data); return got.size(); };
        String self = "http://" + uri.getAuthority();
        byte[] jpg = new byte[]{-1, -40, -1, 1, 2, 3};
        assertTrue(photo(self, "image/jpeg", jpg).contains("{\"count\":1}"));
        assertTrue(photo(self, "image/jpeg", jpg).contains("{\"count\":2}"));
        assertTrue(photo(self, "image/jpeg", new byte[]{1}).contains("415"));
        assertTrue(photo("http://evil.example", "image/jpeg", jpg).contains("403"));
        assertTrue(photo(self, "text/html", jpg).contains("403"));
        assertEquals(2, got.size());
        assertArrayEquals(jpg, got.get(0));
        assertFalse(transfer.isDone());   // still waiting for a theme
        assertTrue(call("GET " + uri.getPath(), "", new byte[0]).contains("200 OK"));
    }

    @Test public void albumIsClosedUntilTheTvOffersIt() throws Exception {
        assertTrue(photo("http://" + uri.getAuthority(), "image/jpeg", new byte[]{-1, -40, -1}).contains("403"));
    }

    @Test public void acceptsOneBinaryUploadAndCloses() throws Exception {
        assertTrue(call("GET " + uri.getPath(), "", new byte[0]).contains("TV’ye gönder"));
        byte[] bytes = new byte[]{80,75,0,-1,13,10,0};
        assertTrue(post("http://" + uri.getAuthority(), bytes.length, bytes).contains("202 Accepted"));
        transfer.get(3, TimeUnit.SECONDS);
        assertArrayEquals(bytes, Files.readAllBytes(file.toPath()));
        assertThrows(IOException.class, () -> call("GET " + uri.getPath(), "", new byte[0]));
    }
    @Test public void transferredPackInstallsWithRealLoader() throws Exception {
        byte[] zip = ExampleThemesTest.sedirtema(new File("../examples/themes/gece-otobani"));
        assertTrue(post("http://" + uri.getAuthority(), zip.length, zip).contains("202 Accepted"));
        transfer.get(3, TimeUnit.SECONDS);
        try (InputStream in = new FileInputStream(file)) {
            ThemePack installed = ThemePacks.importZip(tmp.newFolder("themes"), in);
            assertEquals("gece-otobani", installed.id);
            assertTrue(new File(installed.root, "theme.json").isFile());
        }
    }
    @Test public void rejectsUnknownPathAndForeignOrigin() throws Exception {
        assertTrue(call("GET /", "", new byte[0]).contains("403 Forbidden"));
        assertTrue(post("http://other.invalid", 10, new byte[0]).contains("403 Forbidden"));
        assertEquals(0, file.length());
        assertFalse(transfer.isDone());
    }
    @Test public void rejectsOversizeAndEmpty() throws Exception {
        for (int length : new int[]{0,30000001})
            assertTrue(post("http://" + uri.getAuthority(), length, new byte[0]).contains("413 Content Too Large"));
        assertFalse(transfer.isDone());
    }
    @Test public void interruptedUploadCanRetry() throws Exception {
        String origin = "http://" + uri.getAuthority();
        post(origin, 50, new byte[]{1,2});
        assertTrue(post(origin, 1, new byte[]{9}).contains("202 Accepted"));
        transfer.get(3, TimeUnit.SECONDS);
        assertArrayEquals(new byte[]{9}, Files.readAllBytes(file.toPath()));
    }
    @Test public void cancellationUnblocksReceiver() {
        drop.close();
        assertThrows(ExecutionException.class, () -> transfer.get(3, TimeUnit.SECONDS));
    }
}
