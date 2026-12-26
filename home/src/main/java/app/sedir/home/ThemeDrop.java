package app.sedir.home;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** One foreground session. The owner closes the socket on timeout or dismissal. */
final class ThemeDrop implements Closeable {
    private final ServerSocket server;
    private final String path = "/" + UUID.randomUUID();
    private final String host;
    private final boolean tr;
    String studioPage;
    /** The photo of the Studio design being edited, served read-only at {@code path + "/photo.jpg"}; null when starting fresh. */
    volatile File currentPhoto;
    /** Bundled font bytes by id for the phone preview, or null for an unknown id. */
    volatile java.util.function.Function<String, byte[]> fonts;
    /** Adds one JPEG to the screensaver album; returns the album size, or -1 if it was not a usable photo. */
    volatile java.util.function.ToIntFunction<byte[]> album;
    static final int MAX_PHOTO = 12_000_000;
    private final java.util.Set<Socket> clients = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Object upload = new Object();
    private volatile boolean received;

    ThemeDrop(Inet4Address address, boolean tr) throws IOException {
        server = new ServerSocket(0, 16, address);
        host = address.getHostAddress() + ":" + server.getLocalPort();
        this.tr = tr;
    }

    String url() { return "http://" + host + path; }

    /** Puts the current design's theme.json into the Studio page so the phone opens it for editing. */
    static String withCurrent(String page, String json) {
        if (json == null) return page;
        String safe = json.replace("<", "\\u003c").replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        return page.replace("const CURRENT=null", "const CURRENT=" + safe);
    }

    /** Puts the bundled font catalog (assets/fonts/catalog.json) into the Studio page. */
    static String withFonts(String page, String catalog) {
        if (catalog == null) return page;
        return page.replace("const FONTS=[]", "const FONTS=" + catalog.replace("<", "\\u003c").replace("\n", ""));
    }

    @Override public void close() {
        try { server.close(); } catch (IOException ignored) {}
        for (Socket active : clients) try { active.close(); } catch (IOException ignored) {}
    }

    /**
     * Serves the page, photo and fonts to several connections at once (a browser preconnects and loads fonts in
     * parallel) and returns once one upload is stored in {@code target}.
     */
    void receive(File target) throws IOException {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(6, r -> {
            Thread t = new Thread(r, "theme-drop-conn");
            t.setDaemon(true);
            return t;
        });
        try {
            while (!server.isClosed()) {
                Socket socket;
                try { socket = server.accept(); }
                catch (SocketException e) { if (received) return; throw e; }
                clients.add(socket);
                pool.execute(() -> serve(socket, target));
            }
            if (!received) throw new IOException("Session closed");
        } finally {
            pool.shutdownNow();
        }
    }

    private void serve(Socket socket, File target) {
        try (Socket s = socket) {
            s.setSoTimeout(8000);
            if (request(s, target)) {
                received = true;
                try { server.close(); } catch (IOException ignored) {}
            }
        } catch (IOException ignored) {
            // Browsers may preconnect, time out or interrupt a transfer.
        } finally { clients.remove(socket); }
    }

