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
    private volatile Socket client;

    ThemeDrop(Inet4Address address, boolean tr) throws IOException {
        server = new ServerSocket(0, 2, address);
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

    @Override public void close() {
        try { server.close(); } catch (IOException ignored) {}
        Socket active = client;
        if (active != null) try { active.close(); } catch (IOException ignored) {}
    }

    void receive(File target) throws IOException {
        while (!server.isClosed()) {
            try (Socket socket = server.accept()) {
                client = socket;
                if (server.isClosed()) break;
                socket.setSoTimeout(8000);
                try {
                    if (request(socket, target)) return;
                } catch (SocketTimeoutException | EOFException ignored) {
                    // Browsers may preconnect or interrupt a transfer.
                } catch (SocketException e) {
                    if (server.isClosed()) throw e;
                } finally { client = null; }
            }
        }
        throw new IOException("Session closed");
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
        if (host.equals(authority) && lines[0].equals("GET " + path + "/photo.jpg HTTP/1.1")) {
            File photo = currentPhoto;
            if (photo != null && photo.isFile() && photo.length() <= ThemePacks.MAX_TOTAL)
                reply(s, "200 OK", "image/jpeg", java.nio.file.Files.readAllBytes(photo.toPath()));
            else reply(s, "404 Not Found", "");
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
        reply(s, "202 Accepted", "");
        return true;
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
