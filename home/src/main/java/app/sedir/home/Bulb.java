package app.sedir.home;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.CRC32;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * S-Link (Tuya tabanlı) akıllı ampulü ev ağı içinden, internete çıkmadan yönetir (Tuya yerel protokolü 3.3).
 * Komutlar ampule özel yerel anahtarla AES-128-ECB şifrelenir; TCP 6668.
 * DP'ler: 20 açık/kapalı, 21 mod (white/colour), 22 parlaklık 10–1000, 23 renk sıcaklığı 0–1000, 24 renk HSV.
 * Ampulün adresi değişirse ağı tarayıp yeniden bulur ve hatırlar.
 */
final class Bulb {
    // Device id and local key are entered by the user (phone › Lights › Set up bulb); never hard-coded.
    static volatile String ID = "";
    private static volatile String KEY = "";
    private static int seq = 1;

    private static void load(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        ID = p.getString("bulb_id", "");
        KEY = p.getString("bulb_key", "");
    }

    /** True when a bulb id and a 16-character local key have been saved. */
    static boolean configured(Context c) {
        load(c);
        return !ID.isEmpty() && KEY.length() == 16;
    }

    private static void requireSetup(Context c) {
        if (!configured(c)) throw new IllegalStateException("bulb not set up");
    }

    private static String ip(Context c) {
        return c.getSharedPreferences("home", Context.MODE_PRIVATE).getString("bulb_ip", "");
    }

    /** Durumu okur: {"20":true,"21":"white","22":1000,...} */
    static synchronized JSONObject status(Context c) throws Exception {
        requireSetup(c);
        JSONObject p = new JSONObject();
        p.put("gwId", ID);
        p.put("devId", ID);
        p.put("uid", ID);
        p.put("t", String.valueOf(System.currentTimeMillis() / 1000));
        byte[] resp = exchange(c, 10, aes(p.toString().getBytes(StandardCharsets.UTF_8), true));
        JSONObject j = decode(resp);
        return j != null ? j.optJSONObject("dps") : null;
    }

    /** DP değerlerini gönderir, ör. {"20":true} */
    static synchronized void set(Context c, JSONObject dps) throws Exception {
        requireSetup(c);
        JSONObject p = new JSONObject();
        p.put("devId", ID);
        p.put("uid", ID);
        p.put("t", String.valueOf(System.currentTimeMillis() / 1000));
        p.put("dps", dps);
        byte[] enc = aes(p.toString().getBytes(StandardCharsets.UTF_8), true);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write("3.3".getBytes(StandardCharsets.US_ASCII));
        b.write(new byte[12]);
        b.write(enc);
        exchange(c, 7, b.toByteArray());
    }

    /** Renk: ton 0–360, doygunluk ve parlaklık 0–1000 -> "hhhhssssvvvv" */
    static String hsv(int h, int s, int v) {
        return String.format("%04x%04x%04x", h, s, v);
    }

    // ---------------------------------------------------------------- protokol
    private static byte[] exchange(Context c, int cmd, byte[] payload) throws Exception {
        String known = ip(c);
        try {
            if (known.isEmpty()) throw new IOException("bulb address unknown");
            return talk(known, cmd, payload);
        } catch (IOException e) {
            String found = discover();
            if (found == null) throw e;
            c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString("bulb_ip", found).apply();
            return talk(found, cmd, payload);
        }
    }

    private static byte[] talk(String host, int cmd, byte[] payload) throws IOException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, 6668), 1500);
            s.setSoTimeout(2500);
            OutputStream out = s.getOutputStream();
            out.write(frame(cmd, payload));
            out.flush();
            DataInputStream in = new DataInputStream(s.getInputStream());
            // yanıt: 55AA | seq | cmd | len | retcode | veri | crc | AA55
            for (int tries = 0; tries < 3; tries++) {
                int prefix = in.readInt();
                if (prefix != 0x000055AA) throw new IOException(L.t("geçersiz yanıt", "invalid reply"));
                in.readInt();
                int rcmd = in.readInt();
                int len = in.readInt();
                byte[] body = new byte[len];
                in.readFully(body);
                if (len < 12) continue;
                byte[] data = new byte[len - 12];   // retcode(4) atla, crc(4)+suffix(4) at
                System.arraycopy(body, 4, data, 0, data.length);
                if (cmd == 7) return data;          // komut: yanıt içeriği önemli değil
                if (rcmd == cmd || data.length > 0) return data;
            }
            return new byte[0];
        }
    }

    private static byte[] frame(int cmd, byte[] payload) {
        ByteBuffer b = ByteBuffer.allocate(16 + payload.length + 8);
        b.putInt(0x000055AA);
        b.putInt(seq++);
        b.putInt(cmd);
        b.putInt(payload.length + 8);
        b.put(payload);
        CRC32 crc = new CRC32();
        crc.update(b.array(), 0, 16 + payload.length);
        b.putInt((int) crc.getValue());
        b.putInt(0x0000AA55);
        return b.array();
    }

    private static JSONObject decode(byte[] data) throws Exception {
        if (data == null || data.length == 0) return null;
        int off = 0;
        if (data.length > 15 && data[0] == '3' && data[1] == '.' && data[2] == '3') off = 15;
        byte[] enc = new byte[data.length - off];
        System.arraycopy(data, off, enc, 0, enc.length);
        String txt = new String(aes(enc, false), StandardCharsets.UTF_8);
        return new JSONObject(txt);
    }

    private static byte[] aes(byte[] in, boolean encrypt) throws Exception {
        Cipher c = Cipher.getInstance("AES/ECB/PKCS5Padding");
        c.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, new SecretKeySpec(KEY.getBytes(StandardCharsets.US_ASCII), "AES"));
        return c.doFinal(in);
    }

    /** The TV's own /24 prefix, e.g. "192.168.1." (null when offline). */
    private static String subnet() {
        try {
            for (java.net.NetworkInterface n : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (java.net.InetAddress a : java.util.Collections.list(n.getInetAddresses())) {
                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) {
                        String h = a.getHostAddress();
                        return h.substring(0, h.lastIndexOf('.') + 1);
                    }
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** If the bulb's address changed: scan the local /24 for a device on 6668 that answers with our key. */
    private static String discover() {
        final String net = subnet();
        if (net == null) return null;
        ExecutorService pool = Executors.newFixedThreadPool(24);
        try {
            List<Future<String>> jobs = new ArrayList<>();
            for (int i = 2; i < 255; i++) {
                final String host = net + i;
                jobs.add(pool.submit(() -> {
                    try (Socket s = new Socket()) {
                        s.connect(new InetSocketAddress(host, 6668), 400);
                    } catch (IOException e) { return null; }
                    try {
                        JSONObject p = new JSONObject();
                        p.put("gwId", ID); p.put("devId", ID); p.put("uid", ID);
                        p.put("t", String.valueOf(System.currentTimeMillis() / 1000));
                        JSONObject j = decode(talk(host, 10, aes(p.toString().getBytes(StandardCharsets.UTF_8), true)));
                        return j != null && j.has("dps") ? host : null;
                    } catch (Exception e) { return null; }
                }));
            }
            for (Future<String> f : jobs) {
                try { String h = f.get(); if (h != null) return h; } catch (Exception ignored) { }
            }
            return null;
        } finally {
            pool.shutdownNow();
        }
    }
}