    private boolean request(Socket s, File target) throws IOException {
        InputStream in = new BufferedInputStream(s.getInputStream());
        StringBuilder header = new StringBuilder();
        while (header.length() < 16384) {
            int b = in.read();
            if (b < 0) throw new EOFException();
            header.append((char)b);
            int n = header.length();
            if (b == 10 && n >= 4 && header.substring(n-4).equals("\r\n\r\n")) break;
        }
        if (header.length() >= 16384) return false;
        String[] lines = header.toString().split("\r\n");
        String length = null, authority = null, origin = null, type = null;
        for (int i = 1; i < lines.length; i++) {
            int at = lines[i].indexOf(':');
            if (at <= 0) return false;
            String key = lines[i].substring(0, at), value = lines[i].substring(at + 1).trim();
            if ("Host".equalsIgnoreCase(key)) { if (authority != null) return false; authority = value; }
            if ("Origin".equalsIgnoreCase(key)) { if (origin != null) return false; origin = value; }
            if ("Content-Type".equalsIgnoreCase(key)) type = value;
            if ("Transfer-Encoding".equalsIgnoreCase(key)) return false;
            if ("Content-Length".equalsIgnoreCase(key)) { if (length != null) return false; length = value; }
        }
        if (host.equals(authority) && lines[0].equals("GET " + path + " HTTP/1.1")) {
            reply(s, "200 OK", studioPage==null ? page() : studioPage);
            return false;
        }
        String fontPrefix = "GET " + path + "/font/";
        if (host.equals(authority) && lines[0].startsWith(fontPrefix) && lines[0].endsWith(".ttf HTTP/1.1")) {
            String id = lines[0].substring(fontPrefix.length(), lines[0].length() - ".ttf HTTP/1.1".length());
            java.util.function.Function<String, byte[]> source = fonts;
            byte[] bytes = id.matches("[a-z0-9-]{2,32}") && source != null ? source.apply(id) : null;
            if (bytes != null) reply(s, "200 OK", "font/ttf", bytes);
            else reply(s, "404 Not Found", "");
            return false;
        }
        if (host.equals(authority) && lines[0].equals("GET " + path + "/photo.jpg HTTP/1.1")) {
            File photo = currentPhoto;
            if (photo != null && photo.isFile() && photo.length() <= ThemePacks.MAX_TOTAL)
                reply(s, "200 OK", "image/jpeg", java.nio.file.Files.readAllBytes(photo.toPath()));
            else reply(s, "404 Not Found", "");
            return false;
        }
        if (host.equals(authority) && lines[0].equals("POST " + path + "/album HTTP/1.1")) {   // does not end the session
            java.util.function.ToIntFunction<byte[]> sink = album;
            if (sink == null || !("http://" + host).equals(origin) || !"image/jpeg".equalsIgnoreCase(type)) { reply(s, "403 Forbidden", ""); return false; }
            if (length == null || !length.matches("[1-9][0-9]{0,7}") || Long.parseLong(length) > MAX_PHOTO) { reply(s, "413 Content Too Large", ""); return false; }
            byte[] data = new byte[Integer.parseInt(length)];
            int at = 0;
            while (at < data.length) { int n = in.read(data, at, data.length - at); if (n < 0) throw new EOFException(); at += n; }
            int count = sink.applyAsInt(data);
            if (count < 0) reply(s, "415 Unsupported Media Type", "");
            else reply(s, "200 OK", "application/json", ("{\"count\":" + count + "}").getBytes(StandardCharsets.UTF_8));
            return false;
        }
        if (!host.equals(authority) || !lines[0].equals("POST " + path + " HTTP/1.1")
                || !("http://" + host).equals(origin) || !"application/octet-stream".equalsIgnoreCase(type)) {
            reply(s, "403 Forbidden", "");
            return false;
        }
        if (length == null || !length.matches("[1-9][0-9]{0,7}") || Long.parseLong(length) > ThemePacks.MAX_TOTAL) {
            reply(s, "413 Content Too Large", "");
            return false;
        }
        synchronized (upload) {
        if (received) { reply(s, "409 Conflict", ""); return false; }
        int remaining = Integer.parseInt(length);
        try (OutputStream out = new FileOutputStream(target)) {
            byte[] buf = new byte[16384];
            while (remaining > 0) {
                int n = in.read(buf, 0, Math.min(remaining, buf.length));
                if (n < 0) throw new EOFException();
                out.write(buf, 0, n);
                remaining -= n;
            }
        }
        received = true;
        reply(s, "202 Accepted", "");
        return true;
        }
    }

    private static void reply(Socket socket, String status, String html) throws IOException {
        reply(socket, status, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
    }

    private static void reply(Socket socket, String status, String type, byte[] body) throws IOException {
        OutputStream out = socket.getOutputStream();
        out.write(("HTTP/1.1 " + status + "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n"
                + "X-Frame-Options: DENY\r\nX-Content-Type-Options: nosniff\r\nContent-Type: " + type + "\r\nConnection: close\r\n"
                + "Content-Length: " + body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    private String page() {
        return "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><title>Sedir</title>"
             + "<style>body{background:#131417;color:#faf7ee;font:18px system-ui;margin:12vh 8%}h1{color:#f5c995}input{max-width:100%}button{display:block;padding:14px 30px;margin:32px 0;border:0;border-radius:14px;background:#f5c995;font:inherit}</style>"
             + "<h1>Sedir</h1><p>" + (tr ? "Tema dosyası seç" : "Choose a theme") + " · .sedirtema · 30 MB</p>"
             + "<input type=file id=f><button id=send>" + (tr ? "TV’ye gönder" : "Send to TV") + "</button><p id=msg></p>"
             + "<script>const btn=document.querySelector('button'),m=document.querySelector('#msg');btn.onclick=async()=>{"
             + "const x=document.querySelector('input').files[0];if(!x||!x.name.toLowerCase().endsWith('.sedirtema')||!x.size||x.size>30000000){m.textContent='"
             + (tr ? "En fazla 30 MB boyutunda bir .sedirtema seç." : "Select a .sedirtema up to 30 MB.") + "';return;}"
             + "btn.disabled=true;m.textContent='" + (tr ? "Gönderiliyor…" : "Sending…") + "';try{const r=await fetch(location.pathname,{method:'POST',headers:{'Content-Type':'application/octet-stream'},body:x});if(!r.ok)throw 0;m.textContent='"
             + (tr ? "Kurulumu TV’de onayla." : "Confirm installation on the TV.") + "';}catch(e){m.textContent='"
             + (tr ? "Aktarım başarısız. TV’den yeni kod al." : "Transfer failed. Get a new code on TV.") + "';btn.disabled=false;}}</script>";
    }
}
