package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Signing in to YouTube on the TV with Google's "TV and limited-input devices" flow: the TV shows a short code,
 * the user approves it on a phone at google.com/device. Read-only access (youtube.readonly) to the user's own
 * playlists. The refresh token is kept encrypted with an Android Keystore key, in its own settings file ("yt"),
 * so it is never in the settings backup, never on screen and never in the log.
 * Needs Sedir's Google client id at build time (local.properties: sedir.yt.clientId / sedir.yt.secret); a build
 * without one has no sign-in and the YouTube page stays as it was.
 */
final class YouTubeAccount {
    private YouTubeAccount() { }

    static final String SCOPE = "https://www.googleapis.com/auth/youtube.readonly";
    private static final String PREFS = "yt", REFRESH = "refresh", NAME = "name", KEY = "sedir_yt";
    /** Google's sign-in server; a debug build may point it at a stand-in on the computer for tests. */
    static volatile String oauth = "https://oauth2.googleapis.com";
    private static String access;
    private static long accessUntil;

    /** Debug builds only: a stand-in Google server is in use (MediaActivity's "ytmock"), so sign-in is offered. */
    static volatile boolean test;

    static boolean available() { return !BuildConfig.YT_CLIENT_ID.isEmpty() || test; }

    /** The code the TV shows, and how often to ask whether it was approved. */
    static final class Code {
        final String device, user, url;
        final int interval, expires;
        Code(String device, String user, String url, int interval, int expires) {
            this.device = device; this.user = user; this.url = url; this.interval = interval; this.expires = expires;
        }
    }

    static Code parseCode(JSONObject o) {
        String d = o.optString("device_code", ""), u = o.optString("user_code", "");
        if (d.isEmpty() || u.isEmpty()) return null;
        return new Code(d, u, o.optString("verification_url", o.optString("verification_uri", "https://www.google.com/device")),
                Math.max(1, o.optInt("interval", 5)), Math.max(30, o.optInt("expires_in", 1800)));
    }

    /** What a poll of the token endpoint means. */
    enum Poll { DONE, WAIT, SLOWER, DENIED, EXPIRED, FAILED }

    static Poll parsePoll(int status, JSONObject o) {
        if (status == 200 && !o.optString("access_token", "").isEmpty()) return Poll.DONE;
        switch (o.optString("error", "")) {
            case "authorization_pending": return Poll.WAIT;
            case "slow_down": return Poll.SLOWER;
            case "access_denied": return Poll.DENIED;
            case "expired_token": return Poll.EXPIRED;
            default: return Poll.FAILED;
        }
    }

    static Code start() throws Exception {
        JSONObject o = post("/device/code", "client_id=" + enc(BuildConfig.YT_CLIENT_ID) + "&scope=" + enc(SCOPE)).body;
        Code c = parseCode(o);
        if (c == null) throw new IllegalStateException("no code");
        return c;
    }

    /** One ask; on DONE the tokens are stored. */
    static Poll poll(Context ctx, Code code) throws Exception {
        Res r = post("/token", "client_id=" + enc(BuildConfig.YT_CLIENT_ID) + "&client_secret=" + enc(BuildConfig.YT_SECRET)
                + "&device_code=" + enc(code.device) + "&grant_type=" + enc("urn:ietf:params:oauth:grant-type:device_code"));
        Poll p = parsePoll(r.status, r.body);
        if (p == Poll.DONE) keep(ctx, r.body);
        return p;
    }

    static boolean signedIn(Context c) { return !prefs(c).getString(REFRESH, "").isEmpty(); }

    /** The channel name shown as "Account: name", or "" until it is read. */
    static String name(Context c) { return prefs(c).getString(NAME, ""); }
    static void setName(Context c, String n) { prefs(c).edit().putString(NAME, n == null ? "" : n).apply(); }

    /** A valid access token, refreshed when needed; null when signed out or Google refused (then signed out). */
    static synchronized String token(Context c) throws Exception {
        if (access != null && System.currentTimeMillis() < accessUntil - 60_000) return access;
        String refresh = open(prefs(c).getString(REFRESH, ""));
        if (refresh == null) return null;
        Res r = post("/token", "client_id=" + enc(BuildConfig.YT_CLIENT_ID) + "&client_secret=" + enc(BuildConfig.YT_SECRET)
                + "&refresh_token=" + enc(refresh) + "&grant_type=refresh_token");
        if (r.status == 400 || r.status == 401) { forget(c); return null; }   // revoked or expired: sign in again
        if (r.status != 200) throw new IllegalStateException("token " + r.status);
        keep(c, r.body);
        return access;
    }

    /** Signs out here and asks Google to drop the access too. */
    static void signOut(Context c) {
        String refresh = open(prefs(c).getString(REFRESH, ""));
        forget(c);
        if (refresh != null) try { post("/revoke", "token=" + enc(refresh)); } catch (Exception ignored) { }
    }

    private static synchronized void forget(Context c) {
        access = null;
        accessUntil = 0;
        prefs(c).edit().clear().apply();
    }

    private static synchronized void keep(Context c, JSONObject o) {
        access = o.optString("access_token", null);
        accessUntil = System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000;
        String refresh = o.optString("refresh_token", "");
        if (!refresh.isEmpty()) prefs(c).edit().putString(REFRESH, seal(refresh)).apply();
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    // ------------------------------------------------------------------ the refresh token, sealed with a Keystore key

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY)) return ((KeyStore.SecretKeyEntry) ks.getEntry(KEY, null)).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    private static String seal(String s) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] out = c.doFinal(s.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Exception e) { return ""; }   // no keystore: do not keep it at all
    }

    private static String open(String sealed) {
        int i = sealed == null ? -1 : sealed.indexOf(':');
        if (i <= 0) return null;
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(sealed.substring(0, i), Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(sealed.substring(i + 1), Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { return null; }
    }

    // ------------------------------------------------------------------ http

    static final class Res { final int status; final JSONObject body; Res(int s, JSONObject b) { status = s; body = b; } }

    private static Res post(String path, String form) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(oauth + path).openConnection();
        h.setConnectTimeout(6000);
        h.setReadTimeout(10000);
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        try (OutputStream out = h.getOutputStream()) { out.write(form.getBytes(StandardCharsets.UTF_8)); }
        int status = h.getResponseCode();
        InputStream in = status < 400 ? h.getInputStream() : h.getErrorStream();
        String body = "";
        if (in != null) try (InputStream s = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = s.read(buf)) > 0; ) b.write(buf, 0, n);
            body = b.toString("UTF-8");
        }
        h.disconnect();
        JSONObject o;
        try { o = body.isEmpty() ? new JSONObject() : new JSONObject(body); } catch (Exception e) { o = new JSONObject(); }
        return new Res(status, o);
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }
}
