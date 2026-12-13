package app.sedir.home;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.widget.Toast;

import java.io.InputStream;

/**
 * Protected receiver for {@code .sedirtema} packages sent via Zapla TV.
 * Protected by the shared signature permission {@code com.zapla.tv.permission.SHARE} and an explicit
 * caller package check so only the genuine Zapla TV app can install a theme.
 */
public class ThemeTransfer extends ContentProvider {
    static final String AUTHORITY = "app.sedir.home.theme";
    static final String METHOD_INSTALL = "install";
    static final String EXTRA_ZIP = "zip";
    static volatile String pendingThemeId;

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();

    @Override public boolean onCreate() { return true; }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context c = getContext();
        if (c == null) return err("Sedir is not ready");

        if (!Policy.isAllowedCaller(getCallingPackage())) {
            Log.w("SedirHome", "theme transfer rejected caller: " + getCallingPackage());
            return err("only Zapla TV may send themes");
        }
        if ("alarm-song".equals(method)) {
            String id = extras == null ? "" : extras.getString("id", "");
            String q = extras == null ? "" : extras.getString("query", "").trim();
            if (!(id.matches("[a-zA-Z0-9_-]{11}") && q.isEmpty() ||
                    id.isEmpty() && !q.isEmpty() && q.length() <= 120)) return err("invalid song");
            c.getSharedPreferences("alarmAudio", 0).edit().putString("id", id)
                    .putString("query", q).putBoolean("music", extras.getBoolean("music")).apply();
            showToast(c, L.t("Alarm için alındı · Yeni alarm → Telefondan seç", "Received · New alarm → From phone"), true);
            Bundle reply = new Bundle();
            reply.putBoolean("ok", true);
            return reply;
        }
        if (!METHOD_INSTALL.equals(method)) return err("unknown method");
        @SuppressWarnings("deprecation")
        Object raw = extras == null ? null : extras.getParcelable(EXTRA_ZIP);
        ParcelFileDescriptor pfd = raw instanceof ParcelFileDescriptor ? (ParcelFileDescriptor) raw : null;
        if (pfd == null) return err("theme file is missing");

        try {
            String sizeErr = Policy.checkDeclaredSize(pfd.getStatSize());
            if (sizeErr != null) {
                try { pfd.close(); } catch (Exception ignored) { }
                showToast(c, L.t("Tema yüklenemedi: ", "Theme install failed: ") + sizeErr, true);
                return err(sizeErr);
            }
            ThemePack p;
            synchronized (LOCK) {
                try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(pfd)) {
                    p = ThemePacks.importZip(c, in);
                }
            }
            c.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
                    .putString("theme_id", p.id).putInt("wall", -1).apply();
            pendingThemeId = p.id;
            MainActivity a = MainActivity.live();
            if (a != null && !a.isFinishing()) a.applyImportedTheme(p.id);
            showToast(c, L.t("Tema kuruldu: ", "Theme installed: ") + p.name(), false);
            Bundle out = new Bundle();
            out.putBoolean("ok", true);
            out.putString("id", p.id);
            out.putString("name", p.name());
            return out;
        } catch (ThemePack.ThemeError e) {
            Log.w("SedirHome", "theme import rejected: " + e.getMessage());
            showToast(c, L.t("Tema yüklenemedi: ", "Theme install failed: ") + e.getMessage(), true);
            return err(e.getMessage());
        } catch (Exception e) {
            Log.w("SedirHome", "theme import error", e);
            String msg = e.getMessage() != null ? e.getMessage() : "theme install failed";
            showToast(c, L.t("Tema yüklenemedi: ", "Theme install failed: ") + msg, true);
            return err(msg);
        }
    }

    private static void showToast(Context c, String msg, boolean longLen) {
        Context app = c.getApplicationContext();
        UI.post(() -> Toast.makeText(app, msg, longLen ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show());
    }

    private static Bundle err(String message) {
        Bundle b = new Bundle();
        b.putBoolean("ok", false);
        b.putString("error", message == null ? "theme install failed" : message);
        return b;
    }

    /** Pure policy checks kept separate so JUnit tests run without Android framework stubs. */
    static final class Policy {
        static final String ZAPLA_TV_PKG = CastLink.PKG;

        private Policy() { }

        static boolean isAllowedCaller(String pkg) {
            return ZAPLA_TV_PKG.equals(pkg);
        }

        static String checkDeclaredSize(long bytes) {
            if (bytes > ThemePacks.MAX_TOTAL) return "the theme is bigger than 30 MB";
            return null;
        }
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
