package app.sedir.home;

import android.graphics.drawable.Drawable;

final class AppItem {
    final String pkg, label, subtitle;
    final Drawable icon;
    final int color;
    /** Uygulamanın Android TV afişi (320x180); yoksa null. */
    Drawable banner;
    /** Önceden yüklü sistem uygulaması mı (rafta gösterilmez; "Tüm uygulamalar"da görünür). */
    boolean system;

    /** Önceden yüklü olsa da rafta kalacak izleme/müzik uygulamaları. */
    boolean isMedia() {
        switch (pkg) {
            case "com.google.android.youtube.tv": case "com.google.android.youtube.tvmusic":
            case "com.netflix.ninja": case "com.amazon.amazonvideo.livingroom": case "com.disney.disneyplus":
            case "tv.blutv.android": case "com.dmc.blutv": case "com.spotify.tv.android":
                return true;
            default: return false;
        }
    }

    AppItem(String pkg, String label, Drawable icon) {
        this(pkg, shortLabel(pkg, label), icon, subtitleFor(pkg));
    }

    AppItem(String pkg, String label, Drawable icon, String subtitle) {
        this.pkg = pkg;
        this.label = label;
        this.icon = icon;
        this.color = Ui.dominantColor(icon);
        this.subtitle = subtitle;
    }

    boolean isResume() { return pkg.startsWith("resume:"); }

    /** Zapla rafı öğesi: açılacak sayfa ve afiş (isResume() iken). */
    String page;
    android.graphics.Bitmap poster;
    /** 0..1 izlenme oranı (yarım kalanlarda), yoksa -1. */
    float progress = -1f;

    /** Kutuya sığmayan uzun resmi adlar için kısa ad. */
    private static String shortLabel(String pkg, String label) {
        switch (pkg) {
            case "com.instantbits.cast.receiver": return "Web Video Caster";
            case "com.google.android.youtube.tvmusic": return "YouTube Music";
            case "com.amazon.amazonvideo.livingroom": return "Prime Video";
            case "com.tv.launcher.manager.adb.tvboxtools": return L.t("TV Araçları", "TV Tools");
            default: return label;
        }
    }

    private static String subtitleFor(String pkg) {
        switch (pkg) {
            case "com.google.android.youtube.tv": return L.t("Videolar, abonelikler, canlı yayınlar", "Videos, subscriptions, live streams");
            case "com.zapla.tv": return L.t("Telefondan gelen videolar ve katalog", "Videos from your phone and the catalog");
            case "com.google.android.youtube.tvmusic": return L.t("Müzik ve çalma listeleri", "Music and playlists");
            case "com.android.vending": return L.t("Uygulama ve oyunlar", "Apps and games");
            case "com.instantbits.cast.receiver": return L.t("Telefondan yansıt", "Mirror from your phone");
            case "com.mitv.videoplayer": return L.t("USB ve yerel dosyalar", "USB and local files");
            case "com.android.tv.settings": return L.t("Ağ, ses, ekran", "Network, sound, display");
            case "com.spocky.projengmenu": return L.t("Alternatif ana ekran", "Alternative home screen");
            case "com.tv.launcher.manager.adb.tvboxtools": return L.t("Sistem araçları", "System tools");
            case "com.netflix.ninja": return L.t("Film ve diziler", "Movies and series");
            case "com.amazon.amazonvideo.livingroom": return L.t("Film ve diziler", "Movies and series");
            case "com.disney.disneyplus": return L.t("Film ve diziler", "Movies and series");
            case "tv.blutv.android": case "com.dmc.blutv": return L.t("Yerli diziler", "Local series");
            default: return L.t("Uygulamayı aç", "Open the app");
        }
    }
}
