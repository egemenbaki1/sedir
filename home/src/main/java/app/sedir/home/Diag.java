package app.sedir.home;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Diagnostics the user can hand over when reporting a problem: version, device, memory, the last crash and the
 * last few times Android ended the process. Nothing leaves the TV by itself; Settings › About shows the report as
 * text and as a QR code to scan with a phone. No account, network name, address, key or app list is written.
 */
final class Diag {
    private Diag() {}

    static final String FILE = "son-cokme.txt";
    /** Bytes a QR code still reads well from a phone at TV distance (about version 20, level L). */
    static final int QR_MAX = 800;

    /** Saves the crash for the report. Runs inside the crash handler: quick, never throws. */
    static void saveCrash(Context c, Thread t, Throwable e) {
        try {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String text = stamp(System.currentTimeMillis()) + "  " + version(c) + "  thread=" + t.getName() + "\n" + trim(sw.toString(), 6000);
            try (FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), FILE))) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) { }
    }

    /** The saved crash, or null. */
    static String lastCrash(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return null;
        try { return new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }
        catch (Exception e) { return null; }
    }

    /** When the saved crash happened, or 0. */
    static long lastCrashAt(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        return f.exists() ? f.lastModified() : 0;
    }

    static String version(Context c) {
        try {
            android.content.pm.PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return p.versionName + " (" + (Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode) + ")";
        } catch (Exception e) { return "?"; }
    }

    /** The whole report, plain text, English keys so anyone can read it. */
    static String report(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("Sedir ").append(version(c)).append('\n');
        b.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        b.append("Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        b.append("Screen: ").append(dm.widthPixels).append('x').append(dm.heightPixels).append(" @").append(dm.densityDpi).append("dpi\n");
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            b.append("RAM: ").append(mi.availMem >> 20).append(" / ").append(mi.totalMem >> 20).append(" MB free, heap class ")
                    .append(am.getMemoryClass()).append(" MB").append(mi.lowMemory ? ", LOW" : "").append('\n');
        }
        b.append("Storage free: ").append(c.getFilesDir().getUsableSpace() >> 20).append(" MB\n");
        b.append("Theme: ").append(Ui.pack == null ? "?" : Ui.pack.id).append('\n');
        b.append("Home app: ").append(HomeRole.isDefault(c) ? "Sedir" : "other").append('\n');
        String crash = lastCrash(c);   // before the exits: the QR keeps the top of the report
        b.append(crash == null ? "Last crash: none\n" : "Last crash: " + crash.trim() + "\n");
        String exits = exits(c);
        if (!exits.isEmpty()) b.append("Recent exits:\n").append(exits);
        return b.toString();
    }

    /** The report cut to what fits in a QR code: the crash keeps its first lines. */
    static String forQr(String report) {
        return trimBytes(report, QR_MAX);
    }

    /** The last five times the main process ended, newest first (Android 11+). */
    static String exits(Context c) {
        if (Build.VERSION.SDK_INT < 30) return "";
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return "";
        StringBuilder b = new StringBuilder();
        try {
            List<ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(null, 0, 16);
            int n = 0;
            for (ApplicationExitInfo x : list) {
                if (!c.getPackageName().equals(x.getProcessName())) continue;   // the web view's helper processes are noise
                if (++n > 5) break;
                b.append("  ").append(stamp(x.getTimestamp())).append(' ').append(reasonName(x.getReason()));
                if (x.getPss() > 0) b.append(" pss=").append(x.getPss() >> 10).append("MB");
                String d = x.getDescription();
                if (d != null && !d.isEmpty()) b.append(" (").append(trim(d, 60)).append(')');
                b.append('\n');
            }
        } catch (Exception ignored) { }
        return b.toString();
    }

    /** ApplicationExitInfo.REASON_* as a short word. */
    static String reasonName(int r) {
        switch (r) {
            case 1: return "exit";
            case 2: return "signal";
            case 3: return "low-memory";
            case 4: return "crash";
            case 5: return "native-crash";
            case 6: return "anr";
            case 7: return "init-failure";
            case 8: return "permission-change";
            case 9: return "excessive-resources";
            case 10: return "user-requested";
            case 11: return "user-stopped";
            case 12: return "dependency-died";
            case 13: return "other";
            case 14: return "freezer";
            case 15: return "package-state-change";
            case 16: return "package-updated";
            default: return "unknown";
        }
    }

    static String stamp(long t) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(t));
    }

    /** At most {@code max} characters, with "…" when cut. */
    static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, Math.max(0, max - 1)) + "…";
    }

    /** At most {@code max} UTF-8 bytes, cut at a whole line where possible, never inside a character. */
    static String trimBytes(String s, int max) {
        if (s == null) return "";
        if (s.getBytes(StandardCharsets.UTF_8).length <= max) return s;
        int bytes = 0, end = 0, lastLine = -1;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i), n = Character.charCount(cp);
            int len = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + len > max - 3) break;
            bytes += len;
            i += n;
            end = i;
            if (cp == '\n') lastLine = i;
        }
        if (lastLine > end / 2) end = lastLine;
        return s.substring(0, end) + "…";
    }
}
