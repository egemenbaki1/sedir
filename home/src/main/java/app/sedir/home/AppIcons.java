package app.sedir.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The icon the user picked for an app ("Change icon"): its banner, a letter badge in a colour, or another app's
 * icon. Every theme's row, All apps and theme icon packs ask here first. Stored as one line per app, "pkg=choice".
 */
final class AppIcons {
    private AppIcons() { }

    static final String PREF = "app_icons";
    static final String BANNER = "banner", LETTER = "letter:", APP = "app:";
    static final int[] COLOURS = {0xFFE5484D, 0xFFF76B15, 0xFFFFC53D, 0xFF30A46C, 0xFF0090FF, 0xFF8E4EC6, 0xFF6F6E77};

    static Map<String, String> parse(String s) {
        Map<String, String> out = new LinkedHashMap<>();
        if (s == null) return out;
        for (String line : s.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String v = line.substring(eq + 1).trim();
            if (valid(v)) out.put(line.substring(0, eq).trim(), v);
        }
        return out;
    }

    static boolean valid(String v) {
        if (v == null) return false;
        if (v.equals(BANNER)) return true;
        if (v.startsWith(APP)) return v.length() > APP.length();
        if (v.startsWith(LETTER)) {
            try { int i = Integer.parseInt(v.substring(LETTER.length())); return i >= 0 && i < COLOURS.length; }
            catch (NumberFormatException e) { return false; }
        }
        return false;
    }

    /** Sets (or, with null, clears) one app's choice and returns the new stored text. */
    static String put(String stored, String pkg, String choice) {
        Map<String, String> m = parse(stored);
        if (choice == null || !valid(choice)) m.remove(pkg); else m.put(pkg, choice);
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (b.length() > 0) b.append('\n');
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        return b.toString();
    }

    /** The first letter of a label for a badge: skips spaces and symbols; "?" when there is none. */
    static String letter(String label) {
        if (label != null) for (int i = 0; i < label.length(); i++) {
            int cp = label.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) return new String(Character.toChars(cp)).toUpperCase(java.util.Locale.ROOT);
        }
        return "?";
    }

    static String choice(Context c, String pkg) {
        return parse(c.getSharedPreferences("home", Context.MODE_PRIVATE).getString(PREF, "")).get(pkg);
    }

    static boolean has(Context c, String pkg) { return pkg != null && (Folders.isRow(pkg) || choice(c, pkg) != null); }

    /** The app's TV banner (320x180), or null when it has none. */
    static Drawable banner(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i != null) {
                ResolveInfo ri = pm.resolveActivity(i, 0);
                if (ri != null) { Drawable d = ri.activityInfo.loadBanner(pm); if (d != null) return d; }
            }
            return pm.getApplicationBanner(pkg);
        } catch (Exception e) { return null; }
    }

    /** The icon to show for an app: the user's pick, else the app's own; null if the app is gone. */
    static Drawable icon(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        if (Folders.isRow(pkg)) {   // a folder on a row: up to four of its apps' icons
            java.util.List<String> in = Folders.parse(c.getSharedPreferences("home", Context.MODE_PRIVATE).getString(Folders.PREF, ""))
                    .get(pkg.substring(Folders.ROW.length()));
            java.util.List<Drawable> icons = new java.util.ArrayList<>();
            if (in != null) for (String p : in) { if (icons.size() == 4) break; Drawable d = icon(c, p); if (d != null) icons.add(d); }
            return new Mosaic(icons);
        }
        String ch = pkg == null ? null : choice(c, pkg);
        if (ch != null) {
            try {
                if (ch.equals(BANNER)) { Drawable b = banner(c, pkg); if (b != null) return b; }
                else if (ch.startsWith(APP)) return pm.getApplicationIcon(ch.substring(APP.length()));
                else if (ch.startsWith(LETTER)) {
                    String label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
                    String named = AppNames.parse(c.getSharedPreferences("home", Context.MODE_PRIVATE).getString(AppNames.PREF, "")).get(pkg);
                    return new Letter(letter(named != null ? named : label), COLOURS[Integer.parseInt(ch.substring(LETTER.length()))]);
                }
            } catch (Exception ignored) { }   // the other app was uninstalled: fall back to the app's own
        }
        try { return pkg == null ? null : pm.getApplicationIcon(pkg); } catch (Exception e) { return null; }
    }

    /** A folder: a soft rounded square holding up to four app icons in a 2x2 grid. */
    static final class Mosaic extends Drawable {
        private final java.util.List<Drawable> icons;
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Mosaic(java.util.List<Drawable> icons) { this.icons = icons; bg.setColor(0x40FFFFFF); }

        @Override public void draw(Canvas canvas) {
            r.set(getBounds());
            float rad = Math.min(r.width(), r.height()) * 0.22f;
            canvas.drawRoundRect(r, rad, rad, bg);
            float pad = r.width() * 0.12f, gap = r.width() * 0.06f;
            float cell = (Math.min(r.width(), r.height()) - 2 * pad - gap) / 2f;
            for (int i = 0; i < icons.size(); i++) {
                int x = (int) (r.left + pad + (i % 2) * (cell + gap)), y = (int) (r.top + pad + (i / 2) * (cell + gap));
                Drawable d = icons.get(i).mutate();
                d.setBounds(x, y, x + (int) cell, y + (int) cell);
                d.draw(canvas);
            }
        }

        @Override public int getIntrinsicWidth() { return 192; }
        @Override public int getIntrinsicHeight() { return 192; }
        @Override public void setAlpha(int a) { bg.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** A rounded square in a colour with one white letter. */
    static final class Letter extends Drawable {
        private final String text;
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Letter(String text, int colour) {
            this.text = text;
            bg.setColor(colour);
            fg.setColor(0xFFFFFFFF);
            fg.setTextAlign(Paint.Align.CENTER);
            fg.setFakeBoldText(true);
            if (Ui.sans700 != null) fg.setTypeface(Ui.sans700);
        }

        @Override public void draw(Canvas canvas) {
            r.set(getBounds());
            float rad = Math.min(r.width(), r.height()) * 0.22f;
            canvas.drawRoundRect(r, rad, rad, bg);
            fg.setTextSize(Math.min(r.width(), r.height()) * 0.56f);
            Paint.FontMetrics fm = fg.getFontMetrics();
            canvas.drawText(text, r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2f, fg);
        }

        @Override public int getIntrinsicWidth() { return 192; }
        @Override public int getIntrinsicHeight() { return 192; }
        @Override public void setAlpha(int a) { bg.setAlpha(a); fg.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { fg.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
