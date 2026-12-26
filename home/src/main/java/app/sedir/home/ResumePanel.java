package app.sedir.home;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The "Continue watching" panel, split out of MainActivity. */
final class ResumePanel {
    private final MainActivity home;
    LinearLayout panel;

    ResumePanel(MainActivity home) { this.home = home; }

    /**
     * "Continue watching": half-watched shows and next episodes from every TV app that publishes them (Android's
     * Watch Next list, the one Google TV's own home shows) and from Zapla TV, newest first, as picture cards.
     * Reading other apps' list needs one permission; the shelf asks for it in place, with the reason.
     */
    void open() {
        if (panel != null) return;
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(home, Ui.head, 24, Ui.INK);
        t.setText(L.t("Kaldığın yerden devam et", "Continue watching"));
        panel.addView(t);
        TextView sub = Ui.text(home, Ui.sans500, 17, Ui.INK_DIM);
        sub.setText(L.t("Uygulamalarda yarım kalanlar ve sıradaki bölümler", "Half-watched shows and next episodes from your apps"));
        panel.addView(sub);
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(home);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(Ui.px(8), Ui.px(14), Ui.px(8), Ui.px(14));
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        scroll.addView(row);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Ui.px(1500), -2);
        sl.topMargin = Ui.px(12);
        panel.addView(scroll, sl);
        LinearLayout foot = new LinearLayout(home);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
        fl.topMargin = Ui.px(10);
        panel.addView(foot, fl);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pl.bottomMargin = Ui.px(150);
        home.presentPanel(panel, pl, row);
        if (CastLink.installed(home) && Lock.shows(home, CastLink.PKG)) foot.addView(home.zaplaChip(L.t("Zapla TV'yi aç", "Open Zapla TV"), v -> { close(); home.launchPkg(CastLink.PKG, "Zapla TV"); }));
        View wait = home.shelfNote(L.t("Yükleniyor…", "Loading…"), null);
        row.addView(wait);
        wait.requestFocus();
        final boolean asked = WatchNext.allowed(home) || !WatchNext.available(home);
        home.runBg(() -> {
            List<WatchNext.Item> apps = WatchNext.read(home, 12);
            List<CastLink.Shelf> zapla = CastLink.installed(home) ? CastLink.shelf(home) : new ArrayList<>();
            List<Jellyfin.Item> jf = new ArrayList<>();
            String jfErr = null;
            if (Jellyfin.signedIn(home)) {
                try { jf = Jellyfin.resume(home, 12); }
                catch (SecurityException e) { jfErr = L.t("Jellyfin oturumu bitti; yeniden bağlanın", "Jellyfin signed you out; connect again"); }
                catch (Exception e) { jfErr = L.t("Jellyfin sunucusuna ulaşılamadı", "Couldn't reach the Jellyfin server"); }
                android.util.Log.i("SedirHome", "jellyfin resume: " + jf.size() + (jfErr != null ? " (" + jfErr + ")" : ""));
            }
            final List<Jellyfin.Item> jfItems = jf;
            final String jfNote = jfErr;
            List<Plex.Item> px = new ArrayList<>();
            String pxErr = null;
            if (Plex.on(home) && Plex.signedIn(home)) {
                try { px = Plex.onDeck(home, 12); }
                catch (SecurityException e) { pxErr = L.t("Plex oturumu bitti; yeniden bağlanın", "Plex signed you out; connect again"); }
                catch (Exception e) { pxErr = L.t("Plex sunucusuna ulaşılamadı", "Couldn't reach the Plex server"); }
                android.util.Log.i("SedirHome", "plex on deck: " + px.size() + (pxErr != null ? " (" + pxErr + ")" : ""));
            }
            List<Jellyfin.Item> em = new ArrayList<>();
            String emErr = null;
            if (Emby.signedIn(home)) {
                try { em = Emby.resume(home, 12); }
                catch (SecurityException e) { emErr = L.t("Emby oturumu bitti; yeniden bağlanın", "Emby signed you out; connect again"); }
                catch (Exception e) { emErr = L.t("Emby sunucusuna ulaşılamadı", "Couldn't reach the Emby server"); }
                android.util.Log.i("SedirHome", "emby resume: " + em.size() + (emErr != null ? " (" + emErr + ")" : ""));
            }
            final List<Jellyfin.Item> emItems = em;
            final String emNote = emErr;
            List<Jellyfin.Item> kd = new ArrayList<>();
            String kdErr = null;
            if (Kodi.on(home)) {
                try { kd = Kodi.resume(home, 12); }
                catch (SecurityException e) { kdErr = L.t("Kodi kullanıcı adı ya da şifresi yanlış (Ayarlar › Medya sunucusu)", "Kodi's user name or password is wrong (Settings › Media server)"); }
                catch (Exception e) { kdErr = L.t("Kodi'ye ulaşılamadı: Kodi açık mı, uzaktan denetim (HTTP) açık mı?", "Couldn't reach Kodi: is it running, with remote control via HTTP on?"); }
                android.util.Log.i("SedirHome", "kodi resume: " + kd.size() + (kdErr != null ? " (" + kdErr + ")" : ""));
            }
            final List<Jellyfin.Item> kdItems = kd;
            final String kdNote = kdErr;
            final List<Plex.Item> pxItems = px;
            final String pxNote = pxErr;
            home.postUi(() -> {
                if (panel == null) return;
                row.removeAllViews();
                for (Jellyfin.Item j : jfItems) {
                    float p = j.progress();
                    row.addView(home.shelfCard(j.title, j.episode, Jellyfin.APP, j.art, null, p, p > 0 ? Jellyfin.left(j.pos, j.dur) : "Jellyfin", v -> home.ml.openApp(Jellyfin.APP, "Jellyfin")));
                }
                if (jfNote != null) row.addView(home.shelfNote(jfNote, null));
                for (Plex.Item x : pxItems) {
                    float p = x.progress();
                    row.addView(home.shelfCard(x.title, x.episode, Plex.APP, x.art, null, p, p > 0 ? Jellyfin.left(x.pos, x.dur) : "Plex", v -> home.ml.openApp(Plex.APP, "Plex")));
                }
                if (pxNote != null) row.addView(home.shelfNote(pxNote, null));
                for (Jellyfin.Item j : emItems) {
                    float p = j.progress();
                    row.addView(home.shelfCard(j.title, j.episode, Emby.APP, j.art, null, p, p > 0 ? Jellyfin.left(j.pos, j.dur) : "Emby", v -> home.ml.openApp(Emby.APP, "Emby")));
                }
                if (emNote != null) row.addView(home.shelfNote(emNote, null));
                for (Jellyfin.Item j : kdItems) {
                    float p = j.progress();
                    row.addView(home.shelfCard(j.title, j.episode, Kodi.APP, j.art, null, p, p > 0 ? Jellyfin.left(j.pos, j.dur) : "Kodi", v -> home.ml.kodiPlay(j)));
                }
                if (kdNote != null) row.addView(home.shelfNote(kdNote, null));
                if (Emby.server(home) != null && !Emby.signedIn(home))
                    row.addView(home.shelfNote(L.t("Emby'ye bağlan: Emby kullanıcı adınla bir kez giriş", "Connect to Emby: sign in once with your Emby user name"), v -> home.ml.emby()));
                if (Emby.signedIn(home) && foot.findViewWithTag("em_out") == null) {
                    View out = home.zaplaChip(L.t("Emby bağlantısını kes", "Disconnect Emby"), v -> { Emby.signOut(home); close(); open(); });
                    out.setTag("em_out");
                    foot.addView(out);
                }
                if (Plex.on(home) && !Plex.signedIn(home))
                    row.addView(home.shelfNote(L.t("Plex'e bağlan: şifre yok, plex.tv/link'e TV'deki kodu girersin", "Connect to Plex: no password, you enter the TV's code at plex.tv/link"), v -> home.ml.plex()));
                if (Plex.signedIn(home) && Plex.on(home) && foot.findViewWithTag("px_out") == null) {
                    View out = home.zaplaChip(L.t("Plex bağlantısını kes", "Disconnect Plex"), v -> { Plex.signOut(home); close(); open(); });
                    out.setTag("px_out");
                    foot.addView(out);
                }
                if (Jellyfin.server(home) != null && !Jellyfin.signedIn(home))
                    row.addView(home.shelfNote(L.t("Jellyfin'e bağlan: şifre yok, TV'de çıkan kodu onaylarsın", "Connect to Jellyfin: no password, you approve a code shown on the TV"), v -> home.ml.jellyfin()));
                if (Jellyfin.signedIn(home) && foot.findViewWithTag("jf_out") == null) {
                    View out = home.zaplaChip(L.t("Jellyfin bağlantısını kes", "Disconnect Jellyfin"), v -> { Jellyfin.signOut(home); close(); open(); });
                    out.setTag("jf_out");
                    foot.addView(out);
                }
                if (!asked) row.addView(home.shelfNote(L.t("Diğer uygulamalarda yarım kalanları göster", "Show what's half-watched in your other apps"), v -> {
                    if (home.prefs.getBoolean("watch_next_asked", false) && !home.shouldShowRequestPermissionRationale(WatchNext.PERMISSION)) {
                        // Android stops asking after "Don't allow" twice: the switch is in Sedir's app settings
                        try { home.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", home.getPackageName(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                        catch (Exception e) { home.say(null, L.t("Ayarlar › Uygulamalar › Sedir › İzinler", "Settings › Apps › Sedir › Permissions")); }
                        return;
                    }
                    home.prefs.edit().putBoolean("watch_next_asked", true).apply();
                    home.requestPermissions(new String[]{WatchNext.PERMISSION}, MainActivity.REQ_WATCH_NEXT);
                }));
                for (WatchNext.Item it : apps) {
                    if (!Lock.shows(home, it.pkg)) continue;   // guest mode: not even the titles of other apps
                    if (CastLink.PKG.equals(it.pkg) && !zapla.isEmpty()) continue;   // Zapla's own shelf below says more (exact position)
                    row.addView(home.shelfCard(it.title, it.episode, it.pkg, it.art, null, it.progress(), WatchNext.meta(it), v -> home.openWatchNext(it)));
                }
                for (int k = 0; k < Math.min(6, zapla.size()) && Lock.shows(home, CastLink.PKG); k++) {
                    CastLink.Shelf z = zapla.get(k);
                    float p = z.dur > 0 && z.pos > 0 ? Math.min(1f, (float) z.pos / z.dur) : -1f;
                    String meta = z.dur > 0 && z.pos > 0 ? L.t("kalan ", "") + CastLink.time(Math.max(0, z.dur - z.pos)) + L.t("", " left") : L.t("Sıradaki bölüm", "Next episode");
                    row.addView(home.shelfCard(z.show, z.episode, CastLink.PKG, null, z.art, p, meta, v -> { close(); CastLink.open(home, z.page, z.show); }));
                }
                if (row.getChildCount() == 0)
                    row.addView(home.shelfNote(L.t("Şimdilik yarım kalan bir şey yok. YouTube, Netflix gibi uygulamalarda izlediklerin burada çıkar.",
                            "Nothing half-watched yet. What you watch in apps such as YouTube and Netflix shows up here."), null));
                View first = row.getChildAt(0);
                if (first.isFocusable()) first.requestFocus(); else if (foot.getChildCount() > 0) foot.getChildAt(0).requestFocus(); else { first.setFocusable(true); first.requestFocus(); }
            });
        });
    }

    void close() {
        if (panel == null) return;
        home.root.removeView(panel);
        panel = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }
}
